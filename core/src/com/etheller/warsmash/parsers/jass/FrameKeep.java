package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/**
 * What the frame natives keep for each frame a script reaches: its number, the triggers listening to it and the
 * values a script set on it. A frame's numbers are never given again, so a place in the list stays after the frame
 * is forgotten.
 */
final class FrameKeep {
	// The numbers are given where the script makes a frame known and looked up where an event of the interface or a
	// command reaches the simulation, so both threads use them.
	final List<UIFrame> frames = new ArrayList<>();
	final Map<UIFrame, Integer> frameIds = new IdentityHashMap<>();
	final Set<UIFrame> scriptFrames = java.util.Collections.synchronizedSet(new LinkedHashSet<>());
	final Map<Integer, List<FrameNatives.Registration>> registrations = new ConcurrentHashMap<>();
	final Map<UIFrame, UIFrame> tooltips = new IdentityHashMap<>();
	final Map<UIFrame, Integer> textSizeLimits = new IdentityHashMap<>();
	/** Minimum, maximum and step a script gave a slider or a status bar; the frames count in whole steps. */
	final Map<UIFrame, float[]> ranges = new IdentityHashMap<>();
	/** The value a script gave a slider or a status bar, and where that put the frame; no longer true once it moved. */
	final Map<UIFrame, float[]> values = new IdentityHashMap<>();
	/** Frames a script disabled that have no disabled state of their own. */
	final Set<UIFrame> disabled = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
	final Set<UIFrame> layoutDirty = new LinkedHashSet<>();
	final List<UIFrame> hiddenByScript = new ArrayList<>();
	/** The tooltip the pointer brought up. */
	UIFrame hoveredTooltip;
	final FrameJournal journal = new FrameJournal();
	/** Frames that were destroyed, for as long as a script holds them: such a variable is not a null one. */
	private final Set<UIFrame> gone = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

	/** Frame by frame in the order of their numbers, those of one frame in the order they were made. */
	List<Object> allRegistrations() {
		final List<Object> all = new ArrayList<>();
		for (final List<FrameNatives.Registration> list : new TreeMap<>(this.registrations).values()) {
			all.addAll(list);
		}
		return all;
	}

	int idOf(final UIFrame frame) {
		synchronized (this.frames) {
			Integer id = this.frameIds.get(frame);
			if (id == null) {
				this.frames.add(frame);
				id = this.frames.size();
				this.frameIds.put(frame, id);
			}
			return id;
		}
	}

	Integer knownId(final UIFrame frame) {
		synchronized (this.frames) {
			return this.frameIds.get(frame);
		}
	}

	/** The frame of the number, or null when the number was never given or the frame was forgotten. */
	UIFrame frameOf(final int frameId) {
		synchronized (this.frames) {
			return (frameId < 1) || (frameId > this.frames.size()) ? null : this.frames.get(frameId - 1);
		}
	}

	int idCount() {
		synchronized (this.frames) {
			return this.frames.size();
		}
	}

	/** Gives the frames of a loaded game the numbers they had; null for a number that is no frame's any more. */
	void restoreIds(final UIFrame[] numbered) {
		synchronized (this.frames) {
			this.frames.clear();
			this.frameIds.clear();
			for (final UIFrame frame : numbered) {
				this.frames.add(frame);
				if (frame != null) {
					this.frameIds.put(frame, this.frames.size());
				}
			}
		}
	}

	void addGone(final UIFrame frame) {
		synchronized (this.frames) {
			this.gone.add(frame);
		}
	}

	boolean isGone(final UIFrame frame) {
		synchronized (this.frames) {
			return this.gone.contains(frame);
		}
	}

	/** The frame and every frame under it, the frames a button keeps for its script too. */
	static void collect(final UIFrame frame, final Set<UIFrame> into) {
		if ((frame == null) || !into.add(frame)) {
			return;
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : new ArrayList<>(((AbstractUIFrame) frame).getChildFrames())) {
				collect(child, into);
			}
			return;
		}
		for (final UIFrame child : new ArrayList<>(FrameNatives.scriptChildren(frame))) {
			collect(child, into);
		}
	}

	/** Takes the frames out of everything kept; a frame not kept is passed over, so it may be done again. */
	void forget(final Collection<UIFrame> gone) {
		final Set<UIFrame> set = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		set.addAll(gone);
		synchronized (this.frames) {
			for (final UIFrame frame : set) {
				final Integer id = this.frameIds.remove(frame);
				if (id != null) {
					this.frames.set(id - 1, null);
					this.registrations.remove(id);
					this.gone.add(frame);
				}
			}
		}
		this.scriptFrames.removeAll(set);
		this.layoutDirty.removeAll(set);
		this.hiddenByScript.removeAll(set);
		for (final UIFrame frame : set) {
			this.textSizeLimits.remove(frame);
			this.ranges.remove(frame);
			this.values.remove(frame);
			this.disabled.remove(frame);
			this.tooltips.remove(frame);
		}
		this.tooltips.values().removeAll(set);
		if (set.contains(this.hoveredTooltip)) {
			this.hoveredTooltip = null;
		}
		this.journal.forget(set);
	}
}
