package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;

/** The texts, icons and button places a script gave abilities and items are there again in a loaded game. */
class ScriptIconChangeTest {
	private static final War3ID ABILITY = War3ID.fromString("Atst");
	private static final War3ID ITEM = War3ID.fromString("xi01");

	private static final class World {
		private final NativeTestWorld world = new NativeTestWorld();
		private final JassValue item;

		World() throws Exception {
			final Object data = this.world.viewer.getAbilityDataUI();
			final HashMap<War3ID, AbilityUI> abilities = new HashMap<>();
			abilities.put(ABILITY, new AbilityUI(icon(), new ArrayList<>(Arrays.asList(icon(), icon())),
					Collections.singletonList(icon()), null, null, null, null, null, null, null, null, null, true));
			TestObjects.set(data, "rawcodeToUI", abilities);
			TestObjects.set(data, "unbuiltAbilityAliases", new HashMap<>());
			final HashMap<War3ID, ItemUI> items = new HashMap<>();
			items.put(ITEM, new ItemUI(icon(), "name", "description", "drag.blp"));
			TestObjects.set(data, "rawcodeToItemUI", items);
			TestObjects.set(data, "disabledPrefix", "");
			final com.etheller.warsmash.parsers.fdf.GameUI gameUI = TestObjects
					.allocate(com.etheller.warsmash.parsers.fdf.GameUI.class);
			TestObjects.set(gameUI, "skin", new com.etheller.warsmash.units.Element("Default",
					new com.etheller.warsmash.units.DataTable(com.etheller.warsmash.util.StringBundle.EMPTY)));
			TestObjects.set(data, "gameUI", gameUI);
			final CItem ring = this.world.game.createItem(ITEM, 700, 700);
			this.item = new HandleJassValue(new HandleJassType(null, "item"), ring);
		}

		private static IconUI icon() {
			return new IconUI(new IconTexture(null, "own.blp"), new IconTexture(null, "DISown.blp"), 0, 0, "tip",
					"long tip", 'A');
		}

		private JassValue call(final String name, final JassValue... arguments) {
			final JassFunction function = this.world.program.getJassNativeManager().getUndeclaredNative(name);
			return function.call(Arrays.asList(arguments), this.world.program.getGlobalScope(),
					TriggerExecutionScope.EMPTY);
		}

		private SavedInterfaceState save() {
			final SavedInterfaceState state = new SavedInterfaceState();
			TestObjects.call(this.world.viewer.scriptUiState, "capture", new Class<?>[] { SavedInterfaceState.class },
					state);
			return state;
		}

		private World loaded() throws Exception {
			final World loaded = new World();
			// what a game of the test viewer has not got
			final SavedInterfaceState state = save();
			state.commandButtonEffects = null;
			TestObjects.call(loaded.world.viewer.scriptUiState, "restore", new Class<?>[] { SavedInterfaceState.class },
					state);
			return loaded;
		}

		private List<String> readBack() {
			final IntegerJassValue ability = IntegerJassValue.of(ABILITY.getValue());
			final IntegerJassValue loose = IntegerJassValue.of(War3ID.fromString("Anon").getValue());
			final List<String> read = new ArrayList<>();
			for (final String name : new String[] { "Tooltip", "ExtendedTooltip", "ResearchTooltip",
					"ResearchExtendedTooltip", "ActivatedTooltip", "ActivatedExtendedTooltip" }) {
				for (int level = 0; level < 2; level++) {
					read.add(call("BlzGetAbility" + name, ability, IntegerJassValue.of(level))
							.visit(StringJassValueVisitor.getInstance()));
				}
			}
			for (final String name : new String[] { "Icon", "ActivatedIcon" }) {
				read.add(call("BlzGetAbility" + name, ability).visit(StringJassValueVisitor.getInstance()));
			}
			for (final String name : new String[] { "PosX", "PosY", "ActivatedPosX", "ActivatedPosY" }) {
				read.add(name + call("BlzGetAbility" + name, ability).visit(IntegerJassValueVisitor.getInstance()));
				read.add(name + call("BlzGetAbility" + name, loose).visit(IntegerJassValueVisitor.getInstance()));
			}
			for (final String name : new String[] { "Description", "Tooltip", "ExtendedTooltip", "IconPath" }) {
				read.add(call("BlzGetItem" + name, this.item).visit(StringJassValueVisitor.getInstance()));
			}
			read.add(this.world.viewer.getAbilityDataUI().getItemUI(ITEM).getName());
			return read;
		}

		private void set() {
			final IntegerJassValue ability = IntegerJassValue.of(ABILITY.getValue());
			final IntegerJassValue loose = IntegerJassValue.of(War3ID.fromString("Anon").getValue());
			for (final String name : new String[] { "Tooltip", "ExtendedTooltip", "ResearchTooltip",
					"ResearchExtendedTooltip", "ActivatedTooltip", "ActivatedExtendedTooltip" }) {
				for (int level = -1; level < 3; level++) {
					call("BlzSetAbility" + name, ability, StringJassValue.of("before"), IntegerJassValue.of(level));
					call("BlzSetAbility" + name, ability, StringJassValue.of(name + level), IntegerJassValue.of(level));
					call("BlzSetAbility" + name, ability, StringJassValue.of(""), IntegerJassValue.of(level));
				}
			}
			call("BlzSetAbilityIcon", ability, StringJassValue.of("new.blp"));
			call("BlzSetAbilityActivatedIcon", ability, StringJassValue.of("off.blp"));
			int place = 0;
			for (final String name : new String[] { "PosX", "PosY", "ActivatedPosX", "ActivatedPosY" }) {
				call("BlzSetAbility" + name, ability, IntegerJassValue.of(1 + (place % 2)));
				call("BlzSetAbility" + name, ability, IntegerJassValue.of(9));
				call("BlzSetAbility" + name, loose, IntegerJassValue.of(2 - (place++ % 2)));
			}
			for (final String name : new String[] { "Name", "Description", "Tooltip", "ExtendedTooltip", "IconPath" }) {
				call("BlzSetItem" + name, this.item, StringJassValue.of("item " + name));
			}
		}
	}

	@Test
	void whatAScriptChangedIsThereAfterALoad() throws Exception {
		final World saved = new World();
		final List<String> before = saved.readBack();
		saved.set();
		final List<String> set = saved.readBack();
		assertEquals(Arrays.asList("Tooltip0", "Tooltip1", "ExtendedTooltip0", "ExtendedTooltip1", "ResearchTooltip0",
				"ResearchTooltip0", "ResearchExtendedTooltip0", "ResearchExtendedTooltip0", "ActivatedTooltip0",
				"ActivatedTooltip0", "ActivatedExtendedTooltip0", "ActivatedExtendedTooltip0", "new.blp", "off.blp",
				"PosX1", "PosX2", "PosY2", "PosY1", "ActivatedPosX1", "ActivatedPosX2", "ActivatedPosY2",
				"ActivatedPosY1", "item Description", "item Tooltip", "item ExtendedTooltip", "item IconPath",
				"item Name"), set);
		final World loaded = saved.loaded();
		assertEquals(set, loaded.readBack());
		// and again after the loaded game is saved
		assertEquals(set, loaded.loaded().readBack());
		assertEquals(before, new World().readBack());
	}

	@Test
	void aTextSetOverAndOverIsKeptOnce() throws Exception {
		final World world = new World();
		for (int i = 0; i < 1000; i++) {
			world.set();
		}
		assertEquals(23, world.save().iconChanges.size());
	}
}
