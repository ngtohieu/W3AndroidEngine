package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.cryptlord;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/**
 * Locust Swarm: while channeled, releases a locust every interval up to the swarm size. A locust swarms around the
 * caster, flies to an enemy within the area (at most a set number on one target), bites it once and swarms off again.
 * Once it carries enough damage it flies back to the caster and heals it for the return factor of what it carried.
 */
public class CAbilityLocustSwarm extends CAbilityNoTargetSpellBase {
	private static final float ARRIVAL_RANGE = 48f;
	private static final float RETURN_RANGE = 128f;
	private static final float REORDER_INTERVAL = 6f;
	/*
	 * Measured with one locust: it does not fly back at the bite that reaches the return threshold but bites on, mostly
	 * twice more (thresholds 10, 20 and 40 on Knights, Footmen and Gryphon Riders: 1 to 3 more bites, 2 in four of six).
	 */
	private static final int BITES_AFTER_THRESHOLD = 2;
	/** How long a unit of the swarm with a spell for the enemy it bit is left to cast it. */
	private static final float CAST_TIME = 1f;

	private int swarmSize;
	private float releaseInterval;
	private int maxPerTarget;
	private float returnFactor;
	private float returnThreshold;
	@SavedDefault("0")
	private float manaPerReturn;
	/** More than 0 where all friends this near to the caster are healed and not only the caster. */
	@SavedDefault("0")
	private float healingArea;
	private War3ID locustType;
	private float areaOfEffect;
	private int channelEndTick;
	/** Only set in a game saved while the swarm still started a loop beside the one every channel has. */
	private SimulationRenderComponent loopSound;
	private int nextReleaseTick;
	private final Map<CUnit, Locust> locusts = new LinkedHashMap<>();

	public CAbilityLocustSwarm(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.locustswarm;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.swarmSize = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		this.releaseInterval = Math.max(0.05f, worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0));
		this.maxPerTarget = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
		this.returnFactor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.returnThreshold = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.manaPerReturn = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		this.healingArea = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.locustType = War3ID.fromFieldValue(worldEditorAbility.getFieldAsString(AbilityFields.UNIT_ID + level, 0));
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int tick = simulation.getGameTurnTick();
		this.channelEndTick = tick + ticks(getDuration());
		this.nextReleaseTick = tick;
		this.locusts.clear();
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int tick = simulation.getGameTurnTick();
		if ((tick >= this.nextReleaseTick) && (this.locusts.size() < this.swarmSize)) {
			this.nextReleaseTick = tick + ticks(this.releaseInterval);
			final CUnit locustUnit = simulation.createUnit(this.locustType, caster.getPlayerIndex(), caster.getX(),
					caster.getY(), caster.getFacing());
			if (locustUnit != null) {
				locustUnit.leaveOutOfTechtree();
				final Locust locust = new Locust(locustUnit);
				locustUnit.addPostDamageListener(locust);
				this.locusts.put(locustUnit, locust);
				wander(simulation, caster, locust);
			}
		}
		updateLocusts(simulation, caster);
		return tick < this.channelEndTick;
	}

	/** Measured on 1.29: the finish and endcast events come about two seconds after the cast began, not with the swarm's end. */
	@Override
	public boolean isCastToldOverAfterBackswing() {
		return true;
	}

	private void updateLocusts(final CSimulation simulation, final CUnit caster) {
		final int tick = simulation.getGameTurnTick();
		final Map<CUnit, Integer> attackersPerTarget = new HashMap<>();
		for (final Iterator<Locust> iterator = this.locusts.values().iterator(); iterator.hasNext();) {
			final Locust locust = iterator.next();
			if (locust.unit.isDead() || locust.unit.isRemovedFromGame() || simulation.isRemovalPending(locust.unit)) {
				iterator.remove();
				continue;
			}
			if ((locust.state == LocustState.ATTACK) && !isValidTarget(simulation, caster, locust.target)) {
				locust.target = null;
				wander(simulation, caster, locust);
			}
			if (locust.state == LocustState.ATTACK) {
				attackersPerTarget.merge(locust.target, 1, Integer::sum);
			}
		}
		for (final Locust locust : this.locusts.values()) {
			switch (locust.state) {
			case WANDER:
				if ((locust.unit.distance(locust.wanderX, locust.wanderY) <= ARRIVAL_RANGE)
						|| (tick >= locust.reorderTick)) {
					final CUnit target = pickTarget(simulation, caster, attackersPerTarget);
					if (target != null) {
						attackersPerTarget.merge(target, 1, Integer::sum);
						locust.state = LocustState.ATTACK;
						locust.target = target;
						locust.reorderTick = tick + ticks(REORDER_INTERVAL);
						locust.unit.orderShownAs(simulation, OrderIds.attack, OrderIds.attackonce, target);
					}
					else {
						wander(simulation, caster, locust);
					}
				}
				break;
			case ATTACK:
				if (locust.bitten) {
					locust.bitten = false;
					final boolean casts = castOnBitten(simulation, locust);
					locust.target = null;
					if (casts) {
						locust.state = LocustState.WANDER;
						locust.wanderX = Float.MAX_VALUE;
						locust.reorderTick = tick + ticks(CAST_TIME);
						break;
					}
					if (locust.carried >= this.returnThreshold) {
						locust.bitesAfterThreshold++;
					}
					if (locust.bitesAfterThreshold > BITES_AFTER_THRESHOLD) {
						locust.state = LocustState.RETURN;
						locust.reorderTick = tick + ticks(REORDER_INTERVAL);
						locust.unit.orderShownAs(simulation, OrderIds.move, OrderIds._locustwander,
								new AbilityPointTarget(caster.getX(), caster.getY()));
					}
					else {
						wander(simulation, caster, locust);
					}
				}
				else if (tick >= locust.reorderTick) {
					locust.reorderTick = tick + ticks(REORDER_INTERVAL);
					locust.unit.orderShownAs(simulation, OrderIds.attack, OrderIds.attackonce, locust.target);
				}
				break;
			case RETURN:
				if (locust.unit.distance(caster) <= RETURN_RANGE) {
					bringHome(simulation, caster, locust.carried * this.returnFactor);
					locust.carried = 0;
					locust.bitesAfterThreshold = 0;
					wander(simulation, caster, locust);
				}
				else if (tick >= locust.reorderTick) {
					locust.reorderTick = tick + ticks(REORDER_INTERVAL);
					locust.unit.orderShownAs(simulation, OrderIds.move, OrderIds._locustwander,
								new AbilityPointTarget(caster.getX(), caster.getY()));
				}
				break;
			}
		}
	}

	private void bringHome(final CSimulation simulation, final CUnit caster, final float life) {
		if (this.manaPerReturn > 0) {
			caster.restoreMana(simulation, this.manaPerReturn);
		}
		if (this.healingArea <= 0) {
			caster.heal(simulation, life);
			return;
		}
		simulation.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.healingArea, (friend) -> {
			if (!friend.isDead() && !friend.isBuilding() && CSpellArea.isFriend(simulation, caster, friend)
					&& !this.locusts.containsKey(friend)) {
				friend.heal(simulation, life);
			}
			return false;
		});
	}

	private static boolean castOnBitten(final CSimulation simulation, final Locust locust) {
		if ((locust.target == null) || locust.target.isDead()) {
			return false;
		}
		for (final CAbility ability : locust.unit.getAbilities()) {
			if ((ability instanceof CAutocastAbility) && (ability instanceof GenericSingleIconActiveAbility)
					&& !ability.isDisabled()) {
				final int orderId = ((GenericSingleIconActiveAbility) ability).getBaseOrderId();
				if ((orderId != 0) && !CCreepCastAbility.hasSpellBuff(ability, locust.target)
						&& locust.unit.order(simulation, orderId, locust.target)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Measured: between bites a locust flies out to anywhere in the area around the caster before it turns to a
	 * target, so each one bites every two to four seconds rather than at its attack rate.
	 */
	private void wander(final CSimulation simulation, final CUnit caster, final Locust locust) {
		final Random random = simulation.getSeededRandom();
		final double angle = random.nextDouble() * StrictMath.PI * 2;
		final double distance = random.nextDouble() * this.areaOfEffect;
		locust.state = LocustState.WANDER;
		locust.wanderX = caster.getX() + (float) (StrictMath.cos(angle) * distance);
		locust.wanderY = caster.getY() + (float) (StrictMath.sin(angle) * distance);
		locust.reorderTick = simulation.getGameTurnTick() + ticks(REORDER_INTERVAL);
		locust.unit.orderShownAs(simulation, OrderIds.move, OrderIds._locustwander,
								new AbilityPointTarget(locust.wanderX, locust.wanderY));
	}

	private boolean isValidTarget(final CSimulation simulation, final CUnit caster, final CUnit target) {
		return (target != null) && !target.isDead() && (target.distance(caster) <= this.areaOfEffect)
				&& target.canBeTargetedBy(simulation, caster, getTargetsAllowed());
	}

	private CUnit pickTarget(final CSimulation simulation, final CUnit caster,
			final Map<CUnit, Integer> attackersPerTarget) {
		final List<CUnit> candidates = new ArrayList<>();
		simulation.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.areaOfEffect,
				(enumUnit) -> {
					if (enumUnit.canBeTargetedBy(simulation, caster, getTargetsAllowed())
							&& (attackersPerTarget.getOrDefault(enumUnit, 0) < this.maxPerTarget)) {
						candidates.add(enumUnit);
					}
					return false;
				});
		if (candidates.isEmpty()) {
			return null;
		}
		return candidates.get(simulation.getSeededRandom().nextInt(candidates.size()));
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		for (final CUnit locust : this.locusts.keySet()) {
			if (!locust.isDead()) {
				locust.kill(game);
			}
		}
		this.locusts.clear();
		stopLoopSound();
	}

	private void stopLoopSound() {
		if (this.loopSound != null) {
			this.loopSound.remove();
			this.loopSound = null;
		}
	}

	private static int ticks(final float seconds) {
		return CTimer.ceilSteps(seconds);
	}

	private enum LocustState {
		WANDER, ATTACK, RETURN;
	}

	private static final class Locust implements CUnitAttackPostDamageListener {
		private final CUnit unit;
		private LocustState state = LocustState.WANDER;
		private CUnit target;
		private float carried;
		private int bitesAfterThreshold;
		private boolean bitten;
		private float wanderX;
		private float wanderY;
		private int reorderTick;

		private Locust(final CUnit unit) {
			this.unit = unit;
		}

		@Override
		public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget hitTarget,
				final CUnitAttack cUnitAttack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
			this.carried += damage;
			this.bitten = true;
		}

		@Override
		public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget hitTarget,
				final CUnitAttack cUnitAttack) {
			return 0;
		}
	}
}
