package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;

/** A timed buff that does no more than change values of its unit. */
public class CBuffStatChanges extends CBuffTimed {
	private final boolean positive;
	private final CStatChanges changes;

	public CBuffStatChanges(final int handleId, final War3ID alias, final float duration, final boolean positive,
			final CStatChanges changes) {
		this(handleId, alias, alias, duration, positive, changes);
	}

	/** One that is known by the code, for an ability whose data has no buff to show. */
	public CBuffStatChanges(final int handleId, final War3ID code, final War3ID alias, final float duration,
			final boolean positive, final CStatChanges changes) {
		super(handleId, code, alias, duration);
		this.positive = positive;
		this.changes = changes;
	}

	/** Puts the buff on in place of the one with its id, if the unit has that. */
	public static void renew(final CSimulation game, final CUnit unit, final CBuff buff) {
		removeOf(game, unit, War3ID.NONE.equals(buff.getAlias()) ? buff.getCode() : buff.getAlias());
		unit.add(game, buff);
	}

	/** Puts the changes on for the time in place of those the unit has under the id. */
	public static void renew(final CSimulation game, final CUnit unit, final War3ID alias, final float duration,
			final boolean positive, final CStatChanges changes) {
		if (duration > 0) {
			renew(game, unit, new CBuffStatChanges(game.getHandleIdAllocator().createId(), alias, duration, positive,
					changes));
		}
	}

	public static void removeOf(final CSimulation game, final CUnit unit, final War3ID id) {
		final CBuff buff = find(unit, id);
		if (buff != null) {
			unit.remove(game, buff);
		}
	}

	/** The buff with the id, or one without that the id is the code of. */
	public static CBuff find(final CUnit unit, final War3ID id) {
		if ((id == null) || War3ID.NONE.equals(id)) {
			return null;
		}
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuff) && id.equals(
					War3ID.NONE.equals(ability.getAlias()) ? ability.getCode() : ability.getAlias())) {
				return (CBuff) ability;
			}
		}
		return null;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.changes.give(game, unit);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		this.changes.take(game, unit);
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

	@Override
	public boolean isPositive() {
		return this.positive;
	}

	@Override
	public boolean isDispellable() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return true;
	}
}
