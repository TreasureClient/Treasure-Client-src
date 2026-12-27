package net.treasureclient.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.treasureclient.compat.Gfx;
import net.treasureclient.compat.TCScreen;
import net.treasureclient.compat.V;
import net.treasureclient.core.Theme;

/**
 * Treasure Client: the list shared by Singleplayer and Multiplayer, drawn exactly like the browser
 * client's (GuiTCList): the same sizes in Minecraft's GUI units, Minecraft's font and the same colours.
 * One panel in the middle of the screen:
 *
 *   top:    back, Singleplayer | Multiplayer, search, sort, "+ New world" / "+ Add server"
 *   middle: one slim row per world or server; it scrolls by whole rows inside the panel
 *   bottom: the one you picked (icon, name, details) and its buttons; the main one (Play / Join) last
 *
 * Keys: up/down pick, Enter plays or joins, start typing (or press /) to search, Esc goes back.
 */
public abstract class TCListScreen extends TCScreen {
    /** A button in the bottom bar. */
    protected record Action(String label, boolean enabled, boolean primary, Runnable run) {}

    private static final int ROW_H = 26, ICON = 20;

    protected final Screen parent;
    protected String search = "";
    /** The picked item, as an index into the screen's own list (-1 = none). */
    protected int selected = -1;
    private final List<Integer> shown = new ArrayList<>();
    /** First shown row (in the filtered, sorted order). */
    private int first;
    private boolean dragBar, searchFocus;
    private long lastClickAt, cursorAt = System.currentTimeMillis();
    private int lastClickItem = -1;
    private int px, py, pw, ph, listTop, listBottom, rowX, rowW, tabX, tabY, tabSpW, tabMpW;
    /** Clickable boxes of the last frame: {x, y, w, h}, the action, and whether it clicks. */
    private final List<Object[]> hits = new ArrayList<>();
    /** Each button's hover fill (0..1) and when it was last drawn, like the browser's buttons. */
    /** Each button's hover fill (0..1) and when it was last drawn (ms; a double, since a float can't hold the clock). */
    private final Map<String, double[]> fills = new HashMap<>();
    private String tip;

    protected TCListScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    // ------------------------------------------------------------------ what each screen gives
    protected abstract boolean singleplayer();

    protected abstract int count();

    protected abstract String name(int i);

    /** The dim line under the name. */
    protected abstract String details(int i);

    /** Dim text on the right of the row (last played, ping). */
    protected abstract String right(int i);

    /** A small label left of the right text (game mode, players), or null. */
    protected abstract String tag(int i);

    protected abstract int tagColor(int i);

    protected abstract void drawIcon(int i, float x, float y, float size, float alpha);

    /** Room for something small at the far right of a row (the ping bars), in GUI units. */
    protected int rightIconW() {
        return 0;
    }

    /** Draws it with its top left corner at x, y (GUI units). */
    protected void drawRightIcon(int i, int x, int y) {}

    /** Text shown while the mouse is on the right side of a row (a server's player list), or null. */
    protected String rowTip(int i) {
        return null;
    }

    protected abstract String[] sortNames();

    protected abstract int sort();

    protected abstract void setSort(int s);

    protected abstract int compare(int sort, int a, int b);

    protected abstract String newLabel();

    protected abstract void onNew();

    /** Play / Join. */
    protected abstract void onPrimary(int i);

    /** The second line of the bottom bar for the picked item. */
    protected abstract String selectedInfo(int i);

    protected abstract List<Action> actions(int i);

    /** Shown in the middle when there is nothing to list. */
    protected abstract String emptyText();

    protected abstract void openOther();

    /** Extra keys (true = used). */
    protected boolean onKey(KeyEvent e) {
        return false;
    }

    // ------------------------------------------------------------------ layout (the browser's numbers)
    private Font font() {
        return minecraft.font;
    }

    private void layout() {
        pw = Math.min(width - 12, Math.max(300, Math.min(700, (int) (width * 0.94f))));
        ph = Math.min(height - 12, Math.max(170, Math.min(440, (int) (height * 0.86f))));
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listTop = py + 32;
        listBottom = py + ph - 36;
        rowX = px + 5;
        rowW = pw - 16;
        tabX = px + 32;
        tabY = py + 6;
        tabSpW = font().width("Singleplayer") + 18;
        tabMpW = font().width("Multiplayer") + 18;
    }

    private int visibleRows() {
        layout();
        return Math.max(1, (listBottom - listTop - 2) / ROW_H);
    }

    // ------------------------------------------------------------------ the list
    /** Rebuilds the shown order (after a search, a sort or a change to the list). */
    protected void refresh() {
        shown.clear();
        String q = search.trim().toLowerCase(Locale.ROOT);
        for (int i = 0, n = count(); i < n; i++)
            if (q.isEmpty() || name(i).toLowerCase(Locale.ROOT).contains(q)) shown.add(i);
        int s = sort();
        shown.sort((a, b) -> {
            int c = compare(s, a, b);
            return c != 0 ? c : Integer.compare(a, b);
        });
        if (selected >= count()) selected = -1;
        clampScroll();
    }

    private void clampScroll() {
        int max = Math.max(0, shown.size() - visibleRows());
        first = Math.max(0, Math.min(max, first));
    }

    /** Picks an item and scrolls so it shows. */
    protected void select(int i) {
        selected = i;
        int pos = shown.indexOf(i), rows = visibleRows();
        if (pos < 0) return;
        if (pos < first) first = pos;
        if (pos >= first + rows) first = pos - rows + 1;
        clampScroll();
    }

    private void typed(String s) {
        search = s;
        first = 0;
        cursorAt = System.currentTimeMillis();
        refresh();
        // never leave a hidden row picked: the buttons would act on something you can't see
        if (!shown.contains(selected)) selected = shown.isEmpty() || s.isBlank() ? -1 : shown.get(0);
    }

    @Override
    public void onClose() {
        V.open(parent);
    }

    protected void click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    // ------------------------------------------------------------------ colours (the browser's TreasureButtons)
    private static int panelBg(Theme th) {
        return switch (th.id()) {
            case "sakura" -> 0xE6220C18;
            case "dark" -> 0xE60E0E12;
            case "tropical" -> 0xE6071D22;
            case "frost" -> 0xE6031019;
            case "terracotta" -> 0xE6241206;
            case "forest" -> 0xE60C2410;
            default -> 0xE6140D06;
        };
    }

    private static int lerp(int a, int b, float t) {
        int aa = a >>> 24 & 255, ar = a >>> 16 & 255, ag = a >>> 8 & 255, ab = a & 255;
        int ba = b >>> 24 & 255, br = b >>> 16 & 255, bg = b >>> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    private static void fill(int x0, int y0, int x1, int y1, int argb) {
        if (x1 > x0 && y1 > y0 && (argb >>> 24) != 0) Gfx.fill(x0, y0, x1, y1, argb);
    }

    /** A rectangle with the corners cut by 2 pixels, like the browser's. */
    private static void roundedRect(int x, int y, int w, int h, int c) {
        if (w <= 0 || h <= 0) return;
        int x2 = x + w, y2 = y + h;
        fill(x, y + 2, x2, y2 - 2, c);
        fill(x + 2, y, x2 - 2, y + 1, c);
        fill(x + 1, y + 1, x2 - 1, y + 2, c);
        fill(x + 2, y2 - 1, x2 - 2, y2, c);
        fill(x + 1, y2 - 2, x2 - 1, y2 - 1, c);
    }

    private static void roundedOutline(int x, int y, int w, int h, int c) {
        if (w <= 0 || h <= 0) return;
        int x2 = x + w, y2 = y + h;
        fill(x + 2, y, x2 - 2, y + 1, c);
        fill(x + 2, y2 - 1, x2 - 2, y2, c);
        fill(x, y + 2, x + 1, y2 - 2, c);
        fill(x2 - 1, y + 2, x2, y2 - 2, c);
        fill(x + 1, y + 1, x + 2, y + 2, c);
        fill(x2 - 2, y + 1, x2 - 1, y + 2, c);
        fill(x + 1, y2 - 2, x + 2, y2 - 1, c);
        fill(x2 - 2, y2 - 2, x2 - 1, y2 - 1, c);
    }

    private void text(String s, int x, int y, int argb, boolean shadow) {
        if (s != null && !s.isEmpty()) Gfx.text(Component.literal(s), x, y, argb, shadow);
    }

    /** Cuts text (which may have colour codes) to a width, with "..." when it doesn't fit. */
    private String trim(String s, int w) {
        if (s == null) return "";
        if (font().width(s) <= w) return s;
        return font().plainSubstrByWidth(s, Math.max(0, w - font().width("..."))) + "...";
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void hit(int x, int y, int w, int h, Runnable run, boolean sound) {
        hits.add(new Object[]{new int[]{x, y, w, h}, run, sound});
    }

    /** A world's or server's picture (the screens draw it in the 1.5 look's units). */
    private void icon(int i, int x, int y, int size) {
        Ui.begin();
        try {
            drawIcon(i, Ui.mx(x), Ui.my(y), Ui.mx(size), 1f);
        } finally {
            Ui.end();
        }
    }

    /** A button, drawn like the browser's: hollow, filling with the theme colour on hover; the main one stays filled. */
    private void button(Theme th, String label, int x, int y, int w, boolean enabled, boolean primary, int mx, int my, Runnable run) {
        int h = 20;
        boolean hovered = in(mx, my, x, y, w, h);
        double[] st = fills.computeIfAbsent(label, k -> new double[2]);
        long now = System.currentTimeMillis();
        double dt = st[1] == 0 ? 0 : Math.max(0, Math.min(0.05, (now - st[1]) / 1000.0));
        st[1] = now;
        double target = hovered && enabled ? 1 : 0, speed = dt / 0.14;
        st[0] = st[0] < target ? Math.min(target, st[0] + speed) : Math.max(target, st[0] - speed);
        float f = primary && enabled ? 1f : (float) Math.max(0, Math.min(1, st[0]));
        int color;
        boolean shadow = true;
        if (!enabled) {
            roundedRect(x, y, w, h, 0x99000000);
            roundedOutline(x, y, w, h, 0xFF3A3A3A);
            color = 0xFF6A6A6A;
        } else {
            int bg = panelBg(th);
            roundedRect(x, y, w, h, lerp(bg, th.a1(), f));
            if (f > 0.01f) fill(x + 1, y + h / 2, x + w - 1, y + h - 2, (lerp(bg, th.a2(), f) & 0xFFFFFF) | (int) (0x55 * f) << 24);
            roundedOutline(x, y, w, h, lerp(th.a1(), 0xFFFFFFFF, f * 0.25f));
            shadow = f < 0.5f;
            color = lerp(th.txt(), th.bg0(), f);
        }
        text(label, x + w / 2 - font().width(label) / 2, y + (h - 8) / 2, color, shadow);
        if (enabled) hit(x, y, w, h, run, true);
    }

    private int sortWidth(String prefix) {
        int sw = 0;
        for (String n : sortNames()) sw = Math.max(sw, font().width(prefix + n) + 14);
        return sw;
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void draw(int mx, int my, float delta) {
        hits.clear();
        tip = null;
        layout();
        clampScroll();
        Theme th = Theme.current();
        if (minecraft.level == null) {
            Ui.begin();
            try {
                TitleBackground.draw(th);
            } finally {
                Ui.end();
            }
        }
        fill(0, 0, width, height, 0x66000000);
        roundedRect(px, py, pw, ph, (panelBg(th) & 0xFFFFFF) | 0xEE000000);
        roundedOutline(px, py, pw, ph, 0x22FFFFFF);
        fill(px + 1, listTop - 2, px + pw - 1, listTop - 1, 0x14FFFFFF);
        fill(px + 1, listBottom + 1, px + pw - 1, listBottom + 2, 0x14FFFFFF);
        drawHead(th, mx, my);
        drawRows(th, mx, my);
        drawBottom(th, mx, my);
        if (tip != null) drawTip(mx, my);
    }

    private void drawHead(Theme th, int mx, int my) {
        int y = tabY;
        button(th, "<", px + 6, y, 20, true, false, mx, my, this::onClose);
        // the two tabs
        int x = tabX, acc = th.a1();
        boolean sp = singleplayer();
        roundedRect(x, y, tabSpW + tabMpW + 4, 20, 0x22FFFFFF);
        int ax = sp ? x + 2 : x + 2 + tabSpW, aw = sp ? tabSpW : tabMpW;
        roundedRect(ax, y + 2, aw, 16, 0x33FFFFFF);
        fill(ax + 4, y + 16, ax + aw - 4, y + 17, acc);
        boolean hSp = !sp && in(mx, my, x + 2, y, tabSpW, 20), hMp = sp && in(mx, my, x + 2 + tabSpW, y, tabMpW, 20);
        text("Singleplayer", x + 2 + 9, y + 6, sp ? 0xFFFFFFFF : hSp ? 0xFFE8E8E8 : 0xFF9A9AA3, true);
        text("Multiplayer", x + 2 + tabSpW + 9, y + 6, !sp ? 0xFFFFFFFF : hMp ? 0xFFE8E8E8 : 0xFF9A9AA3, true);
        if (sp) hit(x + 2 + tabSpW, y, tabMpW, 20, this::openOther, true);
        else hit(x + 2, y, tabSpW, 20, this::openOther, true);
        // from the right: new, sort, search
        int right = px + pw - 6;
        String nl = newLabel();
        int nw = font().width(nl) + 16;
        button(th, nl, right - nw, y, nw, true, true, mx, my, this::onNew);
        int tabsEnd = tabX + tabSpW + tabMpW + 8;
        String prefix = "Sort: ";
        int sw = sortWidth(prefix);
        if (right - nw - 4 - sw < tabsEnd) { // small screen: just the sort name, so it doesn't cover the tabs
            prefix = "";
            sw = sortWidth(prefix);
        }
        int sortX = right - nw - 4 - sw;
        String[] names = sortNames();
        button(th, prefix + names[Math.max(0, Math.min(names.length - 1, sort()))], sortX, y, sw, true, false, mx, my, () -> {
            setSort((sort() + 1) % names.length);
            refresh();
        });
        // the search box
        int searchRight = sortX - 4, searchW = Math.max(60, Math.min(170, searchRight - tabsEnd));
        if (searchW < 60 || searchRight - searchW < tabsEnd - 2) return;
        int bx = searchRight - searchW, fx = bx + 6, fw = searchW - 10;
        roundedRect(bx, y, searchW, 20, 0x22FFFFFF);
        if (searchFocus) roundedOutline(bx, y, searchW, 20, (acc & 0xFFFFFF) | 0x99000000);
        if (search.isEmpty() && !searchFocus) {
            text(singleplayer() ? "Search worlds" : "Search servers", fx, y + 6, 0xFF7A7A84, false);
        } else {
            String s = search;
            while (!s.isEmpty() && font().width(s) > fw - 6) s = s.substring(s.offsetByCodePoints(0, 1)); // keep the end in view
            text(s, fx, y + 6, 0xFFE0E0E0, true);
            if (searchFocus && (System.currentTimeMillis() - cursorAt) / 300 % 2 == 0) text("_", fx + font().width(s), y + 6, 0xFFE0E0E0, true);
        }
        hit(bx, y, searchW, 20, () -> {
            searchFocus = true;
            cursorAt = System.currentTimeMillis();
        }, false);
    }

    private void drawRows(Theme th, int mx, int my) {
        int acc = th.a1();
        if (shown.isEmpty()) {
            String t = count() == 0 ? emptyText() : "Nothing matches \"" + search.trim() + "\"";
            text(t, px + pw / 2 - font().width(t) / 2, (listTop + listBottom) / 2 - 4, 0xFF9A9AA3, true);
            return;
        }
        int rows = visibleRows(), y = listTop + 1;
        for (int r = 0; r < rows && first + r < shown.size(); r++, y += ROW_H) {
            int i = shown.get(first + r);
            boolean on = i == selected, hov = in(mx, my, rowX, y, rowW, ROW_H - 1);
            if (on) {
                fill(rowX, y, rowX + rowW, y + ROW_H - 1, (acc & 0xFFFFFF) | 0x24000000);
                fill(rowX, y, rowX + 2, y + ROW_H - 1, acc);
            } else if (hov) {
                fill(rowX, y, rowX + rowW, y + ROW_H - 1, 0x10FFFFFF);
            }
            icon(i, rowX + 6, y + 2, ICON + 1);
            // right side, from the right edge in: [icon] [right text] [tag]
            int rx = rowX + rowW - 6, riw = rightIconW();
            if (riw > 0) {
                rx -= riw;
                drawRightIcon(i, rx, y + 8);
                rx -= 6;
            }
            String rt = right(i);
            if (rt != null && !rt.isEmpty()) {
                rx -= font().width(rt);
                text(rt, rx, y + 9, 0xFF9A9AA3, false);
                rx -= 8;
            }
            String tg = tag(i);
            if (tg != null && !tg.isEmpty()) {
                int w = font().width(tg) + 8, tc = tagColor(i);
                rx -= w;
                roundedRect(rx, y + 6, w, 13, (tc & 0xFFFFFF) | 0x26000000);
                text(tg, rx + 4, y + 9, tc, false);
                rx -= 8;
            }
            if (hov && mx >= rx) {
                String tt = rowTip(i);
                if (tt != null && !tt.isEmpty()) tip = tt;
            }
            int tx = rowX + 6 + ICON + 8, room = Math.max(20, rx - tx);
            text(font().plainSubstrByWidth(name(i), room), tx, y + 4, 0xFFFFFFFF, true);
            text(trim(details(i), room), tx, y + 14, 0xFF8A8A94, false);
        }
        // scroll bar
        if (shown.size() > rows) {
            int bx = px + pw - 8, top = listTop + 2, h = listBottom - listTop - 4;
            int thH = Math.max(16, h * rows / shown.size());
            int ty = top + (h - thH) * first / Math.max(1, shown.size() - rows);
            fill(bx, top, bx + 3, top + h, 0x18FFFFFF);
            fill(bx, ty, bx + 3, ty + thH, dragBar ? acc : 0x66FFFFFF);
        }
    }

    private void drawBottom(Theme th, int mx, int my) {
        int right = px + pw - 6, by = py + ph - 28, left = Integer.MAX_VALUE;
        List<Action> acts = actions(selected);
        int bx = right;
        for (int k = acts.size() - 1; k >= 0; k--) {
            Action a = acts.get(k);
            int w = Math.max(a.primary() ? 64 : 44, font().width(a.label()) + 16);
            bx -= w;
            button(th, a.label(), bx, by, w, a.enabled(), a.primary(), mx, my, a.run());
            left = Math.min(left, bx);
            bx -= 4;
        }
        int y = py + ph - 30, x = px + 10;
        int room = Math.max(20, left - 10 - (x + ICON + 8));
        if (selected < 0) {
            if (!shown.isEmpty()) text(singleplayer() ? "Pick a world" : "Pick a server", x, y + 9, 0xFF7A7A84, false);
            return;
        }
        icon(selected, x, y + 2, ICON + 4);
        text(font().plainSubstrByWidth(name(selected), room), x + ICON + 10, y + 4, 0xFFFFFFFF, true);
        text(trim(selectedInfo(selected), room), x + ICON + 10, y + 15, 0xFF8A8A94, false);
    }

    /** Minecraft's own tooltip look (the browser draws its usual hovering text). */
    private void drawTip(int mx, int my) {
        String[] lines = tip.split("\n");
        int w = 0;
        for (String l : lines) w = Math.max(w, font().width(l));
        int h = 8 + (lines.length > 1 ? 2 + (lines.length - 1) * 10 : 0);
        int x = mx + 12, y = my - 12;
        if (x + w + 4 > width) x -= 28 + w;
        if (y + h + 6 > height) y = height - h - 6;
        y = Math.max(4, y);
        int bg = 0xF0100010, b1 = 0x505000FF, b2 = 0x5028007F;
        fill(x - 3, y - 4, x + w + 3, y - 3, bg);
        fill(x - 3, y + h + 3, x + w + 3, y + h + 4, bg);
        fill(x - 3, y - 3, x + w + 3, y + h + 3, bg);
        fill(x - 4, y - 3, x - 3, y + h + 3, bg);
        fill(x + w + 3, y - 3, x + w + 4, y + h + 3, bg);
        Gfx.gradient(x - 3, y - 2, x - 2, y + h + 2, b1, b2);
        Gfx.gradient(x + w + 2, y - 2, x + w + 3, y + h + 2, b1, b2);
        fill(x - 3, y - 3, x + w + 3, y - 2, b1);
        fill(x - 3, y + h + 2, x + w + 3, y + h + 3, b2);
        for (int i = 0; i < lines.length; i++) text(lines[i], x, y + (i == 0 ? 0 : 2 + i * 10), 0xFFFFFFFF, true);
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        int mx = (int) Math.floor(e.x()), my = (int) Math.floor(e.y());
        searchFocus = false; // like a text box: a click anywhere else leaves it
        for (int i = hits.size() - 1; i >= 0; i--) {
            int[] r = (int[]) hits.get(i)[0];
            if (in(mx, my, r[0], r[1], r[2], r[3])) {
                if ((Boolean) hits.get(i)[2]) click();
                ((Runnable) hits.get(i)[1]).run();
                return true;
            }
        }
        // scroll bar
        if (shown.size() > visibleRows() && in(mx, my, px + pw - 11, listTop, 9, listBottom - listTop)) {
            dragBar = true;
            dragTo(my);
            return true;
        }
        // rows
        if (in(mx, my, rowX, listTop, rowW, listBottom - listTop)) {
            int r = (my - listTop - 1) / ROW_H, pos = first + r;
            if (r >= 0 && r < visibleRows() && pos < shown.size()) {
                int i = shown.get(pos);
                long now = System.currentTimeMillis();
                boolean dbl = i == lastClickItem && now - lastClickAt < 300L;
                lastClickItem = i;
                lastClickAt = now;
                select(i);
                if (dbl) onPrimary(i);
            }
        }
        return true;
    }

    private void dragTo(int my) {
        int max = Math.max(0, shown.size() - visibleRows());
        float t = (my - listTop) / (float) Math.max(1, listBottom - listTop);
        first = Math.round(t * max);
        clampScroll();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragBar) dragTo((int) Math.floor(e.y()));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragBar = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        if (v != 0) {
            first += v > 0 ? -2 : 2;
            clampScroll();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int key = e.key();
        if (key == InputConstants.KEY_ESCAPE) {
            if (searchFocus && !search.isEmpty()) typed("");
            else onClose();
            return true;
        }
        if (onKey(e)) return true;
        if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
            if (shown.isEmpty()) return true;
            int pos = shown.indexOf(selected);
            pos = pos < 0 ? 0 : Math.max(0, Math.min(shown.size() - 1, pos + (key == InputConstants.KEY_UP ? -1 : 1)));
            select(shown.get(pos));
            return true;
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            if (selected >= 0 && shown.contains(selected)) onPrimary(selected);
            return true;
        }
        if (searchFocus && key == InputConstants.KEY_BACKSPACE) {
            if (!search.isEmpty()) typed(search.substring(0, search.offsetByCodePoints(search.length(), -1)));
            return true;
        }
        if (e.isPaste()) {
            searchFocus = true;
            StringBuilder sb = new StringBuilder(search);
            for (char c : minecraft.keyboardHandler.getClipboard().toCharArray())
                if (c >= ' ' && c != 127 && c != '§' && sb.length() < 48) sb.append(c);
            typed(sb.toString());
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (!e.isAllowedChatCharacter()) return false;
        String s = e.codepointAsString();
        if (!searchFocus) {
            if (s.equals("/")) { // "/" just starts a search
                searchFocus = true;
                cursorAt = System.currentTimeMillis();
                return true;
            }
            if (s.isBlank()) return false;
            searchFocus = true; // start typing to search
        }
        if (search.length() < 48) typed(search + s);
        return true;
    }
}
