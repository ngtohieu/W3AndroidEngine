package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** An autocast for the nearest enemy takes the same target however many friends stand around, and does not look at them. */
class AutocastPassiveSkipTest {
	private static final int CASTER_OWNER = 0;
	private static final int ENEMY_OWNER = 1;
	private static final int ALLY_OWNER = 2;
	private static final int PLAYERS = 3;
	private static final int CROWD = 3000;
	private static final float CENTER = 1024;

	private final CSimulation game = game();
	private final CUnitType type = type();
	private int nextHandle = 1;
	private int asked;
	private final TestUnit caster = unit(CASTER_OWNER, CENTER, CENTER);

	private final class TestUnit extends CUnit {
		private CWidget castAt;

		TestUnit(final int playerIndex, final float x, final float y) {
			super(AutocastPassiveSkipTest.this.nextHandle, playerIndex, x, y, 100, War3ID.fromString("uban"), 0, 0, 100,
					0, 0, 0, 0, 0, AutocastPassiveSkipTest.this.type);
			AutocastPassiveSkipTest.this.nextHandle++;
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target,
				final boolean autoOrder) {
			this.castAt = (CWidget) target;
			return true;
		}

		// Every unit is a valid target here, so that only the search tells friend from enemy.
		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			AutocastPassiveSkipTest.this.asked++;
			return true;
		}
	}

	private static CUnitType type() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", Collections.emptyList());
		TestObjects.set(type, "defaultAcquisitionRange", 600f);
		return type;
	}

	private static CSimulation game() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameData",
				new GameDataConstants(1, null, PLAYERS, null, false, false, false, 0, false, false));
		TestObjects.set(game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f));
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < PLAYERS; j++) {
				alliances[j] = (i == ENEMY_OWNER) == (j == ENEMY_OWNER) ? EnumSet.allOf(CAllianceType.class)
						: EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		TestObjects.set(game, "players", players);
		TestObjects.set(game, "units", new ArrayList<>());
		TestObjects.set(game, "newUnits", new ArrayList<>());
		TestObjects.set(game, "projectiles", new ArrayList<>());
		TestObjects.set(game, "newProjectiles", new ArrayList<>());
		return game;
	}

	private TestUnit unit(final int owner, final float x, final float y) {
		final TestUnit unit = new TestUnit(owner, x, y);
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private void addCrowd() {
		final Random random = new Random(5);
		for (int i = 0; i < CROWD; i++) {
			unit(ALLY_OWNER, (CENTER - 400) + (random.nextFloat() * 800), (CENTER - 400) + (random.nextFloat() * 800));
		}
	}

	private void giveWeb() {
		final CAbilityWeb web = new CAbilityWeb(100000, War3ID.fromString("Aweb"));
		web.setCastRange(800f);
		TestObjects.set(this.caster, "autocastAbility", web);
	}

	/** An autocast of the given type that takes every unit as a target. */
	private void giveAbility(final Class<? extends CAutocastAbility> kind, final AutocastType autocastType) {
		this.caster.setMoveBehavior(new CBehaviorMove(this.caster));
		TestObjects.set(this.caster, "autocastAbility",
				Proxy.newProxyInstance(kind.getClassLoader(), new Class<?>[] { kind }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getAutocastType":
						return autocastType;
					case "isDisabled":
						return false;
					case "getBaseOrderId":
						return 1;
					case "getCastRange":
						return 600f;
					case "checkCanAutoTarget":
						this.asked++;
						@SuppressWarnings("unchecked")
						final AbilityTargetCheckReceiver<CWidget> receiver = (AbilityTargetCheckReceiver<CWidget>) args[5];
						receiver.targetOk((CWidget) args[4]);
						return null;
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				}));
	}

	private CWidget search() {
		this.asked = 0;
		this.caster.castAt = null;
		assertEquals(CUnitAcquisition.autoAcquireAutocastTargets(this.caster, this.game, false),
				this.caster.castAt != null);
		return this.caster.castAt;
	}

	/** What the search finds that looks at every unit. */
	private CUnit searchAll() {
		final CUnitAcquisition.AutocastTargetFinderEnum finder = new CUnitAcquisition.AutocastTargetFinderEnum();
		this.game.getWorldCollision().enumUnitsInRect(new Rectangle(CENTER - 616, CENTER - 616, 1232, 1232),
				finder.reset(this.game, this.caster, this.caster.autocastAbility, false));
		return finder.currentUnitTarget;
	}

	@Test
	void nearestEnemyIsTheSameInACrowdOfFriendsAndTheCrowdIsNotLookedAt() {
		giveWeb();
		unit(ENEMY_OWNER, CENTER + 400, CENTER);
		final TestUnit nearest = unit(ENEMY_OWNER, CENTER, CENTER - 300);
		assertSame(nearest, search());
		addCrowd();
		assertSame(nearest, search());
		assertTrue(this.asked < (CROWD / 10), this.asked + " units asked about");
	}

	@Test
	void equallyNearEnemiesKeepTheSameChoice() {
		giveWeb();
		final TestUnit[] enemies = { unit(ENEMY_OWNER, CENTER + 300, CENTER), unit(ENEMY_OWNER, CENTER - 300, CENTER) };
		final CWidget chosen = search();
		assertSame(CUnitAcquisition.takenFirstOnTie(enemies[1], enemies[0]) ? enemies[1] : enemies[0], chosen);
		addCrowd();
		assertSame(chosen, search());
	}

	@Test
	void onlyFriendsAroundGiveNoTarget() {
		giveWeb();
		addCrowd();
		assertFalse(CUnitAcquisition.autoAcquireAutocastTargets(this.caster, this.game, false));
	}

	@Test
	void sameTargetAsTheFullSearchWhereverTheUnitsStand() {
		giveWeb();
		final Random random = new Random(11);
		final List<TestUnit> units = new ArrayList<>();
		for (int round = 0; round < 60; round++) {
			for (int i = 0; i < 40; i++) {
				// on a coarse grid, so that many are equally near
				units.add(unit(random.nextInt(8) == 0 ? ENEMY_OWNER : ALLY_OWNER, 424 + (random.nextInt(13) * 100),
						424 + (random.nextInt(13) * 100)));
			}
			assertSame(searchAll(), search());
			if ((round % 5) == 4) {
				for (final TestUnit unit : units) {
					this.game.getWorldCollision().removeUnit(unit);
				}
				units.clear();
			}
		}
	}

	@Test
	void theMostHurtUnitIsStillPickedAmongFriends() {
		giveAbility(CAutocastAbility.class, AutocastType.LOWESTHP);
		addCrowd();
		final TestUnit hurt = unit(ALLY_OWNER, CENTER + 100, CENTER);
		TestObjects.set(hurt, "life", 10f);
		assertSame(hurt, search());
	}

	@Test
	void anAbilityFromDataIsStillAskedAboutEveryUnit() {
		giveAbility(AbilityBuilderActiveAbility.class, AutocastType.NEARESTENEMY);
		final TestUnit enemy = unit(ENEMY_OWNER, CENTER, CENTER - 300);
		addCrowd();
		assertSame(enemy, search());
		assertEquals(CROWD + 2, this.asked);
	}
}
