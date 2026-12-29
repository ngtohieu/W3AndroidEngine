package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.viewer5.gl.TextureUnits;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;

/**
 * The environment map the HD materials reflect and are lit by. The graphics packages ship it as cube maps of a
 * tileset's day and night, chosen by the tables of the world editor data; the cube is laid out once as the
 * latitude / longitude picture the material shader samples, and the night map fades in over the day map as the
 * night comes.
 */
public final class HdEnvironmentMaps {
	/** The texture unit the HD material shader reads the map from. */
	public static final int UNIT = 5;
	private static final int WIDTH = 512;
	private static final int HEIGHT = 256;
	/** The picture's smallest level, a single texel. */
	public static final int LAST_LEVEL = 31 - Integer.numberOfLeadingZeros(WIDTH);
	/** The probe's second level: its sharpest one is more detail than the picture keeps. */
	private static final int FACE_LEVEL = 1;
	private static final int BLEND_STEPS = 16;
	private static final int DX10_DATA_OFFSET = 148;

	private final byte[] day;
	private final byte[] night;
	private Texture texture;
	private Pixmap pixmap;
	private int shownStep = -1;

	private HdEnvironmentMaps(final byte[] day, final byte[] night) {
		this.day = day;
		this.night = night;
	}

	/**
	 * The maps of the world of a tileset, or of the portraits (the editor data's portrait table); null when the data
	 * has no map to name or the files are not there.
	 */
	public static HdEnvironmentMaps forWorld(final DataSource data, final DataTable editorData, final char tileset) {
		return load(data, editorData, "DayEnvironmentMap", "NightEnvironmentMap", tileset);
	}

	public static HdEnvironmentMaps forPortraits(final DataSource data, final DataTable editorData) {
		return load(data, editorData, "PortraitEnvironmentMap", "PortraitEnvironmentMap", '\0');
	}

	private static HdEnvironmentMaps load(final DataSource data, final DataTable editorData, final String dayTable,
			final String nightTable, final char tileset) {
		if ((data == null) || (editorData == null)) {
			return null;
		}
		final byte[] day = readEquirect(data, entry(editorData, dayTable, tileset));
		if (day == null) {
			return null;
		}
		final byte[] night = dayTable.equals(nightTable) ? day : readEquirect(data, entry(editorData, nightTable, tileset));
		return new HdEnvironmentMaps(day, night == null ? day : night);
	}

	private static String entry(final DataTable editorData, final String table, final char tileset) {
		final Element element = editorData.get(table);
		if (element == null) {
			return null;
		}
		String path = tileset == '\0' ? null : element.getField(String.valueOf(tileset));
		if ((path == null) || path.isEmpty()) {
			path = element.getField("Default");
		}
		return path;
	}

	private static byte[] readEquirect(final DataSource data, final String configured) {
		if ((configured == null) || configured.isEmpty()) {
			return null;
		}
		String path = configured.replace('/', '\\');
		final int dot = path.lastIndexOf('.');
		if (dot > path.lastIndexOf('\\')) {
			path = path.substring(0, dot);
		}
		path += ".dds";
		try {
			if (!data.has(path)) {
				return null;
			}
			final byte[] file;
			try (InputStream stream = data.getResourceAsStream(path)) {
				file = StreamBytes.readAll(stream);
			}
			return equirectOfCube(file);
		}
		catch (final IOException | RuntimeException e) {
			return null;
		}
	}

	/** The six faces of a block compressed cube, each followed by its own smaller levels, as one RGBA picture. */
	private static byte[] equirectOfCube(final byte[] file) throws IOException {
		final ByteBuffer header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		final int size = header.getInt(16);
		final int levels = Math.max(1, header.getInt(28));
		final boolean cube = (header.getInt(112) & 0xFE00) == 0xFE00;
		if (!cube || (size < 4) || (header.getInt(84) != 0x30315844) || (levels <= FACE_LEVEL)) {
			throw new IOException("Not a cube map this reader knows");
		}
		final int faceSize = size >> FACE_LEVEL;
		long faceBytes = 0;
		long levelOffset = 0;
		for (int level = 0; level < levels; level++) {
			final int levelSize = Math.max(1, size >> level);
			final long bytes = (long) Math.max(1, (levelSize + 3) / 4) * Math.max(1, (levelSize + 3) / 4) * 8;
			if (level < FACE_LEVEL) {
				levelOffset += bytes;
			}
			faceBytes += bytes;
		}
		final long faceLevelBytes = (long) Math.max(1, (faceSize + 3) / 4) * Math.max(1, (faceSize + 3) / 4) * 8;
		final byte[][] faces = new byte[6][];
		for (int face = 0; face < 6; face++) {
			final ByteBuffer dds = ByteBuffer.allocate((int) (128 + faceLevelBytes)).order(ByteOrder.LITTLE_ENDIAN);
			dds.putInt(0, 0x20534444);
			dds.putInt(4, 124);
			dds.putInt(8, 0x1007);
			dds.putInt(12, faceSize);
			dds.putInt(16, faceSize);
			dds.putInt(76, 32);
			dds.putInt(80, 4);
			dds.putInt(84, 0x31545844);
			final long start = DX10_DATA_OFFSET + (face * faceBytes) + levelOffset;
			System.arraycopy(file, (int) start, dds.array(), 128, (int) faceLevelBytes);
			final ByteBuffer rgba = DdsDecoder.decode(dds).getRgba();
			faces[face] = new byte[faceSize * faceSize * 4];
			rgba.duplicate().get(faces[face]);
		}
		final byte[] picture = new byte[WIDTH * HEIGHT * 4];
		for (int y = 0; y < HEIGHT; y++) {
			final double elevation = Math.PI * (0.5 - ((y + 0.5) / HEIGHT));
			final double up = Math.sin(elevation);
			final double flat = Math.cos(elevation);
			for (int x = 0; x < WIDTH; x++) {
				final double around = (2 * Math.PI * ((x + 0.5) / WIDTH)) - Math.PI;
				// The world's z axis is up, and the cube's y; the cube's z points along the world's -y, which keeps the
				// cube a turned copy of the world rather than a mirrored one.
				final double wx = Math.sin(around) * flat;
				final double wy = Math.cos(around) * flat;
				sampleCube(faces, faceSize, wx, up, -wy, picture, ((y * WIDTH) + x) * 4);
			}
		}
		return picture;
	}

	private static void sampleCube(final byte[][] faces, final int size, final double x, final double y,
			final double z, final byte[] out, final int at) {
		final double ax = Math.abs(x);
		final double ay = Math.abs(y);
		final double az = Math.abs(z);
		final int face;
		final double u;
		final double v;
		if ((ax >= ay) && (ax >= az)) {
			face = x > 0 ? 0 : 1;
			u = x > 0 ? -z / ax : z / ax;
			v = -y / ax;
		}
		else if (ay >= az) {
			face = y > 0 ? 2 : 3;
			u = x / ay;
			v = y > 0 ? z / ay : -z / ay;
		}
		else {
			face = z > 0 ? 4 : 5;
			u = z > 0 ? x / az : -x / az;
			v = -y / az;
		}
		final double fx = Math.max(0, Math.min(size - 1.001, ((u + 1) * 0.5 * size) - 0.5));
		final double fy = Math.max(0, Math.min(size - 1.001, ((v + 1) * 0.5 * size) - 0.5));
		final int x0 = (int) fx;
		final int y0 = (int) fy;
		final double tx = fx - x0;
		final double ty = fy - y0;
		final byte[] pixels = faces[face];
		for (int channel = 0; channel < 3; channel++) {
			final double top = (value(pixels, size, x0, y0, channel) * (1 - tx))
					+ (value(pixels, size, x0 + 1, y0, channel) * tx);
			final double bottom = (value(pixels, size, x0, y0 + 1, channel) * (1 - tx))
					+ (value(pixels, size, x0 + 1, y0 + 1, channel) * tx);
			out[at + channel] = (byte) Math.round((top * (1 - ty)) + (bottom * ty));
		}
		out[at + 3] = (byte) 255;
	}

	private static int value(final byte[] pixels, final int size, final int x, final int y, final int channel) {
		return pixels[(((y * size) + x) * 4) + channel] & 0xFF;
	}

	/** The picture for the given night level (0 by day, 1 at night); the texture is made here, on the render thread. */
	public Texture texture(final float night) {
		final int step = Math.round(Math.max(0f, Math.min(1f, night)) * BLEND_STEPS);
		if ((this.texture == null) || (step != this.shownStep)) {
			TextureUnits.onUnit(Gdx.gl, UNIT, () -> show(step));
		}
		return this.texture;
	}

	private void show(final int step) {
		if (this.texture == null) {
			this.pixmap = new Pixmap(WIDTH, HEIGHT, Pixmap.Format.RGBA8888);
			this.texture = new Texture(this.pixmap, true);
			this.texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
			this.texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.ClampToEdge);
		}
		if (step != this.shownStep) {
			final float mix = step / (float) BLEND_STEPS;
			final ByteBuffer pixels = this.pixmap.getPixels();
			pixels.clear();
			final byte[] row = new byte[WIDTH * 4];
			for (int y = 0; y < HEIGHT; y++) {
				final int from = y * WIDTH * 4;
				for (int i = 0; i < row.length; i++) {
					final int a = this.day[from + i] & 0xFF;
					final int b = this.night[from + i] & 0xFF;
					row[i] = (byte) Math.round((a * (1 - mix)) + (b * mix));
				}
				pixels.put(row);
			}
			pixels.flip();
			this.texture.draw(this.pixmap, 0, 0);
			this.texture.bind();
			Gdx.gl.glGenerateMipmap(GL20.GL_TEXTURE_2D);
			this.shownStep = step;
		}
	}

	public void dispose() {
		if (this.texture != null) {
			this.texture.dispose();
			this.pixmap.dispose();
			this.texture = null;
		}
	}
}
