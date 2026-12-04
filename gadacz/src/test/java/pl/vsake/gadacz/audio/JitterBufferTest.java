package pl.vsake.gadacz.audio;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JitterBufferTest {
	private static byte[] f(int seq) {
		return new byte[] {(byte) (seq >> 8), (byte) seq, 1};
	}

	private static int seqOf(byte[] b) {
		return ((b[0] & 0xFF) << 8) | (b[1] & 0xFF);
	}

	@Test
	void emptyGivesSilence() {
		JitterBuffer j = new JitterBuffer();
		assertNull(j.poll());
		assertTrue(j.isEmpty());
	}

	@Test
	void inOrderPlayback() {
		JitterBuffer j = new JitterBuffer();
		for (int i = 0; i < 5; i++) j.push(i, f(i));
		for (int i = 0; i < 5; i++) assertEquals(i, seqOf(j.poll()));
	}

	@Test
	void waitsForTwoFramesBeforeStarting() {
		JitterBuffer j = new JitterBuffer();
		j.push(10, f(10));
		assertNull(j.poll(), "jedna ramka – jeszcze czekamy");
		j.push(11, f(11));
		assertEquals(10, seqOf(j.poll()));
	}

	@Test
	void singleFrameStartsAfterTimeout() throws Exception {
		JitterBuffer j = new JitterBuffer();
		j.push(3, f(3));
		assertNull(j.poll());
		Thread.sleep(100);
		assertEquals(3, seqOf(j.poll()));
	}

	@RepeatedTest(25)
	void randomReorderWithinWindowComesOutInOrder() {
		Random r = new Random();
		JitterBuffer j = new JitterBuffer();
		List<Integer> out = new ArrayList<>();
		int chunk = 2 + r.nextInt(4);
		for (int base = 0; base < 400; base += chunk) {
			List<Integer> c = new ArrayList<>();
			for (int i = base; i < base + chunk; i++) c.add(i);
			Collections.shuffle(c, r);
			for (int s : c) j.push(s, f(s));
			for (int i = 0; i < chunk; i++) {
				byte[] b = j.poll();
				assertNotNull(b);
				assertNotSame(JitterBuffer.LOST, b, "nic nie zginęło");
				out.add(seqOf(b));
			}
		}
		for (int i = 0; i < out.size(); i++) assertEquals(i, out.get(i));
	}

	@Test
	void duplicatesPlayOnce() {
		JitterBuffer j = new JitterBuffer();
		for (int s : new int[] {0, 0, 1, 1, 2, 2}) j.push(s, f(s));
		assertEquals(0, seqOf(j.poll()));
		assertEquals(1, seqOf(j.poll()));
		assertEquals(2, seqOf(j.poll()));
		j.push(1, f(1));
		j.push(2, f(2));
		assertSame(JitterBuffer.LOST, j.poll(), "spóźnione duplikaty odrzucone");
	}

	@Test
	void gapIsConcealed() {
		JitterBuffer j = new JitterBuffer();
		j.push(0, f(0));
		j.push(1, f(1));
		j.push(3, f(3));
		assertEquals(0, seqOf(j.poll()));
		assertEquals(1, seqOf(j.poll()));
		assertSame(JitterBuffer.LOST, j.poll(), "brak ramki 2 → dorabiamy");
		assertEquals(3, seqOf(j.poll()));
	}

	@Test
	void stopsAfterSilenceAndRestartsWithNewNumbers() {
		JitterBuffer j = new JitterBuffer();
		j.push(0, f(0));
		j.push(1, f(1));
		j.poll();
		j.poll();
		assertSame(JitterBuffer.LOST, j.poll());
		assertSame(JitterBuffer.LOST, j.poll());
		assertNull(j.poll());
		assertNull(j.poll());
		assertTrue(j.isEmpty(), "po ciszy bufor się zatrzymuje");
		j.push(5000, f(5000));
		j.push(5001, f(5001));
		assertEquals(5000, seqOf(j.poll()), "nowy strumień od nowego numeru");
	}

	@ParameterizedTest
	@ValueSource(ints = {26, 50, 100, 1000})
	void neverHoldsMoreThan25Frames(int n) {
		JitterBuffer j = new JitterBuffer();
		for (int i = 0; i < n; i++) j.push(i, f(i));
		var snap = j.snapshot();
		assertEquals(25, snap.size());
		assertEquals(n - 1, (int) ((java.util.TreeMap<Integer, byte[]>) snap).lastKey(), "zostają najnowsze");
	}

	@Test
	void largeBacklogSkipsAhead() {
		JitterBuffer j = new JitterBuffer();
		for (int i = 0; i <= 20; i++) j.push(i, f(i));
		assertEquals(18, seqOf(j.poll()), "za duże opóźnienie – skok do przodu");
		assertEquals(19, seqOf(j.poll()));
		assertEquals(20, seqOf(j.poll()));
	}

	@Test
	void randomChaosNeverThrowsAndNeverGoesBackwards() {
		Random r = new Random(1234);
		JitterBuffer j = new JitterBuffer();
		int last = -1;
		int seq = 0;
		for (int i = 0; i < 50_000; i++) {
			if (r.nextInt(10) < 6) {
				int s = seq + r.nextInt(7) - 3;
				if (r.nextInt(20) == 0) s = seq - 30; // bardzo spóźniona
				if (s >= 0) j.push(s, f(s & 0xFFFF));
				seq++;
			} else {
				byte[] b = j.poll();
				if (b == null) {
					last = -1; // cisza = strumień może ruszyć od nowa
				} else if (b != JitterBuffer.LOST) {
					int s = seqOf(b);
					assertTrue(s > last, "w trakcie grania nie cofamy się: " + last + " → " + s);
					last = s;
				}
			}
		}
	}
}
