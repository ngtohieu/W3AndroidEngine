package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.MeleeUIAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

/** The autocast of a skill is switched on its Hero Arena button: by a long press, or by a right click of a mouse. */
class ArenaAutoCastTest {
	private static final int UNIT = 7;
	private static final int SKILL = 105;
	private static final War3ID WEB = War3ID.fromString("Aweb");
	private static final String ON = "issueImmediateOrder[" + UNIT + ", " + SKILL + ", " + OrderIds.webon + ", false]";
	private static final String OFF = "issueImmediateOrder[" + UNIT + ", " + SKILL + ", " + OrderIds.weboff + ", false]";

	@TempDir
	Path saves;

	private GameFingers fingers;
	private MeleeUI ui;
	private HudStage hud;
	private HeroArenaHud console;
	private CUnit unit;
	private CAbilityWeb skill;
	private final ArenaHudModel model = new ArenaHudModel();
	private float[] button;
	private int version;

	@BeforeEach
	void aUnitWithAnAutocastSkill() throws IOException {
		this.hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3, WindowFrames.all(0.4f));
		final GameWindows windows = new GameWindows(this.hud, 24, this.saves);
		this.fingers = new GameFingers(windows, TouchLayout.HERO_ARENA);
		this.ui = this.fingers.ui;
		this.console = this.hud.arenaHud();
		windows.selectHero(UNIT);
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		this.unit = new CUnit(UNIT, 0, 0f, 0f, 50f, War3ID.fromString("uspi"), 0f, 50f, 100, 0f, 100, 270, 522, 0, type);
		final RenderUnit shown = this.ui.selectedUnit;
		this.ui.selectedUnits = new ArrayList<>(Arrays.asList(shown));
		TestObjects.set(shown, "simulationUnit", this.unit);
		TestObjects.set(shown, "location", new float[3]);
		this.skill = new CAbilityWeb(SKILL, WEB);
		TestObjects.set(this.skill, "code", WEB);
		TestObjects.set(this.unit, "abilities", new ArrayList<>(Arrays.asList(this.skill)));
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		TestObjects.set(this.ui, "unitView", new UnitFrameView(this.ui.war3MapViewer));
		TestObjects.set(this.ui, "meleeUIAbilityActivationReceiver", new MeleeUIAbilityActivationReceiver(0, null));
		// the state of the interface's own frame has no unit: the test shows the card itself
		TestObjects.set(this.ui.war3MapViewer.simulation, "handleIdToUnit", new HashMap<>());
		final Object constants = this.ui.war3MapViewer.simulation.getGameplayConstants();
		TestObjects.set(constants, "upkeepUsage", new int[0]);
		TestObjects.set(constants, "upkeepGoldTax", new float[1]);
		TestObjects.set(constants, "upkeepLumberTax", new float[1]);
		TestObjects.set(this.ui, "arenaWriter", new ArenaHudWriter());
		TestObjects.set(this.ui.war3MapViewer.worldScene, "camera", new Camera());
		final Object commands = Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CommandCardCommandListener.class }, (proxy, method, arguments) -> {
					this.ui.commands.onClick((Integer) arguments[0], (Integer) arguments[1], (Boolean) arguments[2]);
					return null;
				});
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				TestObjects.set(icon, "commandCardCommandListener", commands);
				TestObjects.set(icon, "autocastFrame", new SpriteFrame("Autocast", null, null, null));
			}
		}
		this.model.unit = UNIT;
		this.model.owned = true;
		show(false);
		this.button = middle(0);
		assertEquals(SKILL, slot(0).abilityHandleId);
		assertEquals(SKILL + 1, slot(1).abilityHandleId);
	}

	private float[] middle(final int index) {
		for (final HudStage.Part part : this.hud.parts()) {
			if (part.name.equals("arena spell " + index)) {
				return this.fingers.middle(part.at);
			}
		}
		throw new AssertionError(index);
	}

	@AfterEach
	void close() throws Exception {
		this.fingers.close();
	}

	/** The card as the next frame shows it. */
	private void show(final boolean autoCast) {
		this.skill.setAutoCastOn(this.ui.war3MapViewer.simulation, this.unit, autoCast, false);
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				icon.clear();
			}
		}
		final CommandCardModel card = new CommandCardModel();
		button(card, 9, SKILL, OrderIds.web, autoCast ? OrderIds.weboff : OrderIds.webon, autoCast);
		button(card, 10, SKILL + 1, OrderIds.stomp, 0, false);
		// a unit without an attack has this one on the big button
		button(card, 8, SKILL + 2, OrderIds.roar, 0, false);
		this.ui.commands.showCommandCard(card, new UnitDetailsModel());
		TestObjects.set(this.console, "cardVersion", ++this.version);
		TestObjects.call(this.console, "build", new Class<?>[] { ArenaHudModel.class, long.class }, this.model, 0L);
		this.fingers.answered();
	}

	private static void button(final CommandCardModel card, final int slot, final int handle, final int order,
			final int autoCastOrder, final boolean autoCast) {
		final CommandButtonModel button = card.nextButton();
		button.slot = slot;
		button.id = order;
		button.kind = CommandButtonModel.KIND_ABILITY;
		button.abilityHandleId = handle;
		button.enabled = true;
		button.autoCastOrderId = autoCastOrder;
		button.autocastOn = autoCast;
		button.iconTexture = TestObjects.allocate(Texture.class);
		TestObjects.set(button.iconTexture, "data", InterfaceStage.nothing(TextureData.class));
		button.charges = -1;
		button.tooltip.title = "Web";
		button.tooltip.body = "Binds.";
	}

	private HeroArenaHud.Slot slot(final int index) {
		return ((HeroArenaHud.Slot[]) TestObjects.get(this.console, "slots"))[index];
	}

	private void held(final int millis) {
		this.console.update(TimeUtils.millis() + millis);
	}

	@Test
	void aTapAimsTheSkillAndLeavesItsAutocast() {
		this.fingers.down(0, this.button);
		held(200);
		this.fingers.up(0, this.button);
		assertEquals(List.of(), this.fingers.answered());
		assertSame(this.skill, this.ui.activeCommand);
	}

	@Test
	void aLongPressSwitchesTheAutocastAndDoesNothingElse() {
		for (final boolean on : new boolean[] { false, true }) {
			show(on);
			assertEquals(on, slot(0).autoCast, "the gold frame");
			this.fingers.down(0, this.button);
			held(200);
			assertEquals(List.of(), this.fingers.answered(), "too short");
			assertFalse(this.console.tipDrawn());
			held(400);
			assertEquals(List.of(on ? OFF : ON), this.fingers.answered());
			assertTrue(this.console.tipDrawn(), "the description too");
			held(5000);
			this.fingers.up(0, this.button);
			assertEquals(List.of(), this.fingers.answered(), "once, and no cast");
			assertNull(this.ui.activeCommand, "no aim");
		}
	}

	@Test
	void aDragAimsWithoutSwitching() {
		this.fingers.down(0, this.button);
		held(200);
		this.fingers.move(0, new float[] { this.button[0] - 60, this.button[1] - 60 });
		assertEquals(List.of(), this.fingers.answered());
		assertSame(this.skill, this.ui.activeCommand, "the wheel has begun the skill");
	}

	@Test
	void aDragAfterTheLongPressAimsNothing() {
		this.fingers.down(0, this.button);
		held(400);
		assertEquals(List.of(ON), this.fingers.answered());
		final float[] away = { this.button[0] - 250, this.button[1] - 250 };
		this.fingers.move(0, away);
		held(5000);
		assertFalse(this.console.tipDrawn());
		this.fingers.up(0, away);
		assertEquals(List.of(), this.fingers.answered());
		assertNull(this.ui.activeCommand);
	}

	@Test
	void aRightClickSwitchesTheAutocast() {
		for (final boolean on : new boolean[] { false, true }) {
			show(on);
			this.fingers.mouse(this.button, 2);
			this.fingers.mouse(this.button, 0);
			assertEquals(List.of(on ? OFF : ON), this.fingers.answered());
			assertNull(this.ui.activeCommand);
		}
	}

	@Test
	void aSkillThatCoolsDownOrLacksManaIsSwitchedToo() {
		TestObjects.set(this.skill, "manaCost", 75);
		this.fingers.down(0, this.button);
		held(400);
		this.fingers.up(0, this.button);
		assertEquals(List.of(ON), this.fingers.answered(), "without mana");
		assertNull(this.ui.activeCommand);

		TestObjects.set(this.skill, "manaCost", 0);
		this.unit.beginCooldown(this.ui.war3MapViewer.simulation, WEB, 30);
		assertTrue(this.unit.getCooldownRemainingTicks(this.ui.war3MapViewer.simulation, WEB) > 0);
		this.fingers.down(0, this.button);
		held(400);
		this.fingers.up(0, this.button);
		assertEquals(List.of(ON), this.fingers.answered(), "cooling down");
	}

	@Test
	void aPausedGameTakesTheLongPressAndTheRightClick() {
		TestObjects.set(this.ui.war3MapViewer, "pauseSources", 1);
		TestObjects.set(this.ui.war3MapViewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		assertTrue(this.ui.war3MapViewer.isGamePaused());
		this.fingers.down(0, this.button);
		held(400);
		this.fingers.up(0, this.button);
		assertEquals(List.of(ON), this.fingers.answered());
		this.fingers.mouse(this.button, 2);
		this.fingers.mouse(this.button, 0);
		assertEquals(List.of(ON), this.fingers.answered());
	}

	/** The second skill has no autocast: its hold shows the description when it did, and a right click does nothing. */
	@Test
	void otherSkillsAndASkillBeingLearnedStayAsTheyWere() {
		final float[] other = middle(1);
		this.fingers.down(0, other);
		held(400);
		assertFalse(this.console.tipDrawn());
		held(500);
		assertTrue(this.console.tipDrawn());
		this.fingers.up(0, other);
		this.fingers.mouse(other, 2);
		this.fingers.mouse(other, 0);
		assertEquals(List.of(), this.fingers.answered());

		final HeroArenaHud.Slot learned = slot(0);
		learned.learnable = true;
		learned.skill = WEB;
		final float[] circle = this.console.hudLayout().abilities[0];
		final float shift = circle[2] * ArenaLearnTap.PLUS_CENTER;
		final float[] plus = { this.button[0] + shift, this.button[1] - shift };
		this.fingers.down(0, plus);
		held(5000);
		assertEquals(List.of(), this.fingers.answered());
		assertTrue(this.console.tipDrawn());
		this.fingers.up(0, plus);
		assertEquals(List.of(), this.fingers.answered());
	}

	/** A rest and a drag send the minions of a skill, so its autocast waits for the finger to lift on the button. */
	@Test
	void aSkillWithMinionsIsSwitchedAsTheFingerLifts() {
		this.model.hero = true;
		slot(0).skill = WEB;
		TestObjects.set(this.console, "hasHero", true);
		this.model.skillGroupCount = 1;
		this.model.skillGroupSkill[0] = WEB;
		this.model.skillGroupCountOf[0] = 2;
		TestObjects.set(this.console, "model", this.model);
		this.fingers.down(0, this.button);
		held(400);
		assertTrue(this.console.tipDrawn());
		assertEquals(List.of(), this.fingers.answered());
		this.fingers.up(0, this.button);
		assertEquals(List.of(ON), this.fingers.answered());

		this.fingers.down(0, this.button);
		held(400);
		this.fingers.move(0, new float[] { this.button[0] - 60, this.button[1] - 60 });
		assertEquals(true, TestObjects.get(this.console, "minionAim"));
		this.fingers.cancel(0);
		assertEquals(List.of(), this.fingers.answered());
	}

	@Test
	void theSquareButtonsOfABuildingOrAMinionAreSwitchedToo() {
		TestObjects.set(this.console, "gridMode", true);
		final float[] square = this.fingers.middle(this.hud.buildingGrid().get(9).at);
		this.fingers.down(0, square);
		held(400);
		this.fingers.up(0, square);
		assertEquals(List.of(ON), this.fingers.answered());
		this.fingers.down(0, square);
		this.fingers.move(0, new float[] { square[0] - 60, square[1] });
		held(5000);
		this.fingers.up(0, square);
		assertEquals(List.of(), this.fingers.answered(), "a finger that slid is no long press");
		this.fingers.mouse(square, 2);
		this.fingers.mouse(square, 0);
		assertEquals(List.of(ON), this.fingers.answered());
	}
}
