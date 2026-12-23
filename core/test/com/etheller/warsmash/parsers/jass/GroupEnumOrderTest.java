package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerSelection;

/** The order in which the searches of all units offer them to the filter, and what the group makes of it. */
class GroupEnumOrderTest {
	private final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	private final CPlayer player = TestObjects.allocate(CPlayer.class);
	private final CUnitType footman = type("footman");
	private final CUnitType archer = type("archer");
	private final List<CUnit> units = new ArrayList<>();
	private final List<CUnit> newUnits = new ArrayList<>();
	private final UnitGroup group = new UnitGroup(1);
	private final List<Integer> offered = new ArrayList<>();
	private JassProgram program;
	private HandleJassType handle;

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		TestObjects.set(this.simulation, "units", this.units);
		TestObjects.set(this.simulation, "newUnits", this.newUnits);
		TestObjects.set(this.simulation, "players", new ArrayList<>(List.of(this.player)));
		TestObjects.set(this.player, "selection", new CPlayerSelection());
		this.program = new JassProgram();
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.simulation = this.simulation;
		final Jass2.CommonEnvironment environment = TestObjects.allocate(Jass2.CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "war3MapViewer", viewer);
		TestObjects.set(environment, "simulation", this.simulation);
		final GlobalScope globals = this.program.getGlobalScope();
		globals.loadTypeDefinition("unit", "handle");
		globals.loadTypeDefinition("group", "handle");
		this.handle = globals.getHandleType("handle");
		new GroupNatives(environment).register();
	}

	private static final char FOOTMAN = 'a';
	private static final char ARCHER = 'b';
	private final CUnitType paladin = type("paladin");
	private final Map<String, CUnit> named = new HashMap<>();

	/** Makes units of the map named a1, b1, a2 ... in this order; a Footman a, an Archer b, a Paladin H. */
	private void make(final String... names) {
		TestObjects.set(this.paladin, "hero", true);
		for (final String name : names) {
			final char type = name.charAt(0);
			final CUnit unit = unit(this.units, this.units.size() + 1,
					type == FOOTMAN ? this.footman : type == ARCHER ? this.archer : this.paladin);
			unit.setSlot(this.units.size());
			this.named.put(name, unit);
		}
	}

	private List<String> names() {
		final List<String> names = new ArrayList<>();
		for (final CUnit unit : this.group) {
			this.named.forEach((name, other) -> {
				if (other == unit) {
					names.add(name);
				}
			});
		}
		return names;
	}

	private List<String> add(final String... names) {
		this.group.clear();
		for (final String name : names) {
			enumerate("GroupAddUnit", handle(this.group), handle(this.named.get(name)));
		}
		return names();
	}

	@Test
	void aUnitGoesBeforeTheFirstOfItsTypeWithAHigherPlaceElseToTheEnd() {
		make("a1", "a2");
		assertEquals(List.of("a1", "a2"), add("a1", "a2"));
		assertEquals(List.of("a1", "a2"), add("a2", "a1"));
		assertEquals(List.of("a1", "a2"), add("a2", "a1", "a2"));
	}

	@Test
	void aTypeCanBeTornApart() {
		make("a1", "b1", "a2");
		assertEquals(List.of("a1", "b1", "a2"), add("a1", "b1", "a2"));
	}

	@Test
	void aHeroGoesToTheFront() {
		make("a1", "H1", "H2");
		assertEquals(List.of("H1", "a1"), add("a1", "H1"));
		assertEquals(List.of("H1", "H2", "a1"), add("a1", "H2", "H1"));
		assertEquals(List.of("H2", "H1", "a1"), add("a1", "H1", "H2"));
	}

	@Test
	void theUnitsOfAPlayerStandByType() {
		make("a1", "a2", "b1", "b2");
		enumerate("GroupEnumUnitsOfPlayer", handle(this.group), handle(this.player), handle(null));
		assertEquals(List.of("b1", "b2", "a1", "a2"), names());
	}

	@Test
	void theUnitsOfAPlayerStandByTypeWhenTheTypesWereMadeInTurn() {
		make("a1", "b1", "a2", "b2");
		enumerate("GroupEnumUnitsOfPlayer", handle(this.group), handle(this.player), handle(filter(() -> { })));
		assertEquals(List.of(4, 3, 2, 1), this.offered);
		assertEquals(List.of("b1", "b2", "a1", "a2"), names());
	}

	private void place(final String name, final float x, final float y) throws ReflectiveOperationException {
		final CUnit unit = this.named.get(name);
		for (final String[] part : new String[][] { { "placement", "CUnitPlacementState" },
				{ "death", "CUnitDeathState" }, { "movement", "CUnitMovementState" } }) {
			TestObjects.set(unit, part[0],
					TestObjects.allocate(Class.forName(CUnit.class.getPackageName() + "." + part[1])));
		}
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit.getUnitType(), "collisionSize", 16f);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		this.simulation.getWorldCollision().addUnit(unit);
	}

	/** The cells of a search are taken as 128 wide, which is not measured; these units are far more apart. */
	@Test
	void aSearchOfAPlaceGoesFromSouthToNorthAndFromWestToEast() throws ReflectiveOperationException {
		TestObjects.set(this.simulation, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f));
		make("a1", "b1", "a2", "b2", "H1");
		place("a1", 1000, 1000);
		place("b1", 2000, 1000);
		place("a2", 3000, 1000);
		place("b2", 500, 2000);
		place("H1", 1000, 2000);
		final JassValue filter = handle(filter(() -> { }));
		enumerate("GroupEnumUnitsInRect", handle(this.group), handle(new Rectangle(0, 0, 4096, 4096)), filter);
		assertEquals(List.of(1, 2, 3, 4, 5), this.offered);
		assertEquals(List.of("H1", "a1", "b1", "a2", "b2"), names());

		enumerate("GroupEnumUnitsInRange", handle(this.group), RealJassValue.of(2000), RealJassValue.of(1000),
				RealJassValue.of(1000), filter);
		// a1 and a2 stand exactly at the range
		assertEquals(List.of(1, 2, 3), this.offered);
		assertEquals(List.of("a1", "b1", "a2"), names());

		enumerate("GroupEnumUnitsInRectCounted", handle(this.group), handle(new Rectangle(0, 0, 4096, 4096)), filter,
				IntegerJassValue.of(2));
		assertEquals(List.of("a1", "b1"), names());

		// a1 stands exactly on the west side
		enumerate("GroupEnumUnitsInRect", handle(this.group), handle(new Rectangle(1000, 500, 1500, 1000)), filter);
		assertEquals(List.of("b1"), names());
	}

	private static CUnitType type(final String name) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "legacyName", name);
		return type;
	}

	private CUnit unit(final List<CUnit> list, final int number, final CUnitType type) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", number);
		TestObjects.set(unit, "unitType", type);
		unit.setCreationOrder(number);
		unit.setSlot(-number);
		list.add(unit);
		return unit;
	}

	/** The units 1 to 4 have joined the game, 5 was made in this step. */
	private void fiveUnits() {
		unit(this.units, 1, this.footman);
		unit(this.units, 2, this.archer);
		unit(this.units, 3, this.footman);
		unit(this.units, 4, this.archer);
		unit(this.newUnits, 5, this.footman);
	}

	private JassValue handle(final Object value) {
		return new HandleJassValue(this.handle, value);
	}

	private TriggerBooleanExpression filter(final Runnable onEach) {
		return (globals, scope) -> {
			this.offered.add(CommonTriggerExecutionScope.of(scope).getFilterUnit().getHandleId());
			onEach.run();
			return true;
		};
	}

	private List<Integer> enumerate(final String nativeName, final JassValue... arguments) {
		this.offered.clear();
		this.program.getJassNativeManager().getUndeclaredNative(nativeName).call(Arrays.asList(arguments),
				this.program.getGlobalScope(), TestObjects.allocate(TriggerExecutionScope.class));
		final List<Integer> ids = new ArrayList<>();
		for (final CUnit unit : this.group) {
			ids.add(unit.getHandleId());
		}
		return ids;
	}

	@Test
	void theUnitsOfAPlayerAreOfferedNewestFirst() {
		fiveUnits();
		assertEquals(List.of(5, 4, 3, 2, 1), enumerate("GroupEnumUnitsOfPlayer", handle(this.group),
				handle(this.player), handle(filter(() -> { }))));
		assertEquals(List.of(5, 4, 3, 2, 1), this.offered);
	}

	@Test
	void aUnitTheFilterMakesDoesNotJoinTheSearch() {
		fiveUnits();
		enumerate("GroupEnumUnitsOfPlayer", handle(this.group), handle(this.player),
				handle(filter(() -> unit(this.newUnits, 10 + this.newUnits.size(), this.footman))));
		assertEquals(List.of(5, 4, 3, 2, 1), this.offered);
	}

	@Test
	void aCountedSearchKeepsTheNewestUnitsOfTheType() {
		fiveUnits();
		assertEquals(List.of(5, 3), enumerate("GroupEnumUnitsOfTypeCounted", handle(this.group),
				StringJassValue.of("footman"), handle(null), IntegerJassValue.of(2)));
		assertEquals(List.of(5, 3, 1), enumerate("GroupEnumUnitsOfType", handle(this.group),
				StringJassValue.of("footman"), handle(filter(() -> { }))));
		assertEquals(List.of(5, 3, 1), this.offered);
	}

	@Test
	void selectedUnitsAreOfferedNewestFirstWhateverOrderTheyWereSelectedIn() {
		fiveUnits();
		TestObjects.set(this.player.getSelection(), "units",
				new ArrayList<>(List.of(this.units.get(1), this.units.get(3), this.units.get(0))));
		enumerate("GroupEnumUnitsSelected", handle(this.group), handle(this.player), handle(filter(() -> { })));
		assertEquals(List.of(4, 2, 1), this.offered);
	}
}
