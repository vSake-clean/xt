package pl.vsake.gadacz.audio;

import static org.junit.jupiter.api.Assertions.*;

import io.github.jaredmdobson.concentus.OpusApplication;
import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusEncoder;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AudioEngineTest {
	/** Ramki Opus z sinusem o zadanej częstotliwości. */
	private static byte[][] tone(double hz, int amp, int frames) throws Exception {
		OpusEncoder enc = new OpusEncoder(48000, 1, OpusApplication.OPUS_APPLICATION_VOIP);
		enc.setBitrate(24000);
		byte[][] out = new byte[frames][];
		short[] pcm = new short[960];
		for (int f = 0; f < frames; f++) {
			for (int i = 0; i < 960; i++) pcm[i] = (short) (amp * Math.sin((f * 960 + i) * 2 * Math.PI * hz / 48000));
			byte[] buf = new byte[1275];
			int len = enc.encode(pcm, 0, 960, buf, 0, buf.length);
			out[f] = java.util.Arrays.copyOf(buf, len);
		}
		return out;
	}

	private static double rms(float[] x) {
		double s = 0;
		for (float v : x) s += v * v;
		return Math.sqrt(s / x.length);
	}

	/** Głośności ustawiane w teście. */
	static final class FixedGains implements AudioEngine.Gains {
		final Map<UUID, float[]> map = new ConcurrentHashMap<>();

		@Override
		public boolean gain(UUID who, byte kind, byte flags, float[] lr) {
			float[] g = map.get(who);
			if (g == null) return false;
			lr[0] = g[0];
			lr[1] = g[1];
			return true;
		}
	}

	private static AudioEngine engine(FixedGains g) {
		return new AudioEngine((opus, seq) -> {}, g);
	}

	/** Podaje ramki jak w prawdziwym czasie (jedna na 20 ms) i zwraca średnie RMS L/P po rozbiegu. */
	private static double[] play(AudioEngine a, UUID[] who, byte[][][] frames) {
		float[] l = new float[960], r = new float[960];
		double sl = 0, sr = 0;
		int n = frames[0].length;
		for (int k = 0; k < who.length; k++) {
			a.receive(who[k], (byte) 0, (byte) 0, 0, frames[k][0]);
			a.receive(who[k], (byte) 0, (byte) 0, 1, frames[k][1]);
		}
		int counted = 0;
		for (int i = 2; i < n; i++) {
			for (int k = 0; k < who.length; k++) a.receive(who[k], (byte) 0, (byte) 0, i, frames[k][i]);
			assertTrue(a.mix(l, r), "gra w ramce " + i);
			if (i >= 6) {
				sl += rms(l);
				sr += rms(r);
				counted++;
			}
		}
		return new double[] {sl / counted, sr / counted};
	}

	@Test
	void mixAppliesStereoGain() throws Exception {
		FixedGains g = new FixedGains();
		AudioEngine a = engine(g);
		UUID u = UUID.randomUUID();
		g.map.put(u, new float[] {1f, 0.25f});
		double[] lr = play(a, new UUID[] {u}, new byte[][][] {tone(440, 8000, 30)});
		assertTrue(lr[0] > 3000, "słychać dźwięk: " + lr[0]);
		assertEquals(4.0, lr[0] / lr[1], 0.05, "prawy kanał 4× ciszej");
	}

	@Test
	void gainsFalseMeansSilence() throws Exception {
		FixedGains g = new FixedGains();
		AudioEngine a = engine(g);
		UUID u = UUID.randomUUID();
		byte[][] f = tone(300, 8000, 5);
		for (int i = 0; i < f.length; i++) a.receive(u, (byte) 0, (byte) 0, i, f[i]);
		float[] l = new float[960], r = new float[960];
		for (int i = 0; i < 5; i++) {
			assertFalse(a.mix(l, r));
			assertEquals(0, rms(l));
		}
	}

	@Test
	void twoSpeakersAreSummed() throws Exception {
		FixedGains g = new FixedGains();
		UUID u1 = UUID.randomUUID(), u2 = UUID.randomUUID();
		g.map.put(u1, new float[] {1, 1});
		g.map.put(u2, new float[] {1, 1});
		byte[][] f1 = tone(440, 6000, 40), f2 = tone(670, 6000, 40);
		double one = play(engine(g), new UUID[] {u1}, new byte[][][] {f1})[0];
		double both = play(engine(g), new UUID[] {u1, u2}, new byte[][][] {f1, f2})[0];
		assertEquals(Math.sqrt(2), both / one, 0.12, "dwa niezależne głosy ≈ √2 × głośniej");
	}

	@Test
	void forgetStopsStream() throws Exception {
		FixedGains g = new FixedGains();
		AudioEngine a = engine(g);
		UUID u = UUID.randomUUID();
		g.map.put(u, new float[] {1, 1});
		byte[][] f = tone(440, 8000, 6);
		for (int i = 0; i < f.length; i++) a.receive(u, (byte) 0, (byte) 0, i, f[i]);
		assertTrue(a.isSpeaking(u));
		a.forget(u);
		assertFalse(a.isSpeaking(u));
		assertFalse(a.mix(new float[960], new float[960]));
	}

	@Test
	void speakingFlagExpires() throws Exception {
		AudioEngine a = engine(new FixedGains());
		UUID u = UUID.randomUUID();
		a.receive(u, (byte) 0, (byte) 0, 0, tone(440, 8000, 1)[0]);
		assertTrue(a.isSpeaking(u));
		Thread.sleep(350);
		assertFalse(a.isSpeaking(u), "po 300 ms ciszy już nie „mówi”");
		assertFalse(a.isSpeaking(UUID.randomUUID()));
	}

	@Test
	void garbagePacketsDoNotBreakMixing() throws Exception {
		FixedGains g = new FixedGains();
		AudioEngine a = engine(g);
		UUID u = UUID.randomUUID();
		g.map.put(u, new float[] {1, 1});
		java.util.Random rnd = new java.util.Random(5);
		float[] l = new float[960], r = new float[960];
		for (int i = 0; i < 500; i++) {
			byte[] junk = new byte[rnd.nextInt(200)];
			rnd.nextBytes(junk);
			a.receive(u, (byte) 0, (byte) 0, i, junk);
			assertDoesNotThrow(() -> a.mix(l, r));
			for (float v : l) assertTrue(Float.isFinite(v));
		}
	}

	@ParameterizedTest
	@ValueSource(floats = {0, 1, -1, 1000, -1000, 23_999, 24_000, 24_001, 30_000, -30_000, 32_767, 50_000, -50_000, 1e6f, -1e6f, 1e30f})
	void softClipStaysInRangeAndKeepsSign(float x) {
		int y = AudioEngine.soft(x);
		assertTrue(y >= -32_767 && y <= 32_767, "w zakresie 16 bit: " + y);
		assertEquals(Math.signum(x), Math.signum((float) y), "znak zachowany");
		if (Math.abs(x) <= 24_000) assertEquals(Math.round(x), y, "ciche bez zmian");
	}

	@Test
	void softClipIsMonotonic() {
		int prev = Integer.MIN_VALUE;
		for (float x = -100_000; x <= 100_000; x += 37) {
			int y = AudioEngine.soft(x);
			assertTrue(y >= prev, "rosnąca: " + x);
			prev = y;
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {200, 440, 1000, 3000})
	void opusKeepsToneEnergy(int hz) throws Exception {
		byte[][] f = tone(hz, 8000, 20);
		OpusDecoder dec = new OpusDecoder(48000, 1);
		short[] pcm = new short[960];
		double e = 0;
		for (int i = 0; i < f.length; i++) {
			assertEquals(960, dec.decode(f[i], 0, f[i].length, pcm, 0, 960, false));
			if (i >= 5) {
				double s = 0;
				for (short v : pcm) s += v * (double) v;
				e += Math.sqrt(s / 960);
			}
		}
		double avg = e / 15;
		double expected = 8000 / Math.sqrt(2);
		assertEquals(expected, avg, expected * 0.35, "po kompresji głośność podobna (" + hz + " Hz)");
	}

	@Test
	void deviceListingNeverThrows() {
		assertDoesNotThrow(AudioEngine::microphones);
		assertDoesNotThrow(AudioEngine::speakers);
		assertNotNull(AudioEngine.microphones());
	}
}
