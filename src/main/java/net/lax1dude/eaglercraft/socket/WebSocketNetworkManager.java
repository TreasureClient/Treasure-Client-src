package net.lax1dude.eaglercraft.socket;

import java.io.IOException;
import java.util.List;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.lax1dude.eaglercraft.internal.EnumEaglerConnectionState;
import net.lax1dude.eaglercraft.internal.IWebSocketClient;
import net.lax1dude.eaglercraft.internal.IWebSocketFrame;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

/**
 * Copyright (c) 2022-2024 lax1dude. All Rights Reserved.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT,
 * INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * 
 */
public class WebSocketNetworkManager extends NetworkManager {

	protected final IWebSocketClient webSocketClient;

	/**
	 * Treasure Client (C2ME smooth chunk loading): when the server sends a big
	 * burst (joining a game sends hundreds of chunk and entity packets at once),
	 * only a few ms of packets are handled per frame and the rest wait for the
	 * next frame, in the same order. The world loads in over a few frames
	 * instead of freezing the game for a moment.
	 *
	 * The time limit is per frame, not per game tick: a slow frame that runs
	 * several ticks to catch up used to get the full limit for each one, which
	 * itself caused spikes. Packets are also handled every frame (like vanilla,
	 * which runs them as scheduled tasks each frame), so the small limit still
	 * keeps up. The limit grows when packets pile up, so the game never falls
	 * far behind the server. Anything before you are in a world is handled all
	 * at once. Set from the "c2me" setting.
	 */
	public static boolean tcSpreadBursts = true;
	/**
	 * Set while a game tick reads packets: then every waiting packet is handled first,
	 * like vanilla, so the tick never sends movement or replies based on old server state
	 * (anti-cheats kick for that). Only the frames between ticks spread packets out.
	 */
	public static boolean tcDrainAll;

	/**
	 * Fast Ping (Treasure Client): the server measures your ping with keep-alive packets.
	 * A normal Java client answers them the moment they arrive (on its network thread),
	 * but here they used to wait in the queue for a game tick or for the packets before
	 * them, which added a frame, a tick or a whole backlog to your ping. Now each one is
	 * answered as soon as the browser hands it over. Nothing else changes order.
	 */
	public static boolean tcFastPing = true;
	public static int tcPingsAnswered;
	private int tcKeepAliveId = -2;

	/** Moves newly arrived packets into the queue, answering keep-alive pings on the spot. */
	private void tcIntake() {
		List<IWebSocketFrame> pkts = webSocketClient.getNextBinaryFrames();
		if (pkts == null) {
			return;
		}
		net.minecraft.client.TCLagMonitor.packets += pkts.size(); // Treasure Client: lag monitor
		boolean fast = tcFastPing && isChannelOpen() && packetState == net.minecraft.network.EnumConnectionState.PLAY
				&& nethandler instanceof net.minecraft.client.network.NetHandlerPlayClient;
		for (int k = 0, n = pkts.size(); k < n; ++k) {
			IWebSocketFrame f = pkts.get(k);
			// a keep-alive is its packet id (1 byte) plus an 8-byte number
			if (fast && f.getLength() == 9 && tcAnswerPing(f)) {
				continue;
			}
			tcBacklog.add(f);
		}
	}

	private boolean tcAnswerPing(IWebSocketFrame f) {
		try {
			if (tcKeepAliveId == -2) {
				tcKeepAliveId = packetState.getPacketId(EnumPacketDirection.CLIENTBOUND,
						new net.minecraft.network.play.server.SPacketKeepAlive());
			}
			byte[] b = f.getByteArray();
			if (b.length != 9 || b[0] != tcKeepAliveId) {
				return false;
			}
			long id = 0L;
			for (int k = 1; k < 9; ++k) {
				id = (id << 8) | (b[k] & 0xFFL);
			}
			sendPacket(new net.minecraft.network.play.client.CPacketKeepAlive(id));
			++tcPingsAnswered;
			long w = net.lax1dude.eaglercraft.EagRuntime.steadyTimeMillis() - f.getTimestamp();
			if (w >= 0L && w < 600000L) {
				++tcPingN;
				if (w > tcPingMaxMs) tcPingMaxMs = w;
			}
			return true;
		} catch (Throwable t) {
			tcKeepAliveId = -1; // can't tell which packet is a keep-alive: leave them to the normal path
			return false;
		}
	}

	/** Called at the very start of every frame, the earliest the game can answer a ping. */
	public void tcAnswerPings() {
		if (nethandler != null && tcFastPing) {
			tcIntake();
		}
	}
	/**
	 * Treasure Client plugin: a modern block arrives twice, first as a 1.12 look-alike (a chunk or
	 * block change) and in the very next message as the real block. If a frame is drawn between the
	 * two, the wrong block flashes. So both are always handled in the same go: the time limits below
	 * never cut between them, and when the look-alike is the last packet that has arrived, it waits a
	 * moment for what follows it.
	 */
	private static final long TC_PAIR_WAIT_NS = 35000000L;
	private static final byte[] TC_BLOCKS_CHANNEL = net.minecraft.client.network.TreasureBlocksClient.DATA_CHANNEL
			.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
	private int[] tcPairIds; // chunk, multi block change, block change, plugin message
	private IWebSocketFrame tcPairHeld;
	private long tcPairSince;

	private boolean tcPairing() {
		if (!net.minecraft.client.network.TreasureBlocksClient.isReady()
				|| packetState != net.minecraft.network.EnumConnectionState.PLAY
				|| !(nethandler instanceof net.minecraft.client.network.NetHandlerPlayClient)) {
			return false;
		}
		if (tcPairIds == null) {
			int[] ids = new int[] { -1, -1, -1, -1 };
			try {
				ids[0] = packetState.getPacketId(EnumPacketDirection.CLIENTBOUND,
						new net.minecraft.network.play.server.SPacketChunkData());
				ids[1] = packetState.getPacketId(EnumPacketDirection.CLIENTBOUND,
						new net.minecraft.network.play.server.SPacketMultiBlockChange());
				ids[2] = packetState.getPacketId(EnumPacketDirection.CLIENTBOUND,
						new net.minecraft.network.play.server.SPacketBlockChange());
				ids[3] = packetState.getPacketId(EnumPacketDirection.CLIENTBOUND,
						new net.minecraft.network.play.server.SPacketCustomPayload());
			} catch (Throwable t) {
				ids[3] = -1; // can't tell: handle packets the normal way
			}
			tcPairIds = ids;
		}
		return tcPairIds[3] >= 0;
	}

	/** A packet that can hold look-alikes. (A single block that became air never does: no wait for those.) */
	private boolean tcIsLookAlike(byte[] b) {
		if (b.length < 2) {
			return false;
		}
		if (b[0] == tcPairIds[2]) {
			return b[b.length - 1] != 0 || b.length != 10; // id, position (8 bytes), block state
		}
		return b[0] == tcPairIds[0] || b[0] == tcPairIds[1];
	}

	/** The plugin's "these are the real blocks" messages: palette, chunk or blocks. */
	private boolean tcIsRealBlocks(byte[] b) {
		int n = TC_BLOCKS_CHANNEL.length;
		if (b.length < n + 3 || b[0] != tcPairIds[3] || b[1] != n) {
			return false;
		}
		for (int i = 0; i < n; ++i) {
			if (b[i + 2] != TC_BLOCKS_CHANNEL[i]) {
				return false;
			}
		}
		return b[n + 2] >= 2 && b[n + 2] <= 4;
	}

	/** True when the next packet is a look-alike whose real blocks may still be on their way. */
	private boolean tcWaitForPair() {
		IWebSocketFrame head = tcBacklog.peek();
		if (head == null || !isChannelOpen() || !tcPairing() || !tcIsLookAlike(head.getByteArray())) {
			return false;
		}
		boolean first = true;
		for (IWebSocketFrame f : tcBacklog) {
			if (!first && !tcIsRealBlocks(f.getByteArray())) {
				tcPairHeld = null;
				return false; // something else follows already, so nothing is missing
			}
			first = false;
		}
		long now = net.lax1dude.eaglercraft.EagRuntime.nanoTime();
		if (tcPairHeld != head) {
			tcPairHeld = head;
			tcPairSince = now;
		}
		if (now - tcPairSince < TC_PAIR_WAIT_NS) {
			return true;
		}
		tcPairHeld = null;
		return false;
	}

	/** True when the next packet belongs to the one just handled: don't stop for this frame yet. */
	private boolean tcPairContinues() {
		IWebSocketFrame head = tcBacklog.peek();
		return head != null && tcPairing() && tcIsRealBlocks(head.getByteArray());
	}

	private static final int TC_MAX_BACKLOG = 4000;
	private static final long TC_TICK_DRAIN_NS = 10000000L;
	private int tcPosLookId = -2;

	/**
	 * How many queued packets must be handled so that every server teleport (or anything we
	 * can't identify) waiting in the queue has been handled; 0 when none is waiting.
	 */
	private int tcPacketsThroughTeleport() {
		try {
			if (tcPosLookId == -2) {
				tcPosLookId = packetState.getPacketId(EnumPacketDirection.CLIENTBOUND,
						new net.minecraft.network.play.server.SPacketPlayerPosLook());
			}
			if (tcPosLookId < 0 || tcPosLookId > 127) {
				return Integer.MAX_VALUE;
			}
			int i = 0, last = 0;
			for (IWebSocketFrame f : tcBacklog) {
				++i;
				byte[] b = f.getByteArray();
				if (b.length == 0 || (b[0] & 0x80) != 0 || b[0] == tcPosLookId) {
					last = i;
				}
			}
			return last;
		} catch (Throwable t) {
			tcPosLookId = -1;
			return Integer.MAX_VALUE;
		}
	}
	private static final int TC_MIN_PER_FRAME = 8;
	private static long tcFrameUsedNs;
	private static int tcFrameHandled;
	private final java.util.ArrayDeque<IWebSocketFrame> tcBacklog = new java.util.ArrayDeque<IWebSocketFrame>();

	/** Called at the start of every frame: resets this frame's packet time. */
	public static void tcFrameStart() {
		tcFrameUsedNs = 0L;
		tcFrameHandled = 0;
		tcFrameFull = false;
	}

	/** A slow packet (a map chunk) ran past this frame's packet time: the rest waits for the next frame. */
	private static boolean tcFrameFull;
	/** A packet slower than this (map chunks are 1-4 ms on a slow device) doesn't count toward the minimum. */
	private static final long TC_HEAVY_NS = 1000000L;

	/** Packet time allowed per frame, more when packets are piling up. */
	/** Video Settings: packet time per frame (more when packets pile up). */
	public static long tcBaseBudgetNs = 4000000L;

	/**
	 * Treasure Client: packet time per frame while FPS Reducer (idle) or Dynamic FPS (window not
	 * focused) holds the frame rate down, else 0. Those frames wait most of their time anyway.
	 * They used to get the same few ms as a 60 fps frame, so at 10 fps or less on a busy server
	 * packets arrived faster than they were handled. After a few minutes AFK thousands were
	 * waiting, and the game froze for seconds at a time to catch up (5 fps, 5 s ping).
	 */
	public static long tcHeldDownBudgetNs;

	/** The longest a frame spends on packets when thousands are waiting (it used to have no limit). */
	private static final long TC_CATCH_UP_NS = 40000000L;

	private static long tcBudgetNs(int backlog) {
		// Treasure Client: Frame Pacing gives packets less time while frames are missing the refresh
		long base = net.minecraft.client.TCFramePacer.packetBudgetNs(tcBaseBudgetNs);
		if (tcHeldDownBudgetNs > base) base = tcHeldDownBudgetNs;
		if (backlog >= TC_MAX_BACKLOG) return Math.max(base * 4L, TC_CATCH_UP_NS);
		if (backlog < 200) return base;
		if (backlog < 1000) return base * 2L;
		return base * 4L;
	}

	/** True while packets are waiting for a later frame. */
	/**
	 * Treasure Client: the oldest a server message may get before the game handles it, whatever
	 * the packet time per frame says. The server's ping checks (anti-cheat transactions, which
	 * ArchMC's "Ping: You" shows) are answered in order with everything else, so every message
	 * that waits adds to your ping and makes you look laggy to other players. Packet time per
	 * frame was cut when the device got hot (Frame Pacing, Lighter When Hot), and nothing kept
	 * the waiting messages from getting old. Now a frame keeps handling packets while the oldest
	 * one waiting is older than this, up to TC_CATCH_UP_NS more.
	 */
	private static final long TC_MAX_AGE_MS = 100L;

	/** True when the oldest message waiting arrived more than TC_MAX_AGE_MS ago. */
	private boolean tcHeadIsOld(long nowMs) {
		IWebSocketFrame h = tcBacklog.peek();
		return h != null && nowMs - h.getTimestamp() > TC_MAX_AGE_MS;
	}

	// Treasure Client (.lag "Network"): from a message arriving in the browser until the game handled it
	public static long tcNetN, tcNetSumMs, tcNetMaxMs;
	/** the same for the server's ping checks (transactions) and keep-alives */
	public static long tcTxN, tcTxSumMs, tcTxMaxMs, tcPingN, tcPingMaxMs;
	/** what the game sent, and the most bytes seen waiting in the browser to go out */
	public static long tcSentBytes, tcSentPkts;
	public static int tcUpMaxBytes = -1;
	/** when these counts started (joining a server or the last .lag) */
	public static long tcNetSince = -1L;
	private long tcUpCheckAt;

	private static void tcNoteWait(IWebSocketFrame f, Object pkt) {
		long w = net.lax1dude.eaglercraft.EagRuntime.steadyTimeMillis() - f.getTimestamp();
		if (w < 0L || w > 600000L) {
			return;
		}
		++tcNetN;
		tcNetSumMs += w;
		if (w > tcNetMaxMs) tcNetMaxMs = w;
		if (pkt instanceof net.minecraft.network.play.server.SPacketConfirmTransaction) {
			++tcTxN;
			tcTxSumMs += w;
			if (w > tcTxMaxMs) tcTxMaxMs = w;
		}
	}

	/** Treasure Client (.lag): packets waiting right now. */
	public int tcBacklogSize() {
		return tcBacklog.size();
	}

	public boolean tcHasBacklog() {
		return !tcBacklog.isEmpty() || webSocketClient.availableBinaryFrames() > 0;
	}

	public WebSocketNetworkManager(IWebSocketClient webSocketClient) {
		super(webSocketClient.getCurrentURI());
		this.webSocketClient = webSocketClient;
		this.temporaryBuffer.tcToRealServer = true; // Treasure Client: modern creative items (PacketBuffer)
		tcNetN = tcNetSumMs = tcNetMaxMs = tcTxN = tcTxSumMs = tcTxMaxMs = tcPingN = tcPingMaxMs = 0L;
		tcSentBytes = tcSentPkts = 0L;
		tcUpMaxBytes = -1;
		tcNetSince = net.lax1dude.eaglercraft.EagRuntime.steadyTimeMillis(); // Treasure Client (.lag "Network")
	}

	public void connect() {
	}

	public EnumEaglerConnectionState getConnectStatus() {
		return webSocketClient.getState();
	}

	public void closeChannel(ITextComponent reason) {
		webSocketClient.close();
		if(nethandler != null) {
			nethandler.onDisconnect(reason);
		}
		clientDisconnected = true;
	}

	public void processReceivedPackets() throws IOException {
		if(nethandler == null) return;
		if(webSocketClient.availableStringFrames() > 0) {
			logger.warn("discarding {} string frames recieved on a binary connection", webSocketClient.availableStringFrames());
			webSocketClient.clearStringFrames();
		}
		long tcIn = net.lax1dude.eaglercraft.EagRuntime.nanoTime();
		tcIntake(); // Treasure Client: Fast Ping answers keep-alives while queueing the rest
		net.minecraft.client.TCLagMonitor.addLogic(net.minecraft.client.TCLagMonitor.L_NET, tcIn);
		if(tcBacklog.isEmpty()) {
			return;
		}

		// Treasure Client: also when thousands are waiting. That used to handle the whole queue in one
		// frame with no time limit, which froze the game for seconds on a slow device, and more
		// piled up meanwhile; now such frames get up to 40 ms of packets (TC_CATCH_UP_NS) instead.
		boolean spread = !tcDrainAll && tcSpreadBursts && isChannelOpen()
				&& nethandler instanceof net.minecraft.client.network.NetHandlerPlayClient;
		long start = net.lax1dude.eaglercraft.EagRuntime.nanoTime();
		long tcStartMs = net.lax1dude.eaglercraft.EagRuntime.steadyTimeMillis();
		if (tcStartMs - tcUpCheckAt >= 250L) {
			tcUpCheckAt = tcStartMs;
			int up = webSocketClient.tcBufferedAmount();
			if (up > tcUpMaxBytes) tcUpMaxBytes = up;
		}
		long deadline = start + tcBudgetNs(tcBacklog.size()) - tcFrameUsedNs;
		if (spread && (tcFrameFull || tcFrameHandled >= TC_MIN_PER_FRAME) && start >= deadline
				&& !tcHeadIsOld(tcStartMs)) {
			return; // this frame's packet time is used up (and nothing waiting is old yet)
		}
		// Treasure Client: a tick handles what's waiting, but shares this frame's packet time: a tick
		// used to add up to 10 ms of chunks on top of the frame's own packet time (25+ ms frames
		// when a duel's map arrives). Never less than 2 ms, so a tick always gets something done.
		long tickBudget = Math.min(TC_TICK_DRAIN_NS, Math.max(2000000L, tcBudgetNs(tcBacklog.size()) - tcFrameUsedNs));
		int handled = 0;
		boolean mustDrain = false;
		int drainLeft = 0; // packets still to handle up to the last queued teleport
		IWebSocketFrame next;
		while(!tcWaitForPair() && (next = tcBacklog.poll()) != null) {
			++debugPacketCounter;
			long tcT = net.lax1dude.eaglercraft.EagRuntime.nanoTime();
			int tcPart = net.minecraft.client.TCLagMonitor.L_OTHER_PKTS;
			Object tcPkt = null;
			try {
				byte[] asByteArray = next.getByteArray();
				ByteBuf nettyBuffer = Unpooled.buffer(asByteArray, asByteArray.length);
				nettyBuffer.writerIndex(asByteArray.length);
				PacketBuffer input = new PacketBuffer(nettyBuffer);
				int pktId = input.readVarIntFromBuffer();
				
				Packet pkt;
				try {
					pkt = packetState.getPacket(EnumPacketDirection.CLIENTBOUND, pktId);
				}catch(IllegalAccessException | InstantiationException ex) {
					throw new IOException("Recieved a packet with type " + pktId + " which is invalid!");
				}
				
				if(pkt == null) {
					throw new IOException("Recieved packet type " + pktId + " which is undefined in state " + packetState);
				}
				
				try {
					pkt.readPacketData(input);
				}catch(Throwable t) {
					throw new IOException("Failed to read packet type '" + pkt.getClass().getSimpleName() + "'", t);
				}
				
				tcPart = net.minecraft.client.TCLagMonitor.packetPart(pkt);
				tcPkt = pkt;
				try {
					pkt.processPacket(nethandler);
				}catch(Throwable t) {
					logger.error("Failed to process {}! It'll be skipped for debug purposes.", pkt.getClass().getSimpleName());
					logger.error(t);
				}
				
			}catch(Throwable t) {
				logger.error("Failed to process websocket frame {}! It'll be skipped for debug purposes.", debugPacketCounter);
				logger.error(t);
			}
			net.minecraft.client.TCLagMonitor.addLogic(tcPart, tcT); // Treasure Client: lag monitor
			net.minecraft.client.TCLagMonitor.addPacketType(tcPkt, net.lax1dude.eaglercraft.EagRuntime.nanoTime() - tcT);
			tcNoteWait(next, tcPkt); // Treasure Client (.lag "Network")
			// at least a few packets per frame, then stop once this frame's time is used up
			++handled;
			long tcNowNs = net.lax1dude.eaglercraft.EagRuntime.nanoTime();
			boolean tcPair = tcPairContinues(); // the real blocks for what was just placed come next
			boolean tcOld = tcNowNs - start < TC_CATCH_UP_NS
					&& tcHeadIsOld(net.lax1dude.eaglercraft.EagRuntime.steadyTimeMillis());
			if(!tcPair && !tcOld && spread && tcNowNs > deadline) {
				if (tcFrameHandled + handled >= TC_MIN_PER_FRAME) {
					break;
				}
				// the minimum of 8 packets a frame is for small packets: 8 map chunks in a row on a
				// slow device made one frame 25+ ms long
				if (tcNowNs - tcT > TC_HEAVY_NS) {
					tcFrameFull = true;
					break;
				}
			}
			// Treasure Client: a tick handles everything waiting (so it never moves you from before a
			// server teleport), but a huge burst (a duel's worth of chunks) is cut off after ~10 ms
			// when no teleport is waiting; the rest is handled next frame, like ordinary network delay.
			// When a teleport is queued, only the packets up to it are handled; the map chunks after
			// it used to all load in this one frame (the 100-300 ms freeze when a map starts).
			if (mustDrain && --drainLeft <= 0) {
				mustDrain = false;
			}
			if(!tcPair && !tcOld && !spread && tcDrainAll && tcSpreadBursts && !mustDrain && tcNowNs - start > tickBudget
					&& nethandler instanceof net.minecraft.client.network.NetHandlerPlayClient) {
				drainLeft = tcPacketsThroughTeleport();
				if (drainLeft <= 0) {
					break;
				}
				mustDrain = true; // a teleport is queued: handle up to it (checked again after it)
			}
		}
		tcFrameHandled += handled;
		tcFrameUsedNs += net.lax1dude.eaglercraft.EagRuntime.nanoTime() - start;
	}

	public void sendPacket(Packet pkt) {
		if(!isChannelOpen()) {
			logger.error("Packet was sent on a closed connection: {}", pkt.getClass().getSimpleName());
			return;
		}
		
		int i;
		try {
			i = packetState.getPacketId(EnumPacketDirection.SERVERBOUND, pkt);
		}catch(Throwable t) {
			logger.error("Incorrect packet for state: {}", pkt.getClass().getSimpleName());
			return;
		}
		
		temporaryBuffer.clear();
		temporaryBuffer.writeVarIntToBuffer(i);
		try {
			pkt.writePacketData(temporaryBuffer);
		}catch(IOException ex) {
			logger.error("Failed to write packet {}!", pkt.getClass().getSimpleName());
			return;
		}
		
		int len = temporaryBuffer.writerIndex();
		byte[] bytes = new byte[len];
		temporaryBuffer.getBytes(0, bytes);
		
		webSocketClient.send(bytes);
		tcSentBytes += len; // Treasure Client (.lag "Network")
		++tcSentPkts;
		if (packetState == net.minecraft.network.EnumConnectionState.PLAY) {
			net.minecraft.client.TCKickLog.sent(pkt); // Treasure Client: kick log
		}
	}

	public boolean checkDisconnected() {
		if(webSocketClient.isClosed()) {
			try {
				processReceivedPackets(); // catch kick message
			} catch (IOException e) {
			}
			doClientDisconnect(new TextComponentTranslation("disconnect.endOfStream"));
			return true;
		}else {
			return false;
		}
	}

}
