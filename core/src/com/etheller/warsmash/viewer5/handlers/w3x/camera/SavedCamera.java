package com.etheller.warsmash.viewer5.handlers.w3x.camera;

/** The game camera in a saved game: where it is and everything that moves it, as {@link GameCameraManager} has it. */
public final class SavedCamera {
	float targetX;
	float targetY;
	int currentPreset;
	float zoomPosition;
	float horizontalAngle;
	float verticalAngle;
	float distance;
	float fov;
	float farZ;
	float farZRate;
	float roll;
	float localPitch;
	float localYaw;
	float localRoll;
	float targetZOffset;
	Float zOffsetDestination;
	float zOffsetRate;
	float targetControllerXOffset;
	float targetControllerYOffset;
	boolean targetControllerInheritOrientation;
	CustomCameraSetup customSetup;
	CameraRates customCameraRates;
	int cameraType;
	float smoothingFactor;
	float orientXOffset;
	float orientYOffset;
	boolean rotateModeActive;
	float rotatePivotX;
	float rotatePivotY;
	float rotateFrom;
	float rotateTo;
	float rotateDuration;
	float rotateElapsed;
	String cinematicFile;
	float cinematicTime;
	float cinematicYaw;
	boolean cinematicOnTarget;
	/** The pan under way, where to and how fast; null when there is none. */
	float[] pan;
	/** The places of the key that jumps to the last events, x and y of each, oldest first. */
	float[] quickPositions;
	/** Handles of the units the camera follows and looks from, 0 for none. */
	int targetControllerUnit;
	int orientUnit;
	boolean[] fieldBlockedFromInput;
	float[] blockedFieldValue;
	Shake sourceNoise;
	Shake targetNoise;

	static final class Shake {
		float magnitude;
		float velocity;
		boolean verticalOnly;
		float phase;
	}

	public boolean isShaking() {
		return (this.sourceNoise.magnitude != 0) || (this.targetNoise.magnitude != 0);
	}
}
