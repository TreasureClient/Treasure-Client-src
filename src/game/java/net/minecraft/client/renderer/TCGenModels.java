package net.minecraft.client.renderer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.lax1dude.eaglercraft.vector.Vector3f;
import net.minecraft.block.Block;
import net.minecraft.block.BlockViaGen;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ItemTransformVec3f;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

/**
 * Treasure Client: models for the general modern blocks ({@link BlockViaGen}).
 *
 * <p>Modern models use things the 1.12 model files can't say (free angles, three-axis rotations), so
 * the faces are worked out beforehand (tools/modernblocks/gen.py) and packed in one file. A model is
 * only built when the game first needs it, so hundreds of blocks cost next to nothing at startup.
 */
public final class TCGenModels {

	private TCGenModels() {
	}

	private static final ResourceLocation FILE = new ResourceLocation("tcblocks/models.bin");
	/** slot, face and hidden-by side, tint, shade; then four corners of 3 + 2 numbers */
	private static final int QUAD_BYTES = 4 + 4 * 10;
	/** down, up, north, south, west, east (0xAARRGGBB, all grey) */
	private static final int[] SHADE = { 0xFF7F7F7F, 0xFFFFFFFF, 0xFFCCCCCC, 0xFFCCCCCC, 0xFF999999, 0xFF999999 };

	/** The file; null when it isn't loaded. */
	private static byte[] data;
	private static int at;
	private static String[] textures;
	private static int[] geomAt;
	private static int[] setAt;
	private static int displayAt;
	private static int[] blockSet;
	private static int[][] blockTextures;
	private static Map<String, ItemEntry> items;
	/** Built models, by block number and variant. */
	private static Model[][] built;
	private static GeomCache[] geoms;

	private static final class ItemEntry {
		int geom, display;
		int[] textures;
		Model model;
	}

	/** The faces of one geometry: one list for each side that can be hidden, then the rest. */
	private static final class Faces {
		final List<List<BakedQuad>> bySide = new ArrayList<List<BakedQuad>>(7);
	}

	/** Geometries already built for a block (many variants share parts). */
	private static final class GeomCache {
		final Map<Integer, Faces> map = new HashMap<Integer, Faces>();
	}

	/** Parts with several looks, one picked per position (turtle eggs, bamboo...). */
	private static final class Choice {
		int total;
		int[] weights;
		Faces[] faces;

		Faces pick(long rand) {
			int r = Math.abs((int) rand >> 16) % this.total;
			for (int i = 0; i < this.weights.length; i++) {
				r -= this.weights[i];
				if (r < 0) {
					return this.faces[i];
				}
			}
			return this.faces[0];
		}
	}

	private static final class Model implements IBakedModel {
		Faces plain;
		Choice[] choices;
		boolean ao;
		TextureAtlasSprite particle;
		ItemCameraTransforms transforms = ItemCameraTransforms.DEFAULT;

		public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
			int s = side == null ? 6 : side.getIndex();
			if (this.choices == null) {
				return this.plain.bySide.get(s);
			}
			List<BakedQuad> first = this.plain.bySide.get(s);
			List<BakedQuad> out = null;
			for (int i = 0; i < this.choices.length; i++) {
				List<BakedQuad> q = this.choices[i].pick(rand).bySide.get(s);
				if (q.isEmpty()) {
					continue;
				}
				if (first.isEmpty()) {
					first = q;
				} else {
					if (out == null) {
						out = new ArrayList<BakedQuad>(first);
					}
					out.addAll(q);
				}
			}
			return out != null ? out : first;
		}

		public boolean isAmbientOcclusion() {
			return this.ao;
		}

		public boolean isGui3d() {
			return true;
		}

		public boolean isBuiltInRenderer() {
			return false;
		}

		public TextureAtlasSprite getParticleTexture() {
			return this.particle;
		}

		public ItemCameraTransforms getItemCameraTransforms() {
			return this.transforms;
		}

		public ItemOverrideList getOverrides() {
			return ItemOverrideList.NONE;
		}
	}

	// ---------------------------------------------------------------- reading the file

	private static int u8() {
		return data[at++] & 255;
	}

	private static int u16() {
		int v = (data[at] & 255) << 8 | data[at + 1] & 255;
		at += 2;
		return v;
	}

	private static int s16() {
		return (short) u16();
	}

	private static String str() {
		int n = u16();
		char[] c = new char[n];
		for (int i = 0; i < n; i++) {
			c[i] = (char) u8(); // names are plain ASCII
		}
		return new String(c);
	}

	private static int[] slots() {
		int[] t = new int[u8()];
		for (int i = 0; i < t.length; i++) {
			t[i] = u16();
		}
		return t;
	}

	/**
	 * Called each time the models are (re)loaded: forgets the built models and returns every texture
	 * they use, so the block atlas contains them.
	 */
	public static List<ResourceLocation> textures(IResourceManager manager) {
		List<ResourceLocation> out = new ArrayList<ResourceLocation>();
		try {
			if (data == null) {
				load(manager);
			}
			clear();
			for (int i = 0; i < textures.length; i++) {
				out.add(new ResourceLocation(textures[i]));
			}
		} catch (Throwable t) {
			data = null;
			org.apache.logging.log4j.LogManager.getLogger().error("Could not load the modern block models");
		}
		return out;
	}

	/** The atlas changed: models hold positions in it, so they have to be built again. */
	public static void clear() {
		if (data == null) {
			return;
		}
		built = new Model[blockSet.length][];
		geoms = new GeomCache[blockSet.length];
		for (ItemEntry e : items.values()) {
			e.model = null;
		}
	}

	private static void load(IResourceManager manager) throws IOException {
		InputStream in = manager.getResource(FILE).getInputStream();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 20);
		try {
			byte[] buf = new byte[16384];
			int n;
			while ((n = in.read(buf)) > 0) {
				bytes.write(buf, 0, n);
			}
		} finally {
			in.close();
		}
		read(bytes.toByteArray());
	}

	static void read(byte[] file) throws IOException {
		data = file;
		at = 0;
		if (u16() != 0x5443 || u16() != 0x4231) {
			throw new IOException("not a TCB1 file");
		}
		textures = new String[u16()];
		for (int i = 0; i < textures.length; i++) {
			textures[i] = str();
		}
		geomAt = new int[u16()];
		for (int i = 0; i < geomAt.length; i++) {
			geomAt[i] = at;
			int n = u16();
			at += n * QUAD_BYTES;
		}
		setAt = new int[u16()];
		for (int i = 0; i < setAt.length; i++) {
			setAt[i] = at;
			at += 2;
			int n = u16();
			while (n-- > 0) {
				skipVariant();
			}
		}
		int displays = u16();
		displayAt = at;
		at += displays * 72 * 4;
		int n = u16();
		blockSet = new int[n];
		blockTextures = new int[n][];
		for (int i = 0; i < n; i++) {
			String name = str();
			if (i < BlockViaGen.TYPES.length && !BlockViaGen.TYPES[i].name.equals(name)) {
				throw new IOException("models and blocks don't match: " + name);
			}
			blockSet[i] = u16();
			blockTextures[i] = slots();
		}
		n = u16();
		items = new HashMap<String, ItemEntry>();
		while (n-- > 0) {
			ItemEntry e = new ItemEntry();
			String name = str();
			e.geom = u16();
			e.display = u16();
			e.textures = slots();
			items.put(name, e);
		}
		if (at != data.length) {
			throw new IOException("wrong length");
		}
	}

	private static void skipVariant() {
		int parts = u8();
		while (parts-- > 0) {
			int alts = u8();
			at += alts * 3;
		}
	}

	// ---------------------------------------------------------------- building

	private static TextureAtlasSprite sprite(int texture) {
		return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite("minecraft:" + textures[texture]);
	}

	private static Faces faces(int geom, int[] tex) {
		Faces f = new Faces();
		for (int i = 0; i < 7; i++) {
			f.bySide.add(Collections.<BakedQuad>emptyList());
		}
		if (geom < 0) {
			return f;
		}
		TextureAtlasSprite[] sprites = new TextureAtlasSprite[tex.length];
		at = geomAt[geom];
		int n = u16();
		while (n-- > 0) {
			int slot = u8(), dirs = u8(), tint = data[at++], shade = u8();
			TextureAtlasSprite sp = sprites[slot];
			if (sp == null) {
				sp = sprites[slot] = sprite(tex[slot]);
			}
			int color = shade == 0 ? -1 : SHADE[shade - 1];
			int[] v = new int[28];
			for (int i = 0; i < 28; i += 7) {
				v[i] = Float.floatToRawIntBits(s16() / 8192.0F);
				v[i + 1] = Float.floatToRawIntBits(s16() / 8192.0F);
				v[i + 2] = Float.floatToRawIntBits(s16() / 8192.0F);
				v[i + 3] = color;
				v[i + 4] = Float.floatToRawIntBits(sp.getInterpolatedU(s16() / 1024.0D));
				v[i + 5] = Float.floatToRawIntBits(sp.getInterpolatedV(s16() / 1024.0D));
			}
			int side = dirs >> 3 & 7;
			if (side > 6) {
				side = 6; // never hidden
			}
			List<BakedQuad> list = f.bySide.get(side);
			if (list.isEmpty()) {
				list = new ArrayList<BakedQuad>(4);
				f.bySide.set(side, list);
			}
			list.add(new BakedQuad(v, tint, EnumFacing.getFront(dirs & 7), sp));
		}
		return f;
	}

	private static Faces cached(int block, int geom) {
		GeomCache c = geoms[block];
		if (c == null) {
			c = geoms[block] = new GeomCache();
		}
		Integer key = Integer.valueOf(geom);
		Faces f = c.map.get(key);
		if (f == null) {
			int back = at;
			f = faces(geom, blockTextures[block]);
			at = back;
			c.map.put(key, f);
		}
		return f;
	}

	/** The model of a general modern block, or null when the models file isn't there. */
	@Nullable
	public static IBakedModel get(IBlockState state) {
		if (data == null) {
			return null;
		}
		BlockViaGen b = (BlockViaGen) state.getBlock();
		int block = b.type.index, variant = b.variantOf(state);
		Model[] models = built[block];
		if (models == null) {
			models = built[block] = new Model[b.type.variants()];
		}
		Model m = models[variant];
		if (m == null) {
			m = models[variant] = build(block, variant);
		}
		return m;
	}

	private static Model build(int block, int variant) {
		Model m = new Model();
		at = setAt[blockSet[block]];
		m.ao = u8() != 0;
		m.particle = sprite(blockTextures[block][u8()]);
		u16();
		while (variant-- > 0) {
			skipVariant();
		}
		List<Choice> choices = new ArrayList<Choice>();
		int parts = u8();
		while (parts-- > 0) {
			int alts = u8();
			if (alts == 1) {
				u8(); // the generator joins all parts with one look, so there is at most one
				m.plain = cached(block, u16());
			} else {
				Choice c = new Choice();
				c.weights = new int[alts];
				c.faces = new Faces[alts];
				for (int i = 0; i < alts; i++) {
					c.weights[i] = u8();
					c.total += c.weights[i];
					c.faces[i] = cached(block, u16());
				}
				choices.add(c);
			}
		}
		if (m.plain == null) {
			m.plain = cached(block, -1);
		}
		if (!choices.isEmpty()) {
			m.choices = new Choice[choices.size()];
			for (int i = 0; i < m.choices.length; i++) {
				m.choices[i] = choices.get(i);
			}
		}
		return m;
	}

	// ---------------------------------------------------------------- items

	@Nullable
	private static ItemEntry entry(Item item) {
		if (data == null || !(item instanceof ItemBlock)) {
			return null;
		}
		Block b = ((ItemBlock) item).getBlock();
		return b instanceof BlockViaGen ? items.get(((BlockViaGen) b).type.name) : null;
	}

	/** This item's model comes from here (flat ones have a normal model file). */
	public static boolean hasItem(Item item) {
		return entry(item) != null;
	}

	@Nullable
	public static IBakedModel getItem(Item item) {
		ItemEntry e = entry(item);
		if (e == null) {
			return null;
		}
		if (e.model == null) {
			Model m = new Model();
			m.plain = faces(e.geom, e.textures);
			m.particle = sprite(e.textures[0]);
			at = displayAt + e.display * 72 * 4;
			ItemTransformVec3f[] t = new ItemTransformVec3f[8];
			for (int i = 0; i < 8; i++) {
				t[i] = new ItemTransformVec3f(vec(), vec(), vec());
			}
			m.transforms = new ItemCameraTransforms(t[0], t[1], t[2], t[3], t[4], t[5], t[6], t[7]);
			e.model = m;
		}
		return e.model;
	}

	private static Vector3f vec() {
		float x = f32(), y = f32(), z = f32();
		return new Vector3f(x, y, z);
	}

	private static float f32() {
		int hi = u16();
		return Float.intBitsToFloat(hi << 16 | u16());
	}
}
