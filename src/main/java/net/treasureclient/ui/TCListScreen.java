package net.treasureclient.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.treasureclient.compat.TCScreen;
import net.treasureclient.compat.V;
import net.treasureclient.core.Anim;
import net.treasureclient.core.Theme;

/**
 * Treasure Client 1.6: the list shared by Singleplayer and Multiplayer, the same idea as the browser
 * client's. One panel in the middle of the screen:
 *
 *   top:    back, Singleplayer | Multiplayer, search, sort, "+ New world" / "+ Add server"
 *   middle: one slim row per world or server
 *   bottom: the one you picked (icon, name, details) and its buttons; the main one (Play / Join) last
 *
 * Keys: up/down pick, Enter plays or joins, start typing (or press /) to search, Esc goes back.
 */
public abstract class TCListScreen extends TCScreen {
    /** A button in the bottom bar. */
    protected record Action(String label, boolean enabled, boolean primary, Runnable run) {}

    private static final float ROW = 56, ICON = 40, HEAD = 64, FOOT = 78;

    protected final Screen parent;
    protected String search = "";
    /** The picked item, as an index into the screen's own list (-1 = none). */
    protected int selected = -1;
    private final List<Integer> shown = new ArrayList<>();
    private float scroll, scrollTarget, listTop, listH;
    private float px, py, pw, ph;
    private boolean dragBar;
    private final long openedAt = System.nanoTime();
    private final List<Object[]> hits = new ArrayList<>();
    private String tip;
    private final Map<String, String> cut = new HashMap<>();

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

    /** Room for something small at the far right of a row (the ping bars). */
    protected float rightIconW() {
        return 0;
    }

    protected void drawRightIcon(int i, float x, float y, float alpha) {}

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

    /** Opens Minecraft's own list (other mods add their buttons there). */
    protected abstract void openOriginal();

    /** Extra keys (true = used). */
    protected boolean onKey(KeyEvent e) {
        return false;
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
        scrollTarget = Math.max(0, Math.min(Math.max(0, shown.size() * ROW - listH), scrollTarget));
    }

    /** Picks an item and scrolls so it shows. */
    protected void select(int i) {
        selected = i;
        int pos = shown.indexOf(i);
        if (pos < 0 || listH <= 0) return;
        if (pos * ROW < scrollTarget) scrollTarget = pos * ROW;
        else if ((pos + 1) * ROW > scrollTarget + listH) scrollTarget = (pos + 1) * ROW - listH;
        clampScroll();
    }

    private void typed(String s) {
        search = s;
        scroll = scrollTarget = 0;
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

    // ------------------------------------------------------------------ drawing
    @Override
    protected void draw(int mouseX, int mouseY, float delta) {
        Ui.begin();
        try {
            float mx = Ui.mx(mouseX), my = Ui.my(mouseY);
            hits.clear();
            tip = null;
            Theme th = Theme.current();
            if (minecraft.level == null) TitleBackground.draw(th);
            Ui.rect(0, 0, Ui.vw, Ui.vh, 0x8008080A);
            float p = Anim.since(openedAt, 350, 0);
            pw = Math.min(Ui.vw - 24, Math.max(900, Math.min(1180, Ui.vw * 0.86f)));
            ph = Math.min(Ui.vh - 60, Math.max(420, Math.min(860, Ui.vh * 0.84f)));
            px = (Ui.vw - pw) / 2;
            py = (Ui.vh - ph) / 2 - 8 + 10 * (1 - p);
            Ui.round(px, py, pw, ph, 8, Theme.alpha(0x2EECEBE6, p));
            Ui.round(px + 1, py + 1, pw - 2, ph - 2, 7, Theme.alpha(0xF00D0D10, p));
            listTop = py + HEAD;
            listH = ph - HEAD - FOOT;
            clampScroll();
            Ui.rect(px + 1, listTop - 1, pw - 2, 1, Theme.alpha(Theme.INK_FAINT, p));
            Ui.rect(px + 1, listTop + listH, pw - 2, 1, Theme.alpha(Theme.INK_FAINT, p));
            drawRows(th, mx, my, p);
            drawHead(th, mx, my, p);
            drawFoot(th, mx, my, p);
            drawUnder(mx, my, p);
            if (tip != null) drawTip(mx, my);
        } finally {
            Ui.end();
        }
    }

    private void hit(float x, float y, float w, float h, Runnable run) {
        hits.add(new Object[]{new float[]{x, y, w, h}, run});
    }

    /** A button; returns its width. The main one is filled with the theme colour. */
    private float button(Theme th, String label, float x, float y, boolean enabled, boolean primary, float mx, float my, float p, Runnable run) {
        float w = buttonW(label, primary), h = 36;
        boolean hover = enabled && Ui.in(mx, my, x, y, w, h);
        float a = enabled ? p : p * .4f;
        if (primary) {
            Ui.round(x, y, w, h, 5, Theme.alpha(th.a1(), a));
            if (hover) Ui.round(x, y, w, h, 5, Theme.alpha(0x33FFFFFF, a));
        } else {
            Ui.round(x, y, w, h, 5, Theme.alpha(hover ? th.a1() : 0x33ECEBE6, a));
            Ui.round(x + 1, y + 1, w - 2, h - 2, 4, Theme.alpha(hover ? 0xFF202026 : 0xFF16161A, a));
        }
        float tw = Ui.width(Ui.SEMI, label, 14);
        Ui.text(Ui.SEMI, label, x + (w - tw) / 2, y + (h - Ui.lineH(Ui.SEMI, 14)) / 2, 14, Theme.alpha(primary ? 0xFF111111 : Theme.INK, a));
        if (enabled) hit(x, y, w, h, run);
        return w;
    }

    private static float buttonW(String label, boolean primary) {
        return Math.max(primary ? 96 : 0, Ui.width(Ui.SEMI, label, 14) + 28);
    }

    private void drawHead(Theme th, float mx, float my, float p) {
        float y = py + (HEAD - 36) / 2, x = px + 14;
        x += button(th, "‹", x, y, true, false, mx, my, p, this::onClose) + 14;
        // the two tabs
        boolean sp = singleplayer();
        String[] tabs = {"Singleplayer", "Multiplayer"};
        for (int t = 0; t < 2; t++) {
            boolean on = (t == 0) == sp;
            float tw = Ui.width(Ui.SEMI, tabs[t], 16), w = tw + 24;
            boolean hover = !on && Ui.in(mx, my, x, y, w, 36);
            Ui.text(Ui.SEMI, tabs[t], x + 12, y + (36 - Ui.lineH(Ui.SEMI, 16)) / 2, 16, Theme.alpha(on || hover ? Theme.INK : Theme.INK_DIM, p));
            if (on) Ui.rect(x + 12, listTop - 3, tw, 3, Theme.alpha(th.a1(), p));
            else hit(x, y, w, 36, this::openOther);
            x += w;
        }
        // from the right: new, sort, search
        float r = px + pw - 14;
        r -= buttonW(newLabel(), true);
        button(th, newLabel(), r, y, true, true, mx, my, p, this::onNew);
        String[] names = sortNames();
        float sw = 0;
        for (String n : names) sw = Math.max(sw, buttonW("Sort: " + n, false));
        String sl = "Sort: " + names[Math.floorMod(sort(), names.length)];
        r -= 8 + sw;
        float own = buttonW(sl, false);
        button(th, sl, r + sw - own, y, true, false, mx, my, p, () -> {
            setSort((sort() + 1) % names.length);
            refresh();
        });
        float sx = x + 14, sr = r + sw - own - 10, w = Math.min(260, sr - sx);
        if (w < 90) return;
        sx = sr - w;
        boolean typing = !search.isEmpty();
        Ui.round(sx, y, w, 36, 5, Theme.alpha(typing ? th.a1() : 0x26ECEBE6, p));
        Ui.round(sx + 1, y + 1, w - 2, 34, 4, Theme.alpha(0xFF101014, p));
        float ty = y + (36 - Ui.lineH(Ui.TEXT, 14)) / 2;
        if (!typing) {
            Ui.text(Ui.TEXT, "Type to search", sx + 12, ty, 14, Theme.alpha(Theme.INK_DIM, p));
        } else {
            String s = search;
            while (s.length() > 1 && Ui.nameW(Ui.TEXT, s, 14) > w - 28) s = s.substring(s.offsetByCodePoints(0, 1)); // keep the end in view
            float tw = Ui.name(Ui.TEXT, s, sx + 12, ty, 14, Theme.alpha(Theme.INK, p));
            if (System.currentTimeMillis() / 500 % 2 == 0) Ui.rect(sx + 13 + tw, ty + 1, 1, Ui.lineH(Ui.TEXT, 14) - 2, Theme.alpha(Theme.INK, p));
        }
    }

    private void drawRows(Theme th, float mx, float my, float p) {
        if (shown.isEmpty()) {
            String t = count() == 0 ? emptyText() : "Nothing matches \"" + search.trim() + "\"";
            float w = Ui.nameW(Ui.TEXT, t, 15);
            Ui.name(Ui.TEXT, t, px + (pw - w) / 2, listTop + listH / 2 - 10, 15, Theme.alpha(Theme.INK_DIM, p));
            return;
        }
        scroll += (scrollTarget - scroll) * 0.35f;
        if (Math.abs(scrollTarget - scroll) < 0.4f) scroll = scrollTarget;
        float x = px + 8, w = pw - 24, bottom = listTop + listH;
        Ui.clip(px, listTop, pw, listH);
        for (int pos = Math.max(0, (int) (scroll / ROW)); pos < shown.size(); pos++) {
            float y = listTop + pos * ROW - scroll;
            if (y >= bottom) break;
            int i = shown.get(pos);
            float top = Math.max(y, listTop), end = Math.min(y + ROW - 1, bottom);
            boolean on = i == selected, hover = Ui.in(mx, my, x, top, w, end - top);
            if (on) {
                Ui.rect(x, y + 1, w, ROW - 2, Theme.alpha((th.a1() & 0xFFFFFF) | 0x24000000, p));
                Ui.rect(x, y + 1, 3, ROW - 2, Theme.alpha(th.a1(), p));
            } else if (hover) Ui.rect(x, y + 1, w, ROW - 2, Theme.alpha(0x0DFFFFFF, p));
            drawIcon(i, x + 14, y + (ROW - ICON) / 2, ICON, p);
            // right side, from the right edge in: [icon] [right text] [tag]
            float rx = x + w - 14;
            if (rightIconW() > 0) {
                rx -= rightIconW();
                drawRightIcon(i, rx, y + ROW / 2, p);
                rx -= 12;
            }
            String rt = right(i);
            if (!rt.isEmpty()) {
                rx -= Ui.width(Ui.TEXT, rt, 13);
                Ui.text(Ui.TEXT, rt, rx, y + (ROW - Ui.lineH(Ui.TEXT, 13)) / 2, 13, Theme.alpha(Theme.INK_DIM, p));
                rx -= 14;
            }
            String tg = tag(i);
            if (tg != null && !tg.isEmpty()) {
                tg = trim(Ui.SEMI, tg, 12, 220);
                float tw = Ui.nameW(Ui.SEMI, tg, 12) + 16;
                rx -= tw;
                int c = tagColor(i);
                Ui.round(rx, y + (ROW - 22) / 2, tw, 22, 4, Theme.alpha((c & 0xFFFFFF) | 0x26000000, p));
                Ui.name(Ui.SEMI, tg, rx + 8, y + (ROW - Ui.lineH(Ui.SEMI, 12)) / 2, 12, Theme.alpha(c, p));
                rx -= 14;
            }
            if (hover && mx >= rx) tip = rowTip(i);
            float tx = x + 14 + ICON + 14, room = Math.max(40, rx - tx);
            Ui.name(Ui.SEMI, trim(Ui.SEMI, name(i), 16, room), tx, y + 9, 16, Theme.alpha(Theme.INK, p));
            Ui.name(Ui.TEXT, trim(Ui.TEXT, details(i), 13, room), tx, y + 31, 13, Theme.alpha(Theme.INK_DIM, p));
        }
        Ui.unclip();
        float all = shown.size() * ROW;
        if (all > listH) {
            float bx = px + pw - 11, h = listH - 8, bh = Math.max(30, h * listH / all);
            float by = listTop + 4 + (h - bh) * (scroll / (all - listH));
            Ui.round(bx, listTop + 4, 5, h, 2.5f, Theme.alpha(0x18FFFFFF, p));
            Ui.round(bx, by, 5, bh, 2.5f, Theme.alpha(dragBar ? th.a1() : 0x66FFFFFF, p));
        }
    }

    private void drawFoot(Theme th, float mx, float my, float p) {
        float top = listTop + listH, y = top + (FOOT - 36) / 2, r = px + pw - 14;
        List<Action> acts = actions(selected);
        for (int k = acts.size() - 1; k >= 0; k--) {
            Action a = acts.get(k);
            r -= buttonW(a.label, a.primary);
            button(th, a.label, r, y, a.enabled, a.primary, mx, my, p, a.run);
            r -= 8;
        }
        float x = px + 18;
        if (selected < 0) {
            if (!shown.isEmpty()) Ui.text(Ui.TEXT, singleplayer() ? "Pick a world" : "Pick a server", x, top + (FOOT - Ui.lineH(Ui.TEXT, 14)) / 2, 14, Theme.alpha(Theme.INK_DIM, p));
            return;
        }
        drawIcon(selected, x, top + (FOOT - 48) / 2, 48, p);
        float room = Math.max(40, r - 10 - (x + 62));
        Ui.name(Ui.SEMI, trim(Ui.SEMI, name(selected), 17, room), x + 62, top + 17, 17, Theme.alpha(Theme.INK, p));
        Ui.name(Ui.TEXT, trim(Ui.TEXT, selectedInfo(selected), 13, room), x + 62, top + 42, 13, Theme.alpha(Theme.INK_DIM, p));
    }

    /** The small link under the panel. */
    private void drawUnder(float mx, float my, float p) {
        String t = "Minecraft's own list";
        float s = 11, w = Ui.width(Ui.MONO, t.toUpperCase(Locale.ROOT), s, .06f), h = Ui.lineH(Ui.MONO, s) + 6;
        float x = px + pw - w - 4, y = py + ph + 5;
        boolean hover = Ui.in(mx, my, x, y, w, h);
        Ui.mono(t, x, y + 3, s, Theme.alpha(hover ? Theme.INK : Theme.INK_DIM, p), .06f);
        hit(x, y, w, h, this::openOriginal);
        if (hover) tip = "Opens the normal Minecraft screen.\nUse it for buttons that other mods add there.";
    }

    private void drawTip(float mx, float my) {
        String[] lines = tip.split("\n");
        float w = 0, lh = Ui.lineH(Ui.TEXT, 13) + 2;
        for (String l : lines) w = Math.max(w, Ui.nameW(Ui.TEXT, l, 13));
        w += 20;
        float h = lines.length * lh + 14;
        float x = Math.max(4, Math.min(Ui.vw - w - 4, mx + 14)), y = Math.max(4, Math.min(Ui.vh - h - 4, my + 14));
        Ui.round(x, y, w, h, 5, 0x40ECEBE6);
        Ui.round(x + 1, y + 1, w - 2, h - 2, 4, 0xFA0C0C0F);
        for (int i = 0; i < lines.length; i++) Ui.name(Ui.TEXT, lines[i], x + 10, y + 7 + i * lh, 13, Theme.INK);
    }

    /** Cuts text to a width, with "..." when it doesn't fit (remembered, so it's only worked out once). */
    protected String trim(String face, String s, float size, float room) {
        if (Ui.nameW(face, s, size) <= room) return s;
        String key = face + size + "|" + Math.round(room) + "|" + Ui.k + "|" + s;
        String c = cut.get(key);
        if (c != null) return c;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (Ui.nameW(face, s.substring(0, mid) + "...", size) <= room) lo = mid;
            else hi = mid - 1;
        }
        if (lo > 0 && (Character.isHighSurrogate(s.charAt(lo - 1)) || s.charAt(lo - 1) == '§')) lo--;
        if (cut.size() > 600) cut.clear();
        c = s.substring(0, lo) + "...";
        cut.put(key, c);
        return c;
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return true;
        float mx = Ui.mx(e.x()), my = Ui.my(e.y());
        for (int i = hits.size() - 1; i >= 0; i--) {
            float[] r = (float[]) hits.get(i)[0];
            if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
                click();
                ((Runnable) hits.get(i)[1]).run();
                return true;
            }
        }
        if (!Ui.in(mx, my, px, listTop, pw, listH)) return true;
        if (mx >= px + pw - 16) {
            if (shown.size() * ROW > listH) {
                dragBar = true;
                dragTo(my);
            }
            return true;
        }
        int pos = (int) ((my - listTop + scroll) / ROW);
        if (pos >= 0 && pos < shown.size()) {
            int i = shown.get(pos);
            boolean same = i == selected;
            select(i);
            if (doubleClick && same) onPrimary(i);
        }
        return true;
    }

    private void dragTo(float my) {
        float all = shown.size() * ROW - listH;
        scroll = scrollTarget = Math.max(0, Math.min(all, (my - listTop) / listH * all));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragBar) dragTo(Ui.my(e.y()));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragBar = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        scrollTarget -= (float) v * ROW * 1.5f;
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int key = e.key();
        if (key == InputConstants.KEY_ESCAPE) {
            if (!search.isEmpty()) typed("");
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
        if (key == InputConstants.KEY_BACKSPACE) {
            if (!search.isEmpty()) typed(search.substring(0, search.offsetByCodePoints(search.length(), -1)));
            return true;
        }
        if (e.isPaste()) {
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
        if (!e.isAllowedChatCharacter() || search.length() >= 48) return false;
        String s = e.codepointAsString();
        if (search.isEmpty() && (s.equals("/") || s.isBlank())) return true; // "/" just starts a search
        typed(search + s);
        return true;
    }
}
