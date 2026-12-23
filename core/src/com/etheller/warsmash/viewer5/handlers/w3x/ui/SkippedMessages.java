package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayDeque;

import com.etheller.warsmash.util.WarsmashConstants;

/** The messages of the steps of a skip, which are shown at its end with the time they have left. */
final class SkippedMessages<T> {
	interface Shown<T> {
		void show(T message, float duration, float elapsed);
	}

	private static final class Message<T> {
		private final T message;
		private final float duration;
		private final int tick;

		Message(final T message, final float duration, final int tick) {
			this.message = message;
			this.duration = duration;
			this.tick = tick;
		}
	}

	private final int limit;
	private final float fadeSeconds;
	private final ArrayDeque<Message<T>> messages = new ArrayDeque<>();

	/** @param limit how many fit on the screen: the oldest go as newer ones come */
	SkippedMessages(final int limit, final float fadeSeconds) {
		this.limit = limit;
		this.fadeSeconds = fadeSeconds;
	}

	/** @param duration in seconds, 0 for one that stays */
	void add(final T message, final float duration, final int tick) {
		if (this.messages.size() == this.limit) {
			this.messages.removeFirst();
		}
		this.messages.addLast(new Message<>(message, duration, tick));
	}

	void clear() {
		this.messages.clear();
	}

	void show(final int tick, final Shown<T> shown) {
		for (final Message<T> message : this.messages) {
			final float elapsed = Math.max(0, tick - message.tick) * WarsmashConstants.SIMULATION_STEP_TIME;
			if ((message.duration == 0) || (elapsed < (Math.max(0, message.duration) + this.fadeSeconds))) {
				shown.show(message.message, message.duration, elapsed);
			}
		}
		this.messages.clear();
	}
}
