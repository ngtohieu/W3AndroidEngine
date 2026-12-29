package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Every passive ability, aura and orb of the engine and of the behaviour files, and what can happen to its carrier: after
 * it the carrier, a friend and a foe beside it are what they are beside a unit that was in that state from the start,
 * also when the game was saved in between. A part of all cases is played; the environment variable BEHAVIOR_CASES=all
 * plays them all.
 */
class PassiveAbilitiesTest {
	private static final int EARLY = 3;
	private static final int LATE = 90;
	private static final int BACK = 150;
	private static final int END = 330;

	private static final String CARRIER = "v0c1";
	private static final String STRONG_CARRIER = "v0c2";
	private static final String BAG = "Vh01";

	/** Those of the engine's own classes; no order is given with them. */
	private static final List<String> BUILT_IN = Arrays.asList("AIat", "AIab", "AIde", "AIml", "AImm", "Assk", "Ault", "Atol",
			"Aste", "Amgi", "ANde", "ANpi", "Apig", "Adda", "Aapl", "Apxf", "Atdg", "Atsp", "Aaab", "Asal", "ANeg", "Avul");

	/** The kinds after them, last: the number of a case decides whether it is among those that are always played. */
	private static final List<String> LATER = Arrays.asList("AUss", "AIap", "AIcr", "AIlv", "AIme", "AIsc", "AIxr", "AIss",
			"AIsv", "AIvx", "AHes", "AHss", "Ahem", "Aoas", "Asas", "Atds");

	/** What happens late, and the plain way to the same end. */
	private enum Happening {
		LEARNED, LEVELLED, LEVELLED_DOWN, UNLEARNED, LEARNED_AGAIN, DISABLED, ENABLED, HEXED, TYPE, TYPE_AND_BACK, GIVEN,
		GIVEN_AND_BACK, KILLED, RAISED, REMOVED, HIDDEN, SHOWN, PAUSED, GOES_ON, LOADED, UNLOADED, ILLUSION, STUNNED, TAKEN,
		DROPPED, SOLD, SWAPPED, SECOND_GOES, STRONG_GOES, WEAK_GOES, SECOND_ITEM_GOES, ITEM_BESIDE_GOES, STRONG_ITEM_GOES
	}

	/** The world of one ability; told by the step alone, so that a loaded game goes on with it. */
	private static final class Told extends BehaviorSpells {
		private final String id;
		private final Happening happening;
		/** The way of a unit that was so from the start. */
		private final boolean plain;
		private final int[] handles = new int[8];
		private final int[] items = new int[2];

		Told(final String id, final Happening happening, final boolean plain) {
			super(id, "Aply");
			this.id = id;
			this.happening = happening;
			this.plain = plain;
		}

		private String strong() {
			return "q" + this.id.substring(1);
		}

		@Override
		String units() {
			final String hero = "race=human\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1";
			return super.units() + type(CARRIER, "abilList=" + this.id) + type(STRONG_CARRIER, "abilList=" + strong())
					+ type(BAG, "abilList=AInv", hero);
		}

		@Override
		String items() {
			final String carried = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\nclass=Permanent\n";
			return "[xi01]" + carried + "abilList=" + this.id + "\n[xi02]" + carried + "abilList=" + strong() + "\n";
		}

		@Override
		String abilities() {
			String text = super.abilities();
			if (!KINDS.containsKey(this.id)) {
				final StringBuilder own = new StringBuilder("\n[" + this.id + "]\ncode=" + this.id + "\nlevels=2\n");
				for (int level = 1; level <= 2; level++) {
					for (char field = 'A'; field <= 'F'; field++) {
						own.append("Data").append(field).append(level).append('=').append(level * 2).append('\n');
					}
					own.append(("Rng#=600\nDur#=2\nHeroDur#=2\nArea#=300\nBuffID#=B" + this.id.substring(1)
							+ "\ntargs#=ground,air,enemy,friend,self,neutral,organic,hero,nonhero,alive,vuln\n").replace("#", "" + level));
				}
				text += own + "Missilespeed=900\n";
			}
			final int start = text.indexOf("[" + this.id + "]");
			final int end = text.indexOf("\n[", start);
			final StringBuilder strong = new StringBuilder("\n[" + strong() + "]\n");
			for (final String line : text.substring(start, end < 0 ? text.length() : end).split("\n")) {
				final String field = line.split("=")[0];
				if (field.endsWith("2")) {
					strong.append(field, 0, field.length() - 1).append('1').append(line.substring(field.length())).append('\n');
				}
				else if (!field.endsWith("1") && !field.startsWith("[")) {
					strong.append(line.replace("levels=2", "levels=1")).append('\n');
				}
			}
			return text + strong + "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n";
		}

		private CUnit unit(final ContinuedGame game, final int index) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getHandleId() == this.handles[index]) {
					return unit;
				}
			}
			return null;
		}

		private CItem item(final ContinuedGame game, final int index) {
			for (final CItem item : game.game.getItems()) {
				if (item.getHandleId() == this.items[index]) {
					return item;
				}
			}
			return null;
		}

		/** The carrier, a friend, a foe and what else the case needs. */
		private void place(final ContinuedGame game) {
			String carrier = CARRIER;
			String second = null;
			int player = 0;
			int secondPlayer = 0;
			switch (this.happening) {
			case LEARNED:
				carrier = this.plain ? CARRIER : PLAIN;
				break;
			case LEVELLED:
			case WEAK_GOES:
				carrier = this.plain ? STRONG_CARRIER : CARRIER;
				second = !this.plain && (this.happening == Happening.WEAK_GOES) ? STRONG_CARRIER : null;
				if (this.happening == Happening.WEAK_GOES) {
					carrier = STRONG_CARRIER;
					second = this.plain ? null : CARRIER;
				}
				break;
			case UNLEARNED:
			case REMOVED:
				carrier = this.plain ? PLAIN : CARRIER;
				break;
			case TYPE:
				carrier = this.plain ? OTHER_TYPE : CARRIER;
				break;
			case GIVEN:
				player = this.plain ? 1 : 0;
				break;
			case SECOND_GOES:
				second = this.plain ? null : CARRIER;
				break;
			case STRONG_GOES:
				second = this.plain ? null : STRONG_CARRIER;
				break;
			case LOADED:
			case UNLOADED:
				second = TRANSPORT;
				break;
			case HEXED:
				second = HEXER;
				secondPlayer = 1;
				break;
			case TAKEN:
			case DROPPED:
			case SOLD:
			case SECOND_ITEM_GOES:
			case ITEM_BESIDE_GOES:
			case STRONG_ITEM_GOES:
				carrier = BAG;
				break;
			case SWAPPED:
				carrier = BAG;
				second = BAG;
				break;
			default:
				break;
			}
			this.handles[0] = game.place(carrier, player, 1000, 1000).getHandleId();
			this.handles[1] = game.place(PLAIN, 0, 1100, 1100).getHandleId();
			this.handles[2] = game.place(PLAIN, 1, 900, 1100).getHandleId();
			if (second != null) {
				this.handles[3] = game.place(second, secondPlayer, 1000, 1200).getHandleId();
			}
			for (int i = 0; i < 2; i++) {
				this.items[i] = game.game.createItem(War3ID.fromString((i == 1) && (this.happening == Happening.STRONG_ITEM_GOES) ? "xi02" : "xi01"),
						950, 900).getHandleId();
			}
		}

		private void give(final ContinuedGame game, final int hero, final int item) {
			final CUnit unit = unit(game, hero);
			unit.getInventoryData().giveItem(game.game, unit, item(game, item), false);
		}

		private void drop(final ContinuedGame game, final int hero, final int item) {
			final CUnit unit = unit(game, hero);
			unit.getInventoryData().dropItem(game.game, unit, item(game, item), 950, 900, false);
		}

		private void learn(final ContinuedGame game, final CUnit unit) {
			unit.add(game.game, game.game.getAbilityData().createAbility(War3ID.fromString(this.id),
					game.game.getHandleIdAllocator().createId()));
		}

		/** As a script does it. */
		@SuppressWarnings({ "unchecked", "rawtypes" })
		private void level(final ContinuedGame game, final CUnit unit, final int level) {
			final CLevelingAbility ability = (CLevelingAbility) ability(unit, this.id);
			ability.setLevel(game.game, unit, level);
			if ((ability instanceof CAbilitySpell) || (ability instanceof AbilityBuilderAbility)) {
				((CAbilityType) game.game.getAbilityData().getAbilityType(War3ID.fromString(this.id))).setLevel(game.game, unit, ability, level);
			}
		}

		private void available(final ContinuedGame game, final boolean available) {
			game.game.getPlayer(0).setAbilityEnabled(game.game, War3ID.fromString(this.id), available);
			game.game.flushRequirementUpdates();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 0) {
				place(game);
				return;
			}
			if (step == EARLY) {
				start(game);
			}
			final CUnit carrier = unit(game, 0);
			if (step == (this.plain ? EARLY : LATE)) {
				late(game, carrier);
			}
			if ((step == (LATE + 12)) && (this.happening == Happening.HEXED)) {
				game.game.removeUnit(unit(game, 3));
			}
			if ((step == BACK) && !this.plain) {
				back(game, carrier);
			}
		}

		private void start(final ContinuedGame game) {
			switch (this.happening) {
			case TAKEN:
				break;
			case DROPPED:
			case SOLD:
				if (!this.plain) {
					give(game, 0, 0);
				}
				break;
			case SWAPPED:
				give(game, this.plain ? 3 : 0, 0);
				break;
			case SECOND_ITEM_GOES:
			case STRONG_ITEM_GOES:
				give(game, 0, 0);
				if (!this.plain) {
					give(game, 0, 1);
				}
				break;
			case ITEM_BESIDE_GOES:
				learn(game, unit(game, 0));
				if (!this.plain) {
					give(game, 0, 0);
				}
				break;
			case LEVELLED_DOWN:
				if (!this.plain) {
					level(game, unit(game, 0), 2);
				}
				break;
			default:
				break;
			}
		}

		/** What happens to the unit; a state that lasts is that of the plain way as well, from the start. */
		private void late(final ContinuedGame game, final CUnit carrier) {
			switch (this.happening) {
			case DISABLED:
				available(game, false);
				return;
			case KILLED:
				carrier.kill(game.game);
				return;
			case REMOVED:
				game.game.removeUnit(carrier);
				return;
			case HIDDEN:
				carrier.setHidden(true);
				return;
			case PAUSED:
				carrier.pauseByScript(true, game.game);
				return;
			case LOADED:
				game.order(unit(game, 3), "Aloa", OrderIds.load, carrier.getHandleId(), false);
				return;
			case ILLUSION:
				this.handles[0] = CIllusions.create(game.game, carrier, 0, 1000, 950, 270, 0, 2, 100, War3ID.fromString("BIil")).getHandleId();
				game.game.removeUnit(carrier);
				return;
			case TAKEN:
				give(game, 0, 0);
				return;
			default:
				break;
			}
			if (this.plain) {
				return;
			}
			switch (this.happening) {
			case LEARNED:
				learn(game, carrier);
				break;
			case LEVELLED:
				level(game, carrier, 2);
				break;
			case LEVELLED_DOWN:
				level(game, carrier, 1);
				break;
			case UNLEARNED:
			case LEARNED_AGAIN:
				carrier.remove(game.game, ability(carrier, this.id));
				break;
			case ENABLED:
				available(game, false);
				break;
			case HEXED:
				game.order(unit(game, 3), "xply", OrderIds.polymorph, carrier.getHandleId(), false);
				break;
			case TYPE:
			case TYPE_AND_BACK:
				carrier.setTypeId(game.game, War3ID.fromString(OTHER_TYPE), true);
				break;
			case GIVEN:
			case GIVEN_AND_BACK:
				carrier.changeOwner(game.game, 1, true);
				break;
			case RAISED:
				carrier.kill(game.game);
				break;
			case SHOWN:
				carrier.setHidden(true);
				break;
			case GOES_ON:
				carrier.pauseByScript(true, game.game);
				break;
			case UNLOADED:
				game.order(unit(game, 3), "Aloa", OrderIds.load, carrier.getHandleId(), false);
				break;
			case DROPPED:
			case ITEM_BESIDE_GOES:
				drop(game, 0, 0);
				break;
			case SECOND_ITEM_GOES:
			case STRONG_ITEM_GOES:
				drop(game, 0, 1);
				break;
			case SOLD:
				game.game.removeItem(item(game, 0));
				break;
			case SWAPPED:
				drop(game, 0, 0);
				give(game, 3, 0);
				break;
			case SECOND_GOES:
			case STRONG_GOES:
			case WEAK_GOES:
				game.game.removeUnit(unit(game, 3));
				break;
			default:
				break;
			}
		}

		private void back(final ContinuedGame game, final CUnit carrier) {
			switch (this.happening) {
			case LEARNED_AGAIN:
				learn(game, carrier);
				break;
			case ENABLED:
				available(game, true);
				break;
			case TYPE_AND_BACK:
				carrier.setTypeId(game.game, War3ID.fromString(CARRIER), true);
				break;
			case GIVEN_AND_BACK:
				carrier.changeOwner(game.game, 0, true);
				break;
			case RAISED:
				carrier.resurrect(game.game);
				break;
			case SHOWN:
				carrier.setHidden(false);
				break;
			case GOES_ON:
				carrier.pauseByScript(false, game.game);
				break;
			case UNLOADED:
				((CAbilityCargoHold) ability(unit(game, 3), "Acar")).dropUnitByIndex(game.game, unit(game, 3), 0);
				break;
			default:
				break;
			}
		}

		List<Map<String, String>> look(final ContinuedGame game) {
			final List<Map<String, String>> look = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				final CUnit unit = this.handles[i] == 0 ? null : unit(game, i);
				final Map<String, String> state = (unit == null) || unit.isDead() || unit.isRemovedFromGame() ? new TreeMap<>() : BehaviorSpells.state(unit);
				state.replaceAll((key, value) -> value.replace(strong(), this.id));
				state.remove("typeId");
				// Made when they are first needed, or only what a unit placed by a script does not count.
				state.keySet().removeAll(Arrays.asList("itemAbilityArt", "food.foodUsed", "orders.currentBehavior", "orders.interruptedBehavior", "orders.interruptedDefaultBehavior"));
				state.computeIfPresent("stateModBuffs", (key, value) -> {
					final String[] sorted = value.replaceAll("[\\[\\]]", "").split(" ");
					Arrays.sort(sorted);
					return String.join(" ", sorted);
				});
				state.put("max", unit == null ? "" : unit.getMaximumLife() + " " + unit.getMaximumMana());
				if (unit != null) {
					final List<String> attacks = new ArrayList<>();
					for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
						attacks.add(attack.getTotalBaseDamage() + "+" + attack.getTotalDamageDice() + "x" + attack.getDamageSidesPerDie() + " " + attack.getTotalTemporaryDamageBonus()
								+ " " + attack.getTotalAttackSpeedPercent());
					}
					state.put("attacks", attacks.toString());
					final CAbilityHero hero = unit.getHeroData();
					state.put("hero", hero == null ? "" : hero.getStrength().getCurrent() + " " + hero.getAgility().getCurrent()
							+ " " + hero.getIntelligence().getCurrent());
				}
				look.add(state);
			}
			return look;
		}
	}

	private static List<Map<String, String>> played(final Told told, final int savedAt) throws IOException {
		ContinuedGame game = new ContinuedGame(told);
		if (savedAt > 0) {
			game.playTo(savedAt);
			final ContinuedGame loaded = game.savedAndLoaded();
			game.close();
			game = loaded;
		}
		game.playTo(END);
		final List<Map<String, String>> look = told.look(game);
		game.close();
		return look;
	}

	private static List<String> ids() {
		final List<String> ids = new ArrayList<>();
		BehaviorSpells.KINDS.forEach((id, kind) -> {
			if (!LATER.contains(id)
					&& (kind.equals("HIDDEN") || kind.equals("PASSIVE") || kind.equals("TEMPLATE"))) {
				ids.add(id);
			}
		});
		ids.addAll(BUILT_IN);
		ids.addAll(LATER);
		return ids;
	}

	/** Played every time: what once was left behind or lost. */
	private static final List<String> KNOWN = Arrays.asList("Aetl HEXED", "Aetl RAISED", "Apig RAISED", "ANpi RAISED",
			"AIdd LEVELLED", "AIdd LEVELLED_DOWN", "Apiv DISABLED", "Apiv ENABLED");

	/** The bonuses of items do not follow a level that a script sets. */
	private static final List<String> BONUSES = Arrays.asList("AIat", "AIab", "AIde", "AIml", "AImm");

	/**
	 * Chaos makes its unit another one for good, the spin of a tornado and the fire of a phoenix come and go, a unit held
	 * from the start does not fade, and a transport takes no invulnerable unit.
	 */
	private static boolean isElsewhere(final String id, final Happening happening) {
		return id.equals("Acha") || id.equals("Atsp") || id.equals("Apxf")
				|| (id.equals("Apiv") && ((happening == Happening.PAUSED) || (happening == Happening.LOADED) || (happening == Happening.UNLOADED)))
				|| ((id.equals("Aloc") || id.equals("Avul")) && (happening == Happening.UNLOADED))
				|| (BONUSES.contains(id) && ((happening == Happening.LEVELLED) || (happening == Happening.LEVELLED_DOWN)));
	}

	private static final String[] WHOSE = { "carrier", "friend", "foe", "second" };

	@Test
	void whateverHappensToThePassivesOfAUnitItIsLikeAFreshOne() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final Map<String, List<String>> wrong = new TreeMap<>();
		int number = 0;
		for (final String id : ids()) {
			number++;
			for (final Happening happening : Happening.values()) {
				if ((!all && ((number++ % 8) != 0) && !KNOWN.contains(id + " " + happening)) || isElsewhere(id, happening)) {
					continue;
				}
				try {
					final List<Map<String, String>> plain = played(new Told(id, happening, true), 0);
					for (int save = 0; save < 2; save++) {
						if ((save == 1) && !all && ((number % 3) != 0)) {
							continue;
						}
						final List<Map<String, String>> late = played(new Told(id, happening, false),
								save == 0 ? 0 : LATE + 1 + ((number * 7) % 90));
						for (int i = 0; i < 4; i++) {
							// A hidden unit stays in the auras it is in, its own too, but none takes it in.
							if (((i == 3) && (happening != Happening.SWAPPED)) || ((i == 0) && (happening == Happening.HIDDEN))) {
								continue;
							}
							for (final Map.Entry<String, String> value : late.get(i).entrySet()) {
								final String expected = plain.get(i).get(value.getKey());
								if (!value.getValue().equals(expected)) {
									wrong.computeIfAbsent((save == 1 ? "saved, " : "") + happening + " " + WHOSE[i] + " " + value.getKey() + " " + expected + " -> " + value.getValue(),
											key -> new ArrayList<>()).add(id);
								}
							}
						}
					}
				}
				catch (final RuntimeException exc) {
					wrong.computeIfAbsent(happening + " " + exc + " < " + exc.getStackTrace()[0] + " < " + exc.getStackTrace()[1],
							key -> new ArrayList<>()).add(id);
				}
			}
		}
		final StringBuilder text = new StringBuilder();
		wrong.forEach((what, where) -> text.append(what).append(" <= ").append(where).append('\n'));
		assertEquals("", text.toString());
	}
}
