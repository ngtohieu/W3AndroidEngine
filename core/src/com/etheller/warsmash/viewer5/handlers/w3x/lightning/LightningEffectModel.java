package com.etheller.warsmash.viewer5.handlers.w3x.lightning;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.*;

import java.io.InputStream;

public class LightningEffectModel extends Model<LightningEffectModelHandler> {
	private final String typeId;
	private final String textureFilePath;
	private final float avgSegLen;
	private final float width;
	private final float[] color;
	private final float noiseScale;
	private final float texCoordScale;
	private final float duration;
	private final int version;
	public int elementBuffer;
	/** How many lightnings the element buffer has the triangles of. */
	int elementBufferLightnings;
	protected Texture texture;
	private boolean textureLoaded;

	@Override
	public void dispose() {
		this.viewer.gl.glDeleteBuffer(this.elementBuffer);
	}

	public LightningEffectModel(LightningEffectModelHandler handler, ModelViewer viewer, String extension,
								PathSolver pathSolver, String fetchUrl, String typeId, String textureFilePath,
								float avgSegLen, float width, float[] color, float noiseScale, float texCoordScale,
								float duration, int version) {
		super(handler, viewer, extension, pathSolver, fetchUrl);
		this.typeId = typeId;
		this.textureFilePath = textureFilePath;
		this.avgSegLen = avgSegLen;
		this.width = width;
		this.color = color;
		this.noiseScale = noiseScale;
		this.texCoordScale = texCoordScale;
		this.duration = duration;
		this.version = version;
	}

	public String getTypeId() {
		return typeId;
	}

	public String getTextureFilePath() {
		return textureFilePath;
	}

	public Texture getTexture() {
		return texture;
	}

	public float getAvgSegLen() {
		return avgSegLen;
	}

	public float getWidth() {
		return width;
	}

	public float[] getColor() {
		return color;
	}

	public float getNoiseScale() {
		return noiseScale;
	}

	public float getTexCoordScale() {
		return texCoordScale;
	}

	public float getDuration() {
		return duration;
	}

	public int getVersion() {
		return version;
	}

	@Override
	protected ModelInstance createInstance(int type) {
		loadTexture();
		return new LightningEffectNode(this);
	}

	@Override
	protected void lateLoad() {

	}

	/**
	 * Lightning types come from LightningData.slk, not from a file, so they load without a source stream (the base
	 * resource skips its load when there is none).
	 */
	@Override
	public void loadData(final InputStream src, final Object options) {
		this.loaded = true;
		this.ok = true;
	}

	@Override
	protected void load(InputStream src, Object options) {
		loadTexture();
	}

	/**
	 * The texture and buffer come with the first effect of the type, or shortly before it when a unit in play can cast it,
	 * not with the map's whole table of types. While the game goes on the texture is decoded aside, and the lightning
	 * draws nothing until it is there.
	 */
	public void loadTexture() {
		if (this.textureLoaded) {
			return;
		}
		this.textureLoaded = true;
		String path = textureFilePath;
		if ("".equals(path)) {
			path = "Textures\\white.blp";
		}

		try {
			this.texture = (Texture) viewer.loadInstanceTexture(path, pathSolver, solverParams);
			this.texture.setWrapS(true);

			this.bounds.fromExtents(new float[]{-width, -width, -width}, new float[]{width, width, width}, width);

			GL20 gl = Gdx.gl;
			elementBuffer = gl.glGenBuffer();
			// TODO probably dont need to bind here if we're not going to do some preliminary glBufferData call,
			// but maybe we should do such a call (isn't this inefficient?)
			gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, elementBuffer);
		}
		catch (Exception exc) {
			Log.error(exc);
			this.texture = (Texture) viewer.load("Textures\\white.blp", pathSolver, solverParams);
		}

	}

	@Override
	protected void error(Exception e) {
		Log.error(e);
	}
}
