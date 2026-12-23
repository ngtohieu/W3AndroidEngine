package com.etheller.interpreter.ast.util;

/**
 * A handle numbered from the game's handle table when it is made. Its id goes back to the table once, when the handle
 * is destroyed; a script may still hold it afterwards and must read the same id from it.
 */
public interface CAllocatedHandle extends CHandle {
	void setHandleId(int handleId);

	/** @return true the first time only, so a handle destroyed twice gives its id back once */
	boolean releaseHandle();

	/** Whether the handle was destroyed; a script may still hold it. */
	boolean isHandleReleased();

	/**
	 * A local variable still pointed at the handle when its function returned. 1.29 then never gives the id again,
	 * not even after the handle is destroyed (parameters do not count).
	 */
	void keepHandleId();

	boolean isHandleIdKept();

	/**
	 * Script variables and hashtable entries that point at the handle; a destroyed handle's id waits until none do.
	 *
	 * @return the count after the change
	 */
	int changeReferenceCount(int delta);

	int getReferenceCount();

	/** Set while the destroyed handle's id waits for the references; null otherwise. */
	void setHandleWait(HandleWait wait);

	HandleWait getHandleWait();
}
