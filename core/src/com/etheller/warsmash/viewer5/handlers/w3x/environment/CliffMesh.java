package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

public class CliffMesh {
	public int vertexBuffer;
	public int uvBuffer;
	public int normalBuffer;
	public int indexBuffer;
	public int instanceBuffer;
	public int indices;

	// The cliffs of the whole map are queued every frame but rarely change, so the instance buffer is only sent when
	// the queue differs from what was sent last; sending it every frame was most of the cliff cost on phones.
	private float[] renderJobs = new float[16 * 16];
	private int renderJobCount;
	private float[] uploadedJobs = new float[0];
	private int uploadedJobCount = -1;
	private FloatBuffer uploadBuffer;
	private final GL30 gl;
	private final VertexArrays arrays;
	private final String path;
	/** The files of a model not read yet, null once it is. */
	private DataSource dataSource;

	public void dispose() {
		if (this.dataSource != null) {
			return;
		}
		this.arrays.dispose();
		this.gl.glDeleteBuffer(this.vertexBuffer);
		this.gl.glDeleteBuffer(this.uvBuffer);
		this.gl.glDeleteBuffer(this.normalBuffer);
		this.gl.glDeleteBuffer(this.indexBuffer);
		this.gl.glDeleteBuffer(this.instanceBuffer);
	}

	/** The model is read when the first cliff of the map takes it: a map has few of the hundreds there are. */
	public CliffMesh(final String path, final DataSource dataSource, final GL30 gl) {
		this.path = path;
		this.dataSource = dataSource;
		this.gl = gl;
		this.arrays = new VertexArrays(gl);
	}

	void load() throws IOException {
		if (this.dataSource == null) {
			return;
		}
		final DataSource dataSource = this.dataSource;
		final String path = this.path;
		if (path.endsWith(".mdx") || path.endsWith(".MDX")) {
			final java.nio.ByteBuffer bytes = dataSource.read(path);
			if (bytes == null) {
				throw new java.io.FileNotFoundException(path + " (not in the game data)");
			}
			final MdlxModel model = new MdlxModel(bytes);
			if (model.getGeosets().isEmpty()) {
				throw new IOException(path + " is a cliff model without geometry");
			}
			final MdlxGeoset geoset = model.getGeosets().get(0);

			this.vertexBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.vertexBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getVertices().length * 4,
					RenderMathUtils.wrap(geoset.getVertices()), GL20.GL_STATIC_DRAW);

			this.uvBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.uvBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getUvSets()[0].length * 4,
					RenderMathUtils.wrap(geoset.getUvSets()[0]), GL20.GL_STATIC_DRAW);

			this.normalBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.normalBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getNormals().length * 4,
					RenderMathUtils.wrap(geoset.getNormals()), GL20.GL_STATIC_DRAW);

			this.instanceBuffer = gl.glGenBuffer();

			this.indices = geoset.getFaces().length;
			this.indexBuffer = gl.glGenBuffer();
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.indexBuffer);
			gl.glBufferData(GL20.GL_ARRAY_BUFFER, geoset.getFaces().length * 2,
					RenderMathUtils.wrapFaces(geoset.getFaces()), GL20.GL_STATIC_DRAW);
		}
		this.dataSource = null;
	}

	public void renderQueue(final float[] position) {
		if ((this.renderJobCount + 4) > this.renderJobs.length) {
			this.renderJobs = Arrays.copyOf(this.renderJobs, this.renderJobs.length * 2);
		}
		System.arraycopy(position, 0, this.renderJobs, this.renderJobCount, 4);
		this.renderJobCount += 4;
	}

	// Arrays.equals over a range needs a newer Android than the port supports.
	private boolean sameAsUploaded(final int jobCount) {
		final float[] jobs = this.renderJobs;
		final float[] uploaded = this.uploadedJobs;
		for (int i = 0; i < jobCount; i++) {
			if (jobs[i] != uploaded[i]) {
				return false;
			}
		}
		return true;
	}

	/** Leaves its own vertex array object bound; the caller goes back to the one everything else is drawn with. */
	public void render(final ShaderProgram cliffShader) {
		final int jobCount = this.renderJobCount;
		if (jobCount == 0) {
			return;
		}
		this.renderJobCount = 0;

		if ((jobCount != this.uploadedJobCount) || !sameAsUploaded(jobCount)) {
			if (this.uploadedJobs.length < jobCount) {
				this.uploadedJobs = new float[this.renderJobs.length];
				this.uploadBuffer = ByteBuffer.allocateDirect(this.renderJobs.length * 4).order(ByteOrder.nativeOrder())
						.asFloatBuffer();
			}
			System.arraycopy(this.renderJobs, 0, this.uploadedJobs, 0, jobCount);
			this.uploadedJobCount = jobCount;
			this.uploadBuffer.clear();
			this.uploadBuffer.put(this.renderJobs, 0, jobCount);
			this.uploadBuffer.flip();
			this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.instanceBuffer);
			this.gl.glBufferData(GL20.GL_ARRAY_BUFFER, jobCount * 4, this.uploadBuffer, GL20.GL_STATIC_DRAW);
		}

		if (this.arrays.bind(cliffShader)) {
			setUpArrays(cliffShader);
		}
		PerfStats.draw();
		this.gl.glDrawElementsInstanced(GL20.GL_TRIANGLES, this.indices, GL30.GL_UNSIGNED_SHORT, 0, jobCount / 4);
	}

	private void setUpArrays(final ShaderProgram cliffShader) {
		array(cliffShader, "vPosition", this.vertexBuffer, 3);
		array(cliffShader, "vUV", this.uvBuffer, 2);
		array(cliffShader, "vNormal", this.normalBuffer, 3);
		array(cliffShader, "vOffset", this.instanceBuffer, 4);
		this.gl.glVertexAttribDivisor(cliffShader.getAttributeLocation("vOffset"), 1);
		this.gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, this.indexBuffer);
	}

	private void array(final ShaderProgram cliffShader, final String name, final int buffer, final int floats) {
		final int location = cliffShader.getAttributeLocation(name);
		this.gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, buffer);
		this.gl.glEnableVertexAttribArray(location);
		this.gl.glVertexAttribPointer(location, floats, GL20.GL_FLOAT, false, 0, 0);
	}
}
