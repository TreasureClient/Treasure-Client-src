package net.treasureclient.ui;

import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelSummary;
import net.treasureclient.compat.V;
import net.treasureclient.core.Theme;
import net.treasureclient.mixin.WorldEntryAccessor;

/**
 * Singleplayer. The list is Treasure Client's, but everything that touches a world (play, edit,
 * re-create, delete) is done by Minecraft's own world entry, so its version warnings, backups and
 * "are you sure" questions all still show. Those screens come back here by themselves.
 */
public class WorldsScreen extends TCListScreen {
    private static final Identifier NO_ICON = Identifier.withDefaultNamespace("textures/misc/unknown_server.png");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT);
    private static int sortMode;

    private final List<LevelSummary> worlds = new ArrayList<>();
    private final List<WorldSelectionList.WorldListEntry> entries = new ArrayList<>();
    private CompletableFuture<List<LevelSummary>> loading;
    private boolean loadedOnce;
    private String error;
    /** World folder sizes (only worked out for the world you pick). */
    private final Map<String, CompletableFuture<Long>> sizes = new HashMap<>();

    public WorldsScreen(Screen parent) {
        super(Component.translatable("selectWorld.title"), parent);
    }

    // ------------------------------------------------------------------ loading
    /** Every time this screen shows (also after Edit, Delete and the rest): read the worlds again. */
    @Override
    public void added() {
        super.added();
        error = null;
        sizes.clear();
        try {
            var source = minecraft.getLevelSource();
            loading = source.loadLevelSummaries(source.findLevelCandidates());
        } catch (Exception e) {
            failed(e);
        }
    }

    private void failed(Throwable e) {
        System.err.println("[Treasure Client] couldn't load the world list: " + e);
        loading = null;
        loadedOnce = true;
        error = "Your worlds couldn't be read. Try \"Minecraft's own list\" below.";
        fill(List.of());
    }

    @Override
    public void tick() {
        super.tick();
        if (loading == null || !loading.isDone()) return;
        CompletableFuture<List<LevelSummary>> f = loading;
        loading = null;
        try {
            fill(f.join());
            loadedOnce = true;
        } catch (RuntimeException e) {
            failed(e);
        }
    }

    private void fill(List<LevelSummary> list) {
        String picked = selected >= 0 && selected < worlds.size() ? worlds.get(selected).getLevelId() : null;
        for (WorldSelectionList.WorldListEntry e : entries) e.close();
        entries.clear();
        worlds.clear();
        worlds.addAll(list);
        selected = -1;
        if (!worlds.isEmpty()) {
            // Minecraft's list is never shown: it's only there because its entries need one to work
            WorldSelectionList vanilla = new WorldSelectionList.Builder(minecraft, this).width(Math.max(200, width)).height(Math.max(100, height)).build();
            for (WorldSelectionList.Entry e : vanilla.children()) e.close();
            for (int i = 0; i < worlds.size(); i++) {
                entries.add(vanilla.new WorldListEntry(vanilla, worlds.get(i)));
                if (worlds.get(i).getLevelId().equals(picked)) selected = i;
            }
        }
        refresh();
        if (selected >= 0) select(selected);
    }

    @Override
    public void removed() {
        super.removed();
        // the entries stay usable (the open question screens call them); only their pictures go
        for (WorldSelectionList.WorldListEntry e : entries) e.close();
    }

    // ------------------------------------------------------------------ the list
    @Override
    protected boolean singleplayer() {
        return true;
    }

    @Override
    protected int count() {
        return worlds.size();
    }

    @Override
    protected String name(int i) {
        String s = worlds.get(i).getLevelName();
        return s == null || s.isBlank() ? worlds.get(i).getLevelId() : s;
    }

    /** A world Minecraft couldn't read has no settings: it only has a message saying what's wrong. */
    private static boolean broken(LevelSummary w) {
        return w.getSettings() == null;
    }

    private static String mode(LevelSummary w) {
        if (broken(w)) return "";
        if (w.isHardcore()) return Component.translatable("gameMode.hardcore").getString();
        return w.getGameMode().getShortDisplayName().getString();
    }

    @Override
    protected String details(int i) {
        LevelSummary w = worlds.get(i);
        if (broken(w) || !w.primaryActionActive()) return w.getInfo().getString();
        String v = w.getWorldVersionName().getString();
        if (w.shouldBackup()) v = (w.isDowngrade() ? "§c" : "§6") + v + "§r";
        return (w.hasCommands() ? "Cheats · " : "") + v + (w.isExperimental() ? " · Experimental" : "");
    }

    @Override
    protected String tag(int i) {
        return mode(worlds.get(i));
    }

    @Override
    protected int tagColor(int i) {
        LevelSummary w = worlds.get(i);
        if (broken(w) || w.isHardcore()) return 0xFFFF7B6B;
        return switch (w.getGameMode()) {
            case CREATIVE -> 0xFF8FD3FF;
            case ADVENTURE -> 0xFFE8C14A;
            case SPECTATOR -> 0xFFB9B4E8;
            default -> 0xFFB8D8A8;
        };
    }

    @Override
    protected String right(int i) {
        long t = worlds.get(i).getLastPlayed();
        if (t <= 0) return "";
        LocalDate day = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate();
        long days = ChronoUnit.DAYS.between(day, LocalDate.now());
        return days == 0 ? "Today" : days == 1 ? "Yesterday" : days > 1 && days < 7 ? days + " days ago" : DATE.format(day);
    }

    @Override
    protected void drawIcon(int i, float x, float y, float size, float alpha) {
        FaviconTexture t = i < entries.size() ? ((WorldEntryAccessor) (Object) entries.get(i)).tc$icon() : null;
        Ui.image(t == null || t.isClosed() ? NO_ICON : t.textureLocation(), x, y, size, size, 64, 64, Theme.alpha(0xFFFFFFFF, alpha));
    }

    @Override
    protected String[] sortNames() {
        return new String[]{"Last played", "Name", "Mode"};
    }

    @Override
    protected int sort() {
        return sortMode;
    }

    @Override
    protected void setSort(int s) {
        sortMode = s;
    }

    @Override
    protected int compare(int sort, int a, int b) {
        int c = sort == 1 ? name(a).compareToIgnoreCase(name(b)) : sort == 2 ? mode(worlds.get(a)).compareToIgnoreCase(mode(worlds.get(b))) : 0;
        return c != 0 ? c : Long.compare(worlds.get(b).getLastPlayed(), worlds.get(a).getLastPlayed());
    }

    @Override
    protected String selectedInfo(int i) {
        LevelSummary w = worlds.get(i);
        StringBuilder sb = new StringBuilder(w.getLevelId());
        if (w.getLastPlayed() > 0) sb.append(" · ").append(DATE_TIME.format(Instant.ofEpochMilli(w.getLastPlayed()).atZone(ZoneId.systemDefault())));
        long size = sizes.computeIfAbsent(w.getLevelId(), id -> {
            Path dir = minecraft.getLevelSource().getBaseDir().resolve(id);
            return CompletableFuture.supplyAsync(() -> folderSize(dir));
        }).getNow(0L);
        if (size > 0) sb.append(" · ").append(size(size));
        return sb.toString();
    }

    private static long folderSize(Path dir) {
        long[] sum = {0};
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    sum[0] += a.size();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path f, java.io.IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (java.io.IOException | RuntimeException e) {
            return 0;
        }
        return sum[0];
    }

    private static String size(long b) {
        if (b < 1L << 20) return Math.max(1, b >> 10) + " KB";
        boolean gb = b >= 1L << 30;
        return String.format(java.util.Locale.ROOT, "%.1f %s", b / (double) (gb ? 1L << 30 : 1L << 20), gb ? "GB" : "MB");
    }

    @Override
    protected String emptyText() {
        if (error != null) return error;
        return loadedOnce ? "No worlds yet. Press \"" + newLabel() + "\" to make one." : "Loading your worlds...";
    }

    // ------------------------------------------------------------------ the buttons
    @Override
    protected String newLabel() {
        return "+ New world";
    }

    @Override
    protected void onNew() {
        CreateWorldScreen.openFresh(minecraft, () -> V.open(this));
    }

    @Override
    protected List<Action> actions(int i) {
        LevelSummary w = i >= 0 && i < entries.size() ? worlds.get(i) : null;
        return List.of(
            new Action("Edit", w != null && w.canEdit(), false, () -> entries.get(i).editWorld()),
            new Action("Re-create", w != null && w.canRecreate(), false, () -> entries.get(i).recreateWorld()),
            new Action("Delete", w != null && w.canDelete(), false, () -> entries.get(i).deleteWorld()),
            new Action("Play", w != null && w.primaryActionActive(), true, () -> onPrimary(i)));
    }

    @Override
    protected void onPrimary(int i) {
        if (i >= 0 && i < entries.size() && worlds.get(i).primaryActionActive()) entries.get(i).joinWorld();
    }

    @Override
    protected void openOther() {
        V.open(new ServersScreen(parent));
    }

    @Override
    protected void openOriginal() {
        TitleScreenTC.originalLists = true;
        V.open(new SelectWorldScreen(parent));
    }
}
