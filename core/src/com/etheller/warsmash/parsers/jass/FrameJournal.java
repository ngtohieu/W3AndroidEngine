package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/**
 * What a script did to make its frames as they are, for a saved game to do it again: the frames keep fonts, textures
 * and models, not the names they were loaded by. Of each native that sets something only the last call counts, so the
 * journal grows with the frames and not with the game. Render thread (or the only one).
 */
final class FrameJournal {
	/** The natives that set what a frame does not tell, or tells only as something loaded. */
	enum Setting {
		LEVEL("BlzFrameSetLevel"),
		PARENT("BlzFrameSetParent"),
		TEXT("BlzFrameSetText"),
		TEXT_SIZE_LIMIT("BlzFrameSetTextSizeLimit"),
		TEXT_COLOR("BlzFrameSetTextColor"),
		VERTEX_COLOR("BlzFrameSetVertexColor"),
		TEXT_ALIGNMENT("BlzFrameSetTextAlignment"),
		TEXTURE("BlzFrameSetTexture"),
		MODEL("BlzFrameSetModel"),
		SPRITE_ANIMATE("BlzFrameSetSpriteAnimate"),
		ENABLE("BlzFrameSetEnable"),
		ALPHA("BlzFrameSetAlpha"),
		TOOLTIP("BlzFrameSetTooltip"),
		SCALE("BlzFrameSetScale"),
		FONT("BlzFrameSetFont"),
		AUTO_SCROLL("BlzTextAreaFrameSetAutoScroll");

		final String nativeName;

		Setting(final String nativeName) {
			this.nativeName = nativeName;
		}

		static Setting of(final String nativeName) {
			for (final Setting setting : values()) {
				if (setting.nativeName.equals(nativeName)) {
					return setting;
				}
			}
			return null;
		}
	}

	/** The last call of a native for a frame. */
	static final class Call {
		long order;
		/** The arguments after the frame. */
		JassValue[] arguments;
	}

	static final class FrameSettings {
		final Call[] calls = new Call[Setting.values().length];
		/** The script gave it points or a size. */
		boolean placed;
		/** The script showed or hid it. */
		boolean shown;
	}

	/** A frame a script made: how, and the frames its template gave it, in the order the same template gives them again. */
	static final class Made {
		static final int FRAME = 0;
		static final int SIMPLE = 1;
		static final int BY_TYPE = 2;
		final long order;
		final int kind;
		final String type;
		final String name;
		final UIFrame owner;
		final String inherits;
		final int createContext;
		UIFrame[] parts;

		Made(final long order, final int kind, final String type, final String name, final UIFrame owner,
				final String inherits, final int createContext) {
			this.order = order;
			this.kind = kind;
			this.type = type;
			this.name = name;
			this.owner = owner;
			this.inherits = inherits;
			this.createContext = createContext;
		}
	}

	/** How the script came to a frame of the game's own interface. */
	static final class Route {
		/** The ORIGIN_FRAME_* number, or -1 for a frame found by its name. */
		final int originType;
		/** The index of the origin frame, or the create context of the name. */
		final int index;
		final String name;

		Route(final int originType, final int index, final String name) {
			this.originType = originType;
			this.index = index;
			this.name = name;
		}
	}

	static final class Toc {
		final long order;
		final String path;

		Toc(final long order, final String path) {
			this.order = order;
			this.path = path;
		}
	}

	static final class Destroyed {
		final long order;
		final UIFrame frame;
		final Route route;

		Destroyed(final long order, final UIFrame frame, final Route route) {
			this.order = order;
			this.frame = frame;
			this.route = route;
		}
	}

	private long clock;
	/** The natives themselves, for a loaded game to call again. */
	final Map<Setting, JassFunction> setters = new EnumMap<>(Setting.class);
	final List<Toc> tocs = new ArrayList<>();
	final Map<UIFrame, Made> made = new IdentityHashMap<>();
	final Map<UIFrame, Route> routes = new IdentityHashMap<>();
	final Map<UIFrame, FrameSettings> settings = new IdentityHashMap<>();
	/** The frames a script destroyed that it had not made: the game's own, and ones its templates made. */
	final List<Destroyed> destroyed = new ArrayList<>();
	/** When the frames of the game were hidden and not shown again since: the first time and the last. */
	long[] originHidden = {};

	long next() {
		return ++this.clock;
	}

	void loaded(final String tocPath) {
		for (final Toc toc : this.tocs) {
			if (toc.path.equals(tocPath)) {
				return;
			}
		}
		this.tocs.add(new Toc(next(), tocPath));
	}

	void reached(final UIFrame frame, final Route route) {
		if ((frame != null) && !this.made.containsKey(frame)) {
			this.routes.putIfAbsent(frame, route);
		}
	}

	FrameSettings settingsOf(final UIFrame frame) {
		return this.settings.computeIfAbsent(frame, key -> new FrameSettings());
	}

	void set(final UIFrame frame, final Setting setting, final List<JassValue> arguments) {
		final FrameSettings settings = settingsOf(frame);
		Call call = settings.calls[setting.ordinal()];
		if (call == null) {
			call = new Call();
			settings.calls[setting.ordinal()] = call;
		}
		call.order = next();
		if ((call.arguments == null) || (call.arguments.length != (arguments.size() - 1))) {
			call.arguments = new JassValue[arguments.size() - 1];
		}
		for (int i = 0; i < call.arguments.length; i++) {
			call.arguments[i] = arguments.get(i + 1);
		}
		if (setting == Setting.PARENT) {
			// The points of its definition are points of the parent it had.
			settings.placed = true;
		}
	}

	void originHidden(final boolean hidden) {
		if (!hidden) {
			this.originHidden = new long[0];
		}
		else if (this.originHidden.length == 0) {
			this.originHidden = new long[] { next() };
		}
		else {
			this.originHidden = new long[] { this.originHidden[0], next() };
		}
	}

	/** The script destroys the frame; before what it holds is forgotten. */
	void destroyed(final UIFrame frame) {
		if (this.made.containsKey(frame)) {
			return;
		}
		this.destroyed.add(new Destroyed(next(), frame, this.routes.get(frame)));
	}

	void clear() {
		this.tocs.clear();
		this.made.clear();
		this.routes.clear();
		this.settings.clear();
		this.destroyed.clear();
		this.originHidden = new long[0];
	}

	void forget(final Set<UIFrame> gone) {
		boolean partsGone = false;
		for (final UIFrame frame : gone) {
			partsGone |= this.made.remove(frame) != null;
			this.routes.remove(frame);
			this.settings.remove(frame);
		}
		if (partsGone && hasUnrouted()) {
			// The template's frames destroyed before the frame they were made with.
			final Set<UIFrame> parts = Collections.newSetFromMap(new IdentityHashMap<>());
			for (final Made frame : this.made.values()) {
				Collections.addAll(parts, frame.parts);
			}
			this.destroyed.removeIf(destroyed -> (destroyed.route == null) && !parts.contains(destroyed.frame));
		}
	}

	private boolean hasUnrouted() {
		for (final Destroyed one : this.destroyed) {
			if (one.route == null) {
				return true;
			}
		}
		return false;
	}
}
