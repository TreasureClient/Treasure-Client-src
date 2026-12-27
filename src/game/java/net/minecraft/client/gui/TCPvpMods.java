package net.minecraft.client.gui;

import net.lax1dude.eaglercraft.EagRuntime;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.lax1dude.eaglercraft.vector.Matrix4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

/**
 * Treasure Client: Reach Display, Combo Counter, Item Counter, Scoreboard and Block Outline.
 *
 * Reach and combo only count hits the server confirmed (the target's hurt animation started
 * within a second of your attack), so they show what really happened. Nothing here changes how the
 * game plays: they only show information or change how things look.
 */
public final class TCPvpMods {

	private TCPvpMods() {}

	// ---- settings (from the mod menu, via tcmods) ----
	public static boolean reachOn, comboOn, itemsOn;
	/** Item Counter: which items to count (arrow, pearl, gapple, totem, potion, blocks). */
	public static boolean icArrow = true, icPearl = true, icGapple = true, icTotem = true, icPotion = true, icBlocks = false;

	public static boolean sbOn;
	public static boolean sbNoNums = true;
	public static float sbScale = 1.0f;
	/** 0 = normal background, 1 = lighter, 2 = none. */
	public static int sbBg = 0;

	public static boolean boOn;
	public static int boColor = 0x000000;
	/** Block Outline colour is the Rainbow choice (Visuals colour picker). */
	public static boolean boRainbow = false;
	// Sword Outline (1.7): a coloured outline around the sword in your own hand
	public static boolean swOn = false, swRainbow = false, swAxes = false;
	public static int swColor = 0xFFD76B, swWidth = 2;
	public static float boAlpha = 0.4f;
	public static float boWidth = 2.0f;
	public static boolean boFill = false;
	/** 1.7 block highlight: a soft wide halo under the lines, and a gentle pulse. */
	public static boolean boGlow = false, boPulse = false;

	public static void reset() {
		reachOn = false; comboOn = false; itemsOn = false;
		icArrow = true; icPearl = true; icGapple = true; icTotem = true; icPotion = true; icBlocks = false;
		sbOn = false; sbNoNums = true; sbScale = 1.0f; sbBg = 0;
		boOn = false; boColor = 0x000000; boRainbow = false; boAlpha = 0.4f; boWidth = 2.0f; boFill = false; boGlow = false; boPulse = false;
		swOn = false; swRainbow = false; swAxes = false; swColor = 0xFFD76B; swWidth = 2;
	}

	/** One tcmods setting; returns false if it isn't one of ours. */
	public static boolean parse(String k, String v) {
		boolean on = v.equals("1");
		switch (k) {
		case "reachDisp": reachOn = on; return true;
		case "combo": comboOn = on; return true;
		case "itemCount": itemsOn = on; return true;
		case "icArrow": icArrow = on; return true;
		case "icPearl": icPearl = on; return true;
		case "icGapple": icGapple = on; return true;
		case "icTotem": icTotem = on; return true;
		case "icPotion": icPotion = on; return true;
		case "icBlocks": icBlocks = on; return true;
		case "sbOn": sbOn = on; TCHudCache.invalidate(); return true;
		case "sbNoNums": sbNoNums = on; TCHudCache.invalidate(); return true;
		case "sbScale": sbScale = num(v, 100, 50, 150) / 100.0f; TCHudCache.invalidate(); return true;
		case "sbBg": sbBg = v.equals("none") ? 2 : v.equals("light") ? 1 : 0; TCHudCache.invalidate(); return true;
		case "boOn": boOn = on; return true;
		case "boColor":
			boRainbow = v.equals("rainbow");
			if (!boRainbow) try { boColor = Integer.parseInt(v, 16) & 0xFFFFFF; } catch (Throwable t) {}
			return true;
		case "boAlpha": boAlpha = num(v, 40, 10, 100) / 100.0f; return true;
		case "boWidth": boWidth = num(v, 2, 1, 6); return true;
		case "boFill": boFill = on; return true;
		case "boGlow": boGlow = on; return true;
		case "boPulse": boPulse = on; return true;
		case "swOn": swOn = on; return true;
		case "swColor":
			swRainbow = v.equals("rainbow");
			if (!swRainbow) try { swColor = Integer.parseInt(v, 16) & 0xFFFFFF; } catch (Throwable t) {}
			return true;
		case "swWidth": swWidth = (int) num(v, 2, 1, 4); return true;
		case "swAxes": swAxes = on; return true;
		default: return false;
		}
	}

	private static int num(String v, int def, int lo, int hi) {
		try {
			return Math.max(lo, Math.min(hi, Integer.parseInt(v)));
		} catch (Throwable t) {
			return def;
		}
	}

	// ---- Reach Display + Combo Counter ----
	private static Entity attacked;
	private static long attackAt;
	private static double attackReach = -1;
	private static int attackHurt, myHurt; // hurt timers, to see a new hurt start
	private static double reach = -1;
	private static int combo;
	private static long comboAt;

	private static long now() {
		return EagRuntime.steadyTimeMillis();
	}

	/** You attacked something (PlayerControllerMP.attackEntity). */
	public static void onAttack(Minecraft mc, Entity target) {
		if (!(reachOn || comboOn) || mc.player == null || !(target instanceof EntityLivingBase)) {
			return;
		}
		try {
			EntityPlayer p = mc.player;
			Vec3d eye = p.getPositionEyes(1.0F);
			double d;
			RayTraceResult r = mc.objectMouseOver;
			if (r != null && r.typeOfHit == RayTraceResult.Type.ENTITY && r.entityHit == target && r.hitVec != null) {
				d = eye.distanceTo(r.hitVec); // where your crosshair touched its hitbox
			} else {
				AxisAlignedBB bb = target.getEntityBoundingBox();
				double x = Math.max(bb.minX, Math.min(eye.xCoord, bb.maxX));
				double y = Math.max(bb.minY, Math.min(eye.yCoord, bb.maxY));
				double z = Math.max(bb.minZ, Math.min(eye.zCoord, bb.maxZ));
				d = eye.distanceTo(new Vec3d(x, y, z)); // nearest point of its hitbox
			}
			attacked = target;
			attackAt = now();
			attackReach = d;
			attackHurt = ((EntityLivingBase) target).hurtTime;
			++lagAttacks;
		} catch (Throwable t) {}
	}

	// for .lag full: attacks you made and how many the server confirmed, since the last .lag
	private static int lagAttacks, lagHits;

	/** ".lag full" line for Reach Display / Combo Counter, or null when both are off; resets the counts. */
	public static String lagLine() {
		if (!(reachOn || comboOn)) {
			return null;
		}
		String s = "\u00a77  reach/combo: \u00a7f" + lagAttacks + "\u00a77 attacks, \u00a7f" + lagHits
				+ "\u00a77 confirmed by the server";
		lagAttacks = lagHits = 0;
		return s;
	}

	/**
	 * The server said this entity got hurt (status 2 or 33, EntityLivingBase.handleStatusUpdate):
	 * you got hit (combo resets), or the one you just attacked did (a confirmed hit).
	 */
	public static void onHurt(Entity e) {
		if (!(reachOn || comboOn) || e == null) {
			return;
		}
		Minecraft mc = Minecraft.getMinecraft();
		if (mc == null || mc.player == null) {
			return;
		}
		if (e == mc.player) {
			combo = 0; // you got hit
			return;
		}
		long t = now();
		if (e == attacked && t - attackAt < 1000L) {
			++lagHits;
			reach = attackReach;
			combo = (t - comboAt < 3000L) ? combo + 1 : 1;
			comboAt = t;
			attackAt = 0; // the next hurt for the same hit doesn't count again
		}
	}

	/** Every client tick: forget the fight when you leave, and end an old combo. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) {
			attacked = null;
			combo = 0;
			reach = -1;
			return;
		}
		if (attacked != null && attacked.isDead) {
			attacked = null;
		}
		// Many servers (through ViaVersion/ViaBackwards especially) report a hit as a hurt animation, not
		// the hurt status the hook in EntityLivingBase sees; then Reach stayed on its first number. So also
		// count the hit when the one you swung at starts its hurt flash, however the server said so.
		if (attacked instanceof EntityLivingBase && attackAt != 0 && now() - attackAt < 1000L) {
			int h = ((EntityLivingBase) attacked).hurtTime;
			if (h > attackHurt) onHurt(attacked);
			else attackHurt = h;
		}
		int mine = mc.player.hurtTime;
		if (mine > myHurt) combo = 0; // you got hit: the combo ends
		myHurt = mine;
		if (combo > 0 && now() - comboAt >= 3000L) {
			combo = 0;
		}
	}

	/** Adds the HUD lines for the overlay (TreasureHud). */
	public static void hud(EntityPlayer p, StringBuilder sb) {
		if (reachOn) {
			// the last hit's reach stays until the next one ("-" before your first hit)
			sb.append("reach=").append(reach < 0 ? "-" : String.valueOf(Math.round(reach * 100.0) / 100.0)).append('\n');
		}
		if (comboOn) {
			sb.append("combo=").append(combo).append('\n');
		}
		if (itemsOn) {
			int arrow = 0, pearl = 0, gapple = 0, totem = 0, potion = 0, blocks = 0;
			try {
				int n = p.inventory.getSizeInventory();
				for (int i = 0; i < n; ++i) {
					ItemStack s = p.inventory.getStackInSlot(i);
					if (s == null || s.func_190926_b()) {
						continue;
					}
					Item it = s.getItem();
					int c = s.func_190916_E();
					if (it == Items.ARROW || it == Items.TIPPED_ARROW || it == Items.SPECTRAL_ARROW) arrow += c;
					else if (it == Items.ENDER_PEARL) pearl += c;
					else if (it == Items.GOLDEN_APPLE) gapple += c;
					else if (it == Items.TOTEM_OF_UNDYING) totem += c;
					else if (it == Items.SPLASH_POTION || it == Items.LINGERING_POTION) potion += c;
					else if (it instanceof ItemBlock && i < 36) blocks += c; // armor slots don't count
				}
			} catch (Throwable t) {}
			sb.append("items=");
			if (icArrow) sb.append("arrow:").append(arrow).append('~');
			if (icPearl) sb.append("pearl:").append(pearl).append('~');
			if (icGapple) sb.append("gapple:").append(gapple).append('~');
			if (icTotem) sb.append("totem:").append(totem).append('~');
			if (icPotion) sb.append("potion:").append(potion).append('~');
			if (icBlocks) sb.append("blocks:").append(blocks).append('~');
			sb.append('\n');
		}
	}

	// ---- Block Outline ----
	private static final Matrix4f INV = new Matrix4f();

	/**
	 * Draws the box around the block you're looking at (already offset to the camera) with the
	 * chosen colour, thickness and fill. Lines are flat strips facing the camera, so any
	 * thickness works (browsers draw GL lines 1 pixel wide whatever width is asked for).
	 */
	public static void drawOutline(Minecraft mc, AxisAlignedBB bb) {
		int col = boRainbow ? TCVisuals.rainbow(4000L) : boColor;
		float r = (col >> 16 & 255) / 255.0f, g = (col >> 8 & 255) / 255.0f, b = (col & 255) / 255.0f;
		Tessellator tess = Tessellator.getInstance();
		WorldRenderer wr = tess.getBuffer();
		boolean cull = GlStateManager.isCullEnabled();
		GlStateManager.disableCull();
		// Pulse: the whole highlight breathes between 55% and 100% of its opacity (one breath every 2 s)
		float alpha = boPulse
				? boAlpha * (0.775f + 0.225f * (float) Math.sin(Minecraft.getSystemTime() / 1000.0 * Math.PI))
				: boAlpha;
		if (boFill) {
			GlStateManager.color(r, g, b, alpha * 0.35f);
			wr.begin(7, DefaultVertexFormats.POSITION);
			face(wr, bb);
			tess.draw();
		}
		// the camera, in the box's coordinates
		Matrix4f.invert(GlStateManager.getModelViewReference(), INV);
		double cx = INV.m30, cy = INV.m31, cz = INV.m32;
		float p11 = GlStateManager.getProjectionReference().m11;
		double px = 1.0 / (Math.max(0.1, Math.abs(p11)) * Math.max(1, mc.displayHeight)); // world size of a pixel at distance 1
		double hw = boWidth * px; // half the width at distance 1 (strip is boWidth pixels wide)
		if (boGlow) {
			// Glow: the same edges, much wider and faint, drawn first so they sit under the lines
			GlStateManager.color(r, g, b, alpha * 0.3f);
			edges(wr, tess, bb, cx, cy, cz, hw * 3.0 + px * 2.0);
		}
		GlStateManager.color(r, g, b, alpha);
		edges(wr, tess, bb, cx, cy, cz, hw);
		if (cull) {
			GlStateManager.enableCull();
		}
	}

	/** The 12 edges of the box as camera-facing strips of half-width hw (at distance 1). */
	private static void edges(WorldRenderer wr, Tessellator tess, AxisAlignedBB bb, double cx, double cy, double cz, double hw) {
		wr.begin(7, DefaultVertexFormats.POSITION);
		double x0 = bb.minX, y0 = bb.minY, z0 = bb.minZ, x1 = bb.maxX, y1 = bb.maxY, z1 = bb.maxZ;
		edge(wr, x0, y0, z0, x1, y0, z0, cx, cy, cz, hw);
		edge(wr, x0, y0, z1, x1, y0, z1, cx, cy, cz, hw);
		edge(wr, x0, y1, z0, x1, y1, z0, cx, cy, cz, hw);
		edge(wr, x0, y1, z1, x1, y1, z1, cx, cy, cz, hw);
		edge(wr, x0, y0, z0, x0, y1, z0, cx, cy, cz, hw);
		edge(wr, x1, y0, z0, x1, y1, z0, cx, cy, cz, hw);
		edge(wr, x0, y0, z1, x0, y1, z1, cx, cy, cz, hw);
		edge(wr, x1, y0, z1, x1, y1, z1, cx, cy, cz, hw);
		edge(wr, x0, y0, z0, x0, y0, z1, cx, cy, cz, hw);
		edge(wr, x1, y0, z0, x1, y0, z1, cx, cy, cz, hw);
		edge(wr, x0, y1, z0, x0, y1, z1, cx, cy, cz, hw);
		edge(wr, x1, y1, z0, x1, y1, z1, cx, cy, cz, hw);
		tess.draw();
	}

	/** One edge as a strip facing the camera, stretched a little past its ends to fill corners. */
	private static void edge(WorldRenderer wr, double ax, double ay, double az, double bx, double by, double bz,
			double cx, double cy, double cz, double hw) {
		double dx = bx - ax, dy = by - ay, dz = bz - az;
		double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0E-6) {
			return;
		}
		dx /= len; dy /= len; dz /= len;
		double vx = (ax + bx) * 0.5 - cx, vy = (ay + by) * 0.5 - cy, vz = (az + bz) * 0.5 - cz;
		double dist = Math.sqrt(vx * vx + vy * vy + vz * vz);
		double w = hw * Math.max(0.05, dist);
		// sideways = edge direction x view direction
		double sx = dy * vz - dz * vy, sy = dz * vx - dx * vz, sz = dx * vy - dy * vx;
		double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (sl < 1.0E-9) {
			return; // looking straight along the edge
		}
		sx *= w / sl; sy *= w / sl; sz *= w / sl;
		ax -= dx * w; ay -= dy * w; az -= dz * w;
		bx += dx * w; by += dy * w; bz += dz * w;
		wr.pos(ax - sx, ay - sy, az - sz).endVertex();
		wr.pos(bx - sx, by - sy, bz - sz).endVertex();
		wr.pos(bx + sx, by + sy, bz + sz).endVertex();
		wr.pos(ax + sx, ay + sy, az + sz).endVertex();
	}

	private static void face(WorldRenderer wr, AxisAlignedBB bb) {
		double x0 = bb.minX, y0 = bb.minY, z0 = bb.minZ, x1 = bb.maxX, y1 = bb.maxY, z1 = bb.maxZ;
		quad(wr, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
		quad(wr, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
		quad(wr, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
		quad(wr, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
		quad(wr, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		quad(wr, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
	}

	private static void quad(WorldRenderer wr, double ax, double ay, double az, double bx, double by, double bz,
			double cx, double cy, double cz, double dx, double dy, double dz) {
		wr.pos(ax, ay, az).endVertex();
		wr.pos(bx, by, bz).endVertex();
		wr.pos(cx, cy, cz).endVertex();
		wr.pos(dx, dy, dz).endVertex();
	}
	// ------------------------------------------------------------------ Sword Outline
	// The sword is drawn a few extra times behind the real one, nudged up, down and to the sides by the
	// outline's thickness, in one flat colour (the shader's colour blend: texture shape, our colour). The
	// copies are grown from the eye, which keeps them in the same place on screen but pushes them back,
	// so the real sword covers them except at its edges. Same idea as the Fabric mod.
	private static final Matrix4f SW_SAVED = new Matrix4f(), SW_SHIFT = new Matrix4f(), SW_OUT = new Matrix4f();
	private static final net.lax1dude.eaglercraft.vector.Vector3f SW_VEC = new net.lax1dude.eaglercraft.vector.Vector3f();
	private static final float SW_GROW = 1.05f;

	public static boolean swordOutlined(ItemStack s) {
		if (!swOn || s == null || s.func_190926_b()) return false;
		Item it = s.getItem();
		return it instanceof net.minecraft.item.ItemSword || (swAxes && it instanceof net.minecraft.item.ItemAxe);
	}

	/** Draws the outline copies; call just before the real item is drawn. */
	public static void swordOutline(Runnable draw) {
		Minecraft mc = Minecraft.getMinecraft();
		int col = swRainbow ? TCVisuals.rainbow(4000L) : swColor;
		float r = (col >> 16 & 255) / 255.0f, g = (col >> 8 & 255) / 255.0f, b = (col & 255) / 255.0f;
		float d = Math.max(1, Math.min(4, swWidth)) * SW_GROW / Math.max(1, mc.displayHeight);
		float diag = d * 0.7071f;
		float[] offs = { d, 0, -d, 0, 0, d, 0, -d, diag, diag, -diag, diag, diag, -diag, -diag, -diag };
		boolean lit = GlStateManager.isLightingOn();
		SW_SAVED.load(GlStateManager.getModelViewReference());
		GlStateManager.disableLighting();
		GlStateManager.enableShaderBlendAdd();
		GlStateManager.setShaderBlendSrc(0.0f, 0.0f, 0.0f, 1.0f);
		GlStateManager.setShaderBlendAdd(r, g, b, 0.0f);
		try {
			for (int i = 0; i < offs.length; i += 2) {
				SW_SHIFT.setIdentity();
				SW_VEC.set(offs[i], offs[i + 1], 0.0f);
				SW_SHIFT.translate(SW_VEC);
				SW_VEC.set(SW_GROW, SW_GROW, SW_GROW);
				SW_SHIFT.scale(SW_VEC);
				Matrix4f.mul(SW_SHIFT, SW_SAVED, SW_OUT);
				GlStateManager.loadMatrix(SW_OUT);
				draw.run();
			}
		} finally {
			GlStateManager.loadMatrix(SW_SAVED);
			GlStateManager.setShaderBlendSrc(1.0f, 1.0f, 1.0f, 1.0f);
			GlStateManager.setShaderBlendAdd(0.0f, 0.0f, 0.0f, 0.0f);
			GlStateManager.disableShaderBlendAdd();
			if (lit) GlStateManager.enableLighting();
		}
	}
}
