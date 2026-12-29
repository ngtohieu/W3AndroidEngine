package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;

/** A viewer that shows nothing and knows enough of its map for {@link SavedGame#save} and {@link SavedGame.Loading}. */
class SavingViewer extends War3MapViewer {
	SavingViewer() {
		super(null, null, null, null);
	}

	/** Lets the viewer save the game, whose own viewer it need not be. */
	static SavingViewer of(final CSimulation game) throws IOException {
		final SavingViewer viewer = TestObjects.allocate(SavingViewer.class);
		TestObjects.set(viewer, "simulation", game);
		TestObjects.set(viewer, "gameUI", TestObjects.allocate(GameUI.class));
		TestObjects.set(viewer, "gameData", game.getGameData());
		TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
		holdNothing(viewer);
		try {
			TestObjects.set(viewer, "worldScene",
					TestObjects.allocate(Class.forName("com.etheller.warsmash.viewer5.WorldScene")));
		}
		catch (final ClassNotFoundException e) {
			throw new IOException(e);
		}
		return viewer;
	}

	/** Lets a viewer made without its constructor hold no effects, scripts or destructables. */
	static void holdNothing(final War3MapViewer viewer) {
		for (final String list : new String[] { "projectiles", "lightnings", "weatherEffects", "scriptUbersplats",
				"loadedScripts" }) {
			TestObjects.set(viewer, list, new ArrayList<>());
		}
		TestObjects.set(viewer, "createdDestructables", new LinkedHashMap<>());
	}

	/** Saves the game as a request between two steps does and returns how long the game stood still, in nanoseconds. */
	long saveTo(final File file) {
		final long start = System.nanoTime();
		if (!SavedGame.save(this, new FileHandle(file))) {
			throw new IllegalStateException("not saved");
		}
		return System.nanoTime() - start;
	}

	/** What {@link SavedGame.Loading} needs beside what a save does; for a game no step of which is made. */
	void readyToLoad(final War3MapConfig config) {
		TestObjects.set(this, "scriptUiState", new ScriptUiState());
		TestObjects.set(this, "mapConfig", config);
	}

	/** Puts a save in the place of this game's state, as the start of a loaded game does. */
	void loadFrom(final File file) throws IOException {
		SavedGame.load(this, new FileHandle(file), entry -> {
		});
	}

	/** The end of a step, when what was asked for in it is saved and loaded. */
	void makeRequests() {
		try {
			final Method run = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSaves")
					.getDeclaredMethod("runPendingSaveRequests", War3MapViewer.class);
			run.setAccessible(true);
			run.invoke(null, this);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	CheckpointSaves checkpoints() {
		return ((ScriptUiState) TestObjects.get(this, "scriptUiState")).getCheckpointSaves();
	}

	static void finishWriting() {
		CSaveStorage.finishBackgroundWrites();
	}

	@Override
	public String getMapFileName() {
		return "Maps/Bench.w3x";
	}

	@Override
	public boolean isCampaignGame() {
		return false;
	}

	@Override
	public SavedInterfaceState captureInterfaceState() {
		return new SavedInterfaceState();
	}

	@Override
	public void clearRenderPeersForSavedGame() {
	}

	/** Draws nothing; {@link CDestructable#getScriptSkin} says what would be drawn. */
	@Override
	public void setDestructableSkin(final CDestructable destructable, final War3ID skin) {
	}

	@Override
	public CDestructable createDestructableForSavedGame(final CreatedDestructable created) {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try {
			created.write(new DataOutputStream(bytes));
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		final ByteBuffer values = ByteBuffer.wrap(bytes.toByteArray());
		return this.simulation.getSimulationRenderController().createDestructable(new War3ID(values.getInt(4)),
				values.getFloat(8), values.getFloat(12), 0, 1, 0);
	}

	@Override
	public void finishLoadingSavedGame(final Collection<CDestructable> preparedDestructables) {
		this.simulation.destructablesRestored();
		if (this.simulation.getTerrainData().getBlightGroundTile() == 0) {
			// a drawn map would name it by its terrain tables
			this.simulation.getTerrainData().setBlightGroundTile(1);
		}
		for (final CUnit unit : this.simulation.getUnitsIncludingNew()) {
			unit.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
		}
	}

	@Override
	public void restoreSoundVoices(final List<SimSound> sounds) {
	}

	@Override
	public void restoreInterfaceState(final SavedInterfaceState state) {
	}
}
