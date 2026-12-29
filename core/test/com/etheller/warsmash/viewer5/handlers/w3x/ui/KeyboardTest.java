package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.utils.Clipboard;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ModelCinematic;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CustomCameraSetup;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GestureEndTest.World;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.toggle.MeleeToggleUI;

/** A keyboard in a game: what each key does, what it does while another part has the keys, and that none stays down. */
class KeyboardTest {
	/** libGDX's two orders of a key's events: the letter comes with the press and repeats, or with the release. */
	private enum Platform {
		DESKTOP, ANDROID
	}

	private static final float FRAME = 1 / 16f;

	@TempDir
	Path saves;
	private World world;
	private MeleeUI ui;
	private Platform platform = Platform.DESKTOP;
	private final Set<Integer> held = new LinkedHashSet<>();
	private char repeating;
	private boolean cursorCaught;

	@BeforeEach
	void open() throws IOException {
		this.world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART);
		this.ui = this.world.ui;
		TouchInputRouter.install(null);
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("setCursorCatched")) {
						this.cursorCaught = true;
					}
					return method.getName().equals("isKeyPressed") ? (Object) this.held.contains(arguments[0])
							: method.getReturnType() == int.class ? (Object) 0
									: method.getReturnType() == boolean.class ? (Object) false : null;
				});
		TestObjects.set(this.world.viewer.getAbilityDataUI(), "customKeys", TestObjects.allocate(CustomKeys.class));
		TestObjects.set(this.ui, "commandCardGridHotkeys", new int[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
		players();
		listen();
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	/** The chat looks at every player of the game, of whom only the local one is a human here. */
	private void players() {
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < this.world.viewer.getGameData().getMaxPlayers(); i++) {
			final CPlayer player = i < 2 ? this.world.viewer.simulation.getPlayer(i) : TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "name", "Player " + (i + 1));
			players.add(player);
		}
		TestObjects.set(this.world.viewer.simulation, "players", players);
	}

	/** The fighter leads the building in a selection, as its higher priority says; each is a subgroup of its own. */
	private void unitTypes() {
		final Map<War3ID, CUnitType> types = new HashMap<>();
		int row = 0;
		for (final String name : new String[] { "own", "enemy", "building" }) {
			final War3ID id = War3ID.fromString("x00" + row);
			final CUnitType type = TestObjects.allocate(CUnitType.class);
			TestObjects.set(type, "typeId", id);
			TestObjects.set(type, "priority", 9 - row);
			types.put(id, type);
			this.world.frame.units.typeId[row++] = id.getValue();
			TestObjects.set(own(name).getSimulationUnit(), "unitType", type);
			TestObjects.set(own(name).getSimulationUnit(), "life", 1f);
			TestObjects.set(own(name).getSimulationUnit(), "removedFromGame", false);
			TestObjects.set(own(name).getSimulationUnit(), "stateListenersUpdates", new ArrayList<>());
			TestObjects.set(own(name), "location", new float[] { 100 * row, 50, 0 });
		}
		final CUnitData data = TestObjects.allocate(CUnitData.class);
		TestObjects.set(data, "unitIdToUnitType", types);
		TestObjects.set(this.world.viewer.simulation, "unitData", data);
	}

	/** The map has a trigger for every key and arrow. */
	private void listen() {
		this.world.frame.ui.playersWritten = true;
		this.world.frame.ui.localPlayerEvents = -1;
	}

	private static char letter(final int key, final boolean shift) {
		if ((key >= Keys.A) && (key <= Keys.Z)) {
			return (char) ((shift ? 'A' : 'a') + (key - Keys.A));
		}
		if ((key >= Keys.NUM_0) && (key <= Keys.NUM_9)) {
			return (char) ('0' + (key - Keys.NUM_0));
		}
		return key == Keys.SPACE ? ' ' : (key == Keys.ENTER) || (key == Keys.NUMPAD_ENTER) ? '\r'
				: key == Keys.ESCAPE ? (char) 27 : (char) 0;
	}

	private void press(final int... keys) {
		for (final int key : keys) {
			this.held.add(key);
			this.ui.keyDown(key);
			if (this.platform == Platform.DESKTOP) {
				this.repeating = letter(key, MeleeUIInput.isShiftDown());
				this.ui.keyTyped(this.repeating);
			}
		}
	}

	/** The key pressed last is held long enough for the system to repeat it. */
	private void repeat() {
		if ((this.platform == Platform.DESKTOP) && (this.repeating != 0)) {
			this.ui.keyTyped(this.repeating);
			this.ui.keyTyped(this.repeating);
		}
	}

	private void release(final int... keys) {
		for (final int key : keys) {
			this.held.remove(key);
			this.repeating = 0;
			this.ui.keyUp(key);
			if (this.platform == Platform.ANDROID) {
				this.ui.keyTyped(letter(key, MeleeUIInput.isShiftDown()));
			}
		}
	}

	private void tap(final int... keys) {
		for (final int key : keys) {
			press(key);
			release(key);
		}
	}

	private void with(final int modifier, final int... keys) {
		press(modifier);
		tap(keys);
		release(modifier);
	}

	/** The keys the camera and the map still take for pressed. */
	private String down() {
		final Set<String> down = new TreeSet<>();
		for (final String key : new String[] { "left", "right", "up", "down", "insertDown", "deleteDown" }) {
			if ((boolean) TestObjects.get(this.ui.cameraManager.cameraPanControls, key)) {
				down.add("camera " + key);
			}
		}
		final List<String> map = new ArrayList<>();
		for (final String command : this.world.fingers.windows.commands) {
			if (command.startsWith("keyEvent")) {
				final String[] parts = command.replaceAll(".*\\[|\\]", "").split(", ");
				if (Boolean.parseBoolean(parts[2])) {
					map.add("map " + parts[0]);
				}
				else {
					assertTrue(map.remove("map " + parts[0]), "the map was told of a key let go that was not pressed");
				}
			}
		}
		down.addAll(map);
		return down.toString();
	}

	private List<String> keyCommands() {
		return new ArrayList<>(this.world.fingers.windows.commands);
	}

	private String chatText() {
		final EditBoxFrame box = (EditBoxFrame) TestObjects.get(this.ui.chat, "entryBox");
		return ((StringFrame) TestObjects.get(box, "editTextFrame")).getText();
	}

	/** Every button of the card answers to its own letter. */
	private void hotkeys(final String letters) {
		int next = 0;
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					TestObjects.set(icon, "hotkey", next < letters.length() ? letters.charAt(next++) : '\0');
				}
			}
		}
	}

	private int cardAnswers() {
		return this.world.fingers.cards.size();
	}

	private RenderUnit own(final String name) {
		return (RenderUnit) this.world.things.get(name);
	}

	private WarsmashGdxMapScreen screen() {
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", this.world.viewer);
		TestObjects.set(screen, "baseMeleeUI", this.ui);
		TestObjects.set(screen, "meleeUI", new MeleeToggleUI(this.ui, Arrays.asList(this.ui)));
		return screen;
	}

	@ParameterizedTest
	@EnumSource(Platform.class)
	void aLetterTypedInChatDoesNothingElse(final Platform on) {
		this.platform = on;
		hotkeys("ABCDEFGH");
		this.world.select("own");
		tap(Keys.ENTER);
		assertTrue(this.ui.chat.isEntryOpen(), "the chat line is open");
		final List<String> before = keyCommands();
		final int cards = cardAnswers();
		for (int key = Keys.A; key <= Keys.Z; key++) {
			tap(key);
		}
		tap(Keys.SPACE, Keys.NUM_1);
		with(Keys.SHIFT_LEFT, Keys.B);
		assertEquals("abcdefghijklmnopqrstuvwxyz 1B", chatText());
		tap(Keys.LEFT, Keys.TAB, Keys.F1, Keys.F8, Keys.F9, Keys.F10, Keys.FORWARD_DEL, Keys.INSERT);
		with(Keys.CONTROL_LEFT, Keys.NUM_3);
		assertEquals(before, keyCommands());
		assertEquals(cards, cardAnswers());
		assertTrue(this.ui.controlGroups == null || this.ui.controlGroups.size() < 4 || this.ui.controlGroups.get(3).isEmpty());
		assertEquals("[]", down());
		tap(Keys.ESCAPE);
		assertFalse(this.ui.chat.isEntryOpen());
		assertEquals(before, keyCommands(), "Escape only closes the line");
	}

	@ParameterizedTest
	@EnumSource(Platform.class)
	void aKeyHeldWhileTheChatOpensTypesNothing(final Platform on) {
		this.platform = on;
		hotkeys("A");
		this.world.select("own");
		press(Keys.A, Keys.LEFT);
		assertEquals(1, cardAnswers());
		press(Keys.ENTER);
		repeat();
		assertTrue(this.ui.chat.isEntryOpen(), "Enter held a moment longer leaves the line open");
		release(Keys.A, Keys.ENTER, Keys.LEFT);
		assertEquals("", chatText());
		assertEquals("[]", down());
		assertEquals(1, cardAnswers());
		tap(Keys.H, Keys.I);
		assertEquals("hi", chatText());
		press(Keys.B);
		repeat();
		release(Keys.B);
		assertEquals(on == Platform.DESKTOP ? "hibbb" : "hib", chatText());
		press(Keys.C, Keys.ENTER);
		repeat();
		release(Keys.ENTER, Keys.C);
		assertFalse(this.ui.chat.isEntryOpen(), "Enter sends the line");
		assertEquals("[]", down());
	}

	private void pass(final int frames) {
		for (int i = 0; i < frames; i++) {
			this.ui.input.repeatHeldKey(FRAME);
			repeat();
		}
	}

	@ParameterizedTest
	@EnumSource(Platform.class)
	void aHeldKeyMovesAndDeletesInAnOpenTextBoxUntilItIsLetGo(final Platform on) {
		this.platform = on;
		tap(Keys.ENTER);
		for (int i = 0; i < 20; i++) {
			tap(Keys.A);
		}
		press(Keys.BACKSPACE);
		assertEquals(19, chatText().length());
		pass(7);
		assertEquals(19, chatText().length(), "it waits before it repeats");
		pass(4);
		final int left = chatText().length();
		assertTrue(left < 19, "it repeats");
		release(Keys.BACKSPACE);
		pass(20);
		assertEquals(left, chatText().length());
		press(Keys.LEFT);
		pass(100);
		release(Keys.LEFT);
		tap(Keys.B);
		assertEquals('b', chatText().charAt(0));
		press(Keys.RIGHT);
		pass(100);
		// another key ends it, as it does in the system
		press(Keys.LEFT, Keys.SHIFT_LEFT);
		pass(100);
		release(Keys.LEFT, Keys.SHIFT_LEFT, Keys.RIGHT);
		tap(Keys.C);
		assertEquals(chatText().length() - 2, chatText().indexOf('c'));
	}

	@Test
	void aHeldKeyStopsWithTheTextBox() {
		tap(Keys.ENTER, Keys.A, Keys.A, Keys.A);
		press(Keys.BACKSPACE);
		final EditBoxFrame box = (EditBoxFrame) TestObjects.get(this.ui.chat, "entryBox");
		box.onFocusLost();
		box.onFocusGained();
		pass(100);
		assertEquals("aa", chatText());
	}

	@Test
	void anEmptyClipboardPastesNothing() {
		tap(Keys.ENTER);
		final Application before = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Application.class },
				(proxy, method, arguments) -> method.getName().equals("getClipboard")
						? InterfaceStage.nothing(Clipboard.class) : null);
		try {
			with(Keys.CONTROL_LEFT, Keys.V);
		}
		finally {
			Gdx.app = before;
		}
		assertTrue(this.ui.chat.isEntryOpen());
	}

	/** A key libGDX has no code for, as the letters of many layouts, comes as a typed letter alone. */
	@ParameterizedTest
	@EnumSource(Platform.class)
	void aLetterWithoutAKeyCodeIsTyped(final Platform on) {
		this.platform = on;
		tap(Keys.ENTER);
		this.ui.keyTyped('\u00f6');
		tap(Keys.S);
		this.ui.keyTyped('\u00df');
		this.ui.keyTyped('\u0449');
		assertEquals("\u00f6s\u00df\u0449", chatText());
	}

	@Test
	void aHotkeyFollowsTheLetterOfItsKeyAndUnknownKeysDoNothing() {
		hotkeys("AZ");
		this.world.select("own");
		tap(Keys.Z);
		assertEquals(1, cardAnswers());
		tap(Keys.UNKNOWN, 113, 200, 255, Keys.SEMICOLON, Keys.SHIFT_LEFT, Keys.ALT_RIGHT, Keys.CONTROL_RIGHT);
		assertEquals(1, cardAnswers());
		assertEquals("[]", down());
	}

	@Test
	void twoKeysAtOnceBothAnswer() {
		hotkeys("AB");
		this.world.select("own");
		press(Keys.A, Keys.B, Keys.UP, Keys.RIGHT);
		assertEquals(2, cardAnswers());
		repeat();
		assertEquals(2, cardAnswers(), "a repeated key presses nothing again");
		assertEquals("[camera right, camera up, map 38, map 39, map 65, map 66]", down());
		release(Keys.A, Keys.UP);
		assertEquals("[camera right, map 39, map 66]", down());
		release(Keys.B, Keys.RIGHT);
		assertEquals("[]", down());
	}

	@Test
	void noKeyStaysDownWhenTheWindowLosesFocus() {
		press(Keys.LEFT, Keys.INSERT, Keys.SHIFT_LEFT, Keys.Q);
		final Application before = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Application.class },
				(proxy, method, arguments) -> method.getName().equals("getType") ? ApplicationType.Desktop : null);
		try {
			screen().pause();
		}
		finally {
			Gdx.app = before;
		}
		assertEquals("[]", down());
		// the system may let go of them as well
		release(Keys.LEFT, Keys.INSERT, Keys.SHIFT_LEFT, Keys.Q);
		assertEquals("[]", down());
	}

	@ParameterizedTest
	@EnumSource(Platform.class)
	void theWindowsOwnKeysLeaveTheChatLine(final Platform on) {
		this.platform = on;
		final WarsmashGdxMapScreen screen = screen();
		tap(Keys.ENTER, Keys.A);
		for (final int[] keys : new int[][] { { Keys.ALT_LEFT, Keys.ENTER }, { Keys.CONTROL_LEFT, Keys.B } }) {
			this.held.add(keys[0]);
			this.held.add(keys[1]);
			screen.keyDown(keys[0]);
			final Graphics graphics = Gdx.graphics;
			Gdx.graphics = InterfaceStage.nothing(Graphics.class);
			screen.keyDown(keys[1]);
			Gdx.graphics = graphics;
			if (on == Platform.DESKTOP) {
				screen.keyTyped(keys[1] == Keys.ENTER ? '\r' : 2);
			}
			screen.keyUp(keys[1]);
			if (on == Platform.ANDROID) {
				screen.keyTyped(keys[1] == Keys.ENTER ? '\n' : 0);
			}
			screen.keyUp(keys[0]);
			this.held.clear();
		}
		assertTrue(this.ui.chat.isEntryOpen(), "Alt and Enter change the window and send nothing");
		assertEquals("a", chatText());
		assertFalse(this.cursorCaught, "Ctrl and B are typed");
		assertEquals("[]", down());
	}

	@Test
	void anArrowKeyHeldIntoACinematicScrollsNoMore() {
		press(Keys.RIGHT, Keys.FORWARD_DEL);
		final CustomCameraSetup ofTheScript = TestObjects.allocate(CustomCameraSetup.class);
		this.ui.enableUserControl(false);
		TestObjects.set(this.ui.cameraManager, "customSetup", ofTheScript);
		assertEquals("[map 39, map 46]", down());
		release(Keys.RIGHT, Keys.FORWARD_DEL);
		assertEquals("[]", down());
		assertEquals(ofTheScript, TestObjects.get(this.ui.cameraManager, "customSetup"), "the script keeps its camera");
		tap(Keys.LEFT);
		assertEquals("[]", down());
		this.ui.enableUserControl(true);
		press(Keys.LEFT);
		assertEquals("[camera left, map 37]", down());
	}

	private SimpleButtonFrame upperButton(final Object owner, final String name) {
		final SimpleButtonFrame button = TestObjects.allocate(SimpleButtonFrame.class);
		TestObjects.set(button, "enabled", true);
		TestObjects.set(owner, name, button);
		return button;
	}

	@Test
	void theQuestAndAlliesKeysFollowTheirButtons() {
		final SimpleButtonFrame quests = upperButton(this.ui, "questsButton");
		final SimpleButtonFrame allies = upperButton(this.ui.menus, "alliesButton");
		final MeleeQuestDialog dialog = TestObjects.allocate(MeleeQuestDialog.class);
		TestObjects.set(this.ui, "questDialog", dialog);
		final SimpleFrame window = new SimpleFrame("quests", null);
		window.setVisible(false);
		TestObjects.set(dialog, "container", window);
		TestObjects.set(quests, "enabled", false);
		TestObjects.set(allies, "enabled", false);
		tap(Keys.F9, Keys.F11);
		assertFalse(window.isVisible());
		TestObjects.set(quests, "enabled", true);
		window.setVisible(true);
		tap(Keys.F9);
		assertFalse(window.isVisible());
	}

	/** The card is covered by the replay's panel; a key of it would leave the viewer aiming a command that never goes. */
	@Test
	void aReplayTakesNoKeyOfTheCardOrTheItems() {
		hotkeys("A");
		this.world.giveItem();
		TestObjects.set(this.world.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
		final CommandCardIcon item = this.ui.inventoryIcons[0][0];
		item.setVisible(true);
		TestObjects.set(item, "orderId", 1);
		TestObjects.set(item, "active", true);
		tap(Keys.A, Keys.NUMPAD_7, Keys.ESCAPE);
		this.ui.commands.forceUIKey("A");
		assertEquals(0, cardAnswers());
		assertNull(this.ui.activeCommand);
	}

	/** Delete corrects the chat line; let go there, it must not take the camera from a script either. */
	@Test
	void aCameraKeyUsedInChatLeavesTheCamera() {
		final CustomCameraSetup ofTheScript = TestObjects.allocate(CustomCameraSetup.class);
		TestObjects.set(this.ui.cameraManager, "customSetup", ofTheScript);
		tap(Keys.ENTER, Keys.FORWARD_DEL, Keys.INSERT);
		assertEquals(ofTheScript, TestObjects.get(this.ui.cameraManager, "customSetup"));
	}

	/** The interface of a loaded or restarted game is a new one: the key's release is all it hears. */
	@Test
	void aKeyLetGoInAnotherGameIsNoNews() {
		release(Keys.LEFT, Keys.Q, Keys.INSERT);
		assertEquals("[]", down());
		assertEquals(List.of(), keyCommands());
	}

	@Test
	void aHotkeyLetGoAfterTheUnitIsGoneDoesNothing() {
		hotkeys("A");
		this.world.select("own");
		press(Keys.A, Keys.TAB);
		this.ui.selectedUnits = new ArrayList<>();
		this.ui.selectedUnit = null;
		this.world.viewer.chosen = new ArrayList<>();
		hotkeys("");
		release(Keys.A, Keys.TAB);
		assertEquals("[]", down());
		assertEquals(1, cardAnswers());
		tap(Keys.A, Keys.TAB, Keys.ESCAPE);
		assertEquals(1, cardAnswers());
	}

	@Test
	void groupsAreSetAddedToAndChosen() {
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		unitTypes();
		this.world.select("own");
		with(Keys.CONTROL_LEFT, Keys.NUM_1);
		this.world.select("building");
		with(Keys.SHIFT_LEFT, Keys.NUM_1);
		with(Keys.CONTROL_RIGHT, Keys.NUM_2);
		assertEquals(Arrays.asList(own("own"), own("building")), this.ui.controlGroups.get(1));
		assertEquals(Arrays.asList(own("building")), this.ui.controlGroups.get(2));
		tap(Keys.NUM_1);
		assertEquals(Arrays.asList(own("own"), own("building")), this.world.viewer.chosen);
		tap(Keys.NUM_2);
		assertEquals(Arrays.asList(own("building")), this.world.viewer.chosen);
		tap(Keys.NUM_7);
		assertEquals(Arrays.asList(own("building")), this.world.viewer.chosen, "an empty group chooses nothing");
	}

	@Test
	void aGroupPressedTwiceIsShownAndKeyRepeatIsNoSecondPress() {
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		unitTypes();
		this.world.select("own");
		with(Keys.CONTROL_LEFT, Keys.NUM_1);
		press(Keys.NUM_1);
		repeat();
		release(Keys.NUM_1);
		assertTrue(this.ui.cameraManager.target.isZero(), "one press only chooses");
		tap(Keys.NUM_1);
		assertEquals(100f, this.ui.cameraManager.target.x);
	}

	@Test
	void tabGoesThroughTheSubgroups() {
		unitTypes();
		this.ui.selectedUnits = new ArrayList<>(Arrays.asList(own("own"), own("building")));
		this.ui.selectedUnit = own("own");
		final List<String> led = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			tap(Keys.TAB);
			led.add(this.world.names.get(this.ui.selectedUnit));
		}
		with(Keys.SHIFT_LEFT, Keys.TAB);
		led.add(this.world.names.get(this.ui.selectedUnit));
		assertEquals("[building, own, building]", led.toString());
	}

	private String orderAt(final float[] at) {
		this.world.select("own");
		this.world.aim();
		final int before = keyCommands().size();
		final float worldY = Gdx.graphics.getHeight() - at[1];
		this.ui.touchDown((int) at[0], (int) at[1], worldY, Input.Buttons.LEFT);
		this.ui.touchUp((int) at[0], (int) at[1], worldY, Input.Buttons.LEFT);
		return String.join(" ", keyCommands().subList(before, keyCommands().size()).stream()
				.filter(command -> command.startsWith("issue") && command.contains("Order")).collect(Collectors.toList()));
	}

	@Test
	void shiftQueuesAnOrderUntilItIsLetGo() {
		unitTypes();
		final float[] ground = this.world.spot(5);
		final String at = orderAt(ground);
		assertTrue(at.endsWith("false]"), at);
		press(Keys.SHIFT_RIGHT);
		final String queued = orderAt(ground);
		assertTrue(queued.endsWith("true]"), queued);
		assertTrue(this.ui.activeCommand != null, "Shift keeps the command for the next point");
		release(Keys.SHIFT_RIGHT);
		assertEquals(at, orderAt(ground));
	}

	@Test
	void theFunctionKeysOpenAndCloseTheirWindows() {
		final List<String> opened = new ArrayList<>();
		TestObjects.set(this.ui, "openMenuAction", (Runnable) () -> opened.add("menu"));
		upperButton(this.ui, "questsButton");
		tap(Keys.F9);
		assertTrue(this.ui.questDialog.isVisible());
		tap(Keys.F9);
		assertFalse(this.ui.questDialog.isVisible());
		tap(Keys.F10);
		tap(Keys.BACK);
		assertEquals("[menu, menu]", opened.toString());
		tap(Keys.F12);
		assertTrue(this.ui.messageLog.isVisible() || this.ui.chat.isDialogVisible());
		assertEquals("[]", down());
	}

	/** Back presses that come close together are one press for the game's screen, so each has a screen of its own. */
	private void back() {
		screen().keyDown(Keys.BACK);
		this.ui.keyUp(Keys.BACK);
	}

	private long cinematicsSkipped() {
		return keyCommands().stream().filter(command -> command.startsWith("issueGuiPlayerEvent")).count();
	}

	@Test
	void backSkipsACinematicAndOpensTheMenuElsewhere() {
		final List<String> opened = new ArrayList<>();
		TestObjects.set(this.ui, "openMenuAction", (Runnable) () -> opened.add("menu"));
		back();
		assertEquals("[menu]", opened.toString());
		this.ui.cinematicPanel.setVisible(true);
		back();
		assertEquals(1, cinematicsSkipped());
		assertEquals("[menu]", opened.toString());

		final ModelCinematic cinematic = TestObjects.allocate(ModelCinematic.class);
		TestObjects.set(this.world.viewer, "modelCinematic", cinematic);
		tap(Keys.ENTER);
		assertTrue(this.ui.chat.isEntryOpen());
		back();
		assertFalse(this.ui.chat.isEntryOpen(), "the chat line first");
		assertFalse(cinematic.isDone());
		back();
		assertTrue(cinematic.isDone());
		assertEquals(1, cinematicsSkipped());
		assertEquals("[menu]", opened.toString());

		TestObjects.set(this.world.viewer, "modelCinematic", null);
		TestObjects.set(this.world.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
		back();
		assertEquals("[menu, menu]", opened.toString(), "nobody skips the cinematic of a replay");
	}

	@Test
	void heroesAndIdleWorkersAreChosenByTheirFunctionKeys() {
		unitTypes();
		TestObjects.set(this.world.viewer, "units", new ArrayList<>(Arrays.asList(own("own"))));
		TestObjects.set(this.ui.groups, "heroBarCount", 1);
		((int[]) TestObjects.get(this.ui.groups, "heroBarHandles"))[0] = own("own").getSimulationUnit().getHandleId();
		tap(Keys.F1);
		assertEquals(Arrays.asList(own("own")), this.world.viewer.chosen);
		tap(Keys.F2);
		assertEquals(Arrays.asList(own("own")), this.world.viewer.chosen, "there is no second hero");
		tap(Keys.F8);
		assertEquals(Arrays.asList(own("own")), this.world.viewer.chosen, "no worker is idle");
		this.ui.idleWorkers.add(own("building").getSimulationUnit());
		tap(Keys.F8);
		assertEquals(Arrays.asList(own("building")), this.world.viewer.chosen);
	}

	/** With Alt a letter is the minimap's, not the button's that has it. */
	@Test
	void altWithALetterPressesNoButton() {
		hotkeys("GARTF");
		this.world.select("own");
		with(Keys.ALT_LEFT, Keys.G);
		assertTrue(this.ui.minimapSignalTargeting);
		assertEquals(0, cardAnswers());
		tap(Keys.ESCAPE, Keys.G);
		assertFalse(this.ui.minimapSignalTargeting);
		assertEquals(1, cardAnswers(), "Alt is let go");
		assertEquals("[]", down());
	}

	/** S opens the save panel, whose name is typed; the letter that opened it is no part of the name. */
	@ParameterizedTest
	@EnumSource(Platform.class)
	void theKeyThatOpensATextBoxIsNotTypedIntoIt(final Platform on) {
		this.platform = on;
		final StringBuilder typed = new StringBuilder();
		final FocusableFrame box = box(typed);
		press(Keys.S);
		this.ui.menuFocus = box;
		if (on == Platform.DESKTOP) {
			// the letter of the press that opened the box
			this.ui.keyTyped('s');
		}
		repeat();
		release(Keys.S);
		tap(Keys.A);
		assertEquals("a", typed.toString());
		press(Keys.B);
		this.ui.menuFocus = null;
		release(Keys.B);
		assertEquals("[]", down());
	}

	private static FocusableFrame box(final StringBuilder typed) {
		return (FocusableFrame) Proxy.newProxyInstance(KeyboardTest.class.getClassLoader(),
				new Class<?>[] { FocusableFrame.class }, (proxy, method, arguments) -> {
					switch (method.getName()) {
					case "keyTyped":
						typed.append(arguments[0]);
						return true;
					case "equals":
						return proxy == arguments[0];
					case "isVisibleOnScreen":
						return true;
					default:
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}
				});
	}

	/** The text box of a map's own window takes the keys as the chat line does, and Escape gives them back. */
	@ParameterizedTest
	@EnumSource(Platform.class)
	void aTextBoxOfTheMapHasTheKeysToItself(final Platform on) {
		this.platform = on;
		hotkeys("AB");
		this.world.select("own");
		final StringBuilder typed = new StringBuilder();
		press(Keys.B);
		TestObjects.set(this.ui, "scriptFocus", box(typed));
		release(Keys.B);
		final int before = keyCommands().size();
		tap(Keys.A, Keys.B);
		assertEquals("ab", typed.toString());
		assertEquals(before, keyCommands().size());
		tap(Keys.ESCAPE);
		tap(Keys.A);
		assertEquals("ab", typed.toString());
		assertEquals(2, cardAnswers());
		assertEquals("[]", down());
	}

	@ParameterizedTest
	@EnumSource(Platform.class)
	void aKeyHeldWhileADialogOfTheMapOpensAnswersNothing(final Platform on) {
		this.platform = on;
		hotkeys("ABC");
		this.world.select("own");
		press(Keys.A, Keys.DOWN);
		final List<Integer> answers = new ArrayList<>();
		final List<CScriptDialogButton> choices = this.world.fingers.windows.scriptDialog().getButtons();
		for (int i = 0; i < choices.size(); i++) {
			final int choice = i;
			choices.get(i).getButtonFrame().setOnClick(() -> answers.add(choice));
		}
		repeat();
		release(Keys.A, Keys.DOWN);
		assertEquals("[]", answers.toString());
		assertEquals("[]", down());
		assertEquals(1, cardAnswers());
		tap(Keys.ENTER, Keys.A);
		assertEquals("a", chatText());
		assertEquals("[]", answers.toString(), "the letter is the chat's");
		tap(Keys.ESCAPE, Keys.B);
		assertEquals("[1]", answers.toString());
		assertEquals(1, cardAnswers(), "the key is the dialog's");
	}

	@Test
	void anArrowReachesTheMapOnceDownAndOnceUp() {
		press(Keys.UP);
		repeat();
		release(Keys.UP);
		assertEquals(4, keyCommands().size(), keyCommands().toString());
	}

	@Test
	void escapeClosesEveryOtherWindow() {
		this.world.fingers.windows.allies().setVisible(true);
		tap(Keys.ESCAPE);
		assertFalse(this.world.fingers.windows.allies().isVisible(), "the allies");
		this.ui.messageLog.setVisible(true);
		tap(Keys.ESCAPE);
		assertFalse(this.ui.messageLog.isVisible(), "the message log");
		this.ui.chat.showDialog();
		tap(Keys.ESCAPE);
		assertFalse(this.ui.chat.isDialogVisible(), "the chat's window");
		this.ui.minimapSignalTargeting = true;
		tap(Keys.ESCAPE);
		assertFalse(this.ui.minimapSignalTargeting, "the signal");
		assertEquals("[]", down());
	}
}
