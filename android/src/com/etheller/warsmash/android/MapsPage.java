package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.LauncherKeys.KEY_CAMPAIGN;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_CAMPAIGN_FOLDER;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_CUSTOM_CAMPAIGN;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MAP;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MAPDL_ACCEPTED;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MAP_FOLDER;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MISSION;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.EpicWar;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapDownloads;
import com.etheller.warsmash.launcher.MapFolders;
import com.etheller.warsmash.launcher.MapSources;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * Get maps: EpicWar searched in the launcher's own list, and the sites' own pages in a browser view where the player
 * takes the map. The launcher asks the sites for nothing there but what the player's taps ask: the result pages of
 * EpicWar, and the file whose download button the player pressed.
 */
final class MapsPage extends LauncherViews {
	private static final String TAG = LauncherActivity.TAG;

	private MapSources source = MapSources.EPICWAR;
	private String query = "";
	private int pageNumber = 1;
	private EpicWar.Page lastPage;
	private int searchRun;
	private LinearLayout resultRows;
	private TextView resultNote;

	private WebView web;
	private TextView statusText;
	/** The width the status line has beside the progress and the buttons. */
	private float statusBeside;
	private View progressBar;
	private FrameLayout progressTrack;
	private LauncherKit.GlueButton openButton;
	private LauncherKit.GlueButton dismissButton;
	private LauncherKit.GlueButton cancelButton;
	private volatile boolean cancelRequested;
	private volatile boolean downloading;
	private MapDownloads.Installed installed;
	/** Downloads of every launcher of this process that are not over; the interface thread's. */
	private static int running;

	MapsPage(final LauncherActivity activity) {
		super(activity);
	}

	private boolean accepted() {
		return this.activity.preferences.getBoolean(KEY_MAPDL_ACCEPTED, false);
	}

	/** The entry of Custom Games: the two notices the first time, a page of its own after. */
	void open() {
		if (!MapSources.FEATURE_ON) {
			this.activity.dialogs.showMessage(getString(R.string.mapdl_unavailable_title),
					getString(this.activity.getResources().getIdentifier(MapSources.FEATURE_OFF_REASON, "string",
							this.activity.getPackageName())));
			return;
		}
		if (!accepted()) {
			consent(R.string.mapdl_disclaimer_title, R.string.mapdl_disclaimer_text, () -> consent(
					R.string.mapdl_disclaimer2_title, R.string.mapdl_disclaimer2_text, () -> {
						// Both are remembered together: a Decline of the second brings both back.
						this.activity.preferences.edit().putBoolean(KEY_MAPDL_ACCEPTED, true).apply();
						open();
					}));
			return;
		}
		this.source = MapSources.EPICWAR.unavailableText() == null ? MapSources.EPICWAR : MapSources.HIVE;
		showList();
	}

	/**
	 * A notice with Agree and Decline: Agree stays dimmed and counts down from five, so that it is not tapped through;
	 * Decline works at once.
	 */
	private void consent(final int title, final int text, final Runnable agreed) {
		this.activity.dialogs.showQuestion(getString(title), getString(text),
				new CharSequence[] { getString(R.string.mapdl_decline), getString(R.string.mapdl_accept) },
				new Runnable[] { null, agreed }, null);
		final List<LauncherKit.GlueButton> buttons = this.activity.dialogs.questionButtons;
		if (buttons.size() < 2) {
			return;
		}
		final LauncherKit.GlueButton agree = buttons.get(1);
		final CharSequence label = agree.getText();
		agree.setEnabled(false);
		agree.setFocusable(false);
		agree.setText(getString(R.string.mapdl_agree_wait, CONSENT_SECONDS));
		final int[] left = { CONSENT_SECONDS };
		final Runnable tick = new Runnable() {
			@Override
			public void run() {
				if (!agree.isAttachedToWindow()) {
					return;
				}
				if (--left[0] > 0) {
					agree.setText(getString(R.string.mapdl_agree_wait, left[0]));
					agree.postDelayed(this, 1000);
				}
				else {
					agree.setText(label);
					agree.setEnabled(true);
					agree.setFocusable(true);
				}
			}
		};
		agree.postDelayed(tick, 1000);
	}

	static final int CONSENT_SECONDS = 5;

	/** Leaving the page: the browser view and what it holds are given up. */
	void release() {
		this.cancelRequested = true;
		if (this.web != null) {
			final WebView old = this.web;
			this.web = null;
			old.stopLoading();
			old.setDownloadListener(null);
			old.destroy();
		}
	}

	boolean inBrowser() {
		return this.web != null;
	}

	/** The back key inside the browser view: a page back, else the list. */
	void back() {
		if (this.web == null) {
			this.activity.showPage(LauncherActivity.PAGE_CUSTOM);
		}
		else if (this.web.canGoBack()) {
			this.web.goBack();
		}
		else {
			showList();
		}
	}

	private void unavailable(final MapSources which, final String text) {
		final int id = this.activity.getResources().getIdentifier(text, "string", this.activity.getPackageName());
		this.activity.dialogs.showMessage(getString(R.string.mapdl_unavailable_title),
				id != 0 ? getString(id, which.title) : which.title);
	}

	private FrameLayout shellFor() {
		return this.activity.homePage.shell(LauncherActivity.RAIL_CUSTOM);
	}

	private void chooseSource(final MapSources which) {
		final String off = which.unavailableText();
		if (off != null) {
			unavailable(which, off);
			return;
		}
		this.source = which;
		if (which == MapSources.EPICWAR) {
			showList();
		}
		else {
			showBrowser(which.home);
		}
	}

	// ------------------------------------------------------------------ EpicWar list

	private void showList() {
		release();
		this.cancelRequested = false;
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout view = shellFor();
		final float extra = b.fullExtra();
		final FrameLayout content = content(view, extra);
		float top = addTabs(content, new int[] { R.string.mapdl_src_epicwar, R.string.mapdl_src_hive,
			R.string.mapdl_src_wc3maps }, this.source.ordinal(), tab -> chooseSource(MapSources.values()[tab]));
		final float fieldH = t ? 96 : 72;
		final float searchW = t ? 300 : 230;
		final EditText field = searchField(t ? 34 : 26);
		field.setText(this.query);
		place(content, field, 0, top, b.contentW - searchW - 16, fieldH);
		final LauncherKit.GlueButton go = button(getString(R.string.mapdl_search), fieldH, t ? 34 : 26,
				v -> search(field.getText().toString(), 1, true));
		go.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		place(content, go, b.contentW - searchW, top, searchW, fieldH);
		field.setOnEditorActionListener((v, action, event) -> {
			if (action == EditorInfo.IME_ACTION_SEARCH) {
				go.performClick();
			}
			return true;
		});
		top += fieldH + (t ? 16 : 8);
		final float listH = b.contentH + extra - top;
		final FrameLayout panel = framed(content, 0, top, b.contentW, listH);
		final float frame = b.pageInset;
		this.resultRows = scrollList(panel, frame, frame, b.contentW - (2 * frame), listH - (2 * frame));
		this.resultNote = text(getString(R.string.mapdl_no_results), b.body, this.activity.art.text2());
		this.resultNote.setVisibility(View.GONE);
		place(panel, this.resultNote, frame + 8, frame + 8, b.contentW - (2 * frame) - 16, -1);
		this.activity.setPage(view, LauncherActivity.PAGE_MAPS);
		if (this.lastPage != null) {
			fillResults(this.lastPage, false);
		}
	}

	private EditText searchField(final float size) {
		final boolean t = this.activity.board.tablet;
		final EditText field = new EditText(this.activity);
		field.setBackground(editFrame(t ? 14 : 8));
		field.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * this.activity.scale);
		field.setTextColor(this.activity.art.text());
		field.setHintTextColor(LauncherKit.DISABLED);
		field.setHint(R.string.mapdl_search_hint);
		field.setTypeface(this.activity.art.font());
		field.setSingleLine(true);
		field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
		field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
		final int pad = px(t ? 24 : 14);
		field.setPadding(pad, 0, pad, 0);
		field.setGravity(Gravity.CENTER_VERTICAL);
		return field;
	}

	private void search(final String text, final int page, final boolean fresh) {
		final String off = MapSources.EPICWAR.unavailableText();
		if (off != null) {
			unavailable(MapSources.EPICWAR, off);
			return;
		}
		this.query = text.trim();
		this.pageNumber = page;
		final int run = ++this.searchRun;
		final int generation = this.activity.generation;
		if (fresh) {
			this.resultRows.removeAllViews();
			this.lastPage = null;
		}
		this.resultNote.setText(R.string.mapdl_searching);
		this.resultNote.setTextColor(this.activity.art.text2());
		this.resultNote.setVisibility(View.VISIBLE);
		final String asked = this.query;
		new Thread(() -> {
			EpicWar.Page found = null;
			MapSources.Unavailable failed = null;
			try {
				found = EpicWar.search(asked, EpicWar.Sort.DOWNLOADS, page);
			}
			catch (final MapSources.Unavailable e) {
				failed = e;
				Log.w(TAG, "EpicWar search failed", e);
			}
			catch (final IOException | RuntimeException e) {
				failed = new MapSources.Unavailable(MapSources.Why.NETWORK, e.getMessage(), e);
			}
			final EpicWar.Page result = found;
			final MapSources.Unavailable error = failed;
			this.activity.runOnUiThread(() -> {
				if ((run != this.searchRun) || (generation != this.activity.generation)) {
					return;
				}
				if (error != null) {
					this.resultNote.setVisibility(View.GONE);
					unavailable(MapSources.EPICWAR, error.why.text);
					return;
				}
				this.lastPage = result;
				fillResults(result, page > 1);
			});
		}, "EpicWarSearch").start();
	}

	private void fillResults(final EpicWar.Page page, final boolean append) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float rowH = t ? 112 : 96;
		final float rowW = b.contentW - (2 * b.pageInset);
		if (!append) {
			this.resultRows.removeAllViews();
		}
		else if (this.resultRows.getChildCount() > 0) {
			// The "More" row of the last page gives way to the maps of the next.
			final View last = this.resultRows.getChildAt(this.resultRows.getChildCount() - 1);
			if ("more".equals(last.getTag())) {
				this.resultRows.removeView(last);
			}
		}
		this.resultNote.setVisibility(page.results.isEmpty() && this.resultRows.getChildCount() == 0 ? View.VISIBLE
				: View.GONE);
		this.resultNote.setText(R.string.mapdl_no_results);
		for (final EpicWar.Result result : page.results) {
			this.resultRows.addView(resultRow(result, rowW, rowH), new LinearLayout.LayoutParams(MATCH, px(rowH)));
		}
		if (page.hasNext) {
			final TextView more = text(getString(R.string.mapdl_more), rowH * 0.4f, this.activity.art.gold());
			more.setGravity(Gravity.CENTER_VERTICAL);
			more.setPadding(px(30), 0, 0, 0);
			more.setTag("more");
			onTap(more, false, v -> search(this.query, this.pageNumber + 1, false));
			this.resultRows.addView(more, new LinearLayout.LayoutParams(MATCH, px(rowH)));
		}
	}

	private View resultRow(final EpicWar.Result result, final float w, final float rowH) {
		final boolean t = this.activity.board.tablet;
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final float line = Math.min(rowH * 0.86f, 84);
		final float icon = line * 0.82f;
		final FrameLayout mark = new FrameLayout(this.activity);
		mark.addView(image(SkinArt.ICON_UMS, ImageView.ScaleType.FIT_CENTER), new FrameLayout.LayoutParams(MATCH, MATCH));
		final TextView players = text(Integer.toString(result.players), icon * 0.5f, this.activity.art.gold());
		players.setGravity(Gravity.CENTER);
		mark.addView(players, new FrameLayout.LayoutParams(MATCH, MATCH));
		row.addView(mark, new LinearLayout.LayoutParams(px(icon), px(icon)));
		final LinearLayout texts = new LinearLayout(this.activity);
		texts.setOrientation(LinearLayout.VERTICAL);
		texts.setGravity(Gravity.CENTER_VERTICAL);
		final TextView title = fitWidth(text(result.title, line * 0.5f, this.activity.art.text()), 0.7f);
		title.setSingleLine(true);
		title.setEllipsize(TextUtils.TruncateAt.END);
		texts.addView(title, new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		final StringBuilder facts = new StringBuilder();
		for (final String part : new String[] { result.author.isEmpty() ? "" : result.author, result.size,
			result.downloads.isEmpty() ? "" : getString(R.string.mapdl_downloads_short, result.downloads),
			t ? result.category : "", t ? result.date : "" }) {
			if (!part.isEmpty()) {
				facts.append(facts.length() == 0 ? "" : " \u00b7 ").append(part);
			}
		}
		final TextView detail = text(facts, line * 0.34f, this.activity.art.text2());
		detail.setSingleLine(true);
		detail.setEllipsize(TextUtils.TruncateAt.END);
		texts.addView(detail, new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		final LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
		textParams.leftMargin = px(18);
		row.addView(texts, textParams);
		final float buttonH = Math.min(rowH * 0.74f, 76);
		final LauncherKit.GlueButton get = button(getString(R.string.mapdl_get), buttonH, t ? 30 : 24,
				v -> showBrowser(result.pageUrl()));
		get.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		final LinearLayout.LayoutParams getParams = new LinearLayout.LayoutParams(px(t ? 220 : 170), px(buttonH));
		getParams.leftMargin = px(12);
		row.addView(get, getParams);
		row.setContentDescription(result.title);
		return row;
	}

	// ------------------------------------------------------------------ Browser view

	private void showBrowser(final String address) {
		release();
		this.cancelRequested = false;
		this.installed = null;
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout view = shellFor();
		final float extra = b.fullExtra();
		final FrameLayout content = content(view, extra);
		final float full = b.contentH + extra;
		final float barH = t ? 124 : 84;
		final float toolH = b.tabH;
		final float gap = b.tabGap;
		final float sq = toolH;
		// Tools: back, forward, reload, the sites, and the way out to the list.
		float x = 0;
		final LauncherKit.GlueButton prev = button("<", toolH, b.tabText, v -> {
			if ((this.web != null) && this.web.canGoBack()) {
				this.web.goBack();
			}
		});
		prev.setContentDescription(getString(R.string.mapdl_back));
		place(content, prev, x, 0, sq, toolH);
		x += sq + gap;
		final LauncherKit.GlueButton next = button(">", toolH, b.tabText, v -> {
			if ((this.web != null) && this.web.canGoForward()) {
				this.web.goForward();
			}
		});
		next.setContentDescription(getString(R.string.mapdl_forward));
		place(content, next, x, 0, sq, toolH);
		x += sq + gap;
		final float reloadW = t ? 220 : 170;
		final LauncherKit.GlueButton reload = button(getString(R.string.mapdl_reload), toolH, b.tabText, v -> {
			if (this.web != null) {
				this.web.reload();
			}
		});
		place(content, reload, x, 0, reloadW, toolH);
		x += reloadW + gap;
		final MapSources[] sites = { MapSources.HIVE, MapSources.WC3MAPS, MapSources.EPICWAR };
		final LauncherKit.GlueButton[] siteTabs = new LauncherKit.GlueButton[sites.length];
		final int[] names = { R.string.mapdl_src_hive, R.string.mapdl_src_wc3maps, R.string.mapdl_src_epicwar };
		final float closeW = sq;
		final float siteW = (b.contentW - x - closeW - (sites.length * gap)) / sites.length;
		for (int i = 0; i < sites.length; i++) {
			final MapSources site = sites[i];
			final LauncherKit.GlueButton tab = button(getString(names[i]), toolH, b.tabText, v -> {
				chooseInBrowser(site);
				for (int k = 0; k < siteTabs.length; k++) {
					siteTabs[k].setSelected(sites[k] == this.source);
				}
			});
			siteTabs[i] = tab;
			tab.setSelected(site == this.source);
			place(content, tab, x, 0, siteW, toolH);
			x += siteW + gap;
		}
		final LauncherKit.GlueButton close = button("", toolH, b.tabText, v -> showList());
		close.setTone(LauncherKit.GlueButton.TONE_DANGER);
		close.setGlyph(LauncherKit.GlueButton.GLYPH_CROSS);
		close.setContentDescription(getString(R.string.mapdl_close_browser));
		place(content, close, b.contentW - closeW, 0, closeW, toolH);

		final float webTop = toolH + (t ? 12 : 8);
		final float webH = full - webTop - barH - (t ? 12 : 8);
		final FrameLayout holder = framed(content, 0, webTop, b.contentW, webH);
		final float frame = b.pageInset;
		this.web = new WebView(this.activity);
		configure(this.web);
		holder.addView(this.web, frameParams(frame, frame, b.contentW - (2 * frame), webH - (2 * frame)));
		buildBar(content, full - barH, barH);
		this.activity.setPage(view, LauncherActivity.PAGE_MAPS);
		this.web.loadUrl(address);
	}

	private void chooseInBrowser(final MapSources site) {
		final String off = site.unavailableText();
		if (off != null) {
			unavailable(site, off);
			return;
		}
		this.source = site;
		if (site == MapSources.EPICWAR) {
			showList();
		}
		else if (this.web != null) {
			if (!this.downloading) {
				clearStatus();
			}
			this.web.loadUrl(site.home);
		}
	}

	private void configure(final WebView view) {
		final WebSettings settings = view.getSettings();
		settings.setJavaScriptEnabled(true);
		settings.setDomStorageEnabled(true);
		settings.setAllowFileAccess(false);
		settings.setAllowContentAccess(false);
		settings.setSupportMultipleWindows(false);
		settings.setJavaScriptCanOpenWindowsAutomatically(false);
		settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
		CookieManager.getInstance().setAcceptCookie(true);
		CookieManager.getInstance().setAcceptThirdPartyCookies(view, true);
		view.setBackgroundColor(android.graphics.Color.WHITE);
		view.setWebChromeClient(new WebChromeClient());
		view.setWebViewClient(new WebViewClient() {
			@Override
			public boolean shouldOverrideUrlLoading(final WebView v, final WebResourceRequest request) {
				// Only web pages open here; an intent or file address a page tries is dropped.
				final String scheme = request.getUrl().getScheme();
				return !"https".equals(scheme) && !"http".equals(scheme);
			}
		});
		view.setDownloadListener((url, userAgent, disposition, mime, length) -> {
			final String name = MapDownloads.fileName(url, disposition);
			final String referer = this.web != null ? this.web.getUrl() : null;
			final String cookies = CookieManager.getInstance().getCookie(url);
			this.activity.runOnUiThread(() -> startDownload(url, userAgent, cookies, referer, name, length));
		});
	}

	private void buildBar(final FrameLayout content, final float y, final float h) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout bar = framed(content, 0, y, b.contentW, h);
		final float pad = b.pageInset + 10;
		final float btn = h * 0.64f;
		this.statusText = text(getString(R.string.mapdl_browser_hint), t ? 30 : 22, this.activity.art.text());
		this.statusText.setSingleLine(false);
		this.statusText.setMaxLines(2);
		this.statusText.setEllipsize(TextUtils.TruncateAt.END);
		final float reserve = (t ? 520 : 380) + btn;
		this.statusBeside = b.contentW - pad - reserve;
		// The hint has the bar for itself; only a download's line shares it with its progress and its buttons.
		place(bar, this.statusText, pad, 0, b.contentW - (2 * pad), h);
		this.statusText.setGravity(Gravity.CENTER_VERTICAL);
		this.progressTrack = new FrameLayout(this.activity);
		this.progressTrack.setBackgroundColor(android.graphics.Color.argb(0x99, 0, 0, 0));
		this.progressBar = new View(this.activity);
		this.progressBar.setBackgroundColor(this.activity.art.gold());
		this.progressTrack.addView(this.progressBar, new FrameLayout.LayoutParams(0, MATCH));
		this.progressTrack.setVisibility(View.GONE);
		place(bar, this.progressTrack, b.contentW - reserve - pad, (h / 2) - 9, (t ? 380 : 260), 18);
		this.openButton = button(getString(R.string.mapdl_open_custom), btn, t ? 28 : 22, v -> openInstalled());
		this.openButton.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		this.openButton.setVisibility(View.GONE);
		place(bar, this.openButton, b.contentW - pad - btn - 12 - (t ? 440 : 330), (h - btn) / 2, t ? 440 : 330, btn);
		this.dismissButton = button("", btn, 20, v -> clearStatus());
		this.dismissButton.setTone(LauncherKit.GlueButton.TONE_PLAIN);
		this.dismissButton.setGlyph(LauncherKit.GlueButton.GLYPH_CROSS);
		this.dismissButton.setContentDescription(getString(R.string.mapdl_dismiss));
		this.dismissButton.setVisibility(View.GONE);
		place(bar, this.dismissButton, b.contentW - pad - btn, (h - btn) / 2, btn, btn);
		this.cancelButton = button("", btn, 20, v -> this.cancelRequested = true);
		this.cancelButton.setTone(LauncherKit.GlueButton.TONE_DANGER);
		this.cancelButton.setGlyph(LauncherKit.GlueButton.GLYPH_CROSS);
		this.cancelButton.setContentDescription(getString(R.string.mapdl_cancel));
		this.cancelButton.setVisibility(View.GONE);
		place(bar, this.cancelButton, b.contentW - pad - btn, (h - btn) / 2, btn, btn);
	}

	private void clearStatus() {
		this.installed = null;
		final LauncherBoard b = this.activity.board;
		statusWidth(b.contentW - (2 * (b.pageInset + 10)));
		this.statusText.setText(R.string.mapdl_browser_hint);
		this.statusText.setTextColor(this.activity.art.text());
		this.openButton.setVisibility(View.GONE);
		this.dismissButton.setVisibility(View.GONE);
	}

	private void statusWidth(final float width) {
		this.statusText.getLayoutParams().width = px(width);
		this.statusText.requestLayout();
	}

	private void setBar(final CharSequence text, final int color, final boolean busy, final boolean done) {
		statusWidth(this.statusBeside);
		this.statusText.setText(text);
		this.statusText.setTextColor(color);
		this.progressTrack.setVisibility(busy ? View.VISIBLE : View.GONE);
		this.cancelButton.setVisibility(busy ? View.VISIBLE : View.GONE);
		this.openButton.setVisibility(done ? View.VISIBLE : View.GONE);
		this.dismissButton.setVisibility(busy ? View.GONE : View.VISIBLE);
	}

	private void showProgress(final String name, final long done, final long total) {
		if ((this.statusText == null) || (this.web == null)) {
			return;
		}
		final boolean known = total > 0;
		final int percent = known ? (int) Math.min(100, (done * 100) / total) : 0;
		this.statusText.setText(known ? getString(R.string.mapdl_downloading, name, percent)
				: getString(R.string.mapdl_downloading_unknown, name,
						android.text.format.Formatter.formatShortFileSize(this.activity, done)));
		final ViewGroup.LayoutParams params = this.progressBar.getLayoutParams();
		params.width = known ? (int) ((this.progressTrack.getWidth() * (long) percent) / 100) : this.progressTrack.getWidth() / 3;
		this.progressBar.setLayoutParams(params);
	}

	/** The file a page's download goes to; one that is there at the start of the app was cut off with it. */
	static File downloadFile(final Context context) {
		// Not in the cache folder: a download fills the storage, and Android then empties that folder under it.
		return new File(com.etheller.warsmash.launcher.KeptFolder.of(context.getNoBackupFilesDir(), context.getCacheDir(),
				"mapdl"), "download.part");
	}

	static boolean isDownloading() {
		return running > 0;
	}

	private void startDownload(final String url, final String userAgent, final String cookies, final String referer,
			final String name, final long length) {
		if (this.statusText == null) {
			return;
		}
		if (this.downloading) {
			// One at a time: the one that runs is named again.
			Toast.makeText(this.activity, this.statusText.getText(), Toast.LENGTH_SHORT).show();
			return;
		}
		if (MapDownloads.isUnsupportedArchive(name)) {
			setBar(getString(R.string.mapdl_archive_unsupported, name), ERROR, false, false);
			return;
		}
		if (!MapDownloads.isWorthFetching(name)) {
			setBar(getString(R.string.mapdl_not_a_map, name.isEmpty() ? url : name), ERROR, false, false);
			return;
		}
		this.downloading = true;
		running++;
		this.cancelRequested = false;
		setBar(getString(R.string.mapdl_downloading, name, 0), this.activity.art.text(), true, false);
		showProgress(name, 0, length);
		final File temp = downloadFile(this.activity);
		final Map<String, String> headers = new HashMap<>();
		if (userAgent != null) {
			headers.put("User-Agent", userAgent);
		}
		if (cookies != null) {
			headers.put("Cookie", cookies);
		}
		if (referer != null) {
			headers.put("Referer", referer);
		}
		final int generation = this.activity.generation;
		new Thread(() -> {
			String problem = null;
			List<MapDownloads.Installed> made = null;
			boolean cancelled = false;
			try {
				MapDownloads.download(url, headers, temp, () -> this.cancelRequested,
						(done, total) -> this.activity.runOnUiThread(() -> {
							if (generation == this.activity.generation) {
								showProgress(name, done, total > 0 ? total : length);
							}
						}), MapDownloads.limitFor(name));
				final File chosen = this.activity.customContent.folder();
				final File root = chosen != null ? chosen : new File(EngineResources.appFolder(this.activity), "custom");
				if (chosen == null) {
					root.mkdirs();
				}
				made = MapDownloads.install(root, temp, name);
				if (chosen == null) {
					final File custom = root;
					this.activity.runOnUiThread(() -> {
						new EngineSettings(this.activity).setCustomFolder(custom);
						this.activity.reloadContent();
					});
				}
			}
			catch (final MapDownloads.Cancelled e) {
				cancelled = true;
			}
			catch (final CustomContent.ImportException e) {
				problem = e.problem == CustomContent.Problem.NO_SPACE ? noSpaceText(name, e)
						: e.problem == CustomContent.Problem.NOT_A_MAP_NAME ? getString(R.string.mapdl_not_a_map, name)
								: LauncherText.get(e.problem.mapText, name);
				Log.w(TAG, "The downloaded map was not installed: " + name, e);
			}
			catch (final IOException | RuntimeException e) {
				problem = getString(R.string.game_import_failed, name);
				Log.w(TAG, "The map could not be downloaded: " + name, e);
			}
			finally {
				MapDownloads.discard(temp);
			}
			final String shown = problem;
			final boolean stopped = cancelled;
			final List<MapDownloads.Installed> result = made;
			this.activity.runOnUiThread(() -> {
				this.downloading = false;
				running--;
				if (this.activity.isDestroyed() || (this.statusText == null) || (this.web == null)) {
					if (result != null) {
						for (final MapDownloads.Installed each : result) {
							remember(each);
						}
					}
					return;
				}
				if (stopped) {
					setBar(getString(R.string.mapdl_cancelled), this.activity.art.text2(), false, false);
				}
				else if (shown != null) {
					setBar(getString(R.string.mapdl_failed, name, shown), ERROR, false, false);
				}
				else if ((result != null) && !result.isEmpty()) {
					// An archive of maps and a campaign puts each in its place; the campaign is the one shown and opened.
					MapDownloads.Installed first = result.get(0);
					for (final MapDownloads.Installed each : result) {
						remember(each);
						if (each.campaign) {
							first = each;
						}
					}
					this.installed = first;
					this.openButton.setText(getString(first.campaign ? R.string.mapdl_open_campaigns
							: R.string.mapdl_open_custom));
					setBar(result.size() > 1 ? getString(R.string.mapdl_installed_many, result.size(), name)
							: getString(first.campaign ? R.string.mapdl_installed_campaign : R.string.mapdl_installed,
									first.name()), this.activity.art.text(), false, true);
				}
			});
		}, "MapDownload").start();
	}

	private String noSpaceText(final String name, final CustomContent.ImportException e) {
		if (e.needed <= 0) {
			return getString(R.string.game_import_no_space_unknown, name,
					android.text.format.Formatter.formatShortFileSize(this.activity, e.free));
		}
		return getString(R.string.game_import_no_space, name,
				android.text.format.Formatter.formatShortFileSize(this.activity, e.needed),
				android.text.format.Formatter.formatShortFileSize(this.activity, e.free));
	}

	/** The next visit to Custom Games finds the map: its list is read again with its folder open. */
	private void remember(final MapDownloads.Installed made) {
		if (made.campaign) {
			this.activity.preferences.edit().putInt(KEY_CAMPAIGN, CampaignCatalog.CUSTOM_CAMPAIGN)
					.putString(KEY_CUSTOM_CAMPAIGN, made.name()).remove(KEY_MISSION)
					.remove(KEY_CAMPAIGN_FOLDER).apply();
			this.activity.reloadContent();
			return;
		}
		this.activity.mapFilter.clear();
		this.activity.preferences.edit().putString(KEY_MAP, made.gamePath())
				.putString(KEY_MAP_FOLDER, MapFolders.idOf(made.gamePath())).apply();
		this.activity.customPage.forget();
	}

	private void openInstalled() {
		final MapDownloads.Installed made = this.installed;
		release();
		this.activity.showPage(made != null && made.campaign ? LauncherActivity.PAGE_CUSTOM_CAMPAIGNS
				: LauncherActivity.PAGE_CUSTOM);
	}
}
