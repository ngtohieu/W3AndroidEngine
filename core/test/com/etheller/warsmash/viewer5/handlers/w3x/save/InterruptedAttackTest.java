package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * An attack interrupted while it turns, winds up, swings back or its missile flies: it goes on afterwards, no swing hits
 * twice, and a game saved in the middle goes on like the one that was not.
 */
class InterruptedAttackTest {
	private static final War3ID CREW = War3ID.fromString("ycrw");
	private static final int INTERRUPTED_STEPS = 20;
	private static final int STEPS_AFTER = 100;

	private static final String SHOOTS = "rangeN1=500\nMissilespeed=600\nMissilearc=0.1\nMissileHoming=1\n";
	private static final String SPLASHES = "Farea1=60\nHarea1=120\nQarea1=200\nHfact1=0.5\nQfact1=0.25\n"
			+ "splashTargs1=ground,enemy\n";
	private static final String BUILDING = "isbldg=1\nmovetp=\nspd=0\ncollision=36\ntargType=structure\npathTex=own4\n"
			+ "defType=fort\n";

	/** The other ways to hit, each on a unit of its own. */
	private enum Weapon {
		INSTANT("weapTp1=instant\nrangeN1=500"),
		SPLASH(SHOOTS + SPLASHES + "weapTp1=msplash"),
		BOUNCE(SHOOTS + "weapTp1=mbounce\ntargCount1=3\nFarea1=500\ndamageLoss1=0.3"),
		LINE(SHOOTS + SPLASHES + "weapTp1=mline\nspillDist1=200\nspillRadius1=60\ndamageLoss1=0.3"),
		ARTILLERY(SHOOTS + SPLASHES + "weapTp1=artillery\nMissileHoming=0"),
		ARTILLERY_LINE(SHOOTS + SPLASHES + "weapTp1=aline\nMissileHoming=0\nspillDist1=200\nspillRadius1=60\ndamageLoss1=0.3"),
		ATTACK_GROUND(SHOOTS + SPLASHES + "weapTp1=artillery\nMissileHoming=0"),
		MINIMUM_RANGE(SHOOTS + SPLASHES + "weapTp1=artillery\nMissileHoming=0\nminRange=200"),
		SECOND_WEAPON("weapsOn=3\ntargs1=air\natkType2=pierce\nweapTp2=missile\ncool2=1.4\ndmgpt2=0.4\nbackSw2=0.4\n"
				+ "dmgplus2=11\ndice2=1\nsides2=3\nrangeN2=500\ntargs2=ground,structure,item\nMissilespeed=600\n"
				+ "MissileHoming=1"),
		BOTH_WEAPONS("weapsOn=3\natkType2=pierce\nweapTp2=missile\ncool2=1.4\ndmgpt2=0.4\nbackSw2=0.4\n"
				+ "dmgplus2=11\ndice2=1\nsides2=3\nrangeN2=500\ntargs2=ground,structure,item\nMissilespeed=600\n"
				+ "MissileHoming=1"),
		TOWER(BUILDING + SHOOTS + "weapTp1=missile"),
		TOWER_MANY_TARGETS(BUILDING + SHOOTS + "weapTp1=missile\nabilList=Azro"),
		BURROW(BUILDING + SHOOTS + "weapTp1=missile\ncool1=4.2\nabilList=Azbu,Azsd"),
		ORB(SHOOTS + "weapTp1=missile\nabilList=Azfb"),
		CRITICAL_BLOW("abilList=Azcr"),
		CRITICAL_SHOT(SHOOTS + "weapTp1=missile\nabilList=Azcr"),
		BASH("abilList=Azbh");

		private final String data;

		Weapon(final String data) {
			this.data = data;
		}

		private War3ID type() {
			return War3ID.fromString("yw" + (10 + ordinal()));
		}

		private boolean isBuilding() {
			return this.data.startsWith(BUILDING);
		}
	}

	private static final String ABILITIES = "[Azbu]\ncode=Abun\nlevels=1\nDataA1=4\nDur1=0.4\nRng1=300\n"
			+ "targs1=ground,friend,player,organic,mechanical\n[Azsd]\ncode=Astd\nlevels=1\n"
			+ "[Azfb]\ncode=AIfb\nlevels=1\nDataA1=7\nArea1=150\ntargs1=ground,enemy\n"
			+ "[Azcr]\ncode=AOcr\nlevels=1\nDataA1=50\nDataB1=2\ntargs1=ground,enemy\n"
			+ "[Azro]\ncode=Aroc\nlevels=1\nDataA1=1\nDataB1=500\nDataC1=3\nArea1=600\ntargs1=ground,enemy\n"
			+ "[Azbh]\ncode=AHbh\nlevels=1\nDataA1=50\nDataC1=25\nDur1=0.5\nHeroDur1=0.5\ntargs1=ground,enemy\n";

	private enum Phase {
		TURN, WIND_UP, FLIGHT, BACKSWING, COOLDOWN
	}

	private enum Save {
		NEVER, BEFORE, DURING, AFTER
	}

	/** What begins the interruption and what ends it. */
	private static final class Interruption {
		private final Consumer<InterruptedAttackTest> begin;
		private final Consumer<InterruptedAttackTest> end;

		private Interruption(final Consumer<InterruptedAttackTest> begin, final Consumer<InterruptedAttackTest> end) {
			this.begin = begin;
			this.end = end;
		}
	}

	private OldSaveWorld world;
	private War3ID type;
	private CUnit attacker;
	private CUnit target;
	private Weapon weapon;
	/** Units beside the target, for the weapons that reach further than it. */
	private final List<CUnit> beside = new ArrayList<>();
	private final List<EnumSet<CTargetType>> weaponTargets = new ArrayList<>();
	private final List<Integer> weaponRanges = new ArrayList<>();
	private double readyTime;
	private float[] lives;
	private int[] hitsOn;
	private int swings;
	private int hits;

	private static Interruption state(final StateModBuffType type) {
		return new Interruption(test -> {
			test.attacker.addStateModBuff(new StateModBuff(type, 1));
			test.attacker.computeUnitState(test.world.game, type);
		}, test -> {
			// Found again by its kind: a load has made another object of it.
			for (final Object buff : new ArrayList<>((List<?>) TestObjects.get(test.attacker, "stateModBuffs"))) {
				if (((StateModBuff) buff).getBuffType() == type) {
					test.attacker.removeStateModBuff((StateModBuff) buff);
				}
			}
			test.attacker.computeUnitState(test.world.game, type);
		});
	}

	private static Interruption weapon(final Consumer<CUnitAttack> begin, final Consumer<CUnitAttack> end) {
		return new Interruption(test -> test.changeWeapon(begin), test -> test.changeWeapon(end));
	}

	private void changeWeapon(final Consumer<CUnitAttack> change) {
		for (final CUnitAttack attack : this.attacker.getUnitSpecificAttacks()) {
			change.accept(attack);
		}
		this.attacker.notifyAttacksChanged();
	}

	private static Interruption type(final War3ID other) {
		return new Interruption(test -> test.attacker.setTypeId(test.world.game, other, true),
				test -> test.attacker.setTypeId(test.world.game, test.type, true));
	}

	private void restoreWeapons() {
		for (int i = 0; i < this.weaponTargets.size(); i++) {
			this.attacker.getUnitSpecificAttacks().get(i).setTargetsAllowed(this.weaponTargets.get(i));
			this.attacker.getUnitSpecificAttacks().get(i).setRange(this.weaponRanges.get(i));
		}
		this.attacker.notifyAttacksChanged();
	}

	private void orderCrew(final boolean in) {
		final CAbility order = this.attacker.getAbilityByRawcode(War3ID.fromString(in ? "Azbu" : "Azsd"));
		if (!in) {
			this.attacker.order(this.world.game,
					new COrderNoTarget(0, order.getHandleId(), OrderIds.standdown, false), false);
			return;
		}
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnits())) {
			if (unit.getTypeId().equals(CREW)) {
				this.attacker.order(this.world.game, new COrderTargetWidget(0, order.getHandleId(), OrderIds.smart,
						unit.getHandleId(), false), false);
			}
		}
	}

	private static Map<String, Interruption> interruptions(final Weapon weapon) {
		final Consumer<CUnitAttack> nothing = attack -> {
		};
		final Map<String, Interruption> all = new LinkedHashMap<>();
		all.put("stun", state(StateModBuffType.STUN));
		all.put("sleep", state(StateModBuffType.SLEEPING));
		all.put("silence", state(StateModBuffType.DISABLE_SPELLS));
		all.put("polymorph", state(StateModBuffType.POLYMORPHED));
		all.put("weapon off", state(StateModBuffType.DISABLE_ATTACK_INDEX));
		all.put("pause", new Interruption(test -> test.attacker.pauseByScript(true, test.world.game),
				test -> test.attacker.pauseByScript(false, test.world.game)));
		all.put("loaded", new Interruption(test -> {
			test.attacker.setHidden(true);
			test.attacker.setPaused(true, test.world.game);
			test.attacker.setLoadedIn(test.target);
		}, test -> {
			test.attacker.setLoadedIn(null);
			test.attacker.setPointAndCheckUnstuck(test.attacker.getX(), test.attacker.getY(), test.world.game);
			test.attacker.setHidden(false);
			test.attacker.setPaused(false, test.world.game);
		}));
		all.put("other owner", new Interruption(test -> test.attacker.changeOwner(test.world.game, 2, true),
				test -> test.attacker.changeOwner(test.world.game, 0, true)));
		// two Peons shoot three times as fast, and the swings are told apart by half a second
		final float shortCooldown = weapon == Weapon.BURROW ? 1.5f : 0.5f;
		all.put("short cooldown", weapon(attack -> attack.setCooldownTime(shortCooldown), nothing));
		all.put("long cooldown", weapon(attack -> attack.setCooldownTime(2.5f), nothing));
		all.put("late damage point", weapon(attack -> attack.setAnimationDamagePoint(1f), nothing));
		all.put("other targets",
				new Interruption(test -> test.changeWeapon(attack -> attack.setTargetsAllowed(EnumSet.of(CTargetType.AIR))),
						InterruptedAttackTest::restoreWeapons));
		all.put("no reach", new Interruption(test -> test.changeWeapon(attack -> attack.setRange(10)),
				InterruptedAttackTest::restoreWeapons));
		if (weapon == Weapon.MINIMUM_RANGE) {
			// Walks up into its minimum range, where it has nothing to shoot at.
			all.remove("no reach");
		}
		if (weapon == Weapon.BURROW) {
			all.put("crew out", new Interruption(test -> test.orderCrew(false), test -> test.orderCrew(true)));
		}
		if ((weapon != null) && weapon.isBuilding()) {
			all.remove("loaded");
			return all;
		}
		all.put("unarmed type", type(OldSaveWorld.WEAKLING));
		all.put("worker type", type(OldSaveWorld.WORKER));
		return all;
	}

	private boolean shoots() {
		return (this.type == OldSaveWorld.ARCHER) || ((this.weapon != null) && this.weapon.data.contains("=500"));
	}

	private static OldSaveWorld newWorld() throws IOException {
		final StringBuilder units = new StringBuilder("[" + CREW + "]\n" + OldSaveWorld.FIGHTER
				+ "\nweapsOn=0\nacquire=0\ncargoSize=1\ntype=peon\n");
		for (final Weapon weapon : Weapon.values()) {
			units.append("[" + weapon.type() + "]\n" + OldSaveWorld.FIGHTER + "\n" + weapon.data + "\n");
		}
		return new OldSaveWorld(units.toString(), ABILITIES);
	}

	private void begin(final War3ID type) throws IOException {
		this.world = newWorld();
		this.type = type;
		this.target = this.world.game.createUnit(OldSaveWorld.WEAKLING, 1, 2300, 2000, 0);
		this.attacker = this.world.game.createUnit(type, 0, shoots() ? 1900 : 2210, 2000, 180);
		this.target.setMaximumLife(5000);
		this.target.setLife(this.world.game, 5000);
		this.target.pauseByScript(true, this.world.game);
		this.attacker.setAcquisitionRange(0);
		this.beside.clear();
		if (this.weapon != null) {
			for (int i = 0; i < 2; i++) {
				final CUnit unit = this.world.game.createUnit(OldSaveWorld.WEAKLING, 1, 2360 + (i * 50), 2000 + (i * 50), 0);
				unit.setMaximumLife(5000);
				unit.setLife(this.world.game, 5000);
				unit.pauseByScript(true, this.world.game);
				this.beside.add(unit);
			}
		}
		this.weaponTargets.clear();
		this.weaponRanges.clear();
		for (final CUnitAttack attack : this.attacker.getUnitSpecificAttacks()) {
			this.weaponTargets.add(attack.getTargetsAllowed());
			this.weaponRanges.add(attack.getRange());
		}
		if (this.weapon == Weapon.BURROW) {
			this.world.game.createUnit(CREW, 0, 1900, 2150, 0);
			this.world.game.createUnit(CREW, 0, 1900, 1850, 0);
		}
		this.world.step(10);
		if (this.weapon == Weapon.BURROW) {
			orderCrew(true);
			assertEquals(2, this.attacker.getCargoData().getCargoCount());
		}
		final int attack = this.attacker.getFirstAbilityOfType(CAbilityAttack.class).getHandleId();
		this.attacker.order(this.world.game, this.weapon == Weapon.ATTACK_GROUND
				? new COrderTargetPoint(0, attack, OrderIds.attackground, new AbilityPointTarget(2300, 2000), false)
				: new COrderTargetWidget(0, attack, OrderIds.attack, this.target.getHandleId(), false), false);
		this.attacker.setAcquisitionRange(600);
	}

	private Phase phase() {
		if (!((Collection<?>) TestObjects.get(this.world.game, "projectiles")).isEmpty()) {
			return Phase.FLIGHT;
		}
		if ((Integer) TestObjects.get(this.attacker.getAttackBehavior(), "damagePointLaunchTime") != 0) {
			return Phase.WIND_UP;
		}
		if ((Integer) TestObjects.get(this.attacker.getAttackBehavior(), "backSwingTime") != 0) {
			return Phase.BACKSWING;
		}
		return this.attacker.getCooldownEndTime() > this.world.game.getGameTurnTick() ? Phase.COOLDOWN : Phase.TURN;
	}

	private void goTo(final Phase phase) {
		for (int i = 0; phase() != phase; i++) {
			assertTrue(i < 200, "never in " + phase);
			this.world.step(1);
		}
		this.world.step(2);
		assertEquals(phase, phase());
		this.readyTime = readyTime();
		this.lives = lives();
		this.hitsOn = new int[this.lives.length];
		// The swing begun before is still to hit.
		this.swings = 1;
		this.hits = 0;
	}

	private float[] lives() {
		final float[] lives = new float[1 + this.beside.size()];
		lives[0] = this.target.getLife();
		for (int i = 1; i < lives.length; i++) {
			lives[i] = this.beside.get(i - 1).getLife();
		}
		return lives;
	}

	private double readyTime() {
		return this.attacker.getAttackBehavior() == null ? 0
				: (Double) TestObjects.get(this.attacker.getAttackBehavior(), "cooldownReadyTime");
	}

	private void step() {
		this.world.step(1);
		final double ready = readyTime();
		if (ready > (this.readyTime + 0.4)) {
			this.swings++;
		}
		this.readyTime = ready;
		final float[] now = lives();
		for (int i = 0; i < now.length; i++) {
			if (now[i] < (this.lives[i] - 1)) {
				this.hitsOn[i]++;
				this.hits = Math.max(this.hits, this.hitsOn[i]);
			}
		}
		this.lives = now;
	}

	private void saveAndLoad() throws IOException {
		final byte[] saved = this.world.save();
		final OldSaveWorld loaded = newWorld();
		loaded.load(saved, CReplay.FORMAT_VERSION);
		this.attacker = loaded.game.getUnit(this.attacker.getHandleId());
		this.target = loaded.game.getUnit(this.target.getHandleId());
		this.beside.replaceAll(unit -> loaded.game.getUnit(unit.getHandleId()));
		this.world = loaded;
	}

	private String run(final String name, final War3ID type, final Phase phase, final Interruption interruption,
			final Save save) throws IOException {
		begin(type);
		goTo(phase);
		if (save == Save.BEFORE) {
			saveAndLoad();
		}
		interruption.begin.accept(this);
		for (int i = 0; i < INTERRUPTED_STEPS; i++) {
			if ((save == Save.DURING) && (i == 3)) {
				saveAndLoad();
			}
			step();
		}
		interruption.end.accept(this);
		if (save == Save.AFTER) {
			saveAndLoad();
		}
		for (int i = 0; i < (STEPS_AFTER / 2); i++) {
			step();
		}
		final int hitsBefore = this.hits;
		for (int i = STEPS_AFTER / 2; i < STEPS_AFTER; i++) {
			step();
		}
		assertTrue(this.hits <= this.swings, name + ": " + this.hits + " hits of " + this.swings + " swings");
		assertTrue(this.hits > hitsBefore, name + ": the attack does not go on");
		return this.world.describe();
	}

	private void checkAll(final War3ID type, final Phase... phases) throws IOException {
		for (final Map.Entry<String, Interruption> interruption : interruptions(this.weapon).entrySet()) {
			for (final Phase phase : phases) {
				final String name = interruption.getKey() + " in " + phase;
				final String expected = run(name, type, phase, interruption.getValue(), Save.NEVER);
				for (final Save save : this.weapon == null ? EnumSet.of(Save.BEFORE, Save.DURING, Save.AFTER)
						: EnumSet.of(Save.DURING)) {
					assertEquals(expected, run(name, type, phase, interruption.getValue(), save),
							name + ", saved " + save);
				}
			}
		}
	}

	@Test
	void anInterruptedBlowGoesOnAndHitsOnce() throws IOException {
		checkAll(OldSaveWorld.SOLDIER, Phase.TURN, Phase.WIND_UP, Phase.BACKSWING, Phase.COOLDOWN);
	}

	@Test
	void anInterruptedShotGoesOnAndHitsOnce() throws IOException {
		checkAll(OldSaveWorld.ARCHER, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	private void checkAll(final Weapon weapon, final Phase... phases) throws IOException {
		this.weapon = weapon;
		checkAll(weapon.type(), phases);
	}

	@Test
	void aShotWithoutAMissileGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.INSTANT, Phase.TURN, Phase.WIND_UP, Phase.BACKSWING, Phase.COOLDOWN);
	}

	@Test
	void aSplashShotGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.SPLASH, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void aBouncingShotGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.BOUNCE, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void aShotThroughALineGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.LINE, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void artilleryOnTheGroundGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.ARTILLERY, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
		checkAll(Weapon.ARTILLERY_LINE, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void artilleryOrderedToThePointGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.ATTACK_GROUND, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void aSiegeUnitWithAMinimumRangeGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.MINIMUM_RANGE, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void aTowerWithSeveralTargetsGoesOnAndHitsEachOnce() throws IOException {
		checkAll(Weapon.TOWER_MANY_TARGETS, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
		assertTrue((this.hitsOn[1] > 1) && (this.hitsOn[2] > 1), "only one target");
	}

	@Test
	void aUnitWithTwoWeaponsGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.SECOND_WEAPON, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
		checkAll(Weapon.BOTH_WEAPONS, Phase.TURN, Phase.WIND_UP, Phase.COOLDOWN);
	}

	@Test
	void aTowerGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.TOWER, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void aBurrowGoesOnAndHitsOnce() throws IOException {
		checkAll(Weapon.BURROW, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
	}

	@Test
	void theOrbAndTheCriticalHitOfAnInterruptedSwingComeOnce() throws IOException {
		checkAll(Weapon.ORB, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
		checkAll(Weapon.CRITICAL_BLOW, Phase.TURN, Phase.WIND_UP, Phase.BACKSWING, Phase.COOLDOWN);
		checkAll(Weapon.CRITICAL_SHOT, Phase.TURN, Phase.WIND_UP, Phase.FLIGHT, Phase.COOLDOWN);
		checkAll(Weapon.BASH, Phase.TURN, Phase.WIND_UP, Phase.BACKSWING, Phase.COOLDOWN);
	}

	private static Map<String, Consumer<InterruptedAttackTest>> targetChanges() {
		final Map<String, Consumer<InterruptedAttackTest>> all = new LinkedHashMap<>();
		all.put("dies", test -> test.target.kill(test.world.game));
		all.put("removed", test -> test.world.game.removeUnit(test.target));
		all.put("hidden", test -> test.target.setHidden(true));
		all.put("invulnerable", test -> {
			test.target.addStateModBuff(new StateModBuff(StateModBuffType.INVULNERABLE, 1));
			test.target.computeUnitState(test.world.game, StateModBuffType.INVULNERABLE);
		});
		all.put("own unit now", test -> test.target.changeOwner(test.world.game, 0, true));
		return all;
	}

	/** The target of a swing is gone; the attacker turns to the ones beside it, and none of them is hit twice by it. */
	@Test
	void theAttackerGoesOnWhenTheTargetOfItsSwingIsGone() throws IOException {
		for (final Weapon weapon : Weapon.values()) {
			this.weapon = weapon;
			for (final Map.Entry<String, Consumer<InterruptedAttackTest>> change : targetChanges().entrySet()) {
				for (final Phase phase : EnumSet.of(Phase.WIND_UP, weapon == Weapon.BOTH_WEAPONS || !shoots()
						|| (weapon == Weapon.INSTANT) ? Phase.BACKSWING : Phase.FLIGHT)) {
					final String name = weapon + ", target " + change.getKey() + " in " + phase;
					String expected = null;
					for (final Save save : EnumSet.of(Save.NEVER, Save.AFTER)) {
						begin(weapon.type());
						goTo(phase);
						final float life = this.target.getLife();
						change.getValue().accept(this);
						if (save == Save.AFTER) {
							final CUnit gone = this.target;
							saveAndLoad();
							this.target = this.target == null ? gone : this.target;
						}
						for (int i = 0; i < STEPS_AFTER; i++) {
							step();
						}
						// An order may name an own unit, so it stands when the target becomes one.
						assertTrue(change.getKey().equals("own unit now") || ((this.hitsOn[1] + this.hitsOn[2]) > 0),
								name + ": the attacker stands still");
						assertTrue(Math.max(this.hitsOn[1], this.hitsOn[2]) <= (this.swings + 1), name);
						if (save == Save.NEVER) {
							expected = this.world.describe();
							assertTrue(this.target.isDead() || change.getKey().equals("own unit now") || (this.target.getLife() >= (life - 1))
									|| (phase == Phase.FLIGHT), name + ": the target was hit");
						}
						else {
							assertEquals(expected, this.world.describe(), name + ", saved " + save);
						}
					}
				}
			}
		}
	}
}
