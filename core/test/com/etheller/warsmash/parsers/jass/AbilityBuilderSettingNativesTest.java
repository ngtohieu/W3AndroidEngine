package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation.TimeOfDayEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityOrderButtonJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.event.ABTimeOfDayEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialConfigFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderSpecialDisplayFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.DataFieldLetter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeysEnum;

import net.warsmash.parsers.jass.SmashJassParser;

/** The ability scripts' natives that set up a configuration, called by a script and read back as an ability does. */
class AbilityBuilderSettingNativesTest {
	private static final int CAST_ID = 7;
	private static final String CONDITION_TYPES = "type boolexpr extends handle\ntype conditionfunc extends boolexpr\n";

	private JassProgram program;
	private GlobalScope globals;
	private CSimulation game;
	private final Map<String, Object> localStore = new HashMap<>();

	@BeforeEach
	void registerNatives() throws Exception {
		this.program = NativeNullHandlesTest.registerNatives();
		this.globals = this.program.getGlobalScope();
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "globalScope", this.globals);
		TestObjects.set(this.game, "timeOfDayVariableEvents", new ArrayList<TimeOfDayEvent>());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
	}

	/** The declaration as a script has it. */
	private static String textOf(final NativeDeclaration declaration) {
		final List<String> parameters = new ArrayList<>();
		for (int i = 0; i < declaration.types.size(); i++) {
			parameters.add(declaration.types.get(i) + " " + declaration.parameterNames.get(i));
		}
		return "native " + declaration.name + " takes "
				+ (parameters.isEmpty() ? "nothing" : String.join(", ", parameters)) + " returns "
				+ declaration.returnType + "\n";
	}

	/** The script, after the declarations of the natives it calls. */
	private void load(final String script) throws Exception {
		final StringBuilder text = new StringBuilder(CONDITION_TYPES + "native Condition takes code func returns conditionfunc\n");
		for (final NativeDeclaration declaration : NativeRegistryDeclarationsTest.gameDeclarations()) {
			if (script.contains(declaration.name + "(")) {
				text.append(textOf(declaration));
			}
		}
		new SmashJassParser(new StringReader(text + script)).scanAndParse("abilities.j", this.program);
		this.program.initialize();
	}

	private void run(final String function) {
		final JassThread thread = this.globals.createThread(function, Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		this.globals.runThreadUntilCompletion(thread);
	}

	private AbilityBuilderConfiguration configure(final String... settings) throws Exception {
		load(String.join("\n", //
				"globals", //
				"    abilitybuilderconfiguration conf = null", //
				"    integer acquired = 0", //
				"endglobals", //
				"function Yes takes nothing returns boolean", //
				"    return GetTriggerCastId() == " + CAST_ID, //
				"endfunction", //
				"function Number takes nothing returns integer", //
				"    return 100 + GetTriggerCastId()", //
				"endfunction", //
				"function Id takes nothing returns integer", //
				"    return 'hfoo'", //
				"endfunction", //
				"function Acquire takes nothing returns nothing", //
				"    set acquired = acquired + GetTriggerCastId()", //
				"endfunction", //
				"function define takes nothing returns nothing", //
				"    set conf = CreateAbilityBuilderConfiguration()", //
				"    " + String.join("\n    ", settings), //
				"endfunction", //
				""));
		run("define");
		return this.globals.getGlobal("conf").visit(ObjectJassValueVisitor.<AbilityBuilderConfiguration>getInstance());
	}

	private void assertYes(final ABBooleanCallback callback) {
		assertNotNull(callback);
		assertTrue(callback.callback(this.game, null, this.localStore, CAST_ID));
		assertFalse(callback.callback(this.game, null, this.localStore, CAST_ID + 1));
	}

	@Test
	void conditionsOfTheDisplayFields() throws Exception {
		final AbilityBuilderSpecialDisplayFields fields = configure( //
				"call SetABConfShowOnAndOffIcons(conf, Condition(function Yes))", //
				"call SetABConfHideAreaCursor(conf, Condition(function Yes))", //
				"call SetABConfInstantCast(conf, Condition(function Yes))", //
				"call SetABConfCastlessNoTarget(conf, Condition(function Yes))", //
				"call SetABConfToggleable(conf, Condition(function Yes))", //
				"call SetABConfCastToggleOff(conf, Condition(function Yes))", //
				"call SetABConfSeparateOnAndOff(conf, Condition(function Yes))").getDisplayFields();
		assertYes(fields.getShowOnAndOffIcons());
		assertYes(fields.getHideAreaCursor());
		assertYes(fields.getInstantCast());
		assertYes(fields.getCastlessNoTarget());
		assertYes(fields.getToggleable());
		assertYes(fields.getCastToggleOff());
		assertYes(fields.getSeparateOnAndOff());
	}

	/** The abilities ask these two without the game, which is then the one of their local store. */
	@Test
	void conditionsAskedWithoutTheGame() throws Exception {
		final AbilityBuilderSpecialDisplayFields fields = configure( //
				"call SetABConfInstantCast(conf, Condition(function Yes))", //
				"call SetABConfCastlessNoTarget(conf, Condition(function Yes))").getDisplayFields();
		this.localStore.put(ABLocalStoreKeys.GAME, this.game);
		assertTrue(fields.getInstantCast().callback(null, null, this.localStore, CAST_ID));
		assertTrue(fields.getCastlessNoTarget().callback(null, null, this.localStore, CAST_ID));
	}

	@Test
	void numbersAndIds() throws Exception {
		final AbilityBuilderConfiguration conf = configure( //
				"call SetABConfFoodCost(conf, IntExpr(function Number))", //
				"call SetABConfGoldCost(conf, IntExpr(function Number))", //
				"call SetABConfLumberCost(conf, IntExpr(function Number))", //
				"call SetABConfAlternateUnitID(conf, IntExpr(function Id))", //
				"call SetABConfBufferManaRequired(conf, IntExpr(function Number))", //
				"call SetABConfManaDrainedPerSecond(conf, IntExpr(function Number))", //
				"call SetABConfPairAbilityId(conf, IntExpr(function Id))", //
				"call SetABConfPairUnitId(conf, IntExpr(function Id))");
		final AbilityBuilderSpecialDisplayFields display = conf.getDisplayFields();
		final AbilityBuilderSpecialConfigFields special = conf.getSpecialFields();
		assertEquals(107, display.getFoodCost().callback(this.game, null, this.localStore, CAST_ID));
		assertEquals(107, display.getGoldCost().callback(this.game, null, this.localStore, CAST_ID));
		assertEquals(107, display.getLumberCost().callback(this.game, null, this.localStore, CAST_ID));
		assertEquals(107, special.getBufferManaRequired().callback(this.game, null, this.localStore, CAST_ID));
		assertEquals(107, special.getManaDrainedPerSecond().callback(this.game, null, this.localStore, CAST_ID));
		final War3ID footman = War3ID.fromString("hfoo");
		assertEquals(footman, display.getAlternateUnitId().callback(this.game, null, this.localStore, CAST_ID));
		assertEquals(footman, special.getPairAbilityId().callback(this.game, null, this.localStore, CAST_ID));
		assertEquals(footman, special.getPairUnitId().callback(this.game, null, this.localStore, CAST_ID));
	}

	@Test
	void conditionListsAndTheAcquireAction() throws Exception {
		final AbilityBuilderSpecialConfigFields fields = configure( //
				"call SetABConfPointTargeted(conf, Condition(function Yes))", //
				"call SetABConfTargetedSpell(conf, Condition(function Yes))", //
				"call SetABConfAutoAcquireTarget(conf, function Acquire)").getSpecialFields();
		assertEquals(1, fields.getPointTargeted().size());
		assertYes(fields.getPointTargeted().get(0));
		assertEquals(1, fields.getTargetedSpell().size());
		assertYes(fields.getTargetedSpell().get(0));
		assertEquals(1, fields.getAutoAquireTarget().size());
		fields.getAutoAquireTarget().get(0).runAction(this.game, null, this.localStore, CAST_ID);
		assertEquals(CAST_ID, this.globals.getGlobal("acquired").visit(IntegerJassValueVisitor.getInstance()));
	}

	@Test
	void errorMessagesByTheirKey() throws Exception {
		final AbilityBuilderSpecialConfigFields fields = configure( //
				"call SetABConfPairUnitTypeError(conf, \"Coupletarget\")", //
				"call SetABConfCantTargetError(conf, \"Notthisunit\")", //
				"call SetABConfCantPairError(conf, \"Cantfindcoupletarget\")", //
				"call SetABConfCantPairOffError(conf, \"UNABLE_TO_FIND_COUPLE_TARGET\")").getSpecialFields();
		assertEquals(CommandStringErrorKeysEnum.UNABLE_TO_MERGE_WITH_THAT_UNIT, fields.getPairUnitTypeError());
		assertEquals(CommandStringErrorKeysEnum.UNABLE_TO_TARGET_THIS_UNIT, fields.getCantTargetError());
		assertEquals(CommandStringErrorKeysEnum.UNABLE_TO_FIND_COUPLE_TARGET, fields.getCantPairError());
		assertEquals(CommandStringErrorKeysEnum.UNABLE_TO_FIND_COUPLE_TARGET, fields.getCantPairOffError());
	}

	@Test
	void anUnknownErrorMessageIsReportedOnceAndLeavesTheFieldAsItWas() throws Exception {
		DataErrors.clear();
		final AbilityBuilderSpecialConfigFields fields = configure( //
				"call SetABConfCantTargetError(conf, \"Notthisunit\")", //
				"call SetABConfCantTargetError(conf, \"Nosuchkey\")", //
				"call SetABConfCantPairError(conf, \"Nosuchkey\")").getSpecialFields();
		assertEquals(CommandStringErrorKeysEnum.UNABLE_TO_TARGET_THIS_UNIT, fields.getCantTargetError());
		assertNull(fields.getCantPairError());
		assertEquals(Arrays.asList("unknown id: command string error key Nosuchkey"), DataErrors.entries());
		DataErrors.clear();
	}

	@Test
	void nullChangesNothing() throws Exception {
		final AbilityBuilderConfiguration conf = configure( //
				"call SetABConfFoodCost(null, IntExpr(function Number))", //
				"call SetABConfInstantCast(null, Condition(function Yes))", //
				"call SetABConfAutoAcquireTarget(null, function Acquire)", //
				"call SetABConfCantPairError(null, \"Notthisunit\")", //
				"call SetABConfFoodCost(conf, null)", //
				"call SetABConfInstantCast(conf, null)", //
				"call SetABConfPointTargeted(conf, null)", //
				"call SetABConfAutoAcquireTarget(conf, null)", //
				"call SetABConfCantPairError(conf, null)");
		assertNull(conf.getDisplayFields());
		assertNull(conf.getSpecialFields());
	}

	private JassValue call(final String name, final JassValue... arguments) {
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.globals, TriggerExecutionScope.EMPTY);
	}

	private JassValue handle(final Object object) {
		return new HandleJassValue(this.globals.getHandleType("handle"), object);
	}

	@Test
	void aLevelsDataAsAnId() {
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, 0, 0, Collections.emptyList(), Collections.emptyList(), 0,
				Arrays.asList("hfoo", "", "-"), War3ID.NONE, Collections.emptyList());
		final int[] expected = { War3ID.fromString("hfoo").getValue(), 0, 0 };
		for (int i = 0; i < expected.length; i++) {
			assertEquals(expected[i], call("GetAbilityTypeLevelDataID", handle(Collections.singletonList(level)),
					IntegerJassValue.of(0), handle(DataFieldLetter.VALUES[i])).visit(IntegerJassValueVisitor.getInstance()));
		}
		assertEquals(0, call("GetAbilityTypeLevelDataID", handle(null), IntegerJassValue.of(0),
				handle(DataFieldLetter.VALUES[0])).visit(IntegerJassValueVisitor.getInstance()));
	}

	private static ABTimeOfDayEvent timeOfDayEvent(final String equalityId) {
		return new ABTimeOfDayEvent(null, null, null, 0, Collections.emptyList(), 6, 18, equalityId);
	}

	@Test
	void aUniqueTimeOfDayEventIsRegisteredOnce() throws Exception {
		// The natives of this program work on the simulation the other native tests share.
		final Field world = NativeNullHandlesTest.class.getDeclaredField("world");
		world.setAccessible(true);
		final CSimulation simulation = (CSimulation) TestObjects.get(world.get(null), "simulation");
		TestObjects.set(simulation, "timeOfDayVariableEvents", new ArrayList<TimeOfDayEvent>());
		call("RegisterUniqueABTimeOfDayEvent", handle(timeOfDayEvent("night")));
		call("RegisterUniqueABTimeOfDayEvent", handle(timeOfDayEvent("night")));
		call("RegisterUniqueABTimeOfDayEvent", handle(timeOfDayEvent("day")));
		call("RegisterUniqueABTimeOfDayEvent", handle(null));
		assertEquals(Arrays.asList(timeOfDayEvent("night"), timeOfDayEvent("day")),
				TestObjects.get(simulation, "timeOfDayVariableEvents"));
	}

	@Test
	void aUsableCheckFailsWithTheTechMaximum() throws Exception {
		final List<String> calls = new ArrayList<>();
		final CAbilityOrderButtonJass button = new CAbilityOrderButtonJass(1, 0);
		TestObjects.set(button, "usableReceiver",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { AbilityActivationReceiver.class },
						(proxy, method, arguments) -> {
							calls.add(method.getName());
							return null;
						}));
		call("FailUsableCheckTechMaxReached", handle(button));
		call("FailUsableCheckTechMaxReached", handle(null));
		assertEquals(Arrays.asList("techtreeMaximumReached"), calls);
	}

	@Test
	void theInterfaceScriptRunsItsTriggers() throws Exception {
		final JassProgram interfaceProgram = NativeRegistryDeclarationsTest.registerInterfaceNatives();
		final StringBuilder text = new StringBuilder(CONDITION_TYPES);
		for (final NativeDeclaration declaration : NativeDeclaration.inScript("common.jui")) {
			if (Arrays.asList("CreateTrigger", "TriggerAddCondition", "TriggerAddAction", "TriggerEvaluate",
					"TriggerExecute", "Condition").contains(declaration.name)) {
				text.append(textOf(declaration));
			}
		}
		text.append(String.join("\n", //
				"globals", //
				"    trigger t = null", //
				"    integer runs = 0", //
				"    boolean open = false", //
				"    boolean closed = true", //
				"    boolean none = true", //
				"endglobals", //
				"function IsOpen takes nothing returns boolean", //
				"    return open", //
				"endfunction", //
				"function Act takes nothing returns nothing", //
				"    set runs = runs + 1", //
				"endfunction", //
				"function main takes nothing returns nothing", //
				"    set t = CreateTrigger()", //
				"    call TriggerAddCondition(t, Condition(function IsOpen))", //
				"    call TriggerAddAction(t, function Act)", //
				"    set closed = TriggerEvaluate(t)", //
				"    call TriggerExecute(t)", //
				"    set open = true", //
				"    set open = TriggerEvaluate(t)", //
				"    set none = TriggerEvaluate(null)", //
				"    call TriggerExecute(null)", //
				"endfunction", //
				""));
		new SmashJassParser(new StringReader(text.toString())).scanAndParse("interface.jui", interfaceProgram);
		interfaceProgram.initialize();
		final GlobalScope scope = interfaceProgram.getGlobalScope();
		scope.runThreadUntilCompletion(scope.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		assertEquals(1, scope.getGlobal("runs").visit(IntegerJassValueVisitor.getInstance()));
		assertFalse(scope.getGlobal("closed").visit(BooleanJassValueVisitor.getInstance()));
		assertTrue(scope.getGlobal("open").visit(BooleanJassValueVisitor.getInstance()));
		assertFalse(scope.getGlobal("none").visit(BooleanJassValueVisitor.getInstance()));
	}
}
