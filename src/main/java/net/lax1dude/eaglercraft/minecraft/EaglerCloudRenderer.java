package net.lax1dude.eaglercraft.minecraft;

import static net.lax1dude.eaglercraft.opengl.RealOpenGLEnums.*;


import net.lax1dude.eaglercraft.opengl.EaglercraftGPU;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Copyright (c) 2025 lax1dude. All Rights Reserved.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT,
 * INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * 
 */
public class EaglerCloudRenderer {

	private static final ResourceLocation locationCloudsPNG = new ResourceLocation("textures/environment/clouds.png");

	private final Minecraft mc;

	private int renderList = -1;

	private static final int RENDER_STATE_FAST = 0;
	private static final int RENDER_STATE_FANCY_BELOW = 1;
	private static final int RENDER_STATE_FANCY_INSIDE = 2;
	private static final int RENDER_STATE_FANCY_ABOVE = 3;

	private int currentRenderState = -1;

	private int renderListFancyAll = -1;

	// Treasure Client: exact clouds. The vanilla mesh is whole 8x8 sheets plus 8 full strips per
	// side per tile, and the empty parts are thrown away pixel by pixel (twice: depth, then color),
	// so the graphics chip shaded nearly the whole cloud layer many times over. Outside the layer,
	// only the faces of real cloud blocks are built (from the cloud texture), merged into runs.
	// Same picture: those are exactly the pixels that survived before.
	/** Bumped on resource reload (the cloud texture may change). */
	public static int tcGen;
	private int tcSeenGen = -1;
	private boolean[] tcMap; // 256x256, true = cloud
	private int tcExactList = -1;
	private int tcKeyX = Integer.MIN_VALUE, tcKeyZ, tcKeyState, tcKeyGen;
	private static final int TC_R = 24; // cells each side, the same 7x7 tiles of 8 as vanilla

	private boolean[] tcCloudMap() {
		if (this.tcSeenGen != tcGen) {
			this.tcSeenGen = tcGen;
			this.tcMap = null;
			try (java.io.InputStream in = this.mc.getResourceManager().getResource(locationCloudsPNG).getInputStream()) {
				net.lax1dude.eaglercraft.opengl.ImageData img = net.minecraft.client.renderer.texture.TextureUtil
						.readBufferedImage(in);
				if (img != null && img.width == 256 && img.height == 256) {
					boolean[] m = new boolean[256 * 256];
					for (int i = 0; i < m.length; ++i) {
						m[i] = (img.pixels[i] >>> 24) > 25; // the alpha test (greater than 0.1)
					}
					this.tcMap = m;
				}
			} catch (Throwable t) {
				this.tcMap = null; // other sizes or errors: the vanilla mesh
			}
		}
		return this.tcMap;
	}

	private boolean tcCloud(boolean[] m, int bx, int bz, int x, int z) {
		if (x < -TC_R || x >= TC_R + 8 || z < -TC_R || z >= TC_R + 8) {
			return false;
		}
		return m[((bx + x) & 255) + ((bz + z) & 255) * 256];
	}

	private void tcBuildExact(boolean[] m, int bx, int bz, int state) {
		if (this.tcExactList == -1) {
			this.tcExactList = EaglercraftGPU.glGenLists();
		}
		Tessellator tessellator = Tessellator.getInstance();
		WorldRenderer w = tessellator.getWorldRenderer();
		w.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
		final float t = 0.00390625F, e = 9.765625E-4F, top = 4.0F - e;
		final int lo = -TC_R, hi = TC_R + 8;
		boolean bottom = state != RENDER_STATE_FANCY_BELOW, upper = state != RENDER_STATE_FANCY_ABOVE;
		for (int z = lo; z < hi; ++z) {
			// top and bottom, runs along x
			for (int x = lo; x < hi;) {
				if (!tcCloud(m, bx, bz, x, z)) { ++x; continue; }
				int x1 = x + 1;
				while (x1 < hi && tcCloud(m, bx, bz, x1, z)) ++x1;
				if (bottom) {
					w.pos(x, 0.0f, z + 1).tex(x * t, (z + 1) * t).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
					w.pos(x, 0.0f, z).tex(x * t, z * t).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
					w.pos(x1, 0.0f, z).tex(x1 * t, z * t).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
					w.pos(x1, 0.0f, z + 1).tex(x1 * t, (z + 1) * t).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
				}
				if (upper) {
					w.pos(x, top, z + 1).tex(x * t, (z + 1) * t).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
					w.pos(x1, top, z + 1).tex(x1 * t, (z + 1) * t).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
					w.pos(x1, top, z).tex(x1 * t, z * t).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
					w.pos(x, top, z).tex(x * t, z * t).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
				}
				x = x1;
			}
			// north (-z) and south (+z) sides, runs along x
			for (int side = 0; side < 2; ++side) {
				int dz = side == 0 ? -1 : 1;
				float zz = side == 0 ? z : z + 1.0f - e;
				float v = (z + 0.5f) * t;
				for (int x = lo; x < hi;) {
					if (!tcCloud(m, bx, bz, x, z) || tcCloud(m, bx, bz, x, z + dz)) { ++x; continue; }
					int x1 = x + 1;
					while (x1 < hi && tcCloud(m, bx, bz, x1, z) && !tcCloud(m, bx, bz, x1, z + dz)) ++x1;
					if (side == 0) {
						w.pos(x, 4.0f, zz).tex(x * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
						w.pos(x1, 4.0f, zz).tex(x1 * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
						w.pos(x1, 0.0f, zz).tex(x1 * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
						w.pos(x, 0.0f, zz).tex(x * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
					} else {
						w.pos(x, 4.0f, zz).tex(x * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
						w.pos(x, 0.0f, zz).tex(x * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
						w.pos(x1, 0.0f, zz).tex(x1 * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
						w.pos(x1, 4.0f, zz).tex(x1 * t, v).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
					}
					x = x1;
				}
			}
		}
		// west (-x) and east (+x) sides, runs along z
		for (int x = lo; x < hi; ++x) {
			for (int side = 0; side < 2; ++side) {
				int dx = side == 0 ? -1 : 1;
				float xx = side == 0 ? x : x + 1.0f - e;
				float u = (x + 0.5f) * t;
				for (int z = lo; z < hi;) {
					if (!tcCloud(m, bx, bz, x, z) || tcCloud(m, bx, bz, x + dx, z)) { ++z; continue; }
					int z1 = z + 1;
					while (z1 < hi && tcCloud(m, bx, bz, x, z1) && !tcCloud(m, bx, bz, x + dx, z1)) ++z1;
					if (side == 0) {
						w.pos(xx, 0.0f, z1).tex(u, z1 * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
						w.pos(xx, 4.0f, z1).tex(u, z1 * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
						w.pos(xx, 4.0f, z).tex(u, z * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
						w.pos(xx, 0.0f, z).tex(u, z * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
					} else {
						w.pos(xx, 0.0f, z1).tex(u, z1 * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
						w.pos(xx, 0.0f, z).tex(u, z * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
						w.pos(xx, 4.0f, z).tex(u, z * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
						w.pos(xx, 4.0f, z1).tex(u, z1 * t).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
					}
					z = z1;
				}
			}
		}
		tessellator.uploadDisplayList(this.tcExactList);
	}



	public EaglerCloudRenderer(Minecraft mc) {
		this.mc = mc;
	}

	private static final float[] TC_CLOUD = new float[3];

	public void renderClouds(float partialTicks, int pass) {
		if (!this.mc.world.provider.isSurfaceWorld()) {
			return;
		}
		
		int c = mc.gameSettings.shouldRenderClouds();
		if(c == 0) {
			return;
		}
		
		int newState;
		Entity rve = this.mc.getRenderViewEntity();
		float f = (float) (rve.lastTickPosY + (rve.posY - rve.lastTickPosY) * (double) partialTicks);
		float f3 = this.mc.world.provider.getCloudHeight() - f + 0.33F;
		if(c == 2) {
			if (f3 > -5.0F) {
				if (f3 <= 5.0F) {
					newState = RENDER_STATE_FANCY_INSIDE;
				}else {
					newState = RENDER_STATE_FANCY_ABOVE;
				}
			}else {
				newState = RENDER_STATE_FANCY_BELOW;
			}
		}else {
			newState = RENDER_STATE_FAST;
		}
		
		if(newState != currentRenderState) {
			rebuild(newState);
			currentRenderState = newState;
		}
		
		mc.getTextureManager().bindTexture(locationCloudsPNG);
		
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, 1, 0);
		
		Vec3d vec3 = mc.world.getCloudColour(partialTicks);
		float _f1 = (float) vec3.xCoord;
		float _f2 = (float) vec3.yCoord;
		float _f3 = (float) vec3.zCoord;
		if (net.minecraft.client.renderer.TCSky.active(mc.world)) { // Treasure Client 1.7: clouds in the sky's colours
			float[] tcC = TC_CLOUD;
			tcC[0] = _f1; tcC[1] = _f2; tcC[2] = _f3;
			net.minecraft.client.renderer.TCSky.cloudColour(tcC);
			_f1 = tcC[0]; _f2 = tcC[1]; _f3 = tcC[2];
		}
		if (pass != 2) {
			float _f4 = (_f1 * 30.0F + _f2 * 59.0F + _f3 * 11.0F) / 100.0F;
			float _f5 = (_f1 * 30.0F + _f2 * 70.0F) / 100.0F;
			float _f6 = (_f1 * 30.0F + _f3 * 70.0F) / 100.0F;
			_f1 = _f4;
			_f2 = _f5;
			_f3 = _f6;
		}
		
		if(newState != RENDER_STATE_FAST) {
			GlStateManager.enableCull();
			double d0 = this.mc.renderGlobal.getCloudCounter(partialTicks);
			double d1 = (rve.prevPosX + (rve.posX - rve.prevPosX) * (double) partialTicks + d0 * 0.029999999329447746D) / 12.0D;
			double d2 = (rve.prevPosZ + (rve.posZ - rve.prevPosZ) * (double) partialTicks) / 12.0D + 0.33000001311302185D;
			int i = MathHelper.floor(d1 / 2048.0D);
			int j = MathHelper.floor(d2 / 2048.0D);
			d1 = d1 - (double) (i * 2048);
			d2 = d2 - (double) (j * 2048);
			float f17 = (float) MathHelper.floor(d1) * 0.00390625F;
			float f18 = (float) MathHelper.floor(d2) * 0.00390625F;
			float f19 = (float) (d1 - (double) MathHelper.floor(d1));
			float f20 = (float) (d2 - (double) MathHelper.floor(d2));

			GlStateManager.pushMatrix();
			GlStateManager.scale(12.0F, 1.0F, 12.0F);

			GlStateManager.translate(-f19, f3, -f20);
			int tcList = renderListFancyAll;
			boolean[] tcM = newState != RENDER_STATE_FANCY_INSIDE ? tcCloudMap() : null;
			if (tcM != null) {
				int bx = MathHelper.floor(d1) & 255, bz = MathHelper.floor(d2) & 255;
				if (bx != tcKeyX || bz != tcKeyZ || newState != tcKeyState || tcGen != tcKeyGen) {
					tcBuildExact(tcM, bx, bz, newState);
					tcKeyX = bx;
					tcKeyZ = bz;
					tcKeyState = newState;
					tcKeyGen = tcGen;
				}
				tcList = tcExactList;
			}
			GlStateManager.matrixMode(GL_TEXTURE);
			GlStateManager.pushMatrix();
			GlStateManager.translate(f17, f18, 0.0f);
			GlStateManager.matrixMode(GL_MODELVIEW);

			for (int k = 0; k < 2; ++k) {
				if (k == 0) {
					GlStateManager.colorMask(false, false, false, false);
				} else {
					switch (pass) {
					case 0:
						GlStateManager.colorMask(false, true, true, true);
						break;
					case 1:
						GlStateManager.colorMask(true, false, false, true);
						break;
					case 2:
						GlStateManager.colorMask(true, true, true, true);
					}
					GlStateManager.color(_f1, _f2, _f3, 0.8f);
				}
				GlStateManager.callList(tcList);
			}

			GlStateManager.matrixMode(GL_TEXTURE);
			GlStateManager.popMatrix();
			GlStateManager.matrixMode(GL_MODELVIEW);
			GlStateManager.popMatrix();
		}else {
			GlStateManager.disableCull();
			double d2 = this.mc.renderGlobal.getCloudCounter(partialTicks);
			double d0 = rve.prevPosX + (rve.posX - rve.prevPosX) * (double) partialTicks + d2 * 0.029999999329447746D;
			double d1 = rve.prevPosZ + (rve.posZ - rve.prevPosZ) * (double) partialTicks;
			int i = MathHelper.floor(d0 / 2048.0D);
			int j = MathHelper.floor(d1 / 2048.0D);
			d0 = d0 - (double) (i * 2048);
			d1 = d1 - (double) (j * 2048);
			float f8 = (float) (d0 * 4.8828125E-4D);
			float f9 = (float) (d1 * 4.8828125E-4D);
			GlStateManager.pushMatrix();
			GlStateManager.translate(0.0f, f3, 0.0f);
			GlStateManager.color(_f1, _f2, _f3, 0.8f);
			GlStateManager.matrixMode(GL_TEXTURE);
			GlStateManager.pushMatrix();
			GlStateManager.translate(f8, f9, 0.0f);
			GlStateManager.callList(renderList);
			GlStateManager.popMatrix();
			GlStateManager.matrixMode(GL_MODELVIEW);
			GlStateManager.popMatrix();
			GlStateManager.enableCull();
		}
		
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.disableBlend();
	}

	private void rebuild(int newState) {
		Tessellator tessellator = Tessellator.getInstance();
		WorldRenderer worldrenderer = tessellator.getWorldRenderer();
		if(newState != RENDER_STATE_FAST) {
			if(renderList != -1) {
				EaglercraftGPU.glDeleteLists(renderList);
				renderList = -1;
			}
			// Treasure Client: all 7x7 cloud pieces in one mesh (each piece's shape only depends on
			// where it sits next to the camera, so the whole grid never changes); it was up to 98
			// separate draws per frame, each with its own matrix and uniform upload
			if(renderListFancyAll == -1) {
				renderListFancyAll = EaglercraftGPU.glGenLists();
			}
			worldrenderer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
			for (int l = -3; l <= 3; ++l) {
				for (int i1 = -3; i1 <= 3; ++i1) {
					int xx = l <= -1 ? -1 : (l >= 1 ? 1 : 0);
					int yy = i1 <= -1 ? -1 : (i1 >= 1 ? 1 : 0);
					generateFancyClouds(worldrenderer, (yy + 1) * 3 + xx + 1, newState != RENDER_STATE_FANCY_BELOW,
							newState != RENDER_STATE_FANCY_ABOVE, l * 8.0f, i1 * 8.0f, l * 8.0f * 0.00390625F,
							i1 * 8.0f * 0.00390625F);
				}
			}
			tessellator.uploadDisplayList(renderListFancyAll);
		}else {
			if(renderList == -1) {
				renderList = EaglercraftGPU.glGenLists();
			}
			if(renderListFancyAll != -1) {
				EaglercraftGPU.glDeleteLists(renderListFancyAll);
				renderListFancyAll = -1;
			}
			worldrenderer.begin(7, DefaultVertexFormats.POSITION_TEX);
			final double d = 4.8828125E-4;
			worldrenderer.pos(-256.0f, 0.0f, 256.0f).tex(-256.0f * d, 256.0f * d).endVertex();
			worldrenderer.pos(256.0f, 0.0f, 256.0f).tex(256.0f * d, 256.0f * d).endVertex();
			worldrenderer.pos(256.0f, 0.0f, -256.0f).tex(256.0f * d, -256.0f * d).endVertex();
			worldrenderer.pos(-256.0f, 0.0f, -256.0f).tex(-256.0f * d, -256.0f * d).endVertex();
			tessellator.uploadDisplayList(renderList);
		}
	}

	private static void generateFancyClouds(WorldRenderer worldrenderer, int mesh, boolean renderAbove, boolean renderBelow,
			float ox, float oz, float ou, float ov) {
		int xx = (mesh % 3) - 1;
		int yy = (mesh / 3) - 1;
		boolean center = xx == 0 && yy == 0 && renderAbove && renderBelow;
		
		if (renderAbove) {
			worldrenderer.pos(ox + (0.0f), 0.0f, oz + (8.0f)).tex(ou + (0.0f), ov + (8.0f * 0.00390625F)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
			worldrenderer.pos(ox + (0.0f), 0.0f, oz + (0.0f)).tex(ou + (0.0f), ov + (0.0f)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
			
			worldrenderer.pos(ox + (8.0f), 0.0f, oz + (0.0f)).tex(ou + (8.0f * 0.00390625f), ov + (0.0f)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
			worldrenderer.pos(ox + (8.0f), 0.0f, oz + (8.0f)).tex(ou + (8.0f * 0.00390625f), ov + (8.0f * 0.00390625f)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
			if(center) {
				worldrenderer.pos(ox + (0.0f), 0.0f, oz + (8.0f)).tex(ou + (0.0f), ov + (8.0f * 0.00390625F)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
				worldrenderer.pos(ox + (8.0f), 0.0f, oz + (8.0f)).tex(ou + (8.0f * 0.00390625f), ov + (8.0f * 0.00390625f)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
				worldrenderer.pos(ox + (8.0f), 0.0f, oz + (0.0f)).tex(ou + (8.0f * 0.00390625f), ov + (0.0f)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
				worldrenderer.pos(ox + (0.0f), 0.0f, oz + (0.0f)).tex(ou + (0.0f), ov + (0.0f)).color(0.7f, 0.7f, 0.7f, 1.0f).endVertex();
			}
		}

		if (renderBelow) {
			worldrenderer.pos(ox + (0.0f), 4.0f - 9.765625E-4f, oz + (8.0f)).tex(ou + (0.0f), ov + (8.0f * 0.00390625f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
			worldrenderer.pos(ox + (8.0f), 4.0f - 9.765625E-4f, oz + (8.0f)).tex(ou + (8.0f * 0.00390625F), ov + (8.0f * 0.00390625f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
			worldrenderer.pos(ox + (8.0f), 4.0f - 9.765625E-4f, oz + (0.0f)).tex(ou + (8.0f * 0.00390625f), ov + (0.0f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
			worldrenderer.pos(ox + (0.0f), 4.0f - 9.765625E-4f, oz + (0.0f)).tex(ou + (0.0f), ov + (0.0f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
			if(center) {
				worldrenderer.pos(ox + (0.0f), 4.0f - 9.765625E-4f, oz + (8.0f)).tex(ou + (0.0f), ov + (8.0f * 0.00390625f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
				worldrenderer.pos(ox + (0.0f), 4.0f - 9.765625E-4f, oz + (0.0f)).tex(ou + (0.0f), ov + (0.0f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
				worldrenderer.pos(ox + (8.0f), 4.0f - 9.765625E-4f, oz + (0.0f)).tex(ou + (8.0f * 0.00390625f), ov + (0.0f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
				worldrenderer.pos(ox + (8.0f), 4.0f - 9.765625E-4f, oz + (8.0f)).tex(ou + (8.0f * 0.00390625F), ov + (8.0f * 0.00390625f)).color(1.0f, 1.0f, 1.0f, 1.0f).endVertex();
			}
		}

		if (xx != -1) {
			for (int j1 = 0; j1 < 8; ++j1) {
				worldrenderer.pos(ox + (j1), 0.0f, oz + (8.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f))
						.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
				worldrenderer.pos(ox + (j1), 4.0f, oz + (8.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f))
						.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
				worldrenderer.pos(ox + (j1), 4.0f, oz + (0.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (0.0f)).color(0.9f, 0.9f, 0.9f, 1.0f)
						.endVertex();
				worldrenderer.pos(ox + (j1), 0.0f, oz + (0.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (0.0f)).color(0.9f, 0.9f, 0.9f, 1.0f)
						.endVertex();
				
				if(center) {
					worldrenderer.pos(ox + (j1), 0.0f, oz + (8.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f))
							.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
					worldrenderer.pos(ox + (j1), 0.0f, oz + (0.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (0.0f)).color(0.9f, 0.9f, 0.9f, 1.0f)
							.endVertex();
					worldrenderer.pos(ox + (j1), 4.0f, oz + (0.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (0.0f)).color(0.9f, 0.9f, 0.9f, 1.0f)
							.endVertex();
					worldrenderer.pos(ox + (j1), 4.0f, oz + (8.0f)).tex(ou + ((j1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f))
							.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
				}
			}
		}

		if (xx != 1) {
			for (int k1 = 0; k1 < 8; ++k1) {
				worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 0.0f, oz + (8.0f))
						.tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f)).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
				worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 0.0f, oz + (0.0f)).tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (0.0f))
						.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
				worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 4.0f, oz + (0.0f)).tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (0.0f))
				.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
		worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 4.0f, oz + (8.0f))
				.tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f)).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
		if(center) {
			worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 0.0f, oz + (8.0f))
					.tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f)).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
			worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 4.0f, oz + (8.0f))
					.tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (8.0f * 0.00390625f)).color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
			worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 4.0f, oz + (0.0f)).tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (0.0f))
					.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
			worldrenderer.pos(ox + (k1 + 1.0f - 9.765625E-4f), 0.0f, oz + (0.0f)).tex(ou + ((k1 + 0.5f) * 0.00390625f), ov + (0.0f))
					.color(0.9f, 0.9f, 0.9f, 1.0f).endVertex();
		}
			}
		}

		if (yy != -1) {
			for (int l1 = 0; l1 < 8; ++l1) {
				worldrenderer.pos(ox + (0.0f), 4.0f, oz + (l1)).tex(ou + (0.0f), ov + ((l1 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f)
						.endVertex();
				worldrenderer.pos(ox + (8.0f), 4.0f, oz + (l1)).tex(ou + (8.0f * 0.00390625f), ov + ((l1 + 0.5f) * 0.00390625f))
						.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
				worldrenderer.pos(ox + (8.0f), 0.0f, oz + (l1)).tex(ou + (8.0f * 0.00390625f), ov + ((l1 + 0.5f) * 0.00390625f))
						.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
				worldrenderer.pos(ox + (0.0f), 0.0f, oz + (l1)).tex(ou + (0.0f), ov + ((l1 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f)
						.endVertex();
				if(center) {
					worldrenderer.pos(ox + (0.0f), 4.0f, oz + (l1)).tex(ou + (0.0f), ov + ((l1 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f)
							.endVertex();
					worldrenderer.pos(ox + (0.0f), 0.0f, oz + (l1)).tex(ou + (0.0f), ov + ((l1 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f)
							.endVertex();
					worldrenderer.pos(ox + (8.0f), 0.0f, oz + (l1)).tex(ou + (8.0f * 0.00390625f), ov + ((l1 + 0.5f) * 0.00390625f))
							.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
					worldrenderer.pos(ox + (8.0f), 4.0f, oz + (l1)).tex(ou + (8.0f * 0.00390625f), ov + ((l1 + 0.5f) * 0.00390625f))
							.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
				}
			}
		}

		if (yy != 1) {
			for (int i2 = 0; i2 < 8; ++i2) {
				worldrenderer.pos(ox + (0.0f), 4.0f, oz + (i2 + 1.0f - 9.765625E-4f)).tex(ou + (0.0f), ov + ((i2 + 0.5f) * 0.00390625f))
						.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
				worldrenderer.pos(ox + (0.0f), 0.0f, oz + (i2 + 1.0f - 9.765625E-4f)).tex(ou + (0.0f), ov + ((i2 + 0.5f) * 0.00390625f))
						.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
				worldrenderer.pos(ox + (8.0f), 0.0f, oz + (i2 + 1.0f - 9.765625E-4f))
				.tex(ou + (8.0f * 0.00390625f), ov + ((i2 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
		worldrenderer.pos(ox + (8.0f), 4.0f, oz + (i2 + 1.0f - 9.765625E-4f))
				.tex(ou + (8.0f * 0.00390625f), ov + ((i2 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
		if(center) {
			worldrenderer.pos(ox + (0.0f), 4.0f, oz + (i2 + 1.0f - 9.765625E-4f)).tex(ou + (0.0f), ov + ((i2 + 0.5f) * 0.00390625f))
					.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
			worldrenderer.pos(ox + (8.0f), 4.0f, oz + (i2 + 1.0f - 9.765625E-4f))
					.tex(ou + (8.0f * 0.00390625f), ov + ((i2 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
			worldrenderer.pos(ox + (8.0f), 0.0f, oz + (i2 + 1.0f - 9.765625E-4f))
					.tex(ou + (8.0f * 0.00390625f), ov + ((i2 + 0.5f) * 0.00390625f)).color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
			worldrenderer.pos(ox + (0.0f), 0.0f, oz + (i2 + 1.0f - 9.765625E-4f)).tex(ou + (0.0f), ov + ((i2 + 0.5f) * 0.00390625f))
					.color(0.8f, 0.8f, 0.8f, 1.0f).endVertex();
		}
			}
		}
	}

}
