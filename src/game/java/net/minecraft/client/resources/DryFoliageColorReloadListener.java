package net.minecraft.client.resources;

import java.io.IOException;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.BiomeColorHelper;

/** Treasure Client: the colours of leaf litter, like grass and foliage colours. */
public class DryFoliageColorReloadListener implements IResourceManagerReloadListener {
	private static final ResourceLocation LOC = new ResourceLocation("textures/colormap/dry_foliage.png");

	public void onResourceManagerReload(IResourceManager resourceManager) {
		try {
			BiomeColorHelper.tcDryFoliage = TextureUtil.readImageData_SWAP_RB(resourceManager, LOC);
		} catch (IOException e) {
			// keep the plain colour
		}
	}
}
