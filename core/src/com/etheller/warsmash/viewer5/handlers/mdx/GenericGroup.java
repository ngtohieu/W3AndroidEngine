package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Matrix4;

public abstract class GenericGroup {
	public final List<Integer> objects;
	private int[] objectArray = new int[0];

	/** Drawn in place of the group's own objects when not null: a run of neighbours put together for one draw. */
	private int[] run;

	public abstract void render(MdxComplexInstance instance, Matrix4 mvp);

	void renderRun(final MdxComplexInstance instance, final Matrix4 mvp, final int[] objects) {
		this.run = objects;
		render(instance, mvp);
		this.run = null;
	}

	public GenericGroup() {
		this.objects = new ArrayList<>(); // TODO IntArrayList
	}

	// Groups are rendered for every instance each frame; iterating the boxed list allocated an iterator each time.
	protected int[] getObjectArray() {
		if (this.run != null) {
			return this.run;
		}
		if (this.objectArray.length != this.objects.size()) {
			final int[] array = new int[this.objects.size()];
			for (int i = 0; i < array.length; i++) {
				array[i] = this.objects.get(i);
			}
			this.objectArray = array;
		}
		return this.objectArray;
	}

}
