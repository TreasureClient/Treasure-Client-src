package net.minecraft.client.renderer.entity;

/**
 * Treasure Client: official keyframe animations of modern mobs, read from the Minecraft 26.3
 * client by tools/viamobs (do not edit by hand; run gen.py again). Played by {@link TCViaAnim}.
 *
 * data(): length in seconds, looping (1/0), channel count, then per channel: target
 * (0 position, 1 rotation, 2 scale), key count, then per key: time, interpolation
 * (0 linear, 1 smooth), value before xyz, value after xyz. bones() names each channel's part.
 */
final class TCViaAnimData {

	private TCViaAnimData() {
	}

	static final int BREEZE_IDLE = 0, BREEZE_SHOOT = 1, BREEZE_JUMP = 2, BREEZE_INHALE = 3, BREEZE_SLIDE = 4, BREEZE_SLIDE_BACK = 5, COUNT = 6;

	static String[] bones(int a) {
		switch (a) {
		case 0: return new String[] { "head", "wind_top", "rods", "rods", "wind_mid" };
		case 1: return new String[] { "head", "head", "wind_top", "wind_top", "rods", "wind_bottom", "body", "body", "wind_mid", "wind_mid" };
		case 2: return new String[] { "head", "wind_top", "wind_top", "rods", "wind_bottom", "wind_bottom", "wind_mid", "wind_mid", "body", "wind_body" };
		case 3: return new String[] { "head", "wind_top", "wind_top", "rods", "wind_bottom", "wind_bottom", "wind_mid", "wind_mid", "body", "wind_body" };
		case 4: return new String[] { "wind_top", "wind_mid", "body" };
		case 5: return new String[] { "wind_top", "wind_mid", "body" };
		default: return null;
		}
	}

	static float[] data(int a) {
		switch (a) {
		case 0: return new float[] { 2F, 1F, 5F, 0F, 3F, 0F, 1F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 1F, 0F, -1F, 0F, 0F, -1F, 0F, 2F, 1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 6F, 0F, 0F, 0.5F, 0F, 0F, 0.5F, 0F, 0F, 0.25F, 0F, 0.5F, 0F, -0.5F, 0.5F, 0F, -0.5F, 0.75F, 0F, -0.5F, 0F, -0.5F, -0.5F, 0F, -0.5F, 1.25F, 0F, -0.5F, 0F, 0.5F, -0.5F, 0F, 0.5F, 1.75F, 0F, 0.5F, 0F, 0.5F, 0.5F, 0F, 0.5F, 2F, 0F, 0.5F, 0F, 0F, 0.5F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 2F, 0F, 0F, 18.849556F, 0F, 0F, 18.849556F, 0F, 0F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 5F, 0F, 0F, 0.5F, 0F, -0.5F, 0.5F, 0F, -0.5F, 0.5F, 0F, -0.5F, 0F, -0.5F, -0.5F, 0F, -0.5F, 1F, 0F, -0.5F, 0F, 0.5F, -0.5F, 0F, 0.5F, 1.5F, 0F, 0.5F, 0F, 0.5F, 0.5F, 0F, 0.5F, 2F, 0F, 0.5F, 0F, -0.5F, 0.5F, 0F, -0.5F };
		case 1: return new float[] { 1.125F, 0F, 10F, 1F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, -0.218166F, 0F, 0F, -0.218166F, 0F, 0F, 0.75F, 0F, -0.218166F, 0F, 0F, -0.218166F, 0F, 0F, 0.9167F, 0F, 0.087266F, 0F, 0F, 0.087266F, 0F, 0F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0F, 2F, 0F, 0F, 2F, 0F, 0.7917F, 0F, 0F, 1F, 2F, 0F, 1F, 2F, 0.9583F, 0F, 0F, 1F, 0F, 0F, 1F, 0F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0.261799F, 0F, 0F, 0.261799F, 0F, 0F, 0.75F, 0F, 0.261799F, 0F, 0F, 0.261799F, 0F, 0F, 0.9167F, 0F, -0.174533F, 0F, 0F, -0.174533F, 0F, 0F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0F, 0F, 3F, 0F, 0F, 3F, 0.8333F, 0F, 0F, 0F, 4F, 0F, 0F, 4F, 0.9583F, 0F, 0F, 0F, -2F, 0F, 0F, -2F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 0F, 0F, 6.283186F, 0F, 0F, 6.283186F, 0F, 1F, 1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0.218166F, 0F, 0F, 0.218166F, 0F, 0F, 0.75F, 0F, 0.218166F, 0F, 0F, 0.218166F, 0F, 0F, 0.9167F, 0F, -0.043633F, 0F, 0F, -0.043633F, 0F, 0F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0F, -3F, 5F, 0F, -3F, 5F, 0.8333F, 0F, 0F, -3F, 6F, 0F, -3F, 6F, 0.9583F, 0F, 0F, -3F, -1F, 0F, -3F, -1F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0.218166F, 0F, 0F, 0.218166F, 0F, 0F, 0.75F, 0F, 0.218166F, 0F, 0F, 0.218166F, 0F, 0F, 0.9167F, 0F, -0.174533F, 0F, 0F, -0.174533F, 0F, 0F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.25F, 0F, 0F, 0F, 5F, 0F, 0F, 5F, 0.75F, 0F, 0F, 0F, 6F, 0F, 0F, 6F, 0.9167F, 0F, 0F, 0F, -2F, 0F, 0F, -2F, 1.125F, 0F, 0F, 0F, 0F, 0F, 0F, 0F };
		case 2: return new float[] { 0.5F, 0F, 10F, 1F, 3F, 0F, 0F, 0.392699F, 0F, 0F, 0.392699F, 0F, 0F, 0.2083F, 0F, -0.335976F, 0F, 0F, -0.335976F, 0F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 1.570796F, 0F, 0F, 1.570796F, 0F, 0F, 3F, 0F, 0F, 0F, 5F, 0F, 0F, 5F, 0F, 0.125F, 0F, 0F, -2F, 0F, 0F, -2F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 6.283186F, 0F, 0F, 6.283186F, 0F, 1F, 2F, 0F, 0F, 0F, 1.570796F, 0F, 0F, 1.570796F, 0F, 0.5F, 0F, 0F, 6.283186F, 0F, 0F, 6.283186F, 0F, 2F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.125F, 0F, 0F, 0.1F, 0F, 0F, 0.1F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 3.141593F, 0F, 0F, 3.141593F, 0F, 0F, 3F, 0F, 0F, 0F, 6F, 0F, 0F, 6F, 0F, 0.125F, 0F, 0F, -2F, 0F, 0F, -2F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 3F, 0F, 0F, 0F, 10F, 0F, 0F, 10F, 0F, 0.125F, 0F, 0F, -11F, 0F, 0F, -11F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 2F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.125F, 0F, 0F, 0.3F, 0F, 0F, 0.3F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F };
		case 3: return new float[] { 2F, 0F, 10F, 1F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0.392699F, 0F, 0F, 0.392699F, 0F, 0F, 0.625F, 0F, 0.392699F, 0F, 0F, 0.392699F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 5F, 0F, 0F, 5F, 0F, 0.625F, 0F, 0F, 5F, 0F, 0F, 5F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.625F, 0F, 0F, 6.283186F, 0F, 0F, 6.283186F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.625F, 0F, 0F, 1.570796F, 0F, 0F, 1.570796F, 0F, 2F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 6F, 0F, 0F, 6F, 0F, 0.625F, 0F, 0F, 6F, 0F, 0F, 6F, 0F, 0F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 10F, 0F, 0F, 10F, 0F, 0.625F, 0F, 0F, 10F, 0F, 0F, 10F, 0F, 2F, 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.5F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.625F, 0F, 0F, 0F, 0F, 0F, 0F, 0F };
		case 4: return new float[] { 0.2F, 0F, 3F, 0F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.2F, 0F, 0F, 0F, -2F, 0F, 0F, -2F, 0F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.2F, 0F, 0F, 0F, -3F, 0F, 0F, -3F, 0F, 2F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0.2F, 0F, 0F, 0F, -6F, 0F, 0F, -6F };
		case 5: return new float[] { 0.1F, 0F, 3F, 0F, 2F, 0F, 0F, 0F, 0F, -2F, 0F, 0F, -2F, 0.1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 2F, 0F, 0F, 0F, 0F, -3F, 0F, 0F, -3F, 0.1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 2F, 0F, 0F, 0F, 0F, -6F, 0F, 0F, -6F, 0.1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F };
		default: return null;
		}
	}
}
