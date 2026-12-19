package net.minecraft.client.gui;

/**
 * Treasure Client: shared helpers for the Visuals tab (1.7), such as the colour picker's Rainbow choice.
 * Visual only: nothing here is sent to the server.
 */
public final class TCVisuals {

	private TCVisuals() {
	}

	/**
	 * The Rainbow colour right now, as 0xRRGGBB: a full turn of the colour wheel every
	 * {@code periodMs} milliseconds, bright and a little soft so it never looks harsh.
	 */
	public static int rainbow(long periodMs) {
		float h = (float) (System.currentTimeMillis() % periodMs) / (float) periodMs * 6.0f;
		int i = (int) h;
		float f = h - i, s = 0.8f, v = 1.0f;
		float p = v * (1.0f - s), q = v * (1.0f - s * f), t = v * (1.0f - s * (1.0f - f));
		float r, g, b;
		switch (i % 6) {
		case 0: r = v; g = t; b = p; break;
		case 1: r = q; g = v; b = p; break;
		case 2: r = p; g = v; b = t; break;
		case 3: r = p; g = q; b = v; break;
		case 4: r = t; g = p; b = v; break;
		default: r = v; g = p; b = q; break;
		}
		return ((int) (r * 255.0f) << 16) | ((int) (g * 255.0f) << 8) | (int) (b * 255.0f);
	}
}
