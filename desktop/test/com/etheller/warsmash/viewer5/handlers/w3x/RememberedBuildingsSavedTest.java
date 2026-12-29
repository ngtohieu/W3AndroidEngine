package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** The buildings of others stand in the fog of a loaded game as the player last saw them, whatever became of them. */
class RememberedBuildingsSavedTest {
	/** The thread that writes the saves ends when it had nothing to do for a while; the next test may count threads. */
	@AfterAll
	static void theWriterEnds() throws InterruptedException {
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().equals("SaveWriter")) {
				thread.join();
			}
		}
	}

	private static final float FRAME = 0.05f;

	@TempDir
	private Path folder;

	private static String script() throws Exception {
		return new String(Files.readAllBytes(
				Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/remembered-buildings.j")),
				StandardCharsets.UTF_8).replace("\r\n", "\n");
	}

	/** What is drawn of each, in the order of their places. */
	private static List<String> remembered(final DrawnGame game) {
		final List<String> buildings = new ArrayList<>();
		for (final RenderFogGhost ghost : game.viewer.getFogGhosts()) {
			final MdxComplexInstance shown = (MdxComplexInstance) TestObjects.get(ghost, "instance");
			buildings.add((int) ghost.getX() + "," + (int) ghost.getY() + (ghost.isShown() ? " " : " under the mask ")
					+ ((MdxModel) shown.model).fetchUrl + " " + ((MdxModel) shown.model).getSequences()
							.get(shown.sequence).getName()
					+ " " + shown.frame + " of player " + ghost.getFakePlayerIndex() + " color "
					+ TestObjects.get(ghost, "shownTeamColor") + " " + Arrays.toString(shown.vertexColor) + " at "
					+ shown.localLocation + shown.localRotation + shown.localScale + " icon "
					+ ghost.isMinimapIconHidden() + ghost.isUsesAltMinimapIcon() + ghost.getMinimapLandmarkKind());
		}
		Collections.sort(buildings);
		return buildings;
	}

	/** The shadows and ground textures of buildings that are drawn, by their places. */
	@SuppressWarnings("unchecked")
	private static List<String> groundMarks(final DrawnGame game) {
		final List<String> places = new ArrayList<>();
		for (final Object shadows : ((Map<?, ?>) TestObjects.get(game.viewer.terrain, "shadows")).values()) {
			for (final Object place : (List<?>) shadows) {
				places.add("shadow " + Arrays.toString(Arrays.copyOf((float[]) place, 2)));
			}
		}
		final Object textures = ((Map<?, ?>) TestObjects.get(game.viewer.terrain, "uberSplatModels")).get("own\\uber.blp");
		for (final SplatMover texture : (List<SplatMover>) TestObjects.get(textures, "splatInstances")) {
			if (!(Boolean) TestObjects.get(texture, "hidden")) {
				places.add("texture " + Arrays.toString(texture.locs));
			}
		}
		Collections.sort(places);
		return places;
	}

	private FileHandle save(final DrawnGame game, final String name) {
		final FileHandle file = new FileHandle(new File(this.folder.toFile(), name));
		assertTrue(SavedGame.save(game.viewer, file));
		CSaveStorage.finishBackgroundWrites();
		return file;
	}

	/** Plays on until the mask is gone, and until the scout is back; what is remembered then and what lies on the ground. */
	private static List<String> playOn(final DrawnGame game) {
		final List<String> seen = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			game.frames(60, FRAME);
			seen.add(String.join("\n", remembered(game)) + "\n" + groundMarks(game));
		}
		game.dispose();
		return seen;
	}

	@Test
	void theyStandInTheFogOfTheLoadedGame() throws Exception {
		final DrawnGame played = new DrawnGame(script());
		played.frames(180, FRAME);
		final List<String> seen = remembered(played);
		assertEquals(6, seen.size(), String.join("\n", seen));
		assertEquals(1, seen.stream().filter(building -> building.contains(" color 3 ")).count(), seen.toString());
		assertEquals(1, seen.stream().filter(building -> building.contains(" Birth ")).count(), seen.toString());
		assertEquals(1, seen.stream().filter(building -> building.contains(" under the mask ")).count());
		final List<String> marks = groundMarks(played);
		assertEquals(6, marks.size(), marks.toString());
		FileHandle file = save(played, "first.w3z");
		final List<String> later = playOn(played);
		assertEquals(6, later.get(0).split(" of player ").length - 1, later.get(0));
		assertFalse(later.get(0).contains(" under the mask "));
		assertFalse(later.get(1).contains(" of player "), later.get(1));

		// the game loaded, and that one saved and loaded again
		for (int i = 0; i < 2; i++) {
			final DrawnGame loaded = new DrawnGame(script(), file);
			// the first frame of the steps is drawn in the second
			loaded.frames(2, FRAME);
			assertEquals(String.join("\n", seen), String.join("\n", remembered(loaded)));
			assertEquals(marks, groundMarks(loaded));
			file = save(loaded, "second.w3z");
			assertEquals(later, playOn(loaded));
		}
	}

	/** Neither the image nor the marks on the ground tell where a building went that left its place unseen. */
	@Test
	void aBuildingThatMovedUnseenIsRememberedWhereItWas() throws Exception {
		final String script = script().replace("call RemoveUnit(goes)", "call SetUnitPosition(goes, 3456.0, 1536.0)");
		final DrawnGame played = new DrawnGame(script);
		played.frames(180, FRAME);
		final List<String> seen = remembered(played);
		final FileHandle file = save(played, "moved.w3z");
		played.dispose();
		final DrawnGame loaded = new DrawnGame(script, file);
		loaded.frames(2, FRAME);
		assertEquals(seen, remembered(loaded));
		final List<String> marks = groundMarks(loaded);
		assertEquals(6, marks.size(), marks.toString());
		assertTrue(marks.contains("shadow [1024.0, 896.0]"), marks.toString());
		loaded.dispose();
	}

	/** @param change what happens where nobody looks, and after a bar what happens there later */
	private static String unseenChange(final String change) throws Exception {
		final String[] parts = change.split("\\|");
		return script().replace("call DestroyFogModifier(mask)",
				"call DestroyFogModifier(mask)" + (parts.length > 1 ? "\n    " + parts[1] : "")).replace("native RemoveUnit takes",
				"native BlzSetUnitSkin takes unit whichUnit, integer skinId returns nothing\nnative RemoveUnit takes")
				.replace("native RemoveUnit takes",
						"native ShowUnit takes unit whichUnit, boolean show returns nothing\nnative RemoveUnit takes")
				.replace("call RemoveUnit(goes)", parts[0]);
	}

	/** What lies on the ground in the fog at two times, and when the place is seen again. */
	private static List<List<String>> marksOf(final String change) throws Exception {
		return marksOfScript(unseenChange(change));
	}

	private static List<List<String>> marksOfScript(final String script) throws Exception {
		final DrawnGame game = new DrawnGame(script);
		final List<List<String>> marks = new ArrayList<>();
		for (final int frames : new int[] { 180, 60, 60 }) {
			for (int i = 0; i < frames; i++) {
				game.frames(1, FRAME);
				if ((marks.size() < 2) && (i > 0)) {
					assertFalse(groundMarks(game).toString().contains("[3456.0"), script + " in frame " + i);
				}
			}
			marks.add(groundMarks(game));
		}
		game.dispose();
		return marks;
	}

	/** What becomes of a building in the fog, or where it goes, does not show by its shadow and ground texture. */
	@Test
	void theMarksOnTheGroundStayAsTheyWereSeen() throws Exception {
		final List<List<String>> still = marksOf("call SetUnitInvulnerable(goes, true)");
		final String place = "shadow [1024.0, 896.0]";
		assertTrue(still.get(2).contains(place), still.toString());
		for (final String change : new String[] { "call SetUnitPosition(goes, 3456.0, 1536.0)",
				"call SetUnitPosition(goes, 3456.0, 1536.0)|call SetUnitPosition(goes, 3200.0, 1536.0)",
				"call SetUnitPosition(goes, 3200.0, 1536.0)|call BlzSetUnitSkin(goes, 'x0b2')",
				"call BlzSetUnitSkin(goes, 'x0b2')", "call BlzSetUnitSkin(changes, 'x0b1')",
				"call BlzSetUnitSkin(unseen, 'x0b2')\n    call BlzSetUnitSkin(unseen, 'x0b1')" }) {
			final List<List<String>> changed = marksOf(change);
			assertEquals(still.subList(0, 2), changed.subList(0, 2), change);
			// The place is seen again: the marks are those of what stands there now.
			assertEquals(!change.contains("(goes"), changed.get(2).contains(place), change);
			assertEquals(change.contains("(changes"), changed.get(2).contains("shadow [1024.0, 512.0]"), change);
		}
	}

	/** Seen again after it came back or became what it was, a building has its marks once and in its place. */
	@Test
	void aBuildingSeenAgainHasItsMarksOnce() throws Exception {
		final List<List<String>> still = marksOf("call SetUnitInvulnerable(goes, true)");
		for (final String change : new String[] {
				"call SetUnitPosition(goes, 3456.0, 1536.0)|call SetUnitPosition(goes, 1024.0, 896.0)",
				"call BlzSetUnitSkin(goes, 'x0b2')|call BlzSetUnitSkin(goes, 'x0b1')" }) {
			assertEquals(still, marksOf(change), change);
		}
	}

	/** As a gold mine that gets a haunted or entangled one over it, and comes back when that one is gone. */
	@Test
	void aBuildingCoveredInTheFogLeavesItsMarks() throws Exception {
		final List<List<String>> still = marksOf("call SetUnitInvulnerable(goes, true)");
		final List<List<String>> covered = marksOf("call ShowUnit(goes, false)");
		assertEquals(still.subList(0, 2), covered.subList(0, 2));
		assertFalse(covered.get(2).toString().contains("[1024.0, 896.0]"), covered.toString());
		assertEquals(still, marksOf("call ShowUnit(goes, false)|call ShowUnit(goes, true)"));
	}

	/** Measured on 1.29: a fog modifier destroyed in the step it was made in leaves no picture of a building. */
	@Test
	void aRevealDestroyedAtOnceShowsNoBuilding() throws Exception {
		final String reveal = "set mask = CreateFogModifierRect(Player(0), ConvertFogState(4), "
				+ "Rect(3200.0, 256.0, 3712.0, 768.0), true, false)";
		for (final boolean destroyed : new boolean[] { true, false }) {
			final DrawnGame game = new DrawnGame(
					unseenChange(reveal + (destroyed ? "\n    call DestroyFogModifier(mask)" : "")));
			game.frames(180, FRAME);
			assertEquals(!destroyed, remembered(game).toString().contains("3456,512"));
			game.dispose();
		}
	}

	/** The cover goes away in the fog: what stood under it shows once the place is seen again. */
	@Test
	void aBuildingUncoveredInTheFogDoesNotShowItsMarks() throws Exception {
		final String covered = unseenChange("call SetUnitInvulnerable(goes, true)")
				.replace("270.0)\n    set falls", "270.0)\n    call ShowUnit(goes, false)\n    set falls");
		final String uncovered = unseenChange("call ShowUnit(goes, true)")
				.replace("270.0)\n    set falls", "270.0)\n    call ShowUnit(goes, false)\n    set falls");
		assertTrue(covered.contains("ShowUnit(goes, false)"), covered);
		final List<List<String>> stays = marksOfScript(covered);
		final List<List<String>> comes = marksOfScript(uncovered);
		assertFalse(stays.toString().contains("[1024.0, 896.0]"), stays.toString());
		assertEquals(stays.subList(0, 2), comes.subList(0, 2));
		assertTrue(comes.get(2).contains("shadow [1024.0, 896.0]"), comes.toString());
	}

	@Test
	void theMarksOfACoveredBuildingAreKeptInASave() throws Exception {
		final String script = unseenChange("call ShowUnit(goes, false)|call ShowUnit(goes, true)");
		final DrawnGame played = new DrawnGame(script);
		played.frames(180, FRAME);
		final List<String> seen = remembered(played);
		final List<String> marks = groundMarks(played);
		assertTrue(marks.contains("shadow [1024.0, 896.0]"), marks.toString());
		final FileHandle file = save(played, "covered.w3z");
		final List<String> later = playOn(played);
		final DrawnGame loaded = new DrawnGame(script, file);
		loaded.frames(2, FRAME);
		assertEquals(seen, remembered(loaded));
		assertEquals(marks, groundMarks(loaded));
		assertEquals(later, playOn(loaded));
	}

	/** Not even in the first picture of the loaded game, before the first step is there to draw. */
	@Test
	void aBuildingNeverSeenDoesNotShowInTheFirstPicture() throws Exception {
		final DrawnGame played = new DrawnGame(script());
		played.frames(180, FRAME);
		final FileHandle file = save(played, "unseen.w3z");
		final List<String> marks = groundMarks(played);
		played.dispose();
		final DrawnGame loaded = new DrawnGame(script(), file);
		loaded.frames(1, FRAME);
		assertFalse(groundMarks(loaded).toString().contains("[3456.0"), groundMarks(loaded).toString());
		for (final String mark : groundMarks(loaded)) {
			assertTrue(marks.contains(mark), mark);
		}
		loaded.dispose();
	}
}
