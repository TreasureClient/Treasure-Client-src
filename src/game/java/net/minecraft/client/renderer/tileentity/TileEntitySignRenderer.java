package net.minecraft.client.renderer.tileentity;

import java.util.List;

import net.lax1dude.eaglercraft.opengl.EaglercraftGPU;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.minecraft.block.Block;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiUtilRenderComponents;
import net.minecraft.client.model.ModelSign;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;

public class TileEntitySignRenderer extends TileEntitySpecialRenderer<TileEntitySign> {
	private static final ResourceLocation SIGN_TEXTURE = new ResourceLocation("textures/entity/sign.png");

	/** The ModelSign instance for use in this renderer */
	private final ModelSign model = new ModelSign();

	/** Treasure Client: modern signs. The board is in the world mesh, so only the text is drawn here. */
	private void drawGen(TileEntitySign sign, net.minecraft.block.BlockViaGenSign block, double x, double y, double z,
			int breaking) {
		boolean editing = net.minecraft.client.gui.inventory.GuiEditSign.tcDrawing;
		double distSq = x * x + y * y + z * z;
		if (breaking >= 0 || !editing && !net.minecraft.client.renderer.TCFastText.drawSignText(distSq)) {
			return;
		}
		net.minecraft.block.state.IBlockState state = sign.getWorld().getBlockState(sign.getPos());
		if (state.getBlock() != block) {
			return;
		}
		float angle = block.angle(state);
		boolean wall = block.onWall(state), hanging = block.isHanging();
		double cx = x + 0.5, cz = z + 0.5;
		if (wall) {
			double a = Math.toRadians(angle);
			cx += Math.sin(a) * 0.4375;
			cz -= Math.cos(a) * 0.4375;
		}
		if (!editing && !net.minecraft.client.renderer.TCExtraCulling.signFrontVisible(cx, cz, angle)) {
			return;
		}
		GlStateManager.pushMatrix();
		GlStateManager.translate((float) x + 0.5F, (float) y + 0.5F, (float) z + 0.5F);
		GlStateManager.rotate(-angle, 0.0F, 1.0F, 0.0F);
		if (wall) {
			GlStateManager.translate(0.0F, -0.3125F, -0.4375F);
		}
		if (editing) {
			// the edit screen has no world mesh: show a plain board behind the text
			this.bindTexture(SIGN_TEXTURE);
			GlStateManager.enableRescaleNormal();
			GlStateManager.pushMatrix();
			GlStateManager.scale(0.6666667F, -0.6666667F, -0.6666667F);
			this.model.signStick.showModel = !wall && !hanging;
			this.model.renderSign();
			GlStateManager.popMatrix();
		}
		float scale = 0.010416667F;
		int line = 10;
		if (hanging && !editing) {
			GlStateManager.translate(0.0F, -0.195F, 0.073F);
			scale = 0.0140625F;
			line = 9;
		} else {
			GlStateManager.translate(0.0F, 0.33333334F, 0.046666667F);
		}
		GlStateManager.scale(scale, -scale, scale);
		EaglercraftGPU.glNormal3f(0.0F, 0.0F, -scale);
		GlStateManager.depthMask(false);
		FontRenderer font = this.getFontRenderer();
		for (int j = 0; j < sign.signText.length; ++j) {
			if (sign.signText[j] != null) {
				String s = net.minecraft.client.renderer.TCFastText.signLine(sign, j, font);
				if (j == sign.lineBeingEdited) {
					s = "> " + s + " <";
				}
				font.drawString(s, -font.getStringWidth(s) / 2, j * line - sign.signText.length * line / 2, 0);
			}
		}
		GlStateManager.depthMask(true);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();
	}

	public void func_192841_a(TileEntitySign p_192841_1_, double p_192841_2_, double p_192841_4_, double p_192841_6_,
			float p_192841_8_, int p_192841_9_, float p_192841_10_) {
		Block block = p_192841_1_.getBlockType();
		if (block instanceof net.minecraft.block.BlockViaGenSign) {
			this.drawGen(p_192841_1_, (net.minecraft.block.BlockViaGenSign) block, p_192841_2_, p_192841_4_,
					p_192841_6_, p_192841_9_);
			return;
		}
		GlStateManager.pushMatrix();
		float f = 0.6666667F;
		// Treasure Client (Extra Culling): which way the text faces, and the board's centre
		float tcAngle;
		double tcCx = p_192841_2_ + 0.5, tcCz = p_192841_6_ + 0.5;

		if (block == Blocks.STANDING_SIGN) {
			GlStateManager.translate((float) p_192841_2_ + 0.5F, (float) p_192841_4_ + 0.5F,
					(float) p_192841_6_ + 0.5F);
			float f1 = (float) (p_192841_1_.getBlockMetadata() * 360) / 16.0F;
			tcAngle = f1;
			GlStateManager.rotate(-f1, 0.0F, 1.0F, 0.0F);
			this.model.signStick.showModel = true;
		} else {
			int k = p_192841_1_.getBlockMetadata();
			float f2 = 0.0F;

			if (k == 2) {
				f2 = 180.0F;
			}

			if (k == 4) {
				f2 = 90.0F;
			}

			if (k == 5) {
				f2 = -90.0F;
			}

			GlStateManager.translate((float) p_192841_2_ + 0.5F, (float) p_192841_4_ + 0.5F,
					(float) p_192841_6_ + 0.5F);
			GlStateManager.rotate(-f2, 0.0F, 1.0F, 0.0F);
			GlStateManager.translate(0.0F, -0.3125F, -0.4375F);
			tcAngle = f2;
			double tcA = Math.toRadians(f2);
			tcCx += Math.sin(tcA) * 0.4375; // the board hangs against the wall behind it
			tcCz -= Math.cos(tcA) * 0.4375;
			this.model.signStick.showModel = false;
		}

		if (p_192841_9_ >= 0) {
			this.bindTexture(DESTROY_STAGES[p_192841_9_]);
			GlStateManager.matrixMode(5890);
			GlStateManager.pushMatrix();
			GlStateManager.scale(4.0F, 2.0F, 1.0F);
			GlStateManager.translate(0.0625F, 0.0625F, 0.0625F);
			GlStateManager.matrixMode(5888);
		} else {
			this.bindTexture(SIGN_TEXTURE);
		}

		GlStateManager.enableRescaleNormal();
		GlStateManager.pushMatrix();
		GlStateManager.scale(0.6666667F, -0.6666667F, -0.6666667F);
		this.model.renderSign();
		GlStateManager.popMatrix();
		FontRenderer fontrenderer = this.getFontRenderer();
		float f3 = 0.010416667F;
		GlStateManager.translate(0.0F, 0.33333334F, 0.046666667F);
		GlStateManager.scale(0.010416667F, -0.010416667F, 0.010416667F);
		EaglercraftGPU.glNormal3f(0.0F, 0.0F, -0.010416667F);
		GlStateManager.depthMask(false);
		int i = 0;

		// Treasure Client (ImmediatelyFast): skip unreadably far text, reuse each line's layout
		double tcDistSq = p_192841_2_ * p_192841_2_ + p_192841_4_ * p_192841_4_ + p_192841_6_ * p_192841_6_;
		if (p_192841_9_ < 0 && net.minecraft.client.renderer.TCFastText.drawSignText(tcDistSq)
				&& net.minecraft.client.renderer.TCExtraCulling.signFrontVisible(tcCx, tcCz, tcAngle)) {
			for (int j = 0; j < p_192841_1_.signText.length; ++j) {
				if (p_192841_1_.signText[j] != null) {
					String s = net.minecraft.client.renderer.TCFastText.signLine(p_192841_1_, j, fontrenderer);

					if (j == p_192841_1_.lineBeingEdited) {
						s = "> " + s + " <";
						fontrenderer.drawString(s, -fontrenderer.getStringWidth(s) / 2,
								j * 10 - p_192841_1_.signText.length * 5, 0);
					} else {
						fontrenderer.drawString(s, -fontrenderer.getStringWidth(s) / 2,
								j * 10 - p_192841_1_.signText.length * 5, 0);
					}
				}
			}
		}

		GlStateManager.depthMask(true);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();

		if (p_192841_9_ >= 0) {
			GlStateManager.matrixMode(5890);
			GlStateManager.popMatrix();
			GlStateManager.matrixMode(5888);
		}
	}
}
