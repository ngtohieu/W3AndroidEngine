package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Two players of one LAN game who differ in everything a player may have of their own call every native, one after the
 * other, with the same arguments. No answer may differ and no native may wait for the render side, whose state is each
 * player's own, unless the native is in the list of those that read the local player on purpose.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class TwoPlayersNativesTest {
	private static final int[] NUMBERS = { id("x001"), id(LocalPlayerWorld.ABILITY), 0, 1, id("xi01"), id("RAhr"),
			id("HDhr"), id("Rx01"), 2 };
	private static final String[] TEXTS = { LocalPlayerWorld.SHARED, LocalPlayerWorld.PACKAGE_ONLY, "stand" };
	/**
	 * What the original answers each player of their own too: who they are, their camera, screen, keys and mouse, the
	 * frames they see, the windows they opened, the texts of their interface, what is played to them, their machine's
	 * clock and what they are doing with the game.
	 */
	private static final Set<String> READ_THE_LOCAL_PLAYER = names("GetLocalPlayer", //
			"GetCameraBoundMaxX", "GetCameraBoundMaxY", "GetCameraBoundMinX", "GetCameraBoundMinY",
			"GetCameraEyePositionLoc", "GetCameraEyePositionX", "GetCameraEyePositionY", "GetCameraEyePositionZ",
			"GetCameraField", "GetCameraFieldControlledByInput", "GetCameraTargetPositionLoc",
			"GetCameraTargetPositionX", "GetCameraTargetPositionY", "GetCameraTargetPositionZ",
			"BlzCameraGetCameraType", "IsCineFilterDisplayed", //
			"BlzGetLocalClientHeight", "BlzGetLocalClientWidth", "DzGetWindowHeight", "DzGetWindowWidth",
			"BlzFrameToPixelX", "BlzFrameToPixelY", "BlzPixelToFrameX", "BlzPixelToFrameY", "BlzGetMouseScreenPosX",
			"BlzGetMouseScreenPosY", "BlzGetMouseFocusUnit", "BlzIsMetaKeyPressed", //
			"BlzFrameGetAlpha", "BlzFrameGetEnable", "BlzFrameGetHeight", "BlzFrameGetText",
			"BlzFrameGetTextSizeLimit", "BlzFrameGetValue", "BlzFrameGetWidth", "BlzGetFrameByName",
			"BlzGetOriginFrame", "BlzLoadTOCFile", "IsTimerDialogDisplayed", "GetAllyColorFilterState",
			"GetCreepCampFilterState", "SkinManagerGetLocalPath", "GetLocalizedString", "GetLocalizedHotkey",
			"BlzGetLocale", //
			"BlzGetLocalSpecialEffectX", "BlzGetLocalSpecialEffectY", "BlzGetLocalSpecialEffectZ",
			"BlzGetModelCinematicGameCurrentShot", "BlzGetModelCinematicGameRemainingTime",
			"BlzGetModelCinematicGameShotCount", "BlzPreloadModelCinematicGame", //
			"JNGetLocalDateTime", "JNGetLocalUnixTime", "IsReplayMode",
			// the data are given only to the handlers of the machine that sent them, so it is the sender there
			"DzGetTriggerSyncPlayer");

	/** They wait for the render side to do or make something, but it tells the script nothing of its own. */
	private static final Set<String> ONLY_WAIT = names("BlzCreateFrame", "BlzCreateFrameByType", "BlzCreateSimpleFrame",
			"CreateTimerDialog", "CreateUbersplat", "DialogCreate", //
			"BlzPlayModelCinematicGameAtPosition", "BlzSetCinematicEnabledDE", "ChangeLevel", "DestroyUbersplat",
			"DialogClear", "DialogSetMessage", "DisableRestartMission", "DoNotSaveReplay", "EndGame", "FinishUbersplat",
			"ForceCampaignSelectScreen", "LoadGame", "PlayModelCinematic", "Preloader", "ReloadGame", "ResetUbersplat",
			"RestartGame", "SaveGame", "SaveGameCheckpoint", "SetAllyColorFilterState",
			"SetUbersplatRender", "SetUbersplatRenderAlways", "ShowUbersplat");

	/** Their answers are texts of the game data, which each player has in their own language. */
	private static final Set<String> TEXTS_OF_THE_DATA = names("BlzGetAbilityActivatedExtendedTooltip",
			"BlzGetAbilityActivatedTooltip", "BlzGetAbilityExtendedTooltip", "BlzGetAbilityResearchExtendedTooltip",
			"BlzGetAbilityResearchTooltip", "BlzGetAbilityTooltip", "BlzGetItemDescription",
			"BlzGetItemExtendedTooltip", "BlzGetItemTooltip", "GetItemName", "GetObjectName", "GetUnitName");
	private static final long A_DAY = 86_400;
	private static final String BROKEN = "the game fails with ";
	private static final int NEW_GAME_AFTER = 40;

	@TempDir
	File temp;

	private static int id(final String text) {
		return War3ID.fromString(text).getValue();
	}

	private static Set<String> names(final String... names) {
		return new TreeSet<>(Arrays.asList(names));
	}

	private static Set<String> names(final LocalPlayerWorld player) {
		return new TreeSet<>(player.world.program.getJassNativeManager().getUndeclaredNativeNames());
	}

	/** What a script could tell from the answer. */
	private static String told(final LocalPlayerWorld player, final JassValue answer) {
		if (answer == null) {
			return "nothing";
		}
		if (answer instanceof StringJassValue) {
			return "text " + answer.visit(StringJassValueVisitor.getInstance());
		}
		if (answer instanceof IntegerJassValue) {
			return "integer " + answer.visit(IntegerJassValueVisitor.getInstance());
		}
		if (answer instanceof RealJassValue) {
			return "real " + answer.visit(RealJassValueVisitor.getInstance());
		}
		if (answer instanceof BooleanJassValue) {
			return "boolean " + answer.visit(BooleanJassValueVisitor.getInstance());
		}
		if (!(answer instanceof HandleJassValue)) {
			return answer.getClass().getSimpleName();
		}
		final Object object = answer.visit(ObjectJassValueVisitor.getInstance());
		if (object == null) {
			return "null";
		}
		if (object instanceof CPlayer) {
			return "player " + ((CPlayer) object).getId();
		}
		return object.getClass().getSimpleName()
				+ (object instanceof CHandle ? " " + ((CHandle) object).getHandleId() : "");
	}

	private static String call(final LocalPlayerWorld player, final NativeCaller caller, final String name,
			final int number, final boolean flag, final String text, final boolean[] readsText) throws Exception {
		player.enter();
		try {
			try {
				caller.freshUnits();
			}
			catch (final RuntimeException exc) {
				return BROKEN + exc.getClass().getSimpleName();
			}
			final NativeArguments arguments = caller.arguments(number, flag);
			Arrays.fill(arguments.texts, text);
			final JassFunction function = player.world.program.getJassNativeManager().getUndeclaredNative(name);
			final Throwable failure = caller.failure(function, arguments);
			readsText[0] = !arguments.textsRead.isEmpty();
			try {
				player.world.game.update();
			}
			catch (final RuntimeException exc) {
				return BROKEN + exc.getClass().getSimpleName();
			}
			if (caller.askedRenderSide) {
				return "asks the render side";
			}
			return failure == null ? told(player, caller.answer) : failure.getClass().getSimpleName();
		}
		finally {
			player.leave();
		}
	}

	/** Both players' games from their start. */
	private final class Game implements AutoCloseable {
		final LocalPlayerWorld one;
		final LocalPlayerWorld two;
		private final NativeCaller first;
		private final NativeCaller second;
		boolean broken;
		boolean worked;

		Game(final String firstLanguage, final String secondLanguage, final boolean differentPlayers) throws Exception {
			this.one = new LocalPlayerWorld(new File(TwoPlayersNativesTest.this.temp, "one"), false, firstLanguage);
			this.two = new LocalPlayerWorld(new File(TwoPlayersNativesTest.this.temp, "two"), differentPlayers,
					secondLanguage);
			this.first = new NativeCaller(this.one.world);
			this.second = new NativeCaller(this.two.world);
		}

		/** What a script of the two players sees differ in the native, null for nothing. */
		String difference(final String name) throws Exception {
			final long today = System.currentTimeMillis() / 1000;
			final boolean[] readsText = new boolean[1];
			for (int i = 0; i < NUMBERS.length; i++) {
				if (name.equals("R2SW") && (NUMBERS[i] > 1000)) {
					// a text of that many characters
					continue;
				}
				for (int text = 0; (text < TEXTS.length) && ((text == 0) || readsText[0]); text++) {
					final String answer = call(this.one, this.first, name, NUMBERS[i], (i % 2) == 1, TEXTS[text],
							readsText);
					final String other = call(this.two, this.second, name, NUMBERS[i], (i % 2) == 1, TEXTS[text],
							readsText);
					if (!(answer.endsWith("Exception") || answer.endsWith("Error"))) {
						this.worked = true;
					}
					final String what = "with " + NUMBERS[i] + " and " + TEXTS[text] + ": ";
					if (!answer.equals(other)) {
						return what + answer + " | " + other;
					}
					if (answer.startsWith(BROKEN)) {
						// an argument the native's own scripts never give it; the game of both is as broken
						this.broken = true;
						return null;
					}
					if (answer.startsWith("asks") && !ONLY_WAIT.contains(name)) {
						return what + answer;
					}
					if (answer.startsWith("integer ")
							&& (Math.abs(Long.parseLong(answer.substring(answer.indexOf(' ') + 1)) - today) < A_DAY)) {
						return what + "tells the time of the machine";
					}
				}
			}
			if (nextId(this.one) != nextId(this.two)) {
				return "the next handle ids differ after it";
			}
			return SimulationChecksum.compute(this.one.world.game) == SimulationChecksum.compute(this.two.world.game) ? null
					: "the worlds differ after it";
		}

		@Override
		public void close() {
			this.one.close();
			this.two.close();
		}
	}

	private static int nextId(final LocalPlayerWorld player) {
		return player.world.game.getHandleIdAllocator().getNextHandleId();
	}

	private Map<String, String> differences(final String firstLanguage, final String secondLanguage,
			final boolean differentPlayers) throws Exception {
		final Map<String, String> differences = new TreeMap<>();
		Game game = new Game(firstLanguage, secondLanguage, differentPlayers);
		try {
			final Set<String> names = names(game.one);
			assertEquals(names, names(game.two));
			for (final Set<String> listed : Arrays.asList(READ_THE_LOCAL_PLAYER, ONLY_WAIT, TEXTS_OF_THE_DATA)) {
				final Set<String> gone = new TreeSet<>(listed);
				gone.removeAll(names);
				assertEquals("[]", gone.toString(), "natives that are no more");
			}
			names.removeAll(READ_THE_LOCAL_PLAYER);
			final Set<String> neverWorked = new TreeSet<>();
			int calls = 0;
			for (final String name : names) {
				game.worked = false;
				String difference = game.difference(name);
				if (game.broken && (calls > 0)) {
					// perhaps by one of the natives before
					game.close();
					game = new Game(firstLanguage, secondLanguage, differentPlayers);
					difference = game.difference(name);
				}
				if (difference != null) {
					differences.put(name, difference);
				}
				if (!game.worked) {
					neverWorked.add(name);
				}
				if (game.broken || (difference != null) || (++calls == NEW_GAME_AFTER)) {
					game.close();
					game = new Game(firstLanguage, secondLanguage, differentPlayers);
					calls = 0;
				}
			}
			assertTrue(neverWorked.size() < (names.size() / 20), () -> "natives that never worked: " + neverWorked);
		}
		finally {
			game.close();
		}
		return differences;
	}

	private static String lines(final Map<String, String> differences) {
		final List<String> lines = new ArrayList<>();
		differences.forEach((name, line) -> lines.add(name + ": " + line));
		return String.join("\n", lines);
	}

	@Test
	void whatEveryNativeAnswersIsTheSameForBothPlayers() throws Exception {
		assertEquals("", lines(differences("English", "English", true)));
	}

	/** The texts of the game data are each player's own language, as they are in the original; nothing else may be. */
	@Test
	void onlyTextsOfTheGameDataDependOnTheLanguage() throws Exception {
		assertEquals(TEXTS_OF_THE_DATA, differences("English", "German", false).keySet());
	}
}
