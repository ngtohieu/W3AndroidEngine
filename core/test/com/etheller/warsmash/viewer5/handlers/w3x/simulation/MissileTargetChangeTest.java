package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileLine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * Who loses life by a missile when something happens to its target while it flies. A missile that follows its target
 * goes where that is and meets it as it is then; one that does not lands where the target was at the launch.
 */
class MissileTargetChangeTest {
	private static final int ATTACKER = 0;
	private static final int ENEMY = 1;
	private static final float LIFE = 1000;
	private static final int CHANGE_STEP = 4;
	private static final int STEPS = 60;
	private static final CDefenseType SOFT = CDefenseType.values()[1];
	private static final EnumSet<CTargetType> GROUND = EnumSet.of(CTargetType.GROUND);
	private static final EnumSet<CTargetType> ENEMIES = EnumSet.of(CTargetType.ENEMIES, CTargetType.GROUND);
	private static final EnumSet<SecondaryTag> NO_TAGS = EnumSet.noneOf(SecondaryTag.class);

	private final List<CAttackProjectile> launched = new ArrayList<>();
	private CSimulation game;
	private CWorldCollision collision;
	private CUnit attacker;
	private CUnit target;
	private CUnit beside;
	private CUnit behind;

	/** The attacker, its target 600 away, another enemy 80 beside that and one 100 behind it. */
	private void setUp() {
		this.launched.clear();
		this.game = TestObjects.allocate(CSimulation.class);
		this.collision = new CWorldCollision(new Rectangle(0, 0, 8192, 8192), 64f);
		TestObjects.set(this.game, "worldCollision", this.collision);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
			row[SOFT.ordinal()] = 2f;
		}
		TestObjects.set(constants, "damageBonusTable", damageTable);
		TestObjects.set(constants, "defenseArmor", 0.06f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "units", new ArrayList<CUnit>());
		TestObjects.set(this.game, "newUnits", new ArrayList<CUnit>());
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "newProjectiles", this.launched);
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public float getProjectileLaunchX(final War3ID typeId) {
				return 0;
			}

			@Override
			public float getProjectileLaunchY(final War3ID typeId) {
				return 0;
			}
		});
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = i == j ? EnumSet.allOf(CAllianceType.class) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "handicapDamage", 1f);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		final GameDataConstants gameData = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(gameData, "maxPlayers", players.size());
		TestObjects.set(this.game, "gameData", gameData);
		this.attacker = unit(ATTACKER, 1000, 1000);
		this.target = unit(ENEMY, 1600, 1000);
		this.beside = unit(ENEMY, 1600, 1080);
		this.behind = unit(ENEMY, 1700, 1000);
	}

	private CUnit unit(final int owner, final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", GROUND);
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = new CUnit(1, owner, x, y, LIFE, War3ID.fromString("hfoo"), 0f, 0f, (int) LIFE, 0f, 0, 270,
				522, 0, type) {
			/** No miss check: there is no terrain to compare the heights of. */
			@Override
			public List<CUnitAttackPreDamageListener> getPreDamageListenersForPriority(
					final CUnitAttackPreDamageListenerPriority priority) {
				return Collections.emptyList();
			}
		};
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.orders.currentBehavior = unit.getStopBehavior();
		this.collision.addUnit(unit);
		return unit;
	}

	/** 100 damage at a speed of 1000: the missile lands after 0.6 s when the target stays. */
	private static CUnitAttackMissile attack(final CWeaponType weapon) {
		switch (weapon) {
		case MISSILE:
			return new CUnitAttackMissile(0.5f, 0.5f, CAttackType.NORMAL, 1.5f, 100, 1, 1, 0, 600, 250f, true, GROUND,
					"sound", weapon, NO_TAGS, 0f, "art", true, 1000);
		case MSPLASH:
		case ARTILLERY:
			return new CUnitAttackMissileSplash(0.5f, 0.5f, CAttackType.NORMAL, 1.5f, 100, 1, 1, 0, 600, 250f, true,
					GROUND, "sound", weapon, NO_TAGS, 0f, "art", true, 1000, 50, 100, 120, ENEMIES, 0.5f, 0.25f,
					weapon == CWeaponType.ARTILLERY);
		case MLINE:
		case ALINE: {
			final CUnitAttackMissileLine line = new CUnitAttackMissileLine(0.5f, 0.5f, CAttackType.NORMAL, 1.5f, 100, 1, 1,
					0, 600, 250f, true, GROUND, "sound", weapon, NO_TAGS, 0f, "art", true, 1000, 300, 60,
					weapon == CWeaponType.ALINE);
			line.setSpill(0.5f, ENEMIES);
			return line;
		}
		default:
			return new CUnitAttackMissileBounce(0.5f, 0.5f, CAttackType.NORMAL, 1.5f, 100, 1, 1, 0, 600, 250f, true,
					GROUND, "sound", CWeaponType.MBOUNCE, NO_TAGS, 0f, "art", true, 1000, 0.5f, 3, 300, ENEMIES);
		}
	}

	/** The life the target, the unit beside it and the one behind it lose when this happens to it 0.2 s after the launch. */
	private void assertLost(final CWeaponType weapon, final Consumer<CUnit> change, final int target, final int beside,
			final int behind) {
		setUp();
		attack(weapon).launch(this.game, this.attacker, this.target, 100f, CUnitAttackListener.DO_NOTHING);
		final List<CAttackProjectile> flying = new ArrayList<>();
		float before = LIFE;
		for (int i = 0; i < STEPS; i++) {
			if (i == CHANGE_STEP) {
				change.accept(this.target);
				before = this.target.getLife();
			}
			flying.addAll(this.launched);
			this.launched.clear();
			flying.removeIf(missile -> missile.update(this.game));
			TestObjects.set(this.game, "gameTurnTick", 101 + i);
			this.game.fireDueTimers();
		}
		assertEquals(List.of(), flying, "still flying");
		assertEquals(List.of((float) target, (float) beside, (float) behind),
				List.of(before - this.target.getLife(), LIFE - this.beside.getLife(), LIFE - this.behind.getLife()),
				weapon + ": target, beside, behind");
	}

	private void die(final CUnit unit) {
		TestObjects.set(unit, "life", 0f);
	}

	private void moveAside(final CUnit unit) {
		this.collision.removeUnit(unit);
		TestObjects.set(unit, "y", 1500f);
		this.collision.addUnit(unit);
	}

	private void remove(final CUnit unit) {
		TestObjects.set(unit, "removedFromGame", true);
		this.collision.removeUnit(unit);
	}

	private void turnIntoSoftType(final CUnit unit) {
		unit.setDefenseType(SOFT);
	}

	@Test
	void aTargetThatStays() {
		final Consumer<CUnit> nothing = unit -> {
		};
		assertLost(CWeaponType.MISSILE, nothing, 100, 0, 0);
		assertLost(CWeaponType.MSPLASH, nothing, 100, 50, 50);
		assertLost(CWeaponType.ARTILLERY, nothing, 100, 50, 50);
		assertLost(CWeaponType.MLINE, nothing, 100, 0, 50);
		assertLost(CWeaponType.ALINE, nothing, 100, 0, 50);
		assertLost(CWeaponType.MBOUNCE, nothing, 100, 50, 25);
	}

	@Test
	void aTargetThatDiesTakesNothingMoreButTheBlastStillHurtsOthers() {
		assertLost(CWeaponType.MISSILE, this::die, 0, 0, 0);
		assertLost(CWeaponType.MSPLASH, this::die, 0, 50, 50);
		assertLost(CWeaponType.ARTILLERY, this::die, 0, 50, 50);
	}

	@Test
	void aTargetMovedByAScriptIsFollowedOnlyByAMissileThatHomes() {
		assertLost(CWeaponType.MISSILE, this::moveAside, 100, 0, 0);
		assertLost(CWeaponType.MSPLASH, this::moveAside, 100, 0, 0);
		assertLost(CWeaponType.ARTILLERY, this::moveAside, 0, 50, 50);
		assertLost(CWeaponType.MLINE, this::moveAside, 100, 0, 0);
		assertLost(CWeaponType.MBOUNCE, this::moveAside, 100, 0, 0);
	}

	@Test
	void aTargetOfAnotherTypeIsHitWithTheArmorItHasThen() {
		assertLost(CWeaponType.MISSILE, this::turnIntoSoftType, 200, 0, 0);
		assertLost(CWeaponType.MSPLASH, this::turnIntoSoftType, 200, 50, 50);
		assertLost(CWeaponType.ARTILLERY, this::turnIntoSoftType, 200, 50, 50);
		assertLost(CWeaponType.MLINE, this::turnIntoSoftType, 200, 0, 50);
		assertLost(CWeaponType.MBOUNCE, this::turnIntoSoftType, 200, 50, 25);
	}

	@Test
	void aTargetThatLeftTheGameTakesNothing() {
		assertLost(CWeaponType.MISSILE, this::remove, 0, 0, 0);
	}
}
