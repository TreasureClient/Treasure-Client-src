package net.minecraft.client.gui;

import java.io.IOException;
import java.util.List;

import net.lax1dude.eaglercraft.EagRuntime;
import net.lax1dude.eaglercraft.Keyboard;
import net.lax1dude.eaglercraft.cookie.ServerCookieDataStore;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Multiplayer: your servers. Treasure Client 1.6 draws it in the shared List look ({@link GuiTCList});
 * what each button does is the same as before (Join, Add, Direct, Edit, Delete, Refresh, and
 * Shift + Up/Down to move a server in your list).
 */
public class GuiMultiplayer extends GuiTCList {
	private static final Logger LOGGER = LogManager.getLogger();
	private static final ResourceLocation UNKNOWN_SERVER = new ResourceLocation("textures/misc/unknown_server.png");
	private static final int ID_JOIN = 100, ID_EDIT = 101, ID_DIRECT = 102, ID_REFRESH = 103, ID_DELETE = 104;

	private final GuiScreen parentScreen;
	private ServerList savedServerList;
	private boolean deletingServer;
	private boolean addingServer;
	private boolean editingServer;
	private boolean directConnect;
	private ServerData selectedServer;
	private boolean initialized;

	private static long lastRefreshCommit = 0l;

	public GuiMultiplayer(GuiScreen parentScreen) {
		super(parentScreen);
		this.parentScreen = parentScreen;
	}

	public void initGui() {
		if (!this.initialized) {
			this.initialized = true;
			this.savedServerList = ServerList.getServerList();
			this.savedServerList.loadServerList();
		}
		super.initGui();
	}

	public void updateScreen() {
		super.updateScreen();
		// The old list rows marked each server as "being pinged" when they were drawn; this screen
		// doesn't use those rows, so do it here, or every server stays on "Pinging..." forever.
		for (int i = 0, n = count(); i < n; i++) {
			ServerData s = server(i);
			if (!s.pinged) {
				s.pinged = true;
				s.pingToServer = -2L;
				s.serverMOTD = "";
				s.populationInfo = "";
			}
		}
		this.savedServerList.updateServerPing();
	}

	// ------------------------------------------------------------------ the list

	private ServerData server(int i) {
		return this.savedServerList.getServerData(i);
	}

	protected boolean singleplayer() {
		return false;
	}

	protected int count() {
		return this.savedServerList == null ? 0 : this.savedServerList.countServers();
	}

	protected String name(int i) {
		String n = server(i).serverName;
		return n == null || n.trim().isEmpty() ? I18n.format("selectServer.defaultName") : n;
	}

	private String address(ServerData s) {
		return s.hideAddress ? I18n.format("selectServer.hiddenAddress") : s.serverIP;
	}

	private static boolean wrongVersion(ServerData s) {
		return s.version != 340;
	}

	protected String details(int i) {
		ServerData s = server(i);
		String motd = s.serverMOTD == null ? "" : s.serverMOTD.trim();
		if (!motd.isEmpty()) {
			int nl = motd.indexOf('\n');
			String first = (nl >= 0 ? motd.substring(0, nl) : motd).trim();
			if (!first.isEmpty()) return first;
		}
		return address(s);
	}

	protected String tag(int i) {
		ServerData s = server(i);
		if (wrongVersion(s)) return s.gameVersion;
		return s.populationInfo == null || s.populationInfo.isEmpty() ? null : s.populationInfo;
	}

	protected int tagColor(int i) {
		return wrongVersion(server(i)) ? 0xFFFF7B6B : 0xFFB8B8C0;
	}

	protected String right(int i) {
		ServerData s = server(i);
		if (wrongVersion(s)) {
			return I18n.format(s.version > 340 ? "multiplayer.status.client_out_of_date" : "multiplayer.status.server_out_of_date");
		}
		if (!s.pinged || s.pingToServer == -2L) return I18n.format("multiplayer.status.pinging");
		if (s.pingToServer < 0L) return I18n.format("multiplayer.status.no_connection");
		return s.pingToServer + " ms";
	}

	protected String rowTooltip(int i) {
		ServerData s = server(i);
		return s.playerList;
	}

	protected void drawIcon(int i, int x, int y, int size) {
		ServerData s = server(i);
		this.mc.getTextureManager().bindTexture(s.iconTextureObject != null ? s.iconResourceLocation : UNKNOWN_SERVER);
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.enableBlend();
		Gui.drawModalRectWithCustomSizedTexture(x, y, 0.0F, 0.0F, size, size, (float) size, (float) size);
		GlStateManager.disableBlend();
	}

	protected int rightIconW() {
		return 10;
	}

	/** The usual signal bars (green = fast, red cross = no connection), animated while pinging. */
	protected void drawRightIcon(int i, int x, int y) {
		ServerData s = server(i);
		int k = 0, l;
		if (wrongVersion(s)) {
			l = 5;
		} else if (s.pinged && s.pingToServer != -2L) {
			long p = s.pingToServer;
			l = p < 0L ? 5 : p < 150L ? 0 : p < 300L ? 1 : p < 600L ? 2 : p < 1000L ? 3 : 4;
		} else {
			k = 1;
			l = (int) (EagRuntime.steadyTimeMillis() / 100L + (long) (i * 2) & 7L);
			if (l > 4) l = 8 - l;
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		this.mc.getTextureManager().bindTexture(Gui.ICONS);
		Gui.drawModalRectWithCustomSizedTexture(x, y, (float) (k * 10), (float) (176 + l * 8), 10, 8, 256.0F, 256.0F);
	}

	protected String[] sortNames() {
		return new String[] { "Your order", "Name", "Ping" };
	}

	private static long pingKey(ServerData s) {
		if (wrongVersion(s) || !s.pinged || s.pingToServer < 0L) return Long.MAX_VALUE;
		return s.pingToServer;
	}

	protected int compare(int sort, int a, int b) {
		switch (sort) {
		case 1: return name(a).compareToIgnoreCase(name(b));
		case 2: return Long.compare(pingKey(server(a)), pingKey(server(b)));
		default: return Integer.compare(a, b);
		}
	}

	protected String selectedInfo(int i) {
		ServerData s = server(i);
		String r = address(s);
		if (wrongVersion(s)) return r + " \u00B7 \u00A7c" + s.gameVersion;
		if (s.pinged && s.pingToServer >= 0L) r += " \u00B7 " + s.pingToServer + " ms";
		return r;
	}

	protected String emptyText() {
		return "No servers yet. Press \"" + newLabel() + "\" to add one, or Direct to join once.";
	}

	protected String newLabel() {
		return "+ Add server";
	}

	protected void addActions(List<Action> out) {
		out.add(new Action(ID_EDIT, I18n.format("selectServer.edit"), true, false));
		out.add(new Action(ID_DIRECT, I18n.format("selectServer.direct"), false, false));
		out.add(new Action(ID_REFRESH, I18n.format("selectServer.refresh"), false, false));
		out.add(new Action(ID_DELETE, I18n.format("selectServer.delete"), true, false));
		out.add(new Action(ID_JOIN, "Join", true, true));
	}

	protected void openOther() {
		this.mc.displayGuiScreen(new net.lax1dude.eaglercraft.sp.gui.GuiScreenIntegratedServerStartup(this.parentScreen));
	}

	// ------------------------------------------------------------------ what the buttons do (unchanged)

	protected void onNew() {
		this.addingServer = true;
		this.selectedServer = new ServerData(I18n.format("selectServer.defaultName"), "", false);
		this.mc.displayGuiScreen(new GuiScreenAddServer(this, this.selectedServer));
	}

	protected void onPrimary(int i) {
		if (i >= 0 && i < count()) connectToServer(server(i));
	}

	protected void onAction(int id, int i) throws IOException {
		switch (id) {
		case ID_JOIN:
			onPrimary(i);
			break;
		case ID_DIRECT:
			this.directConnect = true;
			this.selectedServer = new ServerData(I18n.format("selectServer.defaultName"), "", false);
			this.mc.displayGuiScreen(new GuiScreenServerList(this, this.selectedServer));
			break;
		case ID_REFRESH: {
			long millis = EagRuntime.steadyTimeMillis();
			if (millis - lastRefreshCommit > 700l) {
				lastRefreshCommit = millis;
				this.refreshServerList();
			}
			break;
		}
		case ID_EDIT:
			if (i >= 0 && i < count()) {
				this.editingServer = true;
				ServerData serverdata = server(i);
				this.selectedServer = new ServerData(serverdata.serverName, serverdata.serverIP, false);
				this.selectedServer.copyFrom(serverdata);
				this.mc.displayGuiScreen(new GuiScreenAddServer(this, this.selectedServer));
			}
			break;
		case ID_DELETE:
			if (i >= 0 && i < count()) {
				String s4 = server(i).serverName;
				if (s4 != null) {
					this.deletingServer = true;
					this.mc.displayGuiScreen(new GuiYesNo(this, I18n.format("selectServer.deleteQuestion"),
							"'" + s4 + "' " + I18n.format("selectServer.deleteWarning"),
							I18n.format("selectServer.deleteButton"), I18n.format("gui.cancel"), i));
				}
			}
			break;
		}
	}

	private void refreshServerList() {
		this.mc.displayGuiScreen(new GuiMultiplayer(this.parentScreen));
	}

	public void confirmClicked(boolean result, int id) {
		int sel = this.selected;
		if (this.deletingServer) {
			this.deletingServer = false;
			if (result && sel >= 0 && sel < count()) {
				this.savedServerList.removeServerData(sel);
				this.savedServerList.saveServerList();
				this.selected = -1;
			}
			this.mc.displayGuiScreen(this);
		} else if (this.directConnect) {
			this.directConnect = false;
			if (result) {
				this.connectToServer(this.selectedServer);
			} else {
				this.mc.displayGuiScreen(this);
			}
		} else if (this.addingServer) {
			this.addingServer = false;
			if (result) {
				if (!this.selectedServer.enableCookies) {
					ServerCookieDataStore.clearCookie(this.selectedServer.serverIP);
				}
				this.savedServerList.addServerData(this.selectedServer);
				this.savedServerList.saveServerList();
				this.selected = this.savedServerList.countServers() - 1; // pick the one just added
			}
			this.mc.displayGuiScreen(this);
		} else if (this.editingServer) {
			this.editingServer = false;
			if (result && sel >= 0 && sel < count()) {
				ServerData serverdata = server(sel);
				serverdata.serverName = this.selectedServer.serverName;
				serverdata.serverIP = this.selectedServer.serverIP;
				if (serverdata.enableCookies && !this.selectedServer.enableCookies) {
					ServerCookieDataStore.clearCookie(this.selectedServer.serverIP);
				}
				serverdata.copyFrom(this.selectedServer);
				this.savedServerList.saveServerList();
			}
			this.mc.displayGuiScreen(this);
		}
	}

	protected boolean onKey(char c, int key) throws IOException {
		if (key == Keyboard.KEY_F5) {
			this.refreshServerList();
			return true;
		}
		// Shift + Up/Down moves the picked server in your list (only in "Your order" with no search)
		if (GuiScreen.isShiftKeyDown() && (key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN)) {
			int i = this.selected;
			boolean plain = this.sortMode == 0 && this.search.getText().trim().isEmpty();
			if (plain && i >= 0) {
				int j = key == Keyboard.KEY_UP ? i - 1 : i + 1;
				if (j >= 0 && j < count()) {
					this.savedServerList.swapServers(i, j);
					this.savedServerList.saveServerList();
					refresh();
					select(j);
				}
			}
			return true;
		}
		return false;
	}

	public void connectToSelected() {
		onPrimary(this.selected);
	}

	private void connectToServer(ServerData server) {
		this.mc.displayGuiScreen(new GuiConnecting(this, this.mc, server));
	}

	public void selectServer(int index) {
		select(index);
	}

	public void setHoveringText(String p_146793_1_) {
		this.hover = p_146793_1_;
	}

	public ServerList getServerList() {
		return this.savedServerList;
	}

	// ------------------------------------------------------------------ kept for the old list classes

	public boolean canMoveUp(ServerListEntryNormal p_175392_1_, int p_175392_2_) {
		return p_175392_2_ > 0;
	}

	public boolean canMoveDown(ServerListEntryNormal p_175394_1_, int p_175394_2_) {
		return p_175394_2_ < this.savedServerList.countServers() - 1;
	}

	public void moveServerUp(ServerListEntryNormal p_175391_1_, int p_175391_2_, boolean p_175391_3_) {
		int i = p_175391_3_ ? 0 : p_175391_2_ - 1;
		this.savedServerList.swapServers(p_175391_2_, i);
		if (this.selected == p_175391_2_) this.select(i);
		refresh();
	}

	public void moveServerDown(ServerListEntryNormal p_175393_1_, int p_175393_2_, boolean p_175393_3_) {
		int i = p_175393_3_ ? this.savedServerList.countServers() - 1 : p_175393_2_ + 1;
		this.savedServerList.swapServers(p_175393_2_, i);
		if (this.selected == p_175393_2_) this.select(i);
		refresh();
	}
}
