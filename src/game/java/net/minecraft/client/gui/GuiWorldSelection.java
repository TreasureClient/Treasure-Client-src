package net.minecraft.client.gui;

import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import javax.annotation.Nullable;

import net.lax1dude.eaglercraft.internal.vfs2.VFile2;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.lax1dude.eaglercraft.opengl.ImageData;
import net.lax1dude.eaglercraft.sp.gui.GuiScreenCreateWorldSelection;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.storage.ISaveFormat;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.world.storage.WorldSummary;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Singleplayer: your worlds. Treasure Client 1.6 draws it in the shared List look ({@link GuiTCList});
 * what each button does is the same as before (Play, Edit, Re-create, Delete, and New world, which
 * also offers Import).
 */
public class GuiWorldSelection extends GuiTCList {
	private static final Logger LOGGER = LogManager.getLogger();
	private static final DateFormat DATE_FORMAT = new SimpleDateFormat();
	private static final ResourceLocation ICON_MISSING = new ResourceLocation("textures/misc/unknown_server.png");
	private static final int ID_PLAY = 100, ID_EDIT = 101, ID_RECREATE = 102, ID_DELETE = 103;

	/** The screen to return to when this closes (always Main Menu). */
	protected GuiScreen prevScreen;
	protected String title = "Select world";

	private final List<WorldSummary> worlds = new ArrayList<>();
	/** Each world's icon texture, made the first time it's drawn (null entry = no icon). */
	private final List<ResourceLocation> icons = new ArrayList<>();
	private final List<Boolean> iconTried = new ArrayList<>();
	private boolean loaded;

	public GuiWorldSelection(GuiScreen screenIn) {
		super(screenIn);
		this.prevScreen = screenIn;
	}

	public void initGui() {
		this.title = I18n.format("selectWorld.title");
		if (!this.loaded) {
			this.loaded = true;
			loadWorlds();
		}
		super.initGui();
	}

	private void loadWorlds() {
		releaseIcons();
		this.worlds.clear();
		try {
			List<WorldSummary> list = this.mc.getSaveLoader().getSaveList();
			Collections.sort(list);
			this.worlds.addAll(list);
		} catch (Throwable t) {
			LOGGER.error("Couldn't load level list", t);
			this.mc.displayGuiScreen(new GuiErrorScreen(I18n.format("selectWorld.unable_to_load"), String.valueOf(t.getMessage())));
		}
		for (int i = 0; i < this.worlds.size(); i++) {
			this.icons.add(null);
			this.iconTried.add(Boolean.FALSE);
		}
	}

	// ------------------------------------------------------------------ the list

	protected boolean singleplayer() {
		return true;
	}

	protected int count() {
		return this.worlds.size();
	}

	protected String name(int i) {
		String s = this.worlds.get(i).getDisplayName();
		return s == null || s.trim().isEmpty() ? I18n.format("selectWorld.world") + " " + (i + 1) : s;
	}

	private String mode(WorldSummary w) {
		if (w.requiresConversion()) return I18n.format("selectWorld.conversion");
		if (w.isHardcoreModeEnabled()) return I18n.format("gameMode.hardcore");
		return I18n.format("gameMode." + w.getEnumGameType().getName());
	}

	protected String details(int i) {
		WorldSummary w = this.worlds.get(i);
		StringBuilder sb = new StringBuilder();
		if (w.getCheatsEnabled()) sb.append(I18n.format("selectWorld.cheats")).append(" \u00B7 ");
		String v = w.getVersionName();
		if (w.markVersionInList()) {
			sb.append(w.askToOpenWorld() ? "\u00A7c" : "\u00A76").append(I18n.format("selectWorld.version")).append(' ').append(v).append("\u00A7r");
		} else {
			sb.append(v);
		}
		long size = w.getSizeOnDisk();
		if (size > 0L) sb.append(" \u00B7 ").append(size(size));
		return sb.toString();
	}

	protected String tag(int i) {
		return mode(this.worlds.get(i));
	}

	protected int tagColor(int i) {
		WorldSummary w = this.worlds.get(i);
		if (w.isHardcoreModeEnabled()) return 0xFFFF7B6B;
		switch (w.getEnumGameType().getID()) {
		case 1: return 0xFF8FD3FF; // creative
		case 2: return 0xFFE8C14A; // adventure
		case 3: return 0xFFB9B4E8; // spectator
		default: return 0xFFB8D8A8; // survival
		}
	}

	protected String right(int i) {
		return when(this.worlds.get(i).getLastTimePlayed());
	}

	private static final DateFormat DAY_FORMAT = new SimpleDateFormat("yyyyMMdd");

	/** "Today", "Yesterday", "3 days ago", or the date. (Plain date formatting only: the browser build has no Calendar.) */
	private static String when(long t) {
		if (t <= 0L) return "";
		long now = System.currentTimeMillis();
		long day = 86400000L;
		String d = DAY_FORMAT.format(new Date(t));
		if (d.equals(DAY_FORMAT.format(new Date(now)))) return "Today";
		if (d.equals(DAY_FORMAT.format(new Date(now - day)))) return "Yesterday";
		long days = (now - t + day - 1L) / day;
		if (days > 1L && days < 7L) return days + " days ago";
		return DATE_FORMAT.format(new Date(t));
	}

	private static String size(long b) {
		if (b < 1024L * 1024L) return Math.max(1L, b / 1024L) + " KB";
		long tenths = b * 10L / (1024L * 1024L);
		return (tenths / 10L) + "." + (tenths % 10L) + " MB";
	}

	protected void drawIcon(int i, int x, int y, int s) {
		ResourceLocation r = icon(i);
		this.mc.getTextureManager().bindTexture(r != null ? r : ICON_MISSING);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.enableBlend();
		Gui.drawModalRectWithCustomSizedTexture(x, y, 0.0F, 0.0F, s, s, (float) s, (float) s);
		GlStateManager.disableBlend();
	}

	/** The world's icon.png as a texture (loaded once), or null if it has none. */
	private ResourceLocation icon(int i) {
		if (i < 0 || i >= this.icons.size()) return null;
		if (!this.iconTried.get(i)) {
			this.iconTried.set(i, Boolean.TRUE);
			WorldSummary w = this.worlds.get(i);
			try {
				VFile2 f = this.mc.getSaveLoader().getFile(w.getFileName(), "icon.png");
				if (f != null && f.exists()) {
					ImageData img = ImageData.loadImageFile(f.getAllBytes());
					if (img != null && img.width == 64 && img.height == 64) {
						ResourceLocation loc = new ResourceLocation("worlds/" + w.getFileName() + "/icon");
						DynamicTexture tex = new DynamicTexture(img.width, img.height);
						img.getRGB(0, 0, img.width, img.height, tex.getTextureData(), 0, img.width);
						tex.updateDynamicTexture();
						this.mc.getTextureManager().loadTexture(loc, tex);
						this.icons.set(i, loc);
					}
				}
			} catch (Throwable t) {
				LOGGER.error("Invalid icon for world {}", w.getFileName(), t);
			}
		}
		return this.icons.get(i);
	}

	private void releaseIcons() {
		for (int i = 0; i < this.icons.size(); i++) {
			if (this.icons.get(i) != null) {
				this.mc.getTextureManager().deleteTexture(this.icons.get(i));
			}
		}
		this.icons.clear();
		this.iconTried.clear();
	}

	protected String[] sortNames() {
		return new String[] { "Last played", "Name", "Mode" };
	}

	protected int compare(int sort, int a, int b) {
		WorldSummary wa = this.worlds.get(a), wb = this.worlds.get(b);
		switch (sort) {
		case 1: return name(a).compareToIgnoreCase(name(b));
		case 2: {
			int c = mode(wa).compareToIgnoreCase(mode(wb));
			return c != 0 ? c : Long.compare(wb.getLastTimePlayed(), wa.getLastTimePlayed());
		}
		default: return Long.compare(wb.getLastTimePlayed(), wa.getLastTimePlayed());
		}
	}

	protected String selectedInfo(int i) {
		WorldSummary w = this.worlds.get(i);
		String last = w.getLastTimePlayed() > 0L ? "last played " + DATE_FORMAT.format(new Date(w.getLastTimePlayed())) : "";
		return mode(w) + " \u00B7 " + w.getFileName() + (last.isEmpty() ? "" : " \u00B7 " + last);
	}

	protected String newLabel() {
		return "+ New world";
	}

	protected void addActions(List<Action> out) {
		out.add(new Action(ID_EDIT, I18n.format("selectWorld.edit"), true, false));
		out.add(new Action(ID_RECREATE, I18n.format("selectWorld.recreate"), true, false));
		out.add(new Action(ID_DELETE, I18n.format("selectWorld.delete"), true, false));
		out.add(new Action(ID_PLAY, "Play", true, true));
	}

	protected void openOther() {
		this.mc.displayGuiScreen(new GuiMultiplayer(this.prevScreen));
	}

	// ------------------------------------------------------------------ what the buttons do (unchanged)

	protected void onNew() {
		this.mc.displayGuiScreen(new GuiScreenCreateWorldSelection(this));
	}

	protected void onPrimary(int i) {
		joinWorld(this.worlds.get(i));
	}

	protected void onAction(int id, int i) throws IOException {
		if (i < 0 || i >= this.worlds.size()) return;
		WorldSummary w = this.worlds.get(i);
		switch (id) {
		case ID_PLAY: joinWorld(w); break;
		case ID_EDIT: this.mc.displayGuiScreen(new GuiWorldEdit(this, w.getFileName())); break;
		case ID_RECREATE: recreateWorld(w); break;
		case ID_DELETE: deleteWorld(w); break;
		}
	}

	private void joinWorld(final WorldSummary w) {
		if (w.askToOpenWorld()) {
			this.mc.displayGuiScreen(new GuiYesNo(new GuiYesNoCallback() {
				public void confirmClicked(boolean result, int id) {
					if (result) {
						loadWorld(w);
					} else {
						GuiWorldSelection.this.mc.displayGuiScreen(GuiWorldSelection.this);
					}
				}
			}, I18n.format("selectWorld.versionQuestion"), I18n.format("selectWorld.versionWarning", w.getVersionName()),
					I18n.format("selectWorld.versionJoinButton"), I18n.format("gui.cancel"), 0));
		} else {
			loadWorld(w);
		}
	}

	private void loadWorld(WorldSummary w) {
		this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		if (this.mc.getSaveLoader().canLoadWorld(w.getFileName())) {
			this.mc.launchIntegratedServer(w.getFileName(), w.getDisplayName(), (WorldSettings) null);
		}
	}

	private void deleteWorld(final WorldSummary w) {
		this.mc.displayGuiScreen(new GuiYesNo(new GuiYesNoCallback() {
			public void confirmClicked(boolean result, int id) {
				if (result) {
					GuiWorldSelection.this.mc.displayGuiScreen(new GuiScreenWorking());
					ISaveFormat isaveformat = GuiWorldSelection.this.mc.getSaveLoader();
					isaveformat.flushCache();
					isaveformat.deleteWorldDirectory(w.getFileName());
					GuiWorldSelection.this.selected = -1;
					loadWorlds();
				}
				GuiWorldSelection.this.mc.displayGuiScreen(GuiWorldSelection.this);
			}
		}, I18n.format("selectWorld.deleteQuestion"), "'" + w.getDisplayName() + "' " + I18n.format("selectWorld.deleteWarning"),
				I18n.format("selectWorld.deleteButton"), I18n.format("gui.cancel"), 0));
	}

	private void recreateWorld(WorldSummary w) {
		this.mc.displayGuiScreen(new GuiScreenWorking());
		GuiCreateWorld guicreateworld = new GuiCreateWorld(this);
		ISaveHandler isavehandler = this.mc.getSaveLoader().getSaveLoader(w.getFileName(), false);
		WorldInfo worldinfo = isavehandler.loadWorldInfo();
		isavehandler.flush();
		if (worldinfo != null) {
			guicreateworld.recreateFromExistingWorld(worldinfo);
			this.mc.displayGuiScreen(guicreateworld);
		} else {
			this.mc.displayGuiScreen(this);
		}
	}

	public void onGuiClosed() {
		super.onGuiClosed();
		// the icons are made again when this screen shows (it does after Edit, Delete and the rest)
		for (int i = 0; i < this.iconTried.size(); i++) {
			if (this.icons.get(i) != null) {
				this.mc.getTextureManager().deleteTexture(this.icons.get(i));
				this.icons.set(i, null);
			}
			this.iconTried.set(i, Boolean.FALSE);
		}
		this.loaded = false; // a world may have been added, changed or deleted: read the list again
	}

	// ------------------------------------------------------------------ kept for the old list classes

	/** (The old world list called these; the List look doesn't use it.) */
	public void setVersionTooltip(String p_184861_1_) {
	}

	public void selectWorld(@Nullable GuiListWorldSelectionEntry entry) {
	}
}
