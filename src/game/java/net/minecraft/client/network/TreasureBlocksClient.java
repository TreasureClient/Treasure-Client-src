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
 * Blocks are placed through {@link TuffViaBlocks} (same fast path and chunk waiting).
 */
public final class TreasureBlocksClient {

	private TreasureBlocksClient() {
	}

	public static final String DATA_CHANNEL = "treasure:blocks";
	public static final String HELLO_CHANNEL = "treasure:hello";
	public static final int PROTOCOL = 1;

	private static final int OP_HELLO = 1;
	private static final int OP_READY = 1, OP_PALETTE = 2, OP_CHUNK = 3, OP_BLOCKS = 4;
	/** Keep each hello message well under the 32767-byte plugin message limit. */
	private static final int HELLO_BYTES = 24000;

	/** palette number -> our block state; index 0 is unused ("keep what's there"). */
	private static final List<IBlockState> palette = new ArrayList<IBlockState>();
	private static boolean ready;
	private static int statPalette, statKnown, statChunks, statBlocks;

	/** Called on JoinGame. */
	public static void reset() {
		palette.clear();
		ready = false;
		statPalette = statKnown = statChunks = statBlocks = 0;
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
			nm.sendPacket(new CPacketCustomPayload("REGISTER", new PacketBuffer(Unpooled.wrappedBuffer(reg))));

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
			out.add(n);
			if (n.contains("copper") && !n.startsWith("waxed_")) {
				out.add("waxed_" + n);
			}
		}
		return out;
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
				buf.readVarIntFromBuffer();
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
			default:
				break; // a newer server: ignore what we don't know
			}
		} catch (Throwable t) {
			// ignore a malformed message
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

	private static IBlockState state(int id) {
		return id > 0 && id < palette.size() ? palette.get(id) : null;
	}

	/** One line for the ".viablocks" chat command. */
	public static String status() {
		if (!ready) {
			return null;
		}
		return "[ViaBlocks] Treasure Client plugin connected: " + statKnown + " of " + statPalette
				+ " block types drawn, " + statChunks + " chunks, " + statBlocks + " blocks placed";
	}
}
