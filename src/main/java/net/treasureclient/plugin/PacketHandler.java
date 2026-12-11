package net.treasureclient.plugin;

import java.util.ArrayList;
import java.util.List;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.event.UserDisconnectEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.protocol.world.chunk.LightData;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMultiBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUnloadChunk;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateLight;

/**
 * Watches the chunks, light and block changes the server sends to Treasure Client players, and
 * right after each one sends what ViaBackwards can't show them: modern blocks in Y 0..255
 * (protocol 1) and everything below 0 and above 255 (protocol 2, tall world). Runs on the
 * player's network thread; the tall-world scanning runs on {@link Tall}'s pool.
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
				&& type != PacketType.Play.Server.MULTI_BLOCK_CHANGE && type != PacketType.Play.Server.UPDATE_LIGHT
				&& type != PacketType.Play.Server.UNLOAD_CHUNK && type != PacketType.Play.Server.JOIN_GAME
				&& type != PacketType.Play.Server.RESPAWN) {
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
				int id = w.getBlockId();
				if (p.getY() >= Session.MIN_Y && p.getY() <= Session.MAX_Y) {
					int n = s.forGlobal(id);
					if (n == 0) return;
					List<int[]> one = new ArrayList<>(1);
					one.add(new int[] { p.getX(), p.getY(), p.getZ(), n });
					event.getTasksAfterSend().add(() -> s.sendBlocks(one));
				} else if (s.tallWorld && Tall.tallSection(p.getY() >> 4)) {
					List<int[]> one = new ArrayList<>(1);
					one.add(new int[] { p.getX(), p.getY(), p.getZ(), id });
					tallBlocks(event, s, one);
				}
			} else if (type == PacketType.Play.Server.MULTI_BLOCK_CHANGE) {
				WrapperPlayServerMultiBlockChange w = new WrapperPlayServerMultiBlockChange(event);
				List<int[]> list = new ArrayList<>();
				List<int[]> tall = new ArrayList<>();
				for (WrapperPlayServerMultiBlockChange.EncodedBlock b : w.getBlocks()) {
					if (b.getY() >= Session.MIN_Y && b.getY() <= Session.MAX_Y) {
						int n = s.forGlobal(b.getBlockId());
						if (n != 0) list.add(new int[] { b.getX(), b.getY(), b.getZ(), n });
					} else if (s.tallWorld && Tall.tallSection(b.getY() >> 4)) {
						tall.add(new int[] { b.getX(), b.getY(), b.getZ(), b.getBlockId() });
					}
				}
				if (!list.isEmpty()) event.getTasksAfterSend().add(() -> s.sendBlocks(list));
				if (!tall.isEmpty()) tallBlocks(event, s, tall);
			} else if (type == PacketType.Play.Server.UPDATE_LIGHT) {
				if (s.tallWorld) light(event, s);
			} else if (type == PacketType.Play.Server.UNLOAD_CHUNK) {
				WrapperPlayServerUnloadChunk w = new WrapperPlayServerUnloadChunk(event);
				s.loaded.remove(Session.key(w.getChunkX(), w.getChunkZ()));
			} else {
				// JOIN_GAME / RESPAWN: a new world, maybe a different height
				event.getTasksAfterSend().add(s::sendWorld);
			}
		} catch (Throwable t) {
			plugin.debug("Couldn't read a packet for " + s.name + ": " + t);
		}
	}

	private void tallBlocks(PacketSendEvent event, Session s, List<int[]> blocks) {
		int gen = s.worldGen;
		event.getTasksAfterSend().add(() -> s.tallQueue.submit(() -> {
			if (s.worldGen != gen || !s.tallWorld) return;
			List<int[]> keep = new ArrayList<>(blocks.size());
			for (int[] b : blocks) {
				if (s.loaded.contains(Session.key(b[0] >> 4, b[2] >> 4))) keep.add(b);
			}
			if (!keep.isEmpty()) Tall.sendBlocks(s, keep);
		}));
	}

	private void chunk(PacketSendEvent event, Session s) {
		WrapperPlayServerChunkData w = new WrapperPlayServerChunkData(event);
		Column col = w.getColumn();
		BaseChunk[] chunks = col.getChunks();
		if (chunks == null) return;
		int firstSection = s.firstSection(chunks.length);
		if (firstSection == Integer.MIN_VALUE) {
			plugin.debug("Chunk with " + chunks.length + " sections doesn't match " + s.name + "'s world; skipped.");
			return;
		}
		int cx = col.getX(), cz = col.getZ();

		// Y 0..255: modern blocks on top of what ViaBackwards sent (protocol 1)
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
			event.getTasksAfterSend().add(() -> s.sendChunk(cx, cz, ys, secs));
		}

		// below 0 and above 255: everything, with light (protocol 2)
		if (s.tallWorld) {
			LightData ld = w.getLightData();
			int gen = s.worldGen;
			event.getTasksAfterSend().add(() -> {
				s.loaded.add(Session.key(cx, cz));
				s.tallQueue.submit(() -> tallChunk(s, gen, cx, cz, firstSection, chunks, ld));
			});
		}
	}

	/** Pool thread: encode and send the tall sections of one chunk. */
	private static void tallChunk(Session s, int gen, int cx, int cz, int firstSection, BaseChunk[] chunks,
			LightData ld) {
		if (s.worldGen != gen || !s.loaded.contains(Session.key(cx, cz))) return;
		List<Wire> parts = new ArrayList<>();
		for (int i = 0; i < chunks.length; i++) {
			int sy = firstSection + i;
			if (!Tall.tallSection(sy)) continue;
			BaseChunk c = chunks[i];
			Tall.Blocks blocks = c == null || c.isEmpty() ? null : c::getBlockId;
			int bit = i + 1; // light masks start one section below the world
			byte[] sky = ld == null ? null
					: Tall.light(ld.getSkyLightMask(), ld.getEmptySkyLightMask(), ld.getSkyLightArray(), bit);
			byte[] bl = ld == null ? null
					: Tall.light(ld.getBlockLightMask(), ld.getEmptyBlockLightMask(), ld.getBlockLightArray(), bit);
			parts.add(Tall.section(s, sy, blocks, false, sky, bl));
		}
		Tall.sendSections(s, cx, cz, parts);
		s.statTall++;
	}

	private void light(PacketSendEvent event, Session s) {
		WrapperPlayServerUpdateLight w = new WrapperPlayServerUpdateLight(event);
		LightData ld = w.getLightData();
		if (ld == null) return;
		int cx = w.getX(), cz = w.getZ();
		int sections = s.sectionCount();
		int firstSection = s.firstSection(sections);
		if (firstSection == Integer.MIN_VALUE) return;
		int gen = s.worldGen;
		event.getTasksAfterSend().add(() -> s.tallQueue.submit(() -> {
			if (s.worldGen != gen || !s.loaded.contains(Session.key(cx, cz))) return;
			List<Wire> parts = new ArrayList<>();
			for (int i = 0; i < sections; i++) {
				int sy = firstSection + i;
				if (!Tall.tallSection(sy)) continue;
				int bit = i + 1;
				byte[] sky = Tall.light(ld.getSkyLightMask(), ld.getEmptySkyLightMask(), ld.getSkyLightArray(), bit);
				byte[] bl = Tall.light(ld.getBlockLightMask(), ld.getEmptyBlockLightMask(), ld.getBlockLightArray(), bit);
				if (sky != null || bl != null) parts.add(Tall.section(s, sy, null, true, sky, bl));
			}
			Tall.sendSections(s, cx, cz, parts);
		}));
	}

	@Override
	public void onUserDisconnect(UserDisconnectEvent event) {
		if (event.getUser() != null && event.getUser().getUUID() != null) {
			plugin.forget(event.getUser().getUUID());
		}
	}
}
