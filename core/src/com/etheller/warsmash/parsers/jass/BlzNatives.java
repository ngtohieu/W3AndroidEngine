package com.etheller.warsmash.parsers.jass;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptIconChange;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptIconChange.What;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericAliasedAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * The Blz natives that read and change the texts, icons and button places of abilities and items, the mana cost
 * and cooldown of one unit's ability, plus the few small ones around them. Level numbers are 1-based, except in
 * the ability tooltip natives, which count from 0; what each native does with a level it does not have, an empty text or a place off the card is measured against 1.29.
 */
final class BlzNatives {
	private static final String MISSING_TIP = "Tool tip missing!";
	private static final String MISSING_ICON = "ReplaceableTextures\\CommandButtons\\BTNTemp.blp";
	private static final int MAX_BUTTON_X = 3;
	private static final int MAX_BUTTON_Y = 2;

	private final JassProgram program;
	private final War3MapViewer viewer;
	private final CSimulation simulation;
	// The original keeps a button place it was given for a rawcode that has no ability data.
	private final Map<Integer, Integer> loosePlaceX = new HashMap<>();
	private final Map<Integer, Integer> loosePlaceY = new HashMap<>();
	private final Map<Integer, Integer> looseActivatedPlaceX = new HashMap<>();
	private final Map<Integer, Integer> looseActivatedPlaceY = new HashMap<>();

	private BlzNatives(final JassProgram program, final War3MapViewer viewer) {
		this.program = program;
		this.viewer = viewer;
		this.simulation = viewer.simulation;
	}

	static void register(final JassProgram program, final War3MapViewer viewer) {
		final BlzNatives natives = new BlzNatives(program, viewer);
		natives.registerAbilityTexts();
		natives.registerAbilityIconsAndPlaces();
		natives.registerAbilityCosts();
		natives.registerItems();
		natives.registerUnits();
		natives.registerPlayerAndInput();
		viewer.scriptUiState.setIconChangeRestore(natives::change);
	}

	private void add(final String name, final JassFunction function) {
		this.program.getJassNativeManager().createNative(name, function);
	}

	private static <T> T object(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(ObjectJassValueVisitor.<T>getInstance());
	}

	private static String string(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(StringJassValueVisitor.getInstance());
	}

	private static int integer(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(IntegerJassValueVisitor.getInstance());
	}

	private static float real(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private static StringJassValue text(final String value) {
		return new StringJassValue(value == null ? "" : value);
	}

	private AbilityUI abilityUI(final int rawcode) {
		final AbilityDataUI dataUI = this.viewer.getAbilityDataUI();
		return dataUI == null ? null : dataUI.getUI(new War3ID(rawcode));
	}

	private String mapString(final String value) {
		return value == null ? null : this.viewer.getGameUI().getTrigStr(value);
	}

	/**
	 * The tooltip natives count levels from 0 (0 is the first level), as the Reforged game does; a read with a level the
	 * ability does not have gives the last level's value.
	 */
	private static IconUI tooltipIcon(final List<IconUI> icons, final int level) {
		if (icons.isEmpty()) {
			return null;
		}
		return icons.get((level >= 0) && (level < icons.size()) ? level : icons.size() - 1);
	}

	/** A read with a level the ability does not have gives the last level's value. */
	private static IconUI levelIcon(final List<IconUI> icons, final int level) {
		if (icons.isEmpty()) {
			return null;
		}
		return icons.get((level >= 1) && (level <= icons.size()) ? level - 1 : icons.size() - 1);
	}

	private static String orMissing(final String tip) {
		return (tip == null) || tip.isEmpty() ? MISSING_TIP : tip;
	}

	private void registerAbilityTexts() {
		add("BlzGetAbilityTooltip", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			final IconUI icon = ui == null ? null : tooltipIcon(ui.getOnIconUIs(), integer(arguments, 1));
			return text(icon == null ? MISSING_TIP : orMissing(icon.getSharedToolTip()));
		});
		add("BlzGetAbilityExtendedTooltip", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			final IconUI icon = ui == null ? null : tooltipIcon(ui.getOnIconUIs(), integer(arguments, 1));
			return text(icon == null ? "" : icon.getUberTip());
		});
		// The learn and the off texts exist once per ability, so any level reads them.
		add("BlzGetAbilityResearchTooltip", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			return text(ui == null ? MISSING_TIP : orMissing(ui.getLearnIconUI().getSharedToolTip()));
		});
		add("BlzGetAbilityResearchExtendedTooltip", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			return text(ui == null ? "" : ui.getLearnIconUI().getUberTip());
		});
		add("BlzGetAbilityActivatedTooltip", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			final IconUI icon = ui == null ? null : levelIcon(ui.getOffIconUIs(), 1);
			return text(icon == null ? MISSING_TIP : orMissing(icon.getSharedToolTip()));
		});
		add("BlzGetAbilityActivatedExtendedTooltip", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			final IconUI icon = ui == null ? null : levelIcon(ui.getOffIconUIs(), 1);
			return text(icon == null ? "" : icon.getUberTip());
		});

		addAbilityText("BlzSetAbilityTooltip", What.TOOLTIP);
		addAbilityText("BlzSetAbilityExtendedTooltip", What.EXTENDED_TOOLTIP);
		addAbilityText("BlzSetAbilityResearchTooltip", What.RESEARCH_TOOLTIP);
		addAbilityText("BlzSetAbilityResearchExtendedTooltip", What.RESEARCH_EXTENDED_TOOLTIP);
		addAbilityText("BlzSetAbilityActivatedTooltip", What.ACTIVATED_TOOLTIP);
		addAbilityText("BlzSetAbilityActivatedExtendedTooltip", What.ACTIVATED_EXTENDED_TOOLTIP);
	}

	private void addAbilityText(final String name, final What what) {
		add(name, (arguments, globalScope, triggerScope) -> {
			final String tip = mapString(string(arguments, 1));
			if ((tip != null) && !tip.isEmpty()) {
				change(ScriptIconChange.text(what, integer(arguments, 0), integer(arguments, 2), tip));
			}
			return null;
		});
	}

	/** What a script changes here belongs to the interface, so a saved game keeps it apart from the simulation. */
	private void change(final ScriptIconChange change) {
		if (apply(change)) {
			this.viewer.scriptUiState.addIconChange(change);
		}
	}

	private boolean apply(final ScriptIconChange change) {
		switch (change.what) {
		case ICON:
		case ACTIVATED_ICON:
			return setIcons(abilityUI(change.id), change.text, change.what == What.ACTIVATED_ICON);
		case PLACE_X:
		case PLACE_Y:
		case ACTIVATED_PLACE_X:
		case ACTIVATED_PLACE_Y:
			return setPlace(change.id, change.place,
					(change.what == What.PLACE_Y) || (change.what == What.ACTIVATED_PLACE_Y),
					(change.what == What.ACTIVATED_PLACE_X) || (change.what == What.ACTIVATED_PLACE_Y));
		case ITEM_NAME:
		case ITEM_DESCRIPTION:
		case ITEM_TOOLTIP:
		case ITEM_EXTENDED_TOOLTIP:
		case ITEM_ICON:
			return applyToItem(change);
		default:
			return applyAbilityText(change);
		}
	}

	private boolean applyAbilityText(final ScriptIconChange change) {
		final AbilityUI ui = abilityUI(change.id);
		if ((ui == null) || (change.level < 0)) {
			return false;
		}
		switch (change.what) {
		case TOOLTIP:
		case EXTENDED_TOOLTIP:
			// only a level the ability has
			if (change.level >= ui.getLevelCount()) {
				return false;
			}
			if (change.what == What.TOOLTIP) {
				ui.getOnIconUIs().get(change.level).setToolTip(change.text);
			}
			else {
				ui.getOnIconUIs().get(change.level).setUberTip(change.text);
			}
			return true;
		case RESEARCH_TOOLTIP:
			if (change.level != 0) {
				return false;
			}
			ui.getLearnIconUI().setToolTip(change.text);
			return true;
		case RESEARCH_EXTENDED_TOOLTIP:
			if (change.level != 0) {
				return false;
			}
			ui.getLearnIconUI().setUberTip(change.text);
			return true;
		// Measured: only an ability that already has an off text takes a new one (a toggle such as Immolation).
		case ACTIVATED_TOOLTIP:
			if ((change.level != 0) || ui.getOffIconUIs().isEmpty()
					|| orMissing(ui.getOffIconUIs().get(0).getSharedToolTip()).equals(MISSING_TIP)) {
				return false;
			}
			for (final IconUI icon : ui.getOffIconUIs()) {
				icon.setToolTip(change.text);
			}
			return true;
		default:
			if ((change.level != 0) || ui.getOffIconUIs().isEmpty()
					|| ui.getOffIconUIs().get(0).getUberTip().isEmpty()) {
				return false;
			}
			for (final IconUI icon : ui.getOffIconUIs()) {
				icon.setUberTip(change.text);
			}
			return true;
		}
	}

	private void registerAbilityIconsAndPlaces() {
		add("BlzGetAbilityIcon", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			final IconUI icon = ui == null ? null : levelIcon(ui.getOnIconUIs(), 1);
			return text(icon == null ? MISSING_ICON : iconPath(icon));
		});
		add("BlzGetAbilityActivatedIcon", (arguments, globalScope, triggerScope) -> {
			final AbilityUI ui = abilityUI(integer(arguments, 0));
			final IconUI icon = ui == null ? null : levelIcon(ui.getOffIconUIs(), 1);
			return text(icon == null ? MISSING_ICON : iconPath(icon));
		});
		add("BlzSetAbilityIcon", (arguments, globalScope, triggerScope) -> {
			change(ScriptIconChange.text(What.ICON, integer(arguments, 0), 0, string(arguments, 1)));
			return null;
		});
		add("BlzSetAbilityActivatedIcon", (arguments, globalScope, triggerScope) -> {
			change(ScriptIconChange.text(What.ACTIVATED_ICON, integer(arguments, 0), 0, string(arguments, 1)));
			return null;
		});

		add("BlzGetAbilityPosX", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(place(integer(arguments, 0), false, false)));
		add("BlzGetAbilityPosY", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(place(integer(arguments, 0), true, false)));
		add("BlzGetAbilityActivatedPosX", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(place(integer(arguments, 0), false, true)));
		add("BlzGetAbilityActivatedPosY", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(place(integer(arguments, 0), true, true)));
		add("BlzSetAbilityPosX", (arguments, globalScope, triggerScope) -> {
			change(ScriptIconChange.place(What.PLACE_X, integer(arguments, 0), integer(arguments, 1)));
			return null;
		});
		add("BlzSetAbilityPosY", (arguments, globalScope, triggerScope) -> {
			change(ScriptIconChange.place(What.PLACE_Y, integer(arguments, 0), integer(arguments, 1)));
			return null;
		});
		add("BlzSetAbilityActivatedPosX", (arguments, globalScope, triggerScope) -> {
			change(ScriptIconChange.place(What.ACTIVATED_PLACE_X, integer(arguments, 0), integer(arguments, 1)));
			return null;
		});
		add("BlzSetAbilityActivatedPosY", (arguments, globalScope, triggerScope) -> {
			change(ScriptIconChange.place(What.ACTIVATED_PLACE_Y, integer(arguments, 0), integer(arguments, 1)));
			return null;
		});
	}

	private static String iconPath(final IconUI icon) {
		final String path = icon.getSharedIconPath();
		return (path == null) || path.isEmpty() ? MISSING_ICON : path;
	}

	private boolean setIcons(final AbilityUI ui, final String path, final boolean activated) {
		if ((ui == null) || (path == null) || path.isEmpty()) {
			return false;
		}
		final AbilityDataUI dataUI = this.viewer.getAbilityDataUI();
		for (final IconUI icon : activated ? ui.getOffIconUIs() : ui.getOnIconUIs()) {
			dataUI.setIconPath(icon, path);
		}
		return true;
	}

	private int place(final int rawcode, final boolean y, final boolean activated) {
		final AbilityUI ui = abilityUI(rawcode);
		if (ui != null) {
			final IconUI icon = levelIcon(activated ? ui.getOffIconUIs() : ui.getOnIconUIs(), 1);
			if (icon != null) {
				return y ? icon.getButtonPositionY() : icon.getButtonPositionX();
			}
		}
		final Map<Integer, Integer> loose = activated ? (y ? this.looseActivatedPlaceY : this.looseActivatedPlaceX)
				: (y ? this.loosePlaceY : this.loosePlaceX);
		return loose.getOrDefault(rawcode, 0);
	}

	private boolean setPlace(final int rawcode, final int value, final boolean y, final boolean activated) {
		if ((value < 0) || (value > (y ? MAX_BUTTON_Y : MAX_BUTTON_X))) {
			return false;
		}
		final AbilityUI ui = abilityUI(rawcode);
		if (ui == null) {
			(activated ? (y ? this.looseActivatedPlaceY : this.looseActivatedPlaceX)
					: (y ? this.loosePlaceY : this.loosePlaceX)).put(rawcode, value);
			return true;
		}
		for (final IconUI icon : activated ? ui.getOffIconUIs() : ui.getOnIconUIs()) {
			if (y) {
				icon.setButtonPositionY(value);
			}
			else {
				icon.setButtonPositionX(value);
			}
		}
		return true;
	}

	private int levelCount(final int rawcode) {
		return Math.max(0, this.simulation.getAbilityData().getLevelCount(new War3ID(rawcode)));
	}

	private GameObject abilityData(final int rawcode) {
		return this.viewer.getAllObjectData().getAbilities().get(new War3ID(rawcode));
	}

	private int dataManaCost(final int rawcode, final int level) {
		final GameObject data = abilityData(rawcode);
		if ((data == null) || (level < 1) || (level > levelCount(rawcode))) {
			return 0;
		}
		return data.getFieldAsInteger(AbilityFields.MANA_COST + level, 0);
	}

	private float dataCooldown(final int rawcode, final int level) {
		final GameObject data = abilityData(rawcode);
		if ((data == null) || (level < 1) || (level > levelCount(rawcode))) {
			return 0;
		}
		return data.getFieldAsFloat(AbilityFields.COOLDOWN + level, 0);
	}

	private AbstractGenericAliasedAbility levelingAbility(final CUnit unit, final int rawcode) {
		if ((unit == null) || unit.isRemovedFromGame()) {
			return null;
		}
		final CAbility ability = unit.getAbilityByRawcode(new War3ID(rawcode));
		return ability instanceof AbstractGenericAliasedAbility ? (AbstractGenericAliasedAbility) ability : null;
	}

	private void registerAbilityCosts() {
		add("BlzGetAbilityManaCost", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(dataManaCost(integer(arguments, 0), integer(arguments, 1))));
		add("BlzGetAbilityCooldown", (arguments, globalScope, triggerScope) -> RealJassValue
				.of(dataCooldown(integer(arguments, 0), integer(arguments, 1))));
		add("BlzGetUnitAbilityManaCost", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			final int rawcode = integer(arguments, 1);
			final int level = integer(arguments, 2);
			if (!hasAbility(unit, rawcode)) {
				return IntegerJassValue.ZERO;
			}
			final AbstractGenericAliasedAbility ability = levelingAbility(unit, rawcode);
			final Integer override = ability == null ? null : ability.getManaCostOverride(level);
			return IntegerJassValue.of(override != null ? override : dataManaCost(rawcode, level));
		});
		add("BlzGetUnitAbilityCooldown", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			final int rawcode = integer(arguments, 1);
			final int level = integer(arguments, 2);
			if (!hasAbility(unit, rawcode)) {
				return RealJassValue.ZERO;
			}
			final AbstractGenericAliasedAbility ability = levelingAbility(unit, rawcode);
			final Float override = ability == null ? null : ability.getCooldownOverride(level);
			return RealJassValue.of(override != null ? override : dataCooldown(rawcode, level));
		});
		// Measured: a level the ability does not have is ignored, a negative mana cost reads 0 and a negative
		// cooldown reads back as given (casting treats it as none).
		add("BlzSetUnitAbilityManaCost", (arguments, globalScope, triggerScope) -> {
			final AbstractGenericAliasedAbility ability = levelingAbility(object(arguments, 0), integer(arguments, 1));
			final int level = integer(arguments, 2);
			if ((ability != null) && (level >= 1) && (level <= levelCount(integer(arguments, 1)))) {
				ability.overrideManaCost(level, Math.max(0, integer(arguments, 3)));
			}
			return null;
		});
		add("BlzSetUnitAbilityCooldown", (arguments, globalScope, triggerScope) -> {
			final AbstractGenericAliasedAbility ability = levelingAbility(object(arguments, 0), integer(arguments, 1));
			final int level = integer(arguments, 2);
			if ((ability != null) && (level >= 1) && (level <= levelCount(integer(arguments, 1)))) {
				ability.overrideCooldown(level, real(arguments, 3));
			}
			return null;
		});
	}

	private static CommonTriggerExecutionScope mouseScope(final TriggerExecutionScope triggerScope) {
		if (triggerScope instanceof CommonTriggerExecutionScope) {
			final CommonTriggerExecutionScope scope = (CommonTriggerExecutionScope) triggerScope;
			final JassGameEventsWar3 event = scope.getTriggerEventId();
			if ((event == JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN)
					|| (event == JassGameEventsWar3.EVENT_PLAYER_MOUSE_UP)
					|| (event == JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE)) {
				return scope;
			}
		}
		return null;
	}

	private boolean hasAbility(final CUnit unit, final int rawcode) {
		return (unit != null) && !unit.isRemovedFromGame() && (unit.getAbilityByRawcode(new War3ID(rawcode)) != null);
	}

	/**
	 * Items share what the original keeps per item type: a name, text or icon set on one item shows on every item of
	 * its type, and (measured) an empty text is accepted.
	 */
	private ItemUI itemUI(final CItem item) {
		final AbilityDataUI dataUI = this.viewer.getAbilityDataUI();
		return (item == null) || (dataUI == null) ? null
				: dataUI.getItemUI(item.getTypeId());
	}

	private void registerItems() {
		add("BlzGetItemDescription", (arguments, globalScope, triggerScope) -> {
			final CItem item = object(arguments, 0);
			final ItemUI ui = itemUI(item);
			return text(ui == null ? "" : item.getDescriptionOverride() != null ? item.getDescriptionOverride()
					: ui.getDescription());
		});
		add("BlzGetItemTooltip", (arguments, globalScope, triggerScope) -> {
			final ItemUI ui = itemUI(object(arguments, 0));
			return text(ui == null ? "" : ui.getIconUI().getSharedToolTip());
		});
		add("BlzGetItemExtendedTooltip", (arguments, globalScope, triggerScope) -> {
			final ItemUI ui = itemUI(object(arguments, 0));
			return text(ui == null ? "" : ui.getIconUI().getUberTip());
		});
		add("BlzGetItemIconPath", (arguments, globalScope, triggerScope) -> {
			final ItemUI ui = itemUI(object(arguments, 0));
			return text(ui == null ? "" : ui.getIconUI().getSharedIconPath());
		});
		addItemText("BlzSetItemName", What.ITEM_NAME);
		addItemText("BlzSetItemDescription", What.ITEM_DESCRIPTION);
		addItemText("BlzSetItemTooltip", What.ITEM_TOOLTIP);
		addItemText("BlzSetItemExtendedTooltip", What.ITEM_EXTENDED_TOOLTIP);
		add("BlzSetItemIconPath", (arguments, globalScope, triggerScope) -> {
			final CItem item = object(arguments, 0);
			final String path = string(arguments, 1);
			if ((item != null) && (path != null) && !path.isEmpty()) {
				change(ScriptIconChange.text(What.ITEM_ICON, item.getTypeId().getValue(), 0, path));
			}
			return null;
		});
	}

	private void addItemText(final String name, final What what) {
		add(name, (arguments, globalScope, triggerScope) -> {
			final CItem item = object(arguments, 0);
			if (item != null) {
				change(ScriptIconChange.text(what, item.getTypeId().getValue(), 0,
						nonNull(mapString(string(arguments, 1)))));
			}
			return null;
		});
	}

	private boolean applyToItem(final ScriptIconChange change) {
		final AbilityDataUI dataUI = this.viewer.getAbilityDataUI();
		final ItemUI ui = dataUI == null ? null : dataUI.getItemUI(new War3ID(change.id));
		if (ui == null) {
			return false;
		}
		switch (change.what) {
		case ITEM_NAME:
			ui.setName(change.text);
			break;
		case ITEM_DESCRIPTION:
			ui.setDescription(change.text);
			break;
		case ITEM_TOOLTIP:
			ui.getIconUI().setToolTip(change.text);
			break;
		case ITEM_EXTENDED_TOOLTIP:
			ui.getIconUI().setUberTip(change.text);
			break;
		default:
			dataUI.setIconPath(ui.getIconUI(), change.text);
			ui.setItemIconPathForDragging(ui.getIconUI().getIconPath());
			break;
		}
		return true;
	}

	private static String nonNull(final String value) {
		return value == null ? "" : value;
	}

	private void registerUnits() {
		// Measured: the value is the unit's fly height; a unit on the ground reads 0 whatever the terrain height.
		add("BlzGetLocalUnitZ", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			return RealJassValue.of((unit == null) || unit.isRemovedFromGame() ? 0 : this.simulation.getFlyHeightGoal(unit));
		});
		// The unit type's armor sound material, numbered like the uarm field; not the defense type.
		add("BlzGetUnitArmorType", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			return IntegerJassValue.of((unit == null) || unit.isRemovedFromGame() ? 0
					: ObjectFieldNatives.armorTypeIndex(unit.getArmorType()));
		});
		add("BlzGetUnitMovementType", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			return IntegerJassValue.of((unit == null) || unit.isRemovedFromGame() ? 0 : unit.getScriptMovementType());
		});
		add("BlzSetUnitMovementType", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			if ((unit != null) && !unit.isRemovedFromGame()) {
				unit.setScriptMovementType(integer(arguments, 1));
			}
			return null;
		});
		add("BlzDeleteHeroAbility", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			if ((unit == null) || unit.isRemovedFromGame()) {
				return null;
			}
			final CAbility ability = unit.getAbilityByRawcode(new War3ID(integer(arguments, 1)));
			if (ability != null) {
				final CAbilityHero hero = unit.getHeroData();
				if (hero != null) {
					hero.deleteAbility(this.simulation, unit, ability);
				}
				else {
					unit.remove(this.simulation, ability);
				}
			}
			return null;
		});
		add("BlzUnitInterruptAttack", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			if ((unit != null) && !unit.isRemovedFromGame()) {
				unit.interruptAttack(this.simulation);
			}
			return null;
		});
	}

	private void registerPlayerAndInput() {
		add("BlzDecPlayerTechResearched", (arguments, globalScope, triggerScope) -> {
			final CPlayer player = object(arguments, 0);
			final War3ID tech = new War3ID(integer(arguments, 1));
			if ((player != null) && (this.simulation.getUpgradeData().getType(tech) != null)) {
				player.decTechResearched(this.simulation, tech, integer(arguments, 2));
				this.simulation.flushRequirementUpdates();
			}
			return null;
		});
		// Measured: ConvertMouseButtonType keeps one value per number (0 and numbers past 3 included), and the
		// mouse getters read 0 and null outside a mouse event.
		add("ConvertMouseButtonType", (arguments, globalScope, triggerScope) -> {
			final HandleJassType type = globalScope.getHandleType("mousebuttontype");
			return type.getUnknownEnumValue(integer(arguments, 0));
		});
		add("BlzGetTriggerPlayerMouseX", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope mouse = mouseScope(triggerScope);
			return mouse == null ? RealJassValue.ZERO : RealJassValue.of(mouse.getMouseX());
		});
		add("BlzGetTriggerPlayerMouseY", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope mouse = mouseScope(triggerScope);
			return mouse == null ? RealJassValue.ZERO : RealJassValue.of(mouse.getMouseY());
		});
		add("BlzGetTriggerPlayerMousePosition", (arguments, globalScope, triggerScope) -> {
			final HandleJassType locationType = globalScope.getHandleType("location");
			final CommonTriggerExecutionScope mouse = mouseScope(triggerScope);
			return mouse == null ? locationType.getNullValue()
					: new HandleJassValue(locationType, new AbilityPointTarget(mouse.getMouseX(), mouse.getMouseY()));
		});
		// A move has no button.
		add("BlzGetTriggerPlayerMouseButton", (arguments, globalScope, triggerScope) -> {
			final HandleJassType type = globalScope.getHandleType("mousebuttontype");
			final CommonTriggerExecutionScope mouse = mouseScope(triggerScope);
			return (mouse == null) || (mouse.getMouseButton() == 0) ? type.getNullValue()
					: type.getUnknownEnumValue(mouse.getMouseButton());
		});
		add("AutomationTestStart", (arguments, globalScope, triggerScope) -> null);
		add("AutomationTestEnd", (arguments, globalScope, triggerScope) -> null);
	}
}
