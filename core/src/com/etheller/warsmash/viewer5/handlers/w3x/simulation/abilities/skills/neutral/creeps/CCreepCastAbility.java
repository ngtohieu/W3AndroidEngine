package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityDashStrike;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityFrostNova;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CAbilityMirrorImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CBuffWhirlWindCaster;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * A spell that Neutral Hostile creeps cast by themselves while they fight, like the original game's creeps do.
 * Spells without a class of their own are cast by the rules of {@link #tryCreepCastRule}.
 */
public interface CCreepCastAbility {
	// Measured on 1.29: War Stomp and Slam wait until the creep fights and three enemies have their edge within the
	// area around its center; one, two, or a Footman with a Paladin get none.
	int AREA_CAST_MINIMUM_TARGETS = 3;
	// Measured on 1.29: every Flame Strike of a campaign hero had 2 to 5 enemies in its area; a lone Footman got none.
	int CAMPAIGN_FLAME_STRIKE_MINIMUM_TARGETS = 2;
	// Measured on 1.29 (Frost Revenant): Blizzard falls on a group of at least two enemies with no hero among them
	// while the creep stays out of the area, like Rain of Fire.
	int GROUP_CAST_MINIMUM_TARGETS = 2;
	// Measured on 1.29: a hero 160 to 250 from the group, out of the area, also keeps the Frost Revenant from casting.
	float GROUP_CAST_HERO_AREA_FACTOR = 2;
	float ATTACKER_SEARCH_RANGE = 1000;
	float HEAL_EXTRA_REACH = 300;
	float SELF_HEAL_LIFE_FRACTION = 0.55f;
	// Attacks up to this range count as melee (Murloc Mutant 100, Furbolg 100, Footman 90).
	int MELEE_RANGE = 128;
	// Measured on 1.29: a creep buffs itself (Bloodlust, Inner Fire) only from its third thought in a fight on, other
	// fighting allies already from the second.
	int SELF_BUFF_THINKS = 2;
	// Measured on 1.29: Ensnare is tried once, 0.45 s after the creep is made or woken by an ally's alert (an enemy that
	// walks up is then in reach; a creep that is idle or whose fight began later never casts it), and only when no
	// creep of the same owner has cast it in the second before: of Trappers made together only the first casts.
	int OPENING_CAST_DELAY_TICKS = CTimer.wholeSteps(0.45f);
	// Measured on 1.29: a creep that is ordered to attack later thinks of Ensnare on the next half second of its own age,
	// at once when the order falls on one.
	int OPENING_CAST_BEAT_TICKS = CTimer.wholeSteps(0.5f);
	int OPENING_CAST_SPACING_TICKS = CTimer.wholeSteps(1.0f);
	// Measured on 1.29: Ensnare is cast on an enemy that has come to within its cast range plus this far between the two
	// centers (an enemy 720 away was ensnared, one 738 away not yet).
	float ARRIVAL_REACH_EXTRA = 228;
	// The circle a creep watches for Ensnare reaches this far beyond its cast range, to the edge of the enemy.
	float WATCH_REACH_EXTRA = 200;
	// After a creep's spell at an enemy no creep of the player asks for another one this long, and
	// the enemy stays the caster's until the third beat after it.
	int ENEMY_SPELL_SPACING_TICKS = CTimer.wholeSteps(1.0f);
	int CLAIM_BEAT_TICKS = CTimer.wholeSteps(0.5f);
	int CLAIM_BEATS = 3;
	float FIREBOLT_LIFE_OVER_DAMAGE_MINIMUM = 50;
	float FIREBOLT_LIFE_OVER_DAMAGE_MAXIMUM = 150;
	int NOVA_MINIMUM_TARGETS = 3;
	int SLEEP_MINIMUM_ATTACKERS = 2;
	float ENSNARED_HERO_LIFE = 300;
	// Thinks after which a hero stops waiting for a summon he cannot cast yet.
	int SUMMON_WAIT_THINKS = 2;

	/**
	 * @param attackTarget the unit the creep is attacking
	 * @param inAttackRange whether that unit is within the creep's attack range
	 * @return true when the creep was ordered to cast
	 */
	boolean tryCreepCast(CSimulation game, CUnit creep, CUnit attackTarget, boolean inAttackRange);

	/** Whether a creep casts this spell by itself in a fight. */
	static boolean isCreepSpell(final CAbility ability) {
		return (ability instanceof CCreepCastAbility) || ((ability instanceof GenericSingleIconActiveAbility)
				&& (Rule.of(((GenericSingleIconActiveAbility) ability).getBaseOrderId()) != null));
	}

	/**
	 * Measured on 1.29: a hero waits for his summon (Feral Spirit, Summon Phoenix, Force of Nature) before his
	 * blasts and curses while it is ready, but only for the first seconds of the fight (Chain Lightning came 3 s after
	 * the wolves, Drain only after the Phoenix).
	 */
	static boolean isSummonPending(final CSimulation game, final CUnit hero, final int thinks) {
		if (thinks > SUMMON_WAIT_THINKS) {
			return false;
		}
		for (final CAbility ability : hero.getAbilities()) {
			if (ability.isDisabled() || !(ability instanceof GenericSingleIconActiveAbility)) {
				continue;
			}
			final int orderId = ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
			final Rule rule = Rule.of(game, hero, orderId);
			if ((rule == Rule.FIGHT) || (rule == Rule.TREE)) {
				final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
				ability.checkCanUse(game, hero, hero.getPlayerIndex(), orderId, true, activation);
				if (activation.isOk() && ((rule == Rule.FIGHT) || (findTree(game, hero, ability, orderId) != null))) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Measured on 1.29: a hero who was in a fight when Bladestorm began casts his fight spell (Mirror Image) in the
	 * very tick it ends, whether or not an enemy is still near.
	 */
	static boolean tryCastAfterBladestorm(final CSimulation game, final CUnit hero) {
		if (hero.isDead() || hero.isHidden()) {
			return false;
		}
		for (final CAbility ability : hero.getAbilities()) {
			if (ability.isDisabled() || !(ability instanceof GenericSingleIconActiveAbility)) {
				continue;
			}
			final int orderId = ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
			if (Rule.of(game, hero, orderId) == Rule.FIGHT) {
				final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
				ability.checkCanUse(game, hero, hero.getPlayerIndex(), orderId, true, activation);
				if (activation.isOk() && hero.order(game, orderId, null, true)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Measured on 1.29: a hero casts summons and armour spells before blasts and curses. */
	static boolean castsFirst(final CSimulation game, final CUnit hero, final CAbility ability) {
		if (!(ability instanceof GenericSingleIconActiveAbility)) {
			return false;
		}
		final Rule rule = Rule.of(game, hero, ((GenericSingleIconActiveAbility) ability).getBaseOrderId());
		return (rule == Rule.FIGHT) || (rule == Rule.TREE) || (rule == Rule.ARMOR) || (rule == Rule.SUMMON);
	}

	/**
	 * Measured on 1.29: buffs (Bloodlust, Inner Fire) go to an ally without them that is fighting or has an enemy coming at it, before the creep itself, Heal
	 * to the most hurt ally, Slow and Curse to an enemy attacking the creep's side, and other curses and blasts
	 * (Purge, Firebolt, Frost Nova, Chain Lightning, Shadow Strike, Life Drain) to the nearest enemy in reach; both
	 * kinds of enemy spells pick another enemy than the creep's own attack target when there is one.
	 *
	 * @return true when the creep was ordered to cast
	 */
	static boolean tryCreepCastRule(final CSimulation game, final CUnit creep, final CAbility ability,
			final CUnit attackTarget, final boolean think, final boolean opening, final int thinks) {
		if (!(ability instanceof GenericSingleIconActiveAbility)) {
			return false;
		}
		final GenericSingleIconActiveAbility spell = (GenericSingleIconActiveAbility) ability;
		final int orderId = spell.getBaseOrderId();
		if (isHitCastOrder(orderId) && !game.isCampaignAiPlayer(creep.getPlayerIndex())) {
			return false;
		}
		Rule rule = Rule.of(game, creep, orderId);
		// Measured on 1.29: a hero rains Blizzard on an enemy sent against him at once, hero or not, like Inferno, but
		// only once; he did not rain it again in 14 more seconds.
		boolean once = false;
		if ((rule == Rule.GROUP) && (creep.getHeroData() != null)) {
			if (creep.hasCastOnce(orderId)) {
				return false;
			}
			once = true;
			rule = Rule.ENEMY_FIRST;
		}
		// Measured on 1.29: a hero does not burn with Immolation or swarm with Carrion Swarm by himself, and he casts
		// nothing during Bladestorm.
		if ((creep.getHeroData() != null)
				&& ((rule == Rule.TOGGLE_ON) || (rule == Rule.ENEMY_LATE) || isWhirlingAround(creep))) {
			return false;
		}
		if ((rule == null) || ((rule == Rule.ENEMY_OPENING) ? !(opening || (think && (thinks >= 1)))
				: ((!rule.everyTick && !think) || (thinks < rule.minimumThinks)))) {
			return false;
		}
		final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(game, creep, creep.getPlayerIndex(), orderId, true, activation);
		if (!activation.isOk()) {
			return false;
		}
		final boolean cast = tryRuleCast(game, creep, ability, orderId, rule, attackTarget, thinks, opening);
		if (cast && once) {
			creep.markCastOnce(orderId);
		}
		return cast;
	}

	private static boolean tryRuleCast(final CSimulation game, final CUnit creep, final CAbility ability,
			final int orderId, final Rule rule, final CUnit attackTarget, final int thinks, final boolean opening) {
		switch (rule) {
		case AREA: {
			if (!isFighting(game, creep)) {
				return false;
			}
			return (countEnemiesInArea(game, creep, ability, creep) >= AREA_CAST_MINIMUM_TARGETS)
					&& creep.order(game, orderId, null, true);
		}
		case GROUP:
			return tryGroupCast(game, creep, ability, orderId, attackTarget, getArea(ability));
		case ALLY_BUFF:
		case ALLY_HEAL:
			return tryAllyCast(game, creep, ability, orderId, rule == Rule.ALLY_HEAL, false,
					thinks >= SELF_BUFF_THINKS);
		case TOGGLE_ON: {
			final float area = getArea(ability);
			final CPlayer player = game.getPlayer(creep.getPlayerIndex());
			final boolean[] enemy = { false };
			game.getWorldCollision().enumUnitsInRange(creep.getX(), creep.getY(), area + 128, (enumUnit) -> {
				if (!enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isUnitAlly(player)
						&& creep.canReach(enumUnit, area)) {
					enemy[0] = true;
					return true;
				}
				return false;
			});
			return enemy[0] && creep.order(game, orderId, null, true);
		}
		case ENEMY:
		case ENEMY_ATTACKING:
			return tryEnemyCast(game, creep, ability, orderId, attackTarget, rule == Rule.ENEMY_ATTACKING);
		case ENEMY_OPENING: {
			final CPlayer owner = game.getPlayer(creep.getPlayerIndex());
			final int tick = game.getGameTurnTick();
			if (opening && ((tick - owner.getLastCreepOpeningCastTick()) >= OPENING_CAST_SPACING_TICKS)
					&& tryEnemyCast(game, creep, ability, orderId, attackTarget, false, rule, CBehaviorTargetSpellBase.AUTO_CAST_REACH_SLACK)) {
				owner.setLastCreepOpeningCastTick(tick);
				return true;
			}
			// A flyer is ensnared at any later thought too.
			return (thinks >= 1) && tryEnemyCast(game, creep, ability, orderId, attackTarget, false,
					game.isNeutralAggressive(creep.getPlayerIndex()) ? Rule.ENEMY_AIR_WEAK : Rule.ENEMY_AIR);
		}
		case ENEMY_AIR:
		case ENEMY_RANGED:
		case ENEMY_FAERIE:
		case ENEMY_FIRST:
		case ENEMY_LATE:
			return tryEnemyCast(game, creep, ability, orderId, attackTarget, false, rule);
		case ENEMY_HERO:
			return tryEnemyCast(game, creep, ability, orderId, attackTarget, false, Rule.ENEMY_HERO)
					|| tryEnemyCast(game, creep, ability, orderId, attackTarget, false, Rule.ENEMY);
		case ARMOR:
			return tryAllyCast(game, creep, ability, orderId, false, false, true);
		case SELF_BUFF:
			return canTarget(game, creep, ability, orderId, creep) && creep.order(game, orderId, creep, true);
		case BLADESTORM:
			if (isReadyToCast(game, creep, OrderIds.mirrorimage) && mayCastMirrorImage(creep)) {
				return false;
			}
			// fall through
		case FIGHT:
			// Measured on 1.29: a hero casts Mirror Image again only when none of his images is left or once he has
			// whirled with Bladestorm since; with images alive he casts something else or nothing.
			if ((orderId == OrderIds.mirrorimage) && !mayCastMirrorImage(creep)) {
				return false;
			}
			// Measured on 1.29: the spell comes when an enemy reaches the caster, not when a ranged caster is already
			// in reach of its own target (Feral Spirit, Summon Phoenix).
			return isFighting(game, creep) && isHitInReach(game, creep) && creep.order(game, orderId, null, true);
		case SUMMON:
			return isFighting(game, creep) && creep.order(game, orderId, null, true);
		case SLEEP:
			return tryEnemyCast(game, creep, ability, orderId, attackTarget, true, Rule.ENEMY);
		case TREE:
			return isFighting(game, creep) && isHitInReach(game, creep) && tryTreeCast(game, creep, ability, orderId);
		case CORPSE_TARGET:
			return tryCorpseCast(game, creep, ability, orderId);
		case CORPSES: {
			// With no corpse near, the order would come to nothing and still take the turn of the creep's other spells.
			final BooleanAbilityTargetCheckReceiver<Void> corpses = new BooleanAbilityTargetCheckReceiver<Void>();
			ability.checkCanTargetNoTarget(game, creep, creep.getPlayerIndex(), orderId, true, corpses);
			if (!corpses.isTargetable()) {
				return false;
			}
			creep.order(game, new COrderNoTarget(creep.getPlayerIndex(), ability.getHandleId(), orderId, false, true),
					false, true);
			return true;
		}
		default:
			return false;
		}
	}

	/**
	 * Measured on 1.29: a healer heals a hurt ally as soon as an enemy is sent against that ally, before the fight
	 * reaches the healer itself (Draenei Disciple), and keeps healing without attacking. The Heal of a creep
	 * that guards its camp needs no enemy at all and does not come here.
	 */
	static boolean tryIdleCreepCast(final CSimulation game, final CUnit creep, final CAbility ability) {
		if (!(ability instanceof GenericSingleIconActiveAbility)) {
			return false;
		}
		final int orderId = ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
		final Rule rule = Rule.of(orderId);
		if ((rule != Rule.ALLY_HEAL) && (rule != Rule.ARMOR) && (rule != Rule.SELF_HEAL)) {
			return false;
		}
		final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(game, creep, creep.getPlayerIndex(), orderId, true, activation);
		if (!activation.isOk()) {
			return false;
		}
		if (rule == Rule.SELF_HEAL) {
			return trySelfHeal(game, creep, ability, orderId);
		}
		return tryAllyCast(game, creep, ability, orderId, rule == Rule.ALLY_HEAL, true, false);
	}

	/**
	 * Measured on 1.29 (Sasquatch Oracle): Rejuvenation goes on the creep itself at about half its life when an
	 * enemy is sent against it; once the creep fights it is not cast (Blue Dragonspawn Apprentice).
	 */
	static boolean trySelfHeal(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId) {
		if ((creep.getLife() > (creep.getMaximumLife() * SELF_HEAL_LIFE_FRACTION))
				|| !isAttacked(game, creep, game.getPlayer(creep.getPlayerIndex()))) {
			return false;
		}
		return canTarget(game, creep, ability, orderId, creep) && creep.order(game, orderId, creep, true);
	}


	static boolean tryGroupCast(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final CUnit attackTarget, final float area) {
		if ((attackTarget.getHeroData() != null) || creep.canReach(attackTarget, area)
				|| !creep.canReach(attackTarget, getCastRange(ability))) {
			return false;
		}
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		final EnumSet<CTargetType> targetsAllowed = getTargetsAllowed(ability);
		final int[] targets = { 0 };
		final boolean[] hero = { false };
		final float heroArea = area * GROUP_CAST_HERO_AREA_FACTOR;
		game.getWorldCollision().enumUnitsInRange(attackTarget.getX(), attackTarget.getY(), heroArea, (enumUnit) -> {
			if (!enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isUnitAlly(player)) {
				if (enumUnit.getHeroData() != null) {
					hero[0] |= enumUnit.canReach(attackTarget, heroArea);
				}
				else if (enumUnit.canReach(attackTarget, area)
						&& ((targetsAllowed == null) || enumUnit.canBeTargetedBy(game, creep, targetsAllowed))) {
					targets[0]++;
				}
			}
			return false;
		});
		if (hero[0] || (targets[0] < GROUP_CAST_MINIMUM_TARGETS)) {
			return false;
		}
		return creep.order(game, orderId, attackTarget, true);
	}

	/**
	 * Measured on 1.29: Force of Nature is aimed at the tree nearest to the caster, like the other summons once an
	 * enemy reaches him.
	 */
	static boolean tryTreeCast(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId) {
		final CDestructable tree = findTree(game, creep, ability, orderId);
		return (tree != null)
				&& creep.order(game, orderId, new AbilityPointTarget(tree.getX(), tree.getY()), true);
	}

	static CDestructable findTree(final CSimulation game, final CUnit creep, final CAbility ability,
			final int orderId) {
		final float range = getCastRange(ability);
		final CDestructable[] best = { null };
		final double[] bestDistance = { 0 };
		game.getWorldCollision().enumDestructablesInRange(creep.getX(), creep.getY(), range, (tree) -> {
			final double distance = tree.distance(creep.getX(), creep.getY());
			if (((best[0] == null) || (distance < bestDistance[0])) && !tree.isDead()) {
				final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> receiver = new BooleanAbilityTargetCheckReceiver<AbilityPointTarget>();
				ability.checkCanTarget(game, creep, creep.getPlayerIndex(), orderId, true,
						new AbilityPointTarget(tree.getX(), tree.getY()), receiver);
				if (receiver.isTargetable()) {
					best[0] = tree;
					bestDistance[0] = distance;
				}
			}
			return false;
		});
		return best[0];
	}

	/**
	 * Measured on 1.29: Carrion Beetles go to the nearest corpse in reach, so they come once something has died in
	 * the fight.
	 */
	static boolean tryCorpseCast(final CSimulation game, final CUnit creep, final CAbility ability,
			final int orderId) {
		final float range = getCastRange(ability);
		final CUnit[] best = { null };
		final double[] bestDistance = { 0 };
		game.getWorldCollision().enumCorpsesInRect(
				new Rectangle(creep.getX() - range, creep.getY() - range, range * 2, range * 2), (corpse) -> {
			if (creep.canReach(corpse, range)) {
				final double distance = creep.distance(corpse);
				if (((best[0] == null) || (distance < bestDistance[0]))
						&& canTarget(game, creep, ability, orderId, corpse)) {
					best[0] = corpse;
					bestDistance[0] = distance;
				}
			}
			return false;
		});
		return (best[0] != null) && creep.order(game, orderId, best[0], true);
	}

	/**
	 * Measured on 1.29: a campaign AI hero casts Holy Light only on an ally that is far from healthy (once in 100 s of
	 * a fight whose allies were topped up every second), while creeps heal at the first scratch.
	 */
	private static float healLimit(final CSimulation game, final CUnit creep, final int orderId) {
		return ((orderId == OrderIds.holybolt) && game.isCampaignAiPlayer(creep.getPlayerIndex())) ? 0.5f : 1f;
	}

	static boolean tryAllyCast(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final boolean heal, final boolean onlyAttacked, final boolean self) {
		final CUnit target = findAlly(game, creep, ability, orderId, heal, onlyAttacked, self);
		return (target != null) && creep.order(game, orderId, target, true);
	}

	static CUnit findAlly(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final boolean heal, final boolean onlyAttacked, final boolean self) {
		// a healer also walks to a hurt ally a little out of its reach
		final float range = getCastRange(ability) + (heal ? HEAL_EXTRA_REACH : 0);
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		final CUnit[] best = { null };
		final double[] bestValue = { 0 };
		if (onlyAttacked) {
			best[0] = bestAttackedAlly(game, creep, ability, orderId, heal, range, player);
		}
		else {
			game.getWorldCollision().enumUnitsInRange(creep.getX(), creep.getY(), range + 128, (enumUnit) -> {
				if ((enumUnit == creep) || enumUnit.isDead() || enumUnit.isHidden() || !enumUnit.isUnitAlly(player)
						|| !creep.canReach(enumUnit, range) || creep.isCastGivenUp(game, enumUnit)) {
					return false;
				}
				final double value;
				if (heal) {
					if (enumUnit.getLife() >= (enumUnit.getMaximumLife() * healLimit(game, creep, orderId))) {
						return false;
					}
					value = enumUnit.getLife() / enumUnit.getMaximumLife();
				}
				else {
					// Measured on 1.29: a paused ally is not buffed, though an enemy stands at it.
					if (enumUnit.isPaused() || (!isFighting(game, enumUnit) && !isAttacked(game, enumUnit, player))) {
						return false;
					}
					value = creep.distance(enumUnit);
				}
				if (((best[0] == null) || (value < bestValue[0]))
						&& canTarget(game, creep, ability, orderId, enumUnit)) {
					best[0] = enumUnit;
					bestValue[0] = value;
				}
				return false;
			});
		}
		CUnit target = best[0];
		if ((target == null) && self
				&& (heal ? (creep.getLife() < creep.getMaximumLife())
						: (isFighting(game, creep) || (Rule.of(orderId) == Rule.ARMOR)))
				&& canTarget(game, creep, ability, orderId, creep)) {
			target = creep;
		}
		return target;
	}

	/**
	 * The ally {@link #tryAllyCast} picks among those {@link #isAttacked}. A creep camp that piles up (a map that
	 * spawns waves nobody clears) has hundreds of allies in reach, and a walk around each of them for its attackers
	 * made every idle healer cost the square of the camp each step; the few attackers around are listed once instead,
	 * and each ally is tested against that list the way the walk tests a unit.
	 */
	private static CUnit bestAttackedAlly(final CSimulation game, final CUnit creep, final CAbility ability,
			final int orderId, final boolean heal, final float range, final CPlayer player) {
		final CWorldCollision collision = game.getWorldCollision();
		final List<CUnit> allies = new ArrayList<>();
		collision.enumUnitsInRange(creep.getX(), creep.getY(), range + 128, (enumUnit) -> {
			if ((enumUnit == creep) || enumUnit.isDead() || enumUnit.isHidden() || !enumUnit.isUnitAlly(player)
					|| !creep.canReach(enumUnit, range) || creep.isCastGivenUp(game, enumUnit)
					|| (heal && (enumUnit.getLife() >= (enumUnit.getMaximumLife() * healLimit(game, creep, orderId))))) {
				return false;
			}
			allies.add(enumUnit);
			return false;
		});
		if (allies.isEmpty()) {
			return null;
		}
		float minX = Float.POSITIVE_INFINITY;
		float minY = Float.POSITIVE_INFINITY;
		float maxX = Float.NEGATIVE_INFINITY;
		float maxY = Float.NEGATIVE_INFINITY;
		for (final CUnit ally : allies) {
			minX = Math.min(minX, ally.getX());
			minY = Math.min(minY, ally.getY());
			maxX = Math.max(maxX, ally.getX());
			maxY = Math.max(maxY, ally.getY());
		}
		// A little wider than the squares of the allies' walks, so that no rounding leaves out a unit on their edge.
		final float reach = ATTACKER_SEARCH_RANGE + 16;
		final Rectangle area = new Rectangle(minX - reach, minY - reach, (maxX - minX) + (reach * 2),
				(maxY - minY) + (reach * 2));
		final List<CUnit> attackers = new ArrayList<>();
		final List<Rectangle> attackerBounds = new ArrayList<>();
		collision.collectUnits(area, new CWorldCollision.UnitMatcher() {
			@Override
			public boolean quick(final CUnit enumUnit) {
				return attackedUnit(enumUnit) != null;
			}

			@Override
			public boolean exact(final CUnit enumUnit) {
				return !enumUnit.isDead() && !enumUnit.isUnitAlly(player);
			}
		}, attackers, attackerBounds);
		if (attackers.isEmpty()) {
			return null;
		}
		final Rectangle scratch = new Rectangle();
		CUnit best = null;
		double bestValue = 0;
		for (final CUnit ally : allies) {
			boolean attacked = false;
			for (int i = 0, n = attackers.size(); (i < n) && !attacked; i++) {
				final CUnit attacker = attackers.get(i);
				attacked = (attackedUnit(attacker) == ally) && CWorldCollision.inRange(attacker,
						attackerBounds.get(i), ally.getX(), ally.getY(), ATTACKER_SEARCH_RANGE, scratch);
			}
			if (!attacked) {
				continue;
			}
			final double value = heal ? ally.getLife() / ally.getMaximumLife() : creep.distance(ally);
			if (((best == null) || (value < bestValue)) && canTarget(game, creep, ability, orderId, ally)) {
				best = ally;
				bestValue = value;
			}
		}
		return best;
	}

	/** The unit the unit attacks or walks to attack, or null. */
	private static CUnit attackedUnit(final CUnit unit) {
		CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (!(behavior instanceof CBehaviorAttack)) {
			return null;
		}
		final AbilityTarget attackTarget = ((CBehaviorAttack) behavior).getTarget();
		return attackTarget == null ? null : attackTarget.visit(AbilityTargetVisitor.UNIT);
	}

	static boolean tryEnemyCast(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final CUnit attackTarget, final boolean onlyAttackers) {
		return tryEnemyCast(game, creep, ability, orderId, attackTarget, onlyAttackers, null);
	}

	static boolean tryEnemyCast(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final CUnit attackTarget, final boolean onlyAttackers, final Rule only) {
		return tryEnemyCast(game, creep, ability, orderId, attackTarget, onlyAttackers, only, 0);
	}

	static boolean tryEnemyCast(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final CUnit attackTarget, final boolean onlyAttackers, final Rule only, final float extraReach) {
		final boolean creepRules = game.isNeutralAggressive(creep.getPlayerIndex());
		final boolean gated = creepRules && isGated(orderId);
		if (gated && !isGateOpen(game, creep)) {
			return false;
		}
		final float range = getCastRange(ability) + extraReach;
		// Measured on 1.29: a creep that shoots from afar casts Faerie Fire only on flyers, one that fights in melee
		// on anyone.
		final Rule rule = ((only == Rule.ENEMY_FAERIE) && !isMelee(creep)) ? Rule.ENEMY_AIR : only;
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		final CUnit[] best = { null };
		final double[] bestDistance = { 0 };
		game.getWorldCollision().enumUnitsInRange(creep.getX(), creep.getY(), range + 128, (enumUnit) -> {
			if ((enumUnit == attackTarget) || enumUnit.isDead() || enumUnit.isHidden() || enumUnit.isUnitAlly(player)
					|| !creep.canReach(enumUnit, range) || (onlyAttackers && !isAttacking(game, enumUnit, player))
					|| !isRuleTarget(rule, enumUnit)) {
				return false;
			}
			final double distance = creep.distance(enumUnit);
			if (((best[0] == null) || (distance < bestDistance[0]))
					&& (!creepRules || isWorth(game, creep, ability, orderId, enumUnit))
					&& canTarget(game, creep, ability, orderId, enumUnit)
					&& isGroupedEnough(game, creep, ability, orderId, enumUnit)) {
				best[0] = enumUnit;
				bestDistance[0] = distance;
			}
			return false;
		});
		CUnit target = best[0];
		if ((target == null) && creep.canReach(attackTarget, range)
				&& (!onlyAttackers || isAttacking(game, attackTarget, player)) && isRuleTarget(rule, attackTarget)
				&& (!creepRules || isWorth(game, creep, ability, orderId, attackTarget))
				&& canTarget(game, creep, ability, orderId, attackTarget)
				&& isGroupedEnough(game, creep, ability, orderId, attackTarget)) {
			target = attackTarget;
		}
		if ((target == null) || (gated && isClaimed(game, creep, target))) {
			return false;
		}
		// Carrion Swarm and Crushing Wave are aimed at a point here; 1.29 creeps aim them at the unit.
		final boolean cast = creep.order(game, orderId, target, true)
				|| creep.order(game, orderId, new AbilityPointTarget(target.getX(), target.getY()), true);
		if (cast && gated) {
			claim(game, creep, target);
		}
		return cast;
	}

	/** Slow, Curse and Faerie Fire are autocast by a clock of their own and pass by the player's other spells. */
	private static boolean isGated(final int orderId) {
		final Rule rule = Rule.of(orderId);
		return (rule != Rule.ENEMY_ATTACKING) && (rule != Rule.ENEMY_FAERIE);
	}

	private static boolean isGateOpen(final CSimulation game, final CUnit creep) {
		return (game.getGameTurnTick() - game.getPlayer(creep.getPlayerIndex())
				.getLastCreepOpeningCastTick()) >= ENEMY_SPELL_SPACING_TICKS;
	}

	/** Whether the player's last spell at an enemy went to this one, was another creep's and still counts. */
	private static boolean isClaimed(final CSimulation game, final CUnit creep, final CUnit target) {
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		return (player.getLastCreepSpellTarget() == target.getHandleId())
				&& (player.getLastCreepSpellCaster() != creep.getHandleId())
				&& (game.getGameTurnTick() < ((Math.floorDiv(player.getLastCreepOpeningCastTick(), CLAIM_BEAT_TICKS)
						+ CLAIM_BEATS) * CLAIM_BEAT_TICKS));
	}

	private static void claim(final CSimulation game, final CUnit creep, final CUnit target) {
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		player.setLastCreepOpeningCastTick(game.getGameTurnTick());
		player.setLastCreepSpell(creep.getHandleId(), target.getHandleId());
	}

	/** A spell at an enemy with which the creep answers a hit, held back like the others while one was just cast. */
	static boolean tryAnswer(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final CUnit enemy) {
		if (!isGateOpen(game, creep) || isClaimed(game, creep, enemy)
				|| !canTarget(game, creep, ability, orderId, enemy) || !creep.order(game, orderId, enemy, true)) {
			return false;
		}
		claim(game, creep, enemy);
		return true;
	}

	/** Held back like the spells at enemies, and holds them back. */
	static boolean tryWindWalk(final CSimulation game, final CUnit creep, final CAbility ability) {
		if (!isGateOpen(game, creep) || hasSpellBuff(ability, creep)
				|| !creep.order(game, OrderIds.windwalk, null, true)) {
			return false;
		}
		claim(game, creep, creep);
		return true;
	}

	/** Measured on 1.29: Sleep needs two awake enemies with a weapon that attack; those that stand still do not count. */
	static boolean isSleepWorth(final CSimulation game, final CUnit creep) {
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		final int[] count = { 0 };
		game.getWorldCollision().enumUnitsInRange(creep.getX(), creep.getY(), ATTACKER_SEARCH_RANGE, (enumUnit) -> {
			if (!enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isUnitAlly(player)
					&& !enumUnit.isUnitType(CUnitTypeJass.SLEEPING) && !enumUnit.getCurrentAttacks().isEmpty()
					&& isAttackingOrApproaching(enumUnit, player)) {
				count[0]++;
			}
			return count[0] >= SLEEP_MINIMUM_ATTACKERS;
		});
		return count[0] >= SLEEP_MINIMUM_ATTACKERS;
	}

	/** The enemies the spell may hit that have their edge within its area around the unit, the unit itself too. */
	private static int countEnemiesInArea(final CSimulation game, final CUnit caster, final CAbility ability,
			final CUnit around) {
		final float area = getArea(ability);
		final EnumSet<CTargetType> targetsAllowed = getTargetsAllowed(ability);
		final CPlayer player = game.getPlayer(caster.getPlayerIndex());
		final int[] count = { 0 };
		game.getWorldCollision().enumUnitsInRange(around.getX(), around.getY(), area + 128, (enumUnit) -> {
			if ((enumUnit != caster) && !enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isUnitAlly(player)
					&& ((StrictMath.hypot(enumUnit.getX() - around.getX(), enumUnit.getY() - around.getY())
							- enumUnit.getUnitType().getCollisionSize()) <= area)
					&& ((targetsAllowed == null) || enumUnit.canBeTargetedBy(game, caster, targetsAllowed))) {
				count[0]++;
			}
			return false;
		});
		return count[0];
	}

	/** Whether the enemy has enough others by it for a Flame Strike of a campaign hero; any other spell needs none. */
	private static boolean isGroupedEnough(final CSimulation game, final CUnit caster, final CAbility ability,
			final int orderId, final CUnit enemy) {
		return (orderId != OrderIds.flamestrike) || (caster.getHeroData() == null)
				|| !game.isCampaignAiPlayer(caster.getPlayerIndex())
				|| (countEnemiesInArea(game, caster, ability, enemy) >= CAMPAIGN_FLAME_STRIKE_MINIMUM_TARGETS);
	}

	/** The conditions a creep's spell has on the enemy, apart from what it may target. */
	private static boolean isWorth(final CSimulation game, final CUnit creep, final CAbility ability,
			final int orderId, final CUnit enemy) {
		final boolean hero = enemy.getHeroData() != null;
		switch (orderId) {
		case OrderIds.firebolt: {
			if (hero || !(ability instanceof CAbilityThunderBolt)) {
				return true;
			}
			final float overDamage = enemy.getLife() - ((CAbilityThunderBolt) ability).getDamage();
			return (overDamage >= FIREBOLT_LIFE_OVER_DAMAGE_MINIMUM) && (overDamage <= FIREBOLT_LIFE_OVER_DAMAGE_MAXIMUM)
					&& (attackedUnit(enemy) == creep);
		}
		case OrderIds.frostnova: {
			if (hero || !(ability instanceof CAbilityFrostNova)) {
				return true;
			}
			final CAbilityFrostNova nova = (CAbilityFrostNova) ability;
			return (enemy.getLife() >= nova.getAreaDamage())
					&& (countArmedEnemies(game, creep, enemy, nova.getAreaOfEffect()) >= NOVA_MINIMUM_TARGETS);
		}
		case OrderIds.ensnare:
			return enemy.getFirstAbilityOfType(CBuffEnsnare.class) == null;
		default:
			return true;
		}
	}

	private static int countArmedEnemies(final CSimulation game, final CUnit creep, final CUnit around,
			final float area) {
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		final int[] count = { 0 };
		game.getWorldCollision().enumUnitsInRange(around.getX(), around.getY(), area, (enumUnit) -> {
			if (!enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isUnitAlly(player) && !enumUnit.isInvulnerable()
					&& !enumUnit.isBuilding() && !enumUnit.getCurrentAttacks().isEmpty()) {
				count[0]++;
			}
			return count[0] >= NOVA_MINIMUM_TARGETS;
		});
		return count[0];
	}

	/**
	 * The spell of a creep or hero that is cast on an enemy coming into its reach (Ensnare), or null; found again only
	 * when its abilities are not the ones looked at last.
	 */
	static CAbility findArrivalSpell(final CUnit creep, final ArrivalSpell known) {
		final List<CAbility> abilities = creep.getAbilities();
		if (!known.isFor(abilities)) {
			known.set(abilities, firstArrivalSpell(abilities, false));
		}
		final CAbility spell = known.getSpell();
		return ((spell != null) && spell.isDisabled()) ? firstArrivalSpell(abilities, true) : spell;
	}

	/** Whether any of the creep's abilities is one it could cast: most creeps have none and are asked every step. */
	static boolean hasActiveAbility(final CUnit creep, final ArrivalSpell known) {
		final List<CAbility> abilities = creep.getAbilities();
		if (!known.isFor(abilities)) {
			known.set(abilities, firstArrivalSpell(abilities, false));
		}
		return known.isActive();
	}

	static CAbility firstArrivalSpell(final List<CAbility> abilities, final boolean enabled) {
		for (final CAbility candidate : abilities) {
			if ((candidate instanceof GenericSingleIconActiveAbility) && !(enabled && candidate.isDisabled())
					&& (Rule.of(((GenericSingleIconActiveAbility) candidate).getBaseOrderId()) == Rule.ENEMY_OPENING)) {
				return candidate;
			}
		}
		return null;
	}

	/**
	 * Measured on 1.29: on every half second of its age (the beat of its opening cast) a creep looks at the enemies in
	 * reach of its Ensnare and casts it on the nearest one that was not in reach at the look before, walking up to it
	 * if it must. A creep looks whether it fights or not, and such an enemy is asked about at that look only: when the
	 * creep attacks nobody then (unless it has no attack at all), when its spell is not ready or when another creep of
	 * the player has just cast, it is left alone until it goes out of reach and comes back. A hero of a campaign
	 * computer player looks only while he fights, and never at his own target.
	 *
	 * @param attackTarget the unit the creep attacks, or null
	 * @param watch what was seen at the last look
	 * @return true when the creep was ordered to cast
	 */
	static boolean tryArrivalCast(final CSimulation game, final CUnit creep, final CAbility ability,
			final CUnit attackTarget, final ArrivalWatch watch) {
		final boolean creepRules = game.isNeutralAggressive(creep.getPlayerIndex());
		final int orderId = ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
		boolean ready = (attackTarget != null) || (creepRules && isUnarmed(creep));
		if (ready) {
			final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
			ability.checkCanUse(game, creep, creep.getPlayerIndex(), orderId, true, activation);
			ready = activation.isOk();
		}
		final boolean chooses = ready && watch.isStarted();
		final float range = getCastRange(ability) + (creepRules ? WATCH_REACH_EXTRA : ARRIVAL_REACH_EXTRA);
		final CPlayer player = game.getPlayer(creep.getPlayerIndex());
		watch.beginLook();
		final float side = range + 64;
		final int owner = creep.getPlayerIndex();
		game.getWorldCollision().enumUnitsInRectReadOnly(new Rectangle(creep.getX() - side, creep.getY() - side,
				side * 2, side * 2), (enumUnit) -> {
			if (enumUnit.isDead() || enumUnit.isHidden() || enumUnit.isUnitAlly(player)
					|| (creepRules ? !isInCircle(creep, enumUnit, range + enumUnit.getUnitType().getCollisionSize())
							: (StrictMath.hypot(enumUnit.getX() - creep.getX(), enumUnit.getY() - creep.getY()) > range))) {
				return false;
			}
			final int id = enumUnit.getHandleId();
			watch.record(id);
			if (chooses && (creepRules || (enumUnit != attackTarget)) && !watch.wasSeen(id)) {
				final double distance = creep.distance(enumUnit);
				if (((watch.best == null) || (distance < watch.bestDistance))
						&& (!creepRules || isWorth(game, creep, ability, orderId, enumUnit))
						&& canTarget(game, creep, ability, orderId, enumUnit)) {
					watch.best = enumUnit;
					watch.bestDistance = distance;
				}
			}
			return false;
		}, (owner < CWorldCollision.MAX_OWNER_MASK_BIT) ? (1 << owner) : 0);
		final CUnit best = watch.best;
		watch.endLook();
		if (best == null) {
			return false;
		}
		if (creepRules) {
			if (!isGateOpen(game, creep) || isClaimed(game, creep, best) || !creep.order(game, orderId, best, true)) {
				return false;
			}
			claim(game, creep, best);
			return true;
		}
		final int tick = game.getGameTurnTick();
		if ((tick - player.getLastCreepOpeningCastTick()) < OPENING_CAST_SPACING_TICKS) {
			return false;
		}
		if (creep.order(game, orderId, best, true)) {
			player.setLastCreepOpeningCastTick(tick);
			return true;
		}
		return false;
	}

	/** Whether a creep that attacks the one, or nobody, nets the flyer that hit it. */
	static boolean mayEnsnare(final CUnit creep, final CUnit attackTarget, final CUnit flyer) {
		return ((attackTarget != null) || isUnarmed(creep)) && isRuleTarget(Rule.ENEMY_AIR_WEAK, flyer);
	}

	private static boolean isUnarmed(final CUnit creep) {
		return creep.getCurrentAttacks().isEmpty();
	}

	private static boolean isInCircle(final CUnit creep, final CUnit unit, final double radius) {
		final double dx = unit.getX() - creep.getX();
		final double dy = unit.getY() - creep.getY();
		return ((dx * dx) + (dy * dy)) <= (radius * radius);
	}

	static boolean isHitCastOrder(final int orderId) {
		return (orderId == OrderIds.flamestrike) || (orderId == OrderIds.shadowstrike);
	}

	static boolean hasHitCastSpell(final CUnit hero) {
		for (final CAbility ability : hero.getAbilities()) {
			if (!ability.isDisabled() && (ability instanceof GenericSingleIconActiveAbility)
					&& isHitCastOrder(((GenericSingleIconActiveAbility) ability).getBaseOrderId())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Measured on 1.29: the hero answers a hit with Flame Strike or Shadow Strike on the unit that struck him, when at
	 * least two enemies are around.
	 *
	 * @return true when the hero was ordered to cast
	 */
	static boolean tryCastOnHitSource(final CSimulation game, final CUnit hero, final CUnit hitSource) {
		final CPlayer player = game.getPlayer(hero.getPlayerIndex());
		if (hitSource.isDead() || hitSource.isHidden() || hitSource.isUnitAlly(player)
				|| (countEnemiesAround(game, hero, player) < 2)) {
			return false;
		}
		final CUnit source = findAttackingEnemyHero(game, hero, player, hitSource);
		final CBehavior behavior = hero.getCurrentBehavior();
		if ((behavior != null) && (behavior.getBehaviorCategory() == CBehaviorCategory.SPELL)) {
			return false;
		}
		for (final CAbility ability : hero.getAbilities()) {
			if (ability.isDisabled() || !(ability instanceof GenericSingleIconActiveAbility)) {
				continue;
			}
			final int orderId = ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
			if (!isHitCastOrder(orderId)) {
				continue;
			}
			// Measured on 1.29: Shadow Strike answers a hit only on a hero; a Warden struck by plain units never casts.
			if ((orderId == OrderIds.shadowstrike) && (source.getHeroData() == null)) {
				continue;
			}
			final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
			ability.checkCanUse(game, hero, hero.getPlayerIndex(), orderId, true, activation);
			if (activation.isOk() && hero.canReach(source, getCastRange(ability))
					&& canTarget(game, hero, ability, orderId, source) && hero.order(game, orderId, source, true)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Measured on 1.29: of the enemies that fight the hero, an enemy hero is the one he answers with the spell,
	 * even when another enemy struck the hit that made him cast.
	 */
	private static CUnit findAttackingEnemyHero(final CSimulation game, final CUnit hero, final CPlayer player,
			final CUnit hitSource) {
		if (hitSource.getHeroData() != null) {
			return hitSource;
		}
		final CUnit[] found = { null };
		game.getWorldCollision().enumUnitsInRange(hero.getX(), hero.getY(), ATTACKER_SEARCH_RANGE, (enumUnit) -> {
			if ((enumUnit.getHeroData() != null) && !enumUnit.isDead() && !enumUnit.isHidden()
					&& !enumUnit.isUnitAlly(player) && isAttacking(game, enumUnit, player)
					&& (((CBehaviorAttack) enumUnit.getCurrentBehavior()).getTarget()
							.visit(AbilityTargetVisitor.UNIT) == hero)
					&& ((found[0] == null) || (hero.distance(enumUnit) < hero.distance(found[0])))) {
				found[0] = enumUnit;
			}
			return false;
		});
		return (found[0] != null) ? found[0] : hitSource;
	}

	/**
	 * Measured on 1.29: only enemies that were sent against the player's units count (whatever their owner, a hostile
	 * neutral that attacks counts); enemies standing around, even next to the fight, do not.
	 */
	static int countEnemiesAround(final CSimulation game, final CUnit unit, final CPlayer player) {
		final int[] count = { 0 };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), ATTACKER_SEARCH_RANGE, (enumUnit) -> {
			if (!enumUnit.isDead() && !enumUnit.isHidden() && !enumUnit.isUnitAlly(player)
					&& isAttackingOrApproaching(enumUnit, player)) {
				count[0]++;
			}
			return false;
		});
		return count[0];
	}

	static boolean isAttackingOrApproaching(final CUnit unit, final CPlayer player) {
		CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (!(behavior instanceof CBehaviorAttack)) {
			return false;
		}
		final CUnit target = ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
		return (target != null) && target.isUnitAlly(player);
	}

	static boolean isRuleTarget(final Rule rule, final CUnit target) {
		if (rule == Rule.ENEMY_AIR) {
			return target.getMovementType() == MovementType.FLY;
		}
		if (rule == Rule.ENEMY_AIR_WEAK) {
			return (target.getMovementType() == MovementType.FLY)
					&& ((target.getHeroData() == null) || (target.getLife() < ENSNARED_HERO_LIFE));
		}
		if (rule == Rule.ENEMY_RANGED) {
			return !isMelee(target);
		}
		if (rule == Rule.ENEMY_HERO) {
			return target.getHeroData() != null;
		}
		return true;
	}

	static boolean isMelee(final CUnit unit) {
		for (final CUnitAttack attack : unit.getCurrentAttacks()) {
			if (attack.getRange() > MELEE_RANGE) {
				return false;
			}
		}
		return !unit.getCurrentAttacks().isEmpty();
	}

	/**
	 * Whether the unit is attacking a unit within its reach (walking to it does not count).
	 */
	static boolean isFighting(final CSimulation game, final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return (behavior instanceof CBehaviorAttack)
				&& (((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT) != null)
				&& ((CBehaviorAttack) behavior).isWithinRange(game);
	}

	/**
	 * Whether the unit is attacking one of the player's units within its reach.
	 */
	static boolean isAttacking(final CSimulation game, final CUnit unit, final CPlayer player) {
		if (!isFighting(game, unit)) {
			return false;
		}
		final CUnit target = ((CBehaviorAttack) unit.getCurrentBehavior()).getTarget()
				.visit(AbilityTargetVisitor.UNIT);
		return target.isUnitAlly(player);
	}

	/**
	 * Whether an enemy of the player is on its way to attack the unit or attacking it.
	 */
	static boolean isAttacked(final CSimulation game, final CUnit unit, final CPlayer player) {
		return game.getWorldCollision().anyUnitInRange(unit.getX(), unit.getY(), ATTACKER_SEARCH_RANGE,
				new CWorldCollision.UnitMatcher() {
					@Override
					public boolean quick(final CUnit enumUnit) {
						CBehavior behavior = enumUnit.getCurrentBehavior();
						if (behavior instanceof CBehaviorMove) {
							behavior = ((CBehaviorMove) behavior).getRangedBehavior();
						}
						if (!(behavior instanceof CBehaviorAttack)) {
							return false;
						}
						final AbilityTarget attackTarget = ((CBehaviorAttack) behavior).getTarget();
						return (attackTarget != null) && (attackTarget.visit(AbilityTargetVisitor.UNIT) == unit);
					}

					@Override
					public boolean exact(final CUnit enumUnit) {
						return !enumUnit.isDead() && !enumUnit.isUnitAlly(player);
					}
				});
	}

	static boolean isReadyToCast(final CSimulation game, final CUnit unit, final int orderId) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof GenericSingleIconActiveAbility) && !ability.isDisabled()
					&& (((GenericSingleIconActiveAbility) ability).getBaseOrderId() == orderId)) {
				final BooleanAbilityActivationReceiver activation = new BooleanAbilityActivationReceiver();
				ability.checkCanUse(game, unit, unit.getPlayerIndex(), orderId, true, activation);
				return activation.isOk();
			}
		}
		return false;
	}

	static boolean mayCastMirrorImage(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CAbilityMirrorImage) && ((CAbilityMirrorImage) ability).hasLivingImages()
					&& !((CAbilityMirrorImage) ability).isBladestormSinceCast()) {
				return false;
			}
		}
		return true;
	}

	static boolean isOwnImage(final CUnit unit, final CUnit other) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CAbilityMirrorImage) && ((CAbilityMirrorImage) ability).isImage(other)) {
				return true;
			}
		}
		return false;
	}

	static boolean isWhirlingAround(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuffWhirlWindCaster) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether an enemy of the unit is within the reach of its attack on the unit. Measured on 1.29: an attack on one
	 * of the hero's Mirror Images beside him counts too (he whirls with Bladestorm while only his images are hit).
	 */
	static boolean isHitInReach(final CSimulation game, final CUnit unit) {
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final boolean[] hit = { false };
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), ATTACKER_SEARCH_RANGE, (enumUnit) -> {
			if (!enumUnit.isDead() && !enumUnit.isUnitAlly(player)) {
				final CBehavior behavior = enumUnit.getCurrentBehavior();
				final CUnit attacked = behavior instanceof CBehaviorAttack
						? ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT)
						: null;
				if ((attacked != null) && ((attacked == unit) || isOwnImage(unit, attacked))
						&& ((CBehaviorAttack) behavior).isWithinRange(game)) {
					hit[0] = true;
					return true;
				}
			}
			return false;
		});
		return hit[0];
	}

	static boolean canTarget(final CSimulation game, final CUnit creep, final CAbility ability, final int orderId,
			final CUnit target) {
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<CWidget>();
		if (ability instanceof CAutocastAbility) {
			// the autocast check also skips units that already have the spell's buff
			((CAutocastAbility) ability).checkCanAutoTarget(game, creep, creep.getPlayerIndex(), orderId, target,
					receiver);
		}
		else {
			ability.checkCanTarget(game, creep, creep.getPlayerIndex(), orderId, true, target, receiver);
		}
		if (!receiver.isTargetable()) {
			if ((Rule.of(orderId) != Rule.ENEMY_LATE) && !isCastWhereTheEnemyStands(orderId)) {
				return false;
			}
			final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> pointReceiver = new BooleanAbilityTargetCheckReceiver<AbilityPointTarget>();
			ability.checkCanTarget(game, creep, creep.getPlayerIndex(), orderId, true,
					new AbilityPointTarget(target.getX(), target.getY()), pointReceiver);
			return pointReceiver.isTargetable();
		}
		return (Rule.of(orderId) == Rule.ALLY_HEAL) || !hasSpellBuff(ability, target);
	}

	/**
	 * Measured on 1.29: a creep does not cast a curse or buff again on a unit that still has it (Cripple, Unholy
	 * Frenzy).
	 */
	static boolean hasSpellBuff(final CAbility ability, final CUnit target) {
		if (!(ability instanceof CAbilityAbilityBuilderGenericActive)) {
			return false;
		}
		final List<War3ID> buffIds = ((CAbilityAbilityBuilderGenericActive) ability).getBuffIds();
		if ((buffIds == null) || buffIds.isEmpty()) {
			return false;
		}
		for (final CAbility targetAbility : target.getAbilities()) {
			if ((targetAbility instanceof CBuff) && buffIds.contains(((CBuff) targetAbility).getAlias())) {
				return true;
			}
		}
		return false;
	}

	static float getArea(final CAbility ability) {
		if (ability instanceof AbilityBuilderAbility) {
			return ((AbilityBuilderAbility) ability).getArea();
		}
		if (ability instanceof CAbilityImmolation) {
			return ((CAbilityImmolation) ability).getAreaOfEffect();
		}
		final float area = ((GenericSingleIconActiveAbility) ability).getUIAreaOfEffect();
		return Float.isNaN(area) ? 0 : area;
	}

	private static boolean isCastWhereTheEnemyStands(final int orderId) {
		switch (orderId) {
		case OrderIds.dreadlordinferno:
		case OrderIds.flamestrike:
		case OrderIds.valiantcharge:
		case OrderIds.batteringram:
		case OrderIds.sweepingstrike:
		case OrderIds.relentlesscleave:
		case OrderIds.holywrath:
		case OrderIds.witheringfire:
			return true;
		default:
			return false;
		}
	}

	static float getCastRange(final CAbility ability) {
		if (ability instanceof CAbilityDashStrike) {
			return ((CAbilityDashStrike) ability).getDashRange();
		}
		if (ability instanceof CAbilitySpellBase) {
			return ((CAbilitySpellBase) ability).getCastRange();
		}
		if (ability instanceof AbilityBuilderAbility) {
			return ((AbilityBuilderAbility) ability).getCastRange();
		}
		return 0;
	}

	static EnumSet<CTargetType> getTargetsAllowed(final CAbility ability) {
		if (ability instanceof CAbilitySpellBase) {
			return ((CAbilitySpellBase) ability).getTargetsAllowed();
		}
		if (ability instanceof AbilityBuilderActiveAbility) {
			return ((AbilityBuilderActiveAbility) ability).getTargetsAllowed();
		}
		return null;
	}

	/**
	 * Measured on 1.29: the creep thinks when it starts to fight and then once a second. Rain of Fire and Blizzard
	 * are cast already at the first thought; Purge, Chain Lightning, Frost Nova, Firebolt and Immolation at a later
	 * one. War Stomp, Slam and Heal are cast as soon as they are ready, and so are buffs on allies from the second
	 * thought on and Slow, Curse and buffs on the creep itself from the third (again right when the cooldown ends).
	 * Cyclone and Cripple come at the first thought, Cripple only on enemies that shoot from afar; Ensnare (on any
	 * enemy, flyer or not) comes once, 0.6 s after the creep is made or alerted, and on a flyer at any later thought (by
	 * a creep that guards only when the flyer hits it, see CCreepCasting);
	 * Sleep (on an enemy attacking the creep's side), Death Coil (heroes first), Frost Armor and Unholy Frenzy (on the
	 * creep itself) at the second;
	 * Faerie Fire and Raise Dead (with corpses near) at the third; Carrion Swarm and Crushing Wave at the fourth.
	 * Frost Armor also goes on an ally an enemy is sent against before the fight, like Heal. Polymorph, Hex, Roar,
	 * Abolish Magic and Rejuvenation on allies were never seen cast. Creeps that guard answer hits with Banish, Chain
	 * Lightning, Purge, Sleep and Wind Walk, see CCreepCasting, and never cast Cyclone. Heroes of
	 * such a player also cast Mirror Image,
	 * Bladestorm, Divine Shield, Feral Spirit, Summon Phoenix and Spirit of Vengeance once they fight, Blizzard and
	 * Inferno at once (Bladestorm from the second thought on, Mirror Image goes first even when learned later), Storm
	 * Bolt, Entangling Roots and Mana Burn like the blasts, Force of Nature on the nearest tree once an enemy hits them
	 * (summons and Frost Armor come before blasts), and Healing Wave on themselves; Carrion Beetles go on the nearest
	 * corpse; Wind Walk, Holy Light, Summon Water Elemental, Thunder Clap, Shockwave, Hex, Serpent Ward, Starfall, Immolation and
	 * Fan of Knives were never seen cast.
	 */
	enum Rule {
		AREA(true, 0), GROUP(false, 0), ALLY_BUFF(true, 1), ALLY_HEAL(true, 0), ENEMY_ATTACKING(true, 2),
		ENEMY(false, 1), TOGGLE_ON(false, 1), ENEMY_AIR(false, 1), ENEMY_RANGED(false, 0), ENEMY_FAERIE(false, 2),
		ENEMY_FIRST(false, 0), ENEMY_OPENING(false, 0), ENEMY_LATE(false, 3), ENEMY_HERO(false, 1), ARMOR(false, 1),
		SELF_BUFF(false, 1), SELF_HEAL(true, 0), CORPSES(false, 2), SLEEP(false, 1), FIGHT(false, 0),
		BLADESTORM(false, 1), TREE(false, 0), CORPSE_TARGET(false, 0), SUMMON(false, 0), ENEMY_AIR_WEAK(false, 1);

		private final boolean everyTick;
		private final int minimumThinks;

		Rule(final boolean everyTick, final int minimumThinks) {
			this.everyTick = everyTick;
			this.minimumThinks = minimumThinks;
		}

		/**
		 * Measured on 1.29: the heroes of a campaign AI player cast Thunder Clap, Summon Water Elemental, Banish and
		 * Holy Light as well, and never Siphon Mana.
		 */
		static Rule of(final CSimulation game, final CUnit unit, final int orderId) {
			if ((unit.getHeroData() != null) && game.isCampaignAiPlayer(unit.getPlayerIndex())) {
				switch (orderId) {
				case OrderIds.thunderclap:
					return AREA;
				case OrderIds.waterelemental:
					return SUMMON;
				case OrderIds.banish:
					return ENEMY_ATTACKING;
				case OrderIds.flamestrike:
					return ENEMY;
				case OrderIds.holybolt:
					return ALLY_HEAL;
				case OrderIds.drain:
					return null;
				default:
					break;
				}
			}
			return of(orderId);
		}

		static Rule of(final int orderId) {
			switch (orderId) {
			case OrderIds.stomp:
			case OrderIds.creepthunderclap:
				return AREA;
			case OrderIds.blizzard:
				return GROUP;
			case OrderIds.bloodlust:
			case OrderIds.innerfire:
				return ALLY_BUFF;
			case OrderIds.immolation:
				return TOGGLE_ON;
			case OrderIds.creepheal:
				return ALLY_HEAL;
			case OrderIds.slow:
			case OrderIds.curse:
				return ENEMY_ATTACKING;
			case OrderIds.ensnare:
				return ENEMY_OPENING;
			case OrderIds.cyclone:
				return ENEMY_FIRST;
			case OrderIds.carrionswarm:
				return ENEMY_LATE;
			case OrderIds.deathcoil:
				return ENEMY_HERO;
			case OrderIds.frostarmor:
				return ARMOR;
			case OrderIds.unholyfrenzy:
				return SELF_BUFF;
			case OrderIds.rejuvination:
				return SELF_HEAL;
			case OrderIds.raisedead:
				return CORPSES;
			case OrderIds.cripple:
				return ENEMY_RANGED;
			case OrderIds.faeriefire:
				return ENEMY_FAERIE;
			case OrderIds.sleep:
				return SLEEP;
			case OrderIds.mirrorimage:
			case OrderIds.divineshield:
			case OrderIds.spiritwolf:
			case OrderIds.summonphoenix:
			case OrderIds.spiritofvengeance:
				return FIGHT;
			case OrderIds.unyieldingguard:
			case OrderIds.warcry:
			case OrderIds.inspirecourage:
			case OrderIds.heroicchallenge:
			case OrderIds.headsplitter:
				return FIGHT;
			case OrderIds.whirlwind:
				return BLADESTORM;
			case OrderIds.forceofnature:
				return TREE;
			case OrderIds.carrionscarabs:
				return CORPSE_TARGET;
			case OrderIds.dreadlordinferno:
				return ENEMY_FIRST;
			case OrderIds.healingwave:
				return ALLY_HEAL;
			case OrderIds.thunderbolt:
			case OrderIds.entanglingroots:
			case OrderIds.manaburn:
			case OrderIds.apprehend:
			case OrderIds.mindcontrol:
			case OrderIds.heroicslash:
			case OrderIds.valiantcharge:
			case OrderIds.batteringram:
			case OrderIds.sweepingstrike:
			case OrderIds.relentlesscleave:
			case OrderIds.holywrath:
			case OrderIds.witheringfire:
				return ENEMY;
			case OrderIds.purge:
			case OrderIds.firebolt:
			case OrderIds.frostnova:
			case OrderIds.chainlightning:
			case OrderIds.shadowstrike:
			case OrderIds.flamestrike:
			case OrderIds.drain:
				return ENEMY;
			default:
				return null;
			}
		}
	}
}
