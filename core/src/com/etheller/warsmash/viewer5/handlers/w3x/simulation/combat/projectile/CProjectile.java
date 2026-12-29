package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile;

import com.etheller.interpreter.ast.util.CExtensibleHandleAbstract;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public abstract class CProjectile extends CExtensibleHandleAbstract implements CEffect {
	private static final double HIT_TIME_EPSILON = 1e-6;
	/** Measured on 1.29: spell missiles hit on a 5 ms clock of game time. */
	private static final double MISSILE_TICK = 0.005;
	/** A missile that follows a unit looks where it is this often, in seconds from its launch. */
	private static final double LOOK_PERIOD = 0.1;
	/** What is left of the way at a look counts as flown when it takes less than this, in seconds. */
	private static final float SHORTEST_COURSE = 0.001f;

	protected float x;
	protected float y;
	/** The place it flies to: the target's at the launch, or at the last look of a missile that follows a unit. */
	private float initialTargetX;
	private float initialTargetY;
	private final float speed;
	private AbilityTarget target;
	private final boolean homingEnabled;
	protected boolean done;
	private final CUnit source;
	private boolean reflected = false;
	/** Of a spell a unit cast without an order, which what the missile does belongs to. */
	private boolean ofOrderlessCast;
	private float launchLead;
	/** Launch time of a missile on the 1.29 missile clock; NaN for others and in games saved before it. */
	private double missileClockLaunch = Double.NaN;
	private double hitQuantum;
	/** End of the flight already covered by moves, on the missile clock; NaN before the first move. */
	private double flownUntil = Double.NaN;
	/** Seconds of flight to the next look at the target; 0 in games saved before the looks. */
	private double nextLook = LOOK_PERIOD;

	public CProjectile(final float x, final float y, final float speed, final AbilityTarget target,
			final boolean homingEnabled, final CUnit source) {
		this.x = x;
		this.y = y;
		// A flight timed by its distance over the caster's cast point is 0/0 (NaN) for a caster with no cast point
		// standing on its target; like a zero speed, it lands at once instead of never arriving.
		this.speed = speed > 0 ? speed : 9999999;
		this.target = target;
		this.homingEnabled = homingEnabled;
		this.source = source;
		this.initialTargetX = target.getX();
		this.initialTargetY = target.getY();
	}

	@Override
	public boolean update(final CSimulation game) {
		if (this.done) {
			return true;
		}
		float flightTime = WarsmashConstants.SIMULATION_STEP_TIME + this.launchLead;
		this.launchLead = 0;
		if ((this.hitQuantum > 0) && !Double.isNaN(this.missileClockLaunch)) {
			if (Double.isNaN(this.flownUntil)) {
				this.flownUntil = this.missileClockLaunch;
			}
			final double beat = nextBeatHit(distanceLeft(), this.flownUntil, this.flownUntil + flightTime);
			this.flownUntil += flightTime;
			if (!Double.isNaN(beat)) {
				this.done = true;
				hitOn(game, beat);
				return true;
			}
		}
		if (this.homingEnabled && !turnsEveryStep()) {
			if (this.nextLook <= (flightTime + HIT_TIME_EPSILON)) {
				return flyByLooks(game, flightTime);
			}
			this.nextLook -= flightTime;
		}
		return flyOn(game, flightTime);
	}

	/** The rest of the step's flight, straight on to the place it flies to. */
	private boolean flyOn(final CSimulation game, final float flightTime) {
		final float dx = getTargetX() - this.x;
		final float dy = getTargetY() - this.y;
		final float distance = (float) Math.sqrt((dx * dx) + (dy * dy));
		final float way = this.speed * flightTime;
		if (distance <= way) {
			if (distance > 0) {
				this.x = this.x + ((dx / distance) * distance);
				this.y = this.y + ((dy / distance) * distance);
			}
			this.done = true;
			hitAtArrival(game, flightTime - (distance / this.speed));
		}
		else if (way > 0) {
			this.x = this.x + ((dx / distance) * way);
			this.y = this.y + ((dy / distance) * way);
		}
		return this.done;
	}

	private boolean flyByLooks(final CSimulation game, final float stepFlight) {
		float flightTime = stepFlight;
		if (this.nextLook <= 0) {
			// It never looked in an older game: it does now, and from the end of this step on every period.
			look();
			this.nextLook = flightTime + LOOK_PERIOD;
		}
		while (this.nextLook <= (flightTime + HIT_TIME_EPSILON)) {
			final float untilLook = (this.nextLook >= (flightTime - HIT_TIME_EPSILON)) ? flightTime
					: (float) this.nextLook;
			if (distanceLeft() <= (this.speed * untilLook)) {
				break;
			}
			flyOn(game, untilLook);
			flightTime -= untilLook;
			this.nextLook += LOOK_PERIOD - untilLook;
			look();
			if (distanceLeft() < (this.speed * SHORTEST_COURSE)) {
				this.done = true;
				hitAtArrival(game, flightTime);
				return this.done;
			}
			if (flightTime <= 0) {
				return this.done;
			}
		}
		this.nextLook -= flightTime;
		return flyOn(game, flightTime);
	}

	/**
	 * Whether a missile that follows its target heads for its present place in every step, not only for the one of the
	 * last look. One that lands on a beat of its own does.
	 */
	protected boolean turnsEveryStep() {
		return this.hitQuantum > 0;
	}

	private void look() {
		final CUnit unit = this.target.visit(AbilityTargetVisitor.UNIT);
		if (unit != null) {
			this.initialTargetX = unit.getX();
			this.initialTargetY = unit.getY();
		}
	}

	private float distanceLeft() {
		final float dx = getTargetX() - this.x;
		final float dy = getTargetY() - this.y;
		return (float) Math.sqrt((dx * dx) + (dy * dy));
	}

	/**
	 * The move covers the flight up to the step's end; a missile that arrives before it hits at its exact arrival
	 * time (1.29: a Death Coil 200 away hits 128 ms after the effect, not on a step).
	 */
	private void hitAtArrival(final CSimulation game, final double earlyBy) {
		final double hitTime = onMissileClock(
				(CTimer.currentTime(game) + WarsmashConstants.SIMULATION_STEP_TIME) - earlyBy);
		if (hitTime <= (CTimer.currentTime(game) + HIT_TIME_EPSILON)) {
			hit(game);
			return;
		}
		hitLater(game, hitTime);
	}

	/**
	 * The missile lands on the last beat of its clock before it arrives: the first beat of the window from which what
	 * is left of the flight is under one beat.
	 */
	private double nextBeatHit(final double distance, final double from, final double until) {
		final double beats = Math.floor(((from - this.missileClockLaunch) / this.hitQuantum) + HIT_TIME_EPSILON) + 1;
		for (double beat = this.missileClockLaunch + (beats * this.hitQuantum); beat <= (until + HIT_TIME_EPSILON);
				beat += this.hitQuantum) {
			final double left = distance - (this.speed * (beat - from));
			if (left <= (this.speed * this.hitQuantum)) {
				return beat + (firstMissileTick() - this.missileClockLaunch);
			}
		}
		return Double.NaN;
	}

	private void hitOn(final CSimulation game, final double hitTime) {
		if (hitTime <= (CTimer.currentTime(game) + HIT_TIME_EPSILON)) {
			hit(game);
		}
		else {
			hitLater(game, hitTime);
		}
	}

	public void setHitQuantum(final double hitQuantum) {
		this.hitQuantum = hitQuantum;
	}

	private void hitLater(final CSimulation game, final double hitTime) {
		final CTimer timer = new CTimer() {
			@Override
			protected boolean isExactTiming() {
				return true;
			}

			@Override
			public void onFire(final CSimulation simulation) {
				hit(simulation);
			}
		};
		timer.startAt(game, hitTime);
	}

	/**
	 * Puts the missile on the 1.29 missile clock: it starts on the first 5 ms tick after its launch and hits on the
	 * last tick its flight has passed (a Death Coil effect at 0.452 s with 128.6 ms of flight hits at 0.580 s).
	 */
	public void startMissileClock(final double launchTime) {
		// A game time is a float counted down to the last bit that fits: a launch on a tick of the clock reads a few
		// float steps under it, and is still that tick.
		final double tick = Math.rint(launchTime / MISSILE_TICK) * MISSILE_TICK;
		this.missileClockLaunch = (Math.abs(launchTime - tick) <= (4 * Math.ulp((float) launchTime))) ? tick
				: launchTime;
	}

	private double firstMissileTick() {
		return (Math.floor((this.missileClockLaunch / MISSILE_TICK) + HIT_TIME_EPSILON) + 1) * MISSILE_TICK;
	}

	private double onMissileClock(final double arrivalTime) {
		if (Double.isNaN(this.missileClockLaunch)) {
			return arrivalTime;
		}
		// An arrival that falls on a tick is a float away from it, which a game time of this size cannot tell apart.
		final double noise = (4 * Math.ulp((float) arrivalTime)) / MISSILE_TICK;
		return firstMissileTick() + (Math.floor(((arrivalTime - this.missileClockLaunch) / MISSILE_TICK)
				+ HIT_TIME_EPSILON + noise) * MISSILE_TICK);
	}

	/** Hits where it is launched, at once or on the first tick of the missile clock. */
	public void hitAtLaunch(final CSimulation game) {
		if (this.done) {
			return;
		}
		this.done = true;
		if (Double.isNaN(this.missileClockLaunch)) {
			hit(game);
		}
		else {
			hitLater(game, firstMissileTick());
		}
	}

	protected abstract void onHitTarget(CSimulation game);

	private void hit(final CSimulation game) {
		final boolean before = enterCast(game);
		try {
			onHitTarget(game);
		}
		finally {
			game.setInOrderlessCast(before);
		}
	}

	/** To be undone with what it returns. */
	protected final boolean enterCast(final CSimulation game) {
		return game.setInOrderlessCast(this.ofOrderlessCast || game.isInOrderlessCast());
	}

	public void setOfOrderlessCast(final boolean ofOrderlessCast) {
		this.ofOrderlessCast = ofOrderlessCast;
	}

	/** A unit target that left the game (removed, or removal pending in this step) or is hidden (loaded) takes no hit. */
	protected final boolean isTargetGone(final CSimulation game) {
		final CUnit targetUnit = (this.target == null) ? null : this.target.visit(AbilityTargetVisitor.UNIT);
		return (targetUnit != null)
				&& (targetUnit.isRemovedFromGame() || game.isRemovalPending(targetUnit) || targetUnit.isHidden());
	}

	/**
	 * A missile launched at an exact time inside a step (a swing's or a cast's point) has flown this long by the step's
	 * end; its first move covers it.
	 */
	public void setLaunchLead(final float seconds) {
		this.launchLead = seconds;
	}

	public final float getX() {
		return this.x;
	}

	public final float getY() {
		return this.y;
	}

	public final float getSpeed() {
		return this.speed;
	}

	public final CUnit getSource() {
		return this.source;
	}

	public final AbilityTarget getTarget() {
		return this.target;
	}

	public void setTarget(final AbilityTarget target) {
		this.target = target;
		this.initialTargetX = target.getX();
		this.initialTargetY = target.getY();
	}

	public final boolean isDone() {
		return this.done;
	}

	public void setDone(final boolean done) {
		this.done = done;
	}

	/** The place it flies to now: a missile that follows a unit is behind it between two looks. */
	public final float getTargetX() {
		if (this.homingEnabled && turnsEveryStep()) {
			return this.target.getX();
		}
		else {
			return this.initialTargetX;
		}
	}

	public final float getTargetY() {
		if (this.homingEnabled && turnsEveryStep()) {
			return this.target.getY();
		}
		else {
			return this.initialTargetY;
		}
	}
	public boolean isHomingEnabled() {
		return this.homingEnabled;
	}

	public boolean isReflected() {
		return this.reflected;
	}

	public void setReflected(final boolean reflected) {
		this.reflected = reflected;
	}
}
