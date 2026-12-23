package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

import net.warsmash.parsers.jass.SmashJassParser;

/** SetDoodadAnimation: the first animation of the name, or any one of the name when the script asks for a random one. */
class DoodadAnimationTest {
	private static final String[] ANIMATIONS = { "Birth", "Stand", "Stand - 2", "Stand - 3", "Death" };

	private static List<MdxComplexInstance> doodads(final War3MapViewer viewer) {
		final List<MdxComplexInstance> instances = new ArrayList<>();
		viewer.doodads = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
			// allocate skips the field initializers that give these lists.
			instance.lights = new ArrayList<>();
			instance.attachments = new ArrayList<>();
			instance.particleEmitters = new ArrayList<>();
			instance.particleEmitters2 = new ArrayList<>();
			instance.ribbonEmitters = new ArrayList<>();
			instance.eventObjectEmitters = new ArrayList<>();
			final List<Sequence> sequences = new ArrayList<>();
			for (final String name : ANIMATIONS) {
				final MdlxSequence sequence = new MdlxSequence();
				sequence.name = name;
				sequence.interval = new long[] { 0, 1000 };
				sequences.add(new Sequence(sequence));
			}
			final MdxModel model = TestObjects.allocate(MdxModel.class);
			model.sequences = sequences;
			TestObjects.set(model, "ok", true);
			TestObjects.set(instance, "model", model);
			final RenderDoodad doodad = TestObjects.allocate(RenderDoodad.class);
			TestObjects.set(doodad, "instance", instance);
			TestObjects.set(doodad, "row", GameObject.EMPTY);
			doodad.x = 100 * i;
			doodad.y = 50;
			viewer.doodads.add(doodad);
			instances.add(instance);
		}
		return instances;
	}

	private static Set<String> shownAfter(final String call) throws Exception {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final List<MdxComplexInstance> instances = doodads(viewer);
		final JassProgram program = new JassProgram();
		program.getGlobalScope().loadTypeDefinition("ubersplat", "handle");
		program.getGlobalScope().loadTypeDefinition("terraindeformation", "handle");
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.CampaignNatives")
				.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(program, viewer, null), "registerWorld", new Class<?>[0]);
		program.getJassNativeManager().createNative("Area",
				(arguments, globalScope, triggerScope) -> new HandleJassValue(
						globalScope.getHandleType("rect"), new Rectangle(0, 0, 10000, 100)));
		new SmashJassParser(new StringReader(String.join("\n", "type rect extends handle",
				"native Area takes nothing returns rect",
				"native SetDoodadAnimation takes real x, real y, real radius, integer id, boolean nearestOnly, "
						+ "string name, boolean randomly returns nothing",
				"native SetDoodadAnimationRect takes rect r, integer id, string name, boolean randomly returns nothing",
				"function test takes nothing returns nothing", call, "endfunction", ""))).scanAndParse("war3map.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread("test", Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		final Set<String> shown = new TreeSet<>();
		for (final MdxComplexInstance instance : instances) {
			shown.add(ANIMATIONS[instance.sequence]);
		}
		return shown;
	}

	private static final Set<String> ALL_STANDS = new TreeSet<>(List.of("Stand", "Stand - 2", "Stand - 3"));

	@Test
	void withoutTheFlagAllShowTheFirstOfTheName() throws Exception {
		assertEquals(Collections.singleton("Stand"),
				shownAfter("call SetDoodadAnimation(0, 0, 99999, '0000', false, \"stand\", false)"));
		assertEquals(Collections.singleton("Stand"),
				shownAfter("call SetDoodadAnimationRect(Area(), '0000', \"stand\", false)"));
	}

	@Test
	void withTheFlagEachShowsOneOfTheName() throws Exception {
		assertEquals(ALL_STANDS, shownAfter("call SetDoodadAnimation(0, 0, 99999, '0000', false, \"stand\", true)"));
		assertEquals(ALL_STANDS, shownAfter("call SetDoodadAnimationRect(Area(), '0000', \"stand\", true)"));
	}
}
