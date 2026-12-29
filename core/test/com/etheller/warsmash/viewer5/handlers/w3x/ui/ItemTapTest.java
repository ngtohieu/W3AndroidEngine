package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ThreadedOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.OrderInbox;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

/** A finger or a mouse on an item that lies on the ground, through to the item in the hero's inventory. */
class ItemTapTest {
	@TempDir
	Path saves;

	private static final class Hand implements AutoCloseable {
		private final PickupWorld world = new PickupWorld();
		private final GameFingers fingers;
		private final CUnit hero;
		private final CItem item;
		private final float[] at;
		private final RenderUnit shown;
		private final InterfaceStage.Viewer viewer;
		private final RenderItem lying;

		Hand(final Path saves, final TouchLayout layout, final String itemType) throws IOException {
			this(saves, layout, itemType, "Xh01");
		}

		Hand(final Path saves, final TouchLayout layout, final String itemType, final String heroType)
				throws IOException {
			final boolean arena = layout == TouchLayout.HERO_ARENA;
			final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], arena, 3,
					WindowFrames.all(0.4f));
			this.fingers = new GameFingers(new GameWindows(hud, 24, saves), layout);
			this.hero = this.world.unit(heroType, 0, 1000, 1000);
			this.item = this.world.item(itemType, 1200, 1000);
			final InterfaceStage.Viewer viewer = (InterfaceStage.Viewer) hud.stage.viewer;
			viewer.simulation = this.world.game();
			viewer.worldScene = TestObjects.allocate(com.etheller.warsmash.viewer5.WorldScene.class);
			TestObjects.set(viewer, "canvas", Proxy.newProxyInstance(CanvasProvider.class.getClassLoader(),
					new Class<?>[] { CanvasProvider.class }, (proxy, method, arguments) -> method.getName().equals("getHeight")
							? (Object) (float) Gdx.graphics.getHeight()
							: null));
			TestObjects.set(viewer, "unitToRenderPeer", new HashMap<>());
			TestObjects.set(viewer, "destructableToRenderPeer", new HashMap<>());
			final Map<Object, Object> items = new HashMap<>();
			TestObjects.set(viewer, "itemToRenderPeer", items);
			final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(shown, "simulationUnit", this.hero);
			shown.soundset = TestObjects.allocate(UnitSoundset.class);
			TestObjects.set(shown.soundset, "yes", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			TestObjects.set(shown.soundset, "yesAttack", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			TestObjects.set(shown.soundset, "what", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			TestObjects.set(shown.soundset, "pissed", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			shown.lastUnitResponseEndTimeMillis = Long.MAX_VALUE;
			final RenderItem lying = TestObjects.allocate(RenderItem.class);
			TestObjects.set(lying, "simulationItem", this.item);
			items.put(this.item, lying);
			final MeleeUI ui = this.fingers.ui;
			TestObjects.set(ui, "localPlayer", this.world.game().getPlayer(0));
			TestObjects.set(ui, "unitView", new UnitFrameView(viewer));
			TestObjects.set(ui, "unitOrderListener", this.world.orders());
			ui.selectedUnits = new ArrayList<>(Arrays.asList(shown));
			ui.selectedUnit = shown;
			// a place of the world clear of every part of either interface
			this.at = new float[] { 1200, 420 };
			viewer.things.put(lying, new Vector2(this.at[0], Gdx.graphics.getHeight() - this.at[1]));
			this.shown = shown;
			this.viewer = viewer;
			this.lying = lying;
		}

		/** The hero's own pick box answers where the finger comes down, over the item's, which lies that far aside. */
		@SuppressWarnings("unchecked")
		void heroStandsOverTheItem(final float aside) {
			((Map<Object, Object>) TestObjects.get(this.viewer, "unitToRenderPeer")).put(this.hero, this.shown);
			final float y = Gdx.graphics.getHeight() - this.at[1];
			this.viewer.things.clear();
			this.viewer.things.put(this.shown, new Vector2(this.at[0], y));
			this.viewer.things.put(this.lying, new Vector2(this.at[0] + aside, y));
		}

		/** A tree's pick box answers where the finger comes down, the item lying that far aside. */
		@SuppressWarnings("unchecked")
		void treeReachesOverTheFinger(final float aside) {
			final CDestructableType type = TestObjects.allocate(CDestructableType.class);
			TestObjects.set(type, "maxLife", 50f);
			TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.TREE));
			final CDestructable tree = new CDestructable(9000, 1200, 1100, 50, type, null, null);
			final RenderDestructable shownTree = TestObjects.allocate(RenderDestructable.class);
			TestObjects.set(shownTree, "simulationDestructable", tree);
			((Map<Object, Object>) TestObjects.get(this.viewer, "destructableToRenderPeer")).put(tree, shownTree);
			final float y = Gdx.graphics.getHeight() - this.at[1];
			this.viewer.things.clear();
			this.viewer.things.put(shownTree, new Vector2(this.at[0], y));
			this.viewer.things.put(this.lying, new Vector2(this.at[0] + aside, y));
		}

		/** An enemy and the item to either side of the finger, each so far that no click hits it. */
		@SuppressWarnings("unchecked")
		CUnit betweenEnemyAndItem(final float toEnemy, final float toItem) {
			final CUnit enemy = this.world.unit("Xh01", 1, 1000, 1300);
			final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(peer, "simulationUnit", enemy);
			((Map<Object, Object>) TestObjects.get(this.viewer, "unitToRenderPeer")).put(enemy, peer);
			final float y = Gdx.graphics.getHeight() - this.at[1];
			this.viewer.things.clear();
			this.viewer.things.put(this.lying, new Vector2(this.at[0] + toItem, y));
			this.viewer.things.put(peer, new Vector2(this.at[0] - toEnemy, y));
			return enemy;
		}

		/** A unit of this player under the finger, which stands a way off from the hero. */
		@SuppressWarnings("unchecked")
		CUnit unitUnderTheFinger(final int player) {
			final CUnit unit = this.world.unit("Xh01", player, 1000, 1600);
			final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(peer, "simulationUnit", unit);
			((Map<Object, Object>) TestObjects.get(this.viewer, "unitToRenderPeer")).put(unit, peer);
			this.viewer.things.clear();
			this.viewer.things.put(peer, new Vector2(this.at[0], Gdx.graphics.getHeight() - this.at[1]));
			return unit;
		}

		/** Whether the hero has gone after the unit once a finger was held on it. */
		boolean followsAfterAHold() {
			this.fingers.down(0, this.at);
			this.fingers.pass(800);
			this.world.steps(20);
			assertEquals(1000, this.hero.getY(), 1, "no order while the finger is down");
			this.fingers.up(0, this.at);
			this.fingers.pass(48);
			this.world.steps(60);
			return this.hero.getY() > 1100;
		}

		/** A tap, and the second one where the layout orders on that. */
		void order(final TouchLayout layout) {
			tap();
			if (layout == TouchLayout.DOUBLE_TAP) {
				this.fingers.pass(48);
				tap();
			}
		}

		void click(final int button) {
			this.fingers.mouse(this.at, 0);
			this.fingers.mouse(this.at, button);
			this.fingers.mouse(this.at, 0);
		}

		private final OrderInbox inbox = new OrderInbox();
		private ThreadedOrderListener threaded;

		/** Orders take the way they take with the simulation on its own thread: recorded, then applied between steps. */
		void ordersThroughTheInbox() {
			this.threaded = new ThreadedOrderListener(this.inbox, 0);
			TestObjects.set(this.fingers.ui, "unitOrderListener", this.threaded);
		}

		int drain() {
			return this.threaded.drain(0, this.world.orders());
		}

		boolean reachedFor() {
			final Object filter = TestObjects.get(TestObjects.get(this.fingers.ui, "input"), "magnetUnitFilter");
			TestObjects.call(filter, "reset", new Class<?>[0]);
			return ((CWidgetFilterFunction) filter).call(this.item);
		}

		/** A finger on the middle of the first pick-up button. */
		void pressThePickUpButton() {
			final ItemPickupHud pickup = new ItemPickupHud(this.fingers.ui);
			((int[]) TestObjects.get(pickup, "itemHandle"))[0] = this.item.getHandleId();
			((int[]) TestObjects.get(pickup, "itemSerial"))[0] = this.item.getCreationSerial();
			TestObjects.set(pickup, "itemCount", 1);
			final Object layout = TestObjects.get(pickup, "layout");
			((float[]) TestObjects.get(layout, "x"))[0] = 600;
			((float[]) TestObjects.get(layout, "y"))[0] = 600;
			TestObjects.set(layout, "size", 1);
			TestObjects.set(pickup, "diameter", 100f);
			TestObjects.call(pickup, "pointer", new Class<?>[] { PointerEvent.Action.class, int.class, float.class,
					float.class }, PointerEvent.Action.DOWN, 0, 600f, 600f);
			TestObjects.call(pickup, "pointer", new Class<?>[] { PointerEvent.Action.class, int.class, float.class,
					float.class }, PointerEvent.Action.UP, 0, 600f, 600f);
		}

		void tap() {
			this.fingers.down(0, this.at);
			this.fingers.up(0, this.at);
		}

		boolean taken() {
			this.fingers.pass(800);
			this.world.steps(150);
			return Arrays.asList(this.hero.getInventoryData().getItemInSlot(0)).contains(this.item)
					|| this.item.isDead();
		}

		@Override
		public void close() {
			this.fingers.close();
		}
	}

	@Test
	void twoTapsTakeItWhereTheSecondTapOrders() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.DOUBLE_TAP, "xi01")) {
			hand.tap();
			hand.fingers.pass(48);
			hand.tap();
			assertTrue(hand.taken());
		}
	}

	@Test
	void oneTapTakesItInHeroArena() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.HERO_ARENA, "xi01")) {
			hand.tap();
			assertTrue(hand.taken());
		}
	}

	@Test
	void oneTapTakesItWhereATapOrders() throws IOException {
		for (final String type : new String[] { "xi01", "xp01" }) {
			try (Hand hand = new Hand(this.saves, TouchLayout.SMART, type)) {
				hand.tap();
				assertTrue(hand.taken(), type);
			}
		}
	}

	/** A finger beside the item, off what a click hits but within its reach; a mouse there only walks. */
	@Test
	void aTapALittleBesideTakesIt() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			for (final boolean mouse : new boolean[] { false, true }) {
				if (!mouse && (layout == TouchLayout.CLASSIC)) {
					// a tap only selects there
					continue;
				}
				try (Hand hand = new Hand(this.saves, layout, "xi01")) {
					assertTrue(TouchInputRouter.magnetTapPx() > 6, layout.toString());
					hand.at[0] += 25;
					if (mouse) {
						hand.fingers.mouse(hand.at, 0);
						hand.fingers.mouse(hand.at, 2);
						hand.fingers.mouse(hand.at, 0);
					}
					else {
						hand.tap();
						if (layout == TouchLayout.DOUBLE_TAP) {
							hand.fingers.pass(48);
							hand.tap();
						}
					}
					assertEquals(!mouse, hand.taken(), layout + " " + mouse);
				}
			}
		}
	}

	@Test
	void aTapBetweenAnEnemyAndAnItemMeansTheNearerOne() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			if (layout == TouchLayout.CLASSIC) {
				continue;
			}
			try (Hand hand = new Hand(this.saves, layout, "xi01")) {
				final CUnit enemy = hand.betweenEnemyAndItem(22, 25);
				hand.order(layout);
				hand.fingers.pass(800);
				hand.world.steps(2);
				assertEquals(enemy, hand.hero.getAttackBehavior().getTarget(), layout.toString());
			}
			try (Hand hand = new Hand(this.saves, layout, "xi01")) {
				hand.betweenEnemyAndItem(25, 22);
				hand.order(layout);
				assertTrue(hand.taken(), layout.toString());
			}
		}
	}

	@Test
	void aTapOnAHeroStandingOverAnItemTakesIt() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			if (layout == TouchLayout.CLASSIC) {
				continue;
			}
			// right under the hero's pick box, and a little beside it
			for (final float aside : new float[] { 0, 30 }) {
				try (Hand hand = new Hand(this.saves, layout, "xi01")) {
					hand.heroStandsOverTheItem(aside);
					hand.order(layout);
					assertTrue(hand.taken(), layout + " " + aside);
				}
			}
		}
	}

	@Test
	void aTapBesideAnItemUnderATreesReachTakesTheItem() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			if (layout == TouchLayout.CLASSIC) {
				continue;
			}
			try (Hand hand = new Hand(this.saves, layout, "xi01")) {
				hand.treeReachesOverTheFinger(30);
				hand.order(layout);
				assertTrue(hand.taken(), layout.toString());
			}
		}
	}

	@Test
	void aHeroStandingOverAnItemIsStillTheHero() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01")) {
			hand.heroStandsOverTheItem(400);
			hand.tap();
			assertFalse(hand.taken(), "no item within reach");
		}
		try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01")) {
			hand.heroStandsOverTheItem(0);
			hand.click(2);
			assertFalse(hand.taken(), "a mouse");
		}
		try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01", "Xf01")) {
			hand.heroStandsOverTheItem(0);
			hand.tap();
			hand.fingers.pass(800);
			hand.world.steps(150);
			assertFalse(hand.item.isHidden(), "no inventory");
			assertTrue(hand.hero.getX() < 1100, "no order");
		}
	}

	@Test
	void aClickOnAnItemWithNothingToUseStartsNoAiming() throws IOException, ClassNotFoundException {
		try (Hand hand = new Hand(this.saves, TouchLayout.HERO_ARENA, "xi01")) {
			TestObjects.set(hand.fingers.ui, "controlGroups", new ArrayList<>());
			final Class<?> type = Class.forName(MeleeUICommands.class.getName() + "$ItemCommandCardCommandListener");
			final Object listener = TestObjects.allocate(type);
			TestObjects.set(listener, "this$0", TestObjects.get(hand.fingers.ui, "commands"));
			((CommandCardCommandListener) listener).onClick(hand.hero.getInventoryData().getHandleId(), 0, false);
			assertNull(hand.fingers.ui.activeCommand);
		}
	}

	@Test
	void aRightClickOfAMouseTakesIt() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			try (Hand hand = new Hand(this.saves, layout, "xi01")) {
				hand.fingers.mouse(hand.at, 0);
				hand.fingers.mouse(hand.at, 2);
				hand.fingers.mouse(hand.at, 0);
				assertTrue(hand.taken(), layout.toString());
			}
		}
	}

	@Test
	void thePickUpButtonTakesIt() throws IOException {
		for (final TouchLayout layout : TouchLayout.values()) {
			try (Hand hand = new Hand(this.saves, layout, "xi01")) {
				hand.pressThePickUpButton();
				assertTrue(hand.taken(), layout.toString());
			}
		}
	}

	@Test
	void aTapTakesItWithTheSimulationOnItsOwnThread() throws IOException {
		for (final TouchLayout layout : new TouchLayout[] { TouchLayout.SMART, TouchLayout.HERO_ARENA }) {
			try (Hand hand = new Hand(this.saves, layout, "xi01")) {
				hand.ordersThroughTheInbox();
				hand.tap();
				assertEquals(1, hand.drain(), layout.toString());
				assertTrue(hand.taken(), layout.toString());
			}
		}
		try (Hand hand = new Hand(this.saves, TouchLayout.DOUBLE_TAP, "xi01")) {
			hand.ordersThroughTheInbox();
			hand.pressThePickUpButton();
			assertEquals(1, hand.drain());
			assertTrue(hand.taken());
		}
	}

	@Test
	void aTapTakesItWhileTheWalkStickIsHeld() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.HERO_ARENA, "xi01")) {
			TestObjects.set(hand.fingers.ui, "controlGroups", new java.util.ArrayList<>());
			final AbilityDataUI icons = TestObjects.allocate(AbilityDataUI.class);
			TestObjects.set(icons, "rawcodeToUnitUI", new HashMap<>());
			TestObjects.set(icons, "rawcodeToItemUI", new HashMap<>());
			TestObjects.set(TestObjects.get(hand.fingers.ui, "war3MapViewer"), "abilityDataUI", icons);
			OneAnswerTest.heroOnTheConsole(hand.fingers);
			TestObjects.call(hand.fingers.ui, "ringView", new Class<?>[0]);
			final float[] ring = new float[3];
			assertTrue(hand.fingers.ui.touchRing(ring));
			final float[] stick = { ring[0], ring[1] };
			final float[] leaned = { ring[0] + ring[2], ring[1] };
			hand.fingers.down(1, stick);
			hand.fingers.pass(48);
			hand.fingers.move(1, leaned);
			hand.fingers.pass(48);
			assertTrue(TouchInputRouter.ringHeld());
			hand.tap();
			assertTrue(hand.taken());
			hand.fingers.up(1, leaned);
		}
	}

	@Test
	void anItemAtTheHeroesFeetAndOneOfAPileAreTaken() throws IOException {
		for (final float x : new float[] { 1000, 1020 }) {
			try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01")) {
				hand.item.setPointAndCheckUnstuck(x, 1000, hand.world.game());
				hand.world.item("xp01", x, 1000);
				hand.tap();
				assertTrue(hand.taken(), String.valueOf(x));
			}
		}
	}

	@Test
	void aFingersReachTakesAnItemOnlyForAUnitThatCanBeSentToIt() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01")) {
			assertTrue(hand.reachedFor());
			hand.fingers.ui.selectedUnits.clear();
			assertFalse(hand.reachedFor());
		}
	}
	@Test
	void aHeroWithoutInventoryOnlyWalksToTheItem() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01", "Xf01")) {
			hand.tap();
			hand.fingers.pass(800);
			hand.world.steps(150);
			assertTrue(hand.hero.getX() > 1100);
			assertFalse(hand.item.isHidden());
			assertTrue(hand.world.messages.isEmpty(), hand.world.messages.toString());
		}
	}

	@Test
	void anIllusionIsToldItCannotPickUpItems() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.SMART, "xi01")) {
			hand.hero.makeIllusion(hand.world.game(), 1, 1, War3ID.fromString("BIil"));
			hand.tap();
			hand.fingers.pass(800);
			hand.world.steps(150);
			assertFalse(hand.item.isHidden());
			assertEquals("[Illusionscantpickup]", hand.world.messages.toString());
		}
	}

	@Test
	void aFingerHeldOnAnOwnUnitSendsTheHeroAfterIt() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.DOUBLE_TAP, "xi01")) {
			hand.unitUnderTheFinger(0);
			assertTrue(hand.followsAfterAHold());
			assertSame(hand.shown, hand.fingers.ui.selectedUnits.get(0), "the selection stays");
		}
		try (Hand hand = new Hand(this.saves, TouchLayout.DOUBLE_TAP, "xi01")) {
			hand.unitUnderTheFinger(1);
			assertFalse(hand.followsAfterAHold(), "an enemy");
		}
		try (Hand hand = new Hand(this.saves, TouchLayout.DOUBLE_TAP, "xi01")) {
			hand.unitUnderTheFinger(0);
			hand.fingers.ui.selectedUnits.clear();
			hand.fingers.ui.selectedUnit = null;
			assertFalse(hand.followsAfterAHold(), "nothing selected");
		}
	}

	@Test
	void aHeroHeldAloneGetsNoOrder() throws IOException {
		try (Hand hand = new Hand(this.saves, TouchLayout.DOUBLE_TAP, "xi01")) {
			hand.heroStandsOverTheItem(400);
			assertNull(hand.fingers.ui.followTargetAt((int) hand.at[0], (int) hand.at[1]));
		}
	}
}
