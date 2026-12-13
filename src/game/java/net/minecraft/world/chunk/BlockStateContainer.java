package net.minecraft.world.chunk;

import javax.annotation.Nullable;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BitArray;
import net.minecraft.util.math.MathHelper;

public class BlockStateContainer implements IBlockStatePaletteResizer {
	private static final IBlockStatePalette REGISTRY_BASED_PALETTE = new BlockStatePaletteRegistry();
	protected static final IBlockState AIR_BLOCK_STATE = Blocks.AIR.getDefaultState();
	protected BitArray storage;
	protected IBlockStatePalette palette;
	private int bits;

	public BlockStateContainer() {
		this.setBits(4);
	}

	private static int getIndex(int x, int y, int z) {
		return y << 8 | z << 4 | x;
	}

	private void setBits(int bitsIn) {
		if (bitsIn != this.bits) {
			this.bits = bitsIn;

			if (this.bits <= 4) {
				this.bits = 4;
				this.palette = new BlockStatePaletteLinear(this.bits, this);
			} else if (this.bits <= 8) {
				this.palette = new BlockStatePaletteHashMap(this.bits, this);
			} else {
				this.palette = REGISTRY_BASED_PALETTE;
				// Treasure Client: never fewer bits than asked for (a widened section, see tcWiden).
				// 13 is what 1.12 servers send; counting our own blocks gives more now that all
				// modern blocks are in the list, and those sections would be read wrong.
				this.bits = Math.max(bitsIn, 13);
			}

			this.palette.idFor(AIR_BLOCK_STATE);
			this.storage = new BitArray(this.bits, 4096);
		}
	}

	public int onResize(int p_186008_1_, IBlockState state) {
		BitArray bitarray = this.storage;
		IBlockStatePalette iblockstatepalette = this.palette;
		this.setBits(p_186008_1_);

		for (int i = 0; i < bitarray.size(); ++i) {
			IBlockState iblockstate = iblockstatepalette.getBlockState(bitarray.getAt(i));

			if (iblockstate != null) {
				this.set(i, iblockstate);
			}
		}

		return this.palette.idFor(state);
	}

	public void set(int x, int y, int z, IBlockState state) {
		this.set(getIndex(x, y, z), state);
	}

	protected void set(int index, IBlockState state) {
		int i = this.palette.idFor(state);
		if (i >= 1 << this.bits) {
			this.tcWiden(i);
		}
		this.storage.setAt(index, i);
	}

	/**
	 * Treasure Client: a section with more than 256 different blocks stores global block ids in
	 * 13 bits, enough for 1.12 blocks. Modern blocks have higher ids (deepslate is 1000 << 4),
	 * which threw an error and lost the section. Use more bits once such a block is placed.
	 */
	private void tcWiden(int id) {
		BitArray old = this.storage;
		this.bits = 32 - Integer.numberOfLeadingZeros(id);
		this.storage = new BitArray(this.bits, 4096);
		for (int k = 0; k < 4096; ++k) {
			this.storage.setAt(k, old.getAt(k));
		}
	}

	public IBlockState get(int x, int y, int z) {
		return this.get(getIndex(x, y, z));
	}

	/**
	 * Treasure Client: counts non-air blocks (out[0]) and randomly ticking blocks
	 * (out[1]). With a small palette it counts how often each palette entry is
	 * used, then checks each kind of block once, instead of looking up all 4096
	 * blocks one by one. Same result, much less work when chunks arrive.
	 */
	private static int[] tcCounts = new int[256]; // reused: one thread per world

	public void tcCountBlocks(int[] out) {
		int nonAir = 0;
		int ticking = 0;
		if (this.palette != REGISTRY_BASED_PALETTE) {
			int size = 1 << this.bits;
			int[] counts = tcCounts;
			if (counts.length < size) {
				counts = tcCounts = new int[size];
			}
			java.util.Arrays.fill(counts, 0, size, 0);
			BitArray st = this.storage;
			for (int i = 0; i < 4096; ++i) {
				++counts[st.getAt(i)];
			}
			for (int id = 0; id < size; ++id) {
				int c = counts[id];
				if (c == 0) {
					continue;
				}
				IBlockState state = this.palette.getBlockState(id);
				if (state == null) {
					continue; // unknown entries read as air
				}
				Block block = state.getBlock();
				if (block != Blocks.AIR) {
					nonAir += c;
					if (block.getTickRandomly()) {
						ticking += c;
					}
				}
			}
		} else {
			for (int i = 0; i < 4096; ++i) {
				Block block = this.get(i).getBlock();
				if (block != Blocks.AIR) {
					++nonAir;
					if (block.getTickRandomly()) {
						++ticking;
					}
				}
			}
		}
		out[0] = nonAir;
		out[1] = ticking;
	}

	/**
	 * Treasure Client: the kinds of block this section's palette holds (entries may be
	 * null), or null when it uses the global palette and every block has to be checked.
	 */
	/**
	 * Treasure Client: fills out with the indices (y << 8 | z << 4 | x) of blocks whose
	 * palette id is marked in want; returns how many. Reads the packed ids directly.
	 */
	public int tcFind(boolean[] want, int[] out) {
		// reads the packed longs in one pass instead of decoding each index on its own
		int n = 0;
		long[] arr = this.storage.getBackingLongArray();
		int bits = this.storage.tcBits();
		long mask = (1L << bits) - 1L;
		int len = want.length;
		int bit = 0;
		for (int i = 0; i < 4096; ++i, bit += bits) {
			int w = bit >>> 6, off = bit & 63;
			long v = arr[w] >>> off;
			if (off + bits > 64) {
				v |= arr[w + 1] << (64 - off);
			}
			int id = (int) (v & mask);
			if (id < len && want[id]) {
				out[n++] = i;
			}
		}
		return n;
	}

	/** Treasure Client: palette size, or -1 for the global palette. */
	public int tcPaletteSize() {
		return this.palette == REGISTRY_BASED_PALETTE ? -1 : 1 << this.bits;
	}

	/** Treasure Client: one palette entry (may be null). */
	public IBlockState tcPaletteState(int id) {
		return this.palette.getBlockState(id);
	}

	public IBlockState[] tcPaletteStates() {
		if (this.palette == REGISTRY_BASED_PALETTE) {
			return null;
		}
		int n = 1 << this.bits;
		IBlockState[] out = new IBlockState[n];
		for (int i = 0; i < n; ++i) {
			out[i] = this.palette.getBlockState(i);
		}
		return out;
	}

	protected IBlockState get(int index) {
		IBlockState iblockstate = this.palette.getBlockState(this.storage.getAt(index));
		return iblockstate == null ? AIR_BLOCK_STATE : iblockstate;
	}

	public void read(PacketBuffer buf) {
		int i = buf.readByte();

		if (this.bits != i) {
			this.setBits(i);
		}

		this.palette.read(buf);
		buf.readLongArray(this.storage.getBackingLongArray());
	}

	public void write(PacketBuffer buf) {
		buf.writeByte(this.bits);
		this.palette.write(buf);
		buf.writeLongArray(this.storage.getBackingLongArray());
	}

	@Nullable
	public NibbleArray getDataForNBT(byte[] p_186017_1_, NibbleArray p_186017_2_) {
		NibbleArray nibblearray = null;

		for (int i = 0; i < 4096; ++i) {
			int j = Block.BLOCK_STATE_IDS.get(this.get(i));
			int k = i & 15;
			int l = i >> 8 & 15;
			int i1 = i >> 4 & 15;

			if ((j >> 12 & 15) != 0) {
				if (nibblearray == null) {
					nibblearray = new NibbleArray();
				}

				nibblearray.set(k, l, i1, j >> 12 & 15);
			}

			p_186017_1_[i] = (byte) (j >> 4 & 255);
			p_186017_2_.set(k, l, i1, j & 15);
		}

		return nibblearray;
	}

	public void setDataFromNBT(byte[] p_186019_1_, NibbleArray p_186019_2_, @Nullable NibbleArray p_186019_3_) {
		for (int i = 0; i < 4096; ++i) {
			int j = i & 15;
			int k = i >> 8 & 15;
			int l = i >> 4 & 15;
			int i1 = p_186019_3_ == null ? 0 : p_186019_3_.get(j, k, l);
			int j1 = i1 << 12 | (p_186019_1_[i] & 255) << 4 | p_186019_2_.get(j, k, l);
			this.set(i, Block.BLOCK_STATE_IDS.getByValue(j1));
		}
	}

	public int getSerializedSize() {
		return 1 + this.palette.getSerializedState() + PacketBuffer.getVarIntSize(this.storage.size())
				+ this.storage.getBackingLongArray().length * 8;
	}
}
