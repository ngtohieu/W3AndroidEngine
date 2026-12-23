package com.etheller.warsmash.desktop.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * The rows of the Options page: a gold group label in a left column and the group's cells flowing from left to right,
 * wrapping onto further lines when they do not fit. A group is built and laid out anew every frame, so a cell that
 * depends on another setting is simply left out or added by the code that builds the group.
 */
final class OptionCells {
	interface Painter {
		/** Draws into the place: the cell's left edge, the top and height of its line, and its width. */
		void draw(float x, float y, float w, float h);
	}

	/** The columns of a slider line, set by the group so that the sliders of one group start and end alike. */
	static final class Spec {
		final float cap, low, end;
		/** Its name is the cell before it, which the group widens to the name column. */
		boolean lead;
		float alignCap, alignLow, alignEnd, alignSw;

		Spec(final float cap, final float low, final float end) {
			this.cap = cap;
			this.low = low;
			this.end = end;
		}
	}

	/** The columns of a labelled dropdown, set by the group so that the names and the dropdowns of one group line up. */
	static final class Form {
		final float cap, drop;
		float alignCap, alignDrop;

		Form(final float cap, final float drop) {
			this.cap = cap;
			this.drop = drop;
		}
	}

	static final class Cell {
		float w;
		final float baseW;
		final Painter painter;
		Spec spec;
		float at;
		int line;
		/** Stays on one line with the cell after it, so that a radio group or a caption is not broken apart. */
		boolean keep;
		/** Has a line of its own, as the lines of a plain list have. */
		boolean alone;
		/** Stays on the line of the slider before it, to the right of it. */
		boolean rider;
		/** Stands close to the cell after it, as a caption does to what it names. */
		boolean tight;
		/** A check box with its name. */
		boolean check;
		/** A dropdown with its name on a line of its own, whose columns the group sets. */
		Form form;

		Cell(final float w, final Painter painter) {
			this.w = w;
			this.baseW = w;
			this.painter = painter;
		}

		/** A slider whose name is the cell before it, such as the check of a volume. */
		Cell named() {
			this.spec.lead = true;
			return this;
		}

		Cell kept() {
			this.keep = true;
			return this;
		}

		Cell tight() {
			this.tight = true;
			return this;
		}

		Cell alone() {
			this.alone = true;
			return this;
		}

		Cell rider() {
			this.rider = true;
			return this;
		}
	}

	/** The geometry of a kind of group, in design pixels. */
	static final class Metrics {
		final float labelCol, gap, firstH, lineH;
		/** The gap from the row's left edge to its label. */
		final float labelX;

		Metrics(final float labelCol, final float gap, final float firstH, final float lineH, final float labelX) {
			this.labelCol = labelCol;
			this.gap = gap;
			this.firstH = firstH;
			this.lineH = lineH;
			this.labelX = labelX;
		}
	}

	static final class Group {
		final String label;
		final String tip;
		final Metrics metrics;
		int labelColour;
		final List<Cell> cells = new ArrayList<>();
		/** The groups indented under this one, such as the Hero Arena block. */
		final List<Group> subs = new ArrayList<>();
		/** Drawn above the cells in their column, or under the label across the row when blockFull. */
		float blockH;
		Painter block;
		boolean blockFull;
		/** A block across the whole row under the cells, which are drawn as usual. */
		boolean blockUnder;
		/** The fill and the rule at the left of a block of sub-rows. */
		boolean subFill = true;
		/** The title over the block of sub-rows, or null for none. */
		String subTitle;
		private int lines;
		private float height;
		private float subsH;
		/** The label broken into lines that fit its column, and the size it is drawn at. */
		private List<String> labelLines = new ArrayList<>();
		private float labelSize;

		Group(final String label, final String tip, final Metrics metrics) {
			this.label = label;
			this.tip = tip;
			this.metrics = metrics;
		}

		Group add(final Cell... more) {
			for (final Cell cell : more) {
				this.cells.add(cell);
			}
			return this;
		}

		Group add(final List<Cell> more) {
			this.cells.addAll(more);
			return this;
		}

		Group block(final float height, final boolean full, final Painter painter) {
			this.blockH = height;
			this.blockFull = full;
			this.block = painter;
			return this;
		}

		Group blockUnder(final float height, final Painter painter) {
			this.blockH = height;
			this.blockUnder = true;
			this.block = painter;
			return this;
		}

		float height() {
			return this.height + this.subsH;
		}
	}

	private final Gui g;
	private final LauncherBoard b;
	private final Runnable click;
	final Metrics main;
	final Metrics sub;
	private final float sliderW;
	/** The widest a slider is drawn, so that a wide window does not stretch it across the screen. */
	private final float sliderMax;
	private final float edgeGap;

	OptionCells(final Gui g, final LauncherBoard b, final Runnable click) {
		this.g = g;
		this.b = b;
		this.click = click;
		final boolean t = b.tablet;
		this.main = new Metrics(t ? 520 : 260, t ? 56 : 32, b.rowH, t ? 110 : 96, b.labelX);
		this.sub = new Metrics(t ? 400 : 200, t ? 56 : 32, t ? 140 : 96, t ? 110 : 96, b.labelX);
		this.sliderW = t ? 360 : 220;
		this.sliderMax = t ? 1000 : 640;
		this.edgeGap = t ? 24 : 16;
	}

	// ---------------------------------------------------------------- layout and drawing

	/** The title line that opens a group, on which the rule that sets the group off runs to both sides of the title. */
	private float headerH(final Group group) {
		// A plain list has no title line, only the room a title line would leave above its first line.
		return group.label == null ? (group.metrics.firstH - group.metrics.lineH) / 2 : group.metrics.lineH * 0.9f;
	}

	/**
	 * Breaks the group's cells into lines for a row of the given width, centres each line and returns the row's height:
	 * the title line, the lines of cells and the blocks.
	 */
	float layout(final Group group, final float rowW) {
		final Metrics m = group.metrics;
		final float start = this.edgeGap;
		final float end = rowW - this.edgeGap;
		alignSliders(group, end - start);
		alignForms(group, end - start);
		float at = start;
		int line = 0;
		int lineStart = 0;
		for (int i = 0; i < group.cells.size(); i++) {
			final Cell cell = group.cells.get(i);
			final float w = Math.min(cell.w, end - start);
			float need = w;
			for (int j = i; group.cells.get(j).keep && ((j + 1) < group.cells.size()); j++) {
				need += gapAfter(group.cells.get(j), m) + Math.min(group.cells.get(j + 1).w, end - start);
			}
			// A slider has a line to itself: it never follows another control on its line, and nothing follows it.
			final Cell before = i > 0 ? group.cells.get(i - 1) : null;
			final boolean ownLine = ((cell.spec != null) && !cell.spec.lead) || (cell.form != null)
					|| ((before != null) && (before.form != null))
					|| ((before != null) && (before.spec != null) && !cell.rider)
					|| ((before != null) && before.rider) || cell.alone || ((before != null) && before.alone);
			if ((at > start) && (((at + need) > end) || ownLine)) {
				centre(group, lineStart, i, start, end);
				lineStart = i;
				line++;
				at = start;
			}
			cell.at = at;
			cell.line = line;
			at += w + gapAfter(cell, m);
		}
		centre(group, lineStart, group.cells.size(), start, end);
		group.lines = group.cells.isEmpty() ? 0 : line + 1;
		final float pad = (m.firstH - m.lineH) / 2;
		final float head = headerH(group);
		float h;
		if (group.blockFull) {
			h = head + group.blockH;
		}
		else if (group.blockUnder) {
			h = head + (group.lines * m.lineH) + pad + group.blockH;
		}
		else {
			h = head + group.blockH + (group.lines * m.lineH) + pad;
		}
		wrapLabel(group, rowW);
		group.height = h;
		float subs = 0;
		for (final Group sub : group.subs) {
			subs += layout(sub, rowW - (2 * subIndent()));
		}
		if ((subs > 0) && (group.subTitle != null)) {
			subs += group.metrics.lineH;
		}
		group.subsH = subs > 0 ? subs + (this.b.tablet ? 16 : 8) : 0;
		return group.height();
	}

	private float gapAfter(final Cell cell, final Metrics m) {
		return cell.tight ? (this.b.tablet ? 12 : 8) : m.gap;
	}

	private float subIndent() {
		return this.b.tablet ? 48 : 24;
	}

	/**
	 * Moves the cells of one line, from first up to but not including last, so that the line is centred. A line that
	 * starts with a check, or holds a slider or a labelled dropdown, stands at the left edge of the content instead, so
	 * that checks, names of sliders and names of dropdowns share one column.
	 */
	private void centre(final Group group, final int first, final int last, final float start, final float end) {
		if (last <= first) {
			return;
		}
		final Cell head = group.cells.get(first);
		if (head.check || (head.keep && head.tight && ((first + 1) < last) && group.cells.get(first + 1).check)) {
			return;
		}
		for (int i = first; i < last; i++) {
			if ((group.cells.get(i).spec != null) || (group.cells.get(i).form != null)) {
				return;
			}
		}
		final Cell tail = group.cells.get(last - 1);
		final float shift = Math.max(0, ((end - start) - ((tail.at + Math.min(tail.w, end - start)) - start)) / 2);
		for (int i = first; i < last; i++) {
			group.cells.get(i).at += shift;
		}
	}

	/**
	 * Gives every slider of the group a line of its own: names, Low texts and values take the widest of the group and
	 * the slider the rest, so that the sliders of a group line up.
	 */
	private void alignSliders(final Group group, final float room) {
		float nameCol = 0;
		float lowCol = 0;
		float endCol = this.b.tablet ? 150 : 100;
		float reserve = 0;
		boolean any = false;
		for (int i = 0; i < group.cells.size(); i++) {
			final Spec spec = group.cells.get(i).spec;
			if ((i > 0) && group.cells.get(i).rider && (group.cells.get(i - 1).spec != null)) {
				// What stands to the right of a slider takes its room from the sliders of the group alike.
				reserve = Math.max(reserve, group.cells.get(i).w + group.metrics.gap);
			}
			if (spec == null) {
				continue;
			}
			any = true;
			nameCol = Math.max(nameCol, spec.lead && (i > 0) ? group.cells.get(i - 1).baseW : spec.cap);
			lowCol = Math.max(lowCol, spec.low);
			endCol = Math.max(endCol, spec.end);
		}
		if (!any) {
			return;
		}
		for (int i = 0; i < group.cells.size(); i++) {
			final Cell cell = group.cells.get(i);
			if (cell.spec == null) {
				continue;
			}
			final boolean lead = cell.spec.lead && (i > 0);
			cell.spec.alignCap = lead ? 0 : nameCol;
			cell.spec.alignLow = lowCol;
			cell.spec.alignEnd = cell.spec.end > 0 ? endCol : 0;
			final float lineRoom = (lead ? room - nameCol - group.metrics.gap : room) - reserve;
			final float taken = cell.spec.alignCap + lowCol + cell.spec.alignEnd + 22;
			final float sw = Math.max(80, Math.min(this.sliderMax, lineRoom - taken - 0.01f));
			if (lead) {
				group.cells.get(i - 1).w = nameCol;
			}
			cell.spec.alignSw = sw;
			final boolean carries = ((i + 1) < group.cells.size()) && group.cells.get(i + 1).rider;
			cell.w = taken + sw + (carries ? 0 : reserve);
		}
	}

	/** Gives the labelled dropdowns of the group one column for the names and one width for the dropdowns. */
	private void alignForms(final Group group, final float room) {
		float nameCol = 0;
		float dropCol = 0;
		for (final Cell cell : group.cells) {
			if (cell.form != null) {
				nameCol = Math.max(nameCol, cell.form.cap);
				dropCol = Math.max(dropCol, cell.form.drop);
			}
		}
		for (final Cell cell : group.cells) {
			if (cell.form != null) {
				cell.form.alignCap = nameCol;
				cell.form.alignDrop = Math.min(dropCol, Math.max(0, room - nameCol - FORM_GAP));
				cell.w = room;
			}
		}
	}

	private static final float FORM_GAP = 16;

	private float markSize(final Metrics m) {
		return Math.min(m.lineH * 0.5f, this.b.body * 1.15f);
	}

	/** The title is one line in the middle of the title line; a title wider than the room shrinks to fit. */
	private void wrapLabel(final Group group, final float rowW) {
		if (group.label == null) {
			return;
		}
		final Metrics m = group.metrics;
		final float room = rowW - (2 * (this.edgeGap + 80)) - (group.tip != null ? markSize(m) + 14 : 0);
		float size = this.b.body;
		final float width = this.g.width(group.label, size);
		if (width > room) {
			size *= room / width;
		}
		group.labelLines = new ArrayList<>();
		group.labelLines.add(group.label);
		group.labelSize = size;
	}

	/** Draws a laid out group at the top left of its row. */
	void draw(final Group group, final float x, final float y, final float rowW) {
		final Metrics m = group.metrics;
		final float pad = (m.firstH - m.lineH) / 2;
		final float head = headerH(group);
		if (group.label != null) {
			if ((group.tip != null) && this.g.over(x, y, rowW, head)) {
				this.g.tip(group.tip);
			}
			// The title and its mark stand in the middle of the rule that sets the group off.
			final float mark = markSize(m);
			final float titleW = this.g.width(group.label, group.labelSize) + 4;
			final float total = titleW + (group.tip != null ? 14 + mark : 0);
			final float left = x + ((rowW - total) / 2);
			final float centre = y + (head / 2);
			final float ruleGap = this.b.tablet ? 32 : 20;
			this.g.fill(x + this.edgeGap, centre - 1, Math.max(0, left - ruleGap - x - this.edgeGap), 2, 0x2EFFFFFF);
			this.g.fill(left + total + ruleGap, centre - 1,
					Math.max(0, x + rowW - this.edgeGap - (left + total + ruleGap)), 2, 0x2EFFFFFF);
			this.g.text(group.label, left, centre - (m.lineH / 2), titleW + 8, m.lineH, group.labelSize,
					group.labelColour != 0 ? group.labelColour : this.g.palette.gold, Align.left);
			if (group.tip != null) {
				final float mx = left + titleW + 14;
				this.g.circle(true, mx, centre - (mark / 2), mark, this.g.palette.text2);
				this.g.text("i", mx, centre - (mark / 2), mark, mark, this.b.small, this.g.palette.text2, Align.center);
			}
		}
		float top = y + head;
		if (group.block != null) {
			if (group.blockUnder) {
				group.block.draw(x, top + (group.lines * m.lineH) + pad, rowW, group.blockH);
			}
			else if (group.blockFull) {
				group.block.draw(x, y + head, rowW, group.blockH);
			}
			else {
				group.block.draw(x + this.edgeGap, top, rowW - (2 * this.edgeGap), group.blockH);
				top += group.blockH;
			}
		}
		else if (group.blockFull) {
			return;
		}
		final float end = rowW - this.edgeGap;
		for (final Cell cell : group.cells) {
			final float w = Math.min(cell.w, end - this.edgeGap);
			cell.painter.draw(x + cell.at, top + (cell.line * m.lineH), w, m.lineH);
		}
		float subY = y + group.height;
		if (!group.subs.isEmpty()) {
			final float subX = x + this.edgeGap;
			final float subW = rowW - (2 * this.edgeGap);
			final float pf = this.b.tablet ? 8 : 4;
			subY += pf;
			final float subH = group.subsH - (2 * pf);
			if (group.subFill) {
				this.g.fill(subX, subY, subW - (this.b.tablet ? 24 : 16), subH, 0x66000000);
				this.g.fill(subX, subY, 4, subH, this.g.art.reforged ? 0xFF6D5522 : 0xFF8F7420);
			}
			if (group.subTitle != null) {
				this.g.text(group.subTitle, subX, subY, subW - (this.b.tablet ? 24 : 16), m.lineH, this.b.body,
						this.g.palette.gold, Align.center);
				subY += m.lineH;
			}
			for (final Group sub : group.subs) {
				draw(sub, subX + (this.b.tablet ? 24 : 12), subY, subW - (this.b.tablet ? 48 : 24));
				subY += sub.height();
			}
		}
	}

	// ---------------------------------------------------------------- cells

	private float text(final String value) {
		return this.g.width(value, this.b.body);
	}

	private void hover(final float x, final float y, final float w, final float h, final String tip) {
		if ((tip != null) && this.g.over(x, y, w, h)) {
			this.g.tip(tip);
		}
	}

	/** A line of text, such as the caption of a slider. */
	Cell caption(final String value, final boolean enabled) {
		final float w = text(value);
		return new Cell(w, (x, y, cw, h) -> this.g.text(value, x, y, cw, h, this.b.body,
				enabled ? this.g.palette.text : SkinArt.Palette.DISABLED, Align.left)).kept().tight();
	}

	/** A value or a note: text that is set to the width it is given and, when it is cut, shows in full over the mouse. */
	Cell info(final String value, final float maxW, final int colour, final String tip) {
		final float w = Math.min(maxW, text(value));
		return new Cell(w, (x, y, cw, h) -> {
			final boolean cut = this.g.fittedText(value, x, y, cw, h, this.b.body, colour, Align.left);
			if (cut && this.g.over(x, y, cw, h)) {
				this.g.tip(value);
			}
			else {
				hover(x, y, cw, h, tip);
			}
		});
	}

	Cell check(final String id, final String name, final boolean on, final boolean enabled,
			final Consumer<Boolean> changed, final String tip) {
		final float c = this.b.control;
		final float gap = 14;
		final float tw = text(name);
		final Cell cell = new Cell(c + gap + tw, (x, y, cw, h) -> {
			final float cy = y + ((h - c) / 2);
			boolean clicked = false;
			if (enabled) {
				clicked = this.g.check("check" + id, x, cy, c, on);
				clicked |= (this.g.hit("checkName" + id, x + c, y, Math.max(0, cw - c), h) & Gui.CLICK) != 0;
			}
			else {
				this.g.checkOff(x, cy, c, on);
			}
			this.g.fittedText(name, x + c + gap, y, cw - c - gap, h, this.b.body,
					enabled ? this.g.palette.text : SkinArt.Palette.DISABLED, Align.left);
			hover(x, y, cw, h, tip);
			if (clicked) {
				this.click.run();
				changed.accept(!on);
			}
		});
		cell.check = true;
		return cell;
	}

	/**
	 * A slider over the whole values from min to max in steps of step, with an optional caption before it and the
	 * value after it (or the texts of its two ends when valueText is null).
	 */
	Cell slider(final String id, final String caption, final int min, final int max, final int step, final int current,
			final IntFunction<String> valueText, final String low, final String high, final boolean enabled,
			final IntConsumer changed, final String tip) {
		// The name keeps clear of the knob, which stands half over the start of the track.
		final float capW = caption == null ? 0 : text(caption) + 16 + (this.b.control / 2);
		final float lowW = low == null ? 0 : text(low) + 12;
		float endW = 0;
		if (valueText != null) {
			endW = Math.max(text(valueText.apply(min)), text(valueText.apply(max)));
			// A slider of a few named places has the room of the longest name.
			if (((max - min) / step) <= 12) {
				for (int value = min; value <= max; value += step) {
					endW = Math.max(endW, text(valueText.apply(value)));
				}
			}
			endW += 12;
		}
		else if (high != null) {
			endW = text(high) + 12;
		}
		final Spec spec = new Spec(capW, lowW, endW);
		final Cell cell = new Cell(capW + lowW + this.sliderW + endW, (x, y, cw, h) -> {
			final float c = this.b.control;
			final float cy = y + ((h - c) / 2);
			float at = x;
			if (caption != null) {
				this.g.text(caption, at, y, spec.alignCap, h, this.b.body,
						enabled ? this.g.palette.text : SkinArt.Palette.DISABLED, Align.left);
			}
			at += spec.alignCap;
			if (low != null) {
				this.g.text(low, at, y, spec.alignLow, h, this.b.body * 0.85f, enabled ? this.g.palette.text
						: SkinArt.Palette.DISABLED, Align.left);
				at += spec.alignLow;
			}
			final float sw = spec.alignSw;
			final int normal = Math.round(((current - min) * 100f) / (max - min));
			int shown = current;
			if (enabled) {
				final int next = this.g.slider("slider" + id, at, cy, sw, c, normal);
				// A slider of 101 places cannot stand on every value, so an untouched one shows the value as stored.
				if (next != normal) {
					shown = min + (Math.round((((max - min) / (float) step) * next) / 100f) * step);
				}
				if (this.g.released("slider" + id) && (shown != current)) {
					changed.accept(shown);
				}
			}
			else {
				this.g.sliderOff(at, cy, sw, c, normal);
			}
			at += sw + 22;
			if (valueText != null) {
				this.g.text(valueText.apply(shown), at, y, spec.alignEnd, h, this.b.body,
						enabled ? this.g.palette.gold : SkinArt.Palette.DISABLED, Align.left);
			}
			else if (high != null) {
				this.g.text(high, at, y, spec.alignEnd, h, this.b.body,
						enabled ? this.g.palette.gold : SkinArt.Palette.DISABLED, Align.left);
			}
			hover(x, y, cw, h, tip);
		});
		cell.spec = spec;
		return cell;
	}

	/** A slider that stands on a few named places, the name of the one it is on shown after it. */
	Cell stops(final String id, final String caption, final String[] names, final int selected, final boolean enabled,
			final IntConsumer changed, final String tip) {
		return slider(id, caption, 0, names.length - 1, 1, selected, v -> names[v], null, null, enabled, changed, tip);
	}

	/** The choices of a radio group, each one a cell. */
	List<Cell> radio(final String id, final String[] choices, final boolean[] enabled, final int selected,
			final IntConsumer changed, final String[] tips) {
		final List<Cell> cells = new ArrayList<>();
		for (int j = 0; j < choices.length; j++) {
			final int choice = j;
			final float c = this.b.control;
			final float tw = text(choices[j]);
			cells.add(new Cell(c + LauncherBoard.RADIO_NAME_GAP + tw, (x, y, cw, h) -> {
				final boolean open = (enabled == null) || enabled[choice];
				final boolean clicked = this.g.radio("radio" + id + choice, x, y + ((h - c) / 2), c, choice == selected,
						cw);
				this.g.fittedText(choices[choice], x + c + LauncherBoard.RADIO_NAME_GAP, y,
						cw - c - LauncherBoard.RADIO_NAME_GAP, h, this.b.body,
						open ? this.g.palette.text : SkinArt.Palette.DISABLED, Align.left);
				if ((tips != null) && (tips[choice] != null)) {
					hover(x, y, cw, h, tips[choice]);
				}
				if (clicked && open && (choice != selected)) {
					this.click.run();
					changed.accept(choice);
				}
			}));
		}
		for (int j = 0; j < (cells.size() - 1); j++) {
			cells.get(j).keep = true;
		}
		return cells;
	}

	Cell dropdown(final String id, final String[] items, final int selected, final boolean enabled,
			final IntConsumer changed, final String tip) {
		float widest = 0;
		for (final String item : items) {
			widest = Math.max(widest, text(item));
		}
		final float h = this.b.tablet ? 96 : 72;
		final float w = Math.min(this.b.tablet ? 640 : 400, widest + (this.b.control * 2.6f) + 24);
		return new Cell(Math.max(this.b.tablet ? 240 : 150, w), (x, y, cw, lh) -> {
			this.g.dropdown("drop" + id, items, selected, x, y + ((lh - h) / 2), cw, h, this.b.body, enabled, null,
					changed);
			hover(x, y, cw, lh, tip);
		});
	}

	/** A choice among several values: a dropdown, with its name before it when it has one. */
	Cell choice(final String id, final String caption, final String[] items, final int selected,
			final IntConsumer changed, final String tip) {
		final Cell menu = dropdown(id, items, selected, true, changed, tip);
		return caption == null ? menu : labelled(caption, menu);
	}

	/** A dropdown on a line of its own with its name before it, in the columns of the group's other such lines. */
	Cell labelled(final String caption, final Cell menu) {
		final Form form = new Form(text(caption) + 8, menu.baseW);
		final Cell cell = new Cell(form.cap + FORM_GAP + form.drop, (x, y, cw, h) -> {
			this.g.text(caption, x, y, form.alignCap, h, this.b.body, this.g.palette.text, Align.left);
			menu.painter.draw(x + form.alignCap + FORM_GAP, y, form.alignDrop, h);
		});
		cell.form = form;
		return cell;
	}

	Cell button(final String id, final String label, final int tone, final Runnable pressed, final String tip) {
		return button(id, label, tone, pressed, tip, this.b.tablet ? 260 : 160);
	}

	/** A cell of two parts: a caption and what it names, which stay on one line. */
	Cell captioned(final String caption, final Cell inner) {
		final float capW = text(caption) + 16;
		return new Cell(capW + inner.w, (x, y, cw, h) -> {
			this.g.text(caption, x, y, capW, h, this.b.body, this.g.palette.text, Align.left);
			inner.painter.draw(x + capW, y, Math.max(0, cw - capW), h);
		});
	}

	Cell button(final String id, final String label, final int tone, final Runnable pressed, final String tip,
			final float minW) {
		final float size = this.b.tablet ? 32 : 24;
		final float w = this.g.width(label, size) + (this.b.tablet ? 80 : 48);
		return new Cell(Math.max(minW, w), (x, y, cw, h) -> {
			final float bh = Math.min(h - 12, this.b.tablet ? 96 : 76);
			if (this.g.button(id, label, x, y + ((h - bh) / 2), cw, bh, size, tone) && (tone != Gui.TONE_OFF)) {
				this.click.run();
				pressed.run();
			}
			hover(x, y, cw, h, tip);
		});
	}

	/** Small label and value lines in two columns, for the facts of the Game data and About rows. */
	Painter facts(final List<String[]> facts) {
		return (x, y, w, h) -> {
			final float size = this.b.small;
			final float lineH = factsLine();
			final float colW = w / 2;
			final float nameW = colW * 0.4f;
			final int rows = (facts.size() + 1) / 2;
			for (int i = 0; i < facts.size(); i++) {
				final float fx = x + ((i / rows) * colW);
				final float fy = y + ((i % rows) * lineH);
				this.g.fittedText(facts.get(i)[0], fx, fy, nameW - 8, lineH, size, this.g.palette.text2, Align.left);
				if (facts.get(i).length > 2) {
					if (this.g.link("fact" + facts.get(i)[0], facts.get(i)[1], fx + nameW, fy, colW - nameW - 16, lineH,
							size, this.g.palette.gold)) {
						this.click.run();
						Gdx.net.openURI(facts.get(i)[2]);
					}
					continue;
				}
				final boolean cut = this.g.fittedText(facts.get(i)[1], fx + nameW, fy, colW - nameW - 16, lineH, size,
						this.g.palette.text, Align.left);
				if (cut && this.g.over(fx + nameW, fy, colW - nameW - 16, lineH)) {
					this.g.tip(facts.get(i)[1]);
				}
			}
		};
	}

	/** High enough for a value on two small lines. */
	float factsLine() {
		return this.b.tablet ? 52 : 48;
	}

	float factsHeight(final int count) {
		return ((count + 1) / 2) * factsLine();
	}
}
