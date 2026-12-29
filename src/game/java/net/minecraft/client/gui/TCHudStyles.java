package net.minecraft.client.gui;

import java.util.Arrays;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/**
 * Treasure Client 1.7: custom hotbars and health and hunger icons (picked in a Look).
 *
 * <p>Each style is a pixel-art texture made here in code, laid out exactly like Minecraft's own
 * widgets.png (hotbar) and icons.png (hearts, armor, air, food, XP bar), the way a resource pack would
 * do it. The game then draws them with its normal code, so everything stays where players expect it:
 * half hearts, the shake at low health, the regeneration wave, absorption, poison and wither hearts,
 * hardcore, the food jiggle, Saturation Display.
 *
 * <p>Styles (a hotbar and matching icons; they can be mixed): Minecraft (normal), Stone, Oak, Gold,
 * Obsidian, Glass, Slim. Health is always red, hunger orange-brown, armor silver and air blue; the
 * picked colour is only for the selected slot.
 *
 * <p>The textures are painted once, when a setting changes (not every frame).
 */
public final class TCHudStyles {

	private TCHudStyles() {
	}

	public static final int MC = 0, STONE = 1, OAK = 2, GOLD = 3, OBSIDIAN = 4, GLASS = 5, SLIM = 6;

	/** Hotbar style and the selected slot's colour (RGB). */
	public static int hb = MC, hbCol = 0xFFD76B;
	/** Health and hunger style, and their colours (RGB). */
	public static int hh = MC, hpCol = 0xE0303A, foodCol = 0xC77B30;
	/** Numbers next to the rows (custom styles only). */
	public static boolean nums = true;

	public static void reset() {
		hb = MC; hbCol = 0xFFD76B;
		hh = MC; hpCol = 0xE0303A; foodCol = 0xC77B30;
		nums = true;
	}

	private static int style(String v) {
		switch (v) {
		case "stone": case "retro": case "tiles": return STONE;
		case "oak": case "framed": return OAK;
		case "gold": case "treasure": return GOLD;
		case "obsidian": case "bold": case "neon": case "glow": return OBSIDIAN;
		case "glass": case "modern": case "fade": case "bubble": case "round": return GLASS;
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

	// ---------------------------------------------------------------- the textures

	private static DynamicTexture wTex, iTex;
	private static ResourceLocation wLoc, iLoc;
	private static int pHb = -1, pHh = -1, pHbCol, pHp, pFood;

	/** Binds the hotbar texture of the current style (instead of widgets.png). */
	public static void bindWidgets(Minecraft mc) {
		ensure(mc);
		mc.getTextureManager().bindTexture(wLoc);
	}

	/** Binds the icons texture of the current styles (instead of icons.png, for hearts, food, armor, air, XP). */
	public static void bindIcons(Minecraft mc) {
		ensure(mc);
		mc.getTextureManager().bindTexture(iLoc);
	}

	private static void ensure(Minecraft mc) {
		if (wTex == null) {
			wTex = new DynamicTexture(256, 256);
			iTex = new DynamicTexture(256, 256);
			wLoc = mc.getTextureManager().getDynamicTextureLocation("tc_hud_hotbar", wTex);
			iLoc = mc.getTextureManager().getDynamicTextureLocation("tc_hud_icons", iTex);
		}
		if (pHb == hb && pHh == hh && pHbCol == hbCol && pHp == hpCol && pFood == foodCol) {
			return;
		}
		pHb = hb; pHh = hh; pHbCol = hbCol; pHp = hpCol; pFood = foodCol;
		T = wTex.getTextureData();
		Arrays.fill(T, 0);
		if (hb != MC) {
			paintWidgets(hb, hbCol);
		}
		wTex.updateDynamicTexture();
		T = iTex.getTextureData();
		Arrays.fill(T, 0);
		paintIcons(hb, hh, hpCol, foodCol);
		iTex.updateDynamicTexture();
		T = null;
	}

	// ---------------------------------------------------------------- painting helpers

	private static int[] T;

	private static void px(int x, int y, int c) {
		if (x >= 0 && y >= 0 && x < 256 && y < 256) {
			T[y * 256 + x] = c;
		}
	}

	private static int hash(int x, int y, int s) {
		int h = x * 374761393 + y * 668265263 + s * 1274126177;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0x7FFFFFFF) % 1000;
	}

	private static int argb(int rgb, int a) {
		return (a & 255) << 24 | (rgb & 0xFFFFFF);
	}

	/** Lighter (f > 0) or darker (f < 0), fully opaque. */
	private static int shade(int c, double f) {
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, t = f < 0 ? 0 : 255;
		double k = Math.abs(f);
		r = (int) Math.round(r + (t - r) * k);
		g = (int) Math.round(g + (t - g) * k);
		b = (int) Math.round(b + (t - b) * k);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static int pick(int[] pal, int x, int y, int s) {
		return pal[hash(x, y, s) % pal.length];
	}

	// ---------------------------------------------------------------- the materials

	private static final class Mat {
		int out, hi, lo, rimD, rimL, deco, grain, seam, speck, speckIn, streak;
		int[] frame, inn;
	}

	private static final Mat[] MAT = new Mat[7];

	static {
		Mat m = new Mat();
		m.out = 0xFF161616; m.hi = 0xFFA9A9A9; m.lo = 0xFF4A4A4A; m.rimD = 0xFF232323; m.rimL = 0xFF969696;
		m.frame = new int[] { 0xFF6E6E6E, 0xFF787878, 0xFF828282, 0xFF8B8B8B, 0xFF7D7D7D };
		m.inn = new int[] { 0xE6393939, 0xE6404040, 0xE6464646, 0xE63D3D3D };
		MAT[STONE] = m;
		m = new Mat();
		m.out = 0xFF2A190A; m.hi = 0xFFCCA670; m.lo = 0xFF684A25; m.rimD = 0xFF26190C; m.rimL = 0xFF84603A;
		m.deco = 0xFFD9D0BC; m.grain = 0xFF7A5A30; m.seam = 0xE63A2712;
		m.frame = new int[] { 0xFFA07A47, 0xFFAA8550, 0xFFB48F59, 0xFF94703F };
		m.inn = new int[] { 0xE6463019, 0xE64E361D, 0xE6553B21 };
		MAT[OAK] = m;
		m = new Mat();
		m.out = 0xFF4A2E00; m.hi = 0xFFFFF2A0; m.lo = 0xFFA56F05; m.rimD = 0xFF1B1307; m.rimL = 0xFF8E681B;
		m.deco = 0xFFFFFBD6;
		m.frame = new int[] { 0xFFF2C53A, 0xFFEAB62A, 0xFFF9D449, 0xFFE2A81F };
		m.inn = new int[] { 0xE62C2010, 0xE6322511, 0xE6382A14 };
		MAT[GOLD] = m;
		m = new Mat();
		m.out = 0xFF000000; m.hi = 0xFF3E2F5C; m.lo = 0xFF07050B; m.rimD = 0xFF040306; m.rimL = 0xFF33254D;
		m.speck = 0xFF7A54C0; m.speckIn = 0xEE3B2A63;
		m.frame = new int[] { 0xFF150F1E, 0xFF1C1428, 0xFF231A32, 0xFF2B203E };
		m.inn = new int[] { 0xEE0C0911, 0xEE100C17, 0xEE130E1C };
		MAT[OBSIDIAN] = m;
		m = new Mat();
		m.out = 0xC8FFFFFF; m.hi = 0xF0FFFFFF; m.lo = 0xE09EC2CF; m.rimD = 0x90628A99; m.rimL = 0x90FFFFFF;
		m.streak = 0x8CFFFFFF;
		m.frame = new int[] { 0xE0D9EEF5, 0xE0CDE6EF, 0xE0E3F3F8 };
		m.inn = new int[] { 0x2ED2ECF5 };
		MAT[GLASS] = m;
		m = new Mat(); // Slim: only the XP bar uses this
		m.rimD = 0x60000000;
		m.inn = new int[] { 0x60000000 };
		MAT[SLIM] = m;
	}

	// ---------------------------------------------------------------- hotbar (widgets.png layout)

	private static void paintWidgets(int s, int c) {
		paintBar(s, 0, 0, 9);
		paintSel(s, 0, 22, c);
		paintBar(s, 24, 23, 1); // offhand on the left: the box is x 0..21, y 1..22 of its 29 x 24 cell
		paintBar(s, 60, 23, 1); // offhand on the right: x 7..28
	}

	/** A bar of n slots at (ox, oy): 2 + 20n wide, 22 tall, like the vanilla hotbar. */
	private static void paintBar(int s, int ox, int oy, int n) {
		Mat m = MAT[s];
		int w = 2 + 20 * n;
		if (s == SLIM) {
			for (int l = 0; l < n; ++l) {
				int a = 1 + 20 * l;
				for (int y = 1; y <= 20; ++y) {
					for (int x = a; x <= a + 19; ++x) {
						boolean edge = x == a || x == a + 19 || y == 1 || y == 20;
						boolean shadow = !edge && (x == a + 1 || y == 2);
						px(ox + x, oy + y, edge ? 0x80FFFFFF : shadow ? 0x70000000 : 0x50000000);
					}
				}
			}
			return;
		}
		for (int y = 0; y < 22; ++y) {
			for (int x = 0; x < w; ++x) {
				int c;
				int l = x >= 2 ? (x - 2) / 20 : -1, sx = x - 2 - 20 * l;
				boolean inSlot = l >= 0 && l < n && sx < 18 && y >= 2 && y <= 19;
				if (x == 0 || y == 0 || x == w - 1 || y == 21) {
					c = m.out;
				} else if (inSlot) {
					if (sx == 0 || y == 2) {
						c = m.rimD; // set in: shadow on the top and left
					} else if (sx == 17 || y == 19) {
						c = m.rimL;
					} else {
						c = pick(m.inn, x >> 1, y >> 1, s * 7 + 1);
						if (s == OAK && (y - 2) % 6 == 5) c = m.seam;
						if (s == OBSIDIAN && hash(x, y, 91) < 22) c = m.speckIn;
					}
				} else {
					// the frame between and around the slots
					if (y == 1 || x == 1) {
						c = m.hi;
					} else if (y == 20 || x == w - 2) {
						c = m.lo;
					} else {
						c = pick(m.frame, x, y, s * 7 + 3);
						if (s == OAK && hash(x >> 2, y, 33) < 260) c = m.grain;
						if (s == OBSIDIAN && hash(x, y, 77) < 70) c = m.speck;
					}
					if (m.deco != 0 && x >= 20 && x < w - 2 && (x - 20) % 20 <= 1 && (y == 4 || y == 17)) {
						c = m.deco; // nails (Oak) and rivets (Gold) between the slots
					}
				}
				px(ox + x, oy + y, c);
			}
		}
		if (s == GLASS) { // the two light streaks of a glass block, in every slot
			for (int l = 0; l < n; ++l) {
				int a = ox + 3 + 20 * l, b = oy + 3;
				for (int k = 0; k < 4; ++k) px(a + 1 + k, b + 4 - k, m.streak);
				for (int k = 0; k < 6; ++k) px(a + 1 + k, b + 8 - k, m.streak);
			}
		}
	}

	/** The selected slot: 24 x 23 at (ox, oy), in the hotbar colour c. */
	private static void paintSel(int s, int ox, int oy, int c) {
		int lite = shade(c, 0.35), dark = shade(c, -0.35), out = shade(c, -0.78), full = argb(c, 0xFF);
		for (int y = 0; y < 23; ++y) {
			for (int x = 0; x < 24; ++x) {
				int r = Math.min(Math.min(x, 23 - x), Math.min(y, 22 - y)), v;
				if (s == SLIM) {
					v = r == 2 ? full : r == 1 ? argb(c, 0x90) : r >= 3 ? argb(c, 0x30) : 0;
				} else if (r == 0) {
					v = out;
				} else if (r == 1) {
					v = (x == 1 || y == 1) && x < 22 && y < 21 ? lite : dark;
				} else if (r == 2) {
					v = full;
				} else {
					v = argb(c, 0x2C);
				}
				if (v != 0) px(ox + x, oy + y, v);
			}
		}
		if (s == GOLD) {
			px(ox + 1, oy + 1, 0xFFFFFFFF);
			px(ox + 22, oy + 1, 0xFFFFFFFF);
		}
	}

	// ---------------------------------------------------------------- icons (icons.png layout)

	// O = outline, h = shine, l = light, b = colour, d = shadow, w / v = bone
	private static final String[] HEART = { ".OO...OO.", "OhlO.ObbO", "OlbbObbbO", "ObbbbbbdO", "ObbbbbbdO", ".ObbbbdO.",
			"..ObbdO..", "...OdO...", "....O...." };
	private static final String[] FOOD = { "....OOOO.", "...OhlbbO", "..OlbbbbO", "..ObbbbdO", "..ObbbdO.", ".OwdddO..",
			"OwwOOO...", "OwvO.....", ".OO......" };
	private static final String[] CHEST = { ".OO...OO.", "OlbOOObdO", "OhlbbbbdO", "OOlbbbdOO", ".OlbbbdO.", ".ObbbbdO.",
			".ObbbbdO.", ".ObbbddO.", ".OOOOOOO." };
	private static final String[] BUBBLE = { "..OOOOO..", ".OhhbbbO.", "OhlbbbbbO", "OhbbbbbbO", "ObbbbbbdO", "ObbbbbbdO",
			"ObbbbbddO", ".ObbbddO.", "..OOOOO.." };
	private static final String[] POP = { ".........", ".........", "...OOO...", "..OhbbO..", "..ObbdO..", "..ObddO..",
			"...OOO...", ".........", "........." };
	// 7 x 7 for Slim
	private static final String[] HEART7 = { ".OO.OO.", "OhlObbO", "OlbbbdO", "ObbbbdO", ".ObbdO.", "..OdO..", "...O..." };
	private static final String[] FOOD7 = { "...OOO.", "..OhbbO", "..ObbdO", ".OwddO.", "OwwOO..", "OwvO...", ".OO...." };
	private static final String[] CHEST7 = { "OO...OO", "OlOOOdO", "OhbbbdO", ".ObbdO.", ".ObbdO.", ".ObbdO.", ".OOOOO." };
	private static final String[] BUBBLE7 = { ".OOOOO.", "OhhbbbO", "OhbbbbO", "ObbbbdO", "ObbbbdO", "ObbbddO", ".OOOOO." };
	private static final String[] POP7 = { ".......", ".......", "..OOO..", ".ObbdO.", ".ObddO.", "..OOO..", "......." };

	// each icon style: outline, empty inside, empty inside (light part), outline of gold hearts (0 = same)
	private static final int[][] ICO = new int[7][];

	static {
		ICO[STONE] = new int[] { 0xFF141414, 0xD0393939, 0xD04A4A4A, 0 };
		ICO[OAK] = new int[] { 0xFF2A190A, 0xD84E3520, 0xD8644629, 0 };
		ICO[GOLD] = new int[] { 0xFFD49A1C, 0xD82A1D08, 0xD83A2A0E, 0xFF6E4600 };
		ICO[OBSIDIAN] = new int[] { 0xFF050308, 0xD8261A3A, 0xD8352650, 0 };
		ICO[GLASS] = new int[] { 0xF0E4F4FA, 0x50CFE8F2, 0x70FFFFFF, 0xFF4E7280 };
		ICO[SLIM] = new int[] { 0xFF141414, 0xA0202020, 0xA0303030, 0 };
	}

	private static final int POISON = 0x86B03A, WITHER = 0x3A3A40, ABSORB = 0xFFC93A, ARMOR = 0xC4CFDA,
			AIR = 0x5FC2FF, HUNGER = 0x7E9C3A, XP = 0x80D23B, LOST = 0xF2F2F2;

	/**
	 * One icon at (ox, oy). mode: 0 = full, 1 = empty, 2 = empty with a white outline (the hurt blink).
	 * half: 0 = whole, -1 = left half, 1 = right half. outline: 0 = the style's.
	 */
	private static void icon(int st, String[] art, int ox, int oy, int mode, int half, int c, int outline) {
		int n = art.length, d = (9 - n) >> 1, mid = n == 9 ? 4 : 3;
		int[] ic = ICO[st];
		int hcol = shade(c, 0.62), lcol = shade(c, 0.28), bcol = argb(c, 0xFF), dcol = shade(c, -0.38);
		for (int j = 0; j < n; ++j) {
			for (int i = 0; i < n; ++i) {
				char ch = art[j].charAt(i);
				if (ch == '.' || (half < 0 && i > mid) || (half > 0 && i < mid)) {
					continue;
				}
				int v;
				if (ch == 'O') v = mode == 2 ? 0xFFFFFFFF : outline != 0 ? outline : ic[0];
				else if (mode != 0) v = ch == 'h' || ch == 'l' ? ic[2] : ic[1];
				else if (ch == 'h') v = hcol;
				else if (ch == 'l') v = lcol;
				else if (ch == 'd') v = dcol;
				else if (ch == 'w') v = 0xFFF3ECDE;
				else if (ch == 'v') v = 0xFFC9BDA8;
				else v = bcol;
				px(ox + d + i, oy + d + j, v);
			}
		}
	}

	private static void paintIcons(int hbS, int hhS, int hp, int food) {
		if (hbS != MC) {
			paintXp(hbS, 64, false);
			paintXp(hbS, 69, true);
		}
		if (hhS == MC) {
			return;
		}
		boolean sm = hhS == SLIM;
		String[] H = sm ? HEART7 : HEART, F = sm ? FOOD7 : FOOD, A = sm ? CHEST7 : CHEST, B = sm ? BUBBLE7 : BUBBLE,
				P = sm ? POP7 : POP;
		int gold = ICO[hhS][3];
		int[] cols = { hp, POISON, WITHER };
		for (int hc = 0; hc < 2; ++hc) { // normal and hardcore rows (the same art)
			int v = hc * 45;
			icon(hhS, H, 16, v, 1, 0, hp, 0);
			icon(hhS, H, 25, v, 2, 0, hp, 0);
			for (int k = 0; k < 3; ++k) {
				int u = 16 + 36 * k, c = cols[k];
				icon(hhS, H, u + 36, v, 0, 0, c, 0);
				icon(hhS, H, u + 45, v, 0, -1, c, 0);
				icon(hhS, H, u + 54, v, 0, 0, LOST, 0); // the health you just lost
				icon(hhS, H, u + 63, v, 0, -1, LOST, 0);
				icon(hhS, H, u + 144, v, 0, 0, ABSORB, gold);
				icon(hhS, H, u + 153, v, 0, -1, ABSORB, gold);
			}
		}
		// armor (v 9), air (v 18), food (v 27)
		icon(hhS, A, 16, 9, 1, 0, ARMOR, 0);
		icon(hhS, A, 25, 9, 1, 0, ARMOR, 0);
		icon(hhS, A, 25, 9, 0, -1, ARMOR, 0);
		icon(hhS, A, 34, 9, 0, 0, ARMOR, 0);
		icon(hhS, B, 16, 18, 0, 0, AIR, 0);
		icon(hhS, P, 25, 18, 0, 0, AIR, 0);
		icon(hhS, F, 16, 27, 1, 0, food, 0);
		icon(hhS, F, 16 + 13 * 9, 27, 1, 0, HUNGER, 0);
		icon(hhS, F, 52, 27, 0, 0, food, 0);
		icon(hhS, F, 61, 27, 0, 1, food, 0);
		icon(hhS, F, 88, 27, 0, 0, HUNGER, 0);
		icon(hhS, F, 97, 27, 0, 1, HUNGER, 0);
	}

	/** The XP bar (182 x 5 at v), in the hotbar's style. full = the filled part. */
	private static void paintXp(int s, int v, boolean full) {
		Mat m = MAT[s];
		for (int y = 0; y < 5; ++y) {
			for (int x = 0; x < 182; ++x) {
				int c;
				boolean edge = x == 0 || x == 181 || y == 0 || y == 4;
				if (s == SLIM) {
					if (y == 0 || y == 4) continue;
					c = full ? (y == 1 ? shade(XP, 0.4) : argb(XP, 0xFF)) : 0x60000000;
				} else if (edge) {
					c = m.out;
				} else if (!full) {
					c = y == 1 ? m.rimD : pick(m.inn, x >> 1, y, s * 7 + 5) | 0xFF000000;
				} else {
					c = y == 1 ? shade(XP, 0.42) : y == 3 ? shade(XP, -0.3) : argb(XP, 0xFF);
					if (x % 20 == 1 && x > 1 && x < 180) c = shade(XP, -0.45); // notches line up with the slots
				}
				px(x, v + y, c);
			}
		}
	}

	// ---------------------------------------------------------------- numbers

	/** Points to hearts: 17 -> "8.5". */
	private static String half(int pts) {
		return (pts >> 1) + ((pts & 1) != 0 ? ".5" : "");
	}

	/**
	 * Numbers beside the rows: health (+ absorption) and armor on the left, food on the right.
	 * left/right = the rows' outer ends, y = the bottom health row, armorY = the armor row.
	 */
	public static void drawNums(GuiIngame gui, int hp, int absorb, int armor, int food, boolean showFood, int left,
			int right, int y, int armorY) {
		if (!nums) {
			return;
		}
		FontRenderer fr = gui.getFontRenderer();
		String h1 = half(hp), h2 = absorb > 0 ? "+" + half(absorb) : "";
		int tx = left - 3 - fr.getStringWidth(h1) - fr.getStringWidth(h2);
		fr.drawStringWithShadow(h1, tx, y + 1, shade(hpCol, 0.45));
		if (!h2.isEmpty()) {
			fr.drawStringWithShadow(h2, tx + fr.getStringWidth(h1), y + 1, 0xFF000000 | ABSORB);
		}
		if (armor > 0) {
			String a = half(armor);
			fr.drawStringWithShadow(a, left - 3 - fr.getStringWidth(a), armorY + 1, 0xFFE4ECF3);
		}
		if (showFood) {
			fr.drawStringWithShadow(half(food), right + 3, y + 1, shade(foodCol, 0.45));
		}
	}
}
