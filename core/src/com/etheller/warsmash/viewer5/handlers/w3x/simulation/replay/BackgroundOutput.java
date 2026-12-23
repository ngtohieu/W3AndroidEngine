package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import java.io.IOException;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Writes blocks of bytes in their order on a thread of its own. What fails there is thrown by the next call; nothing
 * is written after it.
 */
final class BackgroundOutput {
	interface Target {
		void write(byte[] bytes) throws IOException;
	}

	interface Closing {
		void close() throws IOException;
	}

	/** Tells the thread that nothing comes after it. */
	private final byte[] end = new byte[0];
	private final LinkedBlockingQueue<byte[]> blocks = new LinkedBlockingQueue<>();
	private final Target target;
	private final Closing closing;
	private final Thread thread;
	private volatile IOException failure;

	BackgroundOutput(final Target target, final Closing closing) {
		this.target = target;
		this.closing = closing;
		this.thread = new Thread(this::run, "Replay writer");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	void write(final byte[] bytes) throws IOException {
		throwFailure();
		this.blocks.add(bytes);
	}

	/** Closes the target once what is waiting is written. */
	void close() {
		this.blocks.add(this.end);
	}

	/** Waits for the target to be closed; false when a write or the closing failed or is still not done. */
	boolean finished(final long millis) {
		try {
			this.thread.join(millis);
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return !this.thread.isAlive() && (this.failure == null);
	}

	private void throwFailure() throws IOException {
		final IOException failed = this.failure;
		if (failed != null) {
			throw new IOException(failed.getMessage(), failed);
		}
	}

	private void run() {
		try {
			for (byte[] bytes = this.blocks.take(); bytes != this.end; bytes = this.blocks.take()) {
				this.target.write(bytes);
			}
		}
		catch (final Throwable e) {
			// Whatever it was, it ends the recording and not the game.
			this.failure = asFailure(e);
			this.blocks.clear();
		}
		try {
			this.closing.close();
		}
		catch (final Throwable e) {
			if (this.failure == null) {
				this.failure = asFailure(e);
			}
		}
	}

	private static IOException asFailure(final Throwable e) {
		return e instanceof IOException ? (IOException) e : new IOException(e);
	}
}
