package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.DestructableRows;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

/**
 * What the end of a touch leaves behind: whatever lies where the finger lifts, the game has done what the same press of
 * a mouse does, and nothing of the finger stays.
 */
class GestureEndTest {
	private static final int LOCAL = 0;
	private static final int ENEMY = 1;
	private static final int SPOTS = 5;
	/** Long enough for the box of the layouts whose finger moves the camera, too short for a long press. */
	private static final int REST = 300;

	@TempDir
	Path saves;

	/** A fighter of the player, one of the enemy, a building, an item and a tree in a row over the console. */
	static final class World implements AutoCloseable {
		final GameFingers fingers;
		final MeleeUI ui;
		final InterfaceStage.Viewer viewer;
		final SimFrame frame = new SimFrame();
		final Map<String, RenderWidget> things = new LinkedHashMap<>();
		final Map<RenderWidget, String> names = new HashMap<>();
		final TouchLayout layout;

		World(final Path saves, final HudStage.Data data, final TouchLayout layout) throws IOException {
			final HudStage hud = new HudStage(1920, 1080, 100, data, layout == TouchLayout.HERO_ARENA, 3, WindowFrames.all(0.4f));
			this.fingers = new GameFingers(new GameWindows(hud, 4, saves), layout);
			this.ui = this.fingers.ui;
			this.layout = layout;
			this.viewer = (InterfaceStage.Viewer) hud.stage.viewer;
			game();
			put("own", unit(LOCAL, 0), 0);
			put("enemy", unit(ENEMY, 0), 1);
			put("building", unit(LOCAL, UnitFrameState.BUILDING), 2);
			final RenderItem item = TestObjects.allocate(RenderItem.class);
			final CItem simulationItem = TestObjects.allocate(CItem.class);
			TestObjects.set(simulationItem, "life", 1f);
			TestObjects.set(simulationItem, "nameOverride", "Item");
			TestObjects.set(simulationItem, "descriptionOverride", "An item.");
			TestObjects.set(item, "simulationItem", simulationItem);
			peers("itemToRenderPeer").put(simulationItem, item);
			put("item", item, 3);
			final RenderDestructable tree = TestObjects.allocate(RenderDestructable.class);
			final CDestructable simulationTree = TestObjects.allocate(CDestructable.class);
			TestObjects.set(simulationTree, "handleId", 900);
			final CDestructableType treeType = TestObjects.allocate(CDestructableType.class);
			TestObjects.set(treeType, "targetedAs", EnumSet.noneOf(CTargetType.class));
			TestObjects.set(simulationTree, "destType", treeType);
			TestObjects.set(simulationTree.getDestType(), "name", "Tree");
			TestObjects.set(simulationTree.getDestType(), "targetedAs", EnumSet.of(CTargetType.TREE));
			TestObjects.set(simulationTree, "life", 1f);
			this.frame.trees = new DestructableRows().write(Collections.singletonList(simulationTree),
					new CDestructableChanges());
			TestObjects.set(tree, "simulationDestructable", simulationTree);
			peers("destructableToRenderPeer").put(simulationTree, tree);
			put("tree", tree, 4);
			this.fingers.afterInput = this::previewBox;
			if (layout == TouchLayout.HERO_ARENA) {
				// its console stands in place of the usual one
				TestObjects.call(this.ui, "replaceConsole", new Class<?>[] { boolean.class }, true);
			}
		}

		private void game() {
			final CSimulation game = this.viewer.simulation;
			final List<CPlayer> players = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				final CPlayer player = TestObjects.allocate(CPlayer.class);
				TestObjects.set(player, "id", i);
				TestObjects.set(player, "heroes", new ArrayList<>());
				TestObjects.set(player, "alliances", new EnumSet[] { EnumSet.noneOf(CAllianceType.class),
						EnumSet.noneOf(CAllianceType.class) });
				players.add(player);
			}
			TestObjects.set(game, "players", players);
			TestObjects.set(this.ui, "localPlayer", players.get(LOCAL));
			for (final String peers : new String[] { "unitToRenderPeer", "itemToRenderPeer", "destructableToRenderPeer" }) {
				TestObjects.set(this.viewer, peers, new HashMap<>());
			}
			final UiFrameSource source = new UiFrameSource(TestObjects.allocate(UiFrameWriter.class));
			TestObjects.set(source.writer(), "panelWriter", TestObjects.allocate(PlayerPanelWriter.class));
			source.present(new UiFrameState());
			TestObjects.set(this.viewer, "uiFrameSource", source);
			TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
			TestObjects.set(this.viewer, "presentation", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> this.frame));
			TestObjects.set(this.viewer, "canvas", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CanvasProvider.class },
					(proxy, method, args) -> method.getName().equals("getHeight") ? (Object) (float) Gdx.graphics.getHeight()
							: (Object) (float) Gdx.graphics.getWidth()));
			final WorldScene scene = TestObjects.allocate(WorldScene.class);
			TestObjects.set(scene, "camera", TestObjects.allocate(Flat.class));
			TestObjects.set(this.viewer, "worldScene", scene);
			TestObjects.set(this.ui, "unitView", new UnitFrameView(this.viewer));
			TestObjects.set(this.ui, "selectionSilent", true);
			TestObjects.set(this.ui, "renderThread", Thread.currentThread());
			infoPanel();
			TestObjects.set(this.ui, "inventoryWidth", 2);
			TestObjects.set(this.ui, "queueIconFrames", new QueueIcon[0]);
			TestObjects.set(this.ui, "selectedUnitFrames", new MultiSelectionIcon[0]);
			TestObjects.set(this.ui, "selectedUnitHighlightBackdrop", new UIFrame[0]);
			// it keeps the face it has
			TestObjects.set(this.ui, "portrait", TestObjects.allocate(MeleeUIInfoPanel.Portrait.class));
			this.ui.portrait.faceLockTime = Long.MAX_VALUE;
			TestObjects.set(this.ui, "rallyPointInstance", TestObjects.allocate(Flag.class));
			final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
			TestObjects.set(pictures, "rawcodeToItemUI", new HashMap<>());
			TestObjects.set(this.viewer, "abilityDataUI", pictures);
		}

		/** The frames of the info panel, which show what is selected and take no press here. */
		private void infoPanel() {
			for (final Field field : MeleeUI.class.getDeclaredFields()) {
				final Class<?> type = field.getType();
				if (Modifier.isStatic(field.getModifiers()) || type.isPrimitive()
						|| (TestObjects.get(this.ui, field.getName()) != null)) {
					continue;
				}
				if (type == StringFrame.class) {
					TestObjects.set(this.ui, field.getName(), this.ui.rootFrame.createStringFrame(field.getName(),
							this.ui.rootFrame, Color.WHITE, TextJustify.LEFT, TextJustify.MIDDLE, 0.01f));
				}
				else if (List.class == type) {
					TestObjects.set(this.ui, field.getName(), new ArrayList<>());
				}
				else if (UIFrame.class.isAssignableFrom(type) && !type.isInterface()
						&& !Modifier.isAbstract(type.getModifiers())) {
					TestObjects.set(this.ui, field.getName(), TestObjects.allocate(type));
				}
				else if (UIFrame.class == type) {
					TestObjects.set(this.ui, field.getName(), TestObjects.allocate(SimpleFrame.class));
				}
			}
		}

		@SuppressWarnings("unchecked")
		private Map<Object, Object> peers(final String field) {
			return (Map<Object, Object>) TestObjects.get(this.viewer, field);
		}

		private RenderUnit unit(final int owner, final int flags) {
			final int row = this.frame.units.addRow();
			this.frame.units.handle[row] = row + 1;
			this.frame.units.owner[row] = owner;
			this.frame.units.flags[row] = flags | UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.SELECTABLE;
			final CUnit unit = TestObjects.allocate(CUnit.class);
			TestObjects.set(unit, "handleId", row + 1);
			TestObjects.set(unit, "playerIndex", owner);
			TestObjects.set(unit, "abilities", new ArrayList<>(Arrays.asList(command())));
			TestObjects.set(unit, "removedFromGame", true);
			final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(shown, "simulationUnit", unit);
			TestObjects.set(shown, "location", new float[3]);
			final UnitSoundset silent = TestObjects.allocate(UnitSoundset.class);
			for (final String line : new String[] { "what", "pissed", "yes", "yesAttack" }) {
				TestObjects.set(silent, line, new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			}
			shown.soundset = silent;
			peers("unitToRenderPeer").put(unit, shown);
			return shown;
		}

		private void put(final String name, final RenderWidget thing, final int spot) {
			this.things.put(name, thing);
			this.names.put(thing, name);
			final float[] at = spot(spot);
			this.viewer.things.put(thing, new Vector2(at[0], Gdx.graphics.getHeight() - at[1]));
		}

		/** The things stand side by side, well above the console. */
		float[] spot(final float index) {
			return this.fingers.point(this.fingers.windows.hud.screen(), 0.2f + (index * 0.12f), 0.62f);
		}

		/** What MeleeUI.update does with a box being drawn; the rest of it draws. */
		@SuppressWarnings("unchecked")
		private void previewBox() {
			if ((this.ui.mouseOverUnit != null) || (this.ui.draggingMouseButton != 0)) {
				return;
			}
			final Vector3 from = this.ui.lastMouseDragStart;
			final Vector3 to = this.ui.lastMouseClickLocation;
			final Set<RenderUnit> inBox = (Set<RenderUnit>) TestObjects.get(this.ui, "dragSelectPreviewUnits");
			inBox.clear();
			this.viewer.enumPresentedUnitsInRect(new Rectangle(Math.min(from.x, to.x), Math.min(from.y, to.y),
					Math.abs(to.x - from.x), Math.abs(to.y - from.y)), inBox::add);
		}

		void select(final String name) {
			final RenderUnit unit = (RenderUnit) this.things.get(name);
			this.ui.selectedUnits = new ArrayList<>(Arrays.asList(unit));
			this.ui.selectedUnit = unit;
			this.viewer.chosen = new ArrayList<>(Arrays.asList(unit));
		}

		void aim() {
			this.ui.activeCommandUnit = (RenderUnit) this.things.get("own");
			this.ui.activeCommand = this.ui.activeCommandUnit.getSimulationUnit().getAbilities().get(0);
			this.ui.activeCommandOrderId = 1;
		}

		/** A building waits for its place. */
		void build() {
			aim();
			TestObjects.set(this.ui, "cursorModelInstance", TestObjects.allocate(Flag.class));
		}

		/** The fighter has an item in its first slot, which a right click there picks up and one on a slot moves. */
		void giveItem() {
			select("own");
			final UnitDetailsModel shown = this.viewer.uiFrameSource().current().active;
			shown.unitHandle = this.ui.selectedUnit.getSimulationUnit().getHandleId();
			shown.inventoryShown = true;
			shown.inventoryCapacity = MeleeUI.INVENTORY_HEIGHT * this.ui.inventoryWidth;
			shown.itemTypeIds[0] = 1;
			final CItem item = TestObjects.allocate(CItem.class);
			for (int row = 0; row < this.ui.inventoryIcons.length; row++) {
				for (int column = 0; column < this.ui.inventoryIcons[row].length; column++) {
					final int slot = (row * this.ui.inventoryIcons[row].length) + column;
					TestObjects.set(this.ui.inventoryIcons[row][column], "commandCardCommandListener",
							Proxy.newProxyInstance(getClass().getClassLoader(),
									new Class<?>[] { CommandCardCommandListener.class }, (proxy, method, arguments) -> {
										if (this.ui.draggingItem != null) {
											this.fingers.cards.add("item to slot " + slot);
											this.ui.commands.cancelCarriedItem();
										}
										else if (slot == 0) {
											aim();
											this.ui.draggingItem = item;
										}
										return null;
									}));
				}
			}
		}

		/** The thing under the pointer, by its circle and by what the bar, the cursor and the text over it go by. */
		String hover() {
			final RenderWidget over = this.ui.mouseOverUnit;
			assertEquals(over == null ? Collections.emptyList() : Arrays.asList(over), this.viewer.lit);
			return over == null ? "nothing" : this.names.get(over);
		}

		/** What the player sees of the game after the gesture. */
		String state() {
			final List<String> chosen = new ArrayList<>();
			for (final RenderWidget thing : this.viewer.chosen) {
				chosen.add(this.names.get(thing));
			}
			Collections.sort(chosen);
			return "selected " + chosen + ", answered " + this.fingers.answered() + " " + this.fingers.cards
					+ (this.ui.activeCommand != null ? ", aims" : "") + (this.ui.draggingItem != null ? ", carries" : "")
					+ (this.fingers.atRest() ? "" : ", held");
		}

		@Override
		public void close() {
			this.fingers.close();
		}
	}

	/** The flag of a rally point, without its model. */
	private static final class Flag extends MdxComplexInstance {
		private Flag() {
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

	/** A world point is the pixel it is seen at. */
	private static final class Flat extends Camera {
		@Override
		public Vector2 worldToScreen(final Vector2 out, final Vector3 v) {
			return out.set(v.x, Gdx.graphics.getHeight() - v.y);
		}
	}

	/** An ability that takes every target it is asked for. */
	private static CAbility command() {
		return (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(), new Class<?>[] { CAbility.class },
				(proxy, method, arguments) -> {
					switch (method.getName()) {
					case "getAlias":
						return War3ID.fromString("Aatk");
					case "getHandleId":
						return 77;
					case "checkCanUse":
						((AbilityActivationReceiver) arguments[5]).useOk();
						return null;
					case "checkCanTarget":
						target((AbilityTargetCheckReceiver<?>) arguments[6], arguments[5]);
						return null;
					case "equals":
						return proxy == arguments[0];
					case "hashCode":
						return 1;
					default:
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}
				});
	}

	@SuppressWarnings("unchecked")
	private static <T> void target(final AbilityTargetCheckReceiver<T> receiver, final Object target) {
		receiver.targetOk((T) target);
	}

	private interface Gesture {
		void with(World world, float[] end);
	}

	/** Where a finger can lift: on each thing of the world, on open ground and on each part of the interface. */
	private Map<String, float[]> ends(final World world) {
		final Map<String, float[]> ends = new LinkedHashMap<>();
		int spot = 0;
		for (final String name : world.things.keySet()) {
			// on its near edge, so that a box from above ends with the thing in it
			final float[] at = world.spot(spot++);
			ends.put(name, new float[] { at[0] + 8, at[1] + 8 });
		}
		ends.put("ground", world.spot(SPOTS));
		for (final HudStage.Part part : world.fingers.windows.hud.parts()) {
			if (part.touchable && !part.name.startsWith("group") && !part.name.equals("shift")) {
				ends.put(part.name, world.fingers.middle(part.at));
			}
		}
		return ends;
	}

	/** Compares a finger with a mouse at every end. */
	private void sameAsTheMouse(final TouchLayout[] layouts, final Gesture before, final Gesture finger,
			final Gesture mouse) throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final TouchLayout layout : layouts) {
				final Set<String> ends;
				try (World world = new World(this.saves, data, layout)) {
					ends = ends(world).keySet();
				}
				for (final String end : ends) {
					final String what = end + ", " + data + ", " + layout;
					final String byMouse;
					try (World world = new World(this.saves, data, layout)) {
						final float[] at = ends(world).get(end);
						before.with(world, at);
						mouse.with(world, at);
						byMouse = world.state();
					}
					try (World world = new World(this.saves, data, layout)) {
						final float[] at = ends(world).get(end);
						before.with(world, at);
						finger.with(world, at);
						world.fingers.pass(600);
						final String byFinger = world.state();
						if (!byFinger.equals(byMouse)) {
							faults.add(what + ": finger " + byFinger + ", mouse " + byMouse);
						}
						if (world.ui.mouseOverUIFrame != null) {
							faults.add(what + ": the finger still hovers over " + world.ui.mouseOverUIFrame.getName());
						}
						if (world.ui.tooltipFrame.isVisible()) {
							faults.add(what + ": the tip stays");
						}
						if (!world.hover().equals("nothing")) {
							faults.add(what + ": the finger still hovers over " + world.hover());
						}
					}
				}
			}
		}
		none(faults);
	}

	private static float[] corner(final World world) {
		final float[] at = world.spot(-0.6f);
		return new float[] { at[0], at[1] - 150 };
	}

	private static final Gesture NOTHING = (world, end) -> {
	};

	@Test
	void aBoxIsReleasedOverAnything() throws IOException {
		sameAsTheMouse(ALL_LAYOUTS, NOTHING,
				(world, end) -> {
					final float[] from = corner(world);
					world.fingers.down(0, from);
					world.fingers.pass(world.layout.oneFingerCamera() ? REST : 0);
					world.fingers.glide(0, from, end);
					world.fingers.up(0, end);
				}, (world, end) -> {
					final float[] from = corner(world);
					world.fingers.mouse(from, 0);
					world.fingers.mouse(from, 1);
					world.fingers.mouse(end, 1);
					world.fingers.mouse(end, 0);
				});
	}

	private static final TouchLayout[] LAYOUTS = { TouchLayout.CLASSIC, TouchLayout.DOUBLE_TAP, TouchLayout.SMART };
	private static final TouchLayout[] ALL_LAYOUTS = TouchLayout.values();

	/** From the middle of a part of the interface to anywhere. */
	private void pressedOn(final String part, final boolean aimed) throws IOException {
		final Gesture before = aimed ? (world, end) -> {
			world.select("own");
			world.aim();
		} : NOTHING;
		sameAsTheMouse(LAYOUTS, before, (world, end) -> {
			final float[] from = ends(world).get(part);
			world.fingers.down(0, from);
			world.fingers.glide(0, from, end);
			world.fingers.up(0, end);
		}, (world, end) -> {
			final float[] from = ends(world).get(part);
			world.fingers.mouse(from, 0);
			world.fingers.mouse(from, 1);
			world.fingers.mouse(end, 1);
			world.fingers.mouse(end, 0);
		});
	}

	@Test
	void aButtonIsLeftWithThePressOnIt() throws IOException {
		pressedOn("command 00", false);
	}

	@Test
	void theMinimapIsLeftWithThePressOnIt() throws IOException {
		pressedOn("minimap", false);
	}

	private static final Gesture AIMING = (world, end) -> {
		world.select("own");
		world.aim();
	};

	@Test
	void anAimIsReleasedOverAnything() throws IOException {
		sameAsTheMouse(ALL_LAYOUTS, AIMING, (world, end) -> {
			final float[] from = corner(world);
			world.fingers.down(0, from);
			world.fingers.glide(0, from, end);
			world.fingers.up(0, end);
		}, (world, end) -> {
			world.fingers.mouse(end, 0);
			world.fingers.mouse(end, 1);
			world.fingers.mouse(end, 0);
		});
	}

	@Test
	void aTapSelectsAndPressesAsAClickDoes() throws IOException {
		sameAsTheMouse(LAYOUTS, NOTHING, (world, end) -> {
			world.fingers.down(0, end);
			world.fingers.up(0, end);
		}, (world, end) -> {
			world.fingers.mouse(end, 0);
			world.fingers.mouse(end, 1);
			world.fingers.mouse(end, 0);
		});
	}

	@Test
	void aTapAimsAsAClickDoes() throws IOException {
		sameAsTheMouse(LAYOUTS, AIMING, (world, end) -> {
			world.fingers.down(0, end);
			world.fingers.up(0, end);
		}, (world, end) -> {
			world.fingers.mouse(end, 0);
			world.fingers.mouse(end, 1);
			world.fingers.mouse(end, 0);
		});
	}

	/** On the interface, the minimap too, it gives no order. */
	@Test
	void aLongPressOrdersAsARightClickDoes() throws IOException {
		sameAsTheMouse(new TouchLayout[] { TouchLayout.CLASSIC }, (world, end) -> world.select("own"), (world, end) -> {
			world.fingers.down(0, end);
			world.fingers.pass(900);
			world.fingers.up(0, end);
		}, (world, end) -> {
			if (world.ui.isOverInterface(Math.round(end[0]), Math.round(end[1]))) {
				return;
			}
			world.fingers.mouse(end, 0);
			world.fingers.mouse(end, 2);
			world.fingers.mouse(end, 0);
		});
	}

	/** The call that takes the finger away undoes the press wherever it is. */
	@Test
	void aCancelledDragDoesNothing() throws IOException {
		for (final String from : new String[] { "box", "command 00", "minimap" }) {
			sameAsTheMouse(from.equals("box") ? ALL_LAYOUTS : LAYOUTS, NOTHING, (world, end) -> {
				final float[] start = from.equals("box") ? corner(world) : ends(world).get(from);
				world.fingers.down(0, start);
				world.fingers.pass(from.equals("box") && world.layout.oneFingerCamera() ? REST : 0);
				world.fingers.glide(0, start, end);
				world.fingers.cancel(0);
				world.fingers.answered();
			}, (world, end) -> {
			});
		}
	}

	private static final Gesture ITEM = (world, end) -> world.giveItem();

	@Test
	void anItemIsReleasedInTheWorldAndOnTheInterface() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int inWorld = 0;
		int toSlots = 0;
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final TouchLayout layout : LAYOUTS) {
				final Set<String> ends;
				try (World world = new World(this.saves, data, layout)) {
					ends = ends(world).keySet();
				}
				for (final String end : ends) {
					final String what = end + ", " + data + ", " + layout + ": ";
					final String byFinger;
					final boolean interfacePart;
					try (World world = new World(this.saves, data, layout)) {
						final float[] at = ends(world).get(end);
						final float[] slot = ends(world).get("item 00");
						ITEM.with(world, at);
						interfacePart = world.ui.isOverInterface(Math.round(at[0]), Math.round(at[1]));
						world.fingers.down(0, slot);
						world.fingers.glide(0, slot, corner(world));
						world.fingers.glide(0, corner(world), at);
						if (world.ui.draggingItem == null) {
							faults.add(what + "not picked up");
						}
						world.fingers.up(0, at);
						if ((world.ui.mouseOverUIFrame != null) || world.ui.tooltipFrame.isVisible()
								|| !world.hover().equals("nothing")) {
							faults.add(what + "the finger still hovers");
						}
						byFinger = world.state();
					}
					try (World world = new World(this.saves, data, layout)) {
						final float[] at = ends(world).get(end);
						final float[] slot = ends(world).get("item 00");
						ITEM.with(world, at);
						// on the interface the finger puts back what it holds, for it cannot go on carrying
						final boolean toSlot = end.startsWith("item ") && !end.equals("item 00");
						world.fingers.mouse(slot, 0);
						world.fingers.mouse(slot, 2);
						world.fingers.mouse(slot, 0);
						if (!interfacePart || toSlot) {
							final int button = toSlot ? 2 : 1;
							world.fingers.mouse(at, 0);
							world.fingers.mouse(at, button);
							world.fingers.mouse(at, 0);
							inWorld += interfacePart ? 0 : 1;
							toSlots += toSlot ? 1 : 0;
						}
						else {
							world.ui.cancelCarriedItem();
						}
						if (!byFinger.equals(world.state())) {
							faults.add(what + "finger " + byFinger + ", mouse " + world.state());
						}
					}
				}
			}
		}
		none(faults);
		assertTrue((inWorld > 0) && (toSlots > 0), inWorld + " and " + toSlots);
	}

	/** Released on the interface the ghost of a building goes back to its place; behind the console it would be lost. */
	@Test
	void aBuildingIsReleasedOverAnything() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int kept = 0;
		int moved = 0;
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final TouchLayout layout : LAYOUTS) {
				final Set<String> ends;
				try (World world = new World(this.saves, data, layout)) {
					ends = ends(world).keySet();
				}
				for (final String end : ends) {
					final String what = end + ", " + data + ", " + layout + ": ";
					try (World world = new World(this.saves, data, layout)) {
						final float[] at = ends(world).get(end);
						final float[] from = corner(world);
						world.select("own");
						world.build();
						world.fingers.down(0, from);
						world.fingers.up(0, from);
						world.fingers.pass(600);
						final int x = VirtualCursor.getX();
						final int y = VirtualCursor.getY();
						world.fingers.down(0, from);
						world.fingers.glide(0, from, at);
						final int ghostX = VirtualCursor.getX();
						final int ghostY = VirtualCursor.getY();
						final boolean onInterface = world.ui.isOverInterface(ghostX, ghostY);
						world.fingers.up(0, at);
						world.fingers.pass(600);
						final int wantedX = onInterface ? x : ghostX;
						final int wantedY = onInterface ? y : ghostY;
						kept += onInterface ? 1 : 0;
						moved += onInterface ? 0 : 1;
						if ((Math.abs(VirtualCursor.getX() - wantedX) > 1) || (Math.abs(VirtualCursor.getY() - wantedY) > 1)) {
							faults.add(what + "ghost at " + VirtualCursor.getX() + "," + VirtualCursor.getY() + " instead of "
									+ wantedX + "," + wantedY);
						}
						if (!world.ui.isPlacingBuilding() || !world.fingers.cards.isEmpty()
								|| world.fingers.answered().toString().contains("issue")) {
							faults.add(what + "something was ordered or called off");
						}
						if ((world.ui.mouseOverUIFrame != null) || world.ui.tooltipFrame.isVisible()
								|| !world.hover().equals("nothing")) {
							faults.add(what + "the finger still hovers");
						}
					}
				}
			}
		}
		none(faults);
		assertTrue((kept > 0) && (moved > 0), kept + " and " + moved);
	}

	/** The world has no unit types, by which a second click on an own unit takes all of its kind. */
	private static void clickAnew(final World world) {
		TestObjects.set(TestObjects.get(world.ui, "input"), "lastClickUnit", null);
	}

	private static void tap(final World world, final float[] at) {
		world.fingers.down(0, at);
		world.fingers.up(0, at);
	}

	private static final String[] THINGS = { "own", "enemy", "building", "item", "tree" };

	/** What the pointer finds there: a tree cannot be selected and is not hovered over, only ordered to. */
	private static String seen(final String thing) {
		return thing.equals("tree") ? "nothing" : thing;
	}

	/** The finger is over a thing for as long as it is down, and over nothing at once when it lifts. */
	@Test
	void aFingerHoversOnlyWhileItIsDown() throws IOException {
		for (final TouchLayout layout : ALL_LAYOUTS) {
			for (final String thing : THINGS) {
				final String what = thing + ", " + layout;
				// with nothing selected it selects, with a fighter it orders, and with a command it gives the target
				for (final Gesture before : Arrays.asList(NOTHING, (world, end) -> world.select("own"), AIMING)) {
					try (World world = new World(this.saves, HudStage.Data.WIDE, layout)) {
						final float[] at = ends(world).get(thing);
						before.with(world, at);
						world.fingers.down(0, at);
						assertEquals(seen(thing), world.hover(), what);
						world.fingers.up(0, at);
						assertEquals("nothing", world.hover(), what);
						if (before != NOTHING) {
							// the order of a second tap
							world.fingers.pass(48);
							clickAnew(world);
							tap(world, at);
						}
						assertEquals("nothing", world.hover(), what);
						world.fingers.pass(600);
						assertEquals("nothing", world.hover(), what);
					}
				}
			}
		}
	}

	/** The command stays and waits for another target. */
	@Test
	void aRefusedTargetIsNotHoveredOver() throws IOException {
		for (final TouchLayout layout : ALL_LAYOUTS) {
			try (World world = new World(this.saves, HudStage.Data.WIDE, layout)) {
				world.select("own");
				world.aim();
				final CAbility refuses = refusing();
				TestObjects.set(world.ui.activeCommandUnit.getSimulationUnit(), "abilities",
						new ArrayList<>(Arrays.asList(refuses)));
				world.ui.activeCommand = refuses;
				tap(world, ends(world).get("enemy"));
				world.fingers.pass(600);
				assertNotNull(world.ui.activeCommand, layout.toString());
				assertEquals("nothing", world.hover(), layout.toString());
			}
		}
	}

	private static CAbility refusing() {
		final CAbility command = command();
		return (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(), new Class<?>[] { CAbility.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("checkCanTarget")) {
						((AbilityTargetCheckReceiver<?>) arguments[6]).orderIdNotAccepted();
						return null;
					}
					return method.getName().equals("equals") ? (Object) (proxy == arguments[0])
							: method.invoke(command, arguments);
				});
	}

	/** Rested on the thing to give the order, or gone on to a second finger's camera. */
	@Test
	void theOtherGesturesLeaveNoHoverEither() throws IOException {
		for (final TouchLayout layout : ALL_LAYOUTS) {
			for (final String thing : THINGS) {
				final String what = thing + ", " + layout;
				try (World world = new World(this.saves, HudStage.Data.WIDE, layout)) {
					final float[] at = ends(world).get(thing);
					world.select("own");
					world.fingers.down(0, at);
					world.fingers.pass(900);
					assertEquals(seen(thing), world.hover(), what);
					world.fingers.up(0, at);
					assertEquals("nothing", world.hover(), what);
					world.fingers.down(0, at);
					world.fingers.down(1, world.spot(SPOTS));
					world.fingers.up(1, world.spot(SPOTS));
					world.fingers.up(0, at);
					assertEquals("nothing", world.hover(), what + " by two fingers");
				}
			}
		}
	}

	/** The mouse hovers as ever, also over the very thing a finger has just left. */
	@Test
	void aMouseGoesOnHoveringAfterAFinger() throws IOException {
		for (final String thing : THINGS) {
			try (World world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART)) {
				final float[] at = ends(world).get(thing);
				tap(world, at);
				assertEquals("nothing", world.hover());
				world.fingers.mouse(at, 0);
				world.fingers.pass(1000);
				assertEquals(seen(thing), world.hover());
				clickAnew(world);
				world.fingers.mouse(at, 1);
				world.fingers.mouse(at, 0);
				world.fingers.pass(600);
				assertEquals(seen(thing), world.hover());
			}
		}
	}

	@Test
	void aPenGoesOnHoveringOverTheWorld() throws IOException {
		for (final TouchLayout layout : ALL_LAYOUTS) {
			for (final String thing : THINGS) {
				try (World world = new World(this.saves, HudStage.Data.WIDE, layout)) {
					final float[] at = ends(world).get(thing);
					tap(world, at);
					world.fingers.pass(1000);
					world.select("own");
					world.fingers.tool = PointerEvent.Tool.STYLUS;
					for (final int rest : new int[] { 0, 900 }) {
						clickAnew(world);
						world.fingers.down(0, at);
						world.fingers.pass(rest);
						world.fingers.up(0, at);
						world.fingers.pass(600);
						assertEquals(seen(thing), world.hover(), thing + ", " + layout + ", " + rest);
					}
				}
			}
		}
	}

	/** A pen goes on hovering over the button it lifts from, as the mouse does. */
	@Test
	void aPenGoesOnHovering() throws IOException {
		try (World world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART)) {
			final float[] button = ends(world).get("command 00");
			world.fingers.tool = PointerEvent.Tool.STYLUS;
			world.fingers.down(0, button);
			world.fingers.glide(0, button, corner(world));
			world.fingers.glide(0, corner(world), button);
			world.fingers.up(0, button);
			assertNotNull(world.ui.mouseOverUIFrame);
		}
	}
}
