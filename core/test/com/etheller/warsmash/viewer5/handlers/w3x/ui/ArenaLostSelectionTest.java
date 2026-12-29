package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** The Hero Arena console, which shows the selected unit alone, does not stay empty while the player has a hero. */
class ArenaLostSelectionTest {
	private static final int LOCAL = 0;
	private static final int STRANGER = 1;
	private static final float FRAME = 0.05f;

	private static class ArenaUI extends MeleeUI {
		private boolean arena;
		private ArenaSettings settings;

		private ArenaUI() {
			super(null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		boolean arenaSchemeOn() {
			return this.arena;
		}

		@Override
		ArenaSettings arenaSettings() {
			return this.settings;
		}

		@Override
		void keepArenaHudModel() {
		}
	}

	private static class NoFlag extends MdxComplexInstance {
		private NoFlag() {
			super(null);
		}

		@Override
		public void hide() {
		}

		@Override
		public boolean detach() {
			return false;
		}
	}

	private final SimFrame frame = new SimFrame();
	private final UiFrameState uiFrame = new UiFrameState();
	private final UiFrameSource source = new UiFrameSource(TestObjects.allocate(UiFrameWriter.class));
	private final Map<CUnit, RenderUnit> peers = new HashMap<>();
	/** The selections told to the simulation, which is how a tap on the hero's icon gets there. */
	private final List<String> told = new ArrayList<>();
	private War3MapViewer viewer;
	private ArenaUI ui;
	private MeleeUIInput input;
	private SimpleFrame cinematic;

	@BeforeEach
	void setUp() throws IllegalAccessException {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances",
					new EnumSet[] { EnumSet.noneOf(CAllianceType.class), EnumSet.noneOf(CAllianceType.class) });
			players.add(player);
		}
		TestObjects.set(game, "players", players);
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(this.viewer, "simulation", game);
		TestObjects.set(this.viewer, "gameData",
				TestObjects.allocate(com.etheller.warsmash.util.GameDataConstants.class));
		TestObjects.set(this.viewer, "unitToRenderPeer", this.peers);
		TestObjects.set(this.viewer, "selected", new ArrayList<>());
		TestObjects.set(this.viewer, "selectedSplatModelKeys", new HashSet<>());
		TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(this.viewer, "uiFrameSource", this.source);
		TestObjects.set(this.viewer, "presentation", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> this.frame));
		TestObjects.set(this.source.writer(), "panelWriter", TestObjects.allocate(PlayerPanelWriter.class));
		this.source.present(this.uiFrame);

		this.ui = TestObjects.allocate(ArenaUI.class);
		this.ui.arena = true;
		this.ui.settings = ArenaSettings.DEFAULTS;
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "localPlayer", players.get(LOCAL));
		TestObjects.set(this.ui, "renderThread", Thread.currentThread());
		TestObjects.set(this.ui, "selectionSilent", true);
		TestObjects.set(this.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("selectUnits")) {
						this.told.add(Arrays.toString((int[]) args[0]) + Arrays.toString((int[]) args[1]));
					}
					return null;
				}));
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		TestObjects.set(this.ui, "timerDialogs", new ArrayList<>());
		TestObjects.set(this.ui, "simulationCalls", new ConcurrentLinkedQueue<>());
		TestObjects.set(this.ui, "shownStepCalls", new ArrayDeque<>());
		TestObjects.set(this.ui, "arenaLostSelection", new ArenaLostSelection<>());
		TestObjects.set(this.ui, "rootFrame", TestObjects.allocate(GameUI.class));
		TestObjects.set(this.ui, "inventoryIcons", new CommandCardIcon[0][]);
		final BuffBarIcon[] buffs = new BuffBarIcon[MeleeUI.BUFF_DISPLAY_MAX];
		for (int i = 0; i < buffs.length; i++) {
			buffs[i] = new BuffBarIcon("Buff", null, "Level:");
		}
		TestObjects.set(this.ui, "buffBarIcons", buffs);
		final CommandCardIcon[][] card = new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH];
		for (final CommandCardIcon[] row : card) {
			ClearedPanelTest.fillIcons(row);
		}
		TestObjects.set(this.ui, "commandCard", card);
		TestObjects.set(this.ui, "unitView", new UnitFrameView(this.viewer));
		TestObjects.set(this.ui, "groups", new MeleeUIControlGroups(this.ui));
		TestObjects.set(this.ui, "commands", new MeleeUICommands(this.ui));
		TestObjects.set(this.ui, "cinematics", new MeleeUICinematics(this.ui));
		TestObjects.set(this.ui, "infoPanel", new MeleeUIInfoPanel(this.ui));
		new ClearedPanelTest().fill(this.ui, MeleeUI.class);
		new ClearedPanelTest().fill(this.ui.infoPanel);
		this.input = new MeleeUIInput(this.ui);
		TestObjects.set(this.ui, "input", this.input);
		TestObjects.set(this.ui, "portrait", TestObjects.allocate(MeleeUIInfoPanel.Portrait.class));
		TestObjects.set(this.ui, "rallyPointInstance", TestObjects.allocate(NoFlag.class));
		this.ui.selectedUnits = new ArrayList<>();
		this.ui.userControlEnabled = true;
		this.ui.userUIEnabled = true;
		TestObjects.set(this.ui, "arenaHudOn", true);
		this.cinematic = hidden();
		this.ui.cinematicPanel = this.cinematic;
		this.ui.smashEscMenu = hidden();
		this.ui.scoreScreen = TestObjects.allocate(MeleeScoreScreen.class);
	}

	private static SimpleFrame hidden() {
		final SimpleFrame shown = new SimpleFrame("hidden", null);
		shown.setVisible(false);
		return shown;
	}

	private RenderUnit unit(final int owner) {
		final int row = this.frame.units.addRow();
		this.frame.units.handle[row] = row + 1;
		this.frame.units.owner[row] = owner;
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", row + 1);
		TestObjects.set(unit, "playerIndex", owner);
		TestObjects.set(unit, "abilities", new ArrayList<>());
		// a removed unit takes no listeners
		TestObjects.set(unit, "removedFromGame", true);
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		this.peers.put(unit, render);
		return render;
	}

	private int row(final RenderUnit unit) {
		return unit.getSimulationUnit().getHandleId() - 1;
	}

	/** The frame tells of the hero the stick walks. */
	private RenderUnit stickWalks(final RenderUnit hero) {
		this.uiFrame.arena.schemeHero = hero == null ? 0 : hero.getSimulationUnit().getHandleId();
		return hero;
	}

	private void select(final RenderUnit... units) {
		this.input.selectUnits(new ArrayList<>(Arrays.asList(units)));
		frames(1);
		this.told.clear();
	}

	private void remove(final RenderUnit unit) {
		this.peers.remove(unit.getSimulationUnit());
		this.ui.removedUnit(unit.getSimulationUnit());
	}

	private void frames(final int count) {
		this.source.present(this.uiFrame);
		for (int i = 0; i < count; i++) {
			this.ui.runSimulationCalls();
			this.input.flushScriptSelection();
			this.ui.selectLostArenaHero(FRAME);
		}
	}

	private void assertShown(final RenderUnit unit) {
		assertSame(unit, this.ui.selectedUnit);
		assertEquals(unit == null ? Collections.emptyList() : Collections.singletonList(unit), this.ui.selectedUnits);
	}

	/** The spirit is walked into a circle, the script removes it and makes the hero after a while. */
	@Test
	void theHeroMadeInThePlaceOfTheRemovedSpiritIsShown() {
		final RenderUnit spirit = unit(LOCAL);
		select(spirit);
		remove(spirit);
		frames(40);
		assertShown(null);
		assertEquals(Collections.emptyList(), this.told);
		final RenderUnit hero = stickWalks(unit(LOCAL));
		frames(1);
		assertShown(hero);
		frames(100);
		assertEquals(Collections.singletonList("[][2]"), this.told);
	}

	@Test
	void aUnitTheScriptSelectsItselfALittleLaterComesAlone() {
		final RenderUnit spirit = unit(LOCAL);
		stickWalks(unit(LOCAL));
		final RenderUnit house = unit(LOCAL);
		select(spirit);
		remove(spirit);
		frames(3);
		this.input.scriptSelectUnit(house.getSimulationUnit(), true);
		frames(100);
		assertShown(house);
	}

	@Test
	void anythingSelectedStays() {
		stickWalks(unit(LOCAL));
		final RenderUnit enemy = unit(STRANGER);
		select(enemy);
		frames(100);
		assertShown(enemy);
		this.ui.selectedUnit = null;
		this.ui.selectedUnits = new ArrayList<>();
		TestObjects.set(this.input, "selectedItemWidget", TestObjects.allocate(RenderItem.class));
		frames(100);
		assertShown(null);
	}

	@Test
	void aUnitGivenAwayGivesItsPlaceToTheHero() {
		final RenderUnit spirit = unit(LOCAL);
		final RenderUnit hero = stickWalks(unit(LOCAL));
		select(spirit);
		this.frame.units.owner[row(spirit)] = STRANGER;
		frames(10);
		assertShown(hero);
		// the player may look at it again
		select(spirit);
		frames(100);
		assertShown(spirit);
	}

	@Test
	void aScriptThatClearsTheSelectionOnceGetsTheHeroShown() {
		final RenderUnit hero = stickWalks(unit(LOCAL));
		select(hero);
		this.input.scriptClearSelection();
		frames(10);
		assertShown(hero);
		frames(200);
		this.input.scriptClearSelection();
		frames(10);
		assertShown(hero);
	}

	@Test
	void aScriptThatClearsTheSelectionEachSecondIsNotFought() {
		final RenderUnit hero = stickWalks(unit(LOCAL));
		select(hero);
		for (int second = 0; second < 30; second++) {
			this.input.scriptClearSelection();
			frames(20);
		}
		assertShown(null);
		assertEquals(Arrays.asList("[1][]", "[][1]", "[1][]"), this.told);
		// a new hero in the place of the one the script would not have shown
		final RenderUnit next = stickWalks(unit(LOCAL));
		frames(10);
		assertShown(next);
	}

	@Test
	void nothingIsSelectedWhileTheScriptHasTheInterfaceOrThePlayerMayNotSelect() {
		final RenderUnit hero = stickWalks(unit(LOCAL));
		final Runnable[][] states = {
				{ () -> this.cinematic.setVisible(true), () -> this.cinematic.setVisible(false) },
				{ () -> this.ui.userControlEnabled = false, () -> this.ui.userControlEnabled = true },
				{ () -> this.ui.userUIEnabled = false, () -> this.ui.userUIEnabled = true },
				{ () -> TestObjects.set(this.ui, "arenaHudOn", false), () -> TestObjects.set(this.ui, "arenaHudOn", true) },
				{ () -> TestObjects.set(this.ui.cinematics, "interfaceShown", false),
						() -> TestObjects.set(this.ui.cinematics, "interfaceShown", true) },
				{ () -> this.viewer.scriptUiState.setSelectionEnabled(false),
						() -> this.viewer.scriptUiState.setSelectionEnabled(true) },
				{ () -> this.ui.arena = false, () -> this.ui.arena = true } };
		for (int i = 0; i < states.length; i++) {
			states[i][0].run();
			this.ui.selectedUnit = null;
			this.ui.selectedUnits = new ArrayList<>();
			frames(100);
			assertNull(this.ui.selectedUnit, "state " + i);
			states[i][1].run();
			frames(10);
			assertSame(hero, this.ui.selectedUnit, "after state " + i);
		}
	}

	@Test
	void aHeroHiddenOrLoadedIsShownWhenItIsBack() {
		final RenderUnit hero = stickWalks(unit(LOCAL));
		select(hero);
		this.frame.units.flags[row(hero)] |= UnitFrameState.HIDDEN;
		this.ui.hiddenByScript(hero.getSimulationUnit());
		frames(100);
		assertShown(null);
		this.frame.units.flags[row(hero)] &= ~UnitFrameState.HIDDEN;
		frames(1);
		assertShown(hero);
	}

	@Test
	void theSecondHeroTakesThePlaceOfTheRemovedFirst() {
		final RenderUnit first = stickWalks(unit(LOCAL));
		final RenderUnit second = unit(LOCAL);
		select(first);
		remove(first);
		stickWalks(second);
		frames(10);
		assertShown(second);
	}

	/** Without the player's option a revived hero is not selected; a hero made new still is. */
	@Test
	void aRevivedHeroWaitsForThePlayerWithTheOptionOff() {
		this.ui.settings = ArenaSettings.DEFAULTS.with(ArenaSetting.RESELECT_HERO, 0);
		final RenderUnit hero = stickWalks(unit(LOCAL));
		this.uiFrame.arena.schemeHeroDead = true;
		this.frame.units.flags[row(hero)] |= UnitFrameState.DEAD;
		frames(100);
		this.uiFrame.arena.schemeHeroDead = false;
		this.frame.units.flags[row(hero)] &= ~UnitFrameState.DEAD;
		frames(100);
		assertShown(null);
		final RenderUnit next = stickWalks(unit(LOCAL));
		frames(10);
		assertShown(next);
	}

	@Test
	void waitingForAHeroLeavesNoGarbage() {
		final RenderUnit hero = stickWalks(unit(LOCAL));
		this.frame.units.flags[row(hero)] |= UnitFrameState.HIDDEN;
		frames(1);
		final Runnable waiting = () -> this.ui.selectLostArenaHero(FRAME);
		assertEquals(0, AllocatedBytes.perRun(waiting));
	}
}
