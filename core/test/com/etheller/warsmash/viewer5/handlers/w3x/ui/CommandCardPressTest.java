package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.Input.Keys;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GestureEndTest.World;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/** What a press on the command card does, compared with what its buttons show. */
class CommandCardPressTest {
	private static final int ATTACK = 851983;
	private static final int STOP = 851972;
	private static final int BUILD_MENU = 851994;
	private static final int INNER_MENU = 851995;

	@TempDir
	Path saves;
	private World world;
	private MeleeUI ui;
	private final CommandCardModel card = new CommandCardModel();
	private final List<String> done = new ArrayList<>();
	private int clicks;

	@BeforeEach
	void open() throws IOException {
		this.world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART);
		this.ui = this.world.ui;
		TestObjects.set(this.world.viewer.getAbilityDataUI(), "customKeys", TestObjects.allocate(CustomKeys.class));
		TestObjects.set(this.ui, "commandCardGridHotkeys", new int[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
		final UnitSound silent = new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
		TestObjects.set(this.world.viewer, "uiSounds", new KeyedSounds(null, null) {
			@Override
			public UnitSound getSound(final String key) {
				if (key.equals("InterfaceClick")) {
					CommandCardPressTest.this.clicks++;
				}
				return silent;
			}
		});
		buttons(new CommandCardCommandListener() {
			@Override
			public void onClick(final int abilityHandleId, final int orderId, final boolean rightClick) {
				CommandCardPressTest.this.done.add((rightClick ? "right " : "order ") + orderId);
			}

			@Override
			public void openMenu(final int orderId) {
				CommandCardPressTest.this.done.add("menu " + orderId);
			}
		});
		this.world.select("own");
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	private void buttons(final CommandCardCommandListener listener) {
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				TestObjects.set(icon, "commandCardCommandListener", listener);
			}
		}
	}

	private CommandButtonModel button(final int slot, final int kind, final int order, final char key,
			final boolean enabled) {
		final CommandButtonModel button = this.card.nextButton();
		button.slot = slot;
		button.kind = kind;
		button.id = order;
		button.abilityHandleId = order == STOP ? 0 : 77;
		button.hotkey = key;
		button.enabled = enabled;
		return button;
	}

	private void show() {
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				icon.clear();
			}
		}
		this.ui.commands.showCommandCard(this.card, new UnitDetailsModel());
		this.card.clear();
	}

	private CommandCardIcon icon(final int slot) {
		return this.ui.commandCard[slot / MeleeUI.COMMAND_CARD_WIDTH][slot % MeleeUI.COMMAND_CARD_WIDTH];
	}

	/** What the presses did since the last question. */
	private String did() {
		final String did = this.done.toString();
		this.done.clear();
		return did;
	}

	@Test
	void aKeyGoesToTheButtonThatAnswersNotToAGreyOneWithTheSameLetter() {
		button(0, CommandButtonModel.KIND_ABILITY, 0, 'A', true);
		button(1, CommandButtonModel.KIND_TRAIN, 5, 'A', false);
		button(2, CommandButtonModel.KIND_ORDER, ATTACK, 'A', true);
		button(3, CommandButtonModel.KIND_ORDER, STOP, 'A', true);
		show();
		assertTrue(this.ui.keyDown(Keys.A));
		assertEquals("[order " + ATTACK + "]", did());
		assertEquals(1, this.clicks);
	}

	private static char keyOf(final CustomKeys keys, final String dataKey) {
		return CustomKeys.shown(keys.key("AHhb", CustomKeys.HOTKEY, dataKey, 0, 2)).charAt(0);
	}

	/** A digit does what the card shows on it, the numeric pad beside an inventory what lies in its slot. */
	private void assertDigitOfTheCommand(final CustomKeys keys, final String dataKey) {
		TestObjects.set(this.world.viewer.getAbilityDataUI(), "customKeys", keys);
		button(8, CommandButtonModel.KIND_ORDER, ATTACK, keyOf(keys, dataKey), true);
		show();
		this.ui.inventoryBarFrame.setVisible(true);
		assertTrue(this.ui.keyDown(Keys.NUM_7));
		assertEquals("[order " + ATTACK + "]", did());
		this.ui.keyDown(Keys.NUMPAD_7);
		assertEquals("[]", did());
		this.ui.inventoryBarFrame.setVisible(false);
		assertTrue(this.ui.keyDown(Keys.NUMPAD_7));
		assertEquals("[order " + ATTACK + "]", did());
		assertTrue(this.ui.keyDown(Keys.NUM_8));
		assertEquals("[]", did());
	}

	@Test
	void aDigitOfTheGameDataPressesItsCommandInTheClassicLayout() {
		assertDigitOfTheCommand(new CustomKeys(false), "7");
	}

	@Test
	void aDigitThePlayerChosePressesItsCommandInEitherLayout() {
		for (final boolean grid : new boolean[] { false, true }) {
			final CustomKeys keys = new CustomKeys(grid);
			keys.set("AHhb", CustomKeys.HOTKEY, "7");
			assertDigitOfTheCommand(keys, "T");
		}
	}

	@Test
	void aDigitChoosesItsGroupWhileSomebodyLivesInIt() {
		TestObjects.set(this.world.viewer.getAbilityDataUI(), "customKeys", new CustomKeys(false));
		button(8, CommandButtonModel.KIND_ORDER, ATTACK, '7', true);
		show();
		this.ui.groups.assignControlGroup(7, false);
		final CUnit member = this.ui.controlGroups.get(7).get(0).getSimulationUnit();
		TestObjects.set(member, "life", 100f);
		TestObjects.set(member, "removedFromGame", false);
		assertTrue(this.ui.keyDown(Keys.NUM_7));
		assertEquals("[]", did());
		assertEquals(1, this.ui.controlGroups.get(7).size());
		TestObjects.set(member, "removedFromGame", true);
		assertTrue(this.ui.keyDown(Keys.NUM_7));
		assertEquals("[order " + ATTACK + "]", did());
	}

	@Test
	void theGridLayoutLeavesTheDigitsToTheGroupsAndTheInventory() {
		final CustomKeys keys = new CustomKeys(true);
		TestObjects.set(this.world.viewer.getAbilityDataUI(), "customKeys", keys);
		button(8, CommandButtonModel.KIND_ORDER, ATTACK, keyOf(keys, "7"), true);
		show();
		assertTrue(this.ui.keyDown(Keys.NUM_7));
		this.ui.keyDown(Keys.NUMPAD_7);
		assertEquals("[]", did());
		this.ui.keyDown(Keys.Z);
		assertEquals("[order " + ATTACK + "]", did());
	}

	@Test
	void theKeyOfAGreyButtonMakesNoClick() {
		button(1, CommandButtonModel.KIND_TRAIN, 5, 'A', false);
		show();
		assertTrue(this.ui.keyDown(Keys.A));
		assertEquals("[]", did());
		assertEquals(0, this.clicks);
	}

	@Test
	void aGreyMenuButtonOpensNothing() {
		button(0, CommandButtonModel.KIND_MENU, BUILD_MENU, 'B', false).autoCastOrderId = 0;
		show();
		icon(0).setVisible(true);
		assertFalse(icon(0).isMenuButton());
		this.ui.keyDown(Keys.B);
		icon(0).onClick(Input.Buttons.LEFT);
		assertEquals("[]", did());
		button(0, CommandButtonModel.KIND_MENU, BUILD_MENU, 'B', true);
		show();
		this.ui.keyDown(Keys.B);
		assertEquals("[menu " + BUILD_MENU + "]", did());
	}

	@Test
	void theCancelButtonOfAMenuAnswers() {
		button(11, CommandButtonModel.KIND_MENU, 0, 'C', true);
		show();
		this.ui.keyDown(Keys.C);
		assertEquals("[menu 0]", did());
	}

	@Test
	void anEmptyPlaceDoesNotAnswerForTheMenuButtonItHad() {
		final int[][] keys = new int[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH];
		keys[2][3] = Keys.V;
		TestObjects.set(this.ui, "commandCardGridHotkeys", keys);
		TestObjects.set(TestObjects.get(this.world.viewer.getAbilityDataUI(), "customKeys"), "grid", true);
		assertTrue(this.world.viewer.getAbilityDataUI().isGridLayout());
		button(11, CommandButtonModel.KIND_MENU, 0, '\0', true);
		show();
		this.ui.keyDown(Keys.V);
		assertEquals("[menu 0]", did());
		show();
		this.clicks = 0;
		this.ui.keyDown(Keys.V);
		assertEquals("[]", did());
		assertEquals(0, this.clicks);
	}

	@Test
	void aPressIsLostWhenThePlaceShowsAnotherButtonBeforeTheRelease() {
		button(0, CommandButtonModel.KIND_ORDER, ATTACK, 'A', true);
		show();
		this.ui.input.press(icon(0));
		button(0, CommandButtonModel.KIND_ORDER, STOP, 'S', true);
		show();
		this.ui.input.release(icon(0), icon(0), Input.Buttons.LEFT);
		assertEquals("[]", did());
		assertEquals(0, this.clicks);
		assertNull(this.ui.mouseDownUIFrame);
	}

	@Test
	void aPressCountsWhenTheCardIsMadeAnewWithTheSameButton() {
		button(0, CommandButtonModel.KIND_ORDER, ATTACK, 'A', true);
		show();
		this.ui.input.press(icon(0));
		button(0, CommandButtonModel.KIND_ORDER, ATTACK, 'A', true).cooldownTotal = 3;
		show();
		this.ui.input.release(icon(0), icon(0), Input.Buttons.LEFT);
		assertEquals("[order " + ATTACK + "]", did());
		assertEquals(1, this.clicks);
	}

	/** The lead of the group falls while its button is held: the next one has the same command on its own ability. */
	@Test
	void aPressCountsForTheSameCommandOfTheUnitThatTookOver() {
		button(0, CommandButtonModel.KIND_ORDER, ATTACK, 'A', true);
		show();
		this.ui.input.press(icon(0));
		button(0, CommandButtonModel.KIND_ORDER, ATTACK, 'A', true).abilityHandleId = 78;
		show();
		this.ui.input.release(icon(0), icon(0), Input.Buttons.LEFT);
		assertEquals("[order " + ATTACK + "]", did());
	}

	@Test
	void aPressCountsWhenTheButtonIsReadyAgainBeforeTheRelease() {
		button(0, CommandButtonModel.KIND_ABILITY, ATTACK, 'A', false);
		show();
		this.ui.input.press(icon(0));
		button(0, CommandButtonModel.KIND_ABILITY, ATTACK, 'A', true);
		show();
		this.ui.input.release(icon(0), icon(0), Input.Buttons.LEFT);
		assertEquals("[order " + ATTACK + "]", did());
	}

	@Test
	void aButtonWithoutAutocastIsNotLitForTheOneBeforeIt() {
		final CommandButtonModel healing = button(0, CommandButtonModel.KIND_ABILITY, ATTACK, 'A', true);
		healing.autoCastOrderId = 9;
		healing.autocastOn = true;
		show();
		assertTrue(icon(0).isAutoCastActive());
		button(0, CommandButtonModel.KIND_ORDER, STOP, 'S', true);
		show();
		assertFalse(icon(0).isAutoCastActive());
	}

	@Test
	void cancelLeavesNestedMenusOneAfterAnother() {
		this.ui.commands.openMenu(BUILD_MENU);
		this.ui.commands.openMenu(INNER_MENU);
		assertEquals(Arrays.asList(BUILD_MENU, INNER_MENU), this.ui.subMenuOrderIdStack);
		// the Cancel button carries the menu it goes back to
		assertTrue(this.ui.commands.leaveSubMenu());
		assertEquals(Arrays.asList(BUILD_MENU), this.ui.subMenuOrderIdStack);
		assertTrue(this.ui.commands.leaveSubMenu());
		assertFalse(this.ui.commands.leaveSubMenu());
	}

	@Test
	void theButtonOfALostAbilityOrdersNothing() {
		final int before = this.world.fingers.windows.commands.size();
		this.ui.commands.onClick(123, ATTACK, false);
		assertEquals(before, this.world.fingers.windows.commands.size());
		this.ui.commands.onClick(0, STOP, false);
		assertEquals(before + 1, this.world.fingers.windows.commands.size());
	}

	@Test
	void aWaitingCommandEndsWithItsAbility() {
		this.world.aim();
		final int before = this.world.fingers.windows.commands.size();
		TestObjects.set(this.ui.activeCommandUnit.getSimulationUnit(), "abilities", new ArrayList<>());
		this.ui.commands.useActiveCommandOnUnit(false, this.ui.activeCommandUnit);
		assertNull(this.ui.activeCommand);
		assertEquals(before, this.world.fingers.windows.commands.size());
	}

	@Test
	void theThreadOfTheSimulationLeavesTheCardToTheNextFrame() throws InterruptedException {
		final Queue<Runnable> waiting = new ConcurrentLinkedQueue<>();
		TestObjects.set(this.ui, "simulationCalls", waiting);
		assertTrue(this.ui.unitView.isFrameMode());
		final Thread simulation = new Thread(this.ui::heroTokensChanged);
		simulation.setUncaughtExceptionHandler((thread, exc) -> {
		});
		simulation.start();
		simulation.join();
		assertEquals(1, waiting.size());
	}
}
