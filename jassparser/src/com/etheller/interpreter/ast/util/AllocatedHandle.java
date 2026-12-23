package com.etheller.interpreter.ast.util;

public abstract class AllocatedHandle implements CAllocatedHandle, GoneFromGame {
	private int handleId;
	private boolean handleReleased;
	private boolean handleIdKept;
	private int referenceCount;
	private HandleWait handleWait;

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	@Override
	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	@Override
	public boolean releaseHandle() {
		if (this.handleReleased) {
			return false;
		}
		this.handleReleased = true;
		return true;
	}

	@Override
	public boolean isGoneFromGame() {
		return this.handleReleased;
	}

	@Override
	public boolean isHandleReleased() {
		return this.handleReleased;
	}

	/** This handle takes the place of another: its id, and whether and by what the id is still held. */
	public void takePlaceOf(final AllocatedHandle other) {
		this.handleId = other.handleId;
		this.handleReleased = other.handleReleased;
		this.handleIdKept = other.handleIdKept;
		this.referenceCount = other.referenceCount;
		this.handleWait = other.handleWait;
	}

	@Override
	public void keepHandleId() {
		this.handleIdKept = true;
	}

	@Override
	public boolean isHandleIdKept() {
		return this.handleIdKept;
	}

	@Override
	public int changeReferenceCount(final int delta) {
		this.referenceCount += delta;
		return this.referenceCount;
	}

	@Override
	public int getReferenceCount() {
		return this.referenceCount;
	}

	@Override
	public void setHandleWait(final HandleWait wait) {
		this.handleWait = wait;
	}

	@Override
	public HandleWait getHandleWait() {
		return this.handleWait;
	}
}
