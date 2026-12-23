package com.etheller.warsmash.parsers.jass.triggers;

import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.GoneFromGame;
import com.etheller.interpreter.ast.util.HandleWait;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

public class LocationJass extends AbilityPointTarget implements CAllocatedHandle, GoneFromGame {
	private int handleId;
	private boolean handleReleased;
	private boolean handleIdKept;
	private int referenceCount;
	private HandleWait handleWait;

	public LocationJass(final float x, final float y, final int handleId) {
		super(x, y);
		this.handleId = handleId;
	}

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
	public boolean isHandleReleased() {
		return this.handleReleased;
	}

	@Override
	public boolean isGoneFromGame() {
		return this.handleReleased;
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
