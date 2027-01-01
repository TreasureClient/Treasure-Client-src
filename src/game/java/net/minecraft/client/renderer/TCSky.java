package net.minecraft.client.renderer;

import net.lax1dude.eaglercraft.EaglercraftRandom;
import net.lax1dude.eaglercraft.opengl.EaglercraftGPU;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Treasure Client 1.7: custom skies (picked in a Look), in the Overworld only.
 *
 * <p>Styles: Clear, Golden, Twilight, Midnight, Starry, Galaxy, Aurora. Each one has its own day and night
 * sky: a smooth dome (top, middle and horizon colours) with twinkling stars, a galaxy band, northern
 * lights, the sun or the moon, as the style needs (Starry, Galaxy and Aurora keep a faint version in the
 * day). The fog and the clouds take the sky's colours, so far-away land fades into it. Only how the sky
 * looks changes: light levels and the world's time stay as they are.
 *
 * <p>Time: follow the world (the default: day sky in the day, night sky at night), always day or always
 * night.
 *
 * <p>Cost: one dome of 240 quads, the stars and galaxy as display lists built once, and the aurora's
 * 120 quads. About as much as the vanilla sky.
 */
public final class TCSky {

	private TCSky() {
	}

	public static final int MC = 0, DAY = 1, GOLDEN = 2, DUSK = 3, NIGHT = 4, STARS = 5, GALAXY = 6, AURORA = 7;

	public static int style = MC;
	/** 0 = follow the world's time, 1 = always day, 2 = always night. */
	public static int mode;
	private static boolean cycle;

	public static void reset() {
		style = MC;
		mode = 0;
	}

	/** One tcmods setting; returns false if it isn't one of ours. */
	public static boolean parse(String k, String v) {
		if (k.equals("skyStyle")) {
			switch (v) {
			case "day": style = DAY; break;
			case "golden": case "dream": style = GOLDEN; break;
			case "dusk": style = DUSK; break;
			case "night": style = NIGHT; break;
			case "stars": style = STARS; break;
			case "galaxy": style = GALAXY; break;
			case "aurora": style = AURORA; break;
			default: style = MC; break;
			}
			return true;
		}
		if (k.equals("skyTime")) {
			mode = v.equals("day") ? 1 : v.equals("night") ? 2 : 0;
			return true;
		}
		if (k.equals("skyCycle")) { // older pages
			return true;
		}
		return false;
	}

	/** True when the custom sky is drawn in this world (the Overworld). */
	public static boolean active(World w) {
		return style != MC && w != null && w.provider.isSurfaceWorld() && w.provider.getDimensionType().getId() == 0;
	}

	// ---------------------------------------------------------------- colours of each style

	// day and night colours of each style: top of the sky, the middle (25 degrees up) and the horizon
	private static final int[] TOPD = { 0, 0x2F6FD6, 0x3D5FAE, 0x6C7FD8, 0x1A3FA8, 0x1F4CB8, 0x3A3FB0, 0x2C78B8 };
	private static final int[] MIDD = { 0, 0x6AA5EE, 0xE0956A, 0xC9A7E8, 0x3D73D6, 0x4F86DE, 0x7A7FE0, 0x7EC3E0 };
	private static final int[] HORD = { 0, 0xB9DCFB, 0xFFCF86, 0xFFD3D8, 0x8DB6EE, 0xA6CBF5, 0xC7C4F4, 0xD8F1F4 };
	private static final int[] TOPN = { 0, 0x040A1E, 0x0E1030, 0x1B1F4B, 0x050A1C, 0x04061A, 0x07041A, 0x030B17 };
	private static final int[] MIDN = { 0, 0x0B1838, 0x3A2350, 0x6B3F7D, 0x0D1836, 0x0A1030, 0x120A2E, 0x07182A };
	private static final int[] HORN = { 0, 0x1A2C55, 0x8A4A50, 0xF08A6A, 0x1D2C52, 0x18224A, 0x241A4A, 0x0E2A3A };
	/** Stars, galaxy and aurora in the day and at night (0..1). */
	private static final float[] STARD = { 0, 0, 0, 0, 0.05F, 0.3F, 0.18F, 0 };
	private static final float[] STARN = { 0, 0.75F, 0.45F, 0.35F, 0.6F, 1.0F, 1.0F, 0.7F };
	private static final float[] GALD = { 0, 0, 0, 0, 0, 0, 0.4F, 0 }, GALN = { 0, 0, 0, 0, 0, 0, 1, 0 };
	private static final float[] AURD = { 0, 0, 0, 0, 0, 0, 0, 0.3F }, AURN = { 0, 0, 0, 0, 0, 0, 0, 1 };
	/** The glow around the sun: how strong and its colour, in the day and at night (the sun just set). */
	private static final float[] GLOWD = { 0, 0.28F, 0.75F, 0.45F, 0.2F, 0.25F, 0.3F, 0.3F };
	private static final int[] GLOWDC = { 0, 0xFFFFFF, 0xFFD08A, 0xFFC2D0, 0xFFFFFF, 0xFFFFFF, 0xE0D0FF, 0xE0FFFF };
	private static final float[] GLOWN = { 0, 0, 0.4F, 0.6F, 0, 0, 0, 0 };
	private static final int[] GLOWNC = { 0, 0, 0xFF9A6A, 0xFF9A6A, 0, 0, 0, 0 };
	/** Where the sun (day) and the moon (night) sit when the time is fixed (degrees up; 0 = none). */
	private static final float[] BODYD = { 0, 52, 9, 22, 60, 48, 40, 20 };
	private static final float[] BODYN = { 0, 40, 25, 18, 38, 40, 0, 34 };
	/** Where the glow sits at a fixed night (the sun just under the horizon). */
	private static final float[] GLOWN_EL = { 0, 0, -8, -6, 0, 0, 0, 0 };

	// the colours of this frame (0..1), worked out by update()
	public static float tr, tg, tb, mr, mg, mb, hr, hg, hb;
	private static float stars, galaxy, aurora, day, rain;

	private static float ch(int c, int sh) {
		return (c >> sh & 255) / 255.0F;
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	/** Works out this frame's sky colours (also used for the fog). */
	public static void update(World w, float pt) {
		int s = style;
		cycle = mode == 0;
		float d;
		if (cycle) {
			float h = MathHelper.cos(w.getCelestialAngle(pt) * ((float) Math.PI * 2F));
			d = MathHelper.clamp((h + 0.12F) / 0.36F, 0.0F, 1.0F);
			d = d * d * (3.0F - 2.0F * d);
		} else {
			d = mode == 1 ? 1.0F : 0.0F;
		}
		day = d;
		rain = w.getRainStrength(pt);
		float[] o = TMP;
		mixInto(TOPN[s], TOPD[s], d, o);
		tr = o[0]; tg = o[1]; tb = o[2];
		mixInto(MIDN[s], MIDD[s], d, o);
		mr = o[0]; mg = o[1]; mb = o[2];
		mixInto(HORN[s], HORD[s], d, o);
		hr = o[0]; hg = o[1]; hb = o[2];
		float clear = 1.0F - rain;
		stars = lerp(STARN[s], STARD[s], d) * clear;
		galaxy = lerp(GALN[s], GALD[s], d) * clear;
		aurora = lerp(AURN[s], AURD[s], d) * clear;
	}

	private static final float[] TMP = new float[3];

	/** Mixes two RGB colours into o, greyed and darkened by rain. */
	private static void mixInto(int a, int b, float t, float[] o) {
		float r = lerp(ch(a, 16), ch(b, 16), t), g = lerp(ch(a, 8), ch(b, 8), t), bl = lerp(ch(a, 0), ch(b, 0), t);
		if (rain > 0) {
			float y = (r * 0.3F + g * 0.59F + bl * 0.11F) * 0.72F, k = rain * 0.75F;
			r = lerp(r, y, k);
			g = lerp(g, y, k);
			bl = lerp(bl, y * 1.05F, k);
		}
		o[0] = r;
		o[1] = g;
		o[2] = bl;
	}

	/** The clouds' colour in this sky (c = the vanilla colour, changed in place). */
	public static void cloudColour(float[] c) {
		float dr = lerp(1.0F, hr, 0.22F), dg = lerp(1.0F, hg, 0.22F), db = lerp(1.0F, hb, 0.22F);
		float nr = Math.min(1.0F, mr * 1.7F + 0.07F), ng = Math.min(1.0F, mg * 1.7F + 0.07F), nb = Math.min(1.0F, mb * 1.7F + 0.1F);
		float k = day;
		float y = 1.0F - rain * 0.45F;
		c[0] = lerp(nr, dr, k) * y;
		c[1] = lerp(ng, dg, k) * y;
		c[2] = lerp(nb, db, k) * y;
	}

	// ---------------------------------------------------------------- drawing

	private static final float R = 90.0F;
	private static final float[] EL = { -90, -30, -8, 0, 6, 14, 25, 40, 62, 90 };
	private static final int SLICES = 24;
	private static float[] cosA, sinA;
	private static final float[] RR = new float[EL.length], RG = new float[EL.length], RB = new float[EL.length];

	/** Draws the sky (called by RenderGlobal.renderSky instead of the vanilla sky). */
	public static void render(RenderGlobal rg, World w, float pt, boolean late) {
		update(w, pt);
		float t = (Minecraft.getSystemTime() % 3600000L) / 1000.0F;
		GlStateManager.disableTexture2D();
		GlStateManager.disableFog();
		GlStateManager.disableAlpha();
		GlStateManager.disableCull();
		GlStateManager.depthMask(false);
		if (!late) {
			GlStateManager.disableDepth();
		}
		GlStateManager.shadeModel(7425);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.disableBlend();
		dome();

		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		float clear = 1.0F - rain;

		// a soft glow around the sun (strong at golden hour and twilight), following the time or fixed
		int s = style;
		float ga = cycle ? GLOWD[s] * day + GLOWN[s] * (1.0F - day) : mode == 1 ? GLOWD[s] : GLOWN[s];
		int gc = (cycle ? day >= 0.5F : mode == 1) ? GLOWDC[s] : GLOWNC[s];
		if (gc == 0) gc = GLOWDC[s];
		if (ga > 0.01F && clear > 0) {
			GlStateManager.pushMatrix();
			GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
			if (cycle) {
				GlStateManager.rotate(w.getCelestialAngle(pt) * 360.0F, 1.0F, 0.0F, 0.0F);
			} else {
				GlStateManager.rotate(90.0F - (mode == 1 ? BODYD[s] : GLOWN_EL[s]), 1.0F, 0.0F, 0.0F);
			}
			glow(gc, ga * clear, s == 1 || mode == 1 && s >= 4 ? 24.0F : 40.0F, true);
			GlStateManager.popMatrix();
		}
		boolean sunUp = mode == 1;

		// additive: stars, galaxy, aurora, sun and moon
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		if (stars > 0.01F && TCExtra.stars) {
			GlStateManager.pushMatrix();
			skyTurn(w, pt, t);
			drawStars(t);
			if (galaxy > 0.01F) {
				drawGalaxy();
			}
			GlStateManager.popMatrix();
		}
		if (aurora > 0.01F) {
			drawAurora(t);
		}
		GlStateManager.enableTexture2D();
		GlStateManager.pushMatrix();
		GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
		if (cycle) {
			GlStateManager.rotate(w.getCelestialAngle(pt) * 360.0F, 1.0F, 0.0F, 0.0F);
			GlStateManager.color(1.0F, 1.0F, 1.0F, clear);
			rg.tcSunMoon(true, true, 1.0F);
		} else {
			float e = sunUp ? BODYD[s] : BODYN[s];
			if (e > 0) {
				GlStateManager.rotate(sunUp ? 90.0F - e : 270.0F - e, 1.0F, 0.0F, 0.0F);
				GlStateManager.color(1.0F, 1.0F, 1.0F, clear * (!sunUp && s == DUSK ? 0.7F : 1.0F));
				rg.tcSunMoon(sunUp, !sunUp, sunUp && s == GOLDEN ? 1.45F : 1.0F);
			}
		}
		GlStateManager.popMatrix();

		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		GlStateManager.disableBlend();
		GlStateManager.enableAlpha();
		GlStateManager.enableCull();
		GlStateManager.shadeModel(7424);
		GlStateManager.enableTexture2D();
		GlStateManager.enableFog();
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
	}

	/** The stars turn with the world's time, or very slowly when the sky is fixed. */
	private static void skyTurn(World w, float pt, float t) {
		if (cycle) {
			GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
			GlStateManager.rotate(w.getCelestialAngle(pt) * 360.0F, 1.0F, 0.0F, 0.0F);
		} else {
			GlStateManager.rotate(-28.0F, 1.0F, 0.0F, 0.0F);
			GlStateManager.rotate((t * 0.15F) % 360.0F, 0.0F, 1.0F, 0.0F);
		}
	}

	/** The sky colour at an elevation (degrees). */
	private static void colourAt(float e, int i) {
		float r, g, b;
		if (e <= 0) {
			float k = Math.min(1.0F, -e / 30.0F);
			k = k * k * (3 - 2 * k);
			r = hr * (1 - 0.45F * k);
			g = hg * (1 - 0.45F * k);
			b = hb * (1 - 0.45F * k);
		} else if (e <= 25) {
			float k = e / 25.0F;
			k = k * k * (3 - 2 * k);
			r = lerp(hr, mr, k);
			g = lerp(hg, mg, k);
			b = lerp(hb, mb, k);
		} else {
			float k = (float) Math.pow((e - 25) / 65.0F, 0.8D);
			r = lerp(mr, tr, k);
			g = lerp(mg, tg, k);
			b = lerp(mb, tb, k);
		}
		RR[i] = r;
		RG[i] = g;
		RB[i] = b;
	}

	private static void dome() {
		if (cosA == null) {
			cosA = new float[SLICES + 1];
			sinA = new float[SLICES + 1];
			for (int j = 0; j <= SLICES; ++j) {
				double a = j * Math.PI * 2.0D / SLICES;
				cosA[j] = (float) Math.cos(a);
				sinA[j] = (float) Math.sin(a);
			}
		}
		for (int i = 0; i < EL.length; ++i) {
			colourAt(EL[i], i);
		}
		Tessellator tes = Tessellator.getInstance();
		WorldRenderer wr = tes.getBuffer();
		wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
		for (int i = 0; i + 1 < EL.length; ++i) {
			double e0 = Math.toRadians(EL[i]), e1 = Math.toRadians(EL[i + 1]);
			float c0 = (float) Math.cos(e0) * R, y0 = (float) Math.sin(e0) * R;
			float c1 = (float) Math.cos(e1) * R, y1 = (float) Math.sin(e1) * R;
			for (int j = 0; j < SLICES; ++j) {
				wr.pos(cosA[j] * c0, y0, sinA[j] * c0).color(RR[i], RG[i], RB[i], 1.0F).endVertex();
				wr.pos(cosA[j + 1] * c0, y0, sinA[j + 1] * c0).color(RR[i], RG[i], RB[i], 1.0F).endVertex();
				wr.pos(cosA[j + 1] * c1, y1, sinA[j + 1] * c1).color(RR[i + 1], RG[i + 1], RB[i + 1], 1.0F).endVertex();
				wr.pos(cosA[j] * c1, y1, sinA[j] * c1).color(RR[i + 1], RG[i + 1], RB[i + 1], 1.0F).endVertex();
			}
		}
		tes.draw();
	}

	/** A soft round glow around the sun's place (the +Y direction of the current frame), or the moon's (-Y). */
	private static void glow(int c, float a, float radiusDeg, boolean up) {
		float r = ch(c, 16), g = ch(c, 8), b = ch(c, 0), s = up ? 1.0F : -1.0F;
		Tessellator tes = Tessellator.getInstance();
		WorldRenderer wr = tes.getBuffer();
		wr.begin(6, DefaultVertexFormats.POSITION_COLOR);
		wr.pos(0.0D, s * R * 0.98F, 0.0D).color(r, g, b, a).endVertex();
		double rad = Math.toRadians(radiusDeg);
		float ry = (float) Math.cos(rad) * R * 0.98F * s, rx = (float) Math.sin(rad) * R * 0.98F;
		for (int j = 0; j <= 20; ++j) {
			double q = j * Math.PI * 2.0D / 20;
			wr.pos(Math.cos(q) * rx, ry, Math.sin(q) * rx).color(r, g, b, 0.0F).endVertex();
		}
		tes.draw();
	}

	// ---------------------------------------------------------------- stars

	private static final int GROUPS = 6;
	private static int[] starLists;

	private static void drawStars(float t) {
		if (starLists == null) {
			buildStars();
		}
		float a = stars * 2.2F;
		for (int g = 0; g < GROUPS; ++g) {
			int tier = g >> 1;
			float ta = MathHelper.clamp(a - tier * (tier == 1 ? 0.8F : 0.7F), 0.0F, 1.0F);
			if (ta <= 0.01F) continue;
			float tw = 0.72F + 0.28F * MathHelper.sin(t * (1.3F + 0.37F * g) + g * 1.7F); // twinkle
			GlStateManager.color(1.0F, 1.0F, 1.0F, ta * tw);
			GlStateManager.callList(starLists[g]);
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void buildStars() {
		starLists = new int[GROUPS];
		EaglercraftRandom rnd = new EaglercraftRandom(77311L);
		Tessellator tes = Tessellator.getInstance();
		WorldRenderer wr = tes.getBuffer();
		for (int g = 0; g < GROUPS; ++g) {
			int tier = g >> 1;
			starLists[g] = GLAllocation.generateDisplayLists();
			EaglercraftGPU.glNewList(starLists[g], 4864);
			wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
			for (int i = 0; i < 420; ++i) {
				double x = rnd.nextFloat() * 2 - 1, y = rnd.nextFloat() * 2 - 1, z = rnd.nextFloat() * 2 - 1;
				double l = x * x + y * y + z * z;
				if (l >= 1.0D || l <= 0.01D) continue;
				l = 1.0D / Math.sqrt(l);
				x *= l;
				y *= l;
				z *= l;
				double size = (tier == 0 ? 0.24D : tier == 1 ? 0.18D : 0.13D) + rnd.nextFloat() * 0.1D;
				if (tier == 0 && rnd.nextInt(18) == 0) size += 0.22D; // a few bright ones
				float bright = tier == 0 ? 1.0F : tier == 1 ? 0.8F : 0.6F;
				int k = rnd.nextInt(20);
				float r = bright, gg = bright, b = bright; // most are white, some blue, some warm
				if (k < 3) { r *= 0.78F; gg *= 0.86F; }
				else if (k < 6) { gg *= 0.88F; b *= 0.72F; }
				star(wr, x, y, z, size, rnd.nextDouble() * Math.PI * 2.0D, r, gg, b);
			}
			tes.draw();
			EaglercraftGPU.glEndList();
		}
	}

	/** One star quad facing the middle (the vanilla way of placing them). */
	private static void star(WorldRenderer wr, double d0, double d1, double d2, double size, double spin, float r,
			float g, float b) {
		double px = d0 * 85.0D, py = d1 * 85.0D, pz = d2 * 85.0D;
		double a8 = Math.atan2(d0, d2), s9 = Math.sin(a8), c10 = Math.cos(a8);
		double a11 = Math.atan2(Math.sqrt(d0 * d0 + d2 * d2), d1), s12 = Math.sin(a11), c13 = Math.cos(a11);
		double s15 = Math.sin(spin), c16 = Math.cos(spin);
		for (int j = 0; j < 4; ++j) {
			double d18 = ((j & 2) - 1) * size, d19 = ((j + 1 & 2) - 1) * size;
			double d21 = d18 * c16 - d19 * s15, d22 = d19 * c16 + d18 * s15;
			double d23 = d21 * s12, d24 = -d21 * c13;
			double d25 = d24 * s9 - d22 * c10, d26 = d22 * s9 + d24 * c10;
			wr.pos(px + d25, py + d23, pz + d26).color(r, g, b, 1.0F).endVertex();
		}
	}

	// ---------------------------------------------------------------- galaxy

	private static DynamicTexture galTex;
	private static ResourceLocation galLoc;
	private static int galList = -1;

	private static void drawGalaxy() {
		if (galTex == null) {
			buildGalaxy();
		}
		GlStateManager.enableTexture2D();
		Minecraft.getMinecraft().getTextureManager().bindTexture(galLoc);
		GlStateManager.color(1.0F, 1.0F, 1.0F, galaxy);
		GlStateManager.callList(galList);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.disableTexture2D();
	}

	// value noise that wraps every p cells across (so the band joins up all the way round)
	private static float lat(int x, int y, int p) {
		x = ((x % p) + p) % p;
		int h = x * 374761393 + y * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0F;
	}

	private static float noise(float x, float y, int p) {
		int x0 = MathHelper.floor(x), y0 = MathHelper.floor(y);
		float fx = x - x0, fy = y - y0;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		float a = lat(x0, y0, p), b = lat(x0 + 1, y0, p), c = lat(x0, y0 + 1, p), d = lat(x0 + 1, y0 + 1, p);
		return lerp(lerp(a, b, fx), lerp(c, d, fx), fy);
	}

	private static float fbm(float x, float y, int p) {
		float s = 0, amp = 0.5F;
		for (int o = 0; o < 4; ++o) {
			s += noise(x, y, p) * amp;
			x *= 2;
			y *= 2;
			p *= 2;
			amp *= 0.5F;
		}
		return s;
	}

	private static void buildGalaxy() {
		int w = 256, h = 64;
		galTex = new DynamicTexture(w, h);
		int[] px = galTex.getTextureData();
		EaglercraftRandom rnd = new EaglercraftRandom(5150L);
		for (int y = 0; y < h; ++y) {
			float v = (y + 0.5F) / h * 2 - 1; // -1..1 across the band
			for (int x = 0; x < w; ++x) {
				float u = x * 8.0F / w;
				float n = fbm(u, y * 8.0F / w, 8);
				float core = (float) Math.exp(-v * v * 5.5F);
				float lane = 1.0F - 0.65F * (float) Math.exp(-Math.pow((v - 0.08F * (noise(u * 0.5F, 3, 4) - 0.5F)) * 9.0F, 2));
				float i = core * (0.35F + 0.9F * n) * lane;
				float hue = noise(u * 0.35F, 7, 3); // purple, pink and blue along the band
				float r = lerp(0.48F, 1.0F, hue) * 0.9F, g = lerp(0.36F, 0.44F, hue), b = lerp(1.0F, 0.72F, hue);
				float white = core * core * 0.35F; // a pale glow in the middle
				r = lerp(r, 1.0F, white);
				g = lerp(g, 0.95F, white);
				b = lerp(b, 1.0F, white);
				float al = Math.min(1.0F, i * 0.85F);
				px[y * w + x] = Math.round(al * 255) << 24 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8
						| Math.round(b * 255);
			}
		}
		for (int k = 0; k < 900; ++k) { // the many tiny stars of the band
			int x = rnd.nextInt(w), y = MathHelper.clamp((int) (h / 2 + rnd.nextGaussian() * h * 0.17D), 0, h - 1);
			int a = 150 + rnd.nextInt(105);
			px[y * w + x] = a << 24 | 0xF4F0FF;
		}
		net.lax1dude.eaglercraft.opengl.ImageData.swapRB(px); // ARGB to this engine's order (red and blue the other way round)
		galTex.updateDynamicTexture();
		galLoc = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("tc_sky_galaxy", galTex);
		Minecraft.getMinecraft().getTextureManager().bindTexture(galLoc);
		EaglercraftGPU.glTexParameteri(3553, 10241, 9729); // smooth, not blocky
		EaglercraftGPU.glTexParameteri(3553, 10240, 9729);

		// the band: a great circle tilted across the sky, 14 degrees wide each side
		galList = GLAllocation.generateDisplayLists();
		EaglercraftGPU.glNewList(galList, 4864);
		Tessellator tes = Tessellator.getInstance();
		WorldRenderer wr = tes.getBuffer();
		wr.begin(7, DefaultVertexFormats.POSITION_TEX);
		int seg = 72;
		double tilt = Math.toRadians(62), wid = Math.tan(Math.toRadians(14));
		double ct = Math.cos(tilt), st = Math.sin(tilt);
		for (int j = 0; j < seg; ++j) {
			for (int q = 0; q < 4; ++q) {
				int jj = j + (q == 1 || q == 2 ? 1 : 0);
				double side = q < 2 ? -1 : 1;
				double p = jj * Math.PI * 2.0D / seg;
				// a point on the circle (in the x-z plane), tipped over by the tilt
				double cx = Math.cos(p), cz = Math.sin(p);
				double x = cx, y = -cz * st + side * wid * ct, z = cz * ct + side * wid * st;
				double l = 82.0D / Math.sqrt(x * x + y * y + z * z);
				wr.pos(x * l, y * l, z * l).tex(jj / (double) seg, side < 0 ? 0.0D : 1.0D).endVertex();
			}
		}
		tes.draw();
		EaglercraftGPU.glEndList();
	}

	// ---------------------------------------------------------------- aurora

	private static void drawAurora(float t) {
		Tessellator tes = Tessellator.getInstance();
		WorldRenderer wr = tes.getBuffer();
		wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
		int seg = 40;
		for (int r = 0; r < 3; ++r) {
			float a0 = -60 + r * 70, span = 110, base = 9 + r * 3, hgt = 20 - r * 3;
			for (int k = 0; k < seg; ++k) {
				for (int q = 0; q < 4; ++q) {
					int kk = k + (q == 1 || q == 2 ? 1 : 0);
					boolean top = q >= 2;
					float az = a0 + span * kk / seg + 3.0F * MathHelper.sin(t * 0.4F + kk * 0.2F + r * 2.0F);
					float el = base + 2.0F * MathHelper.sin(t * 0.6F + kk * 0.35F + r) + (top ? hgt : 0);
					float fade = MathHelper.sin((float) Math.PI * kk / seg);
					float al = aurora * fade * (0.75F + 0.25F * MathHelper.sin(t * 1.1F + kk * 0.5F + r));
					double ea = Math.toRadians(el), aa = Math.toRadians(az);
					float c = (float) Math.cos(ea) * 84.0F;
					float x = (float) Math.cos(aa) * c, y = (float) Math.sin(ea) * 84.0F, z = (float) Math.sin(aa) * c;
					if (top) {
						wr.pos(x, y, z).color(0.55F, 0.42F, 1.0F, 0.0F).endVertex();
					} else {
						wr.pos(x, y, z).color(0.36F, 1.0F, 0.68F, al * 0.5F).endVertex();
					}
				}
			}
		}
		tes.draw();
	}
}
