package net.minecraft.client.renderer;

import com.google.common.collect.Maps;
import java.util.Map;
import java.util.Map.Entry;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelManager;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public class ItemModelMesher {
	private final Map<Integer, ModelResourceLocation> simpleShapes = Maps.<Integer, ModelResourceLocation>newHashMap();
	private final Map<Integer, IBakedModel> simpleShapesCache = Maps.<Integer, IBakedModel>newHashMap();
	/**
	 * Treasure Client: the same models keyed by a plain int. Every item drawn (hotbar, menus, held
	 * items) looked its model up through a boxed-Integer HashMap; on a slow device that was
	 * 1-2% of all CPU time with a chest menu open.
	 */
	private final com.carrotsearch.hppc.IntObjectHashMap<IBakedModel> tcFast = new com.carrotsearch.hppc.IntObjectHashMap<IBakedModel>(4096);
	private final Map<Item, ItemMeshDefinition> shapers = Maps.<Item, ItemMeshDefinition>newHashMap();
	private final ModelManager modelManager;

	public ItemModelMesher(ModelManager modelManager) {
		this.modelManager = modelManager;
	}

	public TextureAtlasSprite getParticleIcon(Item item) {
		return this.getParticleIcon(item, 0);
	}

	public TextureAtlasSprite getParticleIcon(Item item, int meta) {
		return this.getItemModel(new ItemStack(item, 1, meta)).getParticleTexture();
	}

	public IBakedModel getItemModel(ItemStack stack) {
		Item item = stack.getItem();
		IBakedModel ibakedmodel = this.getItemModel(item, this.getMetadata(stack));

		if (ibakedmodel == null) {
			ItemMeshDefinition itemmeshdefinition = this.shapers.get(item);

			if (itemmeshdefinition != null) {
				ibakedmodel = this.modelManager.getModel(itemmeshdefinition.getModelLocation(stack));
			}
		}

		if (ibakedmodel == null) {
			ibakedmodel = this.modelManager.getMissingModel();
		}

		return ibakedmodel;
	}

	protected int getMetadata(ItemStack stack) {
		return stack.getMaxDamage() > 0 ? 0 : stack.getMetadata();
	}

	@Nullable
	protected IBakedModel getItemModel(Item item, int meta) {
		IBakedModel m = this.tcFast.get(this.getIndex(item, meta));
		if (m == null) {
			m = TCGenModels.getItem(item); // Treasure Client: a general modern block
			if (m != null) {
				this.tcFast.put(this.getIndex(item, meta), m);
			}
		}
		return m;
	}

	private int getIndex(Item item, int meta) {
		return Item.getIdFromItem(item) << 16 | meta;
	}

	public void register(Item item, int meta, ModelResourceLocation location) {
		this.simpleShapes.put(Integer.valueOf(this.getIndex(item, meta)), location);
		IBakedModel m = this.modelManager.getModel(location);
		this.simpleShapesCache.put(Integer.valueOf(this.getIndex(item, meta)), m);
		this.tcFast.put(this.getIndex(item, meta), m);
	}

	public void register(Item item, ItemMeshDefinition definition) {
		this.shapers.put(item, definition);
	}

	public ModelManager getModelManager() {
		return this.modelManager;
	}

	public void rebuildCache() {
		this.simpleShapesCache.clear();
		this.tcFast.clear();

		for (Entry<Integer, ModelResourceLocation> entry : this.simpleShapes.entrySet()) {
			IBakedModel m = this.modelManager.getModel(entry.getValue());
			this.simpleShapesCache.put(entry.getKey(), m);
			this.tcFast.put(entry.getKey().intValue(), m);
		}
	}
}
