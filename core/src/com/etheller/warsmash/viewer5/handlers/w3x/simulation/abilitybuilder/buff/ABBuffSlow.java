package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff;

import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingFx;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class ABBuffSlow extends ABGenericTimedBuff {
	private NonStackingStatBuff attackSpeedDebuff;
	private NonStackingStatBuff moveSpeedDebuff;

	private NonStackingFx fx;
	private SimulationRenderComponent sfx;
	private SimulationRenderComponent lsfx;

	/** The color of the unit before this slow and the one it gave it; null in games saved before they were kept. */
	private float[] colorBefore;
	private float[] slowColor;

	public ABBuffSlow(final CSimulation game, final int handleId, final War3ID alias, Map<String, Object> localStore,
			CAbility sourceAbility, CUnit sourceUnit, final float duration, boolean leveled) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, false, leveled, false, false);
		this.attackSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, "genericSlow",
				-1 * game.getGameplayConstants().getFrostAttackSpeedDecrease());
		this.moveSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "genericSlow",
				-1 * game.getGameplayConstants().getFrostMoveSpeedDecrease());
	}

	public ABBuffSlow(final int handleId, final War3ID alias, Map<String, Object> localStore, CAbility sourceAbility,
			CUnit sourceUnit, final float duration, final float attackSpeedReductionPercent,
			final float moveSpeedReductionPercent, boolean leveled) {
		super(handleId, alias, localStore, sourceAbility, sourceUnit, duration, false, leveled, false, false);
		this.attackSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, "genericSlow",
				-1 * attackSpeedReductionPercent);
		this.moveSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "genericSlow",
				-1 * moveSpeedReductionPercent);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		ABBuffSlow other = (ABBuffSlow) obj;
		return this.attackSpeedDebuff.getValue() == other.attackSpeedDebuff.getValue()
				&& this.moveSpeedDebuff.getValue() == other.moveSpeedDebuff.getValue();
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addNonStackingStatBuff(game, attackSpeedDebuff);
		unit.addNonStackingStatBuff(game, moveSpeedDebuff);
		if (this.fx != null) {
			unit.removeNonStackingFx(game, this.fx);
		}
		if (this.getAlias() != null) {
			this.fx = unit.addNonStackingFx(game, getAlias().asStringValue(), getAlias(), CEffectType.TARGET);
			this.sfx = game.unitSoundEffectEvent(unit, getAlias());
			this.lsfx = game.unitLoopSoundEffectEvent(unit, getAlias());
		}

		this.colorBefore = game.getUnitVertexColor(unit);
		this.slowColor = slowed(this.colorBefore);
		game.changeUnitVertexColor(unit, this.slowColor[0], this.slowColor[1], this.slowColor[2], this.slowColor[3]);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeNonStackingStatBuff(game, attackSpeedDebuff);
		unit.removeNonStackingStatBuff(game, moveSpeedDebuff);
		if (this.fx != null) {
			unit.removeNonStackingFx(game, this.fx);
		}
		if (this.sfx != null) {
			this.sfx.remove();
		}
		if (this.lsfx != null) {
			this.lsfx.remove();
		}
		if (this.slowColor == null) {
			game.changeUnitVertexColor(unit, 1, 1, 1);
		} else {
			takeColorBack(game, unit);
		}
	}

	private static float[] slowed(final float[] color) {
		final float[] slowed = color.clone();
		slowed[0] *= 0.6;
		slowed[1] *= 0.6;
		return slowed;
	}

	/**
	 * Takes the tint of this slow out of the colors that later slows were laid on. A color something else gave the unit
	 * in the meantime, as a script does, stays.
	 */
	private void takeColorBack(final CSimulation game, final CUnit unit) {
		float[] oldColor = this.slowColor;
		float[] newColor = this.colorBefore;
		// Buffs are in the order they were put on.
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof ABBuffSlow) && (ability != this)
					&& sameTint(((ABBuffSlow) ability).colorBefore, oldColor)) {
				final ABBuffSlow later = (ABBuffSlow) ability;
				oldColor = later.slowColor;
				later.colorBefore = newColor;
				later.slowColor = slowed(newColor);
				newColor = later.slowColor;
			}
		}
		final float[] color = game.getUnitVertexColor(unit);
		if (sameTint(color, oldColor)) {
			game.changeUnitVertexColor(unit, newColor[0], newColor[1], newColor[2], color[3]);
		}
	}

	/** Without the alpha, which an invisibility put on or taken off during the slow has changed. */
	private static boolean sameTint(final float[] a, final float[] b) {
		return (a != null) && (a[0] == b[0]) && (a[1] == b[1]) && (a[2] == b[2]);
	}

	@Override
	protected void onBuffExpire(CSimulation game, CUnit unit) {
		// Do Nothing
	}

}
