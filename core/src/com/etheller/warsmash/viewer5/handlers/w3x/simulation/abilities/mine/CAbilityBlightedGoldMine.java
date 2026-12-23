package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CBuffUnsummoning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CAbilityBlightedGoldMine extends CAbilityOverlayedMine {
	public static final int NO_MINER = -1;
	private static final War3ID UNSUMMON_BUFF_ID = War3ID.fromString("Buns");
	/** Measured: a Haunted Gold Mine without gold unsummons itself, as with Unsummon Building: half the cost back. */
	private static final float EMPTY_MINE_SALVAGE_RATIO = 0.5f;
	private static final float EMPTY_MINE_LIFE_PER_SECOND = 50f;
	/** The mining ring holds at most this many Acolytes, whatever the ability's miner count says. */
	private static final int MAX_RING_SLOTS = 8;
	/**
	 * Measured: the first payment comes half a second more than an interval after the first Acolyte reaches the mine;
	 * the Acolyte itself only starts working (and counts as a miner) a fixed delay after reaching it.
	 */
	private static final float FIRST_PAYMENT_DELAY = 0.5f - CBehaviorAcolyteHarvest.ENTRY_DELAY;
	private int goldPerInterval;
	private float intervalDuration;
	private int maxNumberOfMiners;
	private float radiusOfMiningRing;
	private final CBehaviorAcolyteHarvest[] activeMiners;
	private final Vector2[] minerLocs;
	private int currentActiveMinerCount;
	private int lastIncomeTick;
	/** The part of a step the payments so far came too early by, waited for before the next one. */
	private double owedSeconds;
	private boolean mined;

	private final List<SimulationRenderComponent> spellEffects = new ArrayList<>();

	public CAbilityBlightedGoldMine(final int handleId, final War3ID code, final War3ID alias,
			final int goldPerInterval, final float intervalDuration, final int maxNumberOfMiners,
			final float radiusOfMiningRing) {
		super(handleId, code, alias);
		this.goldPerInterval = goldPerInterval;
		this.intervalDuration = intervalDuration;
		this.maxNumberOfMiners = maxNumberOfMiners;
		this.radiusOfMiningRing = radiusOfMiningRing;
		final int ringSlots = Math.max(0, Math.min(maxNumberOfMiners, MAX_RING_SLOTS));
		this.activeMiners = new CBehaviorAcolyteHarvest[ringSlots];
		this.minerLocs = new Vector2[ringSlots];
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		// Slot 0 is due north of the mine and the slots follow clockwise, each facing away from the mine; the index
		// order decides which of two equally near free slots an Acolyte takes.
		final double angleSize = (StrictMath.PI * 2) / this.minerLocs.length;
		for (int i = 0; i < this.minerLocs.length; i++) {
			final double clockwiseFromNorth = angleSize * i;
			final float harvestStandX = unit.getX()
					+ (float) (StrictMath.sin(clockwiseFromNorth) * this.radiusOfMiningRing);
			final float harvestStandY = unit.getY()
					+ (float) (StrictMath.cos(clockwiseFromNorth) * this.radiusOfMiningRing);
			this.minerLocs[i] = new Vector2(harvestStandX, harvestStandY);
			final double facing = (StrictMath.PI / 2) - clockwiseFromNorth;
			final SimulationRenderComponent spellEffect = game.spawnSpellEffectOnPoint(harvestStandX, harvestStandY,
					(float) (StrictMath.toDegrees(facing)), getAlias(), CEffectType.EFFECT, 0);
			this.spellEffects.add(spellEffect);
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		for (final SimulationRenderComponent spellEffect : this.spellEffects) {
			spellEffect.remove();
		}
		this.spellEffects.clear();
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		super.onDeath(game, cUnit);
		for (final SimulationRenderComponent spellEffect : this.spellEffects) {
			spellEffect.remove();
		}
		this.spellEffects.clear();
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		for (final SimulationRenderComponent spellEffect : this.spellEffects) {
			spellEffect.remove();
		}
		this.spellEffects.clear();
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		// The first payment comes a full interval after the pause.
		this.lastIncomeTick = game.getGameTurnTick() + 1;
		this.owedSeconds = 0;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		final CAbilityGoldMinable emptyCheck = getParentGoldMineAbility();
		if ((emptyCheck != null) && (emptyCheck.getGold() <= 0) && !unit.isDead()
				&& (unit.getFirstAbilityOfType(CBuffUnsummoning.class) == null)) {
			unit.add(game, new CBuffUnsummoning(game.getHandleIdAllocator().createId(), UNSUMMON_BUFF_ID,
					EMPTY_MINE_SALVAGE_RATIO, EMPTY_MINE_LIFE_PER_SECOND, true));
		}
		if (this.currentActiveMinerCount <= 0) {
			this.mined = false;
			this.owedSeconds = 0;
		}
		else {
			if (!this.mined) {
				this.mined = true;
				this.lastIncomeTick = game.getGameTurnTick() + CTimer.wholeSteps(FIRST_PAYMENT_DELAY);
			}
			final float currentInterval = this.intervalDuration
					* ((float) this.maxNumberOfMiners / this.currentActiveMinerCount);
			final double currentWait = this.owedSeconds + currentInterval;
			final int waitSteps = CTimer.wholeSteps(currentWait);
			final int nextIncomeTick = this.lastIncomeTick + waitSteps;
			final int currentTurnTick = game.getGameTurnTick();
			final CAbilityGoldMinable parentGoldMineAbility = getParentGoldMineAbility();
			// one that a script made has no mine below it
			final int totalGoldAvailable = getGold();
			if ((currentTurnTick >= nextIncomeTick) && (totalGoldAvailable > 0)) {
				this.lastIncomeTick = currentTurnTick;
				// An interval of whole steps leaves only a rounding error, which must not add up.
				this.owedSeconds = Math.max(0,
						currentWait - (waitSteps * (double) WarsmashConstants.SIMULATION_STEP_TIME));
				final CPlayer player = game.getPlayer(unit.getPlayerIndex());
				int goldGained = Math.min(totalGoldAvailable, this.goldPerInterval);
				if (player.getAiScript() != null) {
					goldGained = player.getAiScript().getController().scaleHarvestedAmount(goldGained);
				}
				// Taken first: a trigger on the payment may fill the mine or empty it.
				parentGoldMineAbility.setGold(totalGoldAvailable - goldGained);
				final int goldReceived = player.addHarvestedGold(game, goldGained);
				game.unitGainResourceEvent(unit, player.getId(), ResourceType.GOLD, goldReceived);
			}
		}
//		final boolean empty = this.activeMiners.isEmpty();
//		if (empty != this.wasEmpty) {
//			if (empty) {
//				unit.getUnitAnimationListener().removeSecondaryTag(SecondaryTag.WORK);
//			}
//			else {
//				unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.WORK);
//			}
//			this.wasEmpty = empty;
//		}
//		for (int i = this.activeMiners.size() - 1; i >= 0; i--) {
//			final CBehaviorHarvest activeMiner = this.activeMiners.get(i);
//			if (game.getGameTurnTick() >= activeMiner.getPopoutFromMineTurnTick()) {
//
//				final int goldMined = Math.min(this.gold, activeMiner.getGoldCapacity());
//				this.gold -= goldMined;
//				if (this.gold <= 0) {
//					unit.setLife(game, 0);
//				}
//				activeMiner.popoutFromMine(goldMined);
//				this.activeMiners.remove(i);
//			}
//		}
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	public boolean isEmpty() {
		final CAbilityGoldMinable parent = getParentGoldMineAbility();
		return (parent != null) && (parent.getGold() <= 0);
	}

	public int tryAddMiner(final CUnit acolyte, final CBehaviorAcolyteHarvest behaviorAcolyteHarvest) {
		if (behaviorAcolyteHarvest == null) {
			throw new NullPointerException();
		}
		int minerIndex = NO_MINER;
		double minerDistSq = Float.MAX_VALUE;
		for (int i = 0; i < this.activeMiners.length; i++) {
			if (this.activeMiners[i] == null) {
				final double thisMineDistSq = acolyte.distanceSquaredNoCollision(this.minerLocs[i].x,
						this.minerLocs[i].y);
				if (thisMineDistSq < minerDistSq) {
					minerIndex = i;
					minerDistSq = thisMineDistSq;
				}
			}
		}
		if (minerIndex != NO_MINER) {
			this.activeMiners[minerIndex] = behaviorAcolyteHarvest;
			this.currentActiveMinerCount++;
		}
		return minerIndex;
	}

	public void removeMiner(final CBehaviorAcolyteHarvest behaviorAcolyteHarvest) {
		if (behaviorAcolyteHarvest == null) {
			throw new NullPointerException();
		}
		for (int i = 0; i < this.activeMiners.length; i++) {
			if (this.activeMiners[i] == behaviorAcolyteHarvest) {
				this.activeMiners[i] = null;
				this.currentActiveMinerCount--;
			}
		}
	}

	public int getMaxNumberOfMiners() {
		return this.maxNumberOfMiners;
	}

	public float getRadiusOfMiningRing() {
		return this.radiusOfMiningRing;
	}

	public void setGoldPerInterval(final int goldPerInterval) {
		this.goldPerInterval = goldPerInterval;
	}

	public void setIntervalDuration(final float intervalDuration) {
		this.intervalDuration = intervalDuration;
	}

	public void setMaxNumberOfMiners(final int maxNumberOfMiners) {
		this.maxNumberOfMiners = maxNumberOfMiners;
	}

	public void setRadiusOfMiningRing(final float radiusOfMiningRing) {
		this.radiusOfMiningRing = radiusOfMiningRing;
	}

	public Vector2 getMinerLoc(final int index) {
		return this.minerLocs[index];
	}
}
