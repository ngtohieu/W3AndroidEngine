package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainDeformations;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainDeformations.Deformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** What scripts do to the ground: many deformations at once, the height scripts are told, and what a save keeps. */
class ScriptedGroundTest {
	private static final int GRASS = 0x58677273;
	private static final int DIRT = 0x58647274;
	private static final int ROCK = 0x58726f63;

	private final List<ContinuedGame> games = new ArrayList<>();
	private int moved;

	@AfterEach
	void close() {
		this.games.forEach(ContinuedGame::close);
	}

	private ContinuedGame played(final ContinuedGame.Story story, final int step) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		this.games.add(game);
		game.playTo(step);
		return game;
	}

	/** Counts how often the drawn ground is told to move. */
	private void count(final CSimulation game) {
		final SimulationRenderController shown = game.getSimulationRenderController();
		TestObjects.set(game, "simulationRenderController",
				Proxy.newProxyInstance(ScriptedGroundTest.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
							if (method.getName().equals("setTerrainDeformation")) {
								this.moved++;
							}
							return method.invoke(shown, args);
						}));
	}

	private static float height(final CSimulation game, final float x, final float y) {
		game.getTerrainDeformations().sync(game);
		return game.getTerrainData().getLocationZ(x, y);
	}

	@Test
	void deformationsStoppedInOneStepMoveTheGroundOnce() throws IOException {
		final CSimulation game = played(new ContinuedGame.Story(), 2).game;
		final CTerrainDeformations ground = game.getTerrainDeformations();
		final float flat = height(game, 1024, 1024);
		final List<Deformation> made = new ArrayList<>();
		for (int i = 0; i < 300; i++) {
			made.add(ground.crater(game, 1024, 1024, 300, 1, 5000, false));
			assertEquals(i, made.get(i).getSlot());
		}
		game.update();
		game.update();
		assertNotEquals(flat, height(game, 1024, 1024));
		count(game);
		for (final Deformation deformation : made) {
			ground.stop(game, deformation, 0);
		}
		// A height read in the same step is that of the ground without them.
		assertEquals(flat, height(game, 1024, 1024));
		assertEquals(1, this.moved);
		assertEquals(0, ground.crater(game, 1024, 1024, 300, 1, 5000, false).getSlot());
	}

	@Test
	void whatAStepStopsLeavesTheGroundWithItsEnd() throws IOException {
		final CSimulation game = played(new ContinuedGame.Story(), 2).game;
		final float flat = height(game, 1024, 1024);
		final Deformation[] made = new Deformation[2];
		made[0] = game.getTerrainDeformations().crater(game, 1024, 1024, 300, 50, 5000, false);
		made[1] = game.getTerrainDeformations().crater(game, 3000, 3000, 300, 50, 5000, false);
		game.update();
		game.update();
		game.getTerrainDeformations().stop(game, made[0], 0);
		game.getTerrainDeformations().stop(game, made[1], 0);
		game.update();
		assertEquals(flat, game.getTerrainData().getLocationZ(1024, 1024));
		assertEquals(flat, game.getTerrainData().getLocationZ(3000, 3000));
	}

	/** A freed slot is the next one's, before and after a load. */
	@Test
	void slotsAreTheSameInALoadedGame() throws IOException {
		final ContinuedGame whole = played(new ContinuedGame.Story(), 2);
		final Deformation[] made = new Deformation[4];
		for (int i = 0; i < made.length; i++) {
			made[i] = whole.game.getTerrainDeformations().crater(whole.game, 1024, 512 * (i + 1), 300, 50, 5000, i == 3);
		}
		whole.playTo(6);
		whole.game.getTerrainDeformations().stop(whole.game, made[1], 0);
		whole.playTo(7);
		final ContinuedGame loaded = whole.savedAndLoaded();
		this.games.add(loaded);
		for (final ContinuedGame game : new ContinuedGame[] { whole, loaded }) {
			assertEquals(1, game.game.getTerrainDeformations().crater(game.game, 900, 900, 200, 9, 900, true).getSlot());
			assertEquals(4, game.game.getTerrainDeformations().crater(game.game, 900, 900, 200, 9, 900, true).getSlot());
		}
		for (final int step : new int[] { 8, 40, 300 }) {
			whole.playTo(step);
			loaded.playTo(step);
			assertEquals(whole.checksum(), loaded.checksum());
			for (int x = 0; x < 2000; x += 50) {
				assertEquals(height(whole.game, x, 900), height(loaded.game, x, 900));
				assertEquals(height(whole.game, 1024, x), height(loaded.game, 1024, x));
			}
		}
	}

	private static int[] types(final CSimulation game) {
		final CTerrainData terrain = game.getTerrainData();
		final int[] size = terrain.getCornerCount();
		final int[] types = new int[size[0] * size[1] * 2];
		for (int i = 0; i < (types.length / 2); i++) {
			final float x = (i % size[0]) * 128;
			final float y = (i / size[0]) * 128;
			types[i * 2] = terrain.getTerrainType(x, y);
			types[(i * 2) + 1] = terrain.getTerrainVariation(x, y);
		}
		return types;
	}

	@Test
	void groundPaintedAgainAndAgainIsSavedOnce() throws IOException {
		final ContinuedGame once = played(new ContinuedGame.Story(), 2);
		final int[] size = once.game.getTerrainData().getCornerCount();
		final int corners = size[0] * size[1];
		final int before = once.savedBytes();
		final ContinuedGame game = played(new ContinuedGame.Story(), 2);
		final int[] kinds = { ROCK, DIRT, GRASS };
		for (int i = 0; i < 6000; i++) {
			game.game.getTerrainTypeChanges().set(game.game, (i * 37) % 2000, (i * 53) % 2000, kinds[i % 3], i % 16,
					1 + (i % 6), i % 2);
		}
		final List<?> changed = (List<?>) TestObjects.get(game.game.getTerrainTypeChanges(), "changed");
		assertTrue(changed.size() <= (2 * (corners + 16)), changed.size() + " changes of " + corners + " corners");
		assertTrue((game.savedBytes() - before) < (100 * corners));
		final ContinuedGame loaded = game.savedAndLoaded();
		this.games.add(loaded);
		assertArrayEquals(types(game.game), types(loaded.game));
		assertEquals(TestObjects.get(game.game.getTerrainData(), "groundTileIds"),
				TestObjects.get(loaded.game.getTerrainData(), "groundTileIds"));
	}

	/** Every native that tells a height tells that of the ground as it is in the step it is asked in. */
	@Test
	void heightOfAUnitIsThatOfItsGround() throws IOException {
		final ContinuedGame game = played(new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "");
			}

			@Override
			String script() {
				return String.join("\n", "type location extends agent", "type terraindeformation extends handle",
						"native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit",
						"native Location takes real x, real y returns location",
						"native GetLocationZ takes location whichLocation returns real",
						"native BlzGetUnitZ takes unit whichUnit returns real",
						"native CreateTimer takes nothing returns timer",
						"native TimerStart takes timer t, real timeout, boolean periodic, code handlerFunc returns nothing",
						"native TerrainDeformCrater takes real x, real y, real radius, real depth, integer duration, boolean permanent returns terraindeformation",
						"globals", "unit u", "location l", "endglobals", //
						"function Look takes nothing returns nothing", "local real z = BlzGetUnitZ(u)",
						"call Say(R2S(z - GetLocationZ(l)))", "endfunction", "function main takes nothing returns nothing",
						"set u = CreateUnit(Player(0), 'x001', 1000, 1000, 270)", "set l = Location(1000, 1000)",
						"call TimerStart(CreateTimer(), 0.02, true, function Look)",
						"call TerrainDeformCrater(1000, 1000, 400, 100, 1000, false)", "endfunction", "");
			}
		}, 30);
		assertTrue(game.said.size() > 20);
		for (final String said : game.said) {
			assertTrue(said.endsWith(": 0.000"), said);
		}
	}

	/** Measured on 1.29 with GetUnitFlyHeight: a script reads the height last set, never one on the way to it. */
	@Test
	void everyNativeTellsTheHeightAUnitWasSetTo() throws IOException {
		final ContinuedGame game = played(new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "");
			}

			@Override
			String script() {
				return String.join("\n", "type unitrealfield extends handle",
						"constant native ConvertUnitRealField takes integer i returns unitrealfield",
						"native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit",
						"native SetUnitFlyHeight takes unit u, real height, real rate returns nothing",
						"native GetUnitFlyHeight takes unit u returns real",
						"native BlzGetUnitZ takes unit u returns real", "native BlzGetLocalUnitZ takes unit u returns real",
						"native BlzGetUnitRealField takes unit u, unitrealfield f returns real",
						"native CreateTimer takes nothing returns timer",
						"native TimerStart takes timer t, real timeout, boolean periodic, code handlerFunc returns nothing",
						"globals", "unit u", "real ground", "endglobals", //
						"function Look takes nothing returns nothing",
						"call Say(R2S(GetUnitFlyHeight(u)) + \" \" + R2S(BlzGetUnitZ(u) - ground) + \" \" + R2S(BlzGetLocalUnitZ(u))"
								+ " + \" \" + R2S(BlzGetUnitRealField(u, ConvertUnitRealField('ufyh'))))",
						"endfunction", "function main takes nothing returns nothing",
						"set u = CreateUnit(Player(0), 'x001', 1000, 1000, 270)", "set ground = BlzGetUnitZ(u)",
						"call SetUnitFlyHeight(u, 500, 50)", "call Look()",
						"call TimerStart(CreateTimer(), 0.1, true, function Look)", "endfunction", "");
			}
		}, 40);
		assertTrue(game.said.size() > 10);
		for (final String said : game.said) {
			assertTrue(said.endsWith("500.000 500.000 500.000 500.000"), said);
		}
	}

	/** What the engine reads of the ground is that of the moment, whether or not a script of this computer read it before. */
	@Test
	void aReadOfOneComputerAloneChangesNothing() throws IOException {
		final ContinuedGame reads = played(new ContinuedGame.Story(), 2);
		final ContinuedGame silent = played(new ContinuedGame.Story(), 2);
		final Deformation[] made = new Deformation[2];
		for (int i = 0; i < 2; i++) {
			final CSimulation game = i == 0 ? reads.game : silent.game;
			made[i] = game.getTerrainDeformations().crater(game, 1024, 1024, 300, 50, 5000, false);
			game.getTerrainDeformations().crater(game, 1100, 1024, 300, 20, 5000, true);
		}
		reads.playTo(6);
		silent.playTo(6);
		final float before = silent.game.getTerrainData().getLocationZ(1024, 1024);
		reads.game.getTerrainDeformations().stop(reads.game, made[0], 0);
		silent.game.getTerrainDeformations().stop(silent.game, made[1], 0);
		height(reads.game, 1024, 1024);
		assertNotEquals(before, silent.game.getTerrainData().getGroundZ(1024, 1024));
		for (final int step : new int[] { 6, 7, 40, 300 }) {
			reads.playTo(step);
			silent.playTo(step);
			height(reads.game, 1024, 1024);
			for (int x = 600; x < 1500; x += 50) {
				assertEquals(reads.game.getTerrainData().getMeshGroundZ(x, 1024),
						silent.game.getTerrainData().getMeshGroundZ(x, 1024));
			}
			assertEquals(reads.checksum(), silent.checksum());
		}
	}

	private static ContinuedGame.Story effectOnMovingGround(final boolean asksEarly) {
		return new ContinuedGame.Story() {
			@Override
			String script() {
				return String.join("\n", "type effect extends agent", "type terraindeformation extends handle",
						"native AddSpecialEffect takes string modelName, real x, real y returns effect",
						"native BlzGetLocalSpecialEffectZ takes effect whichEffect returns real",
						"native BlzSetSpecialEffectX takes effect whichEffect, real x returns nothing",
						"native CreateTimer takes nothing returns timer",
						"native TimerStart takes timer t, real timeout, boolean periodic, code handlerFunc returns nothing",
						"native TerrainDeformCrater takes real x, real y, real radius, real depth, integer duration, boolean permanent returns terraindeformation",
						"globals", "effect e", "endglobals", //
						"function Look takes nothing returns nothing",
						"call Say(R2S(BlzGetLocalSpecialEffectZ(e)))", "call BlzSetSpecialEffectX(e, 900)",
						"call Say(R2S(BlzGetLocalSpecialEffectZ(e)))", "endfunction",
						"function Early takes nothing returns nothing", "local real z = 0",
						asksEarly ? "set z = BlzGetLocalSpecialEffectZ(e)" : "", "endfunction",
						"function main takes nothing returns nothing", "set e = AddSpecialEffect(\"a.mdl\", 1000, 1000)",
						"call TimerStart(CreateTimer(), 0.02, false, function Early)",
						"call TimerStart(CreateTimer(), 1, false, function Look)",
						"call TerrainDeformCrater(1000, 1000, 400, 100, 1000, false)", "endfunction", "");
			}
		};
	}

	@Test
	void anEffectStandsOnTheGroundItWasMadeOnWhoeverAsksFirst() throws IOException {
		final ContinuedGame early = played(effectOnMovingGround(true), 30);
		final ContinuedGame late = played(effectOnMovingGround(false), 30);
		assertEquals(2, late.said.size());
		assertEquals(early.said, late.said);
	}

	/** The facing scripts read goes on turning the same way whether or not one asked in between. */
	@Test
	void aFacingAskedInBetweenTurnsNoFurther() throws IOException {
		final ContinuedGame.Story story = new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "");
			}

			@Override
			String script() {
				return String.join("\n",
						"native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit",
						"function main takes nothing returns nothing",
						"call CreateUnit(Player(0), 'x001', 1000, 1000, 270)", "endfunction", "");
			}
		};
		final float[] facings = new float[2];
		for (int i = 0; i < 2; i++) {
			final CSimulation game = played(story, 5).game;
			final CUnit unit = game.getUnits().get(0);
			unit.setFacing(90);
			game.update();
			if (i == 0) {
				unit.getDrawnFacing(game);
			}
			unit.setFacing(300);
			facings[i] = unit.getDrawnFacing(game);
		}
		assertNotEquals(270, facings[1]);
		assertEquals(facings[1], facings[0]);
	}
}
