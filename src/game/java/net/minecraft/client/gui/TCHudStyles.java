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
 * <p>Styles (a hotbar and matching icons; they can be mixed): Minecraft (normal), Clean (separate slot
 * tiles), Strip (one dark strip), Inventory (like the inventory screen), Bold (thick black frame),
 * Treasure (tiles with gold corners), Slim (outlines only). Plain colours and crisp pixels, no texture
 * noise. Health is always red, hunger orange-brown, armor silver and air blue; the picked colour is only
 * for the selected slot.
 *
 * <p>The textures are painted once, when a setting changes (not every frame).
 */
public final class TCHudStyles {

	private TCHudStyles() {
	}

	public static final int MC = 0, CLEAN = 1, STRIP = 2, INVENTORY = 3, BOLD = 4, TREASURE = 5, SLIM = 6;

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
		case "clean": case "glass": case "fade": case "bubble": case "round": return CLEAN;
		case "strip": case "modern": return STRIP;
		case "inventory": case "stone": case "oak": case "retro": case "tiles": return INVENTORY;
		case "bold": case "obsidian": case "neon": case "glow": return BOLD;
		case "treasure": case "gold": case "framed": return TREASURE;
		case "slim": return SLIM;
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

	/** c laid over what is already there (for light lines on a filled bar). */
	private static void over(int x, int y, int c) {
		if (x < 0 || y < 0 || x >= 256 || y >= 256) {
			return;
		}
		int d = T[y * 256 + x];
		double a = (c >>> 24) / 255.0, da = (d >>> 24) / 255.0, oa = a + da * (1 - a);
		if (oa <= 0) {
			return;
		}
		int r = (int) Math.round(((c >> 16 & 255) * a + (d >> 16 & 255) * da * (1 - a)) / oa);
		int g = (int) Math.round(((c >> 8 & 255) * a + (d >> 8 & 255) * da * (1 - a)) / oa);
		int b = (int) Math.round(((c & 255) * a + (d & 255) * da * (1 - a)) / oa);
		T[y * 256 + x] = (int) Math.round(oa * 255) << 24 | r << 16 | g << 8 | b;
	}

	private static void overBox(int x0, int y0, int x1, int y1, int c) {
		for (int y = y0; y <= y1; ++y) for (int x = x0; x <= x1; ++x) over(x, y, c);
	}

	/** Filled box, corners included. */
	private static void box(int x0, int y0, int x1, int y1, int c) {
		for (int y = y0; y <= y1; ++y) for (int x = x0; x <= x1; ++x) px(x, y, c);
	}

	/** A 1 pixel ring, corners included; cut = leave the 4 corner pixels out. */
	private static void ring(int x0, int y0, int x1, int y1, int c, boolean cut) {
		int k = cut ? 1 : 0;
		for (int x = x0 + k; x <= x1 - k; ++x) {
			px(x, y0, c);
			px(x, y1, c);
		}
		for (int y = y0 + 1; y < y1; ++y) {
			px(x0, y, c);
			px(x1, y, c);
		}
	}

	private static final int GOLDT = 0xFFE3B341, GOLDL = 0xFFFFE08A;

	// ---------------------------------------------------------------- hotbar (widgets.png layout)

	private static void paintWidgets(int s, int c) {
		paintBar(s, 0, 0, 9);
		paintSel(s, 0, 22, c);
		paintBar(s, 24, 23, 1); // offhand on the left: the box is x 0..21, y 1..22 of its 29 x 24 cell
		paintBar(s, 60, 23, 1); // offhand on the right: x 7..28
	}

	/** One slot tile (18 x 18, like an inventory slot) with its top-left corner at (x, y). */
	private static void tile(int s, int x, int y) {
		int x1 = x + 17, y1 = y + 17;
		if (s == CLEAN || s == TREASURE) {
			box(x + 1, y + 1, x1 - 1, y1 - 1, s == TREASURE ? 0xC00E0F13 : 0xA81A1D24);
			ring(x, y, x1, y1, s == TREASURE ? 0xD0050507 : 0xC00A0B0E, true);
			overBox(x + 1, y + 1, x1 - 1, y + 1, 0x1CFFFFFF); // a faint light line along the top
			if (s == TREASURE) { // gold corner brackets
				for (int k = 0; k < 4; ++k) {
					int cx = (k & 1) == 0 ? x : x1, cy = k < 2 ? y : y1, dx = (k & 1) == 0 ? 1 : -1, dy = k < 2 ? 1 : -1;
					int top = cy == y ? GOLDL : GOLDT;
					px(cx + dx, cy, top);
					px(cx + 2 * dx, cy, top);
					px(cx, cy + dy, GOLDT);
					px(cx, cy + 2 * dy, GOLDT);
					px(cx, cy, 0);
				}
			}
		} else if (s == INVENTORY) { // the inventory screen's slot
			box(x, y, x1, y1, 0xFF8B8B8B);
			box(x, y, x1 - 1, y, 0xFF373737);
			box(x, y, x, y1 - 1, 0xFF373737);
			box(x + 1, y1, x1, y1, 0xFFFFFFFF);
			box(x1, y + 1, x1, y1, 0xFFFFFFFF);
		} else if (s == BOLD) {
			box(x + 1, y + 1, x1 - 1, y1 - 1, 0xE6202026);
			ring(x, y, x1, y1, 0xFF3E3E46, false);
		} else if (s == SLIM) {
			box(x + 1, y + 1, x1 - 1, y1 - 1, 0x48000000);
			ring(x, y, x1, y1, 0x88FFFFFF, false);
		}
	}

	/** A bar of n slots at (ox, oy): 2 + 20n wide, 22 tall, like the vanilla hotbar (items at 3 + 20l, 3). */
	private static void paintBar(int s, int ox, int oy, int n) {
		int w = 2 + 20 * n, x1 = ox + w - 1;
		if (s == STRIP) {
			box(ox, oy + 1, x1, oy + 20, 0xA6111318);
			overBox(ox + 1, oy + 1, x1 - 1, oy + 1, 0x2AFFFFFF);
			px(ox, oy + 1, 0);
			px(x1, oy + 1, 0);
			px(ox, oy + 20, 0);
			px(x1, oy + 20, 0);
			for (int l = 1; l < n; ++l) {
				overBox(ox + 1 + 20 * l, oy + 6, ox + 1 + 20 * l, oy + 15, 0x22FFFFFF); // short dividers
			}
			return;
		}
		if (s == INVENTORY) { // a little inventory window
			box(ox + 1, oy + 1, x1 - 1, oy + 20, 0xFFC6C6C6);
			ring(ox, oy, x1, oy + 21, 0xFF000000, true);
			box(ox + 1, oy + 1, x1 - 2, oy + 1, 0xFFFFFFFF);
			box(ox + 1, oy + 1, ox + 1, oy + 19, 0xFFFFFFFF);
			box(ox + 2, oy + 20, x1 - 1, oy + 20, 0xFF555555);
			box(x1 - 1, oy + 2, x1 - 1, oy + 20, 0xFF555555);
		}
		if (s == BOLD) {
			box(ox, oy, x1, oy + 21, 0xE6141418);
			ring(ox, oy, x1, oy + 21, 0xFF000000, false);
			ring(ox + 1, oy + 1, x1 - 1, oy + 20, 0xFF000000, false);
		}
		for (int l = 0; l < n; ++l) {
			tile(s, ox + 2 + 20 * l, oy + 2);
		}
	}

	/** The selected slot: 24 x 23 at (ox, oy) in colour c (its slot tile is at 3..20, 3..20). */
	private static void paintSel(int s, int ox, int oy, int c) {
		int full = argb(c, 0xFF), lite = shade(c, 0.4), dark = shade(c, -0.4), out = shade(c, -0.8);
		if (s == STRIP) {
			box(ox + 2, oy + 2, ox + 21, oy + 19, 0x16FFFFFF);
			box(ox + 3, oy + 20, ox + 20, oy + 21, full);
			box(ox + 3, oy + 20, ox + 20, oy + 20, lite);
			return;
		}
		if (s == CLEAN || s == TREASURE) {
			box(ox + 4, oy + 4, ox + 19, oy + 19, argb(c, 0x34));
			ring(ox + 2, oy + 2, ox + 21, oy + 21, full, true);
			ring(ox + 3, oy + 3, ox + 20, oy + 20, argb(c, 0x70), true);
			if (s == CLEAN) {
				box(ox + 8, oy + 22, ox + 15, oy + 22, full); // a small tab under it
			} else {
				px(ox + 1, oy + 1, GOLDL);
				px(ox + 22, oy + 1, GOLDL);
				px(ox + 1, oy + 22, GOLDT);
				px(ox + 22, oy + 22, GOLDT);
			}
			return;
		}
		if (s == SLIM) {
			box(ox + 4, oy + 4, ox + 19, oy + 19, argb(c, 0x30));
			ring(ox + 3, oy + 3, ox + 20, oy + 20, full, false);
			ring(ox + 2, oy + 2, ox + 21, oy + 21, argb(c, 0x60), true);
			return;
		}
		// Inventory and Bold: a thick frame like the vanilla one, in your colour
		ring(ox, oy, ox + 23, oy + 22, out, s == INVENTORY);
		ring(ox + 1, oy + 1, ox + 22, oy + 21, lite, false);
		ring(ox + 2, oy + 2, ox + 21, oy + 20, full, false);
		box(ox + 22, oy + 2, ox + 22, oy + 21, dark);
		box(ox + 2, oy + 21, ox + 22, oy + 21, dark);
		if (s == BOLD) {
			ring(ox + 3, oy + 3, ox + 20, oy + 19, 0xFFF4F4F4, false);
		}
		box(ox + 4, oy + 4, ox + 19, oy + 19, argb(c, s == INVENTORY ? 0x40 : 0x2C));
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
		ICO[CLEAN] = new int[] { 0xFF101216, 0xB01E2128, 0xB02A2E37, 0 };
		ICO[STRIP] = new int[] { 0xFF101216, 0xB01E2128, 0xB02A2E37, 0 };
		ICO[INVENTORY] = new int[] { 0xFF1A1A1A, 0xD0373737, 0xD04A4A4A, 0 };
		ICO[BOLD] = new int[] { 0xFF000000, 0xD81A1A1E, 0xD826262C, 0 };
		ICO[TREASURE] = new int[] { 0xFFD49A1C, 0xD82A1D08, 0xD83A2A0E, 0xFF6E4600 };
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
		int g = argb(XP, 0xFF), gl = shade(XP, 0.42), gd = shade(XP, -0.3);
		if (s == CLEAN || s == TREASURE) {
			box(0, v + 1, 181, v + 3, full ? g : s == TREASURE ? 0xC00E0F13 : 0xA81A1D24);
			if (full) box(0, v + 1, 181, v + 1, gl);
			px(0, v + 1, 0);
			px(181, v + 1, 0);
			px(0, v + 3, 0);
			px(181, v + 3, 0);
			if (s == TREASURE && !full) {
				box(0, v + 1, 0, v + 3, GOLDT);
				box(181, v + 1, 181, v + 3, GOLDT);
			}
		} else if (s == STRIP) {
			box(0, v + 2, 181, v + 3, full ? g : 0x90111318);
			if (full) box(0, v + 2, 181, v + 2, gl);
		} else if (s == INVENTORY || s == BOLD) {
			ring(0, v, 181, v + 4, 0xFF000000, s == INVENTORY);
			box(1, v + 1, 180, v + 3, full ? g : s == INVENTORY ? 0xFF373737 : 0xFF202026);
			if (full) {
				box(1, v + 1, 180, v + 1, gl);
				box(1, v + 3, 180, v + 3, gd);
			}
		} else if (s == SLIM) {
			box(0, v + 1, 181, v + 3, full ? g : 0x60000000);
			if (full) box(0, v + 1, 181, v + 1, gl);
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
