package com.etheller.warsmash.util;

import java.util.function.ToIntFunction;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

public class Quadtree<T> {
	private static final int MAX_DEPTH = 9; // 2^9 = 512, and 512 is the biggest map size...
	private static final int SPLIT_THRESHOLD = 6;
	private static final int NORTHEAST = 1;
	private static final int NORTHWEST = 2;
	private static final int SOUTHWEST = 4;
	private static final int SOUTHEAST = 8;
	private static final int ALL_QUARTERS = NORTHEAST | NORTHWEST | SOUTHWEST | SOUTHEAST;

	private final Rectangle bounds;
	private Quadtree<T> northeast;
	private Quadtree<T> northwest;
	private Quadtree<T> southwest;
	private Quadtree<T> southeast;
	private final Array<Node<T>> nodes = new Array<>(SPLIT_THRESHOLD);
	/**
	 * The quarters of a node that {@link #translateUnwalked} merged, kept for its next split: a unit that walks in a
	 * full node is taken out and put in again each step, which merges and splits the node each time.
	 */
	@SavedTransient
	private Quadtree<T>[] quarters;
	private boolean leaf = true;
	private final boolean keepCoveringLeaves;
	private LeafMasks<T> masks;
	private int leafMask;
	private boolean leafMaskValid;
	/** For a tree that keeps covering leaves: whether every node of this leaf covers it, if known. */
	private static final byte COVER_ALL = 0;
	private static final byte COVER_SOME_NOT = 1;
	private static final byte COVER_UNKNOWN = 2;
	private byte coverState = COVER_ALL;
	private int leafMaskEpoch;

	/**
	 * Tells a leaf's objects apart by a bit each, so a walk can skip a leaf whose objects all carry bits the walker
	 * wants no part of. {@link #invalidate} must be called when an object's bit changes while it is in the tree.
	 */
	public static final class LeafMasks<T> {
		private final ToIntFunction<T> maskOf;
		private int epoch;

		public LeafMasks(final ToIntFunction<T> maskOf) {
			this.maskOf = maskOf;
		}

		public void invalidate() {
			this.epoch++;
		}
	}

	public Quadtree(final Rectangle bounds) {
		this(bounds, false);
	}

	/**
	 * @param keepCoveringLeaves whether a leaf whose objects all cover the whole of it stays a leaf, however many they
	 *                           are: its quarters would each hold the same list, and a few map-wide rects (regions
	 *                           of a map script) split the tree to its full depth, hundreds of thousands of nodes.
	 *                           A walk meets the objects in the same order either way, only not more than once per
	 *                           leaf.
	 */
	public Quadtree(final Rectangle bounds, final boolean keepCoveringLeaves) {
		this(bounds, keepCoveringLeaves, null);
	}

	public Quadtree(final Rectangle bounds, final boolean keepCoveringLeaves, final LeafMasks<T> masks) {
		this.bounds = bounds;
		this.keepCoveringLeaves = keepCoveringLeaves;
		this.masks = masks;
	}

	public Rectangle getBounds() {
		return this.bounds;
	}

	/** Gives every node the masks, for a tree read from a save made before its nodes had them. */
	public void attachMasks(final LeafMasks<T> masks) {
		this.masks = masks;
		this.leafMaskValid = false;
		if (!this.leaf) {
			this.northeast.attachMasks(masks);
			this.northwest.attachMasks(masks);
			this.southwest.attachMasks(masks);
			this.southeast.attachMasks(masks);
		}
	}

	/** How many nodes (leaves and splits) the tree has. */
	public int nodeCount() {
		if (this.leaf) {
			return 1;
		}
		return 1 + this.northeast.nodeCount() + this.northwest.nodeCount() + this.southwest.nodeCount()
				+ this.southeast.nodeCount();
	}

	public void add(final T object, final Rectangle bounds) {
		final Node<T> node = new Node<T>(object, bounds);
		add(node, 0);
	}

	public void remove(final T object, final Rectangle bounds) {
		remove(object, bounds, false);
	}

	public void translate(final T object, final Rectangle prevBoundsToUpdate, final float xShift, final float yShift) {
		translate(object, prevBoundsToUpdate, xShift, yShift, false);
	}

	/**
	 * {@link #translate} for a tree whose objects are never moved during a walk over it. Such a walk may stand in a
	 * quarter that is merged meanwhile, so only without one may the quarters be used again.
	 */
	public void translateUnwalked(final T object, final Rectangle prevBoundsToUpdate, final float xShift,
			final float yShift) {
		translate(object, prevBoundsToUpdate, xShift, yShift, true);
	}

	private void translate(final T object, final Rectangle prevBoundsToUpdate, final float xShift, final float yShift,
			final boolean keepQuarters) {
		if (translateInLeaf(object, prevBoundsToUpdate, xShift, yShift)) {
			return;
		}
		Node<T> node = remove(object, prevBoundsToUpdate, keepQuarters);
		prevBoundsToUpdate.x += xShift;
		prevBoundsToUpdate.y += yShift;
		if (node == null) {
			// Not found under its bounds (moved during an intersect walk); adding it again beats a null node.
			node = new Node<T>(object, prevBoundsToUpdate);
		}
		add(node, 0);
	}

	/**
	 * Moves an object that stays in the one leaf it is in, which is where nearly every step of a unit ends: it goes to
	 * the end of that leaf, as when it is taken out and put in again. False, with nothing changed, when it is in
	 * several leaves, goes to another one, or its leaf would have been merged or split meanwhile.
	 */
	private boolean translateInLeaf(final T object, final Rectangle bounds, final float xShift, final float yShift) {
		final float newX = bounds.x + xShift;
		final float newY = bounds.y + yShift;
		final float left = Math.min(bounds.x, newX);
		final float bottom = Math.min(bounds.y, newY);
		final float right = Math.max(bounds.x + bounds.width, newX + bounds.width);
		final float top = Math.max(bounds.y + bounds.height, newY + bounds.height);
		Quadtree<T> parent = null;
		Quadtree<T> tree = this;
		while (!tree.leaf) {
			parent = tree;
			switch (tree.quartersOverlapped(left, bottom, right, top)) {
			case NORTHEAST:
				tree = tree.northeast;
				break;
			case NORTHWEST:
				tree = tree.northwest;
				break;
			case SOUTHWEST:
				tree = tree.southwest;
				break;
			case SOUTHEAST:
				tree = tree.southeast;
				break;
			default:
				return false;
			}
		}
		final Array<Node<T>> nodes = tree.nodes;
		if ((nodes.size > SPLIT_THRESHOLD) || !tree.bounds.overlaps(bounds) || !((tree.bounds.x < (newX + bounds.width))
				&& ((tree.bounds.x + tree.bounds.width) > newX) && (tree.bounds.y < (newY + bounds.height))
				&& ((tree.bounds.y + tree.bounds.height) > newY))) {
			return false;
		}
		if ((parent != null) && parent.mergesWith(-1)) {
			return false;
		}
		for (int i = 0; i < nodes.size; i++) {
			final Node<T> node = nodes.get(i);
			if (node.object == object) {
				if (node.bounds != bounds) {
					return false;
				}
				nodes.removeIndex(i);
				if (tree.coverState == COVER_SOME_NOT) {
					tree.coverState = COVER_UNKNOWN;
				}
				bounds.x = newX;
				bounds.y = newY;
				tree.appendNode(node);
				return true;
			}
		}
		return false;
	}

	public boolean intersect(final Rectangle bounds, final QuadtreeIntersector<T> intersector) {
		if (this.leaf) {
			for (int i = 0; i < this.nodes.size; i++) {
				final Node<T> node = this.nodes.get(i);
				if (node.bounds.overlaps(bounds)) {
					if (intersector.onIntersect(node.object)) {
						return true;
					}
				}
			}
			return false;
		}
		else {
			// An intersector may move or remove objects, which can merge this node mid-walk.
			final Quadtree<T> northeast = this.northeast;
			final Quadtree<T> northwest = this.northwest;
			final Quadtree<T> southwest = this.southwest;
			final Quadtree<T> southeast = this.southeast;
			if (northeast.bounds.overlaps(bounds)) {
				if (northeast.intersect(bounds, intersector)) {
					return true;
				}
			}
			if (northwest.bounds.overlaps(bounds)) {
				if (northwest.intersect(bounds, intersector)) {
					return true;
				}
			}
			if (southwest.bounds.overlaps(bounds)) {
				if (southwest.intersect(bounds, intersector)) {
					return true;
				}
			}
			if (southeast.bounds.overlaps(bounds)) {
				if (southeast.intersect(bounds, intersector)) {
					return true;
				}
			}
			return false;
		}
	}

	/**
	 * {@link #intersect(Rectangle, QuadtreeIntersector)} for an intersector that only looks: one that changes neither
	 * the tree nor the bounds asked for. The objects come in the same order.
	 */
	public boolean intersectLooking(final Rectangle bounds, final QuadtreeIntersector<T> intersector) {
		Quadtree<T> tree = this;
		while (!tree.leaf) {
			final int overlapped = tree.quartersOverlapped(bounds);
			switch (overlapped) {
			case 0:
				return false;
			case NORTHEAST:
				tree = tree.northeast;
				break;
			case NORTHWEST:
				tree = tree.northwest;
				break;
			case SOUTHWEST:
				tree = tree.southwest;
				break;
			case SOUTHEAST:
				tree = tree.southeast;
				break;
			default:
				return (((overlapped & NORTHEAST) != 0) && tree.northeast.intersectLooking(bounds, intersector))
						|| (((overlapped & NORTHWEST) != 0) && tree.northwest.intersectLooking(bounds, intersector))
						|| (((overlapped & SOUTHWEST) != 0) && tree.southwest.intersectLooking(bounds, intersector))
						|| (((overlapped & SOUTHEAST) != 0) && tree.southeast.intersectLooking(bounds, intersector));
			}
		}
		final Array<Node<T>> nodes = tree.nodes;
		for (int i = 0; i < nodes.size; i++) {
			final Node<T> node = nodes.get(i);
			if (node.bounds.overlaps(bounds) && intersector.onIntersect(node.object)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * {@link #intersect(Rectangle, QuadtreeIntersector)} without the leaves whose objects all have their bits in
	 * skipMask; the objects of the other leaves come in the same order. The leaf masks are worked out on the first
	 * walk after a change and kept in the node, so, unlike a plain walk, this one writes: only the simulation thread
	 * (or the render thread while it holds the simulation) may call it.
	 */
	public boolean intersectSkipping(final Rectangle bounds, final QuadtreeIntersector<T> intersector,
			final int skipMask) {
		if (this.leaf) {
			if ((this.masks != null) && (skipMask != 0) && ((leafMask() & ~skipMask) == 0)) {
				return false;
			}
			for (int i = 0; i < this.nodes.size; i++) {
				final Node<T> node = this.nodes.get(i);
				if (node.bounds.overlaps(bounds)) {
					if (intersector.onIntersect(node.object)) {
						return true;
					}
				}
			}
			return false;
		}
		else {
			final Quadtree<T> northeast = this.northeast;
			final Quadtree<T> northwest = this.northwest;
			final Quadtree<T> southwest = this.southwest;
			final Quadtree<T> southeast = this.southeast;
			if (northeast.bounds.overlaps(bounds) && northeast.intersectSkipping(bounds, intersector, skipMask)) {
				return true;
			}
			if (northwest.bounds.overlaps(bounds) && northwest.intersectSkipping(bounds, intersector, skipMask)) {
				return true;
			}
			if (southwest.bounds.overlaps(bounds) && southwest.intersectSkipping(bounds, intersector, skipMask)) {
				return true;
			}
			return southeast.bounds.overlaps(bounds) && southeast.intersectSkipping(bounds, intersector, skipMask);
		}
	}

	private int leafMask() {
		if (!this.leafMaskValid || (this.leafMaskEpoch != this.masks.epoch)) {
			int mask = 0;
			for (int i = 0; i < this.nodes.size; i++) {
				mask |= this.masks.maskOf.applyAsInt(this.nodes.get(i).object);
			}
			this.leafMask = mask;
			this.leafMaskValid = true;
			this.leafMaskEpoch = this.masks.epoch;
		}
		return this.leafMask;
	}

	/** Tests the objects of the leaves that meet the bounds, each with its own bounds, which the tester checks. */
	public interface NodeTester<T> {
		boolean test(T object, Rectangle objectBounds);
	}

	public boolean intersectNodes(final Rectangle bounds, final NodeTester<T> tester) {
		if (this.leaf) {
			for (int i = 0; i < this.nodes.size; i++) {
				final Node<T> node = this.nodes.get(i);
				if (tester.test(node.object, node.bounds)) {
					return true;
				}
			}
			return false;
		}
		return (this.northeast.bounds.overlaps(bounds) && this.northeast.intersectNodes(bounds, tester))
				|| (this.northwest.bounds.overlaps(bounds) && this.northwest.intersectNodes(bounds, tester))
				|| (this.southwest.bounds.overlaps(bounds) && this.southwest.intersectNodes(bounds, tester))
				|| (this.southeast.bounds.overlaps(bounds) && this.southeast.intersectNodes(bounds, tester));
	}

	public boolean intersect(final float x, final float y, final QuadtreeIntersector<T> intersector) {
		if (this.leaf) {
			for (int i = 0; i < this.nodes.size; i++) {
				final Node<T> node = this.nodes.get(i);
				if (node.bounds.contains(x, y)) {
					if (intersector.onIntersect(node.object)) {
						return true;
					}
				}
			}
			return false;
		}
		else {
			// An intersector may move or remove objects, which can merge this node mid-walk.
			final Quadtree<T> northeast = this.northeast;
			final Quadtree<T> northwest = this.northwest;
			final Quadtree<T> southwest = this.southwest;
			final Quadtree<T> southeast = this.southeast;
			if (northeast.bounds.contains(x, y)) {
				if (northeast.intersect(x, y, intersector)) {
					return true;
				}
			}
			if (northwest.bounds.contains(x, y)) {
				if (northwest.intersect(x, y, intersector)) {
					return true;
				}
			}
			if (southwest.bounds.contains(x, y)) {
				if (southwest.intersect(x, y, intersector)) {
					return true;
				}
			}
			if (southeast.bounds.contains(x, y)) {
				if (southeast.intersect(x, y, intersector)) {
					return true;
				}
			}
			return false;
		}
	}

	private void add(final Node<T> node, final int depth) {
		if ((depth == 0) && !this.bounds.overlaps(node.bounds)
				&& !(isFlat(node.bounds) && touches(this.bounds, node.bounds))) {
			// Outside the world (a unit moved off the map edge): it takes no part in collision until it is back.
			return;
		}
		if (this.leaf) {
			if ((this.nodes.size >= SPLIT_THRESHOLD) && (depth < MAX_DEPTH) && !allCover(node)) {
				split(depth);
				// then dont return and add as a nonleaf
			}
			else {
				appendNode(node);
				return;
			}
		}
		if (coversWhole(node.bounds)) {
			this.northeast.add(node, depth + 1);
			this.northwest.add(node, depth + 1);
			this.southwest.add(node, depth + 1);
			this.southeast.add(node, depth + 1);
			return;
		}
		final int met = quartersMet(node.bounds);
		if ((met & NORTHEAST) != 0) {
			this.northeast.add(node, depth + 1);
		}
		if ((met & NORTHWEST) != 0) {
			this.northwest.add(node, depth + 1);
		}
		if ((met & SOUTHWEST) != 0) {
			this.southwest.add(node, depth + 1);
		}
		if ((met & SOUTHEAST) != 0) {
			this.southeast.add(node, depth + 1);
		}
	}

	/** The quarters the bounds overlap. They share their borders, so each side is asked once and not per quarter. */
	private int quartersOverlapped(final Rectangle bounds) {
		return quartersOverlapped(bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height);
	}

	private int quartersOverlapped(final float left, final float bottom, final float right, final float top) {
		final Rectangle upperRight = this.northeast.bounds;
		final Rectangle lowerLeft = this.southwest.bounds;
		int columns = 0;
		if ((upperRight.x < right) && ((upperRight.x + upperRight.width) > left)) {
			columns = NORTHEAST | SOUTHEAST;
		}
		if ((lowerLeft.x < right) && ((lowerLeft.x + lowerLeft.width) > left)) {
			columns |= NORTHWEST | SOUTHWEST;
		}
		int rows = 0;
		if ((upperRight.y < top) && ((upperRight.y + upperRight.height) > bottom)) {
			rows = NORTHEAST | NORTHWEST;
		}
		if ((lowerLeft.y < top) && ((lowerLeft.y + lowerLeft.height) > bottom)) {
			rows |= SOUTHWEST | SOUTHEAST;
		}
		return columns & rows;
	}

	/**
	 * A rect without width or height (a script rect made from one point, or one pressed against the map edge) overlaps
	 * nothing: it belongs to the quarters it touches, both of them when it lies on their border.
	 */
	private int quartersMet(final Rectangle bounds) {
		final int overlapped = quartersOverlapped(bounds);
		return overlapped != 0 ? overlapped
				: (touches(this.northeast.bounds, bounds) ? NORTHEAST : 0)
						| (touches(this.northwest.bounds, bounds) ? NORTHWEST : 0)
						| (touches(this.southwest.bounds, bounds) ? SOUTHWEST : 0)
						| (touches(this.southeast.bounds, bounds) ? SOUTHEAST : 0);
	}

	private static boolean isFlat(final Rectangle bounds) {
		return (bounds.width <= 0) || (bounds.height <= 0);
	}

	private static boolean touches(final Rectangle a, final Rectangle b) {
		return (a.x <= (b.x + b.width)) && ((a.x + a.width) >= b.x) && (a.y <= (b.y + b.height))
				&& ((a.y + a.height) >= b.y);
	}

	/** Whether this leaf keeps its objects although it is full, see {@link #Quadtree(Rectangle, boolean)}. */
	private boolean allCover(final Node<T> added) {
		if (!this.keepCoveringLeaves || !covers(added.bounds)) {
			return false;
		}
		if (this.coverState == COVER_UNKNOWN) {
			this.coverState = COVER_ALL;
			for (int i = 0; i < this.nodes.size; i++) {
				if (!covers(this.nodes.get(i).bounds)) {
					this.coverState = COVER_SOME_NOT;
					break;
				}
			}
		}
		return this.coverState == COVER_ALL;
	}

	/** A full leaf of covering objects is checked for each object added, so what the nodes cover is kept. */
	private void appendNode(final Node<T> node) {
		if (this.keepCoveringLeaves && (this.coverState == COVER_ALL) && !covers(node.bounds)) {
			this.coverState = COVER_SOME_NOT;
		}
		this.nodes.add(node);
		this.leafMaskValid = false;
	}

	/**
	 * A region over the whole of this node reaches all four quarters, which have room: what the overlap tests of the
	 * quarters would find.
	 */
	private boolean coversWhole(final Rectangle objectBounds) {
		return this.keepCoveringLeaves && (this.bounds.width > 0) && (this.bounds.height > 0)
				&& covers(objectBounds);
	}

	private boolean covers(final Rectangle objectBounds) {
		return (objectBounds.x <= this.bounds.x) && (objectBounds.y <= this.bounds.y)
				&& ((objectBounds.x + objectBounds.width) >= (this.bounds.x + this.bounds.width))
				&& ((objectBounds.y + objectBounds.height) >= (this.bounds.y + this.bounds.height));
	}

	private void split(final int depth) {
		final int splitDepth = depth + 1;
		if (this.quarters != null) {
			this.northeast = this.quarters[0];
			this.northwest = this.quarters[1];
			this.southwest = this.quarters[2];
			this.southeast = this.quarters[3];
		}
		else {
			makeQuarters();
		}
		this.leaf = false;
		for (int i = 0; i < this.nodes.size; i++) {
			add(this.nodes.get(i), splitDepth);
		}
		this.nodes.clear();
		this.coverState = COVER_ALL;
	}

	private void makeQuarters() {
		final float halfWidth = this.bounds.width / 2;
		final float x = this.bounds.x;
		final float xMidpoint = x + halfWidth;
		final float halfHeight = this.bounds.height / 2;
		final float y = this.bounds.y;
		final float yMidpoint = y + halfHeight;
		this.northeast = new Quadtree<>(new Rectangle(xMidpoint, yMidpoint, halfWidth, halfHeight),
				this.keepCoveringLeaves, this.masks);
		this.northwest = new Quadtree<>(new Rectangle(x, yMidpoint, halfWidth, halfHeight), this.keepCoveringLeaves, this.masks);
		this.southwest = new Quadtree<>(new Rectangle(x, y, halfWidth, halfHeight), this.keepCoveringLeaves, this.masks);
		this.southeast = new Quadtree<>(new Rectangle(xMidpoint, y, halfWidth, halfHeight), this.keepCoveringLeaves, this.masks);
	}

	private Node<T> remove(final T object, final Rectangle bounds, final boolean keepQuarters) {
		Node<T> returnValue = null;
		if (this.leaf) {
			for (int i = 0; i < this.nodes.size; i++) {
				if (this.nodes.get(i).object == object) {
					returnValue = this.nodes.removeIndex(i);
					this.leafMaskValid = false;
					if (this.coverState == COVER_SOME_NOT) {
						this.coverState = COVER_UNKNOWN;
					}
					break;
				}
			}
		}
		else {
			final int met = coversWhole(bounds) ? ALL_QUARTERS : quartersMet(bounds);
			if ((met & NORTHEAST) != 0) {
				final Node<T> removed = this.northeast.remove(object, bounds, keepQuarters);
				if (removed != null) {
					returnValue = removed;
				}
			}
			if ((met & NORTHWEST) != 0) {
				final Node<T> removed = this.northwest.remove(object, bounds, keepQuarters);
				if (removed != null) {
					returnValue = removed;
				}
			}
			if ((met & SOUTHWEST) != 0) {
				final Node<T> removed = this.southwest.remove(object, bounds, keepQuarters);
				if (removed != null) {
					returnValue = removed;
				}
			}
			if ((met & SOUTHEAST) != 0) {
				final Node<T> removed = this.southeast.remove(object, bounds, keepQuarters);
				if (removed != null) {
					returnValue = removed;
				}
			}
			mergeIfNecessary(keepQuarters);
		}
		return returnValue;
	}

	private void mergeIfNecessary(final boolean keepQuarters) {
		if (mergesWith(0)) {
			this.leaf = true;
			this.leafMaskValid = false;
			addAllUnique(this.northeast.nodes);
			addAllUnique(this.northwest.nodes);
			addAllUnique(this.southwest.nodes);
			addAllUnique(this.southeast.nodes);
			if (keepQuarters) {
				keepQuarters();
			}
			else {
				this.quarters = null;
			}
			this.northeast = this.northwest = this.southwest = this.southeast = null;
		}
	}

	@SuppressWarnings("unchecked")
	private void keepQuarters() {
		if (this.quarters == null) {
			this.quarters = new Quadtree[] { this.northeast, this.northwest, this.southwest, this.southeast };
		}
		for (final Quadtree<T> quarter : this.quarters) {
			quarter.nodes.clear();
			quarter.leafMaskValid = false;
			quarter.coverState = COVER_ALL;
			// One level is enough, or the empty nodes would pile up wherever a crowd once stood.
			quarter.quarters = null;
		}
	}

	/** Whether the quarters are leaves with so few objects, after so many more, that this becomes a leaf again. */
	private boolean mergesWith(final int more) {
		return this.northeast.leaf && this.northwest.leaf && this.southwest.leaf && this.southeast.leaf
				&& ((this.northeast.nodes.size + this.northwest.nodes.size + this.southwest.nodes.size
						+ this.southeast.nodes.size + more) <= SPLIT_THRESHOLD); // might include duplicates
	}

	private void addAllUnique(final Array<Node<T>> nodes) {
		for (int i = 0; i < nodes.size; i++) {
			final Node<T> node = nodes.get(i);
			if (!this.nodes.contains(node, true)) {
				appendNode(node);
			}
		}
	}

	private static final class Node<T> {
		private final T object;
		private final Rectangle bounds;

		public Node(final T object, final Rectangle bounds) {
			this.object = object;
			this.bounds = bounds;
		}
	}
}
