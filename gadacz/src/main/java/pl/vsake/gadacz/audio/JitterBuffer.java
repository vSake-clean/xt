package pl.vsake.gadacz.audio;

import java.util.Map;
import java.util.TreeMap;

/**
 * Bufor wyrównujący: pakiety z internetu przychodzą nierówno i czasem w złej kolejności.
 * Trzymamy ok. 40 ms zapasu i oddajemy ramki po kolei.
 */
public final class JitterBuffer {
	/** Znacznik: ramka zgubiona, trzeba ją "dorobić" (PLC). */
	public static final byte[] LOST = new byte[0];

	private static final int START_FRAMES = 2;
	private static final int MAX_FRAMES = 25;
	private static final int MAX_LATENCY_FRAMES = 8;

	private final TreeMap<Integer, byte[]> frames = new TreeMap<>();
	private boolean playing;
	private int next;
	private int misses;
	private long firstArrival;

	public synchronized void push(int seq, byte[] opus) {
		if (playing && seq < next) return;
		if (frames.isEmpty()) firstArrival = System.nanoTime();
		frames.put(seq, opus);
		while (frames.size() > MAX_FRAMES) frames.pollFirstEntry();
	}

	/** Następna ramka do odtworzenia: dane Opus, {@link #LOST} albo null (cisza). */
	public synchronized byte[] poll() {
		if (!playing) {
			if (frames.isEmpty()) return null;
			boolean waitedLong = System.nanoTime() - firstArrival > 80_000_000L;
			if (frames.size() < START_FRAMES && !waitedLong) return null;
			playing = true;
			misses = 0;
			next = frames.firstKey();
		}
		frames.headMap(next).clear();
		if (frames.size() > MAX_LATENCY_FRAMES) {
			// za duże opóźnienie – przeskakujemy do przodu
			next = frames.lastKey() - START_FRAMES;
			frames.headMap(next).clear();
		}
		byte[] f = frames.remove(next);
		next++;
		if (f != null) {
			misses = 0;
			return f;
		}
		if (frames.isEmpty()) {
			misses++;
			if (misses > 3) playing = false;
			return misses <= 2 ? LOST : null;
		}
		return LOST;
	}

	public synchronized boolean isEmpty() {
		return frames.isEmpty() && !playing;
	}

	synchronized Map<Integer, byte[]> snapshot() {
		return new TreeMap<>(frames);
	}
}
