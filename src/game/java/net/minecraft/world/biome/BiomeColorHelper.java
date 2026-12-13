package net.minecraft.world.biome;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

public class BiomeColorHelper {
	private static final BiomeColorHelper.ColorResolver GRASS_COLOR = new BiomeColorHelper.ColorResolver() {
		public int getColorAtPos(Biome biome, BlockPos blockPosition) {
			return biome.getGrassColorAtPos(blockPosition);
		}
	};
	private static final BiomeColorHelper.ColorResolver FOLIAGE_COLOR = new BiomeColorHelper.ColorResolver() {
		public int getColorAtPos(Biome biome, BlockPos blockPosition) {
			return biome.getFoliageColorAtPos(blockPosition);
		}
	};
	private static final BiomeColorHelper.ColorResolver WATER_COLOR = new BiomeColorHelper.ColorResolver() {
		public int getColorAtPos(Biome biome, BlockPos blockPosition) {
			return biome.getWaterColor();
		}
	};

	private static int getColorAtPos(IBlockAccess blockAccess, BlockPos pos,
			BiomeColorHelper.ColorResolver colorResolver) {
		int i = 0;
		int j = 0;
		int k = 0;

		for (BlockPos blockpos$mutableblockpos : BlockPos.getAllInBoxMutable(pos.add(-1, 0, -1),
				pos.add(1, 0, 1))) {
			int l = colorResolver.getColorAtPos(blockAccess.getBiome(blockpos$mutableblockpos),
					blockpos$mutableblockpos);
			i += (l & 16711680) >> 16;
			j += (l & 65280) >> 8;
			k += l & 255;
		}

		return (i / 9 & 255) << 16 | (j / 9 & 255) << 8 | k / 9 & 255;
	}

	public static int getGrassColorAtPos(IBlockAccess blockAccess, BlockPos pos) {
		return getColorAtPos(blockAccess, pos, GRASS_COLOR);
	}

	public static int getFoliageColorAtPos(IBlockAccess blockAccess, BlockPos pos) {
		return getColorAtPos(blockAccess, pos, FOLIAGE_COLOR);
	}

	public static int getWaterColorAtPos(IBlockAccess blockAccess, BlockPos pos) {
		return getColorAtPos(blockAccess, pos, WATER_COLOR);
	}

	/** Treasure Client: dry_foliage.png (leaf litter), 256x256; null until it's loaded. */
	public static int[] tcDryFoliage;

	private static final BiomeColorHelper.ColorResolver DRY_FOLIAGE_COLOR = new BiomeColorHelper.ColorResolver() {
		public int getColorAtPos(Biome biome, BlockPos blockPosition) {
			int id = Biome.getIdForBiome(biome);
			if (id == 6 || id == 134 || id == 29 || id == 157) {
				return 0x7B5334; // swamps and dark forests
			}
			if (id == 131) {
				return 0xA0A69C; // pale garden (ViaBackwards sends it as this biome)
			}
			return tcDryColor(biome.getTemperature(), biome.getRainfall());
		}
	};

	private static int tcDryColor(float temperature, float rainfall) {
		if (tcDryFoliage == null || tcDryFoliage.length < 65536) {
			return 0x9B7A4B;
		}
		double t = Math.max(0.0F, Math.min(1.0F, temperature));
		double r = Math.max(0.0F, Math.min(1.0F, rainfall)) * t;
		return tcDryFoliage[(int) ((1.0D - r) * 255.0D) << 8 | (int) ((1.0D - t) * 255.0D)] & 0xFFFFFF;
	}

	/** Treasure Client: the colour of leaf litter here. */
	public static int tcDryFoliageAt(IBlockAccess blockAccess, BlockPos pos) {
		return blockAccess == null || pos == null ? tcDryColor(0.8F, 0.4F)
				: getColorAtPos(blockAccess, pos, DRY_FOLIAGE_COLOR);
	}

	public interface ColorResolver {
		int getColorAtPos(Biome biome, BlockPos blockPosition);
	}
}
