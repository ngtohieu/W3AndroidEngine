package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;

/** The team colour and glow that every missile, effect and unit made asks for. */
class TeamTextureTest {
	/** What the files hold is of no concern: every path has a resource of its own until it is let go. */
	private static final class Viewer extends ModelViewer {
		private Map<String, Resource> files;
		private List<String> asked;

		private Viewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			this.asked.add(src);
			return this.files.computeIfAbsent(src, path -> TestObjects.allocate(GenericResource.class));
		}
	}

	private static Viewer viewer() {
		final Viewer viewer = TestObjects.allocate(Viewer.class);
		viewer.files = new HashMap<>();
		viewer.asked = new ArrayList<>();
		viewer.fetchCache = new HashMap<>();
		TestObjects.set(viewer, "resources", new ArrayList<>());
		viewer.dataSource = new CompoundDataSource(new ArrayList<>());
		return viewer;
	}

	@Test
	void eachColorAndKindHasItsOwnTexture() {
		final Viewer viewer = viewer();
		final String base = "ReplaceableTextures\\TeamColor\\TeamColor";
		for (int round = 0; round < 2; round++) {
			assertSame(viewer.loadTeamTexture(1, 3), viewer.files.get(base + "03.blp"));
			assertSame(viewer.loadTeamTexture(2, 3), viewer.files.get("ReplaceableTextures\\TeamGlow\\TeamGlow03.blp"));
			// data of twelve colours: the thirteenth is the first
			assertSame(viewer.loadTeamTexture(1, 12), viewer.files.get(base + "00.blp"));
			assertSame(viewer.loadTeamTexture(1, 2000), viewer.files.get(base + "08.blp"));
			viewer.loadTeamTexture(1, -1);
		}
	}

	@Test
	void askingAgainMakesNoPaths() {
		final Viewer viewer = viewer();
		viewer.loadTeamTexture(1, 5);
		viewer.loadTeamTexture(2, 5);
		viewer.asked.clear();
		// the data source goes over its parts to say whether they changed
		final long bytes = AllocatedBytes.perRun(() -> {
			viewer.loadTeamTexture(1, 5);
			viewer.loadTeamTexture(2, 5);
		});
		assertTrue(bytes < 100, () -> bytes + " bytes");
		assertEquals(0, viewer.asked.size());
	}

	@Test
	void aTextureLetGoIsAskedForAgain() {
		final Viewer viewer = viewer();
		final Resource first = viewer.loadTeamTexture(1, 5);
		TestObjects.set(first, "fetchUrl", "TeamColor05.blp");
		viewer.unload(first);
		viewer.files.clear();
		assertNotSame(first, viewer.loadTeamTexture(1, 5));
		final Resource second = viewer.loadTeamTexture(1, 5);
		viewer.files.clear();
		viewer.dataSource = new CompoundDataSource(new ArrayList<>());
		assertNotSame(second, viewer.loadTeamTexture(1, 5));
	}
}
