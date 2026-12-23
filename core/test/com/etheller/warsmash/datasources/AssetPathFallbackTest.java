package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;

/** The paths a data source is asked for that only its graphics packages or another texture format have. */
class AssetPathFallbackTest {
	@Test
	void sourceImageNamesTheDdsOfThePackage() {
		final DataSource data = files("_de.w3mod\\units\\forsaken\\heroanya\\anya_emissive.dds");
		sameFile("_de.w3mod\\units\\forsaken\\heroanya\\anya_emissive.dds",
				AssetPathFallback.find(data, "Units/Forsaken/HeroAnya/Anya_Emissive.png"));
	}

	@Test
	void sourceImageWithoutAnyTextureStaysMissing() {
		assertNull(AssetPathFallback.find(files("_de.w3mod\\units\\other.dds"), "Units/Forsaken/HeroAnya/Anya_Emissive.png"));
	}

	@Test
	void buildDrivePathFindsTheFlatTexture() {
		final DataSource data = files("textures\\gore_diffuse.dds", "textures\\gore_orm.dds");
		sameFile("textures\\gore_diffuse.dds",
				AssetPathFallback.find(data, "D:/projects/warcraft3/assets/Art/DE//Units/skeletons/Gore_Diffuse.dds"));
		sameFile("textures\\gore_orm.dds",
				AssetPathFallback.find(data, "D:/projects/warcraft3/assets/Art/DE//Units/_skeletons/Gore_ORM.dds"));
	}

	@Test
	void shortDiffuseNameFindsTheDiffuseTexture() {
		final DataSource data = files("doodads\\props\\manhole\\splat_diffuse.dds");
		sameFile("doodads\\props\\manhole\\splat_diffuse.dds",
				AssetPathFallback.find(data, "Doodads\\Props\\Manhole\\splat_dif.dds"));
	}

	@Test
	void aDdsThatExistsOnlyAsBlpIsTheBlp() {
		sameFile("units\\human\\footman\\footman.blp", AssetPathFallback.find(
				files("units\\human\\footman\\footman.blp"), "Units/Human/Footman/Footman.DDS"));
		sameFile("_hd.w3mod\\units\\a_diffuse.dds",
				AssetPathFallback.find(files("_hd.w3mod\\units\\a_diffuse.dds", "units\\a.blp"), "units\\a.dds"));
		sameFile("textures\\gore.blp", AssetPathFallback.find(files("textures\\gore.blp"), "Units\\_skeletons\\Gore.dds"));
		sameFile("units\\a_diffuse.dds",
				AssetPathFallback.find(files("units\\a_diffuse.dds", "units\\a.blp"), "units\\a.dds"));
		assertNull(AssetPathFallback.find(files("units\\a_normal.dds"), "units\\a.dds"));
	}

	@Test
	void relativePathFindsTheFlatTexture() {
		sameFile("textures\\gore_diffuse.dds",
				AssetPathFallback.find(files("textures\\gore_diffuse.dds"), "Units/_skeletons/Gore_Diffuse.dds"));
		assertNull(AssetPathFallback.find(files("textures\\gore_diffuse.dds"), "Units/_skeletons/Hh_Window.dds"));
	}

	@Test
	void aSpeechTheChosenLanguageLacksIsTheOneOfTheLanguageTheDataIsMadeFor() {
		final DataTable ini = new DataTable(null);
		GameLanguage.apply(ini, "esES");
		GameLanguage.useInGame(ini);
		try {
			final DataSource data = files("_de.w3mod\\_locales\\enus.w3mod\\units\\human\\jaina\\jainawhat1.flac");
			sameFile("_de.w3mod\\_locales\\enus.w3mod\\units\\human\\jaina\\jainawhat1.flac",
					AssetPathFallback.find(data, "Units\\Human\\Jaina\\JainaWhat1.flac"));
			final DataSource spanish = files("_de.w3mod\\_locales\\enus.w3mod\\units\\human\\jaina\\jainawhat1.flac",
					"_de.w3mod\\_locales\\eses.w3mod\\units\\human\\jaina\\jainawhat1.flac");
			sameFile("_de.w3mod\\_locales\\eses.w3mod\\units\\human\\jaina\\jainawhat1.flac",
					AssetPathFallback.find(spanish, "Units\\Human\\Jaina\\JainaWhat1.flac"));
		}
		finally {
			GameLanguage.useInGame(new DataTable(null));
		}
	}

	/** The data sources find a file whatever its case. */
	private static void sameFile(final String expected, final String found) {
		assertTrue(expected.equalsIgnoreCase(found), expected + " but was " + found);
	}

	private static DataSource files(final String... names) {
		return new Files(new HashSet<>(Arrays.asList(names)));
	}

	private static final class Files implements DataSource {
		private final Set<String> names;

		Files(final Set<String> names) {
			this.names = names;
		}

		@Override
		public boolean has(final String filepath) {
			return this.names.contains(filepath.toLowerCase(Locale.ROOT));
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			return null;
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			return null;
		}

		@Override
		public Collection<String> getListfile() {
			return this.names;
		}

		@Override
		public void close() {
		}
	}
}
