package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.BuildingShadow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** A gate a script kills and opens in one step stands open and casts no shadow. */
class OpenedGateShadowTest {
	private final CDestructable gate = TestObjects.allocate(CDestructable.class);
	private final RenderDestructable peer = TestObjects.allocate(RenderDestructable.class);
	private final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);

	@BeforeEach
	void makePeer() {
		final List<Sequence> sequences = new ArrayList<>();
		for (final String name : new String[] { "Stand", "Death", "Death Alternate", "Stand Third" }) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { sequences.size() * 1000, (sequences.size() * 1000) + 900 };
			sequence.flags = name.startsWith("Death") ? 1 : 0;
			sequences.add(new Sequence(sequence));
		}
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.ok = true;
		TestObjects.set(model, "sequences", sequences);
		TestObjects.set(this.instance, "model", model);
		TestObjects.set(this.instance, "eventObjectEmitters", Collections.emptyList());
		TestObjects.set(this.instance, "attachments", Collections.emptyList());
		this.instance.show();
		TestObjects.set(this.peer, "instance", this.instance);
		TestObjects.set(this.peer, "simulationDestructable", this.gate);
		TestObjects.set(this.peer, "map", TestObjects.allocate(War3MapViewer.class));
		TestObjects.set(this.peer, "unitAnimationListenerImpl", new RenderWidget.UnitAnimationListenerImpl(this.instance, 0, 0));
		this.gate.setUnitAnimationListener(null);
	}

	@Test
	void theShadowGoesWithTheLife() {
		TestObjects.set(this.gate, "life", 100f);
		TestObjects.set(this.peer, "life", 100f);
		final boolean[] shadowRemoved = { false };
		TestObjects.set(this.peer, "destructableShadow", (BuildingShadow) shadow(shadowRemoved));
		this.peer.setAnimation("stand third", 100);
		assertFalse(shadowRemoved[0]);
		TestObjects.set(this.gate, "life", 0f);
		this.peer.setAnimation("death alternate", 0);
		assertEquals(2, this.instance.sequence);
		assertEquals(true, shadowRemoved[0]);
		assertNull(TestObjects.get(this.peer, "destructableShadow"));
		assertFalse(this.peer.hasPendingChange());
	}

	private static Object shadow(final boolean[] removed) {
		return Proxy.newProxyInstance(BuildingShadow.class.getClassLoader(),
				new Class<?>[] { BuildingShadow.class }, (proxy, method, args) -> {
					removed[0] |= method.getName().equals("remove");
					return null;
				});
	}
}
