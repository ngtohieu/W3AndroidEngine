package com.etheller.interpreter.ast.scope.trigger;

public abstract class RemovableTriggerEvent {
	public RemovableTriggerEvent(final Trigger t) {
		if (t != null)
			t.addEvent(this);
	}

	public abstract void remove();

	/** Whether the event can only come from this object, so that it is over when the object is gone. */
	public boolean isOnlyFrom(final Object source) {
		return false;
	}

	/** Whether what the event was registered for has left the game, so that it never happens again. */
	public boolean isGone() {
		return false;
	}

//	RemovableTriggerEvent DO_NOTHING = new RemovableTriggerEvent() {
//		@Override
//		public void remove() {
//		}
//	};

	public static RemovableTriggerEvent doNothing(final Trigger trigger) {
		return new DoNothing(trigger);
	}

	private static final class DoNothing extends RemovableTriggerEvent {
		private DoNothing(final Trigger trigger) {
			super(trigger);
		}

		@Override
		public void remove() {
		}
	}
}
