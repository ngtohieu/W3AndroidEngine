package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** The game data of version 1.30 keeps its campaign maps unpacked, as a folder named like the map. */
class UnpackedMapTest {
	@TempDir
	File temp;
	private DataSource data;

	@BeforeEach
	void unpackedMapInTheData() throws Exception {
		final File map = new File(this.temp, "maps/campaign/human01.w3m");
		Files.createDirectories(map.toPath());
		Files.write(new File(map, "war3map.w3i").toPath(), new byte[] { 1 });
		Files.write(new File(map, "war3map.j").toPath(), new byte[] { 1 });
		Files.write(new File(map, "war3map.w3e").toPath(), new byte[] { 1 });
		final File melee = new File(this.temp, "maps/(2)bootybay.w3m");
		Files.createDirectories(melee.toPath());
		Files.write(new File(melee, "war3map.w3i").toPath(), new byte[] { 1 });
		this.data = new FolderDataSource(this.temp.toPath());
	}

	@Test
	void theMapIsFoundWhateverTheCaseOfItsName() {
		assertTrue(War3Map.hasMap(this.data, "Maps\\Campaign\\Human01.w3m"));
		assertTrue(War3Map.isUnpackedMap(this.data, "maps\\campaign\\human01.w3m"));
		assertEquals(MapIssue.NONE, MapIssue.ofData(this.data, "Maps\\Campaign\\Human01.w3m"));
	}

	@Test
	void aMapThatIsNotThereIsMissing() {
		assertFalse(War3Map.hasMap(this.data, "maps\\campaign\\human02.w3m"));
		assertFalse(War3Map.isUnpackedMap(this.data, "maps\\campaign"));
		assertEquals(MapIssue.MISSING, MapIssue.ofData(this.data, "maps\\campaign\\human02.w3m"));
	}

	@Test
	void theMapIsOpenedFromItsFolder() throws Exception {
		final War3Map map = War3MapViewer.beginLoadingMap(this.data, "Maps\\Campaign\\Human01.w3m");
		assertTrue(map.hasJassScript());
		assertEquals(MapIssue.NONE, MapIssue.ofFile(this.data, "Maps\\Campaign\\Human01.w3m"));
		map.close();
	}

	@Test
	void theStorageIndexUnderTheMapsNameIsNotReadAsAnArchive() throws Exception {
		final String path = "maps\\campaign\\human01.w3m";
		final DataSource storage = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> {
					if ((arguments != null) && (arguments.length == 1) && path.equals(arguments[0])) {
						if ("has".equals(method.getName())) {
							return true;
						}
						if ("read".equals(method.getName())) {
							return ByteBuffer.wrap("TVFS index".getBytes(StandardCharsets.US_ASCII));
						}
					}
					return method.invoke(this.data, arguments);
				});
		final War3Map map = new War3Map(storage, path);
		assertTrue(map.hasJassScript());
		map.close();
	}

	@Test
	void anUnpackedMeleeMapCounts() {
		assertTrue(DataContentCheck.check(this.data, (com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog) null)
				.stream().noneMatch(problem -> problem == DataContentCheck.Problem.NO_MELEE_MAPS));
	}
}
