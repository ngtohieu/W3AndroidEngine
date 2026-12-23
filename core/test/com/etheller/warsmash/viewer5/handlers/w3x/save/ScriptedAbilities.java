package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Copies of one ability under ids of their own, as a map makes them, and a script that changes them while they work. */
class ScriptedAbilities extends BehaviorSpells {
	static final String CARRIER = "v0c1";
	static final String HERO_CARRIER = "Vh01";
	static final String BUILDING_CARRIER = "v0b1";
	/** The item that has the first copy. */
	static final String ITEM = "xi01";
	private static final String[] NUMBERS = { "DataA", "DataB", "DataC", "DataD", "DataE", "DataF", "DataG", "DataH", "Area",
			"Rng", "Dur", "HeroDur", "Cool", "Cost", "Cast" };
	private static final String[] TEXTS = { "BuffID", "EfctID", "UnitID", "targs" };

	private static final String CASTS = "castpt=0.1\ncastbsw=0.1\npropWin=180\nturnrate=3";

	final String id;
	private final Map<String, Map<String, String>> copies = new TreeMap<>();

	ScriptedAbilities(final String id) {
		super(id, PARTNERS.getOrDefault(id, "Amim"), "Amim", "Aply");
		this.id = id;
	}

	/** Every ability code the engine knows. */
	static List<String> everyId() throws java.io.IOException {
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(KINDS.keySet());
		return ids;
	}

	/** The rows of the ability, those of a second level twice the first where they are whole numbers. */
	private static Map<String, String> row(final String id) {
		final String described = "\n" + (KINDS.containsKey(id) ? new BehaviorSpells(id) : new BuiltInSpells(id)).abilities();
		final int start = described.indexOf("\n[" + id + "]") + 1;
		final int end = described.indexOf("\n[", start);
		final Map<String, String> made = new TreeMap<>();
		for (final String line : described.substring(start, end < 0 ? described.length() : end).split("\n")) {
			final int is = line.indexOf('=');
			if (is > 0) {
				made.put(line.substring(0, is), line.substring(is + 1));
			}
		}
		if (!KINDS.containsKey(id)) {
			for (final Map.Entry<String, String> field : new ArrayList<>(made.entrySet())) {
				if (field.getKey().endsWith("1")) {
					made.put(field.getKey().replaceAll("1$", "2"), field.getKey().startsWith("Data") && field.getValue().matches("\\d+")
							? String.valueOf(2 * Integer.parseInt(field.getValue()))
							: field.getValue());
				}
			}
		}
		made.put("levels", "2");
		return made;
	}

	/** A copy with other values in some fields: field, value, field, value and so on. */
	ScriptedAbilities copy(final String alias, final String... changes) {
		final Map<String, String> made = row(this.id);
		for (int i = 0; i < changes.length; i += 2) {
			made.put(changes[i], changes[i + 1]);
		}
		this.copies.put(alias, made);
		return this;
	}

	@Override
	String units() {
		// a form that has the ability has the copy that is played
		final String usual = this.copies.isEmpty() ? super.units()
				: super.units().replace("abilList=" + this.id, "abilList=" + this.copies.keySet().iterator().next());
		return usual + type(BuiltInSpells.UNDEAD, "type=undead,summoned", "race=undead")
				+ type(BuiltInSpells.HALL, "isbldg=1", "type=townhall")
				+ type(CARRIER, CASTS) + type(BUILDING_CARRIER, CASTS, "isbldg=1")
				+ type(HERO_CARRIER, CASTS, "abilList=AInv", "STR=22", "AGI=13", "INT=17", "Primary=STR", "Propernames=First",
						"nameCount=1");
	}

	@Override
	String items() {
		return this.copies.isEmpty() ? "" : "[" + ITEM + "]\nHP=75\ndroppable=1\nusable=1\nLevel=1\nclass=Permanent\nabilList="
				+ this.copies.keySet().iterator().next() + "\n";
	}

	@Override
	String destructables() {
		return super.destructables() + "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
	}

	@Override
	String abilities() {
		final StringBuilder text = new StringBuilder(super.abilities());
		if (text.indexOf("[AInv]") < 0) {
			text.append("\n[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n");
		}
		if (!KINDS.containsKey(this.id)) {
			text.append("\n[").append(this.id).append("]\n");
			row(this.id).forEach((field, value) -> text.append(field).append('=').append(value).append('\n'));
		}
		this.copies.forEach((alias, made) -> {
			text.append("\n[").append(alias).append("]\n");
			made.forEach((field, value) -> text.append(field).append('=').append(value).append('\n'));
		});
		return text.toString();
	}

	@Override
	String script() {
		return String.join("\n", "", "type ability extends handle", "type abilityreallevelfield extends handle",
				"type abilitystringlevelfield extends handle", "type abilityintegerlevelfield extends handle", "native Convert takes integer i returns abilityreallevelfield",
				"native SetUnitAbilityLevel takes unit u, integer id, integer level returns integer",
				"native IncUnitAbilityLevel takes unit u, integer id returns integer",
				"native UnitAddAbility takes unit u, integer id returns boolean",
				"native UnitRemoveAbility takes unit u, integer id returns boolean",
				"native UnitMakeAbilityPermanent takes unit u, boolean permanent, integer id returns boolean",
				"native SetPlayerAbilityAvailable takes player p, integer id, boolean avail returns nothing",
				"native BlzGetUnitAbility takes unit u, integer id returns ability",
				"native ConvertAbilityRealLevelField takes integer i returns abilityreallevelfield",
				"native BlzSetAbilityRealLevelField takes ability a, abilityreallevelfield f, integer level, real value returns boolean",
				"native BlzSetAbilityStringLevelField takes ability a, abilitystringlevelfield f, integer level, string value returns boolean",
				"native ConvertAbilityStringLevelField takes integer i returns abilitystringlevelfield",
				"native BlzSetAbilityIntegerLevelField takes ability a, abilityintegerlevelfield f, integer level, integer value returns boolean",
				"native ConvertAbilityIntegerLevelField takes integer i returns abilityintegerlevelfield",
				function("Learn", "call UnitAddAbility(u, id)"), function("Level", "call SetUnitAbilityLevel(u, id, R2I(value))"),
				function("Raise", "call IncUnitAbilityLevel(u, id)"), function("Forget", "call UnitRemoveAbility(u, id)"),
				function("Keep", "call UnitMakeAbilityPermanent(u, value > 0, id)"),
				function("Allow", "call SetPlayerAbilityAvailable(Player(0), id, value > 0)"),
				function("Text", "local string text = \"\"", "if value > 0 then", "set text = \"Bzzz,x004\"", "endif",
						"call BlzSetAbilityStringLevelField(BlzGetUnitAbility(u, id), ConvertAbilityStringLevelField(field), 0, text)",
						"call BlzSetAbilityStringLevelField(BlzGetUnitAbility(u, id), ConvertAbilityStringLevelField(field), 1, text)"),
				function("Whole",
						"call BlzSetAbilityIntegerLevelField(BlzGetUnitAbility(u, id), ConvertAbilityIntegerLevelField(field), 0, R2I(value))"),
				function("Change",
						"call BlzSetAbilityRealLevelField(BlzGetUnitAbility(u, id), ConvertAbilityRealLevelField(field), 0, value)",
						"call BlzSetAbilityRealLevelField(BlzGetUnitAbility(u, id), ConvertAbilityRealLevelField(field), 1, value)"),
				"").replace("type ability extends", "native R2I takes real r returns integer\ntype ability extends");
	}

	private static String function(final String name, final String... body) {
		return "function " + name + " takes unit u, integer id, integer field, real value returns nothing\n"
				+ String.join("\n", body) + "\nendfunction";
	}

	static void call(final ContinuedGame game, final String function, final CUnit unit, final String id, final String field,
			final float value) {
		final GlobalScope scope = game.game.getGlobalScope();
		final List<JassValue> arguments = Arrays.asList(
				new HandleJassValue((HandleJassType) scope.parseType("unit"), unit),
				IntegerJassValue.of(War3ID.fromString(id).getValue()),
				IntegerJassValue.of(field == null ? 0 : War3ID.fromString(field).getValue()), RealJassValue.of(value));
		scope.runThreadUntilCompletion(scope.createThread(function, arguments, TriggerExecutionScope.EMPTY));
	}

	private static String meta(final int field) {
		return String.format("f%03d", field);
	}

	/** Every number of the ability at both of its levels that much larger. */
	void change(final ContinuedGame game, final CUnit unit, final String alias, final float times) {
		final Map<String, String> row = this.copies.get(alias);
		for (int i = 0; i < NUMBERS.length; i++) {
			final String value = row.getOrDefault(NUMBERS[i] + 1, "");
			if (value.matches("-?\\d+(\\.\\d+)?")) {
				call(game, "Change", unit, alias, meta(i), Float.parseFloat(value) * times);
			}
		}
	}

	/** Every text of the ability another one, or empty. */
	static void write(final ContinuedGame game, final CUnit unit, final String alias, final boolean empty) {
		for (int i = 0; i < TEXTS.length; i++) {
			call(game, "Text", unit, alias, meta(NUMBERS.length + i), empty ? 0 : 1);
		}
	}

	/** Every number of the ability at its first level this one, but for the durations: without one a buff never ends. */
	static void set(final ContinuedGame game, final CUnit unit, final String alias, final int value) {
		for (int i = 0; i < NUMBERS.length; i++) {
			if (!NUMBERS[i].endsWith("Dur")) {
				call(game, "Whole", unit, alias, meta(i), value);
			}
		}
	}

	/** The fields of abilities are found through a table of the game's data; these are rows of its form. */
	static ContinuedGame withFields(final ContinuedGame game) {
		final String[] columns = { "ID", "field", "slk", "index", "repeat", "data", "type" };
		final int rows = NUMBERS.length + TEXTS.length;
		final StringBuilder table = new StringBuilder("ID;PWXL;N;E\nB;X7;Y" + (rows + 1) + ";D0\n");
		for (int y = 0; y <= rows; y++) {
			String[] row = columns;
			if (y > NUMBERS.length) {
				row = new String[] { meta(y - 1), TEXTS[y - 1 - NUMBERS.length], "AbilityData", "-1", "4", "0", "string" };
			}
			else if (y > 0) {
				final String name = NUMBERS[y - 1];
				final boolean data = name.startsWith("Data");
				row = new String[] { meta(y - 1), data ? "Data" : name, "AbilityData", "-1", "4",
						String.valueOf(data ? (name.charAt(4) - 'A') + 1 : 0), "unreal" };
			}
			for (int x = 0; x < row.length; x++) {
				table.append("C;X").append(x + 1).append(x == 0 ? ";Y" + (y + 1) : "").append(";K\"").append(row[x]).append("\"\n");
			}
		}
		final byte[] text = table.append("E\n").toString().getBytes(StandardCharsets.UTF_8);
		final Object viewer = TestObjects.get(game, "viewer");
		TestObjects.set(viewer, "dataSource", Proxy.newProxyInstance(ScriptedAbilities.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> method.getName().equals("getResourceAsStream")
						? new ByteArrayInputStream(((String) args[0]).endsWith(".slk") ? text : new byte[0])
						: method.getReturnType() == boolean.class ? (Object) true
								: method.getReturnType() == DataSource.class ? proxy : null));
		TestObjects.set(viewer, "allObjectData", new Warcraft3MapRuntimeObjectData(null, null, null, null,
				(ObjectData) TestObjects.get(game.game.getAbilityData(), "abilityData"), null, null, null, null));
		return game;
	}

	/** Orders the ability at the first target round the place that it takes; what works by itself does so in a fight. */
	static void use(final ContinuedGame game, final CUnit carrier, final String alias, final float x, final float y) {
		final CAbility ability = ability(carrier, alias);
		CUnit enemy = null;
		CUnit friend = null;
		final List<CWidget> targets = new ArrayList<>();
		final List<CWidget> bodies = new ArrayList<>();
		for (final CUnit unit : game.game.getUnits()) {
			if ((unit != carrier) && (Math.hypot(unit.getX() - x, unit.getY() - y) < 250)) {
				if (unit.isDead()) {
					bodies.add(unit);
				}
				else if ((unit.getPlayerIndex() == 1) && (enemy == null)) {
					enemy = unit;
				}
				else if ((unit.getPlayerIndex() == 0) && (friend == null)) {
					friend = unit;
				}
			}
		}
		if (enemy != null) {
			targets.add(enemy);
		}
		if (friend != null) {
			targets.add(friend);
		}
		targets.add(carrier);
		targets.addAll(bodies);
		for (final CDestructable tree : game.game.getDestructables()) {
			targets.add(tree);
		}
		if ((ability instanceof SingleOrderAbility) || (ability instanceof AbilityBuilderActiveAbility)) {
			final int order = ability instanceof AbilityBuilderActiveAbility
					? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
					: ((SingleOrderAbility) ability).getBaseOrderId();
			if (BuiltInSpells.order(game, carrier, ability, order, targets.toArray(new CWidget[0])) == null) {
				return;
			}
		}
		if ((enemy != null) && (carrier.getFirstAbilityOfType(CAbilityAttack.class) != null)) {
			game.order(carrier, "CAbilityAttack", OrderIds.attack, enemy.getHandleId(), false);
		}
	}
}
