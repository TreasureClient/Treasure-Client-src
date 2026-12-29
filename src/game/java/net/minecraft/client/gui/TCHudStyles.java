package net.minecraft.client.gui;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/**
 * Treasure Client 1.7: custom hotbars and health and hunger bars (picked in a Look).
 *
 * Six styles, each a hotbar and a matching health and hunger look that can be mixed:
 * <ul>
 * <li>Minecraft: the normal game.</li>
 * <li>Retro: chunky bevelled slots, our own pixel hearts and shanks.</li>
 * <li>Bold: a thick dark bar, and framed bars that fill in segments (one per heart), easy to read
 * anywhere.</li>
 * <li>Framed: separate slot boxes, and the hearts and shanks on a small dark panel.</li>
 * <li>Modern: a plain dark strip, and smooth bars.</li>
 * <li>Slim: outlined slots without a background, and small hearts and shanks.</li>
 * </ul>
 * Everything sits on whole GUI pixels like the rest of Minecraft (no soft edges). Health is always red,
 * hunger orange-brown and armor silver, and every row keeps its icon (heart, shank, chestplate, bubble),
 * so the rows can't be mixed up. The picked colour is only for the hotbar's frame and selected slot.
 *
 * All of it is drawn inside the cached HUD layers (the hotbar layer redraws only when your hotbar
 * changes, the live layer only when health, food, armor or XP change), so it costs no FPS.
 */
public final class TCHudStyles {

	private TCHudStyles() {
	}

	public static final int MC = 0, RETRO = 1, BOLD = 2, FRAMED = 3, MODERN = 4, SLIM = 5;

	/** Hotbar style and colour (RGB). */
	public static int hb = MC, hbCol = 0xFFD76B;
	/** Health and hunger style, and their colours (RGB). */
	public static int hh = MC, hpCol = 0xE0303A, foodCol = 0xC77B30;
	/** Numbers next to the bars (custom styles only). */
	public static boolean nums = true;

	private static final int GOLD = 0xFFD23F, POISON = 0x8DB23A, WITHER = 0x4A4A50, HUNGER = 0x7E9C3A;
	private static final int ARMOR = 0xC9D5E2, AIR = 0x6CC9FF, XP = 0x8EE04A;

	public static void reset() {
		hb = MC; hbCol = 0xFFD76B;
		hh = MC; hpCol = 0xE0303A; foodCol = 0xC77B30;
		nums = true;
	}

	private static int style(String v) {
		switch (v) {
		case "retro": case "treasure": return RETRO;
		case "bold": case "neon": case "glow": return BOLD;
		case "framed": case "tiles": case "bubble": case "round": return FRAMED;
		case "modern": case "glass": case "fade": return MODERN;
		case "slim": case "clean": return SLIM;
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
		case "hhHp": hpCol = hex(v, 0xE0303A); break;
		case "hhFood": foodCol = hex(v, 0xC77B30); break;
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

	/** Lighter (f > 0) or darker (f < 0), fully opaque. */
	private static int shade(int c, double f) {
		return 0xFF000000 | (mix(c | 0xFF000000, f < 0 ? 0xFF000000 : 0xFFFFFFFF, Math.abs(f)) & 0xFFFFFF);
	}

	// ---------------------------------------------------------------- shapes (whole GUI pixels)

	private static WorldRenderer wr;
	private static boolean open;
	private static double z;
	private static int clipL = Integer.MIN_VALUE, clipR = Integer.MAX_VALUE;

	private static void begin(double zz) {
		z = zz;
		noClip();
		GlStateManager.disableTexture2D();
		GlStateManager.enableBlend();
		GlStateManager.disableAlpha(); // see-through dark backgrounds: don't let the alpha test drop them
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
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
		GlStateManager.enableAlpha();
		GlStateManager.enableTexture2D();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void noClip() {
		clipL = Integer.MIN_VALUE;
		clipR = Integer.MAX_VALUE;
	}

	private static void rect(int x0, int y0, int x1, int y1, int c) {
		if (x0 < clipL) x0 = clipL;
		if (x1 > clipR) x1 = clipR;
		if (x1 <= x0 || y1 <= y0 || c >>> 24 == 0) {
			return;
		}
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, a = c >>> 24;
		wr.pos(x0, y1, z).color(r, g, b, a).endVertex();
		wr.pos(x1, y1, z).color(r, g, b, a).endVertex();
		wr.pos(x1, y0, z).color(r, g, b, a).endVertex();
		wr.pos(x0, y0, z).color(r, g, b, a).endVertex();
	}

	/** A 1 pixel frame inside the box. */
	private static void frame(int x0, int y0, int x1, int y1, int c) {
		rect(x0, y0, x1, y0 + 1, c);
		rect(x0, y1 - 1, x1, y1, c);
		rect(x0, y0 + 1, x0 + 1, y1 - 1, c);
		rect(x1 - 1, y0 + 1, x1, y1 - 1, c);
	}

	/** A box with its four corner pixels cut off (the Minecraft button shape). */
	private static void cutBox(int x0, int y0, int x1, int y1, int c) {
		rect(x0 + 1, y0, x1 - 1, y0 + 1, c);
		rect(x0, y0 + 1, x1, y1 - 1, c);
		rect(x0 + 1, y1 - 1, x1 - 1, y1, c);
	}

	/** A 1 pixel frame with cut corners, inside the box. */
	private static void cutFrame(int x0, int y0, int x1, int y1, int c) {
		rect(x0 + 1, y0, x1 - 1, y0 + 1, c);
		rect(x0 + 1, y1 - 1, x1 - 1, y1, c);
		rect(x0, y0 + 1, x0 + 1, y1 - 1, c);
		rect(x1 - 1, y0 + 1, x1, y1 - 1, c);
	}

	// ---------------------------------------------------------------- hotbar

	/**
	 * Draws the hotbar background and the selected slot (the items are drawn over it by the game).
	 * cx = middle of the screen, h = screen height, off = offhand slot (-1 left, 1 right, 0 none).
	 */
	public static void drawHotbar(int cx, int h, int sel, int off, int scale) {
		begin(-90.0D);
		int s = hb, hc = hbCol;
		if (s == BOLD) {
			strip(cx - 91, h, 9, true);
		} else if (s == MODERN) {
			strip(cx - 91, h, 9, false);
		}
		for (int l = 0; l < 9; ++l) {
			slot(s, hc, cx - 80 + l * 20, h, l == sel);
		}
		if (off != 0) {
			int ox = off < 0 ? cx - 109 : cx + 109;
			if (s == BOLD) {
				strip(ox - 11, h, 1, true);
			} else if (s == MODERN) {
				strip(ox - 11, h, 1, false);
			}
			slot(s, hc, ox, h, false);
		}
		end();
	}

	/** The bar behind n slots (Bold: dark with a black frame and dividers; Modern: a plain dark strip). */
	private static void strip(int x, int h, int n, boolean bold) {
		int x1 = x + n * 20 + 2;
		if (bold) {
			rect(x + 1, h - 21, x1 - 1, h - 1, 0xE6141418);
			frame(x, h - 22, x1, h, 0xFF000000);
			rect(x + 1, h - 21, x1 - 1, h - 20, 0x30FFFFFF);
			for (int l = 1; l < n; ++l) {
				rect(x + 1 + l * 20, h - 21, x + 2 + l * 20, h - 1, 0xFF000000);
			}
		} else {
			rect(x, h - 22, x1, h, 0xA0101014);
			frame(x, h - 22, x1, h, 0x34FFFFFF);
		}
	}

	/** One slot, centred on x (the game draws the 16x16 item at x-8..x+8, h-19..h-3). */
	private static void slot(int s, int hc, int x, int h, boolean on) {
		switch (s) {
		case RETRO: {
			int a = x - 10, b = h - 21, c = x + 10, d = h - 1;
			rect(a + 1, b + 1, c - 1, d - 1, on ? argb(shade(hc, -0.6), 0xE0) : 0xC8383840);
			int lite = on ? argb(shade(hc, 0.3), 0xA0) : 0x40FFFFFF;
			rect(a + 1, b + 1, c - 1, b + 2, lite);
			rect(a + 1, b + 2, a + 2, d - 1, lite);
			rect(a + 2, d - 2, c - 1, d - 1, 0x70000000);
			rect(c - 2, b + 2, c - 1, d - 2, 0x70000000);
			frame(a, b, c, d, 0xFF101014);
			if (on) {
				frame(a - 1, b - 1, c + 1, d + 1, argb(hc, 0xFF));
				frame(a, b, c, d, argb(hc, 0xFF));
			}
			break;
		}
		case BOLD:
			if (on) {
				rect(x - 9, h - 21, x + 10, h - 1, argb(hc, 0x50));
				frame(x - 11, h - 23, x + 12, h + 1, 0xFF000000);
				frame(x - 10, h - 22, x + 11, h, argb(hc, 0xFF));
				frame(x - 9, h - 21, x + 10, h - 1, argb(hc, 0xFF));
			}
			break;
		case FRAMED: {
			int a = x - 9, b = h - 20, c = x + 9, d = h - 2;
			cutBox(a, b, c, d, on ? argb(shade(hc, -0.62), 0xE6) : 0xC01A1A1E);
			rect(a + 1, b + 1, c - 1, b + 2, on ? argb(shade(hc, 0.25), 0x90) : 0x30FFFFFF);
			rect(a + 1, d - 2, c - 1, d - 1, 0x50000000);
			cutFrame(a - 1, b - 1, c + 1, d + 1, on ? argb(hc, 0xFF) : 0xE0000000);
			break;
		}
		case MODERN:
			if (on) {
				rect(x - 9, h - 21, x + 9, h - 1, 0x22FFFFFF);
				frame(x - 10, h - 22, x + 10, h, argb(hc, 0xFF));
				rect(x - 9, h - 3, x + 9, h - 1, argb(hc, 0xFF));
			}
			break;
		case SLIM:
			rect(x - 8, h - 19, x + 8, h - 3, on ? argb(hc, 0x40) : 0x30000000);
			frame(x - 9, h - 20, x + 9, h - 2, on ? argb(hc, 0xFF) : 0x66FFFFFF);
			if (on) {
				rect(x - 4, h - 1, x + 4, h, argb(hc, 0xFF));
			}
			break;
		default:
			break;
		}
	}

	/** The XP bar under a custom hotbar (x = left end, y = top of the vanilla bar, 182 x 5). */
	public static void drawXp(int x, int y, float xp, int scale) {
		begin(0.0D);
		int x1 = x + 182, f = x + Math.round(182 * Math.max(0, Math.min(1, xp)));
		switch (hb) {
		case RETRO:
			rect(x + 1, y + 1, x1 - 1, y + 4, 0xC8383840);
			rect(x + 1, y + 1, Math.min(f, x1 - 1), y + 4, argb(XP, 0xFF));
			rect(x + 1, y + 1, Math.min(f, x1 - 1), y + 2, shade(XP, 0.45));
			frame(x, y, x1, y + 5, 0xFF101014);
			break;
		case BOLD:
		case FRAMED:
			rect(x + 1, y + 1, x1 - 1, y + 4, 0xFF222226);
			rect(x + 1, y + 1, Math.min(f, x1 - 1), y + 4, argb(XP, 0xFF));
			rect(x + 1, y + 1, Math.min(f, x1 - 1), y + 2, shade(XP, 0.4));
			rect(x + 1, y + 3, Math.min(f, x1 - 1), y + 4, shade(XP, -0.25));
			if (hb == BOLD) frame(x, y, x1, y + 5, 0xFF000000); else cutFrame(x, y, x1, y + 5, 0xFF000000);
			break;
		case MODERN:
			rect(x, y + 1, x1, y + 4, 0x90000000);
			rect(x, y + 1, f, y + 4, argb(XP, 0xFF));
			rect(x, y + 1, f, y + 2, shade(XP, 0.35));
			break;
		case SLIM:
			rect(x, y + 2, x1, y + 4, 0x80000000);
			rect(x, y + 2, f, y + 4, argb(XP, 0xFF));
			break;
		default:
			break;
		}
		end();
	}

	// ---------------------------------------------------------------- health and hunger

	// 9x9 icons (O = outline, r = colour, w = shine, b = bone)
	private static final String[] HEART = { ".OO...OO.", "OrrO.OrrO", "OrwrOrrrO", "OrrrrrrrO", "OrrrrrrrO", ".OrrrrrO.",
			"..OrrrO..", "...OrO...", "....O...." };
	private static final String[] FOOD = { "....OOO..", "...OrrrO.", "..OrrwrrO", "..OrrrrrO", "..OrrrrO.", ".OOrrrO..",
			"ObwOOO...", "ObbO.....", ".OO......" };
	private static final String[] CHEST = { ".OO...OO.", "OrrOOOrrO", "OrwrrrrrO", "OOrwrrrOO", ".OrrrrrO.", ".OrrrrrO.",
			".OrrrrrO.", ".OrrrrrO.", ".OOOOOOO." };
	private static final String[] BUBBLE = { "..OOOOO..", ".OrrrrrO.", "OrwwrrrrO", "OrwrrrrrO", "OrrrrrrrO", "OrrrrrrrO",
			"OrrrrrrrO", ".OrrrrrO.", "..OOOOO.." };
	// 7x7 icons for Slim
	private static final String[] HEART7 = { ".OO.OO.", "OrrOrrO", "OwrrrrO", "OrrrrrO", ".OrrrO.", "..OrO..", "...O..." };
	private static final String[] FOOD7 = { "...OOO.", "..OrrrO", "..OrwrO", ".OOrrrO", "ObwOOO.", "ObbO...", ".OO...." };
	private static final String[] CHEST7 = { "OO...OO", "OrOOOrO", "OwrrrrO", ".OrrrO.", ".OrrrO.", ".OrrrO.", ".OOOOO." };
	private static final String[] BUBBLE7 = { ".OOOOO.", "OwwrrrO", "OwrrrrO", "OrrrrrO", "OrrrrrO", "OrrrrrO", ".OOOOO." };

	// the parts of one row: from..to (0..1 along the row, from where it starts filling) in a colour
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
	 * hp = health points, last = health before the last hit, blink = the "just hurt" blink,
	 * left/right = the rows' outer ends (like vanilla), y = top of the bottom row.
	 */
	public static void drawStats(GuiIngame gui, net.minecraft.entity.player.EntityPlayer p, int scale, int hp,
			int last, boolean blink, int absorb, float maxHp, int armor, int food, float sat, boolean showFood,
			boolean satShown, int air, int left, int right, int y, int ticks) {
		begin(0.0D);
		int s = hh;
		double total = Math.max(1, maxHp + absorb);
		boolean poison = p.isPotionActive(net.minecraft.init.MobEffects.POISON);
		boolean wither = !poison && p.isPotionActive(net.minecraft.init.MobEffects.WITHER);
		int hc = poison ? POISON : wither ? WITHER : hpCol;
		if (hp <= 4 && (ticks / 3) % 2 == 0) {
			hc = shade(hc, 0.35) & 0xFFFFFF; // low health: the row flashes, like the vanilla hearts shake
		}
		boolean regen = p.isPotionActive(net.minecraft.init.MobEffects.REGENERATION) && hp > 0;
		int wave = regen ? (ticks % 20) / 2 : -1; // regeneration: a light runs along the filled part
		// health
		pn = 0;
		part(0, hp / total, argb(hc, 0xFF));
		part(hp / total, (hp + absorb) / total, argb(GOLD, 0xFF));
		if (blink && last > hp) {
			part(hp / total, Math.min(last, maxHp) / total, 0xFFF4F4F4);
		}
		row(s, left, y, false, hc, HEART, HEART7, wave, hp / total);
		// armor, over the health
		if (armor > 0) {
			pn = 0;
			part(0, Math.min(20, armor) / 20.0, argb(ARMOR, 0xFF));
			row(s, left, y - 10, false, ARMOR, CHEST, CHEST7, -1, 0);
		}
		if (showFood) {
			int fc = p.isPotionActive(net.minecraft.init.MobEffects.HUNGER) ? HUNGER : foodCol;
			pn = 0;
			part(0, food / 20.0, argb(fc, 0xFF));
			row(s, right - 81, y, true, fc, FOOD, FOOD7, -1, 0);
			if (satShown && sat > 0) {
				// Saturation Display: a gold line under the food, as long as your saturation
				int sf = (int) Math.round(Math.min(20, sat) / 20.0 * 81);
				rect(right - sf, y + 9, right, y + 10, argb(GOLD, 0xFF));
			}
		}
		if (air >= 0) {
			pn = 0;
			part(0, Math.max(0, Math.min(300, air)) / 300.0, argb(AIR, 0xFF));
			row(s, right - 81, y - 10, true, AIR, BUBBLE, BUBBLE7, -1, 0);
		}
		end();
		if (nums) {
			FontRenderer fr = gui.getFontRenderer();
			String h1 = half(hp), h2 = absorb > 0 ? "+" + half(absorb) : "";
			int w = fr.getStringWidth(h1) + fr.getStringWidth(h2);
			int tx = left - 3 - w;
			fr.drawStringWithShadow(h1, tx, y + 1, shade(hc, 0.5));
			if (!h2.isEmpty()) {
				fr.drawStringWithShadow(h2, tx + fr.getStringWidth(h1), y + 1, 0xFF000000 | GOLD);
			}
			if (armor > 0) {
				String a = half(armor);
				fr.drawStringWithShadow(a, left - 3 - fr.getStringWidth(a), y - 9, 0xFFE4ECF3);
			}
			if (showFood) {
				fr.drawStringWithShadow(half(food), right + 3, y + 1, shade(foodCol, 0.5));
			}
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/** Points to hearts: 17 -> "8.5". */
	private static String half(int pts) {
		return (pts >> 1) + ((pts & 1) != 0 ? ".5" : "");
	}

	/**
	 * One 81 x 9 row at (x, y) with the parts set by part(...). mir = fills from the right end (food and
	 * air, like vanilla). base = its colour, big/small = its icon, wave = icon lifted by regeneration
	 * (-1 none), filled = how far the main part reaches (for the regeneration light on bars).
	 */
	private static void row(int s, int x, int y, boolean mir, int base, String[] big, String[] small, int wave,
			double filled) {
		switch (s) {
		case RETRO:
			icons(big, 9, x, y, mir, base, wave, false);
			break;
		case FRAMED:
			// a dark panel behind each row (rows sit 10 pixels apart, so the panels just touch)
			cutBox(x - 2, y - 1, x + 83, y + 9, 0xB8101014);
			rect(x - 1, y - 1, x + 82, y, 0x2CFFFFFF);
			icons(big, 9, x, y, mir, base, wave, false);
			break;
		case SLIM:
			icons(small, 7, x, y + 2, mir, base, wave, true);
			break;
		case BOLD:
		case MODERN:
			bar(s, x, y, mir, base, big, wave >= 0 ? (ticks20(wave)) : -1, filled);
			break;
		default:
			break;
		}
	}

	private static double ticks20(int wave) {
		return wave / 10.0;
	}

	/** Ten icons in a row, each filled as far as the parts reach (half icons show half). */
	private static void icons(String[] m, int n, int x, int y, boolean mir, int base, int wave, boolean slim) {
		int dark = shade(base, -0.82);
		for (int g = 0; g < 10; ++g) {
			int ix = mir ? x + 81 - (slim ? 8 : 9) - g * 8 : x + g * 8;
			int iy = g == wave ? y - 1 : y;
			for (int j = 0; j < n; ++j) {
				String rw = m[j];
				int i = 0;
				while (i < n) {
					char ch = rw.charAt(i);
					if (ch == '.') {
						++i;
						continue;
					}
					int c = pix(ch, g, i, n, mir, dark);
					int e = i + 1;
					while (e < n && rw.charAt(e) != '.' && pix(rw.charAt(e), g, e, n, mir, dark) == c) {
						++e;
					}
					rect(ix + i, iy + j, ix + e, iy + j + 1, c);
					i = e;
				}
			}
		}
	}

	/** The colour of one icon pixel: icon g of 10, column i of n. */
	private static int pix(char ch, int g, int i, int n, boolean mir, int dark) {
		if (ch == 'O') {
			return dark;
		}
		double u = (g + ((mir ? n - 1 - i : i) + 0.5) / n) / 10.0;
		int c = 0;
		for (int k = 0; k < pn; ++k) {
			if (u >= pa[k] && u < pb[k]) {
				c = pc[k];
			}
		}
		if (c == 0) {
			return ch == 'b' ? 0xFF5E5850 : 0xC0262224; // empty
		}
		if (ch == 'w') return shade(c, 0.6);
		if (ch == 'b') return 0xFFF2EBDD;
		return c;
	}

	/** One icon, always filled (the label at the end of a bar). */
	private static void icon(String[] m, int ix, int iy, int base) {
		int dark = shade(base, -0.82), col = argb(base, 0xFF);
		for (int j = 0; j < 9; ++j) {
			String rw = m[j];
			for (int i = 0; i < 9; ++i) {
				char ch = rw.charAt(i);
				if (ch != '.') {
					rect(ix + i, iy + j, ix + i + 1, iy + j + 1,
							ch == 'O' ? dark : ch == 'w' ? shade(base, 0.6) : ch == 'b' ? 0xFFF2EBDD : col);
				}
			}
		}
	}

	/**
	 * Bold and Modern: the row's icon at its outer end, then a bar that fills from the icon inwards.
	 * Bold: black frame, one segment per heart, light top and dark bottom edge. Modern: a plain dark track.
	 */
	private static void bar(int s, int x, int y, boolean mir, int base, String[] ic, double wave, double filled) {
		icon(ic, mir ? x + 72 : x, y, base);
		boolean bold = s == BOLD;
		// the inner part that fills: 70 pixels (Bold) or 71 (Modern)
		int i0, i1, t0, t1;
		if (bold) {
			int b0 = mir ? x : x + 9, b1 = b0 + 72;
			rect(b0 + 1, y + 1, b1 - 1, y + 8, 0xFF26262A);
			i0 = b0 + 1;
			i1 = b1 - 1;
			t0 = y + 1;
			t1 = y + 8;
		} else {
			i0 = mir ? x : x + 10;
			i1 = i0 + 71;
			t0 = y + 1;
			t1 = y + 8;
			rect(i0, t0, i1, t1, 0x90000000);
		}
		int w = i1 - i0;
		for (int k = 0; k < pn; ++k) {
			int a = (int) Math.round(pa[k] * w), b = (int) Math.round(pb[k] * w);
			int sx0 = mir ? i1 - b : i0 + a, sx1 = mir ? i1 - a : i0 + b;
			int c = pc[k];
			rect(sx0, t0, sx1, t1, c);
			rect(sx0, t0, sx1, t0 + 1, shade(c, 0.4));
			if (bold) rect(sx0, t1 - 1, sx1, t1, shade(c, -0.3));
		}
		if (wave >= 0 && filled > 0) {
			int fw = (int) Math.round(filled * w), px = (int) Math.round(wave * fw);
			int sx = mir ? i1 - px - 2 : i0 + px;
			clipL = mir ? i1 - fw : i0;
			clipR = mir ? i1 : i0 + fw;
			rect(sx, t0, sx + 2, t1, 0x70FFFFFF);
			noClip();
		}
		if (bold) {
			for (int k = 1; k < 10; ++k) { // one segment per heart (7 pixels each)
				int dx = i0 + k * 7;
				rect(dx, t0, dx + 1, t1, 0xFF000000);
			}
			int b0 = mir ? x : x + 9;
			frame(b0, y, b0 + 72, y + 9, 0xFF000000);
		}
	}
}
