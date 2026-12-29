package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Every ability the engine knows with a value out of the ordinary in each field a map maker can write, one unit for each
 * field: learned, ordered, brought to its last level and past it by a script, ordered again, saved and loaded, and taken
 * away. A few abilities are played; the environment variable BEHAVIOR_CASES=all plays them all, ODD_ONLY those that match it.
 */
class OddAbilityDataTest {
	private static final int LEARNED = 3;
	private static final int ORDERED = 5;
	private static final int SAVED = 25;
	private static final int LEVELLED = 45;
	private static final int ORDERED_AGAIN = 80;
	private static final int REMOVED = 130;
	private static final int END = 170;
	/** Those that raise two kinds of unit make as many of each as one cast can. */
	private static final int MOST_NEW_UNITS = 1000;

	private static final List<String> NUMBERS = Arrays.asList("Rng", "Area", "Dur", "HeroDur", "Cool", "Cost", "Cast", "DataA",
			"DataB", "DataC", "DataD", "DataE", "DataF", "DataG", "DataH", "DataI", "Missilespeed", "Targetattachcount", "reqLevel");
	private static final List<String> IDS = Arrays.asList("BuffID", "EfctID", "UnitID", "DataA", "DataB", "DataC", "DataD", "DataE");
	private static final List<String> TARGETS = Arrays.asList("targs");
	private static final List<String> ALL = new ArrayList<>(NUMBERS);
	static {
		ALL.addAll(Arrays.asList("BuffID", "EfctID", "UnitID", "targs", "EfctID", "Order", "levels"));
	}

	/** Each value with the fields that have it; "all" is one more unit with the value in every field. */
	private static final Map<String, List<String>> VALUES = new java.util.LinkedHashMap<>();
	static {
		VALUES.put("", ALL);
		for (final String number : new String[] { "0", "-1", "-100000", "0.001", "99999", "2147483647", "1e30" }) {
			VALUES.put(number, NUMBERS);
		}
		for (final String id : new String[] { "zzzz", "zz", "x001,x001,x001,x001", "Bone,Btwo", "_" }) {
			VALUES.put(id, IDS);
		}
		for (final String targets : new String[] { "_", "none", "zzz", "enemy,friend", "dead,alive", "self,notself", "structure",
				"hero,nonhero", "invu,vuln", "ground", "player", "tree,item" }) {
			VALUES.put("targs " + targets, TARGETS);
		}
		VALUES.put("plain", Arrays.asList("plain"));
		VALUES.put("levels", Arrays.asList("levels 100", "levels 4", "levels 1000", "levels 0", "levels -1"));
	}

	private static class Told extends BehaviorSpells {
		private final String id;
		private final String value;
		private final List<String> fields;

		private Told(final String id, final String value, final List<String> fields) {
			super(id, PARTNERS.getOrDefault(id, "Amim"), "Amim", "Aply");
			this.id = id;
			this.value = value;
			this.fields = fields;
		}

		private static String alias(final int field) {
			return String.format("Q%03d", field);
		}

		@Override
		String units() {
			return super.units() + type(BuiltInSpells.UNDEAD, "type=undead,summoned", "race=undead")
					+ type(BuiltInSpells.HALL, "isbldg=1", "type=townhall") + type("v0c1", "castpt=0.1", "castbsw=0.1", "propWin=180", "turnrate=3");
		}

		@Override
		String destructables() {
			return super.destructables() + "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String script() {
			return "\nnative SetUnitAbilityLevel takes unit u, integer id, integer level returns integer\n"
					+ "native IncUnitAbilityLevel takes unit u, integer id returns integer\n"
					+ "native UnitAddAbility takes unit u, integer id returns boolean\n"
					+ "native UnitRemoveAbility takes unit u, integer id returns boolean\n"
					+ "function Learn takes unit u, integer id, integer level returns nothing\ncall UnitAddAbility(u, id)\nendfunction\n"
					+ "function Level takes unit u, integer id, integer level returns nothing\ncall SetUnitAbilityLevel(u, id, level)\nendfunction\n"
					+ "function Raise takes unit u, integer id, integer level returns nothing\ncall IncUnitAbilityLevel(u, id)\nendfunction\n"
					+ "function Remove takes unit u, integer id, integer level returns nothing\ncall UnitRemoveAbility(u, id)\nendfunction\n";
		}

		static String row(final String id) {
			final String described = "\n" + (KINDS.containsKey(id) ? new BehaviorSpells(id).abilities() : new BuiltInSpells(id).abilities());
			final int start = described.indexOf("\n[" + id + "]") + 1;
			final int end = described.indexOf("\n[", start);
			return described.substring(start, end < 0 ? described.length() : end);
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			if (!KINDS.containsKey(this.id)) {
				text.append('\n').append(row(this.id));
			}
			final String[] lines = row(this.id).split("\n");
			for (int i = 0; i < this.fields.size(); i++) {
				final Map<String, String> made = new TreeMap<>();
				for (int line = 1; line < lines.length; line++) {
					final int is = lines[line].indexOf('=');
					if ((is > 0) && !lines[line].substring(0, is).endsWith("2")) {
						made.put(lines[line].substring(0, is), lines[line].substring(is + 1));
					}
				}
				made.put("levels", "1");
				change(made, this.fields.get(i));
				text.append("\n[").append(alias(i)).append("]\n");
				made.forEach((field, value) -> text.append(field).append('=').append(value).append('\n'));
			}
			return text.toString();
		}

		private void change(final Map<String, String> made, final String field) {
			if (field.equals("plain")) {
				return;
			}
			if (field.startsWith("levels ")) {
				made.put("levels", field.substring(7));
				return;
			}
			final String value = this.value.startsWith("targs ") ? this.value.substring(6) : this.value;
			for (final String one : field.equals("all") ? VALUES.get(this.value) : Collections.singletonList(field)) {
				if (one.equals("levels") && field.equals("all")) {
					continue;
				}
				made.put(one.matches("Missilespeed|Targetattachcount|reqLevel|levels|Order") ? one : one + "1", value);
			}
		}

		private static void call(final ContinuedGame game, final String function, final CUnit unit, final String id, final int level) {
			final GlobalScope scope = game.game.getGlobalScope();
			final List<JassValue> arguments = Arrays.asList(new HandleJassValue((HandleJassType) scope.parseType("unit"), unit),
					IntegerJassValue.of(War3ID.fromString(id).getValue()), IntegerJassValue.of(level));
			scope.runThreadUntilCompletion(scope.createThread(function, arguments, TriggerExecutionScope.EMPTY));
		}

		private static float x(final int i) {
			return 300 + ((i % 5) * 800);
		}

		private static float y(final int i) {
			return 300 + ((i / 5) * 700);
		}

		private static CUnit unit(final ContinuedGame game, final String type, final int player, final int i) {
			CUnit nearest = null;
			double best = 250;
			for (final CUnit unit : game.game.getUnits()) {
				final double away = Math.hypot(unit.getX() - x(i), unit.getY() - y(i));
				if ((unit.getPlayerIndex() == player) && (away < best) && !unit.isDead() && unit.getTypeId().toString().equals(type)) {
					nearest = unit;
					best = away;
				}
			}
			return nearest;
		}

		private static CUnit carrier(final ContinuedGame game, final int i) {
			for (final CUnit unit : game.game.getUnits()) {
				if (ability(unit, alias(i)) != null) {
					return unit;
				}
			}
			return null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			for (int i = 0; i < this.fields.size(); i++) {
				if (step == 1) {
					for (int player = 0; player < 2; player++) {
						game.game.getPlayer(player).setGold(100000);
						game.game.getPlayer(player).setLumber(100000);
					}
					game.place("v0c1", 0, x(i), y(i));
					game.place(PLAIN, 1, x(i) + 100, y(i)).setMana(500);
					final CUnit friend = game.place(PLAIN, 0, x(i), y(i) + 100);
					friend.setLife(game.game, 4000);
					friend.setMana(100);
					game.place(PLAIN, 1, x(i) - 100, y(i)).kill(game.game);
					game.place(PLAIN, 0, x(i), y(i) - 100).kill(game.game);
				}
				if (step == LEARNED) {
					final CUnit caster = unit(game, "v0c1", 0, i);
					if (caster != null) {
						call(game, "Learn", caster, alias(i), 0);
						caster.setLife(game.game, 4000);
					}
					continue;
				}
				final CUnit carrier = step < ORDERED ? null : carrier(game, i);
				if ((carrier == null) || carrier.isDead()) {
					continue;
				}
				switch (step) {
				case ORDERED:
				case ORDERED_AGAIN:
					cast(game, carrier, i);
					break;
				case LEVELLED:
					call(game, "Level", carrier, alias(i), 100);
					break;
				case LEVELLED + 2:
					call(game, "Raise", carrier, alias(i), 0);
					break;
				case LEVELLED + 4:
					call(game, "Level", carrier, alias(i), -5);
					break;
				case LEVELLED + 6:
					call(game, "Level", carrier, alias(i), 2147483647);
					break;
				case REMOVED:
					call(game, "Remove", carrier, alias(i), 0);
					break;
				default:
					break;
				}
			}
		}

		private void cast(final ContinuedGame game, final CUnit carrier, final int i) {
			final CAbility ability = ability(carrier, alias(i));
			final CUnit enemy = unit(game, PLAIN, 1, i);
			final CUnit friend = unit(game, PLAIN, 0, i);
			final List<com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget> targets = new ArrayList<>();
			for (final CUnit unit : new CUnit[] { enemy, friend, carrier }) {
				if (unit != null) {
					targets.add(unit);
				}
			}
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.isDead() && (Math.hypot(unit.getX() - x(i), unit.getY() - y(i)) < 200)) {
					targets.add(unit);
				}
			}
			for (final CDestructable tree : game.game.getDestructables()) {
				targets.add(tree);
			}
			if ((ability instanceof SingleOrderAbility) || (ability instanceof AbilityBuilderActiveAbility)) {
				final int order = ability instanceof AbilityBuilderActiveAbility
						? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
						: ((SingleOrderAbility) ability).getBaseOrderId();
				if (BuiltInSpells.order(game, carrier, ability, order,
						targets.toArray(new com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget[0])) == null) {
					return;
				}
			}
			// What works by itself does so in a fight.
			if (enemy != null) {
				game.order(carrier, "CAbilityAttack", OrderIds.attack, enemy.getHandleId(), false);
			}
		}
	}

	private static String stack(final Throwable exc) {
		final StringBuilder text = new StringBuilder(String.valueOf(exc));
		int shown = 0;
		for (final StackTraceElement at : exc.getStackTrace()) {
			if (shown++ < 12) {
				text.append(" < ").append(at.getFileName()).append(':').append(at.getLineNumber());
			}
		}
		return exc.getCause() == null ? text.toString() : text + " BY " + stack(exc.getCause());
	}

	private static final long LONGEST_GAME = 120_000;

	/** What is wrong with a game of these fields, null for nothing; one without end is stopped where it is. */
	@SuppressWarnings({ "deprecation", "removal" })
	private static String played(final String id, final String value, final List<String> fields) throws IOException {
		final String[] wrong = new String[1];
		final Thread game = new Thread(null, () -> {
			try {
				wrong[0] = playedHere(id, value, fields);
			}
			catch (final IOException exc) {
				wrong[0] = stack(exc);
			}
			catch (final ThreadDeath stopped) {
				// told below
			}
		}, "game", 1 << 22);
		game.setDaemon(true);
		game.start();
		try {
			game.join(LONGEST_GAME);
			if (game.isAlive()) {
				final StringBuilder text = new StringBuilder("ENDLESS");
				final StackTraceElement[] at = game.getStackTrace();
				for (int i = 0; i < Math.min(14, at.length); i++) {
					text.append(" < ").append(at[i].getFileName()).append(':').append(at[i].getLineNumber());
				}
				game.stop();
				game.join(5000);
				return text.toString();
			}
		}
		catch (final InterruptedException exc) {
			throw new IllegalStateException(exc);
		}
		return wrong[0];
	}

	private static String playedHere(final String id, final String value, final List<String> fields) throws IOException {
		final Told story = new Told(id, value, fields);
		ContinuedGame game = null;
		ContinuedGame loaded = null;
		int step = 0;
		try {
			game = new ContinuedGame(story);
			int units = 0;
			long slowest = 0;
			for (step = 1; step <= END; step++) {
				final long start = OwnTime.nanos();
				game.playTo(step);
				if (loaded != null) {
					loaded.playTo(step);
				}
				slowest = Math.max(slowest, OwnTime.nanos() - start);
				if (slowest > 3_000_000_000L) {
					return "a step takes " + (slowest / 1_000_000_000L) + " s";
				}
				final int now = game.game.getUnitsIncludingNew().size();
				if ((step > 1) && ((now - units) > MOST_NEW_UNITS)) {
					return (now - units) + " units in one step";
				}
				units = now;
				if (step == SAVED) {
					loaded = game.savedAndLoaded();
				}
				if ((step == (SAVED + 10)) || (step == (LEVELLED + 8)) || (step == END)) {
					for (final CUnit unit : game.game.getUnits()) {
						// what has no repair time at all is worn down at once by one who repairs it backwards
						final float sum = unit.getX() + unit.getY() + unit.getFacing() + (unit.isDead() ? 0 : unit.getLife()) + unit.getMana();
						if (Float.isNaN(sum) || Float.isInfinite(sum)) {
							return "a unit at " + unit.getX() + " " + unit.getY() + " facing " + unit.getFacing() + " with life "
									+ unit.getLife() + " and mana " + unit.getMana();
						}
						for (final Map.Entry<String, String> state : BehaviorSpells.state(unit).entrySet()) {
							if (!state.getKey().matches("deadScriptLife|stats.new(Life|Mana)RegenFrom") && state.getValue().matches(".*(NaN|Infinity).*")) {
								return "a unit has " + state;
							}
						}
					}
				}
				if ((loaded != null) && (step % 10 == 0) && (loaded.checksum() != game.checksum())) {
					return "the loaded game goes another way";
				}
			}
			return null;
		}
		catch (final RuntimeException | StackOverflowError | OutOfMemoryError exc) {
			return stack(exc);
		}
		finally {
			if (game != null) {
				game.close();
			}
			if (loaded != null) {
				loaded.close();
			}
		}
	}

	private static String kind(final String wrong) {
		return wrong.replaceAll("\\d+(\\.\\d+)?(E\\d+)?", "#");
	}

	/** Finds the fields that are at fault, one after the other. */
	private static void find(final String id, final String value, final Map<String, List<String>> wrong) throws IOException {
		final List<String> fields = new ArrayList<>(VALUES.get(value));
		if (!value.startsWith("targs") && !value.equals("levels") && !value.equals("plain")) {
			fields.add("all");
		}
		for (int round = 0; round < 12; round++) {
			String fault = played(id, value, fields);
			if (fault == null) {
				return;
			}
			List<String> among = fields;
			while (among.size() > 1) {
				final List<String> half = new ArrayList<>(among.subList(0, among.size() / 2));
				final String ofHalf = played(id, value, half);
				if (ofHalf == null) {
					final List<String> rest = new ArrayList<>(among.subList(among.size() / 2, among.size()));
					final String ofRest = played(id, value, rest);
					if (ofRest == null) {
						break;
					}
					among = rest;
					fault = ofRest;
				}
				else {
					among = half;
					fault = ofHalf;
				}
			}
			wrong.computeIfAbsent(kind(fault).startsWith("a ") || kind(fault).startsWith("the ") || kind(fault).startsWith("#") ? kind(fault) : fault,
					key -> new ArrayList<>()).add(id + " " + among + "=" + value);
			fields.removeAll(new ArrayList<>(among));
			if (fields.isEmpty()) {
				return;
			}
		}
	}

	/** Those whose data once broke it, or all of them. */
	private static final String USUAL = "AHre|AIrs|AIrt|AUds";

	@Test
	void noFieldBreaksTheGame() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final String only = System.getenv("ODD_ONLY");
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.KINDS.keySet());
		final Map<String, List<String>> wrong = new TreeMap<>();
		for (final String id : ids) {
			for (final String value : VALUES.keySet()) {
				if (all || id.matches(only != null ? only : USUAL)) {
					find(id, value, wrong);
				}
			}
		}
		final StringBuilder text = new StringBuilder();
		wrong.forEach((what, where) -> text.append(what).append("\n    ").append(where.size()).append(": ").append(where).append('\n'));
		assertEquals("", text.toString());
	}

	private static int builtWith(final ContinuedGame game) {
		final int before = game.game.getUnitsIncludingNew().size();
		game.playTo(END);
		return game.game.getUnitsIncludingNew().size() - before;
	}

	@Test
	void aTinyStructureIsBuiltInALoadedGame() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Told("AIbl", "plain", Arrays.asList("plain")) {
			@Override
			void before(final int step, final ContinuedGame game) {
				if (step <= ORDERED) {
					super.before(step, game);
				}
			}
		});
		game.playTo(LEARNED + 1);
		final ContinuedGame loaded = game.savedAndLoaded();
		final ContinuedGame older = game.savedAndLoaded();
		// what the saves before this one had of it
		TestObjects.set(BehaviorSpells.ability(Told.carrier(older, 0), Told.alias(0)), "structureTypes", null);
		assertEquals(1, builtWith(game));
		assertEquals(1, builtWith(loaded));
		assertEquals(1, builtWith(older));
		game.close();
		loaded.close();
		older.close();
	}

	@Test
	void aTinyStructureWithoutTypesAtALevelBuildsNothing() throws IOException {
		assertNull(played("AIbl", "", Arrays.asList("UnitID", "targs")));
		assertNull(played("AIbl", "levels", Arrays.asList("levels 100")));
	}

	@Test
	void aFormOrAUnitOfATypeThatIsNoneIsLeftOut() throws IOException {
		for (final String type : new String[] { "zzzz", "Bone,Btwo" }) {
			for (final String id : new String[] { "Aply", "AOhx" }) {
				assertNull(played(id, type, Arrays.asList("DataB")), id + " " + type);
			}
			for (final String id : new String[] { "Avng", "AUcb" }) {
				assertNull(played(id, type, Arrays.asList("DataC", "DataD")), id + " " + type);
			}
		}
	}

	@Test
	void aGraveyardHoldsOnlySoManyCorpses() throws IOException {
		assertNull(played("Agyd", "2147483647", Arrays.asList("DataA")));
		assertNull(played("Agyd", "-1", Arrays.asList("DataA")));
	}

	/** The part of the table with that remainder, each fault as it is found. */
	public static void main(final String[] args) throws IOException {
		final int parts = Integer.parseInt(args[0]);
		final int part = Integer.parseInt(args[1]);
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.KINDS.keySet());
		int turn = 0;
		for (final String id : ids) {
			if ((turn++ % parts) != part || !id.matches(args[2]) || (args.length > 3 && args[3].contains(" " + id + " "))) {
				continue;
			}
			for (final String value : VALUES.keySet()) {
				final Map<String, List<String>> wrong = new TreeMap<>();
				find(id, value, wrong);
				wrong.forEach((what, where) -> System.out.println("ODD\t" + what.replace('\n', ' ') + "\t" + where));
			}
			System.out.println("DONE\t" + id);
		}
	}
}
