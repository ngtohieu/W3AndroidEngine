package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.OrderButtonUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityOrderButtonJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/**
 * A script string that was never assigned reaches an order button native as null: it is an empty text or no key, and
 * the button and its drawn copy keep working.
 */
class OrderButtonNullTextTest {
	private final JassProgram program = new JassProgram();
	private final HandleJassType handle;
	private final COrderButton button = new COrderButton(852000);
	private final OrderButtonUI peer = new OrderButtonUI();
	private final List<String> failures = new ArrayList<>();
	private final Map<War3ID, ItemUI> items = new HashMap<>();

	OrderButtonNullTextTest() throws Exception {
		final GlobalScope globals = this.program.getGlobalScope();
		final AbilityDataUI abilityDataUI = TestObjects.allocate(AbilityDataUI.class);
		final ConcurrentHashMap<COrderButton, OrderButtonUI> peers = new ConcurrentHashMap<>();
		peers.put(this.button, this.peer);
		TestObjects.set(abilityDataUI, "buttonToRenderPeer", peers);
		TestObjects.set(abilityDataUI, "rawcodeToItemUI", this.items);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "abilityDataUI", abilityDataUI);
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "war3MapViewer", viewer);
		TestObjects.set(environment, "gameUI", TestObjects.allocate(GameUI.class));
		final AbilityBehaviorNatives natives = new AbilityBehaviorNatives(environment);
		for (int attempt = 0;; attempt++) {
			try {
				natives.register();
				break;
			}
			catch (final RuntimeException exc) {
				final String message = String.valueOf(exc.getMessage());
				if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
					throw exc;
				}
				globals.loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
			}
		}
		this.handle = globals.getHandleType("handle");
	}

	/** Calls the native with the button and a script string that is null, empty or a text. */
	private void call(final String name, final Object target, final JassValue text) {
		callNative(name, new HandleJassValue(this.handle, target), text);
	}

	private JassValue callNative(final String name, final JassValue... values) {
		final JassFunction function = this.program.getJassNativeManager().getUndeclaredNative(name);
		final List<JassValue> arguments = new ArrayList<>(Arrays.asList(values));
		try {
			return function.call(arguments, this.program.getGlobalScope(), TestObjects.allocate(TriggerExecutionScope.class));
		}
		catch (final RuntimeException exc) {
			this.failures.add(name + " " + exc);
			return null;
		}
	}

	@Test
	void nullTipsAreEmptyAndKeepTheButton() {
		this.button.setTip("old");
		this.button.setUberTip("old");
		call("SetOrderButtonToolTip", this.button, null);
		call("SetOrderButtonUberTip", this.button, null);
		assertEquals("", this.button.getTip());
		assertEquals("", this.button.getUberTip());
		assertEquals("", this.peer.getTip());
		assertEquals("", this.peer.getUberTip());
		call("SetOrderButtonToolTip", this.button, StringJassValue.of("Tip"));
		assertEquals("Tip", this.button.getTip());
		assertEquals("Tip", this.peer.getTip());
		assertEquals(List.of(), this.failures);
	}

	@Test
	void theIconOfAnItemTypeIsOneAButtonTakes() {
		final IconTexture icon = new IconTexture(null, "");
		this.items.put(War3ID.fromString("I000"),
				new ItemUI(new IconUI(icon, icon, 2, 1, "Buy it", "It helps", 'B'), "Item", "", ""));
		final JassValue itemIcon = callNative("GetItemIconUI", IntegerJassValue.of(War3ID.fromString("I000").getValue()));
		callNative("SetOrderButtonByIconUI", new HandleJassValue(this.handle, this.button), itemIcon);
		assertEquals(List.of(), this.failures);
		assertEquals("Buy it", this.button.getTip());
		assertEquals("It helps", this.button.getUberTip());
		assertEquals('B', this.button.getHotkey());
		assertEquals(2, this.button.getButtonPositionX());
		assertEquals("Buy it", this.peer.getTip());
		// an item type there is none of has no icon, and the button stays as it is
		callNative("SetOrderButtonByIconUI", new HandleJassValue(this.handle, this.button),
				callNative("GetItemIconUI", IntegerJassValue.of(War3ID.fromString("I001").getValue())));
		assertEquals(List.of(), this.failures);
		assertEquals("Buy it", this.button.getTip());
	}

	@Test
	void noKeyIsNoHotkey() {
		this.button.setHotkey('Q');
		call("SetOrderButtonHotKey", this.button, null);
		assertEquals('\0', this.button.getHotkey());
		assertEquals('\0', this.peer.getHotkey());
		this.button.setHotkey('Q');
		call("SetOrderButtonHotKey", this.button, StringJassValue.of(""));
		assertEquals('\0', this.button.getHotkey());
		call("SetOrderButtonHotKey", this.button, StringJassValue.of("WX"));
		assertEquals('W', this.button.getHotkey());
		assertEquals('W', this.peer.getHotkey());
		assertEquals(List.of(), this.failures);
	}

	@Test
	void nullIconPathAndNullButtonDoNotFail() {
		call("SetOrderButtonIconPath", this.button, null);
		assertNull(this.peer.getIcon());
		assertNull(this.peer.getIconDisabled());
		call("SetOrderButtonIconPath", null, StringJassValue.of("Icons"));
		call("SetOrderButtonToolTip", null, null);
		assertEquals(List.of(), this.failures);
	}

	@Test
	void nullFailMessagesReachTheReceiversAsEmptyKeys() {
		final String[] keys = new String[2];
		final CAbilityOrderButtonJass ability = TestObjects.allocate(CAbilityOrderButtonJass.class);
		TestObjects.set(ability, "usableReceiver", receiver(AbilityActivationReceiver.class, "activationCheckFailed", keys, 0));
		TestObjects.set(ability, "targetReceiver", receiver(AbilityTargetCheckReceiver.class, "targetCheckFailed", keys, 1));
		call("FailUsableCheckWithMessage", ability, null);
		call("FailTargetCheckWithMessage", ability, null);
		assertEquals("", keys[0]);
		assertEquals("", keys[1]);
		assertEquals(List.of(), this.failures);
	}

	/** A receiver that keeps the key it is told failed; the rest of it does nothing. */
	private static Object receiver(final Class<?> type, final String method, final String[] keys, final int slot) {
		return java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, called, arguments) -> {
					if (called.getName().equals(method)) {
						keys[slot] = (String) arguments[0];
					}
					return null;
				});
	}
}
