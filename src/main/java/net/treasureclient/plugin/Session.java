package net.treasureclient.plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;

/**
 * One Treasure Client player. Everything that numbers blocks or sends messages runs on the
 * player's network thread, so the palette always reaches the client before the blocks that use it.
 */
final class Session {

	static final int OP_READY = 1, OP_PALETTE = 2, OP_CHUNK = 3, OP_BLOCKS = 4;
	/** Keep each message under the 32767-byte limit some Eaglercraft proxies use. */
	private static final int MAX_MESSAGE = 30000;
	/** Only this part of the world exists for a 1.12 player. */
	static final int MIN_Y = 0, MAX_Y = 255;

	final UUID uuid;
	final String name;
	final User user;
	final TreasurePlugin plugin;

	/** The modern blocks this player's client can draw (base names, e.g. "deepslate"). */
	volatile Set<String> drawable = Set.of();
	volatile boolean ready;
	int clientProtocol;
	/** The client said (hello flag 1) it can show Y -64..319. */
	volatile boolean tallClient;
	/** That, and the player's current world reaches below 0 or above 255. */
	volatile boolean tallWorld;
	/** Bumped on every world change, so queued work for the old world is dropped. */
	volatile int worldGen;
	/** Chunks this player has (chunk key), so light and block updates elsewhere are skipped. */
	final java.util.Set<Long> loaded = java.util.concurrent.ConcurrentHashMap.newKeySet();
	final Tall.Queue tallQueue = new Tall.Queue();
	/** The player's world from Bukkit (always right; the main thread keeps it current). */
	volatile int bukkitMin, bukkitHeight = -1;
	private volatile boolean warnedHeight;
	volatile int statTall;
	/** Blocks sent below 0 / above 255 by what they became: air, 1.12 block, modern block, stone. */
	final java.util.concurrent.atomic.LongAdder[] tallBlocks = {
			new java.util.concurrent.atomic.LongAdder(), new java.util.concurrent.atomic.LongAdder(),
			new java.util.concurrent.atomic.LongAdder(), new java.util.concurrent.atomic.LongAdder() };
	private final Set<String> incoming = new HashSet<>();

	// network thread only
	private final Map<String, Integer> palette = new HashMap<>();
	private int[] byGlobal = new int[0]; // server block id -> 0 unknown, -1 not drawn, n palette number
	private List<String> fresh = new ArrayList<>();
	volatile int statChunks, statBlocks, statPalette;

	Session(TreasurePlugin plugin, UUID uuid, String name, User user) {
		this.plugin = plugin;
		this.uuid = uuid;
		this.name = name;
		this.user = user;
	}

	/** Collects hello names; returns true once the last part arrived. Main thread. */
	boolean addHello(List<String> names, boolean last) {
		incoming.addAll(names);
		if (!last) return false;
		drawable = Set.copyOf(incoming);
		incoming.clear();
		return true;
	}

	// ------------------------------------------------------------------ network thread

	/** Starts (or restarts) the stream: a new, empty palette on both sides. */
	void start() {
		palette.clear();
		byGlobal = new int[0];
		fresh.clear();
		statPalette = 0;
		send(new Wire().u8(OP_READY).varInt(TreasurePlugin.PROTOCOL));
		ready = true;
		sendWorld();
	}

	/**
	 * The section number of a chunk packet's first section, from how many sections it has.
	 * Bukkit's world height is used when it matches (PacketEvents' dimension data can be wrong
	 * behind a proxy, which put everything 64 blocks off), otherwise PacketEvents'. Integer.MIN_VALUE
	 * if neither matches (then nothing is sent for that chunk rather than something misplaced).
	 */
	int firstSection(int sections) {
		int h = sections << 4;
		if (bukkitHeight == h) {
			if (!warnedHeight && user.getMinWorldHeight() != bukkitMin && user.getTotalWorldHeight() == h) {
				warnedHeight = true;
				plugin.getLogger().warning("PacketEvents says " + name + "'s world starts at Y " + user.getMinWorldHeight()
						+ ", the server says Y " + bukkitMin + ". Using the server's.");
			}
			return bukkitMin >> 4;
		}
		if (user.getTotalWorldHeight() == h) return user.getMinWorldHeight() >> 4;
		return Integer.MIN_VALUE;
	}

	/** Sections in the player's current world (for light updates, which don't say). */
	int sectionCount() {
		int h = bukkitHeight > 0 ? bukkitHeight : user.getTotalWorldHeight();
		return h >> 4;
	}

	static long key(int cx, int cz) {
		return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
	}

	/** Tells a tall-capable client the height of the world it's in now. Network thread. */
	void sendWorld() {
		worldGen++;
		loaded.clear();
		tallQueue.clear();
		if (!tallClient) return;
		int min = user.getMinWorldHeight();
		int height = user.getTotalWorldHeight();
		if (height <= 0) { // not known yet
			min = 0;
			height = 256;
		}
		tallWorld = min < 0 || min + height > 256;
		send(new Wire().u8(Tall.OP_WORLD).varInt(min).varInt(height));
	}

	/** Palette number for a server block id, or 0 if this client doesn't draw it. */
	int forGlobal(int id) {
		if (id < 0) return 0;
		if (id >= byGlobal.length) {
			byGlobal = Arrays.copyOf(byGlobal, Math.max(id + 1, byGlobal.length * 2 + 64));
		}
		int v = byGlobal[id];
		if (v == 0) {
			String st = plugin.names.stateOf(id);
			v = st == null ? -1 : forState(st);
			if (v == 0) v = -1;
			byGlobal[id] = v;
		}
		return v < 0 ? 0 : v;
	}

	/** Palette number for "deepslate[axis=y]", or 0 if this client doesn't draw it. */
	int forState(String state) {
		Integer n = palette.get(state);
		if (n != null) return n;
		if (!drawable.contains(BlockNames.base(state))) return 0;
		int id = palette.size() + 1;
		palette.put(state, id);
		fresh.add(state);
		statPalette = palette.size();
		return id;
	}

	/** Sends any palette entries made since the last call. Must come before the blocks that use them. */
	private void flushPalette() {
		if (fresh.isEmpty()) return;
		List<String> list = fresh;
		fresh = new ArrayList<>();
		int i = 0;
		while (i < list.size()) {
			Wire w = new Wire().u8(OP_PALETTE);
			int start = i, bytes = 0;
			while (i < list.size() && bytes < MAX_MESSAGE - 64) {
				bytes += list.get(i++).length() + 3;
			}
			w.varInt(i - start);
			for (int k = start; k < i; k++) w.str(list.get(k));
			send(w);
		}
	}

	/**
	 * Sends one chunk. sections[i] holds 4096 palette numbers (index y*256 + z*16 + x) for
	 * section number sectionY[i], or null if nothing in it needs changing.
	 */
	void sendChunk(int cx, int cz, int[] sectionY, int[][] sections) {
		flushPalette();
		Wire body = new Wire();
		int count = 0;
		for (int s = 0; s < sections.length; s++) {
			int[] sec = sections[s];
			if (sec == null) continue;
			Wire part = new Wire();
			part.u8(sectionY[s]);
			int i = 0;
			while (i < 4096) {
				int v = sec[i], j = i + 1;
				while (j < 4096 && sec[j] == v) j++;
				part.varInt(j - i).varInt(v);
				i = j;
			}
			if (count > 0 && body.size() + part.size() > MAX_MESSAGE) {
				sendChunkPart(cx, cz, count, body);
				body = new Wire();
				count = 0;
			}
			body.append(part);
			count++;
		}
		if (count > 0) {
			sendChunkPart(cx, cz, count, body);
			statChunks++;
		}
	}

	private void sendChunkPart(int cx, int cz, int count, Wire body) {
		Wire w = new Wire().u8(OP_CHUNK).i32(cx).i32(cz).varInt(count);
		w.append(body);
		send(w);
	}

	/** Sends single blocks: each entry is {x, y, z, palette number}. */
	void sendBlocks(List<int[]> blocks) {
		if (blocks.isEmpty()) return;
		flushPalette();
		int i = 0;
		while (i < blocks.size()) {
			int n = Math.min(blocks.size() - i, 1500);
			Wire w = new Wire().u8(OP_BLOCKS).varInt(n);
			for (int k = i; k < i + n; k++) {
				int[] b = blocks.get(k);
				w.i32(b[0]).i32(b[1]).i32(b[2]).varInt(b[3]);
			}
			send(w);
			i += n;
		}
		statBlocks += blocks.size();
	}

	private void send(Wire w) {
		send(w.bytes());
	}

	/** Any thread. */
	void send(byte[] bytes) {
		user.sendPacketSilently(new WrapperPlayServerPluginMessage(TreasurePlugin.DATA_CHANNEL, bytes));
	}
}
