package com.etheller.warsmash.viewer5.handlers.w3x.ui.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.w3f.War3CampaignW3f;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.hiveworkshop.rms.parsers.mdlx.MdlxCamera;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The screen a custom campaign's information puts behind its pages. */
class CampaignCatalogBackgroundTest {
	/** The files of the game. */
	@TempDir
	Path game;
	private CampaignCatalog catalog;

	@BeforeEach
	void setUp() throws IOException {
		file("UI\\CampaignInfo.txt", "[Index]\nCampaignList=Human,Undead\n[Human]\nBackground=HumanBackdrop\n"
				+ "[Undead]\nBackground=UndeadBackdrop\n");
		load();
	}

	private void load() throws IOException {
		this.catalog = CampaignCatalog.load(new FolderDataSource(this.game), "UI\\CampaignInfo.txt");
	}

	private Path at(final String path) throws IOException {
		final Path file = this.game.resolve(path.replace('\\', '/'));
		Files.createDirectories(file.getParent());
		return file;
	}

	private void file(final String path, final String text) throws IOException {
		Files.writeString(at(path), text);
	}

	private void model(final String path, final boolean camera) throws IOException {
		final MdlxModel model = new MdlxModel();
		if (camera) {
			final MdlxCamera view = new MdlxCamera();
			view.name = "Camera";
			model.cameras.add(view);
		}
		final ByteBuffer bytes = model.saveMdx();
		final byte[] file = new byte[bytes.remaining()];
		bytes.get(file);
		Files.write(at(path), file);
	}

	private CampaignCatalog.Entry entry(final int index, final String model) {
		final War3CampaignW3f info = TestObjects.allocate(War3CampaignW3f.class);
		for (final String text : new String[] { "name", "difficulty", "author", "description", "previewImage" }) {
			TestObjects.set(info, text, "");
		}
		TestObjects.set(info, "backgroundIndex", index);
		TestObjects.set(info, "backgroundModel", model);
		TestObjects.set(info, "buttons", Collections.emptyList());
		final War3Campaign campaign = TestObjects.allocate(War3Campaign.class);
		TestObjects.set(campaign, "info", info);
		TestObjects.set(campaign, "file", new File("Tale.w3n"));
		TestObjects.set(campaign, "contents", Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getReturnType() == boolean.class ? (Object) false : null));
		return this.catalog.customEntry(campaign, CCampaignProgress.emptySnapshot());
	}

	private void assertBackground(final String expected, final boolean own, final int index, final String model) {
		final CampaignCatalog.Entry entry = entry(index, model);
		assertEquals(expected, entry.getData().getBackground());
		assertEquals(own, entry.hasOwnBackground());
	}

	/** What each screen showed before the list was read. */
	private void assertWithoutList() {
		assertBackground("GlueSpriteLayerBackground", true, 5, "");
		assertBackground("HumanBackdrop", false, 6, "");
		assertBackground("HumanBackdrop", false, 7, "");
		assertBackground("HumanBackdrop", false, 12, "");
		assertBackground("UndeadBackdrop", false, 13, "");
	}

	@Test
	void theScreensOfTheMenusAndOfRebirthAreThoseOfTheEditorsList() throws IOException {
		final StringBuilder list = new StringBuilder("[CampaignScreens]\nNumScreens=14\n");
		for (int i = 0; i < 14; i++) {
			list.append(String.format("%02d=0,WESTRING_SCREEN_%d,0,Screens\\Own%d.mdl%n", i, i, i));
			model("Screens\\Own" + i + ".mdx", true);
		}
		file("UI\\WorldEditData.txt", list.toString());
		load();
		for (final int index : new int[] { 5, 6, 7, 12, 13 }) {
			assertBackground("Screens\\Own" + index + ".mdx", true, index, "");
		}
		assertBackground("Mine.mdx", true, 6, "Mine.mdx");
		// the campaigns of the game keep their looks
		assertBackground("HumanBackdrop", false, 1, "");
		assertBackground("UndeadBackdrop", false, 3, "");
		assertBackground("HumanBackdrop", false, 14, "");
	}

	@Test
	void withoutTheListTheScreensAreAsTheyWere() throws IOException {
		assertWithoutList();
		assertBackground("Mine.mdx", true, 5, "Mine.mdx");
		file("UI\\WorldEditData.txt", "[TileSets]\nL=a,b\n");
		load();
		assertWithoutList();
	}

	@Test
	void aLineOrAModelThatCannotBeShownIsPassedOver() throws IOException {
		model("NoCamera.mdx", false);
		file("Damaged.mdx", "no model at all");
		file("UI\\WorldEditData.txt", "[CampaignScreens]\n05=0,A,0,NoCamera.mdl\n06=0,A\n07=0,A,0,\n"
				+ "12=0,A,0,Missing.mdl\n13=0,A,0,Damaged.mdl\n");
		load();
		assertWithoutList();
	}
}
