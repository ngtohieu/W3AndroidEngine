package com.etheller.warsmash.parsers.jass;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.interpreter.ast.util.EventLists;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.parsers.jass.triggers.TriggerEventHandle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.FieldViewport;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.ControlFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScriptPoint;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StatusBarSpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame2;
import com.etheller.warsmash.parsers.fdf.frames.StandAloneBackdrop;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.FrameEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;

/**
 * The Frame API of Reforged (BlzCreateFrame, BlzFrameSetPoint and the rest): a map script makes frames from the
 * templates of the game's FDF files or from a frame type, places them on the screen of this machine and reacts to
 * what the player does to them. The frames are the ones the game's own interface is made of.
 *
 * What a player does to a frame (a click, a value change, a text entry) travels as a player command, as all input
 * does, and the triggers registered for that frame run in the same step for every player and replay, with
 * GetTriggerPlayer the one who did it. A frame is told by its number in the order the script made them known
 * (created or looked up), so scripts that make frames for one player only keep the same numbers on every machine
 * only when they make them in the same order everywhere.
 */
public final class FrameNatives implements FrameEventSink {
	/** For a command to the whole interface, none of whose arguments is a frame. */
	private static final int NO_FRAME = -1;
	private static final int EVENT_CONTROL_CLICK = 1;
	private static final int EVENT_MOUSE_ENTER = 2;
	private static final int EVENT_MOUSE_LEAVE = 3;
	private static final int EVENT_MOUSE_UP = 4;
	private static final int EVENT_MOUSE_DOWN = 5;
	private static final int EVENT_MOUSE_WHEEL = 6;
	private static final int EVENT_CHECKBOX_CHECKED = 7;
	private static final int EVENT_CHECKBOX_UNCHECKED = 8;
	private static final int EVENT_EDITBOX_TEXT_CHANGED = 9;
	private static final int EVENT_POPUPMENU_ITEM_CHANGED = 10;
	private static final int EVENT_MOUSE_DOUBLECLICK = 11;
	private static final int EVENT_SLIDER_VALUE_CHANGED = 13;
	private static final int EVENT_EDITBOX_ENTER = 16;
	private static final int ORIGIN_GAME_UI = 0;
	private static final int ORIGIN_WORLD_FRAME = 17;
	private static final String FULL_SCREEN_FRAME = "FullScreenHelperFrame";
	private static final int ORIGIN_SIMPLE_UI_PARENT = 18;
	private static final int ORIGIN_MINIMAP = 8;
	private static final int ORIGIN_CHAT_MSG = 13;
	private static final int ORIGIN_UNIT_MSG = 14;
	private static final int ORIGIN_PORTRAIT = 16;
	private static final long DOUBLE_CLICK_MILLIS = 300;

	private final JassProgram program;
	private final War3MapViewer viewer;
	private final Viewport uiViewport;
	private final WarsmashUI ui;
	private final CSimulation simulation;

	private final RenderCommands commands;
	private final LocalUiLink link;
	private final FrameKeep keep = new FrameKeep();
	/** What scripts read of the frames' structure, answered here while the simulation runs on its own thread. */
	private final FrameReadCache reads = new FrameReadCache();
	private final boolean readsCached = !Boolean.getBoolean("warsmash.frames.cache.off");
	private final boolean readsVerified = Boolean.getBoolean("warsmash.frames.cache.verify");
	private final java.util.concurrent.atomic.AtomicInteger readHits = new java.util.concurrent.atomic.AtomicInteger();
	private final java.util.concurrent.atomic.AtomicInteger readMismatches = new java.util.concurrent.atomic.AtomicInteger();
	/** Set on the render thread by a creation native: the frame it made and what is under it, read for the copy. */
	private volatile FrameReadCache.Fresh fresh;
	/** The names the frame being made gave its frames (render thread). */
	private Map<String, UIFrame> madeNames;
	/** The calls of BlzDestroyFrame the render side has not done yet. */
	private final AtomicInteger waitingDestructions = new AtomicInteger();
	private UIFrame lastClicked;
	private long lastClickMillis;
	private UIFrame worldFrame;

	/**
	 * A BlzTriggerRegisterFrameEvent registration. It is part of a save through its trigger; the frames and this
	 * class's owner are not, so a loaded game gives the registrations back to its own frame natives.
	 */
	public static final class Registration extends RemovableTriggerEvent {
		final GlobalScope globalScope;
		final Trigger trigger;
		final int frameId;
		final int eventType;
		@SavedTransient
		private FrameNatives owner;

		Registration(final FrameNatives owner, final GlobalScope globalScope, final Trigger trigger, final int frameId,
				final int eventType) {
			super(trigger);
			this.owner = owner;
			this.globalScope = globalScope;
			this.trigger = trigger;
			this.frameId = frameId;
			this.eventType = eventType;
		}

		@Override
		public void remove() {
			if (this.owner != null) {
				this.owner.forget(this);
			}
		}
	}

	/** Takes the registrations a loaded game brought back, whose frames {@link SavedFrames} made again. */
	private void adopt(final List<Object> restored) {
		for (final Object object : restored) {
			final Registration registration = (Registration) object;
			registration.owner = this;
			this.keep.registrations.computeIfAbsent(registration.frameId, key -> new java.util.concurrent.CopyOnWriteArrayList<>())
					.add(registration);
			final UIFrame frame = this.keep.frameOf(registration.frameId);
			if (frame != null) {
				hook(frame, registration.frameId);
			}
		}
	}

	private void forget(final Registration registration) {
		final List<Registration> list = this.keep.registrations.get(registration.frameId);
		if (list != null) {
			list.remove(registration);
		}
	}

	private FrameNatives(final JassProgram program, final War3MapViewer viewer, final Viewport uiViewport,
			final WarsmashUI ui) {
		this.program = program;
		this.viewer = viewer;
		this.uiViewport = uiViewport;
		this.ui = ui;
		this.simulation = viewer.simulation;
		this.link = LocalUiLink.of(viewer, ui);
		this.commands = this.link.commands();
	}

	static void register(final JassProgram program, final War3MapViewer viewer, final Viewport uiViewport,
			final WarsmashUI ui) {
		final FrameNatives natives = new FrameNatives(program, viewer, uiViewport, ui);
		natives.registerCreation();
		natives.registerLayout();
		natives.registerContent();
		natives.registerState();
		natives.registerEvents();
		natives.registerCoordinates();
		natives.simulation.setFrameEventHandler(natives::onFrameEvent);
		if (ui != null) {
			ui.setFrameEventSink(natives);
		}
		viewer.scriptUiState.setFrameFlush(natives::flushLayout);
		viewer.scriptUiState.setFrameRegistrationRestore(natives::adopt);
		viewer.scriptUiState.setFrameSaver(new SavedFrames(natives));
	}

	private void add(final String name, final JassFunction function) {
		this.program.getJassNativeManager().createNative(name, function);
	}

	/** The native, also telling the journal of a saved game what it set. */
	private JassFunction journaled(final String name, final JassFunction function) {
		final FrameJournal.Setting setting = FrameJournal.Setting.of(name);
		if (setting == null) {
			return function;
		}
		final JassFunction journaled = (arguments, globalScope, triggerScope) -> {
			if (isIgnored(setting, arguments)) {
				return null;
			}
			function.call(arguments, globalScope, triggerScope);
			final UIFrame frame = object(arguments, 0);
			if ((frame != null) && (this.keep.knownId(frame) != null)) {
				this.keep.journal.set(frame, setting, arguments);
			}
			return null;
		};
		this.keep.journal.setters.put(setting, journaled);
		return journaled;
	}

	/** Whether the call changes nothing, so that the one before it still counts. */
	private boolean isIgnored(final FrameJournal.Setting setting, final List<JassValue> arguments) {
		switch (setting) {
		case PARENT:
			return object(arguments, 0) == ownerOrRoot(arguments, 1);
		case TEXTURE:
		case MODEL:
			return string(arguments, 1) == null;
		case SCALE:
			return !(real(arguments, 1) > 0);
		case FONT:
			return !(real(arguments, 2) > 0);
		default:
			return false;
		}
	}

	/** A native that changes a frame and returns nothing: it runs on the render side in the frame's order. */
	private void addCommand(final String name, final JassFunction function) {
		addCommand(name, 0, function);
	}

	/** @param otherFrame the argument that is a frame besides the first, or {@link #NO_FRAME} */
	private void addCommand(final String name, final int otherFrame, final JassFunction function) {
		addSent(name, otherFrame, journaled(name, function), this.commands::sendFrame);
	}

	/** A command that changes the visibility of frames and nothing else the copy of the frames keeps. */
	private void addVisibility(final String name, final JassFunction function) {
		addSent(name, 0, function, this.commands::sendVisibility);
	}

	/** A command that changes the text, the value or the opacity of frames and nothing else the copy of the frames keeps. */
	private void addValues(final String name, final JassFunction function) {
		addSent(name, 0, journaled(name, function), this.commands::sendValues);
	}

	/** A command that cannot change a frame's visibility, parent, children or name, nor what a script reads of what it shows. */
	private void addQuiet(final String name, final JassFunction function) {
		addQuiet(name, 0, function);
	}

	/** @param otherFrame the argument that is a frame besides the first */
	private void addQuiet(final String name, final int otherFrame, final JassFunction function) {
		addSent(name, otherFrame, journaled(name, function), this.commands::send);
	}

	/**
	 * The call of a native has looked at the number and the types of its arguments; what a framehandle holds shows only
	 * here. One that holds something else fails before the command is sent, in the script as in a game of one thread,
	 * and not where the command is played; none at all is nothing to change.
	 */
	private void addSent(final String name, final int otherFrame, final JassFunction function,
			final Consumer<Runnable> sender) {
		add(name, (arguments, globalScope, triggerScope) -> {
			if (otherFrame != NO_FRAME) {
				final UIFrame frame = UIFrame.class.cast(object(arguments, 0));
				UIFrame.class.cast(object(arguments, otherFrame));
				if ((frame == null) && (arguments.get(0) instanceof HandleJassValue)) {
					return null;
				}
			}
			if (!this.commands.isQueued()) {
				function.call(arguments, globalScope, triggerScope);
				return null;
			}
			final List<JassValue> copy = new ArrayList<>(arguments);
			triggerScope.keep();
			sender.accept(() -> function.call(copy, globalScope, triggerScope));
			return null;
		});
	}

	/**
	 * A native that reads the structure of a frame. {@code live} reads the frames themselves (the only thread, or the
	 * render thread while the caller waits); {@code kept} answers on the simulation thread from {@link #stateOf}
	 * or from what an earlier lookup found.
	 */
	private void addRead(final String name, final JassFunction live, final JassFunction kept) {
		add(name, read(name, live, kept));
	}

	private JassFunction read(final String name, final JassFunction live, final JassFunction kept) {
		return (arguments, globalScope, triggerScope) -> {
			if (!this.commands.isQueued()) {
				return live.call(arguments, globalScope, triggerScope);
			}
			if (!this.readsCached) {
				return this.commands.call(name, () -> live.call(arguments, globalScope, triggerScope));
			}
			return kept.call(arguments, globalScope, triggerScope);
		};
	}

	/**
	 * The frame's structure from the copy, or from one read on the render thread (with the frames under it) when there
	 * is no copy or a command that could have changed it is still waiting. Null for no frame.
	 */
	private FrameReadCache.State stateOf(final String name, final UIFrame frame, final boolean visibility) {
		if (frame == null) {
			return null;
		}
		// a command that only shows or hides frames does not change what the structure reads tell
		if (visibility ? !this.commands.hasPending() : !this.commands.hasPendingStructure()) {
			final FrameReadCache.State kept = this.reads.lookup(frame);
			if (kept != null) {
				if (this.readsVerified) {
					verifyRead(name, frame, kept, visibility);
				}
				else {
					SimThreadGuard.count("kept", name);
				}
				return kept;
			}
		}
		final List<FrameReadCache.Capture> captures = this.commands.call(name, () -> this.reads.capture(frame));
		this.reads.install(captures);
		return captures.get(0).state();
	}

	/** A native that reads what a frame shows: its answer for no frame, and the one it takes out of what was read. */
	private void addValueRead(final String name, final JassValue none,
			final Function<FrameReadCache.Values, JassValue> answer) {
		add(name, valueRead(name, none, answer));
	}

	private JassFunction valueRead(final String name, final JassValue none,
			final Function<FrameReadCache.Values, JassValue> answer) {
		return (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			return frame == null ? none : answer.apply(valuesOf(name, frame));
		};
	}

	/** What the frame shows: read in place by the only thread, else from the copy or from one read on the render thread. */
	private FrameReadCache.Values valuesOf(final String name, final UIFrame frame) {
		if (!this.commands.isQueued()) {
			return readValues(frame);
		}
		if (this.readsCached && !this.commands.hasPendingValues()) {
			final FrameReadCache.Values kept = this.reads.lookupValues(frame);
			if (kept != null) {
				if (this.readsVerified) {
					verifyValues(name, frame, kept);
				}
				else {
					SimThreadGuard.count("kept", name);
				}
				return kept;
			}
		}
		final FrameReadCache.ValuesCapture capture = this.commands.call(name,
				() -> this.reads.captureValues(frame, readTextFrame(frame), readValues(frame)));
		this.reads.install(capture);
		return capture.values;
	}

	/** The frame whose text a script reads as this one's. */
	private StringFrame readTextFrame(final UIFrame frame) {
		return frame instanceof EditBoxFrame ? ((EditBoxFrame) frame).getEditTextFrame() : textFrame(frame);
	}

	private FrameReadCache.Values readValues(final UIFrame frame) {
		final String text;
		if (frame instanceof TextAreaFrame) {
			text = ((TextAreaFrame) frame).getText();
		}
		else {
			final StringFrame shown = readTextFrame(frame);
			text = shown == null ? null : shown.getText();
		}
		final Integer limit = this.keep.textSizeLimits.get(frame);
		return new FrameReadCache.Values(text == null ? "" : text, valueOf(frame),
				frame instanceof AbstractRenderableFrame
						? Math.round(((AbstractRenderableFrame) frame).getRenderAlpha() * 255f)
						: 255,
				limit == null ? 0 : limit, isEnabled(frame));
	}

	private boolean isEnabled(final UIFrame frame) {
		if (frame instanceof GlueButtonFrame) {
			return ((GlueButtonFrame) frame).isEnabled();
		}
		if (frame instanceof SimpleButtonFrame) {
			return ((SimpleButtonFrame) frame).isEnabled();
		}
		if (frame instanceof SimpleCheckBoxFrame) {
			return ((SimpleCheckBoxFrame) frame).isEnabled();
		}
		if (frame instanceof ScrollBarFrame) {
			return ((ScrollBarFrame) frame).isEnabled();
		}
		if (frame instanceof EditBoxFrame) {
			return ((EditBoxFrame) frame).isEnabled();
		}
		return !this.keep.disabled.contains(frame);
	}

	private void verifyValues(final String name, final UIFrame frame, final FrameReadCache.Values kept) {
		final FrameReadCache.Values live = this.commands.call(name + " verify", () -> readValues(frame));
		final int hits = this.readHits.incrementAndGet();
		if (!kept.text.equals(live.text) || (kept.value != live.value) || (kept.alpha != live.alpha)
				|| (kept.textSizeLimit != live.textSizeLimit) || (kept.enabled != live.enabled)) {
			Log.error("frame read differs from the frame: " + name + " " + frame.getName() + " (mismatches "
					+ this.readMismatches.incrementAndGet() + ")");
		}
		if ((hits % 500) == 0) {
			Log.info("frame reads kept: " + hits + " answered, " + this.readMismatches.get() + " differed");
		}
	}

	private void verifyNamed(final String name, final int createContext, final UIFrame kept) {
		final UIFrame live = this.commands.call("BlzGetFrameByName verify", () -> {
			UIFrame frame = gameUI().getFrameByNameInContext(name, createContext);
			if ((frame == null) && (this.ui != null)) {
				frame = this.ui.getNamedFrame(name);
			}
			return frame;
		});
		final int hits = this.readHits.incrementAndGet();
		if (live != kept) {
			Log.error("frame found by name differs from the frame: " + name + " (mismatches "
					+ this.readMismatches.incrementAndGet() + ")");
		}
		if ((hits % 500) == 0) {
			Log.info("frame reads kept: " + hits + " answered, " + this.readMismatches.get() + " differed");
		}
	}

	private void verifyOrigin(final int type, final int index, final UIFrame kept) {
		final UIFrame live = this.commands.call("BlzGetOriginFrame verify", () -> originFrame(type, index));
		final int hits = this.readHits.incrementAndGet();
		if (live != kept) {
			Log.error("origin frame differs from the frame: " + type + " " + index + " (mismatches "
					+ this.readMismatches.incrementAndGet() + ")");
		}
		if ((hits % 500) == 0) {
			Log.info("frame reads kept: " + hits + " answered, " + this.readMismatches.get() + " differed");
		}
	}

	private void verifyRead(final String name, final UIFrame frame, final FrameReadCache.State kept,
			final boolean visibility) {
		final FrameReadCache.State live = this.commands.call(name + " verify", () -> FrameReadCache.read(frame));
		final int hits = this.readHits.incrementAndGet();
		if (!kept.children.equals(live.children) || (kept.parent != live.parent)
				|| (visibility && (kept.visible != live.visible)) || !java.util.Objects.equals(kept.name, live.name)) {
			Log.error("frame read differs from the frame: " + name + " " + live.name + " children " + kept.children.size()
					+ "/" + live.children.size() + " visible " + kept.visible + "/" + live.visible + " parent "
					+ (kept.parent == live.parent) + " (mismatches " + this.readMismatches.incrementAndGet() + ")");
		}
		if ((hits % 500) == 0) {
			Log.info("frame reads kept: " + hits + " answered, " + this.readMismatches.get() + " differed");
		}
	}

	/**
	 * A native that makes a frame: as {@link #addCall}, and the frame it made is read for the copy on the render
	 * thread, where it is made, so that the script's first reads of it need no second wait.
	 */
	private void addCreate(final String name, final JassFunction function) {
		add(name, (arguments, globalScope, triggerScope) -> {
			if (!this.commands.isQueued()) {
				return function.call(arguments, globalScope, triggerScope);
			}
			final JassValue result = this.commands.call(name, () -> function.call(arguments, globalScope, triggerScope));
			final FrameReadCache.Fresh made = this.fresh;
			if (made != null) {
				this.fresh = null;
				this.reads.install(made);
			}
			return result;
		});
	}

	/** A native that makes or reads frames: the render thread runs it, after the commands sent before it. */
	private void addCall(final String name, final JassFunction function) {
		add(name, called(name, function));
	}

	private JassFunction called(final String name, final JassFunction function) {
		return (arguments, globalScope, triggerScope) -> {
			if (!this.commands.isQueued()) {
				return function.call(arguments, globalScope, triggerScope);
			}
			return this.commands.call(name, () -> function.call(arguments, globalScope, triggerScope));
		};
	}

	/**
	 * For a text the player can change (typed into an edit box): a replay answers with the one the recording player had.
	 */
	private void addPlayersText(final String name, final JassFunction called) {
		add(name, (arguments, globalScope, triggerScope) -> new StringJassValue(this.viewer.replayedLocalText(
				called.call(arguments, globalScope, triggerScope).visit(StringJassValueVisitor.getInstance()))));
	}

	/** As {@link #addPlayersText}, a number the player or the shape of the screen changes. */
	private void addPlayersReal(final String name, final JassFunction called) {
		add(name, (arguments, globalScope, triggerScope) -> {
			final double value = called.call(arguments, globalScope, triggerScope)
					.visit(RealJassValueVisitor.getInstance());
			return RealJassValue.of(Float.intBitsToFloat(
					this.viewer.replayedLocalInt(Float.floatToRawIntBits((float) value))));
		});
	}

	GameUI gameUI() {
		return this.viewer.getGameUI();
	}

	/**
	 * The children of a frame as scripts count them: a button's are the frames its definition gives it (its backdrops,
	 * highlight and text), which the engine keeps apart from the frames laid out in it, and so are those of an edit
	 * box, a scroll bar and a control (a list box and a text area among them). Null stands at a number whose frame of
	 * the original interface is not known here.
	 */
	static List<UIFrame> scriptChildren(final UIFrame frame) {
		if (frame instanceof GlueButtonFrame) {
			return ((GlueButtonFrame) frame).getScriptChildren();
		}
		if (frame instanceof EditBoxFrame) {
			return ((EditBoxFrame) frame).getScriptChildren();
		}
		if (frame instanceof ScrollBarFrame) {
			return ((ScrollBarFrame) frame).getScriptChildren();
		}
		if (frame instanceof ControlFrame) {
			return ((ControlFrame) frame).getScriptChildren();
		}
		if (frame instanceof AbstractUIFrame) {
			return ((AbstractUIFrame) frame).getScriptChildren();
		}
		return Collections.emptyList();
	}

	private static <T> T object(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(ObjectJassValueVisitor.<T>getInstance());
	}

	private static String string(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(StringJassValueVisitor.getInstance());
	}

	/** A text the script gives a frame: a null string shows as nothing. */
	private static String text(final List<JassValue> arguments, final int index) {
		final String text = string(arguments, index);
		return text == null ? "" : text;
	}

	private static int integer(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(IntegerJassValueVisitor.getInstance());
	}

	private static float real(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private static boolean bool(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(BooleanJassValueVisitor.getInstance());
	}

	private static int constant(final List<JassValue> arguments, final int index) {
		final Object value = FrameNatives.<Object>object(arguments, index);
		return value instanceof ConvertedConstant ? ((ConvertedConstant) value).getValue() : -1;
	}

	private static FramePoint framePoint(final List<JassValue> arguments, final int index) {
		final int value = constant(arguments, index);
		return (value >= 0) && (value < FramePoint.values().length) ? FramePoint.values()[value] : null;
	}

	private HandleJassValue handle(final GlobalScope globalScope, final UIFrame frame) {
		if (frame != null) {
			idOf(frame);
		}
		return new HandleJassValue(globalScope.getHandleType("framehandle"), frame);
	}

	/** The frame goes with every frame under it: nothing of them stays kept, and the models they showed are let go. */
	void destroyFrame(final UIFrame frame) {
		final Set<UIFrame> gone = new LinkedHashSet<>();
		FrameKeep.collect(frame, gone);
		for (final UIFrame held : gameUI().takeHeldUnder(frame)) {
			FrameKeep.collect(held, gone);
		}
		this.keep.journal.destroyed(frame, gone);
		frame.setVisible(false);
		final AbstractUIFrame holder = gameUI().holderOf(frame);
		if (holder != null) {
			holder.remove(frame);
		}
		for (final UIFrame destroyed : gone) {
			gameUI().releaseSprite(destroyed);
			gameUI().forgetName(destroyed);
			this.reads.forget(destroyed);
			if (destroyed == this.lastClicked) {
				this.lastClicked = null;
			}
		}
		this.keep.forget(gone);
	}

	private void sendDestruction(final Runnable command) {
		this.waitingDestructions.incrementAndGet();
		this.commands.sendFrame(() -> {
			try {
				command.run();
			}
			finally {
				this.waitingDestructions.decrementAndGet();
			}
		});
	}

	/**
	 * The render side takes a destroyed frame out of what is kept some time after the script destroyed it, sooner on one
	 * machine than on another. Where the game goes by the number of a frame or by who listens to it, every machine has
	 * to be past that.
	 */
	private void finishDestructions() {
		if (this.waitingDestructions.get() > 0) {
			this.commands.call("BlzDestroyFrame", () -> null);
		}
	}

	private int idOf(final UIFrame frame) {
		return this.keep.idOf(frame);
	}

	private Integer knownId(final UIFrame frame) {
		return this.keep.knownId(frame);
	}

	private float frameX(final float x) {
		return GameUI.convertX(this.uiViewport, x);
	}

	/**
	 * The screen's place of a frame's point. The 0.8 of the design is the middle 4:3 of a wide screen, but for the
	 * frames under the full screen one it is the whole width: what a campaign hangs beside it stays out of sight.
	 */
	private float screenX(final UIFrame frame, final float x) {
		final float designX = frameX(x);
		if (!(this.uiViewport instanceof ExtendViewport) || !isUnderFullScreenFrame(frame)) {
			return designX;
		}
		final float designWidth = ((ExtendViewport) this.uiViewport).getMinWorldWidth();
		final float zoom = this.uiViewport instanceof FieldViewport ? ((FieldViewport) this.uiViewport).getFieldZoom()
				: 1;
		final float width = Math.max(designWidth, this.uiViewport.getWorldWidth() * zoom);
		return ((designWidth - width) / 2) + ((designX * width) / designWidth);
	}

	private static boolean isUnderFullScreenFrame(final UIFrame frame) {
		for (UIFrame owner = frame.getParent(); owner != null; owner = owner.getParent()) {
			if (FULL_SCREEN_FRAME.equals(owner.getName())) {
				return true;
			}
		}
		return false;
	}

	private float frameY(final float y) {
		return GameUI.convertY(this.uiViewport, y);
	}

	private static void anchorsDecideSize(final UIFrame frame) {
		if (frame instanceof com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) {
			((com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) frame).anchorsDecideSize();
		}
	}

	/** A frame the script made or changed is laid out again before the next draw. */
	void markDirty(final UIFrame frame) {
		if (frame != null) {
			this.keep.layoutDirty.add(frame);
		}
	}

	/** As {@link #markDirty}, for a frame whose points or size the script set. */
	private void placed(final UIFrame frame) {
		if (this.keep.knownId(frame) != null) {
			this.keep.journal.settingsOf(frame).placed = true;
		}
		markDirty(frame);
	}

	void flushLayout() {
		if (this.keep.layoutDirty.isEmpty()) {
			return;
		}
		final List<UIFrame> dirty = new ArrayList<>(this.keep.layoutDirty);
		this.keep.layoutDirty.clear();
		// Twice, as a frame set relative to another one that is laid out after it.
		for (int pass = 0; pass < (dirty.size() > 1 ? 2 : 1); pass++) {
			for (final UIFrame frame : dirty) {
				frame.positionBounds(gameUI(), this.uiViewport);
			}
		}
	}

	/** A frame the script made with all its template gave it, or one inside such a frame; the others are the game's own. */
	boolean isScriptOwned(final UIFrame frame) {
		for (UIFrame owner = frame; owner != null; owner = owner.getParent()) {
			if (this.keep.scriptFrames.contains(owner) || this.keep.journal.partOf.containsKey(owner)) {
				return true;
			}
		}
		return false;
	}

	/** Makes the frame, noting the names it gives. */
	private UIFrame making(final java.util.function.Supplier<UIFrame> make) {
		this.madeNames = null;
		gameUI().startNameLog();
		try {
			return make.get();
		}
		finally {
			this.madeNames = gameUI().stopNameLog();
		}
	}

	/** Makes a frame the way one of the three natives does; null when the data has no such template. */
	UIFrame make(final int kind, final String type, final String name, final UIFrame owner, final String inherits,
			final int createContext) {
		final FrameJournal.Made made = new FrameJournal.Made(this.keep.journal.next(), kind, type, name, owner, inherits,
				createContext);
		final UIFrame frame = making(() -> {
			switch (kind) {
			case FrameJournal.Made.FRAME:
				return gameUI().createScriptFrame(name, owner, 0, createContext);
			case FrameJournal.Made.SIMPLE:
				return gameUI().createSimpleFrame(name, owner, createContext);
			default:
				return gameUI().createScriptFrameByType(type, name, owner, inherits, createContext);
			}
		});
		if (frame != null) {
			made.parts = partsOf(frame);
			this.keep.journal.made(made);
		}
		created(frame, createContext);
		return frame;
	}

	/** The frame just made and everything its template made with it. */
	private UIFrame[] partsOf(final UIFrame frame) {
		final Set<UIFrame> parts = new LinkedHashSet<>();
		FrameKeep.collect(frame, parts);
		for (final UIFrame named : this.madeNames.values()) {
			FrameKeep.collect(named, parts);
		}
		return parts.toArray(new UIFrame[0]);
	}

	private void created(final UIFrame frame, final int createContext) {
		if (frame != null) {
			markDirty(frame);
			if (frame instanceof StringFrame) {
				((StringFrame) frame).setWrapToAnchors(true);
			}
			this.keep.scriptFrames.add(frame);
			if (frame instanceof AbstractRenderableFrame) {
				((AbstractRenderableFrame) frame).setScriptMade();
			}
			showChosenItems(frame);
			raiseModels(frame);
			if (this.viewer.scriptUiState.isOriginFramesHidden()) {
				idOf(frame);
			}
			if (this.commands.isQueued() && this.readsCached) {
				final FrameReadCache.Fresh made = new FrameReadCache.Fresh();
				made.captures.addAll(this.reads.capture(frame));
				// the frame's owner has one child more, which a script may read next
				if (frame.getParent() != null) {
					made.captures.add(this.reads.captureOne(frame.getParent()));
				}
				// the script finds what the template made by name, in the context it gave
				if (this.madeNames != null) {
					for (final Map.Entry<String, UIFrame> named : this.madeNames.entrySet()) {
						if (gameUI().getFrameByNameInContext(named.getKey(), createContext) == named.getValue()) {
							made.named(named.getKey(), createContext, gameUI().getNameStamp(named.getKey(), createContext),
									named.getValue());
						}
					}
				}
				this.fresh = made;
			}
		}
	}

	/** The models of the script's frames are drawn over the frames that cover the console and the minimap. */
	private static void raiseModels(final UIFrame frame) {
		if (frame instanceof SpriteFrame) {
			((SpriteFrame) frame).setZDepth(GameUI.SCRIPT_SPRITE_DEPTH);
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				raiseModels(child);
			}
		}
	}

	/** A popup menu of the script's frames shows the item chosen in it, whether or not the script listens for it. */
	private void showChosenItems(final UIFrame frame) {
		if (frame instanceof PopupMenuFrame) {
			final PopupMenuFrame popup = (PopupMenuFrame) frame;
			popup.setMenuClickListener((button, index) -> popup.setSelectedIndex(gameUI(), index));
			popup.keepTitleInside(this.uiViewport);
			popup.setClosesOthers(true);
			popup.setSelectedIndex(gameUI(), 0);
			final StringFrame title = textFrame(popup);
			if ((title != null) && !hasItems(popup) && (title.getText().equals(title.getName())
					|| (gameUI().getTemplates().getFrame(title.getText()) != null))) {
				// The templates name themselves in the place of the text; without items there is none to put there.
				gameUI().setText(title, "");
			}
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				showChosenItems(child);
			}
		}
	}

	private static boolean hasItems(final PopupMenuFrame popup) {
		return (popup.getPopupMenuFrame() instanceof MenuFrame)
				&& (((MenuFrame) popup.getPopupMenuFrame()).getMenuItemCount() > 0);
	}

	private UIFrame ownerOrRoot(final List<JassValue> arguments, final int index) {
		final UIFrame owner = object(arguments, index);
		return owner == null ? gameUI() : owner;
	}

	/** The interface and the world are one frame each, whatever index the script gives. */
	private static int originIndex(final int type, final List<JassValue> arguments) {
		return (type == ORIGIN_GAME_UI) || (type == ORIGIN_SIMPLE_UI_PARENT) || (type == ORIGIN_WORLD_FRAME) ? 0
				: integer(arguments, 1);
	}

	/** The part of the game's interface with this ORIGIN_FRAME_* number; the render thread (or the only thread). */
	UIFrame originFrame(final int type, final int index) {
		final UIFrame frame = partOfInterface(type, index);
		this.keep.journal.reached(frame, new FrameJournal.Route(type, index, null));
		return frame;
	}

	/** The render thread (or the only thread). */
	UIFrame namedFrame(final String name, final int createContext) {
		UIFrame frame = gameUI().getFrameByNameInContext(name, createContext);
		// The frames the game's own interface is made of carry the names of its data.
		if ((frame == null) && (this.ui != null) && (name != null)) {
			frame = this.ui.getNamedFrame(name);
		}
		if ((frame == null) && FULL_SCREEN_FRAME.equals(name)) {
			frame = gameUI().createSimpleFrame(name, gameUI(), createContext);
			frame.setSetAllPoints(true);
			frame.setVisible(true);
		}
		this.keep.journal.reached(frame, new FrameJournal.Route(-1, createContext, name));
		return frame;
	}

	private UIFrame partOfInterface(final int type, final int index) {
		if ((type == ORIGIN_GAME_UI) || (type == ORIGIN_SIMPLE_UI_PARENT)) {
			return gameUI();
		}
		if (type == ORIGIN_WORLD_FRAME) {
			if (this.worldFrame == null) {
				this.worldFrame = gameUI().createSimpleFrame("WorldFrame", gameUI(), 0);
				this.worldFrame.setSetAllPoints(true);
				this.worldFrame.setVisible(true);
				// The frames a script hangs on the world are under the console and everything else of the interface
				gameUI().placeLowest(this.worldFrame, "SmashWorldBars");
				this.viewer.scriptUiState.setWorldFrame(this.worldFrame);
			}
			return this.worldFrame;
		}
		return this.ui == null ? null : this.ui.getOriginFrame(type, index);
	}

	void loadToc(final String path) throws IOException {
		gameUI().loadTOCFile(path);
		this.keep.journal.loaded(path);
	}

	void hideOriginFrames(final boolean hide) {
		this.viewer.scriptUiState.setOriginFramesHidden(hide);
		this.keep.journal.originHidden(hide);
		if (hide) {
			// The minimap, the portrait and the message lines hide through place holder frames.
			if (this.ui != null) {
				for (final int type : new int[] { ORIGIN_MINIMAP, ORIGIN_CHAT_MSG, ORIGIN_UNIT_MSG, ORIGIN_PORTRAIT }) {
					this.ui.getOriginFrame(type, 0);
				}
			}
			for (final UIFrame child : new ArrayList<>(gameUI().getChildFrames())) {
				// A dialog of a script is none of the game's own frames: out of sight it would still hold the game up.
				if (!this.keep.scriptFrames.contains(child) && child.isVisible() && (child != this.worldFrame)
						&& !(child instanceof StandAloneBackdrop)
						&& !"ScriptDialog".equals(child.getName())) {
					this.keep.hiddenByScript.add(child);
					child.setVisible(false);
				}
			}
		}
		else {
			for (final UIFrame child : this.keep.hiddenByScript) {
				child.setVisible(true);
			}
			this.keep.hiddenByScript.clear();
			if (this.ui != null) {
				// A cinematic may have begun or ended since they were hidden.
				this.ui.originFramesShown();
			}
		}
	}

	void setUiAutoPosition(final boolean autoPosition) {
		this.viewer.scriptUiState.setUiAutoPosition(autoPosition);
		gameUI().setAutoPosition(autoPosition);
	}

	private void registerCreation() {
		addCall("BlzLoadTOCFile", (arguments, globalScope, triggerScope) -> {
			try {
				loadToc(string(arguments, 0));
				return BooleanJassValue.TRUE;
			}
			catch (final IOException | RuntimeException exc) {
				Log.error("BlzLoadTOCFile " + string(arguments, 0) + " failed", exc);
				return BooleanJassValue.FALSE;
			}
		});
		addCreate("BlzCreateFrame", (arguments, globalScope, triggerScope) -> {
			return handle(globalScope, make(FrameJournal.Made.FRAME, null, string(arguments, 0),
					ownerOrRoot(arguments, 1), null, integer(arguments, 3)));
		});
		addCreate("BlzCreateSimpleFrame", (arguments, globalScope, triggerScope) -> handle(globalScope,
				make(FrameJournal.Made.SIMPLE, null, string(arguments, 0), ownerOrRoot(arguments, 1), null,
						integer(arguments, 2))));
		addCreate("BlzCreateFrameByType", (arguments, globalScope, triggerScope) -> handle(globalScope,
				make(FrameJournal.Made.BY_TYPE, string(arguments, 0), string(arguments, 1), ownerOrRoot(arguments, 2),
						string(arguments, 3), integer(arguments, 4))));
		addRead("BlzGetFrameByName", (arguments, globalScope, triggerScope) -> {
			return handle(globalScope, namedFrame(string(arguments, 0), integer(arguments, 1)));
		}, (arguments, globalScope, triggerScope) -> {
			final String name = string(arguments, 0);
			final int createContext = integer(arguments, 1);
			if ((name != null) && !this.commands.hasPendingStructure()) {
				final FrameReadCache.Named kept = this.reads.named(name, createContext, gameUI().getNameStamp(name, createContext));
				if (kept != null) {
					if (this.readsVerified) {
						verifyNamed(name, createContext, kept.frame);
					}
					else {
						SimThreadGuard.count("kept", "BlzGetFrameByName");
					}
					return handle(globalScope, kept.frame);
				}
			}
			// The game's own interface makes some frames when they are asked for by name, so a lookup is kept only
			// when the data's names answered, or when no name of the interface could.
			final FrameReadCache.Named found = this.commands.call("BlzGetFrameByName", () -> {
				final int stamp = gameUI().getNameStamp(name, createContext);
				final boolean keep = (gameUI().getFrameByNameInContext(name, createContext) != null)
						|| ((name != null) && ((this.ui == null) || !this.ui.mayNameFrame(name)));
				return new FrameReadCache.Named(keep ? stamp : -1, namedFrame(name, createContext));
			});
			if ((found.stamp >= 0) && (name != null)) {
				this.reads.putNamed(name, createContext, found.stamp, found.frame);
			}
			return handle(globalScope, found.frame);
		});
		addRead("BlzFrameGetName", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			return new StringJassValue(frame == null || frame.getName() == null ? "" : frame.getName());
		}, (arguments, globalScope, triggerScope) -> {
			final FrameReadCache.State state = stateOf("BlzFrameGetName", object(arguments, 0), false);
			return new StringJassValue(state == null || state.name == null ? "" : state.name);
		});
		addSent("BlzDestroyFrame", 0, journaled("BlzDestroyFrame", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if ((frame != null) && (frame != gameUI())) {
				destroyFrame(frame);
			}
			return null;
		}), this::sendDestruction);
		addRead("BlzGetOriginFrame", (arguments, globalScope, triggerScope) -> {
			final int type = constant(arguments, 0);
			return handle(globalScope, originFrame(type, originIndex(type, arguments)));
		}, (arguments, globalScope, triggerScope) -> {
			final int type = constant(arguments, 0);
			final int index = originIndex(type, arguments);
			if (!this.commands.hasPendingStructure()) {
				final FrameReadCache.Named kept = this.reads.origin(type, index);
				// some parts are found by their name in the data, which a frame of a script can take over
				if ((kept != null) && (kept.stamp == gameUI().getNameStamp(kept.frame.getName(), 0))) {
					if (this.readsVerified) {
						verifyOrigin(type, index, kept.frame);
					}
					else {
						SimThreadGuard.count("kept", "BlzGetOriginFrame");
					}
					// the lookup that found it gave it its number
					return new HandleJassValue(globalScope.getHandleType("framehandle"), kept.frame);
				}
			}
			final FrameReadCache.Named found = this.commands.call("BlzGetOriginFrame", () -> {
				final UIFrame frame = originFrame(type, index);
				if (frame == null) {
					return new FrameReadCache.Named(0, null);
				}
				idOf(frame);
				return new FrameReadCache.Named(gameUI().getNameStamp(frame.getName(), 0), frame);
			});
			this.reads.putOrigin(type, index, found);
			return new HandleJassValue(globalScope.getHandleType("framehandle"), found.frame);
		});
		addCommand("BlzEnableUIAutoPosition", NO_FRAME, (arguments, globalScope, triggerScope) -> {
			setUiAutoPosition(bool(arguments, 0));
			return null;
		});
		// The interface of the game goes out of sight while the script's own frames stay; false brings it back.
		addCommand("BlzHideOriginFrames", NO_FRAME, (arguments, globalScope, triggerScope) -> {
			hideOriginFrames(bool(arguments, 0));
			return null;
		});
	}

	/** A point on the screen, whose left end is not the interface's on a wide screen. */
	static final class ScreenPoint extends ScriptPoint {
		final float screenX;
		final float screenY;

		private ScreenPoint(final FramePoint point, final GameUI gameUI, final float x, final float y) {
			super(point, gameUI, FramePoint.BOTTOMLEFT, x - gameUI.getFieldPointX(FramePoint.LEFT),
					y - gameUI.getFieldPointY(FramePoint.BOTTOM));
			this.screenX = x;
			this.screenY = y;
		}
	}

	/** From the first point a script sets, frames may stand on the field. */
	void placedOnScreen() {
		gameUI().getFieldSpace().use();
	}

	ScreenPoint pointOfScreen(final FramePoint point, final float x, final float y) {
		return new ScreenPoint(point, gameUI(), x, y);
	}

	private void registerLayout() {
		addQuiet("BlzFrameSetPoint", 2, (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final FramePoint point = framePoint(arguments, 1);
			final UIFrame relative = ownerOrRoot(arguments, 2);
			final FramePoint relativePoint = framePoint(arguments, 3);
			if ((frame != null) && (point != null) && (relativePoint != null)) {
				frame.addSetPoint(new ScriptPoint(point, relative, relativePoint, frameX(real(arguments, 4)),
						frameY(real(arguments, 5))));
				placedOnScreen();
				anchorsDecideSize(frame);
				placed(frame);
			}
			return null;
		});
		addQuiet("BlzFrameSetAbsPoint", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final FramePoint point = framePoint(arguments, 1);
			if ((frame != null) && (point != null)) {
				// Kept as a point of the screen's corner, so that laying the frame out again keeps it there.
				frame.addSetPoint(pointOfScreen(point, screenX(frame, real(arguments, 2)), frameY(real(arguments, 3))));
				placedOnScreen();
				anchorsDecideSize(frame);
				placed(frame);
			}
			return null;
		});
		addQuiet("BlzFrameClearAllPoints", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) {
				((com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) frame)
						.clearFramePointAssignments();
				placed(frame);
			}
			return null;
		});
		addQuiet("BlzFrameSetAllPoints", 1, (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final UIFrame relative = ownerOrRoot(arguments, 1);
			// A missing frame to follow leaves the frame where it is instead of stretching it over the screen.
			if ((frame != null) && (object(arguments, 1) != null)) {
				frame.addSetPoint(new ScriptPoint(FramePoint.TOPLEFT, relative, FramePoint.TOPLEFT, 0, 0));
				frame.addSetPoint(new ScriptPoint(FramePoint.BOTTOMRIGHT, relative, FramePoint.BOTTOMRIGHT, 0, 0));
				placedOnScreen();
				// Opposite corners decide the size; a size set before them no longer applies.
				frame.setWidth(0);
				frame.setHeight(0);
				placed(frame);
			}
			return null;
		});
		addQuiet("BlzFrameSetSize", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame != null) {
				frame.setWidth(frameX(real(arguments, 1)));
				frame.setHeight(frameY(real(arguments, 2)));
				placed(frame);
			}
			return null;
		});
		addPlayersReal("BlzFrameGetWidth", called("BlzFrameGetWidth", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame == null) {
				return RealJassValue.ZERO;
			}
			final float width = frame.getFramePointX(FramePoint.RIGHT) - frame.getFramePointX(FramePoint.LEFT);
			return RealJassValue.of(GameUI.unconvertX(this.uiViewport, width != 0 ? width : frame.getAssignedWidth()));
		}));
		addPlayersReal("BlzFrameGetHeight", called("BlzFrameGetHeight", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame == null) {
				return RealJassValue.ZERO;
			}
			final float height = frame.getFramePointY(FramePoint.TOP) - frame.getFramePointY(FramePoint.BOTTOM);
			return RealJassValue.of(
					GameUI.unconvertY(this.uiViewport, height != 0 ? height : frame.getAssignedHeight()));
		}));
		addCommand("BlzFrameSetParent", 1, (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final UIFrame parent = ownerOrRoot(arguments, 1);
			if (frame != null) {
				this.keep.journal.moving(frame, parent);
				final List<UIFrame> heldUnder = gameUI().takeHeldUnder(frame);
				final AbstractUIFrame holder = gameUI().holderOf(frame);
				if (holder != null) {
					holder.remove(frame);
				}
				frame.setParent(parent);
				this.reads.forgetOrigins();
				if (parent instanceof AbstractUIFrame) {
					((AbstractUIFrame) parent).add(frame);
				}
				else if (holder != null) {
					gameUI().addAbove(frame, parent);
				}
				for (final UIFrame held : heldUnder) {
					gameUI().addAbove(held, held.getParent());
				}
				markDirty(frame);
			}
			return null;
		});
		addRead("BlzFrameGetParent", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			return handle(globalScope, frame == null ? null : frame.getParent());
		}, (arguments, globalScope, triggerScope) -> {
			final FrameReadCache.State state = stateOf("BlzFrameGetParent", object(arguments, 0), false);
			return handle(globalScope, state == null ? null : state.parent);
		});
		addRead("BlzFrameGetChildrenCount", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			return IntegerJassValue.of(scriptChildren(frame).size());
		}, (arguments, globalScope, triggerScope) -> {
			final FrameReadCache.State state = stateOf("BlzFrameGetChildrenCount", object(arguments, 0), false);
			return IntegerJassValue.of(state == null ? 0 : state.children.size());
		});
		addRead("BlzFrameGetChild", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final int index = integer(arguments, 1);
			final List<UIFrame> children = scriptChildren(frame);
			if ((index >= 0) && (index < children.size())) {
				return handle(globalScope, children.get(index));
			}
			return handle(globalScope, null);
		}, (arguments, globalScope, triggerScope) -> {
			final FrameReadCache.State state = stateOf("BlzFrameGetChild", object(arguments, 0), false);
			final int index = integer(arguments, 1);
			if ((state != null) && (index >= 0) && (index < state.children.size())) {
				return handle(globalScope, state.children.get(index));
			}
			return handle(globalScope, null);
		});
		// A frame of a higher level is drawn over its siblings of lower levels and takes the mouse before them, also
		// over those made after it; within one level the later made is on top.
		addCommand("BlzFrameSetLevel", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof AbstractRenderableFrame) {
				this.keep.journal.leavingPlace(frame);
				((AbstractRenderableFrame) frame).setLevel(integer(arguments, 1));
				if (frame.getParent() instanceof AbstractUIFrame) {
					((AbstractUIFrame) frame.getParent()).placeByLevel(frame);
				}
			}
			return null;
		});
	}

	/** The text part of a frame: the frame itself, or its text child when it is a button, a box or a list. */
	StringFrame textFrame(final UIFrame frame) {
		if (frame instanceof StringFrame) {
			return (StringFrame) frame;
		}
		// A button keeps its label apart from its other children, and the other text children (the highlight or
		// disabled labels) are not the one the script means.
		final UIFrame label = frame instanceof PopupMenuFrame ? popupTitleText((PopupMenuFrame) frame)
				: frame instanceof GlueTextButtonFrame ? ((GlueTextButtonFrame) frame).getButtonText()
				: frame instanceof SimpleButtonFrame ? ((SimpleButtonFrame) frame).getButtonText() : null;
		if (label instanceof StringFrame) {
			return (StringFrame) label;
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				if (child instanceof StringFrame) {
					return (StringFrame) child;
				}
			}
		}
		return null;
	}

	private static UIFrame popupTitleText(final PopupMenuFrame popup) {
		final UIFrame title = popup.getPopupTitleFrame();
		return title instanceof GlueTextButtonFrame ? ((GlueTextButtonFrame) title).getButtonText() : title;
	}

	private static Color argb(final int color) {
		final int a = (color >> 24) & 0xFF;
		final int r = (color >> 16) & 0xFF;
		final int g = (color >> 8) & 0xFF;
		final int b = color & 0xFF;
		return new Color(r / 255f, g / 255f, b / 255f, a / 255f);
	}

	private TextureFrame textureOf(final UIFrame frame) {
		if (frame instanceof TextureFrame) {
			return (TextureFrame) frame;
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				if (child instanceof TextureFrame) {
					return (TextureFrame) child;
				}
			}
		}
		return null;
	}

	private void registerContent() {
		addValues("BlzFrameSetText", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final String text = gameUI().getTrigStr(text(arguments, 1));
			if (frame instanceof EditBoxFrame) {
				((EditBoxFrame) frame).setText(text, gameUI(), this.uiViewport);
			}
			else if (frame instanceof TextAreaFrame) {
				((TextAreaFrame) frame).setText(text, gameUI(), this.uiViewport);
			}
			else {
				final StringFrame target = textFrame(frame);
				if (target != null) {
					gameUI().setText(target, text);
				}
				if (frame instanceof PopupMenuFrame) {
					((PopupMenuFrame) frame).fitTitle(gameUI());
				}
			}
			return null;
		});
		addPlayersText("BlzFrameGetText", valueRead("BlzFrameGetText", new StringJassValue(""),
				values -> new StringJassValue(values.text)));
		addCommand("BlzFrameAddText", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof TextAreaFrame) {
				((TextAreaFrame) frame).addItem(gameUI().getTrigStr(text(arguments, 1)), gameUI(), this.uiViewport);
			}
			return null;
		});
		addValues("BlzFrameSetTextSizeLimit", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame != null) {
				this.keep.textSizeLimits.put(frame, Math.max(0, integer(arguments, 1)));
				this.reads.valuesChanged(frame);
			}
			return null;
		});
		addValueRead("BlzFrameGetTextSizeLimit", IntegerJassValue.ZERO,
				values -> IntegerJassValue.of(values.textSizeLimit));
		addQuiet("BlzFrameSetTextColor", (arguments, globalScope, triggerScope) -> {
			final StringFrame target = textFrame(object(arguments, 0));
			if (target != null) {
				target.setColor(argb(integer(arguments, 1)));
			}
			return null;
		});
		addQuiet("BlzFrameSetVertexColor", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final Color color = argb(integer(arguments, 1));
			if (frame instanceof SpriteFrame) {
				((SpriteFrame) frame).setVertexColor(color);
				return null;
			}
			if (frame instanceof SpriteFrame2) {
				((SpriteFrame2) frame).setVertexColor(color);
				return null;
			}
			final TextureFrame texture = textureOf(frame);
			if (texture != null) {
				texture.setColor(color.r, color.g, color.b, color.a);
			}
			return null;
		});
		addQuiet("BlzFrameSetTextAlignment", (arguments, globalScope, triggerScope) -> {
			final StringFrame target = textFrame(object(arguments, 0));
			final int vertical = constant(arguments, 1);
			final int horizontal = constant(arguments, 2);
			if (target != null) {
				if ((vertical >= 0) && (vertical <= 2)) {
					target.setJustifyV(TextJustify.values()[vertical]);
				}
				if ((horizontal >= 3) && (horizontal <= 5)) {
					target.setJustifyH(TextJustify.values()[horizontal]);
				}
			}
			return null;
		});
		addQuiet("BlzFrameSetTexture", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final String file = string(arguments, 1);
			final TextureFrame texture = textureOf(frame);
			if (texture != null) {
				texture.setTexture(file, gameUI());
			}
			else if (frame instanceof BackdropFrame) {
				((BackdropFrame) frame).setBackground(gameUI().loadTexture(file));
			}
			return null;
		});
		addCommand("BlzFrameSetModel", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final String file = string(arguments, 1);
			if (frame instanceof SpriteFrame) {
				gameUI().setSpriteFrameModel((SpriteFrame) frame, file);
			}
			else if (frame instanceof SpriteFrame2) {
				gameUI().setSpriteFrameModel((SpriteFrame2) frame, file);
			}
			return null;
		});
		addCommand("BlzFrameSetSpriteAnimate", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof SpriteFrame) {
				((SpriteFrame) frame).setSequence(Math.max(0, integer(arguments, 1)));
			}
			else if (frame instanceof SpriteFrame2) {
				((SpriteFrame2) frame).setSequence(Math.max(0, integer(arguments, 1)));
			}
			return null;
		});
	}

	private void registerState() {
		addVisibility("BlzFrameSetVisible", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame != null) {
				show(frame, bool(arguments, 1));
			}
			return null;
		});
		final JassFunction visible = read("BlzFrameIsVisible", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			return BooleanJassValue.of((frame != null) && frame.isVisible());
		}, (arguments, globalScope, triggerScope) -> {
			final FrameReadCache.State state = stateOf("BlzFrameIsVisible", object(arguments, 0), true);
			return BooleanJassValue.of((state != null) && state.visible);
		});
		// The player opens and closes the game's own frames.
		add("BlzFrameIsVisible", (arguments, globalScope, triggerScope) -> BooleanJassValue
				.of(this.viewer.replayedLocalFlag(visible.call(arguments, globalScope, triggerScope)
						.visit(BooleanJassValueVisitor.getInstance()))));
		addCommand("BlzFrameSetEnable", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final boolean enabled = bool(arguments, 1);
			if (frame instanceof GlueButtonFrame) {
				((GlueButtonFrame) frame).setEnabled(enabled);
			}
			else if (frame instanceof SimpleButtonFrame) {
				((SimpleButtonFrame) frame).setEnabled(enabled);
			}
			else if (frame instanceof SimpleCheckBoxFrame) {
				((SimpleCheckBoxFrame) frame).setEnabled(enabled);
			}
			else if (frame instanceof ScrollBarFrame) {
				((ScrollBarFrame) frame).setEnabled(enabled);
			}
			else if (frame instanceof EditBoxFrame) {
				((EditBoxFrame) frame).setEnabled(enabled);
				if (!enabled && (this.ui != null)) {
					this.ui.setScriptFocus(frame, false);
				}
			}
			else if (enabled) {
				this.keep.disabled.remove(frame);
				this.reads.valuesChanged(frame);
			}
			else if (frame != null) {
				this.keep.disabled.add(frame);
				this.reads.valuesChanged(frame);
			}
			return null;
		});
		addValueRead("BlzFrameGetEnable", BooleanJassValue.FALSE,
				values -> BooleanJassValue.of(values.enabled));
		addValues("BlzFrameSetAlpha", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) {
				((com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame) frame)
						.setRenderAlpha(Math.max(0, Math.min(255, integer(arguments, 1))) / 255f);
			}
			return null;
		});
		addValueRead("BlzFrameGetAlpha", IntegerJassValue.of(255),
				values -> IntegerJassValue.of(values.alpha));
		addCommand("BlzFrameSetValue", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final float value = real(arguments, 1);
			final float[] range = this.keep.ranges.get(frame);
			if (isStatusBar(frame)) {
				fillBar(frame, value);
			}
			else if (frame instanceof ScrollBarFrame) {
				if (range != null) {
					final float inRange = Math.max(range[0], Math.min(range[1], value));
					this.keep.values.put(frame, new float[] { inRange, toStep(range, inRange) });
				}
				((ScrollBarFrame) frame).setValue(gameUI(), this.uiViewport,
						range == null ? Math.round(value) : toStep(range, value));
			}
			else if (frame instanceof PopupMenuFrame) {
				((PopupMenuFrame) frame).setSelectedIndex(gameUI(), Math.round(value));
			}
			return null;
		});
		addPlayersReal("BlzFrameGetValue", valueRead("BlzFrameGetValue", RealJassValue.ZERO,
				values -> RealJassValue.of(values.value)));
		addCommand("BlzFrameClick", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof ClickableFrame) {
				((ClickableFrame) frame).onClick(1);
				// The game's own frames tell the script through the interface's input, which a call does not pass.
				if (!isScriptOwned(frame)) {
					click(frame);
				}
			}
			return null;
		});
		addCommand("BlzFrameSetTooltip", 1, (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final UIFrame tooltip = object(arguments, 1);
			if (frame != null) {
				this.keep.tooltips.put(frame, tooltip);
				if ((tooltip != null) && (this.keep.knownId(tooltip) != null)) {
					this.keep.journal.settingsOf(tooltip).shown = true;
				}
				// Shown while the pointer is over the frame, not before.
				if (tooltip != null) {
					tooltip.setVisible(false);
				}
			}
			return null;
		});
	}

	void show(final UIFrame frame, final boolean shown) {
		if (this.keep.knownId(frame) != null) {
			this.keep.journal.settingsOf(frame).shown = true;
		}
		// The game keeps showing and hiding its own frames; the script's hiding is a layer over that.
		if ((frame instanceof AbstractRenderableFrame) && !isScriptOwned(frame)) {
			((AbstractRenderableFrame) frame).setScriptHidden(!shown);
		}
		else {
			frame.setVisible(shown);
			if (shown && (frame instanceof AbstractRenderableFrame)) {
				// Hidden while it was a frame of the game, before the script took it into its own.
				((AbstractRenderableFrame) frame).setScriptHidden(false);
			}
		}
	}

	/** What the script last set with a native, set again. */
	void set(final FrameJournal.Setting setting, final List<JassValue> arguments) {
		this.keep.journal.setters.get(setting).call(arguments, null, null);
	}

	FrameKeep keep() {
		return this.keep;
	}

	Viewport viewport() {
		return this.uiViewport;
	}

	RenderCommands commands() {
		return this.commands;
	}

	/** After a loaded game's frames were made in place of the ones there were. */
	void framesRestored() {
		this.fresh = null;
		this.lastClicked = null;
		this.reads.forgetOrigins();
	}

	private int stepsOf(final float[] range) {
		return range[2] > 0 ? Math.max(1, Math.round((range[1] - range[0]) / range[2])) : 1000;
	}

	private int toStep(final float[] range, final float value) {
		return Math.round(((value - range[0]) / (range[1] - range[0])) * stepsOf(range));
	}

	private float fromStep(final float[] range, final int step) {
		return range[0] + ((step / (float) stepsOf(range)) * (range[1] - range[0]));
	}

	/** What BlzFrameGetValue tells: the slider's value or the status bar's fill in the script's units. */
	private float valueOf(final UIFrame frame) {
		final float[] range = this.keep.ranges.get(frame);
		if (frame instanceof PopupMenuFrame) {
			return ((PopupMenuFrame) frame).getSelectedIndex();
		}
		if (frame instanceof ScrollBarFrame) {
			final int step = ((ScrollBarFrame) frame).getValue();
			if (range == null) {
				return step;
			}
			// Without a step size of the script's the whole steps are the frame's, not the value's.
			final float[] set = this.keep.values.get(frame);
			return (range[2] == 0) && (set != null) && (set[1] == step) ? set[0] : fromStep(range, step);
		}
		if (isStatusBar(frame)) {
			final float ratio = fillOf(frame);
			if (isFilledByScript(frame)) {
				final float value = this.keep.values.get(frame)[0];
				return range == null ? value : Math.max(range[0], Math.min(range[1], value));
			}
			return range == null ? ratio : range[0] + (ratio * (range[1] - range[0]));
		}
		return 0;
	}

	static boolean isStatusBar(final UIFrame frame) {
		return (frame instanceof SimpleStatusBarFrame) || (frame instanceof StatusBarSpriteFrame);
	}

	private static float fillOf(final UIFrame bar) {
		return bar instanceof SimpleStatusBarFrame ? ((SimpleStatusBarFrame) bar).getValue()
				: ((StatusBarSpriteFrame) bar).getValue();
	}

	/** Whether the bar still shows the value a script gave it; the game fills its own bars itself. */
	boolean isFilledByScript(final UIFrame bar) {
		final float[] set = this.keep.values.get(bar);
		return (set != null) && (set[1] == fillOf(bar));
	}

	void fillBar(final UIFrame bar, final float value) {
		final float[] range = this.keep.ranges.get(bar);
		final float ratio = Math.max(0,
				Math.min(1, range == null ? value : (value - range[0]) / (range[1] - range[0])));
		if (bar instanceof SimpleStatusBarFrame) {
			((SimpleStatusBarFrame) bar).setValue(ratio);
		}
		else {
			((StatusBarSpriteFrame) bar).setValue(ratio);
		}
		this.keep.values.put(bar, new float[] { value, fillOf(bar) });
	}

	/** A slider counts whole steps inside its range; the range or the step changed keeps the script's value. */
	private void rangeChanged(final UIFrame frame, final float[] range) {
		if (frame instanceof ScrollBarFrame) {
			final ScrollBarFrame slider = (ScrollBarFrame) frame;
			final float value = valueOf(frame);
			this.keep.ranges.put(frame, range);
			final float kept = Math.max(range[0], Math.min(range[1], value));
			slider.setMinValue(0);
			slider.setMaxValue(stepsOf(range));
			slider.setStepSize(1);
			slider.setRange(stepsOf(range), toStep(range, kept));
			this.keep.values.put(frame, new float[] { kept, toStep(range, kept) });
			markDirty(frame);
		}
		else if (isFilledByScript(frame)) {
			final float value = valueOf(frame);
			this.keep.ranges.put(frame, range);
			fillBar(frame, Math.max(range[0], Math.min(range[1], value)));
		}
		else {
			this.keep.ranges.put(frame, range);
		}
		this.reads.valuesChanged(frame);
	}

	private void registerEvents() {
		add("BlzTriggerRegisterFrameEvent", (arguments, globalScope, triggerScope) -> {
			final Trigger trigger = object(arguments, 0);
			final UIFrame frame = object(arguments, 1);
			final int eventType = constant(arguments, 2);
			final HandleJassType eventHandleType = globalScope.getHandleType("event");
			if ((trigger == null) || (frame == null) || (eventType < 0)) {
				return new HandleJassValue(eventHandleType, null);
			}
			finishDestructions();
			final int frameId = idOf(frame);
			final Registration registration = new Registration(this, globalScope, trigger, frameId, eventType);
			this.keep.registrations.computeIfAbsent(frameId, key -> new java.util.concurrent.CopyOnWriteArrayList<>())
					.add(registration);
			this.commands.send(() -> hook(frame, frameId));
			return TriggerEventHandle.valueOf(eventHandleType, registration);
		});
		add("BlzGetTriggerFrame", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = triggerScope instanceof CommonTriggerExecutionScope
					? (CommonTriggerExecutionScope) triggerScope
					: null;
			// It had its number when the event came; one destroyed since then gets no other.
			return new HandleJassValue(globalScope.getHandleType("framehandle"), scope == null ? null : scope.getFrame());
		});
		add("BlzGetTriggerFrameEvent", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = triggerScope instanceof CommonTriggerExecutionScope
					? (CommonTriggerExecutionScope) triggerScope
					: null;
			final HandleJassType type = globalScope.getHandleType("frameeventtype");
			return scope == null || scope.getFrame() == null ? type.getNullValue()
					: this.program.getJassNativeManager().convertedConstant(type, scope.getFrameEventType());
		});
		add("BlzGetTriggerFrameValue", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = triggerScope instanceof CommonTriggerExecutionScope
					? (CommonTriggerExecutionScope) triggerScope
					: null;
			return RealJassValue.of(scope == null ? 0 : scope.getFrameValue());
		});
		add("BlzGetTriggerFrameText", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = triggerScope instanceof CommonTriggerExecutionScope
					? (CommonTriggerExecutionScope) triggerScope
					: null;
			return new StringJassValue(scope == null || scope.getFrameText() == null ? "" : scope.getFrameText());
		});
		// Frame handles in a hashtable, as the other handles.
		// The frame keeps what the script gave it, so it reads back.
		// The frame and what it holds are drawn larger or smaller about the frame's center, text and textures
		// alike, and the pointer finds them where they are drawn; models of the interface scene keep their size.
		addQuiet("BlzFrameSetScale", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final float scale = real(arguments, 1);
			if (frame instanceof AbstractRenderableFrame) {
				((AbstractRenderableFrame) frame).setRenderScale(scale);
			}
			return null;
		});
		// The font file of the data at the height of the script (in the 0.6 high screen), for the frame's text.
		addCommand("BlzFrameSetFont", (arguments, globalScope, triggerScope) -> {
			final StringFrame target = textFrame(object(arguments, 0));
			if (target != null) {
				target.setFrameFont(gameUI().generateFont(string(arguments, 1), real(arguments, 2)));
				gameUI().setText(target, target.getText());
			}
			return null;
		});
		addCommand("BlzFrameSetMinMaxValue", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final float min = real(arguments, 1);
			final float max = real(arguments, 2);
			if (((frame instanceof ScrollBarFrame) || (frame instanceof SimpleStatusBarFrame)
					|| (frame instanceof StatusBarSpriteFrame)) && (max > min)) {
				final float[] old = this.keep.ranges.get(frame);
				rangeChanged(frame, new float[] { min, max, old == null ? 0 : old[2] });
			}
			return null;
		});
		addCommand("BlzFrameSetStepSize", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			final float step = real(arguments, 1);
			// Only a slider counts in steps; a status bar shows any value, and without a range it goes from 0 to 1.
			if (frame instanceof ScrollBarFrame) {
				final float[] old = this.keep.ranges.get(frame);
				float min = old == null ? 0 : old[0];
				float max = old == null ? 100 : old[1];
				if (old == null) {
					// the range of the slider's definition stays until the script gives another
					final ScrollBarFrame slider = (ScrollBarFrame) frame;
					if (slider.getMaxValue() > slider.getMinValue()) {
						min = slider.getMinValue();
						max = slider.getMaxValue();
					}
				}
				rangeChanged(frame, new float[] { min, max, Math.max(0, step) });
			}
			return null;
		});
		// the focus brings up the screen keyboard, which only the render thread may do
		addCommand("BlzFrameSetFocus", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			// The keys of who watches a replay stay with the replay's controls, and no screen keyboard comes up.
			if ((frame != null) && (this.ui != null) && !this.viewer.isReplayPlayback()) {
				this.ui.setScriptFocus(frame, bool(arguments, 1));
			}
			return null;
		});
		// No mouse capture in the game's frames: a frame takes input where it is clicked, nothing else holds it.
		add("BlzFrameCageMouse", (arguments, globalScope, triggerScope) -> null);
		addQuiet("BlzTextAreaFrameSetAutoScroll", (arguments, globalScope, triggerScope) -> {
			final UIFrame frame = object(arguments, 0);
			if (frame instanceof TextAreaFrame) {
				((TextAreaFrame) frame).setAutoScroll(bool(arguments, 1));
			}
			return null;
		});
	}

	/** What this machine's player does to the frame becomes the command every machine turns into the event. */
	private void send(final int frameId, final int eventType, final float value, final String text) {
		final CPlayerUnitOrderListener listener = this.ui == null ? null : this.ui.getUnitOrderListener();
		if (listener != null) {
			listener.frameEvent(frameId, eventType, value, text);
		}
	}

	private void hook(final UIFrame frame, final int frameId) {
		// The game's own frames keep their click handling; what is done to them comes by the interface's input.
		if (!isScriptOwned(frame)) {
			return;
		}
		if (frame instanceof CheckBoxFrame) {
			final CheckBoxFrame box = (CheckBoxFrame) frame;
			box.setScriptOnClick(() -> {
				send(frameId, EVENT_CONTROL_CLICK, 0, "");
				send(frameId, box.isChecked() ? EVENT_CHECKBOX_CHECKED : EVENT_CHECKBOX_UNCHECKED, 0, "");
			});
		}
		else if (frame instanceof PopupMenuFrame) {
			// The click that opens the list stays the popup's own; choosing an item changes the title and the value.
			final PopupMenuFrame popup = (PopupMenuFrame) frame;
			popup.setScriptMenuClickListener((button, index) -> {
				popup.setSelectedIndex(gameUI(), index);
				send(frameId, EVENT_POPUPMENU_ITEM_CHANGED, index, "");
			});
		}
		else if (frame instanceof GlueButtonFrame) {
			final GlueButtonFrame button = (GlueButtonFrame) frame;
			button.setScriptOnClick(() -> send(frameId, EVENT_CONTROL_CLICK, 0, ""));
			button.setScriptButtonListener(new GlueButtonFrame.ButtonListener() {
				@Override
				public void mouseDown(final GameUI gameUI, final Viewport viewport) {
					send(frameId, EVENT_MOUSE_DOWN, 0, "");
				}

				@Override
				public void mouseUp(final GameUI gameUI, final Viewport viewport) {
					send(frameId, EVENT_MOUSE_UP, 0, "");
				}

				@Override
				public void mouseDragged(final GameUI rootFrame, final Viewport viewport, final float x,
						final float y) {
				}
			});
		}
		else if (frame instanceof SimpleCheckBoxFrame) {
			final SimpleCheckBoxFrame box = (SimpleCheckBoxFrame) frame;
			box.setScriptOnClick(() -> {
				send(frameId, EVENT_CONTROL_CLICK, 0, "");
				send(frameId, box.isChecked() ? EVENT_CHECKBOX_CHECKED : EVENT_CHECKBOX_UNCHECKED, 0, "");
			});
		}
		else if (frame instanceof SimpleButtonFrame) {
			((SimpleButtonFrame) frame).setScriptOnClick(() -> send(frameId, EVENT_CONTROL_CLICK, 0, ""));
		}
		else if (frame instanceof EditBoxFrame) {
			final EditBoxFrame box = (EditBoxFrame) frame;
			box.setFilterAllowAny();
			box.setScriptOnChange(() -> send(frameId, EVENT_EDITBOX_TEXT_CHANGED, 0, box.getText()));
			box.setScriptOnEnter(() -> send(frameId, EVENT_EDITBOX_ENTER, 0, box.getText()));
		}
		else if (frame instanceof ScrollBarFrame) {
			((ScrollBarFrame) frame).setScriptChangeListener((gameUI, viewport,
					newValue) -> send(frameId, EVENT_SLIDER_VALUE_CHANGED, valueOf(frame), ""));
		}
	}

	/** The frame's events go out only when a trigger listens for the frame, as the registration made it known. */
	private void deliver(final UIFrame frame, final int eventType, final float value) {
		final Integer frameId = knownId(frame);
		if ((frameId != null) && this.keep.registrations.containsKey(frameId)) {
			send(frameId, eventType, value, "");
		}
	}

	@Override
	public void mouseEnter(final UIFrame frame) {
		final UIFrame tooltip = this.keep.tooltips.get(frame);
		if (tooltip != null) {
			tooltip.setVisible(true);
			this.keep.hoveredTooltip = tooltip;
		}
		deliver(frame, EVENT_MOUSE_ENTER, 0);
	}

	@Override
	public void mouseLeave(final UIFrame frame) {
		final UIFrame tooltip = this.keep.tooltips.get(frame);
		if (tooltip != null) {
			tooltip.setVisible(false);
			this.keep.hoveredTooltip = null;
		}
		deliver(frame, EVENT_MOUSE_LEAVE, 0);
	}

	// The buttons the script made hook their own press and click; only the game's frames come here for these.
	@Override
	public void mouseDown(final UIFrame frame) {
		if (!isScriptOwned(frame)) {
			deliver(frame, EVENT_MOUSE_DOWN, 0);
		}
	}

	@Override
	public void mouseUp(final UIFrame frame) {
		if (!isScriptOwned(frame)) {
			deliver(frame, EVENT_MOUSE_UP, 0);
		}
	}

	@Override
	public void click(final UIFrame frame) {
		final long now = TimeUtils.millis();
		final boolean doubled = (frame == this.lastClicked) && ((now - this.lastClickMillis) <= DOUBLE_CLICK_MILLIS);
		this.lastClicked = doubled ? null : frame;
		this.lastClickMillis = now;
		if (!isScriptOwned(frame)) {
			deliver(frame, EVENT_CONTROL_CLICK, 0);
		}
		if (doubled) {
			deliver(frame, EVENT_MOUSE_DOUBLECLICK, 0);
		}
	}

	@Override
	public void mouseWheel(final UIFrame frame, final float amount) {
		deliver(frame, EVENT_MOUSE_WHEEL, amount);
	}

	/** The command of a frame event came: the triggers registered for that frame and event run. */
	private void onFrameEvent(final CPlayer player, final int frameId, final int eventType, final float value,
			final String text) {
		finishDestructions();
		final List<Registration> list = this.keep.registrations.get(frameId);
		final UIFrame frame = list == null ? null : this.keep.frameOf(frameId);
		if (frame == null) {
			return;
		}
		for (final Registration registration : EventLists.firing(list)) {
			if (registration.eventType == eventType) {
				final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.frameScope(registration.trigger,
						player, frame, eventType, value, text);
				registration.globalScope.queueTrigger(null, null, registration.trigger, scope, scope);
			}
		}
	}

	private void registerCoordinates() {
		// A pixel of this client's window to the 0.8 by 0.6 space of the frames, and back; the pixel row 0 is the top.
		add("BlzPixelToFrameX", (arguments, globalScope, triggerScope) -> RealJassValue
				.of((integer(arguments, 0) / (float) Math.max(1, this.viewer.replayedLocalInt(this.link.input().width()))) * 0.8f));
		add("BlzPixelToFrameY", (arguments, globalScope, triggerScope) -> RealJassValue
				.of((1f - (integer(arguments, 0) / (float) Math.max(1, this.viewer.replayedLocalInt(this.link.input().height())))) * 0.6f));
		add("BlzFrameToPixelX", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(Math.round((real(arguments, 0) / 0.8f) * this.viewer.replayedLocalInt(this.link.input().width()))));
		add("BlzFrameToPixelY", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(Math.round((1f - (real(arguments, 0) / 0.6f)) * this.viewer.replayedLocalInt(this.link.input().height()))));
	}
}
