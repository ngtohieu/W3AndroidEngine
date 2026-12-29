package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;

/**
 * Where the flags of the active unit stand: its rally point and the targets of its queued orders. Writer: the
 * simulation thread, with the frame. Reader: the render thread, which moves the flags only when {@link #signature}
 * changes.
 */
public final class FlagsModel {
	public static final int NONE = 0;
	public static final int KIND_POINT = 1;
	public static final int KIND_UNIT = 2;
	/** A flag stands higher over a destructable. */
	public static final int KIND_DESTRUCTABLE = 3;
	private static final int MAX_FLAGS = 64;

	/** The unit the flags are for, 0 for none. */
	public int unit;
	public int rallyKind;
	public int rallyColor;
	public float rallyX;
	public float rallyY;
	public int rallyUnit;
	public int count;
	public int[] kind = new int[16];
	public float[] x = new float[16];
	public float[] y = new float[16];
	public int[] unitHandle = new int[16];
	public long signature;

	private final Writer writer = new Writer();

	public void clear() {
		unit = 0;
		rallyKind = NONE;
		rallyColor = 0;
		rallyUnit = 0;
		count = 0;
		signature = 0;
	}

	/** The rally point of the unit: NONE when it has none (or no ability to give it one). */
	public void setRally(final AbilityTarget target, final int color) {
		rallyKind = NONE;
		rallyUnit = 0;
		if (target != null) {
			rallyColor = color;
			writer.begin(this, -1);
			target.visit(writer);
		}
	}

	/** The next flag of a queued order; a null target is a flag that is not shown. */
	public void addFlag(final AbilityTarget target) {
		if (count >= MAX_FLAGS) {
			return;
		}
		if (count == kind.length) {
			kind = Arrays.copyOf(kind, count * 2);
			x = Arrays.copyOf(x, count * 2);
			y = Arrays.copyOf(y, count * 2);
			unitHandle = Arrays.copyOf(unitHandle, count * 2);
		}
		kind[count] = NONE;
		unitHandle[count] = 0;
		if (target != null) {
			writer.begin(this, count);
			target.visit(writer);
		}
		count++;
	}

	/** Called when everything is written. */
	public void seal() {
		long hash = 17;
		hash = (hash * 31) + unit;
		hash = (hash * 31) + rallyKind;
		hash = (hash * 31) + rallyColor;
		hash = (hash * 31) + rallyUnit;
		if (rallyKind != KIND_UNIT) {
			hash = (hash * 31) + Float.floatToIntBits(rallyX);
			hash = (hash * 31) + Float.floatToIntBits(rallyY);
		}
		hash = (hash * 31) + count;
		for (int i = 0; i < count; i++) {
			hash = (hash * 31) + kind[i];
			hash = (hash * 31) + unitHandle[i];
			if (kind[i] != KIND_UNIT) {
				hash = (hash * 31) + Float.floatToIntBits(x[i]);
				hash = (hash * 31) + Float.floatToIntBits(y[i]);
			}
		}
		signature = hash;
	}

	public void copyFrom(final FlagsModel other) {
		unit = other.unit;
		rallyKind = other.rallyKind;
		rallyColor = other.rallyColor;
		rallyX = other.rallyX;
		rallyY = other.rallyY;
		rallyUnit = other.rallyUnit;
		count = other.count;
		if (kind.length < count) {
			kind = new int[other.kind.length];
			x = new float[other.kind.length];
			y = new float[other.kind.length];
			unitHandle = new int[other.kind.length];
		}
		System.arraycopy(other.kind, 0, kind, 0, count);
		System.arraycopy(other.x, 0, x, 0, count);
		System.arraycopy(other.y, 0, y, 0, count);
		System.arraycopy(other.unitHandle, 0, unitHandle, 0, count);
		signature = other.signature;
	}

	private static final class Writer implements AbilityTargetVisitor<Void> {
		private FlagsModel model;
		/** The flag being written, -1 for the rally point. */
		private int index;

		void begin(final FlagsModel model, final int index) {
			this.model = model;
			this.index = index;
		}

		private void put(final int kind, final float x, final float y, final int unit) {
			if (this.index < 0) {
				this.model.rallyKind = kind;
				this.model.rallyX = x;
				this.model.rallyY = y;
				this.model.rallyUnit = unit;
			}
			else {
				this.model.kind[this.index] = kind;
				this.model.x[this.index] = x;
				this.model.y[this.index] = y;
				this.model.unitHandle[this.index] = unit;
			}
		}

		@Override
		public Void accept(final AbilityPointTarget target) {
			put(KIND_POINT, target.getX(), target.getY(), 0);
			return null;
		}

		@Override
		public Void accept(final CUnit target) {
			put(KIND_UNIT, target.getX(), target.getY(), target.getHandleId());
			return null;
		}

		@Override
		public Void accept(final CDestructable target) {
			// Measured on 1.29: the flag on a tree drops to the ground when the tree is cut down.
			put(target.isDead() ? KIND_POINT : KIND_DESTRUCTABLE, target.getX(), target.getY(), 0);
			return null;
		}

		@Override
		public Void accept(final CItem target) {
			put(KIND_POINT, target.getX(), target.getY(), 0);
			return null;
		}
	}
}
