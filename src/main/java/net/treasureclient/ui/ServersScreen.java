package net.treasureclient.ui;

import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.LanServer;
import net.minecraft.client.server.LanServerDetection;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.treasureclient.compat.V;
import net.treasureclient.core.Theme;

/**
 * Multiplayer: your saved servers (the same servers.dat as Minecraft's own list), then worlds open to
 * LAN. Pinging, joining and the add / edit / direct screens are Minecraft's own.
 */
public class ServersScreen extends TCListScreen {
    private static final Identifier NO_ICON = Identifier.withDefaultNamespace("textures/misc/unknown_server.png");
    private static final AtomicInteger THREADS = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(5, r -> {
        Thread t = new Thread(r, "Treasure Client Server Pinger #" + THREADS.incrementAndGet());
        t.setDaemon(true);
        return t;
    });
    private static int sortMode;

    private final ServerStatusPinger pinger = new ServerStatusPinger();
    /**
     * The saved servers, or null while another screen is open. Read again every time this screen
     * shows, so a late answer to an old ping can never change (or save over) the new list.
     */
    private volatile ServerList saved;
    private final List<ServerData> lan = new ArrayList<>();
    private LanServerDetection.LanServerList lanList;
    private LanServerDetection.LanServerDetector lanDetector;
    /** One picture per address, and the bytes it was made from. */
    private final Map<String, FaviconTexture> icons = new HashMap<>();
    private final Map<String, byte[]> iconBytes = new HashMap<>();
    private int pingOrder;
    private ServerData editing;

    public ServersScreen(Screen parent) {
        super(Component.translatable("multiplayer.title"), parent);
    }

    /** Why this account can't play online (Microsoft's family settings or a ban), or null if it can. */
    public static String blocked() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.allowsMultiplayer()) return null;
        if (mc.isNameBanned()) return Component.translatable("title.multiplayer.disabled.banned.name").getString();
        var ban = mc.multiplayerBan();
        return Component.translatable(ban == null ? "title.multiplayer.disabled"
            : ban.expires() != null ? "title.multiplayer.disabled.banned.temporary" : "title.multiplayer.disabled.banned.permanent").getString();
    }

    // ------------------------------------------------------------------ loading and pinging
    @Override
    public void added() {
        super.added();
        lan.clear();
        load();
        if (blocked() != null) return;
        lanList = new LanServerDetection.LanServerList();
        try {
            lanDetector = new LanServerDetection.LanServerDetector(lanList);
            lanDetector.start();
        } catch (Exception e) {
            lanDetector = null; // no network to search: just the saved servers
        }
    }

    private static ServerList fromDisk() {
        ServerList l = new ServerList(Minecraft.getInstance());
        l.load();
        return l;
    }

    private void load() {
        ServerList l = fromDisk();
        saved = l;
        if (blocked() == null) for (int i = 0; i < l.size(); i++) ping(l, l.get(i));
        refresh();
        if (selected >= 0) select(selected);
    }

    private void ping(ServerList from, ServerData s) {
        s.setState(ServerData.State.PINGING);
        s.motd = CommonComponents.EMPTY;
        s.status = CommonComponents.EMPTY;
        POOL.submit(() -> {
            if (from != saved) return; // refreshed or closed while this one was waiting its turn
            try {
                pinger.pingServer(s, () -> minecraft.execute(() -> {
                    if (from == saved) from.save(); // the server sent a new picture
                }), () -> s.setState(s.protocol == SharedConstants.getCurrentVersion().protocolVersion()
                    ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE),
                    EventLoopGroupHolder.remote(minecraft.options.useNativeTransport()));
            } catch (UnknownHostException e) {
                s.setState(ServerData.State.UNREACHABLE);
                s.motd = Component.translatable("multiplayer.status.cannot_resolve");
            } catch (Exception e) {
                s.setState(ServerData.State.UNREACHABLE);
                s.motd = Component.translatable("multiplayer.status.cannot_connect");
            }
        });
    }

    @Override
    public void tick() {
        super.tick();
        pinger.tick();
        List<LanServer> found = lanList == null ? null : lanList.takeDirtyServers();
        if (found != null) {
            lan.clear();
            for (LanServer l : found) lan.add(new ServerData(l.getMotd(), l.getAddress(), ServerData.Type.LAN));
            refresh();
        }
        if (sortMode == 2) { // sorted by ping: put the rows in order as the answers come in
            int h = 1;
            for (int i = 0; i < count(); i++) h = h * 31 + Long.hashCode(pingKey(i));
            if (h != pingOrder) {
                pingOrder = h;
                refresh();
            }
        }
    }

    @Override
    public void removed() {
        super.removed();
        if (lanDetector != null) lanDetector.interrupt();
        lanDetector = null;
        lanList = null;
        saved = null;
        pinger.removeAll();
        for (FaviconTexture t : icons.values()) t.close();
        icons.clear();
        iconBytes.clear();
    }

    // ------------------------------------------------------------------ the list
    @Override
    protected boolean singleplayer() {
        return false;
    }

    private int savedCount() {
        ServerList l = saved;
        return l == null ? 0 : l.size();
    }

    @Override
    protected int count() {
        return blocked() != null ? 0 : savedCount() + lan.size();
    }

    private boolean isLan(int i) {
        return i >= savedCount();
    }

    private ServerData server(int i) {
        return isLan(i) ? lan.get(i - savedCount()) : saved.get(i);
    }

    @Override
    protected String name(int i) {
        String n = server(i).name;
        return n == null || n.isBlank() ? Component.translatable("selectServer.defaultName").getString() : n;
    }

    private String address(int i) {
        if (isLan(i) && minecraft.options.hideServerAddress) return Component.translatable("selectServer.hiddenAddress").getString();
        return server(i).ip;
    }

    @Override
    protected String details(int i) {
        if (isLan(i)) return Component.translatable("lanServer.title").getString() + " · " + address(i);
        Component c = server(i).motd;
        String motd = c == null ? "" : c.getString();
        for (String line : motd.split("\n")) if (!line.isBlank()) return line.trim();
        return address(i);
    }

    private static String version(ServerData s) {
        Component c = s.version;
        return c == null ? "" : c.getString();
    }

    @Override
    protected String tag(int i) {
        if (isLan(i)) return "LAN";
        ServerData s = server(i);
        if (s.state() == ServerData.State.INCOMPATIBLE) return version(s);
        var players = s.players;
        return s.state() != ServerData.State.SUCCESSFUL || players == null ? null : players.online() + " / " + players.max();
    }

    @Override
    protected int tagColor(int i) {
        return isLan(i) ? 0xFFB8D8A8 : server(i).state() == ServerData.State.INCOMPATIBLE ? 0xFFFF7B6B : 0xFFB8B8C0;
    }

    @Override
    protected String right(int i) {
        if (isLan(i)) return "";
        ServerData s = server(i);
        return switch (s.state()) {
            case SUCCESSFUL -> s.ping + " ms";
            case INCOMPATIBLE -> "Other version";
            case UNREACHABLE -> "No connection";
            default -> "Pinging...";
        };
    }

    @Override
    protected String rowTip(int i) {
        if (isLan(i)) return null;
        List<Component> players = server(i).playerList;
        if (players == null || players.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (int n = 0; n < players.size() && n < 20; n++) sb.append(n == 0 ? "" : "\n").append(players.get(n).getString());
        return sb.toString();
    }

    @Override
    protected void drawIcon(int i, float x, float y, float size, float alpha) {
        ServerData s = server(i);
        byte[] b = s.getIconBytes();
        Identifier tex = NO_ICON;
        if (b != null) {
            FaviconTexture t = icons.computeIfAbsent(s.ip, ip -> FaviconTexture.forServer(minecraft.getTextureManager(), ip));
            if (!Arrays.equals(b, iconBytes.get(s.ip))) {
                iconBytes.put(s.ip, b);
                try {
                    t.upload(NativeImage.read(b));
                } catch (Throwable e) {
                    t.clear(); // not a usable picture: the grey one shows
                }
            }
            tex = t.textureLocation();
        }
        Ui.image(tex, x, y, size, size, 64, 64, Theme.alpha(0xFFFFFFFF, alpha));
    }

    @Override
    protected float rightIconW() {
        return 22;
    }

    /** Five signal bars: more and greener = faster; they run while pinging; red when it can't be joined. */
    @Override
    protected void drawRightIcon(int i, float x, float cy, float alpha) {
        ServerData s = server(i);
        int lit, color = 0xFF7FD38A;
        boolean pinging = false;
        switch (isLan(i) ? ServerData.State.SUCCESSFUL : s.state()) {
            case SUCCESSFUL -> {
                long p = isLan(i) ? 0 : s.ping;
                lit = p < 150 ? 5 : p < 300 ? 4 : p < 600 ? 3 : p < 1000 ? 2 : 1;
                if (lit < 4) color = lit == 3 ? 0xFFE8C14A : 0xFFFF7B6B;
            }
            case INCOMPATIBLE, UNREACHABLE -> {
                lit = 1;
                color = 0xFFFF7B6B;
            }
            default -> {
                pinging = true;
                lit = (int) ((System.currentTimeMillis() / 130 + i * 2L) % 5);
                color = Theme.INK;
            }
        }
        for (int b = 0; b < 5; b++) {
            float h = 5 + b * 2.6f;
            boolean on = pinging ? b == lit : b < lit;
            Ui.rect(x + b * 4.5f, cy + 8 - h, 3, h, Theme.alpha(on ? color : 0x2EECEBE6, alpha));
        }
    }

    @Override
    protected String[] sortNames() {
        return new String[]{"Your order", "Name", "Ping"};
    }

    @Override
    protected int sort() {
        return sortMode;
    }

    @Override
    protected void setSort(int s) {
        sortMode = s;
    }

    private long pingKey(int i) {
        ServerData s = server(i);
        return !isLan(i) && s.state() == ServerData.State.SUCCESSFUL ? s.ping : Long.MAX_VALUE;
    }

    /** The ping of every row as it was when the sort started (they change while the list is being sorted). */
    private long[] pings = {};

    @Override
    protected void refresh() {
        pings = new long[count()];
        for (int i = 0; i < pings.length; i++) pings[i] = pingKey(i);
        super.refresh();
    }

    @Override
    protected int compare(int sort, int a, int b) {
        if (isLan(a) != isLan(b)) return isLan(a) ? 1 : -1; // LAN worlds stay at the end
        return sort == 1 ? name(a).compareToIgnoreCase(name(b)) : sort == 2 ? Long.compare(pings[a], pings[b]) : Integer.compare(a, b);
    }

    @Override
    protected String selectedInfo(int i) {
        ServerData s = server(i);
        String r = address(i);
        if (isLan(i)) return r;
        if (s.state() == ServerData.State.INCOMPATIBLE) return r + " · §c" + version(s);
        return s.state() == ServerData.State.SUCCESSFUL ? r + " · " + s.ping + " ms" : r;
    }

    @Override
    protected String emptyText() {
        String why = blocked();
        return why != null ? why : "No servers yet. Press \"" + newLabel() + "\" to add one, or Direct to join once.";
    }

    // ------------------------------------------------------------------ the buttons
    @Override
    protected String newLabel() {
        return "+ Add server";
    }

    private static ServerData blank() {
        return new ServerData(Component.translatable("selectServer.defaultName").getString(), "", ServerData.Type.OTHER);
    }

    @Override
    protected void onNew() {
        if (blocked() != null) return;
        editing = blank();
        V.open(new ManageServerScreen(this, Component.translatable("manageServer.add.title"), ok -> {
            if (ok) {
                ServerList l = fromDisk();
                ServerData hidden = l.unhide(editing.ip);
                if (hidden != null) hidden.copyNameIconFrom(editing);
                else l.add(editing, false);
                l.save();
                selected = l.size() - 1; // pick the one just added
            }
            V.open(this);
        }, editing));
    }

    private void edit(int i) {
        ServerData old = server(i);
        editing = new ServerData(old.name, old.ip, ServerData.Type.OTHER);
        editing.copyFrom(old);
        V.open(new ManageServerScreen(this, Component.translatable("manageServer.edit.title"), ok -> {
            ServerList l = fromDisk();
            if (ok && i < l.size()) {
                ServerData s = l.get(i);
                s.name = editing.name;
                s.ip = editing.ip;
                s.copyFrom(editing);
                l.save();
            }
            V.open(this);
        }, editing));
    }

    private void delete(int i) {
        ServerData s = server(i);
        V.open(new ConfirmScreen(ok -> {
            ServerList l = fromDisk();
            if (ok && i < l.size() && l.get(i).ip.equals(s.ip)) {
                l.remove(l.get(i));
                l.save();
                selected = -1;
            }
            V.open(this);
        }, Component.translatable("selectServer.deleteQuestion"), Component.translatable("selectServer.deleteWarning", s.name),
            Component.translatable("selectServer.deleteButton"), CommonComponents.GUI_CANCEL));
    }

    private void direct() {
        editing = blank();
        editing.ip = minecraft.options.lastMpIp;
        V.open(new DirectJoinServerScreen(this, ok -> {
            if (!ok) {
                V.open(this);
                return;
            }
            ServerList l = fromDisk();
            ServerData known = l.get(editing.ip);
            if (known == null) {
                l.add(editing, true); // remembered, but not shown in the list (like Minecraft does)
                l.save();
            }
            join(known != null ? known : editing);
        }, editing));
    }

    private void join(ServerData s) {
        ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(s.ip), s, false, null);
    }

    @Override
    protected List<Action> actions(int i) {
        boolean ok = blocked() == null, pick = ok && i >= 0 && i < count(), mine = pick && !isLan(i);
        return List.of(
            new Action("Edit", mine, false, () -> edit(i)),
            new Action("Delete", mine, false, () -> delete(i)),
            new Action("Direct", ok, false, this::direct),
            new Action("Refresh", ok, false, this::again),
            new Action("Join", pick, true, () -> onPrimary(i)));
    }

    /** Asks every server again. */
    private void again() {
        saved = null;
        pinger.removeAll();
        load();
    }

    @Override
    protected void onPrimary(int i) {
        if (blocked() == null && i >= 0 && i < count()) join(server(i));
    }

    @Override
    protected boolean onKey(KeyEvent e) {
        if (blocked() != null) return false;
        if (e.key() == InputConstants.KEY_F5) {
            again();
            return true;
        }
        // Shift + Up/Down moves the picked server (only in "Your order" with no search)
        if (e.hasShiftDown() && (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN)) {
            int j = selected + (e.key() == InputConstants.KEY_UP ? -1 : 1), n = savedCount();
            if (sortMode == 0 && search.isBlank() && selected >= 0 && selected < n && j >= 0 && j < n) {
                saved.swap(selected, j);
                saved.save();
                refresh();
                select(j);
            }
            return true;
        }
        return false;
    }

    @Override
    protected void openOther() {
        V.open(new WorldsScreen(parent));
    }

    @Override
    protected void openOriginal() {
        TitleScreenTC.originalLists = true;
        V.open(new JoinMultiplayerScreen(parent));
    }
}
