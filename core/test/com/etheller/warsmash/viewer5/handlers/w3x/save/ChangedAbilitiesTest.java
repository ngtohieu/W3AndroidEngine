package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;

/**
 * Every ability the engine knows under an id a map made: the copy does what the ability does, and whatever a script does to
 * it while it is cast, cools down or has its buff on a unit, once it is taken away the units are what they are without it.
 * Some abilities are played; the main method plays all and also shows what they do for good by design.
 */
class ChangedAbilitiesTest {
	private static final int LEARNED = 3;
	private static final int USED = 5;
	private static final int SAVED = 20;
	private static final int USED_AGAIN = 75;
	private static final int REMOVED = 150;
	private static final int END = 260;
	private static final float X = 1000;
	private static final float Y = 1000;
	private static final String COPY = "Q000";
	private static final String SECOND = "Q001";
	/** On a unit, a hero, a building and from an item in turn. */
	private static final String[] PLAYED = { "AIlp", "Ablo", "ARal", "AHtb", "AIde", "AUau", "Aslo", "AEev" };

	private enum What {
		NOTHING, TWO_COPIES, OTHER_BUFF, FIELDS, FIELDS_AND_LEVEL, RAISED, LOWERED, UNAVAILABLE, KEPT, NO_NUMBERS, NEGATIVE,
		TEXTS, NO_TEXTS, TYPE, KEPT_AND_TYPE, FORGOTTEN
	}

	private enum On {
		UNIT(ScriptedAbilities.CARRIER), HERO(ScriptedAbilities.HERO_CARRIER), BUILDING(ScriptedAbilities.BUILDING_CARRIER),
		ITEM(ScriptedAbilities.HERO_CARRIER);

		private final String type;

		On(final String type) {
			this.type = type;
		}
	}

	/** When it is done: at a step, or in an event of the cast, whose numbers no step before the end has. */
	private static final int[] WHEN = { 4, SpellStage.CHANNEL, SpellStage.CAST, SpellStage.EFFECT, SpellStage.ENDCAST, 12, 40 };

	private static final class Told extends ScriptedAbilities {
		private final What what;
		private final int when;
		private final boolean has;
		private final On on;
		private final String alias;
		private int[] handles = new int[3];
		private boolean done;

		Told(final String id, final String alias, final What what, final int when, final boolean has, final On on) {
			super(id);
			this.on = on;
			this.what = what;
			this.when = when;
			this.has = has;
			this.alias = alias;
			copy(alias, what == What.OTHER_BUFF ? new String[] { "BuffID1", "Bzzz", "BuffID2", "Bzzz" } : new String[0]);
			copy(SECOND);
		}

		private CUnit unit(final ContinuedGame game, final int index) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getHandleId() == this.handles[index]) {
					return unit;
				}
			}
			return null;
		}

		void heard(final ContinuedGame game, final String said) {
			final String[] words = said.split(" ");
			if (!words[0].equals("event") || !SpellStage.OF_A_CAST.contains(this.when)) {
				return;
			}
			if (words[1].equals(String.valueOf(this.when))
					&& words[3].equals(String.valueOf(this.handles[0]))) {
				happen(game);
			}
		}

		private void happen(final ContinuedGame game) {
			final CUnit carrier = unit(game, 0);
			if ((carrier == null) || carrier.isDead()) {
				return;
			}
			if (this.what == What.TYPE) {
				carrier.setTypeId(game.game, War3ID.fromString(FORM), true);
				return;
			}
			if (!this.has || (ability(carrier, this.alias) == null)) {
				if (this.what == What.KEPT_AND_TYPE) {
					carrier.setTypeId(game.game, War3ID.fromString(FORM), true);
				}
				return;
			}
			switch (this.what) {
			case FIELDS:
				change(game, carrier, this.alias, 3);
				break;
			case FIELDS_AND_LEVEL:
				change(game, carrier, this.alias, 3);
				call(game, "Level", carrier, this.alias, null, 2);
				call(game, "Level", carrier, this.alias, null, 1);
				break;
			case RAISED:
				call(game, "Raise", carrier, this.alias, null, 0);
				break;
			case LOWERED:
				call(game, "Level", carrier, this.alias, null, 1);
				break;
			case UNAVAILABLE:
				call(game, "Allow", carrier, this.alias, null, 0);
				break;
			case KEPT:
				call(game, "Keep", carrier, this.alias, null, 1);
				break;
			case NO_NUMBERS:
				set(game, carrier, this.alias, 0);
				break;
			case NEGATIVE:
				set(game, carrier, this.alias, -1);
				break;
			case TEXTS:
				write(game, carrier, this.alias, false);
				break;
			case NO_TEXTS:
				write(game, carrier, this.alias, true);
				break;
			case KEPT_AND_TYPE:
				call(game, "Keep", carrier, this.alias, null, 1);
				carrier.setTypeId(game.game, War3ID.fromString(FORM), true);
				if ((this.on != On.ITEM) && (ability(carrier, this.alias) == null)) {
					throw new IllegalStateException("the kept ability is gone");
				}
				break;
			case FORGOTTEN:
				call(game, "Forget", carrier, this.alias, null, 0);
				break;
			default:
				break;
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 1) {
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(100000);
					game.game.getPlayer(player).setLumber(100000);
				}
				this.handles[0] = game.place(this.on.type, 0, X, Y).getHandleId();
				this.handles[1] = game.place(PLAIN, 0, X, Y + 100).getHandleId();
				this.handles[2] = game.place(PLAIN, 1, X + 100, Y).getHandleId();
				unit(game, 1).setMana(100);
				unit(game, 2).setMana(500);
				game.place(PLAIN, 1, X - 100, Y).kill(game.game);
				game.place(PLAIN, 0, X, Y - 100).kill(game.game);
				return;
			}
			final CUnit carrier = unit(game, 0);
			if (step == LEARNED) {
				for (int i = 0; i < 3; i++) {
					unit(game, i).setLife(game.game, 5000);
				}
				if (this.has) {
					if (this.on == On.ITEM) {
						carrier.getInventoryData().giveItem(game.game, carrier,
								game.game.createItem(War3ID.fromString(ITEM), X, Y), false);
					}
					else {
						call(game, "Learn", carrier, this.alias, null, 0);
					}
					if (this.what == What.TWO_COPIES) {
						call(game, "Learn", carrier, SECOND, null, 0);
					}
					if (this.what == What.LOWERED) {
						call(game, "Level", carrier, this.alias, null, 2);
					}
				}
			}
			if ((carrier == null) || carrier.isDead()) {
				return;
			}
			if (step == this.when) {
				happen(game);
			}
			if ((step == (this.when + 45)) && (this.what == What.UNAVAILABLE)) {
				call(game, "Allow", carrier, this.alias, null, 1);
			}
			if (this.has && ((step == USED) || (step == USED_AGAIN)) && (ability(carrier, this.alias) != null)) {
				use(game, carrier, this.alias, X, Y);
			}
			if (this.has && (this.what == What.TWO_COPIES) && (step == (USED + 20)) && (ability(carrier, SECOND) != null)) {
				use(game, carrier, SECOND, X, Y);
			}
			if (step == REMOVED) {
				call(game, "Allow", carrier, this.alias, null, 1);
				if (this.has && (this.on == On.ITEM) && (carrier.getInventoryData() != null)) {
					final CItem item = carrier.getInventoryData().getItemInSlot(0);
					if (item != null) {
						game.game.removeItem(item);
					}
				}
				call(game, "Forget", carrier, this.alias, null, 0);
				call(game, "Forget", carrier, SECOND, null, 0);
				for (int i = 0; i < 3; i++) {
					final CUnit unit = unit(game, i);
					// a tree that has uprooted has another list of abilities
					if ((unit != null) && !unit.isDead() && (unit.getFirstAbilityOfType(CAbilityMove.class) != null)) {
						game.order(unit, "CAbilityMove", OrderIds.stop, false);
					}
				}
			}
		}
	}

	private static final class Played {
		private String fault;
		private final List<String> said = new ArrayList<>();
		private final Map<String, String> middle = new TreeMap<>();
		private final Map<String, String> end = new TreeMap<>();
	}

	private static final String[] WHOSE = { "carrier", "friend", "enemy" };

	private static void write(final ContinuedGame game, final Told told, final Map<String, String> into, final boolean all) {
		for (int i = 0; i < 3; i++) {
			final CUnit unit = told.unit(game, i);
			if ((unit == null) || unit.isDead()) {
				into.put(WHOSE[i], unit == null ? "gone" : "dead");
				continue;
			}
			for (final Map.Entry<String, String> value : BehaviorSpells.state(unit).entrySet()) {
				into.put(WHOSE[i] + " " + value.getKey(), value.getValue().replace(told.alias, told.id));
			}
			if (all) {
				into.put(WHOSE[i] + " life", unit.getLife() + " mana " + unit.getMana() + " at " + unit.getX() + " " + unit.getY());
			}
		}
		if (all) {
			final List<String> units = new ArrayList<>();
			for (final CUnit unit : game.game.getUnits()) {
				units.add(unit.getTypeId() + " " + unit.getPlayerIndex() + " " + unit.getLife());
			}
			into.put("units", units.toString());
		}
	}

	private static Played play(final Told told, final boolean loads) throws IOException {
		final Played played = new Played();
		ContinuedGame game = null;
		ContinuedGame loaded = null;
		int step = 0;
		try {
			game = ScriptedAbilities.withFields(new ContinuedGame(told));
			final ContinuedGame first = game;
			game.listener = said -> told.heard(first, said);
			for (step = 1; step <= END; step++) {
				game.playTo(step);
				if (loaded != null) {
					loaded.playTo(step);
					if ((step % 10 == 0) && (loaded.checksum() != game.checksum())) {
						played.fault = "the loaded game goes another way at step " + step;
						return played;
					}
				}
				if (loads && (step == SAVED)) {
					loaded = ScriptedAbilities.withFields(game.savedAndLoaded());
					final ContinuedGame second = loaded;
					loaded.listener = said -> told.heard(second, said);
				}
				if (step == 30) {
					write(game, told, played.middle, true);
				}
			}
			write(game, told, played.end, false);
			played.said.addAll(game.said);
		}
		catch (final RuntimeException | StackOverflowError exc) {
			final StringBuilder text = new StringBuilder("threw at step " + step + " " + exc);
			for (int i = 0; i < Math.min(9, exc.getStackTrace().length); i++) {
				text.append(" < ").append(exc.getStackTrace()[i].getFileName()).append(':').append(exc.getStackTrace()[i].getLineNumber());
			}
			played.fault = text.toString();
		}
		finally {
			if (game != null) {
				game.close();
			}
			if (loaded != null) {
				loaded.close();
			}
		}
		return played;
	}

	private static List<String> differences(final Map<String, String> one, final Map<String, String> other) {
		final List<String> found = new ArrayList<>();
		final Map<String, String> keys = new TreeMap<>(one);
		keys.putAll(other);
		for (final String key : keys.keySet()) {
			if (!String.valueOf(one.get(key)).equals(String.valueOf(other.get(key)))) {
				found.add(key + " " + one.get(key) + " -> " + other.get(key));
			}
		}
		return found;
	}

	private static void check(final String id, final On on, final boolean loads, final Map<String, List<String>> wrong)
			throws IOException {
		final Played without = play(new Told(id, COPY, What.NOTHING, 0, false, on), false);
		final Played plain = play(new Told(id, COPY, What.NOTHING, 0, true, on), loads);
		final String name = id + " " + on;
		if (plain.fault != null) {
			add(wrong, plain.fault, name + " plain");
			return;
		}
		if (on != On.ITEM) {
			final Played own = play(new Told(id, id, What.NOTHING, 0, true, on), false);
			if (own.fault != null) {
				add(wrong, own.fault, name + " under its own id");
			}
			else {
				for (final String difference : differences(own.middle, plain.middle)) {
					add(wrong, "the copy: " + difference, name);
				}
				if (!own.said.equals(plain.said)) {
					final List<String> here = new ArrayList<>(plain.said);
					here.removeAll(own.said);
					final List<String> there = new ArrayList<>(own.said);
					there.removeAll(plain.said);
					add(wrong, "the copy has other events: " + there + " -> " + here + (here.isEmpty() && there.isEmpty() ? own.said + " -> " + plain.said : ""), name);
				}
			}
		}
		final List<String> known = differences(without.end, plain.end);
		if (loads) {
			known.forEach(difference -> add(wrong, "left by itself: " + difference, name));
		}
		for (final What what : What.values()) {
			if (what == What.NOTHING) {
				continue;
			}
			for (final int when : WHEN) {
				if ((when != WHEN[0]) && ((what == What.TWO_COPIES) || (what == What.OTHER_BUFF))) {
					continue;
				}
				if ((on != On.UNIT) && (when != SpellStage.EFFECT) && (when != 12)) {
					continue;
				}
				final Played one = play(new Told(id, COPY, what, when, true, on), loads);
				final String where = name + " " + what + " " + when;
				if (System.getenv("SHOW") != null) {
					System.out.println("SHOW " + where + " " + differences(plain.middle, one.middle));
				}
				if (one.fault != null) {
					add(wrong, one.fault, where);
					continue;
				}
				final boolean type = (what == What.TYPE) || (what == What.KEPT_AND_TYPE);
				if (type && SpellStage.OF_A_CAST.contains(when)) {
					// whether the event came decides the type: a game without the ability has none to compare
					continue;
				}
				final Map<String, String> usual = type ? play(new Told(id, COPY, What.TYPE, when, false, on), false).end : without.end;
				for (final String difference : differences(usual, one.end)) {
					if (!known.contains(difference)) {
						add(wrong, difference, where);
					}
				}
			}
		}
	}

	private static void add(final Map<String, List<String>> wrong, final String what, final String where) {
		wrong.computeIfAbsent(what, key -> new ArrayList<>()).add(where);
	}

	@Test
	void anAbilityOfAMapLeavesNothingWhateverAScriptDoesToIt() throws IOException {
		final Map<String, List<String>> wrong = new LinkedHashMap<>();
		int turn = 0;
		for (final String id : PLAYED) {
			check(id, On.values()[turn++ % On.values().length], false, wrong);
		}
		assertEquals("", wrong.toString().replace("], ", "]\n").replace("{}", ""));
	}

	/** The part of the table with that remainder, each fault as it is found. */
	public static void main(final String[] args) throws IOException {
		int turn = 0;
		for (final String id : ScriptedAbilities.everyId()) {
			if (((turn++ % Integer.parseInt(args[0])) != Integer.parseInt(args[1])) || !id.matches(args[2])
					|| ((args.length > 3) && args[3].contains(" " + id + " "))) {
				continue;
			}
			final Map<String, List<String>> wrong = new LinkedHashMap<>();
			for (final On on : On.values()) {
				check(id, on, true, wrong);
			}
			wrong.forEach((what, where) -> System.out.println("ODD\t" + what + "\t" + where));
			System.out.println("DONE\t" + id);
		}
	}
}
