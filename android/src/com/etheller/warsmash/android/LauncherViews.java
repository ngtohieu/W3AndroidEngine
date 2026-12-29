package com.etheller.warsmash.android;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.PaintDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.QuestionLayout;
import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.MapFilter;
import com.etheller.warsmash.launcher.MapFolders;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.MapListCache;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.SmallCaps;

/**
 * The views the launcher's pages are made of: placed in the design's pixels of the activity's board and drawn
 * with the skin's art it prepared.
 */
abstract class LauncherViews {
	static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
	static final int ERROR = Color.rgb(0xE0, 0x56, 0x4E);

	final LauncherActivity activity;

	LauncherViews(final LauncherActivity activity) {
		this.activity = activity;
	}

	String getString(final int id) {
		return this.activity.getString(id);
	}

	String getString(final int id, final Object... formatArgs) {
		return this.activity.getString(id, formatArgs);
	}

	/** A launcher text looked up by its resource name, as the desktop launcher names it. */
	String stringNamed(final String name) {
		final int id = this.activity.getResources().getIdentifier(name, "string", this.activity.getPackageName());
		if (id == 0) {
			throw new IllegalArgumentException("No launcher text " + name);
		}
		return this.activity.getString(id);
	}

	/** What a map's issue is told with: the sentence, or the few words that stand beside the map in a list. */
	String issueText(final MapIssue issue, final boolean tag) {
		final String name = tag ? issue.tag : issue.message;
		final int id = this.activity.getResources().getIdentifier(name, "string", this.activity.getPackageName());
		return id != 0 ? this.activity.getString(id) : issue.english;
	}

	int px(final float design) {
		return this.activity.px(design);
	}

	/** A tappable view that clicks like the glue buttons: big for the main menu choices, the mouse click else. */
	static void onTap(final View view, final boolean main, final View.OnClickListener listener) {
		view.setOnClickListener(v -> {
			if (LauncherKit.clicks != null) {
				LauncherKit.clicks.play(main);
			}
			listener.onClick(v);
		});
	}

	void place(final FrameLayout parent, final View view, final float x, final float y, final float w,
			final float h) {
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
				w < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : px(w), h < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : px(h));
		params.leftMargin = px(x);
		params.topMargin = px(y);
		parent.addView(view, params);
	}

	TextView text(final CharSequence value, final float size, final int color) {
		final TextView view = new TextView(this.activity);
		view.setText(value);
		view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * this.activity.scale);
		view.setTextColor(color);
		view.setTypeface(this.activity.art != null ? this.activity.art.font() : null);
		view.setIncludeFontPadding(false);
		view.setSingleLine(true);
		view.setEllipsize(TextUtils.TruncateAt.END);
		view.setShadowLayer(1, size * this.activity.scale * 0.07f, size * this.activity.scale * 0.07f, Color.BLACK);
		return view;
	}

	/**
	 * A text wider than its box shrinks, down to the given part of its size, before it is cut with an ellipsis. The
	 * width is only known once the box is laid out, so the size follows the layout.
	 */
	TextView fitWidth(final TextView view, final float smallest) {
		final float full = view.getTextSize();
		view.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
			final int room = right - left - view.getPaddingLeft() - view.getPaddingRight();
			final CharSequence shown = view.getText();
			if ((room <= 0) || (shown.length() == 0)) {
				return;
			}
			final TextPaint paint = new TextPaint(view.getPaint());
			// Scaling by the missing share alone can leave it a little too wide, and then it is cut anyway.
			final float size = FittedLine.size(new QuestionLayout.Measure() {
				@Override
				public float height(final String text, final float width, final float textSize) {
					throw new UnsupportedOperationException();
				}

				@Override
				public float width(final String text, final float textSize) {
					paint.setTextSize(textSize);
					return paint.measureText(text);
				}
			}, shown.toString(), room, full, smallest);
			if (Math.abs(size - view.getTextSize()) > 0.5f) {
				view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
			}
		});
		return view;
	}

	/** The text in MasterFontBold, as the Reforged interface sets its headings and names. */
	TextView boldText(final CharSequence value, final float size, final int color) {
		final TextView view = text(value, size, color);
		view.setTypeface(this.activity.art != null ? this.activity.art.fontBold() : null);
		return view;
	}

	/** The text in small capitals: every small letter a capital of {@link SmallCaps#SCALE} of the size. */
	static CharSequence smallCaps(final CharSequence value) {
		final StringBuilder capitals = new StringBuilder();
		final List<SmallCaps.Run> runs = SmallCaps.runs(value.toString());
		for (final SmallCaps.Run run : runs) {
			capitals.append(run.text);
		}
		final SpannableString spanned = new SpannableString(capitals);
		int at = 0;
		for (final SmallCaps.Run run : runs) {
			if (run.small) {
				spanned.setSpan(new RelativeSizeSpan(SmallCaps.SCALE), at, at + run.text.length(),
						Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			}
			at += run.text.length();
		}
		return spanned;
	}

	/** A few lines of text that wrap within their width. */
	TextView lines(final CharSequence value, final float size, final int color, final int maxLines) {
		final TextView view = text(value, size, color);
		view.setSingleLine(false);
		view.setMaxLines(maxLines);
		view.setLineSpacing(0, 1.15f);
		return view;
	}

	LauncherKit.GlueButton button(final CharSequence label, final float height, final float textSize,
			final View.OnClickListener listener) {
		final LauncherKit.GlueButton button = new LauncherKit.GlueButton(this.activity, this.activity.art, px(height),
				textSize * this.activity.scale);
		button.setText(label);
		button.setOnClickListener(listener);
		fitLabel(button, height, textSize);
		return button;
	}

	/** A label longer than the button shrinks to leave the frame's rim free instead of running into it. */
	void fitLabel(final LauncherKit.GlueButton button, final float height, final float textSize) {
		final int rim = Math.round(px(height) * 0.18f);
		button.setPadding(rim, 0, rim, 0);
		button.setHorizontallyScrolling(false);
		final int fullSize = Math.round(textSize * this.activity.scale);
		button.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1, Math.round(fullSize * 0.6f)), fullSize, 1,
				TypedValue.COMPLEX_UNIT_PX);
	}

	/** The height of an action button with its holder in the Classic skin; the blue button keeps the given height. */
	float actionH(final float inner) {
		return this.activity.art.reforged() || (this.activity.art.bitmap(SkinArt.HOLDER) == null) ? inner
				: inner / (1 - (2 * SkinArt.HOLDER_RIM));
	}

	/** A dialog or card action button: in the Classic skin it sits in the stone holder, whose place is {@link #actionH}. */
	LauncherKit.GlueButton actionButton(final CharSequence label, final float inner, final float textSize,
			final View.OnClickListener listener) {
		final LauncherKit.GlueButton button = button(label, actionH(inner), textSize, listener);
		button.setHolder();
		if (button.holderRim() > 0) {
			final int rim = Math.round(button.holderRim() + (px(inner) * 0.18f));
			button.setPadding(rim, 0, rim, 0);
		}
		return button;
	}

	String glue(final String key, final String fallback) {
		return GlueText.shown(key, this.activity.art.string(key, null), fallback);
	}

	/** The game data's text for the key; when it has none, the launcher's own text in the game language. */
	String glue(final String key) {
		return glue(key, this.activity.glueFallback(key));
	}

	/** A vertical or horizontal gradient with stops, which GradientDrawable cannot place. */
	static Drawable gradient(final boolean vertical, final int[] colors, final float[] stops) {
		final PaintDrawable drawable = new PaintDrawable();
		drawable.setShape(new RectShape());
		drawable.setShaderFactory(new ShapeDrawable.ShaderFactory() {
			@Override
			public Shader resize(final int width, final int height) {
				return new LinearGradient(0, 0, vertical ? 0 : width, vertical ? height : 0, colors, stops,
						Shader.TileMode.CLAMP);
			}
		});
		return drawable;
	}

	Drawable panelFrame(final float border, final int fill) {
		return new LauncherKit.FrameDrawable(this.activity.art.bitmap(SkinArt.PANEL_BORDER), px(border)).filled(fill)
				.fillInset(px(border * 0.35f)).fallback(Color.argb(0xEB, 0x03, 0x04, 0x0A))
				.line(this.activity.art.line());
	}

	FrameLayout.LayoutParams frameParams(final float x, final float y, final float w, final float h) {
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(px(w), px(h));
		params.leftMargin = px(x);
		params.topMargin = px(y);
		return params;
	}

	/** A row of tab buttons over the page content, as wide as six would be; the chosen one stays pressed. */
	float addTabs(final FrameLayout content, final int[] labels, final int selected,
			final IntConsumer open) {
		final LauncherBoard b = this.activity.board;
		final int slots = Math.max(6, labels.length);
		final java.util.List<LauncherKit.GlueButton> buttons = new java.util.ArrayList<>();
		final int rims = 2 * Math.round(px(b.tabH) * 0.18f);
		final TextView measured = text("", b.tabText, Color.WHITE);
		final float[] needs = new float[labels.length];
		for (int i = 0; i < needs.length; i++) {
			needs[i] = (measured.getPaint().measureText(getString(labels[i])) + rims + 2) / this.activity.scale;
		}
		final float[] widths = FittedLine.tabs(needs,
				(labels.length * (b.contentW - ((slots - 1) * b.tabGap))) / slots);
		float x = 0;
		for (int i = 0; i < labels.length; i++) {
			final int tab = i;
			final LauncherKit.GlueButton button = button(getString(labels[i]), b.tabH, b.tabText,
					v -> open.accept(tab));
			button.setSelected(i == selected);
			place(content, button, x, 0, widths[i], b.tabH);
			x += widths[i] + b.tabGap;
			buttons.add(button);
		}
		// The tabs of a row share one text size: the one that lets every label fit between the rims of its tab.
		float fit = 1;
		for (int i = 0; i < widths.length; i++) {
			final LauncherKit.GlueButton button = buttons.get(i);
			final float wide = button.getPaint().measureText(button.getText().toString());
			fit = Math.min(fit, wide > 0 ? (px(widths[i]) - rims) / wide : 1);
		}
		fit = Math.max(0.6f, fit);
		for (final LauncherKit.GlueButton button : buttons) {
			button.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
			button.setTextSize(TypedValue.COMPLEX_UNIT_PX, button.getTextSize() * fit);
		}
		return b.tabH + (b.tablet ? 40 : 14);
	}

	FrameLayout content(final FrameLayout view, final float extraHeight) {
		final LauncherBoard b = this.activity.board;
		final FrameLayout content = new FrameLayout(this.activity);
		place(view, content, b.contentX, b.contentY, b.contentW, b.contentH + extraHeight);
		return content;
	}

	/** A page that carries the profile itself: it starts where the profile chip would stand. */
	FrameLayout contentLifted(final FrameLayout view, final float extraHeight) {
		final LauncherBoard b = this.activity.board;
		final FrameLayout content = new FrameLayout(this.activity);
		place(view, content, b.contentX, b.contentY - b.profileLift(), b.contentW,
				b.contentH + extraHeight + b.profileLift());
		return content;
	}

	/** The page's frame while the catalog reads what the page lists. */
	int loadingPage(final int rail, final int kind) {
		final FrameLayout view = this.activity.homePage.shell(rail);
		final FrameLayout content = content(view, 0);
		this.activity.pageNote = text(getString(R.string.game_loading_list), this.activity.board.body,
				this.activity.art.text2());
		place(content, this.activity.pageNote, 0, 0, this.activity.board.contentW, -1);
		this.activity.setPage(view, kind);
		return this.activity.generation;
	}

	void unreadable() {
		if (this.activity.pageNote != null) {
			this.activity.pageNote.setTextColor(ERROR);
			this.activity.pageNote.setText(R.string.game_unreadable);
		}
	}

	/** A panel in the skin's frame at a place of the content. */
	FrameLayout framed(final FrameLayout parent, final float x, final float y, final float w, final float h) {
		final FrameLayout panel = new FrameLayout(this.activity);
		panel.setBackground(panelFrame(this.activity.board.pageFrame,
				this.activity.art.forsaken() ? Color.argb(0xDB, 0x07, 0x10, 0x0D)
						: this.activity.art.reforged() ? Color.argb(0xDB, 0x0E, 0x0C, 0x0A) : Color.argb(0xC7, 0, 0, 0)));
		place(parent, panel, x, y, w, h);
		return panel;
	}

	/** The edit box frame of the difficulty box and the drop-down menus. */
	Drawable editFrame(final float border) {
		final LauncherKit.FrameDrawable frame = new LauncherKit.FrameDrawable(
				this.activity.art.bitmap(SkinArt.EDIT_BORDER), px(border))
						.tiled(this.activity.art.bitmap(SkinArt.EDIT_BACKGROUND),
								px(this.activity.board.tablet ? 110 : 60))
						.fillInset(px(border * 0.4f)).fallback(Color.argb(0xCC, 0x05, 0x06, 0x0C))
						.line(this.activity.art.line());
		return this.activity.art.reforged() ? frame.centre() : frame;
	}

	LinearLayout scrollList(final FrameLayout parent, final float x, final float y, final float w,
			final float h) {
		final ScrollView scroll = new LauncherScroll(this.activity);
		scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
		scroll.setVerticalScrollBarEnabled(true);
		final LinearLayout rows = new LinearLayout(this.activity);
		rows.setOrientation(LinearLayout.VERTICAL);
		scroll.addView(rows, new FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		place(parent, scroll, x, y, w, h);
		return rows;
	}

	/** Rows for a scrolled list that can have thousands of them, added to it. */
	RowList longList(final LinearLayout list) {
		final RowList rows = new RowList(this.activity, this::markRow);
		list.addView(rows, new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		return rows;
	}

	/** Scrolls a list so that its chosen row is in view. */
	static void reveal(final View row) {
		row.post(() -> reveal(row, 0, row.getHeight()));
	}

	/** Scrolls so that the part of a view that begins at this place and is this high is in view. */
	static void reveal(final View view, final int place, final int height) {
		// The view may lie in a list nested in the scrolled one: its top is counted up to the scrolled child.
		View child = view;
		int top = place;
		while (!(child.getParent() instanceof ScrollView)) {
			top += child.getTop();
			child = (View) child.getParent();
		}
		final ScrollView scroll = (ScrollView) child.getParent();
		final int visible = scroll.getHeight();
		if ((top < scroll.getScrollY()) || ((top + height) > (scroll.getScrollY() + visible))) {
			scroll.scrollTo(0, Math.max(0, top - ((visible - height) / 2)));
		}
	}

	/** The chosen row of a list carries the skin's row highlight. */
	void markRow(final View row, final boolean chosen) {
		if (!chosen) {
			row.setBackground(null);
			return;
		}
		final Bitmap glow = this.activity.art.bitmap(SkinArt.ROW_HIGHLIGHT);
		row.setBackground(glow != null ? new BitmapDrawable(this.activity.getResources(), glow)
				: new ColorDrawable(Color.argb(0x40, 0xFC, 0xD3, 0x12)));
	}

	/** The heading of a section of a map list: the folder's name in gold, not tappable. */
	View headingRow(final String title, final float rowH) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final TextView view = fitWidth(text(title, Math.min(rowH * 0.86f, 84) * 0.46f, this.activity.art.gold()), 0.7f);
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		params.leftMargin = px(18);
		row.addView(view, params);
		row.setContentDescription(title);
		return row;
	}

	/**
	 * A folder row of a map list: the way down to the open folder (the open one in front of the others, which go back to
	 * their level), the way up, or a folder with the number of its maps. The folder goes to its id through go.
	 */
	private View folderRow(final MapFolders.Row folder, final boolean openOne, final float rowH,
			final Consumer<String> go) {
		final boolean way = folder.kind == MapFolders.Kind.PATH;
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		final float line = Math.min(rowH * 0.86f, 84);
		row.setPadding(px(6 + ((this.activity.board.tablet ? 18 : 12) * folder.indent)), 0, px(8), 0);
		// A folder stands where a map's number of players does, as the original list draws it: its own icon.
		final float icon = line * (way ? 0.6f : 0.82f);
		final View mark = this.activity.art.has(SkinArt.ICON_FOLDER) ? image(SkinArt.ICON_FOLDER, ImageView.ScaleType.FIT_CENTER)
				: new LauncherKit.FolderMark(this.activity, openOne);
		row.addView(mark, new LinearLayout.LayoutParams(px(icon), px(icon)));
		final String title = folder.kind == MapFolders.Kind.UP ? getString(R.string.game_map_folder_up) : folder.title;
		final TextView view = fitWidth(text(title, line * (way || (folder.kind == MapFolders.Kind.UP) ? 0.46f : 0.56f),
				folder.kind == MapFolders.Kind.UP ? this.activity.art.text2()
						: way && !openOne ? this.activity.art.gold() : this.activity.art.text()),
				0.7f);
		if (openOne) {
			view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
		}
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		params.leftMargin = px(18);
		row.addView(view, params);
		if (folder.count >= 0) {
			final TextView count = text(Integer.toString(folder.count), line * 0.4f, this.activity.art.text2());
			final LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			countParams.leftMargin = px(10);
			row.addView(count, countParams);
		}
		row.setContentDescription(folder.count >= 0 ? title + ", " + folder.count : title);
		if (!openOne) {
			onTap(row, false, v -> go.accept(folder.target));
		}
		return row;
	}

	/**
	 * Fills a map list with the open folder: the folder kept under the key (else the chosen map's folder, else the top),
	 * and in it the rows of its way, its folders, then the rows the callers make for its maps and for its files that
	 * are not maps (null where there are none). A tapped map is marked and handed to chosenMaps.
	 * Answers the row of the chosen map, -1 when it is not among them.
	 */
	int fillFolderList(final RowList list, final MapFolders.Folder top, final String key, final Supplier<String> chosenMap,
			final float rowH, final java.util.function.Function<GameCatalog.MapEntry, View> mapRows,
			final Consumer<GameCatalog.MapEntry> chosenMaps,
			final java.util.function.Function<MapListCache.Skipped, View> skippedRows) {
		final String chosen = chosenMap.get();
		final MapFolders.Folder open = MapFolders.open(top, this.activity.preferences.getString(key, null), chosen);
		list.clear();
		int chosenRow = -1;
		final List<MapFolders.Row> lines = this.activity.mapFilter.rows(top, open);
		for (final MapFolders.Row line : lines) {
			if (line.kind == MapFolders.Kind.MAP) {
				final int place = list.count();
				list.add(px(rowH), () -> {
					final View row = mapRows.apply(line.map);
					onTap(row, false, v -> {
						list.choose(place);
						chosenMaps.accept(line.map);
					});
					return row;
				});
				if (line.map.path.equals(chosen)) {
					chosenRow = place;
				}
			}
			else if (line.kind == MapFolders.Kind.SKIPPED) {
				if (skippedRows != null) {
					list.add(px(rowH), () -> skippedRows.apply(line.left));
				}
			}
			else {
				addFolderRow(list, line, open.id, key, rowH,
						() -> fillFolderList(list, top, key, chosenMap, rowH, mapRows, chosenMaps, skippedRows));
			}
		}
		if (this.activity.mapFilter.isActive() && !MapFilter.hasMaps(lines)) {
			list.add(px(rowH), () -> {
				final TextView none = text(getString(R.string.mapdl_no_results), this.activity.board.body,
						this.activity.art.text2());
				none.setPadding(px(8), 0, px(8), 0);
				none.setGravity(Gravity.CENTER_VERTICAL);
				return none;
			});
		}
		list.rowsAdded();
		list.choose(chosenRow);
		return chosenRow;
	}

	/** How much of a map list's place its search field and players menu take, with the gap under them. */
	float mapFilterHeight() {
		return this.activity.board.tablet ? 92 : 78;
	}

	/** The search field and the players menu over a map list; the list is filled again after every change. */
	void mapFilterBar(final FrameLayout parent, final List<GameCatalog.MapEntry> maps, final float x, final float y,
			final float w, final Runnable fill) {
		final boolean t = this.activity.board.tablet;
		final MapFilter filter = this.activity.mapFilter;
		final float h = mapFilterHeight() - (t ? 12 : 6);
		final float menuW = t ? 190 : 140;
		final EditText field = nameField(t ? 32 : 24);
		field.setHint(R.string.mapdl_search);
		field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
		field.setFilters(new InputFilter[] { new InputFilter.LengthFilter(60) });
		field.setText(filter.text());
		afterTextChanged(field, () -> {
			filter.setText(field.getText().toString());
			fill.run();
		});
		place(parent, field, x, y, w - menuW - 8, h);
		final int[] choices = filter.playerChoices(maps);
		final String any = glueLabel("PLAYERS", getString(R.string.glue_players)).toString();
		place(parent, dropdown(MapFilter.playerLabels(choices, any), filter.chosenPlayers(choices), true, h, t ? 32 : 24,
				choice -> {
					filter.setPlayers(choices[choice]);
					fill.run();
				}), (x + w) - menuW, y, menuW, h);
	}

	/** Scrolls the list a row list lies in back to its top. */
	static void toTop(final RowList list) {
		View scrolled = list;
		while ((scrolled != null) && !(scrolled instanceof ScrollView)) {
			scrolled = scrolled.getParent() instanceof View ? (View) scrolled.getParent() : null;
		}
		if (scrolled != null) {
			scrolled.scrollTo(0, 0);
		}
	}

	/** Adds a folder row to a list; tapped, its folder is kept under the key and the list filled again from its top. */
	void addFolderRow(final RowList list, final MapFolders.Row line, final String open, final String key,
			final float rowH, final Runnable fill) {
		final boolean way = line.kind == MapFolders.Kind.PATH;
		list.add(px(way ? rowH * 0.55f : rowH), () -> folderRow(line, way && line.target.equals(open), rowH, id -> {
			this.activity.preferences.edit().putString(key, id).apply();
			fill.run();
			toTop(list);
		}));
	}

	/** Reforged's own magnifying glass, else one drawn in the skin's text colour (the classic art is another picture). */
	View searchMark() {
		if (this.activity.art.reforged() && this.activity.art.has(SkinArt.ICON_SEARCH)) {
			return image(SkinArt.ICON_SEARCH, ImageView.ScaleType.FIT_CENTER);
		}
		return new LauncherKit.SearchMark(this.activity, this.activity.art.text2());
	}

	ImageView image(final String name, final ImageView.ScaleType scaleType) {
		final ImageView view = new ImageView(this.activity);
		view.setScaleType(scaleType);
		view.setImageBitmap(this.activity.art.bitmap(name));
		return view;
	}

	/**
	 * The small button at the end of a list row that deletes it: a red X, as high as the row's text asks, so that the
	 * row's own tap (choosing it) stays the larger target.
	 */
	LauncherKit.GlueButton rowDelete(final float size, final CharSequence description,
			final View.OnClickListener listener) {
		final LauncherKit.GlueButton button = button("", size, 20, listener);
		button.setTone(LauncherKit.GlueButton.TONE_DANGER);
		button.setGlyph(LauncherKit.GlueButton.GLYPH_CROSS);
		button.setContentDescription(description);
		return button;
	}

	/**
	 * The blue button that edits what is named beside it (the phone's rename): the game's own pencil when its data has
	 * one, else a pencil drawn alike.
	 */
	LauncherKit.GlueButton editButton(final float size, final CharSequence description,
			final View.OnClickListener listener) {
		final LauncherKit.GlueButton button = button("", size, 20, listener);
		if (this.activity.art.reforged()) {
			button.setTone(LauncherKit.GlueButton.TONE_TAB);
		}
		if (this.activity.art.has(SkinArt.ICON_EDIT)) {
			button.setIcon(this.activity.art.bitmap(SkinArt.ICON_EDIT));
		}
		else {
			button.setGlyph(LauncherKit.GlueButton.GLYPH_PENCIL);
		}
		button.setContentDescription(description);
		return button;
	}

	/** The action bar: 0 is the page's own button on the left (Leave, Import), 1 the secondary place, 2 the main action. */
	LauncherKit.GlueButton action(final FrameLayout view, final int slot, final CharSequence label,
			final View.OnClickListener listener) {
		final float[] place = this.activity.board.actionSlot(slot);
		return action(view, slot, place[0], place[1], label, listener);
	}

	/** An action bar button at a place of its own: the main action may be as wide as the frame above it. */
	LauncherKit.GlueButton action(final FrameLayout view, final int slot, final float x, final float w,
			final CharSequence label, final View.OnClickListener listener) {
		return action(view, slot, x, this.activity.board.backY, w, this.activity.board.backH, label, listener);
	}

	/** An action button at any place of a parent: the main action of a page whose button row is its top row. */
	LauncherKit.GlueButton action(final FrameLayout view, final int slot, final float x, final float y, final float w,
			final float h, final CharSequence label, final View.OnClickListener listener) {
		final LauncherBoard b = this.activity.board;
		final float textSize = b.tablet ? 36 : 30;
		final LauncherKit.GlueButton button = button(label, h, textSize, listener);
		// A longer label shrinks to stay inside the button's rim instead of running into its edges.
		final int rim = px(this.activity.art.reforged() ? Math.max(8, b.backH * 0.3f) : Math.max(4, b.backH * 0.22f));
		button.setPadding(rim, 0, rim, 0);
		button.setHorizontallyScrolling(false);
		final int fullSize = Math.round(textSize * this.activity.scale);
		button.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1, Math.round(fullSize * 0.6f)), fullSize, 1,
				TypedValue.COMPLEX_UNIT_PX);
		button.setMain(slot == 2);
		if (slot == 2) {
			button.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		}
		place(view, button, x, y, w, h);
		return button;
	}

	CharSequence glueLabel(final String key, final String fallback) {
		return LauncherKit.glueText(glue(key, fallback));
	}

	CharSequence glueLabel(final String key) {
		return LauncherKit.glueText(glue(key));
	}

	String[] glueList(final String[][] table, final int keyColumn) {
		final String[] labels = new String[table.length];
		for (int i = 0; i < table.length; i++) {
			labels[i] = glue(table[i][keyColumn]);
		}
		return labels;
	}

	/** A drop-down menu as the glue screens have it: the glue button, the chosen item and the pull-down arrow. */
	View dropdown(final String[] items, final int selected, final boolean enabled, final float height,
			final float textSize, final IntConsumer chosen) {
		return dropdown(items, selected, enabled, height, textSize, chosen, null);
	}

	/** @param colors with them the menu shows a colour (a player colour menu), its items named in their colour */
	View dropdown(final String[] items, final int selected, final boolean enabled, final float height,
			final float textSize, final IntConsumer chosen, final int[] colors) {
		return dropdown(items, selected, enabled, height, textSize, chosen, colors, null);
	}

	/**
	 * @param taken the colours the other slots have, read each time the palette opens (they change while it is
	 *            closed), or null when every colour is free
	 */
	View dropdown(final String[] items, final int selected, final boolean enabled, final float height,
			final float textSize, final IntConsumer chosen, final int[] colors, final Supplier<boolean[]> taken) {
		return dropdown(items, selected, enabled, height, textSize, chosen, colors, taken, false);
	}

	/** With {@code cutShort} a long item keeps the full size on one line and is ellipsized instead of shrunk. */
	View dropdown(final String[] items, final int selected, final boolean enabled, final float height,
			final float textSize, final IntConsumer chosen, final int[] colors, final Supplier<boolean[]> taken,
			final boolean cutShort) {
		final FrameLayout box = new FrameLayout(this.activity);
		box.setBackground(LauncherKit.GlueButton.backdrop(this.activity.art, px(height),
				LauncherKit.GlueButton.TONE_PLAIN));
		// Inside the button's rim, as the button's own text sits.
		final float rim = this.activity.art.reforged() ? Math.max(8, height * 0.3f) : Math.max(4, height * 0.22f);
		final float arrowBox = Math.min(height, 72);
		final float arrowSize = arrowBox * 0.42f;
		final TextView label = text(LauncherKit.glueText(items[selected]), textSize,
				enabled ? LauncherKit.GlueButton.restText(this.activity.art) : LauncherKit.DISABLED);
		label.setGravity(Gravity.CENTER_VERTICAL);
		// A longer item shrinks to the button rather than being cut; auto-sizing treats a horizontally scrolling
		// (single line) text as unbounded, so that is switched off.
		label.setHorizontallyScrolling(false);
		if (cutShort) {
			label.setSingleLine(true);
			label.setEllipsize(android.text.TextUtils.TruncateAt.END);
		}
		else {
			final int fullSize = Math.round(textSize * this.activity.scale);
			label.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1, Math.round(fullSize * 0.55f)), fullSize, 1,
					TypedValue.COMPLEX_UNIT_PX);
		}
		final FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(MATCH, MATCH);
		labelParams.leftMargin = px(rim + 4);
		labelParams.rightMargin = px(Math.max(rim + 4, arrowBox * 0.8f));
		box.addView(label, labelParams);
		final View swatch = colors != null ? new View(this.activity) : null;
		if (swatch != null) {
			// The colour menu shows only the colour, in the middle of the button, without the arrow.
			label.setVisibility(View.GONE);
			swatch.setBackgroundColor(colors[selected]);
			swatch.setAlpha(enabled ? 1f : 0.5f);
			// A square of the button's height less an inset, so the button stays square wherever it is placed.
			final float inset = Math.max(6, rim * 0.7f);
			final int side = px(Math.max(8, height - (2 * inset)));
			final FrameLayout.LayoutParams swatchParams = new FrameLayout.LayoutParams(side, side, Gravity.CENTER);
			box.addView(swatch, swatchParams);
		}
		else {
			// The Reforged menu has its own gold chevron, with a disabled picture instead of a faded one.
			final boolean chevron = this.activity.art.reforged() && this.activity.art.has(SkinArt.CHEVRON_DOWN);
			final ImageView arrow = image(!chevron ? SkinArt.PULLDOWN_ARROW
					: enabled || !this.activity.art.has(SkinArt.CHEVRON_DOWN_DISABLED) ? SkinArt.CHEVRON_DOWN
						: SkinArt.CHEVRON_DOWN_DISABLED, ImageView.ScaleType.FIT_CENTER);
			arrow.setAlpha(enabled || chevron ? 1f : 0.4f);
			final FrameLayout.LayoutParams arrowParams = new FrameLayout.LayoutParams(px(arrowSize), px(arrowSize),
					Gravity.END | Gravity.CENTER_VERTICAL);
			arrowParams.rightMargin = px((arrowBox * 0.75f) - arrowSize);
			box.addView(arrow, arrowParams);
		}
		box.setEnabled(enabled);
		box.setContentDescription(LauncherKit.glueText(items[selected]).toString());
		// A long item that the button had to shrink is read in full on a long press.
		box.setTooltipText(LauncherKit.glueText(items[selected]));
		if (enabled && (chosen != null)) {
			final int[] current = { selected };
			onTap(box, false,
					v -> this.activity.dialogs.showChoices(box, items, current[0], textSize, colors,
							taken == null ? null : taken.get(), choice -> {
						current[0] = choice;
						label.setText(LauncherKit.glueText(items[choice]));
						if (swatch != null) {
							swatch.setBackgroundColor(colors[choice]);
						}
						box.setContentDescription(LauncherKit.glueText(items[choice]).toString());
						box.setTooltipText(LauncherKit.glueText(items[choice]));
						chosen.accept(choice);
					}));
		}
		return box;
	}

	/** A check box row of the given width: the whole row is the touch target. A long label goes on two lines. */
	View checkLine(final CharSequence label, final boolean value, final float width, final float height,
			final float size, final Consumer<Boolean> changed) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		final LauncherKit.CheckDrawable check = new LauncherKit.CheckDrawable(this.activity.art);
		check.setChecked(value);
		final View box = new View(this.activity);
		box.setBackground(check);
		final float boxSize = Math.min(height * 0.6f, this.activity.board.control);
		row.addView(box, new LinearLayout.LayoutParams(px(boxSize), px(boxSize)));
		final float gap = this.activity.board.tablet ? 18 : 12;
		final FittedLine fitted = FittedLine.lines(this.activity.dialogs.measure, label.toString(),
				width - boxSize - gap - 2, height, size);
		final TextView name = fitted.wrapped ? lines(label, fitted.size, this.activity.art.text(), 2)
				: text(label, fitted.size, this.activity.art.text());
		final LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		nameParams.leftMargin = px(gap);
		row.addView(name, nameParams);
		final boolean[] on = { value };
		onTap(row, false, v -> {
			on[0] = !on[0];
			check.setChecked(on[0]);
			changed.accept(on[0]);
		});
		row.setContentDescription(label.toString());
		return row;
	}

	/** The minimap's frame: a black border with a grey line round it. */
	Drawable minimapFrame(final float border) {
		final GradientDrawable frame = new GradientDrawable();
		frame.setColor(Color.BLACK);
		frame.setStroke(Math.max(1, px(3)), Color.rgb(0x55, 0x55, 0x55));
		return frame;
	}

	/** A fact of Map Info: the gold label on the left, its value on the right; returns the value. */
	TextView fact(final FrameLayout parent, final String label, final String value, final float x,
			final float y, final float w, final float size) {
		final TextView name = text(LauncherKit.glueText(label), size, this.activity.art.gold());
		final CharSequence words = name.getText();
		final float labelW = LauncherBoard.factLabelWidth(
				(name.getPaint().measureText(words, 0, words.length()) / this.activity.scale) + 2, w);
		final float valueX = labelW + (size * LauncherBoard.FACT_GAP);
		place(parent, name, x, y, labelW, -1);
		final TextView shown = fitWidth(text(value, size, this.activity.art.text()), 0.6f);
		shown.setGravity(Gravity.END);
		shown.setPadding(0, 0, px(8), 0);
		place(parent, shown, x + valueX, y, w - valueX, -1);
		return shown;
	}

	/** The original edit box with a profile name: one line, at most the name's length. */
	EditText nameField(final float size) {
		final EditText field = new EditText(this.activity);
		field.setBackground(editFrame(this.activity.board.tablet ? 14 : 8));
		field.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * this.activity.scale);
		field.setTextColor(this.activity.art.text());
		field.setHintTextColor(LauncherKit.DISABLED);
		field.setHint(glue("NAME", getString(R.string.profile_name)));
		field.setTypeface(this.activity.art.font());
		field.setSingleLine(true);
		field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
		field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
		field.setFilters(new InputFilter[] { new InputFilter.LengthFilter(Profiles.MAX_NAME) });
		final int pad = px(this.activity.board.tablet ? 24 : 14);
		field.setPadding(pad, 0, pad, 0);
		field.setGravity(Gravity.CENTER_VERTICAL);
		return field;
	}

	/** Runs the check given after every change of the field's text. */
	static void afterTextChanged(final EditText field, final Runnable check) {
		field.addTextChangedListener(new TextWatcher() {
			@Override
			public void beforeTextChanged(final CharSequence text, final int start, final int count, final int after) {
			}

			@Override
			public void onTextChanged(final CharSequence text, final int start, final int before, final int count) {
			}

			@Override
			public void afterTextChanged(final Editable text) {
				check.run();
			}
		});
	}

	/** The keyboard's Done taps the confirming button while it is enabled. */
	static void doneTaps(final EditText field, final View confirm) {
		field.setOnEditorActionListener((v, action, event) -> {
			if ((action == EditorInfo.IME_ACTION_DONE) && confirm.isEnabled()) {
				confirm.performClick();
			}
			return false;
		});
	}

	private static final long HINT_MILLIS = 6000;
	private static final long HINT_MAX_MILLIS = 20000;
	private static final long HINT_MILLIS_PER_LETTER = 90;
	private TextView hint;

	/** A short tip beside a view, which goes by itself; long-press or tap on a mark shows it. */
	void showHint(final View anchor, final String note) {
		hideHint();
		final LauncherBoard b = this.activity.board;
		if (showHintInList(anchor, note)) {
			return;
		}
		final Rect at = this.activity.placeOf(anchor);
		// The tip stays inside the panel the choice is in.
		View panel = anchor;
		while ((panel.getParent() instanceof View) && !(panel instanceof ScrollView)) {
			panel = (View) panel.getParent();
		}
		final Rect area = panel instanceof ScrollView ? this.activity.placeOf(panel) : new Rect();
		final int left = area.left;
		final int top = area.top;
		final int width = panel instanceof ScrollView ? panel.getWidth() : px(b.width);
		final int height = panel instanceof ScrollView ? panel.getHeight() : px(b.height);
		final int border = px(b.tablet ? 8 : 6);
		final TextView tip = text(note, b.small, Color.WHITE);
		tip.setSingleLine(false);
		tip.setEllipsize(null);
		tip.setBackground(panelFrame(b.tablet ? 8 : 6, Color.rgb(0x08, 0x08, 0x10)));
		tip.setPadding(border + px(12), border + px(8), border + px(12), border + px(8));
		// A narrow screen gives the tip most of the panel, so that its lines break at words, not after a few letters.
		final int maxWidth = Math.min(px(b.tablet ? 900 : 700), Math.max(px(160), (int) (width * 0.92f)));
		tip.setMaxWidth(maxWidth);
		tip.measure(View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
				View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
		// The size it was measured at, so that the board does not wrap it again at a narrower width.
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(tip.getMeasuredWidth(),
				tip.getMeasuredHeight());
		params.leftMargin = Math.max(left, Math.min(at.left - px(8), left + width - tip.getMeasuredWidth()));
		final int below = at.top + anchor.getHeight() + px(6);
		final int above = at.top - px(6) - tip.getMeasuredHeight();
		// Below the choice, else above it, so the tip never covers the choice; a tip too tall for the panel either way
		// reaches out of it over the board.
		if (below + tip.getMeasuredHeight() <= top + height) {
			params.topMargin = below;
		}
		else if (above >= top) {
			params.topMargin = above;
		}
		else if (below + tip.getMeasuredHeight() <= px(b.height)) {
			params.topMargin = below;
		}
		else {
			params.topMargin = Math.max(0, above);
		}
		closeOnTap(tip);
		tip.setTag(LauncherActivity.HINT_TAG);
		this.activity.root.addView(tip, params);
		this.hint = tip;
		// A longer tip stays long enough to be read.
		tip.postDelayed(this::hideHint, Math.min(HINT_MAX_MILLIS, HINT_MILLIS + (note.length() * HINT_MILLIS_PER_LETTER)));
	}

	/**
	 * A tip of a list row takes its own room under the row, so it covers no label or control; the rows below move
	 * down and the list scrolls to show it.
	 */
	private boolean showHintInList(final View anchor, final String note) {
		// The row is the list's child the anchor is in, however deep in the row it stands.
		View row = anchor;
		while (row.getParent() instanceof View) {
			final View parent = (View) row.getParent();
			if ((parent instanceof LinearLayout) && (parent.getParent() instanceof ScrollView)) {
				break;
			}
			row = parent;
		}
		if (!(row.getParent() instanceof LinearLayout) || !(row.getParent().getParent() instanceof ScrollView)) {
			return false;
		}
		final LinearLayout list = (LinearLayout) row.getParent();
		final ScrollView scroll = (ScrollView) list.getParent();
		final LauncherBoard b = this.activity.board;
		final int border = px(b.tablet ? 8 : 6);
		final TextView tip = text(note, b.small, Color.WHITE);
		tip.setSingleLine(false);
		tip.setEllipsize(null);
		tip.setBackground(panelFrame(b.tablet ? 8 : 6, Color.rgb(0x08, 0x08, 0x10)));
		tip.setPadding(border + px(12), border + px(8), border + px(12), border + px(8));
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT);
		final int gap = px(b.tablet ? 12 : 8);
		params.setMargins(gap, 0, gap, gap);
		closeOnTap(tip);
		list.addView(tip, list.indexOfChild(row) + 1, params);
		this.hint = tip;
		scroll.post(() -> {
			final int bottom = tip.getBottom();
			if (bottom > scroll.getScrollY() + scroll.getHeight()) {
				scroll.smoothScrollTo(0, bottom - scroll.getHeight());
			}
		});
		tip.postDelayed(this::hideHint, Math.min(HINT_MAX_MILLIS, HINT_MILLIS + (note.length() * HINT_MILLIS_PER_LETTER)));
		return true;
	}

	/** A clickable tip owns its whole touch sequence, so the tap that closes it never reaches the view under it. */
	private void closeOnTap(final TextView tip) {
		tip.setClickable(true);
		tip.setOnClickListener(v -> hideHint());
	}

	void hideHint() {
		if (this.hint != null) {
			if (this.hint.getParent() instanceof ViewGroup) {
				((ViewGroup) this.hint.getParent()).removeView(this.hint);
			}
			this.hint = null;
		}
	}
}
