package net.treasureclient.plugin;

import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.block.data.BlockData;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;

import io.github.retrooper.packetevents.util.SpigotConversionUtil;

/** Turns the server's block ids into block-state text such as "deepslate[axis=y]". Shared by every player. */
final class BlockNames {

	private static final String NONE = "";
	private final ConcurrentHashMap<Integer, String> byId = new ConcurrentHashMap<>();
	private volatile ClientVersion serverVersion;

	/** "deepslate[axis=y]" for a server block id, or null if it can't be named. */
	String stateOf(int globalId) {
		String s = byId.get(globalId);
		if (s == null) {
			s = lookup(globalId);
			byId.put(globalId, s);
		}
		return s == NONE ? null : s;
	}

	private String lookup(int globalId) {
		try {
			ClientVersion v = serverVersion;
			if (v == null) {
				v = PacketEvents.getAPI().getServerManager().getVersion().toClientVersion();
				serverVersion = v;
			}
			WrappedBlockState st = WrappedBlockState.getByGlobalId(v, globalId);
			if (st == null) return NONE;
			BlockData data = SpigotConversionUtil.toBukkitBlockData(st);
			return data == null ? NONE : strip(data.getAsString());
		} catch (Throwable t) {
			return NONE;
		}
	}

	static String strip(String s) {
		return s.startsWith("minecraft:") ? s.substring(10) : s;
	}

	/** "oak_stairs[facing=east]" -> "oak_stairs". */
	static String base(String state) {
		int i = state.indexOf('[');
		return i < 0 ? state : state.substring(0, i);
	}
}
