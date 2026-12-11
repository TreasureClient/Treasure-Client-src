package net.treasureclient.plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateType;
import com.github.retrooper.packetevents.protocol.world.states.type.StateValue;

/**
 * Turns the server's 1.21 blocks into 1.12 blocks for the tall world (Y -64..-1 and 256..319),
 * where ViaBackwards sends nothing and the plugin has to send every block itself.
 *
 * <p>Uses the 1.12 block table that ships with PacketEvents: for every 1.12 block id + meta it
 * gives the matching modern block type and properties. A 1.21 block becomes the 1.12 state of
 * the same type whose properties match best (so stairs keep their direction, wool its colour).
 * Blocks that didn't exist in 1.12 are sent by name if the client can draw them, otherwise as
 * stone (solid) or air.
 *
 * <p>The table is built once on the main thread; lookups after that are thread-safe.
 */
final class LegacyBlocks {

	/** What to send for one server block. */
	static final class Entry {
		/** 1.12 block state id (block id + meta << 12), or -1 if 1.12 had no such block. */
		final int legacy;
		/** "deepslate[axis=y]", or null. */
		final String modern;
		/** "deepslate", or null. */
		final String base;
		/** For a block 1.12 didn't have and the client can't draw: stone or air. */
		final int fallback;

		Entry(int legacy, String modern, int fallback) {
			this.legacy = legacy;
			this.modern = modern;
			this.base = modern == null ? null : BlockNames.base(modern);
			this.fallback = fallback;
		}
	}

	private static final int STONE = 1, AIR = 0;

	private static final class Candidate {
		final Map<StateValue, Object> data;
		final int legacy;

		Candidate(Map<StateValue, Object> data, int legacy) {
			this.data = data;
			this.legacy = legacy;
		}
	}

	private final BlockNames names;
	private final Map<StateType, List<Candidate>> byType = new HashMap<>();
	private final ConcurrentHashMap<Integer, Entry> cache = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, Integer> idByText = new ConcurrentHashMap<>();
	private volatile ClientVersion server;
	private volatile boolean built;

	LegacyBlocks(BlockNames names) {
		this.names = names;
	}

	/** Reads PacketEvents' 1.12 table. Main thread, once. */
	void build() {
		server = PacketEvents.getAPI().getServerManager().getVersion().toClientVersion();
		for (int id = 1; id < 256; id++) {
			for (int meta = 0; meta < 16; meta++) {
				WrappedBlockState st;
				try {
					st = WrappedBlockState.getByGlobalId(ClientVersion.V_1_12_2, (id << 4) | meta, false);
				} catch (Throwable t) {
					continue;
				}
				if (st == null || st.getGlobalId() == 0 || st.getType() == null) continue; // not a 1.12 block
				byType.computeIfAbsent(st.getType(), k -> new ArrayList<>())
						.add(new Candidate(new HashMap<>(st.getInternalData()), id + (meta << 12)));
			}
		}
		built = true;
	}

	int typeCount() {
		return byType.size();
	}

	/** The entry for a server block id. Any thread. */
	Entry get(int globalId) {
		Entry e = cache.get(globalId);
		if (e == null) {
			e = lookup(globalId);
			cache.put(globalId, e);
		}
		return e;
	}

	/** Server block id for block-state text such as "minecraft:stone" (for chunk snapshots). Any thread. */
	int idOf(String text) {
		Integer v = idByText.get(text);
		if (v == null) {
			int id = 0;
			try {
				WrappedBlockState st = WrappedBlockState.getByString(server, text, false);
				if (st != null) id = st.getGlobalId();
			} catch (Throwable t) {
				// unknown: air
			}
			v = id;
			idByText.put(text, v);
		}
		return v;
	}

	private Entry lookup(int globalId) {
		if (globalId == 0 || !built) return new Entry(AIR, null, AIR);
		String modern = names.stateOf(globalId);
		WrappedBlockState st;
		try {
			st = WrappedBlockState.getByGlobalId(server, globalId, false);
		} catch (Throwable t) {
			st = null;
		}
		if (st == null || st.getType() == null) return new Entry(-1, modern, STONE);
		StateType type = st.getType();
		if (type.isAir()) return new Entry(AIR, null, AIR);
		List<Candidate> list = byType.get(type);
		if (list == null) {
			return new Entry(-1, modern, type.isSolid() ? STONE : AIR);
		}
		Map<StateValue, Object> want = st.getInternalData();
		Candidate best = null;
		int bestScore = -1;
		for (Candidate c : list) {
			int score = 0;
			for (Map.Entry<StateValue, Object> p : c.data.entrySet()) {
				Object v = want.get(p.getKey());
				if (v != null && v.equals(p.getValue())) score++;
			}
			if (score > bestScore) { // ties keep the lowest meta
				best = c;
				bestScore = score;
			}
		}
		return new Entry(best.legacy, modern, STONE);
	}
}
