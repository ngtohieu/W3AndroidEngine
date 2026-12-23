package com.etheller.warsmash.datasources;

import java.util.Locale;

import com.etheller.warsmash.util.DataSourceFileHandle;

/**
 * Finds an asset that a data source does not have under the path it was asked for.
 * <p>
 * Reforged campaign maps, the 3.0 skin tables and even some Classic models name files that only the HD packages
 * have (units such as the Chaplain, effects, cinematic doodads, bridge textures); the game shows those in Classic
 * graphics too. The packages are layers of the Classic data (war3.w3mod\_de.w3mod, war3.w3mod\_hd.w3mod in CASC, the
 * same folders in a prepared data folder), so a path below them resolves through the usual prefixes. Scripts also
 * write paths with doubled separators or with the absolute path of the editor's import folder.
 * <p>
 * The rule for the names of maps is here for all who read files. Slashes and letter case never matter to a data source.
 * Beyond that a file that is there under the name as written comes first; then the name without blanks at its ends,
 * doubled separators and a separator in front; then, for pictures and models, the other formats of the same name.
 */
public final class AssetPathFallback {
	// The DE package holds lighter versions of the same models.
	private static final String[] GRAPHICS_PACKAGES = { "_de.w3mod", "_hd.w3mod" };
	private static final String IMPORT_FOLDER = "war3mapimported\\";
	private static final String DIFFUSE_SUFFIX = "_diffuse";
	private static final String SHORT_DIFFUSE_SUFFIX = "_dif";
	private static final String TEXTURES_FOLDER = "textures\\";
	private static final String ART_FOLDER = "\\assets\\art\\";
	private static final String BUILD_FOLDER = "\\bz\\";
	private static final String GAME_FOLDER = "\\war3.w3mod\\";

	/** For each extension the others that stand in for it; the .dds of a picture is among its {@link #textureNames}. */
	private static final String[][] FORMATS = { { ".dds", ".blp", ".tga" }, { ".blp", ".tga" }, { ".tga", ".blp" },
			{ ".mdx", ".mdl" }, { ".mdl", ".mdx" } };

	private AssetPathFallback() {
	}

	/**
	 * Returns a path that the data source has for the asset, or null. Call it only for a path the data source does not
	 * have, so that a Classic file always wins over the packages.
	 */
	public static String find(final DataSource dataSource, final String path) {
		if ((path == null) || path.isEmpty()) {
			return null;
		}
		final String normalized = normalize(path);
		final String found = findAs(dataSource, path, normalized);
		if (found != null) {
			return found;
		}
		// Only when no package has the file either: a model made for the packages may stand over Classic files.
		for (final String[] formats : FORMATS) {
			if (normalized.regionMatches(true, normalized.length() - 4, formats[0], 0, 4)) {
				final String base = normalized.substring(0, normalized.length() - 4);
				for (int i = 1; i < formats.length; i++) {
					final String other = findAs(dataSource, path, base + formats[i]);
					if (other != null) {
						return other;
					}
				}
			}
		}
		return null;
	}

	/** The path a file that has only one format (a table, an interface file) is there under; null when it is not. */
	public static String findExact(final DataSource dataSource, final String path) {
		if (dataSource.has(path)) {
			return path;
		}
		final String normalized = normalize(path);
		return !normalized.equals(path) && dataSource.has(normalized) ? normalized : null;
	}

	/** The path with the given extension in place of the one it may have; a dot of a folder's name is none. */
	public static String withExtension(final String path, final String extension) {
		final String trimmed = path.trim();
		final int dot = trimmed.lastIndexOf('.');
		return (dot > Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\')) ? trimmed.substring(0, dot) : trimmed)
				+ extension;
	}

	/** The path of a model without its .mdl or .mdx; any other ending is part of the name. */
	public static String withoutModelExtension(final String path) {
		final String trimmed = path.trim();
		return trimmed.regionMatches(true, trimmed.length() - 4, ".mdl", 0, 4)
				|| trimmed.regionMatches(true, trimmed.length() - 4, ".mdx", 0, 4)
						? trimmed.substring(0, trimmed.length() - 4)
						: trimmed;
	}

	private static String findAs(final DataSource dataSource, final String path, final String normalized) {
		final String[] candidates = textureNames(normalized);
		for (final String candidate : candidates) {
			if (!candidate.equals(path) && dataSource.has(candidate)) {
				return candidate;
			}
		}
		for (final String graphicsPackage : GRAPHICS_PACKAGES) {
			for (final String candidate : candidates) {
				final String packaged = graphicsPackage + "\\" + candidate;
				if (dataSource.has(packaged)) {
					return packaged;
				}
			}
		}
		if (DataSourceFileHandle.isSoundPath(normalized)) {
			// The speech of the creeps (the Stonemaul ogres' "What" lines) is in the language folder of the HD and DE
			// packages only; the Classic data of the same install has none. The packages carry the speech of the
			// data's own language, which a chosen language without a file of its own falls back to.
			final String chosen = GameLanguage.inGame().toLowerCase(Locale.US);
			final String own = GameLanguage.ofData().toLowerCase(Locale.US);
			for (final String locale : own.equals(chosen) ? new String[] { chosen } : new String[] { chosen, own }) {
				for (final String graphicsPackage : GRAPHICS_PACKAGES) {
					final String localized = graphicsPackage + "\\_locales\\" + locale + ".w3mod\\" + normalized;
					if (dataSource.has(localized)) {
						return localized;
					}
				}
			}
		}
		if (isTexturePath(normalized)) {
			// Models name shared textures (the gore of the skeletons) by the folder of the artists' build tree, but the
			// game ships them flat in Textures.
			final String name = normalized.substring(normalized.lastIndexOf('\\') + 1);
			for (final String candidate : textureNames(TEXTURES_FOLDER + name)) {
				if (dataSource.has(candidate)) {
					return candidate;
				}
				for (final String graphicsPackage : GRAPHICS_PACKAGES) {
					final String packaged = graphicsPackage + "\\" + candidate;
					if (dataSource.has(packaged)) {
						return packaged;
					}
				}
			}
		}
		return null;
	}

	/**
	 * The names a texture can have in 2.0 and later data: the Classic name, the same name as .dds, and the .dds with the
	 * "_diffuse" suffix of the new material textures (some Classic bridge and tileset textures too).
	 */
	private static String[] textureNames(final String path) {
		final int dotIndex = path.lastIndexOf('.');
		if ((dotIndex == -1) || (dotIndex < path.lastIndexOf('\\'))) {
			return new String[] { path };
		}
		final String extension = path.substring(dotIndex).toLowerCase(Locale.US);
		if (!".blp".equals(extension) && !".dds".equals(extension) && !".tga".equals(extension)
				&& !isSourceImage(extension)) {
			return new String[] { path };
		}
		final String base = path.substring(0, dotIndex);
		if (base.toLowerCase(Locale.US).endsWith(DIFFUSE_SUFFIX)) {
			return new String[] { path, base + ".dds" };
		}
		if (base.toLowerCase(Locale.US).endsWith(SHORT_DIFFUSE_SUFFIX)) {
			// some models keep the artists' short name of the colour map ("_dif")
			return new String[] { path, base + ".dds", base + "fuse.dds" };
		}
		return new String[] { path, base + ".dds", base + DIFFUSE_SUFFIX + ".dds" };
	}

	public static boolean isTexturePath(final String path) {
		final int dotIndex = path.lastIndexOf('.');
		if ((dotIndex == -1) || (dotIndex < path.lastIndexOf('\\'))) {
			return false;
		}
		final String extension = path.substring(dotIndex).toLowerCase(Locale.US);
		return ".blp".equals(extension) || ".dds".equals(extension) || ".tga".equals(extension)
				|| isSourceImage(extension);
	}

	/** Source art formats that Reforged models may name for a texture the game ships as .dds. */
	private static boolean isSourceImage(final String extension) {
		return ".png".equals(extension) || ".tif".equals(extension) || ".tiff".equals(extension)
				|| ".jpg".equals(extension) || ".jpeg".equals(extension) || ".bmp".equals(extension);
	}

	/**
	 * Backslash separated path without blanks at its ends or doubled separators, and relative to the map for an absolute path into the
	 * editor's import folder.
	 */
	public static String normalize(final String written) {
		final String path = written.trim();
		final StringBuilder builder = new StringBuilder(path.length());
		for (int i = 0; i < path.length(); i++) {
			char c = path.charAt(i);
			if (c == '/') {
				c = '\\';
			}
			if ((c == '\\') && ((builder.length() == 0) || (builder.charAt(builder.length() - 1) == '\\'))) {
				continue;
			}
			builder.append(c);
		}
		String normalized = builder.toString();
		if ((normalized.length() > 2) && (normalized.charAt(1) == ':')) {
			final String lower = normalized.toLowerCase(Locale.US);
			final int importFolder = lower.lastIndexOf(IMPORT_FOLDER);
			final int gameFolder = lower.lastIndexOf(GAME_FOLDER);
			int packageStart = lower.lastIndexOf(ART_FOLDER);
			if (packageStart != -1) {
				packageStart += ART_FOLDER.length();
			}
			else if (lower.startsWith(BUILD_FOLDER, 2)) {
				// A path on the artists' build drive (h:\bz\de\buildings\...) names the package the same way.
				packageStart = 2 + BUILD_FOLDER.length();
			}
			if (importFolder != -1) {
				normalized = normalized.substring(importFolder);
			}
			else if (gameFolder != -1) {
				// A path into a checkout of the game data (...\war3.w3mod\_de.w3mod\...) is relative to war3.w3mod.
				normalized = normalized.substring(gameFolder + GAME_FOLDER.length());
			}
			else if ((packageStart != -1) && (lower.length() > (packageStart + 3))
					&& (lower.charAt(packageStart + 2) == '\\')) {
				// Some HD and DE models name other models by their path in the artists' source tree
				// (...\assets\art\de\buildings\...); the folder after "art" is the graphics package.
				final String quality = lower.substring(packageStart, packageStart + 2);
				final String rest = normalized.substring(packageStart + 3);
				if ("sd".equals(quality)) {
					normalized = rest;
				}
				else if ("de".equals(quality) || "hd".equals(quality)) {
					normalized = "_" + quality + ".w3mod\\" + rest;
				}
			}
		}
		return normalized;
	}
}
