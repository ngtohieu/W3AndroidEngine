package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** What SetDoodadAnimation and SetDoodadAnimationRect do to the doodads of the map, and what a saved game keeps of it. */
class ScriptedDoodadTest {
	private static final CFogState[] FOG = { CFogState.VISIBLE, CFogState.FOGGED };

	private final War3MapViewer viewer = viewer("Stand", "Death", "Stand - 2");

	private static War3MapViewer viewer(final String... sequences) {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "doodads", new ArrayList<>());
		for (int i = 0; i < 3; i++) {
			viewer.doodads.add(doodad(i < 2 ? "LTba" : "LTlt", i * 100, true, sequences));
		}
		return viewer;
	}

	private static RenderDoodad doodad(final String type, final float x, final boolean shownInFog,
			final String... names) {
		final List<Sequence> sequences = new ArrayList<>();
		for (final String name : names) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { sequences.size() * 1000, (sequences.size() * 1000) + 900 };
			sequence.flags = name.startsWith("Death") ? 1 : 0;
			sequences.add(new Sequence(sequence));
		}
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.ok = true;
		TestObjects.set(model, "sequences", sequences);
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(instance, "model", model);
		TestObjects.set(instance, "eventObjectEmitters", Collections.emptyList());
		TestObjects.set(instance, "attachments", Collections.emptyList());
		instance.show();
		final RenderDoodad doodad = TestObjects.allocate(RenderDoodad.class);
		TestObjects.set(doodad, "instance", instance);
		TestObjects.set(doodad, "row", new Element(type, new DataTable(null)));
		TestObjects.set(doodad, "x", x);
		TestObjects.set(doodad, "scriptPlayerColor", -1);
		TestObjects.set(doodad, "animatesInFog", true);
		TestObjects.set(doodad, "shownInFog", shownInFog);
		TestObjects.set(doodad, "fogState", CFogState.VISIBLE);
		return doodad;
	}

	private static MdxComplexInstance instance(final War3MapViewer viewer, final int index) {
		return (MdxComplexInstance) viewer.doodads.get(index).getInstance();
	}

	private static List<SavedLook> looks(final War3MapViewer viewer) {
		return MapViewerSaves.captureLooks(viewer.doodads, Collections.emptyList());
	}

	private static String shown(final War3MapViewer viewer) {
		final StringBuilder shown = new StringBuilder();
		for (int i = 0; i < viewer.doodads.size(); i++) {
			shown.append(instance(viewer, i).shown() ? '+' : '-');
		}
		return shown.toString();
	}

	private void at(final float x, final float radius, final boolean nearestOnly, final String animation) {
		MapViewerDoodads.setDoodadAnimation(this.viewer, "LTba", null, x, 0, radius, nearestOnly, animation, false);
	}

	@Test
	void hideAndShowMayComeInAnyOrderAndNumber() {
		at(0, 500, false, "hide");
		assertEquals("--+", shown(this.viewer));
		at(0, 500, false, "hide");
		at(90, 500, true, "show");
		assertEquals("-++", shown(this.viewer));
		at(90, 500, true, "show");
		MapViewerDoodads.setDoodadAnimation(this.viewer, "LTba", new Rectangle(50, -10, 100, 20), 0, 0, 0, false,
				"Hide", false);
		assertEquals("--+", shown(this.viewer));
		at(0, 500, false, "show");
		assertEquals("+++", shown(this.viewer));
	}

	@Test
	void aHiddenDoodadPlaysOnAsItWas() {
		at(0, 50, false, "death");
		instance(this.viewer, 0).setFrame(1500);
		at(0, 50, false, "hide");
		at(0, 50, false, "show");
		assertEquals(1, instance(this.viewer, 0).sequence);
		assertEquals(1500, instance(this.viewer, 0).frame);
	}

	@Test
	void hiddenByTheScriptAndByTheFogAreTwoThings() {
		final RenderDoodad doodad = doodad("LTba", 0, false, "Stand");
		this.viewer.doodads.set(0, doodad);
		final PathingGrid grid = new PathingGrid(new War3MapWpm(4, 4, new short[16]), new float[] { 0, 0 });
		at(0, 50, false, "hide");
		doodad.updateFog(new byte[] { 1 }, 1, grid, FOG);
		doodad.updateFog(new byte[] { 0 }, 1, grid, FOG);
		assertEquals("-++", shown(this.viewer));
		doodad.updateFog(new byte[] { 1 }, 1, grid, FOG);
		at(0, 50, false, "show");
		assertEquals("-++", shown(this.viewer));
		doodad.updateFog(new byte[] { 0 }, 1, grid, FOG);
		assertEquals("+++", shown(this.viewer));
	}

	@Test
	void theSoundOfTheModelIsTurnedOffAndOn() {
		at(0, 50, false, "soundoff");
		at(0, 50, false, "soundoff");
		assertEquals(true, instance(this.viewer, 0).eventSoundsOff);
		assertEquals(false, instance(this.viewer, 1).eventSoundsOff);
		assertEquals("+++", shown(this.viewer));
		at(0, 50, false, "soundon");
		assertEquals(false, instance(this.viewer, 0).eventSoundsOff);
	}

	@Test
	void aLoadedGameShowsTheDoodadsAsTheyWere() {
		assertTrue(looks(this.viewer).isEmpty());
		at(0, 50, false, "death");
		instance(this.viewer, 0).setFrame(1899);
		at(0, 500, false, "hide");
		at(100, 50, false, "soundoff");
		final List<SavedLook> saved = looks(this.viewer);
		assertEquals(2, saved.size());

		// The other graphics have the sequences in another order.
		final War3MapViewer loaded = viewer("Stand - 2", "Stand", "Death");
		MapViewerSaves.restoreLooks(loaded, saved);
		assertEquals("--+", shown(loaded));
		assertEquals(true, instance(loaded, 1).eventSoundsOff);
		assertEquals(false, instance(loaded, 0).eventSoundsOff);
		assertEquals(2, instance(loaded, 0).sequence);
		assertEquals(2899, instance(loaded, 0).frame);
		assertEquals(true, loaded.doodads.get(0).holdsScriptedEnd());
		MapViewerDoodads.setDoodadAnimation(loaded, "LTba", null, 0, 0, 500, false, "show", false);
		assertEquals("+++", shown(loaded));
		assertEquals(2, looks(loaded).size());
	}

	@Test
	void aChangedMapFileLeavesOtherDoodadsAlone() {
		at(0, 500, false, "hide");
		final List<SavedLook> saved = looks(this.viewer);
		saved.get(0).doodad = 2;
		saved.get(1).doodad = 7;
		final War3MapViewer loaded = viewer("Stand");
		MapViewerSaves.restoreLooks(loaded, saved);
		assertEquals("+++", shown(loaded));
	}

	/** Only keeps the color it is given. */
	private static final class ColoredDoodad extends RenderDoodad {
		private int color;

		private ColoredDoodad() {
			super(null, null, null, null, null, 0, 0, 0, 0, 0);
		}

		@Override
		public void setPlayerColor(final int ordinal) {
			this.color = ordinal;
		}
	}

	/** What each call reaches must be what a look at every doodad of the map finds, in the order of the map file. */
	@Test
	void everyCallReachesTheSameAsALookAtAllDoodads() {
		final Random random = new Random(5);
		final War3MapViewer big = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(big, "doodads", new ArrayList<>());
		final int[] colors = new int[20000];
		final GameObject[] rows = new GameObject[40];
		for (int i = 0; i < rows.length; i++) {
			rows[i] = new Element("D" + (100 + i), new DataTable(null));
		}
		for (int i = 0; i < colors.length; i++) {
			final RenderDoodad doodad = TestObjects.allocate(ColoredDoodad.class);
			TestObjects.set(doodad, "row", rows[random.nextInt(rows.length)]);
			TestObjects.set(doodad, "x", (float) (random.nextInt(480) * 64) - 15360);
			TestObjects.set(doodad, "y", (float) (random.nextInt(480) * 64) - 15360);
			big.doodads.add(doodad);
		}
		final float[] radii = { 0, 64, 500, -500, 5000, 1e9f, Float.POSITIVE_INFINITY, Float.NaN };
		for (int call = 1; call <= 10000; call++) {
			final String type = "D" + (95 + random.nextInt(50));
			final float x = (random.nextInt(480) * 64) - 15360;
			final float y = (random.nextInt(480) * 64) - 15360;
			final float radius = radii[random.nextInt(4 + (call % 20 == 0 ? 4 : 0))];
			final Rectangle area = (call % 3) == 0 ? new Rectangle(x, y, random.nextInt(2000), random.nextInt(2000)) : null;
			final boolean nearest = (call % 2) == 0;
			colorAll(big, colors, type, area, x, y, radius, nearest, call);
			MapViewerDoodads.setDoodadColor(big, type, area, x, y, radius, nearest, call);
		}
		for (int i = 0; i < colors.length; i++) {
			assertEquals(colors[i], ((ColoredDoodad) big.doodads.get(i)).color, "doodad " + i);
		}
	}

	private static void colorAll(final War3MapViewer viewer, final int[] colors, final String type, final Rectangle area,
			final float x, final float y, final float radius, final boolean nearestOnly, final int color) {
		int nearest = -1;
		float nearestDistance = Float.MAX_VALUE;
		for (int i = 0; i < colors.length; i++) {
			final RenderDoodad doodad = viewer.doodads.get(i);
			if (!doodad.getTypeName().equals(type)) {
				continue;
			}
			final float dx = doodad.getX() - x;
			final float dy = doodad.getY() - y;
			final float distance = (dx * dx) + (dy * dy);
			if (area != null ? area.contains(doodad.getX(), doodad.getY()) : (distance <= (radius * radius)) && !nearestOnly) {
				colors[i] = color;
			}
			else if ((area == null) && (distance <= (radius * radius)) && (distance < nearestDistance)) {
				nearestDistance = distance;
				nearest = i;
			}
		}
		if (nearest >= 0) {
			colors[nearest] = color;
		}
	}
}
