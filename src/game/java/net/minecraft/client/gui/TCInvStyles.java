package net.minecraft.client.gui;

import java.util.ArrayList;
import java.util.HashMap;

import net.lax1dude.eaglercraft.opengl.ImageData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

/**
 * Treasure Client 1.7: inventory styles of your Look (chests, furnaces, crafting, the creative tabs, the
 * recipe book and every other inventory screen).
 *
 * <p>Minecraft's inventory pictures are drawn with a few fixed greys: the panel, its light and dark edges,
 * the black outline, the slots and their edges. Each picture is recoloured once, part by part, the first
 * time it is used with a style, and kept: drawing it costs the same as the normal picture. Arrows and the
 * furnace flame (grey shapes that are not slots) get their own colour so they stay easy to see. Anything
 * else (item pictures, buttons, colours from resource packs) is left as it is.
 *
 * <p>Styles: Classic (Minecraft's shapes in your colour), Clean (light and flat, a thin coloured frame),
 * Dark (dark, with a coloured frame), Bold (a panel in your colour with dark slots) and Treasure (dark
 * brown with gold edges). Off (Minecraft) by default.
 */
public class TCInvStyles {

	public static final int MC = 0, CLASSIC = 1, CLEAN = 2, DARK = 3, BOLD = 4, TREASURE = 5;

	public static int style = MC;
	/** The colour (RGB). */
	public static int col = 0xFFD76B;

	public static void reset() {
		style = MC;
		col = 0xFFD76B;
	}

	public static boolean parse(String k, String v) {
		switch (k) {
		case "invStyle":
			switch (v) {
			case "classic": style = CLASSIC; break;
			case "clean": style = CLEAN; break;
			case "dark": style = DARK; break;
			case "bold": style = BOLD; break;
			case "treasure": style = TREASURE; break;
			default: style = MC; break;
			}
			return true;
		case "invColor":
			try {
				col = Integer.parseInt(v.startsWith("#") ? v.substring(1) : v, 16) & 0xFFFFFF;
			} catch (NumberFormatException e) {
				col = 0xFFD76B;
			}
			return true;
		default:
			return false;
		}
	}

	// ---------------------------------------------------------------- colours

	private static int mix(int a, int b, float t) {
		int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t + 0.5F);
		int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t + 0.5F);
		int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t + 0.5F);
		return r << 16 | g << 8 | bl;
	}

	/** Lighter (t > 0, toward white) or darker (t < 0, toward black). */
	private static int shade(int c, float t) {
		return t > 0 ? mix(c, 0xFFFFFF, t) : mix(c, 0, -t);
	}

	private static float lum(int c) {
		return ((c >> 16 & 255) * 0.299F + (c >> 8 & 255) * 0.587F + (c & 255) * 0.114F) / 255.0F;
	}

	// the parts of a picture
	private static final int P = 0, L = 1, D = 2, O = 3, OF = 4, S = 5, E = 6, SL = 7, SI = 8, DEEP = 9, KEEP = -1;

	/** The colour of each part in the current style. */
	private static int[] palette() {
		int c = col;
		int[] p = new int[10];
		switch (style) {
		case CLASSIC: {
			int pn = mix(0xC6C6C6, c, 0.42F);
			p[P] = pn; p[L] = mix(pn, 0xFFFFFF, 0.6F); p[D] = shade(pn, -0.45F); p[O] = 0;
			p[OF] = shade(pn, -0.85F); p[S] = shade(pn, -0.28F); p[E] = shade(pn, -0.62F);
			p[SL] = p[L]; p[SI] = p[S]; p[DEEP] = shade(pn, -0.8F);
			break;
		}
		case CLEAN: {
			int pn = mix(0xF3F4F6, c, 0.05F), sl = mix(0xCDD1D8, c, 0.08F);
			p[P] = pn; p[L] = pn; p[D] = pn; p[O] = shade(c, -0.15F); p[OF] = 0x2A2D33;
			p[S] = sl; p[E] = shade(sl, -0.28F); p[SL] = mix(sl, 0xFFFFFF, 0.55F); p[SI] = shade(c, -0.1F);
			p[DEEP] = 0x2A2D33;
			break;
		}
		case DARK:
			p[P] = 0x262A31; p[L] = 0x323741; p[D] = 0x1B1E23; p[O] = shade(c, -0.1F); p[OF] = 0x0D0E11;
			p[S] = 0x15171B; p[E] = 0x0B0C0E; p[SL] = 0x3C424D; p[SI] = mix(0x3C424D, c, 0.6F); p[DEEP] = 0x101216;
			break;
		case BOLD: {
			int pn = mix(c, 0xFFFFFF, 0.15F);
			p[P] = pn; p[L] = mix(pn, 0xFFFFFF, 0.45F); p[D] = shade(pn, -0.35F); p[O] = 0; p[OF] = 0;
			p[S] = 0x26282E; p[E] = 0x0E0F12; p[SL] = 0x40434B; p[SI] = 0x1A1B20; p[DEEP] = 0x18191D;
			break;
		}
		default: // TREASURE
			p[P] = 0x2A2118; p[L] = c; p[D] = shade(c, -0.55F); p[O] = 0x0E0A05; p[OF] = 0x0D0A06;
			p[S] = 0x1B150E; p[E] = 0x0D0A06; p[SL] = shade(c, -0.35F); p[SI] = shade(c, -0.25F); p[DEEP] = 0x140F09;
			break;
		}
		return p;
	}

	/** Title colour for the current style (0 = keep Minecraft's dark grey). */
	public static int textColour() {
		if (style == MC) {
			return 0;
		}
		int pn = palette()[P];
		if (lum(pn) > 0.5F) {
			return style == BOLD ? 0x202020 : 0;
		}
		return style == TREASURE ? 0xF0DDB0 : 0xE6E6E6;
	}

	/** The colour of the hover square over a slot (ARGB). */
	public static int hover() {
		if (style == MC) {
			return -2130706433; // Minecraft's 0x80FFFFFF
		}
		return 0x80000000 | mix(col, 0xFFFFFF, 0.35F);
	}

	private static int part(int rgb) {
		switch (rgb) {
		case 0xC6C6C6: return P;
		case 0xFFFFFF: return L;
		case 0x555555: return D;
		case 0x000000: return O;
		case 0x8B8B8B: return S;
		case 0x373737: return E;
		case 0x212121: return DEEP;
		default: return KEEP;
		}
	}

	/** Recolours one picture (ARGB pixels) in the current style. */
	private static void recolour(int[] px, int w, int h) {
		int n = w * h;
		int[] cls = new int[n];
		for (int i = 0; i < n; ++i) {
			cls[i] = (px[i] >>> 24) == 0 ? KEEP : part(px[i] & 0xFFFFFF);
		}
		int[] fin = cls.clone();
		for (int y = 0; y < h; ++y) {
			for (int x = 0; x < w; ++x) {
				int i = y * w + x, k = cls[i];
				if (k == L) { // a light edge that touches a slot is the slot's own edge
					if ((x > 0 && cls[i - 1] == S) || (x < w - 1 && cls[i + 1] == S) || (y > 0 && cls[i - w] == S)
							|| (y < h - 1 && cls[i + w] == S)) {
						fin[i] = SL;
					}
				} else if (k == O) { // black with black all around is a filled area (the player box)
					if (x > 0 && x < w - 1 && y > 0 && y < h - 1 && dark(cls[i - 1]) && dark(cls[i + 1])
							&& dark(cls[i - w]) && dark(cls[i + w])) {
						fin[i] = OF;
					}
				}
			}
		}
		// grey shapes that are not slots (they have no slot edge): arrows and the furnace flame
		int[] stack = new int[n];
		boolean[] seen = new boolean[n];
		int[] comp = new int[n];
		for (int s0 = 0; s0 < n; ++s0) {
			if (cls[s0] != S || seen[s0]) {
				continue;
			}
			int cn = 0;
			boolean slot = false;
			int sp = 0;
			stack[sp++] = s0;
			seen[s0] = true;
			while (sp > 0) {
				int i = stack[--sp];
				comp[cn++] = i;
				int x = i % w, y = i / w;
				for (int d = 0; d < 4; ++d) {
					int j;
					if (d == 0) { if (x == 0) continue; j = i - 1; }
					else if (d == 1) { if (x == w - 1) continue; j = i + 1; }
					else if (d == 2) { if (y == 0) continue; j = i - w; }
					else { if (y == h - 1) continue; j = i + w; }
					int cj = cls[j];
					if (cj == E) {
						slot = true;
					} else if (cj == S && !seen[j]) {
						seen[j] = true;
						stack[sp++] = j;
					}
				}
			}
			if (!slot) {
				for (int q = 0; q < cn; ++q) {
					fin[comp[q]] = SI;
				}
			}
		}
		int[] pal = palette();
		for (int i = 0; i < pal.length; ++i) { // this engine's pictures keep red and blue the other way round
			pal[i] = ImageData.swapRB(pal[i]);
		}
		for (int i = 0; i < n; ++i) {
			int k = fin[i];
			if (k != KEEP) {
				px[i] = (px[i] & 0xFF000000) | pal[k];
			}
		}
	}

	private static boolean dark(int k) {
		return k == O || k == DEEP;
	}

	// ---------------------------------------------------------------- swapping the pictures

	private static int pStyle = MC, pCol = -1, gen = 0;
	private static final HashMap<String, ResourceLocation> made = new HashMap<>();
	private static final ArrayList<ResourceLocation> ours = new ArrayList<>();

	/** Resource packs changed: make the pictures again from the new ones. */
	public static void reloaded() {
		pCol = -1;
	}

	private static boolean isInventory(ResourceLocation r) {
		if (!"minecraft".equals(r.getResourceDomain())) {
			return false;
		}
		String p = r.getResourcePath();
		return (p.startsWith("textures/gui/container/") && !p.endsWith("stats_icons.png"))
				|| p.equals("textures/gui/recipe_book.png");
	}

	/**
	 * Called by TextureManager.bindTexture while a style is on: gives the recoloured picture for an
	 * inventory picture, or the same location for anything else. Each location remembers the answer, so
	 * this is two number checks per bind.
	 */
	public static ResourceLocation swap(TextureManager tm, ResourceLocation r) {
		if (style != pStyle || col != pCol) {
			for (int i = 0, m = ours.size(); i < m; ++i) {
				tm.deleteTexture(ours.get(i));
			}
			ours.clear();
			made.clear();
			pStyle = style;
			pCol = col;
			++gen;
		}
		if (r.tcInvGen == gen) {
			return r.tcInvTo;
		}
		ResourceLocation to = r;
		if (isInventory(r)) {
			String key = r.getResourcePath();
			to = made.get(key);
			if (to == null) {
				to = make(tm, r);
				made.put(key, to);
			}
		}
		r.tcInvGen = gen;
		r.tcInvTo = to;
		if (to != r) {
			to.tcInvGen = gen;
			to.tcInvTo = to;
		}
		return to;
	}

	private static ResourceLocation make(TextureManager tm, ResourceLocation r) {
		try {
			IResource res = Minecraft.getMinecraft().getResourceManager().getResource(r);
			ImageData img = TextureUtil.readBufferedImage(res.getInputStream());
			if (img == null || img.pixels == null) {
				return r;
			}
			recolour(img.pixels, img.width, img.height);
			ResourceLocation loc = tm.getDynamicTextureLocation("tc_inv", new DynamicTexture(img));
			ours.add(loc);
			return loc;
		} catch (Throwable e) {
			return r; // the normal picture
		}
	}
}
