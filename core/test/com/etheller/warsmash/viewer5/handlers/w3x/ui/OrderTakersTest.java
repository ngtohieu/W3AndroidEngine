package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.MeleeUIAbilityActivationReceiver;

/** Which of several selected units a command of the card goes to, by the ways clicks, taps and buttons give it. */
class OrderTakersTest {
	private static final int HEAL = 1000;
	private static final int MOVE = 2000;
	private static final War3ID FARM = War3ID.fromString("hhou");

	private static final CUnitType PRIEST = TestObjects.allocate(CUnitType.class);
	private static final CUnitType PEASANT = TestObjects.allocate(CUnitType.class);
	private static final CUnitType ACOLYTE = TestObjects.allocate(CUnitType.class);

	static {
		TestObjects.set(PEASANT, "abilityList", new ArrayList<>());
	}

	private final List<String> given = new ArrayList<>();
	private final List<RenderUnit> selected = new ArrayList<>();
	private MeleeUI ui;
	private UnitSoundset soundset;
	private Input input;
	private boolean shift;
	private int made;

	@BeforeEach
	void setUp() {
		this.input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> method.getName().equals("isKeyPressed")
						? (Object) (this.shift && ((Integer) arguments[0] == Input.Keys.SHIFT_LEFT))
						: null);
		final SilentViewer viewer = TestObjects.allocate(SilentViewer.class);
		viewer.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(viewer.simulation, "unitData", TestObjects.allocate(FarmData.class));
		TestObjects.set(PEASANT, "abilityList", new ArrayList<>());
		viewer.terrain = TestObjects.allocate(FlatTerrain.class);
		viewer.worldScene = TestObjects.allocate(com.etheller.warsmash.viewer5.WorldScene.class);
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", viewer);
		TestObjects.set(this.ui, "localPlayer", TestObjects.allocate(CPlayer.class));
		TestObjects.set(this.ui, "input", new MeleeUIInput(this.ui));
		TestObjects.set(this.ui, "commands", new MeleeUICommands(this.ui));
		TestObjects.set(this.ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(this.ui, "meleeUIAbilityActivationReceiver",
				TestObjects.allocate(SilentActivationReceiver.class));
		TestObjects.set(this.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
					switch (method.getName()) {
					case "issueTargetOrder":
						this.given.add(arguments[0] + "/" + arguments[1] + " on " + arguments[3]);
						break;
					case "issuePointOrder":
						this.given.add(arguments[0] + "/" + arguments[1] + " at " + arguments[3] + "," + arguments[4]);
						break;
					case "issueImmediateOrder":
						this.given.add(arguments[0] + "/" + arguments[1]);
						break;
					default:
						throw new AssertionError(method.getName());
					}
					return null;
				}));
		TestObjects.set(this.ui, "uiScene", viewer.worldScene);
		this.ui.selectedUnits = this.selected;
		this.soundset = TestObjects.allocate(UnitSoundset.class);
		TestObjects.set(this.soundset, "yes", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
	}

	@AfterEach
	void tearDown() {
		Gdx.input = this.input;
	}

	@Test
	void nearestIdleCasterTakesAnOrderForOneUnit() {
		priest(1, 300);
		priest(2, 200);
		priest(3, 100);
		healOn(target());
		assertEquals(Arrays.asList("3/103 on 9"), this.given);
	}

	@Test
	void idleCasterComesBeforeANearerWalkingOne() {
		priest(1, 300);
		priest(2, 200);
		walking(priest(3, 100));
		healOn(target());
		assertEquals(Arrays.asList("2/102 on 9"), this.given);
	}

	@Test
	void theUnitWithFewerWaitingOrdersTakesIt() {
		waiting(walking(priest(1, 100)), MOVE);
		walking(priest(2, 200));
		healOn(target());
		assertEquals(Arrays.asList("2/102 on 9"), this.given);
	}

	@Test
	void ofEquallyBusyCastersTheOneWithFewerOrdersOfTheKindTakesIt() {
		waiting(walking(priest(1, 100)), HEAL);
		waiting(walking(priest(2, 200)), MOVE);
		healOn(target());
		assertEquals(Arrays.asList("2/102 on 9"), this.given);
	}

	@Test
	void casterHeldInAChannelComesLast() {
		TestObjects.set(orders(priest(1, 100)), "currentBehavior", behavior(true, true));
		waiting(walking(priest(2, 200)), MOVE);
		healOn(target());
		assertEquals(Arrays.asList("2/102 on 9"), this.given);
	}

	@Test
	void casterHeldInAWorkItCannotLeaveComesLast() {
		TestObjects.set(orders(priest(1, 100)), "acceptingOrders", false);
		TestObjects.set(orders(priest(2, 200)), "currentBehavior", behavior(false, false));
		waiting(walking(priest(3, 300)), MOVE);
		healOn(target());
		assertEquals(Arrays.asList("3/103 on 9"), this.given);
	}

	@Test
	void casterWithoutManaIsLeftOut() {
		ability(priest(1, 100)).usable = false;
		priest(2, 300);
		healOn(target());
		assertEquals(Arrays.asList("2/102 on 9"), this.given);
	}

	@Test
	void casterWhoseAbilityIsSwitchedOffIsLeftOut() {
		priest(1, 300);
		ability(priest(2, 100)).switchedOff = true;
		healOn(target());
		assertEquals(Arrays.asList("1/101 on 9"), this.given);
	}

	@Test
	void aUnitOnlyThePointIsAllowedForComesAfterOneTheClickedUnitIsAllowedFor() {
		priest(1, 300);
		ability(priest(2, 100)).widget = false;
		ability(this.selected.get(1).getSimulationUnit()).point = true;
		healOn(target());
		assertEquals(Arrays.asList("1/101 on 9"), this.given);
	}

	@Test
	void shownSubgroupComesBeforeANearerUnitOfAnotherKind() {
		priest(1, 300);
		TestObjects.set(priest(2, 100), "unitType", ACOLYTE);
		healOn(target());
		assertEquals(Arrays.asList("1/101 on 9"), this.given);
	}

	@Test
	void theUnitMadeEarlierBreaksATie() {
		final CUnit first = unit(8, 100);
		priest(2, 100);
		add(first, PRIEST, new FakeAbility(108, HEAL, true));
		healOn(target());
		assertEquals(Arrays.asList("8/108 on 9"), this.given);
	}

	@Test
	void anOrderForAllGoesToEveryUnitThatCanBestFirst() {
		add(unit(1, 300), PRIEST, new FakeAbility(101, HEAL, false));
		walking(add(unit(2, 100), PRIEST, new FakeAbility(102, HEAL, false)));
		add(unit(3, 200), PRIEST, new FakeAbility(103, HEAL, false));
		add(unit(4, 50), PRIEST, new FakeAbility(104, HEAL, false)).usable(false);
		healOn(target());
		assertEquals(Arrays.asList("3/103 on 9", "1/101 on 9", "2/102 on 9"), this.given);
	}

	@Test
	void aUnitTheClickedOneIsNotAllowedForGetsAnOrderForAllAtThePoint() {
		add(unit(1, 300), PRIEST, new FakeAbility(101, HEAL, false));
		final FakeAbility ground = new FakeAbility(102, HEAL, false);
		ground.widget = false;
		ground.point = true;
		add(unit(2, 100), ACOLYTE, ground);
		healOn(target());
		assertEquals(Arrays.asList("1/101 on 9", "2/102 at 0.0,0.0"), this.given);
	}

	@Test
	void theClickedUnitItselfIsNotSentToItsOwnSpot() {
		add(unit(1, 300), PRIEST, new FakeAbility(101, HEAL, false));
		final FakeAbility own = new FakeAbility(102, HEAL, false);
		own.widget = false;
		own.point = true;
		final CUnit clicked = add(unit(2, 0), PRIEST, own);
		healOn(this.selected.get(1));
		assertEquals(Arrays.asList("1/101 on " + clicked.getHandleId()), this.given);
	}

	@Test
	void pointOrderForOneUnitGoesToTheBest() {
		for (int i = 1; i <= 3; i++) {
			ability(priest(i, 400 - (100 * i))).point = true;
		}
		walking(this.selected.get(2).getSimulationUnit());
		onGround(HEAL, abilityOf(0), 0, 0);
		assertEquals(Arrays.asList("2/102 at 0.0,0.0"), this.given);
	}

	@Test
	void theButtonOfAnOrderWithoutATargetGoesToTheBest() {
		for (int i = 1; i <= 3; i++) {
			ability(priest(i, 0)).none = true;
		}
		walking(this.selected.get(0).getSimulationUnit());
		press(0);
		assertEquals(Arrays.asList("2/102"), this.given);
	}

	@Test
	void theButtonWorksWhileOnlyAnotherUnitOfTheKindCanUseIt() {
		for (int i = 1; i <= 2; i++) {
			ability(priest(i, 0)).none = true;
		}
		ability(this.selected.get(0).getSimulationUnit()).usable = false;
		press(0);
		assertEquals(Arrays.asList("2/102"), this.given);
	}

	@Test
	void anAbilityWithoutARawcodeOfAnotherSelectedUnitIsPassedOver() {
		for (int i = 1; i <= 2; i++) {
			ability(priest(i, 0)).none = true;
		}
		ability(this.selected.get(0).getSimulationUnit()).usable = false;
		final FakeAbility nameless = new FakeAbility(202, HEAL, true);
		nameless.alias = null;
		this.selected.get(1).getSimulationUnit().getAbilities().add(0, nameless.proxy());
		press(0);
		assertEquals(Arrays.asList("2/102"), this.given);
	}

	@Test
	void aSecondTapOnTheButtonHealsTheShownUnitByTheBestCaster() {
		walking(priest(1, 0));
		priest(2, 100);
		this.ui.activeCommand = abilityOf(0);
		this.ui.activeCommandOrderId = HEAL;
		this.ui.activeCommandUnit = this.selected.get(0);
		this.shift = true;
		press(0);
		assertEquals(Arrays.asList("2/102 on 1"), this.given);
	}

	@Test
	void threeQueuedBuildingsGoToThreeWorkers() {
		final List<CUnit> workers = new ArrayList<>();
		for (int i = 1; i <= 3; i++) {
			workers.add(add(unit(i, 100 * i), PEASANT, new FarmBuilder(100 + i)));
		}
		for (int i = 0; i < 3; i++) {
			onGround(FARM.getValue(), abilityOf(0), 0, 0);
			final int taker = Integer.parseInt(this.given.get(i).substring(0, 1));
			TestObjects.set(orders(workers.get(taker - 1)), "lastStartedOrder", order(FARM.getValue()));
		}
		assertEquals(Arrays.asList("1/101 at 0.0,0.0", "2/102 at 0.0,0.0", "3/103 at 0.0,0.0"), this.given);
	}

	@Test
	void ofIdleWorkersTheNearestBuilds() {
		add(unit(1, 300), PEASANT, new FarmBuilder(101));
		add(unit(2, 100), PEASANT, new FarmBuilder(102));
		onGround(FARM.getValue(), abilityOf(0), 0, 0);
		assertEquals(Arrays.asList("2/102 at 0.0,0.0"), this.given);
	}

	@Test
	void ofWorkersEquallyNearTheOneMadeFirstBuilds() {
		final CUnit first = unit(8, 100);
		add(unit(2, 100), PEASANT, new FarmBuilder(102));
		add(first, PEASANT, new FarmBuilder(108));
		onGround(FARM.getValue(), abilityOf(0), 0, 0);
		assertEquals(Arrays.asList("8/108 at 0.0,0.0"), this.given);
	}

	@Test
	void aWorkerOfAnotherRaceDoesNotTakeTheBuilding() {
		add(unit(1, 300), PEASANT, new FarmBuilder(101));
		add(unit(2, 100), ACOLYTE,
				new CAbilityHumanBuild(102, Collections.singletonList(War3ID.fromString("uzig"))));
		onGround(FARM.getValue(), abilityOf(0), 0, 0);
		assertEquals(Arrays.asList("1/101 at 0.0,0.0"), this.given);
	}

	@Test
	void theSkillOfAHeroIsLearnedByTheShownOneOnly() {
		final CAbilityHero shown = TestObjects.allocate(LearningHero.class);
		TestObjects.set(shown, "handleId", 101);
		walking(add(unit(1, 0), PRIEST, shown));
		final CAbilityHero other = TestObjects.allocate(LearningHero.class);
		TestObjects.set(other, "handleId", 102);
		add(unit(2, 0), PRIEST, other);
		press(0);
		assertEquals(Arrays.asList("1/101"), this.given);
	}

	private void healOn(final RenderUnit target) {
		this.ui.activeCommand = abilityOf(0);
		this.ui.activeCommandOrderId = HEAL;
		this.ui.activeCommandUnit = this.selected.get(0);
		this.ui.selectedUnit = this.selected.get(0);
		this.ui.commands.useActiveCommandOnUnit(true, target);
	}

	private void onGround(final int orderId, final CAbilityView ability, final float x, final float y) {
		this.ui.activeCommand = ability;
		this.ui.activeCommandOrderId = orderId;
		this.ui.activeCommandUnit = this.selected.get(0);
		this.ui.selectedUnit = this.selected.get(0);
		this.ui.input.useActiveCommandOnGround(true, x, y);
	}

	private void press(final int index) {
		this.ui.selectedUnit = this.selected.get(index);
		this.ui.commands.onClick(abilityOf(index).getHandleId(), HEAL, false);
	}

	private CAbility abilityOf(final int index) {
		return this.selected.get(index).getSimulationUnit().getAbilities().get(0);
	}

	private RenderUnit target() {
		return shownAs(unit(9, 0));
	}

	private CUnit priest(final int handle, final float x) {
		return add(unit(handle, x), PRIEST, new FakeAbility(100 + handle, HEAL, true));
	}

	private TestUnit add(final CUnit unit, final CUnitType type, final Object ability) {
		TestObjects.set(unit, "unitType", type);
		((TestUnit) unit).fake = ability instanceof FakeAbility ? (FakeAbility) ability : null;
		unit.getAbilities().add(ability instanceof FakeAbility ? ((FakeAbility) ability).proxy() : (CAbility) ability);
		this.selected.add(shownAs(unit));
		return (TestUnit) unit;
	}

	private RenderUnit shownAs(final CUnit unit) {
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		render.soundset = this.soundset;
		render.lastUnitResponseEndTimeMillis = Long.MAX_VALUE;
		return render;
	}

	private TestUnit unit(final int handle, final float x) {
		final TestUnit unit = TestObjects.allocate(TestUnit.class);
		unit.x = x;
		TestObjects.set(unit, "handleId", handle);
		TestObjects.set(unit, "creationSerial", ++this.made);
		TestObjects.set(unit, "abilities", new ArrayList<>());
		TestObjects.set(unit, "orders", TestUnit.newOrders());
		return unit;
	}

	private static FakeAbility ability(final CUnit unit) {
		return ((TestUnit) unit).fake;
	}

	private static Object orders(final CUnit unit) {
		return TestObjects.get(unit, "orders");
	}

	private static CUnit walking(final CUnit unit) {
		TestObjects.set(orders(unit), "lastStartedOrder", order(MOVE));
		return unit;
	}

	private static void waiting(final CUnit unit, final int orderId) {
		unit.getOrderQueue().add(order(orderId));
	}

	private static COrder order(final int orderId) {
		return new COrderNoTarget(0, 1, orderId, false);
	}

	private static CBehavior behavior(final boolean interruptable, final boolean channeling) {
		return (CBehavior) Proxy.newProxyInstance(CBehavior.class.getClassLoader(), new Class<?>[] { CBehavior.class },
				(proxy, method, arguments) -> method.getName().equals("interruptable") ? (Object) interruptable
						: method.getName().equals("isChanneling") ? (Object) channeling : null);
	}

	private static final class TestUnit extends CUnit {
		private float x;
		private FakeAbility fake;

		private TestUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		private static Object newOrders() {
			try {
				final Constructor<?> constructor = Class.forName(CUnit.class.getPackage().getName()
						+ ".CUnitOrderState").getDeclaredConstructor();
				constructor.setAccessible(true);
				return constructor.newInstance();
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
		}

		void usable(final boolean usable) {
			this.fake.usable = usable;
		}

		@Override
		public float getX() {
			return this.x;
		}

		@Override
		public float getY() {
			return 0;
		}
	}

	/** An ability with the one order, that takes the kinds of targets it is told to. */
	private static final class FakeAbility {
		private static final War3ID ALIAS = War3ID.fromString("Ahea");
		private final int handle;
		private final int orderId;
		private final boolean unique;
		private boolean usable = true;
		private boolean widget = true;
		private boolean point;
		private boolean none;
		private boolean switchedOff;
		private War3ID alias = ALIAS;

		FakeAbility(final int handle, final int orderId, final boolean unique) {
			this.handle = handle;
			this.orderId = orderId;
			this.unique = unique;
		}

		@SuppressWarnings("unchecked")
		CAbility proxy() {
			return (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(), new Class<?>[] { CAbility.class },
					(proxy, method, arguments) -> {
						switch (method.getName()) {
						case "getHandleId":
							return this.handle;
						case "isSwitchedOff":
							return this.switchedOff;
						case "getAlias":
							return this.alias;
						case "isUniqueCast":
							return this.unique;
						case "getCommandCardTarget":
							return null;
						case "needsTargetFromCommandCard":
							return false;
						case "checkCanUse":
							if (this.usable) {
								((AbilityActivationReceiver) arguments[5]).useOk();
							}
							return null;
						case "checkCanTargetNoTarget":
							if (this.none && (((Integer) arguments[3]) == this.orderId)) {
								((AbilityTargetCheckReceiver<Object>) arguments[5]).targetOk(null);
							}
							else {
								((AbilityTargetCheckReceiver<Object>) arguments[5]).orderIdNotAccepted();
							}
							return null;
						case "checkCanTarget":
							final boolean onWidget = method.getParameterTypes()[5].getSimpleName().equals("CWidget");
							if ((onWidget ? this.widget : this.point) && (((Integer) arguments[3]) == this.orderId)) {
								((AbilityTargetCheckReceiver<Object>) arguments[6]).targetOk(arguments[5]);
							}
							else {
								((AbilityTargetCheckReceiver<Object>) arguments[6]).orderIdNotAccepted();
							}
							return null;
						case "equals":
							return proxy == arguments[0];
						default:
							throw new AssertionError(method.getName());
						}
					});
		}
	}

	private static final class FarmBuilder extends CAbilityHumanBuild {
		FarmBuilder(final int handle) {
			super(handle, Collections.singletonList(FARM));
		}

		@Override
		protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final AbilityActivationReceiver receiver) {
			receiver.useOk();
		}
	}

	private static final class LearningHero extends CAbilityHero {
		private LearningHero() {
			super(0, null);
		}

		@Override
		protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final AbilityActivationReceiver receiver) {
			receiver.useOk();
		}

		@Override
		public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
			receiver.targetOk(null);
		}

		@Override
		public int getSkillPoints() {
			return 5;
		}
	}

	private static final class FarmData extends CUnitData {
		private FarmData() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return PEASANT;
		}
	}

	private static final class SilentActivationReceiver extends MeleeUIAbilityActivationReceiver {
		private SilentActivationReceiver() {
			super(0, null);
		}
	}

	private static final class SilentViewer extends War3MapViewer {
		private SilentViewer() {
			super(null, null, null, null);
		}

		@Override
		public void showConfirmation(final Vector3 position, final float red, final float green, final float blue) {
		}

		@Override
		public void showTargetFeedback(final RenderWidget widget) {
		}

		@Override
		public com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds getUiSounds() {
			return TestObjects.allocate(SilentSounds.class);
		}
	}

	private static final class SilentSounds extends com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds {
		private SilentSounds() {
			super(null, null);
		}

		@Override
		public UnitSound getSound(final String key) {
			return new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
		}
	}

	private static final class FlatTerrain extends Terrain {
		private FlatTerrain() throws java.io.IOException {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public float getGroundHeight(final float x, final float y) {
			return 0;
		}
	}
}
