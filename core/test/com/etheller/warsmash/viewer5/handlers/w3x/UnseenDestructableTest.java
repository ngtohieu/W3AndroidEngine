package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.IdentityHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.IntMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.FrameEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPool;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** A tree nobody has seen has nothing yet that plays animations, also when the game runs on a thread of its own. */
class UnseenDestructableTest extends WorldFrameRig {
	private static final int HANDLE = 0x100010;

	private MdxModel model;
	private MapViewerSimThread thread;

	@BeforeEach
	void aThreadAndAModel() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Death", 2000));
		this.model = build(file);
		TestObjects.set(this.map, "observerFogOfWar", this.map.simulation.getPlayer(0).getFogOfWar());
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
		this.thread = TestObjects.allocate(MapViewerSimThread.class);
		final RenderEventPool pool = new RenderEventPool();
		TestObjects.set(this.thread, "sink", new FrameEventSink(new SimFrameRing(4, pool), pool, () -> 0));
		TestObjects.set(this.thread, "destructables", new IntMap<>());
		TestObjects.set(this.thread, "destructablesAhead", new IdentityHashMap<>());
		TestObjects.set(this.thread, "listeners", new IntMap<>());
		TestObjects.set(this.map, "simThread", this.thread);
	}

	private RenderDestructable tree(final CDestructable tree, final float x) {
		return new RenderDestructable(this.map, this.model, this.model, new Element("LTlt", new DataTable(null)),
				new float[] { x, 100, 0 }, new float[] { 1, 1, 1 }, 0, 1, 0, 0, 100, null, null, false, true, tree, 0);
	}

	private static CDestructable alive() {
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		TestObjects.set(tree, "handleId", HANDLE);
		TestObjects.set(tree, "life", 50f);
		TestObjects.set(tree, "maxLifeOverride", 50f);
		return tree;
	}

	@Test
	void itsAnimationsAreMadeWithTheFirstOneTheGameAsksFor() {
		final CDestructable tree = alive();
		final RenderDestructable shown = tree(tree, 100);
		assertNull(TestObjects.get(shown, "unitAnimationListenerImpl"));
		assertNotNull(tree.getUnitAnimationListener(), "what the game calls");
		assertNull(tree.getPeerAnimationListener());

		final CUnitAnimationListener listener = this.thread.animationListener(HANDLE);
		assertSame(shown.getUnitAnimationListenerImpl(), listener);
		assertSame(listener, this.thread.animationListener(HANDLE));
		listener.playAnimation(true, PrimaryTag.DEATH, SequenceUtils.EMPTY, 1, true);
		shown.getInstance().loadNow();
		assertEquals(1, shown.getInstance().sequence);
	}

	@Test
	void itStandsOnceItIsSeen() {
		final RenderDestructable shown = tree(alive(), 100);
		shown.getInstance().loadNow();
		assertEquals(0, shown.getInstance().sequence);
		assertNotNull(shown.getInstance().sequenceEndObserver);
	}
}
