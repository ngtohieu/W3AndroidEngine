package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** What a script is told of who sees which unit and which point. */
class SightNativesTest extends BuildingTestWorld {
	private static final War3ID CODE = War3ID.fromString("Asth");
	private static final String[] OF_UNITS = { "IsUnitVisible", "IsUnitInvisible", "IsUnitFogged", "IsUnitMasked",
			"IsUnitDetected" };
	private static final String[] OF_POINTS = { "IsVisibleToPlayer", "IsFoggedToPlayer", "IsMaskedToPlayer" };
	private static final String[] OF_LOCATIONS = { "IsLocationVisibleToPlayer", "IsLocationFoggedToPlayer",
			"IsLocationMaskedToPlayer" };
	private static final int ENEMY = OWNER + 1;
	private static final int ALLY = OWNER + 2;
	private static final int LEFT = OWNER + 3;
	private static final int OBSERVER = OWNER + 4;

	private CSimulation asked;
	private JassProgram program;
	private Object ofUnits;
	private Object ofWorld;
	private int own;
	private int enemy;
	private int invisible;
	private int loaded;
	private int hidden;
	private int unseen;
	private CUnit gone;

	@Override
	void prepare() {
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT }) {
			TestObjects.set(this.types.get(id), "sightRadiusDay", 900);
			TestObjects.set(this.types.get(id), "sightRadiusNight", 600);
		}
		super.prepare();
		final CTerrainData flat = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(flat, "columns", 1);
		TestObjects.set(flat, "rows", 1);
		TestObjects.set(flat, "corners", new CTerrainCorner[][] { { TestObjects.allocate(CTerrainCorner.class) } });
		TestObjects.set(this.game, "terrainData", flat);
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		setDay(true);
	}

	@BeforeEach
	void units() {
		this.own = unit(FOOTMAN, OWNER, SITE_X, SITE_Y).getHandleId();
		this.enemy = unit(KNIGHT, ENEMY, SITE_X + 300, SITE_Y).getHandleId();
		this.invisible = invisible(unit(KNIGHT, ENEMY, SITE_X, SITE_Y + 300)).getHandleId();
		this.unseen = unit(KNIGHT, ENEMY, SITE_X + 4000, SITE_Y).getHandleId();
		this.hidden = unit(KNIGHT, ENEMY, SITE_X, SITE_Y - 300).getHandleId();
		script("ShowUnit", handle(at(this.hidden)), BooleanJassValue.of(false));
		final CUnit passenger = unit(KNIGHT, ENEMY, SITE_X - 300, SITE_Y);
		final CUnit zeppelin = unit(ZEPPELIN, ENEMY, SITE_X - 300, SITE_Y);
		give(zeppelin, new CAbilityCargoHold(nextId(), CODE, CODE, 20, 0, 100, EnumSet.of(CTargetType.GROUND)));
		CAbilityLoad.loadUnit(this.game, zeppelin, passenger, false);
		this.loaded = passenger.getHandleId();
		this.gone = unit(KNIGHT, ENEMY, SITE_X + 200, SITE_Y + 200);
		player(OWNER).setAlliance(ALLY, CAllianceType.SHARED_VISION, true);
		player(LEFT).setSlotState(CPlayerSlotState.LEFT);
		player(OBSERVER).setPlayerState(this.game, CPlayerState.OBSERVER, 1);
		run(1);
		this.game.updateFogOfWar();
	}

	private CUnit invisible(final CUnit unit) {
		buff(unit, StateModBuffType.INVISIBLE, 1);
		return unit;
	}

	private void buff(final CUnit unit, final StateModBuffType type, final int value) {
		unit.addStateModBuff(new StateModBuff(type, value));
		unit.computeUnitState(this.game, type);
	}

	private boolean ask(final boolean world, final String name, final JassValue... arguments) {
		if (this.asked != this.game) {
			this.asked = this.game;
			this.program = new JassProgram();
			this.ofUnits = natives("UnitNatives");
			this.ofWorld = natives("WorldNatives");
		}
		return ((BooleanJassValue) script(this.program, world ? this.ofWorld : this.ofUnits,
				world ? "registerFog" : "registerProperties", name, arguments)).getValue();
	}

	private Object natives(final String name) {
		try {
			final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
			final Object environment = TestObjects.allocate(environmentType);
			TestObjects.set(environment, "jassProgramVisitor", this.program);
			TestObjects.set(environment, "simulation", this.game);
			TestObjects.set(environment, "meleeUI", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> null));
			final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass." + name)
					.getDeclaredConstructor(environmentType);
			constructor.setAccessible(true);
			return constructor.newInstance(environment);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The answers for the unit as letters, in the order of the natives. */
	private String of(final CUnit unit, final int player) {
		final StringBuilder all = new StringBuilder();
		for (final String name : OF_UNITS) {
			all.append(ask(false, name, handle(unit), handle(player(player))) ? name.charAt(6) : '-');
		}
		return all.toString();
	}

	private String at(final double x, final double y, final int player) {
		final StringBuilder all = new StringBuilder();
		for (int i = 0; i < OF_POINTS.length; i++) {
			final boolean answer = ask(true, OF_POINTS[i], RealJassValue.of(x), RealJassValue.of(y), handle(player(player)));
			assertEquals(answer, ask(true, OF_LOCATIONS[i], handle(new AbilityPointTarget((float) x, (float) y)),
					handle(player(player))), x + " " + y + " " + player);
			all.append(answer ? OF_POINTS[i].charAt(2) : '-');
		}
		return all.toString();
	}

	private List<String> everything() {
		final List<String> all = new ArrayList<>();
		for (int player = 0; player < PLAYERS; player++) {
			for (final CUnit unit : allUnits()) {
				all.add(unit.getHandleId() + " " + player + " " + of(unit, player));
			}
			for (final double x : new double[] { -5000, -129, -1, 0, 1, SITE_X, SIZE - 1, SIZE, SIZE + 1, SIZE + 5000 }) {
				for (final double y : new double[] { -5000, -129, -1, 0, 1, SITE_Y, SIZE - 1, SIZE, SIZE + 1, SIZE + 5000 }) {
					all.add(x + " " + y + " " + player + " " + at(x, y, player));
				}
			}
		}
		return all;
	}

	@Test
	void unitsAsEachPlayerSeesThem() {
		assertAll(() -> assertEquals("V----", of(at(this.own), OWNER)), () -> assertEquals("V----", of(at(this.own), ALLY)),
				() -> assertEquals("V----", of(at(this.enemy), OWNER)), () -> assertEquals("V----", of(at(this.enemy), ALLY)),
				() -> assertEquals("-I---", of(at(this.invisible), OWNER)),
				() -> assertEquals("-I---", of(at(this.invisible), ALLY)),
				() -> assertEquals("-I-M-", of(at(this.unseen), OWNER)), () -> assertEquals("-I-M-", of(at(this.own), LEFT)),
				() -> assertEquals("-I-M-", of(at(this.own), OBSERVER)));
	}

	/** True sight of a unit shows an invisible one to its player and to those he shares his vision with. */
	@Test
	void aDetectedUnitIsVisibleAndDetected() {
		buff(at(this.own), StateModBuffType.DETECTOR, (6 << 8) | 1);
		this.game.updateFogOfWar();
		assertEquals("V---D", of(at(this.invisible), OWNER));
		assertEquals("V---D", of(at(this.invisible), ALLY));
		assertEquals("V----", of(at(this.enemy), OWNER));
		player(OWNER).setAlliance(ALLY, CAllianceType.SHARED_VISION, false);
		this.game.updateFogOfWar();
		assertEquals("-IF--", of(at(this.invisible), ALLY));
		at(this.own).kill(this.game);
		for (int i = 0; i < 100; i++) {
			run(1);
		}
		this.game.updateFogOfWar();
		assertEquals("-IF--", of(at(this.invisible), OWNER));
	}

	@Test
	void noUnitAndNoPlayerAreAnsweredWithFalse() {
		for (final String name : OF_UNITS) {
			assertFalse(ask(false, name, handle(null), handle(player(OWNER))), name);
			assertFalse(ask(false, name, handle(at(this.own)), handle(null)), name);
		}
		for (int i = 0; i < OF_POINTS.length; i++) {
			assertFalse(ask(true, OF_POINTS[i], RealJassValue.of(SITE_X), RealJassValue.of(SITE_Y), handle(null)));
			assertFalse(ask(true, OF_LOCATIONS[i], handle(null), handle(player(OWNER))));
			assertFalse(ask(true, OF_LOCATIONS[i], handle(new AbilityPointTarget(0, 0)), handle(null)));
		}
	}

	/** A unit that is out of the game is no unit to any of the questions, whatever the place it was last at looks like. */
	@Test
	void aRemovedUnitIsNoUnit() {
		assertEquals("-I-M-", of(this.gone, LEFT));
		script("RemoveUnit", handle(this.gone));
		run(2);
		for (int player = 0; player < PLAYERS; player++) {
			assertEquals("-----", of(this.gone, player), "player " + player);
		}
	}

	@Test
	void pointsOnTheBorderBelongToTheMap() {
		for (final double[] corner : new double[][] { { 0, 0 }, { SIZE - 1, 0 }, { 0, SIZE - 1 }, { SIZE - 1, SIZE - 1 } }) {
			assertEquals("--M", at(corner[0], corner[1], OWNER));
			final CUnit guard = unit(FOOTMAN, OWNER, (float) Math.min(Math.max(corner[0], 100), SIZE - 100),
					(float) Math.min(Math.max(corner[1], 100), SIZE - 100));
			run(1);
			this.game.updateFogOfWar();
			assertEquals("V--", at(corner[0], corner[1], OWNER));
			assertEquals("V--", at(corner[0], corner[1], ALLY));
			assertEquals("--M", at(corner[0], corner[1], ENEMY));
			script("RemoveUnit", handle(guard));
			run(2);
			this.game.updateFogOfWar();
			assertEquals("-F-", at(corner[0], corner[1], OWNER));
		}
	}

	@Test
	void aLoadedGameAnswersTheSame() throws IOException {
		buff(at(this.own), StateModBuffType.DETECTOR, (2 << 8) | 1);
		this.game.setUnitSharedVision(at(this.unseen), player(OWNER), true);
		this.game.updateFogOfWar();
		final List<String> before = everything();
		assertTrue(before.contains(this.loaded + " " + OWNER + " " + of(at(this.loaded), OWNER)));
		assertTrue(before.contains(this.hidden + " " + OWNER + " " + of(at(this.hidden), OWNER)));
		saveAndLoad();
		assertEquals(before, everything());
		this.game.updateFogOfWar();
		assertEquals(before, everything());
	}
}
