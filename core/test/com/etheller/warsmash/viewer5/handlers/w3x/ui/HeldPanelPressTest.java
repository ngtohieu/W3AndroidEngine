package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;

class HeldPanelPressTest {
	private final List<Object> clicked = new ArrayList<>();
	private final SimpleFrame menu = new SimpleFrame("menu", null);
	private final PanelSetGate gate = new PanelSetGate();
	private MeleeUI ui;
	private MeleeUIInput input;
	private CommandCardIcon item;
	private CommandCardIcon command;
	private MultiSelectionIcon passenger;
	private QueueIcon queued;

	@BeforeEach
	void console() {
		this.item = icon();
		this.command = icon();
		this.passenger = new MultiSelectionIcon("Passenger", null, null, 0) {
			@Override
			public void onClick(final int button) {
				HeldPanelPressTest.this.clicked.add(this);
			}

			@Override
			public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public String getSoundKey() {
				return null;
			}
		};
		this.queued = new QueueIcon("Queued", null, null, 0) {
			@Override
			public void onClick(final int button) {
				HeldPanelPressTest.this.clicked.add(this);
			}

			@Override
			public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public String getSoundKey() {
				return null;
			}
		};
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", threadedViewer());
		TestObjects.set(this.ui, "panelSetGate", this.gate);
		this.menu.setVisible(false);
		TestObjects.set(this.ui, "smashEscMenu", this.menu);
		TestObjects.set(this.ui, "inventoryIcons", new CommandCardIcon[][] { { null, this.item } });
		TestObjects.set(this.ui, "commandCard", new CommandCardIcon[][] { { this.command } });
		TestObjects.set(this.ui, "commands", new MeleeUICommands(this.ui));
		final MeleeUIInfoPanel panel = new MeleeUIInfoPanel(this.ui);
		((MultiSelectionIcon[]) TestObjects.get(panel, "cargoUnitFrames"))[0] = this.passenger;
		TestObjects.set(this.ui, "infoPanel", panel);
		this.input = TestObjects.allocate(MeleeUIInput.class);
		TestObjects.set(this.input, "ui", this.ui);
		// Nothing is selected, so the console is held while it shows unit 7.
		this.gate.update(7, 7, 7, 7, 0);
	}

	private CommandCardIcon icon() {
		return new CommandCardIcon("Icon", null, null) {
			@Override
			public void onClick(final int button) {
				HeldPanelPressTest.this.clicked.add(this);
			}

			@Override
			public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
			}

			@Override
			public String getSoundKey() {
				return null;
			}
		};
	}

	/** A viewer whose simulation runs on a thread of its own: only then is the old unit's console held. */
	private static War3MapViewer threadedViewer() {
		try {
			final Object thread = TestObjects.allocate(
					Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSimThread"));
			// Never started: a hold has nothing to wait for.
			final SimThread free = new SimThread(null);
			TestObjects.set(thread, "free", free);
			TestObjects.set(thread, "thread", free);
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "simThread", thread);
			return viewer;
		}
		catch (final ClassNotFoundException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private ClickableFrame[] icons() {
		return new ClickableFrame[] { this.item, this.command, this.passenger, this.queued };
	}

	@Test
	void thePressOnAnIconOfTheOldUnitIsLost() {
		for (final ClickableFrame icon : icons()) {
			this.input.press(icon);
			assertNull(this.ui.mouseDownUIFrame);
		}
	}

	@Test
	void theReleaseIsLostWhenTheSelectionChangedUnderThePress() {
		for (final ClickableFrame icon : icons()) {
			this.input.release(icon, icon, Input.Buttons.LEFT);
		}
		assertEquals(0, this.clicked.size());
	}

	/** A key is taken as the press on its button is: the old unit's button neither acts nor opens its menu. */
	@Test
	void theKeysOfTheOldUnitsButtonsAreLostToo() {
		final CommandCardIcon[][] card = new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH];
		for (final CommandCardIcon[] row : card) {
			Arrays.setAll(row, i -> icon());
		}
		card[0][1] = this.command;
		TestObjects.set(this.ui, "commandCard", card);
		TestObjects.set(this.ui, "commandCardGridHotkeys",
				new int[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
		TestObjects.set(this.ui, "inventoryWidth", 2);
		final AbilityDataUI abilities = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(abilities, "customKeys", TestObjects.allocate(CustomKeys.class));
		TestObjects.set(this.ui.war3MapViewer, "abilityDataUI", abilities);
		TestObjects.set(this.command, "hotkey", 'B');
		TestObjects.set(this.command, "menuButton", true);
		TestObjects.set(this.item, "orderId", 1);
		this.command.setVisible(true);
		this.item.setVisible(true);
		assertTrue(key("pressCommandCardKey", new Class<?>[] { char.class, int.class }, 'B', Input.Keys.B));
		assertTrue(key("pressInventorySlot", new Class<?>[] { int.class }, 1));
		TestObjects.set(this.command, "menuButton", false);
		TestObjects.set(this.command, "orderId", OrderIds.cancel);
		assertTrue(key("pressCancelOrderButton", new Class<?>[0]));
		assertEquals(0, this.clicked.size());
	}

	private boolean key(final String method, final Class<?>[] types, final Object... arguments) {
		return (Boolean) TestObjects.call(this.input, method, types, arguments);
	}

	@Test
	void theSelectedUnitsIconsTakeClicks() {
		this.gate.update(0, 0, 0, 0, 0);
		for (final ClickableFrame icon : icons()) {
			this.input.press(icon);
			assertSame(icon, this.ui.mouseDownUIFrame);
			this.input.release(icon, icon, Input.Buttons.LEFT);
		}
		assertEquals(4, this.clicked.size());
	}

	@Test
	void theQueueOfAnAllyTakesNoPress() {
		this.gate.update(0, 0, 0, 0, 0);
		this.queued.setPressable(false);
		this.input.press(this.queued);
		assertNull(this.ui.mouseDownUIFrame);
		this.input.release(this.queued, this.queued, Input.Buttons.LEFT);
		assertEquals(0, this.clicked.size());
	}

	@Test
	void nothingOfTheConsoleTakesAPressUnderTheGameMenu() {
		this.gate.update(0, 0, 0, 0, 0);
		this.menu.setVisible(true);
		for (final ClickableFrame icon : icons()) {
			this.input.press(icon);
			assertNull(this.ui.mouseDownUIFrame);
			this.input.release(icon, icon, Input.Buttons.LEFT);
		}
		assertEquals(0, this.clicked.size());
	}

	@Test
	void otherButtonsTakeClicksWhileTheOldUnitIsShown() {
		final ClickableFrame menu = (ClickableFrame) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ClickableFrame.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("onClick")) {
						this.clicked.add("menu");
					}
					return method.getName().equals("equals") ? (Object) (proxy == arguments[0]) : null;
				});
		this.input.press(menu);
		assertSame(menu, this.ui.mouseDownUIFrame);
		this.input.release(menu, menu, Input.Buttons.LEFT);
		assertEquals(1, this.clicked.size());
	}

	/** The Hero Arena console of a unit with one item, whose slot covers the pixels 0 to 100. */
	private HeroArenaHud arenaHud() {
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, arguments) -> method.getReturnType() == int.class ? (Object) 100 : null);
		TestObjects.set(this.ui, "uiViewport", new ExtendViewport(100, 100));
		TestObjects.set(this.ui, "inventoryWidth", 2);
		TestObjects.set(this.ui, "inventoryIcons", new CommandCardIcon[][] { { this.item, null } });
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<Integer>());
		TestObjects.set(this.ui, "selectedUnits", new ArrayList<>());
		TestObjects.set(this.item, "autoCastOrderId", 1);
		this.item.setVisible(true);
		final HeroArenaHud hud = new HeroArenaHud(this.ui);
		hud.hudLayout().dp = 1;
		hud.hudLayout().inventory[0][2] = 100;
		hud.hudLayout().inventory[0][3] = 100;
		final ArenaHudModel unit = new ArenaHudModel();
		unit.itemCapacity = 6;
		TestObjects.set(hud, "model", unit);
		TestObjects.set(hud, "builtUnit", 7);
		return hud;
	}

	@Test
	void aTapOnTheArenaConsoleIsLostToo() {
		final Graphics before = Gdx.graphics;
		try {
			final HeroArenaHud hud = arenaHud();
			assertTrue(hud.pointer(PointerEvent.Action.DOWN, 0, 50, 50, 0));
			assertTrue(hud.pointer(PointerEvent.Action.UP, 0, 50, 50, 0));
			assertEquals(0, this.clicked.size());
			this.gate.update(0, 0, 0, 0, 0);
			assertTrue(hud.pointer(PointerEvent.Action.DOWN, 0, 50, 50, 0));
			assertTrue(hud.pointer(PointerEvent.Action.UP, 0, 50, 50, 0));
			assertEquals(1, this.clicked.size());
		}
		finally {
			Gdx.graphics = before;
		}
	}

	@Test
	void aTapOnTheArenaConsoleIsLostWhenTheSelectionChangedUnderIt() {
		final Graphics before = Gdx.graphics;
		try {
			final HeroArenaHud hud = arenaHud();
			this.gate.update(0, 0, 0, 0, 0);
			assertTrue(hud.pointer(PointerEvent.Action.DOWN, 0, 50, 50, 0));
			this.gate.update(7, 7, 7, 7, 0);
			assertTrue(hud.pointer(PointerEvent.Action.UP, 0, 50, 50, 0));
			assertEquals(0, this.clicked.size());
		}
		finally {
			Gdx.graphics = before;
		}
	}

	@Test
	void anItemOfTheOldUnitIsNotLifted() {
		final Graphics before = Gdx.graphics;
		try {
			final HeroArenaHud hud = arenaHud();
			this.gate.update(0, 0, 0, 0, 0);
			assertTrue(hud.pointer(PointerEvent.Action.DOWN, 0, 5, 5, 0));
			this.gate.update(7, 7, 7, 7, 0);
			hud.pointer(PointerEvent.Action.MOVE, 0, 90, 90, 0);
			assertEquals(0, this.clicked.size());
			this.gate.update(0, 0, 0, 0, 0);
			hud.pointer(PointerEvent.Action.MOVE, 0, 95, 95, 0);
			assertEquals(1, this.clicked.size());
		}
		finally {
			Gdx.graphics = before;
		}
	}

	/** A press the reach of a finger moved onto a slider goes on from there when the finger moves. */
	@Test
	void aDragKeepsWhatThePressWasMovedBy() {
		final List<Float> dragged = new ArrayList<>();
		TestObjects.set(this.ui, "scoreScreen", TestObjects.allocate(MeleeScoreScreen.class));
		TestObjects.set(this.ui, "userControlEnabled", true);
		final Viewport viewport = new ExtendViewport(1, 1, null) {
			@Override
			public Vector2 unproject(final Vector2 point) {
				return point;
			}
		};
		TestObjects.set(this.ui, "uiViewport", viewport);
		TestObjects.set(this.ui, "mouseDownUIFrame", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ClickableFrame.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("mouseDragged")) {
						dragged.add((Float) arguments[2]);
						dragged.add((Float) arguments[3]);
					}
					return null;
				}));
		final TouchReach reach = new TouchReach();
		TestObjects.set(this.input, "touchReach", reach);
		reach.press(95, 50, 10, (x, y) -> x >= 100);
		this.input.touchDragged(96, 52, 0, 0);
		assertEquals("[101.0, 52.0]", dragged.toString());
	}

	/** On the score screen Back and Escape do what its button does, any other key nothing. */
	@Test
	void backLeavesTheScoreScreen() {
		final MeleeScoreScreen score = TestObjects.allocate(MeleeScoreScreen.class);
		TestObjects.set(this.ui, "scoreScreen", score);
		TestObjects.set(score, "frame", new SimpleFrame("score", null));
		final GlueTextButtonFrame ok = new GlueTextButtonFrame("ok", null);
		ok.setOnClick(() -> this.clicked.add("ok"));
		TestObjects.set(score, "okButton", ok);
		assertTrue(this.ui.keyDown(Input.Keys.F10));
		assertTrue(this.ui.keyDown(Input.Keys.SPACE));
		assertEquals(0, this.clicked.size());
		assertTrue(this.ui.keyDown(Input.Keys.BACK));
		assertTrue(this.ui.keyDown(Input.Keys.ESCAPE));
		assertEquals(2, this.clicked.size());
		ok.setEnabled(false);
		assertTrue(this.ui.keyDown(Input.Keys.BACK));
		assertEquals(2, this.clicked.size());
	}
}
