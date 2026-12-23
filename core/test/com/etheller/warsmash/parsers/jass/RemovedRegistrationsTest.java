package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.jass.triggers.TriggerEventHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/** What each native that registers an event gives a script, RemoveTriggerEvent takes. */
class RemovedRegistrationsTest {
	/** They give the script nothing to remove; the second one registers nothing either. */
	private static final List<String> GIVE_NOTHING = Arrays.asList("DzTriggerRegisterSyncData",
			"TriggerRegisterFilterUnitEvent");

	/** A script may register these on the machine of one player only: they take no id the others would not take. */
	private static final List<String> OF_ONE_MACHINE = Arrays.asList("BlzTriggerRegisterFrameEvent",
			"BlzTriggerRegisterPlayerKeyEvent", "BlzTriggerRegisterPlayerSyncEvent", "TriggerRegisterPlayerChatEvent",
			"TriggerRegisterUnitInRange");

	private final NativeTestWorld world;
	private final Map<String, Object[]> arguments = new HashMap<>();

	RemovedRegistrationsTest() throws Exception {
		this.world = new NativeTestWorld(true);
		final CPlayer player = this.world.game.getPlayer(0);
		final CUnit unit = this.world.game.createUnit(War3ID.fromString("x001"), 0, 600, 600, 270);
		final CTrackable trackable = new CTrackable("", 0, 0, 0);
		final CScriptDialog dialog = new CScriptDialog(this.world.program.getGlobalScope(), null, null);
		takes("TriggerRegisterVariableEvent", "own", CLimitOp.EQUAL, 1f);
		takes("TriggerRegisterTimerEvent", 5f, false);
		takes("TriggerRegisterTimerExpireEvent", new CTimerJass(7));
		takes("TriggerRegisterGameStateEvent", CGameState.TIME_OF_DAY, CLimitOp.EQUAL, 20f);
		takes("TriggerRegisterUnitStateEvent", unit, CUnitState.LIFE, CLimitOp.EQUAL, 20f);
		takes("TriggerRegisterDialogEvent", dialog);
		takes("TriggerRegisterDialogButtonEvent", new CScriptDialogButton(null, null, "own", 0));
		takes("TriggerRegisterGameEvent", JassGameEventsWar3.EVENT_GAME_LOADED);
		takes("TriggerRegisterEnterRegion", new CRegion(), null);
		takes("TriggerRegisterLeaveRegion", new CRegion(), null);
		takes("TriggerRegisterCommandEvent", War3ID.fromString("AHds").getValue(), "divineshield");
		takes("TriggerRegisterUpgradeCommandEvent", War3ID.fromString("Rx01").getValue());
		takes("TriggerRegisterTrackableHitEvent", trackable);
		takes("TriggerRegisterTrackableTrackEvent", trackable);
		takes("TriggerRegisterPlayerEvent", player, JassGameEventsWar3.EVENT_PLAYER_LEAVE);
		takes("TriggerRegisterPlayerStateEvent", player, CPlayerState.RESOURCE_GOLD, CLimitOp.EQUAL, 20f);
		takes("TriggerRegisterPlayerAllianceChange", player, CAllianceType.HELP_REQUEST);
		takes("TriggerRegisterPlayerUnitEvent", player, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, null);
		takes("TriggerRegisterPlayerChatEvent", player, "-go", false);
		takes("TriggerRegisterDeathEvent", unit);
		takes("TriggerRegisterUnitEvent", unit, JassGameEventsWar3.EVENT_UNIT_DEATH);
		takes("TriggerRegisterUnitInRange", unit, 300f, null);
		takes("TriggerRegisterOnTick");
		takes("TriggerRegisterOnUnitTick", unit);
		takes("BlzTriggerRegisterPlayerSyncEvent", player, "own", false);
		takes("BlzTriggerRegisterPlayerKeyEvent", player, new ConvertedConstant("oskeytype", 65), 0, true);
		takes("BlzTriggerRegisterFrameEvent", new SimpleFrame("Frame", null), new ConvertedConstant("frameeventtype", 1));
	}

	private void takes(final String name, final Object... rest) {
		this.arguments.put(name, rest);
	}

	private JassValue call(final String name, final Object first, final Object... rest) {
		final List<JassValue> values = new ArrayList<>(Arrays.asList(value(first)));
		for (final Object argument : rest) {
			values.add(value(argument));
		}
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	private JassValue value(final Object value) {
		if (value instanceof Integer) {
			return IntegerJassValue.of((Integer) value);
		}
		if (value instanceof Float) {
			return RealJassValue.of((Float) value);
		}
		if (value instanceof Boolean) {
			return BooleanJassValue.of((Boolean) value);
		}
		if (value instanceof String) {
			return new StringJassValue((String) value);
		}
		return new HandleJassValue(this.world.program.getGlobalScope().getHandleType("handle"), value);
	}

	private static int eventsOf(final Trigger trigger) {
		final Object events = TestObjects.get(trigger, "events");
		return events == null ? 0 : events instanceof Collection ? ((Collection<?>) events).size() : 1;
	}

	@Test
	void everyRegistrationCanBeTakenBack() {
		final TreeSet<String> registering = new TreeSet<>();
		for (final String name : this.world.program.getJassNativeManager().getUndeclaredNativeNames()) {
			if (name.contains("TriggerRegister") && !GIVE_NOTHING.contains(name)) {
				registering.add(name);
			}
		}
		assertEquals(new TreeSet<>(this.arguments.keySet()), registering, "a new one belongs in the list of this test");
		for (final String name : registering) {
			final Trigger trigger = new Trigger();
			final HandleIdAllocator ids = this.world.game.getHandleIdAllocator();
			for (final boolean savedByAnEarlierVersion : new boolean[] { false, true }) {
				final int next = ids.getNextHandleId();
				final Object given = call(name, trigger, this.arguments.get(name))
						.visit(ObjectJassValueVisitor.getInstance());
				assertTrue(given instanceof TriggerEventHandle, name + " gives " + given);
				assertEquals(OF_ONE_MACHINE.contains(name), ids.getNextHandleId() == next, name);
				assertEquals(OF_ONE_MACHINE.contains(name) ? next : ((TriggerEventHandle) given).getHandleId(),
						ids.handleIdOf(given), name);
				assertEquals(1, eventsOf(trigger), name);
				call("RemoveTriggerEvent", trigger, savedByAnEarlierVersion ? TestObjects.get(given, "event") : given);
				assertEquals(0, eventsOf(trigger), name);
			}
		}
	}
}
