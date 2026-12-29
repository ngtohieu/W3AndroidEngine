package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionChangeAttackActionToMovement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorFollow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Units that go after an invisible enemy only as long as true sight of their owner or of an ally shows it. */
class UnseenTargetTest extends BuildingTestWorld {
	private static final War3ID ARCHER = War3ID.fromString("earc");
	private static final War3ID EYE = War3ID.fromString("oeye");
	private static final int ENEMY = OWNER + 1;
	private static final int ALLY = OWNER + 2;
	private static final int FAR_ALLY = OWNER + 3;
	private static final int TRUE_SIGHT = (12 << 8) | 1;
	/** Two updates of the fog and the step in which a unit notices. */
	private static final int NOTICED = 18;

	/** What the hunters of the first player are doing with the target. */
	private enum Hunt {
		ATTACK(OrderIds.attack), SHOOT(OrderIds.attack), FOLLOW(OrderIds.move), SMART_FOLLOW(OrderIds.smart), CAST(OrderIds.slow);

		private final int order;

		Hunt(final int order) {
			this.order = order;
		}
	}

	private enum Loss {
		DETECTOR_LEAVES, DETECTOR_DIES, DETECTOR_REMOVED, DETECTOR_GIVEN_AWAY, DETECTOR_BLINDED, DETECTOR_HIDDEN, ALLIANCE_ENDS
	}

	private int target;
	private int hunter;
	private int eye;

	@Override
	void prepare() {
		final CUnitType archer = type(ARCHER, false, 1, 500, 500);
		type(EYE, false, 1, 0, 0);
		final CUnitType armed = type(War3ID.fromString("nban"), false, 1, 500, 100);
		TestObjects.set(this.types.get(FOOTMAN), "attacksEnabled", 1);
		TestObjects.set(this.types.get(FOOTMAN), "attacks", new ArrayList<>(armed.getAttacks()));
		TestObjects.set(this.types.get(FOOTMAN), "defaultAcquisitionRange", 500f);
		for (final CUnitType type : new CUnitType[] { archer, this.types.get(EYE), this.types.get(FOOTMAN),
				this.types.get(CASTER), this.types.get(KNIGHT) }) {
			TestObjects.set(type, "sightRadiusDay", type.getTypeId().equals(EYE) ? 1800 : 1200);
			TestObjects.set(type, "sightRadiusNight", 800);
			TestObjects.set(type, "maxLife", 100000);
		}
		super.prepare();
		final CTerrainData flat = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(flat, "columns", 1);
		TestObjects.set(flat, "rows", 1);
		TestObjects.set(flat, "corners", new CTerrainCorner[][] { { TestObjects.allocate(CTerrainCorner.class) } });
		TestObjects.set(this.game, "terrainData", flat);
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		TestObjects.set(this.game.getGameplayConstants(), "followRange", 300f);
		TestObjects.set(this.game.getGameplayConstants(), "spellCastRangeBuffer", 300f);
		TestObjects.set(this.game.getGameplayConstants(), "grantNormalXp", new int[] { 25 });
		for (int i = 0; i < PLAYERS; i++) {
			player(i).setFoodCap(100);
		}
		setDay(true);
	}

	private static void buff(final CSimulation game, final CUnit unit, final StateModBuffType type, final int value) {
		unit.addStateModBuff(new StateModBuff(type, value));
		unit.computeUnitState(game, type);
	}

	private void unbuff(final CUnit unit, final StateModBuffType type) {
		for (final Object buff : new ArrayList<>((List<?>) TestObjects.get(unit, "stateModBuffs"))) {
			if (((StateModBuff) buff).getBuffType() == type) {
				unit.removeStateModBuff((StateModBuff) buff);
			}
		}
		unit.computeUnitState(this.game, type);
	}

	private CUnit hunter(final Hunt hunt, final float x, final float y) {
		final CUnit unit = unit(hunt == Hunt.CAST ? CASTER : hunt == Hunt.SHOOT ? ARCHER : FOOTMAN, OWNER, x, y);
		if (hunt == Hunt.CAST) {
			unit.setMaximumMana(1000);
			unit.setMana(1000);
			final CAbility slow = give(unit, shippedOnUnit("humanUnitActives", "Aslo",
					EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES), 300, 1, 10, "0.6", "0.25", "0"));
			assertFalse(slow.isDisabled());
		}
		return unit;
	}

	private void start(final Hunt hunt, final int eyeOf, final float distance) throws IOException {
		newGame();
		player(ALLY).setAlliance(OWNER, CAllianceType.SHARED_VISION, true);
		player(ALLY).setAlliance(OWNER, CAllianceType.PASSIVE, true);
		player(OWNER).setAlliance(ALLY, CAllianceType.PASSIVE, true);
		final CUnit prey = unit(KNIGHT, ENEMY, SITE_X + distance, SITE_Y);
		buff(this.game, prey, StateModBuffType.INVISIBLE, 1);
		this.target = prey.getHandleId();
		this.hunter = hunter(hunt, SITE_X, SITE_Y).getHandleId();
		final CUnit detector = unit(EYE, eyeOf, SITE_X + distance, SITE_Y + 600);
		buff(this.game, detector, StateModBuffType.DETECTOR, TRUE_SIGHT);
		this.eye = detector.getHandleId();
		live(2);
	}

	/** The fog is worked out anew every eighth step, as in a game. */
	private void live(final int steps) {
		for (int i = 0; i < steps; i++) {
			if ((this.game.getGameTurnTick() % 8) == 0) {
				this.game.updateFogOfWar();
			}
			run(1);
		}
	}

	private void lose(final Loss loss, final int eyeOf) {
		final CUnit detector = at(this.eye);
		switch (loss) {
		case DETECTOR_LEAVES:
			script("SetUnitPosition", handle(detector), real(500), real(7500));
			break;
		case DETECTOR_DIES:
			detector.kill(this.game);
			break;
		case DETECTOR_REMOVED:
			script("RemoveUnit", handle(detector));
			break;
		case DETECTOR_GIVEN_AWAY:
			detector.changeOwner(this.game, FAR_ALLY, true);
			break;
		case DETECTOR_BLINDED:
			unbuff(detector, StateModBuffType.DETECTOR);
			break;
		case DETECTOR_HIDDEN:
			script("ShowUnit", handle(detector), BooleanJassValue.of(false));
			break;
		default:
			player(eyeOf).setAlliance(OWNER, CAllianceType.SHARED_VISION, false);
			break;
		}
	}

	private static JassValue real(final double value) {
		return RealJassValue.of(value);
	}

	private boolean isSeen() {
		return at(this.target).isVisible(this.game, OWNER);
	}

	private static CUnit followed(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return behavior instanceof CBehaviorMove ? (CUnit) TestObjects.get(behavior, "followUnit") : null;
	}

	private void jump(final CUnit unit, final float x, final float y) {
		unit.setPoint(x, y, this.game.getWorldCollision(), this.game.getRegionManager());
	}

	@ParameterizedTest
	@EnumSource(Hunt.class)
	void aTargetNoOneDetectsAnyMoreIsNotFollowed(final Hunt hunt) {
		final List<Executable> cases = new ArrayList<>();
		for (final int eyeOf : new int[] { OWNER, ALLY }) {
			for (final Loss loss : Loss.values()) {
				if ((loss == Loss.ALLIANCE_ENDS) && (eyeOf == OWNER)) {
					continue;
				}
				for (final float distance : new float[] { 1000, 150 }) {
					cases.add(() -> {
						final String when = eyeOf + " " + loss + " " + distance;
						start(hunt, eyeOf, distance);
						assertTrue(isSeen(), when);
						assertTrue(at(this.hunter).order(this.game, hunt.order, at(this.target)), when);
						live(6);
						lose(loss, eyeOf);
						final float lastX = at(this.target).getX();
						live(NOTICED);
						assertFalse(isSeen(), when);
						final float at = at(this.hunter).getX();
						jump(at(this.target), 5500, 6500);
						for (int i = 0; i < 160; i++) {
							live(1);
							assertEquals(SITE_Y, at(this.hunter).getY(), 130, when);
							assertTrue(at(this.hunter).getX() < (lastX + 130), when);
						}
						if (distance == 1000) {
							assertTrue(at(this.hunter).getX() > (at + 100), when + " stopped at once");
						}
						assertEquals(0, at(this.hunter).getCurrentOrderId(), when);
					});
				}
			}
		}
		assertAll(cases);
	}

	@ParameterizedTest
	@EnumSource(Hunt.class)
	void aTargetThatOneOfTwoDetectorsStillShowsIsKept(final Hunt hunt) {
		final List<Executable> cases = new ArrayList<>();
		for (final int eyeOf : new int[] { OWNER, ALLY }) {
			for (final Loss loss : Loss.values()) {
				if ((loss == Loss.ALLIANCE_ENDS) && (eyeOf == OWNER)) {
					continue;
				}
				cases.add(() -> {
					final String when = eyeOf + " " + loss;
					start(hunt, eyeOf, 1000);
					final CUnit other = unit(EYE, eyeOf == OWNER ? ALLY : OWNER, SITE_X + 700, SITE_Y - 600);
					buff(this.game, other, StateModBuffType.DETECTOR, TRUE_SIGHT);
					live(8);
					at(this.hunter).order(this.game, hunt.order, at(this.target));
					live(6);
					lose(loss, eyeOf);
					final int order = at(this.hunter).getCurrentOrderId();
					for (int i = 0; i < 30; i++) {
						live(1);
						assertTrue(isSeen(), when);
						assertEquals(order, at(this.hunter).getCurrentOrderId(), when);
						assertEquals(at(this.target), followed(at(this.hunter)), when);
					}
				});
			}
		}
		assertAll(cases);
	}

	@ParameterizedTest
	@EnumSource(Hunt.class)
	void aTargetDetectedAgainOnTheWayIsFollowedAgain(final Hunt hunt) throws IOException {
		for (int saved = 0; saved < 2; saved++) {
			start(hunt, OWNER, 1000);
			at(this.hunter).order(this.game, hunt.order, at(this.target));
			live(6);
			unbuff(at(this.eye), StateModBuffType.DETECTOR);
			live(NOTICED);
			assertEquals(null, followed(at(this.hunter)));
			if (saved == 1) {
				saveAndLoad();
			}
			// an attacker finds its target again only as near as its own look goes
			jump(at(this.hunter), SITE_X + (hunt == Hunt.ATTACK ? 600 : 300), SITE_Y);
			buff(this.game, at(this.eye), StateModBuffType.DETECTOR, TRUE_SIGHT);
			live(NOTICED / 2);
			assertTrue(isSeen());
			assertTrue((followed(at(this.hunter)) == at(this.target)) || (hunt == Hunt.SHOOT));
			assertEquals(hunt.order, at(this.hunter).getCurrentOrderId());
		}
	}

	/**
	 * Measured (1.29): the order of a tower ends when its target turns invisible, at once or after the backswing, and does
	 * not come back with the target. One on a target that is invisible already is not taken.
	 */
	@Test
	void theOrderOfATowerEndsWhenItsTargetTurnsInvisible() throws IOException {
		for (int steps = 1; steps < 60; steps++) {
			newGame();
			final CUnit prey = unit(KNIGHT, ENEMY, SITE_X + 300, SITE_Y);
			final CUnit tower = unit(ARCHER, OWNER, SITE_X, SITE_Y);
			tower.setMoveBehavior(null);
			// only its order is looked at, not what it takes by itself
			TestObjects.set(TestObjects.get(tower, "auto"), "autoAttack", false);
			live(2);
			assertTrue(tower.order(this.game, OrderIds.attack, prey));
			live(steps);
			assertEquals(OrderIds.attack, tower.getCurrentOrderId());
			buff(this.game, prey, StateModBuffType.INVISIBLE, 1);
			final int cooldown = tower.getCooldownEndTime();
			final CBehaviorAttack attack = tower.getAttackBehavior();
			final boolean backswing = ((int) TestObjects.get(attack, "backSwingTime") != 0)
					&& ((int) TestObjects.get(attack, "damagePointLaunchTime") == 0);
			for (int i = 0; backswing && (tower.getCurrentOrderId() != 0); i++) {
				assertTrue(i < 20, "after the backswing");
				live(1);
			}
			for (int i = 0; i < 40; i++) {
				live(1);
				assertEquals(0, tower.getCurrentOrderId(), "step " + i + ", hidden after " + steps);
			}
			assertTrue(tower.getCooldownEndTime() <= cooldown);
			assertFalse(tower.order(this.game, OrderIds.attack, prey));
			unbuff(prey, StateModBuffType.INVISIBLE);
			live(40);
			assertEquals(0, tower.getCurrentOrderId());
		}
	}

	/** Measured (1.29): a tower that turns invisible itself keeps its order, before its first blow and between two. */
	@Test
	void aTowerThatTurnsInvisibleKeepsItsOrder() throws IOException {
		for (int steps = 1; steps < 60; steps += 4) {
			newGame();
			final CUnit prey = unit(KNIGHT, ENEMY, SITE_X + 300, SITE_Y);
			final CUnit tower = unit(ARCHER, OWNER, SITE_X, SITE_Y);
			tower.setMoveBehavior(null);
			// as the buff of an invisible unit does
			TestObjects.set(TestObjects.get(tower, "auto"), "autoAttack", false);
			live(2);
			assertTrue(tower.order(this.game, OrderIds.attack, prey));
			live(steps);
			new ABActionChangeAttackActionToMovement().runAction(this.game, tower, new HashMap<>(), 0);
			final int cooldown = tower.getCooldownEndTime();
			for (int i = 0; i < 80; i++) {
				assertEquals(OrderIds.attack, tower.getCurrentOrderId(), "step " + i + ", hidden after " + steps);
				live(1);
			}
			assertTrue(tower.getCooldownEndTime() > cooldown, "it strikes on");
		}
	}

	/** Idle, patrolling, attack-moving and autocasting units find a detected enemy by themselves and drop it unseen. */
	@Test
	void unitsTakeAndKeepOnlyWhatTheyDetect() {
		final List<Executable> cases = new ArrayList<>();
		for (int number = 0; number < 60; number++) {
			final int seed = number;
			cases.add(() -> {
				final Random random = new Random(seed);
				start(Hunt.ATTACK, OWNER, 900);
				final CUnit second = unit(EYE, ALLY, SITE_X + 700, SITE_Y - 500);
				buff(this.game, second, StateModBuffType.DETECTOR, TRUE_SIGHT);
				final int[] eyes = { this.eye, second.getHandleId() };
				final int[] hunters = { this.hunter, hunter(Hunt.SHOOT, SITE_X, SITE_Y + 300).getHandleId(),
						hunter(Hunt.CAST, SITE_X, SITE_Y - 300).getHandleId(),
						hunter(Hunt.FOLLOW, SITE_X - 200, SITE_Y).getHandleId() };
				final StringBuilder log = new StringBuilder("seed " + seed + ": ");
				int unseen = 0;
				for (int i = 0; i < 500; i++) {
					if ((i % 12) == 0) {
						final int act = random.nextInt(9);
						log.append(i).append(' ').append(act).append(", ");
						final CUnit unit = at(hunters[random.nextInt(hunters.length)]);
						final CUnit someEye = at(eyes[random.nextInt(2)]);
						final CUnit prey = at(this.target);
						switch (act) {
						case 0:
							unbuff(someEye, StateModBuffType.DETECTOR);
							break;
						case 1:
						case 2:
							unbuff(someEye, StateModBuffType.DETECTOR);
							buff(this.game, someEye, StateModBuffType.DETECTOR, TRUE_SIGHT);
							break;
						case 3:
							player(ALLY).setAlliance(OWNER, CAllianceType.SHARED_VISION, random.nextBoolean());
							break;
						case 4:
							unit.order(this.game, random.nextBoolean() ? OrderIds.patrol : OrderIds.attack,
									new AbilityPointTarget(SITE_X + random.nextInt(1500), SITE_Y + random.nextInt(600)));
							break;
						case 5:
							prey.order(this.game, OrderIds.move,
									new AbilityPointTarget(SITE_X + random.nextInt(1800), SITE_Y + random.nextInt(900)));
							break;
						case 6:
							unit.order(this.game, OrderIds.stop, null);
							break;
						case 7:
							if (isSeen()) {
								unit.order(this.game, random.nextBoolean() ? OrderIds.attack : OrderIds.slow, prey);
							}
							break;
						default:
							saveAndLoad();
							break;
						}
					}
					final boolean before = isSeen();
					live(1);
					unseen = (isSeen() || before) ? 0 : unseen + 1;
					if (unseen > 2) {
						for (final int id : hunters) {
							assertFalse(followed(at(id)) == at(this.target), log.toString());
							final CBehavior behavior = at(id).getCurrentBehavior();
							final boolean strikes = !(behavior instanceof CBehaviorMove)
									&& (behavior.visit(
											BehaviorTargetUnitVisitor.INSTANCE) == at(
													this.target))
									&& !isBackswing(behavior);
							assertFalse(strikes, log + " " + behavior.getClass().getSimpleName());
						}
					}
				}
			});
		}
		assertAll(cases);
	}

	private static boolean isBackswing(final CBehavior behavior) {
		return (behavior instanceof CBehaviorAttack)
				? ((Number) TestObjects.get(behavior, "backSwingTime")).intValue() != 0
				: !(behavior instanceof CBehaviorFollow);
	}
}
