package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.tga.TgaFile;

/**
 * The pathing textures of buildings and destructables (their pathTex and pathTexDeath fields), read once from the
 * map's data and shared by every type that names them. The game needs nothing drawn to place its pathing.
 */
public final class CPathingTextures {
	private final DataSource dataSource;
	private final Map<String, ArgbImage> textures = new HashMap<>();
	private final ArgbImage noCells = new ArgbImage(0, 0, new int[0]);

	public CPathingTextures(final DataSource dataSource) {
		this.dataSource = dataSource;
	}

	/**
	 * The footprint of a building with this path texture: null without one (the building then stands there with its
	 * collision size, like a unit), and one of no cells at all when the texture named cannot be read.
	 */
	public ArgbImage getFootprint(final String path) {
		final ArgbImage texture = get(path);
		return (texture == null) && !isNone(path) ? this.noCells : texture;
	}

	private static boolean isNone(final String path) {
		return (path == null) || path.isEmpty() || "_".equals(path) || "none".equalsIgnoreCase(path);
	}

	/** The texture at the path, or null for none ("" or "_") or one that cannot be read. */
	public ArgbImage get(final String path) {
		if (isNone(path)) {
			return null;
		}
		final String key = path.toLowerCase(Locale.ROOT);
		ArgbImage texture = this.textures.get(key);
		if ((texture == null) && !this.textures.containsKey(key)) {
			try {
				// Footprints are simulation data: no graphics package may change them.
				final DataSource data = this.dataSource.graphicsIndependent();
				if (!data.has(path)) {
					Log.warn("Pathing texture not found: " + path);
					this.textures.put(key, null);
					return null;
				}
				texture = read(data, path);
				this.textures.put(key, texture);
			}
			catch (final Exception exc) {
				Log.error("Failure to get pathing " + path + ": " + exc.getClass() + ":" + exc.getMessage());
				this.textures.put(key, null);
			}
		}
		return texture;
	}

	private static ArgbImage read(final DataSource data, final String path) throws IOException {
		try (InputStream stream = data.getResourceAsStream(path)) {
			if (stream == null) {
				throw new IOException(path + " is listed but cannot be read");
			}
			return path.toLowerCase(Locale.ROOT).endsWith(".tga") ? TgaFile.readTGAPixels(path, stream)
					: ImageUtils.getArgbImage(stream, path);
		}
	}

	/**
	 * Reads the pathing textures of the map's own that its unit and destructable types name, before the game starts:
	 * one that does not read is left out, or stops the start of a game that has to be the same elsewhere.
	 */
	public void readImported(final War3Map map, final ObjectData units, final ObjectData destructables)
			throws IOException {
		final Set<String> paths = new LinkedHashSet<>();
		for (final String id : units.keySet()) {
			paths.add(units.get(id).getFieldAsString("pathTex", 0));
		}
		for (final String id : destructables.keySet()) {
			final GameObject row = destructables.get(id);
			paths.add(row.getFieldAsString("pathTex", 0));
			paths.add(row.getFieldAsString("pathTexDeath", 0));
		}
		readImported(map, paths);
	}

	/** As {@link #readImported(War3Map, ObjectData, ObjectData)}, for the textures at these paths. */
	public void readImported(final War3Map map, final Set<String> paths) throws IOException {
		final DataSource campaign = map.getCampaignContentsDataSource();
		for (final String path : paths) {
			if (isNone(path)
					|| !(map.getMapContentsDataSource().has(path) || ((campaign != null) && campaign.has(path)))) {
				continue;
			}
			map.getLeftOutFiles().addSimulationFile(path);
			if (get(path) == null) {
				try {
					read(this.dataSource.graphicsIndependent(), path);
				}
				catch (final IOException e) {
					map.leaveOut(path, "what names it has no pathing", e);
				}
				catch (final RuntimeException e) {
					map.leaveOut(path, "what names it has no pathing", new IOException(e.toString(), e));
				}
			}
		}
	}
}
