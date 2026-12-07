package net.minecraft.client.gui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.lax1dude.eaglercraft.EagRuntime;
import net.lax1dude.eaglercraft.Keyboard;
import net.lax1dude.eaglercraft.Mouse;
import net.lax1dude.eaglercraft.opengl.GlStateManager;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.init.SoundEvents;

/**
 * Treasure Client 1.6: the "List" look shared by Singleplayer and Multiplayer (the design picked
 * from the round 4 mockups). One big panel in the middle of the screen:
 *
 *   top:    back, Singleplayer | Multiplayer tabs, search, sort, "+ New world" / "+ Add server"
 *   middle: one slim row per world or server; it scrolls inside the panel, so any number fits
 *   bottom: the one you picked (icon, name, details) and its buttons; the main one (Play / Join) last
 *
 * Keys: up/down pick, Enter plays or joins, start typing (or press /) to search, Esc goes back.
 * The list scrolls by whole rows: nothing here can clip a half-shown row.
 */
public abstract class GuiTCList extends GuiScreen {

	protected static final int ROW_H = 26, ICON = 20;
	private static final int ID_BACK = 1, ID_SORT = 2, ID_NEW = 3;

	protected final GuiScreen parent;
	protected GuiTextField search;
	protected int sortMode = 0;
	/** The picked item, as an index into the screen's own list (-1 = none). */
	protected int selected = -1;
	/** First shown row (in the filtered, sorted order). */
	private int first = 0;
	private final List<Integer> shown = new ArrayList<>();
	private long lastClickAt;
	private int lastClickItem = -1;
	private boolean dragBar;
	protected String hover;

	protected int px, py, pw, ph, listTop, listBottom, rowX, rowW;
	private int tabX, tabY, tabSpW, tabMpW;
	private GuiButton sortBtn;
	private String sortPrefix = "Sort: ";

	protected GuiTCList(GuiScreen parent) {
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
	protected String tag(int i) {
		return null;
	}

	/** The label's text colour (its box is a faint version of it). */
	protected int tagColor(int i) {
		return 0xFFB8B8C0;
	}

	protected abstract void drawIcon(int i, int x, int y, int size);

	/** Something small drawn at the far right of a row (the ping bars); its width. */
	protected int rightIconW() {
		return 0;
	}

	protected void drawRightIcon(int i, int x, int y) {
	}

	/** Text shown when the mouse is on the right side of a row (a server's player list), or null. */
	protected String rowTooltip(int i) {
		return null;
	}

	protected abstract String[] sortNames();

	/** Compares two items for the given sort (a negative number puts a first). */
	protected abstract int compare(int sort, int a, int b);

	protected abstract String newLabel();

	protected abstract void onNew() throws IOException;

	/** Play / Join. */
	protected abstract void onPrimary(int i) throws IOException;

	/** The second line of the bottom bar for the picked item. */
	protected abstract String selectedInfo(int i);

	/** The bottom bar's buttons, left to right; the main one (Play / Join) goes last. */
	protected abstract void addActions(List<Action> out);

	protected abstract void onAction(int id, int i) throws IOException;

	/** Extra keys (return true if used). */
	protected boolean onKey(char c, int key) throws IOException {
		return false;
	}

	protected String emptyText() {
		return singleplayer() ? "No worlds yet. Press \"" + newLabel() + "\" to make one." : "No servers yet. Press \"" + newLabel() + "\" to add one.";
	}

	/** A bottom-bar button. needsPick = only usable when something is picked. */
	protected static final class Action extends GuiButton {
		final boolean needsPick, primary;

		public Action(int id, String label, boolean needsPick, boolean primary) {
			super(id, 0, 0, 40, 20, label);
			this.needsPick = needsPick;
			this.primary = primary;
		}

		public void func_191745_a(net.minecraft.client.Minecraft mc, int mouseX, int mouseY, float partialTicks) {
			if (this.primary && this.enabled) {
				this.tcHoverFill = 1.0F; // the main button always shows filled in the theme colour
				this.tcLastDraw = 0L;
			}
			super.func_191745_a(mc, mouseX, mouseY, partialTicks);
		}
	}

	// ------------------------------------------------------------------ layout

	public void initGui() {
		Keyboard.enableRepeatEvents(true);
		this.buttonList.clear();
		this.pw = Math.min(this.width - 12, Math.max(300, Math.min(700, (int) (this.width * 0.94F))));
		this.ph = Math.min(this.height - 12, Math.max(170, Math.min(440, (int) (this.height * 0.86F))));
		this.px = (this.width - this.pw) / 2;
		this.py = (this.height - this.ph) / 2;
		this.listTop = this.py + 32;
		this.listBottom = this.py + this.ph - 36;
		this.rowX = this.px + 5;
		this.rowW = this.pw - 16;

		int y = this.py + 6;
		this.buttonList.add(new GuiButton(ID_BACK, this.px + 6, y, 20, 20, "<"));
		this.tabX = this.px + 32;
		this.tabY = y;
		this.tabSpW = this.fontRendererObj.getStringWidth("Singleplayer") + 18;
		this.tabMpW = this.fontRendererObj.getStringWidth("Multiplayer") + 18;

		int right = this.px + this.pw - 6;
		String nl = newLabel();
		int nw = this.fontRendererObj.getStringWidth(nl) + 16;
		this.buttonList.add(new Action(ID_NEW, nl, false, true));
		GuiButton nb = this.buttonList.get(this.buttonList.size() - 1);
		nb.xPosition = right - nw;
		nb.yPosition = y;
		nb.width = nw;
		int tabsEnd = this.tabX + this.tabSpW + this.tabMpW + 8;
		this.sortPrefix = "Sort: ";
		int sw = sortWidth();
		if (right - nw - 4 - sw < tabsEnd) {
			this.sortPrefix = ""; // small screen: just the sort name, so it doesn't cover the tabs
			sw = sortWidth();
		}
		this.sortBtn = new GuiButton(ID_SORT, right - nw - 4 - sw, y, sw, 20, sortLabel());
		this.buttonList.add(this.sortBtn);

		int searchLeft = tabsEnd;
		int searchRight = this.sortBtn.xPosition - 4;
		int searchW = Math.max(60, Math.min(170, searchRight - searchLeft));
		String old = this.search != null ? this.search.getText() : "";
		boolean focused = this.search != null && this.search.isFocused();
		this.search = new GuiTextField(0, this.fontRendererObj, searchRight - searchW + 6, y + 6, searchW - 10, 10);
		this.search.setEnableBackgroundDrawing(false);
		this.search.setMaxStringLength(48);
		this.search.setText(old);
		this.search.setFocused(focused);
		this.search.setVisible(searchW >= 60 && searchRight - searchW >= searchLeft - 2);

		List<Action> acts = new ArrayList<>();
		addActions(acts);
		int bx = right;
		for (int k = acts.size() - 1; k >= 0; k--) {
			Action a = acts.get(k);
			a.width = Math.max(a.primary ? 64 : 44, this.fontRendererObj.getStringWidth(a.displayString) + 16);
			bx -= a.width;
			a.xPosition = bx;
			a.yPosition = this.py + this.ph - 28;
			bx -= 4;
			this.buttonList.add(a);
		}
		refresh();
		if (this.selected >= 0) {
			select(this.selected); // back from Add / Edit: keep the picked one in view
		}
	}

	private int sortWidth() {
		int sw = 0;
		for (String s : sortNames()) {
			sw = Math.max(sw, this.fontRendererObj.getStringWidth(this.sortPrefix + s) + 14);
		}
		return sw;
	}

	private String sortLabel() {
		String[] n = sortNames();
		return this.sortPrefix + n[Math.max(0, Math.min(n.length - 1, this.sortMode))];
	}

	/** Rebuilds the shown order (after a search, a sort or a change to the list). */
	protected void refresh() {
		this.shown.clear();
		String q = this.search == null ? "" : this.search.getText().trim().toLowerCase();
		for (int i = 0, n = count(); i < n; i++) {
			if (q.isEmpty() || String.valueOf(name(i)).toLowerCase().contains(q)) {
				this.shown.add(i);
			}
		}
		final int s = this.sortMode;
		this.shown.sort((a, b) -> {
			int c = compare(s, a, b);
			return c != 0 ? c : Integer.compare(a, b);
		});
		if (this.selected >= count()) {
			this.selected = -1;
		}
		clampScroll();
		updateButtons();
	}

	private int visibleRows() {
		return Math.max(1, (this.listBottom - this.listTop - 2) / ROW_H);
	}

	private void clampScroll() {
		int max = Math.max(0, this.shown.size() - visibleRows());
		if (this.first > max) this.first = max;
		if (this.first < 0) this.first = 0;
	}

	protected void updateButtons() {
		for (GuiButton b : this.buttonList) {
			if (b instanceof Action && ((Action) b).needsPick) {
				b.enabled = this.selected >= 0;
			}
		}
	}

	/** Picks an item and scrolls so it shows. */
	protected void select(int i) {
		this.selected = i;
		int pos = this.shown.indexOf(i);
		if (pos >= 0) {
			if (pos < this.first) this.first = pos;
			if (pos >= this.first + visibleRows()) this.first = pos - visibleRows() + 1;
			clampScroll();
		}
		updateButtons();
	}

	// ------------------------------------------------------------------ drawing

	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		this.hover = null;
		TreasureBackground.draw(this.width, this.height, this.zLevel);
		Gui.drawRect(0, 0, this.width, this.height, 0x66000000);
		int acc = TreasureButtons.accent();
		int bg = TreasureButtons.panelBg();
		TreasureButtons.roundedRect(this.px, this.py, this.pw, this.ph, (bg & 0x00FFFFFF) | 0xEE000000);
		TreasureButtons.roundedOutline(this.px, this.py, this.pw, this.ph, 0x22FFFFFF);
		Gui.drawRect(this.px + 1, this.listTop - 2, this.px + this.pw - 1, this.listTop - 1, 0x14FFFFFF);
		Gui.drawRect(this.px + 1, this.listBottom + 1, this.px + this.pw - 1, this.listBottom + 2, 0x14FFFFFF);

		drawTabs(mouseX, mouseY, acc);
		drawSearch(acc);
		drawRows(mouseX, mouseY, acc);
		drawBottom();
		super.drawScreen(mouseX, mouseY, partialTicks);
		if (this.hover != null) {
			this.drawHoveringText(java.util.Arrays.asList(this.hover.split("\n")), mouseX, mouseY);
		}
	}

	private void drawTabs(int mouseX, int mouseY, int acc) {
		int x = this.tabX, y = this.tabY, w = this.tabSpW + this.tabMpW;
		TreasureButtons.roundedRect(x, y, w + 4, 20, 0x22FFFFFF);
		boolean sp = singleplayer();
		int ax = sp ? x + 2 : x + 2 + this.tabSpW;
		TreasureButtons.roundedRect(ax, y + 2, sp ? this.tabSpW : this.tabMpW, 16, 0x33FFFFFF);
		Gui.drawRect(ax + 4, y + 16, ax + (sp ? this.tabSpW : this.tabMpW) - 4, y + 17, acc);
		boolean hSp = !sp && in(mouseX, mouseY, x + 2, y, this.tabSpW, 20);
		boolean hMp = sp && in(mouseX, mouseY, x + 2 + this.tabSpW, y, this.tabMpW, 20);
		this.fontRendererObj.drawStringWithShadow("Singleplayer", x + 2 + 9, y + 6, sp ? 0xFFFFFFFF : (hSp ? 0xFFE8E8E8 : 0xFF9A9AA3));
		this.fontRendererObj.drawStringWithShadow("Multiplayer", x + 2 + this.tabSpW + 9, y + 6, !sp ? 0xFFFFFFFF : (hMp ? 0xFFE8E8E8 : 0xFF9A9AA3));
	}

	private void drawSearch(int acc) {
		if (!this.search.getVisible()) {
			return;
		}
		int x = this.search.xPosition - 6, y = this.search.yPosition - 6, w = this.search.getWidth() + 10;
		TreasureButtons.roundedRect(x, y, w, 20, 0x22FFFFFF);
		if (this.search.isFocused()) {
			TreasureButtons.roundedOutline(x, y, w, 20, (acc & 0x00FFFFFF) | 0x99000000);
		}
		if (this.search.getText().isEmpty() && !this.search.isFocused()) {
			this.fontRendererObj.drawString(singleplayer() ? "Search worlds" : "Search servers", this.search.xPosition, this.search.yPosition, 0xFF7A7A84);
		} else {
			this.search.drawTextBox();
		}
	}

	private void drawRows(int mouseX, int mouseY, int acc) {
		if (this.shown.isEmpty()) {
			String t = count() == 0 ? emptyText() : "Nothing matches \"" + this.search.getText().trim() + "\"";
			this.drawCenteredString(this.fontRendererObj, t, this.px + this.pw / 2, (this.listTop + this.listBottom) / 2 - 4, 0xFF9A9AA3);
			return;
		}
		int rows = visibleRows();
		int y = this.listTop + 1;
		for (int r = 0; r < rows && this.first + r < this.shown.size(); r++, y += ROW_H) {
			int i = this.shown.get(this.first + r);
			boolean on = i == this.selected;
			boolean hov = in(mouseX, mouseY, this.rowX, y, this.rowW, ROW_H - 1);
			if (on) {
				Gui.drawRect(this.rowX, y, this.rowX + this.rowW, y + ROW_H - 1, (acc & 0x00FFFFFF) | 0x24000000);
				Gui.drawRect(this.rowX, y, this.rowX + 2, y + ROW_H - 1, acc);
			} else if (hov) {
				Gui.drawRect(this.rowX, y, this.rowX + this.rowW, y + ROW_H - 1, 0x10FFFFFF);
			}
			GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
			drawIcon(i, this.rowX + 6, y + 2, ICON + 1);

			// right side, from the right edge in: [icon] [right text] [tag]
			int rx = this.rowX + this.rowW - 6;
			int riw = rightIconW();
			if (riw > 0) {
				rx -= riw;
				drawRightIcon(i, rx, y + 8);
				rx -= 6;
			}
			String rt = right(i);
			if (rt != null && !rt.isEmpty()) {
				int w = this.fontRendererObj.getStringWidth(rt);
				rx -= w;
				this.fontRendererObj.drawString(rt, rx, y + 9, 0xFF9A9AA3);
				rx -= 8;
			}
			String tg = tag(i);
			if (tg != null && !tg.isEmpty()) {
				int w = this.fontRendererObj.getStringWidth(tg) + 8;
				rx -= w;
				int tc = tagColor(i);
				TreasureButtons.roundedRect(rx, y + 6, w, 13, (tc & 0x00FFFFFF) | 0x26000000);
				this.fontRendererObj.drawString(tg, rx + 4, y + 9, tc);
				rx -= 8;
			}
			if (hov && mouseX >= rx) {
				String tt = rowTooltip(i);
				if (tt != null && !tt.isEmpty()) this.hover = tt;
			}
			int tx = this.rowX + 6 + ICON + 8;
			int room = Math.max(20, rx - tx);
			this.fontRendererObj.drawStringWithShadow(this.fontRendererObj.trimStringToWidth(name(i), room), tx, y + 4, 0xFFFFFFFF);
			this.fontRendererObj.drawString(trim(details(i), room), tx, y + 14, 0xFF8A8A94);
		}
		// scroll bar
		if (this.shown.size() > rows) {
			int bx = this.px + this.pw - 8, top = this.listTop + 2, h = this.listBottom - this.listTop - 4;
			int th = Math.max(16, h * rows / this.shown.size());
			int ty = top + (h - th) * this.first / Math.max(1, this.shown.size() - rows);
			Gui.drawRect(bx, top, bx + 3, top + h, 0x18FFFFFF);
			Gui.drawRect(bx, ty, bx + 3, ty + th, this.dragBar ? acc : 0x66FFFFFF);
		}
	}

	/** Cuts text (which may have colour codes) to a width, with "..." when it doesn't fit. */
	protected String trim(String s, int w) {
		if (s == null) return "";
		if (this.fontRendererObj.getStringWidth(s) <= w) return s;
		return this.fontRendererObj.trimStringToWidth(s, Math.max(0, w - this.fontRendererObj.getStringWidth("..."))) + "...";
	}

	private void drawBottom() {
		int y = this.py + this.ph - 30;
		int x = this.px + 10;
		int left = Integer.MAX_VALUE;
		for (GuiButton b : this.buttonList) {
			if (b instanceof Action && b.yPosition > this.listBottom) left = Math.min(left, b.xPosition);
		}
		int room = Math.max(20, left - 10 - (x + ICON + 8));
		if (this.selected < 0) {
			this.fontRendererObj.drawString(this.shown.isEmpty() ? "" : (singleplayer() ? "Pick a world" : "Pick a server"), x, y + 9, 0xFF7A7A84);
			return;
		}
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		drawIcon(this.selected, x, y + 2, ICON + 4);
		this.fontRendererObj.drawStringWithShadow(this.fontRendererObj.trimStringToWidth(name(this.selected), room), x + ICON + 10, y + 4, 0xFFFFFFFF);
		this.fontRendererObj.drawString(trim(selectedInfo(this.selected), room), x + ICON + 10, y + 15, 0xFF8A8A94);
	}

	protected static boolean in(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	// ------------------------------------------------------------------ input

	protected void actionPerformed(GuiButton b) throws IOException {
		if (!b.enabled) return;
		switch (b.id) {
		case ID_BACK:
			this.mc.displayGuiScreen(this.parent);
			return;
		case ID_SORT:
			this.sortMode = (this.sortMode + 1) % sortNames().length;
			this.sortBtn.displayString = sortLabel();
			refresh();
			return;
		case ID_NEW:
			onNew();
			return;
		default:
			if (b instanceof Action && (!((Action) b).needsPick || this.selected >= 0)) {
				onAction(b.id, this.selected);
			}
		}
	}

	protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
		super.mouseClicked(mouseX, mouseY, button);
		this.search.mouseClicked(mouseX, mouseY, button);
		if (button != 0) return;
		// tabs
		if (in(mouseX, mouseY, this.tabX + 2, this.tabY, this.tabSpW, 20) && !singleplayer()) {
			click();
			openOther();
			return;
		}
		if (in(mouseX, mouseY, this.tabX + 2 + this.tabSpW, this.tabY, this.tabMpW, 20) && singleplayer()) {
			click();
			openOther();
			return;
		}
		// scroll bar
		if (this.shown.size() > visibleRows() && in(mouseX, mouseY, this.px + this.pw - 11, this.listTop, 9, this.listBottom - this.listTop)) {
			this.dragBar = true;
			dragTo(mouseY);
			return;
		}
		// rows
		if (in(mouseX, mouseY, this.rowX, this.listTop, this.rowW, this.listBottom - this.listTop)) {
			int r = (mouseY - this.listTop - 1) / ROW_H;
			int pos = this.first + r;
			if (r >= 0 && r < visibleRows() && pos < this.shown.size()) {
				int i = this.shown.get(pos);
				long now = EagRuntime.steadyTimeMillis();
				boolean dbl = i == this.lastClickItem && now - this.lastClickAt < 300L;
				this.lastClickItem = i;
				this.lastClickAt = now;
				select(i);
				if (dbl) {
					onPrimary(i);
				}
			}
		}
	}

	protected void mouseClickMove(int mouseX, int mouseY, int button, long time) {
		super.mouseClickMove(mouseX, mouseY, button, time);
		if (this.dragBar) dragTo(mouseY);
	}

	protected void mouseReleased(int mouseX, int mouseY, int state) {
		super.mouseReleased(mouseX, mouseY, state);
		this.dragBar = false;
	}

	private void dragTo(int mouseY) {
		int max = Math.max(0, this.shown.size() - visibleRows());
		float t = (mouseY - this.listTop) / (float) Math.max(1, this.listBottom - this.listTop);
		this.first = Math.round(t * max);
		clampScroll();
	}

	public void handleMouseInput() throws IOException {
		super.handleMouseInput();
		int d = Mouse.getEventDWheel();
		if (d != 0) {
			this.first += d > 0 ? -2 : 2;
			clampScroll();
		}
	}

	protected void keyTyped(char c, int key) throws IOException {
		if (key == Keyboard.KEY_ESCAPE) {
			if (this.search.isFocused() && !this.search.getText().isEmpty()) {
				this.search.setText("");
				refresh();
			} else {
				this.mc.displayGuiScreen(this.parent);
			}
			return;
		}
		if (onKey(c, key)) return;
		if (key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN) {
			if (!this.shown.isEmpty()) {
				int pos = this.shown.indexOf(this.selected);
				pos = pos < 0 ? 0 : Math.max(0, Math.min(this.shown.size() - 1, pos + (key == Keyboard.KEY_UP ? -1 : 1)));
				select(this.shown.get(pos));
			}
			return;
		}
		if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
			if (this.selected >= 0) onPrimary(this.selected);
			return;
		}
		if (!this.search.isFocused() && (c == '/' || (c > ' ' && c != 127 && !GuiScreen.isCtrlKeyDown()))) {
			this.search.setFocused(true); // start typing to search
			if (c == '/') return;
		}
		if (this.search.isFocused() && this.search.textboxKeyTyped(c, key)) {
			refresh();
		}
	}

	public void updateScreen() {
		super.updateScreen();
		this.search.updateCursorCounter();
	}

	public void onGuiClosed() {
		Keyboard.enableRepeatEvents(false);
	}

	/** The other tab (Singleplayer <-> Multiplayer). */
	protected abstract void openOther();

	protected void click() {
		this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}
}
