package pl.vsake.gadacz.audio;

import io.github.jaredmdobson.concentus.OpusApplication;
import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusEncoder;
import io.github.jaredmdobson.concentus.OpusException;
import io.github.jaredmdobson.concentus.OpusSignal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mikrofon → bramka szumów → Opus → sieć, oraz sieć → bufor → Opus → miks przestrzenny → głośniki.
 * Czysta Java (javax.sound + Concentus), więc działa tak samo na Windows, macOS i Linux.
 */
public final class AudioEngine implements AutoCloseable {
	private static final Logger LOG = LoggerFactory.getLogger("gadacz");
	public static final int RATE = 48_000;
	public static final int FRAME = 960; // 20 ms
	private static final UUID SELF = new UUID(0, 0);

	public interface Sink {
		/** Wywoływane z wątku mikrofonu dla każdej ramki do wysłania. */
		void onEncoded(byte[] opus, int seq);
	}

	public interface Gains {
		/** Wylicza głośność L/P dla mówiącego. false = nie odtwarzaj. */
		boolean gain(UUID who, byte kind, byte flags, float[] lr);
	}

	// Ustawienia (zmieniane z wątku gry)
	public volatile boolean transmitWanted;
	public volatile boolean loopback;
	public volatile boolean deafened;
	public volatile float micGain = 1f;
	public volatile float gateDb = -50f;
	public volatile float master = 1f;
	public volatile String micDevice = "";
	public volatile String speakerDevice = "";

	// Stan (czytany przez interfejs)
	public volatile float levelDb = -100f;
	public volatile boolean transmitting;
	public volatile boolean gateOpen;
	public volatile String micError;
	public volatile String speakerError;

	private final Sink sink;
	private final Gains gains;
	private final Map<UUID, Stream> streams = new ConcurrentHashMap<>();
	private volatile boolean closed;
	private volatile int micGeneration;
	private volatile int speakerGeneration;
	private Thread micThread;
	private Thread speakerThread;

	public AudioEngine(Sink sink, Gains gains) {
		this.sink = sink;
		this.gains = gains;
	}

	public void start() {
		micThread = new Thread(this::micLoop, "Gadacz-mikrofon");
		micThread.setDaemon(true);
		micThread.start();
		speakerThread = new Thread(this::speakerLoop, "Gadacz-glosniki");
		speakerThread.setDaemon(true);
		speakerThread.start();
	}

	/** Po zmianie urządzenia w ustawieniach. */
	public void reopenDevices() {
		micGeneration++;
		speakerGeneration++;
	}

	public void receive(UUID from, byte kind, byte flags, int seq, byte[] opus) {
		Stream s = streams.computeIfAbsent(from, k -> new Stream());
		s.kind = kind;
		s.flags = flags;
		s.lastPacket = System.currentTimeMillis();
		s.buffer.push(seq, opus);
	}

	public void forget(UUID who) {
		streams.remove(who);
	}

	/** Czy dany gracz mówi w tej chwili (do interfejsu). */
	public boolean isSpeaking(UUID who) {
		Stream s = streams.get(who);
		return s != null && System.currentTimeMillis() - s.lastPacket < 300;
	}

	// ------------------------------------------------------------------ urządzenia

	public static List<String> microphones() {
		return devices(true);
	}

	public static List<String> speakers() {
		return devices(false);
	}

	private static List<String> devices(boolean input) {
		List<String> out = new ArrayList<>();
		DataLine.Info info = input
				? new DataLine.Info(TargetDataLine.class, new AudioFormat(RATE, 16, 1, true, false))
				: new DataLine.Info(SourceDataLine.class, new AudioFormat(RATE, 16, 2, true, false));
		try {
			for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
				try {
					if (AudioSystem.getMixer(mi).isLineSupported(info)) out.add(mi.getName());
				} catch (RuntimeException ignored) {
				}
			}
		} catch (RuntimeException ignored) {
		}
		return out;
	}

	private static Mixer.Info findMixer(String name) {
		if (name == null || name.isEmpty()) return null;
		for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
			if (mi.getName().equals(name)) return mi;
		}
		return null;
	}

	// ------------------------------------------------------------------ mikrofon

	private void micLoop() {
		while (!closed) {
			int gen = micGeneration;
			TargetDataLine line = null;
			int channels = 1;
			try {
				Mixer.Info mi = findMixer(micDevice);
				for (int ch = 1; ch <= 2 && line == null; ch++) {
					AudioFormat fmt = new AudioFormat(RATE, 16, ch, true, false);
					DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
					try {
						line = (TargetDataLine) (mi != null ? AudioSystem.getMixer(mi).getLine(info) : AudioSystem.getLine(info));
						line.open(fmt, FRAME * 2 * ch * 6);
						channels = ch;
					} catch (LineUnavailableException | IllegalArgumentException e) {
						line = null;
					}
				}
				if (line == null) throw new LineUnavailableException("brak mikrofonu obsługującego 48 kHz");
				line.start();
				micError = null;
				runMic(line, channels, gen);
			} catch (Exception e) {
				micError = e.getMessage() == null ? e.toString() : e.getMessage();
				LOG.warn("Gadacz: mikrofon niedostępny: {}", micError);
				levelDb = -100f;
				transmitting = false;
				sleep(3000);
			} finally {
				if (line != null) {
					line.stop();
					line.close();
				}
			}
		}
	}

	private void runMic(TargetDataLine line, int channels, int gen) throws OpusException {
		OpusEncoder enc = new OpusEncoder(RATE, 1, OpusApplication.OPUS_APPLICATION_VOIP);
		enc.setBitrate(24_000);
		enc.setComplexity(5);
		enc.setSignalType(OpusSignal.OPUS_SIGNAL_VOICE);
		enc.setUseInbandFEC(true);
		enc.setPacketLossPercent(10);
		byte[] raw = new byte[FRAME * 2 * channels];
		short[] pcm = new short[FRAME];
		byte[] out = new byte[1275];
		long gateUntil = 0;
		int seq = 0;
		while (!closed && gen == micGeneration) {
			int got = 0;
			while (got < raw.length) {
				int n = line.read(raw, got, raw.length - got);
				if (n <= 0) {
					if (closed || gen != micGeneration) return;
					sleep(2);
					continue;
				}
				got += n;
			}
			float g = micGain;
			double sum = 0;
			for (int i = 0; i < FRAME; i++) {
				int v;
				if (channels == 1) {
					v = (short) ((raw[2 * i] & 0xFF) | (raw[2 * i + 1] << 8));
				} else {
					int l = (short) ((raw[4 * i] & 0xFF) | (raw[4 * i + 1] << 8));
					int r = (short) ((raw[4 * i + 2] & 0xFF) | (raw[4 * i + 3] << 8));
					v = (l + r) / 2;
				}
				float f = v * g;
				if (f > 32767) f = 32767;
				if (f < -32768) f = -32768;
				pcm[i] = (short) f;
				sum += (double) f * f;
			}
			double rms = Math.sqrt(sum / FRAME);
			float db = rms < 1 ? -100f : (float) (20 * Math.log10(rms / 32768.0));
			levelDb = db;
			long now = System.currentTimeMillis();
			if (db >= gateDb) gateUntil = now + 300; // krótkie "przytrzymanie", żeby nie ucinało końcówek słów
			boolean open = now < gateUntil;
			gateOpen = open;
			boolean tx = open && transmitWanted;
			boolean loop = open && loopback;
			transmitting = tx;
			if (!tx && !loop) continue;
			int len = enc.encode(pcm, 0, FRAME, out, 0, out.length);
			byte[] opus = java.util.Arrays.copyOf(out, len);
			seq++;
			if (tx) sink.onEncoded(opus, seq);
			if (loop) {
				// test mikrofonu: słyszysz siebie dokładnie tak, jak słyszą cię inni (po kodeku)
				Stream s = streams.computeIfAbsent(SELF, k -> new Stream());
				s.kind = -1;
				s.lastPacket = now;
				s.buffer.push(seq, opus);
			}
		}
	}

	// ------------------------------------------------------------------ głośniki

	private void speakerLoop() {
		while (!closed) {
			int gen = speakerGeneration;
			SourceDataLine line = null;
			try {
				AudioFormat fmt = new AudioFormat(RATE, 16, 2, true, false);
				DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
				Mixer.Info mi = findMixer(speakerDevice);
				line = (SourceDataLine) (mi != null ? AudioSystem.getMixer(mi).getLine(info) : AudioSystem.getLine(info));
				line.open(fmt, FRAME * 4 * 5);
				line.start();
				speakerError = null;
				runSpeaker(line, gen);
			} catch (Exception e) {
				speakerError = e.getMessage() == null ? e.toString() : e.getMessage();
				LOG.warn("Gadacz: głośniki niedostępne: {}", speakerError);
				// i tak opróżniamy bufory, żeby nie rosły
				long until = System.currentTimeMillis() + 3000;
				while (System.currentTimeMillis() < until && !closed) {
					mix(new float[FRAME], new float[FRAME]);
					sleep(20);
				}
			} finally {
				if (line != null) {
					line.stop();
					line.close();
				}
			}
		}
	}

	private void runSpeaker(SourceDataLine line, int gen) {
		float[] l = new float[FRAME];
		float[] r = new float[FRAME];
		byte[] out = new byte[FRAME * 4];
		while (!closed && gen == speakerGeneration) {
			boolean any = mix(l, r);
			float m = deafened ? 0f : master;
			for (int i = 0; i < FRAME; i++) {
				int a = any ? soft(l[i] * m) : 0;
				int b = any ? soft(r[i] * m) : 0;
				out[4 * i] = (byte) a;
				out[4 * i + 1] = (byte) (a >> 8);
				out[4 * i + 2] = (byte) b;
				out[4 * i + 3] = (byte) (b >> 8);
			}
			line.write(out, 0, out.length); // blokuje, więc wyznacza tempo 20 ms
		}
	}

	/** Miesza wszystkie strumienie do l/r. Zwraca true, gdy coś gra. */
	boolean mix(float[] l, float[] r) {
		java.util.Arrays.fill(l, 0);
		java.util.Arrays.fill(r, 0);
		boolean any = false;
		long now = System.currentTimeMillis();
		float[] lr = new float[2];
		for (Map.Entry<UUID, Stream> e : streams.entrySet()) {
			Stream s = e.getValue();
			if (now - s.lastPacket > 15_000 && s.buffer.isEmpty()) {
				streams.remove(e.getKey(), s);
				continue;
			}
			short[] pcm = s.next();
			if (pcm == null) continue;
			boolean self = e.getKey().equals(SELF);
			if (self) {
				lr[0] = lr[1] = 1f;
			} else if (!gains.gain(e.getKey(), s.kind, s.flags, lr)) {
				continue;
			}
			any = true;
			for (int i = 0; i < FRAME; i++) {
				l[i] += pcm[i] * lr[0];
				r[i] += pcm[i] * lr[1];
			}
		}
		return any;
	}

	/** Miękkie obcinanie, żeby kilka głosów naraz nie trzeszczało. */
	private static int soft(float x) {
		float t = 24_000f;
		float a = Math.abs(x);
		if (a > t) {
			float over = a - t;
			a = t + (32_767f - t) * (over / (over + (32_767f - t)));
			x = Math.copySign(a, x);
		}
		return Math.round(x);
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException ignored) {
			Thread.currentThread().interrupt();
		}
	}

	@Override
	public void close() {
		closed = true;
		micGeneration++;
		speakerGeneration++;
		streams.clear();
	}

	private static final class Stream {
		final JitterBuffer buffer = new JitterBuffer();
		final short[] pcm = new short[FRAME];
		OpusDecoder decoder;
		volatile byte kind;
		volatile byte flags;
		volatile long lastPacket;

		short[] next() {
			byte[] f = buffer.poll();
			if (f == null) return null;
			try {
				if (decoder == null) decoder = new OpusDecoder(RATE, 1);
				int n = f == JitterBuffer.LOST
						? decoder.decode(null, 0, 0, pcm, 0, FRAME, false)
						: decoder.decode(f, 0, f.length, pcm, 0, FRAME, false);
				if (n < FRAME) java.util.Arrays.fill(pcm, Math.max(n, 0), FRAME, (short) 0);
				return pcm;
			} catch (OpusException | RuntimeException e) {
				return null;
			}
		}
	}
}
