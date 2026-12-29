package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The parts of a doodad in team colour have the colour its data names, not the first player's red. */
class DoodadTeamColorTest extends WorldFrameRig {
	private static final float[] PLACE = { 100, 100, 0 };
	private static final float[] SIZE = { 1, 1, 1 };

	private MdxModel model;

	@BeforeEach
	void aModel() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		this.model = build(file);
		TestObjects.set(this.map, "observerFogOfWar", this.map.simulation.getPlayer(0).getFogOfWar());
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
	}

	private static Element row(final String teamColor) {
		final Element row = new Element("LTba", new DataTable(null));
		if (teamColor != null) {
			row.setField("teamColor", teamColor);
		}
		return row;
	}

	private MdxComplexInstance doodad(final String teamColor, final boolean lazy) {
		final RenderDoodad doodad = lazy
				? RenderDoodad.createLazy(this.map, this.model, row(teamColor), PLACE, SIZE, 0, 0, 0, 1, 0)
				: new RenderDoodad(this.map, this.model, row(teamColor), PLACE, SIZE, 0, 0, 0, 1, 0);
		return (MdxComplexInstance) doodad.getInstance();
	}

	private void shows(final int color, final MdxComplexInstance instance) {
		assertEquals(color, instance.getTeamColor());
		assertNotNull(instance.replaceableTextures[1]);
		assertSame(this.map.loadTeamTexture(1, color), instance.replaceableTextures[1]);
		assertSame(this.map.loadTeamTexture(2, color), instance.replaceableTextures[2]);
	}

	@Test
	void aDoodadHasTheColorOfItsData() {
		shows(24, doodad("24", false));
	}

	@Test
	void oneNotSeenYetTakesTheColorWhenItIsLoaded() {
		final MdxComplexInstance instance = doodad("24", true);
		assertNull(instance.replaceableTextures[1]);
		instance.loadNow();
		shows(24, instance);
	}

	@Test
	void withoutTheColumnNothingIsSet() {
		for (final String none : new String[] { null, "", "-1" }) {
			assertEquals(-1, doodad(none, false).getTeamColor());
		}
	}

	@Test
	void aDestructableHasTheColorOfItsData() {
		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		final RenderDestructable shown = new RenderDestructable(this.map, this.model, this.model, row("24"), PLACE, SIZE, 0,
				1, 0, 0, 100, null, destructable, 0);
		shows(24, shown.getInstance());
	}

	@Test
	void doodadsWithTheSameTexturesShareThem() {
		final MdxComplexInstance first = doodad("24", false);
		final MdxComplexInstance second = doodad("24", false);
		assertSame(first.replaceableTextures, second.replaceableTextures);
		for (final MdxComplexInstance tree : new MdxComplexInstance[] { first, second }) {
			tree.setReplaceableTexture(31, "Bark.blp");
			tree.setReplaceableTextureHD(31, "Bark");
		}
		assertSame(first.replaceableTextures, second.replaceableTextures);
		assertSame(first.replaceableTextures_diffuse, second.replaceableTextures_diffuse);
		assertSame(first.replaceableTextures_normal, second.replaceableTextures_normal);
		assertSame(first.replaceableTextures_orm, second.replaceableTextures_orm);
	}

	@Test
	void anotherTextureOfOneLeavesTheOthersAsTheyAre() {
		final MdxComplexInstance first = doodad("24", false);
		final MdxComplexInstance second = doodad("24", false);
		first.setReplaceableTexture(31, "Bark.blp");
		first.setTeamColor(3);
		shows(3, first);
		shows(24, second);
		assertNotNull(first.replaceableTextures[31]);
		assertNull(second.replaceableTextures[31]);
		assertNull(doodad(null, false).replaceableTextures[1]);
	}

	@Test
	void moreColorsThanAModelKeepsAreAllRight() {
		final MdxComplexInstance[] instances = new MdxComplexInstance[24];
		for (int i = 0; i < instances.length; i++) {
			instances[i] = doodad(String.valueOf(i), false);
		}
		for (int i = 0; i < instances.length; i++) {
			shows(i, instances[i]);
		}
	}
}
