package net.minecraft.client.gui;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * Treasure Client 1.7: custom hotbars and health and hunger bars (picked in a Look).
 *
 * Each style comes as a pair with the same name (a Glass hotbar and Glass health bars...), and the
 * two can be mixed. Everything is drawn with plain coloured shapes, inside the cached HUD layers
 * (the hotbar layer is drawn again only when your hotbar changes, the live layer only when your
 * health, food, armor or XP change), so the styles cost nothing per frame.
 *
 * Sizes are in GUI units like the rest of the HUD; thin lines and the rounded corners follow real
 * screen pixels, so they stay sharp at every GUI scale.
 */
public final class TCHudStyles {

	private TCHudStyles() {
	}

	public static final int MC = 0, GLASS = 1, CLEAN = 2, NEON = 3, TILES = 4, BUBBLE = 5, RETRO = 6, FADE = 7;

	/** Hotbar style and colour (RGB). */
	public static int hb = MC, hbCol = 0xFFD76B;
	/** Health and hunger style, and their colours (RGB). */
	public static int hh = MC, hpCol = 0xE5383B, foodCol = 0xD08A3A;
	/** Numbers next to the bars (custom styles only). */
	public static boolean nums = true;

	private static final int GOLD = 0xFFD23F, POISON = 0x8DB23A, WITHER = 0x45454A, HUNGER = 0x7E9C3A;
	private static final int ARMOR = 0xC9D5E2, AIR = 0x6CC9FF, XP = 0x8EE04A;

	public static void reset() {
		hb = MC; hbCol = 0xFFD76B;
		hh = MC; hpCol = 0xE5383B; foodCol = 0xD08A3A;
		nums = true;
	}

	private static int style(String v) {
		switch (v) {
		case "glass": return GLASS;
		case "clean": return CLEAN;
		case "neon": return NEON;
		case "tiles": return TILES;
		case "bubble": return BUBBLE;
		case "retro": return RETRO;
		case "fade": return FADE;
		default: return MC;
		}
	}

	private static int hex(String v, int def) {
		try {
			return Integer.parseInt(v, 16) & 0xFFFFFF;
		} catch (Throwable t) {
			return def;
		}
	}

	/** One tcmods setting; returns false if it isn't one of ours. */
	public static boolean parse(String k, String v) {
		switch (k) {
		case "hbStyle": hb = style(v); break;
		case "hbColor": hbCol = hex(v, 0xFFD76B); break;
		case "hhStyle": hh = style(v); break;
		case "hhHp": hpCol = hex(v, 0xE5383B); break;
		case "hhFood": foodCol = hex(v, 0xD08A3A); break;
		case "hhNums": nums = v.equals("1"); break;
		default: return false;
		}
		TCHudCache.invalidate();
		return true;
	}

	// ---------------------------------------------------------------- colours

	private static int argb(int rgb, int a) {
		return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
	}

	private static int mix(int a, int b, double f) {
		int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
		int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
		return ((int) (aa + (ba - aa) * f + 0.5) << 24) | ((int) (ar + (br - ar) * f + 0.5) << 16)
				| ((int) (ag + (bg - ag) * f + 0.5) << 8) | (int) (ab + (bb - ab) * f + 0.5);
	}

	/** Lighter (f > 0, towards white) or darker (f < 0, towards black), same alpha. */
	private static int shade(int c, double f) {
		int a = c & 0xFF000000;
		return a | (mix(c | 0xFF000000, f < 0 ? 0xFF000000 : 0xFFFFFFFF, Math.abs(f)) & 0xFFFFFF);
	}

	// ---------------------------------------------------------------- shapes

	private static WorldRenderer wr;
	private static boolean open;
	private static double z, step = 0.5, thin = 0.5;
	private static double clipL = -1e9, clipR = 1e9;

	private static void begin(int scale, double zz) {
		scale = Math.max(1, scale);
		step = Math.max(0.25, 1.0 / scale);
		thin = scale >= 2 ? Math.max(1, Math.round(scale / 2.0f)) / (double) scale : 1.0;
		z = zz;
		clipL = -1e9;
		clipR = 1e9;
		GlStateManager.disableTexture2D();
		GlStateManager.enableBlend();
		GlStateManager.disableAlpha(); // soft glows are mostly very see-through: don't let the alpha test drop them
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		GlStateManager.shadeModel(RealOpenGLEnums.GL_SMOOTH);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		wr = Tessellator.getInstance().getBuffer();
		wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
		open = true;
	}

	private static void end() {
		if (open) {
			Tessellator.getInstance().draw();
			open = false;
		}
		GlStateManager.shadeModel(RealOpenGLEnums.GL_FLAT);
		GlStateManager.enableAlpha();
		GlStateManager.enableTexture2D();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void v(double x, double y, int c) {
		wr.pos(x, y, z).color(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24).endVertex();
	}

	/** A box with a colour at each corner (top-left, top-right, bottom-right, bottom-left), cut to the clip. */
	private static void quad(double x0, double y0, double x1, double y1, int tl, int tr, int br, int bl) {
		if (x1 <= x0 || y1 <= y0) {
			return;
		}
		if (x0 < clipL) {
			if (x1 <= clipL) return;
			double f = (clipL - x0) / (x1 - x0);
			tl = mix(tl, tr, f);
			bl = mix(bl, br, f);
			x0 = clipL;
		}
		if (x1 > clipR) {
			if (x0 >= clipR) return;
			double f = (x1 - clipR) / (x1 - x0);
			tr = mix(tr, tl, f);
			br = mix(br, bl, f);
			x1 = clipR;
		}
		if ((tl | tr | br | bl) >>> 24 == 0) {
			return;
		}
		v(x0, y1, bl);
		v(x1, y1, br);
		v(x1, y0, tr);
		v(x0, y0, tl);
	}

	private static void rect(double x0, double y0, double x1, double y1, int c) {
		quad(x0, y0, x1, y1, c, c, c, c);
	}

	private static double inset(double r, double d) {
		double k = r - d;
		return r - Math.sqrt(Math.max(0.0, r * r - k * k));
	}

	// colours of the box being filled, for the rows of a rounded shape
	private static double bx0, by0, bx1, by1;
	private static int ctl, ctr, cbr, cbl;

	private static int at(double x, double y) {
		double fx = bx1 > bx0 ? Math.max(0, Math.min(1, (x - bx0) / (bx1 - bx0))) : 0;
		double fy = by1 > by0 ? Math.max(0, Math.min(1, (y - by0) / (by1 - by0))) : 0;
		return mix(mix(ctl, ctr, fx), mix(cbl, cbr, fx), fy);
	}

	private static void part(double x0, double y0, double x1, double y1) {
		quad(x0, y0, x1, y1, at(x0, y0), at(x1, y0), at(x1, y1), at(x0, y1));
	}

	/** A rounded box filled with up to four corner colours. */
	private static void fill(double x0, double y0, double x1, double y1, double r, int tl, int tr, int br, int bl) {
		if (x1 <= x0 || y1 <= y0) {
			return;
		}
		bx0 = x0; by0 = y0; bx1 = x1; by1 = y1;
		ctl = tl; ctr = tr; cbr = br; cbl = bl;
		r = Math.max(0, Math.min(r, Math.min(x1 - x0, y1 - y0) / 2));
		if (r <= 0) {
			part(x0, y0, x1, y1);
			return;
		}
		for (double d = 0; d < r - 1e-6; d += step) {
			double e = Math.min(r, d + step), in = inset(r, (d + e) / 2);
			part(x0 + in, y0 + d, x1 - in, y0 + e);
			part(x0 + in, y1 - e, x1 - in, y1 - d);
		}
		part(x0, y0 + r, x1, y1 - r);
	}

	private static void fill(double x0, double y0, double x1, double y1, double r, int c) {
		fill(x0, y0, x1, y1, r, c, c, c, c);
	}

	/** Top colour to bottom colour. */
	private static void fillV(double x0, double y0, double x1, double y1, double r, int top, int bot) {
		fill(x0, y0, x1, y1, r, top, top, bot, bot);
	}

	/** Left colour to right colour. */
	private static void fillH(double x0, double y0, double x1, double y1, double r, int left, int right) {
		fill(x0, y0, x1, y1, r, left, right, right, left);
	}

	/** The edge of a rounded box, t thick. */
	private static void ring(double x0, double y0, double x1, double y1, double r, double t, int c) {
		if (x1 <= x0 || y1 <= y0) {
			return;
		}
		t = Math.min(t, Math.min(x1 - x0, y1 - y0) / 2);
		r = Math.max(0, Math.min(r, Math.min(x1 - x0, y1 - y0) / 2));
		double ri = Math.max(0, r - t), band = Math.max(r, t);
		for (double d = 0; d < band - 1e-6; d += step) {
			double e = Math.min(band, d + step), m = (d + e) / 2;
			double io = m < r ? inset(r, m) : 0;
			if (m < t) {
				rect(x0 + io, y0 + d, x1 - io, y0 + e, c);
				rect(x0 + io, y1 - e, x1 - io, y1 - d, c);
			} else {
				double ii = m - t < ri ? inset(ri, m - t) : 0;
				rect(x0 + io, y0 + d, x0 + t + ii, y0 + e, c);
				rect(x1 - t - ii, y0 + d, x1 - io, y0 + e, c);
				rect(x0 + io, y1 - e, x0 + t + ii, y1 - d, c);
				rect(x1 - t - ii, y1 - e, x1 - io, y1 - d, c);
			}
		}
		rect(x0, y0 + band, x0 + t, y1 - band, c);
		rect(x1 - t, y0 + band, x1, y1 - band, c);
	}

	/** A soft glow around a rounded box: rings that fade out. */
	private static void glow(double x0, double y0, double x1, double y1, double r, int rgb, int a, int layers) {
		double g = 0.75;
		for (int k = 0; k < layers; ++k) {
			double o = k * g;
			ring(x0 - o - g, y0 - o - g, x1 + o + g, y1 + o + g, r + o + g, g, argb(rgb, a >> k));
		}
	}

	private static void disc(double cx, double cy, double rad, int c) {
		for (double d = -rad; d < rad - 1e-6; d += step) {
			double e = Math.min(rad, d + step), m = (d + e) / 2, hw = Math.sqrt(Math.max(0, rad * rad - m * m));
			rect(cx - hw, cy + d, cx + hw, cy + e, c);
		}
	}

	private static void discRing(double cx, double cy, double rad, double t, int c) {
		double ri = rad - t;
		for (double d = -rad; d < rad - 1e-6; d += step) {
			double e = Math.min(rad, d + step), m = (d + e) / 2, ho = Math.sqrt(Math.max(0, rad * rad - m * m));
			if (Math.abs(m) >= ri) {
				rect(cx - ho, cy + d, cx + ho, cy + e, c);
			} else {
				double hi = Math.sqrt(Math.max(0, ri * ri - m * m));
				rect(cx - ho, cy + d, cx - hi, cy + e, c);
				rect(cx + hi, cy + d, cx + ho, cy + e, c);
			}
		}
	}

	// ---------------------------------------------------------------- hotbar

	/**
	 * Draws the hotbar background and the selected slot (the items are drawn over it by the game).
	 * cx = middle of the screen, h = screen height, off = offhand slot (-1 left, 1 right, 0 none).
	 */
	public static void drawHotbar(int cx, int h, int sel, int off, int scale) {
		begin(scale, -90.0D);
		int s = hb, hc = hbCol;
		double top = h - 21, bot = h - 1;
		// the bar behind the slots
		switch (s) {
		case CLEAN:
			fill(cx - 91, top, cx + 91, bot, 2.5, 0x66000000);
			break;
		case NEON:
			fill(cx - 91.5, top - 0.5, cx + 91.5, bot + 0.5, 3, 0xC8090B12);
			ring(cx - 91.5, top - 0.5, cx + 91.5, bot + 0.5, 3, thin, argb(hc, 0x55));
			break;
		case FADE:
			fillV(cx - 91, h - 22, cx + 91, h, 0, argb(hc, 0), argb(shade(hc, -0.72), 0xB4));
			rect(cx - 91, h - 0.5 - thin, cx + 91, h - 0.5, argb(hc, 0x40));
			break;
		default:
			break;
		}
		for (int l = 0; l < 9; ++l) {
			slot(s, hc, cx - 80 + l * 20, h - 11, l == sel);
		}
		if (off != 0) {
			double ox = off < 0 ? cx - 109 : cx + 109;
			if (s == CLEAN) {
				fill(ox - 10, top, ox + 10, bot, 2.5, 0x66000000);
			} else if (s == NEON) {
				fill(ox - 10.5, top - 0.5, ox + 10.5, bot + 0.5, 3, 0xC8090B12);
				ring(ox - 10.5, top - 0.5, ox + 10.5, bot + 0.5, 3, thin, argb(hc, 0x55));
			} else if (s == FADE) {
				fillV(ox - 10, h - 22, ox + 10, h, 0, argb(hc, 0), argb(shade(hc, -0.72), 0xB4));
			}
			slot(s, hc, ox, h - 11, false);
		}
		end();
	}

	/** One slot, centred on (x, y): the game draws the 16x16 item in the middle. */
	private static void slot(int s, int hc, double x, double y, boolean on) {
		switch (s) {
		case GLASS: {
			double a = x - 9.5, b = y - 9.5, c = x + 9.5, d = y + 9.5;
			fill(a, b, c, d, 2.5, on ? argb(shade(hc, -0.35), 0x78) : 0x42000000);
			fillV(a, b, c, d, 2.5, 0x26FFFFFF, 0x05FFFFFF);
			ring(a, b, c, d, 2.5, on ? thin * 2 : thin, on ? argb(hc, 0xFF) : 0x3CFFFFFF);
			break;
		}
		case CLEAN:
			if (on) {
				fill(x - 10, y - 10, x + 10, y + 10, 2.5, 0x18FFFFFF);
				fill(x - 6, y + 7.5, x + 6, y + 9, 0.75, argb(hc, 0xFF));
			}
			break;
		case NEON:
			if (on) {
				double a = x - 9.5, b = y - 9.5, c = x + 9.5, d = y + 9.5;
				glow(a, b, c, d, 2.5, hc, 0x46, 3);
				fill(a, b, c, d, 2.5, argb(hc, 0x26));
				ring(a, b, c, d, 2.5, 1, argb(shade(hc, 0.25), 0xFF));
			}
			break;
		case TILES:
			if (on) {
				fillV(x - 10, y - 10, x + 10, y + 10, 2, argb(hc, 0xC0), argb(shade(hc, -0.45), 0x90));
				ring(x - 10, y - 10, x + 10, y + 10, 2, thin, 0x70FFFFFF);
			} else {
				fill(x - 9, y - 9, x + 9, y + 9, 1.5, 0x8C000000);
				rect(x - 7.5, y - 9, x + 7.5, y - 9 + thin, 0x22FFFFFF);
			}
			break;
		case BUBBLE:
			if (on) {
				disc(x, y, 10, argb(shade(hc, -0.3), 0x80));
				discRing(x, y, 10, 1, argb(hc, 0xFF));
			} else {
				disc(x, y, 9.5, 0x70000000);
				discRing(x, y, 9.5, thin, 0x30FFFFFF);
			}
			break;
		case RETRO: {
			double a = x - 10, b = y - 10, c = x + 10, d = y + 10;
			fill(a + 1, b + 1, c - 1, d - 1, 0, on ? argb(shade(hc, -0.55), 0xD8) : 0xC0383840);
			rect(a + 1, b + 1, c - 1, b + 2, on ? argb(shade(hc, 0.4), 0x90) : 0x40FFFFFF);
			rect(a + 1, b + 2, a + 2, d - 1, on ? argb(shade(hc, 0.4), 0x90) : 0x40FFFFFF);
			rect(a + 2, d - 2, c - 1, d - 1, 0x60000000);
			rect(c - 2, b + 2, c - 1, d - 2, 0x60000000);
			ring(a, b, c, d, 0, 1, 0xFF101014);
			if (on) {
				ring(a - 1, b - 1, c + 1, d + 1, 0, 1.5, argb(hc, 0xFF));
			}
			break;
		}
		case FADE:
			if (on) {
				fillV(x - 10, y - 11, x + 10, y + 11, 0, argb(hc, 0), argb(hc, 0x9C));
				rect(x - 10, y + 9.5, x + 10, y + 11, argb(shade(hc, 0.2), 0xFF));
			}
			break;
		default:
			break;
		}
	}

	/** The XP bar under a custom hotbar (x = left end, y = top of the vanilla bar, 182 x 5). */
	public static void drawXp(int x, int y, float xp, int scale) {
		begin(scale, 0.0D);
		double x1 = x + 182, f = x + 182 * Math.max(0, Math.min(1, xp));
		switch (hb) {
		case GLASS:
			fill(x, y + 0.5, x1, y + 4.5, 2, 0x50000000);
			fill(x, y + 0.5, f, y + 4.5, 2, argb(XP, 0xFF));
			fillV(x, y + 0.5, f, y + 2.5, 1.5, 0x50FFFFFF, 0x10FFFFFF);
			ring(x, y + 0.5, x1, y + 4.5, 2, thin, 0x30FFFFFF);
			break;
		case CLEAN:
			fill(x, y + 2, x1, y + 3.5, 0.75, 0x60000000);
			fill(x, y + 2, f, y + 3.5, 0.75, argb(XP, 0xFF));
			break;
		case NEON:
			fill(x, y + 1, x1, y + 4, 1.5, 0xB0090B12);
			if (f > x + 1) glow(x, y + 1, f, y + 4, 1.5, XP, 0x40, 2);
			fill(x, y + 1, f, y + 4, 1.5, argb(shade(XP, 0.2), 0xFF));
			break;
		case TILES:
		case BUBBLE:
			fill(x, y + 1, x1, y + 4, hb == BUBBLE ? 1.5 : 0.75, 0x8C000000);
			fillV(x, y + 1, f, y + 4, hb == BUBBLE ? 1.5 : 0.75, argb(shade(XP, 0.25), 0xFF), argb(shade(XP, -0.15), 0xFF));
			break;
		case RETRO:
			rect(x + 1, y + 1, x1 - 1, y + 4, 0xC0383840);
			rect(x + 1, y + 1, f - 1, y + 4, argb(XP, 0xFF));
			rect(x + 1, y + 1, f - 1, y + 2, argb(shade(XP, 0.45), 0xFF));
			ring(x, y, x1, y + 5, 0, 1, 0xFF101014);
			break;
		case FADE:
			fill(x, y + 1, x1, y + 4, 1.5, 0x60000000);
			fillH(x, y + 1, f, y + 4, 1.5, argb(shade(XP, -0.3), 0xFF), argb(shade(XP, 0.3), 0xFF));
			break;
		default:
			break;
		}
		end();
	}

	// ---------------------------------------------------------------- health and hunger

	private static final String[] HEART = { ".OO...OO.", "OrrO.OrrO", "OrwrOrrrO", "OrrrrrrrO", "OrrrrrrrO", ".OrrrrrO.",
			"..OrrrO..", "...OrO...", "....O...." };
	private static final String[] FOOD = { "....OOO..", "...OrrrO.", "..OrrwrrO", "..OrrrrrO", "..OrrrrO.", ".OOrrrO..",
			"ObwOOO...", "ObbO.....", ".OO......" };
	private static final String[] SHIELD = { ".OOOOOOO.", "OrrrrrrrO", "OrwrrrrrO", "OrwrrrrrO", "OrrrrrrrO", ".OrrrrrO.",
			".OrrrrrO.", "..OrrrO..", "...OOO..." };
	private static final String[] BUBBLES = { "..OOOOO..", ".OrrrrrO.", "OrwwrrrrO", "OrwrrrrrO", "OrrrrrrrO", "OrrrrrrrO",
			"OrrrrrrrO", ".OrrrrrO.", "..OOOOO.." };

	// the parts of one bar: from..to (0..1 along the bar) in a colour; drawn in order
	private static final double[] pa = new double[4], pb = new double[4];
	private static final int[] pc = new int[4];
	private static int pn;

	private static void part(double a, double b, int c) {
		if (b > a + 1e-4 && pn < 4) {
			pa[pn] = Math.max(0, a);
			pb[pn] = Math.min(1, b);
			pc[pn++] = c;
		}
	}

	/**
	 * Draws hearts, food, armor and air in the chosen style instead of the vanilla icons.
	 * hp = health points (0..), last = health before the last hit, blink = the "just hurt" blink,
	 * left/right = the bars' outer ends (like vanilla), y = top of the bottom row.
	 */
	public static void drawStats(GuiIngame gui, net.minecraft.entity.player.EntityPlayer p, int scale, int hp,
			int last, boolean blink, int absorb, float maxHp, int armor, int food, float sat, boolean showFood,
			boolean satShown, int air, int left, int right, int y, int ticks) {
		begin(scale, 0.0D);
		int s = hh;
		double total = Math.max(1, maxHp + absorb);
		boolean poison = p.isPotionActive(net.minecraft.init.MobEffects.POISON);
		boolean wither = !poison && p.isPotionActive(net.minecraft.init.MobEffects.WITHER);
		int hc = poison ? POISON : wither ? WITHER : hpCol;
		if (hp <= 4 && (ticks / 3) % 2 == 0) {
			hc = shade(hc, 0.35); // low health: the bar flashes, like the vanilla hearts shake
		}
		// health
		pn = 0;
		part(0, hp / total, argb(hc, 0xFF));
		part(hp / total, (hp + absorb) / total, argb(GOLD, 0xFF));
		if (blink && last > hp) {
			part(hp / total, Math.min(last, maxHp) / total, 0xD8FFFFFF);
		}
		bar(s, left, y, false, hc, HEART);
		if (p.isPotionActive(net.minecraft.init.MobEffects.REGENERATION) && hp > 0) {
			// regeneration: a light moving along the filled part of the bar (bar styles), or the
			// filled icons gently brightening one after another (Bubble and Retro, like vanilla's wave)
			double w = 81 * hp / total, sx = left + ((ticks % 20) / 20.0) * Math.max(1, w);
			double t0 = s == CLEAN ? 4.5 : s == TILES ? 1 : s == FADE ? 1.5 : 2, t1 = s == CLEAN ? 7 : s == TILES ? 8 : s == FADE ? 7.5 : 7;
			clipL = left;
			clipR = left + w;
			if (s == BUBBLE || s == RETRO) {
				int g = (ticks % 20) / 2;
				if (g * 8.1 < w) {
					double c = left + g * 8.1 + 4.05;
					disc(c, y + 4.5, 2.6, 0x60FFFFFF);
				}
			} else {
				fillH(sx - 6, y + t0, sx, y + t1, 0, 0x00FFFFFF, 0x50FFFFFF);
				fillH(sx, y + t0, sx + 6, y + t1, 0, 0x50FFFFFF, 0x00FFFFFF);
			}
			clipL = -1e9;
			clipR = 1e9;
		}
		// armor, over the health bar
		if (armor > 0) {
			pn = 0;
			part(0, Math.min(20, armor) / 20.0, argb(ARMOR, 0xFF));
			bar(s, left, y - 10, false, ARMOR, SHIELD);
		}
		if (showFood) {
			boolean hunger = p.isPotionActive(net.minecraft.init.MobEffects.HUNGER);
			int fc = hunger ? HUNGER : foodCol;
			pn = 0;
			part(0, food / 20.0, argb(fc, 0xFF));
			bar(s, right - 81, y, true, fc, FOOD);
			if (satShown && sat > 0) {
				// Saturation Display: a gold line along the bottom of the food bar
				double sf = Math.min(20, sat) / 20.0 * 81;
				rect(right - sf, y + 8, right, y + 9, argb(GOLD, 0xE0));
			}
		}
		if (air >= 0) {
			pn = 0;
			part(0, Math.min(300, air) / 300.0, argb(AIR, 0xFF));
			bar(s, right - 81, y - 10, true, AIR, BUBBLES);
		}
		end();
		if (nums) {
			FontRenderer fr = gui.getFontRenderer();
			String h1 = half(hp), h2 = absorb > 0 ? "+" + half(absorb) : "";
			int w = fr.getStringWidth(h1) + fr.getStringWidth(h2);
			float tx = left - 3 - w;
			fr.drawStringWithShadow(h1, tx, y + 1, 0xFF000000 | shade(hc | 0xFF000000, 0.55));
			if (!h2.isEmpty()) {
				fr.drawStringWithShadow(h2, tx + fr.getStringWidth(h1), y + 1, 0xFF000000 | GOLD);
			}
			if (armor > 0) {
				String a = half(armor);
				fr.drawStringWithShadow(a, left - 3 - fr.getStringWidth(a), y - 9, 0xFFE4ECF3);
			}
			if (showFood) {
				fr.drawStringWithShadow(half(food), right + 3, y + 1, 0xFF000000 | shade(foodCol | 0xFF000000, 0.55));
			}
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/** Points to hearts: 17 -> "8.5". */
	private static String half(int pts) {
		return (pts >> 1) + ((pts & 1) != 0 ? ".5" : "");
	}

	/**
	 * One 81 x 9 bar at (x, y) with the parts set by part(...). mir = fills from the right end
	 * (food and air, like vanilla). base = the bar's colour, icon = the pixel icon for Retro.
	 */
	private static void bar(int s, double x, double y, boolean mir, int base, String[] icon) {
		double x1 = x + 81;
		switch (s) {
		case GLASS:
			fill(x, y + 0.5, x1, y + 8.5, 2.5, 0x48000000);
			for (int k = 0; k < pn; ++k) {
				spanFill(x + 1.5, x1 - 1.5, y + 2, y + 7, 1.5, mir, k, 0.3, 0.0);
			}
			fillV(x + 1, y + 1, x1 - 1, y + 4.5, 2, 0x20FFFFFF, 0x04FFFFFF);
			ring(x, y + 0.5, x1, y + 8.5, 2.5, thin, 0x36FFFFFF);
			break;
		case CLEAN:
			fill(x, y + 4.5, x1, y + 7, 1.25, 0x66000000);
			for (int k = 0; k < pn; ++k) {
				spanFill(x, x1, y + 4.5, y + 7, 1.25, mir, k, 0.15, 0.0);
			}
			for (int k = 1; k < 10; ++k) { // a notch every heart, so you can still count them
				double tx = x + k * 8.1;
				rect(tx - thin / 2, y + 4.5, tx + thin / 2, y + 7, 0xA0000000);
			}
			break;
		case NEON:
			fill(x - 0.5, y + 0.5, x1 + 0.5, y + 8.5, 2, 0xB809090F);
			for (int k = 0; k < pn; ++k) {
				double a = pos(x, mir, pa[k], pb[k], true), b = pos(x, mir, pa[k], pb[k], false);
				if (k == 0 && b - a > 1) glow(a + 0.5, y + 2, b - 0.5, y + 7, 1, pc[k] & 0xFFFFFF, 0x34, 2);
			}
			for (int g = 0; g < 10; ++g) {
				double a = x + g * 8.1 + 0.7, b = x + (g + 1) * 8.1 - 0.7;
				fill(a, y + 2, b, y + 7, 1, argb(base, 0x2A));
				segFill(x, a, b, y + 2, y + 7, 1, mir, 0.3, 0.0);
			}
			break;
		case TILES:
			for (int g = 0; g < 10; ++g) {
				double a = x + g * 8.1 + 0.5, b = x + (g + 1) * 8.1 - 0.5;
				fill(a, y + 1, b, y + 8, 1.25, 0x8C000000);
				segFill(x, a, b, y + 1, y + 8, 1.25, mir, 0.3, -0.12);
				rect(a + 1, y + 1, b - 1, y + 1 + thin, 0x24FFFFFF);
			}
			break;
		case BUBBLE:
			for (int g = 0; g < 10; ++g) {
				double c = x + g * 8.1 + 4.05, cy = y + 4.5;
				disc(c, cy, 3.7, 0x8C000000);
				for (int k = 0; k < pn; ++k) {
					clipTo(x, mir, k);
					disc(c, cy, 3.7, pc[k]);
					disc(c - 1.2, cy - 1.2, 1.1, 0x70FFFFFF);
					clipL = -1e9;
					clipR = 1e9;
				}
			}
			break;
		case RETRO:
			for (int g = 0; g < 10; ++g) {
				double ix = mir ? x1 - 9 - g * 8 : x + g * 8;
				icon(icon, ix, y, base, g, mir, x);
			}
			break;
		case FADE:
			fill(x, y + 1.5, x1, y + 7.5, 3, 0x5A000000);
			for (int k = 0; k < pn; ++k) {
				double a = pos(x, mir, pa[k], pb[k], true), b = pos(x, mir, pa[k], pb[k], false);
				int c = pc[k];
				int lo = shade(c, -0.3), hi = shade(c, 0.28);
				if (mir) fillH(a, y + 1.5, b, y + 7.5, 3, hi, lo); else fillH(a, y + 1.5, b, y + 7.5, 3, lo, hi);
				fillV(a + 1, y + 2, b - 1, y + 4.5, 1.5, 0x40FFFFFF, 0x00FFFFFF);
			}
			break;
		default:
			break;
		}
	}

	/** Screen x of a part's start (lo = true) or end along a bar at x. */
	private static double pos(double x, boolean mir, double a, double b, boolean lo) {
		return mir ? (lo ? x + 81 - b * 81 : x + 81 - a * 81) : (lo ? x + a * 81 : x + b * 81);
	}

	private static void clipTo(double x, boolean mir, int k) {
		clipL = pos(x, mir, pa[k], pb[k], true);
		clipR = pos(x, mir, pa[k], pb[k], false);
	}

	/** A part as its own rounded bar inside x0..x1 (a gentle top-to-bottom shine). */
	private static void spanFill(double x0, double x1, double y0, double y1, double r, boolean mir, int k, double up,
			double down) {
		double w = x1 - x0, a = mir ? x1 - pb[k] * w : x0 + pa[k] * w, b = mir ? x1 - pa[k] * w : x0 + pb[k] * w;
		fillV(a, y0, b, y1, r, shade(pc[k], up), shade(pc[k], down));
	}

	/** Fills the parts of one segment a..b (the parts cut it where they end). */
	private static void segFill(double x, double a, double b, double y0, double y1, double r, boolean mir, double up,
			double down) {
		for (int k = 0; k < pn; ++k) {
			clipTo(x, mir, k);
			fillV(a, y0, b, y1, r, shade(pc[k], up), shade(pc[k], down));
		}
		clipL = -1e9;
		clipR = 1e9;
	}

	/** A 9x9 pixel icon: filled where the parts reach, dark where they don't. */
	private static void icon(String[] m, double ix, double y, int base, int g, boolean mir, double x) {
		int dark = 0xFF000000 | shade(base | 0xFF000000, -0.82) & 0xFFFFFF;
		for (int j = 0; j < 9; ++j) {
			String row = m[j];
			int i = 0;
			while (i < 9) {
				char ch = row.charAt(i);
				if (ch == '.') {
					++i;
					continue;
				}
				int c = pix(ch, ix + i, base, mir, x, dark);
				int e = i + 1;
				while (e < 9 && row.charAt(e) != '.' && pix(row.charAt(e), ix + e, base, mir, x, dark) == c) {
					++e;
				}
				rect(ix + i, y + j, ix + e, y + j + 1, c);
				i = e;
			}
		}
	}

	private static int pix(char ch, double px, int base, boolean mir, double x, int dark) {
		if (ch == 'O') {
			return dark;
		}
		double u = mir ? (x + 81 - (px + 0.5)) / 81 : (px + 0.5 - x) / 81;
		int c = 0;
		for (int k = 0; k < pn; ++k) {
			if (u >= pa[k] && u < pb[k]) {
				c = pc[k];
			}
		}
		if (c == 0) {
			return ch == 'b' ? 0xFF6B6359 : 0xB0201A1C; // empty
		}
		if (ch == 'w') return 0xFF000000 | shade(c, 0.6);
		if (ch == 'b') return 0xFFF2EBDD;
		return c;
	}
}
