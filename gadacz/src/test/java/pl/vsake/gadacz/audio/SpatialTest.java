package pl.vsake.gadacz.audio;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SpatialTest {
	private static float[] at(double dx, double dy, double dz, float yaw, double range) {
		float[] lr = new float[2];
		assertTrue(Spatial.proximity(dx, dy, dz, yaw, range, lr), "w zasięgu");
		return lr;
	}

	@ParameterizedTest
	@ValueSource(floats = {0, 45, 90, 135, 180, 225, 270, 315, -90, 720})
	void rightSideIsLouderInRightEar(float yaw) {
		double y = Math.toRadians(yaw);
		double rx = -Math.cos(y), rz = -Math.sin(y);
		float[] right = at(rx * 6, 0, rz * 6, yaw, 32);
		float[] left = at(-rx * 6, 0, -rz * 6, yaw, 32);
		assertTrue(right[1] > right[0] * 2, "z prawej: P > L");
		assertTrue(left[0] > left[1] * 2, "z lewej: L > P");
		assertEquals(right[0], left[1], 1e-4, "symetria");
	}

	@Test
	void minecraftDirections() {
		// patrzysz na południe (+Z, yaw 0): wschód (+X) jest po lewej
		float[] east = at(10, 0, 0, 0, 32);
		assertTrue(east[0] > east[1]);
		// patrzysz na północ (yaw 180): wschód jest po prawej
		float[] east2 = at(10, 0, 0, 180, 32);
		assertTrue(east2[1] > east2[0]);
	}

	@ParameterizedTest
	@ValueSource(floats = {0, 90, 180, 270})
	void inFrontIsLouderThanBehind(float yaw) {
		double y = Math.toRadians(yaw);
		double fx = -Math.sin(y), fz = Math.cos(y);
		float[] front = at(fx * 10, 0, fz * 10, yaw, 32);
		float[] back = at(-fx * 10, 0, -fz * 10, yaw, 32);
		assertTrue(front[0] + front[1] > back[0] + back[1]);
		assertEquals(front[0], front[1], 1e-4, "na wprost – po równo");
		assertEquals(back[0], back[1], 1e-4, "z tyłu – po równo");
	}

	@Test
	void louderWhenCloser() {
		float prev = Float.MAX_VALUE;
		for (double d = 0; d < 32; d += 0.25) {
			float[] lr = at(0, 0, d, 0, 32);
			float sum = lr[0] + lr[1];
			assertTrue(sum <= prev + 1e-6, "głośność maleje z odległością (d=" + d + ")");
			prev = sum;
		}
	}

	@Test
	void rangeEdges() {
		float[] lr = new float[2];
		assertFalse(Spatial.proximity(0, 0, 32, 0, 32, lr), "dokładnie na granicy – nie słychać");
		assertFalse(Spatial.proximity(100, 0, 0, 0, 32, lr));
		assertTrue(Spatial.proximity(0, 0, 31.9, 0, 32, lr));
		assertTrue(lr[0] < 0.01 && lr[1] < 0.01, "przy granicy prawie cisza");
		assertFalse(Spatial.proximity(0, 9, 0, 0, 8, lr), "pionowo też liczy się zasięg");
	}

	@Test
	void sameSpotIsFullVolumeCentered() {
		float[] lr = at(0, 0, 0, 123, 32);
		assertEquals(1f, lr[0], 1e-4);
		assertEquals(1f, lr[1], 1e-4);
	}

	@Test
	void directlyAboveIsCentered() {
		float[] lr = at(0.2, 5, 0.1, 77, 32);
		assertEquals(lr[0], lr[1], 1e-4);
	}

	@Test
	void veryCloseIsNotOneEared() {
		float[] lr = at(0.8, 0, 0, 0, 32);
		assertTrue(Math.min(lr[0], lr[1]) > 0.5 * Math.max(lr[0], lr[1]), "z bliska kierunek łagodny");
	}

	@Test
	void randomPositionsGiveSaneValues() {
		Random r = new Random(99);
		float[] lr = new float[2];
		for (int i = 0; i < 100_000; i++) {
			double range = 1 + r.nextDouble() * 100;
			double dx = (r.nextDouble() - 0.5) * 2 * range, dy = (r.nextDouble() - 0.5) * range, dz = (r.nextDouble() - 0.5) * 2 * range;
			float yaw = (float) ((r.nextDouble() - 0.5) * 2000);
			if (Spatial.proximity(dx, dy, dz, yaw, range, lr)) {
				for (float v : lr) {
					assertTrue(Float.isFinite(v));
					assertTrue(v >= 0 && v <= 1.4143f, "0 ≤ kanał ≤ √2: " + v);
				}
			}
		}
	}
}
