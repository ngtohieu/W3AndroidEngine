package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.ArrivalSpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.ArrivalWatch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** When a unit that casts by the creep rules thinks of its spells; what it casts then is {@link CCreepCastAbility}'s. */
final class CCreepCasting {
	// Measured (1.29): a creep thinks of its spells when it starts a fight, then once a second while it lasts
	// (Rain of Fire at once, Animate Dead and Devour about a second later once the attackers reach it).
	static final int CREEP_CAST_INTERVAL_TICKS = CTimer.wholeSteps(1.0f);

	private static final int HELP_TICKS = CTimer.wholeSteps(3.0f);
	private static final int HEAL_SCAN_TICKS = CTimer.wholeSteps(1.0f);
	private static final int HEAL_IDLE_SCAN_TICKS = CTimer.wholeSteps(3.0f);
	private static final float MUCH_LIFE = 450;
	private static final float CASTER_MANA = 100;
	private static final float ROAR_ENEMY_LIFE = 200;

	private CCreepCasting() {
	}

	/**
	 * A hit on a creep is an occasion for some spells of its own, each time, and of the creeps around that would help it,
	 * once in a while: Banish, Hex, Polymorph or Sleep on the attacker, Ensnare on one that flies, Chain Lightning and
	 * Purge, Roar, and Heal on the one that was hit. They come at the end of the step, not inside the damage.
	 */
	static void onHit(final CUnit victim, final CSimulation game, final CUnit attacker, final boolean attack,
			final float damage) {
		if ((attacker == null) || (attacker == victim) || !guardsCamp(game, victim)
				|| victim.isUnitAlly(game.getPlayer(attacker.getPlayerIndex()))) {
			return;
		}
		if (!mayCallOthers(game, victim) && !hasAnswer(victim)) {
			return;
		}
		// Heal is asked about the unit as it was before the hit: one that was whole gets none yet.
		final boolean wasHurt = (victim.getLife() + damage) < victim.getMaximumLife();
		game.runAfterStep(() -> answerHit(game, victim, attacker, attack, wasHurt));
	}

	private static boolean mayCallOthers(final CSimulation game, final CUnit victim) {
		return game.getGameTurnTick() >= victim.acquisition.nextCreepHelpTick;
	}

	/** Creeps that a script sends about, as in waves over the map, are at no camp. */
	private static boolean belongsToCamp(final CSimulation game, final CUnit creep) {
		return creep.isGuarding() && game.isNeutralAggressive(creep.getPlayerIndex())
				&& ((creep.orders.defaultBehavior == creep.getStopBehavior())
						|| (creep.orders.defaultBehavior == creep.getHoldPositionBehavior()));
	}

	private static boolean guardsCamp(final CSimulation game, final CUnit creep) {
		return belongsToCamp(game, creep) && (CUnitAggro.distanceFromGuardSpot(creep) <= game.getGameplayConstants().getMaxGuardDistance());
	}

	private static void answerHit(final CSimulation game, final CUnit victim, final CUnit attacker,
			final boolean attack, final boolean wasHurt) {
		if (victim.isDead() || victim.isHidden() || victim.isRemovedFromGame() || attacker.isDead()
				|| attacker.isHidden() || attacker.isRemovedFromGame()
				|| !guardsCamp(game, victim) || !attacker.isVisible(game, victim.getPlayerIndex())) {
			return;
		}
		answer(game, victim, attacker, victim, attack, wasHurt);
		// Many creeps of a camp hit in one step call once; the others call at their next hit.
		if (mayCallOthers(game, victim) && game.creepCamps().mayCall(game, victim)) {
			victim.acquisition.nextCreepHelpTick = game.getGameTurnTick() + HELP_TICKS;
			final List<CUnit> helpers = new ArrayList<>();
			game.getWorldCollision().enumUnitsInRange(victim.getX(), victim.getY(), helpRadius(game), (unit) -> {
				if ((unit != victim) && guardsCamp(game, unit) && hasSpell(unit, true)) {
					helpers.add(unit);
				}
				return false;
			});
			// Only one of them gets to cast at the attacker, so the order they are asked in decides who does.
			for (final CUnit helper : game.creepCamps().inOrder(helpers)) {
				answer(game, helper, attacker, victim, attack, wasHurt);
			}
		}
	}

	private static float helpRadius(final CSimulation game) {
		final float radius = game.getGameplayConstants().getCreepCallForHelp();
		return (radius > 0) ? radius : game.getGameplayConstants().getCallForHelp();
	}

	private static boolean hasAnswer(final CUnit victim) {
		return hasSpell(victim, false);
	}

	private static boolean hasSpell(final CUnit creep, final boolean helps) {
		final List<CAbility> abilities = creep.getAbilities();
		for (int i = 0; i < abilities.size(); i++) {
			final int orderId = CComputerCasting.spellOrder(abilities.get(i));
			if ((orderId == OrderIds.banish) || (orderId == OrderIds.hex) || (orderId == OrderIds.polymorph)
					|| (orderId == OrderIds.roar) || isAttackSpell(orderId) || (orderId == OrderIds.sleep)
					|| (helps ? (orderId == OrderIds.creepheal)
							: ((orderId == OrderIds.windwalk) || (orderId == OrderIds.ensnare)))) {
				return true;
			}
		}
		return false;
	}

	/** The first spell in the order of the creep's abilities that fits. */
	private static void answer(final CSimulation game, final CUnit creep, final CUnit enemy, final CUnit victim,
			final boolean attack, final boolean wasHurt) {
		boolean checked = false;
		final List<CAbility> abilities = creep.getAbilities();
		for (int i = 0; i < abilities.size(); i++) {
			final CAbility ability = abilities.get(i);
			final int orderId = CComputerCasting.spellOrder(ability);
			if (!isAnswer(game, orderId, enemy, victim, attack, creep != victim)) {
				continue;
			}
			if (!checked) {
				if (!CComputerCasting.mayCast(creep)) {
					return;
				}
				checked = true;
			}
			if (orderId == OrderIds.creepheal) {
				if (wasHurt && CCreepCastAbility.canTarget(game, creep, ability, orderId, victim)
						&& orderHeal(game, creep, ability, victim)) {
					creep.acquisition.creepHealCalled = true;
					return;
				}
			}
			else if (CComputerCasting.isUsable(game, creep, ability, orderId)
					&& tryAnswer(game, creep, ability, orderId, enemy, victim)) {
				return;
			}
		}
	}

	private static boolean tryAnswer(final CSimulation game, final CUnit creep, final CAbility ability,
			final int orderId, final CUnit enemy, final CUnit victim) {
		if (orderId == OrderIds.roar) {
			return tryRoar(game, creep, ability, victim);
		}
		if (orderId == OrderIds.windwalk) {
			return hasSwung(game, creep) && CCreepCastAbility.tryWindWalk(game, creep, ability);
		}
		if (orderId == OrderIds.ensnare) {
			return CCreepCastAbility.mayEnsnare(creep, attackTarget(creep), enemy)
					&& CCreepCastAbility.tryAnswer(game, creep, ability, orderId, enemy);
		}
		if (isAttackSpell(orderId)) {
			final CUnit target = attackTarget(creep);
			return hasSwung(game, creep) && CCreepCastAbility.tryEnemyCast(game, creep, ability, orderId,
					(target != null) ? target : enemy, false);
		}
		return ((orderId != OrderIds.sleep) || CCreepCastAbility.isSleepWorth(game, creep))
				&& CCreepCastAbility.tryAnswer(game, creep, ability, orderId, enemy);
	}

	private static boolean isAttackSpell(final int orderId) {
		return (orderId == OrderIds.chainlightning) || (orderId == OrderIds.purge);
	}

	/**
	 * Measured on 1.29: a creep that guards casts these only as an answer to a hit, not because it fights or an enemy
	 * arrives, and Cyclone never. Ensnare it casts on an enemy that arrives too, but not on a flyer that is just there.
	 */
	private static boolean isLeftToHits(final int orderId) {
		return isAttackSpell(orderId) || (orderId == OrderIds.sleep) || (orderId == OrderIds.cyclone);
	}

	/** Measured on 1.29: a creep answers a hit with its blasts and its Wind Walk only after its own first swing. */
	private static boolean hasSwung(final CSimulation game, final CUnit creep) {
		final CBehavior behavior = creep.orders.currentBehavior;
		return ((behavior instanceof CBehaviorAttack) && ((CBehaviorAttack) behavior).isAttackBegun())
				|| (game.getGameTurnTick() < creep.getCooldownEndTime());
	}

	private static boolean isAnswer(final CSimulation game, final int orderId, final CUnit enemy, final CUnit victim,
			final boolean attack, final boolean helps) {
		if (orderId == OrderIds.ensnare) {
			// One that is in a net already no longer counts as a flyer.
			return !helps && attack && enemy.isUnitType(CUnitTypeJass.FLYING);
		}
		if (isAttackSpell(orderId) || (orderId == OrderIds.sleep)) {
			return true;
		}
		if (orderId == OrderIds.windwalk) {
			// Measured on 1.29: of 3000 life at 900, 600 and 300, of 1200 only at about 390.
			return !helps && ((victim.getLife() * 3) <= victim.getMaximumLife());
		}
		if ((orderId == OrderIds.banish) || (orderId == OrderIds.hex)) {
			return isPlayersUnit(game, enemy) && (enemy.getLife() > MUCH_LIFE);
		}
		if (orderId == OrderIds.polymorph) {
			// A caster is worth it by the mana it has, any other unit by its life.
			return isPlayersUnit(game, enemy) && ((enemy.getMaximumMana() > 0) ? enemy.getMana() >= CASTER_MANA
					: enemy.getLife() > MUCH_LIFE);
		}
		if (orderId == OrderIds.roar) {
			return enemy.getLife() >= ROAR_ENEMY_LIFE;
		}
		return helps && (orderId == OrderIds.creepheal);
	}

	private static boolean tryRoar(final CSimulation game, final CUnit creep, final CAbility roar, final CUnit victim) {
		return !CCreepCastAbility.hasSpellBuff(roar, creep) && CComputerCasting.hasCompanyToRoar(game, creep, roar)
				&& !CComputerCasting.hasRejuvenationDue(game, creep, victim)
				&& creep.order(game, OrderIds.roar, null, true);
	}

	private static boolean isPlayersUnit(final CSimulation game, final CUnit enemy) {
		return !game.isNeutralPlayer(enemy.getPlayerIndex()) && !CComputerCasting.isHero(enemy);
	}

	/**
	 * Measured on 1.29: the Heal after one the creep was called to is ordered right behind it, though the spell cools
	 * down; the healer stands ready and heals when the cooldown ends. The later ones are ordered after the cooldown.
	 *
	 * @return true when the creep was ordered to heal
	 */
	private static boolean tryNextHeal(final CUnit self, final CSimulation game) {
		if (!self.acquisition.creepHealCalled) {
			return false;
		}
		final CBehavior behavior = self.orders.currentBehavior;
		final boolean healing = (behavior != null) && (behavior.getHighlightOrderId() == OrderIds.creepheal);
		if (healing && !(behavior.isInBackswing() && (behavior instanceof CBehaviorAbilityBuilderBase))) {
			return false;
		}
		self.acquisition.creepHealCalled = false;
		self.acquisition.nextCreepHealScanTick = 0;
		if (!healing) {
			return false;
		}
		for (final CAbility ability : self.abilities) {
			if (CComputerCasting.spellOrder(ability) == OrderIds.creepheal) {
				final CUnit target = findHurt(self, game, ability, true);
				if ((target == null) || !mayPay(game, self, ability)) {
					return false;
				}
				((CBehaviorAbilityBuilderBase) behavior).endBackswing(game);
				return (self.orders.currentBehavior == self.orders.defaultBehavior)
						&& orderHeal(game, self, ability, target);
			}
		}
		return false;
	}

	/**
	 * The creep's own look for somebody to heal: after each cooldown, less often while there is nobody. Measured on 1.29:
	 * it needs no fight, a creep made beside a wounded friend casts about 0.63 s later and then every 1.54 s while there is
	 * somebody to heal, and a fight that starts meanwhile changes nothing. Itself it heals only in a fight.
	 */
	private static boolean tryScannedHeal(final CUnit self, final CSimulation game, final CAbility heal,
			final boolean itself) {
		final int tick = game.getGameTurnTick();
		if ((tick < self.acquisition.nextCreepHealScanTick)
				|| !CComputerCasting.isUsable(game, self, heal, OrderIds.creepheal)) {
			return false;
		}
		final CUnit target = findHurt(self, game, heal, itself);
		if ((target == null) || !self.order(game, OrderIds.creepheal, target, true)) {
			return false;
		}
		self.acquisition.nextCreepHealScanTick = tick + HEAL_SCAN_TICKS;
		return true;
	}

	private static CUnit findHurt(final CUnit self, final CSimulation game, final CAbility heal,
			final boolean itself) {
		final CUnit target = CCreepCastAbility.findAlly(game, self, heal, OrderIds.creepheal, true, false, itself);
		if (target == null) {
			self.acquisition.nextCreepHealScanTick = game.getGameTurnTick() + HEAL_IDLE_SCAN_TICKS;
		}
		return target;
	}

	private static boolean isScannedHeal(final CSimulation game, final CUnit creep, final CAbility ability) {
		return (CComputerCasting.spellOrder(ability) == OrderIds.creepheal) && guardsCamp(game, creep);
	}

	private static boolean mayPay(final CSimulation game, final CUnit creep, final CAbility heal) {
		return creep.getMana() >= CReleaseCheats.manaCost(game, creep,
				((GenericSingleIconActiveAbility) heal).getUIManaCost());
	}

	/** Orders the Heal also while it cools down, which no other order may; the cast waits for the rest of it. */
	private static boolean orderHeal(final CSimulation game, final CUnit creep, final CAbility heal,
			final CUnit target) {
		// Only the Heal itself can wait for its cooldown, not another spell to which a map gives its order.
		if (!(heal instanceof AbilityBuilderAbility)
				|| (((AbilityBuilderAbility) heal).getCooldownRemainingTicks(game, creep) <= 0)) {
			return creep.order(game, OrderIds.creepheal, target, true);
		}
		if (!mayPay(game, creep, heal)) {
			return false;
		}
		creep.fireOrderEvents(game, new COrderTargetWidget(creep.getPlayerIndex(), heal.getHandleId(),
				OrderIds.creepheal, target.getHandleId(), false, true));
		creep.beginBehavior(game, heal.begin(game, creep, creep.getPlayerIndex(), OrderIds.creepheal, true, target), true);
		return true;
	}

	/**
	 * Creeps cast their spells by themselves while they fight (Devour, Animate Dead, War Stomp, Bloodlust, Slow...).
	 */
	static void tryCreepCast(final CUnit self, final CSimulation game) {
		final int tick = game.getGameTurnTick();
		if (self.acquisition.creepCastOpeningTick == Integer.MIN_VALUE) {
			self.acquisition.creepCastOpeningTick = tick + CCreepCastAbility.OPENING_CAST_DELAY_TICKS;
		}
		final boolean opening = !self.acquisition.creepCastOpened && (tick >= self.acquisition.creepCastOpeningTick);
		self.acquisition.creepCastOpened |= opening;
		tryCreepCast(self, game, opening);
	}

	private static void tryCreepCast(final CUnit self, final CSimulation game, final boolean opening) {
		if (self.acquisition.creepCastAfterWhirl) {
			self.acquisition.creepCastAfterWhirl = false;
			if (CCreepCastAbility.tryCastAfterBladestorm(game, self)) {
				return;
			}
		}
		final CUnit hitSource = self.takeHitCastSource(game.getGameTurnTick());
		if ((hitSource != null) && CCreepCastAbility.tryCastOnHitSource(game, self, hitSource)) {
			return;
		}
		final int tick = game.getGameTurnTick();
		final boolean look = isLookTick(self.acquisition, tick);
		// A creep watches the circle of its Ensnare whether it fights or not.
		final boolean watching = game.isNeutralAggressive(self.playerIndex);
		if (watching && look && tryArrivalCast(self, game, attackTarget(self))) {
			return;
		}
		if (watching && tryNextHeal(self, game)) {
			return;
		}
		CBehavior behavior = self.orders.currentBehavior;
		// The walk towards the unit it attacks counts too: a Doom Guard rains fire before the fight starts.
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (!(behavior instanceof CBehaviorAttack)) {
			self.acquisition.creepCastFighting = false;
			if (!watching && (self.acquisition.creepCastWatch != null)) {
				self.acquisition.creepCastWatch.reset();
			}
			if ((self.orders.currentBehavior == self.orders.defaultBehavior)
					&& CCreepCastAbility.hasActiveAbility(self, knownSpells(self))) {
				for (int i = 0; i < self.abilities.size(); i++) {
					final CAbility ability = self.abilities.get(i);
					if (!ability.isDisabled() && (isScannedHeal(game, self, ability)
							? tryScannedHeal(self, game, ability, false) : CCreepCastAbility.tryIdleCreepCast(game, self, ability))) {
						return;
					}
				}
			}
			return;
		}
		final CUnit target = behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
		if ((target == null) || target.isDead()) {
			return;
		}
		if (!watching && look && tryArrivalCast(self, game, target)) {
			return;
		}
		if (!self.acquisition.creepCastFighting) {
			self.acquisition.creepCastThinks = -1;
		}
		final boolean think = !self.acquisition.creepCastFighting || (tick >= self.acquisition.nextCreepCastTick);
		if (think) {
			self.acquisition.creepCastFighting = true;
			self.acquisition.nextCreepCastTick = tick + CREEP_CAST_INTERVAL_TICKS;
			self.acquisition.creepCastThinks++;
		}
		final boolean inAttackRange = ((CBehaviorAttack) behavior).isWithinRange(game);
		final boolean camp = watching && belongsToCamp(game, self);
		// A hero casts his summons and buffs before his other spells, not in the order of his ability list.
		final int passes = (self.getHeroData() != null) ? 2 : 1;
		for (int pass = 0; pass < passes; pass++) {
			if ((pass == 1) && CCreepCastAbility.isSummonPending(game, self, self.acquisition.creepCastThinks)) {
				return;
			}
			for (final CAbility ability : self.abilities) {
				if (ability.isDisabled() || ((passes == 2) && (CCreepCastAbility.castsFirst(game, self, ability) != (pass == 0)))) {
					continue;
				}
				if (think && (ability instanceof CCreepCastAbility)
						&& ((CCreepCastAbility) ability).tryCreepCast(game, self, target, inAttackRange)) {
					return;
				}
				final int orderId = CComputerCasting.spellOrder(ability);
				if (camp && (isLeftToHits(orderId) || ((orderId == OrderIds.ensnare) && !opening))) {
					continue;
				}
				if (isScannedHeal(game, self, ability) ? tryScannedHeal(self, game, ability, true)
						: CCreepCastAbility.tryCreepCastRule(game, self, ability, target, think, opening,
								self.acquisition.creepCastThinks)) {
					return;
				}
			}
		}
	}

	private static boolean tryArrivalCast(final CUnit self, final CSimulation game, final CUnit target) {
		final CAbility spell = CCreepCastAbility.findArrivalSpell(self, knownSpells(self));
		if (spell == null) {
			return false;
		}
		if (self.acquisition.creepCastWatch == null) {
			self.acquisition.creepCastWatch = new ArrivalWatch();
		}
		return CCreepCastAbility.tryArrivalCast(game, self, spell, target, self.acquisition.creepCastWatch);
	}

	private static ArrivalSpell knownSpells(final CUnit self) {
		if (self.acquisition.creepCastWatchSpell == null) {
			self.acquisition.creepCastWatchSpell = new ArrivalSpell();
		}
		return self.acquisition.creepCastWatchSpell;
	}

	/** The living unit the unit attacks or walks to attack, or null. */
	private static CUnit attackTarget(final CUnit self) {
		CBehavior behavior = self.orders.currentBehavior;
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (!(behavior instanceof CBehaviorAttack)) {
			return null;
		}
		final CUnit target = behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
		return ((target == null) || target.isDead()) ? null : target;
	}

	/** Whether this step is on the half second of the creep's age that its looks at a fight fall on. */
	private static boolean isLookTick(final CUnitAcquisitionState state, final int tick) {
		final int origin = (state.creepCastBeatOrigin != Integer.MIN_VALUE) ? state.creepCastBeatOrigin
				: ((state.creepCastOpeningTick != Integer.MIN_VALUE) ? (state.creepCastOpeningTick + 1) : Integer.MIN_VALUE);
		return (origin != Integer.MIN_VALUE) && (tick >= origin)
				&& (((tick - origin) % CCreepCastAbility.OPENING_CAST_BEAT_TICKS) == 0);
	}
}
