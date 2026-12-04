package pl.vsake.gadacz.audio;

/** Matematyka głosu przestrzennego: głośność od odległości i strona (lewo/prawo). */
public final class Spatial {
	private Spatial() {}

	/**
	 * @param dx,dy,dz pozycja mówiącego względem słuchacza (bloki)
	 * @param yawDeg obrót kamery słuchacza (Minecraft: 0 = południe, +Z)
	 * @param range zasięg głosu w blokach
	 * @param lr wynik: głośność lewego i prawego kanału
	 * @return false, gdy mówiący jest poza zasięgiem
	 */
	public static boolean proximity(double dx, double dy, double dz, float yawDeg, double range, float[] lr) {
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (dist >= range) return false;
		double g = Math.pow(1.0 - dist / range, 1.6);
		double horiz = Math.sqrt(dx * dx + dz * dz);
		double pan = 0;
		double front = 1;
		if (horiz > 0.5) {
			double yaw = Math.toRadians(yawDeg);
			double rightX = -Math.cos(yaw);
			double rightZ = -Math.sin(yaw);
			double fwdX = -Math.sin(yaw);
			double fwdZ = Math.cos(yaw);
			pan = (dx * rightX + dz * rightZ) / horiz;
			front = (dx * fwdX + dz * fwdZ) / horiz;
			// z bliska kierunek słychać słabiej, żeby nie było "w jednym uchu"
			pan *= Math.min(1.0, horiz / 3.0) * 0.85;
		}
		if (front < 0) g *= 1.0 + 0.2 * front; // z tyłu trochę ciszej
		double angle = (pan + 1) * Math.PI / 4;
		lr[0] = (float) (g * Math.cos(angle) * Math.sqrt(2));
		lr[1] = (float) (g * Math.sin(angle) * Math.sqrt(2));
		return true;
	}
}
