package net.minecraft.client.gui;

import com.google.common.base.Predicate;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.Ordering;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.lax1dude.eaglercraft.EaglercraftRandom;
import net.lax1dude.eaglercraft.opengl.WorldRenderer;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.RealOpenGLEnums;

import javax.annotation.Nullable;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.chat.IChatListener;
import net.minecraft.client.gui.chat.NarratorChatListener;
import net.minecraft.client.gui.chat.NormalChatListener;
import net.minecraft.client.gui.chat.OverlayChatListener;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.FoodStats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StringUtils;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.ChatType;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.border.WorldBorder;
import net.optifine.CustomItems;

public class GuiIngame extends Gui {
	private static final ResourceLocation VIGNETTE_TEX_PATH = new ResourceLocation("textures/misc/vignette.png");
	private static final ResourceLocation WIDGETS_TEX_PATH = new ResourceLocation("textures/gui/widgets.png");
	private static final ResourceLocation PUMPKIN_BLUR_TEX_PATH = new ResourceLocation("textures/misc/pumpkinblur.png");
	private final EaglercraftRandom rand = new EaglercraftRandom();
	private final Minecraft mc;
	private final RenderItem itemRenderer;

	/** ChatGUI instance that retains all previous chat data */
	private final GuiNewChat persistantChatGUI;
	private int updateCounter;

	/** The string specifying which record music is playing */
	private String recordPlaying = "";

	/** How many ticks the record playing message will be displayed */
	private int recordPlayingUpFor;
	private boolean recordIsPlaying;

	/** Previous frame vignette brightness (slowly changes by 1% each frame) */
	public float prevVignetteBrightness = 1.0F;

	/** Remaining ticks the item highlight should be visible */
	private int remainingHighlightTicks;

	/** The ItemStack that is currently being highlighted */
	private ItemStack highlightingItemStack = ItemStack.field_190927_a;
	private final GuiOverlayDebug overlayDebug;
	private final GuiSubtitleOverlay overlaySubtitle;

	/** The spectator GUI for this in-game GUI instance */
	private final GuiSpectator spectatorGui;
	private final GuiPlayerTabOverlay overlayPlayerList;
	private final GuiBossOverlay overlayBoss;

	/** A timer for the current title and subtitle displayed */
	private int titlesTimer;

	/** The current title displayed */
	private String displayedTitle = "";

	/** The current sub-title displayed */
	private String displayedSubTitle = "";

	/** The time that the title take to fade in */
	private int titleFadeIn;

	/** The time that the title is display */
	private int titleDisplayTime;

	/** The time that the title take to fade out */
	private int titleFadeOut;
	private int playerHealth;
	private int lastPlayerHealth;

	/** The last recorded system time */
	private long lastSystemTime;

	/** Used with updateCounter to make the heart bar flash */
	private long healthUpdateCounter;
	private final Map<ChatType, List<IChatListener>> field_191743_I = Maps.<ChatType, List<IChatListener>>newHashMap();

	public GuiIngame(Minecraft mcIn) {
		this.mc = mcIn;
		this.itemRenderer = mcIn.getRenderItem();
		this.overlayDebug = new GuiOverlayDebug(mcIn);
		this.spectatorGui = new GuiSpectator(mcIn);
		this.persistantChatGUI = new GuiNewChat(mcIn);
		this.overlayPlayerList = new GuiPlayerTabOverlay(mcIn, this);
		this.overlayBoss = new GuiBossOverlay(mcIn);
		this.overlaySubtitle = new GuiSubtitleOverlay(mcIn);

		for (ChatType chattype : ChatType.values()) {
			this.field_191743_I.put(chattype, Lists.newArrayList());
		}

		IChatListener ichatlistener = NarratorChatListener.field_193643_a;
		(this.field_191743_I.get(ChatType.CHAT)).add(new NormalChatListener(mcIn));
		(this.field_191743_I.get(ChatType.CHAT)).add(ichatlistener);
		(this.field_191743_I.get(ChatType.SYSTEM)).add(new NormalChatListener(mcIn));
		(this.field_191743_I.get(ChatType.SYSTEM)).add(ichatlistener);
		(this.field_191743_I.get(ChatType.GAME_INFO)).add(new OverlayChatListener(mcIn));
		this.setDefaultTitlesTimes();
	}

	/**
	 * Set the differents times for the titles to their default values
	 */
	public void setDefaultTitlesTimes() {
		this.titleFadeIn = 10;
		this.titleDisplayTime = 70;
		this.titleFadeOut = 20;
	}

	/**
	 * Treasure Client: a number that changes whenever anything this HUD shows from the
	 * player's own state changes, or Long.MIN_VALUE when something on it animates every
	 * frame. TCHudCache uses it to decide when the HUD has to be drawn again.
	 */
	/** Treasure Client (HUD cache): which part of the HUD renderGameOverlay draws. */
	public static final int TC_ALL = 0, TC_OWN = 1, TC_SERVER = 2, TC_HOTBAR = 3;
	public static int tcLayer = TC_ALL;
	/**
	 * Treasure Client: where the cached server layer has anything (GUI units, x0 y0 x1 y1 each),
	 * so only those parts are pasted instead of a whole-screen blend every frame.
	 */
	public static final int[] tcSrvRects = new int[4 * 8];
	public static int tcSrvN;
	public static boolean tcSrvFull = true;

	public static void tcSrvBegin() {
		tcSrvN = 0;
		tcSrvFull = false;
	}

	static void tcSrvAdd(int x0, int y0, int x1, int y1) {
		if (tcLayer != TC_SERVER || tcSrvFull) {
			return;
		}
		if (tcSrvN >= 8) {
			tcSrvFull = true;
			return;
		}
		int k = tcSrvN++ * 4;
		tcSrvRects[k] = x0;
		tcSrvRects[k + 1] = y0;
		tcSrvRects[k + 2] = x1;
		tcSrvRects[k + 3] = y1;
	}

	/**
	 * Treasure Client: true while the server's part of the HUD (titles, subtitles, tab list,
	 * fading chat) animates every frame, so it is drawn straight onto the screen.
	 */
	public boolean tcServerAnimating() {
		GameSettings gs = this.mc.gameSettings;
		// fading chat lines are drawn live over the cached picture (tcDrawFadingChat)
		return this.titlesTimer > 0 || gs.showSubtitles || gs.keyBindPlayerList.isKeyDown();
	}

	/** Treasure Client: draws the chat lines that are fading out, over the cached server layer. */
	public void tcDrawFadingChat(int scaledHeight) {
		if (this.persistantChatGUI.getChatOpen()) {
			return;
		}
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		GlStateManager.disableAlpha();
		GlStateManager.pushMatrix();
		GlStateManager.translate(0.0F, (float) (scaledHeight - 48), 0.0F);
		long tcC = net.minecraft.client.TCLagMonitor.now();
		GuiNewChat.tcPass = GuiNewChat.TC_PASS_FADING;
		try {
			this.persistantChatGUI.drawChat(this.updateCounter);
		} finally {
			GuiNewChat.tcPass = GuiNewChat.TC_PASS_ALL;
		}
		net.minecraft.client.TCLagMonitor.hChat += net.minecraft.client.TCLagMonitor.now() - tcC;
		GlStateManager.popMatrix();
	}

	private int tcPopFrame;

	/**
	 * Treasure Client: true while your own HUD layer is drawn into its cached image. The FPS / coordinates
	 * lines (Video Settings) are then left out and drawn live by {@link #tcRenderDebugLive()}: only parts of
	 * that image are pasted back, so cached they only showed when the HUD happened to be drawn directly.
	 */
	public static boolean tcDebugLive;

	public void tcRenderDebugLive() {
		GameSettings gs = this.mc.gameSettings;
		if (gs.showDebugInfo || (!gs.hudFps && !gs.hudCoords)) {
			return;
		}
		GlStateManager.enableBlend();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		this.overlayDebug.renderDebugInfo(this.mc.scaledResolution);
	}

	public long tcHudSignature() {
		net.minecraft.client.entity.EntityPlayerSP p = this.mc.player;
		GameSettings gs = this.mc.gameSettings;
		if (p == null || this.mc.world == null
				|| gs.showDebugInfo
				|| (gs.thirdPersonView == 0 && p.inventory.armorItemInSlot(3).getItem() == Item.getItemFromBlock(Blocks.PUMPKIN))
				|| this.recordPlayingUpFor > 0 || p.timeInPortal > 0.0F
				|| p.prevTimeInPortal > 0.0F || p.getSleepTimer() > 0 || p.isRidingHorse()
				|| this.mc.entityRenderer.tcItemActivationShowing()
				|| this.mc.playerController.isSpectator()) {
			return Long.MIN_VALUE;
		}
		boolean perTick = false, perTwoTicks = false;
		boolean tcPop = false;
		long h = 1469598103934665603L;
		h = tcMix(h, this.mc.displayWidth);
		h = tcMix(h, this.mc.displayHeight);
		h = tcMix(h, gs.guiScale);
		h = tcMix(h, gs.thirdPersonView);
		h = tcMix(h, gs.attackIndicator);
		h = tcMix(h, this.mc.playerController.getCurrentGameType().ordinal());
		// hotbar and offhand
		h = tcMix(h, p.inventory.currentItem);
		for (int k = 0; k <= 9; ++k) {
			ItemStack s = k < 9 ? p.inventory.getStackInSlot(k) : p.getHeldItemOffhand();
			if (s.func_190926_b()) {
				h = tcMix(h, -1);
				continue;
			}
			if (s.func_190921_D() > 0) {
				// item pick-up pop, animated every frame: only the hotbar layer is redrawn each frame
				// (below); the scoreboard, chat and the live layer stay cached. It used to draw the
				// whole HUD from scratch every frame, which in Bed Wars (resources picked up all the
				// time) was most frames.
				tcPop = true;
			}
			h = tcMix(h, Item.getIdFromItem(s.getItem()));
			// the count, the durability bar and the cooldown sweep are drawn live (renderHotbar, TC_OWN);
			// only what changes the 3D item itself counts here: its kind and, for items with variants
			// (wool colors, dyes, potions...), its metadata
			if (!s.isItemStackDamageable()) {
				h = tcMix(h, s.getItemDamage());
			}
			h = tcMix(h, s.isItemEnchanted() ? 1 : 0);
			if (s.getItem() instanceof net.minecraft.item.ItemPotion
					|| s.getItem() instanceof net.minecraft.item.ItemTippedArrow) {
				h = tcMix(h, net.minecraft.potion.PotionUtils.getPotionFromItem(s).hashCode());
			}
			// Treasure Client: the enchantment glint on hotbar icons stays still. Animating it redrew
			// all nine 3D hotbar items five times a second, a slow frame each time, whenever you
			// held enchanted gear (always, in PvP).
		}
		// Treasure Client: health, food, XP, effects, the item name and the attack icon are drawn
		// live every frame now (cheap flat icons); only the hotbar items are cached
		if (tcPop) {
			h = tcMix(h, ++this.tcPopFrame); // different every frame: redraw the hotbar layer
		}
		if (perTick) {
			h = tcMix(h, this.updateCounter);
		} else if (perTwoTicks) {
			h = tcMix(h, this.updateCounter >> 2);
		}
		return h == Long.MIN_VALUE ? 0L : h;
	}

	/** Treasure Client: how many effect icons the live layer draws (top right), set by tcOwnSignature. */
	public int tcOwnEffects;
	/** Treasure Client: top of the live layer's bottom band (GUI units), set by tcOwnSignature. */
	public int tcOwnTop;

	/**
	 * Treasure Client: a number that changes whenever anything in your own live HUD layer would be drawn
	 * differently (hearts, food, armor, air, XP, the held item's name, effect icons, item counts,
	 * durability bars, cooldown sweeps and the hotbar attack icon), or Long.MIN_VALUE when it has to be
	 * drawn live. Everything that moves on its own (low-health shake, regeneration wave, damage blink,
	 * hunger shake, effect blink, the item name fading) only moves once per game tick, so the tick counter
	 * is part of the number while one of those is showing.
	 */
	public long tcOwnSignature(float partialTicks, int scaledWidth, int scaledHeight) {
		net.minecraft.client.entity.EntityPlayerSP p = this.mc.player;
		GameSettings gs = this.mc.gameSettings;
		if (p == null || this.mc.world == null || this.mc.getRenderViewEntity() != p || this.mc.isDemo()) {
			return Long.MIN_VALUE;
		}
		long h = 0x6A09E667F3BCC909L;
		int hp = MathHelper.ceil(p.getHealth());
		float maxHp = (float) p.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH)
				.getAttributeValue();
		int absorb = MathHelper.ceil(p.getAbsorptionAmount());
		FoodStats fs = p.getFoodStats();
		h = tcMix(h, scaledWidth);
		h = tcMix(h, scaledHeight);
		h = tcMix(h, hp);
		h = tcMix(h, Float.floatToIntBits(maxHp));
		h = tcMix(h, absorb);
		h = tcMix(h, p.getTotalArmorValue());
		h = tcMix(h, fs.getFoodLevel());
		h = tcMix(h, Float.floatToIntBits(fs.getSaturationLevel()));
		h = tcMix(h, TreasureMods.saturationDisplay() ? 1 : 0);
		h = tcMix(h, p.isInsideOfMaterial(Material.WATER) ? p.getAir() : -1);
		h = tcMix(h, this.mc.world.getWorldInfo().isHardcoreModeEnabled() ? 1 : 0);
		h = tcMix(h, (p.isPotionActive(MobEffects.POISON) ? 1 : 0) | (p.isPotionActive(MobEffects.WITHER) ? 2 : 0)
				| (p.isPotionActive(MobEffects.HUNGER) ? 4 : 0) | (p.isPotionActive(MobEffects.REGENERATION) ? 8 : 0));
		h = tcMix(h, Float.floatToIntBits(p.experience));
		h = tcMix(h, p.experienceLevel);
		h = tcMix(h, p.xpBarCap() > 0 ? 1 : 0);
		h = tcMix(h, (this.mc.playerController.shouldDrawHUD() ? 1 : 0)
				| (this.mc.playerController.gameIsSurvivalOrAdventure() ? 2 : 0) | (gs.heldItemTooltips ? 4 : 0));
		h = tcMix(h, gs.attackIndicator);
		h = tcMix(h, p.getPrimaryHand().ordinal());
		Entity ride = p.getRidingEntity();
		if (ride instanceof EntityLivingBase) {
			h = tcMix(h, MathHelper.ceil(((EntityLivingBase) ride).getHealth()));
			h = tcMix(h, Float.floatToIntBits(((EntityLivingBase) ride).getMaxHealth()));
		} else {
			h = tcMix(h, -7);
		}
		// things that move once per game tick while they show
		boolean perTick = this.healthUpdateCounter > (long) this.updateCounter || hp <= 4
				|| p.isPotionActive(MobEffects.REGENERATION) || fs.getSaturationLevel() <= 0.0F
				// renderPlayerStats resets the "health lost" highlight one second after the last change
				|| (Minecraft.getSystemTime() - this.lastSystemTime > 1000L
						&& (this.lastPlayerHealth != hp || this.playerHealth != hp));
		// the held item's name (fades out over its last 10 ticks)
		if (gs.heldItemTooltips && this.remainingHighlightTicks > 0 && !this.highlightingItemStack.func_190926_b()) {
			h = tcMix(h, Math.min(this.remainingHighlightTicks, 10));
			h = tcMix(h, this.highlightingItemStack.getDisplayName().hashCode());
			h = tcMix(h, this.highlightingItemStack.hasDisplayName() ? 1 : 0);
		} else {
			h = tcMix(h, -3);
		}
		// effect icons, in the order they are drawn (it depends on how long each has left)
		long eh = 0L;
		int shown = 0;
		java.util.Collection<PotionEffect> effs = p.getActivePotionEffects();
		for (PotionEffect e : effs.size() > 1 ? Ordering.natural().reverse().sortedCopy(effs) : effs) {
			Potion pot = e.getPotion();
			if (pot.hasStatusIcon() && e.doesShowParticles()) {
				++shown;
				int v = Potion.getIdFromPotion(pot) * 2 + (e.getIsAmbient() ? 1 : 0);
				if (!e.getIsAmbient() && e.getDuration() <= 200) {
					v = v * 1000 + e.getDuration(); // blinking: changes every tick
				}
				eh = tcMix(eh, v);
			}
		}
		this.tcOwnEffects = shown;
		h = tcMix(h, (int) (eh ^ eh >>> 32));
		h = tcMix(h, shown);
		// item counts, durability bars and cooldown sweeps (the sweep only has 16 heights)
		float rpt = this.mc.getRenderPartialTicks();
		for (int k = 0; k <= 9; ++k) {
			ItemStack s = k < 9 ? p.inventory.mainInventory.get(k) : p.getHeldItemOffhand();
			if (s.func_190926_b()) {
				h = tcMix(h, -1);
				continue;
			}
			h = tcMix(h, Item.getIdFromItem(s.getItem()));
			h = tcMix(h, s.func_190916_E());
			h = tcMix(h, s.isItemDamaged() ? s.getItemDamage() * 4099 + s.getMaxDamage() : -2);
			float cd = p.getCooldownTracker().getCooldown(s.getItem(), rpt);
			h = tcMix(h, cd > 0.0F ? MathHelper.floor(16.0F * (1.0F - cd)) * 64 + MathHelper.ceil(16.0F * cd) : -1);
		}
		if (gs.attackIndicator == 2) {
			float f1 = p.getCooledAttackStrength(0.0F);
			h = tcMix(h, f1 < 1.0F ? (int) (f1 * 19.0F) : -1);
		}
		if (perTick) {
			h = tcMix(h, this.updateCounter);
		}
		// top of the bottom band: the highest heart or armor row, the item name, the mount's hearts
		int rows = MathHelper.ceil((maxHp + (float) absorb) / 2.0F / 10.0F);
		int rowH = Math.max(10 - (rows - 2), 3);
		int armorRow = scaledHeight - 39 - (rows - 1) * rowH - 10;
		this.tcOwnTop = Math.min(scaledHeight - 64, armorRow - 4);
		return h == Long.MIN_VALUE ? 0L : h;
	}

	private static long tcMix(long h, int v) {
		return (h ^ v) * 1099511628211L;
	}

	public void renderGameOverlay(float partialTicks) {
		ScaledResolution scaledresolution = mc.scaledResolution;
		int i = scaledresolution.getScaledWidth();
		int j = scaledresolution.getScaledHeight();
		FontRenderer fontrenderer = this.getFontRenderer();
		GlStateManager.enableBlend();
		GlStateManager.enableDepth();
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);

		// TC_HOTBAR: hotbar and its items (cached), TC_OWN: hearts, food, XP, effects... (drawn live),
		// TC_SERVER: scoreboard, chat, boss bars, titles, tab list (cached)
		boolean tcHot = tcLayer == TC_ALL || tcLayer == TC_HOTBAR;
		boolean tcOwn = tcLayer == TC_ALL || tcLayer == TC_OWN;
		boolean tcSrv = tcLayer == TC_ALL || tcLayer == TC_SERVER;
		ItemStack itemstack = this.mc.player.inventory.armorItemInSlot(3);

		if (tcOwn) {
		if (this.mc.gameSettings.thirdPersonView == 0 && itemstack.getItem() == Item.getItemFromBlock(Blocks.PUMPKIN)) {
			this.renderPumpkinOverlay(scaledresolution);
		}

		if (!this.mc.player.isPotionActive(MobEffects.NAUSEA)) {
			float f = this.mc.player.prevTimeInPortal
					+ (this.mc.player.timeInPortal - this.mc.player.prevTimeInPortal) * partialTicks;

			if (f > 0.0F) {
				this.renderPortal(f, scaledresolution);
			}
		}

		}

		if (tcHot || tcOwn) {
		if (this.mc.playerController.isSpectator()) {
			if (tcOwn) { // drawn live, never cached (it would be drawn twice)
				this.spectatorGui.renderTooltip(scaledresolution, partialTicks);
			}
		} else {
			long tcT = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
			this.renderHotbar(scaledresolution, partialTicks);
			net.minecraft.client.TCLagMonitor.hHotbar += net.minecraft.client.TCLagMonitor.now() - tcT;
		}

		}

		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		this.mc.getTextureManager().bindTexture(ICONS);
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
		if (tcSrv) {
			long tcBb = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
			this.overlayBoss.renderBossHealth();
			int tcBn = this.overlayBoss.tcCount();
			if (tcBn > 0) {
				tcSrvAdd(0, 0, scaledresolution.getScaledWidth(),
						Math.min(scaledresolution.getScaledHeight(), 12 + 19 * tcBn + 16));
			}
			net.minecraft.client.TCLagMonitor.hBoss += net.minecraft.client.TCLagMonitor.now() - tcBb;
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		this.mc.getTextureManager().bindTexture(ICONS);

		if (tcOwn) {
		if (this.mc.playerController.shouldDrawHUD()) {
			this.renderPlayerStats(scaledresolution);
		}

		this.renderMountHealth(scaledresolution);
		GlStateManager.disableBlend();

		if (this.mc.player.getSleepTimer() > 0) {
			GlStateManager.disableDepth();
			GlStateManager.disableAlpha();
			int j1 = this.mc.player.getSleepTimer();
			float f1 = (float) j1 / 100.0F;

			if (f1 > 1.0F) {
				f1 = 1.0F - (float) (j1 - 100) / 10.0F;
			}

			int k = (int) (220.0F * f1) << 24 | 1052704;
			drawRect(0, 0, i, j, k);
			GlStateManager.enableAlpha();
			GlStateManager.enableDepth();
		}

		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		int k1 = i / 2 - 91;

		if (this.mc.player.isRidingHorse()) {
			this.renderHorseJumpBar(scaledresolution, k1);
		} else if (this.mc.playerController.gameIsSurvivalOrAdventure()) {
			this.renderExpBar(scaledresolution, k1);
		}

		if (this.mc.gameSettings.heldItemTooltips && !this.mc.playerController.isSpectator()) {
			this.renderSelectedItem(scaledresolution);
		} else if (this.mc.player.isSpectator()) {
			this.spectatorGui.renderSelectedItem(scaledresolution);
		}

		if (this.mc.isDemo()) {
			this.renderDemo(scaledresolution);
		}

		long tcE = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
		this.renderPotionEffects(scaledresolution);
		net.minecraft.client.TCLagMonitor.hEffects += net.minecraft.client.TCLagMonitor.now() - tcE;

		if (!tcDebugLive) {
			this.overlayDebug.renderDebugInfo(scaledresolution);
		}

		if (this.recordPlayingUpFor > 0) {
			float f2 = (float) this.recordPlayingUpFor - partialTicks;
			int l1 = (int) (f2 * 255.0F / 20.0F);

			if (l1 > 255) {
				l1 = 255;
			}

			if (l1 > 8) {
				GlStateManager.pushMatrix();
				GlStateManager.translate((float) (i / 2), (float) (j - 68), 0.0F);
				GlStateManager.enableBlend();
				GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
						RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
				int l = 16777215;

				if (this.recordIsPlaying) {
					l = MathHelper.hsvToRGB(f2 / 50.0F, 0.7F, 0.6F) & 16777215;
				}

				fontrenderer.drawString(this.recordPlaying, -fontrenderer.getStringWidth(this.recordPlaying) / 2, -4,
						l + (l1 << 24 & -16777216));
				GlStateManager.disableBlend();
				GlStateManager.popMatrix();
			}
		}

		}

		if (tcSrv) {
		this.overlaySubtitle.renderSubtitles(scaledresolution);
		if (this.mc.gameSettings.showSubtitles) {
			tcSrvAdd(i / 2, j / 2, i, j);
		}

		long tcTi = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
		if (this.titlesTimer > 0) {
			float f3 = (float) this.titlesTimer - partialTicks;
			int i2 = 255;

			if (this.titlesTimer > this.titleFadeOut + this.titleDisplayTime) {
				float f4 = (float) (this.titleFadeIn + this.titleDisplayTime + this.titleFadeOut) - f3;
				i2 = (int) (f4 * 255.0F / (float) this.titleFadeIn);
			}

			if (this.titlesTimer <= this.titleFadeOut) {
				i2 = (int) (f3 * 255.0F / (float) this.titleFadeOut);
			}

			i2 = MathHelper.clamp(i2, 0, 255);

			if (i2 > 8) {
				tcSrvAdd(0, j / 2 - 52, i, j / 2 + 36);
				GlStateManager.pushMatrix();
				GlStateManager.translate((float) (i / 2), (float) (j / 2), 0.0F);
				GlStateManager.enableBlend();
				GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
						RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
				GlStateManager.pushMatrix();
				GlStateManager.scale(4.0F, 4.0F, 4.0F);
				int j2 = i2 << 24 & -16777216;
				fontrenderer.drawString(this.displayedTitle,
						(float) (-fontrenderer.getStringWidth(this.displayedTitle) / 2), -10.0F, 16777215 | j2, true);
				GlStateManager.popMatrix();
				GlStateManager.pushMatrix();
				GlStateManager.scale(2.0F, 2.0F, 2.0F);
				fontrenderer.drawString(this.displayedSubTitle,
						(float) (-fontrenderer.getStringWidth(this.displayedSubTitle) / 2), 5.0F, 16777215 | j2, true);
				GlStateManager.popMatrix();
				GlStateManager.disableBlend();
				GlStateManager.popMatrix();
			}
		}

		net.minecraft.client.TCLagMonitor.hTitle += net.minecraft.client.TCLagMonitor.now() - tcTi;
		Scoreboard scoreboard = this.mc.world.getScoreboard();
		ScoreObjective scoreobjective = null;
		ScorePlayerTeam scoreplayerteam = scoreboard.getPlayersTeam(this.mc.player.getName());

		if (scoreplayerteam != null) {
			int i1 = scoreplayerteam.getChatFormat().getColorIndex();

			if (i1 >= 0) {
				scoreobjective = scoreboard.getObjectiveInDisplaySlot(3 + i1);
			}
		}

		ScoreObjective scoreobjective1 = scoreobjective != null ? scoreobjective
				: scoreboard.getObjectiveInDisplaySlot(1);

		if (scoreobjective1 != null) {
			long tcB = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
			this.renderScoreboard(scoreobjective1, scaledresolution);
			net.minecraft.client.TCLagMonitor.hBoard += net.minecraft.client.TCLagMonitor.now() - tcB;
		}

		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		GlStateManager.disableAlpha();
		GlStateManager.pushMatrix();
		GlStateManager.translate(0.0F, (float) (j - 48), 0.0F);
		long tcC = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
		this.persistantChatGUI.drawChat(this.updateCounter);
		{
			float tcCs = this.persistantChatGUI.getChatScale();
			int tcCw = (int) Math.ceil(this.persistantChatGUI.getChatWidth() * tcCs) + 24;
			int tcCh = (int) Math.ceil(Math.max(
					GuiNewChat.calculateChatboxHeight(this.mc.gameSettings.chatHeightFocused),
					GuiNewChat.calculateChatboxHeight(this.mc.gameSettings.chatHeightUnfocused)) * tcCs) + 20;
			tcSrvAdd(0, j - 48 - tcCh, tcCw, j - 48 + 20);
		}
		net.minecraft.client.TCLagMonitor.hChat += net.minecraft.client.TCLagMonitor.now() - tcC;
		GlStateManager.popMatrix();
		scoreobjective1 = scoreboard.getObjectiveInDisplaySlot(0);

		if (!this.mc.gameSettings.keyBindPlayerList.isKeyDown() || this.mc.isIntegratedServerRunning()
				&& this.mc.player.connection.getPlayerInfoMap().size() <= 1 && scoreobjective1 == null) {
			this.overlayPlayerList.updatePlayerList(false);
		} else {
			long tcTab = net.minecraft.client.TCLagMonitor.now(); // .lag HUD parts
			this.overlayPlayerList.updatePlayerList(true);
			this.overlayPlayerList.renderPlayerlist(i, scoreboard, scoreobjective1);
			if (tcLayer == TC_SERVER) {
				tcSrvFull = true; // the tab list can fill the screen
			}
			net.minecraft.client.TCLagMonitor.hTab += net.minecraft.client.TCLagMonitor.now() - tcTab;
		}

		}

		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.disableLighting();
		GlStateManager.enableAlpha();
	}

	public void renderAttackIndicator(float p_184045_1_, ScaledResolution p_184045_2_) {
		this.mc.getTextureManager().bindTexture(ICONS);
		GameSettings gamesettings = this.mc.gameSettings;

		if (gamesettings.thirdPersonView == 0) {
			if (this.mc.playerController.isSpectator() && this.mc.pointedEntity == null) {
				RayTraceResult raytraceresult = this.mc.objectMouseOver;

				if (raytraceresult == null || raytraceresult.typeOfHit != RayTraceResult.Type.BLOCK) {
					return;
				}

				BlockPos blockpos = raytraceresult.getBlockPos();

				if (!this.mc.world.getBlockState(blockpos).getBlock().hasTileEntity()
						|| !(this.mc.world.getTileEntity(blockpos) instanceof IInventory)) {
					return;
				}
			}

			int l = p_184045_2_.getScaledWidth();
			int i1 = p_184045_2_.getScaledHeight();

			if (gamesettings.showDebugInfo && !gamesettings.hideGUI && !this.mc.player.hasReducedDebug()
					&& !gamesettings.reducedDebugInfo) {
				GlStateManager.pushMatrix();
				GlStateManager.translate((float) (l / 2), (float) (i1 / 2), this.zLevel);
				Entity entity = this.mc.getRenderViewEntity();
				GlStateManager.rotate(
						entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * p_184045_1_,
						-1.0F, 0.0F, 0.0F);
				GlStateManager.rotate(
						entity.prevRotationYaw + (entity.rotationYaw - entity.prevRotationYaw) * p_184045_1_, 0.0F,
						1.0F, 0.0F);
				GlStateManager.scale(-1.0F, -1.0F, -1.0F);
				OpenGlHelper.renderDirections(10);
				GlStateManager.popMatrix();
			} else {
				GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_ONE_MINUS_DST_COLOR,
						RealOpenGLEnums.GL_ONE_MINUS_SRC_COLOR, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
				GlStateManager.enableAlpha();
				this.drawTexturedModalRect(l / 2 - 7, i1 / 2 - 7, 0, 0, 16, 16);
				int tcAddonDrop = TCCrosshairAddons.draw(this.mc, l / 2 - 7, i1 / 2 - 7); // Treasure Client: Crosshair Addons

				if (this.mc.gameSettings.attackIndicator == 1) {
					float f = this.mc.player.getCooledAttackStrength(0.0F);
					boolean flag = false;

					if (this.mc.pointedEntity != null && this.mc.pointedEntity instanceof EntityLivingBase
							&& f >= 1.0F) {
						flag = this.mc.player.getCooldownPeriod() > 5.0F;
						flag = flag & ((EntityLivingBase) this.mc.pointedEntity).isEntityAlive();
					}

					int i = i1 / 2 - 7 + 16 + tcAddonDrop;
					int j = l / 2 - 8;

					if (flag) {
						this.drawTexturedModalRect(j, i, 68, 94, 16, 16);
					} else if (f < 1.0F) {
						int k = (int) (f * 17.0F);
						this.drawTexturedModalRect(j, i, 36, 94, 16, 4);
						this.drawTexturedModalRect(j, i, 52, 94, k, 4);
					}
				}
			}
		}
	}

	protected void renderPotionEffects(ScaledResolution resolution) {
		Collection<PotionEffect> collection = this.mc.player.getActivePotionEffects();

		if (!collection.isEmpty()) {
			this.mc.getTextureManager().bindTexture(GuiContainer.INVENTORY_BACKGROUND);
			GlStateManager.enableBlend();
			int i = 0;
			int j = 0;

			for (PotionEffect potioneffect : Ordering.natural().reverse().sortedCopy(collection)) {
				Potion potion = potioneffect.getPotion();

				if (potion.hasStatusIcon() && potioneffect.doesShowParticles()) {
					int k = resolution.getScaledWidth();
					int l = 1;

					if (this.mc.isDemo()) {
						l += 15;
					}

					int i1 = potion.getStatusIconIndex();

					if (potion.isBeneficial()) {
						++i;
						k = k - 25 * i;
					} else {
						++j;
						k = k - 25 * j;
						l += 26;
					}

					GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
					float f = 1.0F;

					if (potioneffect.getIsAmbient()) {
						this.drawTexturedModalRect(k, l, 165, 166, 24, 24);
					} else {
						this.drawTexturedModalRect(k, l, 141, 166, 24, 24);

						if (potioneffect.getDuration() <= 200) {
							int j1 = 10 - potioneffect.getDuration() / 20;
							f = MathHelper.clamp((float) potioneffect.getDuration() / 10.0F / 5.0F * 0.5F, 0.0F, 0.5F)
									+ MathHelper.cos((float) potioneffect.getDuration() * (float) Math.PI / 5.0F)
											* MathHelper.clamp((float) j1 / 10.0F * 0.25F, 0.0F, 0.25F);
						}
					}

					GlStateManager.color(1.0F, 1.0F, 1.0F, f);
					this.drawTexturedModalRect(k + 3, l + 3, i1 % 8 * 18, 198 + i1 / 8 * 18, 18, 18);
				}
			}
		}
	}

	protected void renderHotbar(ScaledResolution sr, float partialTicks) {
		if (this.mc.getRenderViewEntity() instanceof EntityPlayer) {
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			this.mc.getTextureManager().bindTexture(WIDGETS_TEX_PATH);
			EntityPlayer entityplayer = (EntityPlayer) this.mc.getRenderViewEntity();
			ItemStack itemstack = entityplayer.getHeldItemOffhand();
			EnumHandSide enumhandside = entityplayer.getPrimaryHand().opposite();
			int i = sr.getScaledWidth() / 2;
			float f = this.zLevel;
			int j = 182;
			int k = 91;
			if (tcLayer != TC_OWN) {
			this.zLevel = -90.0F;
			boolean tcHb = TCHudStyles.hb != TCHudStyles.MC; // Treasure Client 1.7: the hotbar style picked in your Look
			if (tcHb) {
				TCHudStyles.bindWidgets(this.mc);
			}
			this.drawTexturedModalRect(i - 91, sr.getScaledHeight() - 22, 0, 0, 182, 22);
			this.drawTexturedModalRect(i - 91 - 1 + entityplayer.inventory.currentItem * 20,
					sr.getScaledHeight() - 22 - 1, 0, 22, 24, tcHb ? 23 : 22);

			if (!itemstack.func_190926_b()) {
				if (enumhandside == EnumHandSide.LEFT) {
					this.drawTexturedModalRect(i - 91 - 29, sr.getScaledHeight() - 23, 24, 22, 29, 24);
				} else {
					this.drawTexturedModalRect(i + 91, sr.getScaledHeight() - 23, 53, 22, 29, 24);
				}
			}
			if (tcHb) {
				this.mc.getTextureManager().bindTexture(WIDGETS_TEX_PATH);
			}

			this.zLevel = f;
			GlStateManager.enableRescaleNormal();
			GlStateManager.enableBlend();
			GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
					RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
			RenderHelper.enableGUIStandardItemLighting();
			CustomItems.setRenderOffHand(false);

			for (int l = 0; l < 9; ++l) {
				int i1 = i - 90 + l * 20 + 2;
				int j1 = sr.getScaledHeight() - 16 - 3;
				this.renderHotbarItem(i1, j1, partialTicks, entityplayer, entityplayer.inventory.mainInventory.get(l));
			}

			if (!itemstack.func_190926_b()) {
				CustomItems.setRenderOffHand(true);
				int l1 = sr.getScaledHeight() - 16 - 3;

				if (enumhandside == EnumHandSide.LEFT) {
					this.renderHotbarItem(i - 91 - 26, l1, partialTicks, entityplayer, itemstack);
				} else {
					this.renderHotbarItem(i + 91 + 10, l1, partialTicks, entityplayer, itemstack);
				}
				CustomItems.setRenderOffHand(false);
			}
			} // Treasure Client: end of the cached hotbar part

			if (tcLayer == TC_OWN) {
				// Treasure Client: item counts, durability bars and cooldowns change all the time (crystals,
				// totems, pearls); they are cheap flat drawings, so they are drawn live over the cached
				// items instead of making all ten 3D items draw again each time one of them changes
				GlStateManager.enableBlend();
				GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
						RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
				for (int l = 0; l < 9; ++l) {
					ItemStack st = entityplayer.inventory.mainInventory.get(l);
					if (!st.func_190926_b()) {
						this.itemRenderer.renderItemOverlays(this.mc.fontRendererObj, st, i - 90 + l * 20 + 2,
								sr.getScaledHeight() - 16 - 3);
					}
				}
				if (!itemstack.func_190926_b()) {
					this.itemRenderer.renderItemOverlays(this.mc.fontRendererObj, itemstack,
							enumhandside == EnumHandSide.LEFT ? i - 91 - 26 : i + 91 + 10, sr.getScaledHeight() - 16 - 3);
				}
				GlStateManager.disableBlend();
			}

			if (tcLayer != TC_HOTBAR && this.mc.gameSettings.attackIndicator == 2) {
				float f1 = this.mc.player.getCooledAttackStrength(0.0F);

				if (f1 < 1.0F) {
					int i2 = sr.getScaledHeight() - 20;
					int j2 = i + 91 + 6;

					if (enumhandside == EnumHandSide.RIGHT) {
						j2 = i - 91 - 22;
					}

					this.mc.getTextureManager().bindTexture(Gui.ICONS);
					int k1 = (int) (f1 * 19.0F);
					GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
					this.drawTexturedModalRect(j2, i2, 0, 94, 18, 18);
					this.drawTexturedModalRect(j2, i2 + 18 - k1, 18, 112 - k1, 18, k1);
				}
			}

			RenderHelper.disableStandardItemLighting();
			GlStateManager.disableRescaleNormal();
			GlStateManager.disableBlend();
		}
	}

	public void renderHorseJumpBar(ScaledResolution scaledRes, int x) {
		this.mc.getTextureManager().bindTexture(Gui.ICONS);
		float f = this.mc.player.getHorseJumpPower();
		int i = 182;
		int j = (int) (f * 183.0F);
		int k = scaledRes.getScaledHeight() - 32 + 3;
		this.drawTexturedModalRect(x, k, 0, 84, 182, 5);

		if (j > 0) {
			this.drawTexturedModalRect(x, k, 0, 89, j, 5);
		}
	}

	public void renderExpBar(ScaledResolution scaledRes, int x) {
		this.mc.getTextureManager().bindTexture(Gui.ICONS);
		int i = this.mc.player.xpBarCap();

		if (i > 0) {
			int j = 182;
			int k = (int) (this.mc.player.experience * 183.0F);
			int l = scaledRes.getScaledHeight() - 32 + 3;
			if (TCHudStyles.hb != TCHudStyles.MC) { // Treasure Client 1.7: XP bar to match the hotbar style
				TCHudStyles.bindIcons(this.mc);
			}
			this.drawTexturedModalRect(x, l, 0, 64, 182, 5);

			if (k > 0) {
				this.drawTexturedModalRect(x, l, 0, 69, k, 5);
			}
			if (TCHudStyles.hb != TCHudStyles.MC) {
				this.mc.getTextureManager().bindTexture(Gui.ICONS);
			}
		}

		if (this.mc.player.experienceLevel > 0) {
			String s = "" + this.mc.player.experienceLevel;
			int i1 = (scaledRes.getScaledWidth() - this.getFontRenderer().getStringWidth(s)) / 2;
			int j1 = scaledRes.getScaledHeight() - 31 - 4;
			this.getFontRenderer().drawString(s, i1 + 1, j1, 0);
			this.getFontRenderer().drawString(s, i1 - 1, j1, 0);
			this.getFontRenderer().drawString(s, i1, j1 + 1, 0);
			this.getFontRenderer().drawString(s, i1, j1 - 1, 0);
			this.getFontRenderer().drawString(s, i1, j1, 8453920);
		}
	}

	public void renderSelectedItem(ScaledResolution scaledRes) {
		if (this.remainingHighlightTicks > 0 && !this.highlightingItemStack.func_190926_b()) {
			String s = this.highlightingItemStack.getDisplayName();

			if (this.highlightingItemStack.hasDisplayName()) {
				s = TextFormatting.ITALIC + s;
			}

			int i = (scaledRes.getScaledWidth() - this.getFontRenderer().getStringWidth(s)) / 2;
			int j = scaledRes.getScaledHeight() - 59;

			if (!this.mc.playerController.shouldDrawHUD()) {
				j += 14;
			}

			int k = (int) ((float) this.remainingHighlightTicks * 256.0F / 10.0F);

			if (k > 255) {
				k = 255;
			}

			if (k > 0) {
				GlStateManager.pushMatrix();
				GlStateManager.enableBlend();
				GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA,
						RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA, RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
				this.getFontRenderer().drawStringWithShadow(s, (float) i, (float) j, 16777215 + (k << 24));
				GlStateManager.disableBlend();
				GlStateManager.popMatrix();
			}
		}
	}

	public void renderDemo(ScaledResolution scaledRes) {
		String s;

		if (this.mc.world.getTotalWorldTime() >= 120500L) {
			s = I18n.format("demo.demoExpired");
		} else {
			s = I18n.format("demo.remainingTime",
					StringUtils.ticksToElapsedTime((int) (120500L - this.mc.world.getTotalWorldTime())));
		}

		int i = this.getFontRenderer().getStringWidth(s);
		this.getFontRenderer().drawStringWithShadow(s, (float) (scaledRes.getScaledWidth() - i - 10), 5.0F, 16777215);
	}

	// Treasure Client: the sidebar's lines (sorted, filtered, formatted and measured), rebuilt only
	// when the scoreboard changed (Scoreboard.tcVersion). Servers often animate the title several
	// times a second; each redraw used to sort every score and build and measure every line again.
	private Scoreboard tcSbBoard;
	private ScoreObjective tcSbObj;
	private int tcSbVer;
	private FontRenderer tcSbFont;
	private boolean tcSbUni;
	private long tcSbAt;
	private int tcSbN, tcSbLinesW, tcSbNamesW;
	private final String[] tcSbNames = new String[15], tcSbPts = new String[15];
	private final int[] tcSbPtsW = new int[15];

	private void tcSidebarLines(Scoreboard scoreboard, ScoreObjective objective, FontRenderer fr) {
		long now = Minecraft.getSystemTime();
		if (scoreboard == this.tcSbBoard && objective == this.tcSbObj && scoreboard.tcVersion == this.tcSbVer
				&& fr == this.tcSbFont && fr.getUnicodeFlag() == this.tcSbUni && now - this.tcSbAt < 2000L) {
			return;
		}
		this.tcSbBoard = scoreboard;
		this.tcSbObj = objective;
		this.tcSbVer = scoreboard.tcVersion;
		this.tcSbFont = fr;
		this.tcSbUni = fr.getUnicodeFlag();
		this.tcSbAt = now;
		Collection<Score> collection = scoreboard.getSortedScores(objective);
		List<Score> list = Lists.newArrayList(Iterables.filter(collection, new Predicate<Score>() {
			public boolean apply(@Nullable Score p_apply_1_) {
				return p_apply_1_.getPlayerName() != null && !p_apply_1_.getPlayerName().startsWith("#");
			}
		}));

		if (list.size() > 15) {
			collection = Lists.newArrayList(Iterables.skip(list, collection.size() - 15));
		} else {
			collection = list;
		}

		int w = 0, wn = 0, k = 0;
		for (Score score : collection) {
			if (k >= 15) {
				break;
			}
			ScorePlayerTeam scoreplayerteam = scoreboard.getPlayersTeam(score.getPlayerName());
			String name = ScorePlayerTeam.formatPlayerName(scoreplayerteam, score.getPlayerName());
			int pts = score.getScorePoints();
			w = Math.max(w, fr.getStringWidth(name + ": " + TextFormatting.RED + pts));
			wn = Math.max(wn, fr.getStringWidth(name)); // Scoreboard mod: width without the red numbers
			String s2 = TextFormatting.RED + "" + pts;
			this.tcSbNames[k] = name;
			this.tcSbPts[k] = s2;
			this.tcSbPtsW[k] = fr.getStringWidth(s2);
			++k;
		}
		this.tcSbN = k;
		this.tcSbLinesW = w;
		this.tcSbNamesW = wn;
	}

	private void renderScoreboard(ScoreObjective objective, ScaledResolution scaledRes) {
		Scoreboard scoreboard = objective.getScoreboard();
		this.tcSidebarLines(scoreboard, objective, this.getFontRenderer());

		String tcTitle = objective.getDisplayName();
		int tcTitleW = this.getFontRenderer().getStringWidth(tcTitle);
		// Treasure Client: Scoreboard mod (hide the red numbers, size, background)
		boolean tcMod = TCPvpMods.sbOn;
		boolean tcNoNums = tcMod && TCPvpMods.sbNoNums;
		int tcBg = tcMod ? TCPvpMods.sbBg : 0;
		float tcScale = tcMod ? TCPvpMods.sbScale : 1.0F;
		int i = Math.max(tcTitleW, tcNoNums ? this.tcSbNamesW : this.tcSbLinesW);

		int i1 = this.tcSbN * this.getFontRenderer().FONT_HEIGHT;
		int j1 = scaledRes.getScaledHeight() / 2 + i1 / 3;
		int k1 = 3;
		int l1 = scaledRes.getScaledWidth() - i - 3;
		int fh = this.getFontRenderer().FONT_HEIGHT;
		int l = scaledRes.getScaledWidth() - 3 + 2;
		int n = this.tcSbN;
		if (n == 0) {
			return;
		}

		// Treasure Client: all backgrounds in one draw, then all text, instead of switching
		// between untextured boxes and font text three times per line (same picture: the
		// boxes don't overlap each other or another line's text).
		int top = j1 - n * fh;
		float tcAx = scaledRes.getScaledWidth(), tcAy = scaledRes.getScaledHeight() / 2.0F;
		boolean tcScaled = tcScale != 1.0F;
		if (tcScaled) {
			// grow or shrink from the middle of the right edge, where the scoreboard sits
			GlStateManager.pushMatrix();
			GlStateManager.translate(tcAx, tcAy, 0.0F);
			GlStateManager.scale(tcScale, tcScale, 1.0F);
			GlStateManager.translate(-tcAx, -tcAy, 0.0F);
		}
		tcSrvAdd((int) Math.floor(tcAx + (l1 - 6 - tcAx) * tcScale), (int) Math.floor(tcAy + (top - fh - 4 - tcAy) * tcScale),
				scaledRes.getScaledWidth(), (int) Math.ceil(tcAy + (j1 + 3 - tcAy) * tcScale));
		if (tcBg != 2) {
			Tessellator tessellator = Tessellator.getInstance();
			WorldRenderer wr = tessellator.getBuffer();
			GlStateManager.enableBlend();
			GlStateManager.disableTexture2D();
			GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
					RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
			int lines = tcBg == 1 ? 0x28000000 : 1342177280, title = tcBg == 1 ? 0x38000000 : 1610612736;
			tcRect(wr, l1 - 2, top, l, j1, lines); // every score line
			tcRect(wr, l1 - 2, top - fh - 1, l, top - 1, title); // title
			tcRect(wr, l1 - 2, top - 1, l, top, lines); // line under the title
			tessellator.draw();
			GlStateManager.enableTexture2D();
			GlStateManager.disableBlend();
		}

		FontRenderer fr = this.getFontRenderer();
		boolean shadow = tcBg == 2; // no background: a shadow keeps the text readable
		for (int j = 1; j <= n; ++j) {
			int k = j1 - j * fh;
			fr.drawString(this.tcSbNames[j - 1], (float) l1, (float) k, 553648127, shadow);
			if (!tcNoNums) {
				fr.drawString(this.tcSbPts[j - 1], (float) (l - this.tcSbPtsW[j - 1]), (float) k, 553648127, shadow);
			}

			if (j == n) {
				fr.drawString(tcTitle, (float) (l1 + i / 2 - tcTitleW / 2), (float) (k - fh), 553648127, shadow);
			}
		}
		if (tcScaled) {
			GlStateManager.popMatrix();
		}
	}

	/** One colored box into an open POSITION_COLOR quad batch. */
	private static void tcRect(WorldRenderer wr, int left, int top, int right, int bottom, int color) {
		int a = color >>> 24, r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
		wr.pos((double) left, (double) bottom, 0.0D).color(r, g, b, a).endVertex();
		wr.pos((double) right, (double) bottom, 0.0D).color(r, g, b, a).endVertex();
		wr.pos((double) right, (double) top, 0.0D).color(r, g, b, a).endVertex();
		wr.pos((double) left, (double) top, 0.0D).color(r, g, b, a).endVertex();
	}

	// Treasure Client — Saturation Display
	private final int[] tcSatX = new int[10], tcSatY = new int[10];
	private int tcSatN;
	private static net.minecraft.client.renderer.texture.DynamicTexture tcSatTex;

	/** Gold shank outlines over the food bar, one per shank that still has saturation. */
	private void drawSaturationOutlines() {
		if (tcSatTex == null) {
			// the outline of the food shank, in gold (pixels are A, B, G, R from the top byte down)
			String[] mask = { "..##.....", ".#..#....", "#....#...", "#.....#..", ".#....#..", "..#...#..",
					"...###.##", "......#.#", "......##." };
			tcSatTex = new net.minecraft.client.renderer.texture.DynamicTexture(9, 9);
			int[] px = tcSatTex.getTextureData();
			for (int y = 0; y < 9; ++y) {
				for (int x = 0; x < 9; ++x) {
					px[y * 9 + x] = mask[y].charAt(x) == '#' ? 0xFF2AC8FF : 0;
				}
			}
			tcSatTex.updateDynamicTexture();
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.bindTexture(tcSatTex.getGlTextureId());
		for (int i = 0; i < tcSatN; ++i) {
			int x = tcSatX[i];
			if (x >= 0) {
				drawModalRectWithCustomSizedTexture(x, tcSatY[i], 0.0F, 0.0F, 9, 9, 9.0F, 9.0F);
			} else {
				drawModalRectWithCustomSizedTexture(-x - 1 + 4, tcSatY[i], 4.0F, 0.0F, 5, 9, 9.0F, 9.0F);
			}
		}
		tcSatN = 0;
		this.mc.getTextureManager().bindTexture(Gui.ICONS);
	}

	private void renderPlayerStats(ScaledResolution scaledRes) {
		if (this.mc.getRenderViewEntity() instanceof EntityPlayer) {
			EntityPlayer entityplayer = (EntityPlayer) this.mc.getRenderViewEntity();
			int i = MathHelper.ceil(entityplayer.getHealth());
			boolean flag = this.healthUpdateCounter > (long) this.updateCounter
					&& (this.healthUpdateCounter - (long) this.updateCounter) / 3L % 2L == 1L;

			if (i < this.playerHealth && entityplayer.hurtResistantTime > 0) {
				this.lastSystemTime = Minecraft.getSystemTime();
				this.healthUpdateCounter = (long) (this.updateCounter + 20);
			} else if (i > this.playerHealth && entityplayer.hurtResistantTime > 0) {
				this.lastSystemTime = Minecraft.getSystemTime();
				this.healthUpdateCounter = (long) (this.updateCounter + 10);
			}

			if (Minecraft.getSystemTime() - this.lastSystemTime > 1000L) {
				this.playerHealth = i;
				this.lastPlayerHealth = i;
				this.lastSystemTime = Minecraft.getSystemTime();
			}

			this.playerHealth = i;
			int j = this.lastPlayerHealth;
			this.rand.setSeed((long) (this.updateCounter * 312871));
			FoodStats foodstats = entityplayer.getFoodStats();
			int k = foodstats.getFoodLevel();
			IAttributeInstance iattributeinstance = entityplayer.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH);
			int l = scaledRes.getScaledWidth() / 2 - 91;
			int i1 = scaledRes.getScaledWidth() / 2 + 91;
			int j1 = scaledRes.getScaledHeight() - 39;
			float f = (float) iattributeinstance.getAttributeValue();
			int k1 = MathHelper.ceil(entityplayer.getAbsorptionAmount());
			int l1 = MathHelper.ceil((f + (float) k1) / 2.0F / 10.0F);
			int i2 = Math.max(10 - (l1 - 2), 3);
			int j2 = j1 - (l1 - 1) * i2 - 10;
			int k2 = j1 - 10;
			int l2 = k1;
			int i3 = entityplayer.getTotalArmorValue();
			int j3 = -1;

			// Treasure Client 1.7: hearts, hunger and armor styles of your Look (each row binds its own icons)
			boolean tcHh = TCHudStyles.anyIcons();
			if (tcHh) {
				TCHudStyles.bindRow(this.mc, TCHudStyles.ar);
			}

			if (entityplayer.isPotionActive(MobEffects.REGENERATION)) {
				j3 = this.updateCounter % MathHelper.ceil(f + 5.0F);
			}

			for (int k3 = 0; k3 < 10; ++k3) {
				if (i3 > 0) {
					int l3 = l + k3 * 8;

					if (k3 * 2 + 1 < i3) {
						this.drawTexturedModalRect(l3, j2, 34, 9, 9, 9);
					}

					if (k3 * 2 + 1 == i3) {
						this.drawTexturedModalRect(l3, j2, 25, 9, 9, 9);
					}

					if (k3 * 2 + 1 > i3) {
						this.drawTexturedModalRect(l3, j2, 16, 9, 9, 9);
					}
				}
			}

			if (tcHh) {
				TCHudStyles.bindRow(this.mc, TCHudStyles.hp);
			}
			for (int j5 = MathHelper.ceil((f + (float) k1) / 2.0F) - 1; j5 >= 0; --j5) {
				int k5 = 16;

				if (entityplayer.isPotionActive(MobEffects.POISON)) {
					k5 += 36;
				} else if (entityplayer.isPotionActive(MobEffects.WITHER)) {
					k5 += 72;
				}

				int i4 = 0;

				if (flag) {
					i4 = 1;
				}

				int j4 = MathHelper.ceil((float) (j5 + 1) / 10.0F) - 1;
				int k4 = l + j5 % 10 * 8;
				int l4 = j1 - j4 * i2;

				if (i <= 4) {
					l4 += this.rand.nextInt(2);
				}

				if (l2 <= 0 && j5 == j3) {
					l4 -= 2;
				}

				int i5 = 0;

				if (entityplayer.world.getWorldInfo().isHardcoreModeEnabled()) {
					i5 = 5;
				}

				this.drawTexturedModalRect(k4, l4, 16 + i4 * 9, 9 * i5, 9, 9);

				if (flag) {
					if (j5 * 2 + 1 < j) {
						this.drawTexturedModalRect(k4, l4, k5 + 54, 9 * i5, 9, 9);
					}

					if (j5 * 2 + 1 == j) {
						this.drawTexturedModalRect(k4, l4, k5 + 63, 9 * i5, 9, 9);
					}
				}

				if (l2 > 0) {
					if (l2 == k1 && k1 % 2 == 1) {
						this.drawTexturedModalRect(k4, l4, k5 + 153, 9 * i5, 9, 9);
						--l2;
					} else {
						this.drawTexturedModalRect(k4, l4, k5 + 144, 9 * i5, 9, 9);
						l2 -= 2;
					}
				} else {
					if (j5 * 2 + 1 < i) {
						this.drawTexturedModalRect(k4, l4, k5 + 36, 9 * i5, 9, 9);
					}

					if (j5 * 2 + 1 == i) {
						this.drawTexturedModalRect(k4, l4, k5 + 45, 9 * i5, 9, 9);
					}
				}
			}

			Entity entity = entityplayer.getRidingEntity();

			tcSatN = 0;
			if (tcHh) {
				TCHudStyles.bindRow(this.mc, TCHudStyles.fd);
			}
			if (entity == null || !(entity instanceof EntityLivingBase)) {
				for (int l5 = 0; l5 < 10; ++l5) {
					int j6 = j1;
					int l6 = 16;
					int j7 = 0;

					if (entityplayer.isPotionActive(MobEffects.HUNGER)) {
						l6 += 36;
						j7 = 13;
					}

					if (entityplayer.getFoodStats().getSaturationLevel() <= 0.0F
							&& this.updateCounter % (k * 3 + 1) == 0) {
						j6 = j1 + (this.rand.nextInt(3) - 1);
					}

					int l7 = i1 - l5 * 8 - 9;
					this.drawTexturedModalRect(l7, j6, 16 + j7 * 9, 27, 9, 9);

					// Treasure Client — Saturation Display: remember where each shank is; the gold
					// outlines are drawn on top after the loop (2 points per shank, half = right half)
					if (TreasureMods.saturationDisplay()) {
						float sat = foodstats.getSaturationLevel() - (float) (l5 * 2);
						if (sat >= 0.5F) {
							tcSatX[tcSatN] = sat >= 1.5F ? l7 : -l7 - 1;
							tcSatY[tcSatN++] = j6;
						}
					}

					if (l5 * 2 + 1 < k) {
						this.drawTexturedModalRect(l7, j6, l6 + 36, 27, 9, 9);
					}

					if (l5 * 2 + 1 == k) {
						this.drawTexturedModalRect(l7, j6, l6 + 45, 27, 9, 9);
					}
				}
			}

			if (tcSatN > 0) {
				drawSaturationOutlines();
				if (tcHh) {
					TCHudStyles.bindRow(this.mc, TCHudStyles.fd);
				}
			}

			if (entityplayer.isInsideOfMaterial(Material.WATER)) {
				int i6 = this.mc.player.getAir();
				int k6 = MathHelper.ceil((double) (i6 - 2) * 10.0D / 300.0D);
				int i7 = MathHelper.ceil((double) i6 * 10.0D / 300.0D) - k6;

				for (int k7 = 0; k7 < k6 + i7; ++k7) {
					if (k7 < k6) {
						this.drawTexturedModalRect(i1 - k7 * 8 - 9, k2, 16, 18, 9, 9);
					} else {
						this.drawTexturedModalRect(i1 - k7 * 8 - 9, k2, 25, 18, 9, 9);
					}
				}
			}
			if (tcHh) {
				this.mc.getTextureManager().bindTexture(Gui.ICONS);
				TCHudStyles.drawNums(this, i, k1, i3, k, entity == null || !(entity instanceof EntityLivingBase), l, i1,
						j1, j2);
				GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
				this.mc.getTextureManager().bindTexture(Gui.ICONS);
			}
		}
	}

	private void renderMountHealth(ScaledResolution p_184047_1_) {
		if (this.mc.getRenderViewEntity() instanceof EntityPlayer) {
			EntityPlayer entityplayer = (EntityPlayer) this.mc.getRenderViewEntity();
			Entity entity = entityplayer.getRidingEntity();

			if (entity instanceof EntityLivingBase) {
				EntityLivingBase entitylivingbase = (EntityLivingBase) entity;
				int i = (int) Math.ceil((double) entitylivingbase.getHealth());
				float f = entitylivingbase.getMaxHealth();
				int j = (int) (f + 0.5F) / 2;

				if (j > 30) {
					j = 30;
				}

				int k = p_184047_1_.getScaledHeight() - 39;
				int l = p_184047_1_.getScaledWidth() / 2 + 91;
				int i1 = k;
				int j1 = 0;

				for (boolean flag = false; j > 0; j1 += 20) {
					int k1 = Math.min(j, 10);
					j -= k1;

					for (int l1 = 0; l1 < k1; ++l1) {
						int i2 = 52;
						int j2 = 0;
						int k2 = l - l1 * 8 - 9;
						this.drawTexturedModalRect(k2, i1, 52 + j2 * 9, 9, 9, 9);

						if (l1 * 2 + 1 + j1 < i) {
							this.drawTexturedModalRect(k2, i1, 88, 9, 9, 9);
						}

						if (l1 * 2 + 1 + j1 == i) {
							this.drawTexturedModalRect(k2, i1, 97, 9, 9, 9);
						}
					}

					i1 -= 10;
				}
			}
		}
	}

	private void renderPumpkinOverlay(ScaledResolution scaledRes) {
		GlStateManager.disableDepth();
		GlStateManager.depthMask(false);
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.disableAlpha();
		this.mc.getTextureManager().bindTexture(PUMPKIN_BLUR_TEX_PATH);
		Tessellator tessellator = Tessellator.getInstance();
		WorldRenderer bufferbuilder = tessellator.getBuffer();
		bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX);
		bufferbuilder.pos(0.0D, (double) scaledRes.getScaledHeight(), -90.0D).tex(0.0D, 1.0D).endVertex();
		bufferbuilder.pos((double) scaledRes.getScaledWidth(), (double) scaledRes.getScaledHeight(), -90.0D)
				.tex(1.0D, 1.0D).endVertex();
		bufferbuilder.pos((double) scaledRes.getScaledWidth(), 0.0D, -90.0D).tex(1.0D, 0.0D).endVertex();
		bufferbuilder.pos(0.0D, 0.0D, -90.0D).tex(0.0D, 0.0D).endVertex();
		tessellator.draw();
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
		GlStateManager.enableAlpha();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	/**
	 * Renders a Vignette arount the entire screen that changes with light level.
	 */
	public void renderVignette(float lightLevel, ScaledResolution scaledRes) {
		lightLevel = 1.0F - lightLevel;
		lightLevel = MathHelper.clamp(lightLevel, 0.0F, 1.0F);
		WorldBorder worldborder = this.mc.world.getWorldBorder();
		float f = (float) worldborder.getClosestDistance(this.mc.player);
		double d0 = Math.min(worldborder.getResizeSpeed() * (double) worldborder.getWarningTime() * 1000.0D,
				Math.abs(worldborder.getTargetSize() - worldborder.getDiameter()));
		double d1 = Math.max((double) worldborder.getWarningDistance(), d0);

		if ((double) f < d1) {
			f = 1.0F - (float) ((double) f / d1);
		} else {
			f = 0.0F;
		}

		this.prevVignetteBrightness = (float) ((double) this.prevVignetteBrightness
				+ (double) (lightLevel - this.prevVignetteBrightness) * 0.01D);
		if (f <= 0.0F && this.prevVignetteBrightness < 0.003F) {
			// Treasure Client: in bright light the vignette darkens by less than one color step
			// anywhere, so the whole-screen blend would change nothing; skip it
			return;
		}
		GlStateManager.disableDepth();
		GlStateManager.depthMask(false);
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_ZERO, RealOpenGLEnums.GL_ONE_MINUS_SRC_COLOR,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);

		if (f > 0.0F) {
			GlStateManager.color(0.0F, f, f, 1.0F);
		} else {
			GlStateManager.color(this.prevVignetteBrightness, this.prevVignetteBrightness, this.prevVignetteBrightness,
					1.0F);
		}

		this.mc.getTextureManager().bindTexture(VIGNETTE_TEX_PATH);
		Tessellator tessellator = Tessellator.getInstance();
		WorldRenderer bufferbuilder = tessellator.getBuffer();
		bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX);
		bufferbuilder.pos(0.0D, (double) scaledRes.getScaledHeight(), -90.0D).tex(0.0D, 1.0D).endVertex();
		bufferbuilder.pos((double) scaledRes.getScaledWidth(), (double) scaledRes.getScaledHeight(), -90.0D)
				.tex(1.0D, 1.0D).endVertex();
		bufferbuilder.pos((double) scaledRes.getScaledWidth(), 0.0D, -90.0D).tex(1.0D, 0.0D).endVertex();
		bufferbuilder.pos(0.0D, 0.0D, -90.0D).tex(0.0D, 0.0D).endVertex();
		tessellator.draw();
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
	}

	private void renderPortal(float timeInPortal, ScaledResolution scaledRes) {
		if (timeInPortal < 1.0F) {
			timeInPortal = timeInPortal * timeInPortal;
			timeInPortal = timeInPortal * timeInPortal;
			timeInPortal = timeInPortal * 0.8F + 0.2F;
		}

		GlStateManager.disableAlpha();
		GlStateManager.disableDepth();
		GlStateManager.depthMask(false);
		GlStateManager.tryBlendFuncSeparate(RealOpenGLEnums.GL_SRC_ALPHA, RealOpenGLEnums.GL_ONE_MINUS_SRC_ALPHA,
				RealOpenGLEnums.GL_ONE, RealOpenGLEnums.GL_ZERO);
		GlStateManager.color(1.0F, 1.0F, 1.0F, timeInPortal);
		this.mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
		TextureAtlasSprite textureatlassprite = this.mc.getBlockRendererDispatcher().getBlockModelShapes()
				.getTexture(Blocks.PORTAL.getDefaultState());
		net.minecraft.client.renderer.texture.TCAnimTracker.use(textureatlassprite);
		float f = textureatlassprite.getMinU();
		float f1 = textureatlassprite.getMinV();
		float f2 = textureatlassprite.getMaxU();
		float f3 = textureatlassprite.getMaxV();
		Tessellator tessellator = Tessellator.getInstance();
		WorldRenderer bufferbuilder = tessellator.getBuffer();
		bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX);
		bufferbuilder.pos(0.0D, (double) scaledRes.getScaledHeight(), -90.0D).tex((double) f, (double) f3).endVertex();
		bufferbuilder.pos((double) scaledRes.getScaledWidth(), (double) scaledRes.getScaledHeight(), -90.0D)
				.tex((double) f2, (double) f3).endVertex();
		bufferbuilder.pos((double) scaledRes.getScaledWidth(), 0.0D, -90.0D).tex((double) f2, (double) f1).endVertex();
		bufferbuilder.pos(0.0D, 0.0D, -90.0D).tex((double) f, (double) f1).endVertex();
		tessellator.draw();
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
		GlStateManager.enableAlpha();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private void renderHotbarItem(int p_184044_1_, int p_184044_2_, float p_184044_3_, EntityPlayer player,
			ItemStack stack) {
		if (!stack.func_190926_b()) {
			float f = (float) stack.func_190921_D() - p_184044_3_;

			if (f > 0.0F) {
				GlStateManager.pushMatrix();
				float f1 = 1.0F + f / 5.0F;
				GlStateManager.translate((float) (p_184044_1_ + 8), (float) (p_184044_2_ + 12), 0.0F);
				GlStateManager.scale(1.0F / f1, (f1 + 1.0F) / 2.0F, 1.0F);
				GlStateManager.translate((float) (-(p_184044_1_ + 8)), (float) (-(p_184044_2_ + 12)), 0.0F);
			}

			this.itemRenderer.renderItemAndEffectIntoGUI(player, stack, p_184044_1_, p_184044_2_);

			if (f > 0.0F) {
				GlStateManager.popMatrix();
			}

			if (tcLayer != TC_HOTBAR) { // the cached hotbar leaves counts and bars to the live layer
				this.itemRenderer.renderItemOverlays(this.mc.fontRendererObj, stack, p_184044_1_, p_184044_2_);
			}
		}
	}

	/**
	 * The update tick for the ingame UI
	 */
	public void updateTick() {
		if (this.recordPlayingUpFor > 0) {
			--this.recordPlayingUpFor;
		}

		if (this.titlesTimer > 0) {
			--this.titlesTimer;

			if (this.titlesTimer <= 0) {
				this.displayedTitle = "";
				this.displayedSubTitle = "";
			}
		}

		++this.updateCounter;

		if (this.mc.player != null) {
			ItemStack itemstack = this.mc.player.inventory.getCurrentItem();

			if (itemstack.func_190926_b()) {
				this.remainingHighlightTicks = 0;
			} else if (!this.highlightingItemStack.func_190926_b()
					&& itemstack.getItem() == this.highlightingItemStack.getItem()
					&& ItemStack.areItemStackTagsEqual(itemstack, this.highlightingItemStack)
					&& (itemstack.isItemStackDamageable()
							|| itemstack.getMetadata() == this.highlightingItemStack.getMetadata())) {
				if (this.remainingHighlightTicks > 0) {
					--this.remainingHighlightTicks;
				}
			} else {
				this.remainingHighlightTicks = 40;
			}

			this.highlightingItemStack = itemstack;
		}
	}

	public void setRecordPlayingMessage(String recordName) {
		this.setRecordPlaying(I18n.format("record.nowPlaying", recordName), true);
	}

	public void setRecordPlaying(String message, boolean isPlaying) {
		this.recordPlaying = message;
		this.recordPlayingUpFor = 60;
		this.recordIsPlaying = isPlaying;
	}

	public void displayTitle(String title, String subTitle, int timeFadeIn, int displayTime, int timeFadeOut) {
		if (title == null && subTitle == null && timeFadeIn < 0 && displayTime < 0 && timeFadeOut < 0) {
			this.displayedTitle = "";
			this.displayedSubTitle = "";
			this.titlesTimer = 0;
		} else if (title != null) {
			this.displayedTitle = title;
			this.titlesTimer = this.titleFadeIn + this.titleDisplayTime + this.titleFadeOut;
		} else if (subTitle != null) {
			this.displayedSubTitle = subTitle;
		} else {
			if (timeFadeIn >= 0) {
				this.titleFadeIn = timeFadeIn;
			}

			if (displayTime >= 0) {
				this.titleDisplayTime = displayTime;
			}

			if (timeFadeOut >= 0) {
				this.titleFadeOut = timeFadeOut;
			}

			if (this.titlesTimer > 0) {
				this.titlesTimer = this.titleFadeIn + this.titleDisplayTime + this.titleFadeOut;
			}
		}
	}

	public void setRecordPlaying(ITextComponent component, boolean isPlaying) {
		this.setRecordPlaying(component.getUnformattedText(), isPlaying);
	}

	public void func_191742_a(ChatType p_191742_1_, ITextComponent p_191742_2_) {
		for (IChatListener ichatlistener : this.field_191743_I.get(p_191742_1_)) {
			ichatlistener.func_192576_a(p_191742_1_, p_191742_2_);
		}
	}

	/**
	 * returns a pointer to the persistant Chat GUI, containing all previous chat
	 * messages and such
	 */
	public GuiNewChat getChatGUI() {
		return this.persistantChatGUI;
	}

	public int getUpdateCounter() {
		return this.updateCounter;
	}

	public FontRenderer getFontRenderer() {
		return this.mc.fontRendererObj;
	}

	public GuiSpectator getSpectatorGui() {
		return this.spectatorGui;
	}

	public GuiPlayerTabOverlay getTabList() {
		return this.overlayPlayerList;
	}

	/**
	 * Reset the GuiPlayerTabOverlay's message header and footer
	 */
	public void resetPlayersOverlayFooterHeader() {
		this.overlayPlayerList.resetFooterHeader();
		this.overlayBoss.clearBossInfos();
		this.mc.func_193033_an().func_191788_b();
	}

	/**
	 * Accessor for the GuiBossOverlay
	 */
	public GuiBossOverlay getBossOverlay() {
		return this.overlayBoss;
	}
}
