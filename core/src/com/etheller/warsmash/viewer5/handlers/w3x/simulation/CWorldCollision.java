package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToLongFunction;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.util.QuadtreeIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;

public class CWorldCollision implements SavedAddedFields {
	private static final float MINIMUM_COLLISION_SIZE = 0.001f /* THIS IS TO STOP QUADTREE FROM BUSTING */;
	private static final Rectangle tempFootprintArea = new Rectangle();
	private static final int ANY_TREE = 1;
	private static final int DEAD_TREE = 2;
	private static final int GROUND_TREE = 4;
	private static final int AIR_TREE = 8;
	private static final int SEA_TREE = 16;
	private static final int BUILDING_TREE = 32;
	private static final int DYING_TREE = 64;
	private static final boolean REACH_CHECK = Boolean.getBoolean("warsmash.collisionReachCheck");
	private final Quadtree<CUnit> deadUnitCollision;
	// Measured on 1.29: a dead unit that leaves no corpse to use (a building, a mechanical unit, a hero until it
	// dissipates) is found by the script enumerations until it is gone, but by nothing that targets or collides.
	private Quadtree<CUnit> dyingUnitCollision;
	private final Quadtree<CUnit> groundUnitCollision;
	private final Quadtree<CUnit> airUnitCollision;
	private final Quadtree<CUnit> seaUnitCollision;
	private final Quadtree<CUnit> buildingUnitCollision;
	private Quadtree.LeafMasks<CUnit> ownerMasks = newOwnerMasks();
	private final Quadtree<CUnit> anyUnitEnumerableCollision;
	private final Quadtree<CDestructable> destructablesForEnum;
	private final Quadtree<CItem> itemsForEnum;
	/** Owners from this index on share one bit, which a walk never skips. */
	public static final int MAX_OWNER_MASK_BIT = 31;
	private final float maxCollisionRadius;
	// The largest footprint (in cells) of any unit that was put in: units above MaxCollisionRadius have a square
	// clamped to it, but their footprint is not.
	private int maxRegisteredCells = 1;
	/** Counts the units put in, taken out and moved, so that what was gathered from the trees can tell it is stale. */
	@SavedTransient
	private int unitChanges;
	private final List<List<CUnit>> foundLists = new ArrayList<>();
	private int foundListDepth;
	private long cellEntries;
	/** Made when a script first searches, and again after a load; the units know in which order they came in. */
	@SavedTransient
	private CUnitCells cells;
	/** Made as those of the units are. */
	@SavedTransient
	private CWidgetCells<CItem> itemCells;
	@SavedTransient
	private CWidgetCells<CDestructable> destructableCells;
	private final EnumCollector enumCollector = new EnumCollector();
	@SavedTransient
	private PassingCollector passingCollector;
	private DirectWalker directWalker = new DirectWalker();
	private DirectWalker buildingWalker = new DirectWalker();
	private final RangeMatcher rangeMatcher = new RangeMatcher();
	private long enumStampCounter;
	private final List<Set<Object>> otherEnumSets = new ArrayList<>();
	private int otherEnumSetDepth;
	private final AnyUnitExceptTwoIntersector anyUnitExceptTwoIntersector;
	private final EachUnitOnlyOnceIntersector eachUnitOnlyOnceIntersector;
	private final ItemEnumIntersectorBoolean itemEnumIntersectorBoolean;

	public CWorldCollision(final Rectangle entireMapBounds, final float maxCollisionRadius) {
		this.deadUnitCollision = new Quadtree<>(entireMapBounds);
		this.dyingUnitCollision = new Quadtree<>(entireMapBounds);
		this.groundUnitCollision = new Quadtree<>(entireMapBounds);
		this.airUnitCollision = new Quadtree<>(entireMapBounds);
		this.seaUnitCollision = new Quadtree<>(entireMapBounds);
		this.buildingUnitCollision = new Quadtree<>(entireMapBounds);
		this.anyUnitEnumerableCollision = new Quadtree<>(entireMapBounds, false, this.ownerMasks);
		this.destructablesForEnum = new Quadtree<>(entireMapBounds);
		this.itemsForEnum = new Quadtree<>(entireMapBounds);
		this.maxCollisionRadius = maxCollisionRadius;
		this.anyUnitExceptTwoIntersector = new AnyUnitExceptTwoIntersector();
		this.eachUnitOnlyOnceIntersector = new EachUnitOnlyOnceIntersector();
		this.itemEnumIntersectorBoolean = new ItemEnumIntersectorBoolean();
	}

	private static Quadtree.LeafMasks<CUnit> newOwnerMasks() {
		return new Quadtree.LeafMasks<>(new OwnerBit());
	}

	/** A class and not a lambda: a save does not give a lambda back, and the masks would come back without it. */
	private static final class OwnerBit implements java.util.function.ToIntFunction<CUnit> {
		@Override
		public int applyAsInt(final CUnit unit) {
			return 1 << Math.min(unit.playerIndex, MAX_OWNER_MASK_BIT);
		}
	}

	/**
	 * Saved objects come back without their constructor, so what a save from before a field existed lacks is made here:
	 * the tree of the dead that leave no corpse (empty: such a save kept them elsewhere), the owner masks of the unit
	 * tree, which its nodes lost with them, and the walker.
	 */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("dyingUnitCollision")) {
			this.dyingUnitCollision = new Quadtree<>(this.deadUnitCollision.getBounds());
		}
		if (fieldNames.contains("ownerMasks")) {
			this.ownerMasks = newOwnerMasks();
			// The nodes of that save have no masks either: the field lives in Quadtree, which was added with it.
			this.anyUnitEnumerableCollision.attachMasks(this.ownerMasks);
		}
		if (fieldNames.contains("directWalker")) {
			this.directWalker = new DirectWalker();
		}
		if (fieldNames.contains("buildingWalker")) {
			this.buildingWalker = new DirectWalker();
		}
	}

	public void addUnit(final CUnit unit) {
		this.unitChanges++;
		Rectangle bounds = unit.getCollisionRectangle();
		if ((bounds != null) && (unit.placement.collisionTrees != 0)) {
			// Still registered (a hero revived from its own death trigger or from its bones): taken out first, so
			// that it is not left where it was nor kept twice.
			removeFromTrees(unit, bounds, unit.placement.collisionTrees);
			bounds = null;
		}
		maxRegisteredCells = Math.max(this.maxRegisteredCells,
				PathingGrid.getFootprintCells(unit.getUnitType().getCollisionSize()));
		if (bounds == null) {
			final float collisionSize = Math.max(MINIMUM_COLLISION_SIZE,
					Math.min(this.maxCollisionRadius, unit.getUnitType().getCollisionSize()));
			bounds = new Rectangle(unit.getX() - collisionSize, unit.getY() - collisionSize, collisionSize * 2,
					collisionSize * 2);
			unit.setCollisionRectangle(bounds);
		}
		final int trees = treesFor(unit);
		unit.placement.collisionTrees = trees;
		if ((trees & DEAD_TREE) != 0) {
			this.deadUnitCollision.add(unit, bounds);
		}
		if ((trees & DYING_TREE) != 0) {
			this.dyingUnitCollision.add(unit, bounds);
		}
		if ((trees & ANY_TREE) != 0) {
			this.anyUnitEnumerableCollision.add(unit, bounds);
		}
		if ((trees & BUILDING_TREE) != 0) {
			this.buildingUnitCollision.add(unit, bounds);
		}
		if ((trees & SEA_TREE) != 0) {
			this.seaUnitCollision.add(unit, bounds);
		}
		if ((trees & GROUND_TREE) != 0) {
			this.groundUnitCollision.add(unit, bounds);
		}
		if ((trees & AIR_TREE) != 0) {
			this.airUnitCollision.add(unit, bounds);
		}
		enterCells(unit, bounds);
	}

	private void enterCells(final CUnit unit, final Rectangle bounds) {
		unit.placement.cellEntry = ++this.cellEntries;
		if (this.cells != null) {
			this.cells.add(unit, bounds.x, bounds.y, bounds.width, bounds.height);
		}
	}

	private CUnitCells cells() {
		if (this.cells == null) {
			final Rectangle map = this.anyUnitEnumerableCollision.getBounds();
			final CUnitCells cells = new CUnitCells(map);
			final Set<CUnit> seen = Collections.newSetFromMap(new IdentityHashMap<>());
			final List<CUnit> units = new ArrayList<>();
			final Quadtree.NodeTester<CUnit> lister = (unit, unitBounds) -> {
				if (seen.add(unit)) {
					units.add(unit);
				}
				return false;
			};
			this.anyUnitEnumerableCollision.intersectNodes(map, lister);
			this.deadUnitCollision.intersectNodes(map, lister);
			this.dyingUnitCollision.intersectNodes(map, lister);
			// A save from before the entries were counted has none: its units came in as they were made.
			units.sort(Comparator.comparingLong((CUnit unit) -> unit.placement.cellEntry)
					.thenComparingInt(CUnit::getHandleId));
			for (final CUnit unit : units) {
				final Rectangle bounds = unit.getCollisionRectangle();
				cells.add(unit, bounds.x, bounds.y, bounds.width, bounds.height);
			}
			this.cells = cells;
		}
		return this.cells;
	}

	// The trees a unit goes into for what it is now. Buildings are in the building tree so that we can include them
	// when enumerating all units in a rect, but they don't really move dynamically.
	private static int treesFor(final CUnit unit) {
		if (unit.isUsableCorpse()) {
			return DEAD_TREE;
		}
		if (unit.isDead()) {
			return DYING_TREE;
		}
		if (unit.isBuilding()) {
			// Only its footprint stands in the way: one without a footprint is walked through, whatever its size.
			return ANY_TREE | BUILDING_TREE;
		}
		final MovementType movementType = unit.getMovementType();
		if (movementType == null) {
			return ANY_TREE;
		}
		switch (movementType) {
		case AMPHIBIOUS:
			return ANY_TREE | SEA_TREE | GROUND_TREE;
		case FLOAT:
			return ANY_TREE | SEA_TREE;
		case FLY:
			return ANY_TREE | AIR_TREE;
		case DISABLED:
			return ANY_TREE;
		default:
		case FOOT:
		case FOOT_NO_COLLISION:
		case HORSE:
		case HOVER:
			return ANY_TREE | GROUND_TREE;
		}
	}

	// The trees the unit was put in. A snare or a removed move ability makes its movement type DISABLED, and a
	// death makes it a corpse, without it being put in again, so what it is now does not tell. A save from before
	// this was kept has none: then what it is now, as before.
	private static int registeredTrees(final CUnit unit) {
		final int trees = unit.placement.collisionTrees;
		return trees != 0 ? trees : (treesFor(unit) | ANY_TREE);
	}

	private void removeFromTrees(final CUnit unit, final Rectangle bounds, final int trees) {
		this.unitChanges++;
		if (this.cells != null) {
			this.cells.remove(unit, bounds.x, bounds.y, bounds.width, bounds.height);
		}
		if ((trees & ANY_TREE) != 0) {
			this.anyUnitEnumerableCollision.remove(unit, bounds);
		}
		if ((trees & DEAD_TREE) != 0) {
			this.deadUnitCollision.remove(unit, bounds);
		}
		if ((trees & DYING_TREE) != 0) {
			this.dyingUnitCollision.remove(unit, bounds);
		}
		if ((trees & BUILDING_TREE) != 0) {
			this.buildingUnitCollision.remove(unit, bounds);
		}
		if ((trees & SEA_TREE) != 0) {
			this.seaUnitCollision.remove(unit, bounds);
		}
		if ((trees & GROUND_TREE) != 0) {
			this.groundUnitCollision.remove(unit, bounds);
		}
		if ((trees & AIR_TREE) != 0) {
			this.airUnitCollision.remove(unit, bounds);
		}
	}

	public void addDestructable(final CDestructable dest) {
		final Rectangle bounds = dest.getOrCreateRegisteredEnumRectangle();
		dest.cellEntry = ++this.cellEntries;
		this.destructablesForEnum.add(dest, bounds);
		if (this.destructableCells != null) {
			this.destructableCells.add(dest, bounds);
		}
	}

	public void removeDestructable(final CDestructable dest) {
		final Rectangle bounds = dest.getOrCreateRegisteredEnumRectangle();
		this.destructablesForEnum.remove(dest, bounds);
		if (this.destructableCells != null) {
			this.destructableCells.remove(dest, bounds);
		}
	}

	public void addItem(final CItem item) {
		final Rectangle bounds = item.getOrCreateRegisteredEnumRectangle();
		item.cellEntry = ++this.cellEntries;
		this.itemsForEnum.add(item, bounds);
		if (this.itemCells != null) {
			this.itemCells.add(item, bounds);
		}
	}

	public void removeItem(final CItem item) {
		final Rectangle bounds = item.getOrCreateRegisteredEnumRectangle();
		this.itemsForEnum.remove(item, bounds);
		if (this.itemCells != null) {
			this.itemCells.remove(item, bounds);
		}
	}

	public void removeUnit(final CUnit unit) {
		final Rectangle bounds = unit.getCollisionRectangle();
		if (bounds != null) {
			removeFromTrees(unit, bounds, registeredTrees(unit));
		}
		unit.placement.collisionTrees = 0;
		unit.setCollisionRectangle(null);
	}

	public static boolean isInDeadTrees(final CUnit unit) {
		return (unit.placement.collisionTrees & (DEAD_TREE | DYING_TREE)) != 0;
	}

	public void enumUnitsInRect(final Rectangle rect, final CUnitEnumFunction callback) {
		enumSnapshot(rect, callback, true, false);
	}

	/**
	 * The units {@link #enumUnitsInRect} calls for, in the same order, called while the tree is walked instead of after a
	 * list is made, which saves the copy of every unit found. Leaves whose units all belong to the owners in
	 * skipOwners (bit n for owner n, below {@link #MAX_OWNER_MASK_BIT}) are left out: for a callback that rejects
	 * those units anyway, a crowd of them costs nothing. The callback must read the world and change nothing, and must
	 * start no enumeration of its own; one that does falls back to the snapshot walk.
	 */
	public void enumUnitsInRectReadOnly(final Rectangle rect, final CUnitEnumFunction callback, final int skipOwners) {
		if (this.directWalker.callback != null) {
			enumSnapshot(rect, callback, true, false);
			return;
		}
		final DirectWalker walker = this.directWalker;
		walker.stamp = ++this.enumStampCounter;
		walker.callback = callback;
		try {
			this.anyUnitEnumerableCollision.intersectSkipping(rect, walker,
					skipOwners & ~(1 << MAX_OWNER_MASK_BIT));
		}
		finally {
			walker.callback = null;
		}
	}

	/**
	 * The buildings (living or dead) touching the rect, each once; the callback must read the world and change
	 * nothing. Buildings are few, so a wide rect costs next to nothing.
	 */
	public void enumBuildingsInRectReadOnly(final Rectangle rect, final CUnitEnumFunction callback) {
		final DirectWalker walker = this.buildingWalker;
		if (walker.callback != null) {
			enumSnapshot(rect, callback, true, false);
			return;
		}
		walker.stamp = ++this.enumStampCounter;
		walker.callback = callback;
		try {
			this.buildingUnitCollision.intersect(rect, walker);
		}
		finally {
			walker.callback = null;
		}
	}

	/** Half the side a unit is found by at the most, whatever its collision size. */
	float getMaxCollisionRadius() {
		return this.maxCollisionRadius;
	}

	/** A unit changed owner while in the world. */
	public void ownerChanged() {
		this.ownerMasks.invalidate();
	}

	public void enumCorpsesInRect(final Rectangle rect, final CUnitEnumFunction callback) {
		enumSnapshot(rect, callback, false, true);
	}

	/** What the script enumerations find: the living, the corpses and the dead not removed yet. */
	public void enumUnitsOrCorpsesInRect(final Rectangle rect, final CUnitEnumFunction callback) {
		final List<CUnit> found = beginFoundList();
		try {
			cells().collect(rect, ++this.enumStampCounter, found);
			callEach(found, callback);
		}
		finally {
			endFoundList(found);
		}
	}

	/** An empty list to keep units in for a moment, given back with {@link #endFoundList}, the last one taken first. */
	List<CUnit> beginFoundList() {
		if (this.foundListDepth == this.foundLists.size()) {
			this.foundLists.add(new ArrayList<>());
		}
		final List<CUnit> found = this.foundLists.get(this.foundListDepth++);
		found.clear();
		return found;
	}

	void endFoundList(final List<CUnit> found) {
		found.clear();
		this.foundListDepth--;
	}

	private static void callEach(final List<CUnit> found, final CUnitEnumFunction callback) {
		for (int i = 0, size = found.size(); i < size; i++) {
			final CUnit unit = found.get(i);
			// RemoveUnit hides the unit and takes it out of the collision at once.
			if ((unit.getCollisionRectangle() != null) && (unit.isHidden() || unit.isUnenumerable())) {
				continue;
			}
			if (callback.call(unit)) {
				return;
			}
		}
	}

	/**
	 * Found first, called after: a callback that removes a unit (RemoveUnit in a filter) would otherwise shift the
	 * leaf under the walk and skip the next one. As in 1.29 a unit removed meanwhile is still visited; one that is
	 * hidden meanwhile is not. A callback can start another enumeration, so each nesting depth gets its own list.
	 * The walk itself calls no script or callback, so one collector with a fresh stamp serves every enumeration: a
	 * unit carries the stamp of the last walk that met it, which replaces a set that had to be emptied each time.
	 */
	private void enumSnapshot(final Rectangle rect, final CUnitEnumFunction callback, final boolean units,
			final boolean corpses) {
		final List<CUnit> found = beginFoundList();
		try {
			final EnumCollector collector = this.enumCollector;
			collector.stamp = ++this.enumStampCounter;
			collector.found = found;
			if (units) {
				this.anyUnitEnumerableCollision.intersect(rect, collector);
			}
			if (corpses) {
				this.deadUnitCollision.intersect(rect, collector);
			}
			collector.found = null;
			callEach(found, callback);
		}
		finally {
			endFoundList(found);
		}
	}

	/** Adds the units {@link #enumUnitsInRectReadOnly} would call for to the list, in the same order. */
	void collectUnitsInRect(final Rectangle rect, final int skipOwners, final List<CUnit> found) {
		final EnumCollector collector = this.enumCollector;
		collector.stamp = ++this.enumStampCounter;
		collector.found = found;
		this.anyUnitEnumerableCollision.intersectSkipping(rect, collector, skipOwners & ~(1 << MAX_OWNER_MASK_BIT));
		collector.found = null;
	}

	private static final class DirectWalker implements QuadtreeIntersector<CUnit> {
		private long stamp;
		private CUnitEnumFunction callback;

		@Override
		public boolean onIntersect(final CUnit unit) {
			if (unit.isHidden() || unit.isUnenumerable() || (unit.enumStamp == this.stamp)) {
				return false;
			}
			unit.enumStamp = this.stamp;
			return this.callback.call(unit);
		}
	}

	private static final class EnumCollector implements QuadtreeIntersector<CUnit> {
		private long stamp;
		private List<CUnit> found;

		@Override
		public boolean onIntersect(final CUnit unit) {
			if (unit.isHidden() || unit.isUnenumerable() || (unit.enumStamp == this.stamp)) {
				return false;
			}
			unit.enumStamp = this.stamp;
			this.found.add(unit);
			return false;
		}
	}

	public void enumCorpsesInRange(final float x, final float y, final float radius, final CUnitEnumFunction callback) {
		enumCorpsesInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.canReach(x, y, radius)) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public void enumUnitsInRange(final float x, final float y, final float radius, final CUnitEnumFunction callback) {
		enumUnitsInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.canReach(x, y, radius)) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	/** A test for {@link CWorldCollision#anyUnitInRange}: cheap and exact parts, both without side effects. */
	public interface UnitMatcher {
		/** May reject a unit before its position is looked at; never rejects one that {@link #exact} would accept. */
		boolean quick(CUnit unit);

		boolean exact(CUnit unit);
	}

	/**
	 * Whether {@code enumUnitsInRange} would meet a unit the matcher accepts, without building the list of units. The
	 * matcher must change nothing, as then the order of the walk does not matter either.
	 */
	public boolean anyUnitInRange(final float x, final float y, final float radius, final UnitMatcher matcher) {
		final RangeMatcher range = this.rangeMatcher;
		range.rect.set(x - radius, y - radius, radius * 2, radius * 2);
		range.x = x;
		range.y = y;
		range.radius = radius;
		range.matcher = matcher;
		try {
			return this.anyUnitEnumerableCollision.intersectNodes(range.rect, range);
		}
		finally {
			range.matcher = null;
		}
	}

	/**
	 * Lists, with the bounds the walk tests them by, the units the matcher accepts whose bounds reach into the
	 * rectangle: every unit {@link #anyUnitInRange} would accept for a range whose square lies in it, so that many
	 * ranges are then tested against one short list with {@link #inRange} instead of a walk each. A unit can be listed
	 * more than once. The matcher must change nothing, and the world must not change before the list is used.
	 */
	public void collectUnits(final Rectangle rect, final UnitMatcher matcher, final List<CUnit> units,
			final List<Rectangle> bounds) {
		this.anyUnitEnumerableCollision.intersectNodes(rect, (unit, unitBounds) -> {
			if (matcher.quick(unit) && unitBounds.overlaps(rect) && !unit.isHidden() && !unit.isUnenumerable()
					&& matcher.exact(unit)) {
				units.add(unit);
				bounds.add(unitBounds);
			}
			return false;
		});
	}

	/**
	 * The test of {@link #anyUnitInRange} for one unit listed by {@link #collectUnits}, with its listed bounds; rect is
	 * the caller's scratch rectangle.
	 */
	public static boolean inRange(final CUnit unit, final Rectangle unitBounds, final float x, final float y,
			final float radius, final Rectangle rect) {
		rect.set(x - radius, y - radius, radius * 2, radius * 2);
		return unitBounds.overlaps(rect) && unit.canReach(x, y, radius);
	}

	private static final class RangeMatcher implements Quadtree.NodeTester<CUnit> {
		private final Rectangle rect = new Rectangle();
		private float x;
		private float y;
		private float radius;
		private UnitMatcher matcher;

		@Override
		public boolean test(final CUnit unit, final Rectangle bounds) {
			return this.matcher.quick(unit) && bounds.overlaps(this.rect) && !unit.isHidden()
					&& !unit.isUnenumerable() && unit.canReach(this.x, this.y, this.radius)
					&& this.matcher.exact(unit);
		}
	}

	public void enumUnitsOrCorpsesInRange(final float x, final float y, final float radius, final CUnitEnumFunction callback) {
		enumUnitsOrCorpsesInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.canReach(x, y, radius)) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public void enumBuildingsAtPoint(final float x, final float y, final QuadtreeIntersector<CUnit> callback) {
		this.buildingUnitCollision.intersect(x, y, callback);
	}

	// The quadtree keeps an object in every leaf its bounds touch, so a rect across leaf edges meets it more than
	// once; the set lets each callback see it once. Lambdas, not the shared intersectors, so that a callback can
	// start another enumeration.
	public void enumItemsInRect(final Rectangle rect, final CItemEnumFunction callback) {
		// Found first, called after: a callback that removes its item (RemoveItem on each picked item) would
		// otherwise shift the leaf under the walk and skip the next item.
		final List<CItem> found = new ArrayList<>();
		final Set<Object> seen = acquireOtherEnumSet();
		try {
			this.itemsForEnum.intersect(rect, (item) -> {
				if (isFoundOnGround(item) && seen.add(item)) {
					found.add(item);
				}
				return false;
			});
		}
		finally {
			this.otherEnumSetDepth--;
		}
		callForItems(found, callback);
	}

	/**
	 * As a script searches: by the cells units are searched by ({@link CUnitCells}), row by row from the south, in a row
	 * from the west, and in a cell the one that came into it last first.
	 */
	public void enumItemsByCells(final Rectangle rect, final CItemEnumFunction callback) {
		if (this.itemCells == null) {
			this.itemCells = cellsOf(this.itemsForEnum, item -> item.cellEntry, CItem::getOrCreateRegisteredEnumRectangle);
		}
		final List<CItem> found = new ArrayList<>();
		this.itemCells.collect(rect,
				item -> isFoundOnGround(item) && item.getOrCreateRegisteredEnumRectangle().overlaps(rect), found);
		callForItems(found, callback);
	}

	// Measured on 1.29: an item a script hid still counts; only held ones do not.
	private static boolean isFoundOnGround(final CItem item) {
		return item.getContainedInventory() == null;
	}

	private static void callForItems(final List<CItem> found, final CItemEnumFunction callback) {
		for (final CItem item : found) {
			// One that an earlier callback removed or gave to a unit is no longer on the ground.
			if (isFoundOnGround(item) && !item.isRemoved() && callback.call(item)) {
				return;
			}
		}
	}

	private static <W extends CWidget> CWidgetCells<W> cellsOf(final Quadtree<W> tree,
			final ToLongFunction<W> cellEntry, final Function<W, Rectangle> boundsOf) {
		final Rectangle map = tree.getBounds();
		final CWidgetCells<W> cells = new CWidgetCells<>(map, cellEntry);
		final Set<W> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		// one of no size may stand on the very edge
		tree.intersect(new Rectangle(map.x - 1, map.y - 1, map.width + 2, map.height + 2), (widget) -> {
			if (seen.add(widget)) {
				cells.add(widget, boundsOf.apply(widget));
			}
			return false;
		});
		return cells;
	}

	public void enumDestructablesInRect(final Rectangle rect, final CDestructableEnumFunction callback) {
		// The ones in the rect are taken first: a callback that makes new destructables there (a script that
		// swaps every tree for another) must not meet them in the same enumeration.
		final List<CDestructable> found = new ArrayList<>();
		final Set<Object> seen = acquireOtherEnumSet();
		try {
			this.destructablesForEnum.intersect(rect, (dest) -> {
				if (seen.add(dest)) {
					found.add(dest);
				}
				return false;
			});
		}
		finally {
			this.otherEnumSetDepth--;
		}
		callForDestructables(found, callback);
	}

	/** As a script searches, see {@link #enumItemsByCells}. */
	public void enumDestructablesByCells(final Rectangle rect, final CDestructableEnumFunction callback) {
		if (this.destructableCells == null) {
			this.destructableCells = cellsOf(this.destructablesForEnum, dest -> dest.cellEntry,
					CDestructable::getOrCreateRegisteredEnumRectangle);
		}
		final List<CDestructable> found = new ArrayList<>();
		this.destructableCells.collect(rect, dest -> dest.getOrCreateRegisteredEnumRectangle().overlaps(rect), found);
		callForDestructables(found, callback);
	}

	private static void callForDestructables(final List<CDestructable> found,
			final CDestructableEnumFunction callback) {
		for (final CDestructable dest : found) {
			// One a callback removed before its turn is not visited (measured).
			if (dest.isRemovedFromGame() || dest.isRemovalQueued()) {
				continue;
			}
			if (callback.call(dest)) {
				return;
			}
		}
	}

	private Set<Object> acquireOtherEnumSet() {
		if (this.otherEnumSetDepth == this.otherEnumSets.size()) {
			this.otherEnumSets.add(Collections.newSetFromMap(new IdentityHashMap<>()));
		}
		final Set<Object> set = this.otherEnumSets.get(this.otherEnumSetDepth++);
		set.clear();
		return set;
	}

	public void enumDestructablesInRange(final float x, final float y, final float radius,
			final CDestructableEnumFunction callback) {
		enumDestructablesInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), (enumUnit) -> {
			if (enumUnit.distance(x, y) <= radius) {
				return callback.call(enumUnit);
			}
			return false;
		});
	}

	public boolean intersectsAnythingOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final MovementType movementType, final boolean forConstruction) {
		return this.intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, null, movementType,
				forConstruction);
	}

	public boolean intersectsAnythingOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final CUnit sourceSecondUnitToIgnore, final MovementType movementType, final boolean forConstruction) {
		return intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, sourceSecondUnitToIgnore,
				movementType, forConstruction, null, -1);
	}

	/** As intersectsAnythingOtherThan, but units walking at gameTurnTick do not count. */
	public boolean intersectsStandingUnitOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final CUnit sourceSecondUnitToIgnore, final MovementType movementType, final int gameTurnTick) {
		this.anyUnitExceptTwoIntersector.walkingTick = gameTurnTick;
		try {
			return intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, sourceSecondUnitToIgnore,
					movementType, false);
		}
		finally {
			this.anyUnitExceptTwoIntersector.walkingTick = NOT_A_TICK;
		}
	}

	/**
	 * As intersectsAnythingOtherThan for a flyer stepping away from the place it holds now (fromRectangle): the air units
	 * it already overlaps there do not block it. Flyers created on one spot overlap each other, and every step of each
	 * of them would otherwise stay blocked by the others, so none of them could ever fly off. A tick other than
	 * NOT_A_TICK skips the units walking at that tick, as intersectsStandingUnitOtherThan does.
	 */
	public boolean intersectsAirUnitOtherThan(final Rectangle newPossibleRectangle, final Rectangle fromRectangle,
			final CUnit sourceUnitToIgnore, final int gameTurnTick) {
		this.anyUnitExceptTwoIntersector.walkingTick = gameTurnTick;
		this.anyUnitExceptTwoIntersector.overlappedAt = fromRectangle;
		try {
			return intersectsAnythingOtherThan(newPossibleRectangle, sourceUnitToIgnore, null, MovementType.FLY, false);
		}
		finally {
			this.anyUnitExceptTwoIntersector.walkingTick = NOT_A_TICK;
			this.anyUnitExceptTwoIntersector.overlappedAt = null;
		}
	}

	// Units the player ignoredControllerIndex controls (its own and those of players sharing control with it) are
	// skipped: they step aside for a building that player places.
	public boolean intersectsAnythingOtherThan(final Rectangle newPossibleRectangle, final CUnit sourceUnitToIgnore,
			final CUnit sourceSecondUnitToIgnore, final MovementType movementType, final boolean forConstruction,
			final CSimulation simulation, final int ignoredControllerIndex) {
		this.anyUnitExceptTwoIntersector.ignoreControlledBy(simulation, ignoredControllerIndex);
		if (movementType != null) {
			switch (movementType) {
			case AMPHIBIOUS:
				if (this.seaUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction))) {
					return true;
				}
				if (this.groundUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction))) {
					return true;
				}
				return false;
			case FLOAT:
				return this.seaUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction));
			case FLY:
				return this.airUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction));
			case FOOT_NO_COLLISION:
				return this.itemsForEnum.intersect(newPossibleRectangle, this.itemEnumIntersectorBoolean);
			case DISABLED:
				return false;
			default:
			case FOOT:
			case HORSE:
			case HOVER:
				return this.groundUnitCollision.intersect(newPossibleRectangle, this.anyUnitExceptTwoIntersector
						.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, forConstruction));
			}
		}
		return false;
	}

	boolean intersectsGroundOrSeaUnit(final Rectangle area, final QuadtreeIntersector<CUnit> intersector) {
		return this.groundUnitCollision.intersect(area, intersector) || this.seaUnitCollision.intersect(area, intersector);
	}

	boolean intersectsAirUnit(final Rectangle area, final QuadtreeIntersector<CUnit> intersector) {
		return this.airUnitCollision.intersect(area, intersector);
	}

	boolean intersectsEnumeratedUnit(final Rectangle area, final QuadtreeIntersector<CUnit> intersector) {
		return this.anyUnitEnumerableCollision.intersect(area, intersector);
	}

	/** A unit that had no movement when it was put in (a ward): it is found by enumeration only, not by collision. */
	static boolean isOnlyEnumerated(final CUnit unit) {
		return unit.placement.collisionTrees == ANY_TREE;
	}

	/** Whether a unit of its state keeps a structure off the ground it stands on. */
	static boolean isKeepingStructuresOff(final CUnit unit) {
		return !unit.isHidden() && !unit.isUnenumerable()
				&& (!MovementType.FOOT_NO_COLLISION.equals(unit.getMovementType()) || unit.isPathingDisabled())
				&& !unit.isNoBuildingCollision();
	}

	/**
	 * Whether a ground unit of the given footprint (PathingGrid.getFootprintCells) at x, y shares a pathing cell with the
	 * footprint of another ground unit. Measured: this, not the overlap of collision squares, is what keeps a unit from
	 * being put next to another one, so two Footmen need two cells between their positions and a Knight a Footman
	 * has on its high side one more than on its low side.
	 */
	public boolean intersectsFootprintOtherThan(final PathingGrid pathingGrid, final float x, final float y,
			final int footprintCells, final CUnit sourceUnitToIgnore, final MovementType movementType) {
		return intersectsFootprintOtherThan(pathingGrid, x, y, footprintCells, sourceUnitToIgnore, null, movementType,
				NOT_A_TICK);
	}

	/**
	 * As intersectsFootprintOtherThan for a unit that steps away from a place it holds now. A unit that was shown or put
	 * where this one already stands does not block a step that brings it onto no more of that unit's cells or further
	 * away from it; otherwise neither could ever walk off. PathingGrid.isPathableFrom does the same for the ground.
	 */
	public boolean intersectsFootprintFrom(final PathingGrid pathingGrid, final float fromX, final float fromY,
			final float x, final float y, final int footprintCells, final CUnit sourceUnitToIgnore,
			final MovementType movementType) {
		final AnyUnitExceptTwoIntersector intersector = this.anyUnitExceptTwoIntersector;
		intersector.stepsFrom = true;
		intersector.fromX = fromX;
		intersector.fromY = fromY;
		intersector.toX = x;
		intersector.toY = y;
		intersector.fromFootprintX = pathingGrid.getFootprintCellX(fromX, footprintCells);
		intersector.fromFootprintY = pathingGrid.getFootprintCellY(fromY, footprintCells);
		try {
			return intersectsFootprintOtherThan(pathingGrid, x, y, footprintCells, sourceUnitToIgnore, movementType);
		}
		finally {
			intersector.stepsFrom = false;
		}
	}

	/** The unit that made the last intersectsFootprintOtherThan call true, null when it was false. */
	public CUnit getFootprintBlocker() {
		return this.anyUnitExceptTwoIntersector.footprintHit;
	}

	/** As above, but units walking at gameTurnTick do not count. */
	public boolean intersectsFootprintOtherThan(final PathingGrid pathingGrid, final float x, final float y,
			final int footprintCells, final CUnit sourceUnitToIgnore, final CUnit sourceSecondUnitToIgnore,
			final MovementType movementType, final int gameTurnTick) {
		final int firstX = pathingGrid.getFootprintCellX(x, footprintCells);
		final int firstY = pathingGrid.getFootprintCellY(y, footprintCells);
		final float reach = footprintReach(footprintCells);
		this.anyUnitExceptTwoIntersector.footprintHit = null;
		final Rectangle area = tempFootprintArea;
		area.set(x - reach, y - reach, reach * 2, reach * 2);
		final AnyUnitExceptTwoIntersector intersector = this.anyUnitExceptTwoIntersector;
		intersector.ignoreControlledBy(null, -1);
		intersector.reset(sourceUnitToIgnore, sourceSecondUnitToIgnore, false);
		intersector.footprint(pathingGrid, firstX, firstY, footprintCells);
		intersector.walkingTick = gameTurnTick;
		try {
			final boolean amphibious = movementType == MovementType.AMPHIBIOUS;
			if (REACH_CHECK) {
				checkFootprintReach(pathingGrid, x, y, footprintCells, intersector, area, amphibious);
			}
			if (amphibious) {
				return this.seaUnitCollision.intersectLooking(area, intersector)
						|| this.groundUnitCollision.intersectLooking(area, intersector);
			}
			return this.groundUnitCollision.intersectLooking(area, intersector);
		}
		finally {
			intersector.walkingTick = NOT_A_TICK;
			intersector.footprint(null, 0, 0, 0);
		}
	}

	/**
	 * Whether the tests that leave out walking units also leave out the ones on their way that others hold up just now.
	 */
	public void leaveOutHeldUpUnits(final boolean leaveOut) {
		this.anyUnitExceptTwoIntersector.leavesOutHeldUp = leaveOut;
		this.anyUnitExceptTwoIntersector.metHeldUp = false;
	}

	/** Whether a unit that is held up on its way counted in one of those tests since leaveOutHeldUpUnits. */
	public boolean hasMetHeldUpUnit() {
		return this.anyUnitExceptTwoIntersector.metHeldUp;
	}

	public int getUnitChanges() {
		return this.unitChanges;
	}

	/** The reach intersectsFootprintOtherThan looks as far as around a point for a footprint of that many cells. */
	public float footprintCandidateReach(final int footprintCells) {
		return footprintReach(footprintCells);
	}

	/**
	 * Adds the units whose square overlaps the area and that count for a footprint test at all (all but the ones the
	 * caller leaves out itself and the footprint comparison): what intersectsFootprintOtherThan goes through. The
	 * mover is among them, but is not a held up unit it has met.
	 */
	public void collectFootprintCandidates(final Rectangle area, final boolean amphibious, final int gameTurnTick,
			final CUnit mover, final List<CUnit> out) {
		final AnyUnitExceptTwoIntersector intersector = this.anyUnitExceptTwoIntersector;
		final boolean metBefore = intersector.metHeldUp;
		final int first = out.size();
		intersector.ignoreControlledBy(null, -1);
		intersector.reset(null, null, false);
		intersector.footprint(null, 0, 0, 0);
		intersector.walkingTick = gameTurnTick;
		try {
			collectPassing(area, intersector, amphibious, out);
		}
		finally {
			intersector.walkingTick = NOT_A_TICK;
		}
		if (!metBefore && intersector.metHeldUp) {
			intersector.metHeldUp = false;
			for (int i = first; i < out.size(); i++) {
				if ((out.get(i) != mover) && CBehaviorMove.isUnderWay(out.get(i))) {
					intersector.metHeldUp = true;
					break;
				}
			}
		}
	}

	/**
	 * Half the side of the square that holds every unit whose footprint can share a cell with one of footprintCells.
	 * A unit of c cells stands within 32 * (f / 2 + c / 2 + 1) of the point, and its collision square reaches c * 16 -
	 * 16 (all of MaxCollisionRadius for a bigger one) of that; a cell more for the rounding of the odd sizes.
	 */
	private float footprintReach(final int footprintCells) {
		final float extra = Math.max(0f, (16f * this.maxRegisteredCells) - 16f - this.maxCollisionRadius);
		return Math.min((16f * footprintCells) + 64f + extra, fullFootprintReach(footprintCells));
	}

	private float fullFootprintReach(final int footprintCells) {
		return 32f * (footprintCells + PathingGrid.getFootprintCells(this.maxCollisionRadius) + 1);
	}

	// Looks for what the square of footprintReach would miss: every unit that passes the footprint test in the square
	// of the full reach has to pass it in the small one too.
	private void checkFootprintReach(final PathingGrid pathingGrid, final float x, final float y,
			final int footprintCells, final AnyUnitExceptTwoIntersector intersector, final Rectangle smallArea,
			final boolean amphibious) {
		final float fullReach = fullFootprintReach(footprintCells);
		final Rectangle fullArea = new Rectangle(x - fullReach, y - fullReach, fullReach * 2, fullReach * 2);
		final List<CUnit> inFull = new ArrayList<>();
		final List<CUnit> inSmall = new ArrayList<>();
		collectPassing(fullArea, intersector, amphibious, inFull);
		collectPassing(smallArea, intersector, amphibious, inSmall);
		if (!new HashSet<>(inSmall).containsAll(inFull)) {
			inFull.removeAll(inSmall);
			throw new IllegalStateException("collision reach missed " + inFull.size() + " unit(s) at " + x + ", " + y
					+ " footprint " + footprintCells + " reach " + smallArea.width / 2 + ": " + inFull.get(0).getUnitType()
							.getCollisionSize() + " at " + inFull.get(0).getX() + ", " + inFull.get(0).getY());
		}
	}

	private void collectPassing(final Rectangle area, final AnyUnitExceptTwoIntersector intersector,
			final boolean amphibious, final List<CUnit> out) {
		if (this.passingCollector == null) {
			this.passingCollector = new PassingCollector();
		}
		final PassingCollector collector = this.passingCollector;
		collector.intersector = intersector;
		collector.found = out;
		if (amphibious) {
			this.seaUnitCollision.intersect(area, collector);
		}
		this.groundUnitCollision.intersect(area, collector);
		collector.found = null;
	}

	private static final class PassingCollector implements QuadtreeIntersector<CUnit> {
		private AnyUnitExceptTwoIntersector intersector;
		private List<CUnit> found;

		@Override
		public boolean onIntersect(final CUnit unit) {
			if (this.intersector.onIntersect(unit)) {
				this.found.add(unit);
			}
			return false;
		}
	}

	public void translate(final CUnit unit, final float xShift, final float yShift) {
		this.unitChanges++;
		final Rectangle bounds = unit.getCollisionRectangle();
		if (bounds != null) {
			// Also the trees it belongs in now: one put in while it could not move goes into the ground tree once it
			// moves again. A dead one stays where it was put.
			final int trees = unit.isDead() ? registeredTrees(unit) : unit.placement.collisionTrees | treesFor(unit);
			unit.placement.collisionTrees = trees;
			final float oldX = bounds.x;
			final float oldY = bounds.y;
			if ((trees & DEAD_TREE) != 0) {
				translateIn(this.deadUnitCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if ((trees & DYING_TREE) != 0) {
				translateIn(this.dyingUnitCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if ((trees & ANY_TREE) != 0) {
				translateIn(this.anyUnitEnumerableCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if ((trees & BUILDING_TREE) != 0) {
				translateIn(this.buildingUnitCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if ((trees & SEA_TREE) != 0) {
				translateIn(this.seaUnitCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if ((trees & GROUND_TREE) != 0) {
				translateIn(this.groundUnitCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if ((trees & AIR_TREE) != 0) {
				translateIn(this.airUnitCollision, unit, bounds, oldX, oldY, xShift, yShift);
			}
			if (CUnitCells.cellsDiffer(this.anyUnitEnumerableCollision.getBounds(), oldX, oldY, bounds.x, bounds.y,
					bounds.width, bounds.height)) {
				unit.placement.cellEntry = ++this.cellEntries;
				if (this.cells != null) {
					this.cells.move(unit, oldX, oldY, bounds.x, bounds.y, bounds.width, bounds.height);
				}
			}
		} // else probably moving a dead unit that isn't corpse yet
	}

	// The trees share one rectangle: each finds the unit under where it was.
	private static void translateIn(final Quadtree<CUnit> tree, final CUnit unit, final Rectangle bounds,
			final float oldX, final float oldY, final float xShift, final float yShift) {
		bounds.x = oldX;
		bounds.y = oldY;
		tree.translateUnwalked(unit, bounds, xShift, yShift);
	}

	public void translate(final CItem item, final float xShift, final float yShift) {
		final Rectangle bounds = item.getOrCreateRegisteredEnumRectangle();
		if (!item.isDead()) {
			final Rectangle map = this.itemsForEnum.getBounds();
			final float oldX = bounds.x + (bounds.width / 2);
			final float oldY = bounds.y + (bounds.height / 2);
			if (CUnitCells.cellOf(map, oldX, oldY) != CUnitCells.cellOf(map, oldX + xShift, oldY + yShift)) {
				item.cellEntry = ++this.cellEntries;
			}
			if (this.itemCells != null) {
				this.itemCells.remove(item, bounds);
			}
			this.itemsForEnum.translate(item, bounds, xShift, yShift);
			if (this.itemCells != null) {
				this.itemCells.add(item, bounds);
			}
		}
	}

	private static final int NOT_A_TICK = Integer.MIN_VALUE;

	private static final class AnyUnitExceptTwoIntersector implements QuadtreeIntersector<CUnit> {
		private CUnit firstUnit;
		private CUnit secondUnit;
		private boolean forConstruction;

		private CSimulation simulation;
		private int ignoredControllerIndex = -1;
		private int walkingTick = NOT_A_TICK;
		private boolean leavesOutHeldUp;
		private boolean metHeldUp;
		private Rectangle overlappedAt;
		private PathingGrid footprintGrid;
		private int footprintX;
		private int footprintY;
		private int footprintCells;
		private CUnit footprintHit;
		@SavedTransient
		private boolean stepsFrom;
		@SavedTransient
		private float fromX;
		@SavedTransient
		private float fromY;
		@SavedTransient
		private float toX;
		@SavedTransient
		private float toY;
		@SavedTransient
		private int fromFootprintX;
		@SavedTransient
		private int fromFootprintY;

		public void footprint(final PathingGrid pathingGrid, final int firstX, final int firstY, final int cells) {
			this.footprintGrid = pathingGrid;
			this.footprintX = firstX;
			this.footprintY = firstY;
			this.footprintCells = cells;
		}

		public AnyUnitExceptTwoIntersector reset(final CUnit firstUnit, final CUnit secondUnit,
				final boolean forConstruction) {
			this.firstUnit = firstUnit;
			this.secondUnit = secondUnit;
			this.forConstruction = forConstruction;
			return this;
		}

		public void ignoreControlledBy(final CSimulation simulation, final int ignoredControllerIndex) {
			this.simulation = simulation;
			this.ignoredControllerIndex = simulation == null ? -1 : ignoredControllerIndex;
		}

		@Override
		public boolean onIntersect(final CUnit intersectingObject) {
			// A unit with its pathing turned off walks through others, but they still go round it (1.29).
			if (intersectingObject.isHidden() || intersectingObject.isUnenumerable()
					|| (MovementType.FOOT_NO_COLLISION.equals(intersectingObject.getMovementType())
							&& !intersectingObject.isPathingDisabled())
					|| (this.forConstruction && intersectingObject.isNoBuildingCollision())
					|| (!this.forConstruction && intersectingObject.isNoUnitCollision())) {
				return false;
			}
			if (this.walkingTick != NOT_A_TICK) {
				if (intersectingObject.isWalking(this.walkingTick)) {
					return false;
				}
				if (CBehaviorMove.isUnderWay(intersectingObject)) {
					if (this.leavesOutHeldUp) {
						return false;
					}
					if ((intersectingObject != this.firstUnit) && (intersectingObject != this.secondUnit)) {
						this.metHeldUp = true;
					}
				}
			}
			if (this.ignoredControllerIndex >= 0) {
				final int ownerIndex = intersectingObject.getPlayerIndex();
				if ((ownerIndex == this.ignoredControllerIndex) || this.simulation.getPlayer(ownerIndex)
						.hasAlliance(this.ignoredControllerIndex, CAllianceType.SHARED_CONTROL)) {
					return false;
				}
			}
			if ((intersectingObject == this.firstUnit) || (intersectingObject == this.secondUnit)) {
				return false;
			}
			if ((this.overlappedAt != null) && (intersectingObject.getCollisionRectangle() != null)
					&& intersectingObject.getCollisionRectangle().overlaps(this.overlappedAt)) {
				return false;
			}
			if (this.footprintGrid == null) {
				return true;
			}
			final float collisionSize = intersectingObject.getUnitType().getCollisionSize();
			if (collisionSize <= 0f) {
				return false;
			}
			final int cells = PathingGrid.getFootprintCells(collisionSize);
			final int otherX = this.footprintGrid.getFootprintCellX(intersectingObject.getX(), cells);
			final int otherY = this.footprintGrid.getFootprintCellY(intersectingObject.getY(), cells);
			final boolean shares = (otherX < (this.footprintX + this.footprintCells)) && (this.footprintX < (otherX + cells))
					&& (otherY < (this.footprintY + this.footprintCells)) && (this.footprintY < (otherY + cells));
			if (shares && this.stepsFrom && (sharesNoMoreThanBefore(otherX, otherY, cells)
					|| walksOff(intersectingObject, otherX, otherY, cells))) {
				return false;
			}
			if (shares) {
				this.footprintHit = intersectingObject;
			}
			return shares;
		}

		/** The unit already shares cells with the other one and comes no nearer to it. */
		private boolean walksOff(final CUnit other, final int otherX, final int otherY, final int cells) {
			if ((otherX >= (this.fromFootprintX + this.footprintCells)) || (this.fromFootprintX >= (otherX + cells))
					|| (otherY >= (this.fromFootprintY + this.footprintCells)) || (this.fromFootprintY >= (otherY + cells))) {
				return false;
			}
			final float beforeX = this.fromX - other.getX();
			final float beforeY = this.fromY - other.getY();
			final float afterX = this.toX - other.getX();
			final float afterY = this.toY - other.getY();
			return ((afterX * afterX) + (afterY * afterY)) >= ((beforeX * beforeX) + (beforeY * beforeY));
		}

		private boolean sharesNoMoreThanBefore(final int otherX, final int otherY, final int cells) {
			return (Math.max(otherX, this.footprintX) >= this.fromFootprintX)
					&& (Math.max(otherY, this.footprintY) >= this.fromFootprintY)
					&& (Math.min(otherX + cells, this.footprintX + this.footprintCells) <= (this.fromFootprintX
							+ this.footprintCells))
					&& (Math.min(otherY + cells, this.footprintY + this.footprintCells) <= (this.fromFootprintY
							+ this.footprintCells));
		}
	}

	private static final class EachUnitOnlyOnceIntersector implements QuadtreeIntersector<CUnit> {
		private CUnitEnumFunction consumerDelegate;
		private final Set<CUnit> intersectedUnits = new HashSet<>();
		private boolean done;

		public EachUnitOnlyOnceIntersector reset(final CUnitEnumFunction consumerDelegate) {
			this.consumerDelegate = consumerDelegate;
			this.intersectedUnits.clear();
			this.done = false;
			return this;
		}

		@Override
		public boolean onIntersect(final CUnit intersectingObject) {
			if (intersectingObject.isHidden() || intersectingObject.isUnenumerable()) {
				return false;
			}
			if (this.done) {
				// This check is because we may use the intersector for multiple intersect
				// calls, see "enumUnitsInRect" and how it uses this intersector first on the
				// ground unit layer, then the flying unit layer, without recycling
				return true;
			}
			if (this.intersectedUnits.add(intersectingObject)) {
				this.done = this.consumerDelegate.call(intersectingObject);
				return this.done;
			}
			return false;
		}
	}

	private static final class ItemEnumIntersectorBoolean implements QuadtreeIntersector<CItem> {

		@Override
		public boolean onIntersect(final CItem intersectingObject) {
			if (intersectingObject.isHidden()) {
				return false;
			}
			return true;
		}
	}
}
