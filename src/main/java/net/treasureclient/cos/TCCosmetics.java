package net.treasureclient.cos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.treasureclient.core.Config;
import net.treasureclient.core.Theme;

/**
 * Treasure Client cosmetics: what you're wearing (cape, aura, hat, boots, and what you made in
 * the Maker), and what other Treasure Client players are wearing.
 *
 * A look is one short line, the same in your storage ("tccos") and on the sharing server:
 * {@code c=frost;a=halo;ac=gold;h=crown;hc=natural;b=rocket;bc=natural;bt=1;mk=stars.gold.blue.star.shine;as=normal;sp=normal;acc=ffd76b}
 *
 * Looks are shared through the Treasure Client cosmetics server (see {@link TCShare}), the same one
 * the browser editions use, so players on any edition see each other's cosmetics.
 * Only Treasure Client draws these, so only Treasure Client players see them.
 */
public final class TCCosmetics {

	private TCCosmetics() {
	}

	/** Cape ids in menu order ("none" = your normal Eaglercraft cape, "custom" = the one you made in the Maker). */
	public static final String[] CAPES = { "none", "treasure", "frost", "tropical", "ember", "aurora", "galaxy", "circuit", "theme", "custom" };
	public static final String[] AURAS = { "none", "halo", "orbit", "rising", "ripple", "helix", "custom" };
	/** Aura colours. */
	public static final String[] COLORS = { "theme", "gold", "ice", "aqua", "ember", "violet", "rose", "lime", "white", "rainbow" };
	private static final int[] COLOR_RGB = { 0, 0xFFD76B, 0x7FE9FF, 0x45E3C6, 0xFF7A3C, 0xB38CFF, 0xFF6FA8, 0x9BEA5B, 0xF4F4F4, 0 };
	public static final String[] HATS = { "none", "crown", "tophat", "wizard", "beanie", "catears", "horns", "propeller", "angel", "custom" };
	public static final String[] BOOTS = { "none", "sneakers", "rocket", "winged", "cloud", "frost", "magma", "custom" };
	/** Hat and boots colours ("natural" = the colours they were made with). */
	public static final String[] WEAR_COLORS = { "natural", "theme", "gold", "ice", "aqua", "ember", "violet", "rose", "lime", "white", "black", "rainbow" };
	private static final int[] WEAR_RGB = { 0, 0, 0xFFD76B, 0x7FE9FF, 0x45E3C6, 0xFF7A3C, 0xB38CFF, 0xFF6FA8, 0x9BEA5B, 0xF4F4F4, 0x26262B, 0 };
	public static final String[] SIZES = { "small", "normal", "big" };
	public static final String[] SPEEDS = { "calm", "normal", "lively" };
	/** The Maker's default cape. */
	public static final String DEFAULT_MK = "fade.theme.black.star.shine";

	// the Maker's aura: base.particles.colour1.colour2.height (colours from COLORS)
	public static final String[] AK_BASES = { "none", "ring", "glow", "ripple", "double" };
	public static final String[] AK_PARTS = { "none", "orbit", "rising", "helix", "sparkle", "snow" };
	public static final String[] AK_HEIGHTS = { "low", "waist", "head" };
	public static final String DEFAULT_AK = "ring.sparkle.theme.white.waist";
	// the Maker's hat: base.top.trim.colour1.colour2 (colours from TCCapeArt.PALETTE)
	public static final String[] HK_BASES = { "none", "cap", "beanie", "brim", "crown", "band" };
	public static final String[] HK_TOPS = { "none", "pompom", "cone", "propeller", "ears", "horns", "antenna", "halo" };
	public static final String[] HK_TRIMS = { "none", "stripe", "gems", "stars" };
	public static final String DEFAULT_HK = "cap.pompom.stripe.theme.white";
	// the Maker's boots: shape.extra.trail.colour1.colour2 (colours from TCCapeArt.PALETTE)
	public static final String[] BK_SHAPES = { "sneaker", "boot", "chunky", "cloud" };
	public static final String[] BK_EXTRAS = { "none", "wings", "crystals", "cracks", "nozzle" };
	public static final String[] BK_TRAILS = { "none", "prints", "puffs", "flames", "sparks" };
	public static final String DEFAULT_BK = "sneaker.none.sparks.white.theme";

	public static boolean validAk(String s) {
		return validSpec(s, AK_BASES, AK_PARTS, COLORS, COLORS, AK_HEIGHTS);
	}

	public static boolean validHk(String s) {
		return validSpec(s, HK_BASES, HK_TOPS, HK_TRIMS, TCCapeArt.PALETTE, TCCapeArt.PALETTE);
	}

	public static boolean validBk(String s) {
		return validSpec(s, BK_SHAPES, BK_EXTRAS, BK_TRAILS, TCCapeArt.PALETTE, TCCapeArt.PALETTE);
	}

	/** A Maker design is parts joined with dots, each part from its own list. */
	static boolean validSpec(String s, String[]... lists) {
		if (s == null || s.length() > 80) return false;
		String[] p = s.split("\\.", -1);
		if (p.length != lists.length) return false;
		for (int i = 0; i < p.length; ++i) {
			if (indexOf(lists[i], p[i]) < 0) return false;
		}
		return true;
	}

	/** One player's look. */
	public static final class Look {
		public String cape = "none";
		public String aura = "none";
		public String color = "theme";
		public String hat = "none";
		public String hatColor = "natural";
		public String boots = "none";
		public String bootColor = "natural";
		public boolean trail = true;
		/** The Maker cape: pattern.colour1.colour2.emblem.motion */
		public String mk = DEFAULT_MK;
		public String auraSize = "normal";
		public String auraSpeed = "normal";
		/** The Maker's aura, hat and boots (see DEFAULT_AK etc.). */
		public String ak = DEFAULT_AK, hk = DEFAULT_HK, bk = DEFAULT_BK;
		private String akFrom, hkFrom, bkFrom;
		private String[] akParts, hkParts, bkParts;
		/** Their theme colour (0xRRGGBB), or -1 = yours, live. */
		public int acc = -1;
		/** When they last shared it (minutes since 1970), or -1 if not stamped (an older version). */
		public long seen = -1L;

		public boolean hasCape() {
			return !"none".equals(cape) && TCCapeArt.known(capeArtId());
		}

		public boolean hasAura() {
			return !"none".equals(aura);
		}

		public boolean hasHat() {
			return !"none".equals(hat);
		}

		public boolean hasBoots() {
			return !"none".equals(boots);
		}

		public boolean hasTrail() {
			return this.trail && trailKind() != null;
		}

		/** What the boots leave behind: frost, magma, prints, puffs, flames, sparks, or null. */
		public String trailKind() {
			switch (boots) {
			case "frost": return "frost";
			case "magma": return "magma";
			case "cloud": return "puffs";
			case "rocket": return "flames";
			case "winged": return "sparks";
			case "custom": {
				String t = bkParts()[2];
				return "none".equals(t) ? null : t;
			}
			default: return null;
			}
		}

		/** The trail's colour (0xRRGGBB), or -1 for the boots' own. */
		public int trailTint(long ms) {
			if ("custom".equals(boots)) return TCCapeArt.paletteRgb(bkParts()[4], accent());
			return wearRgb(bootColor, -1, ms);
		}

		/** The Maker designs split into their parts (worked out again only when they change). */
		public String[] akParts() {
			if (ak != akFrom) { akFrom = ak; akParts = ak.split("\\."); }
			return akParts;
		}

		public String[] hkParts() {
			if (hk != hkFrom) { hkFrom = hk; hkParts = hk.split("\\."); }
			return hkParts;
		}

		public String[] bkParts() {
			if (bk != bkFrom) { bkFrom = bk; bkParts = bk.split("\\."); }
			return bkParts;
		}

		/** The id to draw the cape from ("custom:<maker cape>" for the Maker's). */
		public String capeArtId() {
			return "custom".equals(cape) ? "custom:" + mk : cape;
		}

		/** Their theme colour as 0xRRGGBB. */
		public int accent() {
			return acc >= 0 ? acc : Theme.current().a1() & 0xFFFFFF;
		}

		/** The aura colour as 0xRRGGBB right now (rainbow changes over time). */
		public int auraRgb(long timeMs, float offset) {
			return colorRgb(color, timeMs, offset);
		}

		/** An aura colour id (from COLORS) as 0xRRGGBB right now. */
		public int colorRgb(String id, long timeMs, float offset) {
			int i = indexOf(COLORS, id);
			if (i <= 0) return accent();
			if ("rainbow".equals(id)) return rainbow(timeMs, offset);
			return COLOR_RGB[i];
		}

		/** A hat or boots colour as 0xRRGGBB, or the given natural colour. */
		public int wearRgb(String id, int natural, long timeMs) {
			int i = indexOf(WEAR_COLORS, id);
			if (i <= 0) return natural;
			if (i == 1) return accent();
			if ("rainbow".equals(id)) return rainbow(timeMs, 0f);
			return WEAR_RGB[i];
		}

		public float auraScale() {
			int i = indexOf(SIZES, auraSize);
			return i == 0 ? 0.78f : (i == 2 ? 1.28f : 1f);
		}

		public float auraSpeedMul() {
			int i = indexOf(SPEEDS, auraSpeed);
			return i == 0 ? 0.55f : (i == 2 ? 1.7f : 1f);
		}

		/** The one-line form (stored and shared). */
		public String encode() {
			return "c=" + cape + ";a=" + aura + ";ac=" + color + ";h=" + hat + ";hc=" + hatColor + ";b=" + boots + ";bc="
					+ bootColor + ";bt=" + (trail ? "1" : "0") + ";mk=" + mk + ";as=" + auraSize + ";sp=" + auraSpeed + ";acc="
					+ hex6(accent()) + ";ak=" + ak + ";hk=" + hk + ";bk=" + bk;
		}

		public boolean isEmpty() {
			return !hasCape() && !hasAura() && !hasHat() && !hasBoots();
		}
	}

	static int rainbow(long timeMs, float offset) {
		float[] c = TCCapeArt.hsv((timeMs % 7000L) / 7000f + offset, 0.6f, 1f);
		return (TCCapeArt.c8(c[0]) << 16) | (TCCapeArt.c8(c[1]) << 8) | TCCapeArt.c8(c[2]);
	}

	/** Reads a look; unknown names and values are skipped (so older or newer clients never break it). */
	public static Look parse(String s, boolean withAccent) {
		Look l = new Look();
		if (s == null) return l;
		for (String part : s.split("[;\n]")) {
			int eq = part.indexOf('=');
			if (eq <= 0) continue;
			String k = part.substring(0, eq).trim(), v = part.substring(eq + 1).trim();
			setField(l, k, v, withAccent);
		}
		return l;
	}

	/** Sets one field from a key ("c"/"cape", "hc", ...) and a value; false if either isn't known. */
	static boolean setField(Look l, String k, String v, boolean withAccent) {
		switch (k) {
		case "c": case "cape": if (indexOf(CAPES, v) < 0) return false; l.cape = v; return true;
		case "a": case "aura": if (indexOf(AURAS, v) < 0) return false; l.aura = v; return true;
		case "ac": case "color": if (indexOf(COLORS, v) < 0) return false; l.color = v; return true;
		case "h": case "hat": if (indexOf(HATS, v) < 0) return false; l.hat = v; return true;
		case "hc": case "hatc": if (indexOf(WEAR_COLORS, v) < 0) return false; l.hatColor = v; return true;
		case "b": case "boots": if (indexOf(BOOTS, v) < 0) return false; l.boots = v; return true;
		case "bc": case "bootc": if (indexOf(WEAR_COLORS, v) < 0) return false; l.bootColor = v; return true;
		case "bt": case "trail": if (!"1".equals(v) && !"0".equals(v)) return false; l.trail = "1".equals(v); return true;
		case "mk": if (!TCCapeArt.validMaker(v)) return false; l.mk = v; return true;
		case "ak": if (!validAk(v)) return false; l.ak = v; return true;
		case "hk": if (!validHk(v)) return false; l.hk = v; return true;
		case "bk": if (!validBk(v)) return false; l.bk = v; return true;
		case "as": case "asize": if (indexOf(SIZES, v) < 0) return false; l.auraSize = v; return true;
		case "sp": case "aspeed": if (indexOf(SPEEDS, v) < 0) return false; l.auraSpeed = v; return true;
		case "ts":
			if (!withAccent || v.length() > 12) return false;
			try {
				l.seen = Long.parseLong(v);
				return true;
			} catch (NumberFormatException e) {
				return false;
			}
		case "acc":
			if (!withAccent || v.length() != 6) return false;
			try {
				l.acc = Integer.parseInt(v, 16) & 0xFFFFFF;
				return true;
			} catch (NumberFormatException e) {
				return false;
			}
		default: return false;
		}
	}

	static String hex6(int rgb) {
		String h = Integer.toHexString(rgb & 0xFFFFFF);
		while (h.length() < 6) h = "0" + h;
		return h;
	}

	// ------------------------------------------------------------------ yours

	private static Look mine = null;
	/** True once you've picked anything (until then nothing is shared, so your name isn't claimed for nothing). */
	private static boolean everSet = false;

	/** Your own cosmetics. */
	public static Look mine() {
		if (mine == null) {
			String s = Config.get().cosmetics;
			everSet = s != null && !s.isEmpty();
			mine = parse(s, false);
			mine.acc = -1;
		}
		return mine;
	}

	/** True once you've picked anything (until then nothing is shared). */
	static boolean everSet() {
		mine();
		return everSet;
	}

	/** Changes one of your cosmetics ("cape", "aura", "color", "hat", "hatc", "boots", "bootc", "trail", "mk", "ak", "hk", "bk", "asize", "aspeed") and saves it. */
	public static boolean set(String what, String id) {
		Look m = mine();
		if ("acc".equals(what) || !setField(m, what, id, false)) return false;
		// editing a Maker design puts it on
		if ("mk".equals(what)) m.cape = "custom";
		else if ("ak".equals(what)) m.aura = "custom";
		else if ("hk".equals(what)) m.hat = "custom";
		else if ("bk".equals(what)) m.boots = "custom";
		everSet = true;
		Config.get().cosmetics = m.encode();
		Config.get().markDirty();
		return true;
	}

	// ------------------------------------------------------------------ other players

	private static final class Other {
		Look look;
		long at = -1L, askedAt;
		boolean pending;
	}

	private static final Map<String, Other> OTHERS = new HashMap<>();
	private static final List<String> PENDING = new ArrayList<>();
	/** How long another player's look is kept before asking again (they may have changed it). */
	private static final long KEEP_MS = 180_000L;

	/** What a player is wearing (by the name everyone sees), or null for none. Your own name gives yours. */
	public static Look of(String name) {
		if (name == null) return null;
		if (name.equals(myName())) return mine();
		if (!validName(name)) return null;
		String key = name.toLowerCase(java.util.Locale.ROOT);
		Other o = OTHERS.get(key);
		if (o == null) {
			if (OTHERS.size() > 600) OTHERS.clear();
			o = new Other();
			OTHERS.put(key, o);
		}
		long now = System.currentTimeMillis();
		if (o.pending && now - o.askedAt > 20_000L) {
			o.pending = false; // no answer (offline?): try again later
			o.at = now;
		}
		if (!o.pending && (o.at < 0L || now - o.at > KEEP_MS)) {
			o.pending = true;
			o.askedAt = now;
			PENDING.add(name);
		}
		return fresh(o.look, nowMinutes()) ? o.look : null;
	}

	/**
	 * A shared look carries "ts=" (when it was last shared, in minutes since 1970), the same as the
	 * browser editions. While you play, your look is shared again this often, to say you're still here.
	 */
	static final long HEARTBEAT_MIN = 10L;
	/** A look not shared again for this long belongs to someone who left Treasure Client: not drawn. */
	static final long FRESH_MIN = 25L;

	static long nowMinutes() {
		return System.currentTimeMillis() / 60_000L;
	}

	/** True if a shared look was stamped recently (its owner is still on Treasure Client). */
	static boolean fresh(Look l, long nowMin) {
		// a little slack for clocks that are a bit ahead
		return l != null && l.seen >= 0L && nowMin - l.seen <= FRESH_MIN && l.seen - nowMin <= 60L;
	}

	/** Your name, the one other players see (never anything secret: just the account's name). */
	public static String myName() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) return mc.player.getScoreboardName();
		return mc.getUser().getName();
	}

	/** The server's answer for some names ("" = not a Treasure Client player). Client thread only. */
	static void deliver(Map<String, String> looks) {
		long now = System.currentTimeMillis();
		for (Map.Entry<String, String> e : looks.entrySet()) {
			Other o = OTHERS.get(e.getKey().toLowerCase(java.util.Locale.ROOT));
			if (o == null) continue;
			String v = e.getValue();
			Look l = v == null || v.isEmpty() ? null : parse(v, true);
			o.look = l == null || l.isEmpty() ? null : l;
			o.pending = false;
			o.at = now;
		}
	}

	/** Names waiting to be looked up (taken by TCShare). */
	static List<String> takePending() {
		List<String> out = new ArrayList<>(PENDING);
		PENDING.clear();
		return out;
	}

	static boolean validName(String n) {
		if (n == null) return false;
		int len = n.length();
		if (len < 1 || len > 16) return false;
		for (int i = 0; i < len; ++i) {
			char c = n.charAt(i);
			if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_')) return false;
		}
		return true;
	}

	public static int indexOf(String[] a, String v) {
		for (int i = 0; i < a.length; ++i) {
			if (a[i].equals(v)) return i;
		}
		return -1;
	}
}
