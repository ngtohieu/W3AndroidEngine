package com.etheller.warsmash.parsers.jass.triggers;

import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;

/** What a script gets for a registered trigger event: the event is kept by its trigger, the id by this. */
public class TriggerEventHandle extends AllocatedHandle {
	private final RemovableTriggerEvent event;

	public TriggerEventHandle(final RemovableTriggerEvent event) {
		this.event = event;
	}

	/**
	 * What a native gives the script for an event that a script may register on the machine of one player only, such as
	 * those of keys, frames and sent data: the handle takes no id from the table until a script asks for it, or the
	 * handles made later would have other ids there.
	 */
	public static HandleJassValue valueOf(final HandleJassType type, final RemovableTriggerEvent event) {
		return new HandleJassValue(type, new TriggerEventHandle(event));
	}

	/** The event a script names: a game saved by an earlier version can hold the event itself in its variables. */
	public static RemovableTriggerEvent eventOf(final Object handle) {
		return handle instanceof TriggerEventHandle ? ((TriggerEventHandle) handle).event
				: (RemovableTriggerEvent) handle;
	}
}
