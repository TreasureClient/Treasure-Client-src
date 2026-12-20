package net.minecraft.client.renderer.entity;

import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;

/**
 * Treasure Client: a model part that can also be scaled, like a modern ModelPart (pivot,
 * then rotation, then scale). Modern animations scale parts (the breeze's wind squashes when
 * it jumps); 1.12 parts can't, so this draws a scaled part around its own pivot and leaves
 * everything else to the normal ModelRenderer.
 */
final class TCViaPart extends ModelRenderer {

	float scaleX = 1.0F, scaleY = 1.0F, scaleZ = 1.0F;

	TCViaPart(ModelBase model) {
		super(model);
	}

	public void render(float scale) {
		if (scaleX == 1.0F && scaleY == 1.0F && scaleZ == 1.0F) {
			super.render(scale);
			return;
		}
		if (this.isHidden || !this.showModel) return;
		float px = this.rotationPointX, py = this.rotationPointY, pz = this.rotationPointZ;
		float rx = this.rotateAngleX, ry = this.rotateAngleY, rz = this.rotateAngleZ;
		GlStateManager.pushMatrix();
		GlStateManager.translate(px * scale, py * scale, pz * scale);
		if (rx != 0.0F || ry != 0.0F || rz != 0.0F) GlStateManager.rotateZYXRad(rx, ry, rz);
		GlStateManager.scale(scaleX, scaleY, scaleZ);
		this.rotationPointX = this.rotationPointY = this.rotationPointZ = 0.0F;
		this.rotateAngleX = this.rotateAngleY = this.rotateAngleZ = 0.0F;
		try {
			super.render(scale);
		} finally {
			this.rotationPointX = px;
			this.rotationPointY = py;
			this.rotationPointZ = pz;
			this.rotateAngleX = rx;
			this.rotateAngleY = ry;
			this.rotateAngleZ = rz;
			GlStateManager.popMatrix();
		}
	}
}
