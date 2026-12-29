package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.ScriptIconChange;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptSwitches;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandButtonEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.ScriptMinimapIcon;

/** An interface state of a save from before the cinematic scene and the view switches were kept still loads. */
class SavedInterfaceStateTest {
	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return null;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static byte[] bodies;

	private static byte[] table(final Object root) throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream out = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), out);
			writer.writeRoot(root);
		}
		bodies = bodyBytes.toByteArray();
		return writer.finishTable();
	}

	private static SavedInterfaceState read(final byte[] table) throws IOException {
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bodies))) {
			return (SavedInterfaceState) new SavedObjectGraph.Reader(new Rules(), table, in).readRoot();
		}
	}

	@Test
	void theCreepCampsAScriptChoseComeBack() throws IOException {
		final SavedInterfaceState state = new SavedInterfaceState();
		assertNull(read(table(state)).creepCampsByScript);
		state.creepCampsByScript = false;
		assertEquals(false, read(table(state)).creepCampsByScript);
	}

	@Test
	void theSceneAndTheViewSwitchesComeBack() throws IOException {
		final SavedInterfaceState state = new SavedInterfaceState();
		state.sceneActive = true;
		state.sceneUnitId = 0x48706161;
		state.sceneColor = 3;
		state.sceneSpeaker = "Arthas";
		state.sceneText = "It ends here.";
		state.sceneDuration = 6.5f;
		state.sceneVoiceover = 5f;
		state.sceneElapsed = 2.25f;
		state.occlusion = false;
		state.worldFogBoundary = false;
		state.waterDeforms = false;
		final SavedLook doodad = new SavedLook();
		doodad.doodad = 12;
		doodad.hidden = true;
		doodad.soundOff = true;
		state.looks = Arrays.asList(doodad);
		state.iconChanges = Arrays.asList(ScriptIconChange.text(ScriptIconChange.What.TOOLTIP, 0x41686264, 2, "Storm"),
				ScriptIconChange.place(ScriptIconChange.What.PLACE_Y, 0x41686264, 1));
		final SavedInterfaceState loaded = read(table(state));
		assertEquals(ScriptIconChange.What.TOOLTIP, loaded.iconChanges.get(0).what);
		assertEquals(0x41686264, loaded.iconChanges.get(0).id);
		assertEquals(2, loaded.iconChanges.get(0).level);
		assertEquals("Storm", loaded.iconChanges.get(0).text);
		assertEquals(ScriptIconChange.What.PLACE_Y, loaded.iconChanges.get(1).what);
		assertEquals(1, loaded.iconChanges.get(1).place);
		assertTrue(loaded.sceneActive);
		assertEquals(12, loaded.looks.get(0).doodad);
		assertTrue(loaded.looks.get(0).hidden);
		assertTrue(loaded.looks.get(0).soundOff);
		assertEquals(0x48706161, loaded.sceneUnitId);
		assertEquals(3, loaded.sceneColor);
		assertEquals("Arthas", loaded.sceneSpeaker);
		assertEquals("It ends here.", loaded.sceneText);
		assertEquals(6.5f, loaded.sceneDuration);
		assertEquals(5f, loaded.sceneVoiceover);
		assertEquals(2.25f, loaded.sceneElapsed);
		assertFalse(loaded.occlusion);
		assertFalse(loaded.worldFogBoundary);
		assertFalse(loaded.waterDeforms);
	}

	@Test
	void theLooksOfUnitsComeBack() throws IOException {
		final SavedUnitLook look = new SavedUnitLook();
		look.sequence = "Stand Talk";
		look.queuedAnimations = new String[] { "STAND" };
		look.queuedNames = new String[1];
		look.head = new SavedUnitLook.Gaze();
		look.head.offsetZ = 90;
		final SavedInterfaceState state = new SavedInterfaceState();
		state.unitLooks = new ArrayList<>(Arrays.asList(look));
		final SavedUnitLook loaded = read(table(state)).unitLooks.get(0);
		assertEquals("Stand Talk", loaded.sequence);
		assertEquals("STAND", loaded.queuedAnimations[0]);
		assertNull(loaded.queuedNames[0]);
		assertEquals(90, loaded.head.offsetZ);
		assertNull(loaded.turret);
	}

	@Test
	void whatScriptsSetInTheInterfaceComesBack() throws IOException {
		final SavedInterfaceState state = new SavedInterfaceState();
		state.scriptSwitches = new ScriptSwitches();
		state.scriptSwitches.cameraAllowsHotkeyTargetLock = false;
		state.scriptSwitches.selectionEnabled = false;
		state.scriptSwitches.hudScale = 80;
		state.commandButtonEffects = Arrays.asList(CommandButtonEffect.ability(5, 6), CommandButtonEffect.upgrade(7));
		state.minimapIcons = Arrays.asList(new ScriptMinimapIcon(10, 20, null, 255, 0, 0, "icon.blp", 7));
		state.minimapIcons.get(0).setVisible(false);
		state.musicVolume = 40;
		state.musicStopped = true;
		state.selectionDisabled = true;
		final SavedMinimapPing ping = new SavedMinimapPing();
		ping.x = 3;
		ping.secondsLeft = 2.5f;
		state.minimapPings = Arrays.asList(ping);
		final SavedInterfaceState loaded = read(table(state));
		assertFalse(loaded.scriptSwitches.cameraAllowsHotkeyTargetLock);
		assertFalse(loaded.scriptSwitches.selectionEnabled);
		assertEquals(80, loaded.scriptSwitches.hudScale);
		assertTrue(loaded.scriptSwitches.targetIndicatorEnabled);
		assertTrue(loaded.selectionDisabled);
		assertTrue(loaded.commandButtonEffects.get(0).matches(5, 6));
		assertTrue(loaded.commandButtonEffects.get(1).matches(0, 7));
		assertEquals(10f, loaded.minimapIcons.get(0).getX());
		assertFalse(loaded.minimapIcons.get(0).isVisible());
		assertEquals(2.5f, loaded.minimapPings.get(0).secondsLeft);
		assertEquals(40, loaded.musicVolume);
		assertTrue(loaded.musicStopped);
	}

	/** Their handles are in script variables too, so what only draws may not leave them out. */
	@Test
	void theObjectsScriptsHoldOfTheInterfaceAreNotLeftOut() {
		assertFalse(SavedGameRules.isDroppedClass(ScriptMinimapIcon.class));
		assertFalse(SavedGameRules.isDroppedClass(CommandButtonEffect.class));
		assertFalse(SavedGameRules.isDroppedClass(CommandButtonEffect.Kind.class));
		assertFalse(SavedGameRules.isDroppedClass(
				com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffectPlace.class));
		assertFalse(SavedGameRules.isDroppedClass(SavedMusicPlace.class));
		assertFalse(SavedGameRules.isDroppedClass(SavedMinimapPing.class));
		assertFalse(SavedGameRules.isDroppedClass(SavedLook.class));
	}

	@Test
	void aSaveWithoutThemKeepsTheSwitchesOnAndNoScene() throws IOException {
		final InterfaceStateOlder old = new InterfaceStateOlder();
		old.cameraX = 12f;
		old.cinematicMode = true;
		// Same length, so the class table of an engine that had no scene fields is what is written.
		final byte[] table = new String(table(old), StandardCharsets.ISO_8859_1)
				.replace("save.InterfaceStateOlder", "save.SavedInterfaceState").getBytes(StandardCharsets.ISO_8859_1);
		final SavedInterfaceState loaded = read(table);
		assertEquals(12f, loaded.cameraX);
		assertFalse(loaded.sceneActive);
		assertNull(loaded.sceneText);
		assertEquals(-1, loaded.sceneColor);
		assertTrue(loaded.occlusion);
		assertTrue(loaded.worldFogBoundary);
		assertTrue(loaded.waterDeforms);
		assertFalse(loaded.fogDensityPerUnit);
		assertNull(loaded.camera);
		assertNull(loaded.scriptSwitches);
		assertFalse(loaded.selectionDisabled);
		assertFalse(loaded.terrainHidden);
		assertFalse(loaded.musicStopped);
		assertEquals(127, loaded.musicVolume);
	}
}

/** The interface state of an older engine, named to be as long as the class that replaced it. */
final class InterfaceStateOlder {
	float cameraX;
	boolean cinematicMode;
}
