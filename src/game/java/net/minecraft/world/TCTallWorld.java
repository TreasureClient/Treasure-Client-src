package net.minecraft.world;

/**
 * Treasure Client: the full 1.18+ overworld height (Y -64 to 319) on servers whose Treasure
 * Client plugin sends it ({@link net.minecraft.client.network.TreasureBlocksClient}).
 *
 * <p>ViaBackwards only lets a 1.12 client see Y 0-255. The plugin sends the sections below and
 * above that separately (blocks and light). Chunks keep their normal 16 sections for 0-255
 * untouched and hold the extra ones beside them ({@code Chunk.tcSection}), so everything that
 * only knows 0-255 (singleplayer, saving, the lighting engine) works exactly as before.
 *
 * <p>Off by default, and only ever on for the multiplayer world (never the singleplayer
 * server), so nothing changes unless the server supports it.
 */
public final class TCTallWorld {

	private TCTallWorld() {
	}

	public static final int MIN_Y = -64;
	public static final int MAX_Y = 320; // exclusive
	public static final int MIN_SECTION = MIN_Y >> 4; // -4
	public static final int MAX_SECTION = MAX_Y >> 4; // 20, exclusive

	/** True while connected to a server that sends the extra heights. */
	public static volatile boolean on;

	/** When we joined the server, when the tall world turned on, and whether the plugin has answered. */
	public static long joinedAt, onAt;
	public static boolean pluginAnswered;
	/** Counters for F3 and ".viablocks". */
	public static int statReceived, statStored, statLight, statNotLoaded, statErrors;
	/** Lowest and highest section number stored (shows if the server's numbering is off). */
	public static int statMinSection = Integer.MAX_VALUE, statMaxSection = Integer.MIN_VALUE;
	public static String lastError;
	/** Blocks (not air) in the sections received: 1.12 blocks, modern blocks, modern names we couldn't draw. */
	public static long statLegacyBlocks, statModernBlocks, statFallbackBlocks;
	/** Renderer: extra-height sections it has, built, built with something to draw. */
	public static int statRenderSections, statBuilt, statMeshed;
	public static String lastFallback;

	public static void resetStats() {
		statReceived = statStored = statLight = statNotLoaded = statErrors = 0;
		statMinSection = Integer.MAX_VALUE;
		statMaxSection = Integer.MIN_VALUE;
		lastError = null;
		statLegacyBlocks = statModernBlocks = statFallbackBlocks = 0;
		statBuilt = statMeshed = 0;
		lastFallback = null;
	}

	/** How long a player waits at most for the extra heights before falling like in vanilla. */
	private static final long WAIT_MS = 10_000L;

	/**
	 * True while the player stands below Y 0 or above Y 255 where the plugin's blocks haven't
	 * arrived yet: hold them still like in a chunk that hasn't loaded, instead of letting them
	 * fall through a floor that's on its way (a 1.18+ superflat floor is at Y -64..-61).
	 */
	public static boolean waiting(net.minecraft.entity.Entity e) {
		if (e == null || e.world == null || !e.world.isRemote || !extra((int) Math.floor(e.posY))) {
			return false;
		}
		long now = System.currentTimeMillis();
		if (!on) {
			// the server may not have said yet whether it has the extra heights
			long since = now - joinedAt;
			if (since >= WAIT_MS) {
				return false;
			}
			return since < 3000L || !pluginAnswered
					&& net.minecraft.client.network.TCServerChannels.hasTreasurePlugin();
		}
		net.minecraft.world.chunk.Chunk c = e.world.getChunkProvider()
				.getLoadedChunk(net.minecraft.util.math.MathHelper.floor(e.posX) >> 4,
						net.minecraft.util.math.MathHelper.floor(e.posZ) >> 4);
		if (c == null) {
			return false; // vanilla waits for the chunk itself
		}
		return !c.tcTallReceived && now - Math.max(c.tcBornAt, onAt) < WAIT_MS;
	}

	/** One line for F3. */
	public static String debugLine() {
		if (!on) {
			return pluginAnswered ? "Full height: off (the server's plugin didn't turn it on)" : null;
		}
		boolean celeritas = org.taumc.celeritas.impl.TreasureCeleritas.isActive();
		return "Full height: " + statReceived + " sections in, " + statStored + " stored"
				+ (statStored > 0 ? " (Y " + (statMinSection << 4) + " to " + ((statMaxSection << 4) + 15) + ")" : "")
				+ ", " + statLight + " light, " + statNotLoaded + " for unloaded chunks, " + statErrors + " errors"
				+ (lastError != null ? " [" + lastError + "]" : "") + ", " + (celeritas ? "Celeritas" : "vanilla");
	}

	/** Short line under the coordinates while the player is below Y 0 or above Y 255 and something is wrong, or null. */
	public static String hudLine(int y) {
		if (!extra(y) || !on && !pluginAnswered) {
			return null;
		}
		if (on && statErrors == 0 && (statStored > 0 || System.currentTimeMillis() - onAt < 30000L)) {
			return null; // all well: the details are on F3
		}
		if (!on) {
			return "Full height: off";
		}
		return "Full height: " + statStored + " sections, " + statMeshed + " drawn, " + statErrors + " errors"
				+ (lastError != null ? " [" + lastError + "]" : "");
	}

	/** Second F3 line: what the blocks were and what the renderer did with them. */
	public static String debugLine2() {
		if (!on) {
			return null;
		}
		boolean celeritas = org.taumc.celeritas.impl.TreasureCeleritas.isActive();
		return "Full height blocks: " + statLegacyBlocks + " 1.12, " + statModernBlocks + " modern, "
				+ statFallbackBlocks + " unknown (drawn as stone)" + (lastFallback != null ? " [" + lastFallback + "]" : "")
				+ (celeritas ? "; renderer: " + statRenderSections + " extra sections, " + statBuilt + " built, "
						+ statMeshed + " with blocks" : "");
	}

	/** True for a Y the 1.12 chunk sections don't cover (below 0 or 256 and up). */
	public static boolean extra(int y) {
		return y < 0 || y >= 256;
	}

	/** Lowest Y that exists in this world. */
	public static int minY(World world) {
		return on && world != null && world.isRemote ? MIN_Y : 0;
	}

	/** One past the highest Y that exists in this world. */
	public static int maxY(World world) {
		return on && world != null && world.isRemote ? MAX_Y : 256;
	}
}
