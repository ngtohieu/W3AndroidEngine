package com.etheller.warsmash.input.touch;

/**
 * What a tap does with the Tap orders layout: the order a tap gives instead of selecting, decided from what lies under
 * the finger and from what the selection can do. The order itself is carried out by the screen the way a mouse gives it.
 */
public final class TapOrders {
	/** The selection holds an own unit that can move. */
	public static final int MOVABLE = 1;
	/** The selection holds an own unit that can attack and is not a worker. */
	public static final int ARMY = 2;
	/** The selection holds an own worker, which gathers, builds and repairs. */
	public static final int WORKER = 4;
	/** The selection holds an own building that sets a rally point, such as one that trains units. */
	public static final int RALLY = 8;

	public enum Action {
		/** A plain left click: select what is there. */
		SELECT,
		/** A right click, the smart order: move, attack, gather, repair, pick up. */
		SMART,
		/** The player's hero is selected alone first, then the smart order is given. */
		HERO_SMART,
		/** Nothing at all: the selection and its orders stay as they are. */
		NONE
	}

	private TapOrders() {
	}

	/**
	 * @param kind        what the tap landed on
	 * @param ownOrderTarget for another kind than an own unit that is not an order target: whether the selection can act
	 *                    on the own unit under the finger (repair, board, return gold)
	 * @param roles       the {@link #MOVABLE}, {@link #ARMY}, {@link #WORKER} and {@link #RALLY} bits of the selection
	 */
	public static Action choose(final PointKind kind, final boolean ownOrderTarget, final int roles) {
		if ((roles & MOVABLE) == 0) {
			return (roles & RALLY) != 0 ? chooseRally(kind) : Action.SELECT;
		}
		switch (kind) {
		case GROUND:
			// A plain move, so an army can be pulled out of a fight; attack-move stays on the Attack command.
		case ENEMY:
		case ITEM:
			return Action.SMART;
		case RESOURCE:
			// A mine or a tree is only worth an order to a worker; the army would just walk up to it.
			return (roles & WORKER) != 0 ? Action.SMART : Action.SELECT;
		case OTHER:
			// Allies, shops and neutral units are selected, unless the selection can act on that own unit.
			return ownOrderTarget ? Action.SMART : Action.SELECT;
		default:
			return Action.SELECT;
		}
	}

	/**
	 * Buildings alone take the right click as the mouse gives it, which sets their rally point on the ground or on the
	 * unit, mine, tree or item tapped; own and allied units are still selected.
	 */
	private static Action chooseRally(final PointKind kind) {
		switch (kind) {
		case GROUND:
		case ENEMY:
		case RESOURCE:
		case ITEM:
			return Action.SMART;
		default:
			return Action.SELECT;
		}
	}

	/**
	 * The Hero Arena scheme leaves walking to the stick: open ground takes no order, and a target that the hero would
	 * act on gets the smart order, from the hero when the selection holds nothing of the player's that moves.
	 */
	public static Action chooseArena(final PointKind kind, final boolean ownOrderTarget, final int roles,
			final boolean wayGate) {
		if (wayGate && (kind == PointKind.OTHER)) {
			// The stick has no order of its own for a Way Gate, so a tap on one is the order to go through.
			return (roles & MOVABLE) == 0 ? Action.HERO_SMART : Action.SMART;
		}
		return chooseArena(kind, ownOrderTarget, roles);
	}

	public static Action chooseArena(final PointKind kind, final boolean ownOrderTarget, final int roles) {
		switch (kind) {
		case GROUND:
			return Action.NONE;
		case ENEMY:
		case ITEM:
			return (roles & MOVABLE) == 0 ? Action.HERO_SMART : Action.SMART;
		default:
			return choose(kind, ownOrderTarget, roles & ~RALLY);
		}
	}
}
