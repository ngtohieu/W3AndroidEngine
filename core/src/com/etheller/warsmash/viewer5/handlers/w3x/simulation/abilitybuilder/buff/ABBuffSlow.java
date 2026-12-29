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
	/** Higher than that of every slow the unit had when this one was put on. */
	private int order;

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
		final ABBuffSlow earlier = latestOtherSlow(unit);
		if ((earlier != null) && sameTint(this.colorBefore, earlier.slowColor)) {
			this.colorBefore = earlier.colorBefore.clone();
		}
		this.order = earlier == null ? 1 : earlier.order + 1;
		this.slowColor = slowed(game.getUnitData().getTintingColor(unit.getTypeId()), this.colorBefore[3]);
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

	/** Puts the tint over a new base color, after the slows put on before this one. */
	public float[] tintAgain(final float[] color, final float[] typeTint) {
		if (this.slowColor == null) {
			return color;
		}
		this.colorBefore = color;
		this.slowColor = slowed(typeTint, color[3]);
		return this.slowColor;
	}

	/**
	 * Measured on 1.29: the blue of a slow covers the color a script gave the unit, which shows again when the slow
	 * ends. It is made from the type's tint.
	 */
	static float[] slowed(final float[] typeTint, final float alpha) {
		return new float[] { typeTint[0] * 0.6f, typeTint[1] * 0.6f, typeTint[2], alpha };
	}

	/**
	 * Every slow tints alike, so while one is left the tint stays and only the latest keeps the color under it. A color
	 * something else gave the unit in the meantime, as a script does, stays.
	 */
	private void takeColorBack(final CSimulation game, final CUnit unit) {
		final float[] color = game.getUnitVertexColor(unit);
		final ABBuffSlow latest = latestOtherSlow(unit);
		if (latest != null) {
			if (latest.order < this.order) {
				latest.colorBefore = this.colorBefore;
			}
		}
		else if (sameTint(color, this.slowColor)) {
			game.changeUnitVertexColor(unit, this.colorBefore[0], this.colorBefore[1], this.colorBefore[2], color[3]);
		}
	}

	/** The last put on of the other slows of the unit, or null. */
	private ABBuffSlow latestOtherSlow(final CUnit unit) {
		ABBuffSlow latest = null;
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof ABBuffSlow) && (ability != this) && (((ABBuffSlow) ability).slowColor != null)
					&& ((latest == null) || (((ABBuffSlow) ability).order > latest.order))) {
				latest = (ABBuffSlow) ability;
			}
		}
		return latest;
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
