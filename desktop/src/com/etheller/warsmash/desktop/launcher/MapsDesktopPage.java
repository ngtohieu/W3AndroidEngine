package com.etheller.warsmash.desktop.launcher;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.DownloadsWatcher;
import com.etheller.warsmash.launcher.EpicWar;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.MapDownloads;
import com.etheller.warsmash.launcher.MapFolders;
import com.etheller.warsmash.launcher.MapSources;
import com.etheller.warsmash.launcher.QuestionLayout;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * Get maps on the desktop: EpicWar searched in the launcher's own list; the sites' own pages open in the player's
 * browser, since the launcher has no browser view of its own here. The player saves the map there as always, and
 * while this page is open the launcher watches the Downloads folder for new map files, and only for them, to install
 * what the player saved.
 */
final class MapsDesktopPage {
	private static final int CONSENT_SECONDS = 5;
	private static final long POLL_NANOS = 1_500_000_000L;

	private final LauncherScreen screen;
	private MapSources source = MapSources.EPICWAR;
	private final StringBuilder query = new StringBuilder();
	private String asked = "";
	private int pageNumber = 1;
	private EpicWar.Page lastPage;
	private final List<EpicWar.Result> results = new ArrayList<>();
	private boolean searching;
	private String note;
	private int run;

	private int consentStep;
	private long consentSince;

	private DownloadsWatcher watcher;
	private long lastPoll;
	private volatile boolean installing;
	private String status;
	private boolean statusError;
	/** What failed stays on the bar while the other files that became ready with it are installed. */
	private boolean keepError;
	private MapDownloads.Installed installed;

	MapsDesktopPage(final LauncherScreen screen) {
		this.screen = screen;
	}

	/** The entry of Custom Games: the two notices the first time, the page after. */
	void open() {
		if (!MapSources.FEATURE_ON) {
			this.screen.showMessage(this.screen.s("mapdl_unavailable_title"),
					this.screen.s(MapSources.FEATURE_OFF_REASON));
			return;
		}
		if (!this.screen.preferences.getBoolean(LauncherKeys.KEY_MAPDL_ACCEPTED, false)) {
			this.consentStep = 1;
			this.consentSince = System.nanoTime();
			this.screen.dialog = LauncherScreen.Dialog.MAPDL_CONSENT;
			return;
		}
		this.source = MapSources.EPICWAR.unavailableText() == null ? MapSources.EPICWAR : MapSources.HIVE;
		this.screen.showPage(LauncherScreen.Page.MAPS);
	}

	/** A notice with Agree dimmed and counting down from five, and Decline that works at once. */
	void drawConsent() {
		final Gui g = this.screen.gui;
		final LauncherBoard b = this.screen.board;
		final boolean first = this.consentStep == 1;
		final long left = CONSENT_SECONDS - ((System.nanoTime() - this.consentSince) / 1_000_000_000L);
		final boolean waiting = left > 0;
		final String title = this.screen.s(first ? "mapdl_disclaimer_title" : "mapdl_disclaimer2_title");
		final String text = this.screen.s(first ? "mapdl_disclaimer_text" : "mapdl_disclaimer2_text");
		final String declineLabel = this.screen.s("mapdl_decline");
		final QuestionLayout.Style style = QuestionLayout.Style.desktopNotice(b);
		// Measured with the counting label, the wider one, so that the box does not change when the count ends.
		final QuestionLayout at = this.screen.questionLayout(style, title, text,
				new String[] { declineLabel, this.screen.s("mapdl_agree_wait", CONSENT_SECONDS) });
		final float x = (b.width - at.width) / 2;
		final float y = (b.height - at.height) / 2;
		g.dialog(x, y, at.width, at.height);
		g.lines(title, x + at.textX, y + at.titleY, at.textW, at.titleH, at.titleSize, g.palette.gold, Align.left);
		g.lines(text, x + at.textX, y + at.lineY, at.textW, at.lineH, at.lineSize, g.palette.text, Align.left);
		final float bx = (x + at.width) - style.buttonInset - (2 * at.buttonW) - style.buttonGap;
		boolean decline = g.button("consentNo", declineLabel, bx, y + at.buttonY, at.buttonW, style.buttonH,
				at.buttonText, Gui.TONE_NORMAL);
		final String agreeLabel = waiting ? this.screen.s("mapdl_agree_wait", (int) left) : this.screen.s("mapdl_accept");
		// While it counts the button is off: it takes no click and no Enter key.
		final boolean agree = g.button("consentYes", agreeLabel, bx + at.buttonW + style.buttonGap, y + at.buttonY,
				at.buttonW, style.buttonH, at.buttonText,
				waiting ? Gui.TONE_OFF : this.screen.art.reforged ? Gui.TONE_CONFIRM : Gui.TONE_DOWN)
				|| (!waiting && g.keys.contains(Input.Keys.ENTER));
		if (decline) {
			this.screen.playClick();
			this.screen.dialog = LauncherScreen.Dialog.NONE;
		}
		else if (agree && !waiting) {
			this.screen.playClick();
			if (first) {
				this.consentStep = 2;
				this.consentSince = System.nanoTime();
			}
			else {
				// Both are remembered together: a Decline of the second brings both back.
				this.screen.preferences.edit().putBoolean(LauncherKeys.KEY_MAPDL_ACCEPTED, true).apply();
				this.screen.dialog = LauncherScreen.Dialog.NONE;
				open();
			}
		}
	}

	private void unavailable(final MapSources which, final String text) {
		this.screen.showMessage(this.screen.s("mapdl_unavailable_title"), this.screen.s(text, which.title));
	}

	private void choose(final MapSources which) {
		final String off = which.unavailableText();
		if (off != null) {
			unavailable(which, off);
			return;
		}
		this.source = which;
	}

	/** Leaving the page ends the watching of the Downloads folder. */
	void closed() {
		this.watcher = null;
	}

	void draw() {
		final Gui g = this.screen.gui;
		final LauncherBoard b = this.screen.board;
		final boolean t = b.tablet;
		final float pf = b.pageFrame;
		final MapSources[] sources = MapSources.values();
		final String[] names = { this.screen.s("mapdl_src_epicwar"), this.screen.s("mapdl_src_hive"),
			this.screen.s("mapdl_src_wc3maps") };
		float top = b.contentY;
		final float tabW = (b.contentW - (5 * b.tabGap)) / 6;
		for (int i = 0; i < names.length; i++) {
			if (g.button("mtab" + i, names[i], b.contentX + (i * (tabW + b.tabGap)), top, tabW, b.tabH, b.tabText,
					sources[i] == this.source ? Gui.TONE_DOWN : Gui.TONE_NORMAL)) {
				this.screen.playClick();
				choose(sources[i]);
			}
		}
		top += b.tabH + (t ? 40 : 14);
		final float barH = t ? 124 : 84;
		final float barY = (b.contentY + b.contentH + b.fullExtra()) - barH;
		final float panelH = barY - (t ? 12 : 8) - top;
		g.panel(b.contentX, top, b.contentW, panelH, pf);
		if (this.source == MapSources.EPICWAR) {
			epicWar(b.contentX + pf + 8, top + pf + 8, b.contentW - (2 * pf) - 16, panelH - (2 * pf) - 16);
		}
		else {
			browserPage(b.contentX + pf + 8, top + pf + 8, b.contentW - (2 * pf) - 16, panelH - (2 * pf) - 16);
		}
		bar(b.contentX, barY, b.contentW, barH);
		poll();
	}

	private void epicWar(final float x, final float y, final float w, final float h) {
		final Gui g = this.screen.gui;
		final LauncherBoard b = this.screen.board;
		final boolean t = b.tablet;
		final float fieldH = t ? 96 : 72;
		final float searchW = t ? 300 : 230;
		g.field("mapQuery", this.query, x, y, w - searchW - 16, fieldH, t ? 34 : 26, 60,
				this.screen.s("mapdl_search_hint"));
		final boolean enter = g.focus != null && g.focus.equals("mapQuery") && g.keys.contains(Input.Keys.ENTER);
		if (g.button("mapSearch", this.screen.s("mapdl_search"), (x + w) - searchW, y, searchW, fieldH, t ? 34 : 26,
				Gui.TONE_CONFIRM) || enter) {
			this.screen.playClick();
			search(1, true);
		}
		final float listY = y + fieldH + (t ? 16 : 8);
		final float listH = (y + h) - listY;
		final float rowH = t ? 112 : 96;
		if (this.note != null) {
			g.text(this.note, x + 8, listY, w - 16, rowH, b.body, g.palette.text2, Align.left);
		}
		final int more = this.lastPage != null && this.lastPage.hasNext ? 1 : 0;
		final float offset = g.beginList("mapResults", x, listY, w, listH, (this.results.size() + more) * rowH);
		float rowY = listY - offset;
		final float line = Math.min(rowH * 0.86f, 84);
		final float icon = line * 0.82f;
		for (final EpicWar.Result result : this.results) {
			final int state = g.hit("mapres" + result.id, x, rowY, w, rowH);
			if ((state & Gui.HOVER) != 0) {
				g.image(this.screen.art.image(SkinArt.ROW_HIGHLIGHT), x, rowY, w, rowH, 0.5f);
			}
			g.image(SkinArt.ICON_UMS, x + 8, rowY + ((rowH - icon) / 2), icon, icon);
			g.text(Integer.toString(result.players), x + 8, rowY + ((rowH - icon) / 2), icon, icon, icon * 0.5f,
					g.palette.gold, Align.center);
			final float buttonW = t ? 220 : 170;
			final float buttonH = Math.min(rowH * 0.74f, 76);
			final float textX = x + 8 + icon + 18;
			final float textW = w - (textX - x) - buttonW - (t ? 40 : 30);
			g.text(result.title, textX, rowY + (rowH * 0.06f), textW, rowH * 0.5f, line * 0.5f, g.palette.text,
					Align.left);
			final StringBuilder facts = new StringBuilder();
			for (final String part : new String[] { result.author, result.size,
				result.downloads.isEmpty() ? "" : this.screen.s("mapdl_downloads_short", result.downloads),
				t ? result.category : "", t ? result.date : "" }) {
				if (!part.isEmpty()) {
					facts.append(facts.length() == 0 ? "" : " \u00b7 ").append(part);
				}
			}
			g.text(facts.toString(), textX, rowY + (rowH * 0.5f), textW, rowH * 0.4f, line * 0.34f, g.palette.text2,
					Align.left);
			if (g.button("mapget" + result.id, this.screen.s("mapdl_get"), (x + w) - buttonW - (t ? 30 : 22),
					rowY + ((rowH - buttonH) / 2), buttonW, buttonH, t ? 30 : 24, Gui.TONE_CONFIRM)) {
				this.screen.playClick();
				openInBrowser(result.pageUrl());
			}
			rowY += rowH;
		}
		if (more > 0) {
			final int state = g.hit("mapMore", x, rowY, w, rowH);
			if ((state & Gui.HOVER) != 0) {
				g.image(this.screen.art.image(SkinArt.ROW_HIGHLIGHT), x, rowY, w, rowH, 0.5f);
			}
			g.text(this.screen.s("mapdl_more"), x + 30, rowY, w - 40, rowH, rowH * 0.4f, g.palette.gold, Align.left);
			if ((state & Gui.CLICK) != 0) {
				this.screen.playClick();
				search(this.pageNumber + 1, false);
			}
		}
		g.endList();
	}

	private void browserPage(final float x, final float y, final float w, final float h) {
		final Gui g = this.screen.gui;
		final LauncherBoard b = this.screen.board;
		final boolean t = b.tablet;
		g.lines(this.screen.s("mapdl_desktop_explain"), x + 20, y + 20, w - 40, h * 0.4f, t ? 34 : 26, g.palette.text,
				Align.left);
		final float buttonH = t ? 112 : 96;
		final float buttonW = Math.min(w - 40, t ? 900 : 700);
		if (g.button("mapOpenSite", this.screen.s("mapdl_open_browser", this.source.title), x + 20,
				y + (h * 0.45f), buttonW, buttonH, t ? 36 : 28, Gui.TONE_CONFIRM)) {
			this.screen.playClick();
			openInBrowser(this.source.home);
		}
	}

	private void bar(final float x, final float y, final float w, final float h) {
		final Gui g = this.screen.gui;
		final LauncherBoard b = this.screen.board;
		final boolean t = b.tablet;
		g.panel(x, y, w, h, b.pageFrame);
		final float pad = b.pageInset + 10;
		final float btn = h * 0.64f;
		final String text = this.status != null ? this.status
				: this.watcher != null ? this.screen.s("mapdl_watching") : this.screen.s("mapdl_desktop_hint");
		final float reserve = this.installed != null ? (t ? 440 : 330) + btn + 24 + pad : pad;
		g.fittedText(text, x + pad, y, w - pad - reserve - 20, h, t ? 28 : 21, this.statusError ? 0xFFE0564E : g.palette.text,
				Align.left);
		if (this.installed != null) {
			final float bw = t ? 440 : 330;
			if (g.button("mapOpenInstalled", this.screen.s(this.installed.campaign ? "mapdl_open_campaigns"
					: "mapdl_open_custom"), (x + w) - pad - btn - 12 - bw, y + ((h - btn) / 2), bw, btn, t ? 28 : 22,
					Gui.TONE_CONFIRM)) {
				this.screen.playClick();
				final boolean campaign = this.installed.campaign;
				this.installed = null;
				this.status = null;
				this.screen.showPage(campaign ? LauncherScreen.Page.CUSTOM_CAMPAIGNS : LauncherScreen.Page.CUSTOM);
			}
			if (g.button("mapDismiss", "X", (x + w) - pad - btn, y + ((h - btn) / 2), btn, btn, 28, Gui.TONE_NORMAL)) {
				this.screen.playClick();
				this.installed = null;
				this.status = null;
			}
		}
	}

	private void openInBrowser(final String address) {
		Gdx.net.openURI(address);
		final File downloads = DownloadsWatcher.userDownloads();
		this.watcher = downloads == null ? null : new DownloadsWatcher(downloads, System.currentTimeMillis());
		this.status = null;
		this.statusError = false;
		this.installed = null;
	}

	private void poll() {
		if ((this.watcher == null) || this.installing || ((System.nanoTime() - this.lastPoll) < POLL_NANOS)) {
			return;
		}
		this.lastPoll = System.nanoTime();
		this.watcher.look();
		this.keepError = false;
		installNext(this.watcher);
	}

	/** One after another, also when the page is left meanwhile: a file the watcher gave is not given again. */
	private void installNext(final DownloadsWatcher files) {
		File next = files.next();
		while ((next != null) && MapDownloads.isUnsupportedArchive(next.getName())) {
			failed(this.screen.s("mapdl_archive_unsupported", next.getName()));
			next = files.next();
		}
		if (next == null) {
			return;
		}
		this.installing = true;
		final File file = next;
		final File chosen = this.screen.customFolder();
		final File root = (chosen != null ? chosen : new File("Custom")).getAbsoluteFile();
		root.mkdirs();
		final Thread thread = new Thread(() -> {
			String problem = null;
			List<MapDownloads.Installed> made = null;
			try {
				made = MapDownloads.install(root, file, file.getName());
			}
			catch (final CustomContent.ImportException e) {
				problem = e.problem == CustomContent.Problem.NO_SPACE ? this.screen.noSpaceText(file.getName(), e)
						: this.screen.s(e.problem == CustomContent.Problem.UNREADABLE ? "game_import_unreadable"
								: e.problem == CustomContent.Problem.NO_INFORMATION ? "game_import_no_information"
										: e.problem == CustomContent.Problem.NOT_A_MAP_NAME ? "mapdl_not_a_map"
												: "game_import_failed", file.getName());
				LauncherLog.w("The saved map was not installed: " + file, e);
			}
			catch (final IOException | RuntimeException e) {
				problem = this.screen.s("game_import_failed", file.getName());
				LauncherLog.w("The saved map could not be read: " + file, e);
			}
			final String shown = problem;
			final List<MapDownloads.Installed> result = made;
			Gdx.app.postRunnable(() -> {
				this.installing = false;
				if (shown != null) {
					failed(this.screen.s("mapdl_failed", file.getName(), shown));
				}
				else if ((result != null) && !result.isEmpty()) {
					final MapDownloads.Installed first = result.get(0);
					this.installed = first;
					if (!this.keepError) {
						this.statusError = false;
						this.status = result.size() > 1
								? this.screen.s("mapdl_installed_many", result.size(), file.getName())
								: this.screen.s(first.campaign ? "mapdl_installed_campaign" : "mapdl_installed",
										first.name());
					}
					this.screen.installedFromDownload(first, chosen == null ? root : null);
				}
				installNext(files);
			});
		}, "MapInstall");
		thread.setDaemon(true);
		thread.start();
	}

	private void failed(final String text) {
		this.status = text;
		this.statusError = true;
		this.keepError = true;
	}

	private void search(final int page, final boolean fresh) {
		final String off = MapSources.EPICWAR.unavailableText();
		if (off != null) {
			unavailable(MapSources.EPICWAR, off);
			return;
		}
		if (fresh) {
			this.results.clear();
			this.lastPage = null;
			this.asked = this.query.toString().trim();
		}
		this.pageNumber = page;
		final int mine = ++this.run;
		this.searching = true;
		this.note = this.screen.s("mapdl_searching");
		final String words = this.asked;
		final Thread thread = new Thread(() -> {
			EpicWar.Page found = null;
			MapSources.Unavailable failed = null;
			try {
				found = EpicWar.search(words, EpicWar.Sort.DOWNLOADS, page);
			}
			catch (final MapSources.Unavailable e) {
				failed = e;
				LauncherLog.w("EpicWar search failed", e);
			}
			catch (final IOException | RuntimeException e) {
				failed = new MapSources.Unavailable(MapSources.Why.NETWORK, e.getMessage(), e);
			}
			final EpicWar.Page result = found;
			final MapSources.Unavailable error = failed;
			Gdx.app.postRunnable(() -> {
				if (mine != this.run) {
					return;
				}
				this.searching = false;
				if (error != null) {
					this.note = null;
					unavailable(MapSources.EPICWAR, error.why.text);
					return;
				}
				this.lastPage = result;
				this.results.addAll(result.results);
				this.note = this.results.isEmpty() ? this.screen.s("mapdl_no_results") : null;
			});
		}, "EpicWarSearch");
		thread.setDaemon(true);
		thread.start();
	}

	/** The page's view of what it shows, for a test of the flow. */
	int resultCount() {
		return this.results.size();
	}
}
