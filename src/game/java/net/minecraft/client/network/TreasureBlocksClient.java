package net.minecraft.client.network;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.block.ViaBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.util.ResourceLocation;

/**
 * Treasure Client — modern blocks from the Treasure Client server plugin
 * (the {@code Plugin} branch of Treasure-Client-src).
 *
 * <p>On a 1.21 server that 1.12 players join through ViaVersion, every block that
 * didn't exist in 1.12 arrives as a 1.12 look-alike. The plugin sends the real
 * block on top of that, for every block this client can draw.
 *
 * <p>Protocol 1. Strings are a VarInt length plus UTF-8; the first byte of each
 * message is its type.
 * <ul>
 *   <li>The server lists {@code treasure:blocks} in its REGISTER. The client registers
 *       it too and sends one or more {@code treasure:hello} messages:
 *       [1][VarInt protocol][VarInt count][count x String block name][bool last].
 *       The names are the modern blocks this client has models for, so the server
 *       only sends those.</li>
 *   <li>{@code treasure:blocks}, server to client:
 *     <ul>
 *       <li>1 READY: VarInt protocol. Starts a new palette.</li>
 *       <li>2 PALETTE: VarInt count, count x String block state ("deepslate", "oak_stairs[facing=east,...]").
 *           Each entry gets the next number, starting at 1.</li>
 *       <li>3 CHUNK: int chunkX, int chunkZ, VarInt sections, then per section: byte sectionY
 *           and runs of [VarInt length][VarInt palette number] covering its 4096 blocks
 *           (index = y*256 + z*16 + x). Palette number 0 means "keep what's there".</li>
 *       <li>4 BLOCKS: VarInt count, count x [int x][int y][int z][VarInt palette number].</li>
 *     </ul></li>
 * </ul>
 *
 * <p>Protocol 2 adds the full 1.18+ height (Y -64 to 319, see {@link net.minecraft.world.TCTallWorld}).
 * Both sides stay compatible with protocol 1: the client adds a VarInt of flags after the
 * hello's last field (bit 0 = "I can show the tall world"), which a protocol-1 plugin never
 * reads; READY says protocol 2; the new messages are ones a protocol-1 client ignores, and
 * the plugin only sends them to clients that set the flag.
 * <ul>
 *   <li>9 WORLD: VarInt minY, VarInt height. Sent after READY and on every world change.
 *       The tall world is on while it reaches below 0 or above 255.</li>
 *   <li>5 SECTIONS (zlib): VarInt raw length, then the compressed body: int chunkX, int chunkZ,
 *       VarInt count, and per section: byte sectionY, byte flags (1 blocks, 2 sky light,
 *       4 block light, 8 keep the blocks: light only), then if blocks: VarInt palette size,
 *       palette entries, runs of [VarInt length][VarInt palette index] covering 4096 blocks;
 *       then 2048 bytes of sky light and/or 2048 of block light (1.12 nibble order).
 *       Without flags 1 and 8 the section is empty (air).</li>
 *   <li>7 TALL BLOCKS: VarInt count, count x [int x][int y][int z][entry].</li>
 * </ul>
 * An entry is a VarInt tag: even = a 1.12 block state id (block id + meta &lt;&lt; 12) shifted
 * left one bit; odd (1) = a String with a modern block state follows.
 * Blocks are placed through {@link TuffViaBlocks} (same fast path and chunk waiting).
 */
public final class TreasureBlocksClient {

	private TreasureBlocksClient() {
	}

	public static final String DATA_CHANNEL = "treasure:blocks";
	public static final String HELLO_CHANNEL = "treasure:hello";
	public static final int PROTOCOL = 2;
	/** Hello flag: this client can show Y -64 to 319. */
	private static final int FLAG_TALL = 1;

	private static final int OP_HELLO = 1;
	private static final int OP_READY = 1, OP_PALETTE = 2, OP_CHUNK = 3, OP_BLOCKS = 4;
	private static final int OP_SECTIONS = 5, OP_TALL_BLOCKS = 7, OP_WORLD = 9;
	/** Largest unpacked SECTIONS body we accept (a full chunk with light is about 70 KB). */
	private static final int MAX_RAW = 1 << 20;
	/** Keep each hello message well under the 32767-byte plugin message limit. */
	private static final int HELLO_BYTES = 24000;

	/** palette number -> our block state; index 0 is unused ("keep what's there"). */
	private static final List<IBlockState> palette = new ArrayList<IBlockState>();
	private static boolean ready;
	private static int statPalette, statKnown, statChunks, statBlocks, statTall;
	/** Modern block state text -> our block state, for the tall world messages. */
	private static final java.util.HashMap<String, IBlockState> modern = new java.util.HashMap<String, IBlockState>();

	/** Called on JoinGame. */
	public static void reset() {
		palette.clear();
		modern.clear();
		waiting.clear();
		ready = false;
		statPalette = statKnown = statChunks = statBlocks = statTall = 0;
		net.minecraft.world.TCTallWorld.resetStats();
		setTall(false);
	}

	/** Turns the tall world on or off; the terrain renderer is rebuilt for the new height. */
	private static void setTall(boolean tall) {
		if (net.minecraft.world.TCTallWorld.on == tall) {
			return;
		}
		net.minecraft.world.TCTallWorld.on = tall;
		if (tall) {
			net.minecraft.world.TCTallWorld.onAt = System.currentTimeMillis();
		}
		Minecraft mc = Minecraft.getMinecraft();
		if (mc != null && mc.world != null && mc.renderGlobal != null) {
			mc.renderGlobal.loadRenderers();
		}
	}

	public static boolean isReady() {
		return ready;
	}

	/** The server listed {@link #DATA_CHANNEL}: register it and say which blocks we can draw. */
	static void sendHello(NetworkManager nm) {
		if (nm == null || !net.minecraft.client.gui.TreasureMods.viaEnabled()) {
			return;
		}
		try {
			byte[] reg = (DATA_CHANNEL).getBytes(StandardCharsets.UTF_8);
			nm.sendPacket(new CPacketCustomPayload("REGISTER", new PacketBuffer(Unpooled.wrappedBuffer(reg).writerIndex(reg.length))));

			List<String> names = drawableNames();
			int i = 0;
			do {
				List<String> part = new ArrayList<String>();
				int bytes = 0;
				while (i < names.size() && bytes < HELLO_BYTES) {
					String n = names.get(i++);
					part.add(n);
					bytes += n.length() + 2;
				}
				PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
				buf.writeByte(OP_HELLO);
				buf.writeVarIntToBuffer(PROTOCOL);
				buf.writeVarIntToBuffer(part.size());
				for (int k = 0; k < part.size(); k++) {
					buf.writeString(part.get(k));
				}
				buf.writeBoolean(i >= names.size());
				buf.writeVarIntToBuffer(FLAG_TALL); // protocol 2; a protocol-1 plugin stops reading before this
				nm.sendPacket(new CPacketCustomPayload(HELLO_CHANNEL, buf));
			} while (i < names.size());
		} catch (Throwable t) {
			// never let this break joining
		}
	}

	/** Every modern block we registered (ViaBlocks), plus waxed copper, which looks the same. */
	private static List<String> drawableNames() {
		List<String> out = new ArrayList<String>();
		for (Block b : Block.REGISTRY) {
			if (Block.getIdFromBlock(b) < ViaBlocks.FIRST_ID) {
				continue;
			}
			ResourceLocation rl = Block.REGISTRY.getNameForObject(b);
			if (rl == null) {
				continue;
			}
			String n = rl.getResourcePath();
			if (b instanceof net.minecraft.block.BlockViaGen) {
				continue; // below: a block that takes several ids is one name
			}
			addName(out, n);
		}
		// leaf litter, cherry stairs, candles, signs... (older look-alikes of the same name come first)
		for (net.minecraft.block.BlockViaGen.Type t : net.minecraft.block.BlockViaGen.TYPES) {
			addName(out, t.name);
		}
		return out;
	}

	private static void addName(List<String> out, String n) {
		if (out.contains(n)) {
			return;
		}
		out.add(n);
		if ((n.contains("copper") || n.endsWith("lightning_rod")) && !n.startsWith("waxed_")) {
			out.add("waxed_" + n);
		}
	}

	/** A {@code treasure:blocks} message. */
	public static void handleData(PacketBuffer buf) {
		if (!net.minecraft.client.gui.TreasureMods.viaEnabled()) {
			return;
		}
		try {
			int op = buf.readUnsignedByte();
			switch (op) {
			case OP_READY:
				buf.readVarIntFromBuffer(); // the plugin's protocol; WORLD follows from protocol 2 on
				net.minecraft.world.TCTallWorld.pluginAnswered = true;
				palette.clear();
				palette.add(null); // number 0 = keep what's there
				ready = true;
				break;
			case OP_PALETTE: {
				int n = buf.readVarIntFromBuffer();
				for (int i = 0; i < n; i++) {
					IBlockState st = TuffViaBlocks.resolve("minecraft:" + buf.readStringFromBuffer(1024));
					palette.add(st);
					statPalette++;
					if (st != null) {
						statKnown++;
					}
				}
				break;
			}
			case OP_CHUNK:
				readChunk(buf);
				break;
			case OP_BLOCKS: {
				int n = buf.readVarIntFromBuffer();
				for (int i = 0; i < n; i++) {
					int x = buf.readInt(), y = buf.readInt(), z = buf.readInt();
					IBlockState st = state(buf.readVarIntFromBuffer());
					if (st != null) {
						TuffViaBlocks.placeState(x, y, z, st);
						statBlocks++;
					}
				}
				break;
			}
			case OP_WORLD: {
				int minY = buf.readVarIntFromBuffer();
				int height = buf.readVarIntFromBuffer();
				setTall(minY < 0 || minY + height > 256);
				break;
			}
			case OP_SECTIONS:
				readSections(buf);
				break;
			case OP_TALL_BLOCKS:
				readTallBlocks(buf);
				break;
			default:
				break; // a newer server: ignore what we don't know
			}
		} catch (Throwable t) {
			// ignore a malformed message, but count it for F3
			net.minecraft.world.TCTallWorld.statErrors++;
			String m = t.getClass().getSimpleName() + (t.getMessage() != null ? ": " + t.getMessage() : "");
			net.minecraft.world.TCTallWorld.lastError = m.length() > 60 ? m.substring(0, 60) : m;
		}
		TuffViaBlocks.flushDirty(Minecraft.getMinecraft());
	}

	private static void readChunk(PacketBuffer buf) {
		int cx = buf.readInt(), cz = buf.readInt();
		int sections = buf.readVarIntFromBuffer();
		int x0 = cx << 4, z0 = cz << 4;
		statChunks++;
		for (int s = 0; s < sections; s++) {
			int y0 = buf.readByte() << 4;
			int idx = 0;
			while (idx < 4096) {
				int run = buf.readVarIntFromBuffer();
				int id = buf.readVarIntFromBuffer();
				if (run <= 0 || idx + run > 4096) {
					return; // broken data
				}
				IBlockState st = id == 0 ? null : state(id);
				if (st != null) {
					for (int k = idx; k < idx + run; k++) {
						TuffViaBlocks.placeState(x0 + (k & 15), y0 + (k >> 8), z0 + ((k >> 4) & 15), st);
					}
					statBlocks += run;
				}
				idx += run;
			}
			// one redraw per section keeps big chunks from piling up
			TuffViaBlocks.flushDirty(Minecraft.getMinecraft());
		}
	}

	// ---------------------------------------------------------------- tall world (protocol 2)

	/** A modern block we couldn't resolve: a stone that is a distinct object, so it can be counted. */
	private static final IBlockState TALL_FALLBACK = net.minecraft.init.Blocks.STONE.getDefaultState()
			.withProperty(net.minecraft.block.BlockStone.VARIANT, net.minecraft.block.BlockStone.EnumType.STONE);
	/** Kinds of the last palette read: 0 air, 1 1.12, 2 modern, 3 unknown. */
	private static int lastKind;

	/** One palette entry of a tall world message. */
	private static IBlockState entry(PacketBuffer buf) {
		int tag = buf.readVarIntFromBuffer();
		if ((tag & 1) == 0) {
			IBlockState legacy = Block.getStateById(tag >>> 1);
			lastKind = legacy.getBlock() == net.minecraft.init.Blocks.AIR ? 0 : 1;
			return legacy;
		}
		String s = buf.readStringFromBuffer(1024);
		IBlockState st = modern.get(s);
		if (st == null) {
			st = TuffViaBlocks.resolve("minecraft:" + s);
			if (st == null) {
				st = TALL_FALLBACK; // shouldn't happen: we said we draw it
				net.minecraft.world.TCTallWorld.lastFallback = s.length() > 40 ? s.substring(0, 40) : s;
			}
			modern.put(s, st);
		}
		lastKind = st == TALL_FALLBACK ? 3 : 2;
		return st;
	}

	private static void readSections(PacketBuffer msg) throws java.io.IOException {
		int rawLen = msg.readVarIntFromBuffer();
		if (rawLen <= 0 || rawLen > MAX_RAW) {
			return;
		}
		byte[] packed = new byte[msg.readableBytes()];
		msg.readBytes(packed);
		byte[] raw = new byte[rawLen];
		if (net.lax1dude.eaglercraft.EaglerZLIB.inflateFull(packed, raw) != rawLen) {
			net.minecraft.world.TCTallWorld.statErrors++;
			net.minecraft.world.TCTallWorld.lastError = "couldn't unpack";
			return;
		}
		// Treasure Client: Eaglercraft's Unpooled.wrappedBuffer(byte[]) leaves the write position at 0
		// (real Netty puts it at the end), so the buffer looks empty and checked reads fail. Set it.
		readSectionBody(raw);
	}

	/** Unpacked SECTIONS bodies for chunks that hadn't arrived yet, applied when they do. */
	private static final java.util.HashMap<Long, List<byte[]>> waiting = new java.util.HashMap<Long, List<byte[]>>();
	private static final int MAX_WAITING_CHUNKS = 512;

	/** A chunk arrived (or was sent again): apply full-height sections that came before it. */
	public static void onChunkLoaded(int cx, int cz) {
		if (waiting.isEmpty()) {
			return;
		}
		List<byte[]> list = waiting.remove(Long.valueOf(((long) cx << 32) ^ (cz & 0xFFFFFFFFL)));
		if (list == null) {
			return;
		}
		for (int i = 0; i < list.size(); i++) {
			try {
				readSectionBody(list.get(i));
			} catch (Throwable t) {
				net.minecraft.world.TCTallWorld.statErrors++;
			}
		}
	}

	private static void readSectionBody(byte[] raw) {
		PacketBuffer buf = new PacketBuffer(Unpooled.wrappedBuffer(raw).writerIndex(raw.length));
		Minecraft mc = Minecraft.getMinecraft();
		int cx = buf.readInt(), cz = buf.readInt();
		int count = buf.readVarIntFromBuffer();
		net.minecraft.world.chunk.Chunk chunk = mc.world == null ? null
				: mc.world.getChunkProvider().getLoadedChunk(cx, cz);
		if ((chunk == null || chunk.isEmpty()) && mc.world != null && net.minecraft.world.TCTallWorld.on) {
			// the chunk isn't here yet: keep the sections until it is
			Long key = Long.valueOf(((long) cx << 32) ^ (cz & 0xFFFFFFFFL));
			List<byte[]> list = waiting.get(key);
			if (list == null) {
				if (waiting.size() >= MAX_WAITING_CHUNKS) {
					net.minecraft.world.TCTallWorld.statNotLoaded++;
					return;
				}
				list = new ArrayList<byte[]>(2);
				waiting.put(key, list);
			}
			list.add(raw);
			net.minecraft.world.TCTallWorld.statNotLoaded++;
			return;
		}
		boolean sky = mc.world != null && !mc.world.provider.getHasNoSky();
		statChunks++;
		for (int n = 0; n < count; n++) {
			int sy = buf.readByte();
			int flags = buf.readUnsignedByte();
			IBlockState[] blocks = null;
			if ((flags & 1) != 0) {
				int size = buf.readVarIntFromBuffer();
				if (size <= 0 || size > 4096) {
					return;
				}
				IBlockState[] pal = new IBlockState[size];
				int[] kind = new int[size];
				for (int i = 0; i < size; i++) {
					pal[i] = entry(buf);
					kind[i] = lastKind;
				}
				blocks = new IBlockState[4096];
				int idx = 0;
				while (idx < 4096) {
					int run = buf.readVarIntFromBuffer(), p = buf.readVarIntFromBuffer();
					if (run <= 0 || idx + run > 4096 || p < 0 || p >= size) {
						return; // broken data
					}
					java.util.Arrays.fill(blocks, idx, idx + run, pal[p]);
					if (kind[p] == 1) {
						net.minecraft.world.TCTallWorld.statLegacyBlocks += run;
					} else if (kind[p] == 2) {
						net.minecraft.world.TCTallWorld.statModernBlocks += run;
					} else if (kind[p] == 3) {
						net.minecraft.world.TCTallWorld.statFallbackBlocks += run;
					}
					idx += run;
				}
			}
			net.minecraft.world.TCTallWorld.statReceived++;
			byte[] skyLight = null, blockLight = null;
			if ((flags & 2) != 0) {
				skyLight = new byte[2048];
				buf.readBytes(skyLight);
			}
			if ((flags & 4) != 0) {
				blockLight = new byte[2048];
				buf.readBytes(blockLight);
			}
			if (chunk == null || chunk.isEmpty() || !net.minecraft.world.TCTallWorld.on
					|| !net.minecraft.world.TCTallWorld.extra(sy << 4)
					|| sy < net.minecraft.world.TCTallWorld.MIN_SECTION
					|| sy >= net.minecraft.world.TCTallWorld.MAX_SECTION) {
				if (chunk == null || chunk.isEmpty()) {
					net.minecraft.world.TCTallWorld.statNotLoaded++;
				}
				continue; // not loaded here (any more), or not a tall-world section
			}
			try {
				placeSection(mc, chunk, sy, flags, blocks, sky ? skyLight : null, blockLight, sky);
			} catch (Exception e) {
				// this section is already read: keep going with the others
				net.minecraft.world.TCTallWorld.statErrors++;
				String m = "Y " + (sy << 4) + " " + e.getClass().getSimpleName() + ": " + e.getMessage();
				net.minecraft.world.TCTallWorld.lastError = m.length() > 60 ? m.substring(0, 60) : m;
			}
		}
	}

	private static void placeSection(Minecraft mc, net.minecraft.world.chunk.Chunk chunk, int sy, int flags,
			IBlockState[] blocks, byte[] skyLight, byte[] blockLight, boolean sky) {
		int x0 = chunk.xPosition << 4, y0 = sy << 4, z0 = chunk.zPosition << 4;
		net.minecraft.world.chunk.storage.ExtendedBlockStorage sec;
		if ((flags & 8) != 0) {
			sec = chunk.tcSectionOrNew(sy); // light only
			net.minecraft.world.TCTallWorld.statLight++;
		} else {
			chunk.tcTallReceived = true;
			net.minecraft.world.TCTallWorld.statStored++;
			net.minecraft.world.TCTallWorld.statMinSection = Math.min(net.minecraft.world.TCTallWorld.statMinSection, sy);
			net.minecraft.world.TCTallWorld.statMaxSection = Math.max(net.minecraft.world.TCTallWorld.statMaxSection, sy);
			// a whole new section: drop the old one's chests, signs ...
			java.util.List<net.minecraft.util.math.BlockPos> gone = new ArrayList<net.minecraft.util.math.BlockPos>();
			for (net.minecraft.util.math.BlockPos p : chunk.getTileEntityMap().keySet()) {
				if (p.getY() >> 4 == sy) {
					gone.add(p);
				}
			}
			for (int i = 0; i < gone.size(); i++) {
				mc.world.removeTileEntity(gone.get(i));
			}
			sec = new net.minecraft.world.chunk.storage.ExtendedBlockStorage(y0, sky);
			if (sky && sy >= 16) {
				java.util.Arrays.fill(sec.getSkylightArray().getData(), (byte) 0xFF);
			}
			if (blocks != null) {
				for (int k = 0; k < 4096; k++) {
					IBlockState st = blocks[k];
					if (st != null && st.getBlock() != net.minecraft.init.Blocks.AIR) {
						sec.set(k & 15, k >> 8, (k >> 4) & 15, st);
					}
				}
			}
			chunk.tcSetSection(sy, sec);
			if (blocks != null) {
				for (int k = 0; k < 4096; k++) {
					IBlockState st = blocks[k];
					if (st != null && st.getBlock() instanceof net.minecraft.block.ITileEntityProvider) {
						chunk.tcEnsureTileEntity(new net.minecraft.util.math.BlockPos(x0 + (k & 15), y0 + (k >> 8),
								z0 + ((k >> 4) & 15)), st);
					}
				}
			}
			statTall++;
		}
		if (skyLight != null) {
			sec.setSkylightArray(new net.minecraft.world.chunk.NibbleArray(skyLight));
		}
		if (blockLight != null) {
			sec.setBlocklightArray(new net.minecraft.world.chunk.NibbleArray(blockLight));
		}
		// redraw this section and its neighbours (their faces and light touch it)
		mc.renderGlobal.markBlockRangeForRenderUpdate(x0 - 1, y0 - 1, z0 - 1, x0 + 16, y0 + 16, z0 + 16);
	}

	private static void readTallBlocks(PacketBuffer buf) {
		Minecraft mc = Minecraft.getMinecraft();
		int n = buf.readVarIntFromBuffer();
		for (int i = 0; i < n; i++) {
			int x = buf.readInt(), y = buf.readInt(), z = buf.readInt();
			IBlockState st = entry(buf);
			if (mc.world == null || st == null || !net.minecraft.world.TCTallWorld.on
					|| mc.world.getChunkProvider().getLoadedChunk(x >> 4, z >> 4) == null) {
				continue;
			}
			mc.world.invalidateRegionAndSetBlock(new net.minecraft.util.math.BlockPos(x, y, z), st);
			statBlocks++;
		}
	}

	private static IBlockState state(int id) {
		return id > 0 && id < palette.size() ? palette.get(id) : null;
	}

	/** One line for the ".viablocks" chat command. */
	public static String status() {
		if (!ready) {
			return null;
		}
		return "[ViaBlocks] Treasure Client plugin connected: " + statKnown + " of " + statPalette
				+ " block types drawn, " + statChunks + " chunks, " + statBlocks + " blocks placed" + (net.minecraft.world.TCTallWorld.on ? ", tall world on (Y -64 to 319, "
						+ statTall + " extra sections; " + net.minecraft.world.TCTallWorld.debugLine() + ")" : "");
	}
}
