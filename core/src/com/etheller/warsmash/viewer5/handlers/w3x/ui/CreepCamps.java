package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The camps the creeps on the minimap belong to. A creep joins the nearest camp that has room and a member within the
 * link distance, or opens a camp of its own; the camp's mark stays where its first creep stood, whatever its creeps do.
 */
public final class CreepCamps {
	private static final int MAX_MEMBERS = 12;

	/** A living creep as the interface knows it; the key names it for as long as it lives. */
	public static final class Creep {
		private final long key;
		private final float x;
		private final float y;
		private final int level;
		private final boolean hidden;

		public Creep(final int handle, final int serial, final float x, final float y, final int level,
				final boolean hidden) {
			this.key = ((long) handle << 32) | (serial & 0xFFFFFFFFL);
			this.x = x;
			this.y = y;
			this.level = level;
			this.hidden = hidden;
		}
	}

	static final class Camp {
		final float x;
		final float y;
		private int levels;
		private final Map<Long, Creep> members = new HashMap<>();

		private Camp(final Creep first) {
			this.x = first.x;
			this.y = first.y;
		}

		int getLevels() {
			return this.levels;
		}

		private float distanceSquared(final Creep creep) {
			if (this.members.isEmpty()) {
				// Creeps made at a camp whose own are dead belong to it, as its mark still stands there.
				return squared(this.x - creep.x, this.y - creep.y);
			}
			float nearest = Float.MAX_VALUE;
			for (final Creep member : this.members.values()) {
				nearest = Math.min(nearest, squared(member.x - creep.x, member.y - creep.y));
			}
			return nearest;
		}
	}

	private final List<Camp> camps = new ArrayList<>();
	private final Map<Long, Camp> campOfCreep = new HashMap<>();

	private static float squared(final float dx, final float dy) {
		return (dx * dx) + (dy * dy);
	}

	List<Camp> getCamps() {
		return this.camps;
	}

	/** The camps of the creeps the game begins with; only these add their levels to their camp. */
	void start(final List<Creep> creeps, final float linkDistance) {
		for (final Creep creep : creeps) {
			if (!creep.hidden) {
				join(creep, linkDistance).levels += creep.level;
			}
		}
	}

	/** Takes over all the creeps alive now: the dead leave their camps, the new ones join or open one. */
	void update(final List<Creep> creeps, final float linkDistance) {
		final Set<Long> living = new HashSet<>();
		for (final Creep creep : creeps) {
			living.add(creep.key);
		}
		final Iterator<Map.Entry<Long, Camp>> iterator = this.campOfCreep.entrySet().iterator();
		while (iterator.hasNext()) {
			final Map.Entry<Long, Camp> entry = iterator.next();
			if (!living.contains(entry.getKey())) {
				entry.getValue().members.remove(entry.getKey());
				iterator.remove();
			}
		}
		for (final Creep creep : creeps) {
			final Camp camp = this.campOfCreep.get(creep.key);
			if (camp != null) {
				camp.members.put(creep.key, creep);
			}
		}
		for (final Creep creep : creeps) {
			if (!creep.hidden && !this.campOfCreep.containsKey(creep.key)) {
				join(creep, linkDistance);
			}
		}
	}

	/** Drops the camps without a living creep whose place is in sight. */
	void forgetEmpty(final Predicate<Camp> inSight) {
		this.camps.removeIf((camp) -> camp.members.isEmpty() && inSight.test(camp));
	}

	private Camp join(final Creep creep, final float linkDistance) {
		Camp nearest = null;
		float nearestDistance = linkDistance * linkDistance;
		for (final Camp camp : this.camps) {
			if (camp.members.size() < MAX_MEMBERS) {
				final float distance = camp.distanceSquared(creep);
				if ((distance < nearestDistance) || ((nearest == null) && (distance == nearestDistance))) {
					nearest = camp;
					nearestDistance = distance;
				}
			}
		}
		if (nearest == null) {
			nearest = new Camp(creep);
			this.camps.add(nearest);
		}
		nearest.members.put(creep.key, creep);
		this.campOfCreep.put(creep.key, nearest);
		return nearest;
	}
}
