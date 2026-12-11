package net.treasureclient.plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.Deflater;

/**
 * The tall world (protocol 2): Y -64..-1 and 256..319, which ViaBackwards never sends to a
 * 1.12 player. Here the plugin sends every block there, with its light, compressed.
 *
 * <p>Scanning and compressing run on a small shared pool (2 threads), one ordered queue per
 * player, so a player's messages leave in the order their chunks and block changes happened.
 */
final class Tall {

	private Tall() {
	}

	static final int OP_SECTIONS = 5, OP_TALL_BLOCKS = 7, OP_WORLD = 9;
	/** Section flags. */
	static final int F_BLOCKS = 1, F_SKY = 2, F_BLOCK_LIGHT = 4, F_KEEP = 8;
	/** The client shows sections -4..19 (Y -64..319). */
	static final int MIN_SECTION = -4, MAX_SECTION = 20;
	static final int MAX_MESSAGE = 30000;
	static final byte[] DARK = new byte[2048];

	/** Section numbers the plugin sends here: outside 0..15 and inside what the client can show. */
	static boolean tallSection(int sy) {
		return (sy < 0 || sy >= 16) && sy >= MIN_SECTION && sy < MAX_SECTION;
	}

	// ------------------------------------------------------------------ threads

	private static ExecutorService pool;

	static synchronized void startPool() {
		if (pool == null) {
			pool = Executors.newFixedThreadPool(2, r -> {
				Thread t = new Thread(r, "TreasureClient-tall");
				t.setDaemon(true);
				t.setPriority(Thread.NORM_PRIORITY - 1);
				return t;
			});
		}
	}

	static synchronized void stopPool() {
		if (pool != null) {
			pool.shutdownNow();
			pool = null;
		}
	}

	/** Runs one player's jobs one at a time, in order, on the shared pool. */
	static final class Queue implements Runnable {
		private final ConcurrentLinkedQueue<Runnable> jobs = new ConcurrentLinkedQueue<>();
		private final AtomicBoolean running = new AtomicBoolean();

		void submit(Runnable job) {
			jobs.add(job);
			kick();
		}

		private void kick() {
			ExecutorService p = pool;
			if (p != null && !jobs.isEmpty() && running.compareAndSet(false, true)) {
				try {
					p.execute(this);
				} catch (Throwable t) {
					running.set(false); // shutting down
				}
			}
		}

		void clear() {
			jobs.clear();
		}

		@Override
		public void run() {
			// a few jobs, then make room for other players
			for (int i = 0; i < 8; i++) {
				Runnable job = jobs.poll();
				if (job == null) break;
				try {
					job.run();
				} catch (Throwable t) {
					// one bad chunk mustn't stop the rest
				}
			}
			running.set(false);
			kick();
		}
	}

	// ------------------------------------------------------------------ encoding

	/** Block ids of one section, local coordinates. */
	interface Blocks {
		int id(int x, int y, int z);
	}

	/** One palette entry: a 1.12 state, a modern block the client draws, or stone/air. */
	static int entry(Wire w, Session s, int globalId) {
		LegacyBlocks.Entry e = s.plugin.legacy.get(globalId);
		if (e.legacy >= 0) {
			w.varInt(e.legacy << 1);
			return e.legacy == 0 ? KIND_AIR : KIND_LEGACY;
		} else if (e.modern != null && s.drawable.contains(e.base)) {
			w.varInt(1).str(e.modern);
			return KIND_MODERN;
		} else {
			w.varInt(e.fallback << 1);
			return e.fallback == 0 ? KIND_AIR : KIND_STONE;
		}
	}

	/** What a palette entry became, for /treasureclient. */
	static final int KIND_AIR = 0, KIND_LEGACY = 1, KIND_MODERN = 2, KIND_STONE = 3;

	/**
	 * One section. blocks null = all air (unless keepBlocks). sky / light null = not sent
	 * (the client keeps or guesses it).
	 */
	static Wire section(Session s, int sy, Blocks blocks, boolean keepBlocks, byte[] sky, byte[] light) {
		Wire w = new Wire();
		int flags = (keepBlocks ? F_KEEP : 0) | (sky != null ? F_SKY : 0) | (light != null ? F_BLOCK_LIGHT : 0);
		int[] idx = null;
		List<Integer> pal = null;
		if (blocks != null && !keepBlocks) {
			Map<Integer, Integer> local = new HashMap<>();
			pal = new ArrayList<>();
			idx = new int[4096];
			boolean onlyAir = true;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int id = blocks.id(x, y, z);
						if (id != 0) onlyAir = false;
						Integer n = local.get(id);
						if (n == null) {
							n = pal.size();
							local.put(id, n);
							pal.add(id);
						}
						idx[(y << 8) | (z << 4) | x] = n;
					}
				}
			}
			if (!onlyAir) flags |= F_BLOCKS;
		}
		w.u8(sy).u8(flags);
		if ((flags & F_BLOCKS) != 0) {
			w.varInt(pal.size());
			int[] count = new int[pal.size()];
			for (int k = 0; k < 4096; k++) count[idx[k]]++;
			for (int n = 0; n < pal.size(); n++) {
				int id = pal.get(n);
				int kind = entry(w, s, id);
				// count the blocks the player gets (air in the world stays uncounted)
				if (id != 0) s.tallBlocks[kind].add(count[n]);
			}
			int i = 0;
			while (i < 4096) {
				int v = idx[i], j = i + 1;
				while (j < 4096 && idx[j] == v) j++;
				w.varInt(j - i).varInt(v);
				i = j;
			}
		}
		if (sky != null) w.raw(sky);
		if (light != null) w.raw(light);
		return w;
	}

	/** Sends sections of one chunk, as few compressed messages as fit the size limit. */
	static void sendSections(Session s, int cx, int cz, List<Wire> sections) {
		if (sections.isEmpty()) return;
		byte[] msg = pack(cx, cz, sections);
		if (msg.length <= MAX_MESSAGE || sections.size() == 1) {
			s.send(msg);
			return;
		}
		int half = sections.size() / 2;
		sendSections(s, cx, cz, sections.subList(0, half));
		sendSections(s, cx, cz, sections.subList(half, sections.size()));
	}

	private static byte[] pack(int cx, int cz, List<Wire> sections) {
		Wire body = new Wire().i32(cx).i32(cz).varInt(sections.size());
		for (Wire w : sections) body.append(w);
		byte[] raw = body.bytes();
		Deflater d = new Deflater(Deflater.DEFAULT_COMPRESSION);
		try {
			d.setInput(raw);
			d.finish();
			byte[] out = new byte[raw.length + 64];
			int n = 0;
			while (!d.finished()) {
				if (n == out.length) out = java.util.Arrays.copyOf(out, out.length * 2);
				n += d.deflate(out, n, out.length - n);
			}
			Wire w = new Wire().u8(OP_SECTIONS).varInt(raw.length);
			w.raw(out, 0, n);
			return w.bytes();
		} finally {
			d.end();
		}
	}

	/** Single blocks in the tall world: {x, y, z, server block id}. */
	static void sendBlocks(Session s, List<int[]> blocks) {
		int i = 0;
		while (i < blocks.size()) {
			Wire body = new Wire();
			int n = 0;
			while (i < blocks.size() && body.size() < MAX_MESSAGE - 1200) {
				int[] b = blocks.get(i++);
				body.i32(b[0]).i32(b[1]).i32(b[2]);
				entry(body, s, b[3]);
				n++;
			}
			Wire w = new Wire().u8(OP_TALL_BLOCKS).varInt(n);
			w.append(body);
			s.send(w.bytes());
		}
	}

	/** Light for section-bit {@code bit} of a 1.18+ light mask: the data, all dark, or null (not sent). */
	static byte[] light(java.util.BitSet mask, java.util.BitSet empty, byte[][] arrays, int bit) {
		if (mask != null && mask.get(bit) && arrays != null) {
			int n = mask.get(0, bit).cardinality();
			byte[] a = n < arrays.length ? arrays[n] : null;
			return a != null && a.length == 2048 ? a : null;
		}
		if (empty != null && empty.get(bit)) return DARK;
		return null;
	}
}
