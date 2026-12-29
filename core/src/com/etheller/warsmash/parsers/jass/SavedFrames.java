package com.etheller.warsmash.parsers.jass;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.FramePointAssignment;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScriptPoint;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.FrameJournal.Call;
import com.etheller.warsmash.parsers.jass.FrameJournal.Destroyed;
import com.etheller.warsmash.parsers.jass.FrameJournal.FrameSettings;
import com.etheller.warsmash.parsers.jass.FrameJournal.Made;
import com.etheller.warsmash.parsers.jass.FrameJournal.Route;
import com.etheller.warsmash.parsers.jass.FrameJournal.Setting;
import com.etheller.warsmash.parsers.jass.FrameJournal.Toc;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;

/**
 * The frames of the Frame API in a saved game. A load reads the map's TOC files again, makes the frames again in the
 * order the script made them, with the natives the script used, and puts them as they were: a frame of the save is
 * told by how it came to be (made by the script, part of what a template made, a part of the game's interface), never
 * by its fields. All of it before the script's variables are read, which name frames by their numbers.
 */
final class SavedFrames implements ScriptUiState.FrameSaver {
	private static final int REF_NONE = 0;
	private static final int REF_ROOT = 1;
	private static final int REF_FIRST = 2;

	private static final int ROUTE_PART = 0;
	private static final int ROUTE_ORIGIN = 1;
	private static final int ROUTE_NAME = 2;
	private static final int ROUTE_CHILD = 3;

	private static final int STEP_END = 0;
	private static final int STEP_TOC = 1;
	private static final int STEP_MAKE = 2;
	private static final int STEP_SET = 3;
	private static final int STEP_DESTROY = 4;
	private static final int STEP_HIDE_ORIGIN = 5;

	private static final int POINT_KEPT = 0;
	private static final int POINT_SET = 1;
	private static final int POINT_FILLED = 2;
	private static final int POINT_SCREEN = 3;

	private static final int SHOWN = 1;
	/** By the script, before it took the frame into its own. */
	private static final int SHOWN_HIDDEN_BEFORE = 2;

	private static final int VALUE_NULL = 0;
	private static final int VALUE_INTEGER = 1;
	private static final int VALUE_REAL = 2;
	private static final int VALUE_STRING = 3;
	private static final int VALUE_BOOLEAN = 4;
	private static final int VALUE_FRAME = 5;
	private static final int VALUE_CONSTANT = 6;

	private static final int INPUT_END = 0;
	private static final int INPUT_CHECKED = 1;
	private static final int INPUT_TEXT = 2;
	private static final int INPUT_CHOSEN = 3;
	private static final int INPUT_LINES = 4;
	private static final int INPUT_SLIDER = 5;
	private static final int INPUT_BAR = 6;

	private final FrameNatives natives;

	SavedFrames(final FrameNatives natives) {
		this.natives = natives;
	}

	private static void writeString(final DataOutputStream out, final String text) throws IOException {
		if (text == null) {
			out.writeInt(-1);
			return;
		}
		final byte[] bytes = JassStrings.toBytes(text);
		out.writeInt(bytes.length);
		out.write(bytes);
	}

	private static String readString(final DataInputStream in) throws IOException {
		final int length = in.readInt();
		if (length < 0) {
			return null;
		}
		if (length > in.available()) {
			throw new IOException("Damaged save: a text of " + length + " bytes");
		}
		final byte[] bytes = new byte[length];
		in.readFully(bytes);
		return JassStrings.fromBytes(bytes, 0, length);
	}

	@Override
	public int idOf(final UIFrame frame) {
		final Integer id = this.natives.keep().knownId(frame);
		return id == null ? 0 : id;
	}

	@Override
	public void addGone(final UIFrame frame) {
		this.natives.keep().addGone(frame);
	}

	@Override
	public boolean isGone(final UIFrame frame) {
		return this.natives.keep().isGone(frame);
	}

	@Override
	public UIFrame frameOf(final int id) {
		return this.natives.keep().frameOf(id);
	}

	@Override
	public List<Object> registrations() {
		return this.natives.keep().allRegistrations();
	}

	@Override
	public byte[] capture() {
		this.natives.commands().runWaiting();
		try {
			return new Writer().write();
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void restore(final byte[] saved) throws IOException {
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(saved))) {
			new Reader(in).read();
		}
	}

	private final class Writer {
		private final FrameKeep keep = SavedFrames.this.natives.keep();
		private final GameUI gameUI = SavedFrames.this.natives.gameUI();
		private final Map<UIFrame, Integer> refs = new IdentityHashMap<>();
		private final Map<UIFrame, int[]> parts = new IdentityHashMap<>();
		private final ByteArrayOutputStream routeBytes = new ByteArrayOutputStream();
		private final DataOutputStream routes = new DataOutputStream(this.routeBytes);
		private int routeCount;
		/** The frames the script set something of, by their numbers. */
		private final List<UIFrame> set = new ArrayList<>(this.keep.journal.settings.keySet());

		byte[] write() throws IOException {
			final List<Made> made = new ArrayList<>(this.keep.journal.made.values());
			made.sort(Comparator.comparingLong(frame -> frame.order));
			for (int i = 0; i < made.size(); i++) {
				final UIFrame[] frames = made.get(i).parts;
				for (int part = 0; part < frames.length; part++) {
					this.parts.putIfAbsent(frames[part], new int[] { i, part });
				}
			}
			this.set.sort(Comparator.comparingInt(SavedFrames.this::idOf));
			for (final Iterator<UIFrame> frames = this.set.iterator(); frames.hasNext();) {
				if (ref(frames.next()) < 0) {
					frames.remove();
				}
			}
			final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
			final DataOutputStream body = new DataOutputStream(bodyBytes);
			writeSteps(body, made);
			writeNumbers(body);
			writePlaces(body);
			writeShown(body);
			writeInput(body, made);
			body.writeBoolean(this.gameUI.isAutoPosition());

			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			out.writeInt(this.routeCount);
			this.routeBytes.writeTo(out);
			bodyBytes.writeTo(out);
			return bytes.toByteArray();
		}

		/** The number a frame has in the save, or -1 when it can not be found again. */
		private int ref(final UIFrame frame) throws IOException {
			if (frame == null) {
				return REF_NONE;
			}
			if (frame == this.gameUI) {
				return REF_ROOT;
			}
			final Integer known = this.refs.get(frame);
			if (known != null) {
				return known;
			}
			final int[] part = this.parts.get(frame);
			final Route route = this.keep.journal.routes.get(frame);
			int ref = -1;
			if (part != null) {
				this.routes.writeByte(ROUTE_PART);
				this.routes.writeInt(part[0]);
				this.routes.writeInt(part[1]);
				ref = REF_FIRST + this.routeCount++;
			}
			else if (route != null) {
				ref = writeRoute(route);
			}
			else {
				final UIFrame first = this.keep.journal.firstParent.get(frame);
				final UIFrame parent = first == null ? frame.getParent() : first;
				final int parentRef = parent == null ? -1 : ref(parent);
				if (parentRef > 0) {
					int index = 0;
					for (final UIFrame child : first == null ? this.keep.journal.gameChildrenOf(parent)
							: this.keep.journal.firstChildren.get(first)) {
						if (child == frame) {
							this.routes.writeByte(ROUTE_CHILD);
							this.routes.writeInt(parentRef);
							writeString(this.routes, frame.getName());
							this.routes.writeInt(index);
							ref = REF_FIRST + this.routeCount++;
							break;
						}
						if (Objects.equals(child.getName(), frame.getName())) {
							index++;
						}
					}
				}
			}
			this.refs.put(frame, ref);
			return ref;
		}

		private int writeRoute(final Route route) throws IOException {
			this.routes.writeByte(route.originType >= 0 ? ROUTE_ORIGIN : ROUTE_NAME);
			this.routes.writeInt(route.originType);
			this.routes.writeInt(route.index);
			writeString(this.routes, route.name);
			return REF_FIRST + this.routeCount++;
		}

		/** What the script did, in its order. */
		private void writeSteps(final DataOutputStream out, final List<Made> made) throws IOException {
			final Map<Long, byte[]> steps = new java.util.TreeMap<>();
			for (final Toc toc : this.keep.journal.tocs) {
				final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				final DataOutputStream step = new DataOutputStream(bytes);
				step.writeByte(STEP_TOC);
				writeString(step, toc.path);
				steps.put(toc.order, bytes.toByteArray());
			}
			for (final Made frame : made) {
				final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				final DataOutputStream step = new DataOutputStream(bytes);
				step.writeByte(STEP_MAKE);
				step.writeByte(frame.kind);
				writeString(step, frame.type);
				writeString(step, frame.name);
				// An owner that is gone while the frame is not: the script had moved the frame away from it.
				step.writeInt(this.keep.isGone(frame.owner) ? REF_NONE : Math.max(REF_NONE, ref(frame.owner)));
				writeString(step, frame.inherits);
				step.writeInt(frame.createContext);
				steps.put(frame.order, bytes.toByteArray());
				if (frame.goneOrder != 0) {
					steps.put(frame.goneOrder, goneStep(frame));
				}
			}
			for (final UIFrame frame : this.set) {
				final FrameSettings settings = this.keep.journal.settings.get(frame);
				for (final Setting setting : Setting.values()) {
					final Call call = settings.calls[setting.ordinal()];
					if ((call != null) && isStillSet(frame, setting, call)) {
						final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
						final DataOutputStream step = new DataOutputStream(bytes);
						step.writeByte(STEP_SET);
						writeString(step, setting.name());
						step.writeInt(ref(frame));
						step.writeByte(call.arguments.length);
						for (final JassValue argument : call.arguments) {
							writeValue(step, argument);
						}
						steps.put(call.order, bytes.toByteArray());
					}
				}
			}
			for (final Destroyed destroyed : this.keep.journal.destroyed) {
				if ((destroyed.made != null) && (destroyed.made.goneOrder != 0)
						&& (destroyed.made.goneOrder < destroyed.order)) {
					// It goes with what it was made with.
					continue;
				}
				final int ref = destroyed.route != null ? writeRoute(destroyed.route) : ref(destroyed.frame);
				if (ref >= 0) {
					final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
					final DataOutputStream step = new DataOutputStream(bytes);
					step.writeByte(STEP_DESTROY);
					step.writeInt(ref);
					steps.put(destroyed.order, bytes.toByteArray());
				}
			}
			for (final long order : this.keep.journal.originHidden) {
				steps.put(order, new byte[] { STEP_HIDE_ORIGIN });
			}
			for (final byte[] step : steps.values()) {
				out.write(step);
			}
			out.writeByte(STEP_END);
		}

		/** The parts the script had taken out stay; of their moves only the last is kept, which may come later. */
		private byte[] goneStep(final Made made) throws IOException {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream step = new DataOutputStream(bytes);
			for (final UIFrame part : made.parts) {
				if ((this.keep.journal.partOf.get(part) == made)
						&& this.keep.journal.isMovedAfter(part, made.goneOrder)) {
					step.writeByte(STEP_SET);
					writeString(step, Setting.PARENT.name());
					step.writeInt(ref(part));
					step.writeByte(1);
					writeValue(step, null);
				}
			}
			step.writeByte(STEP_DESTROY);
			step.writeInt(ref(made.parts[0]));
			return bytes.toByteArray();
		}

		/** The texts a player types or chooses are kept as they are; the game may have written over the others. */
		private boolean isStillSet(final UIFrame frame, final Setting setting, final Call call) {
			if (setting != Setting.TEXT) {
				return true;
			}
			if ((frame instanceof EditBoxFrame) || (frame instanceof TextAreaFrame) || (frame instanceof PopupMenuFrame)) {
				return false;
			}
			final StringFrame target = SavedFrames.this.natives.textFrame(frame);
			final String text = call.arguments[0] == null ? null
					: call.arguments[0].visit(StringJassValueVisitor.getInstance());
			return (target != null) && Objects.equals(target.getText(), this.gameUI.getTrigStr(text == null ? "" : text));
		}

		private void writeValue(final DataOutputStream out, final JassValue value) throws IOException {
			if (value instanceof IntegerJassValue) {
				out.writeByte(VALUE_INTEGER);
				out.writeInt(((IntegerJassValue) value).getValue());
			}
			else if (value instanceof RealJassValue) {
				out.writeByte(VALUE_REAL);
				out.writeDouble(((RealJassValue) value).getValue());
			}
			else if (value instanceof BooleanJassValue) {
				out.writeByte(VALUE_BOOLEAN);
				out.writeBoolean(value.visit(BooleanJassValueVisitor.getInstance()));
			}
			else if (value instanceof StringJassValue) {
				out.writeByte(VALUE_STRING);
				writeString(out, value.visit(StringJassValueVisitor.getInstance()));
			}
			else {
				final Object handle = value instanceof HandleJassValue ? ((HandleJassValue) value).getJavaValue() : null;
				if (handle instanceof UIFrame) {
					out.writeByte(VALUE_FRAME);
					out.writeInt(Math.max(REF_NONE, ref((UIFrame) handle)));
				}
				else if (handle instanceof ConvertedConstant) {
					out.writeByte(VALUE_CONSTANT);
					writeString(out, ((ConvertedConstant) handle).getTypeName());
					out.writeInt(((ConvertedConstant) handle).getValue());
				}
				else {
					out.writeByte(VALUE_NULL);
				}
			}
		}

		private void writeNumbers(final DataOutputStream out) throws IOException {
			final int count = this.keep.idCount();
			out.writeInt(count);
			for (int id = 1; id <= count; id++) {
				final UIFrame frame = this.keep.frameOf(id);
				if (frame != null) {
					out.writeInt(id);
					out.writeInt(ref(frame));
				}
			}
			out.writeInt(0);
		}

		private void writePlaces(final DataOutputStream out) throws IOException {
			for (final UIFrame frame : this.set) {
				if (!this.keep.journal.settings.get(frame).placed || !(frame instanceof AbstractRenderableFrame)) {
					continue;
				}
				final AbstractRenderableFrame placed = (AbstractRenderableFrame) frame;
				out.writeInt(ref(frame));
				out.writeFloat(placed.getAssignedWidth());
				out.writeFloat(placed.getAssignedHeight());
				final List<FramePoint> points = placed.getFramePoints();
				final List<FramePointAssignment> assignments = placed.getFramePointAssignments();
				out.writeByte(points.size());
				for (int i = 0; i < points.size(); i++) {
					out.writeByte(points.get(i).ordinal());
					writePoint(out, assignments.get(i), placed.isFilledPoint(points.get(i)));
				}
			}
			out.writeInt(REF_NONE);
		}

		private void writePoint(final DataOutputStream out, final FramePointAssignment assignment, final boolean filled)
				throws IOException {
			if (assignment instanceof FrameNatives.ScreenPoint) {
				out.writeByte(POINT_SCREEN);
				out.writeFloat(((FrameNatives.ScreenPoint) assignment).screenX);
				out.writeFloat(((FrameNatives.ScreenPoint) assignment).screenY);
				return;
			}
			if (assignment instanceof SetPoint) {
				final SetPoint point = (SetPoint) assignment;
				final int other = point.getOther() == null ? -1 : ref(point.getOther());
				if (other > 0) {
					out.writeByte(filled ? POINT_FILLED : POINT_SET);
					out.writeInt(other);
					out.writeByte(point.getOtherPoint().ordinal());
					out.writeFloat(point.getX());
					out.writeFloat(point.getY());
					return;
				}
				if ((point.getOther() != null) && this.keep.isGone(point.getOther())) {
					// The frame stays where the destroyed one was.
					out.writeByte(POINT_SCREEN);
					out.writeFloat(point.getX(this.gameUI, null));
					out.writeFloat(point.getY(this.gameUI, null));
					return;
				}
			}
			out.writeByte(POINT_KEPT);
		}

		private void writeShown(final DataOutputStream out) throws IOException {
			for (final UIFrame frame : this.set) {
				if (this.keep.journal.settings.get(frame).shown && (frame instanceof AbstractRenderableFrame)) {
					final AbstractRenderableFrame shown = (AbstractRenderableFrame) frame;
					out.writeInt(ref(frame));
					if (SavedFrames.this.natives.isScriptOwned(frame)) {
						out.writeByte((shown.isShownByGame() && (frame != this.keep.hoveredTooltip) ? SHOWN : 0)
								| (shown.isScriptHidden() ? SHOWN_HIDDEN_BEFORE : 0));
					}
					else {
						out.writeByte(shown.isScriptHidden() ? 0 : SHOWN);
					}
				}
			}
			out.writeInt(REF_NONE);
		}

		/** What the player typed, chose, checked and moved, and the values of sliders and bars. */
		private void writeInput(final DataOutputStream out, final List<Made> made) throws IOException {
			final Set<UIFrame> frames = new LinkedHashSet<>();
			for (final Made frame : made) {
				for (final UIFrame part : frame.parts) {
					if (this.keep.journal.partOf.containsKey(part)) {
						frames.add(part);
					}
				}
			}
			final List<UIFrame> own = new ArrayList<>();
			for (final Set<UIFrame> with : java.util.Arrays.asList(this.keep.ranges.keySet(), this.keep.values.keySet())) {
				for (final UIFrame frame : with) {
					if (!frames.contains(frame) && !own.contains(frame)) {
						own.add(frame);
					}
				}
			}
			own.sort(Comparator.comparingInt(SavedFrames.this::idOf));
			frames.addAll(own);
			for (final UIFrame frame : frames) {
				if (!this.keep.isGone(frame) && (ref(frame) > 0)) {
					writeInput(out, frame);
				}
			}
			out.writeByte(INPUT_END);
		}

		private void writeInput(final DataOutputStream out, final UIFrame frame) throws IOException {
			if ((frame instanceof CheckBoxFrame) || (frame instanceof SimpleCheckBoxFrame)) {
				out.writeByte(INPUT_CHECKED);
				out.writeInt(ref(frame));
				out.writeBoolean(frame instanceof CheckBoxFrame ? ((CheckBoxFrame) frame).isChecked()
						: ((SimpleCheckBoxFrame) frame).isChecked());
			}
			else if (frame instanceof EditBoxFrame) {
				out.writeByte(INPUT_TEXT);
				out.writeInt(ref(frame));
				writeString(out, ((EditBoxFrame) frame).getText());
			}
			else if (frame instanceof PopupMenuFrame) {
				final StringFrame title = SavedFrames.this.natives.textFrame(frame);
				out.writeByte(INPUT_CHOSEN);
				out.writeInt(ref(frame));
				out.writeInt(((PopupMenuFrame) frame).getSelectedIndex());
				writeString(out, title == null ? null : title.getText());
			}
			else if (frame instanceof TextAreaFrame) {
				final TextAreaFrame area = (TextAreaFrame) frame;
				final List<String> lines = area.getAddedLines();
				out.writeByte(INPUT_LINES);
				out.writeInt(ref(frame));
				writeString(out, area.getBrokenText());
				out.writeInt(lines.size());
				for (final String line : lines) {
					writeString(out, line);
				}
			}
			else if (frame instanceof ScrollBarFrame) {
				final ScrollBarFrame slider = (ScrollBarFrame) frame;
				out.writeByte(INPUT_SLIDER);
				out.writeInt(ref(frame));
				writeFloats(out, this.keep.ranges.get(frame));
				writeFloats(out, this.keep.values.get(frame));
				out.writeInt(slider.getMinValue());
				out.writeInt(slider.getMaxValue());
				out.writeInt(slider.getValue());
			}
			else if (FrameNatives.isStatusBar(frame)) {
				final boolean filled = SavedFrames.this.natives.isFilledByScript(frame);
				out.writeByte(INPUT_BAR);
				out.writeInt(ref(frame));
				writeFloats(out, this.keep.ranges.get(frame));
				writeFloats(out, filled ? this.keep.values.get(frame) : null);
			}
		}

		private void writeFloats(final DataOutputStream out, final float[] values) throws IOException {
			out.writeByte(values == null ? 0 : values.length);
			if (values != null) {
				for (final float value : values) {
					out.writeFloat(value);
				}
			}
		}
	}

	private final class Reader {
		private final DataInputStream in;
		private final FrameNatives natives = SavedFrames.this.natives;
		private final FrameKeep keep = this.natives.keep();
		private final GameUI gameUI = this.natives.gameUI();
		private final List<UIFrame[]> made = new ArrayList<>();
		private int[][] routes;
		private String[] routeNames;
		private UIFrame[] found;

		Reader(final DataInputStream in) {
			this.in = in;
		}

		void read() throws IOException {
			destroyOwn();
			readRoutes();
			readSteps();
			final UIFrame[] numbered = new UIFrame[this.in.readInt()];
			for (int id = this.in.readInt(); id != 0; id = this.in.readInt()) {
				numbered[id - 1] = frame(this.in.readInt());
				if (numbered[id - 1] == null) {
					Log.warn("Saved game: the interface has no frame like frame " + id);
					numbered[id - 1] = new SimpleFrame("", null);
				}
			}
			this.keep.restoreIds(numbered);
			readPlaces();
			readShown();
			this.natives.flushLayout();
			readInput();
			this.natives.setUiAutoPosition(this.in.readBoolean());
			this.natives.framesRestored();
		}

		private int readCount() throws IOException {
			final int count = this.in.readInt();
			if ((count < 0) || (count > this.in.available())) {
				throw new IOException("Damaged save: " + count + " frames");
			}
			return count;
		}

		/** The values of the script's variables made frames before the game was read. */
		private void destroyOwn() {
			final List<UIFrame> own;
			synchronized (this.keep.scriptFrames) {
				own = new ArrayList<>(this.keep.scriptFrames);
			}
			for (final UIFrame frame : own) {
				if (this.keep.scriptFrames.contains(frame)) {
					this.natives.destroyFrame(frame);
				}
			}
			this.keep.journal.clear();
		}

		/** The parts of the game's interface are found before the script's frames take over their names. */
		private void readRoutes() throws IOException {
			final int count = readCount();
			this.routes = new int[count][];
			this.routeNames = new String[count];
			this.found = new UIFrame[count];
			for (int i = 0; i < count; i++) {
				final int kind = this.in.readByte();
				switch (kind) {
				case ROUTE_PART:
					this.routes[i] = new int[] { kind, this.in.readInt(), this.in.readInt() };
					break;
				case ROUTE_ORIGIN:
				case ROUTE_NAME:
					this.routes[i] = new int[] { kind, this.in.readInt(), this.in.readInt() };
					this.routeNames[i] = readString(this.in);
					this.found[i] = kind == ROUTE_ORIGIN ? this.natives.originFrame(this.routes[i][1], this.routes[i][2])
							: this.natives.namedFrame(this.routeNames[i], this.routes[i][2]);
					break;
				case ROUTE_CHILD: {
					final int parent = this.in.readInt();
					this.routeNames[i] = readString(this.in);
					this.routes[i] = new int[] { kind, parent, this.in.readInt() };
					this.found[i] = child(this.routes[i], this.routeNames[i]);
					break;
				}
				default:
					throw new IOException("Damaged save: frame of kind " + kind);
				}
			}
		}

		private UIFrame child(final int[] route, final String name) throws IOException {
			final UIFrame parent = frame(route[1]);
			int index = 0;
			if (parent != null) {
				for (final UIFrame child : this.keep.journal.gameChildrenOf(parent)) {
					if (Objects.equals(child.getName(), name) && (index++ == route[2])) {
						return child;
					}
				}
			}
			return null;
		}

		private UIFrame frame(final int ref) throws IOException {
			if (ref <= REF_NONE) {
				return null;
			}
			if (ref == REF_ROOT) {
				return this.gameUI;
			}
			final int index = ref - REF_FIRST;
			if (index >= this.found.length) {
				throw new IOException("Damaged save: frame " + index + " of " + this.found.length);
			}
			if (this.found[index] == null) {
				final int[] route = this.routes[index];
				if (route[0] == ROUTE_CHILD) {
					this.found[index] = child(route, this.routeNames[index]);
				}
				else if ((route[0] == ROUTE_PART) && (route[1] < this.made.size())
						&& (route[2] < this.made.get(route[1]).length)) {
					this.found[index] = this.made.get(route[1])[route[2]];
				}
			}
			return this.found[index];
		}

		private void readSteps() throws IOException {
			final Map<String, Setting> settings = new HashMap<>();
			for (final Setting setting : Setting.values()) {
				settings.put(setting.name(), setting);
			}
			for (int step = this.in.readByte(); step != STEP_END; step = this.in.readByte()) {
				switch (step) {
				case STEP_TOC:
					readToc();
					break;
				case STEP_MAKE:
					readMade();
					break;
				case STEP_SET:
					readSetting(settings.get(readString(this.in)));
					break;
				case STEP_DESTROY: {
					final UIFrame frame = frame(this.in.readInt());
					if (frame != null) {
						this.natives.destroyFrame(frame);
					}
					break;
				}
				case STEP_HIDE_ORIGIN:
					this.natives.hideOriginFrames(true);
					break;
				default:
					throw new IOException("Damaged save: step " + step + " of the frames");
				}
			}
		}

		private void readToc() throws IOException {
			final String path = readString(this.in);
			try {
				this.natives.loadToc(path);
			}
			catch (final IOException | RuntimeException e) {
				// The map is another version of itself, without the file: as its BlzLoadTOCFile, which gives false.
				Log.error("BlzLoadTOCFile " + path + " failed", e);
			}
		}

		private void readMade() throws IOException {
			final int kind = this.in.readByte();
			final String type = readString(this.in);
			final String name = readString(this.in);
			final UIFrame owner = frame(this.in.readInt());
			final String inherits = readString(this.in);
			final int createContext = this.in.readInt();
			final UIFrame frame = this.natives.make(kind, type, name, owner == null ? this.gameUI : owner, inherits,
					createContext);
			this.made.add(frame == null ? new UIFrame[0] : this.keep.journal.made.get(frame).parts);
			if (frame != null) {
				// Known, as the frames of a script are, for what is set of it to be kept for the next save.
				this.keep.idOf(frame);
			}
		}

		private void readSetting(final Setting setting) throws IOException {
			final UIFrame frame = frame(this.in.readInt());
			final List<JassValue> arguments = new ArrayList<>();
			arguments.add(new HandleJassValue(null, frame));
			for (int count = this.in.readByte(); count > 0; count--) {
				arguments.add(readValue());
			}
			if ((setting != null) && (frame != null)) {
				this.keep.idOf(frame);
				this.natives.set(setting, arguments);
			}
		}

		private JassValue readValue() throws IOException {
			final int kind = this.in.readByte();
			switch (kind) {
			case VALUE_NULL:
				return null;
			case VALUE_INTEGER:
				return IntegerJassValue.of(this.in.readInt());
			case VALUE_REAL:
				return RealJassValue.of(this.in.readDouble());
			case VALUE_STRING:
				return new StringJassValue(readString(this.in));
			case VALUE_BOOLEAN:
				return BooleanJassValue.of(this.in.readBoolean());
			case VALUE_FRAME:
				return new HandleJassValue(null, frame(this.in.readInt()));
			case VALUE_CONSTANT: {
				final String type = readString(this.in);
				return new HandleJassValue(null, new ConvertedConstant(type, this.in.readInt()));
			}
			default:
				throw new IOException("Damaged save: value of kind " + kind);
			}
		}

		private void readPlaces() throws IOException {
			for (int ref = this.in.readInt(); ref != REF_NONE; ref = this.in.readInt()) {
				final AbstractRenderableFrame frame = (AbstractRenderableFrame) frame(ref);
				final float width = this.in.readFloat();
				final float height = this.in.readFloat();
				final Set<FramePoint> given = java.util.EnumSet.noneOf(FramePoint.class);
				for (int count = this.in.readByte(); count > 0; count--) {
					final FramePoint point = FramePoint.values()[this.in.readByte()];
					given.add(point);
					readPoint(frame, point);
				}
				if (frame != null) {
					for (final FramePoint point : frame.getFramePoints()) {
						if (!given.contains(point)) {
							frame.removeFramePoint(point);
						}
					}
					frame.setWidth(width);
					frame.setHeight(height);
					this.keep.journal.settingsOf(frame).placed = true;
					this.natives.markDirty(frame);
				}
			}
		}

		private void readPoint(final AbstractRenderableFrame frame, final FramePoint point) throws IOException {
			final int kind = this.in.readByte();
			if (kind == POINT_SCREEN) {
				final float x = this.in.readFloat();
				final float y = this.in.readFloat();
				if (frame != null) {
					frame.addSetPoint(this.natives.pointOfScreen(point, x, y));
				}
			}
			else if (kind != POINT_KEPT) {
				final UIFrame other = frame(this.in.readInt());
				final FramePoint otherPoint = FramePoint.values()[this.in.readByte()];
				final float x = this.in.readFloat();
				final float y = this.in.readFloat();
				// A point the frame was made with stays the game's own; any other one is one the script set.
				if ((frame != null) && (other != null) && !frame.hasSetPoint(point, other, otherPoint, x, y)) {
					final SetPoint place = new ScriptPoint(point, other, otherPoint, x, y);
					this.natives.placedOnScreen();
					if (kind == POINT_FILLED) {
						frame.addFilledPoint(place);
					}
					else {
						frame.addSetPoint(place);
					}
				}
			}
		}

		private void readShown() throws IOException {
			for (int ref = this.in.readInt(); ref != REF_NONE; ref = this.in.readInt()) {
				final UIFrame frame = frame(ref);
				final int shown = this.in.readByte();
				if (frame != null) {
					this.natives.show(frame, (shown & SHOWN) != 0);
					if ((shown & SHOWN_HIDDEN_BEFORE) != 0) {
						((AbstractRenderableFrame) frame).setScriptHidden(true);
					}
				}
			}
		}

		private float[] readFloats() throws IOException {
			final int count = this.in.readByte();
			final float[] values = count == 0 ? null : new float[count];
			for (int i = 0; i < count; i++) {
				values[i] = this.in.readFloat();
			}
			return values;
		}

		private void readInput() throws IOException {
			for (int kind = this.in.readByte(); kind != INPUT_END; kind = this.in.readByte()) {
				final UIFrame frame = frame(this.in.readInt());
				switch (kind) {
				case INPUT_CHECKED: {
					final boolean checked = this.in.readBoolean();
					if (frame instanceof CheckBoxFrame) {
						((CheckBoxFrame) frame).setChecked(checked);
					}
					else if (frame instanceof SimpleCheckBoxFrame) {
						((SimpleCheckBoxFrame) frame).setChecked(checked);
					}
					break;
				}
				case INPUT_TEXT: {
					final String text = readString(this.in);
					if (frame instanceof EditBoxFrame) {
						((EditBoxFrame) frame).setText(text, this.gameUI, this.natives.viewport());
					}
					break;
				}
				case INPUT_CHOSEN: {
					final int index = this.in.readInt();
					final String title = readString(this.in);
					if (frame instanceof PopupMenuFrame) {
						((PopupMenuFrame) frame).setSelectedIndex(this.gameUI, index);
						final StringFrame target = this.natives.textFrame(frame);
						if (target != null) {
							this.gameUI.setText(target, title);
						}
					}
					break;
				}
				case INPUT_LINES: {
					final String text = readString(this.in);
					final List<String> lines = new ArrayList<>();
					for (int count = readCount(); count > 0; count--) {
						lines.add(readString(this.in));
					}
					if (frame instanceof TextAreaFrame) {
						((TextAreaFrame) frame).restoreText(text, lines, this.gameUI, this.natives.viewport());
					}
					break;
				}
				case INPUT_SLIDER:
					readSlider(frame);
					break;
				case INPUT_BAR: {
					final float[] range = readFloats();
					final float[] value = readFloats();
					if ((frame != null) && FrameNatives.isStatusBar(frame)) {
						if (range != null) {
							this.keep.ranges.put(frame, range);
						}
						if (value != null) {
							this.natives.fillBar(frame, value[0]);
						}
					}
					break;
				}
				default:
					throw new IOException("Damaged save: frame input of kind " + kind);
				}
				this.natives.markDirty(frame);
			}
		}

		private void readSlider(final UIFrame frame) throws IOException {
			final float[] range = readFloats();
			final float[] value = readFloats();
			final int min = this.in.readInt();
			final int max = this.in.readInt();
			final int step = this.in.readInt();
			if (!(frame instanceof ScrollBarFrame)) {
				return;
			}
			final ScrollBarFrame slider = (ScrollBarFrame) frame;
			if (range != null) {
				this.keep.ranges.put(frame, range);
				slider.setStepSize(1);
			}
			if (value != null) {
				this.keep.values.put(frame, value);
			}
			slider.setMinValue(min);
			slider.setRange(max, step);
		}
	}
}
