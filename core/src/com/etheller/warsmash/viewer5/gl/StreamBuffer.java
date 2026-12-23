package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/**
 * Vertex buffers written many times a frame, such as the particles of every model drawn. Each write gets its own
 * buffer, reused only some frames later when the GPU is done with it, so the driver neither gives it fresh storage
 * nor waits for draws still reading it.
 */
public final class StreamBuffer {
	private static final int FRAMES = 3;

	private final GL30 gl;
	private final int[][] buffers = new int[FRAMES][0];
	private final int[][] capacities = new int[FRAMES][0];
	private int frame = -1;
	private int slot;
	private int used;
	private int current;
	/** Less than this in the buffers of a frame is not worth letting go of. */
	private static final int SMALL = 1 << 17;
	private final RecentPeak recent = new RecentPeak();
	private int written;
	/** How many of the frames to come make their buffers anew. */
	private int renewed;

	public StreamBuffer(final GL30 gl) {
		this.gl = gl;
	}

	/**
	 * Writes the first bytes of the data into a buffer of its own and leaves it bound.
	 */
	public void write(final ByteBuffer data, final int bytes, final int frame) {
		final GL30 gl = this.gl;
		if (frame != this.frame) {
			this.frame = frame;
			this.slot = Math.floorMod(frame, FRAMES);
			this.used = 0;
			letGoOfPeak();
		}
		int[] buffers = this.buffers[this.slot];
		int[] capacities = this.capacities[this.slot];
		if (this.used == buffers.length) {
			final int size = Math.max(16, buffers.length * 2);
			buffers = this.buffers[this.slot] = Arrays.copyOf(buffers, size);
			capacities = this.capacities[this.slot] = Arrays.copyOf(capacities, size);
			for (int i = this.used; i < size; i++) {
				buffers[i] = gl.glGenBuffer();
			}
		}
		final int index = this.used++;
		this.written += bytes;
		this.current = buffers[index];
		DrawState.bindArrayBuffer(gl, this.current);
		data.position(0);
		data.limit(bytes);
		if (bytes > capacities[index]) {
			capacities[index] = Math.max(bytes, capacities[index] * 2);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, capacities[index], null, GL20.GL_DYNAMIC_DRAW);
		}
		gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, bytes, data);
		data.clear();
	}

	/** The buffers of a frame that is over: those of a peak are deleted, each frame's when its turn comes. */
	private void letGoOfPeak() {
		int held = 0;
		for (final int capacity : this.capacities[this.slot]) {
			held += capacity;
		}
		if (this.recent.frame(this.written, held) >= 0) {
			this.renewed = FRAMES;
		}
		this.written = 0;
		if (this.renewed == 0) {
			return;
		}
		this.renewed--;
		if (held > SMALL) {
			delete(this.buffers[this.slot]);
			this.buffers[this.slot] = new int[0];
			this.capacities[this.slot] = new int[0];
			// the name may be given to another buffer, which is not bound then
			DrawState.forgetGeometry();
		}
	}

	public void bind() {
		DrawState.bindArrayBuffer(this.gl, this.current);
	}

	public void dispose() {
		for (final int[] buffers : this.buffers) {
			delete(buffers);
		}
	}

	private void delete(final int[] buffers) {
		for (final int buffer : buffers) {
			this.gl.glDeleteBuffer(buffer);
		}
	}
}
