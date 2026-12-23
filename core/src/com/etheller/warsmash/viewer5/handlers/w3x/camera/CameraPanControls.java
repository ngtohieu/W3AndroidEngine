package com.etheller.warsmash.viewer5.handlers.w3x.camera;

public final class CameraPanControls {
	protected boolean down;
	protected boolean up;
	protected boolean left;
	protected boolean right;
	protected boolean insertDown;
	protected boolean deleteDown;
	// A key pressed and released between two frames still moves the camera for the next one.
	private boolean tappedDown;
	private boolean tappedUp;
	private boolean tappedLeft;
	private boolean tappedRight;

	void pressDown() {
		this.down = true;
		this.tappedDown = true;
	}

	void pressUp() {
		this.up = true;
		this.tappedUp = true;
	}

	void pressLeft() {
		this.left = true;
		this.tappedLeft = true;
	}

	void pressRight() {
		this.right = true;
		this.tappedRight = true;
	}

	void releaseAll() {
		this.down = false;
		this.up = false;
		this.left = false;
		this.right = false;
		this.insertDown = false;
		this.deleteDown = false;
		endFrame();
	}

	boolean movesDown() {
		return this.down || this.tappedDown;
	}

	boolean movesUp() {
		return this.up || this.tappedUp;
	}

	boolean movesLeft() {
		return this.left || this.tappedLeft;
	}

	boolean movesRight() {
		return this.right || this.tappedRight;
	}

	/** The frame has used the presses; a key still held stays in effect. */
	void endFrame() {
		this.tappedDown = false;
		this.tappedUp = false;
		this.tappedLeft = false;
		this.tappedRight = false;
	}
}
