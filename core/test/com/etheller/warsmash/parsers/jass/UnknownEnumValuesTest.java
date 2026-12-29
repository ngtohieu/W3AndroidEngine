package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CGameType;

/** Enum values the engine has no constant for are kept as the script gave them. */
class UnknownEnumValuesTest {
	private JassProgram program;
	private War3MapConfig config;
	private HandleJassType gameType;
	private HandleJassType controlType;
	private HandleJassType playerType;

	@BeforeEach
	void registerNatives() {
		this.program = new JassProgram();
		this.config = new War3MapConfig(28);
		this.gameType = this.program.getGlobalScope().registerHandleType("gametype");
		this.controlType = this.program.getGlobalScope().registerHandleType("mapcontrol");
		this.playerType = this.program.getGlobalScope().registerHandleType("player");
		ConfigNatives.register(this.program, this.config, null, this.gameType, null, null, null, null, null,
				this.playerType, null, this.controlType, null, this.config, HandleIdAllocator::new, null);
	}

	private static JassValue call(final JassProgram program, final String name, final JassValue... arguments) {
		final List<JassValue> values = new ArrayList<>(Arrays.asList(arguments));
		return program.getJassNativeManager().getUndeclaredNative(name).call(values, program.getGlobalScope(),
				TriggerExecutionScope.EMPTY);
	}

	private static JassValue enumValue(final HandleJassType type, final Object known, final int value) {
		return CommonNatives.enumValue(type, known, value);
	}

	private JassValue type(final int bits) {
		return enumValue(this.gameType, CGameType.getById(bits), bits);
	}

	private void support(final int bits, final boolean supported) {
		call(this.program, "SetGameTypeSupported", type(bits), BooleanJassValue.of(supported));
	}

	private boolean isSupported(final int bits) {
		return call(this.program, "IsGameTypeSupported", type(bits)).visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void anyGameTypeBitCanBeSetAndCleared() {
		assertFalse(isSupported(1024));
		support(1024, true);
		assertTrue(isSupported(1024));
		assertTrue(isSupported(1024 | 2048));
		assertFalse(isSupported(2048));
		assertFalse(isSupported(CGameType.MELEE.getId()));
		support(1024 | 2048, false);
		assertFalse(isSupported(1024));
		support(Integer.MIN_VALUE, true);
		assertTrue(isSupported(Integer.MIN_VALUE));
	}

	@Test
	void aMixedGameTypeSetsAndClearsEachOfItsBits() {
		support(CGameType.FFA.getId() | CGameType.BLIZ.getId() | 1024, true);
		assertTrue(isSupported(CGameType.FFA.getId()));
		assertTrue(isSupported(CGameType.BLIZ.getId()));
		assertTrue(isSupported(1024));
		assertFalse(isSupported(CGameType.MELEE.getId()));
		support(CGameType.FFA.getId() | 1024, false);
		assertFalse(isSupported(CGameType.FFA.getId() | 1024));
		assertTrue(isSupported(CGameType.BLIZ.getId()));
		support(0, true);
		assertFalse(isSupported(0));
	}

	private int controllerOf(final Object player) {
		final CHandle controller = call(this.program, "GetPlayerController",
				new HandleJassValue(this.playerType, player)).visit(ObjectJassValueVisitor.<CHandle>getInstance());
		return controller.getHandleId();
	}

	private void setController(final CBasePlayer player, final int value) {
		call(this.program, "SetPlayerController", new HandleJassValue(this.playerType, player),
				CommonNatives.enumValue(this.controlType, CMapControl.VALUES, value));
	}

	@Test
	void aPlayerReadsBackAControllerThatDoesNotExist() {
		final CBasePlayer player = this.config.getPlayer(3);
		setController(player, CMapControl.USER.ordinal());
		setController(player, 9);
		assertEquals(9, controllerOf(player));
		assertSame(CMapControl.USER, player.getController());
		// The game's player starts with what the config function set.
		assertEquals(9, controllerOf(new CPlayer(null, new float[2], player, null)));
		assertEquals(CMapControl.NONE.ordinal(), controllerOf(this.config.getPlayer(4)));
		assertEquals(CMapControl.NONE.ordinal(), controllerOf(null));

		setController(player, CMapControl.COMPUTER.ordinal());
		assertEquals(CMapControl.COMPUTER.ordinal(), controllerOf(player));
	}

	@Test
	void aPlayerKeepsASkinThatIsNoRace() {
		final CBasePlayer player = this.config.getPlayer(3);
		final JassValue who = new HandleJassValue(this.playerType, player);
		call(this.program, "SetPlayerRaceSkin", who, enumValue(this.gameType, null, 128));
		assertEquals(128, player.getRaceSkin().getBitMaskValue());
		call(this.program, "SetPlayerRaceSkin", who, enumValue(this.gameType, null, 64));
		assertNull(player.getRaceSkin());
	}

	@Test
	void aFogModifierOfAStateThatDoesNotExistIsMadeAndRunsWithoutChangingTheFog() throws Exception {
		final JassProgram game = NativeNullHandlesTest.registerNatives();
		final HandleJassType handle = game.getGlobalScope().getHandleType("handle");
		final CPlayer player = ((CSimulation) NativeNullHandlesTest.instanceOf(CSimulation.class)).getPlayer(0);
		final JassValue owner = new HandleJassValue(handle, player);
		final JassValue state = handle.getUnknownEnumValue(3);
		final JassValue zero = RealJassValue.of(0);
		final JassValue radius = RealJassValue.of(512);
		final JassValue on = BooleanJassValue.of(true);
		final JassValue[] modifiers = {
				call(game, "CreateFogModifierRect", owner, state,
						new HandleJassValue(handle, new com.badlogic.gdx.math.Rectangle(0, 0, 512, 512)), on, on),
				call(game, "CreateFogModifierRadius", owner, state, zero, zero, radius, on, on),
				call(game, "CreateFogModifierRadiusLoc", owner, state,
						new HandleJassValue(handle, new AbilityPointTarget(0, 0)), radius, on, on) };
		for (final JassValue modifier : modifiers) {
			assertNotNull(modifier.visit(ObjectJassValueVisitor.getInstance()));
			// Nothing here gives the test player a fog of war: a modifier that touched it would fail.
			call(game, "FogModifierStart", modifier);
			call(game, "FogModifierStop", modifier);
			call(game, "DestroyFogModifier", modifier);
		}
	}

	@Test
	void settingTheFogToAStateThatDoesNotExistChangesNothing() throws Exception {
		final JassProgram game = NativeNullHandlesTest.registerNatives();
		final HandleJassType handle = game.getGlobalScope().getHandleType("handle");
		final CPlayer player = ((CSimulation) NativeNullHandlesTest.instanceOf(CSimulation.class)).getPlayer(0);
		final JassValue owner = new HandleJassValue(handle, player);
		final JassValue state = handle.getUnknownEnumValue(3);
		final JassValue zero = RealJassValue.of(0);
		final JassValue radius = RealJassValue.of(512);
		for (final boolean shared : new boolean[] { false, true }) {
			final JassValue on = BooleanJassValue.of(shared);
			// Nothing here gives the test player a fog of war: a change of it would fail.
			call(game, "SetFogStateRect", owner, state,
					new HandleJassValue(handle, new com.badlogic.gdx.math.Rectangle(0, 0, 512, 512)), on);
			call(game, "SetFogStateRadius", owner, state, zero, zero, radius, on);
			call(game, "SetFogStateRadiusLoc", owner, state, new HandleJassValue(handle, new AbilityPointTarget(0, 0)),
					radius, on);
		}
	}
}
