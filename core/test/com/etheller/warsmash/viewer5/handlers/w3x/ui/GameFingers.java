package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.CapturedMouse;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.SliderHost;
import com.etheller.warsmash.input.touch.ThumbRing;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.input.touch.TouchTarget;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.input.touch.VirtualCursorAccess;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPanControls;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.MultiSelectionIconListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/** Fingers on the interface of a game, all the way from the platform's events to what answers them. */
final class GameFingers implements AutoCloseable {
	private static final float DENSITY = 2.625f;
	private static final int FRAME_MS = 16;
	private static final int ZOOM = 4;
	private static final List<String> GROUP_ACTIONS = Arrays.asList("selectControlGroupSlot", "assignControlGroupSlot",
			"dragControlGroupSlot");

	final GameWindows windows;
	final MeleeUI ui;
	/** The buttons that were clicked, by the names of their frames, and the other things that were done. */
	final List<String> answers = new ArrayList<>();
	/** What the icons of the command card and the inventory were told, however they were clicked. */
	final List<String> cards = new ArrayList<>();
	/** The buttons that are drawn pressed. */
	final List<UIFrame> pressed = new ArrayList<>();
	private final List<String> world;
	private final TouchInputRouter router;
	private final TouchInputRouter routerBefore = TouchInputRouter.installedRouter();
	private long now = 10_000;
	/** What touches the screen. */
	PointerEvent.Tool tool = PointerEvent.Tool.FINGER;
	/** What the interface does of itself in every frame, after the input. */
	Runnable afterInput = () -> {
	};

	GameFingers(final GameWindows windows, final TouchLayout layout) {
		this.windows = windows;
		this.ui = windows.hud.stage.ui;
		this.world = ((InterfaceStage.Viewer) windows.hud.stage.viewer).done;
		final Object skin = TestObjects.get(windows.hud.stage.root, "skin");
		windows.input();
		this.router = new TouchInputRouter(TouchSettings.defaults(DENSITY, ControlScheme.TOUCH), () -> this.now, false);
		this.router.setTouchLayout(layout);
		TouchInputRouter.install(this.router);
		final UnitSound silent = new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
		TestObjects.set(windows.hud.stage.viewer, "uiSounds", new KeyedSounds(null, null) {
			@Override
			public UnitSound getSound(final String key) {
				return silent;
			}
		});
		TestObjects.set(this.ui, "uiScene", TestObjects.allocate(com.etheller.warsmash.viewer5.SimpleScene.class));
		TestObjects.set(windows.hud.stage.viewer, "canvas", InterfaceStage.nothing(CanvasProvider.class));
		final GameCameraManager camera = TestObjects.allocate(GameCameraManager.class);
		TestObjects.set(camera, "target", new Vector3());
		TestObjects.set(camera, "cameraPanControls", new CameraPanControls());
		TestObjects.set(camera, "presets", new CameraPreset[ZOOM * 2]);
		TestObjects.set(camera, "zoomPosition", (float) ZOOM);
		for (final String text : new String[] { "Gold", "Lumber", "Supply", "Upkeep" }) {
			final UIFrame value = TestObjects.allocate(StringFrame.class);
			TestObjects.set(value, "renderBounds", new Rectangle());
			TestObjects.set(this.ui, "resourceBar" + text + "Text", value);
		}
		TestObjects.set(this.ui, "cameraManager", camera);
		TestObjects.set(this.ui, "lastMouseClickLocation", new Vector3());
		TestObjects.set(this.ui, "lastMouseDragStart", new Vector3());
		TestObjects.set(this.ui, "lastMouseDragCameraTargetStart", new Vector3());
		TestObjects.set(this.ui, "meleeUIMinimap", new MeleeUIMinimap(new Rectangle(18.75f, 13.75f, 278.75f, 276.25f),
				new Rectangle(-1000, -1000, 2000, 2000), null, new Texture[0], null));
		TestObjects.set(this.ui, "musicPlayer", MusicPlayer.DO_NOTHING);
		TestObjects.set(this.ui, "touchScrollRect", new Rectangle());
		final BuffBarIcon[] buffs = new BuffBarIcon[MeleeUI.BUFF_DISPLAY_MAX];
		for (int i = 0; i < buffs.length; i++) {
			buffs[i] = TestObjects.allocate(BuffBarIcon.class);
		}
		TestObjects.set(this.ui, "buffBarIcons", buffs);
		TestObjects.set(this.ui.infoPanel, "smashBuffStatusBar", TestObjects.allocate(StringFrame.class));
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "ringBounds", new float[4]);
		TestObjects.set(this.ui, "unitOrderListener", windows.commandListener());
		TestObjects.set(this.ui, "frameEvents", new FrameEventSink() {
			@Override
			public void mouseEnter(final UIFrame frame) {
			}

			@Override
			public void mouseLeave(final UIFrame frame) {
			}

			@Override
			public void mouseDown(final UIFrame frame) {
				GameFingers.this.pressed.add(frame);
			}

			@Override
			public void mouseUp(final UIFrame frame) {
				GameFingers.this.pressed.remove(frame);
			}

			@Override
			public void click(final UIFrame frame) {
				GameFingers.this.answers.add(frame.getName());
			}

			@Override
			public void mouseWheel(final UIFrame frame, final float amount) {
			}
		});
		useButtons();
		windows.messages();
		// the quest log of the stage puts a skin with its own icon alone in place of the whole one
		TestObjects.set(windows.hud.stage.root, "skin", skin);
		TestObjects.set(windows.hud.stage.root, "errorStrings", new Element("Errors", null));
		// a tap with an order asks what the selection can do
		TestObjects.set(windows.hud.stage.viewer, "allObjectData",
				new Warcraft3MapRuntimeObjectData(null, null, null, null, null, null, null, null, null));
		if (!windows.hud.arena) {
			consolePictures();
		}
		final TouchTarget target = (TouchTarget) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { TouchTarget.class }, (proxy, method, arguments) -> {
					if (GROUP_ACTIONS.contains(method.getName())) {
						if (!method.getName().equals("dragControlGroupSlot")) {
							this.answers.add(method.getName() + " " + arguments[0]);
						}
						return null;
					}
					try {
						return MeleeUI.class.getMethod(method.getName(), method.getParameterTypes()).invoke(this.ui,
								arguments);
					}
					catch (final InvocationTargetException exc) {
						throw exc.getCause();
					}
				});
		final Processor processor = new Processor(target);
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> method.getName().equals("getInputProcessor") ? processor
						: method.getReturnType() == int.class ? (Object) 0
								: method.getReturnType() == boolean.class ? (Object) false : null);
		SimThreadGuard.renderHoldsSimulation(true);
	}

	/** A command on every button of the card and an item in every slot, heroes and a worker, all without the game. */
	private void useButtons() {
		final CommandCardCommandListener commands = (CommandCardCommandListener) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CommandCardCommandListener.class },
				(proxy, method, arguments) -> {
					this.cards.add(method.getName());
					return method.getReturnType() == boolean.class ? (Object) false : null;
				});
		int order = 1;
		for (final CommandCardIcon[][] block : new CommandCardIcon[][][] { this.ui.commandCard, this.ui.inventoryIcons }) {
			for (final CommandCardIcon[] row : block) {
				for (final CommandCardIcon icon : row) {
					if (icon != null) {
						TestObjects.set(icon, "commandCardCommandListener", commands);
						TestObjects.set(icon, "orderId", order++);
						TestObjects.set(icon, "autoCastOrderId", block == this.ui.commandCard ? 0 : order);
						icon.setVisible(true);
					}
				}
			}
		}
		final MultiSelectionIconListener heroes = InterfaceStage.nothing(MultiSelectionIconListener.class);
		for (int i = 0; this.ui.groups.getHeroBarIcon(i) != null; i++) {
			TestObjects.set(this.ui.groups.getHeroBarIcon(i), "clickListener", heroes);
			// the player has three
			this.ui.groups.getHeroBarIcon(i).setVisible(i < (this.windows.hud.arena ? 4 : 3));
		}
		TestObjects.set(this.ui.idleWorkerIcon, "clickListener", heroes);
		this.ui.idleWorkerIcon.setVisible(true);
		for (final HudStage.Part part : this.windows.hud.parts()) {
			final UIFrame button = this.windows.hud.stage.root.getFrameByName(part.name, 0);
			if (button instanceof SimpleButtonFrame) {
				((SimpleButtonFrame) button).setOnClick(null);
			}
		}
	}

	/** The pictures of the console, on which nothing takes a click; the stage has only the buttons on them. */
	@SuppressWarnings("unchecked")
	private void consolePictures() {
		final List<UIFrame> children = (List<UIFrame>) TestObjects.get(this.ui.consoleUI, "childFrames");
		final HudViewport viewport = this.windows.hud.stage.viewport;
		for (final String name : new String[] { "portrait", "info panel", "resource bar" }) {
			final Rectangle at = this.windows.hud.part(name).at;
			final TextureFrame picture = new TextureFrame("Console " + name, this.ui.consoleUI, false, null);
			TestObjects.set(picture, "renderBounds", new Rectangle(GameUI.convertX(viewport, at.x),
					GameUI.convertY(viewport, at.y), GameUI.convertX(viewport, at.width), GameUI.convertY(viewport, at.height)));
			children.add(0, picture);
		}
	}

	/** All groups are in use, so that the bar has all of its buttons. */
	void useGroups() {
		final ControlGroupBar bar = new ControlGroupBar(this.windows.hud.stage.viewport,
				() -> this.windows.hud.data.reforged, () -> this.windows.hud.arena, this.ui::arenaTopLimit,
				this.ui::consoleRightTop, null, null, null);
		final int[] rows = (int[]) TestObjects.get(bar, "rowSlots");
		for (int row = 0; row < TouchHudGeometry.GROUP_SLOTS; row++) {
			rows[row] = row;
		}
		TestObjects.set(bar, "rowCount", TouchHudGeometry.GROUP_SLOTS);
		bar.columnLeft();
		TestObjects.set(bar, "rowSize", TestObjects.call(bar, "rowSize", new Class<?>[] { int.class },
				TouchHudGeometry.GROUP_SLOTS));
		TestObjects.set(this.ui.groups, "controlGroupBar", bar);
	}

	/** The player aims a command, which a tap on the world would carry out there. */
	void aimCommand() {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(shown, "simulationUnit", unit);
		this.ui.activeCommandUnit = shown;
		this.ui.activeCommand = InterfaceStage.nothing(CAbilityView.class);
		TestObjects.set(unit, "abilities", new ArrayList<>(Arrays.asList(this.ui.activeCommand)));
	}

	void down(final int finger, final float[] at) {
		send(finger, PointerEvent.Action.DOWN, at);
	}

	void move(final int finger, final float[] at) {
		send(finger, PointerEvent.Action.MOVE, at);
	}

	void up(final int finger, final float[] at) {
		send(finger, PointerEvent.Action.UP, at);
	}

	/** The system takes the finger away, as for a call that comes in. */
	void cancel(final int finger) {
		send(finger, PointerEvent.Action.CANCEL, new float[2]);
	}

	private float[] mouseAt;
	private int mouseButtons;

	/** A mouse whose pointer the game has: it goes to the point, then has these of its buttons down (1 left, 2 right). */
	void mouse(final float[] at, final int buttons) {
		look();
		if (this.mouseAt == null) {
			VirtualCursor.mouseGone();
			CapturedMouse.setActive(true);
			CapturedMouse.drain();
			this.mouseAt = new float[] { Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f };
		}
		CapturedMouse.post(at[0] - this.mouseAt[0], at[1] - this.mouseAt[1], this.mouseButtons, 0, 0);
		this.mouseAt = at.clone();
		this.mouseButtons = buttons;
		CapturedMouse.post(0, 0, buttons, 0, 0);
		CapturedMouse.drain();
		pass(FRAME_MS);
	}

	private void send(final int finger, final PointerEvent.Action action, final float[] at) {
		look();
		this.router.post(new PointerEvent(finger, this.tool, action, at[0], at[1], 0, 1, 1, 0, this.now));
		pass(FRAME_MS);
	}

	/** Time goes by, a frame at a time. */
	void pass(final int millis) {
		for (int i = 0; i < millis; i += FRAME_MS) {
			this.router.drain();
			this.afterInput.run();
			this.now += FRAME_MS;
		}
		this.router.drain();
	}

	/** A finger goes from one point to the other in some frames. */
	void glide(final int finger, final float[] from, final float[] to) {
		for (int step = 1; step < 6; step++) {
			move(finger, new float[] { from[0] + (((to[0] - from[0]) * step) / 6), from[1] + (((to[1] - from[1]) * step) / 6) });
		}
		// the very point, as a lift elsewhere is the last bit of the way
		move(finger, to);
	}

	/** Everything that has answered since the last call: clicks, commands, the world and the camera. */
	List<String> answered() {
		final List<String> all = new ArrayList<>(this.answers);
		// a click and the command it sends are one answer
		all.addAll(this.windows.commands.subList(Math.min(all.size(), this.windows.commands.size()),
				this.windows.commands.size()));
		for (final String done : this.world) {
			all.add("world " + done);
		}
		final Vector3 target = this.ui.cameraManager.target;
		if (!target.isZero()) {
			all.add("camera");
		}
		if ((float) TestObjects.get(this.ui.cameraManager, "zoomPosition") != ZOOM) {
			all.add("zoom");
			TestObjects.set(this.ui.cameraManager, "zoomPosition", (float) ZOOM);
		}
		this.answers.clear();
		this.windows.commands.clear();
		this.world.clear();
		target.setZero();
		return all;
	}

	/** Whether nothing is held any more once all fingers are up. */
	boolean atRest() {
		return this.pressed.isEmpty() && (this.ui.mouseDownUIFrame == null) && !this.ui.allowDrag;
	}

	/** The stage's camera does not work out what it shows. */
	private HudViewport look() {
		final HudViewport viewport = this.windows.hud.stage.viewport;
		final Camera camera = viewport.getCamera();
		camera.combined.setToOrtho2D(camera.position.x - (viewport.getWorldWidth() / 2),
				camera.position.y - (viewport.getWorldHeight() / 2), viewport.getWorldWidth(), viewport.getWorldHeight());
		camera.invProjectionView.set(camera.combined).inv();
		return viewport;
	}

	/** What takes a press there, in window pixels with y down, or null for nothing; one thing is equal to itself only. */
	Object under(final float x, final float y) {
		look();
		final float[] stick = new float[3];
		if (this.ui.touchRing(stick)) {
			final ThumbRing ring = new ThumbRing(0);
			ring.place(stick[0], stick[1], stick[2]);
			if (ring.contains(x, y)
					&& (ring.isDrawnAt(x, y) || !this.ui.isOverClickableUi(Math.round(x), Math.round(y)))) {
				return "the stick";
			}
		}
		if (this.windows.hud.arena) {
			final HeroArenaHud console = (HeroArenaHud) TestObjects.get(this.ui, "arenaHud");
			final Object part = console.partAt(console.localX(x), console.localY(y));
			if (!part.toString().equals("NONE")) {
				return part + " " + TestObjects.get(console, "hitIndex");
			}
		}
		final int group = this.ui.touchOverlaySlotAt(Math.round(x), Math.round(y));
		if (group >= 0) {
			return "group or Shift " + group;
		}
		final Vector2 at = this.windows.hud.stage.viewport.unproject(new Vector2(x, y));
		if (this.ui.meleeUIMinimap.containsMouse(at.x, at.y) && !this.ui.isMinimapCovered(at.x, at.y)) {
			return "the minimap";
		}
		final UIFrame button = this.windows.hud.stage.root.getFrameChildUnderMouse(at.x, at.y);
		return button instanceof ClickableFrame ? button : null;
	}

	/** A part of the design in window pixels with y down. */
	Rectangle pixels(final Rectangle design) {
		final float[] from = point(design, 0, 1);
		final float[] to = point(design, 1, 0);
		return new Rectangle(from[0], from[1], to[0] - from[0], to[1] - from[1]);
	}

	/** The middle of a part, in window pixels with y down. */
	float[] middle(final Rectangle design) {
		return point(design, 0.5f, 0.5f);
	}

	/** Where a point of the interface's own space is on the screen. */
	float[] pixels(final float x, final float y) {
		final Vector2 at = look().project(new Vector2(x, y));
		return new float[] { at.x, Gdx.graphics.getHeight() - at.y };
	}

	float[] point(final Rectangle design, final float across, final float up) {
		final HudViewport viewport = look();
		final Rectangle unit = this.windows.hud.toDesign(new Rectangle(0, 0, 1, 1));
		final Vector2 at = new Vector2((design.x + (design.width * across)) / unit.width,
				(design.y + (design.height * up)) / unit.height);
		viewport.project(at);
		return new float[] { at.x, Gdx.graphics.getHeight() - at.y };
	}

	@Override
	public void close() {
		CapturedMouse.setActive(false);
		CapturedMouse.drain();
		SimThreadGuard.renderHoldsSimulation(false);
		TouchInputRouter.install(this.routerBefore);
		VirtualCursorAccess.finger(false);
		VirtualCursorAccess.system();
		this.windows.close();
	}

	/** The screen as libGDX knows it, with the interface behind it. */
	private final class Processor implements InputProcessor, TouchTarget.Source, SliderHost {
		private final TouchTarget target;

		Processor(final TouchTarget target) {
			this.target = target;
		}

		private float up(final int screenY) {
			return Gdx.graphics.getHeight() - screenY;
		}

		@Override
		public TouchTarget touchTarget() {
			return this.target;
		}

		@Override
		public boolean isOverSlider(final int screenX, final int screenY) {
			return GameFingers.this.ui.isOverSlider(screenX, screenY);
		}

		@Override
		public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
			return GameFingers.this.ui.touchDown(screenX, screenY, up(screenY), button);
		}

		@Override
		public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
			return GameFingers.this.ui.touchUp(screenX, screenY, up(screenY), button);
		}

		@Override
		public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
			return GameFingers.this.ui.touchDragged(screenX, screenY, up(screenY), pointer);
		}

		@Override
		public boolean mouseMoved(final int screenX, final int screenY) {
			return GameFingers.this.ui.mouseMoved(screenX, screenY, up(screenY));
		}

		@Override
		public boolean scrolled(final float amountX, final float amountY) {
			return GameFingers.this.ui.scrolled(amountX, amountY);
		}

		@Override
		public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
			return false;
		}

		@Override
		public boolean keyDown(final int keycode) {
			return false;
		}

		@Override
		public boolean keyUp(final int keycode) {
			return false;
		}

		@Override
		public boolean keyTyped(final char character) {
			return false;
		}
	}
}
