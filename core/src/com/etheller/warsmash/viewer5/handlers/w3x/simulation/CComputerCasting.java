package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldOverlay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * The spells and items that the units of a computer player with a melee AI script use by themselves. The script never
 * orders them.
 *
 * Measured on 1.29: such a unit does not think of its spells at intervals like a creep does; it answers hits. Each hit
 * on one of the player's or his allies' units is an occasion for the unit itself (its protections, summons and items)
 * and for every unit of theirs around it (blasts and curses on the attacker, help for the victim). Each spell has its
 * own condition on the attacker, the victim and the number of units around. Spells on a unit leave one at a time for
 * the whole player, by the difficulty: one each 3 s (Easy), 1 s (Normal) or at once (Insane), and never two on the same
 * target.
 */
final class CComputerCasting {
	private static final int HELP_TICKS = CTimer.wholeSteps(0.5f);
	private static final int PERSON_HELP_TICKS = CTimer.wholeSteps(3f);
	private static final int BEAT_TICKS = CTimer.wholeSteps(0.5f);
	private static final int EASY_SPACING_TICKS = CTimer.wholeSteps(3f);
	private static final int NORMAL_SPACING_TICKS = CTimer.wholeSteps(1f);
	private static final int EASY_ITEM_TICKS = CTimer.wholeSteps(3.0f);
	private static final int NORMAL_ITEM_TICKS = CTimer.wholeSteps(1.0f);
	private static final int BLINK_AFTER_HURT_TICKS = CTimer.wholeSteps(5f);
	private static final int CLUSTER_ROCKETS_TARGETS = 3;
	private static final int FORKED_LIGHTNING_TARGETS = 4;
	// Monsoon and Stampede.
	private static final int STORM_TARGETS = 5;
	/** Measured on 1.29: two are too few for Silence. How many are enough is not known; three is a guess. */
	private static final int SILENCE_TARGETS = 3;
	private static final float LOW_LIFE = 400;
	private static final float FLIGHT_LIFE = 300;
	private static final float HALF = 0.5f;
	private static final float MELEE_REACH = 200;
	private static final float STRONG_DAMAGE_PER_SECOND = 14;
	// A unit with more mana than this is a caster worth keeping, not one to sacrifice.
	private static final float SACRIFICE_MANA = 50;

	private static final class Hit {
		private final CUnit victim;
		private final CUnit attacker;
		private final boolean attack;
		private final boolean callsOthers;
		private final boolean fromFullLife;
		// Below zero in a hit from a save made before this was kept: its victim's present life then has to do.
		@SavedDefault("-1")
		private final float lifeBefore;
		private final boolean harmless;
		// The buffs that the victim of a harmless hit had when it came; only such a hit has them.
		private final List<War3ID> buffsBefore;
		private float slack;

		private Hit(final CUnit victim, final CUnit attacker, final boolean attack, final boolean callsOthers,
				final boolean fromFullLife, final float lifeBefore, final List<War3ID> buffsBefore) {
			this.victim = victim;
			this.attacker = attacker;
			this.attack = attack;
			this.callsOthers = callsOthers;
			this.fromFullLife = fromFullLife;
			this.lifeBefore = lifeBefore;
			this.harmless = buffsBefore != null;
			this.buffsBefore = buffsBefore;
		}

		/** An occasion that hurt nobody: an enemy that came near or that the unit is sent against. */
		private static Hit without(final CUnit unit, final CUnit enemy) {
			return new Hit(unit, enemy, false, false, false, unit.getLife(), null);
		}

		/** An enemy that came near, noticed this far outside the range of the spell already. */
		private static Hit coming(final CUnit unit, final CUnit comer, final float slack) {
			final Hit hit = without(unit, comer);
			hit.slack = slack;
			return hit;
		}

		/** 1.29 asks for the answers before the damage is taken, so they see the life that the victim had then. */
		private float lifeOf(final CUnit unit) {
			return ((unit == this.victim) && (this.lifeBefore >= 0)) ? this.lifeBefore : unit.getLife();
		}

		/** Whether the unit still had the spell's buff when it was hit, so that nobody gives it back at once. */
		private boolean hadBuffOf(final CAbility ability, final CUnit unit) {
			if (!this.harmless || (unit != this.victim) || !(ability instanceof CAbilityAbilityBuilderGenericActive)) {
				return false;
			}
			final List<War3ID> buffIds = ((CAbilityAbilityBuilderGenericActive) ability).getBuffIds();
			return (buffIds != null) && !Collections.disjoint(this.buffsBefore, buffIds);
		}
	}

	private static final class Cast {
		private final CUnit caster;
		private final CAbility ability;
		private final int orderId;
		private final CUnit target;
		private final Hit hit;
		private final int queuedTick;
		// The cast of the same caster that this one waits for.
		private Cast after;

		private Cast(final CUnit caster, final CAbility ability, final int orderId, final CUnit target, final Hit hit,
				final int queuedTick) {
			this.caster = caster;
			this.ability = ability;
			this.orderId = orderId;
			this.target = target;
			this.hit = hit;
			this.queuedTick = queuedTick;
		}

		/** Another answer of the same step, one of the two to a hit that hurt nobody: neither replaces the other. */
		private boolean isApartFrom(final Cast other) {
			return (this.hit != null) && (other.hit != null) && (this.hit != other.hit)
					&& (this.queuedTick == other.queuedTick) && (this.hit.harmless || other.hit.harmless);
		}
	}

	/** An item a hero is about to use. */
	private static final class ItemUse {
		private final CUnit hero;
		private final CItem item;
		private final int dueTick;

		private ItemUse(final CUnit hero, final CItem item, final int dueTick) {
			this.hero = hero;
			this.item = item;
			this.dueTick = dueTick;
		}
	}

	/** What stands around a point, as the conditions of the area spells see it. */
	private static final class Around {
		private int allies;
		private int enemies;
		private int standingEnemies;
		private int enemyStructures;
		private int attackers;
		private int awakeAttackers;
		private int groundEnemies;
		private int groundStructures;
		private int enemiesWithMana;
	}

	private final List<Hit> hits = new ArrayList<>();
	private final List<Cast> waiting = new ArrayList<>();
	// Autocast answers that wait for their cooldown only, and those ordered and under way.
	private final List<Cast> cooling = new ArrayList<>();
	private final List<Cast> sent = new ArrayList<>();
	private final List<ItemUse> items = new ArrayList<>();
	private int[] nextCastTick = new int[0];
	private Cast[] lastCast = new Cast[0];
	private int players;

	private boolean isCasting(final int playerIndex) {
		return (this.players & (1 << playerIndex)) != 0;
	}

	/** A hit that did not kill the unit; the answers come at the end of the step, not inside the damage. */
	void onHit(final CUnit victim, final CSimulation game, final CUnit attacker, final boolean attack,
			final float damage) {
		if ((this.players == 0) || (attacker == null) || (attacker == victim)) {
			return;
		}
		// An attack that also does something to summoned units only (Feedback) is one hit, not two.
		final boolean called = removeHarmlessHit(victim, attacker);
		final float lifeBefore = victim.getLife() + damage;
		note(victim, game, attacker, attack, called, lifeBefore, null);
	}

	/** A hostile spell that would have hurt the unit if it were a summoned one (Dispel Magic) is a hit as well. */
	void onHarmlessHit(final CUnit victim, final CSimulation game, final CUnit attacker) {
		if ((this.players == 0) || (attacker == null) || (attacker == victim)) {
			return;
		}
		final List<War3ID> buffs = new ArrayList<>();
		for (final CAbility ability : victim.getAbilities()) {
			if (ability instanceof CBuff) {
				buffs.add(ability.getAlias());
			}
		}
		note(victim, game, attacker, false, false, victim.getLife(), buffs);
	}

	private boolean removeHarmlessHit(final CUnit victim, final CUnit attacker) {
		for (int i = 0; i < this.hits.size(); i++) {
			final Hit hit = this.hits.get(i);
			if (hit.harmless && (hit.victim == victim) && (hit.attacker == attacker)) {
				this.hits.remove(i);
				return hit.callsOthers;
			}
		}
		return false;
	}

	private void note(final CUnit victim, final CSimulation game, final CUnit attacker, final boolean attack,
			final boolean called, final float lifeBefore, final List<War3ID> buffsBefore) {
		final boolean callsOthers = called || (game.getGameTurnTick() >= victim.aggro.nextSpellHelpTick);
		if ((!callsOthers && !isCasting(victim.getPlayerIndex())) || game.getPlayer(victim.getPlayerIndex())
				.hasAlliance(attacker.getPlayerIndex(), CAllianceType.PASSIVE)) {
			return;
		}
		if (callsOthers) {
			victim.aggro.nextSpellHelpTick = game.getGameTurnTick()
					+ (isComputer(game, victim) ? HELP_TICKS : PERSON_HELP_TICKS);
		}
		this.hits.add(new Hit(victim, attacker, attack, callsOthers, lifeBefore >= victim.getMaximumLife(), lifeBefore,
				buffsBefore));
	}

	/** The computer player sends a unit of his against a target. */
	void onSent(final CSimulation game, final CUnit unit, final CUnit target) {
		if (isCasting(unit.getPlayerIndex())) {
			answer(game, unit, Hit.without(unit, target));
		}
	}

	void update(final CSimulation game) {
		this.players = 0;
		final int playerCount = game.getPlayers().size();
		for (int i = 0; i < playerCount; i++) {
			if (game.usesComputerCasting(i)) {
				this.players |= 1 << i;
			}
		}
		if (this.players == 0) {
			this.hits.clear();
			this.waiting.clear();
			this.cooling.clear();
			this.sent.clear();
			this.items.clear();
			return;
		}
		if (this.nextCastTick.length != playerCount) {
			this.nextCastTick = new int[playerCount];
			this.lastCast = new Cast[playerCount];
		}
		if (!this.hits.isEmpty()) {
			final List<Hit> answered = new ArrayList<>(this.hits);
			this.hits.clear();
			for (final Hit hit : answered) {
				answerHit(game, hit);
			}
		}
		castCooled(game);
		castWaiting(game);
		useDueItems(game);
	}

	private void answerHit(final CSimulation game, final Hit hit) {
		final CUnit victim = hit.victim;
		final CUnit attacker = hit.attacker;
		if (victim.isDead() || victim.isHidden() || victim.isRemovedFromGame() || attacker.isDead()
				|| attacker.isHidden() || attacker.isRemovedFromGame()) {
			return;
		}
		if (isCasting(victim.getPlayerIndex()) && isAble(victim)) {
			useItemsOnHit(game, hit);
			// Each spell is asked first as for a friend in need, and only then what it does for its own caster.
			answer(game, victim, hit);
			defend(game, hit);
		}
		if (hit.callsOthers) {
			callOthers(game, hit);
		}
	}

	private void callOthers(final CSimulation game, final Hit hit) {
		final CUnit victim = hit.victim;
		final float x = victim.getX();
		final float y = victim.getY();
		final float radius = helpRadius(game, victim);
		int helpers = 0;
		for (int i = 0, count = game.getPlayers().size(); i < count; i++) {
			if (isCasting(i) && victim.isUnitAlly(game.getPlayer(i))) {
				helpers |= 1 << i;
			}
		}
		if (helpers == 0) {
			return;
		}
		final CWorldCollision worldCollision = game.getWorldCollision();
		final List<CUnit> casters = worldCollision.beginFoundList();
		try {
			worldCollision.collectUnitsInRect(new Rectangle(x - radius, y - radius, radius * 2, radius * 2), ~helpers,
					casters);
			for (int i = 0, size = casters.size(); i < size; i++) {
				final CUnit unit = casters.get(i);
				if ((unit != victim) && ((helpers & (1 << unit.getPlayerIndex())) != 0) && unit.canReach(x, y, radius)) {
					answer(game, unit, hit);
				}
			}
		}
		finally {
			worldCollision.endFoundList(casters);
		}
	}

	private static boolean isComputer(final CSimulation game, final CUnit unit) {
		return game.getPlayer(unit.getPlayerIndex()).getController() == CMapControl.COMPUTER;
	}

	/** Measured on 1.29: the call of a computer player's unit reaches further than that of a person's. */
	private static float helpRadius(final CSimulation game, final CUnit victim) {
		final float radius = isComputer(game, victim) ? game.getGameplayConstants().getAICallForHelp() : 0;
		return (radius > 0) ? radius : game.getGameplayConstants().getCallForHelp();
	}

	private static boolean isAble(final CUnit unit) {
		return !unit.isDead() && !unit.isHidden() && !unit.isIllusion() && !unit.isPaused()
				&& !unit.isConstructingOrUpgrading() && !unit.isUnitType(CUnitTypeJass.STUNNED)
				&& !unit.isUnitType(CUnitTypeJass.SLEEPING);
	}

	static boolean mayCast(final CUnit unit) {
		return isAble(unit) && !isBusyCasting(unit);
	}

	/**
	 * Measured on 1.29: a unit on a move order walks on through the hits; it neither answers them nor helps. On the
	 * AI's own move (851988) it does answer them.
	 */
	private static boolean answersHits(final CUnit unit) {
		return mayCast(unit) && (unit.getCurrentOrderId() != OrderIds.move);
	}

	private static boolean isBusyCasting(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return (behavior != null) && (behavior.getBehaviorCategory() == CBehaviorCategory.SPELL);
	}

	static boolean isUsable(final CSimulation game, final CUnit unit, final CAbility ability,
			final int orderId) {
		final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(game, unit, unit.getPlayerIndex(), orderId, true, activation);
		return activation.isOk();
	}

	/** The order of a spell of the unit's own, 0 for anything else. */
	static int spellOrder(final CAbility ability) {
		if (!(ability instanceof GenericSingleIconActiveAbility) || ability.isDisabled()
				|| (ability.getItem() != null)) {
			return 0;
		}
		return ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
	}

	// What the unit that is hit does for itself.

	private void defend(final CSimulation game, final Hit hit) {
		final CUnit self = hit.victim;
		if (!answersHits(self)) {
			return;
		}
		// The list is read by index: a cast that begins at once ends the loop before it can change it.
		final List<CAbility> abilities = self.getAbilities();
		for (int i = 0; i < abilities.size(); i++) {
			final CAbility ability = abilities.get(i);
			final int orderId = spellOrder(ability);
			if (!isDefence(orderId) || !isUsable(game, self, ability, orderId)
					|| !defends(game, hit, ability, orderId)) {
				continue;
			}
			if (orderId == OrderIds.deathpact) {
				final CUnit sacrifice = pactSacrifice(game, hit, ability);
				if (sacrifice != null) {
					queue(new Cast(self, ability, orderId, sacrifice, hit, game.getGameTurnTick()));
				}
				continue;
			}
			final CUnit target = (orderId == OrderIds.massteleport) ? nearestHall(game, self) : null;
			if (((orderId != OrderIds.massteleport) || (target != null)) && self.order(game, orderId, target, true)) {
				return;
			}
		}
	}

	private static boolean isDefence(final int orderId) {
		switch (orderId) {
		case OrderIds.divineshield:
		case OrderIds.avatar:
		case OrderIds.mirrorimage:
		case OrderIds.windwalk:
		case OrderIds.metamorphosis:
		case OrderIds.massteleport:
		case OrderIds.waterelemental:
		case OrderIds.summonphoenix:
		case OrderIds.spiritofvengeance:
		case OrderIds.summongrizzly:
		case OrderIds.summonquillbeast:
		case OrderIds.summonwareagle:
		case OrderIds.lavamonster:
		case OrderIds.stomp:
		case OrderIds.thunderclap:
		case OrderIds.whirlwind:
		case OrderIds.immolation:
		case OrderIds.deathpact:
		case OrderIds.unyieldingguard:
		case OrderIds.heroicchallenge:
			return true;
		default:
			return false;
		}
	}

	private static boolean defends(final CSimulation game, final Hit hit, final CAbility ability,
			final int orderId) {
		final CUnit self = hit.victim;
		final CUnit attacker = hit.attacker;
		final float life = hit.lifeOf(self);
		final boolean enemyPlayer = !game.isNeutralPlayer(attacker.getPlayerIndex());
		switch (orderId) {
		case OrderIds.divineshield:
			return hit.attack && !self.isInvulnerable();
		case OrderIds.unyieldingguard:
		case OrderIds.heroicchallenge:
			return hit.attack;
		case OrderIds.avatar:
			return (life <= (self.getMaximumLife() * HALF)) && (attackTarget(self) != null);
		case OrderIds.mirrorimage:
			return enemyPlayer && ((self.getMana() >= self.getMaximumMana())
					|| (life <= (self.getMaximumLife() * HALF))
					|| (CCreepCastAbility.mayCastMirrorImage(self)
							&& (around(game, self, attacker.getX(), attacker.getY(), 500).attackers >= 3)));
		case OrderIds.windwalk:
			return isInDanger(self, life);
		case OrderIds.metamorphosis:
			return life < (self.getMaximumLife() * HALF);
		case OrderIds.massteleport:
			return life <= FLIGHT_LIFE;
		case OrderIds.summonphoenix:
			return enemyPlayer && !hasSummoned(game, self, ability);
		case OrderIds.spiritofvengeance:
			return enemyPlayer && hasCorpse(game, self, 900);
		case OrderIds.waterelemental:
		case OrderIds.summongrizzly:
		case OrderIds.summonquillbeast:
		case OrderIds.summonwareagle:
		case OrderIds.lavamonster:
			return enemyPlayer;
		case OrderIds.stomp:
		case OrderIds.thunderclap:
			return isStompWorth(game, self, ability, life < LOW_LIFE);
		case OrderIds.whirlwind:
			// Measured on 1.29: Mirror Image goes first, and at low life he whirls only among many. The enemies within his
			// attack range count, not those the storm would reach.
			return (attackTarget(self) != null)
					&& !(CCreepCastAbility.isReadyToCast(game, self, OrderIds.mirrorimage)
							&& CCreepCastAbility.mayCastMirrorImage(self))
					&& (around(game, self, self.getX(), self.getY(),
							attackRange(self)).groundEnemies >= ((life > LOW_LIFE) ? 1 : 4));
		case OrderIds.immolation:
			return aroundSelf(game, self, ability).groundEnemies >= 3;
		case OrderIds.deathpact:
			return life < self.getMaximumLife();
		default:
			return false;
		}
	}

	private static boolean isInDanger(final CUnit unit, final float life) {
		return (life < (unit.getMaximumLife() / 3f)) || (life < 200);
	}

	private static boolean isStompWorth(final CSimulation game, final CUnit self, final CAbility ability,
			final boolean ownLow) {
		final Around count = aroundSelf(game, self, ability);
		if (ownLow && (count.groundEnemies >= 2)) {
			return true;
		}
		return ((count.groundEnemies - count.groundStructures) >= 3) && (count.allies < count.attackers);
	}

	/**
	 * Death Pact takes the unit with the most life that the hero can still use, a summoned one before others; one that
	 * has mana only when his own life is nearly gone.
	 */
	private static CUnit pactSacrifice(final CSimulation game, final Hit hit, final CAbility ability) {
		final CUnit self = hit.victim;
		final float share = data(game, ability, AbilityFields.DATA_A);
		final float fixed = data(game, ability, AbilityFields.DATA_B);
		final float missing = self.getMaximumLife() - hit.lifeOf(self);
		final float useful = (fixed > 0) ? fixed : ((share > 0) ? (missing / share) : 0);
		final boolean dying = hit.lifeOf(self) < 300;
		final CUnit[] best = { null };
		game.getWorldCollision().enumUnitsInRange(self.getX(), self.getY(), range(ability), (unit) -> {
			if ((unit == self) || (unit.getPlayerIndex() != self.getPlayerIndex()) || isHero(unit)
					|| (!dying && (unit.getMana() > SACRIFICE_MANA)) || (unit.getLife() > useful)
					|| !isTarget(game, self, ability, OrderIds.deathpact, unit)) {
				return false;
			}
			final boolean summoned = unit.isUnitType(CUnitTypeJass.SUMMONED);
			final boolean bestSummoned = (best[0] != null) && best[0].isUnitType(CUnitTypeJass.SUMMONED);
			if ((best[0] == null) || (summoned && !bestSummoned)
					|| ((summoned == bestSummoned) && (unit.getLife() > best[0].getLife()))) {
				best[0] = unit;
			}
			return false;
		});
		return best[0];
	}

	// Items.

	private void useItemsOnHit(final CSimulation game, final Hit hit) {
		final CUnit hero = hit.victim;
		final CAbilityInventory inventory = hero.getInventoryData();
		if ((inventory == null) || isBusyCasting(hero)) {
			return;
		}
		for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
			final CItem item = inventory.getItemInSlot(slot);
			if (item == null) {
				continue;
			}
			for (final CAbility ability : inventory.getItemAbilities(item)) {
				if (isItemWorth(game, hit, ability)) {
					useLater(game, hero, slot, item);
					break;
				}
			}
		}
	}

	/** The computer takes a moment over its items: the longer, the easier it is. */
	private void useLater(final CSimulation game, final CUnit hero, final int slot, final CItem item) {
		final AIDifficulty difficulty = game.getPlayer(hero.getPlayerIndex()).getAIDifficulty();
		if (difficulty == AIDifficulty.INSANE) {
			useItem(game, hero, slot, null);
			return;
		}
		for (int i = 0; i < this.items.size(); i++) {
			final ItemUse use = this.items.get(i);
			if ((use.hero == hero) && (use.item == item)) {
				return;
			}
		}
		this.items.add(new ItemUse(hero, item, game.getGameTurnTick()
				+ ((difficulty == AIDifficulty.NEWBIE) ? EASY_ITEM_TICKS : NORMAL_ITEM_TICKS)));
	}

	private void useDueItems(final CSimulation game) {
		for (int i = 0; i < this.items.size(); i++) {
			final ItemUse use = this.items.get(i);
			if (game.getGameTurnTick() < use.dueTick) {
				continue;
			}
			this.items.remove(i--);
			final CAbilityInventory inventory = use.hero.getInventoryData();
			if (!isCasting(use.hero.getPlayerIndex()) || (inventory == null) || !isAble(use.hero)
					|| isBusyCasting(use.hero)) {
				continue;
			}
			for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
				if (inventory.getItemInSlot(slot) == use.item) {
					useItem(game, use.hero, slot, null);
					break;
				}
			}
		}
	}

	private static boolean isItemWorth(final CSimulation game, final Hit hit, final CAbility ability) {
		final CUnit hero = hit.victim;
		final float life = hit.lifeOf(hero);
		switch (itemKind(game, ability)) {
		case "AIhe":
		case "AIha":
			return (hero.getMaximumLife() - life) >= data(game, ability, AbilityFields.DATA_A);
		case "AIda":
			return true;
		case "AIvi":
			return isInDanger(hero, life);
		case "AIvu":
			return (life <= 100) && !hero.isInvulnerable();
		case "AIre":
		case "AIra":
			return life < 100;
		case "AIma":
		case "AImr":
			return hero.getMana() < 100;
		case "AIfs":
			return !game.isNeutralPlayer(hit.attacker.getPlayerIndex())
					&& (around(game, hero, hero.getX(), hero.getY(), 500).enemies > 2);
		default:
			return false;
		}
	}

	private static void useDispelItem(final CSimulation game, final CUnit hero, final CAbilityInventory inventory) {
		for (int slot = 0; slot < inventory.getItemCapacity(); slot++) {
			final CItem item = inventory.getItemInSlot(slot);
			if (item == null) {
				continue;
			}
			for (final CAbility ability : inventory.getItemAbilities(item)) {
				if ("AIdi".equals(itemKind(game, ability)) && isUsable(game, hero, ability,
						((GenericSingleIconActiveAbility) ability).getBaseOrderId())) {
					final CUnit target = dispelTarget(game, hero, ability, (other) -> true);
					if (target != null) {
						useItem(game, hero, slot, new AbilityPointTarget(target.getX(), target.getY()));
					}
					return;
				}
			}
		}
	}

	private static String itemKind(final CSimulation game, final CAbility ability) {
		final GameObject data = game.getAbilityData().getEditorData(ability.getAlias().asStringValue());
		final String code = (data == null) ? null : data.getField(AbilityFields.CODE);
		return (code == null) ? "" : code;
	}

	private static boolean useItem(final CSimulation game, final CUnit hero, final int slot,
			final AbilityTarget target) {
		return hero.order(game, OrderIds.itemUseFirst(game.getGameData().isUseNineItemInventory()) + slot, target, true);
	}

	/**
	 * A hero who is far away when his town is attacked goes back with Mass Teleport or a Scroll of Town Portal.
	 *
	 * @return true when he is on his way
	 */
	boolean teleportHome(final CSimulation game, final CUnit hero, final CUnit hall) {
		if (!isCasting(hero.getPlayerIndex()) || !mayCast(hero)) {
			return false;
		}
		final CAbility teleport = usableSpell(game, hero, OrderIds.massteleport);
		if ((teleport != null) && hero.order(game, OrderIds.massteleport, hall, true)) {
			return true;
		}
		final CAbilityInventory inventory = hero.getInventoryData();
		for (int slot = 0; (inventory != null) && (slot < inventory.getItemCapacity()); slot++) {
			final CItem item = inventory.getItemInSlot(slot);
			if (item == null) {
				continue;
			}
			for (final CAbility ability : inventory.getItemAbilities(item)) {
				if ("AItp".equals(itemKind(game, ability)) && useItem(game, hero, slot, hall)) {
					return true;
				}
			}
		}
		return false;
	}

	// What a unit does about an enemy that attacks one of its side.

	private void answer(final CSimulation game, final CUnit caster, final Hit hit) {
		final CUnit enemy = hit.attacker;
		final CUnit victim = hit.victim;
		boolean checked = false;
		final List<CAbility> abilities = caster.getAbilities();
		for (int i = 0; i < abilities.size(); i++) {
			final CAbility ability = abilities.get(i);
			final int orderId = spellOrder(ability);
			final boolean autocast = (orderId != 0) && isAutocastOn(ability);
			if (!autocast && !isAnswer(orderId)) {
				continue;
			}
			if (!checked) {
				if (!(answersHits(caster) || hasJustOrdered(game, caster)) || enemy.isUnitAlly(game.getPlayer(caster.getPlayerIndex()))
						|| !enemy.isVisible(game, caster.getPlayerIndex())) {
					return;
				}
				checked = true;
			}
			// An autocast spell is ordered while it cools down too.
			if (!(autocast && isCoolingDown(game, caster, ability)) && !isUsable(game, caster, ability, orderId)) {
				continue;
			}
			if ((victim == caster) && ((orderId == OrderIds.innerfire) || (orderId == OrderIds.bloodlust))) {
				// Measured: a Priest or Shaman who is hit strengthens himself, whichever spell casts itself.
				queueIf(hit, true, game, caster, ability, orderId, caster);
			}
			else if (autocast && (orderId != OrderIds.carrionscarabs)) {
				// 1.29 asks before the damage is taken, so the hit that wounds a healthy unit brings it no healing yet.
				final boolean helps = !hit.fromFullLife || ((orderId != OrderIds.heal) && (orderId != OrderIds.creepheal));
				// It does not wait its turn among the player's spells.
				if ((victim != caster) && !castAtOnce(hit, helps && !isBeingCast(game, caster, orderId, victim), game,
						caster, ability, orderId, victim)) {
					castAtOnce(hit, !isBeingCast(game, caster, orderId, enemy), game, caster, ability, orderId, enemy);
				}
			}
			else if (answerWith(game, caster, hit, ability, orderId)) {
				break;
			}
		}
	}

	/** Whether another caster of the player is on the way with the same spell for the same target. */
	private boolean isBeingCast(final CSimulation game, final CUnit caster, final int orderId, final CUnit target) {
		final Cast last = this.lastCast[caster.getPlayerIndex()];
		if ((last != null) && (last.caster != caster) && (last.orderId == orderId) && (last.target == target)
				&& isStillCasting(game, last)) {
			return true;
		}
		for (int i = 0; i < this.sent.size(); i++) {
			final Cast cast = this.sent.get(i);
			if ((cast.caster != caster) && (cast.caster.getPlayerIndex() == caster.getPlayerIndex())
					&& (cast.orderId == orderId) && (cast.target == target) && isStillCasting(game, cast)) {
				return true;
			}
		}
		return false;
	}

	private boolean castAtOnce(final Hit hit, final boolean condition, final CSimulation game, final CUnit caster,
			final CAbility ability, final int orderId, final CUnit target) {
		if (!condition || hit.hadBuffOf(ability, target) || !isTarget(game, caster, ability, orderId, target, hit)) {
			return false;
		}
		final Cast cast = new Cast(caster, ability, orderId, target, hit, game.getGameTurnTick());
		for (int i = this.cooling.size() - 1; i >= 0; i--) {
			if (this.cooling.get(i).caster == caster) {
				this.cooling.remove(i);
			}
		}
		if (isCoolingDown(game, caster, ability)) {
			this.cooling.add(cast);
		}
		else {
			send(game, cast);
		}
		return true;
	}

	private void send(final CSimulation game, final Cast cast) {
		if (!cast.caster.order(game, cast.orderId, cast.target, true)) {
			return;
		}
		for (int i = this.sent.size() - 1; i >= 0; i--) {
			final Cast earlier = this.sent.get(i);
			if ((earlier.caster == cast.caster) || !isStillCasting(game, earlier)) {
				this.sent.remove(i);
			}
		}
		this.sent.add(cast);
	}

	private void castCooled(final CSimulation game) {
		for (int i = 0; i < this.cooling.size(); i++) {
			final Cast cast = this.cooling.get(i);
			final CUnit caster = cast.caster;
			if (!caster.isDead() && isCoolingDown(game, caster, cast.ability)) {
				continue;
			}
			this.cooling.remove(i--);
			if (isCasting(caster.getPlayerIndex()) && answersHits(caster) && canStillCast(game, cast)) {
				send(game, cast);
			}
		}
	}

	private static boolean canStillCast(final CSimulation game, final Cast cast) {
		final CUnit caster = cast.caster;
		return !cast.ability.isDisabled() && caster.getAbilities().contains(cast.ability)
				&& isUsable(game, caster, cast.ability, cast.orderId)
				&& isTarget(game, caster, cast.ability, cast.orderId, cast.target, cast.hit);
	}

	/** A spell ordered in this very step has not begun: he answers the next hit as before. */
	private boolean hasJustOrdered(final CSimulation game, final CUnit caster) {
		for (int i = 0; i < this.sent.size(); i++) {
			final Cast cast = this.sent.get(i);
			if (cast.caster == caster) {
				return (cast.queuedTick == game.getGameTurnTick()) && (caster.getCurrentOrderId() == cast.orderId);
			}
		}
		return false;
	}

	/** The paced spell of a caster stays in the list while a spell that casts itself has him busy. */
	private boolean isAutocasting(final CSimulation game, final CUnit caster) {
		for (int i = 0; i < this.sent.size(); i++) {
			final Cast cast = this.sent.get(i);
			if (cast.caster == caster) {
				return isBusyCasting(caster) && isStillCasting(game, cast);
			}
		}
		return false;
	}

	private static boolean isAutocastOn(final CAbility ability) {
		if (!(ability instanceof CAutocastAbility)) {
			return false;
		}
		final AutocastType type = ((CAutocastAbility) ability).getAutocastType();
		return (type != null) && (type != AutocastType.NONE) && (type != AutocastType.NOAUTOCASTBEHAVIOR)
				&& (type != AutocastType.NOTARGET) && ((CAutocastAbility) ability).isAutoCastOn();
	}

	private static boolean isAnswer(final int orderId) {
		switch (orderId) {
		case OrderIds.valiantcharge:
		case OrderIds.batteringram:
		case OrderIds.sweepingstrike:
		case OrderIds.relentlesscleave:
		case OrderIds.holywrath:
		case OrderIds.heroicslash:
		case OrderIds.witheringfire:
		case OrderIds.apprehend:
		case OrderIds.mindcontrol:
		case OrderIds.headsplitter:
		case OrderIds.inspirecourage:
		case OrderIds.warcry:
		case OrderIds.thunderbolt:
		case OrderIds.firebolt:
		case OrderIds.thunderclap:
		case OrderIds.stomp:
		case OrderIds.shockwave:
		case OrderIds.impale:
		case OrderIds.carrionswarm:
		case OrderIds.breathoffire:
		case OrderIds.frostnova:
		case OrderIds.chainlightning:
		case OrderIds.fanofknives:
		case OrderIds.shadowstrike:
		case OrderIds.entanglingroots:
		case OrderIds.forceofnature:
		case OrderIds.manaburn:
		case OrderIds.hex:
		case OrderIds.polymorph:
		case OrderIds.banish:
		case OrderIds.cyclone:
		case OrderIds.sleep:
		case OrderIds.flamestrike:
		case OrderIds.deathanddecay:
		case OrderIds.carrionscarabs:
		case OrderIds.raisedead:
		case OrderIds.holybolt:
		case OrderIds.deathcoil:
		case OrderIds.healingwave:
		case OrderIds.frostarmor:
		case OrderIds.unholyfrenzy:
		case OrderIds.cripple:
		case OrderIds.spiritlink:
		case OrderIds.lightningshield:
		case OrderIds.purge:
		case OrderIds.ensnare:
		case OrderIds.antimagicshell:
		case OrderIds.absorb:
		case OrderIds.web:
		case OrderIds.possession:
		case OrderIds.devourmagic:
		case OrderIds.rejuvination:
		case OrderIds.roar:
		case OrderIds.bearform:
		case OrderIds.manaflareon:
		case OrderIds.invisibility:
		case OrderIds.controlmagic:
		case OrderIds.stasistrap:
		case OrderIds.voodoo:
		case OrderIds.ward:
		case OrderIds.locustswarm:
		case OrderIds.starfall:
		case OrderIds.howlofterror:
		case OrderIds.dreadlordinferno:
		case OrderIds.inferno:
		case OrderIds.rainofchaos:
		case OrderIds.summonphoenix:
		case OrderIds.waterelemental:
		case OrderIds.summongrizzly:
		case OrderIds.summonquillbeast:
		case OrderIds.lavamonster:
		case OrderIds.spiritwolf:
		case OrderIds.spiritofvengeance:
		case OrderIds.charm:
		case OrderIds.drain:
		case OrderIds.silence:
		case OrderIds.drunkenhaze:
		case OrderIds.unstableconcoction:
		case OrderIds.berserk:
		case OrderIds.healingward:
		case OrderIds.acidbomb:
		case OrderIds.soulburn:
		case OrderIds.clusterrockets:
		case OrderIds.forkedlightning:
		case OrderIds.monsoon:
		case OrderIds.stampede:
		case OrderIds.innerfire:
		case OrderIds.bloodlust:
			return true;
		default:
			return false;
		}
	}

	/** @return true when the caster has begun a cast, so that it answers with nothing else */
	private boolean answerWith(final CSimulation game, final CUnit caster, final Hit hit, final CAbility ability,
			final int orderId) {
		final CUnit enemy = hit.attacker;
		final CUnit victim = hit.victim;
		if (!game.isNeutralPlayer(enemy.getPlayerIndex())
				&& answerPlayerWith(game, caster, hit, ability, orderId)) {
			return true;
		}
		final boolean own = victim == caster;
		final float casterLife = hit.lifeOf(caster);
		final float victimLife = hit.lifeOf(victim);
		final boolean ownLow = own && (casterLife < LOW_LIFE);
		final boolean enemyHero = isHero(enemy);
		final float enemyLife = enemy.getLife();
		final float dataA = data(game, ability, AbilityFields.DATA_A);
		switch (orderId) {
		case OrderIds.valiantcharge:
		case OrderIds.batteringram:
		case OrderIds.sweepingstrike:
		case OrderIds.relentlesscleave:
		case OrderIds.holywrath:
		case OrderIds.heroicslash:
		case OrderIds.witheringfire:
		case OrderIds.apprehend:
			queueIf(hit, !enemy.isBuilding(), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.mindcontrol:
			queueIf(hit, !enemyHero && (enemyLife >= LOW_LIFE), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.headsplitter:
			return (attackTarget(caster) != null) && caster.order(game, orderId, null, true);
		case OrderIds.inspirecourage:
		case OrderIds.warcry:
			return (aroundSelf(game, caster, ability).attackers >= 2) && caster.order(game, orderId, null, true);
		case OrderIds.thunderbolt:
		case OrderIds.firebolt:
			queueIf(hit, enemyHero || (own && (((enemyLife >= (50 + dataA)) && (enemyLife <= (150 + dataA)))
					|| (ownLow && (enemyLife >= (0.6f * dataA))))), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.thunderclap:
		case OrderIds.stomp:
			return isStompWorth(game, caster, ability, false) && caster.order(game, orderId, null, true);
		case OrderIds.shockwave:
		case OrderIds.impale:
			queueIf(hit, aroundUnit(game, caster, enemy, ability).groundEnemies >= (ownLow ? 2 : 3), game, caster, ability,
					orderId, enemy);
			return false;
		case OrderIds.carrionswarm:
		case OrderIds.breathoffire: {
			final Around count = aroundUnit(game, caster, enemy, ability);
			queueIf(hit, (count.attackers >= (ownLow ? 2 : 3)) && (count.awakeAttackers == count.attackers), game, caster,
					ability, orderId,
					enemy);
			return false;
		}
		case OrderIds.acidbomb:
		case OrderIds.soulburn:
			queueIf(hit, own && enemyHero, game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.clusterrockets:
		case OrderIds.forkedlightning:
		case OrderIds.monsoon:
		case OrderIds.stampede:
			queueIf(hit, own && isCrowdWorth(game, caster, enemy, ability, orderId), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.frostnova:
			queueIf(hit, enemyHero || ((enemyLife >= dataA)
					&& (aroundUnit(game, caster, enemy, ability).attackers >= (ownLow ? 1 : 3))), game, caster, ability,
					orderId, enemy);
			return false;
		case OrderIds.chainlightning: {
			final int wanted = (enemyHero || ownLow) ? 1
					: Math.min((int) data(game, ability, AbilityFields.DATA_B), (level(ability) <= 1) ? 3 : 4);
			queueIf(hit, (enemyLife >= dataA)
					&& ((wanted <= 1) || (aroundUnit(game, caster, enemy, ability).enemies >= wanted)), game, caster,
					ability, orderId, enemy);
			return false;
		}
		case OrderIds.fanofknives:
			return ((enemyHero && (enemyLife <= dataA) && caster.canReach(enemy, area(game, ability)))
					|| (aroundSelf(game, caster, ability).enemies >= (ownLow ? 1 : 3)))
					&& caster.order(game, orderId, null, true);
		case OrderIds.shadowstrike: {
			final float interval = Math.max(1, data(game, ability, AbilityFields.CASTING_TIME));
			final float total = data(game, ability, AbilityFields.DATA_E)
					+ (dataA * (duration(game, ability, enemy) / interval));
			queueIf(hit, enemyHero ? ((enemyLife >= total) && (enemyLife <= (total + 2000)))
					: ((enemyLife >= (total + 200)) && (enemyLife <= (total + 400))), game, caster, ability, orderId,
					enemy);
			return false;
		}
		case OrderIds.entanglingroots: {
			final float total = dataA * duration(game, ability, enemy);
			queueIf(hit, enemyHero
					|| (own && (casterLife <= 200) && (casterLife <= (caster.getMaximumLife() / 3f)))
					|| ((enemyLife >= (HALF * total)) && (enemyLife <= total)), game, caster, ability, orderId, enemy);
			return false;
		}
		case OrderIds.forceofnature:
			return !isFlying(enemy) && castOnTrees(game, caster, enemy, ability, orderId, ownLow ? 1 : (int) dataA);
		case OrderIds.manaburn:
			burnMana(hit, game, caster, ability, orderId);
			return false;
		case OrderIds.sleep:
			queueIf(hit, (enemyLife >= 100) && (enemyHero || ((enemyLife >= 200) && (own || (enemyLife >= 450))))
					&& (!game.isNeutralPlayer(enemy.getPlayerIndex()) || (level(ability) <= 1)
							|| (enemy.getUnitType().getLevel() >= 6))
					&& !enemy.isUnitType(CUnitTypeJass.SLEEPING)
					&& (around(game, caster, caster.getX(), caster.getY(), 1000).awakeAttackers >= 2), game, caster,
					ability, orderId, enemy);
			return false;
		case OrderIds.flamestrike:
			queueIf(hit, isBlastWorth(game, caster, enemy, ability), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.carrionscarabs:
			return !isFlying(enemy) && CCreepCastAbility.tryCorpseCast(game, caster, ability, orderId);
		case OrderIds.deathanddecay:
			queueIf(hit, enemy.isBuilding() && !enemy.getCurrentAttacks().isEmpty(), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.holybolt:
		case OrderIds.deathcoil:
			healOrStrike(game, caster, hit, ability, orderId, dataA);
			return false;
		case OrderIds.healingwave:
			// Measured: on any friend that is hit, hardly hurt or not.
			queueIf(hit, true, game, caster, ability, orderId, victim);
			return false;
		case OrderIds.frostarmor:
			queueIf(hit, (isHero(victim) || ((victimLife >= 100) && (attackTarget(victim) != enemy)))
					&& (attackTarget(enemy) == victim) && keepsManaForNova(game, caster, ability), game, caster, ability,
					orderId, victim);
			return false;
		case OrderIds.spiritlink:
			queueIf(hit, !own && (isHero(victim) || (victimLife >= 100)), game, caster, ability, orderId, victim);
			return false;
		case OrderIds.ensnare:
			queueIf(hit, (!enemyHero || (enemyLife < 300)) && (isFlying(enemy)
					|| (!game.isNeutralPlayer(enemy.getPlayerIndex())
							&& (((enemyLife <= 200) && (attackTarget(enemy) == null))
									|| ((enemyLife > 700) && (attackRange(enemy) <= MELEE_REACH))))), game, caster, ability,
					orderId, enemy);
			return false;
		case OrderIds.antimagicshell:
			queueIf(hit, isHero(victim), game, caster, ability, orderId, victim);
			return false;
		case OrderIds.absorb:
			queueIf(hit, !own && !isHero(victim) && (victimLife <= 100) && (victim.getMana() >= 10), game, caster,
					ability, orderId, victim);
			return false;
		case OrderIds.web:
		case OrderIds.controlmagic:
			queueIf(hit, true, game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.invisibility:
			queueIf(hit, isHero(victim) && isInDanger(victim, victimLife), game, caster, ability, orderId, victim);
			return false;
		case OrderIds.stasistrap:
			queueIf(hit, (aroundUnit(game, caster, victim, ability).enemies > 4)
					|| (own && (casterLife <= (HALF * caster.getMaximumLife()))), game, caster, ability, orderId,
					victim);
			return false;
		case OrderIds.healingward:
			queueIf(hit, hurtAllies(game, caster, area(game, ability), hit) >= 2, game, caster, ability, orderId, victim);
			return false;
		case OrderIds.voodoo: {
			final Around count = aroundSelf(game, caster, ability);
			return (count.allies >= 4) && (count.enemyStructures >= 1) && caster.order(game, orderId, null, true);
		}
		case OrderIds.spiritwolf: {
			if (isFlying(enemy) || hasSummoned(game, caster, ability)) {
				return false;
			}
			final Around count = around(game, caster, victim.getX(), victim.getY(), 500);
			return (count.groundEnemies >= 2) && (count.allies <= count.enemies)
					&& caster.order(game, orderId, null, true);
		}
		case OrderIds.drain:
			queueIf(hit, isDrainWorth(game, caster, casterLife, enemy, ability), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.raisedead:
			return !isFlying(enemy) && caster.order(game, orderId, null, true);
		case OrderIds.berserk:
			return own && caster.order(game, orderId, null, true);
		default:
			return false;
		}
	}

	/** The spells that a computer player's unit keeps for other players' units and never casts because of a creep. */
	private boolean answerPlayerWith(final CSimulation game, final CUnit caster, final Hit hit,
			final CAbility ability, final int orderId) {
		final CUnit enemy = hit.attacker;
		final CUnit victim = hit.victim;
		final float casterLife = hit.lifeOf(caster);
		final float victimLife = hit.lifeOf(victim);
		final boolean own = victim == caster;
		final boolean enemyHero = isHero(enemy);
		final float enemyLife = enemy.getLife();
		switch (orderId) {
		case OrderIds.hex:
		case OrderIds.banish:
			queueIf(hit, !enemyHero && (enemyLife > 450), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.cyclone:
			queueIf(hit, !enemyHero && (enemyLife > 400), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.polymorph:
			// Measured: not on a Footman, so a Sorceress keeps her own for Slow. Of the units without mana only the
			// strong ones are worth it.
			queueIf(hit, !enemyHero && ((enemy.getMana() >= 100)
					|| ((enemy.getMaximumMana() <= 0) && (enemyLife > 450))), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.unholyfrenzy:
			queueIf(hit, (damagePerSecond(victim) >= STRONG_DAMAGE_PER_SECOND)
					&& (victimLife >= (2 * data(game, ability, AbilityFields.DATA_B)
							* duration(game, ability, victim))), game, caster, ability, orderId, victim);
			return false;
		case OrderIds.cripple:
			queueIf(hit, (damagePerSecond(enemy) >= STRONG_DAMAGE_PER_SECOND)
					&& (enemyHero ? (enemyLife <= 100) : (enemyLife > 50)), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.lightningshield:
			if (!queueIf(hit, isShieldWorth(game, caster, casterLife, victim, ability, 1), game, caster, ability, orderId, victim)) {
				queueIf(hit, isShieldWorth(game, caster, casterLife, enemy, ability, 0), game, caster, ability, orderId, enemy);
			}
			return false;
		case OrderIds.purge:
			queueIf(hit, enemy.isUnitType(CUnitTypeJass.SUMMONED)
					? (enemyLife > (0.6f * data(game, ability, AbilityFields.DATA_C)))
					: (!hasBuff(enemy, false) && (attackRange(enemy) < MELEE_REACH)), game, caster, ability, orderId,
					enemy);
			return false;
		case OrderIds.possession:
			queueIf(hit, isPossessionWorth(caster, casterLife, enemy), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.devourmagic:
			if (!hasBuff(victim, false) || hasBuff(victim, true)
					|| !queueIf(hit, true, game, caster, ability, orderId, victim)) {
				queueIf(hit, (enemy.isUnitType(CUnitTypeJass.SUMMONED) || hasBuff(enemy, true))
						&& ((casterLife < 200) || (caster.getMana() < 100) || !hasBuff(enemy, false)), game, caster,
						ability, orderId, enemy);
			}
			return false;
		case OrderIds.rejuvination:
		case OrderIds.roar:
		case OrderIds.bearform:
			return druid(game, caster, hit, ability, orderId);
		case OrderIds.manaflareon:
			return (aroundSelf(game, caster, ability).enemiesWithMana >= 4) && caster.order(game, orderId, null, true);
		case OrderIds.ward:
			queueIf(hit, (around(game, caster, victim.getX(), victim.getY(), 600).enemies >= 5)
					|| (victimLife <= (HALF * victim.getMaximumLife())), game, caster, ability, orderId, victim);
			return false;
		case OrderIds.locustswarm:
			return (aroundSelf(game, caster, ability).attackers >= ((casterLife <= LOW_LIFE) ? 2 : 8))
					&& caster.order(game, orderId, null, true);
		case OrderIds.starfall:
			return (aroundSelf(game, caster, ability).enemies >= 5) && caster.order(game, orderId, null, true);
		case OrderIds.howlofterror: {
			final Around count = aroundSelf(game, caster, ability);
			return (((count.groundEnemies - count.groundStructures) >= 3) || (own && (casterLife < LOW_LIFE)))
					&& caster.order(game, orderId, null, true);
		}
		case OrderIds.dreadlordinferno:
		case OrderIds.inferno:
		case OrderIds.rainofchaos:
			queueIf(hit, isLandingWorth(game, caster, enemy, ability), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.summonphoenix:
			return !hasSummoned(game, caster, ability) && caster.order(game, orderId, null, true);
		case OrderIds.waterelemental:
		case OrderIds.summongrizzly:
		case OrderIds.summonquillbeast:
		case OrderIds.lavamonster:
			return ((around(game, caster, victim.getX(), victim.getY(), 500).enemies >= 3)
					|| (victimLife <= (HALF * victim.getMaximumLife()))) && caster.order(game, orderId, null, true);
		case OrderIds.spiritofvengeance:
			return hasCorpse(game, caster, 900) && caster.order(game, orderId, null, true);
		case OrderIds.charm:
			queueIf(hit, (enemyLife >= LOW_LIFE) || (own && (casterLife <= LOW_LIFE)), game, caster, ability, orderId,
					enemy);
			return false;
		case OrderIds.silence: {
			final Around count = aroundUnit(game, caster, enemy, ability);
			queueIf(hit, !enemyHero && (enemy.getMana() >= 75) && (enemyLife >= 100)
					&& ((count.enemies - count.enemyStructures) >= SILENCE_TARGETS), game, caster, ability, orderId, enemy);
			return false;
		}
		case OrderIds.drunkenhaze:
			queueIf(hit, !enemyHero && (enemy.getMana() >= 75) && (enemyLife >= 100), game, caster, ability, orderId, enemy);
			return false;
		case OrderIds.unstableconcoction:
			queueIf(hit, isFlying(enemy) && (casterLife <= 200), game, caster, ability, orderId, enemy);
			return false;
		default:
			return false;
		}
	}

	/**
	 * Holy Light and Death Coil heal the hurt friend first; with mana for three of them, or for himself, the caster
	 * strikes an enemy hero or a unit that the spell nearly kills.
	 */
	private void healOrStrike(final CSimulation game, final CUnit caster, final Hit hit, final CAbility ability,
			final int orderId, final float healing) {
		final CUnit enemy = hit.attacker;
		final CUnit victim = hit.victim;
		final float lastLife = (orderId == OrderIds.holybolt) ? 100 : 70;
		if ((victim != caster)
				&& queueIf(hit, isHurtBy(victim, hit.lifeOf(victim), healing, lastLife), game, caster, ability, orderId, victim)) {
			return;
		}
		if ((victim == caster) || (caster.getMana() >= (3 * manaCost(game, caster, ability)))) {
			final float damage = healing * HALF;
			queueIf(hit, isHero(enemy) || (((enemy.getLife() - 50) < damage) && ((enemy.getLife() - 20) > damage)), game,
					caster, ability, orderId, enemy);
		}
	}

	private static boolean isHurtBy(final CUnit unit, final float life, final float healing,
			final float lastLife) {
		final float missing = unit.getMaximumLife() - life;
		return (missing >= healing) || ((missing > 0) && (life <= lastLife));
	}

	private static boolean keepsManaForNova(final CSimulation game, final CUnit caster, final CAbility armor) {
		for (final CAbility ability : caster.getAbilities()) {
			if (spellOrder(ability) == OrderIds.frostnova) {
				return caster.getMana() >= (manaCost(game, caster, armor)
						+ manaCost(game, caster, ability));
			}
		}
		return true;
	}

	private static boolean isShieldWorth(final CSimulation game, final CUnit caster, final float casterLife,
			final CUnit target, final CAbility ability, final int alliesAllowed) {
		final Around count = aroundUnit(game, caster, target, ability);
		// The shielded unit itself is not hurt by its shield.
		final int friends = count.allies - (((alliesAllowed > 0) && !target.isInvulnerable()) ? 1 : 0);
		return (count.groundEnemies >= ((casterLife >= 100) ? 3 : 2)) && (friends <= 0);
	}

	/** A Banshee gives herself up for a unit that is worth more than what is left of her. */
	private static boolean isPossessionWorth(final CUnit caster, final float casterLife, final CUnit enemy) {
		boolean hasOtherSpells = false;
		for (final CAbility ability : caster.getAbilities()) {
			final int orderId = spellOrder(ability);
			hasOtherSpells |= (orderId == OrderIds.curse) || (orderId == OrderIds.antimagicshell);
		}
		if (!hasOtherSpells) {
			return casterLife < caster.getMaximumLife();
		}
		final int ownWorth = worth(caster);
		final int enemyWorth = worth(enemy);
		if ((casterLife > 150) && (ownWorth > enemyWorth)) {
			return false;
		}
		final float ownRate = (ownWorth == 0) ? 0 : ((2 * casterLife) / ownWorth);
		final float enemyRate = (enemyWorth == 0) ? 0 : (enemy.getLife() / enemyWorth);
		return (casterLife <= 75) || (ownRate < enemyRate);
	}

	private static int worth(final CUnit unit) {
		return unit.getUnitType().getGoldCost() + (2 * unit.getUnitType().getLumberCost());
	}

	private static boolean isDrainWorth(final CSimulation game, final CUnit caster, final float casterLife,
			final CUnit enemy, final CAbility ability) {
		final float seconds = duration(game, ability, enemy);
		return isDrainWorth(data(game, ability, AbilityFields.DATA_A) * seconds, enemy.getLife(),
				caster.getMaximumLife() - casterLife)
				|| isDrainWorth(data(game, ability, AbilityFields.DATA_B) * seconds, enemy.getMana(),
						caster.getMaximumMana() - caster.getMana());
	}

	/** The drain nearly empties the enemy, or the enemy has all that it takes and the caster can use it. */
	private static boolean isDrainWorth(final float drained, final float enemyHas, final float casterMisses) {
		return (drained > 0) && (((enemyHas >= (HALF * drained)) && (enemyHas <= drained))
				|| ((casterMisses >= drained) && (enemyHas >= drained)));
	}

	/** Druids of the Claw heal first, then roar, and turn into bears only when they can do neither. */
	private boolean druid(final CSimulation game, final CUnit caster, final Hit hit, final CAbility ability,
			final int orderId) {
		final CUnit enemy = hit.attacker;
		final CUnit victim = hit.victim;
		final float victimLife = hit.lifeOf(victim);
		final CAbility rejuvenation = usableSpell(game, caster, OrderIds.rejuvination);
		final boolean rejuvenates = (rejuvenation != null)
				&& isRejuvenationDue(game, rejuvenation, victim, victimLife);
		if (orderId == OrderIds.rejuvination) {
			queueIf(hit, rejuvenates, game, caster, ability, orderId, victim);
			return false;
		}
		if (rejuvenates) {
			return false;
		}
		final CAbility roar = usableSpell(game, caster, OrderIds.roar);
		final boolean roars = (roar != null) && hasCompanyToRoar(game, caster, roar);
		if (orderId == OrderIds.roar) {
			return roars && (enemy.getLife() >= 200) && !CCreepCastAbility.hasSpellBuff(ability, caster)
					&& !hit.hadBuffOf(ability, caster)
					&& caster.order(game, orderId, null, true);
		}
		return (rejuvenation == null) && (roar == null) && !hasRicherDruidNear(game, caster) && caster.order(game, orderId, null, true);
	}

	/** Roar is for at least three allies with an enemy about. */
	static boolean hasCompanyToRoar(final CSimulation game, final CUnit caster, final CAbility roar) {
		final Around count = aroundSelf(game, caster, roar);
		return (count.allies > 2) && (count.enemies > 0);
	}

	/** Whether the caster has a Rejuvenation it can cast and the hurt unit is one for it: that comes before Roar. */
	static boolean hasRejuvenationDue(final CSimulation game, final CUnit caster, final CUnit victim) {
		final CAbility rejuvenation = usableSpell(game, caster, OrderIds.rejuvination);
		return (rejuvenation != null) && isRejuvenationDue(game, rejuvenation, victim, victim.getLife());
	}

	private static boolean isRejuvenationDue(final CSimulation game, final CAbility rejuvenation, final CUnit victim,
			final float life) {
		return ((life <= 200) && (victim.getMaximumLife() >= 400) && (victim.getMaximumLife() <= 600))
				|| ((victim.getMaximumLife() - life) >= data(game, rejuvenation, AbilityFields.DATA_A));
	}

	private static CAbility usableSpell(final CSimulation game, final CUnit caster, final int orderId) {
		for (final CAbility ability : caster.getAbilities()) {
			if ((spellOrder(ability) == orderId) && isUsable(game, caster, ability, orderId)) {
				return ability;
			}
		}
		return null;
	}

	private static boolean hasRicherDruidNear(final CSimulation game, final CUnit caster) {
		final boolean[] found = { false };
		game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), 300, (unit) -> {
			found[0] |= (unit != caster) && !unit.isDead() && (unit.getPlayerIndex() == caster.getPlayerIndex())
					&& unit.getTypeId().equals(caster.getTypeId()) && (unit.getMana() > caster.getMana());
			return found[0];
		});
		return found[0];
	}

	private boolean burnMana(final Hit hit, final CSimulation game, final CUnit caster, final CAbility ability,
			final int orderId) {
		final float burn = data(game, ability, AbilityFields.DATA_A);
		final CPlayer player = game.getPlayer(caster.getPlayerIndex());
		final CUnit[] best = { null };
		game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(),
				range(ability) + caster.getUnitType().getCollisionSize(), (unit) -> {
					final boolean hero = isHero(unit);
					if ((unit.getMana() >= (hero ? Math.min(50, burn) : burn))
							&& !game.isNeutralPlayer(unit.getPlayerIndex()) && !unit.isUnitAlly(player)
							&& ((best[0] == null) || (hero && !isHero(best[0]))
									|| ((hero == isHero(best[0])) && (unit.getMana() > best[0].getMana())))
							&& isTarget(game, caster, ability, orderId, unit)) {
						best[0] = unit;
					}
					return false;
				});
		return (best[0] != null) && queueIf(hit, true, game, caster, ability, orderId, best[0]);
	}

	private static boolean castOnTrees(final CSimulation game, final CUnit caster, final CUnit enemy,
			final CAbility ability, final int orderId, final int wanted) {
		final float reach = range(ability);
		final CDestructable[] best = { null };
		final double[] bestDistance = { 0 };
		final int[] trees = { 0 };
		game.getWorldCollision().enumDestructablesInRange(enemy.getX(), enemy.getY(), reach + 200, (tree) -> {
			final double distance = tree.distance(enemy.getX(), enemy.getY());
			if (tree.isDead() || (tree.distance(caster.getX(), caster.getY()) > reach)
					|| !isPointTarget(game, caster, ability, orderId, tree.getX(), tree.getY())) {
				return false;
			}
			trees[0]++;
			if ((best[0] == null) || (distance < bestDistance[0])) {
				best[0] = tree;
				bestDistance[0] = distance;
			}
			return false;
		});
		return (best[0] != null) && (trees[0] >= wanted)
				&& caster.order(game, orderId, new AbilityPointTarget(best[0].getX(), best[0].getY()), true);
	}

	private static boolean isBlastWorth(final CSimulation game, final CUnit caster, final CUnit enemy,
			final CAbility ability) {
		final Around count = aroundUnit(game, caster, enemy, ability);
		return (count.standingEnemies >= 2) && ((2 * count.allies) <= count.enemies);
	}

	/**
	 * Measured: how many enemy units it takes, those standing by included, and which spells count the flying ones.
	 * Where they are counted is not: here within the spell's area around the attacker, like the other area spells.
	 */
	private static boolean isCrowdWorth(final CSimulation game, final CUnit caster, final CUnit enemy,
			final CAbility ability, final int orderId) {
		final Around count = aroundUnit(game, caster, enemy, ability);
		final int groundUnits = count.groundEnemies - count.groundStructures;
		switch (orderId) {
		case OrderIds.clusterrockets:
			return groundUnits >= CLUSTER_ROCKETS_TARGETS;
		case OrderIds.forkedlightning:
			return groundUnits >= FORKED_LIGHTNING_TARGETS;
		default:
			return (count.enemies - count.enemyStructures) >= STORM_TARGETS;
		}
	}

	private static boolean isLandingWorth(final CSimulation game, final CUnit caster, final CUnit enemy,
			final CAbility ability) {
		return !isFlying(enemy) && (aroundUnit(game, caster, enemy, ability).standingEnemies >= 2);
	}

	// What does not wait for a hit.

	/**
	 * Measured on 1.29: Blizzard and Rain of Fire are not an answer to a hit but to an enemy that comes within the
	 * spell's range, once each time he comes; Inferno and the spells kept for other players' units are an answer to
	 * both. A unit looks round every half second, each at its own step.
	 */
	private void lookAtComers(final CSimulation game, final CUnit unit) {
		if (((game.getGameTurnTick() + unit.getHandleId()) % BEAT_TICKS) != 0) {
			return;
		}
		final CUnitAggroState aggro = unit.aggro;
		findComerSpells(unit);
		if (aggro.spellRangeUnits == null) {
			return;
		}
		for (final Map.Entry<CAbility, List<CUnit>> entry : aggro.spellRangeUnits.entrySet()) {
			final CAbility ability = entry.getKey();
			final int orderId = spellOrder(ability);
			if (orderId == 0) {
				continue;
			}
			final List<CUnit> before = entry.getValue();
			final List<CUnit> now = new ArrayList<>();
			final float x = unit.getX();
			final float y = unit.getY();
			final float range = range(ability) + comerSlack(orderId);
			game.getWorldCollision().enumUnitsInRectReadOnly(
					new Rectangle(x - range, y - range, range * 2, range * 2), (other) -> {
						if (!other.isDead() && !other.isHidden() && other.canReach(x, y, range)) {
							now.add(other);
						}
						return false;
					}, 1 << unit.getPlayerIndex());
			if (now.equals(before)) {
				continue;
			}
			for (final CUnit comer : now) {
				if (!before.contains(comer) && !comer.isUnitAlly(game.getPlayer(unit.getPlayerIndex()))
						&& answersHits(unit) && isUsable(game, unit, ability, orderId)) {
					if (isPlayerComerSpell(orderId)) {
						if (!game.isNeutralPlayer(comer.getPlayerIndex())
								&& comer.isVisible(game, unit.getPlayerIndex())) {
							answerWith(game, unit, Hit.coming(unit, comer, comerSlack(orderId)), ability, orderId);
						}
						continue;
					}
					queueIf(null, ((orderId == OrderIds.blizzard) || (orderId == OrderIds.rainoffire))
							? isBlastWorth(game, unit, comer, ability)
							: isLandingWorth(game, unit, comer, ability), game, unit, ability, orderId, comer);
				}
			}
			before.clear();
			before.addAll(now);
		}
	}

	private static void findComerSpells(final CUnit unit) {
		final CUnitAggroState aggro = unit.aggro;
		final List<CAbility> abilities = unit.getAbilities();
		aggro.spellRangeAbilities = abilities.size();
		if (aggro.spellRangeUnits != null) {
			aggro.spellRangeUnits.keySet().removeIf((ability) -> !abilities.contains(ability));
		}
		for (int i = 0; i < abilities.size(); i++) {
			final CAbility ability = abilities.get(i);
			if ((ability instanceof GenericSingleIconActiveAbility)
					&& isComerSpell(((GenericSingleIconActiveAbility) ability).getBaseOrderId())) {
				aggro.addSpellRange(ability);
			}
		}
	}

	static boolean isComerSpell(final int orderId) {
		return (orderId == OrderIds.blizzard) || (orderId == OrderIds.rainoffire)
				|| (orderId == OrderIds.dreadlordinferno) || (orderId == OrderIds.inferno)
				|| isPlayerComerSpell(orderId);
	}

	/** Cast on a comer under the condition they have as an answer to a hit, and never because of a neutral unit. */
	private static boolean isPlayerComerSpell(final int orderId) {
		return (orderId == OrderIds.ensnare) || (orderId == OrderIds.cyclone);
	}

	/** How far outside the spell's range a comer is noticed already. */
	private static float comerSlack(final int orderId) {
		switch (orderId) {
		case OrderIds.ensnare:
			return 200f;
		case OrderIds.cyclone:
			return 100f;
		default:
			return 0f;
		}
	}

	/** The spells that the unit looks at by itself, each at its own interval. */
	void think(final CSimulation game, final CUnit unit) {
		if (!isCasting(unit.getPlayerIndex())) {
			return;
		}
		if (unit.acquisition.creepCastAfterWhirl) {
			unit.acquisition.creepCastAfterWhirl = false;
			if (isAble(unit) && CCreepCastAbility.tryCastAfterBladestorm(game, unit)) {
				return;
			}
		}
		lookAtComers(game, unit);
		final int beat = game.getGameTurnTick() + (unit.getHandleId() % BEAT_TICKS);
		if (((beat % BEAT_TICKS) != 0) || !isAble(unit)) {
			return;
		}
		final int beats = beat / BEAT_TICKS;
		if (isBusyCasting(unit)) {
			if ((beats % 6) == 0) {
				stopIdleChannel(game, unit, unit.getCurrentBehavior().getHighlightOrderId());
			}
			return;
		}
		if (((beats % 4) == 0) && (unit.getInventoryData() != null)) {
			useDispelItem(game, unit, unit.getInventoryData());
		}
		final List<CAbility> abilities = unit.getAbilities();
		for (int i = 0; i < abilities.size(); i++) {
			final CAbility ability = abilities.get(i);
			final int orderId = spellOrder(ability);
			final int interval = interval(orderId);
			if ((interval != 0) && ((beats % interval) == 0) && thinkOf(game, unit, ability, orderId)) {
				return;
			}
		}
	}

	private static int interval(final int orderId) {
		switch (orderId) {
		case OrderIds.blink:
			return 1;
		case OrderIds.replenishlife:
			return 3;
		case OrderIds.dispel:
		case OrderIds.disenchant:
		case OrderIds.manaburn:
		case OrderIds.resurrection:
		case OrderIds.animatedead:
		case OrderIds.darkritual:
			return 4;
		case OrderIds.holybolt:
		case OrderIds.tranquility:
			return 6;
		case OrderIds.unimmolation:
		case OrderIds.bearform:
		case OrderIds.unbearform:
			return 10;
		default:
			return 0;
		}
	}

	private boolean thinkOf(final CSimulation game, final CUnit unit, final CAbility ability, final int orderId) {
		if (orderId == OrderIds.unimmolation) {
			return (aroundSelf(game, unit, ability).groundEnemies < 3) && unit.order(game, orderId, null, true);
		}
		if ((orderId == OrderIds.bearform) || (orderId == OrderIds.unbearform)) {
			return isBear(unit, ability) && (unit.getMana() >= unit.getMaximumMana())
					&& unit.order(game, OrderIds.unbearform, null, true);
		}
		if (!isUsable(game, unit, ability, orderId)) {
			return false;
		}
		switch (orderId) {
		case OrderIds.replenishlife:
			return hasHurtAlly(game, unit, ability) && unit.order(game, orderId, null, true);
		case OrderIds.blink:
			return blinkAway(game, unit, ability, orderId);
		case OrderIds.manaburn:
			return burnMana(null, game, unit, ability, orderId);
		case OrderIds.dispel:
		case OrderIds.disenchant: {
			final CUnit target = dispelTarget(game, unit, ability,
					(other) -> isTarget(game, unit, ability, orderId, other));
			return (target != null) && queueIf(null, true, game, unit, ability, orderId, target);
		}
		case OrderIds.resurrection:
		case OrderIds.animatedead:
			return isRaisingWorth(game, unit, ability, orderId) && unit.order(game, orderId, null, true);
		case OrderIds.darkritual: {
			final CUnit sacrifice = ritualSacrifice(game, unit, ability, orderId);
			return (sacrifice != null) && queueIf(null, true, game, unit, ability, orderId, sacrifice);
		}
		case OrderIds.holybolt: {
			final CUnit hurt = (unit.getMana() >= unit.getMaximumMana()) ? mostHurtAlly(game, unit, ability, orderId)
					: null;
			return (hurt != null) && queueIf(null, true, game, unit, ability, orderId, hurt);
		}
		case OrderIds.tranquility:
			return isTranquilityWorth(game, unit, ability) && unit.order(game, orderId, null, true);
		default:
			return false;
		}
	}

	private static boolean isBear(final CUnit unit, final CAbility bearForm) {
		return (bearForm instanceof GenericSingleIconActiveAbility)
				&& ((GenericSingleIconActiveAbility) bearForm).isToggleOn();
	}

	/** Tranquility and Starfall are given up once there is nobody left for them at two looks in a row. */
	private static void stopIdleChannel(final CSimulation game, final CUnit unit, final int orderId) {
		if ((orderId != OrderIds.tranquility) && (orderId != OrderIds.starfall)) {
			return;
		}
		for (final CAbility ability : unit.getAbilities()) {
			if (spellOrder(ability) != orderId) {
				continue;
			}
			final boolean needed = (orderId == OrderIds.starfall) ? (aroundSelf(game, unit, ability).enemies > 0)
					: (hurtAllies(game, unit, area(game, ability)) > 0);
			unit.aggro.idleChannelLooks = needed ? 0 : (unit.aggro.idleChannelLooks + 1);
			if (unit.aggro.idleChannelLooks >= 2) {
				unit.aggro.idleChannelLooks = 0;
				unit.order(game, OrderIds.stop, null);
			}
			return;
		}
	}

	private static boolean blinkAway(final CSimulation game, final CUnit unit, final CAbility ability,
			final int orderId) {
		if (((game.getGameTurnTick() - unit.getLastHurtTick()) > BLINK_AFTER_HURT_TICKS)
				|| !(unit.getCurrentBehavior() instanceof CBehaviorMove) || (attackTarget(unit) != null)
				|| (unit.getCurrentOrder() == null) || (unit.getCurrentOrder().getOrderId() == OrderIds.attack)) {
			return false;
		}
		final AbilityTarget target = unit.getCurrentOrder().getTarget(game);
		if (target == null) {
			return false;
		}
		final float reach = data(game, ability, AbilityFields.DATA_A);
		final double distance = StrictMath.hypot(target.getX() - unit.getX(), target.getY() - unit.getY());
		return (distance > (0.6f * reach)) && (distance <= reach)
				&& unit.order(game, orderId, new AbilityPointTarget(target.getX(), target.getY()), true);
	}

	private static CUnit dispelTarget(final CSimulation game, final CUnit unit, final CAbility ability,
			final Predicate<CUnit> reach) {
		final float summonDamage = data(game, ability, AbilityFields.DATA_B);
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final CUnit[] found = { null };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), 700, (other) -> {
			final boolean worth = other.isUnitAlly(player) ? hasBuff(other, false)
					: (((other.isUnitType(CUnitTypeJass.SUMMONED) && (other.getLife() >= (0.6f * summonDamage)))
							|| hasBuff(other, true)) && other.isVisible(game, unit.getPlayerIndex()));
			if (worth && !other.isDead() && !other.isHidden() && reach.test(other)) {
				found[0] = other;
			}
			return found[0] != null;
		});
		return found[0];
	}

	private static boolean isRaisingWorth(final CSimulation game, final CUnit unit, final CAbility ability,
			final int orderId) {
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final int[] corpses = { 0 };
		final boolean[] strong = { false };
		game.getWorldCollision().enumCorpsesInRange(unit.getX(), unit.getY(), area(game, ability), (corpse) -> {
			if (corpse.isRaisable() && (corpse.getHeroData() == null) && !corpse.isUnitType(CUnitTypeJass.PEON)
					&& ((orderId != OrderIds.resurrection) || corpse.isUnitAlly(player))) {
				corpses[0]++;
				strong[0] |= corpse.getMaximumLife() >= 450;
			}
			return false;
		});
		if ((unit.getLife() <= LOW_LIFE) && (strong[0] || (corpses[0] >= 2))) {
			return true;
		}
		return (corpses[0] > 0) && (corpses[0] >= (int) data(game, ability, AbilityFields.DATA_A));
	}

	private static CUnit ritualSacrifice(final CSimulation game, final CUnit unit, final CAbility ability,
			final int orderId) {
		final float missing = unit.getMaximumMana() - unit.getMana();
		final float share = data(game, ability, AbilityFields.DATA_A);
		final CUnit[] best = { null };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), range(ability), (other) -> {
			if ((other != unit) && (other.getPlayerIndex() == unit.getPlayerIndex()) && !isHero(other)
					&& other.isUnitType(CUnitTypeJass.SUMMONED) && ((other.getLife() * share) <= missing)
					&& ((best[0] == null) || (other.getLife() > best[0].getLife()))
					&& isTarget(game, unit, ability, orderId, other)) {
				best[0] = other;
			}
			return false;
		});
		return best[0];
	}

	private static CUnit mostHurtAlly(final CSimulation game, final CUnit unit, final CAbility ability,
			final int orderId) {
		final float healing = data(game, ability, AbilityFields.DATA_A) * HALF;
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final CUnit[] best = { null };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), range(ability), (other) -> {
			final float missing = other.getMaximumLife() - other.getLife();
			if ((other != unit) && (missing >= healing) && other.isUnitAlly(player)
					&& ((best[0] == null) || (missing > (best[0].getMaximumLife() - best[0].getLife())))
					&& isTarget(game, unit, ability, orderId, other)) {
				best[0] = other;
			}
			return false;
		});
		return best[0];
	}

	private static boolean hasHurtAlly(final CSimulation game, final CUnit unit, final CAbility ability) {
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final boolean[] found = { false };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), area(game, ability), (other) -> {
			found[0] |= !other.isDead() && !other.isBuilding() && other.isUnitAlly(player)
					&& (other.getLife() < (other.getMaximumLife() - 1));
			return found[0];
		});
		return found[0];
	}

	private static int hurtAllies(final CSimulation game, final CUnit unit, final float radius) {
		return hurtAllies(game, unit, radius, Hit.without(unit, null));
	}

	private static int hurtAllies(final CSimulation game, final CUnit unit, final float radius, final Hit hit) {
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final int[] count = { 0 };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), radius, (other) -> {
			if (!other.isDead() && !other.isBuilding() && other.isUnitAlly(player)
					&& (hit.lifeOf(other) < (0.6f * other.getMaximumLife()))) {
				count[0]++;
			}
			return false;
		});
		return count[0];
	}

	/** Three badly hurt units, or a hero in danger with no enemy around. */
	private static boolean isTranquilityWorth(final CSimulation game, final CUnit unit, final CAbility ability) {
		final int hurt = hurtAllies(game, unit, area(game, ability));
		if ((hurt == 0) || (hurt >= 3)) {
			return hurt >= 3;
		}
		if (aroundSelf(game, unit, ability).enemies > 0) {
			return false;
		}
		final float interval = Math.max(0.1f, data(game, ability, AbilityFields.DATA_B));
		final float total = (data(game, ability, AbilityFields.DATA_A) / interval)
				* data(game, ability, AbilityFields.DURATION);
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final boolean[] hero = { false };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), area(game, ability), (other) -> {
			hero[0] |= !other.isDead() && isHero(other) && other.isUnitAlly(player)
					&& (other.getLife() < (0.6f * other.getMaximumLife()))
					&& ((other.getLife() < (0.3f * other.getMaximumLife()))
							|| ((other.getMaximumLife() - other.getLife()) >= total));
			return hero[0];
		});
		return hero[0];
	}

	// The casts on a unit, one at a time for a player.

	private static boolean isTarget(final CSimulation game, final CUnit caster, final CAbility ability,
			final int orderId, final CUnit target) {
		return isTarget(game, caster, ability, orderId, target, null);
	}

	private static boolean isTarget(final CSimulation game, final CUnit caster, final CAbility ability,
			final int orderId, final CUnit target, final Hit hit) {
		return !target.isDead() && !target.isHidden()
				&& caster.canReach(target, range(ability) + ((hit != null) ? hit.slack : 0f))
				&& !CCreepCastAbility.hasSpellBuff(ability, target)
				&& (isUnitTarget(game, caster, ability, orderId, target)
						|| isPointTarget(game, caster, ability, orderId, target.getX(), target.getY()));
	}

	private static boolean isUnitTarget(final CSimulation game, final CUnit caster, final CAbility ability,
			final int orderId, final CUnit target) {
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<>();
		if (ability instanceof CAutocastAbility) {
			((CAutocastAbility) ability).checkCanAutoTarget(game, caster, caster.getPlayerIndex(), orderId, target,
					receiver);
		}
		else {
			ability.checkCanTarget(game, caster, caster.getPlayerIndex(), orderId, true, target, receiver);
		}
		return receiver.isTargetable();
	}

	private static boolean isPointTarget(final CSimulation game, final CUnit caster, final CAbility ability,
			final int orderId, final float x, final float y) {
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> receiver = new BooleanAbilityTargetCheckReceiver<>();
		ability.checkCanTarget(game, caster, caster.getPlayerIndex(), orderId, true, new AbilityPointTarget(x, y),
				receiver);
		return receiver.isTargetable();
	}

	private boolean queueIf(final Hit hit, final boolean condition, final CSimulation game, final CUnit caster,
			final CAbility ability, final int orderId, final CUnit target) {
		if (!condition || ((hit != null) && hit.hadBuffOf(ability, target))
				|| !isTarget(game, caster, ability, orderId, target, hit)) {
			return false;
		}
		queue(new Cast(caster, ability, orderId, target, hit, game.getGameTurnTick()));
		return true;
	}

	/** A later spell of the same caster takes the place of the one that still waits. */
	private void queue(final Cast added) {
		int place = -1;
		Cast after = null;
		for (int i = 0; i < this.waiting.size(); i++) {
			final Cast cast = this.waiting.get(i);
			if (cast.caster == added.caster) {
				if (cast.isApartFrom(added)) {
					after = cast;
				}
				else {
					place = i;
				}
			}
			else if ((cast.target == added.target)
					&& (cast.caster.getPlayerIndex() == added.caster.getPlayerIndex())) {
				return;
			}
		}
		added.after = after;
		if (place >= 0) {
			this.waiting.set(place, added);
		}
		else {
			this.waiting.add(added);
		}
	}

	private void castWaiting(final CSimulation game) {
		final int tick = game.getGameTurnTick();
		for (int i = 0; i < this.waiting.size(); i++) {
			final Cast cast = this.waiting.get(i);
			final CUnit caster = cast.caster;
			final int playerIndex = caster.getPlayerIndex();
			if (isStillCasting(game, this.lastCast[playerIndex])) {
				// Measured on 1.29: the wait for the player's next spell on a unit counts from the last one's effect.
				this.nextCastTick[playerIndex] = tick + spacing(game.getPlayer(playerIndex).getAIDifficulty());
				continue;
			}
			this.lastCast[playerIndex] = null;
			if (tick < this.nextCastTick[playerIndex]) {
				continue;
			}
			if ((cast.after != null) && isBusyCasting(caster) && (caster.getCurrentOrderId() == cast.after.orderId)) {
				continue;
			}
			if (isAutocasting(game, caster)) {
				continue;
			}
			this.waiting.remove(i--);
			if (!isCasting(playerIndex) || !answersHits(caster) || !canStillCast(game, cast)) {
				continue;
			}
			// Measured on 1.29: the spells on the ground (Flame Strike, Blizzard, Inferno) are ordered on the unit as well.
			if (caster.order(game, cast.orderId, cast.target, true) || caster.order(game, cast.orderId,
					new AbilityPointTarget(cast.target.getX(), cast.target.getY()), true)) {
				this.nextCastTick[playerIndex] = tick + spacing(game.getPlayer(playerIndex).getAIDifficulty());
				this.lastCast[playerIndex] = cast;
			}
		}
	}

	/** Ordered and not yet taken effect: the spell's cooldown starts with its effect. */
	private static boolean isStillCasting(final CSimulation game, final Cast cast) {
		return (cast != null) && !cast.caster.isDead() && (cast.caster.getCurrentOrderId() == cast.orderId)
				&& !isCoolingDown(game, cast.caster, cast.ability);
	}

	/** A spell cools down under its own id, not under the code it is made from. */
	private static boolean isCoolingDown(final CSimulation game, final CUnit caster, final CAbility ability) {
		if (ability instanceof AbilityBuilderAbility) {
			return ((AbilityBuilderAbility) ability).getCooldownRemainingTicks(game, caster) > 0;
		}
		final War3ID key = (ability instanceof CAbilitySpellBase) ? ((CAbilitySpellBase) ability).getCooldownKey()
				: ability.getAlias();
		return caster.getCooldownRemainingTicks(game, key) > 0;
	}

	private static int spacing(final AIDifficulty difficulty) {
		if (difficulty == AIDifficulty.INSANE) {
			return 0;
		}
		return (difficulty == AIDifficulty.NEWBIE) ? EASY_SPACING_TICKS : NORMAL_SPACING_TICKS;
	}

	// The numbers that the conditions use.

	private static Around aroundSelf(final CSimulation game, final CUnit caster, final CAbility ability) {
		return around(game, caster, caster.getX(), caster.getY(), area(game, ability));
	}

	private static Around aroundUnit(final CSimulation game, final CUnit caster, final CUnit unit,
			final CAbility ability) {
		return around(game, caster, unit.getX(), unit.getY(), area(game, ability));
	}

	private static Around around(final CSimulation game, final CUnit caster, final float x, final float y,
			final float radius) {
		final Around count = new Around();
		final CPlayer player = game.getPlayer(caster.getPlayerIndex());
		game.getWorldCollision().enumUnitsInRange(x, y, radius, (unit) -> {
			if (unit.isDead() || unit.isHidden() || unit.isMagicImmune() || unit.getClassifications().contains(CUnitClassification.WARD)) {
				return false;
			}
			if (unit.isInvulnerable()) {
				return false;
			}
			if (unit.isUnitAlly(player)) {
				count.allies++;
				return false;
			}
			if (!unit.isVisible(game, caster.getPlayerIndex())) {
				return false;
			}
			count.enemies++;
			final boolean structure = unit.isBuilding();
			if (structure) {
				count.enemyStructures++;
			}
			if (!(unit.getCurrentBehavior() instanceof CBehaviorMove)) {
				count.standingEnemies++;
			}
			if (!isFlying(unit)) {
				count.groundEnemies++;
				if (structure) {
					count.groundStructures++;
				}
			}
			final boolean sleeping = unit.isUnitType(CUnitTypeJass.SLEEPING);
			if (!structure && !unit.isUnitType(CUnitTypeJass.PEON) && !unit.getCurrentAttacks().isEmpty()) {
				count.attackers++;
				if (!sleeping && !unit.isUnitType(CUnitTypeJass.STUNNED)) {
					count.awakeAttackers++;
				}
			}
			if (unit.getMana() > 20) {
				count.enemiesWithMana++;
			}
			return false;
		});
		return count;
	}

	static boolean isHero(final CUnit unit) {
		return (unit.getHeroData() != null) && !unit.isIllusion();
	}

	private static boolean isFlying(final CUnit unit) {
		return unit.isUnitType(CUnitTypeJass.FLYING);
	}

	private static CUnit attackTarget(final CUnit unit) {
		CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (!(behavior instanceof CBehaviorAttack) || (((CBehaviorAttack) behavior).getTarget() == null)) {
			return null;
		}
		return ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
	}

	private static float attackRange(final CUnit unit) {
		float range = 0;
		for (final CUnitAttack attack : unit.getCurrentAttacks()) {
			range = Math.max(range, attack.getRange());
		}
		return range;
	}

	private static float damagePerSecond(final CUnit unit) {
		float best = 0;
		for (final CUnitAttack attack : unit.getCurrentAttacks()) {
			if (attack.getCooldownTime() > 0) {
				best = Math.max(best, ((attack.getMinDamageDisplay() + attack.getMaxDamageDisplay()) * HALF)
						/ attack.getCooldownTime());
			}
		}
		return best;
	}

	private static boolean hasBuff(final CUnit unit, final boolean positive) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuff) && (((CBuff) ability).isPositive() == positive)
					&& ((CBuff) ability).isDispellable() && ((CBuff) ability).isMagic() && !((CBuff) ability).isAura()
					&& !((CBuff) ability).isTimedLifeBar()) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasSummoned(final CSimulation game, final CUnit caster, final CAbility ability) {
		final GameObject data = game.getAbilityData().getEditorData(ability.getAlias().asStringValue());
		final String unitId = data.getField(AbilityFields.UNIT_ID + level(ability));
		if ((unitId == null) || (unitId.length() != 4)) {
			return false;
		}
		final War3ID type = War3ID.fromString(unitId);
		for (final CUnit unit : game.getUnits()) {
			if ((unit.getPlayerIndex() == caster.getPlayerIndex()) && !unit.isDead()
					&& unit.getTypeId().equals(type)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasCorpse(final CSimulation game, final CUnit caster, final float radius) {
		final boolean[] found = { false };
		game.getWorldCollision().enumCorpsesInRange(caster.getX(), caster.getY(), radius, (corpse) -> {
			found[0] |= corpse.isRaisable();
			return found[0];
		});
		return found[0];
	}

	private static CUnit nearestHall(final CSimulation game, final CUnit hero) {
		CUnit best = null;
		for (final CUnit unit : game.getUnits()) {
			if ((unit.getPlayerIndex() == hero.getPlayerIndex()) && !unit.isDead()
					&& !unit.isConstructingOrUpgrading()
					&& unit.getClassifications().contains(CUnitClassification.TOWNHALL)
					&& ((best == null) || (hero.distance(unit) < hero.distance(best)))) {
				best = unit;
			}
		}
		return best;
	}

	private static int level(final CAbility ability) {
		return (ability instanceof CLevelingAbility) ? Math.max(1, ((CLevelingAbility) ability).getLevel()) : 1;
	}

	private static float data(final CSimulation game, final CAbility ability, final String field) {
		GameObject data = game.getAbilityData().getEditorData(ability.getAlias().asStringValue());
		if (data == null) {
			return 0;
		}
		if (ability instanceof AbstractCAbility) {
			data = ScriptFieldOverlay.of((AbstractCAbility) ability, data);
		}
		return data.getFieldAsFloat(field + level(ability), 0);
	}

	private static float duration(final CSimulation game, final CAbility ability, final CUnit target) {
		return data(game, ability, (isHero(target) || target.isUnitType(CUnitTypeJass.RESISTANT))
				? AbilityFields.HERO_DURATION
				: AbilityFields.DURATION);
	}

	private static int manaCost(final CSimulation game, final CUnit caster, final CAbility ability) {
		return CReleaseCheats.manaCost(game, caster, (int) data(game, ability, AbilityFields.MANA_COST));
	}

	private static float area(final CSimulation game, final CAbility ability) {
		final float area = CCreepCastAbility.getArea(ability);
		return (area > 0) ? area : data(game, ability, AbilityFields.AREA_OF_EFFECT);
	}

	private static float range(final CAbility ability) {
		return CCreepCastAbility.getCastRange(ability);
	}
}
