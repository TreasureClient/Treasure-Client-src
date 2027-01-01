package net.minecraft.tcpvp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Enchantments;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemSpear;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

/**
 * Treasure Client — the modern (Java 1.21.11) spear in singleplayer and Practice. On a modern
 * server the server does all of this itself; here our own server does it, with the numbers from
 * the Minecraft Wiki ("Spear", "Lunge"):
 * <ul>
 * <li><b>Jab</b> (left click, needs a full attack charge): hits every entity along your aim from
 * 2 to 4.5 blocks, with the spear's damage and enchantments (Sharpness, Smite, Bane of Arthropods,
 * Fire Aspect, Knockback, Looting work as on any weapon). No critical hits, no sweep.</li>
 * <li><b>Lunge</b> I-III: each jab pushes you forward 0.458 blocks per tick per level (horizontal
 * part of where you look), costs 4 exhaustion per level and 1 durability. Not while riding,
 * gliding or in water, or below 7 food (creative always).</li>
 * <li><b>Charge</b> (hold right click): after the spear's delay, every tick it hits entities along
 * your aim (2 to 4.5 blocks). Damage = multiplier x your speed toward them (blocks per second,
 * rounded up) plus enchantment damage, from 4.6 blocks per second; knockback from 5.1 (first two
 * stages); knocks riders off in the first stage at the spear's dismount speed. Each entity can be
 * hit again after 10 ticks. Stages end at the spear's dismount, knockback and damage times.</li>
 * </ul>
 */
public final class TCSpear {

	public static final String LUNGE = "lunge";
	private static final int CONTACT_COOLDOWN = 10;

	private TCSpear() {
	}

	/** Lunge level of a spear (kept in the item's "TCEnch" tag, like the mace enchantments). */
	public static int lunge(ItemStack s) {
		if (!ItemSpear.isSpear(s) || !s.hasTagCompound()) {
			return 0;
		}
		return s.getTagCompound().getCompoundTag("TCEnch").getInteger(LUNGE);
	}

	/** Entities along the player's aim between the spear's min and max reach, nearest first. */
	private static List<Entity> targets(EntityPlayer p) {
		Vec3d eye = p.getPositionEyes(1.0F);
		Vec3d look = p.getLook(1.0F);
		double max = ItemSpear.MAX_REACH, min = ItemSpear.MIN_REACH;
		Vec3d end = eye.addVector(look.xCoord * max, look.yCoord * max, look.zCoord * max);
		List<Entity> near = p.world.getEntitiesWithinAABBExcludingEntity(p, p.getEntityBoundingBox()
				.addCoord(look.xCoord * max, look.yCoord * max, look.zCoord * max).expand(1.0D, 1.0D, 1.0D));
		List<Entity> out = new ArrayList<>();
		List<Double> dist = new ArrayList<>();
		for (int i = 0; i < near.size(); ++i) {
			Entity e = near.get(i);
			if (!e.canBeCollidedWith() || !e.canBeAttackedWithItem() || e.isDead
					|| (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator())
					|| e.getLowestRidingEntity() == p.getLowestRidingEntity()) {
				continue;
			}
			AxisAlignedBB bb = e.getEntityBoundingBox()
					.expandXyz((double) e.getCollisionBorderSize() + ItemSpear.HITBOX_MARGIN);
			if (bb.isVecInside(eye)) {
				continue; // closer than the spear's minimum reach
			}
			RayTraceResult r = bb.calculateIntercept(eye, end);
			if (r == null) {
				continue;
			}
			double d = eye.distanceTo(r.hitVec);
			if (d < min || d > max) {
				continue;
			}
			if (p.world.rayTraceBlocks(eye, r.hitVec, false, true, false) != null) {
				continue; // a wall in the way
			}
			int k = 0;
			while (k < dist.size() && dist.get(k) <= d) {
				++k;
			}
			out.add(k, e);
			dist.add(k, d);
		}
		return out;
	}

	/** A jab (the client sent player action STAB). */
	public static void jab(EntityPlayerMP p) {
		ItemStack st = p.getHeldItemMainhand();
		if (!ItemSpear.isSpear(st) || p.isSpectator() || p.isHandActive()) {
			return;
		}
		if (p.getCooledAttackStrength(0.5F) < 0.9F) {
			return; // a jab needs a full attack charge
		}
		List<Entity> hit = targets(p);
		p.tcJabbing = true;
		try {
			for (int i = 0; i < hit.size(); ++i) {
				p.attackTargetEntityWithCurrentItem(hit.get(i));
			}
		} finally {
			p.tcJabbing = false;
		}
		p.resetCooldown();
		int lv = lunge(st);
		if (lv > 0 && !p.isRiding() && !p.isElytraFlying() && !p.isInWater()
				&& (p.capabilities.isCreativeMode || p.getFoodStats().getFoodLevel() >= 7)) {
			Vec3d look = p.getLook(1.0F);
			double k = 0.458D * lv;
			TCWind.push(p, look.xCoord * k, 0.0D, look.zCoord * k);
			if (!p.capabilities.isCreativeMode) {
				p.addExhaustion(4.0F * lv);
				st.damageItem(1, p);
			}
		}
	}

	/** Every server tick for every player: tracks their speed and runs a spear charge. */
	public static void tick(EntityPlayerMP p) {
		if (Double.isNaN(p.tcLastX)) {
			p.tcVelX = p.tcVelY = p.tcVelZ = 0.0D;
		} else {
			p.tcVelX = p.posX - p.tcLastX;
			p.tcVelY = p.posY - p.tcLastY;
			p.tcVelZ = p.posZ - p.tcLastZ;
		}
		p.tcLastX = p.posX;
		p.tcLastY = p.posY;
		p.tcLastZ = p.posZ;
		if (!p.isHandActive() || p.isSpectator()) {
			if (p.tcSpearContact != null) {
				p.tcSpearContact = null;
			}
			return;
		}
		ItemStack st = p.getActiveItemStack();
		if (!ItemSpear.isSpear(st)) {
			return;
		}
		ItemSpear sp = (ItemSpear) st.getItem();
		int used = p.getItemInUseMaxCount();
		if (used < sp.delayTicks || used >= sp.damageTicks) {
			return;
		}
		boolean knock = used < sp.knockbackTicks, dismount = used < sp.dismountTicks;
		if (p.tcSpearContact == null) {
			p.tcSpearContact = new HashMap<>();
		}
		List<Entity> hit = targets(p);
		if (hit.isEmpty()) {
			return;
		}
		Vec3d look = p.getLook(1.0F);
		int now = p.ticksExisted;
		for (int i = 0; i < hit.size(); ++i) {
			Entity e = hit.get(i);
			Integer last = p.tcSpearContact.get(e.getEntityId());
			if (last != null && now - last < CONTACT_COOLDOWN) {
				continue;
			}
			p.tcSpearContact.put(e.getEntityId(), now); // the timer starts when in range, even without a hit
			double tx, ty, tz;
			if (e instanceof EntityPlayer) {
				EntityPlayer t = (EntityPlayer) e;
				tx = t.tcVelX;
				ty = t.tcVelY;
				tz = t.tcVelZ;
			} else {
				tx = e.motionX;
				ty = e.motionY;
				tz = e.motionZ;
			}
			// your speed toward the target along your aim, in blocks per second
			double rel = ((p.tcVelX - tx) * look.xCoord + (p.tcVelY - ty) * look.yCoord
					+ (p.tcVelZ - tz) * look.zCoord) * 20.0D;
			if (rel < ItemSpear.DAMAGE_SPEED) {
				continue;
			}
			EnumCreatureAttribute kind = e instanceof EntityLivingBase
					? ((EntityLivingBase) e).getCreatureAttribute() : EnumCreatureAttribute.UNDEFINED;
			float dmg = (float) Math.ceil(sp.damageMultiplier * rel) + EnchantmentHelper.getModifierForCreature(st, kind);
			if (!e.attackEntityFrom(DamageSource.causePlayerDamage(p), dmg)) {
				continue;
			}
			p.world.playSound(null, p.posX, p.posY, p.posZ, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG,
					p.getSoundCategory(), 1.0F, 1.0F);
			int fire = EnchantmentHelper.getEnchantmentLevel(Enchantments.FIRE_ASPECT, st);
			if (fire > 0) {
				e.setFire(fire * 4);
			}
			if (knock && rel >= ItemSpear.KNOCKBACK_SPEED && e instanceof EntityLivingBase) {
				int kb = EnchantmentHelper.getEnchantmentLevel(Enchantments.KNOCKBACK, st);
				((EntityLivingBase) e).knockBack(p, 0.5F + 0.5F * kb, -look.xCoord, -look.zCoord);
			}
			if (dismount && rel >= sp.dismountSpeed && e.isRiding()) {
				e.dismountRidingEntity();
			}
			if (e instanceof EntityLivingBase) {
				EnchantmentHelper.applyThornEnchantments((EntityLivingBase) e, p);
				EnchantmentHelper.applyArthropodEnchantments(p, e);
				st.hitEntity((EntityLivingBase) e, p);
			}
			p.setLastAttacker(e);
			if (st.func_190926_b()) {
				p.resetActiveHand(); // the spear broke
				return;
			}
		}
	}
}
