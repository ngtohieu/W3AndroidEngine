package com.etheller.warsmash.viewer5;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.RenderMathUtils;

public class GridCell {
	public final float left;
	public final float right;
	public final float bottom;
	public final float top;
	public int plane;
	final List<ModelInstance> instances;
	/** What gets its instance when the cell first comes into view, or null. */
	List<UnmadeInstance> unmade;
	public final boolean visible;

	public GridCell(final float left, final float right, final float bottom, final float top) {
		this.left = left;
		this.right = right;
		this.bottom = bottom;
		this.top = top;
		this.plane = -1;
		this.instances = new ArrayList<ModelInstance>();
		this.visible = false;
	}

	public void add(final ModelInstance instance) {
		this.instances.add(instance);
	}

	public void remove(final ModelInstance instance) {
		this.instances.remove(instance);
	}

	public void clear() {
		this.instances.clear();
		this.unmade = null;
	}

	public boolean isVisible(final Camera camera) {
		// Terrain, flying units and tall models stand well above or below height 0, so the cell is tested as a tall box.
		this.plane = RenderMathUtils.testCell(camera.planes, this.left, this.right, this.bottom, this.top, -2048, 4096,
				this.plane);

		return this.plane == -1;
	}
}
