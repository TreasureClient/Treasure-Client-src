package net.treasureclient.plugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitRunnable;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.netty.channel.ChannelHelper;
import com.github.retrooper.packetevents.protocol.player.User;

/**
 * Treasure Client server plugin.
 *
 * <p>For a 1.21 server that 1.12 Eaglercraft players join through ViaVersion + ViaBackwards:
 * players on Treasure Client get the real modern blocks (deepslate, tuff, copper, cherry ...)
 * instead of the 1.12 look-alikes ViaBackwards turns them into. Everyone else is untouched.
 * Needs PacketEvents. See README.md for the message format.
 */
public final class TreasurePlugin extends JavaPlugin implements Listener, PluginMessageListener {

	static final String DATA_CHANNEL = "treasure:blocks";
	static final String HELLO_CHANNEL = "treasure:hello";
	static final int PROTOCOL = 2;
	/** Hello flag: the client can show Y -64..319. */
	static final int FLAG_TALL = 1;
	/** Chunks snapshotted per tick when a player first connects. */
	private static final int CATCH_UP_PER_TICK = 24;

	final BlockNames names = new BlockNames();
	final LegacyBlocks legacy = new LegacyBlocks(names);
	private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
	private boolean debug;

	@Override
	public void onEnable() {
		saveDefaultConfig();
		debug = getConfig().getBoolean("debug", false);
		try {
			legacy.build();
			debug("1.12 block table: " + legacy.typeCount() + " block types.");
		} catch (Throwable t) {
			getLogger().warning("Couldn't read PacketEvents' 1.12 block table; below Y 0 and above Y 255 will show stone: " + t);
		}
		Tall.startPool();
		getServer().getMessenger().registerOutgoingPluginChannel(this, DATA_CHANNEL);
		getServer().getMessenger().registerIncomingPluginChannel(this, HELLO_CHANNEL, this);
		getServer().getPluginManager().registerEvents(this, this);
		PacketEvents.getAPI().getEventManager().registerListener(new PacketHandler(this), PacketListenerPriority.MONITOR);
		// keep each Treasure Client player's world height from Bukkit current (cheap: a few players, once a second)
		getServer().getScheduler().runTaskTimer(this, () -> {
			for (Session s : sessions.values()) {
				Player p = getServer().getPlayer(s.uuid);
				if (p != null) noteWorld(s, p.getWorld());
			}
		}, 20L, 20L);
		getLogger().info("Ready: Treasure Client players will see modern blocks and the full Y -64 to 319 world.");
	}

	@Override
	public void onDisable() {
		sessions.clear();
		Tall.stopPool();
	}

	Session session(UUID id) {
		return sessions.get(id);
	}

	void forget(UUID id) {
		sessions.remove(id);
	}

	void debug(String msg) {
		if (debug) getLogger().info(msg);
	}

	static void noteWorld(Session s, World w) {
		s.bukkitMin = w.getMinHeight();
		s.bukkitHeight = w.getMaxHeight() - w.getMinHeight();
	}

	@EventHandler
	public void onWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent e) {
		Session s = sessions.get(e.getPlayer().getUniqueId());
		if (s != null) noteWorld(s, e.getPlayer().getWorld());
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		forget(e.getPlayer().getUniqueId());
	}

	// ------------------------------------------------------------------ hello from the client

	@Override
	public void onPluginMessageReceived(String channel, Player player, byte[] message) {
		if (!HELLO_CHANNEL.equals(channel)) return;
		try {
			Wire.Reader r = new Wire.Reader(message);
			if (r.u8() != 1) return; // not a hello
			int protocol = r.varInt();
			int n = r.varInt();
			if (n < 0 || n > 20000) return;
			List<String> list = new ArrayList<>(n);
			for (int i = 0; i < n; i++) list.add(r.str(128));
			boolean last = r.bool();
			int flags = r.hasMore() ? r.varInt() : 0; // protocol 2 clients add flags; protocol 1 ones don't

			Session s = sessions.get(player.getUniqueId());
			if (s == null || s.ready) {
				// first hello, or the client said hello again (it rejoined through a proxy): start over
				User user = PacketEvents.getAPI().getPlayerManager().getUser(player);
				if (user == null) return;
				s = new Session(this, player.getUniqueId(), player.getName(), user);
				sessions.put(player.getUniqueId(), s);
			}
			s.clientProtocol = protocol;
			s.tallClient = (flags & FLAG_TALL) != 0;
			noteWorld(s, player.getWorld());
			if (!s.addHello(list, last)) return;

			Session ready = s;
			getLogger().info(player.getName() + " is on Treasure Client (" + ready.drawable.size() + " modern blocks it can draw"
					+ (ready.tallClient ? ", full world height" : "") + ").");
			ChannelHelper.runInEventLoop(s.user.getChannel(), ready::start);
			catchUp(player, ready);
		} catch (Throwable t) {
			debug("Bad hello from " + player.getName() + ": " + t);
		}
	}

	// ------------------------------------------------------------------ chunks the player already has

	/**
	 * The client says hello after the first chunks have already been sent. Look at the loaded
	 * chunks around the player once and send their modern blocks too. Snapshots are taken a few
	 * per tick on the main thread; the scanning happens off it.
	 */
	private void catchUp(Player player, Session s) {
		World world = player.getWorld();
		int radius = Math.max(2, Math.min(32, player.getSendViewDistance()));
		int pcx = player.getLocation().getBlockX() >> 4, pcz = player.getLocation().getBlockZ() >> 4;
		Deque<int[]> todo = new ArrayDeque<>();
		for (int r = 0; r <= radius; r++) { // nearest first
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) == r) todo.add(new int[] { pcx + dx, pcz + dz });
				}
			}
		}
		int minY = Math.max(Session.MIN_Y, world.getMinHeight());
		int maxY = Math.min(Session.MAX_Y, world.getMaxHeight() - 1);
		int worldMin = world.getMinHeight(), worldMax = world.getMaxHeight();
		new BukkitRunnable() {
			@Override
			public void run() {
				if (!player.isOnline() || sessions.get(s.uuid) != s || player.getWorld() != world) {
					cancel();
					return;
				}
				for (int i = 0; i < CATCH_UP_PER_TICK && !todo.isEmpty(); i++) {
					int[] c = todo.poll();
					if (!world.isChunkLoaded(c[0], c[1])) continue;
					Chunk chunk = world.getChunkAt(c[0], c[1]);
					ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false);
					int gen = s.worldGen;
					getServer().getScheduler().runTaskAsynchronously(TreasurePlugin.this, () -> {
						scanSnapshot(s, snap, minY, maxY);
						scanTall(s, gen, snap, worldMin, worldMax);
					});
				}
				if (todo.isEmpty()) cancel();
			}
		}.runTaskTimer(this, 1L, 1L);
	}

	/** Off the main thread: find the drawable modern blocks, then number and send them on the network thread. */
	private void scanSnapshot(Session s, ChunkSnapshot snap, int minY, int maxY) {
		try {
			Map<Material, Boolean> wanted = new java.util.EnumMap<>(Material.class);
			List<Integer> ys = new ArrayList<>();
			List<String[]> secs = new ArrayList<>();
			for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
				String[] sec = null;
				for (int y = 0; y < 16; y++) {
					int wy = (sy << 4) + y;
					if (wy < minY || wy > maxY) continue;
					for (int z = 0; z < 16; z++) {
						for (int x = 0; x < 16; x++) {
							Material m = snap.getBlockType(x, wy, z);
							Boolean w = wanted.get(m);
							if (w == null) {
								w = s.drawable.contains(m.getKey().getKey());
								wanted.put(m, w);
							}
							if (w) {
								if (sec == null) sec = new String[4096];
								sec[(y << 8) | (z << 4) | x] = BlockNames.strip(snap.getBlockData(x, wy, z).getAsString());
							}
						}
					}
				}
				if (sec != null) {
					ys.add(sy);
					secs.add(sec);
				}
			}
			if (secs.isEmpty()) return;
			int cx = snap.getX(), cz = snap.getZ();
			ChannelHelper.runInEventLoop(s.user.getChannel(), () -> {
				if (!s.ready || sessions.get(s.uuid) != s) return;
				int[] yArr = new int[ys.size()];
				int[][] nums = new int[secs.size()][];
				for (int i = 0; i < secs.size(); i++) {
					yArr[i] = ys.get(i);
					String[] src = secs.get(i);
					int[] out = new int[4096];
					for (int k = 0; k < 4096; k++) {
						if (src[k] != null) out[k] = s.forState(src[k]);
					}
					nums[i] = out;
				}
				s.sendChunk(cx, cz, yArr, nums);
			});
		} catch (Throwable t) {
			debug("Couldn't scan a chunk for " + s.name + ": " + t);
		}
	}

	/** Off the main thread: the tall-world sections (all blocks and light) of a chunk the player already has. */
	private void scanTall(Session s, int gen, ChunkSnapshot snap, int worldMin, int worldMax) {
		if (!s.tallWorld || s.worldGen != gen) return;
		try {
			int cx = snap.getX(), cz = snap.getZ();
			Map<org.bukkit.block.data.BlockData, Integer> ids = new java.util.HashMap<>();
			List<Wire> parts = new ArrayList<>();
			for (int sy = worldMin >> 4; sy < (worldMax + 15) >> 4; sy++) {
				if (!Tall.tallSection(sy)) continue;
				int y0 = sy << 4;
				int[] sec = new int[4096];
				byte[] sky = new byte[2048], bl = new byte[2048];
				boolean air = true;
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						for (int x = 0; x < 16; x++) {
							int k = (y << 8) | (z << 4) | x;
							org.bukkit.block.data.BlockData bd = snap.getBlockData(x, y0 + y, z);
							Integer id = ids.get(bd);
							if (id == null) {
								id = legacy.idOf(bd.getAsString());
								ids.put(bd, id);
							}
							sec[k] = id;
							if (id != 0) air = false;
							int shift = (k & 1) << 2;
							sky[k >> 1] |= (byte) ((snap.getBlockSkyLight(x, y0 + y, z) & 15) << shift);
							bl[k >> 1] |= (byte) ((snap.getBlockEmittedLight(x, y0 + y, z) & 15) << shift);
						}
					}
				}
				parts.add(Tall.section(s, sy, air ? null : (x, y, z) -> sec[(y << 8) | (z << 4) | x], false, sky, bl));
			}
			s.tallQueue.submit(() -> {
				if (s.worldGen != gen || !sessions.containsValue(s)) return;
				s.loaded.add(Session.key(cx, cz));
				Tall.sendSections(s, cx, cz, parts);
				s.statTall++;
			});
		} catch (Throwable t) {
			debug("Couldn't scan the tall world of a chunk for " + s.name + ": " + t);
		}
	}

	// ------------------------------------------------------------------ /treasureclient

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (sessions.isEmpty()) {
			sender.sendMessage("§6[Treasure Client]§r No Treasure Client players online right now.");
			return true;
		}
		sender.sendMessage("§6[Treasure Client]§r Players getting modern blocks:");
		for (Session s : sessions.values()) {
			sender.sendMessage(" §e" + s.name + "§r: " + (s.ready ? "connected" : "saying hello")
					+ ", can draw " + s.drawable.size() + " block types, palette " + s.statPalette
					+ ", chunks " + s.statChunks + ", single blocks " + s.statBlocks
					+ (s.tallClient ? ", full height " + (s.tallWorld ? "on (" + s.statTall + " chunks)" : "off in this world")
							: ", normal height (older client)")
					+ "; world Y " + s.bukkitMin + " to " + (s.bukkitMin + s.bukkitHeight - 1) + " (PacketEvents: "
					+ s.user.getMinWorldHeight() + ", " + s.user.getTotalWorldHeight() + " high)");
			if (s.tallClient) {
				sender.sendMessage("   full-height blocks sent: " + s.tallBlocks[Tall.KIND_LEGACY].sum() + " as 1.12 blocks, "
						+ s.tallBlocks[Tall.KIND_MODERN].sum() + " as modern blocks, " + s.tallBlocks[Tall.KIND_STONE].sum()
						+ " as stone (no match), " + s.tallBlocks[Tall.KIND_AIR].sum() + " turned into air");
			}
		}
		return true;
	}
}
