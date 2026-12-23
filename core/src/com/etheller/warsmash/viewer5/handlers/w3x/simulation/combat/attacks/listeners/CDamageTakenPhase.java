package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners;

/**
 * When an effect on the hit unit changes the damage of a hit. The phases run in ascending order and inside a phase the
 * effects run in the order the unit got them; all but the last two run before the armor and the attack type.
 */
public final class CDamageTakenPhase {
	/** Effects with no known phase; they run before the others. */
	public static final int FIRST = 0;
	public static final int SPIRIT_LINK = 2;
	public static final int ILLUSION = 3;
	/** Mana Shield, Hardened Skin, the bonus life of a drain, and what takes damage of the attack type Magic. */
	public static final int SHIELD = 5;
	/** Defend and the reductions of spell damage. */
	public static final int DEFEND = 6;
	/** Berserk. */
	public static final int AMPLIFY = 8;
	/** The bonus of the attack type against an ethereal unit, after the armor and the attack type. */
	public static final int ETHEREAL = 9;
	/** Effects with no known phase that change what is left after everything else. */
	public static final int LAST = 10;

	private CDamageTakenPhase() {
	}
}
