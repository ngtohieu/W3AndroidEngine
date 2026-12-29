package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;

/** Heals its unit once a second, all of its life in equal parts over its time. */
public class CBuffHealOverTime extends CBuffTimed {
	private static final int STEPS = (int) (1 / WarsmashConstants.SIMULATION_STEP_TIME);

	private final float lifePerSecond;
	private int steps;

	public CBuffHealOverTime(final int handleId, final War3ID alias, final float duration, final float life) {
		super(handleId, alias, alias, duration);
		this.lifePerSecond = life / duration;
	}

	/** Puts the buff on the unit in place of one of the same kind it has. */
	public static void renew(final CSimulation game, final CUnit unit, final War3ID alias, final float duration,
			final float life) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuffHealOverTime) && ability.getAlias().equals(alias)) {
				unit.remove(game, (CBuffHealOverTime) ability);
				break;
			}
		}
		unit.add(game, new CBuffHealOverTime(game.getHandleIdAllocator().createId(), alias, duration, life));
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		this.steps++;
		if ((this.steps % STEPS) == 0) {
			unit.heal(game, this.lifePerSecond);
		}
		super.onTick(game, unit);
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
		return true;
	}

	@Override
	public boolean isDispellable() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return false;
	}
}
