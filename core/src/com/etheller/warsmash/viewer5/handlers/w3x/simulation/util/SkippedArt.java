package com.etheller.warsmash.viewer5.handlers.w3x.simulation.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * What the steps of a skip would have shown that can last beyond them: the art of buffs and areas, lightning, splats,
 * looping sounds, missiles in the air. The simulation gets a stand-in for each, and only those not over when the
 * picture is shown again are made, in the order they were asked for. What has nothing to end it (a hit, a one-time
 * sound) is not kept.
 * <p>
 * Used by the thread that makes the steps.
 */
final class SkippedArt {
	private static final int FIRST_PRUNE = 64;

	/** What lasts until something ends it: a component, or a missile, which ends by itself. */
	private abstract static class Entry {
		final CWidget first;
		final CWidget second;

		Entry(final CWidget first, final CWidget second) {
			this.first = first;
			this.second = second;
		}

		boolean isOver() {
			return false;
		}

		abstract void make();
	}

	private static final class Missile extends Entry {
		private final CProjectile projectile;
		private final Runnable maker;

		Missile(final CProjectile projectile, final CWidget source, final Runnable maker) {
			super(source, null);
			this.projectile = projectile;
			this.maker = maker;
		}

		@Override
		boolean isOver() {
			return this.projectile.isDone();
		}

		@Override
		void make() {
			this.maker.run();
		}
	}

	private class Component<T extends SimulationRenderComponent> extends Entry implements SimulationRenderComponent {
		private final Supplier<T> maker;
		/** The component itself, once the picture is shown again; null before, and when it was removed before that. */
		T made;
		boolean removed;

		Component(final CWidget first, final CWidget second, final Supplier<T> maker) {
			super(first, second);
			this.maker = maker;
		}

		@Override
		void make() {
			this.made = this.maker.get();
		}

		@Override
		public void remove() {
			this.removed = true;
			SkippedArt.this.waiting.remove(this);
			if (this.made != null) {
				this.made.remove();
			}
		}

		@Override
		public boolean isOver() {
			return this.made == null ? this.removed : this.made.isOver();
		}
	}

	private final class Model extends Component<SimulationRenderComponentModel> implements SimulationRenderComponentModel {
		private float height = Float.NaN;

		Model(final CWidget first, final CWidget second, final Supplier<SimulationRenderComponentModel> maker) {
			super(first, second, maker);
		}

		@Override
		void make() {
			super.make();
			if ((this.made != null) && !Float.isNaN(this.height)) {
				this.made.setHeight(this.height);
			}
		}

		@Override
		public void removeAtOnce() {
			if (this.made != null) {
				this.made.removeAtOnce();
				this.made = null;
			}
			remove();
		}

		@Override
		public void setHeight(final float height) {
			this.height = height;
			if (this.made != null) {
				this.made.setHeight(height);
			}
		}
	}

	private final class Lightning extends Component<SimulationRenderComponentLightning>
			implements SimulationRenderComponentLightning {
		/** The step the lightning's time is over at, for one that has a time. */
		private final int endTick;
		private float[] color;

		Lightning(final CWidget first, final CWidget second, final int endTick,
				final Supplier<SimulationRenderComponentLightning> maker) {
			super(first, second, maker);
			this.endTick = endTick;
		}

		@Override
		void make() {
			super.make();
			if ((this.made != null) && (this.color != null)) {
				this.made.setColor(this.color[0], this.color[1], this.color[2], this.color[3]);
			}
		}

		@Override
		public boolean isOver() {
			return this.made == null ? this.removed || (SkippedArt.this.tick >= this.endTick) : super.isOver();
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
			this.color = new float[] { r, g, b, a };
			if (this.made != null) {
				this.made.setColor(r, g, b, a);
			}
		}

		@Override
		public float[] getColor() {
			return this.color;
		}

		/** As for a lightning made on another thread: only the simulation's own removal counts. */
		@Override
		public boolean isRemoved() {
			return this.removed;
		}
	}

	private final LinkedHashSet<Entry> waiting = new LinkedHashSet<>();
	private int pruneAt = FIRST_PRUNE;
	private int tick;

	private <T extends Entry> T keep(final T entry) {
		if (this.waiting.size() >= this.pruneAt) {
			this.waiting.removeIf(Entry::isOver);
			this.pruneAt = Math.max(FIRST_PRUNE, this.waiting.size() * 2);
		}
		this.waiting.add(entry);
		return entry;
	}

	void missile(final CProjectile projectile, final CWidget source, final Runnable maker) {
		keep(new Missile(projectile, source, maker));
	}

	SimulationRenderComponent component(final CWidget first, final Supplier<SimulationRenderComponent> maker) {
		return keep(new Component<>(first, null, maker));
	}

	/** A looping sound of a caster, which {@link #stopSounds} ends too. */
	SimulationRenderComponent sound(final CWidget caster, final Object alias,
			final Supplier<SimulationRenderComponent> maker) {
		return keep(new Sound(caster, alias, maker));
	}

	private final class Sound extends Component<SimulationRenderComponent> {
		private final Object alias;

		Sound(final CWidget caster, final Object alias, final Supplier<SimulationRenderComponent> maker) {
			super(caster, null, maker);
			this.alias = alias;
		}
	}

	void stopSounds(final CWidget caster, final Object alias) {
		this.waiting.removeIf(entry -> (entry instanceof Sound) && (entry.first == caster)
				&& Objects.equals(((Sound) entry).alias, alias));
	}

	SimulationRenderComponentModel model(final CWidget first, final CWidget second,
			final Supplier<SimulationRenderComponentModel> maker) {
		return keep(new Model(first, second, maker));
	}

	/** @param duration in seconds, negative for a lightning that stays until it is removed */
	SimulationRenderComponentLightning lightning(final CSimulation simulation, final CWidget source,
			final CWidget target, final float duration, final Function<Float, SimulationRenderComponentLightning> maker) {
		final int now = simulation.getGameTurnTick();
		if (duration < 0) {
			return keep(new Lightning(source, target, Integer.MAX_VALUE, () -> maker.apply(duration)));
		}
		final int steps = CTimer.ceilSteps(duration);
		return keep(new Lightning(source, target, now + steps,
				() -> maker.apply(duration - ((this.tick - now) * WarsmashConstants.SIMULATION_STEP_TIME))));
	}

	/** The object is gone, and its handle may name another one from now on. */
	void removed(final CWidget widget) {
		if (!this.waiting.isEmpty()) {
			this.waiting.removeIf(entry -> (entry.first == widget) || (entry.second == widget));
		}
	}

	/** Makes what is not over at the step, which is shown again. */
	void show(final int tick) {
		this.tick = tick;
		final List<Entry> lasting = new ArrayList<>(this.waiting);
		this.waiting.clear();
		this.pruneAt = FIRST_PRUNE;
		for (final Entry entry : lasting) {
			if (!entry.isOver()) {
				entry.make();
			}
		}
	}
}
