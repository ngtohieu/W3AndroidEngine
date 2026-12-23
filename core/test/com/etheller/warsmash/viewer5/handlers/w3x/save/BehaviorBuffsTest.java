package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Every buff of the behavior files taken off by each dispel, stolen, put on again and carried through a death, a change
 * of type and a change of owner: whatever happens to it, the unit is in the end as if it had never had it.
 */
class BehaviorBuffsTest {
	private static final int ORDER = 60;
	private static final int END = ORDER + 400;
	private static final int SECONDS = 6;

	private enum Happening {
		NONE, DISPEL_FOE_0, DISPEL_FOE_1, DISPEL_FOE_2, DISPEL_FOE_3, DISPEL_FOE_4, STEAL_FOE, DISPEL_OWN_0, DISPEL_OWN_1,
		DISPEL_OWN_2, DISPEL_OWN_3, DISPEL_OWN_4, STEAL_OWN, STRIP, AGAIN, OTHER, HIGHER, LOWER, KILL, RAISE, TYPE, OWNER;
	}

	private static final Set<Happening> AGAINS = EnumSet.of(Happening.AGAIN, Happening.OTHER, Happening.HIGHER, Happening.LOWER);

	/** A game in which the ability is used, or for comparison is not, and something happens to one of its buffs. */
	private static final class Played {
		final String id;
		final boolean own;
		final boolean used;
		final Happening happening;
		/** The unit it happens to: the caster, the target, the corpse or one that came later. */
		final int carrier;
		final int at;
		final List<CUnit> units = new ArrayList<>();
		final List<Map<String, String>> states = new ArrayList<>();
		final List<String> buffs = new ArrayList<>();
		/** By step, the buffs of the carrier. */
		final Map<Integer, List<String>> carried = new TreeMap<>();
		final Map<Integer, Map<String, String>> looks = new TreeMap<>();
		/** By unit, the step of its first buff. */
		final Map<Integer, Integer> first = new TreeMap<>();
		String threw;
		private ContinuedGame game;
		private CUnit dispeller;
		private CUnit other;
		private BehaviorSpells spells;

		Played(final String id, final boolean own, final boolean used, final Happening happening, final int carrier, final int at) {
			this.id = id;
			this.own = own;
			this.used = used;
			this.happening = happening;
			this.carrier = carrier;
			this.at = at;
		}

		private void use(final CUnit caster, final CUnit target) {
			if (caster.isDead() || target.isDead()) {
				return;
			}
			final CAbility ability = BehaviorSpells.ability(caster, this.id);
			if (BehaviorSpells.KINDS.get(this.id).startsWith("NORMAL") && !BehaviorSpells.ATTACKS.contains(this.id)) {
				BehaviorSpells.order(this.game, caster, this.id, target, false);
				return;
			}
			if (ability instanceof AbilityBuilderActiveAbility && BehaviorSpells.ATTACKS.contains(this.id)) {
				this.game.order(caster, this.id, ((AbilityBuilderActiveAbility) ability).getAutoCastOnOrderId(), false);
			}
			this.game.order(caster, "CAbilityAttack", OrderIds.attack, target.getHandleId(), false);
			this.game.order(target, "CAbilityAttack", OrderIds.attack, caster.getHandleId(), false);
		}

		private void happen(final CUnit unit) {
			final CUnit caster = this.units.get(0);
			final CUnit target = this.units.get(1);
			switch (this.happening) {
			case NONE:
				break;
			case STRIP:
				for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
					if (ability instanceof CBuff) {
						unit.remove(this.game.game, (CBuff) ability);
					}
				}
				break;
			case AGAIN:
			case LOWER:
			case HIGHER:
			case OTHER:
				if (!this.used) {
					break;
				}
				CUnit by = caster;
				if (this.happening == Happening.OTHER) {
					by = this.game.place(BehaviorSpells.caster(this.id), 0, 1000, 1150);
					this.other = by;
				}
				by.resetCooldowns();
				if ((this.happening == Happening.HIGHER) || (this.happening == Happening.LOWER)) {
					((CLevelingAbility) BehaviorSpells.ability(by, this.id)).setLevel(this.game.game, by,
							this.happening == Happening.HIGHER ? 2 : 1);
				}
				final CUnit from = by;
				this.spells.orders.add(() -> {
					// The order it still carries out would not be taken twice.
					stop(from);
					use(from, target);
				});
				break;
			case KILL:
				unit.kill(this.game.game);
				break;
			case RAISE:
				unit.kill(this.game.game);
				break;
			case TYPE:
				unit.setTypeId(this.game.game, War3ID.fromString(BehaviorSpells.OTHER_TYPE), true);
				break;
			case OWNER:
				unit.changeOwner(this.game.game, 1 - unit.getPlayerIndex(), true);
				break;
			default:
				final int which = this.happening.ordinal() - Happening.DISPEL_FOE_0.ordinal();
				final int dispel = which % BehaviorSpells.DISPELS.length;
				final int player = which < BehaviorSpells.DISPELS.length ? 1 - unit.getPlayerIndex() : unit.getPlayerIndex();
				this.dispeller = this.game.place(BehaviorSpells.dispeller(dispel), player, unit.getX() + 150, unit.getY() - 150);
				this.game.place(BehaviorSpells.PLAIN, player, unit.getX() + 150, unit.getY() + 100);
				this.spells.orders.add(() -> BehaviorSpells.dispel(this.game, this.dispeller, dispel, unit));
				break;
			}
		}

		private boolean isAutoCast(final CUnit caster) {
			final Object ability = BehaviorSpells.ability(caster, this.id);
			return (ability instanceof AbilityBuilderActiveAbility) && ((AbilityBuilderActiveAbility) ability).isAutoCastOn();
		}

		Played play() throws IOException {
			this.spells = new BehaviorSpells(this.id, BehaviorSpells.PARTNERS.getOrDefault(this.id, this.id), "Amim",
					"Aply").withDispels().lasting(SECONDS);
			this.game = new ContinuedGame(this.spells);
			final CUnit caster = this.game.place(BehaviorSpells.caster(this.id), 0, 1000, 1000);
			final CUnit target = this.game.place(BehaviorSpells.PLAIN, this.own ? 0 : 1, 1100, 1100);
			final CUnit body = this.game.place(BehaviorSpells.PLAIN, 1, 900, 1100);
			this.units.addAll(Arrays.asList(caster, target, body));
			try {
				this.game.playTo(2);
				body.kill(this.game.game);
				caster.setLife(this.game.game, 4000);
				target.setLife(this.game.game, 5000);
				target.setMana(500);
				if ((this.happening == Happening.LOWER) && this.used) {
					((CLevelingAbility) BehaviorSpells.ability(caster, this.id)).setLevel(this.game.game, caster, 2);
				}
				this.game.playTo(ORDER);
				if (this.used) {
					this.spells.orders.add(() -> use(caster, target));
				}
				for (final CUnit unit : new CUnit[] { caster, target }) {
					this.game.game.getPlayer(unit.getPlayerIndex()).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
				}
				int stopped = 0;
				for (int step = ORDER + 1; step < END; step++) {
					this.game.playTo(step);
					for (final CUnit unit : this.game.game.getUnits()) {
						if (!this.units.contains(unit) && !unit.getTypeId().toString().startsWith("w0")) {
							this.units.add(unit);
						}
					}
					for (int i = 0; i < this.units.size(); i++) {
						if (!buffs(this.units.get(i)).isEmpty()) {
							this.first.putIfAbsent(i, step);
						}
					}
					// Both would go on fighting, some only when a stun or poison is over.
					if (((stopped > 0) || this.first.containsKey(0) || this.first.containsKey(1) || (step == ORDER + 150))
							&& ((step < this.at) || (step > this.at + 25)
									|| !AGAINS.contains(this.happening))) {
						stopped++;
						if (!BehaviorSpells.KINDS.get(this.id).startsWith("NORMAL") || BehaviorSpells.ATTACKS.contains(this.id)
								|| this.id.matches("Ahea|Anhe")) {
							if (BehaviorSpells.ATTACKS.contains(this.id) && this.used && isAutoCast(caster)) {
								this.spells.orders.add(() -> this.game.order(caster, this.id,
										((AbilityBuilderActiveAbility) BehaviorSpells.ability(caster, this.id)).getAutoCastOffOrderId(), false));
							}
							stop(caster);
							stop(target);
							if (this.other != null) {
								stop(this.other);
							}
						}
					}
					if (this.carrier < this.units.size()) {
						final CUnit unit = this.units.get(this.carrier);
						if (step == this.at) {
							happen(unit);
						}
						if ((step == (this.at + 10)) && (this.dispeller != null)) {
							this.game.game.removeUnit(this.dispeller);
						}
						if ((step == (this.at + 20)) && (this.happening == Happening.RAISE)) {
							unit.resurrect(this.game.game);
						}
						if (step >= this.at) {
							this.carried.put(step, detailed(this.game, unit));
							this.looks.put(step, BehaviorSpells.state(unit));
						}
					}
				}
				for (final CUnit unit : this.units) {
					this.states.add(BehaviorSpells.state(unit));
					this.buffs.add(buffs(unit).toString());
				}
			}
			catch (final RuntimeException | StackOverflowError exc) {
				final StringBuilder text = new StringBuilder("threw " + exc);
				for (int i = 0; i < Math.min(5, exc.getStackTrace().length); i++) {
					text.append(" < ").append(exc.getStackTrace()[i]);
				}
				this.threw = text.toString();
			}
			this.game.close();
			return this;
		}

		private void stop(final CUnit unit) {
			if (!unit.isDead()) {
				unit.performDefaultBehavior(this.game.game);
				unit.order(this.game.game, OrderIds.stop, null);
			}
		}
	}

	private static List<String> buffs(final CUnit unit) {
		final List<String> buffs = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				buffs.add(ability.getAlias() + ":" + ability.getClass().getSimpleName().replaceAll("^AB|^C|Buff", ""));
			}
		}
		return buffs;
	}

	private static List<String> detailed(final ContinuedGame game, final CUnit unit) {
		final List<String> buffs = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				buffs.add(ability.getAlias() + ":" + ability.getClass().getSimpleName().replaceAll("^AB|^C|Buff", "") + " l"
						+ ((CBuff) ability).getLevel() + " "
						+ Math.round(((CBuff) ability).getDurationRemaining(game.game, unit) * 20));
			}
		}
		return buffs;
	}

	private static final String[] CARRIERS = { "caster", "target", "corpse" };
	/** Their buffs make the unit invulnerable first. */
	private static final List<String> LATER = Arrays.asList("AUsl", "AUim");
	/** Stays on until it is switched off. */
	private static final String SHIELD = "ANms";
	/** Its ability is off for as long as the buff is on, also on the unit that stole it. */
	private static final String WALK = "AOwk";
	private static final String HIDDEN = "Apiv";
	/** Its hold ends with the channel and not with the buff. */
	private static final String LEASH = "Amls";

	private static boolean isExpected(final String id, final Happening happening, final int unit) {
		if (id.equals(SHIELD)) {
			return happening != Happening.TYPE;
		}
		if (AGAINS.contains(happening) && (BehaviorSpells.KINDS.get(id).equals("TEMPLATE") || id.equals(HIDDEN))) {
			// The second aura has a buff of its own, and an attack ends the invisibility.
			return true;
		}
		if (id.equals(LEASH) && CARRIERS[unit % CARRIERS.length].equals("caster") && happening.name().startsWith("DISPEL")) {
			// The caster goes on channelling, and what it shows is let go when the channel ends.
			return true;
		}
		// The end of a form changes the type once more.
		return (id.equals(LEASH) && ((happening == Happening.STRIP) || (happening == Happening.STEAL_FOE)))
				|| (id.equals(WALK) && (happening == Happening.STEAL_FOE))
				|| (BehaviorSpells.FORMS.contains(id) && ((happening == Happening.TYPE) || (happening == Happening.RAISE)));
	}

	@Test
	void noBuffLeavesAnythingBehind() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final String before = System.setProperty("warsmash.abilityBuilderStrict", "true");
		final Map<String, List<String>> wrong = new TreeMap<>();
		int number = 0;
		try {
			for (final String id : BehaviorSpells.KINDS.keySet()) {
				for (int own = 0; own < 2; own++) {
					final Played plain = new Played(id, own == 1, true, Happening.NONE, 0, ORDER).play();
					for (final Map.Entry<Integer, Integer> carried : plain.first.entrySet()) {
						final int unit = carried.getKey();
						final String name = (own == 1 ? "own " : "foe ") + (unit < 3 ? CARRIERS[unit] : "new " + unit);
						final int at = Math.max(carried.getValue(), ORDER + 1) + (LATER.contains(id) ? 25 : 2);
						for (final Happening happening : Happening.values()) {
							if (all || KNOWN.contains(id + " " + name + " " + happening) || ((number++ % 13) == 0)) {
								play(id, own == 1, happening, unit, at, name, wrong);
							}
						}
					}
				}
			}
		}
		finally {
			if (before == null) {
				System.clearProperty("warsmash.abilityBuilderStrict");
			}
			else {
				System.setProperty("warsmash.abilityBuilderStrict", before);
			}
		}
		final StringBuilder text = new StringBuilder();
		wrong.forEach((what, where) -> text.append(what).append(" <= ").append(where).append('\n'));
		assertEquals("", text.toString());
	}

	/** Played every time: a buff stolen with its values, a second Impale, a shield and the type it was for. */
	private static final Set<String> KNOWN = Set.of("AEsh foe target STEAL_OWN", "Aprg foe target STEAL_OWN",
			"AUim foe target OTHER", "ANms foe caster TYPE", "ANia foe target STRIP",
			"AIrg foe target LOWER", "Arej foe target LOWER");

	private static void play(final String id, final boolean own, final Happening happening, final int unit, final int at,
			final String name, final Map<String, List<String>> wrong) throws IOException {
		final Played with = new Played(id, own, true, happening, unit, at).play();
		final Played without = new Played(id, own, false, happening, unit, at).play();
		if (System.getenv("BUFF_TABLE") != null) {
			System.err.println("TAB " + id + " " + name + " " + happening + " " + with.carried.get(at) + " " + with.carried.get(at + 9)
					+ " " + with.carried.get(at + 50) + " end " + with.buffs);
		}
		final String where = name + " " + happening;
		if (with.threw != null) {
			wrong.computeIfAbsent(id + ": " + with.threw, key -> new ArrayList<>()).add(where);
			return;
		}
		if (isExpected(id, happening, unit)) {
			return;
		}
		for (int i = 0; i < 2; i++) {
			if (!with.units.get(i).isDead() && !with.units.get(i).isRemovedFromGame()) {
				compare(id + ": at the end " + CARRIERS[i], with.states.get(i), without.states.get(i), where, wrong);
			}
		}
		if ((unit < 2) && !BehaviorSpells.FORMS.contains(id) && !with.units.get(unit).isDead()) {
			int since = 0;
			for (int step = at + 2; step < Math.min(at + 150, END); step++) {
				// What an ability takes back in the step after its buff is no fault.
				since = with.carried.get(step).equals(without.carried.get(step)) ? since + 1 : 0;
				if ((since > 3) && (happening != Happening.RAISE)
						&& compare(id + ": without the buff " + CARRIERS[unit], with.looks.get(step), without.looks.get(step), where, wrong)) {
					return;
				}
			}
		}
	}

	private static boolean compare(final String whose, final Map<String, String> with, final Map<String, String> without,
			final String where, final Map<String, List<String>> wrong) {
		boolean other = false;
		for (final Map.Entry<String, String> entry : with.entrySet()) {
			if (!entry.getValue().equals(without.get(entry.getKey())) && !entry.getKey().startsWith("orders.")) {
				wrong.computeIfAbsent(whose + " " + entry.getKey() + " " + without.get(entry.getKey()) + " -> " + entry.getValue(),
						key -> new ArrayList<>()).add(where);
				other = true;
			}
		}
		return other;
	}

	@Test
	void anInstantSpellOrderedTwiceInAStepIsCastOnce() throws IOException {
		for (final String id : new String[] { "ANms", "Absk" }) {
			final BehaviorSpells spells = new BehaviorSpells(id, "Amim", "Aply").lasting(SECONDS);
			final ContinuedGame game = new ContinuedGame(spells);
			final CUnit caster = game.place(BehaviorSpells.caster(id), 0, 1000, 1000);
			game.playTo(ORDER);
			final Map<String, String> before = BehaviorSpells.state(caster);
			final int on = ((AbilityBuilderActiveAbility) BehaviorSpells.ability(caster, id)).getBaseOrderId();
			spells.orders.add(() -> {
				game.order(caster, id, on, false);
				game.order(caster, id, on, false);
			});
			game.playTo(ORDER + 2);
			assertEquals(990f, caster.getMana(), id);
			assertEquals(1, buffs(caster).size(), id);
			if (id.equals(SHIELD)) {
				spells.orders.add(() -> game.order(caster, id,
						((AbilityBuilderActiveAbility) BehaviorSpells.ability(caster, id)).getOffOrderId(), false));
				game.playTo(ORDER + 4);
				assertEquals(before, BehaviorSpells.state(caster));
			}
			game.close();
		}
	}

	@Test
	void aUnitThatLosesAFormOrAnOrbWithItsTypeKeepsNothingOfIt() throws IOException {
		for (final String id : new String[] { "Acpf", "Aetf", "AHca" }) {
			for (final boolean other : new boolean[] { false, true }) {
				final BehaviorSpells spells = new BehaviorSpells(id, "Amim", "Aply").lasting(SECONDS);
				final ContinuedGame game = new ContinuedGame(spells);
				final CUnit unit = game.place(BehaviorSpells.caster(id), 0, 1000, 1000);
				final CUnit plain = game.place(BehaviorSpells.PLAIN, 0, 1500, 1500);
				game.playTo(ORDER);
				if (other) {
					spells.orders.add(() -> {
						if (BehaviorSpells.ATTACKS.contains(id)) {
							game.order(unit, id, ((AbilityBuilderActiveAbility) BehaviorSpells.ability(unit, id)).getAutoCastOnOrderId(), false);
						}
						else {
							BehaviorSpells.order(game, unit, id, unit, false);
						}
					});
					game.playTo(ORDER + 60);
				}
				for (final CUnit changed : new CUnit[] { unit, plain }) {
					changed.setTypeId(game.game, War3ID.fromString(BehaviorSpells.OTHER_TYPE), true);
				}
				game.playTo(ORDER + 70);
				assertEquals(BehaviorSpells.OTHER_TYPE, unit.getTypeId().toString(), id);
				for (final String key : new String[] { "stateModBuffs", "disabledAbilities", "attackModifiers", "damageTakenModificationListeners" }) {
					assertEquals(BehaviorSpells.state(plain).get(key), BehaviorSpells.state(unit).get(key), id + " " + other + " " + key);
				}
				game.close();
			}
		}
	}

	@Test
	void aWeakerRejuvenationLeavesNothingBesideTheStrongerOne() throws IOException {
		final BehaviorSpells spells = new BehaviorSpells("Arej", "Amim", "Aply").lasting(SECONDS);
		final ContinuedGame game = new ContinuedGame(spells);
		final CUnit weaker = game.place(BehaviorSpells.caster("Arej"), 0, 1000, 1000);
		final CUnit stronger = game.place(BehaviorSpells.caster("Arej"), 0, 1000, 1200);
		final CUnit target = game.place(BehaviorSpells.PLAIN, 0, 1200, 1100);
		game.playTo(ORDER);
		((CLevelingAbility) BehaviorSpells.ability(stronger, "Arej")).setLevel(game.game, stronger, 2);
		target.setLife(game.game, 4000);
		final Map<String, String> before = BehaviorSpells.state(target);
		spells.orders.add(() -> BehaviorSpells.order(game, stronger, "Arej", target, false));
		game.playTo(ORDER + 20);
		final Map<String, String> healed = BehaviorSpells.state(target);
		final CBuff buff = buff(target);
		assertEquals(2, buff.getLevel());
		spells.orders.add(() -> BehaviorSpells.order(game, weaker, "Arej", target, false));
		game.playTo(ORDER + 40);
		assertEquals(990f, weaker.getMana(), "the weaker one is cast");
		assertEquals(healed, BehaviorSpells.state(target));
		assertSame(buff, buff(target));
		spells.orders.add(() -> target.remove(game.game, buff));
		game.playTo(ORDER + 42);
		assertEquals(before, BehaviorSpells.state(target));
		game.close();
	}

	private static CBuff buff(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				return (CBuff) ability;
			}
		}
		return null;
	}
}
