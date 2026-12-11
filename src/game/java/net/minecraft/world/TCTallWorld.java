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
