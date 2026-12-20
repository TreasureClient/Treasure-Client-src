package net.minecraft.client.renderer.entity;

import java.util.Arrays;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Treasure Client: "ViaAnimations". Modern mobs behind ViaBackwards stand-ins move with their
 * official modern animations instead of a stiff old model.
 *
 * Old clients never get a modern mob's pose (shooting, sliding, jumping...): ViaBackwards
 * drops it. So each mob's pose is worked out here from what the client does see (how it
 * moves, what it shoots), once per tick, and then played with the real keyframes the same
 * way the modern game does: an animation starts on a pose change, loops or holds its last
 * frame, and stops when the pose changes again. Also brings back the mob's own particles.
 */
public final class TCViaAnimations {

	private TCViaAnimations() {
	}

	/** Which animation set a model plays (see {@link TCViaModel#animKind}). */
	static final int KIND_BREEZE = 1, KIND_WIND_CHARGE = 2;

	private static final int STAND = 0, SLIDE = 1, JUMP = 2, SHOOT = 3;
	private static final float DEG = 0.017453292F;

	/** Per-mob state, kept on the entity. */
	static final class State {
		final float[] start = new float[TCViaAnimData.COUNT]; // tick each animation started, -1 = stopped
		double lastX, lastY, lastZ;
		boolean seen;
		int pose = STAND, shootUntil, jumpTicks;

		State() {
			Arrays.fill(start, -1.0F);
		}

		boolean running(int a) {
			return start[a] >= 0.0F;
		}

		void startIfStopped(int a, int tick) {
			if (start[a] < 0.0F) start[a] = tick;
		}

		void stop(int a) {
			start[a] = -1.0F;
		}
	}

	public static boolean on() {
		return net.minecraft.client.gui.TreasureMods.viaAnim();
	}

	private static State state(Entity e) {
		if (!(e.tcViaAnim instanceof State)) e.tcViaAnim = new State();
		return (State) e.tcViaAnim;
	}

	/** Pose change: what the modern breeze does in onSyncedDataUpdated. */
	private static void setPose(State s, int pose, int tick) {
		if (pose == s.pose) return;
		s.pose = pose;
		s.stop(TCViaAnimData.BREEZE_SHOOT);
		s.stop(TCViaAnimData.BREEZE_IDLE);
		s.stop(TCViaAnimData.BREEZE_INHALE);
		s.stop(TCViaAnimData.BREEZE_JUMP);
		if (pose == SHOOT) s.startIfStopped(TCViaAnimData.BREEZE_SHOOT, tick);
		if (pose == SLIDE) s.startIfStopped(TCViaAnimData.BREEZE_SLIDE, tick);
	}

	/**
	 * Every client tick for a breeze (from EntityBlaze): works out its pose from how it moves,
	 * then does what the modern breeze's tick does (animations and ground dust).
	 */
	public static void tickBreeze(EntityLivingBase e) {
		State s = state(e);
		double dx = 0.0D, dy = 0.0D, dz = 0.0D;
		if (s.seen) {
			dx = e.posX - s.lastX;
			dy = e.posY - s.lastY;
			dz = e.posZ - s.lastZ;
		}
		s.seen = true;
		s.lastX = e.posX;
		s.lastY = e.posY;
		s.lastZ = e.posZ;
		int tick = e.ticksExisted, pose;
		if (s.pose == SHOOT && tick < s.shootUntil) pose = SHOOT;
		else if (dy > 0.12D || (s.pose == JUMP && !e.onGround)) pose = JUMP; // long jumps leave the ground fast
		else if (dx * dx + dz * dz > 0.0025D) pose = SLIDE; // a breeze moves by sliding
		else pose = STAND;
		setPose(s, pose, tick);
		if (pose == JUMP) s.startIfStopped(TCViaAnimData.BREEZE_JUMP, tick);
		s.startIfStopped(TCViaAnimData.BREEZE_IDLE, tick);
		if (pose != SLIDE && s.running(TCViaAnimData.BREEZE_SLIDE)) {
			s.start[TCViaAnimData.BREEZE_SLIDE_BACK] = tick;
			s.stop(TCViaAnimData.BREEZE_SLIDE);
		}
		if (pose == JUMP) {
			if (++s.jumpTicks > 5) dust(e, 3, true);
		} else {
			s.jumpTicks = 0;
			dust(e, pose == SLIDE ? 20 : 1, false);
		}
	}

	/** The breeze's dust: bits of the block it is in (or standing on), like the modern game. */
	private static void dust(EntityLivingBase e, int count, boolean trail) {
		if (e.isRiding()) return;
		World w = e.world;
		BlockPos in = new BlockPos(e.posX, e.posY, e.posZ);
		IBlockState st = w.getBlockState(in);
		if (st.getMaterial() == Material.AIR) st = w.getBlockState(new BlockPos(e.posX, e.posY - 1.0E-5D, e.posZ));
		if (st.getRenderType() == EnumBlockRenderType.INVISIBLE) return;
		int id = Block.getStateId(st);
		AxisAlignedBB bb = e.getEntityBoundingBox();
		double x = (bb.minX + bb.maxX) * 0.5D, y = e.posY, z = (bb.minZ + bb.maxZ) * 0.5D;
		if (trail) {
			x += e.posX - e.prevPosX;
			y += e.posY - e.prevPosY + 0.1D;
			z += e.posZ - e.prevPosZ;
		}
		for (int i = 0; i < count; ++i) {
			w.spawnParticle(EnumParticleTypes.BLOCK_CRACK, x, y, z, 0.0D, 0.0D, 0.0D, id);
		}
	}

	/** A wind charge just appeared here: the breeze that fired it plays its shooting animation. */
	static void onWindCharge(World w, double x, double y, double z) {
		if (w == null) return;
		List<EntityBlaze> near = w.getEntitiesWithinAABB(EntityBlaze.class,
				new AxisAlignedBB(x - 3.0D, y - 3.0D, z - 3.0D, x + 3.0D, y + 3.0D, z + 3.0D));
		EntityBlaze best = null;
		double bestD = Double.MAX_VALUE;
		for (int i = 0; i < near.size(); ++i) {
			EntityBlaze b = near.get(i);
			if (!TCViaMobs.isBreeze(b)) continue;
			double d = b.getDistanceSq(x, y, z);
			if (d < bestD) {
				bestD = d;
				best = b;
			}
		}
		if (best == null) return;
		State s = state(best);
		setPose(s, SHOOT, best.ticksExisted);
		s.shootUntil = best.ticksExisted + 23; // the shot takes 1.125 s
	}

	/** Called by each model while it sets up its pose for this frame. */
	static void animate(TCViaModel m, Entity e, float ageInTicks, int kind) {
		if (kind == KIND_WIND_CHARGE) { // its two parts spin against each other (vanilla, always)
			m.setRotY("wind_charge", -ageInTicks * 16.0F * DEG);
			m.setRotY("wind", ageInTicks * 16.0F * DEG);
			return;
		}
		if (!on() || !(e.tcViaAnim instanceof State)) return;
		State s = (State) e.tcViaAnim;
		for (int a = 0; a < TCViaAnimData.COUNT; ++a) {
			// whole milliseconds, like the modern game's AnimationState
			if (s.start[a] >= 0.0F) TCViaAnim.get(a).apply(m, (long) ((ageInTicks - s.start[a]) * 50.0F) / 1000.0F);
		}
	}
}
