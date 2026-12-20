package net.minecraft.client.renderer.entity;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

/**
 * Treasure Client: draws a wind charge that ViaBackwards sent as llama spit or a shulker
 * bullet with the real modern wind charge: its official model, spinning, with the see-through
 * wind texture scrolling around it, and no name tag.
 */
final class RenderViaWindCharge extends Render<Entity> {

	private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/via/wind_charge.png");
	private final TCViaModel model;

	RenderViaWindCharge(RenderManager rm) {
		super(rm);
		model = new TCViaModel(TCViaModelData.WIND_CHARGE, 64, 32, 0, null);
		model.animKind = TCViaAnimations.KIND_WIND_CHARGE;
	}

	protected ResourceLocation getEntityTexture(Entity entity) {
		return TEXTURE;
	}

	public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {
		float age = entity.ticksExisted + partialTicks;
		GlStateManager.pushMatrix();
		GlStateManager.translate((float) x, (float) y, (float) z);
		this.bindEntityTexture(entity);
		GlStateManager.matrixMode(RealOpenGLEnums.GL_TEXTURE);
		GlStateManager.loadIdentity();
		GlStateManager.translate(age * 0.03F % 1.0F, 0.0F, 0.0F);
		GlStateManager.matrixMode(RealOpenGLEnums.GL_MODELVIEW);
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.disableCull();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		model.render(entity, 0.0F, 0.0F, age, 0.0F, 0.0F, 0.0625F);
		GlStateManager.enableCull();
		GlStateManager.disableBlend();
		GlStateManager.matrixMode(RealOpenGLEnums.GL_TEXTURE);
		GlStateManager.loadIdentity();
		GlStateManager.matrixMode(RealOpenGLEnums.GL_MODELVIEW);
		GlStateManager.popMatrix();
	}
}
