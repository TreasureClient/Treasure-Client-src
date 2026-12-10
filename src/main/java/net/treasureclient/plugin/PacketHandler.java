package net.treasureclient.plugin;

import java.util.ArrayList;
import java.util.List;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMultiBlockChange;

/**
 * Watches the chunks and block changes the server sends to Treasure Client players, and right
 * after each one sends the real modern blocks in it. Runs on the player's network thread.
 */
final class PacketHandler implements PacketListener {

	private final TreasurePlugin plugin;

	PacketHandler(TreasurePlugin plugin) {
		this.plugin = plugin;
	}

	@Override
	public void onPacketSend(PacketSendEvent event) {
		if (event.isCancelled() || event.getUser() == null || event.getUser().getUUID() == null) return;
		Object type = event.getPacketType();
		if (type != PacketType.Play.Server.CHUNK_DATA && type != PacketType.Play.Server.BLOCK_CHANGE
				&& type != PacketType.Play.Server.MULTI_BLOCK_CHANGE) {
			return;
		}
		Session s = plugin.session(event.getUser().getUUID());
		if (s == null || !s.ready) return;
		try {
			if (type == PacketType.Play.Server.CHUNK_DATA) {
				chunk(event, s);
			} else if (type == PacketType.Play.Server.BLOCK_CHANGE) {
				WrapperPlayServerBlockChange w = new WrapperPlayServerBlockChange(event);
				Vector3i p = w.getBlockPosition();
				if (p.getY() < Session.MIN_Y || p.getY() > Session.MAX_Y) return;
				int n = s.forGlobal(w.getBlockId());
				if (n == 0) return;
				List<int[]> one = new ArrayList<>(1);
				one.add(new int[] { p.getX(), p.getY(), p.getZ(), n });
				event.getTasksAfterSend().add(() -> s.sendBlocks(one));
			} else {
				WrapperPlayServerMultiBlockChange w = new WrapperPlayServerMultiBlockChange(event);
				List<int[]> list = new ArrayList<>();
				for (WrapperPlayServerMultiBlockChange.EncodedBlock b : w.getBlocks()) {
					if (b.getY() < Session.MIN_Y || b.getY() > Session.MAX_Y) continue;
					int n = s.forGlobal(b.getBlockId());
					if (n != 0) list.add(new int[] { b.getX(), b.getY(), b.getZ(), n });
				}
				if (!list.isEmpty()) event.getTasksAfterSend().add(() -> s.sendBlocks(list));
			}
		} catch (Throwable t) {
			plugin.debug("Couldn't read a packet for " + s.name + ": " + t);
		}
	}

	private void chunk(PacketSendEvent event, Session s) {
		WrapperPlayServerChunkData w = new WrapperPlayServerChunkData(event);
		Column col = w.getColumn();
		BaseChunk[] chunks = col.getChunks();
		if (chunks == null) return;
		int firstSection = event.getUser().getMinWorldHeight() >> 4;
		int[] ys = new int[chunks.length];
		int[][] secs = new int[chunks.length][];
		boolean any = false;
		for (int i = 0; i < chunks.length; i++) {
			int sy = firstSection + i;
			ys[i] = sy;
			BaseChunk c = chunks[i];
			if (c == null || c.isEmpty() || (sy << 4) < Session.MIN_Y || (sy << 4) + 15 > Session.MAX_Y) continue;
			int[] out = null;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int n = s.forGlobal(c.getBlockId(x, y, z));
						if (n != 0) {
							if (out == null) out = new int[4096];
							out[(y << 8) | (z << 4) | x] = n;
						}
					}
				}
			}
			if (out != null) {
				secs[i] = out;
				any = true;
			}
		}
		if (any) {
			int cx = col.getX(), cz = col.getZ();
			event.getTasksAfterSend().add(() -> s.sendChunk(cx, cz, ys, secs));
		}
	}

	@Override
	public void onUserDisconnect(UserDisconnectEvent event) {
		if (event.getUser() != null && event.getUser().getUUID() != null) {
			plugin.forget(event.getUser().getUUID());
		}
	}
}
