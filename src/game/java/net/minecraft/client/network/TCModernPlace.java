package net.minecraft.client.network;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockViaGen;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ViaItemRemap;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Treasure Client: placing modern blocks on a real (modern) server.
 *
 * <p>The client shows a block the moment you place it, before the server answers. 1.12 knows none of
 * the modern rules (a lantern only stands or hangs, a carpet needs a floor, candles stack...), so it
 * showed blocks the server then refused: they flashed up and vanished. This works out what the server
 * will do. The click is always sent to the server; this only decides what is shown until it answers,
 * so when in doubt it shows nothing and the block appears with the server's answer.
 */
public final class TCModernPlace {

	private TCModernPlace() {
	}

	/** Where the block returned by {@link #plan} goes. */
	static BlockPos planPos;

	/** Names that stand on the block below. */
	private static final String[] FLOOR = { "_torch", "_pressure_plate", "_coral", "_coral_fan", "moss_carpet",
			"_dry_grass", "red_shrub", "cactus_flower", "twisting_vines", "kelp", "seagrass" };
	/** Plants that also need soil below them. */
	private static final String[] SOIL = { "_sapling", "cornflower", "lily_of_the_valley", "wither_rose", "torchflower",
			"_eyeblossom", "golden_dandelion", "bush", "azalea", "_roots", "_sprouts", "_fungus", "_dripleaf" };
	/** Names that hang from the block above. */
	private static final String[] CEILING = { "weeping_vines", "hanging_roots", "spore_blossom", "pale_hanging_moss",
			"cave_vines" };
	/** Names that sit on the side you click. */
	private static final String[] ATTACHED = { "_button", "_amethyst_bud", "amethyst_cluster", "glow_lichen",
			"sculk_vein", "_wall_torch", "_wall_fan" };
	/** "How many are in this block" properties: using the item on one adds another. */
	private static final String[] COUNTS = { "candles", "pickles", "eggs", "flower_amount", "segment_amount" };

	/** The server decides, and it is a real one (not singleplayer or a friend's 1.12 world). */
	private static boolean onServer() {
		Minecraft mc = Minecraft.getMinecraft();
		NetHandlerPlayClient c = mc == null ? null : mc.getConnection();
		return c != null && c.getNetworkManager() instanceof net.lax1dude.eaglercraft.socket.WebSocketNetworkManager;
	}

	/** True when this block is one of our modern ones and the server decides about it. */
	public static boolean handles(Block block) {
		return Block.getIdFromBlock(block) >= net.minecraft.block.ViaBlocks.FIRST_ID && onServer()
				&& ViaItemRemap.blockName(block) != null;
	}

	/** The client's side of placing a modern block; null when the normal 1.12 code should do it. */
	@Nullable
	public static EnumActionResult use(EntityPlayer player, World world, BlockPos clicked, EnumFacing side, float hitX,
			float hitY, float hitZ, ItemStack stack, Block block) {
		if (!handles(block)) {
			return null;
		}
		IBlockState st = plan(world, clicked, side, hitX, hitY, hitZ, player, player.isSneaking(), block,
				ViaItemRemap.blockName(block), TreasureBlocksClient.isReady());
		if (st == null || stack.func_190926_b() || !player.canPlayerEdit(planPos, side, stack)
				|| !world.setBlockState(planPos, st, 11)) {
			return EnumActionResult.FAIL;
		}
		TCViaGuess.rememberPlaced(world, planPos, st);
		net.minecraft.block.SoundType s = st.getBlock().getSoundType();
		world.playSound(player, planPos, s.getPlaceSound(), SoundCategory.BLOCKS, (s.getVolume() + 1.0F) / 2.0F,
				s.getPitch() * 0.8F);
		stack.func_190918_g(1);
		return EnumActionResult.SUCCESS;
	}

	/**
	 * What the server will put there, or null when it will refuse. {@code real}: the server sends real
	 * modern blocks (Treasure Client's plugin), so show exactly the block that will come back.
	 */
	@Nullable
	static IBlockState plan(World w, BlockPos clicked, EnumFacing side, float hitX, float hitY, float hitZ,
			@Nullable EntityLivingBase placer, boolean sneaking, Block block, String name, boolean real) {
		IBlockState at = w.getBlockState(clicked);
		IBlockState more = addTo(at, name, side, hitY, sneaking, true);
		BlockPos pos = clicked;
		if (more == null && !at.getBlock().isReplaceable(w, clicked)) {
			pos = clicked.offset(side);
			at = w.getBlockState(pos);
			more = addTo(at, name, side, hitY, sneaking, false);
		}
		planPos = pos;
		if (more != null) {
			return fits(w, pos, more) ? more : null;
		}
		if (!at.getBlock().isReplaceable(w, pos)) {
			return null;
		}
		BlockViaGen.Type type = real ? BlockViaGen.type(name) : null;
		// on a wall some blocks are another block (torches, coral fans, heads)
		if (type != null && side.getAxis() != EnumFacing.Axis.Y) {
			BlockViaGen.Type wall = BlockViaGen.type(wallName(name));
			if (wall != null && wall != type && !empty(w, pos.offset(side.getOpposite()))) {
				IBlockState st = wall.state(wall.with(wall.defaultVariant, "facing", side.getName2()));
				return fits(w, pos, st) ? st : null;
			}
		}
		IBlockState st = (type != null ? type.parts[0] : block).onBlockPlaced(w, pos, side, hitX, hitY, hitZ, 0, placer);
		if (name.endsWith("lantern")) {
			boolean up = side == EnumFacing.DOWN || side != EnumFacing.UP && placer != null && placer.rotationPitch < 0.0F;
			if (empty(w, up ? pos.up() : pos.down())) {
				up = !up; // the other way round, if something is there
				if (empty(w, up ? pos.up() : pos.down())) {
					return null;
				}
			}
			if (type != null) {
				st = type.state(type.with(type.defaultVariant, "hanging", up ? "true" : "false"));
			}
		} else if (!supported(w, pos, side, name, at)) {
			return null;
		}
		return fits(w, pos, st) ? st : null;
	}

	private static String wallName(String n) {
		return n.endsWith("_torch") ? n.substring(0, n.length() - 5) + "wall_torch"
				: n.endsWith("_coral_fan") ? n.substring(0, n.length() - 3) + "wall_fan"
						: n.equals("piglin_head") ? "piglin_wall_head" : n;
	}

	/** One more candle, petal... or the other half of a slab; null when this block doesn't take it. */
	@Nullable
	private static IBlockState addTo(IBlockState at, String name, EnumFacing side, float hitY, boolean sneaking,
			boolean clicked) {
		if (!(at.getBlock() instanceof BlockViaGen)) {
			return null;
		}
		BlockViaGen b = (BlockViaGen) at.getBlock();
		if (!b.type.name.equals(name)) {
			return null;
		}
		if (name.endsWith("_slab")) {
			String half = b.get(at, "type");
			if (half == null || half.equals("double")) {
				return null;
			}
			if (clicked) {
				boolean flat = side.getAxis() != EnumFacing.Axis.Y;
				boolean ok = half.equals("bottom") ? side == EnumFacing.UP || flat && hitY > 0.5F
						: side == EnumFacing.DOWN || flat && hitY <= 0.5F;
				if (!ok) {
					return null;
				}
			}
			return b.type.state(b.type.with(b.variantOf(at), "type", "double"));
		}
		if (sneaking) {
			return null;
		}
		for (int i = 0; i < COUNTS.length; i++) {
			String n = b.get(at, COUNTS[i]);
			if (n != null) {
				return n.equals("4") ? null
						: b.type.state(b.type.with(b.variantOf(at), COUNTS[i], String.valueOf(Integer.parseInt(n) + 1)));
			}
		}
		return null;
	}

	private static boolean ends(String name, String[] list) {
		for (int i = 0; i < list.length; i++) {
			if (name.endsWith(list[i])) {
				return true;
			}
		}
		return false;
	}

	/** Nothing a block could stand on, hang from or stick to: air, water, plants. */
	private static boolean empty(World w, BlockPos pos) {
		IBlockState s = w.getBlockState(pos);
		return s.getMaterial() == Material.AIR || s.getMaterial().isLiquid() || s.getMaterial().isReplaceable()
				|| s.getCollisionBoundingBox(w, pos) == Block.NULL_AABB;
	}

	/** The same vine or plant, which can go on growing. */
	private static boolean same(World w, BlockPos pos, String name) {
		String n = ViaItemRemap.blockName(w.getBlockState(pos).getBlock());
		return n != null && (n.equals(name) || n.equals(name + "_plant"));
	}

	private static boolean supported(World w, BlockPos pos, EnumFacing side, String name, IBlockState in) {
		if (name.equals("frogspawn")) {
			return w.getBlockState(pos.down()).getMaterial() == Material.WATER;
		}
		if ((name.equals("kelp") || name.equals("seagrass")) && in.getMaterial() != Material.WATER) {
			return false;
		}
		if (ends(name, ATTACHED)) {
			return !empty(w, pos.offset(side.getOpposite()));
		}
		if (ends(name, CEILING)) { // (before the plants: hanging_roots)
			return !empty(w, pos.up()) || same(w, pos.up(), name);
		}
		if (ends(name, SOIL) && !name.endsWith("mangrove_roots")) {
			return soil(w.getBlockState(pos.down()));
		}
		if (ends(name, FLOOR)) {
			return !empty(w, pos.down()) || same(w, pos.down(), name);
		}
		return true;
	}

	private static boolean soil(IBlockState s) {
		Material m = s.getMaterial();
		if (m == Material.GRASS || m == Material.GROUND || m == Material.CLAY) {
			return true;
		}
		String n = ViaItemRemap.blockName(s.getBlock());
		return n != null && (n.endsWith("moss_block") || n.equals("mud") || n.equals("muddy_mangrove_roots")
				|| n.equals("rooted_dirt") || n.equals("soul_soil") || n.endsWith("_nylium"));
	}

	/** Nobody (you included) stands where the block would be solid. */
	private static boolean fits(World w, BlockPos pos, IBlockState st) {
		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
		st.addCollisionBoxToList(w, pos, new AxisAlignedBB(pos).expandXyz(1.0D), boxes, (Entity) null, false);
		for (int i = 0; i < boxes.size(); i++) {
			if (!w.checkNoEntityCollision(boxes.get(i), (Entity) null)) {
				return false;
			}
		}
		return true;
	}
}
