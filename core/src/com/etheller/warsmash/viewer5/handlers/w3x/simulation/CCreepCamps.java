package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

/**
 * The camps of the creeps as the computer players know them. A creep joins one at the moment it becomes a living
 * Neutral Hostile unit and stays in it wherever it goes, until it is gone from the game or given away.
 *
 * These are not the camps that answer an attack together, see {@link CUnitAggro#joinCreepCamp}.
 */
public final class CCreepCamps {
	private static final int PLACES = 12;
	/** 26 pathing cells, from the new creep to the first living one of the camp. */
	private static final double JOIN_DISTANCE = 26 * 32;

	private static final class Camp {
		private final CUnit[] places = new CUnit[PLACES];
		/** When one of its creeps last called others to help. */
		private int callTick = -1;
	}

	/** In the order their first creeps came; one without any unit left can take nobody, so it is dropped. */
	private final List<Camp> camps = new ArrayList<>();

	/** The camps of a game in which nobody has kept them so far, from the units there are. */
	static CCreepCamps of(final CSimulation game) {
		final CCreepCamps camps = new CCreepCamps();
		for (final CUnit unit : game.getUnits()) {
			camps.join(game, unit);
		}
		return camps;
	}

	/** The creep was made, given to Neutral Hostile or brought back to life; one that still has its place keeps it. */
	void join(final CSimulation game, final CUnit creep) {
		if (creep.isDead() || !isMember(game, creep)) {
			return;
		}
		Camp nearest = null;
		double nearestDistance = JOIN_DISTANCE * JOIN_DISTANCE;
		for (int i = 0; i < this.camps.size(); i++) {
			final Camp camp = this.camps.get(i);
			final CUnit[] places = camp.places;
			CUnit first = null;
			int taken = 0;
			for (int place = 0; place < PLACES; place++) {
				final CUnit member = places[place];
				if (member == creep) {
					return;
				}
				if ((member != null) && !isMember(game, member)) {
					places[place] = null;
				}
				else if (member != null) {
					taken++;
					if ((first == null) && !member.isDead()) {
						first = member;
					}
				}
			}
			if (taken == 0) {
				this.camps.remove(i--);
			}
			else if ((first != null) && (taken < PLACES)) {
				final double dx = (double) first.getX() - creep.getX();
				final double dy = (double) first.getY() - creep.getY();
				final double distance = (dx * dx) + (dy * dy);
				if (distance < nearestDistance) {
					nearest = camp;
					nearestDistance = distance;
				}
			}
		}
		if (nearest == null) {
			nearest = new Camp();
			this.camps.add(nearest);
		}
		int free = 0;
		while (nearest.places[free] != null) {
			free++;
		}
		nearest.places[free] = creep;
	}

	/** The creep was given away: its place is free at once. */
	void leave(final CUnit creep) {
		for (final Camp camp : this.camps) {
			for (int place = 0; place < PLACES; place++) {
				if (camp.places[place] == creep) {
					camp.places[place] = null;
					return;
				}
			}
		}
	}

	public int size() {
		return this.camps.size();
	}

	/** The living creeps of a camp in the order of their places; none for a camp whose creeps are all dead. */
	public List<CUnit> living(final CSimulation game, final int index) {
		final List<CUnit> living = new ArrayList<>();
		for (final CUnit member : this.camps.get(index).places) {
			if ((member != null) && !member.isDead() && isMember(game, member)) {
				living.add(member);
			}
		}
		return living;
	}

	/** Whether the creep that was hit is the first of its camp to call others in this step; one of no camp calls nobody. */
	boolean mayCall(final CSimulation game, final CUnit creep) {
		final int tick = game.getGameTurnTick();
		for (final Camp camp : this.camps) {
			for (final CUnit member : camp.places) {
				if (member == creep) {
					if (camp.callTick == tick) {
						return false;
					}
					camp.callTick = tick;
					return true;
				}
			}
		}
		return false;
	}

	/** The creeps that are in a camp, in the order of the camps and of their places there. */
	List<CUnit> inOrder(final List<CUnit> creeps) {
		if (creeps.isEmpty()) {
			return creeps;
		}
		final List<CUnit> ordered = new ArrayList<>(creeps.size());
		for (final Camp camp : this.camps) {
			for (final CUnit member : camp.places) {
				if ((member != null) && creeps.contains(member)) {
					ordered.add(member);
				}
			}
		}
		return ordered;
	}

	/** Summoned units are marked as such only after they are made, so the mark is asked for here and not on joining. */
	private static boolean isMember(final CSimulation game, final CUnit unit) {
		return !unit.isRemovedFromGame() && !unit.isRemovalPending() && game.isNeutralAggressive(unit.getPlayerIndex())
				&& !unit.getClassifications().contains(CUnitClassification.SUMMONED);
	}
}
