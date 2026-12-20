package net.minecraft.client.renderer.entity;

/**
 * Treasure Client (ViaAnimations): plays one official keyframe animation from
 * {@link TCViaAnimData} on a {@link TCViaModel}, the same way modern Minecraft does
 * (KeyframeAnimation): find the two keys around the time, blend them (straight or smooth),
 * and add the result to the part's pose. Built once per animation, no work per frame
 * beyond the keys of the parts it moves.
 */
final class TCViaAnim {

	private static TCViaAnim[] cache;

	final float length;
	final boolean looping;
	private final String[] bones;
	private final int[] target;
	private final float[][] keys; // per channel: 8 floats per key

	private TCViaAnim(int id) {
		String[] b = TCViaAnimData.bones(id);
		float[] d = TCViaAnimData.data(id);
		length = d[0];
		looping = d[1] != 0.0F;
		int n = (int) d[2], p = 3;
		bones = b;
		target = new int[n];
		keys = new float[n][];
		for (int c = 0; c < n; ++c) {
			target[c] = (int) d[p++];
			int k = (int) d[p++];
			keys[c] = new float[k * 8];
			System.arraycopy(d, p, keys[c], 0, k * 8);
			p += k * 8;
		}
	}

	static TCViaAnim get(int id) {
		if (cache == null) cache = new TCViaAnim[TCViaAnimData.COUNT];
		TCViaAnim a = cache[id];
		if (a == null) cache[id] = a = new TCViaAnim(id);
		return a;
	}

	private static float catmull(float a, float p0, float p1, float p2, float p3) {
		return 0.5F * (2.0F * p1 + (p2 - p0) * a + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * a * a
				+ (3.0F * p1 - p0 - 3.0F * p2 + p3) * a * a * a);
	}

	/** Adds the pose at this many seconds since the animation started. */
	void apply(TCViaModel m, float seconds) {
		float t = looping ? seconds % length : seconds;
		for (int c = 0; c < bones.length; ++c) {
			int part = m.partIndex(bones[c]);
			if (part < 0) continue;
			float[] k = keys[c];
			int n = k.length / 8, first = n;
			for (int i = 0; i < n; ++i) {
				if (t <= k[i * 8]) {
					first = i;
					break;
				}
			}
			int prev = Math.max(0, first - 1), next = Math.min(n - 1, prev + 1);
			float a = 0.0F;
			if (next != prev) {
				a = (t - k[prev * 8]) / (k[next * 8] - k[prev * 8]);
				a = a < 0.0F ? 0.0F : (a > 1.0F ? 1.0F : a);
			}
			int pp = prev * 8, nn = next * 8;
			float x, y, z;
			if (k[nn + 1] == 0.0F) { // straight: from the earlier key's "after" to the later key's "before"
				x = k[pp + 5] + (k[nn + 2] - k[pp + 5]) * a;
				y = k[pp + 6] + (k[nn + 3] - k[pp + 6]) * a;
				z = k[pp + 7] + (k[nn + 4] - k[pp + 7]) * a;
			} else { // smooth, through the keys either side
				int p0 = Math.max(0, prev - 1) * 8, p3 = Math.min(n - 1, next + 1) * 8;
				x = catmull(a, k[p0 + 5], k[pp + 5], k[nn + 5], k[p3 + 5]);
				y = catmull(a, k[p0 + 6], k[pp + 6], k[nn + 6], k[p3 + 6]);
				z = catmull(a, k[p0 + 7], k[pp + 7], k[nn + 7], k[p3 + 7]);
			}
			m.offset(part, target[c], x, y, z);
		}
	}
}
