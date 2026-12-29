package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.jass.scope.CDamageEvent;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileLine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * A hit from the swing to the death: whatever happens to the two units meanwhile, what a unit loses is what its damage
 * events told, it dies once, and the kill is counted once and for the player who made it, also in a loaded game.
 */
class DamageLifeTest extends BuildingTestWorld {
	private static final int OTHER = OWNER + 1;
	private static final int THIRD = OWNER + 2;
	private static final int BOUNTY = 7;
	private static final int DAMAGE = 100;
	private static final float DISTANCE = 450;
	private static final EnumSet<CTargetType> GROUND = EnumSet.of(CTargetType.GROUND);
	private static final EnumSet<CTargetType> ENEMIES = EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES);
	private static final EnumSet<SecondaryTag> NO_TAGS = EnumSet.noneOf(SecondaryTag.class);

	private enum Weapon {
		NORMAL("aaa1"), INSTANT("aaa2"), MISSILE("aaa3"), SPLASH("aaa4"), ARTILLERY("aaa5"), LINE("aaa6"),
		ARTILLERY_LINE("aaa7"), BOUNCE("aaa8");

		private final War3ID type;

		Weapon(final String type) {
			this.type = War3ID.fromString(type);
		}

		private CUnitAttack attack() {
			switch (this) {
			case NORMAL:
				return new CUnitAttackNormal(0.3f, 0.33f, CAttackType.NORMAL, 1.5f, DAMAGE - 1, 1, 1, 0, 500, 250f, true,
						GROUND, "sound", CWeaponType.NORMAL, NO_TAGS);
			case INSTANT:
				return new CUnitAttackInstant(0.3f, 0.33f, CAttackType.NORMAL, 1.5f, DAMAGE - 1, 1, 1, 0, 500, 250f, true,
						GROUND, "sound", CWeaponType.INSTANT, NO_TAGS, "art");
			case MISSILE:
				return new CUnitAttackMissile(0.3f, 0.33f, CAttackType.NORMAL, 1.5f, DAMAGE - 1, 1, 1, 0, 500, 250f, true,
						GROUND, "sound", CWeaponType.MISSILE, NO_TAGS, 0f, "art", true, 700);
			case SPLASH:
			case ARTILLERY:
				return new CUnitAttackMissileSplash(0.3f, 0.33f, CAttackType.NORMAL, 1.5f, DAMAGE - 1, 1, 1, 0, 500, 250f,
						true, GROUND, "sound", this == SPLASH ? CWeaponType.MSPLASH : CWeaponType.ARTILLERY, NO_TAGS, 0f,
						"art", true, 700, 50, 100, 200, ENEMIES, 0.5f, 0.25f, this == ARTILLERY);
			case LINE:
			case ARTILLERY_LINE:
				final CUnitAttackMissileLine line = new CUnitAttackMissileLine(0.3f, 0.33f, CAttackType.NORMAL, 1.5f,
						DAMAGE - 1, 1, 1, 0, 500, 250f, true, GROUND, "sound",
						this == LINE ? CWeaponType.MLINE : CWeaponType.ALINE, NO_TAGS, 0f, "art", true, 700, 300, 60,
						this == ARTILLERY_LINE);
				line.setSpill(0.5f, ENEMIES);
				return line;
			default:
				return new CUnitAttackMissileBounce(0.3f, 0.33f, CAttackType.NORMAL, 1.5f, DAMAGE - 1, 1, 1, 0, 500, 250f,
						true, GROUND, "sound", CWeaponType.MBOUNCE, NO_TAGS, 0f, "art", true, 700, 0.5f, 3, 300, ENEMIES);
			}
		}
	}

	private enum Act {
		NOTHING, KILL, REMOVE, KILL_AND_REMOVE, HIDE, HIDE_AND_SHOW, LOAD, PAUSE, GIVE, GIVE_TO_THIRD, CHANGE_TYPE, INVULNERABLE,
		ETHEREAL, MAGIC_IMMUNE, HURT, MOVE, STOP
	}

	private enum Moment {
		SWING(3), DAMAGE_POINT(9), FLIGHT(12), DAMAGING(-1), DAMAGED(-1), DEATH(-1);

		private final int step;

		Moment(final int step) {
			this.step = step;
		}
	}

	private final class Listener extends CPlayerEvent {
		private Listener(final CPlayer player, final JassGameEventsWar3 type) {
			super(null, player, null, type, null);
		}

		@Override
		public void fire(final CUnit unit, final TriggerExecutionScope scope) {
			if (getEventType() == JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH) {
				died(unit, ((CommonTriggerExecutionScope) scope).getKillingUnit());
			}
			else {
				hit(((CommonTriggerExecutionScope) scope).getDamageEvent());
			}
		}
	}

	private final List<Listener> hits = new ArrayList<>();
	private final StringBuilder log = new StringBuilder();
	/** By the id of the unit. */
	private final Map<Integer, Float> taken = new TreeMap<>();
	private final Map<Integer, Integer> deaths = new TreeMap<>();
	/** By the player. */
	private final Map<Integer, Integer> kills = new TreeMap<>();
	private Act act;
	private Moment moment;
	private boolean onSource;
	private boolean acted;
	private int source;
	private int target;
	private int beside;
	private int behind;
	private int friend;
	private int carrier;

	@Override
	void prepare() {
		for (final Weapon weapon : Weapon.values()) {
			final CUnitType type = leavesCorpse(type(weapon.type, false, 1, 0, 0));
			TestObjects.set(type, "attacksEnabled", 1);
			TestObjects.set(type, "attacks", new ArrayList<>(List.of(weapon.attack())));
		}
		for (final CUnitType type : this.types.values()) {
			TestObjects.set(type, "goldBountyAwardedBase", BOUNTY);
			TestObjects.set(type, "sightRadiusDay", 3000);
			TestObjects.set(type, "sightRadiusNight", 3000);
		}
		super.prepare();
		final CTerrainData flat = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(flat, "columns", 1);
		TestObjects.set(flat, "rows", 1);
		TestObjects.set(flat, "corners", new CTerrainCorner[][] { { TestObjects.allocate(CTerrainCorner.class) } });
		TestObjects.set(this.game, "terrainData", flat);
		final CGameplayConstants constants = this.game.getGameplayConstants();
		TestObjects.set(constants, "grantNormalXp", new int[] { 25 });
		TestObjects.set(constants, "magicImmuneResistsDamage", true);
		final float[] ethereal = new float[CAttackType.values().length];
		Arrays.fill(ethereal, 1f);
		TestObjects.set(constants, "etherealDamageBonus", ethereal);
		setDay(true);
		this.hits.clear();
		for (int i = OWNER; i <= THIRD; i++) {
			player(i).setPlayerState(this.game, CPlayerState.GIVES_BOUNTY, 1);
			for (final JassGameEventsWar3 type : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH }) {
				final Listener listener = new Listener(player(i), type);
				this.hits.add(listener);
				player(i).addEvent(listener);
			}
		}
		this.log.setLength(0);
		this.taken.clear();
		this.deaths.clear();
		this.kills.clear();
		this.acted = false;
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		super.notSavedToo(notSaved);
		for (int i = 0; i < this.hits.size(); i++) {
			notSaved.put("hit listener " + i, this.hits.get(i));
		}
	}

	private String name(final CUnit unit) {
		final int id = unit == null ? -1 : unit.getHandleId();
		return id == this.source ? "source" : id == this.target ? "target" : id == this.beside ? "beside"
				: id == this.behind ? "behind" : id == this.friend ? "friend" : "none";
	}

	private void hit(final CDamageEvent event) {
		final CUnit unit = event.getTarget();
		if (event.isDamaging()) {
			this.log.append("on ").append(name(unit)).append(' ').append(event.getDamage()).append(", ");
			actAt(Moment.DAMAGING);
			return;
		}
		this.log.append(name(event.getSource())).append(" hits ").append(name(unit)).append(' ').append(event.getDamage())
				.append(", ");
		final float before = unit.getLife();
		if (before > 0) {
			this.taken.merge(unit.getHandleId(), event.getDamage(), Float::sum);
		}
		actAt(Moment.DAMAGED);
	}

	private void died(final CUnit unit, final CUnit killer) {
		this.log.append(name(killer)).append(" kills ").append(name(unit)).append(", ");
		this.deaths.merge(unit.getHandleId(), 1, Integer::sum);
		if ((killer != null) && !player(killer.getPlayerIndex()).hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
			this.kills.merge(killer.getPlayerIndex(), 1, Integer::sum);
		}
		actAt(Moment.DEATH);
	}

	private void actAt(final Moment now) {
		if ((this.moment == now) && !this.acted) {
			this.acted = true;
			act(at(this.onSource ? this.source : this.target));
		}
	}

	private static void buff(final CSimulation game, final CUnit unit, final StateModBuffType type) {
		unit.addStateModBuff(new StateModBuff(type, 1));
		unit.computeUnitState(game, type);
	}

	private void act(final CUnit unit) {
		if ((unit == null) || unit.isRemovedFromGame()) {
			return;
		}
		switch (this.act) {
		case KILL_AND_REMOVE:
			unit.kill(this.game);
			// no break
		case REMOVE:
			script("RemoveUnit", handle(unit));
			break;
		case KILL:
			unit.kill(this.game);
			break;
		case HIDE:
			script("ShowUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case HIDE_AND_SHOW:
			script("ShowUnit", handle(unit), BooleanJassValue.FALSE);
			script("ShowUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case LOAD:
			if (!unit.isDead()) {
				CAbilityLoad.loadUnit(this.game, at(this.carrier), unit, false);
			}
			break;
		case PAUSE:
			script("PauseUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case GIVE:
			unit.changeOwner(this.game, this.onSource ? OTHER : OWNER, true);
			break;
		case GIVE_TO_THIRD:
			unit.changeOwner(this.game, THIRD, true);
			break;
		case CHANGE_TYPE:
			unit.setTypeId(this.game, TAUREN, true);
			break;
		case INVULNERABLE:
			script("SetUnitInvulnerable", handle(unit), BooleanJassValue.TRUE);
			break;
		case ETHEREAL:
			buff(this.game, unit, StateModBuffType.ETHEREAL);
			break;
		case MAGIC_IMMUNE:
			buff(this.game, unit, StateModBuffType.MAGIC_IMMUNE);
			break;
		case HURT:
			unit.damage(this.game, at(this.friend), new CGenericDamageFlags(true, false), CAttackType.CHAOS, CDamageType.NORMAL,
					null, 40);
			break;
		case MOVE:
			script("SetUnitPosition", handle(unit), new RealJassValue(SITE_X + 300), new RealJassValue(SITE_Y + 900));
			break;
		case STOP:
			unit.order(this.game, OrderIds.stop, null);
			break;
		default:
			break;
		}
	}

	private void start(final Weapon weapon, final Act act, final Moment moment, final boolean onSource, final float life)
			throws IOException {
		newGame();
		this.act = act;
		this.moment = moment;
		this.onSource = onSource;
		this.source = unit(weapon.type, OWNER, SITE_X, SITE_Y).getHandleId();
		this.target = unit(KNIGHT, OTHER, SITE_X + DISTANCE, SITE_Y).getHandleId();
		this.beside = unit(KNIGHT, OTHER, SITE_X + DISTANCE, SITE_Y + 80).getHandleId();
		this.behind = unit(KNIGHT, OTHER, SITE_X + DISTANCE + 120, SITE_Y).getHandleId();
		this.friend = unit(KNIGHT, OWNER, SITE_X + DISTANCE, SITE_Y - 80).getHandleId();
		final CUnit zeppelin = unit(ZEPPELIN, THIRD, SITE_X, SITE_Y + 1500);
		give(zeppelin, new CAbilityCargoHold(nextId(), War3ID.fromString("Acar"), War3ID.fromString("Acar"), 20, 0, 100, GROUND));
		this.carrier = zeppelin.getHandleId();
		run(1);
		at(this.target).setFacing(180);
		at(this.source).setFacing(0);
		at(this.target).setLife(this.game, life);
		assertTrue(at(this.source).order(this.game, OrderIds.attack, at(this.target)));
	}

	/** Runs until the swing has begun. */
	private void swing() {
		for (int i = 0; i < 20; i++) {
			run(1);
			if ((int) TestObjects.get(at(this.source).getAttackBehavior(), "damagePointLaunchTime") != 0) {
				return;
			}
		}
		throw new IllegalStateException("no swing");
	}

	private String play(final Weapon weapon, final Act act, final Moment moment, final boolean onSource, final float life,
			final int saved) throws IOException {
		start(weapon, act, moment, onSource, life);
		swing();
		for (int step = 0; step < (3 * SECOND); step++) {
			if ((saved > 0) && (step == saved)) {
				saveAndLoad();
			}
			if (step == moment.step) {
				actAt(moment);
			}
			run(1);
		}
		if (!isGone(at(this.source))) {
			at(this.source).setPaused(true, this.game);
		}
		run(2 * SECOND);
		this.log.append("END ");
		for (final int id : new int[] { this.source, this.target, this.beside, this.behind, this.friend }) {
			final CUnit unit = at(id);
			this.log.append(tell(unit)).append("; ");
			final float start = id == this.target ? life : 1000;
			if (!isGone(unit)) {
				assertEquals(start - this.taken.getOrDefault(id, 0f), unit.getLife(), 0.01f, () -> name(unit) + " " + this.log);
				assertEquals(0, this.deaths.getOrDefault(id, 0), this.log::toString);
			}
			assertTrue(this.deaths.getOrDefault(id, 0) <= 1, this.log::toString);
		}
		for (int i = OWNER; i <= THIRD; i++) {
			final int player = i;
			final int killed = this.kills.getOrDefault(i, 0);
			assertEquals(killed, player(i).getScore(CPlayerScore.UNITS_KILLED), () -> "score of " + player + " " + this.log);
			assertEquals(MONEY + (killed * BOUNTY), player(i).getGold(), () -> "gold of " + player + " " + this.log);
		}
		assertEquals("", accounts(), this.log::toString);
		assertEquals(0, ((List<?>) TestObjects.get(this.game, "projectiles")).size());
		return this.log.toString();
	}

	@ParameterizedTest
	@EnumSource(Weapon.class)
	void whateverHappensMeanwhile(final Weapon weapon) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			for (final Moment moment : Moment.values()) {
				for (final boolean onSource : new boolean[] { false, true }) {
					for (final float life : new float[] { 1000, 60 }) {
						cases.add(() -> {
							final String when = act + " " + moment + " " + (onSource ? "source" : "target") + " " + life;
							final String end;
							try {
								end = play(weapon, act, moment, onSource, life, 0);
							}
							catch (final Throwable e) {
								throw new AssertionError(when + ": " + e + " " + this.log, e);
							}
							for (final int saved : new int[] { 2, 8, 13, 17 }) {
								assertEquals(end, play(weapon, act, moment, onSource, life, saved), when + " saved at " + saved);
							}
						});
					}
				}
			}
		}
		assertAll(cases);
	}

	/** The blast looks in a square and hurts in a circle: who stands in a corner of the square was not hit. */
	@Test
	void theListenersOfAHitDoNotRunForATargetTheBlastDidNotReach() throws IOException {
		final List<String> told = new ArrayList<>();
		for (final float aside : new float[] { 0, 60, 190, 230 }) {
			start(Weapon.ARTILLERY, Act.NOTHING, Moment.FLIGHT, false, 1000);
			final List<Float> hit = new ArrayList<>();
			at(this.source).addPostDamageListener(new CUnitAttackPostDamageListener() {
				@Override
				public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget hitTarget,
						final CUnitAttack attack, final float damage, final CUnitPriorityLoopData loop) {
					hit.add(damage);
				}

				@Override
				public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget hitTarget,
						final CUnitAttack attack) {
					return 0;
				}
			});
			swing();
			run(Moment.FLIGHT.step);
			at(this.target).setPoint(SITE_X + DISTANCE + aside, SITE_Y + aside, this.game.getWorldCollision(),
					this.game.getRegionManager());
			at(this.source).setPaused(true, this.game);
			run(SECOND);
			told.add(aside + " lost " + (1000 - at(this.target).getLife()) + " told " + hit);
		}
		assertEquals(List.of("0.0 lost 100.0 told [100.0]", "60.0 lost 50.0 told [50.0]", "190.0 lost 0.0 told []",
				"230.0 lost 0.0 told []"), told);
	}

	/** What a script's timer does between two steps of the game, before the swing's damage point. */
	@Test
	void aSwingOfAUnitThatIsGoneBeforeItsDamagePoint() {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : new Act[] { Act.NOTHING, Act.REMOVE, Act.KILL }) {
			cases.add(() -> {
				start(Weapon.NORMAL, act, Moment.DEATH, true, 1000);
				swing();
				final CExactExpiry point = (CExactExpiry) TestObjects.get(at(this.source).getAttackBehavior(), "damagePoint");
				final float remaining = (float) point.getRemaining(this.game);
				final CTimer timer = new CTimer() {
					@Override
					public void onFire(final CSimulation simulation) {
						act(at(DamageLifeTest.this.source));
					}

					@Override
					protected boolean isExactTiming() {
						return true;
					}
				};
				timer.setTimeoutTime(remaining - 0.005f);
				timer.start(this.game);
				run(SECOND);
				assertEquals(act == Act.NOTHING ? 900 : 1000, at(this.target).getLife(), act.toString());
			});
		}
		assertAll(cases);
	}
}
