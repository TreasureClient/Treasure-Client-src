package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.world.World;

/**
 * Treasure Client: modern signs (spruce, cherry, hanging signs...). The board is part of the world
 * mesh; the text comes from a normal sign tile entity, which the server fills in like on any sign.
 */
public class BlockViaGenSign extends BlockViaGen implements ITileEntityProvider {

	BlockViaGenSign(Type type, int base, int count, Material material) {
		super(type, base, count, material);
		this.isBlockContainer = true;
	}

	public TileEntity createNewTileEntity(World worldIn, int meta) {
		return new TileEntitySign();
	}

	public void breakBlock(World worldIn, net.minecraft.util.math.BlockPos pos, IBlockState state) {
		super.breakBlock(worldIn, pos, state);
		worldIn.removeTileEntity(pos);
	}

	public boolean isHanging() {
		return this.type.name.endsWith("_hanging_sign");
	}

	/** Which way the text faces, in degrees like a player's yaw. */
	public float angle(IBlockState state) {
		String r = this.get(state, "rotation");
		if (r != null) {
			return Integer.parseInt(r) * 22.5F;
		}
		String f = this.get(state, "facing");
		return "west".equals(f) ? 90.0F : "north".equals(f) ? 180.0F : "east".equals(f) ? 270.0F : 0.0F;
	}

	/** The board hangs against a wall (not on a post or chains). */
	public boolean onWall(IBlockState state) {
		return this.get(state, "facing") != null && !this.isHanging();
	}
}
