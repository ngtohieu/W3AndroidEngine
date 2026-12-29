package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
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
		/** The frame itself first. */
		UIFrame[] parts;
		/** The script gave one of its parts another parent. */
		boolean partMoved;
		boolean partDestroyed;
		/** When the frame was destroyed, for one of which the script had taken out a part that still is; or 0. */
		long goneOrder;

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
		/** What it was a part of, or null for a frame of the game. */
		final Made made;

		Destroyed(final long order, final UIFrame frame, final Route route, final Made made) {
			this.order = order;
			this.frame = frame;
			this.route = route;
			this.made = made;
		}
	}

	private long clock;
	/** The natives themselves, for a loaded game to call again. */
	final Map<Setting, JassFunction> setters = new EnumMap<>(Setting.class);
	final List<Toc> tocs = new ArrayList<>();
	final Map<UIFrame, Made> made = new IdentityHashMap<>();
	/** The frames there are of those made, the parts of each among them. */
	final Map<UIFrame, Made> partOf = new IdentityHashMap<>();
	/**
	 * The frames of the game under a frame of the game as they were before the script first moved, raised or destroyed
	 * one of them: by its place among them each is found again in an interface no script has changed.
	 */
	final Map<UIFrame, List<UIFrame>> firstChildren = new IdentityHashMap<>();
	final Map<UIFrame, UIFrame> firstParent = new IdentityHashMap<>();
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

	void made(final Made made) {
		this.made.put(made.parts[0], made);
		for (final UIFrame part : made.parts) {
			this.partOf.putIfAbsent(part, made);
		}
	}

	void reached(final UIFrame frame, final Route route) {
		if ((frame != null) && !this.partOf.containsKey(frame)) {
			this.routes.putIfAbsent(frame, route);
		}
	}

	/** The script is about to change the place of the frame among its siblings. */
	void leavingPlace(final UIFrame frame) {
		if (!this.partOf.containsKey(frame)) {
			keepChildren(frame.getParent());
		}
	}

	/** The script is about to give the frame another parent. */
	void moving(final UIFrame frame, final UIFrame parent) {
		leavingPlace(frame);
		if (!this.partOf.containsKey(frame)) {
			keepChildren(parent);
		}
	}

	private void keepChildren(final UIFrame parent) {
		if ((parent == null) || this.partOf.containsKey(parent) || this.firstChildren.containsKey(parent)) {
			return;
		}
		final List<UIFrame> children = gameChildrenOf(parent);
		this.firstChildren.put(parent, children);
		for (final UIFrame child : children) {
			this.firstParent.putIfAbsent(child, parent);
		}
	}

	/** The children by which a frame is told from its siblings: those laid out in it and those a button keeps. */
	List<UIFrame> gameChildrenOf(final UIFrame frame) {
		final Set<UIFrame> children = new LinkedHashSet<>();
		if (frame instanceof AbstractUIFrame) {
			children.addAll(((AbstractUIFrame) frame).getChildFrames());
		}
		else {
			children.addAll(FrameNatives.scriptChildren(frame));
		}
		children.removeIf(this.partOf::containsKey);
		return new ArrayList<>(children);
	}

	private Call parentCall(final UIFrame frame) {
		final FrameSettings settings = this.settings.get(frame);
		return settings == null ? null : settings.calls[Setting.PARENT.ordinal()];
	}

	/** Whether the script gave the frame a parent after that moment. */
	boolean isMovedAfter(final UIFrame frame, final long order) {
		final Call call = parentCall(frame);
		return (call != null) && (call.order > order);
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
			final Made made = this.partOf.get(frame);
			if ((made != null) && (made.parts[0] != frame)) {
				made.partMoved = true;
			}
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

	/** The script destroys the frame and those under it, before they are forgotten. */
	void destroyed(final UIFrame frame, final Set<UIFrame> gone) {
		leavingPlace(frame);
		for (final UIFrame under : gone) {
			// One the script put there would stand in its first place again.
			if ((under == frame) || (parentCall(under) != null)) {
				destroyed(under);
			}
		}
	}

	private void destroyed(final UIFrame frame) {
		final Made made = this.partOf.get(frame);
		final Route route = this.routes.get(frame);
		if (made != null) {
			if (made.parts[0] != frame) {
				made.partDestroyed = true;
				this.destroyed.add(new Destroyed(next(), frame, null, made));
			}
		}
		else if ((route != null) || this.firstParent.containsKey(frame)) {
			this.destroyed.add(new Destroyed(next(), frame, route, null));
		}
	}

	void clear() {
		this.tocs.clear();
		this.made.clear();
		this.partOf.clear();
		this.firstChildren.clear();
		this.firstParent.clear();
		this.routes.clear();
		this.settings.clear();
		this.destroyed.clear();
		this.originHidden = new long[0];
	}

	void forget(final Set<UIFrame> gone) {
		final Set<Made> ended = new LinkedHashSet<>();
		for (final UIFrame frame : gone) {
			final Made made = this.partOf.remove(frame);
			if ((made != null) && ((made.parts[0] == frame) || (made.goneOrder != 0))) {
				ended.add(made);
			}
			this.routes.remove(frame);
			this.settings.remove(frame);
		}
		for (final Made made : ended) {
			if (made.partMoved && hasPartOutside(made, gone)) {
				if (made.goneOrder == 0) {
					made.goneOrder = next();
				}
			}
			else {
				drop(made);
			}
		}
	}

	/** Whether the script took a part out of the frame that is destroyed, and the part still is. */
	private boolean hasPartOutside(final Made made, final Set<UIFrame> gone) {
		for (final UIFrame part : made.parts) {
			if (this.partOf.get(part) != made) {
				continue;
			}
			for (UIFrame owner = part; (owner != null) && (owner != made.parts[0]) && !gone.contains(owner); owner = owner
					.getParent()) {
				if (parentCall(owner) != null) {
					return true;
				}
			}
		}
		return false;
	}

	private void drop(final Made made) {
		this.made.remove(made.parts[0]);
		for (final UIFrame part : made.parts) {
			this.partOf.remove(part, made);
		}
		if (made.partDestroyed) {
			this.destroyed.removeIf(destroyed -> destroyed.made == made);
		}
	}
}
