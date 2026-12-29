package com.etheller.warsmash.parsers.jass;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.FrameWatcher;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/**
 * What a script reads of a frame's structure (its children, its parent, its name, whether it is visible), kept on the
 * simulation side so that a read does not wait for the render thread. A frame is read once on the render thread, with
 * the frames under it; the copy is good until the frame tells the render thread's {@link #changed} that its visibility,
 * parent or children changed, and until then also needs that no command that could change them is waiting (the caller
 * checks that). A copy made while a change happens is dropped: every change counts a version, and a copy is only kept
 * if the version is still the one it was read at.
 * <p>
 * What a frame shows (its text, its value, its opacity) is kept the same way beside its structure, with a version of
 * its own, so that a text that changes often does not drop the structure.
 * <p>
 * Simulation thread: {@link #lookup}, {@link #lookupValues}, {@link #install}, {@link #named}, {@link #putNamed}, {@link #origin},
 * {@link #putOrigin}. Render thread: {@link #capture}, {@link #captureValues},
 * {@link #changed}, {@link #valuesChanged}, {@link #forget}, {@link #forgetOrigins}.
 */
final class FrameReadCache implements FrameWatcher {
	/** What was read of a frame; the lists are copies nobody changes. */
	static final class State {
		final List<UIFrame> children;
		final UIFrame parent;
		final boolean visible;
		final String name;

		State(final List<UIFrame> children, final UIFrame parent, final boolean visible, final String name) {
			this.children = children;
			this.parent = parent;
			this.visible = visible;
			this.name = name;
		}
	}

	/** What was read of what a frame shows. */
	static final class Values {
		final String text;
		final float value;
		final int alpha;
		final int textSizeLimit;
		final boolean enabled;

		Values(final String text, final float value, final int alpha, final int textSizeLimit,
				final boolean enabled) {
			this.text = text;
			this.value = value;
			this.alpha = alpha;
			this.textSizeLimit = textSizeLimit;
			this.enabled = enabled;
		}
	}

	private static final class Entry {
		private int version;
		private State state;
		private int valuesVersion;
		private Values values;
		/** The frames that show this one's text as theirs (a button, the menu it is the title of); render thread. */
		private final List<UIFrame> textOwners = new ArrayList<>(0);
		/** The frames whose text this one showed as its own, which have it among their owners; render thread. */
		private final List<UIFrame> textFrames = new ArrayList<>(0);
	}

	/** What a frame shows, read on the render thread, to be {@link #install installed} by the simulation thread. */
	static final class ValuesCapture {
		private final Entry entry;
		private final int version;
		final Values values;

		private ValuesCapture(final Entry entry, final int version, final Values values) {
			this.entry = entry;
			this.version = version;
			this.values = values;
		}
	}

	/** A frame read on the render thread, to be {@link #install installed} by the simulation thread. */
	static final class Capture {
		private final UIFrame frame;
		private final Entry entry;
		private final int version;
		private final State state;

		Capture(final UIFrame frame, final Entry entry, final int version, final State state) {
			this.frame = frame;
			this.entry = entry;
			this.version = version;
			this.state = state;
		}

		State state() {
			return this.state;
		}

		UIFrame frame() {
			return this.frame;
		}
	}

	/** A frame found by name, with the name's change count ({@code GameUI.getNameStamp}) it was found at. */
	static final class Named {
		final int stamp;
		final UIFrame frame;

		Named(final int stamp, final UIFrame frame) {
			this.stamp = stamp;
			this.frame = frame;
		}
	}

	/** What a frame creation read on the render thread: the frames made, and the names that find them. */
	static final class Fresh {
		final List<Capture> captures = new ArrayList<>();
		private final List<String> keys = new ArrayList<>();
		private final List<Named> found = new ArrayList<>();

		/** The frame is what a lookup by this name and create context finds. */
		void named(final String name, final int createContext, final int stamp, final UIFrame frame) {
			this.keys.add(key(name, createContext));
			this.found.add(new Named(stamp, frame));
		}
	}

	/** The most frames one read keeps: the frame and what is under it, level by level. */
	private static final int CAPTURE_LIMIT = 512;

	private final Map<UIFrame, Entry> entries = new ConcurrentHashMap<>();
	private final Map<String, Named> named = new ConcurrentHashMap<>();
	/** The parts of the game's interface by their ORIGIN_FRAME_* number and index. */
	private final Map<Long, Named> origins = new ConcurrentHashMap<>();

	/** Lets go of the frame: its copy, the name lookups that found it and the parts of the interface it is. */
	void forget(final UIFrame frame) {
		final Entry gone = this.entries.remove(frame);
		if (gone != null) {
			for (final UIFrame textFrame : gone.textFrames) {
				final Entry entry = this.entries.get(textFrame);
				if (entry != null) {
					entry.textOwners.remove(frame);
				}
			}
			for (final UIFrame owner : gone.textOwners) {
				final Entry entry = this.entries.get(owner);
				if (entry != null) {
					entry.textFrames.remove(frame);
				}
			}
		}
		this.named.values().removeIf(hit -> hit.frame == frame);
		this.origins.values().removeIf(hit -> hit.frame == frame);
	}

	/** The kept copy of the frame, or null when there is none or it is out of date. */
	State lookup(final UIFrame frame) {
		final Entry entry = this.entries.get(frame);
		if (entry == null) {
			return null;
		}
		synchronized (entry) {
			return entry.state;
		}
	}

	void install(final List<Capture> captures) {
		for (final Capture capture : captures) {
			if (capture.entry != null) {
				synchronized (capture.entry) {
					if (capture.entry.version == capture.version) {
						capture.entry.state = capture.state;
					}
				}
			}
		}
	}

	@Override
	public void changed(final UIFrame frame) {
		final Entry entry = this.entries.get(frame);
		if (entry != null) {
			synchronized (entry) {
				entry.version++;
				entry.state = null;
			}
			// the text may come from a child that is another one now
			valuesChanged(frame);
		}
	}

	@Override
	public void valuesChanged(final UIFrame frame) {
		final Entry entry = this.entries.get(frame);
		if (entry == null) {
			return;
		}
		synchronized (entry) {
			entry.valuesVersion++;
			entry.values = null;
		}
		for (int i = 0; i < entry.textOwners.size(); i++) {
			valuesChanged(entry.textOwners.get(i));
		}
	}

	/** The kept copy of what the frame shows, or null when there is none or it is out of date. */
	Values lookupValues(final UIFrame frame) {
		final Entry entry = this.entries.get(frame);
		if (entry == null) {
			return null;
		}
		synchronized (entry) {
			return entry.values;
		}
	}

	/**
	 * Keeps what was just read of the frame; the render thread, with nothing changing the frame since it was read.
	 *
	 * @param textFrame the frame the text was read from, the frame itself or a part of it; null for none
	 */
	ValuesCapture captureValues(final UIFrame frame, final UIFrame textFrame, final Values values) {
		if (!(frame instanceof AbstractRenderableFrame)) {
			return new ValuesCapture(null, 0, values);
		}
		if ((textFrame instanceof AbstractRenderableFrame) && (textFrame != frame)) {
			final List<UIFrame> owners = watched((AbstractRenderableFrame) textFrame).textOwners;
			if (!owners.contains(frame)) {
				owners.add(frame);
				watched((AbstractRenderableFrame) frame).textFrames.add(textFrame);
			}
		}
		final Entry entry = watched((AbstractRenderableFrame) frame);
		synchronized (entry) {
			return new ValuesCapture(entry, entry.valuesVersion, values);
		}
	}

	private Entry watched(final AbstractRenderableFrame frame) {
		frame.setWatcher(this);
		return this.entries.computeIfAbsent(frame, key -> new Entry());
	}

	void install(final ValuesCapture capture) {
		if (capture.entry != null) {
			synchronized (capture.entry) {
				if (capture.entry.valuesVersion == capture.version) {
					capture.entry.values = capture.values;
				}
			}
		}
	}

	/** The state as the interface has it now; the render thread (or the only thread). */
	static State read(final UIFrame frame) {
		final List<UIFrame> children = Collections
				.unmodifiableList(new ArrayList<>(FrameNatives.scriptChildren(frame)));
		return new State(children, frame.getParent(), frame.isVisible(), frame.getName());
	}

	/** The frame first, then the frames under it; the render thread. */
	List<Capture> capture(final UIFrame frame) {
		final List<Capture> captures = new ArrayList<>();
		final ArrayDeque<UIFrame> queue = new ArrayDeque<>();
		queue.add(frame);
		while (!queue.isEmpty() && (captures.size() < CAPTURE_LIMIT)) {
			final Capture capture = captureOne(queue.poll());
			captures.add(capture);
			for (final UIFrame child : capture.state.children) {
				if (child != null) {
					queue.add(child);
				}
			}
		}
		return captures;
	}

	/** The frame alone; the render thread. */
	Capture captureOne(final UIFrame frame) {
		final State state = read(frame);
		if (!(frame instanceof AbstractRenderableFrame)) {
			return new Capture(frame, null, 0, state);
		}
		final Entry entry = this.entries.computeIfAbsent(frame, key -> new Entry());
		final int version;
		synchronized (entry) {
			version = entry.version;
		}
		((AbstractRenderableFrame) frame).setWatcher(this);
		return new Capture(frame, entry, version, state);
	}

	/** What a lookup of the name found (a frame, or none), if the frames of that name have not changed since; else null. */
	Named named(final String name, final int createContext, final int stamp) {
		final Named hit = this.named.get(key(name, createContext));
		return (hit != null) && (hit.stamp == stamp) ? hit : null;
	}

	void putNamed(final String name, final int createContext, final int stamp, final UIFrame frame) {
		this.named.put(key(name, createContext), new Named(stamp, frame));
	}

	/** The part of the interface a lookup gave, with the change count of its own name then; null when none is kept. */
	Named origin(final int type, final int index) {
		return this.origins.get(originKey(type, index));
	}

	/** Keeps the part of the interface; none is not kept, as some parts are made later. */
	void putOrigin(final int type, final int index, final Named found) {
		if (found.frame != null) {
			this.origins.put(originKey(type, index), found);
		}
	}

	/** A frame got another owner, which may change what some parts of the interface are found by. */
	void forgetOrigins() {
		this.origins.clear();
	}

	void install(final Fresh fresh) {
		install(fresh.captures);
		for (int i = 0; i < fresh.keys.size(); i++) {
			this.named.put(fresh.keys.get(i), fresh.found.get(i));
		}
	}

	private static Long originKey(final int type, final int index) {
		return ((long) type << 32) | (index & 0xFFFFFFFFL);
	}

	private static String key(final String name, final int createContext) {
		return createContext + ":" + name;
	}
}
