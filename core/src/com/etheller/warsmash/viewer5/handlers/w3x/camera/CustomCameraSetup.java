package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

public class CustomCameraSetup extends CameraSetup implements CHandle {
	/** Unnumbered in a save from before it was kept here: the allocator knows the number, if a script asked for it. */
	@SavedDefault("-2147483648")
	private int handleId = HandleIdAllocator.UNNUMBERED;
	private float destPositionX;
	private float destPositionY;
	private String label = "";
	private int cameraType;

	public CustomCameraSetup(final float aoa, final float fov, final float rotation, final float roll,
			final float distance, final float farZ, final float nearZ, final float height) {
		super(aoa, fov, rotation, roll, distance, farZ, nearZ, height);
	}

	public CustomCameraSetup(final CustomCameraSetup other) {
		super(other);
		this.destPositionX = other.destPositionX;
		this.destPositionY = other.destPositionY;
		this.label = other.label;
		this.cameraType = other.cameraType;
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	public void setDestPositionX(final float destPositionX) {
		this.destPositionX = destPositionX;
	}

	public void setDestPositionY(final float destPositionY) {
		this.destPositionY = destPositionY;
	}

	public String getLabel() {
		return this.label;
	}

	public void setLabel(final String label) {
		this.label = label;
	}

	public int getCameraType() {
		return this.cameraType;
	}

	public void setCameraType(final int cameraType) {
		this.cameraType = cameraType;
	}

	public float getDestPositionX() {
		return this.destPositionX;
	}

	public float getDestPositionY() {
		return this.destPositionY;
	}

}
