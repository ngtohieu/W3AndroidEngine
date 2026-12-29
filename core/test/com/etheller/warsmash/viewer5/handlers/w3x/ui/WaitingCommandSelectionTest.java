package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/** A command that waits for its target while the selection changes, with the game shown from the simulation's frames. */
class WaitingCommandSelectionTest {
	private static final int ORDER = 851983;
	private static final int LOCAL = 0;
	private static final int STRANGER = 1;

	private final SimFrame frame = new SimFrame();
	private final UiFrameState uiFrame = new UiFrameState();
	private final UiFrameSource source = new UiFrameSource(TestObjects.allocate(UiFrameWriter.class));
	private final Map<CUnit, RenderUnit> peers = new HashMap<>();
	private War3MapViewer viewer;
	private MeleeUI ui;
	private MeleeUIInput input;

	@BeforeEach
	void setUp() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances", new EnumSet[] { noAlliance(), noAlliance() });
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
		// frames come from the simulation; this one is of no selection yet
		this.source.present(this.uiFrame);

		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "localPlayer", players.get(LOCAL));
		TestObjects.set(this.ui, "renderThread", Thread.currentThread());
		TestObjects.set(this.ui, "selectionSilent", true);
		TestObjects.set(this.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> null));
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		TestObjects.set(this.ui, "timerDialogs", new ArrayList<>());
		TestObjects.set(this.ui, "simulationCalls", new java.util.concurrent.ConcurrentLinkedQueue<>());
		TestObjects.set(this.ui, "shownStepCalls", new java.util.ArrayDeque<>());
		TestObjects.set(this.ui, "selectedUnitFrames", new MultiSelectionIcon[12]);
		TestObjects.set(this.ui, "inventoryIcons", new CommandCardIcon[0][]);
		TestObjects.set(this.ui, "unitView", new UnitFrameView(this.viewer));
		TestObjects.set(this.ui, "groups", new MeleeUIControlGroups(this.ui));
		TestObjects.set(this.ui, "commands", new MeleeUICommands(this.ui));
		TestObjects.set(this.ui, "infoPanel", new MeleeUIInfoPanel(this.ui));
		this.input = new MeleeUIInput(this.ui);
		TestObjects.set(this.ui, "input", this.input);
		this.ui.selectedUnits = new ArrayList<>();
		// Nothing fills or empties the card here: a card emptied while the frame lags fails on its missing buttons.
		TestObjects.set(this.ui, "commandCard",
				new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
	}

	private static EnumSet<?> noAlliance() {
		return EnumSet.noneOf(CAllianceType.class);
	}

	private static CAbility attack() {
		return (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(), new Class<?>[] { CAbility.class },
				(proxy, method, arguments) -> {
					switch (method.getName()) {
					case "getAlias":
						return War3ID.fromString("Aatk");
					case "checkCanUse":
						((AbilityActivationReceiver) arguments[5]).useOk();
						return null;
					case "equals":
						return proxy == arguments[0];
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	private RenderUnit unit(final int owner) {
		final int row = this.frame.units.addRow();
		this.frame.units.handle[row] = row + 1;
		this.frame.units.owner[row] = owner;
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", row + 1);
		TestObjects.set(unit, "playerIndex", owner);
		TestObjects.set(unit, "abilities", new ArrayList<>(Arrays.asList(attack())));
		// a removed unit takes no listeners
		TestObjects.set(unit, "removedFromGame", true);
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		this.peers.put(unit, render);
		return render;
	}

	private void selected(final RenderUnit... units) {
		this.input.selectUnits(new ArrayList<>(Arrays.asList(units)));
		assertSame(units[0], this.ui.selectedUnit);
	}

	private void waitForTarget(final RenderUnit unit) {
		this.ui.activeCommandUnit = unit;
		this.ui.activeCommand = unit.getSimulationUnit().getAbilities().get(0);
		this.ui.activeCommandOrderId = ORDER;
	}

	private void assertWaitsFor(final RenderUnit unit) {
		assertSame(unit, this.ui.activeCommandUnit);
		assertSame(unit.getSimulationUnit().getAbilities().get(0), this.ui.activeCommand);
		assertEquals(ORDER, this.ui.activeCommandOrderId);
	}

	private void assertAimEnded() {
		assertNull(this.ui.activeCommandUnit);
		assertNull(this.ui.activeCommand);
		assertEquals(-1, this.ui.activeCommandOrderId);
	}

	private void leaves(final int index, final int flag, final String told) {
		final RenderUnit unit = this.ui.selectedUnits.get(index);
		this.frame.units.flags[unit.getSimulationUnit().getHandleId() - 1] |= flag;
		final List<?> listeners = (List<?>) TestObjects.get(this.input, "multiSelectUnitStateListeners");
		TestObjects.call(listeners.get(index), told, new Class<?>[0]);
		// a hidden unit is told between two steps
		this.ui.runSimulationCalls();
	}

	@Test
	void aDyingUnitThatIsNotShownHandsTheCommandOver() {
		final RenderUnit shown = unit(LOCAL);
		final RenderUnit giver = unit(LOCAL);
		selected(shown, giver, unit(LOCAL));
		waitForTarget(giver);
		leaves(1, UnitFrameState.DEAD, "lifeChanged");
		assertEquals(2, this.ui.selectedUnits.size());
		assertWaitsFor(shown);
	}

	@Test
	void aUnitThatHidesHandsTheCommandOver() {
		final RenderUnit shown = unit(LOCAL);
		final RenderUnit giver = unit(LOCAL);
		selected(shown, giver);
		waitForTarget(giver);
		leaves(1, UnitFrameState.HIDDEN, "hideStateChanged");
		assertEquals(Arrays.asList(shown), this.ui.selectedUnits);
		assertWaitsFor(shown);
	}

	@Test
	void theAimEndsWhenNobodyElseCanGiveTheCommandOfADyingUnit() {
		final RenderUnit shown = unit(LOCAL);
		final RenderUnit giver = unit(LOCAL);
		TestObjects.set(shown.getSimulationUnit(), "abilities", new ArrayList<>());
		selected(shown, giver);
		waitForTarget(giver);
		leaves(1, UnitFrameState.DEAD, "lifeChanged");
		assertAimEnded();
	}

	@Test
	void theDeathOfAnotherUnitLeavesTheCommandWithItsUnit() {
		final RenderUnit giver = unit(LOCAL);
		selected(unit(LOCAL), giver, unit(LOCAL));
		waitForTarget(giver);
		leaves(2, UnitFrameState.DEAD, "lifeChanged");
		assertWaitsFor(giver);
	}

	@Test
	void aScriptThatClearsTheSelectionAndSelectsTheSameUnitAgainLeavesTheAim() {
		final RenderUnit unit = unit(LOCAL);
		selected(unit);
		waitForTarget(unit);
		this.input.scriptClearSelection();
		this.input.scriptSelectUnit(unit.getSimulationUnit(), true);
		this.input.flushScriptSelection();
		assertWaitsFor(unit);
	}

	@Test
	void theCommandDoesNotGoToAUnitThePlayerDoesNotControl() {
		final RenderUnit giver = unit(LOCAL);
		final RenderUnit stranger = unit(STRANGER);
		final RenderUnit own = unit(LOCAL);
		selected(giver);
		waitForTarget(giver);
		this.input.selectUnits(new ArrayList<>(Arrays.asList(stranger, own)));
		assertWaitsFor(own);
		this.input.selectUnits(new ArrayList<>(Arrays.asList(stranger)));
		assertAimEnded();
	}

	@Test
	void theCardWaitsForTheFrameOfTheNewSelection() {
		final RenderUnit giver = unit(LOCAL);
		final RenderUnit next = unit(LOCAL);
		selected(giver);
		this.uiFrame.activeUnit = giver.getSimulationUnit().getHandleId();
		this.uiFrame.active.unitHandle = this.uiFrame.activeUnit;
		this.source.present(this.uiFrame);
		waitForTarget(giver);
		final int asked = (Integer) TestObjects.get(this.source, "inputVersion");
		// the frame at hand still shows the old unit; emptying its card would fail on the missing buttons
		this.input.selectUnits(new ArrayList<>(Arrays.asList(next)));
		assertWaitsFor(next);
		this.ui.commands.frameState(false);
		assertTrue((Integer) TestObjects.get(this.source, "inputVersion") > asked);
		assertTrue((Boolean) TestObjects.get(this.source.writer(), "targeting"));
		// the frame of the new unit is not the one the panel shows, so the panel and the card are made anew with it
		assertNotEquals(next.getSimulationUnit().getHandleId(),
				TestObjects.get(this.ui.infoPanel, "shownActiveUnit"));
	}

	private RenderUnit unit(final String typeId, final int priority, final boolean hero) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", War3ID.fromString(typeId));
		TestObjects.set(type, "priority", priority);
		TestObjects.set(type, "hero", hero);
		final RenderUnit unit = unit(LOCAL);
		TestObjects.set(unit.getSimulationUnit(), "unitType", type);
		this.frame.units.typeId[this.frame.units.count - 1] = type.getTypeId().getValue();
		return unit;
	}

	private RenderUnit another(final RenderUnit of) {
		final RenderUnit unit = unit(LOCAL);
		final CUnitType type = of.getSimulationUnit().getUnitType();
		TestObjects.set(unit.getSimulationUnit(), "unitType", type);
		this.frame.units.typeId[this.frame.units.count - 1] = type.getTypeId().getValue();
		return unit;
	}

	@Test
	void unitsAScriptSelectsStandByTypeAndPriorityAndItsEventsKeepTheirOrder() {
		final List<Integer> told = new ArrayList<>();
		TestObjects.set(this.viewer.simulation, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID rawcode) {
				return WaitingCommandSelectionTest.this.peers.keySet().stream().map(CUnit::getUnitType)
						.filter(type -> (type != null) && type.getTypeId().equals(rawcode)).findFirst().get();
			}
		});
		TestObjects.set(this.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("selectUnits") && (((int[]) args[1]).length > 0)) {
						told.add(((int[]) args[1])[0]);
					}
					return null;
				}));
		final RenderUnit archer = unit("earc", 3, false);
		final RenderUnit dryad = unit("edry", 8, false);
		final RenderUnit secondArcher = another(archer);
		final RenderUnit huntress = unit("esen", 5, false);
		final RenderUnit hero = unit("Emoo", 1, true);
		final RenderUnit secondDryad = another(dryad);
		final List<Integer> handles = new ArrayList<>();
		for (final RenderUnit unit : Arrays.asList(archer, dryad, secondArcher, huntress, hero, secondDryad)) {
			this.input.scriptSelectUnit(unit.getSimulationUnit(), true);
			handles.add(unit.getSimulationUnit().getHandleId());
		}
		this.input.flushScriptSelection();
		assertEquals(Arrays.asList(hero, dryad, secondDryad, huntress, archer, secondArcher), this.ui.selectedUnits);
		assertSame(archer, this.ui.selectedUnit, "the type selected first is active");
		assertEquals(handles, told);

		// Tab goes on in the panel's order, from the last place to the first.
		TestObjects.call(this.input, "advanceSelectedSubGroup", new Class<?>[0]);
		assertSame(hero, this.ui.selectedUnit);
		TestObjects.call(this.input, "advanceSelectedSubGroup", new Class<?>[0]);
		assertSame(dryad, this.ui.selectedUnit);
		// one more or one less leaves the active type
		this.input.scriptSelectUnit(huntress.getSimulationUnit(), false);
		this.input.flushScriptSelection();
		assertSame(dryad, this.ui.selectedUnit);
		this.input.scriptClearSelection();
		this.input.scriptSelectUnit(huntress.getSimulationUnit(), true);
		this.input.scriptSelectUnit(hero.getSimulationUnit(), true);
		this.input.flushScriptSelection();
		assertEquals(Arrays.asList(hero, huntress), this.ui.selectedUnits);
		assertSame(huntress, this.ui.selectedUnit);
	}
}
