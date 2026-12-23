package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.AllocatedBytes;

/**
 * The tree that keeps what its leaves cover finds, in the same order, what the tree before the cover cache and the
 * whole-node shortcut found, whatever is added and taken out.
 */
class QuadtreeIdentityTest {
	private static final class Obj {
		final int id;
		Rectangle current;
		Rectangle reference;

		Obj(final int id) {
			this.id = id;
		}
	}

	private static Rectangle randomRect(final Random random, final Rectangle world) {
		final int kind = random.nextInt(10);
		if (kind == 0) {
			return new Rectangle(world.x, world.y, world.width, world.height);
		}
		if (kind == 2) {
			return new Rectangle(world.x - 100, world.y - 100, world.width + 200, world.height + 200);
		}
		if (kind == 3) {
			// half of the world, on a quarter border
			return new Rectangle(world.x, world.y + (world.height / 2), world.width, world.height / 2);
		}
		if (kind == 4) {
			// without width or height
			return new Rectangle(world.x + random.nextInt((int) world.width), world.y + random.nextInt((int) world.height),
					random.nextBoolean() ? 0 : 64, 0);
		}
		final int width = 32 + random.nextInt((int) (world.width / (1 + random.nextInt(6))));
		final int height = 32 + random.nextInt((int) (world.height / (1 + random.nextInt(6))));
		return new Rectangle(world.x + random.nextInt((int) world.width) - 200, world.y + random.nextInt((int) world.height) - 200,
				width, height);
	}

	private static String enumerate(final Quadtree<Obj> tree, final Rectangle query) {
		final StringBuilder out = new StringBuilder();
		tree.intersect(query, (QuadtreeIntersector<Obj>) o -> {
			out.append(o.id).append(',');
			return false;
		});
		return out.toString();
	}

	private static String enumerateReference(final ReferenceQuadtree<Obj> tree, final Rectangle query) {
		final StringBuilder out = new StringBuilder();
		tree.intersect(query, (QuadtreeIntersector<Obj>) o -> {
			out.append(o.id).append(',');
			return false;
		});
		return out.toString();
	}

	private void run(final long seed, final boolean keepCoveringLeaves, final Rectangle world, final int operations) {
		final Random random = new Random(seed);
		final Quadtree<Obj> tree = new Quadtree<>(new Rectangle(world), keepCoveringLeaves);
		final ReferenceQuadtree<Obj> reference = new ReferenceQuadtree<>(new Rectangle(world), keepCoveringLeaves);
		final List<Obj> inTree = new ArrayList<>();
		int nextId = 0;
		for (int op = 0; op < operations; op++) {
			final int what = random.nextInt(10);
			if ((what < 6) || inTree.isEmpty()) {
				final Obj obj = new Obj(nextId++);
				final Rectangle rect = randomRect(random, world);
				obj.current = new Rectangle(rect);
				obj.reference = new Rectangle(rect);
				tree.add(obj, obj.current);
				reference.add(obj, obj.reference);
				inTree.add(obj);
			}
			else if (what < 9) {
				final Obj obj = inTree.remove(random.nextInt(inTree.size()));
				tree.remove(obj, obj.current);
				reference.remove(obj, obj.reference);
			}
			else {
				final Obj obj = inTree.get(random.nextInt(inTree.size()));
				final float dx = random.nextInt(600) - 300;
				final float dy = random.nextInt(600) - 300;
				// both ways of moving, one after the other, in the same tree
				if (random.nextBoolean()) {
					tree.translateUnwalked(obj, obj.current, dx, dy);
				}
				else {
					tree.translate(obj, obj.current, dx, dy);
				}
				reference.translate(obj, obj.reference, dx, dy);
			}
			if ((op % 25) == 0) {
				assertEquals(reference.nodeCount(), tree.nodeCount(), "nodes after " + op + " operations, seed " + seed);
				for (int q = 0; q < 6; q++) {
					final Rectangle query = ((q == 0) && ((op % 200) == 0)) ? new Rectangle(world)
							: new Rectangle(world.x + random.nextInt((int) world.width), world.y + random.nextInt((int) world.height),
									1 + random.nextInt(900), 1 + random.nextInt(900));
					assertEquals(enumerateReference(reference, query), enumerate(tree, query),
							"query " + query + " after " + op + " operations, seed " + seed);
				}
			}
		}
	}

	private static String look(final Quadtree<Obj> tree, final Rectangle query) {
		final StringBuilder out = new StringBuilder();
		tree.intersectLooking(query, o -> {
			out.append(o.id).append(',');
			return false;
		});
		return out.toString();
	}

	/** Units on their way: small ones that mostly stay in their leaf, some of them at the edge of the map and beyond. */
	private void walk(final long seed, final boolean keepCoveringLeaves, final Rectangle world, final int units) {
		final Random random = new Random(seed);
		final Quadtree<Obj> tree = new Quadtree<>(new Rectangle(world), keepCoveringLeaves);
		final ReferenceQuadtree<Obj> reference = new ReferenceQuadtree<>(new Rectangle(world), keepCoveringLeaves);
		final List<Obj> inTree = new ArrayList<>();
		for (int id = 0; id < units; id++) {
			final Obj obj = new Obj(id);
			final int size = random.nextInt(10) == 0 ? 0 : 16 + random.nextInt(48);
			obj.current = new Rectangle(world.x + random.nextInt((int) world.width),
					world.y + random.nextInt((int) world.height), size, size);
			obj.reference = new Rectangle(obj.current);
			tree.add(obj, obj.current);
			reference.add(obj, obj.reference);
			inTree.add(obj);
		}
		for (int op = 0; op < 6000; op++) {
			final Obj obj = inTree.get(random.nextInt(units));
			final float dx = (random.nextFloat() * 40) - 20;
			final float dy = (random.nextFloat() * 40) - 20;
			tree.translate(obj, obj.current, dx, dy);
			reference.translate(obj, obj.reference, dx, dy);
			assertEquals(obj.reference, obj.current);
			if ((op % 10) == 0) {
				assertEquals(reference.nodeCount(), tree.nodeCount(), "nodes after " + op + " steps, seed " + seed);
				final Rectangle query = (op % 200) == 0 ? new Rectangle(world)
						: new Rectangle((world.x + random.nextInt((int) world.width)) - 100,
								(world.y + random.nextInt((int) world.height)) - 100, random.nextInt(500), random.nextInt(500));
				final String expected = enumerateReference(reference, query);
				assertEquals(expected, enumerate(tree, query), "query " + query + " after " + op + " steps, seed " + seed);
				assertEquals(expected, look(tree, query), "look " + query + " after " + op + " steps, seed " + seed);
			}
		}
	}

	@Test
	void sameAsBeforeForUnitsOnTheirWay() {
		for (long seed = 1; seed <= 6; seed++) {
			walk(seed, (seed % 2) == 0, new Rectangle(-1024, -1024, 2048, 2048), 40);
			walk(seed + 100, (seed % 2) == 0, new Rectangle(-1024, -1024, 2048, 2048), 7 + (int) seed);
			walk(seed + 200, (seed % 2) == 0, new Rectangle(-6016, -6016, 12032, 12032), 200);
		}
	}

	@Test
	void sameAsBeforeForACrowdThatWalks() {
		final Random random = new Random(5);
		final Rectangle world = new Rectangle(-2048, -2048, 4096, 4096);
		final Quadtree<Obj> tree = new Quadtree<>(new Rectangle(world));
		final ReferenceQuadtree<Obj> reference = new ReferenceQuadtree<>(new Rectangle(world), false);
		final List<Obj> crowd = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			final Obj obj = new Obj(i);
			final Rectangle rect = new Rectangle(random.nextInt(600) - 300, random.nextInt(600) - 300, 32, 32);
			obj.current = new Rectangle(rect);
			obj.reference = new Rectangle(rect);
			tree.add(obj, obj.current);
			reference.add(obj, obj.reference);
			crowd.add(obj);
		}
		for (int step = 0; step < 300; step++) {
			for (final Obj obj : crowd) {
				final float dx = random.nextInt(41) - 18;
				final float dy = random.nextInt(41) - 20;
				tree.translateUnwalked(obj, obj.current, dx, dy);
				reference.translate(obj, obj.reference, dx, dy);
			}
			assertEquals(reference.nodeCount(), tree.nodeCount(), "nodes in step " + step);
			assertEquals(enumerateReference(reference, world), enumerate(tree, world), "step " + step);
		}
	}

	@Test
	void anObjectThatMovesInAFullNodeMakesNoNewNodes() {
		final Quadtree<Obj> tree = new Quadtree<>(new Rectangle(0, 0, 1024, 1024));
		for (int i = 0; i < 6; i++) {
			tree.add(new Obj(i), new Rectangle(100 + (i * 140), 700, 32, 32));
		}
		final Obj walker = new Obj(6);
		walker.current = new Rectangle(100, 100, 32, 32);
		tree.add(walker, walker.current);
		assertEquals(0, AllocatedBytes.perRun(() -> {
			tree.translateUnwalked(walker, walker.current, 8, 0);
			tree.translateUnwalked(walker, walker.current, -8, 0);
		}));
	}

	@Test
	void sameAsBeforeWhenLeavesKeepCovering() {
		for (long seed = 1; seed <= 4; seed++) {
			run(seed, true, new Rectangle(-6016, -6016, 12032, 12032), 450);
			run(seed + 100, true, new Rectangle(-1024, -1024, 2048, 2048), 450);
		}
	}

	@Test
	void sameAsBeforeWhenLeavesDoNotKeepCovering() {
		for (long seed = 1; seed <= 3; seed++) {
			run(seed, false, new Rectangle(-6016, -6016, 12032, 12032), 350);
		}
	}
}
