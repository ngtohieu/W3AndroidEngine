package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch;

import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Tornado Spin: every Data B seconds the nearest ground unit it may take within the area, that it has not spun in
 * the last Data A seconds, is caught and spun in place for the duration (hero duration for heroes).
 */
public class CAbilityTornadoSpin extends CAbilityPassiveSpellBase {
	private float markDuration;
	private float interval;
	private War3ID spinBuffId;
	private War3ID markBuffId;
	private int nextPulseTick;

	public CAbilityTornadoSpin(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.markDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.interval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.spinBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, 0);
		this.markBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, 1);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.nextPulseTick = game.getGameTurnTick();
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTick(final CSimulation game, final CUnit source) {
		if (isDisabled() || source.isDead() || source.isHidden() || source.isPaused()) {
			this.nextPulseTick = Math.max(this.nextPulseTick, game.getGameTurnTick() + 1);
			return;
		}
		final int tick = game.getGameTurnTick();
		if (tick < this.nextPulseTick) {
			return;
		}
		this.nextPulseTick = tick + Math.max(1, CTimer.wholeSteps(this.interval));
		final float area = getAreaOfEffect();
		final CUnit[] nearest = new CUnit[1];
		final double[] nearestDistance = new double[1];
		game.getWorldCollision().enumUnitsInRange(source.getX(), source.getY(), area, (enumUnit) -> {
			if ((enumUnit == source) || enumUnit.isBuilding() || hasBuff(enumUnit, this.markBuffId)
					|| hasBuff(enumUnit, this.spinBuffId)
					|| !enumUnit.canBeAreaTargetedBy(game, source, CAreaTargetVisibility.ANY, getTargetsAllowed(),
							new BooleanAbilityTargetCheckReceiver<CWidget>())) {
				return false;
			}
			final double distance = source.distance(enumUnit);
			if ((nearest[0] == null) || (distance < nearestDistance[0]) || ((distance == nearestDistance[0])
					&& (enumUnit.getHandleId() < nearest[0].getHandleId()))) {
				nearest[0] = enumUnit;
				nearestDistance[0] = distance;
			}
			return false;
		});
		final CUnit target = nearest[0];
		if (target == null) {
			return;
		}
		if (!War3ID.NONE.equals(this.spinBuffId)) {
			target.add(game, new CBuffStun(game.getHandleIdAllocator().createId(), this.spinBuffId,
					getDurationForTarget(target)));
		}
		if (!War3ID.NONE.equals(this.markBuffId) && (this.markDuration > 0)) {
			target.add(game,
					new CBuffSpinMark(game.getHandleIdAllocator().createId(), this.markBuffId, this.markDuration));
		}
	}

	/** Whether any Tornado Spin holds the unit now, told by the buff of the standard data. */
	public static boolean isSpun(final CUnit unit) {
		return hasBuff(unit, War3ID.fromString("Btsp"));
	}

	/** Whether a Tornado Spin of the source holds the unit now. */
	public static boolean isSpinning(final CUnit source, final CUnit unit) {
		final List<CAbility> abilities = source.getAbilities();
		for (int i = 0; i < abilities.size(); i++) {
			final CAbility ability = abilities.get(i);
			if ((ability instanceof CAbilityTornadoSpin) && hasBuff(unit, ((CAbilityTornadoSpin) ability).spinBuffId)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasBuff(final CUnit unit, final War3ID buffId) {
		return !War3ID.NONE.equals(buffId) && (unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(buffId)) != null);
	}

	/** Keeps a spun unit from being caught again for a while; it has no effect of its own. */
	private static final class CBuffSpinMark extends CBuffTimed {
		private CBuffSpinMark(final int handleId, final War3ID alias, final float duration) {
			super(handleId, alias, alias, duration);
		}

		@Override
		protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		}

		@Override
		protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		}

		@Override
		public boolean isTimedLifeBar() {
			return false;
		}

		@Override
		public boolean isPositive() {
			return false;
		}
	}
}
