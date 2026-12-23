package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/**
 * UnitInvis tells a computer player's script whether the unit is invisible and not detected by that player; a plain unit
 * the player cannot see for another reason does not count.
 */
class UnitInvisNativeTest {
	private static final int GRID_SIZE = 64;
	/** The last four are the neutral players, who see everything. */
	private static final int PLAYERS = 6;
	private static final int COMPUTER = 0;
	private static final int ENEMY = 1;
	private static final float X = 1000;
	private static final float Y = 1000;
	private static final byte INVISIBLE = 1;

	private final List<CPlayer> players = new ArrayList<>();
	private PathingGrid grid;
	private CPlayerFogOfWar fog;
	private JassProgram program;

	@BeforeEach
	void setUp() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = GRID_SIZE;
		wpm.getSize()[1] = GRID_SIZE;
		wpm.setPathing(new short[GRID_SIZE * GRID_SIZE]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < PLAYERS; j++) {
				alliances[j] = EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(this.grid));
			this.players.add(player);
		}
		this.fog = this.players.get(COMPUTER).getFogOfWar();

		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "players", this.players);
		TestObjects.set(simulation, "pathingGrid", this.grid);
		TestObjects.set(simulation, "sharedVisions", new LongMap<>());
		TestObjects.set(simulation, "fogEnabled", true);
		TestObjects.set(simulation, "fogMaskEnabled", true);
		TestObjects.set(simulation, "daytime", true);

		this.program = new JassProgram();
		this.program.getGlobalScope().registerHandleType("unit");
		new JassAIEnvironment(this.program, null, null, null, simulation, COMPUTER, null);
	}

	private static CUnit hidden(final CUnit unit) {
		TestObjects.set(unit, "hidden", true);
		return unit;
	}

	private CUnit unit(final int owner, final byte invisLevels) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "sightRadiusDay", 1400);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final Object visibility;
		try {
			visibility = TestObjects.allocate(
					Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitVisibilityState"));
		}
		catch (final ClassNotFoundException exc) {
			throw new IllegalStateException(exc);
		}
		TestObjects.set(visibility, "invisLevels", invisLevels);
		TestObjects.set(unit, "visibility", visibility);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "playerIndex", owner);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "x", X);
		TestObjects.set(unit, "y", Y);
		return unit;
	}

	private void assertUnitInvis(final boolean expected, final CUnit unit) {
		final JassValue argument = new HandleJassValue(this.program.getGlobalScope().getHandleType("unit"), unit);
		assertEquals(BooleanJassValue.of(expected), this.program.getJassNativeManager().getUndeclaredNative("UnitInvis")
				.call(Collections.singletonList(argument), this.program.getGlobalScope(), null));
	}

	private void setFog(final CFogState state) {
		this.fog.setVisible(this.grid, X, Y, state);
	}

	@Test
	void noUnitIsNotInvisible() {
		assertUnitInvis(false, null);
	}

	@Test
	void ownInvisibleUnitIsSeen() {
		assertUnitInvis(false, unit(COMPUTER, (byte) 0));
		assertUnitInvis(false, unit(COMPUTER, INVISIBLE));
	}

	@Test
	void invisibleUnitOfPlayerSharingVisionIsSeen() {
		final EnumSet<?>[] alliances = (EnumSet<?>[]) TestObjects.get(this.players.get(ENEMY), "alliances");
		alliances[COMPUTER] = EnumSet.of(CAllianceType.SHARED_VISION);
		assertUnitInvis(false, unit(ENEMY, INVISIBLE));
	}

	@Test
	void plainEnemyInFogOrBlackMaskIsNotInvisible() {
		final CUnit unit = unit(ENEMY, (byte) 0);
		assertUnitInvis(false, unit);
		setFog(CFogState.FOGGED);
		assertUnitInvis(false, unit);
	}

	@Test
	void plainHiddenEnemyIsNotInvisible() {
		setFog(CFogState.VISIBLE);
		assertUnitInvis(false, hidden(unit(ENEMY, (byte) 0)));
	}

	@Test
	void invisibleEnemyFarAwayIsInvisible() {
		final CUnit unit = unit(ENEMY, INVISIBLE);
		assertUnitInvis(true, unit);
		setFog(CFogState.FOGGED);
		assertUnitInvis(true, unit);
	}

	@Test
	void enemyInSightIsSeen() {
		setFog(CFogState.VISIBLE);
		assertUnitInvis(false, unit(ENEMY, (byte) 0));
	}

	@Test
	void invisibleUndetectedEnemyIsInvisible() {
		setFog(CFogState.VISIBLE);
		assertUnitInvis(true, unit(ENEMY, INVISIBLE));
	}

	@Test
	void invisibleDetectedEnemyInSightIsSeen() {
		this.fog.setDetecting(this.grid, X, Y, CFogState.VISIBLE, INVISIBLE);
		assertUnitInvis(false, unit(ENEMY, INVISIBLE));
	}

	@Test
	void deadUnitIsNotInvisible() {
		final CUnit unit = unit(ENEMY, INVISIBLE);
		TestObjects.set(unit, "life", 0f);
		assertUnitInvis(false, unit);
	}
}
