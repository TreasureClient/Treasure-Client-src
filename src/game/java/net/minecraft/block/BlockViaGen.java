package net.minecraft.block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.lax1dude.eaglercraft.EaglercraftRandom;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Treasure Client: the general modern block. One class draws every modern block that has no class
 * of its own (leaf litter, cherry stairs, candles, signs, sculk, trial spawners...), from the table
 * in {@link ViaGenData}: the real states, light, hardness and shape of modern Minecraft.
 *
 * <p>A modern block can have more looks than the 16 a 1.12 block id can hold, so the looks
 * ("variants") are numbered and spread over as many ids as needed. The first id carries the block's
 * name and item; the others are only there for the server to place.
 */
public class BlockViaGen extends Block {

	/** First id; room for 1200 blocks (their items share these ids, modern items start at 3000). */
	public static final int FIRST_ID = 1800;
	/** Ids for variants 16 and up (these never have an item). */
	public static final int MORE_ID = 3000;

	private static final PropertyInteger[] LOOKS = new PropertyInteger[17];
	private static int nextCount = 1;

	/** Properties and records shared by blocks of the same shape (all stairs, all candles...). */
	static final class Kind {
		String[] props;
		String[][] values;
		int[] records;

		int prop(String name) {
			for (int i = 0; i < this.props.length; i++) {
				if (this.props[i].equals(name)) {
					return i;
				}
			}
			return -1;
		}

		private int stride(int p) {
			int s = 1;
			for (int i = p + 1; i < this.props.length; i++) {
				s *= this.values[i].length;
			}
			return s;
		}

		/** The value of a property in a variant, or null if this shape doesn't have it. */
		String get(int variant, String name) {
			int p = this.prop(name);
			return p < 0 ? null : this.values[p][variant / this.stride(p) % this.values[p].length];
		}

		/** The variant with one property changed; unknown properties and values change nothing. */
		int with(int variant, String name, String value) {
			int p = this.prop(name);
			if (p < 0) {
				return variant;
			}
			String[] v = this.values[p];
			for (int i = 0; i < v.length; i++) {
				if (v[i].equals(value)) {
					int s = this.stride(p);
					return variant + (i - variant / s % v.length) * s;
				}
			}
			return variant;
		}
	}

	/** One modern block: its name, look table and block ids. */
	public static final class Type {
		public String name;
		/** Place in the table, also the block number in the models file. */
		public int index;
		Kind kind;
		public int defaultVariant;
		public String flags;
		public BlockViaGen[] parts;

		public int variants() {
			return this.kind.records.length;
		}

		public IBlockState state(int variant) {
			return this.parts[variant >> 4].getStateFromMeta(variant & 15);
		}

		/** A variant with one property changed (unknown ones change nothing). */
		public int with(int variant, String property, String value) {
			return this.kind.with(variant, property, value);
		}

		public boolean has(char flag) {
			return this.flags.indexOf(flag) >= 0;
		}
	}

	/** light, light blocked, full solid cube, collision shape, outline shape */
	private static int[][] records;
	private static AxisAlignedBB[][] shapes;
	/** The box around each shape; null when the shape is empty. */
	private static AxisAlignedBB[] bounds;

	public static Type[] TYPES = new Type[0];
	private static final Map<String, Type> BY_NAME = new HashMap<String, Type>();

	public static Type type(String modernName) {
		return BY_NAME.get(modernName);
	}

	public final Type type;
	/** The variant of this id's first state. */
	private final int base;
	private final int[][] recs;

	protected BlockViaGen(Type type, int base, int count, Material material) {
		super(count(material, count), material.getMaterialMapColor());
		this.type = type;
		this.base = base;
		this.recs = new int[count][];
		for (int i = 0; i < count; i++) {
			this.recs[i] = records[type.kind.records[base + i]];
		}
		this.lightOpacity = 0;
		int first = base == type.defaultVariant >> 4 << 4 ? type.defaultVariant & 15 : 0;
		this.setDefaultState(this.getStateFromMeta(first));
	}

	/** createBlockState runs inside Block's constructor, before any field here can be set. */
	private static Material count(Material m, int count) {
		nextCount = count;
		return m;
	}

	private static PropertyInteger looks(int count) {
		PropertyInteger p = LOOKS[count];
		if (p == null) {
			p = LOOKS[count] = PropertyInteger.create("look", 0, count - 1);
		}
		return p;
	}

	protected BlockStateContainer createBlockState() {
		return nextCount > 1 ? new BlockStateContainer(this, looks(nextCount)) : new BlockStateContainer(this);
	}

	public IBlockState getStateFromMeta(int meta) {
		IBlockState st = this.blockState.getBaseState();
		return this.recs.length > 1 && meta > 0 && meta < this.recs.length
				? st.withProperty(looks(this.recs.length), Integer.valueOf(meta))
				: st;
	}

	public int getMetaFromState(IBlockState state) {
		return this.recs == null || this.recs.length < 2 ? 0
				: state.getValue(looks(this.recs.length)).intValue();
	}

	public int variantOf(IBlockState state) {
		return this.base + this.getMetaFromState(state);
	}

	/** The value of a modern property, such as "facing"; null if this block doesn't have it. */
	public String get(IBlockState state, String property) {
		return this.type.kind.get(this.variantOf(state), property);
	}

	private int[] rec(IBlockState state) {
		return this.recs[this.getMetaFromState(state)];
	}

	// ---------------------------------------------------------------- registering

	private static Material material(char c) {
		switch (c) {
		case 'R':
			return Material.ROCK;
		case 'W':
			return Material.WOOD;
		case 'G':
			return Material.GROUND;
		case 'C':
			return Material.CLOTH;
		case 'P':
			return Material.PLANTS;
		case 'V':
			return Material.VINE; // things you can build over
		case 'E':
			return Material.LEAVES;
		default:
			return Material.CIRCUITS;
		}
	}

	private static SoundType sound(char c) {
		switch (c) {
		case 'W':
			return SoundType.WOOD;
		case 'G':
			return SoundType.GROUND;
		case 'P':
			return SoundType.PLANT;
		case 'M':
			return SoundType.METAL;
		case 'L':
			return SoundType.GLASS;
		case 'C':
			return SoundType.CLOTH;
		case 'A':
			return SoundType.SAND;
		case 'N':
			return SoundType.SNOW;
		case 'I':
			return SoundType.SLIME;
		default:
			return SoundType.STONE;
		}
	}

	private static String[] split(String s, char c) {
		int n = 1;
		for (int i = 0; i < s.length(); i++) {
			if (s.charAt(i) == c) {
				n++;
			}
		}
		String[] out = new String[n];
		int from = 0;
		for (int i = 0; i < n; i++) {
			int to = s.indexOf(c, from);
			if (to < 0) {
				to = s.length();
			}
			out[i] = s.substring(from, to);
			from = to + 1;
		}
		return out;
	}

	private static String[] entries(String[] chunks) {
		String[][] parts = new String[chunks.length][];
		int n = 0;
		for (int i = 0; i < chunks.length; i++) {
			parts[i] = split(chunks[i], '~');
			n += parts[i].length;
		}
		String[] out = new String[n];
		n = 0;
		for (int i = 0; i < parts.length; i++) {
			System.arraycopy(parts[i], 0, out, n, parts[i].length);
			n += parts[i].length;
		}
		return out;
	}

	private static void readTables() {
		String[] s = entries(ViaGenData.SHAPES);
		shapes = new AxisAlignedBB[s.length][];
		bounds = new AxisAlignedBB[s.length];
		for (int i = 0; i < s.length; i++) {
			if (s[i].length() == 0) {
				shapes[i] = new AxisAlignedBB[0];
				continue;
			}
			String[] boxes = split(s[i], '|');
			shapes[i] = new AxisAlignedBB[boxes.length];
			for (int b = 0; b < boxes.length; b++) {
				String[] v = split(boxes[b], ' ');
				double[] d = new double[6];
				for (int k = 0; k < 6; k++) {
					d[k] = Double.parseDouble(v[k]) / 16.0D;
				}
				AxisAlignedBB box = new AxisAlignedBB(d[0], d[1], d[2], d[3], d[4], d[5]);
				shapes[i][b] = box;
				bounds[i] = bounds[i] == null ? box : bounds[i].union(box);
			}
		}
		String[] r = entries(ViaGenData.RECORDS);
		records = new int[r.length][];
		for (int i = 0; i < r.length; i++) {
			String[] v = split(r[i], ' ');
			records[i] = new int[v.length];
			for (int k = 0; k < v.length; k++) {
				records[i][k] = Integer.parseInt(v[k]);
			}
		}
	}

	private static Kind readKind(String s) {
		Kind k = new Kind();
		int bar = s.indexOf('|');
		String[] props = bar == 0 ? new String[0] : split(s.substring(0, bar), ';');
		k.props = new String[props.length];
		k.values = new String[props.length][];
		int n = 1;
		for (int i = 0; i < props.length; i++) {
			int eq = props[i].indexOf('=');
			k.props[i] = props[i].substring(0, eq);
			k.values[i] = split(props[i].substring(eq + 1), ',');
			n *= k.values[i].length;
		}
		k.records = new int[n];
		String[] runs = split(s.substring(bar + 1), ' ');
		int at = 0;
		for (int i = 0; i < runs.length; i++) {
			int star = runs[i].indexOf('*');
			int rec = Integer.parseInt(star < 0 ? runs[i] : runs[i].substring(0, star));
			int c = star < 0 ? 1 : Integer.parseInt(runs[i].substring(star + 1));
			while (c-- > 0) {
				k.records[at++] = rec;
			}
		}
		return k;
	}

	/** Called from Block.registerViaBlocks(), after the other modern blocks. */
	static void registerAll() {
		readTables();
		String[] ks = entries(ViaGenData.KINDS);
		Kind[] kinds = new Kind[ks.length];
		for (int i = 0; i < ks.length; i++) {
			kinds[i] = readKind(ks[i]);
		}
		String[] bs = entries(ViaGenData.BLOCKS);
		TYPES = new Type[bs.length];
		int more = MORE_ID;
		for (int i = 0; i < bs.length; i++) {
			String[] f = split(bs[i], ';');
			Type t = new Type();
			t.name = f[0];
			t.index = i;
			t.kind = kinds[Integer.parseInt(f[7])];
			t.flags = f[6];
			t.defaultVariant = Integer.parseInt(f[8]);
			int n = t.kind.records.length;
			t.parts = new BlockViaGen[(n + 15) >> 4];
			Material m = material(f[3].charAt(0));
			for (int p = 0; p < t.parts.length; p++) {
				int count = Math.min(16, n - p * 16);
				BlockViaGen b = t.has('S') ? new BlockViaGenSign(t, p * 16, count, m)
						: new BlockViaGen(t, p * 16, count, m);
				b.setHardness(Float.parseFloat(f[1])).setResistance(Float.parseFloat(f[2]) * 5.0F / 3.0F)
						.setSoundType(sound(f[4].charAt(0))).setUnlocalizedName(t.name);
				if (p == 0 && t.has('I')) {
					b.setCreativeTab(t.name.endsWith("_stairs") || t.name.endsWith("_slab") || t.name.endsWith("_tuff")
							|| t.name.endsWith("_bricks") ? CreativeTabs.BUILDING_BLOCKS : CreativeTabs.DECORATIONS);
				}
				// some names belong to an older block already (barrel, lantern...): that one keeps its
				// name and item, and the server's block is looked up here first (see TuffViaBlocks.resolve)
				boolean taken = p > 0 || Block.REGISTRY.containsKey(new net.minecraft.util.ResourceLocation(t.name));
				Block.registerGen(p == 0 ? FIRST_ID + i : more++, taken ? "tcv_" + t.name + "_" + p : t.name, b);
				t.parts[p] = b;
			}
			TYPES[i] = t;
			BY_NAME.put(t.name, t);
		}
	}

	/** "leaf_litter" + "[facing=north,segment_amount=3]" -> our state, or null if it's not in the table. */
	public static IBlockState resolve(String name, String props) {
		Type t = BY_NAME.get(name);
		if (t == null && name.startsWith("waxed_")) {
			t = BY_NAME.get(name.substring(6)); // waxed copper looks the same
		}
		if (t == null) {
			return null;
		}
		int v = t.defaultVariant;
		if (props.length() > 2) {
			String[] ps = split(props.substring(1, props.length() - 1), ',');
			for (int i = 0; i < ps.length; i++) {
				int eq = ps[i].indexOf('=');
				if (eq > 0) {
					v = t.kind.with(v, ps[i].substring(0, eq), ps[i].substring(eq + 1));
				}
			}
		}
		return t.state(v);
	}

	// ---------------------------------------------------------------- light and shape

	public boolean isOpaqueCube(IBlockState state) {
		return this.recs != null && this.rec(state)[2] != 0; // (asked once by Block's constructor)
	}

	public boolean isFullBlock(IBlockState state) {
		return this.isOpaqueCube(state);
	}

	public boolean isFullCube(IBlockState state) {
		return this.isOpaqueCube(state);
	}

	public int getLightOpacity(IBlockState state) {
		int[] r = this.rec(state);
		return r[2] != 0 ? 255 : r[1];
	}

	public int getLightValue(IBlockState state) {
		return this.recs == null ? 0 : this.rec(state)[0];
	}

	public boolean isTranslucent(IBlockState state) {
		return !this.isOpaqueCube(state);
	}

	public boolean getUseNeighborBrightness(IBlockState state) {
		return !this.isOpaqueCube(state);
	}

	public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.blockMapColor;
	}

	public BlockRenderLayer getBlockLayer() {
		return this.type.has('T') ? BlockRenderLayer.TRANSLUCENT
				: this.type.has('M') ? BlockRenderLayer.CUTOUT_MIPPED
						: this.type.has('K') ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID;
	}

	/** Only faces that touch the block's edge ask this, so only a solid neighbour hides them. */
	public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return !world.getBlockState(pos.offset(side)).isOpaqueCube();
	}

	public BlockFaceShape func_193383_a(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing side) {
		if (this.isOpaqueCube(state)) {
			return BlockFaceShape.SOLID;
		}
		String n = this.type.name;
		if (n.endsWith("_fence")) {
			return side.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER : BlockFaceShape.MIDDLE_POLE;
		} else if (n.endsWith("_wall")) {
			return side.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER_BIG : BlockFaceShape.MIDDLE_POLE_THICK;
		} else if (n.endsWith("_bars")) {
			return side.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER_SMALL : BlockFaceShape.MIDDLE_POLE_THIN;
		}
		return this.covers(state, side) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
	}

	/** One box of the collision shape covers the whole side. */
	private boolean covers(IBlockState state, EnumFacing side) {
		AxisAlignedBB[] boxes = shapes[this.rec(state)[3]];
		for (int i = 0; i < boxes.length; i++) {
			AxisAlignedBB b = boxes[i];
			boolean x = b.minX <= 0.0D && b.maxX >= 1.0D, y = b.minY <= 0.0D && b.maxY >= 1.0D,
					z = b.minZ <= 0.0D && b.maxZ >= 1.0D;
			switch (side) {
			case DOWN:
				if (x && z && b.minY <= 0.0D) return true;
				break;
			case UP:
				if (x && z && b.maxY == 1.0D) return true;
				break;
			case NORTH:
				if (x && y && b.minZ <= 0.0D) return true;
				break;
			case SOUTH:
				if (x && y && b.maxZ >= 1.0D) return true;
				break;
			case WEST:
				if (z && y && b.minX <= 0.0D) return true;
				break;
			default:
				if (z && y && b.maxX >= 1.0D) return true;
			}
		}
		return false;
	}

	public Block.EnumOffsetType getOffsetType() {
		return this.type != null && this.type.has('O') ? Block.EnumOffsetType.XZ : Block.EnumOffsetType.NONE;
	}

	/** Plants stand a little off centre; dripstone and bamboo less far than flowers. */
	public Vec3d func_190949_e(IBlockState state, IBlockAccess world, BlockPos pos) {
		Vec3d v = super.func_190949_e(state, world, pos);
		if (this.type.has('O') && this.type.name.endsWith("stone") || this.type.name.endsWith("_spike")) {
			return new Vec3d(Math.max(-0.125D, Math.min(0.125D, v.xCoord)), 0.0D,
					Math.max(-0.125D, Math.min(0.125D, v.zCoord)));
		}
		return v;
	}

	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		int[] r = this.rec(state);
		AxisAlignedBB b = bounds[r[4]];
		if (b == null) {
			b = bounds[r[3]] == null ? FULL_BLOCK_AABB : bounds[r[3]];
		}
		return this.type.has('O') ? b.func_191194_a(state.func_191059_e(world, pos)) : b;
	}

	@Nullable
	public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		AxisAlignedBB b = bounds[this.rec(state)[3]];
		return b != null && this.type.has('O') ? b.func_191194_a(state.func_191059_e(world, pos)) : b;
	}

	private static final AxisAlignedBB SCAFFOLD_TOP = new AxisAlignedBB(0.0D, 0.875D, 0.0D, 1.0D, 1.0D, 1.0D);

	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox,
			List<AxisAlignedBB> list, @Nullable Entity entity, boolean actual) {
		if (this.type.name.equals("scaffolding")) {
			// you stand on it, climb inside it, and sneak down through it
			if (entity != null && !entity.isSneaking() && entity.getEntityBoundingBox().minY >= pos.getY() + 1 - 1.0E-5D) {
				addCollisionBoxToList(pos, entityBox, list, SCAFFOLD_TOP);
			}
			return;
		}
		AxisAlignedBB[] boxes = shapes[this.rec(state)[3]];
		Vec3d off = boxes.length > 0 && this.type.has('O') ? state.func_191059_e(world, pos) : null;
		for (int i = 0; i < boxes.length; i++) {
			addCollisionBoxToList(pos, entityBox, list, off == null ? boxes[i] : boxes[i].func_191194_a(off));
		}
	}

	@Nullable
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		AxisAlignedBB[] boxes = shapes[this.rec(state)[4]];
		Vec3d off = this.type.has('O') ? state.func_191059_e(world, pos) : null;
		RayTraceResult best = null;
		double dist = 0.0D;
		for (int i = 0; i < boxes.length; i++) {
			RayTraceResult hit = this.rayTrace(pos, start, end, off == null ? boxes[i] : boxes[i].func_191194_a(off));
			if (hit != null) {
				double d = hit.hitVec.squareDistanceTo(start);
				if (best == null || d < dist) {
					best = hit;
					dist = d;
				}
			}
		}
		return best;
	}

	public boolean isPassable(IBlockAccess world, BlockPos pos) {
		return bounds[this.rec(world.getBlockState(pos))[3]] == null;
	}

	// ---------------------------------------------------------------- using and placing

	/** Things a right click uses (doors, looms, signs...): don't place the held block against them. */
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
			EnumFacing side, float hitX, float hitY, float hitZ) {
		if (!this.type.has('U')) {
			return false;
		}
		String open = this.get(state, "open");
		if (!world.isRemote && open != null && this.type.name.endsWith("_fence_gate")) {
			world.setBlockState(pos, this.type.state(this.type.kind.with(this.variantOf(state), "open",
					open.equals("true") ? "false" : "true")), 3);
		}
		return true;
	}

	private static String side(EnumFacing f) {
		return f.getName2();
	}

	public IBlockState onBlockPlaced(World world, BlockPos pos, EnumFacing clicked, float hitX, float hitY, float hitZ,
			int meta, EntityLivingBase placer) {
		Kind k = this.type.kind;
		String n = this.type.name;
		int v = this.type.defaultVariant;
		EnumFacing look = placer == null ? EnumFacing.NORTH : placer.getHorizontalFacing();
		boolean top = clicked == EnumFacing.DOWN || clicked != EnumFacing.UP && hitY > 0.5F;
		v = k.with(v, "half", top ? "top" : "bottom");
		v = k.with(v, "type", top ? "top" : "bottom");
		v = k.with(v, "axis", clicked.getAxis().getName2());
		v = k.with(v, "hanging", clicked == EnumFacing.DOWN ? "true" : "false");
		v = k.with(v, "face", clicked == EnumFacing.UP ? "floor" : clicked == EnumFacing.DOWN ? "ceiling" : "wall");
		v = k.with(v, "vertical_direction", clicked == EnumFacing.DOWN ? "down" : "up");
		if (placer != null) {
			v = k.with(v, "rotation",
					String.valueOf((int) Math.floor((placer.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15));
		}
		EnumFacing f;
		if (n.endsWith("_stairs") || n.endsWith("_fence_gate")) {
			f = look;
		} else if (n.endsWith("lightning_rod") || n.equals("shulker_box") || n.endsWith("_bud")
				|| n.equals("amethyst_cluster")) {
			f = clicked;
		} else if (n.endsWith("_button") || n.equals("grindstone")) {
			f = clicked.getAxis() == EnumFacing.Axis.Y ? look : clicked;
		} else {
			f = look.getOpposite();
		}
		v = k.with(v, "facing", side(f));
		// lichen, veins: on the side that was clicked
		if (n.equals("glow_lichen") || n.equals("sculk_vein")) {
			for (int i = 0; i < EnumFacing._VALUES.length; i++) {
				v = k.with(v, side(EnumFacing._VALUES[i]), EnumFacing._VALUES[i] == clicked.getOpposite() ? "true" : "false");
			}
		}
		return this.type.state(this.fit(world, pos, v));
	}

	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block from, BlockPos fromPos) {
		if (!world.isRemote) { // on a server, the server sends the right state
			int was = this.variantOf(state), now = this.fit(world, pos, was);
			if (now != was) {
				world.setBlockState(pos, this.type.state(now), 2);
			}
		}
	}

	/** Fences, walls, bars and stairs take their shape from the blocks around them. */
	private int fit(World world, BlockPos pos, int v) {
		Kind k = this.type.kind;
		String n = this.type.name;
		if (n.endsWith("_stairs")) {
			return this.fitStairs(world, pos, v);
		}
		boolean wall = n.endsWith("_wall"), fence = n.endsWith("_fence"), bars = n.endsWith("_bars");
		if (!wall && !fence && !bars) {
			return v;
		}
		BlockFaceShape mine = wall ? BlockFaceShape.MIDDLE_POLE_THICK
				: fence ? BlockFaceShape.MIDDLE_POLE : BlockFaceShape.MIDDLE_POLE_THIN;
		int mask = 0;
		for (int i = 0; i < 4; i++) {
			EnumFacing f = EnumFacing.getHorizontal(i);
			BlockPos at = pos.offset(f);
			IBlockState o = world.getBlockState(at);
			BlockFaceShape s = o.func_193401_d(world, at, f.getOpposite());
			boolean gate = !bars && (o.getBlock() instanceof BlockFenceGate || o.getBlock() instanceof BlockViaGen
					&& ((BlockViaGen) o.getBlock()).type.name.endsWith("_fence_gate"));
			boolean yes = s == BlockFaceShape.SOLID && !func_193382_c(o.getBlock()) || s == mine || gate;
			if (yes) {
				mask |= 1 << i;
			}
			v = k.with(v, side(f), wall ? (yes ? "low" : "none") : (yes ? "true" : "false"));
		}
		if (wall) {
			boolean straight = mask == 5 || mask == 10;
			v = k.with(v, "up", !straight || !world.isAirBlock(pos.up()) ? "true" : "false");
		}
		return v;
	}

	private static String stairs(IBlockState s, String property) {
		if (s.getBlock() instanceof BlockViaGen) {
			BlockViaGen b = (BlockViaGen) s.getBlock();
			return b.type.name.endsWith("_stairs") ? b.get(s, property) : null;
		}
		if (s.getBlock() instanceof BlockStairs) {
			return property.equals("half") ? s.getValue(BlockStairs.HALF).getName() : side(s.getValue(BlockStairs.FACING));
		}
		return null;
	}

	private int fitStairs(World world, BlockPos pos, int v) {
		Kind k = this.type.kind;
		String half = k.get(v, "half");
		EnumFacing f = EnumFacing.byName(k.get(v, "facing"));
		String shape = "straight";
		IBlockState back = world.getBlockState(pos.offset(f)), front = world.getBlockState(pos.offset(f.getOpposite()));
		EnumFacing o = half.equals(stairs(back, "half")) ? EnumFacing.byName(stairs(back, "facing")) : null;
		if (o != null && o.getAxis() != f.getAxis() && this.free(world, pos, o.getOpposite(), f, half)) {
			shape = o == f.rotateYCCW() ? "outer_left" : "outer_right";
		} else {
			o = half.equals(stairs(front, "half")) ? EnumFacing.byName(stairs(front, "facing")) : null;
			if (o != null && o.getAxis() != f.getAxis() && this.free(world, pos, o, f, half)) {
				shape = o == f.rotateYCCW() ? "inner_left" : "inner_right";
			}
		}
		return k.with(v, "shape", shape);
	}

	private boolean free(World world, BlockPos pos, EnumFacing at, EnumFacing facing, String half) {
		IBlockState s = world.getBlockState(pos.offset(at));
		return !half.equals(stairs(s, "half")) || !side(facing).equals(stairs(s, "facing"));
	}

	// ---------------------------------------------------------------- items

	/** The item of this block, or null (some modern blocks have an item of their own, see ViaItems). */
	@Nullable
	public Item item() {
		return this.type.has('I') ? Item.getItemFromBlock(this.type.parts[0]) : null;
	}

	public Item getItemDropped(IBlockState state, EaglercraftRandom rand, int fortune) {
		Item it = this.item();
		return it == null ? Items.AIR : it;
	}

	public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
		Item it = this.item();
		return it == null ? ItemStack.field_190927_a : new ItemStack(it);
	}
}
