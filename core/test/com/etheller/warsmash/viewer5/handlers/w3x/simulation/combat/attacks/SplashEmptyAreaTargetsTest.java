package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Whom the splash of an attack hits when its area target field is empty: the attacker in reach, too. */
class SplashEmptyAreaTargetsTest {
	private static final int OWN = 0;
	private static final int ENEMY = 1;
	private static final float X = 1000;
	private static final float Y = 1000;
	private static final EnumSet<CTargetType> EMPTY = EnumSet.noneOf(CTargetType.class);

	private final List<String> hits = new ArrayList<>();
	private CSimulation game;
	private CWorldCollision collision;
	private CUnit target;

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(CSimulation.class);
		this.collision = new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f);
		TestObjects.set(this.game, "worldCollision", this.collision);
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = { EnumSet.noneOf(CAllianceType.class), EnumSet.noneOf(CAllianceType.class) };
			alliances[i] = EnumSet.allOf(CAllianceType.class);
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		this.target = unit("target", ENEMY, 0);
	}

	private CUnit unit(final String name, final int owner, final float distance) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = new HitUnit(name, owner, X - distance, type);
		this.collision.addUnit(unit);
		return unit;
	}

	/** One hit of 100 damage on the target; full damage within 100, half within 200, a quarter within 400. */
	private void attack(final CUnit attacker, final CWeaponType weaponType, final EnumSet<CTargetType> areaTargets) {
		attack(attacker, weaponType, areaTargets, 0);
	}

	/** The same with a hit this far from the target's centre. */
	private void attack(final CUnit attacker, final CWeaponType weaponType, final EnumSet<CTargetType> areaTargets,
			final float off) {
		final CUnitAttackMissileSplash attack = new CUnitAttackMissileSplash(0.5f, 0.5f, CAttackType.NORMAL, 1.5f, 100, 1, 1,
				0, 600, 250f, true, EnumSet.of(CTargetType.GROUND), "sound", weaponType,
				EnumSet.noneOf(SecondaryTag.class), 0f, "art", true, 900, 100, 200, 400, areaTargets, 0.5f, 0.25f,
				weaponType == CWeaponType.ARTILLERY);
		attack.doDamage(this.game, attacker, this.target, 100f, X, Y + off, 0, CUnitAttackListener.DO_NOTHING,
				attack.initialSettings());
		this.hits.sort(null);
	}

	private void assertHits(final String... expected) {
		assertEquals(Arrays.asList(expected), this.hits);
	}

	@Test
	void anEmptyFieldLetsTheAttackerInReachBeHitByDistance() {
		final int[] distances = { 50, 150, 300, 500 };
		final String[] damages = { "attacker 100.0", "attacker 50.0", "attacker 25.0", null };
		for (int i = 0; i < distances.length; i++) {
			this.hits.clear();
			setUp();
			attack(unit("attacker", OWN, distances[i]), CWeaponType.MSPLASH, EMPTY);
			if (damages[i] == null) {
				assertHits("target 100.0");
			}
			else {
				assertHits(damages[i], "target 100.0");
			}
		}
	}

	@Test
	void anEmptyFieldLetsAnotherEnemyBeHit() {
		unit("other enemy", ENEMY, 50);
		attack(unit("attacker", OWN, 300), CWeaponType.MSPLASH, EMPTY);
		assertHits("attacker 25.0", "other enemy 100.0", "target 100.0");
	}

	@Test
	void anEmptyFieldSparesTheAttackersOtherUnits() {
		unit("own", OWN, 50);
		attack(unit("attacker", OWN, 300), CWeaponType.MSPLASH, EMPTY);
		assertHits("attacker 25.0", "target 100.0");
	}

	@Test
	void anEmptyFieldStillLetsAnOwnUnitThatIsTheTargetBeHit() {
		this.target = unit("own target", OWN, 0);
		attack(unit("attacker", OWN, 300), CWeaponType.MSPLASH, EMPTY);
		assertHits("attacker 25.0", "own target 100.0", "target 100.0");
	}

	@Test
	void aFieldThatNamesTargetsSparesTheAttacker() {
		final CUnit attacker = unit("attacker", OWN, 50);
		attack(attacker, CWeaponType.MSPLASH, EnumSet.of(CTargetType.ENEMIES, CTargetType.GROUND));
		assertHits("target 100.0");
		this.hits.clear();
		attack(attacker, CWeaponType.MSPLASH, EnumSet.of(CTargetType.GROUND));
		assertHits("target 100.0");
	}

	/** Measured on 1.29: the rings are for the others; a missile that follows its target hits that with all its damage. */
	@Test
	void theTargetOfAMissileThatFollowsItTakesFullDamageWhereverTheMissileLands() {
		final CUnit attacker = unit("attacker", OWN, 3000);
		for (final float off : new float[] { 0, 150, 300, 500 }) {
			this.hits.clear();
			attack(attacker, CWeaponType.MSPLASH, EnumSet.of(CTargetType.GROUND), off);
			assertHits("target 100.0");
			this.hits.clear();
			attack(attacker, CWeaponType.MSPLASH, EnumSet.of(CTargetType.AIR), off);
			assertHits("target 100.0");
		}
	}

	@Test
	void theTargetOfAnArtilleryShotTakesWhatTheRingsSay() {
		final CUnit attacker = unit("attacker", OWN, 3000);
		final String[][] damages = { { "target 100.0" }, { "target 50.0" }, { "target 25.0" }, {} };
		final float[] offs = { 0, 150, 300, 500 };
		for (int i = 0; i < offs.length; i++) {
			this.hits.clear();
			attack(attacker, CWeaponType.ARTILLERY, EnumSet.of(CTargetType.GROUND), offs[i]);
			assertHits(damages[i]);
		}
	}

	@Test
	void artillerySparesTheAttackerWithAnEmptyField() {
		attack(unit("attacker", OWN, 50), CWeaponType.ARTILLERY, EMPTY);
		assertHits("target 100.0");
	}

	@Test
	void artilleryWithAnEmptyFieldHitsTheAttackersOtherUnits() {
		unit("own", OWN, 50);
		attack(unit("attacker", OWN, 300), CWeaponType.ARTILLERY, EMPTY);
		assertHits("own 100.0", "target 100.0");
	}

	/** Notes the hits it takes. */
	private final class HitUnit extends CUnit {
		private final String name;

		HitUnit(final String name, final int owner, final float x, final CUnitType type) {
			super(1, owner, x, Y, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
			this.name = name;
		}

		/** No miss check: there is no terrain to compare the heights of. */
		@Override
		public List<CUnitAttackPreDamageListener> getPreDamageListenersForPriority(
				final CUnitAttackPreDamageListenerPriority priority) {
			return Collections.emptyList();
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage, final float bonusDamage) {
			SplashEmptyAreaTargetsTest.this.hits.add(this.name + " " + damage);
			return damage;
		}
	}
}
