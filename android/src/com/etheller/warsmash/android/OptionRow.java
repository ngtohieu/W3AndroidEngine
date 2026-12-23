package com.etheller.warsmash.android;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.LauncherBoard;

/**
 * One group of the Options: the gold label in its column, then cells that flow from left to right and wrap onto more
 * lines of the same row when they do not fit. The row is laid out by {@link #done()}.
 */
final class OptionRow {
	private final OptionsPage page;
	private final LauncherActivity activity;
	private final LauncherBoard b;
	private final FrameLayout row;
	private final float width;
	/** The margin the cells are centred between. */
	private final float labelW;
	/** The height of the title line that opens the group. */
	private final float header;
	private final float firstH;
	private final float lineH;
	private final float gap;
	private final List<View> cells = new ArrayList<>();
	private final List<float[]> sizes = new ArrayList<>();
	/** Cells that stay on one line with the one after them (a radio group's choices) at the usual gap. */
	private final List<Integer> grouped = new ArrayList<>();

	/**
	 * @param width  the row's width in design pixels
	 * @param firstH the height of the row with one line of cells
	 */
	OptionRow(final OptionsPage page, final LinearLayout rows, final String label, final String tip, final float width,
			final float firstH) {
		this.page = page;
		this.activity = page.activity;
		this.b = this.activity.board;
		this.width = width;
		this.firstH = firstH;
		this.lineH = lineHeight(this.b);
		this.gap = this.b.tablet ? 56 : 32;
		this.row = page.row(rows);
		this.labelW = this.b.tablet ? 24 : 16;
		if (label == null) {
			// A plain list has no title line: its lines start where a title line would end.
			this.header = (firstH - this.lineH) / 2;
			return;
		}
		this.header = this.b.tablet ? 100 : 76;
		final float markSize = this.lineH * 0.5f;
		final float markGap = 14;
		final float ruleGap = this.b.tablet ? 32 : 20;
		// The title and its mark stand in the middle of the line that sets the group off, which runs to both sides.
		final float full = width - (2 * (this.labelW + ruleGap + 40));
		final float room = full - (tip != null ? markSize + markGap : 0);
		final float size = this.b.body * shrink(label, this.b.body, room);
		final float textW = Math.min(room, measure(label, size)) + 4;
		final float total = textW + (tip != null ? markGap + markSize : 0);
		final float left = (width - total) / 2;
		final TextView name = page.text(label, this.b.body, this.activity.art.gold());
		name.setGravity(Gravity.CENTER_VERTICAL);
		name.setSingleLine(true);
		name.setEllipsize(null);
		name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * this.activity.scale);
		page.place(this.row, name, left, (this.header - this.lineH) / 2, textW, this.lineH);
		final float ruleY = (this.header / 2) - 1;
		final int ruleColor = android.graphics.Color.argb(0x2E, 0xFF, 0xFF, 0xFF);
		final View leftRule = new View(this.activity);
		leftRule.setBackgroundColor(ruleColor);
		page.place(this.row, leftRule, this.labelW, ruleY, Math.max(0, left - ruleGap - this.labelW), 2);
		final View rightRule = new View(this.activity);
		rightRule.setBackgroundColor(ruleColor);
		final float rightX = left + total + ruleGap;
		page.place(this.row, rightRule, rightX, ruleY, Math.max(0, width - this.labelW - rightX), 2);
		this.row.setContentDescription(tip == null ? label : label + "\n" + tip);
		if (tip != null) {
			final TextView mark = page.text("i", this.b.small, this.activity.art.text2());
			mark.setGravity(Gravity.CENTER);
			final GradientDrawable ring = new GradientDrawable();
			ring.setShape(GradientDrawable.OVAL);
			ring.setStroke(Math.max(1, page.px(2)), this.activity.art.text2());
			mark.setBackground(ring);
			mark.setContentDescription(tip);
			LauncherViews.onTap(mark, false, v -> page.showHint(mark, tip));
			page.place(this.row, mark, left + textW + markGap, (this.header - markSize) / 2, markSize, markSize);
			this.row.setOnLongClickListener(v -> {
				page.showHint(mark, tip);
				return true;
			});
		}
	}

	/** The part of its size a text must be drawn at so that its widest word fits the room: 1 when none is too wide. */
	private float shrink(final String text, final float size, final float room) {
		float widest = 0;
		for (final String word : text.split(" ")) {
			widest = Math.max(widest, measure(word, size));
		}
		return widest > room ? room / widest : 1;
	}

	/** The text broken at its spaces into lines no wider than the room. */
	private List<String> wrap(final String text, final float size, final float room) {
		final List<String> lines = new ArrayList<>();
		String current = "";
		for (final String word : text.split(" ")) {
			final String next = current.isEmpty() ? word : current + " " + word;
			if (!current.isEmpty() && (measure(next, size) > room)) {
				lines.add(current);
				current = word;
			}
			else {
				current = next;
			}
		}
		lines.add(current);
		return lines;
	}

	/** A name beside a mark that is wider than its room takes more lines of its cell, whose height is the line's. */
	private void wrapName(final TextView name, final String text, final float room) {
		final float size = this.b.body * shrink(text, this.b.body, room);
		final List<String> lines = wrap(text, size, room);
		name.setEllipsize(null);
		name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * this.activity.scale);
		if (lines.size() > 1) {
			name.setText(String.join("\n", lines));
			name.setSingleLine(false);
			name.setMaxLines(lines.size());
		}
	}

	/** A further line of cells; the first line is the row's own height. */
	static float lineHeight(final LauncherBoard b) {
		return b.tablet ? 110 : 80;
	}

	/** A text's width in design pixels. */
	float measure(final CharSequence text, final float size) {
		return this.page.text(text, size, 0).getPaint().measureText(text.toString()) / this.activity.scale;
	}

	/** The room a cell has on a line of its own. */
	float room() {
		return this.width - this.labelW - (this.b.tablet ? 24 : 16);
	}

	OptionRow add(final View cell, final float w, final float h) {
		this.cells.add(cell);
		this.sizes.add(new float[] { Math.min(w, room()), h });
		return this;
	}

	private float control() {
		return this.b.control;
	}

	private float nameGap() {
		return this.b.tablet ? 18 : 12;
	}

	/** A check box with its name; the whole cell is the touch target. */
	OptionRow check(final String name, final boolean value, final Predicate<Boolean> changed, final boolean open) {
		final LinearLayout cell = new LinearLayout(this.activity);
		cell.setGravity(Gravity.CENTER_VERTICAL);
		final LauncherKit.CheckDrawable check = new LauncherKit.CheckDrawable(this.activity.art);
		check.setChecked(value);
		final View box = new View(this.activity);
		box.setBackground(check);
		cell.addView(box, new LinearLayout.LayoutParams(this.page.px(control()), this.page.px(control())));
		final TextView text = this.page.text(name, this.b.body, this.activity.art.text());
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
				android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		params.leftMargin = this.page.px(nameGap());
		cell.addView(text, params);
		wrapName(text, name, room() - control() - nameGap() - 8);
		final boolean[] on = { value };
		LauncherViews.onTap(cell, false, v -> {
			if (open && changed.test(!on[0])) {
				on[0] = !on[0];
				check.setChecked(on[0]);
			}
		});
		if (!open) {
			cell.setAlpha(0.45f);
		}
		cell.setContentDescription(name);
		add(cell, control() + nameGap() + measure(name, this.b.body) + 8, this.lineH);
		this.checks.add(this.cells.size() - 1);
		return this;
	}

	/** The cells that are checks, so that lines of checks can stand in one column. */
	private final List<Integer> checks = new ArrayList<>();

	OptionRow check(final String name, final boolean value, final Predicate<Boolean> changed) {
		return check(name, value, changed, true);
	}

	/** What a slider's line needs when the row is laid out, because its parts depend on the other sliders of the row. */
	private static final class SliderLine {
		final FrameLayout cell;
		final String caption;
		final String low;
		final TextView after;
		final LauncherKit.Slider slider;
		/** The check before it that is its name, or -1 when it has a caption of its own. */
		final int lead;

		SliderLine(final FrameLayout cell, final String caption, final String low, final TextView after,
				final LauncherKit.Slider slider, final int lead) {
			this.cell = cell;
			this.caption = caption;
			this.low = low;
			this.after = after;
			this.slider = slider;
			this.lead = lead;
		}
	}

	private final java.util.Map<Integer, SliderLine> sliderLines = new java.util.HashMap<>();

	/**
	 * A slider on a line of its own: its name (a caption, or the check glued before it), the slider, then its value (or
	 * Low and High) in a column of one width. The slider takes what the line leaves, see {@link #layoutSliders()}.
	 *
	 * @param shown the value after the slider, kept up to date by the listener; null with low and high
	 */
	OptionRow slider(final String caption, final int value, final String low, final String high, final TextView shown,
			final LauncherKit.Slider.Listener changed, final boolean open) {
		return slider(caption, value, low, high, shown, 0, changed, open);
	}

	private OptionRow slider(final String caption, final int value, final String low, final String high,
			final TextView shown, final int stops, final LauncherKit.Slider.Listener changed, final boolean open) {
		final FrameLayout cell = new FrameLayout(this.activity);
		final LauncherKit.Slider slider = new LauncherKit.Slider(this.activity, this.activity.art,
				this.page.px(control() * 0.5f), this.page.px(control()));
		slider.setStops(stops);
		slider.setValue(value);
		slider.setListener(changed);
		slider.setEnabled(open);
		slider.setContentDescription(caption);
		final TextView after = shown != null ? shown : high != null ? this.page.text(high, this.b.small, this.activity.art.text()) : null;
		if (!open) {
			cell.setAlpha(0.45f);
		}
		final int lead = (caption == null) && !this.cells.isEmpty() && this.glued.contains(this.cells.size() - 1)
				? this.cells.size() - 1 : -1;
		add(cell, room(), this.lineH);
		this.sliderLines.put(this.cells.size() - 1, new SliderLine(cell, caption, low, after, slider, lead));
		return this;
	}

	/**
	 * The widths of a row's slider lines: names, Low texts and values each get the widest of the row (the value at least
	 * a fixed width, so that sliders of different rows end alike), and the slider gets the rest of the line, never
	 * wider than a wide window needs and never below a floor that keeps the knob usable.
	 */
	private void layoutSliders() {
		final float glue = this.b.tablet ? 12 : 8;
		float nameCol = 0;
		float lowCol = 0;
		float valueCol = this.b.tablet ? 150 : 100;
		for (final SliderLine line : this.sliderLines.values()) {
			if (line.lead >= 0) {
				nameCol = Math.max(nameCol, this.sizes.get(line.lead)[0]);
			}
			else if (line.caption != null) {
				nameCol = Math.max(nameCol, measure(line.caption, this.b.body) + 4);
			}
			if (line.low != null) {
				lowCol = Math.max(lowCol, measure(line.low, this.b.small) + 4);
			}
			if (line.after != null) {
				valueCol = Math.max(valueCol, measure(line.after.getText(), this.b.small) + 8);
			}
		}
		final float least = this.b.tablet ? 160 : 120;
		final float most = this.b.tablet ? 1000 : 640;
		for (final java.util.Map.Entry<Integer, SliderLine> entry : this.sliderLines.entrySet()) {
			final SliderLine line = entry.getValue();
			float x = 0;
			float lineW = room() - 0.01f;
			if (line.lead >= 0) {
				this.sizes.get(line.lead)[0] = nameCol;
				lineW -= nameCol + glue;
			}
			else if (line.caption != null) {
				final TextView text = this.page.text(line.caption, this.b.body, this.activity.art.text());
				text.setGravity(Gravity.CENTER_VERTICAL);
				this.page.place(line.cell, text, 0, 0, nameCol, this.lineH);
				x = nameCol + nameGap();
			}
			if (line.low != null) {
				final TextView text = this.page.text(line.low, this.b.small, this.activity.art.text());
				text.setGravity(Gravity.CENTER_VERTICAL);
				this.page.place(line.cell, text, x, 0, lowCol, this.lineH);
				x += lowCol + nameGap();
			}
			final float after = line.after == null ? 0 : valueCol + nameGap();
			final float sliderW = Math.max(least, Math.min(most, lineW - x - after));
			this.page.place(line.cell, line.slider, x, 0, sliderW, this.lineH);
			x += sliderW + nameGap();
			if (line.after != null) {
				line.after.setGravity(Gravity.CENTER_VERTICAL);
				this.page.place(line.cell, line.after, x, 0, valueCol, this.lineH);
			}
			this.sizes.get(entry.getKey())[0] = line.after != null ? x + valueCol : x - nameGap();
		}
	}

	/** What a labelled dropdown's line needs when the row is laid out, because its columns depend on the other lines. */
	private static final class FormLine {
		final FrameLayout cell;
		final String caption;
		final View menu;
		final float menuW;

		FormLine(final FrameLayout cell, final String caption, final View menu, final float menuW) {
			this.cell = cell;
			this.caption = caption;
			this.menu = menu;
			this.menuW = menuW;
		}
	}

	private final java.util.Map<Integer, FormLine> formLines = new java.util.HashMap<>();

	/**
	 * A dropdown on a line of its own, its name before it. The names of a row stand in one column and the dropdowns
	 * start at one x, see {@link #layoutForms()}.
	 */
	OptionRow line(final String caption, final String[] items, final int selected, final IntConsumer chosen) {
		float widest = 0;
		for (final String item : items) {
			widest = Math.max(widest, measure(item, this.b.body));
		}
		final float menuW = Math.max(this.b.tablet ? 220 : 170, widest + (this.b.tablet ? 130 : 100));
		final float h = this.b.tablet ? 88 : 72;
		final View menu = this.page.dropdown(items, selected, true, h, this.b.body, chosen);
		final FrameLayout cell = new FrameLayout(this.activity);
		add(cell, room(), this.lineH);
		this.formLines.put(this.cells.size() - 1, new FormLine(cell, caption, menu, menuW));
		return this;
	}

	private void layoutForms() {
		float nameCol = 0;
		float menuCol = 0;
		for (final FormLine line : this.formLines.values()) {
			nameCol = Math.max(nameCol, measure(line.caption, this.b.body) + 4);
			menuCol = Math.max(menuCol, line.menuW);
		}
		final float h = this.b.tablet ? 88 : 72;
		final float x = nameCol + nameGap();
		for (final FormLine line : this.formLines.values()) {
			final TextView text = this.page.text(line.caption, this.b.body, this.activity.art.text());
			text.setGravity(Gravity.CENTER_VERTICAL);
			this.page.place(line.cell, text, 0, 0, nameCol, this.lineH);
			this.page.place(line.cell, line.menu, x, (this.lineH - h) / 2, Math.min(menuCol, room() - x), h);
		}
	}

	/** A slider of whole values from min to max in steps, its value shown after it in the unit's string. */
	OptionRow steps(final String caption, final int current, final int min, final int max, final int step,
			final int unit, final IntConsumerDone changed, final boolean open) {
		return steps(caption, current, min, max, step, unit, value -> value, changed, open);
	}

	/** The same, where the value told beside the slider is not always the one the slider stands on. */
	OptionRow steps(final String caption, final int current, final int min, final int max, final int step,
			final int unit, final java.util.function.IntUnaryOperator told, final IntConsumerDone changed,
			final boolean open) {
		final int clamped = Math.max(min, Math.min(max, current));
		final TextView shown = this.page.text(this.page.getString(unit, told.applyAsInt(clamped)), this.b.small, this.activity.art.text());
		final int count = Math.max(1, (max - min) / step);
		return slider(caption, Math.round(((clamped - min) * 100f) / (max - min)), null, null, shown,
				(value, done) -> {
					final int next = min + (Math.round((count * value) / 100f) * step);
					shown.setText(this.page.getString(unit, told.applyAsInt(next)));
					if (done) {
						changed.accept(next);
					}
				}, open);
	}

	interface IntConsumerDone {
		void accept(int value);
	}

	/** A slider that stands on a few named places, the name of the one it is on shown after it. */
	OptionRow stops(final String caption, final String[] names, final int selected, final IntConsumer changed,
			final boolean open) {
		final int last = Math.max(1, names.length - 1);
		final TextView shown = this.page.text(names[selected], this.b.small, this.activity.art.text());
		final int[] current = { selected };
		return slider(caption, Math.round((selected * 100f) / last), null, null, shown, names.length, (value, done) -> {
			final int next = Math.round((value * last) / 100f);
			shown.setText(names[next]);
			if (done && (next != current[0])) {
				current[0] = next;
				changed.accept(next);
			}
		}, open);
	}

	/** The choices of a radio group, each a cell of its own so that a long group wraps between choices. */
	OptionRow radio(final String[] choices, final boolean[] enabled, final int selected, final IntConsumer changed,
			final String lockedNote, final String[] choiceTips) {
		final LauncherKit.RadioDrawable[] marks = new LauncherKit.RadioDrawable[choices.length];
		final int[] current = { selected };
		for (int i = 0; i < choices.length; i++) {
			final int choice = i;
			final boolean active = (enabled == null) || enabled[i];
			final LinearLayout item = new LinearLayout(this.activity);
			item.setGravity(Gravity.CENTER_VERTICAL);
			marks[i] = new LauncherKit.RadioDrawable(this.activity.art);
			marks[i].set(i == selected, active);
			final View mark = new View(this.activity);
			mark.setBackground(marks[i]);
			item.addView(mark, new LinearLayout.LayoutParams(this.page.px(control()), this.page.px(control())));
			final TextView name = this.page.text(choices[i], this.b.body,
					active ? this.activity.art.text() : LauncherKit.DISABLED);
			final LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0,
					android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			nameParams.leftMargin = this.page.px(LauncherBoard.RADIO_NAME_GAP);
			item.addView(name, nameParams);
			wrapName(name, choices[i], room() - control() - LauncherBoard.RADIO_NAME_GAP - 8);
			item.setContentDescription(choices[i]);
			if (!active && (lockedNote != null)) {
				LauncherViews.onTap(item, false, v -> this.page.showHint(item, lockedNote));
				item.setOnLongClickListener(v -> {
					this.page.showHint(item, lockedNote);
					return true;
				});
			}
			if (active && (choiceTips != null) && (choiceTips[i] != null)) {
				item.setContentDescription(choices[i] + "\n" + choiceTips[i]);
				item.setOnLongClickListener(v -> {
					this.page.showHint(item, choiceTips[choice]);
					return true;
				});
			}
			if (active) {
				LauncherViews.onTap(item, false, v -> {
					if (current[0] == choice) {
						return;
					}
					marks[current[0]].set(false, true);
					current[0] = choice;
					marks[choice].set(true, true);
					changed.accept(choice);
				});
			}
			add(item, control() + LauncherBoard.RADIO_NAME_GAP + measure(choices[i], this.b.body) + 8, this.lineH);
			if (i < (choices.length - 1)) {
				this.grouped.add(this.cells.size() - 1);
			}
		}
		return this;
	}

	OptionRow radio(final String[] choices, final int selected, final IntConsumer changed) {
		return radio(choices, null, selected, changed, null, null);
	}

	/** A caption before a cell of its own kind, kept on one line with it. */
	OptionRow caption(final String caption) {
		final TextView text = this.page.text(caption, this.b.body, this.activity.art.text());
		text.setGravity(Gravity.CENTER_VERTICAL);
		return add(text, measure(caption, this.b.body) + 4, this.lineH).glued();
	}

	private final List<Integer> glued = new ArrayList<>();

	/** The cell added last stays on one line with the next. */
	OptionRow glued() {
		this.glued.add(this.cells.size() - 1);
		return this;
	}

	OptionRow dropdown(final String[] items, final int selected, final boolean enabled, final float w,
			final IntConsumer chosen) {
		final float h = this.b.tablet ? 88 : 72;
		final View menu = this.page.dropdown(items, selected, enabled, h, this.b.body, chosen);
		final FrameLayout cell = new FrameLayout(this.activity);
		this.page.place(cell, menu, 0, (this.lineH - h) / 2, w, h);
		return add(cell, w, this.lineH);
	}

	/**
	 * A choice among several values: its caption (when it has one) and a dropdown as wide as its longest value, so that
	 * a check that belongs to it can follow on the same line.
	 */
	OptionRow choice(final String caption, final String[] items, final int selected, final IntConsumer chosen) {
		float widest = 0;
		for (final String item : items) {
			widest = Math.max(widest, measure(item, this.b.body));
		}
		if (caption != null) {
			caption(caption);
		}
		return dropdown(items, selected, true, Math.max(this.b.tablet ? 220 : 170, widest + (this.b.tablet ? 130 : 100)),
				chosen);
	}

	OptionRow button(final String label, final float w, final boolean enabled, final View.OnClickListener tapped) {
		final float h = this.b.tablet ? 88 : 72;
		final LauncherKit.GlueButton button = this.page.button(label, h, this.b.tablet ? 32 : 24, tapped);
		button.setEnabled(enabled);
		final FrameLayout cell = new FrameLayout(this.activity);
		this.page.place(cell, button, 0, (this.lineH - h) / 2, w, h);
		return add(cell, w, this.lineH);
	}

	/** A text; a path is cut at its start so that its last parts stay readable. */
	TextView info(final String text, final boolean path, final int color) {
		final TextView shown = this.page.text(text, this.b.body, color);
		shown.setGravity(Gravity.CENTER_VERTICAL);
		shown.setEllipsize(path ? TextUtils.TruncateAt.START : TextUtils.TruncateAt.END);
		add(shown, measure(text, this.b.body) + 8, this.lineH);
		return shown;
	}

	TextView info(final String text, final boolean path) {
		return info(text, path, this.activity.art.text());
	}

	/** Lines of facts in two columns, a name and its value; returns the value views in order. */
	List<TextView> facts(final String[][] pairs) {
		final float factH = this.b.tablet ? 68 : 56;
		float nameW = 0;
		for (final String[] pair : pairs) {
			nameW = Math.max(nameW, measure(pair[0], this.b.small));
		}
		nameW += this.b.tablet ? 40 : 24;
		final FrameLayout cell = new FrameLayout(this.activity);
		final List<TextView> values = new ArrayList<>();
		final float valueW = room() - nameW;
		for (int i = 0; i < pairs.length; i++) {
			final TextView name = this.page.text(pairs[i][0], this.b.small, this.activity.art.text2());
			name.setGravity(Gravity.CENTER_VERTICAL);
			this.page.place(cell, name, 0, i * factH, nameW, factH);
			final TextView value = this.page.text(pairs[i][1], this.b.small, this.activity.art.text());
			value.setGravity(Gravity.CENTER_VERTICAL);
			this.page.place(cell, value, nameW, i * factH, valueW, factH);
			values.add(value);
		}
		add(cell, room(), Math.max(this.lineH, (pairs.length * factH) + (this.b.tablet ? 24 : 12)));
		return values;
	}

	/** The cell added last starts a line of its own, and so does the next one. */
	OptionRow alone() {
		this.alone.add(this.cells.size() - 1);
		return this;
	}

	private final List<Integer> alone = new ArrayList<>();

	/**
	 * Moves the cells of one line, from first up to but not including last, so that the line is centred. A line that
	 * starts with a check, or holds a slider or a labelled dropdown, stands at the left edge of the content instead, so
	 * that checks, names of sliders and names of dropdowns share one column.
	 */
	private void centre(final List<float[]> places, final int first, final int last, final float start,
			final float end) {
		if (last <= first) {
			return;
		}
		if (this.checks.contains(first)
				|| (this.glued.contains(first) && ((first + 1) < last) && this.checks.contains(first + 1))) {
			return;
		}
		for (int i = first; i < last; i++) {
			if (this.sliderLines.containsKey(i) || this.formLines.containsKey(i)) {
				return;
			}
		}
		final float right = places.get(last - 1)[0] + this.sizes.get(last - 1)[0];
		final float shift = Math.max(0, ((end - start) - (right - start)) / 2);
		for (int i = first; i < last; i++) {
			places.get(i)[0] += shift;
		}
	}

	/** Places the cells on as many lines as they need and sets the row's height. */
	FrameLayout done() {
		layoutSliders();
		layoutForms();
		final float start = this.labelW;
		final float end = this.labelW + room();
		float x = start;
		float y = this.header;
		float lineTall = 0;
		final List<float[]> places = new ArrayList<>();
		// The cells of a line are centred as a block, so each line records where it starts and where it ends.
		int lineStart = 0;
		for (int i = 0; i < this.cells.size(); i++) {
			final float w = this.sizes.get(i)[0];
			float need = w;
			// A caption keeps its cell on its line, and a radio group keeps its choices on one.
			for (int j = i; (this.glued.contains(j) || this.grouped.contains(j)) && ((j + 1) < this.cells.size()); j++) {
				need += Math.min(this.sizes.get(j + 1)[0], end - start)
						+ (this.glued.contains(j) ? (this.b.tablet ? 12 : 8) : this.gap);
			}
			// A slider has a line to itself: it never follows another control on its line, and nothing follows it.
			final SliderLine slider = this.sliderLines.get(i);
			final boolean ownLine = ((slider != null) && (slider.lead < 0)) || this.sliderLines.containsKey(i - 1)
				|| this.formLines.containsKey(i) || this.formLines.containsKey(i - 1);
			final boolean breakBefore = (x > start)
					&& (((x + need) > end) || ownLine || this.alone.contains(i) || this.alone.contains(i - 1));
			if (breakBefore) {
				centre(places, lineStart, i, start, end);
				lineStart = i;
				y += lineTall;
				x = start;
				lineTall = 0;
			}
			places.add(new float[] { x, y });
			lineTall = Math.max(lineTall, Math.max(this.lineH, this.sizes.get(i)[1]));
			x += w + (this.glued.contains(i) ? (this.b.tablet ? 12 : 8) : this.gap);
		}
		centre(places, lineStart, this.cells.size(), start, end);
		final float bottom = (this.firstH - this.lineH) / 2;
		final float height = this.header + (this.cells.isEmpty() ? 0 : (y + lineTall) - this.header) + bottom;
		for (int i = 0; i < this.cells.size(); i++) {
			final float[] at = places.get(i);
			this.page.place(this.row, this.cells.get(i), at[0], at[1], this.sizes.get(i)[0], this.sizes.get(i)[1]);
		}
		this.row.getLayoutParams().height = this.page.px(height);
		return this.row;
	}
}
