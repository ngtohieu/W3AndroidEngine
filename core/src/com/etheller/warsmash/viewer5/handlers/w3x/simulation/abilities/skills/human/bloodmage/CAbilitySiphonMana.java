package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;

/**
 * Channeled drain shared by the drain abilities: every interval it takes life and mana from an enemy target and
 * gives the caster what it took, or gives the caster's life and mana to a friendly target. What the caster gets while already
 * at its maximum is kept as a bonus above it (up to the bonus factor of the maximum) that decays after the channel.
 * The channel breaks when the target dies or changes to the other side, and after an interval that leaves the target
 * beyond the break distance or one the drain could not be ordered on.
 */
public class CAbilitySiphonMana extends CAbilityTargetSpellBase {
	private static final int KIND_BOTH = 0;
	private static final int KIND_LIFE = 1;
	private static final int KIND_MANA = 2;
	// The buff list holds the caster, target and bonus buffs, each for life and mana, life only and mana only.
	private static final int TARGET_BUFF_OFFSET = 3;
	private static final int BONUS_BUFF_OFFSET = 6;
	private static final int SIDE_FRIENDLY = 1;
	private static final int SIDE_HOSTILE = 2;

	private static final float SHORTEST_INTERVAL = 0.001f;
	private static final float SECONDS_BETWEEN_ATTACK_NOTICES = 1f;
	private static final CSpellDamageFlags GIVEN_LIFE_FLAGS = new CSpellDamageFlags();
	static {
		// The caster keeps 1 life of what it gives.
		GIVEN_LIFE_FLAGS.setNonlethal(true);
	}

	// The four amounts are those of one interval, whatever its length.
	private float lifeDrainedPerSecond;
	private float manaDrainedPerSecond;
	private float interval;
	private float lifeTransferredPerSecond;
	private float manaTransferredPerSecond;
	private float bonusLifeFactor;
	private float bonusLifeDecay;
	private float bonusManaFactor;
	private float bonusManaDecay;
	private float breakDistance;
	private final War3ID[] buffIds = new War3ID[9];

	private int channelEndTick;
	private SimulationRenderComponentLightning beam;
	/** The channel has its own; this is only the one a game saved in a drain of an earlier version may still hold. */
	private SimulationRenderComponent loopSound;
	private int nextDrainTick;
	/** How long after its exact time the next drain comes, for an interval that is not a number of whole steps. */
	private float nextDrainDelay;
	private int nextAttackNoticeTick;
	private CBuffSpellArt casterBuff;
	private CBuffSpellArt targetBuff;
	private CUnit buffedTarget;
	private CBuffDrainBonus bonus;
	/** The side the target was on when the channel began, 0 in a game saved before this was kept. */
	private int targetSide;

	public CAbilitySiphonMana(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.drain;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.lifeDrainedPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.manaDrainedPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		final float drainInterval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		// As short as the data has it, but no interval at all would never let a step end.
		this.interval = drainInterval >= SHORTEST_INTERVAL ? drainInterval : WarsmashConstants.SIMULATION_STEP_TIME;
		this.lifeTransferredPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.manaTransferredPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.bonusLifeFactor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		this.bonusLifeDecay = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.bonusManaFactor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0);
		this.bonusManaDecay = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_I + level, 0);
		this.breakDistance = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		for (int i = 0; i < this.buffIds.length; i++) {
			this.buffIds[i] = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, i);
		}
	}

	@Override
	protected void innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		final String refusal = targetUnit == null ? null : getRefusal(game, unit, targetUnit);
		if (refusal != null) {
			receiver.targetCheckFailed(refusal);
			return;
		}
		super.innerCheckCanTargetSpell(game, unit, orderId, target, receiver);
	}

	/**
	 * Why the drain cannot go on with the target, or null. A drain of one resource needs some of it to take and, on an
	 * ally, room for it; one that moves both is never refused for what the units have.
	 */
	private String getRefusal(final CSimulation game, final CUnit caster, final CUnit target) {
		if (!isFriendly(game, caster, target)) {
			return (drainKind() == KIND_MANA) && (this.manaDrainedPerSecond > 0) && (target.getMana() <= 0)
					? CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_MANA : null;
		}
		final boolean life = transfersLife(game);
		final boolean mana = transfersMana(game);
		if (life == mana) {
			return life ? null : CommandStringErrorKeys.UNABLE_TO_TARGET_FRIENDLY_UNITS;
		}
		if (mana) {
			if ((target.getMaximumMana() - target.getMana()) < 1) {
				return CommandStringErrorKeys.ALREADY_AT_FULL_MANA;
			}
			return caster.getMana() < 1 ? CommandStringErrorKeys.NOT_ENOUGH_MANA : null;
		}
		if ((target.getMaximumLife() - target.getLife()) < 1) {
			return CommandStringErrorKeys.ALREADY_AT_FULL_HEALTH;
		}
		return caster.getLife() < 1 ? CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT : null;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			return false;
		}
		final int tick = simulation.getGameTurnTick();
		this.channelEndTick = (int) Math.min(Integer.MAX_VALUE,
				(long) tick + ticks(getDurationForTarget(targetUnit)));
		this.nextDrainDelay = 0;
		scheduleNextDrain(tick);
		this.nextAttackNoticeTick = tick + ticks(SECONDS_BETWEEN_ATTACK_NOTICES);
		final boolean friendly = isFriendly(simulation, caster, targetUnit);
		this.targetSide = friendly ? SIDE_FRIENDLY : SIDE_HOSTILE;
		final int kind = friendly ? transferKind() : drainKind();
		removeBuffs(simulation, caster);
		this.casterBuff = addArtBuff(simulation, caster, this.buffIds[kind], true);
		this.targetBuff = addArtBuff(simulation, targetUnit, this.buffIds[TARGET_BUFF_OFFSET + kind], friendly);
		this.buffedTarget = targetUnit;
		if (!friendly) {
			startBonus(simulation, caster, kind);
			// Measured on 1.29: Life Drain and Siphon Mana both raise the target's damaged event with no damage once
			// the spell effect event has run.
			targetUnit.fireSpellHitEvent(simulation, caster);
		}
		removeBeam();
		// A negative duration keeps the beam until the channel ends instead of the lightning type's own duration.
		this.beam = simulation.createAbilityLightning(caster, getAlias(), kind, targetUnit, -1f);
		return true;
	}

	private void startBonus(final CSimulation simulation, final CUnit caster, final int kind) {
		final boolean lifeBonus = (kind != KIND_MANA) && (this.bonusLifeFactor > 0)
				&& simulation.getGameplayConstants().isDrainGivesBonusLife();
		final boolean manaBonus = (kind != KIND_LIFE) && (this.bonusManaFactor > 0)
				&& simulation.getGameplayConstants().isDrainGivesBonusMana();
		if (!lifeBonus && !manaBonus) {
			return;
		}
		if ((this.bonus == null) || !caster.getAbilities().contains(this.bonus)) {
			final War3ID bonusId = this.buffIds[BONUS_BUFF_OFFSET + kind];
			if ((bonusId == null) || War3ID.NONE.equals(bonusId)) {
				return;
			}
			this.bonus = new CBuffDrainBonus(simulation.getHandleIdAllocator().createId(), bonusId);
			caster.add(simulation, this.bonus);
		}
		this.bonus.startChannel(lifeBonus ? this.bonusLifeFactor : 0, this.bonusLifeDecay,
				manaBonus ? this.bonusManaFactor : 0, this.bonusManaDecay);
	}

	private static CBuffSpellArt addArtBuff(final CSimulation simulation, final CUnit unit, final War3ID buffId,
			final boolean positive) {
		if ((buffId == null) || War3ID.NONE.equals(buffId)) {
			return null;
		}
		final CBuffSpellArt buff = new CBuffSpellArt(simulation.getHandleIdAllocator().createId(), buffId, positive,
				true);
		unit.add(simulation, buff);
		return buff;
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		removeBeam();
		removeBuffs(game, unit);
		if ((this.bonus != null) && unit.getAbilities().contains(this.bonus)) {
			this.bonus.endChannel(game, unit);
		}
	}

	private void removeBuffs(final CSimulation game, final CUnit caster) {
		if ((this.casterBuff != null) && caster.getAbilities().contains(this.casterBuff)) {
			caster.remove(game, this.casterBuff);
		}
		if ((this.targetBuff != null) && (this.buffedTarget != null)
				&& this.buffedTarget.getAbilities().contains(this.targetBuff)) {
			this.buffedTarget.remove(game, this.targetBuff);
		}
		this.casterBuff = null;
		this.targetBuff = null;
		this.buffedTarget = null;
	}

	private void removeBeam() {
		if (this.beam != null) {
			this.beam.remove();
			this.beam = null;
		}
		if (this.loopSound != null) {
			this.loopSound.remove();
			this.loopSound = null;
		}
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit == null) || caster.isDead()) {
			return false;
		}
		if (targetUnit.isDead() || targetUnit.isRemovedFromGame()) {
			return false;
		}
		if (targetUnit.isHidden()) {
			// Measured on 1.29: the drain sees at its next pulse that its target is hidden.
			return simulation.getGameTurnTick() < Math.min(this.nextDrainTick, this.channelEndTick);
		}
		final boolean friendly = isFriendly(simulation, caster, targetUnit);
		if (this.targetSide == (friendly ? SIDE_HOSTILE : SIDE_FRIENDLY)) {
			return false;
		}
		final int tick = simulation.getGameTurnTick();
		if (!friendly && (tick >= this.nextAttackNoticeTick)) {
			this.nextAttackNoticeTick = tick + ticks(SECONDS_BETWEEN_ATTACK_NOTICES);
			simulation.unitAttackedEvent(targetUnit, caster);
		}
		while (tick >= this.nextDrainTick) {
			scheduleNextDrain(tick);
			if (friendly) {
				giveToAlly(simulation, caster, targetUnit);
			}
			else {
				takeFromEnemy(simulation, caster, targetUnit);
			}
			if (!canDrainOn(simulation, caster, targetUnit)) {
				return false;
			}
		}
		return tick < this.channelEndTick;
	}

	/** Measured on 1.29: no backswing follows a drain, whatever ended it. */
	@Override
	public boolean isCastOverWithChannel(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		return true;
	}

	private void scheduleNextDrain(final int tick) {
		final float wait = this.interval - this.nextDrainDelay;
		final int steps = ticks(wait);
		this.nextDrainTick = (int) Math.min(Integer.MAX_VALUE, (long) tick + steps);
		this.nextDrainDelay = Math.max(0, (steps * WarsmashConstants.SIMULATION_STEP_TIME) - wait);
	}

	private void giveToAlly(final CSimulation simulation, final CUnit caster, final CUnit ally) {
		final float life = transfersLife(simulation)
				? takeLife(simulation, caster, caster, GIVEN_LIFE_FLAGS, this.lifeTransferredPerSecond) : 0;
		// What the ally has no room for is taken from the caster all the same.
		final float mana = transfersMana(simulation) ? takeMana(caster, this.manaTransferredPerSecond) : 0;
		if (ally.isDead()) {
			return;
		}
		if (life > 0) {
			ally.setLife(simulation, Math.min(ally.getMaximumLife(), ally.getLife() + life));
		}
		if (mana > 0) {
			ally.setMana(Math.min(ally.getMaximumMana(), ally.getMana() + mana));
		}
	}

	private void takeFromEnemy(final CSimulation simulation, final CUnit caster, final CUnit enemy) {
		float life = 0;
		if (this.lifeDrainedPerSecond > 0) {
			life = takeLife(simulation, caster, enemy, DAMAGE_FLAGS, this.lifeDrainedPerSecond);
			if (enemy.isIllusion() && !enemy.isDead()) {
				enemy.kill(simulation);
			}
		}
		final float mana = takeMana(enemy, this.manaDrainedPerSecond);
		if (caster.isDead()) {
			return;
		}
		if (life > 0) {
			giveLife(simulation, caster, life);
		}
		if (mana > 0) {
			giveMana(caster, mana);
		}
	}

	/**
	 * Measured: the drain is spell damage, so heroes lose 70% of it and armor does not count; the other side gets what
	 * was lost.
	 */
	private static float takeLife(final CSimulation simulation, final CUnit caster, final CUnit from,
			final CSpellDamageFlags flags, final float amount) {
		final float lifeBefore = from.getLife();
		from.damage(simulation, caster, flags, CAttackType.SPELLS, CDamageType.UNIVERSAL, null, amount);
		return lifeBefore - Math.max(0, from.getLife());
	}

	private static float takeMana(final CUnit from, final float amount) {
		final float taken = Math.min(from.getMana(), amount);
		if (taken <= 0) {
			return 0;
		}
		from.setMana(from.getMana() - taken);
		return taken;
	}

	/**
	 * Measured on 1.29: the distance is only checked on a drain, after it, so a target that gets away is drained once
	 * more. Measured too: a transfer stops once the ally is full, even with time left.
	 */
	private boolean canDrainOn(final CSimulation simulation, final CUnit caster, final CUnit target) {
		if (caster.isDead() || target.isDead()
				|| ((this.breakDistance > 0) && (caster.distance(target) > this.breakDistance))) {
			return false;
		}
		return target.canBeTargetedBy(simulation, caster, getTargetsAllowed())
				&& (getRefusal(simulation, caster, target) == null);
	}

	/**
	 * Measured: only what arrives while the caster is already at its maximum becomes the bonus; the rest of a gain
	 * that tops it up is lost.
	 */
	private void giveMana(final CUnit caster, final float mana) {
		if (caster.getMana() >= caster.getMaximumMana()) {
			if (hasBonus(caster)) {
				this.bonus.addMana(caster, mana);
			}
		}
		else {
			caster.setMana(Math.min(caster.getMaximumMana(), caster.getMana() + mana));
		}
	}

	private void giveLife(final CSimulation simulation, final CUnit caster, final float life) {
		if (caster.getLife() >= caster.getMaximumLife()) {
			if (hasBonus(caster)) {
				this.bonus.addLife(caster, life);
			}
		}
		else {
			caster.setLife(simulation, Math.min(caster.getMaximumLife(), caster.getLife() + life));
		}
	}

	private boolean hasBonus(final CUnit caster) {
		return (this.bonus != null) && caster.getAbilities().contains(this.bonus);
	}

	private boolean transfersMana(final CSimulation simulation) {
		return (this.manaTransferredPerSecond > 0) && simulation.getGameplayConstants().isDrainTransfersMana();
	}

	private boolean transfersLife(final CSimulation simulation) {
		return (this.lifeTransferredPerSecond > 0) && simulation.getGameplayConstants().isDrainTransfersLife();
	}

	private int transferKind() {
		final boolean life = this.lifeTransferredPerSecond > 0;
		final boolean mana = this.manaTransferredPerSecond > 0;
		if (life && mana) {
			return KIND_BOTH;
		}
		return life ? KIND_LIFE : KIND_MANA;
	}

	private int drainKind() {
		final boolean life = this.lifeDrainedPerSecond > 0;
		final boolean mana = this.manaDrainedPerSecond > 0;
		if (life && mana) {
			return KIND_BOTH;
		}
		return life ? KIND_LIFE : KIND_MANA;
	}

	private static boolean isFriendly(final CSimulation simulation, final CUnit caster, final CUnit target) {
		return simulation.getPlayer(caster.getPlayerIndex()).hasAlliance(target.getPlayerIndex(),
				CAllianceType.SHARED_SPELLS);
	}

	private static int ticks(final float seconds) {
		return CTimer.ceilSteps(seconds);
	}
}
