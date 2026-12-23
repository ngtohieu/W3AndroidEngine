package com.etheller.warsmash.viewer5.gl;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

public class DataTexture {
	public GL20 gl;
	public int texture;
	public int format;
	public int internalFormat;
	public int width = 0;
	public int height = 0;
	/** How many uploads in a row may be skipped; a texture the driver lost is refilled by the next one after that. */
	private static final int REFRESH_UPLOADS = 120;

	public DataTexture(final GL20 gl, final int channels, final int width, final int height) {
		this.gl = gl;
		this.texture = gl.glGenTexture();
		this.format = (channels == 3 ? GL20.GL_RGB : GL20.GL_RGBA);
		this.internalFormat = (channels == 3 ? GL20.GL_RGB : GL30.GL_RGBA32F);

		DrawState.forgetTextures();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);

		this.reserve(width, height);
	}

	public void reserve(final int width, final int height) {
		if ((this.width < width) || (this.height < height)) {
			final GL20 gl = this.gl;

			this.width = Math.max(this.width, width);
			this.height = Math.max(this.height, height);

			this.lastCount = -1;
			DrawState.forgetTextures();
			gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
			// The uploads fill only the rows in use, and a texture made without data holds whatever the driver's
			// memory held (zeros on a desktop, often not on a phone); the rest is made zero, which reads as no light.
			gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, this.internalFormat, this.width, this.height, 0, this.format,
					GL20.GL_FLOAT, zeros(this.width * this.height * (this.format == GL20.GL_RGB ? 3 : 4)));
		}

	}

	/** Gives it exactly this height; what was in it is gone. */
	void setHeight(final int height) {
		this.height = 0;
		reserve(this.width, height);
	}

	private static FloatBuffer zeros(final int floats) {
		return ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
	}

	public void dispose() {
		this.gl.glDeleteTexture(this.texture);
	}

	public void bindAndUpdate(final Buffer buffer) {
		bindAndUpdate(buffer, this.width, this.height);
	}

	public void bindAndUpdate(final Buffer buffer, final int width, final int height) {
		final GL20 gl = this.gl;

		DrawState.forgetTextures();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, width, height, this.format, GL20.GL_FLOAT, buffer);
	}

	/** Uploads whole rows in the middle of the texture. */
	void bindAndUpdateRows(final Buffer buffer, final int firstRow, final int rows) {
		final GL20 gl = this.gl;

		DrawState.forgetTextures();
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, firstRow, this.width, rows, this.format, GL20.GL_FLOAT, buffer);
	}

	private float[] lastData = new float[0];
	private int lastCount = -1;
	private int lastWidth;
	private int lastHeight;
	private int skippedUploads;

	/**
	 * Uploads like {@link #bindAndUpdate(Buffer, int, int)}, unless the texels are those of the last upload. A texture
	 * that rarely changes (the lights of a scene) then costs a compare instead of a driver call that may wait for the
	 * frame still drawing from it.
	 */
	public void bindAndUpdateIfChanged(final FloatBuffer buffer, final int width, final int height) {
		final int count = buffer.remaining();
		final int start = buffer.position();
		boolean same = (count == this.lastCount) && (width == this.lastWidth) && (height == this.lastHeight)
				&& (this.skippedUploads < REFRESH_UPLOADS);
		if (same) {
			final float[] last = this.lastData;
			for (int i = 0; i < count; i++) {
				if (buffer.get(start + i) != last[i]) {
					same = false;
					break;
				}
			}
		}
		if (same) {
			this.skippedUploads++;
			return;
		}
		if (this.lastData.length < count) {
			this.lastData = new float[count];
		}
		for (int i = 0; i < count; i++) {
			this.lastData[i] = buffer.get(start + i);
		}
		this.lastCount = count;
		this.lastWidth = width;
		this.lastHeight = height;
		this.skippedUploads = 0;
		bindAndUpdate(buffer, width, height);
	}

	public void bind(final int unit) {
		final GL20 gl = this.gl;

		if (DrawState.holdsTexture(unit, this)) {
			return;
		}
		DrawState.activateUnit(gl, unit);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, this.texture);
		DrawState.textureBound(unit, this);
	}

	public int getWidth() {
		return this.width;
	}

	public int getHeight() {
		return this.height;
	}
}
