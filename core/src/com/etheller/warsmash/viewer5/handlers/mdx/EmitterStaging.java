package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;

import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;

/**
 * Collects the particles, ribbons and splats of all instances a scene is about to draw and uploads them in one piece:
 * in a battle hundreds of small fires had an upload each.
 */
public final class EmitterStaging {
	private MdxEmitter<?, ?, ?>[] emitters = new MdxEmitter<?, ?, ?>[64];
	private int count;
	private int total;

	/** Takes the emitters at these nodes, with what they have to draw now. */
	void add(final SkeletalNode[] nodes, final int[] emitterNodes) {
		for (final int node : emitterNodes) {
			final MdxEmitter<?, ?, ?> emitter = (MdxEmitter<?, ?, ?>) nodes[node].object;
			final int drawn = GeometryEmitterFuncs.drawCount(emitter);
			emitter.drawn = drawn;
			if (drawn > 0) {
				emitter.firstDrawn = this.total;
				this.total += drawn;
				if (this.count == this.emitters.length) {
					this.emitters = Arrays.copyOf(this.emitters, this.count * 2);
				}
				this.emitters[this.count++] = emitter;
			}
		}
	}

	/** Uploads what was collected, from which the emitters are then drawn, and begins anew. */
	public void upload(final ModelViewer viewer) {
		if (this.total == 0) {
			return;
		}
		final long stagingStart = PerfStats.microStart();
		final int bytes = this.total * GeometryEmitterFuncs.BYTES_PER_OBJECT;
		final ClientBuffer buffer = viewer.buffer;
		// the particles are a few more or less in each frame, for which the buffer is not made anew
		buffer.reserve(Integer.highestOneBit(bytes) * 2);
		for (int i = 0; i < this.count; i++) {
			GeometryEmitterFuncs.stage(this.emitters[i], buffer);
		}
		PerfStats.micro(PerfStats.Micro.EMITTER_STAGING, stagingStart);
		final long uploadStart = PerfStats.microStart();
		viewer.emitterStream.write(buffer.byteView, bytes, viewer.frame);
		PerfStats.micro(PerfStats.Micro.EMITTER_UPLOAD, uploadStart);
		PerfStats.count(PerfStats.Count.EMITTER_PARTICLES, this.total);
		Arrays.fill(this.emitters, 0, this.count, null);
		this.count = 0;
		this.total = 0;
	}
}
