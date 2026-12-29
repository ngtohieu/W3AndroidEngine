package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuffSlow;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/**
 * Every ability of the engine that puts a buff on a unit does so in a small world, something happens to the unit, the
 * buff or the caster, and in the end the unit is as one that went through the same without the buff.
 */
class BuffLifeTest extends LifeWorld {
	/** Its caster changes form, which has tests of its own. */
	private static final Set<String> FORMS = new HashSet<>(Arrays.asList("AEme", "ANcr", "ANrg", "Aave", "Abrf", "Abur",
			"Acpf", "Aetf", "Arav", "Astn", "AOhx", "Aply"));
	/** They need a mine under them or a building to go into. */
	private static final Set<String> NOT_IN_THIS_WORLD = new HashSet<>(Arrays.asList("Agl2", "Asac"));
	/** They have no time limit: Mind Rot lasts as long as there is mana to burn, Shadow Sight as long as the unit lives. */
	private static final Set<String> LASTING = new HashSet<>(Arrays.asList("ANmr", "Ashs"));
	/** The ability itself works on its unit, also after a script took the buff that shows it, until it ends. */
	private static final Set<String> ONLY_SHOWN = new HashSet<>(Arrays.asList("AHsl", "AIas", "AIms", "AIrm", "ANms", "AUts", "AUss",
			"Amfl", "Amls", "Apiv", "Apsh", "Arel"));
	/** Those they are done with to the end have a new owner. */
	private static final Set<String> CHANGES_OWNER = new HashSet<>(Arrays.asList("Apos", "Aps2"));
	/** They take mana or life from a dead target too, take its soul or leave a double of it. */
	private static final Set<String> WORK_ON_THE_DEAD = new HashSet<>(Arrays.asList("AEmb", "AHmt", "AIil", "AIso", "Aste"));
	private static final int LONGEST_WAIT = 90;

	/** What casters use on both units. */
	private static final List<String> OTHERS = Arrays.asList("Adis", "Adch", "Aprg", "Asps");

	private final Set<War3ID> seenIds = new LinkedHashSet<>();

	private enum Event {
		RUNS_OUT, REMOVED_BY_ID, REMOVED_ALL, DISPELLED, CANCELLED, PURGED, STOLEN, DIES, REVIVED, REVIVED_LATE, REMOVED,
		CHANGES_TYPE, CHANGES_OWNER, LOADED, INVULNERABLE, IMMUNE, PAUSED, CASTER_DIES, CASTER_REMOVED,
		CASTER_LOSES_ABILITY, CASTER_CHANGES_LEVEL, AGAIN, AGAIN_BY_ANOTHER, AGAIN_AT_HIGHER_LEVEL,
		AGAIN_AT_LOWER_LEVEL
	}

	private List<String> ids() throws Exception {
		newWorld(new ArrayList<>());
		final Map<?, ?> codes = (Map<?, ?>) TestObjects.get(this.world.game.getAbilityData(),
				"codeToAbilityTypeDefinition");
		final Set<String> ids = new TreeSet<>();
		for (final Object id : codes.keySet()) {
			final String text = ((War3ID) id).asStringValue();
			if (text.startsWith("A") && !FORMS.contains(text) && !LASTING.contains(text)
					&& !NOT_IN_THIS_WORLD.contains(text)) {
				ids.add(text);
			}
		}
		return new ArrayList<>(ids);
	}

	private static World world(final List<String> ids, final float duration) {
		final List<String> all = new ArrayList<>(ids);
		all.addAll(OTHERS);
		return new World(all, duration);
	}

	/** A possessed unit is compared with one that a spell gave to the same player. */
	private void takenAlike(final CUnit unit, final CUnit twin) {
		if (!unit.isRemovedFromGame() && !unit.isDead() && (unit.getPlayerIndex() != twin.getPlayerIndex())) {
			twin.changeOwner(this.world.game, unit.getPlayerIndex(), true);
			twin.markTakenBySpell(this.world.game);
			TestObjects.set(twin, "spellOwnerChangeStep", TestObjects.get(unit, "spellOwnerChangeStep"));
		}
	}

	private CUnit[] row(final String enemy, final float y) {
		return new CUnit[] { this.world.place("Xh01", 0, 600, y), this.world.place(enemy, 1, 800, y),
				this.world.place("x001", 0, 600, y + 150) };
	}

	private void use(final CUnit caster, final CAbility ability, final CUnit target) {
		if (!cast(caster, ability, target)) {
			caster.order(this.world.game, OrderIds.attack, target);
		}
	}

	private void happens(final Event event, final CUnit[] row, final CUnit[] twins, final CUnit unit, final CUnit twin,
			final CAbility ability) throws Throwable {
		final CSimulation game = this.world.game;
		final CUnit[] both = { unit, twin };
		switch (event) {
		case REMOVED_BY_ID:
			for (List<CBuff> on = buffs(unit); !on.isEmpty(); on = buffs(unit)) {
				unit.removeByScript(game, on.get(0));
			}
			break;
		case REMOVED_ALL:
			removeAll(unit);
			break;
		case DISPELLED:
			castOnBoth("Adis", unit, twin);
			break;
		case CANCELLED:
			castOnBoth("Adch", unit, twin);
			break;
		case PURGED:
			castOnBoth("Aprg", unit, twin);
			break;
		case STOLEN:
			castOnBoth("Asps", unit, twin);
			break;
		case DIES:
		case REVIVED:
		case REVIVED_LATE:
			unit.kill(game);
			twin.kill(game);
			if (event != Event.DIES) {
				steps(event == Event.REVIVED ? 5 : 100);
				for (final CUnit dead : both) {
					if (dead.isHero()) {
						dead.reviveHeroAtPoint(game, dead.getX(), dead.getY(), false);
					}
					else {
						dead.resurrect(game);
					}
				}
			}
			break;
		case REMOVED:
			game.removeUnit(unit);
			game.removeUnit(twin);
			break;
		case CHANGES_TYPE:
			for (final CUnit changed : both) {
				changed.setTypeId(game, War3ID.fromString(changed.isHero() ? "Xh02" : "x002"), true);
			}
			break;
		case CHANGES_OWNER:
			unit.changeOwner(game, 2, true);
			twin.changeOwner(game, 2, true);
			break;
		case LOADED: {
			final CUnit[] carriers = new CUnit[2];
			for (int i = 0; i < 2; i++) {
				carriers[i] = this.world.place("x003", both[i].getPlayerIndex(), both[i].getX(), both[i].getY());
				carriers[i].getCargoData().addUnit(carriers[i], both[i]);
			}
			steps(40);
			for (final CUnit carrier : carriers) {
				carrier.getCargoData().unloadAllInstant(game, carrier);
			}
			break;
		}
		case INVULNERABLE:
			unit.setInvulnerable(game, true);
			twin.setInvulnerable(game, true);
			steps(30);
			unit.setInvulnerable(game, false);
			twin.setInvulnerable(game, false);
			break;
		case IMMUNE:
			unit.setMagicImmune(true);
			twin.setMagicImmune(true);
			steps(30);
			unit.setMagicImmune(false);
			twin.setMagicImmune(false);
			break;
		case PAUSED:
			unit.pauseByScript(true, game);
			twin.pauseByScript(true, game);
			steps(100);
			unit.pauseByScript(false, game);
			twin.pauseByScript(false, game);
			break;
		case CASTER_DIES:
			row[0].kill(game);
			twins[0].kill(game);
			break;
		case CASTER_REMOVED:
			game.removeUnit(row[0]);
			game.removeUnit(twins[0]);
			break;
		case CASTER_LOSES_ABILITY:
			row[0].remove(game, ability);
			break;
		case CASTER_CHANGES_LEVEL:
			setLevel(row[0], ability, 2);
			break;
		case AGAIN:
			steps(20);
			use(row[0], ability, row[1]);
			twins[0].order(game, OrderIds.attack, twins[1]);
			steps(20);
			break;
		case AGAIN_BY_ANOTHER:
		case AGAIN_AT_HIGHER_LEVEL:
		case AGAIN_AT_LOWER_LEVEL: {
			final CUnit another = this.world.place("Xh01", 0, 500, row[0].getY());
			final CUnit twinOfAnother = this.world.place("Xh01", 0, 500, twins[0].getY());
			final CAbility same = add(another, ability.getAlias());
			setLevel(another, same, event == Event.AGAIN_AT_HIGHER_LEVEL ? 2 : 1);
			use(another, same, row[1]);
			twinOfAnother.order(game, OrderIds.attack, twins[1]);
			steps(20);
			another.order(game, OrderIds.stop, null);
			twinOfAnother.order(game, OrderIds.stop, null);
			if (another.getAbilities().contains(same)) {
				another.remove(game, same);
			}
			break;
		}
		default:
			break;
		}
	}

	/** Where the script does not see the buffs that are on the unit. */
	private String seenByScript(final CUnit unit) throws Throwable {
		final List<CBuff> on = buffs(unit);
		final int seen = matching(unit).size();
		String wrong = seen == on.size() ? "" : " counted " + seen + " of " + on.size();
		final Set<War3ID> ids = new LinkedHashSet<>();
		int byKind = 0;
		for (int kind = 0; kind < 2; kind++) {
			byKind += ((Collection<?>) native_("UnitNatives", "matchingBuffs", unit, kind == 0, kind == 1, false, false,
					true, true, false)).size();
		}
		if (byKind != on.size()) {
			wrong += " " + byKind + " good and bad ones of " + on.size();
		}
		for (final CBuff buff : on) {
			ids.add(buff.getAlias());
			if (unit.getAbilityByRawcode(buff.getAlias()) == null) {
				wrong += " does not find " + buff.getAlias();
			}
		}
		for (final War3ID id : this.seenIds) {
			final CAbility found = unit.getAbilityByRawcode(id);
			if (!ids.contains(id) && (found instanceof CBuff)) {
				wrong += " still finds " + id;
			}
		}
		this.seenIds.addAll(ids);
		return wrong;
	}

	/** What is left of the buffs of the ability after the event, empty if nothing is; null if it gives none. */
	private String leftOver(final String id, final String enemy, final Event event, final boolean endless)
			throws Throwable {
		final CSimulation game = this.world.game;
		this.shown.clear();
		this.scales.clear();
		final CUnit[] row = row(enemy, 500);
		final CUnit[] twins = row(enemy, 1700);
		row[2].setLife(game, 3000);
		twins[2].setLife(game, 3000);
		steps(2);
		final CAbility ability = add(row[0], War3ID.fromString(id));
		setLevel(row[0], ability, event == Event.AGAIN_AT_LOWER_LEVEL ? 2 : 1);
		if (cast(row[0], ability, row[1])) {
			steps(25);
		}
		int at = -1;
		for (int i = 0; (i < LONGEST_WAIT) && (at < 0); i++) {
			at = !buffs(row[1]).isEmpty() ? 1 : !buffs(row[2]).isEmpty() ? 2 : !buffs(row[0]).isEmpty() ? 0 : -1;
			if (at < 0) {
				if (i == 0) {
					row[0].order(game, OrderIds.attack, row[1]);
					twins[0].order(game, OrderIds.attack, twins[1]);
				}
				steps(1);
			}
		}
		if (at < 0) {
			clear("");
			return null;
		}
		steps(3);
		final CUnit unit = row[at];
		final CUnit twin = twins[at];
		this.seenIds.clear();
		String left = seenByScript(unit);
		happens(event, row, twins, unit, twin, ability);
		left += seenByScript(unit);
		if (((event == Event.REMOVED_BY_ID) || (event == Event.REMOVED_ALL)) && buffs(unit).isEmpty()
				&& !ONLY_SHOWN.contains(id)) {
			left += difference(lookNow(twin), lookNow(unit));
		}
		for (final CUnit caster : new CUnit[] { row[0], twins[0] }) {
			if (!caster.isRemovedFromGame() && !caster.isDead()) {
				caster.order(game, OrderIds.stop, null);
			}
		}
		if (!row[0].isRemovedFromGame() && row[0].getAbilities().contains(ability)) {
			row[0].remove(game, ability);
		}
		steps(200);
		if (CHANGES_OWNER.contains(id)) {
			takenAlike(unit, twin);
		}
		if (endless) {
			for (final CUnit one : new ArrayList<>(game.getUnits())) {
				removeAll(one);
			}
			steps(60);
		}
		for (int i = 0; i < row.length; i++) {
			for (final CUnit one : new CUnit[] { row[i], twins[i] }) {
				if (!one.isDead()) {
					one.setLife(game, one.getMaximumLife());
					one.setMana(100);
				}
			}
			// The caster of a possession dies of it.
			if (!row[i].isRemovedFromGame() && !((i == 0) && row[0].isDead() && CHANGES_OWNER.contains(id))) {
				left += difference(look(twins[i]), look(row[i]));
			}
		}
		left += seenByScript(unit);
		if (!this.shown.isEmpty() && !row[0].isRemovedFromGame() && !unit.isRemovedFromGame()) {
			left += " " + this.shown.size() + " pictures or sounds";
		}
		return clear(left.isEmpty() ? "" : id + " " + event + " " + ability.getClass().getSimpleName() + left);
	}

	private void nothingStays(final String enemy, final float duration, final int atLeast, final Event... events)
			throws Throwable {
		final List<String> ids = ids();
		nothingStays(ids, new World(ids, duration), enemy, duration == 0, atLeast, events);
	}

	private void nothingStays(final List<String> ids, final World story, final String enemy, final boolean endless,
			final int atLeast, final Event... events) throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(story);
		int giving = 0;
		for (final String id : ids) {
			boolean gives = true;
			for (int i = 0; (i < events.length) && gives; i++) {
				if (this.uses > 40) {
					newWorld(story);
				}
				try {
					final String left = leftOver(id, enemy, events[i], endless);
					gives = left != null;
					if (gives && !left.isEmpty()) {
						faults.add(left);
					}
				}
				catch (final Throwable e) {
					faults.add(id + " " + events[i] + " " + e + " " + Arrays.toString(Arrays.copyOf(e.getStackTrace(), 4)));
					newWorld(story);
				}
			}
			giving += gives ? 1 : 0;
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(giving >= atLeast, "buffs of " + giving + " abilities");
	}

	@Test
	void aUnitIsAsBeforeWhenItsBuffsAreGone() throws Throwable {
		nothingStays("x001", 3, 100, Event.values());
	}

	@Test
	void aHeroIsAsBeforeWhenItsBuffsAreGone() throws Throwable {
		nothingStays("Xh01", 3, 95, Event.RUNS_OUT, Event.REMOVED_BY_ID, Event.DISPELLED, Event.REVIVED,
				Event.REVIVED_LATE, Event.CHANGES_TYPE, Event.AGAIN_BY_ANOTHER);
	}

	@Test
	void aBuffWithoutTimeLimitLeavesNothingWhenItIsTakenAway() throws Throwable {
		nothingStays("x001", 0, 80, Event.REMOVED_ALL, Event.REVIVED, Event.CASTER_CHANGES_LEVEL, Event.AGAIN_BY_ANOTHER);
	}

	@Test
	void aBuffThatWouldLastForEverLeavesNothing() throws Throwable {
		final List<String> ids = new ArrayList<>(LASTING);
		nothingStays(ids, world(ids, 3), "x001", true, 2, Event.values());
		nothingStays(ids, world(ids, 3), "Xh01", true, 2, Event.values());
	}

	@Test
	void aSilenceOfEveryKindLeavesNothing() throws Throwable {
		final List<String> ids = Arrays.asList("ANsi");
		for (final int kinds : new int[] { 0, 1, 2, 4, 8, 15 }) {
			final World story = new World(Arrays.asList("ANsi", "Adis", "Adch", "Aprg", "Asps"), 3) {
				@Override
				void write(final StringBuilder text, final String id, final String code, final int... numbers) {
					super.write(text, id, code, numbers);
					if (code.equals("ANsi")) {
						text.append("DataA1=" + kinds + "\nDataA2=" + kinds + "\n");
					}
				}
			};
			nothingStays(ids, story, "x001", false, 1, Event.values());
			nothingStays(ids, story, "Xh01", false, 1, Event.values());
		}
	}

	/** A script ends the target in the event of the spell's effect: the buff comes to one that is dead or gone. */
	private String targetGoneBeforeTheBuff(final String id, final boolean removed) throws Throwable {
		final CSimulation game = this.world.game;
		this.shown.clear();
		this.scales.clear();
		final CUnit[] row = row("x001", 500);
		final CUnit[] twins = row("x001", 1700);
		row[2].setLife(game, 3000);
		twins[2].setLife(game, 3000);
		steps(2);
		final CAbility ability = add(row[0], War3ID.fromString(id));
		final List<CUnit> ended = new ArrayList<>();
		row[0].addEvent(new CWidgetEvent(null, row[0], null, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				final CUnit target = ((CommonTriggerExecutionScope) scope).getSpellTargetUnit();
				if ((target != null) && (target != row[0]) && ended.isEmpty()) {
					for (final CUnit one : new CUnit[] { target, twins[target == row[1] ? 1 : 2] }) {
						ended.add(one);
						if (removed) {
							game.removeUnit(one);
						}
						else {
							one.kill(game);
						}
					}
				}
			}
		});
		cast(row[0], ability, row[1]);
		steps(45);
		if (ended.isEmpty()) {
			clear("");
			return null;
		}
		String left = buffs(ended.get(0)).isEmpty() || removed ? "" : " " + buffs(ended.get(0)).size() + " buffs on the dead";
		row[0].order(game, OrderIds.stop, null);
		row[0].remove(game, ability);
		if (!removed) {
			ended.get(0).resurrect(game);
			ended.get(1).resurrect(game);
			steps(2);
			left += difference(look(ended.get(1)), look(ended.get(0)));
		}
		steps(200);
		if (!removed && !CHANGES_OWNER.contains(id)) {
			left += difference(look(ended.get(1)), look(ended.get(0)));
		}
		left += this.shown.isEmpty() ? "" : " " + this.shown.size() + " pictures or sounds";
		return clear(left.isEmpty() ? "" : id + (removed ? " removed" : " dead") + left);
	}

	@Test
	void aBuffDoesNotComeToTheDead() throws Throwable {
		final List<String> ids = ids();
		ids.addAll(Arrays.asList("AOhx", "Aply"));
		ids.removeAll(WORK_ON_THE_DEAD);
		final World story = world(ids, 3);
		final List<String> faults = new ArrayList<>();
		newWorld(story);
		int casts = 0;
		for (final String id : ids) {
			for (final boolean removed : new boolean[] { false, true }) {
				if (this.uses > 40) {
					newWorld(story);
				}
				final String left = targetGoneBeforeTheBuff(id, removed);
				casts += left == null ? 0 : 1;
				if ((left != null) && !left.isEmpty()) {
					faults.add(left);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(casts > 80, "casts " + casts);
	}

	/** The buffs that casters give their targets, all at the same time; empty if none does. */
	private List<CBuff> give(final String id, final CUnit[] targets, final float side) throws Throwable {
		final CSimulation game = this.world.game;
		final List<CUnit> casters = new ArrayList<>();
		final List<CAbility> abilities = new ArrayList<>();
		final List<CBuff> before = buffs(targets[0]);
		for (final CUnit target : targets) {
			final CUnit caster = this.world.place("Xh01", 0, 600, target.getY() + side);
			casters.add(caster);
			abilities.add(add(caster, War3ID.fromString(id)));
		}
		for (int i = 0; i < targets.length; i++) {
			use(casters.get(i), abilities.get(i), targets[i]);
		}
		final List<CBuff> given = new ArrayList<>();
		for (int i = 0; (i < 45) && given.isEmpty(); i++) {
			steps(1);
			for (final CBuff buff : buffs(targets[0])) {
				if (before.stream().noneMatch(old -> old == buff)) {
					given.add(buff);
				}
			}
		}
		steps(2);
		for (int i = 0; i < targets.length; i++) {
			casters.get(i).order(game, OrderIds.stop, null);
			if (casters.get(i).getAbilities().contains(abilities.get(i))) {
				casters.get(i).remove(game, abilities.get(i));
			}
		}
		return given;
	}

	private static String names(final CUnit unit) {
		final List<String> names = new ArrayList<>();
		for (final CBuff buff : buffs(unit)) {
			names.add(buff.getClass().getSimpleName() + buff.getAlias());
		}
		return names.toString();
	}

	/** Two buffs on one unit, one of which goes, against a unit that had only the other; null if both cannot be on it. */
	private String leftOfTwo(final String first, final String second, final boolean secondGoes) throws Throwable {
		final CSimulation game = this.world.game;
		this.shown.clear();
		this.scales.clear();
		final CUnit unit = this.world.place("x001", 1, 800, 600);
		final CUnit twin = this.world.place("x001", 1, 800, 1700);
		final CUnit[] one = { unit };
		final CUnit[] both = { unit, twin };
		final List<CBuff> given = give(first, secondGoes ? both : one, 0);
		final List<CBuff> next = give(second, secondGoes ? one : both, 150);
		if (given.isEmpty() || next.isEmpty()) {
			// A sleeping or whirling unit takes no second spell.
			clear("");
			return null;
		}
		for (final CBuff buff : secondGoes ? next : given) {
			if (buffs(unit).stream().anyMatch(on -> on == buff)) {
				unit.removeByScript(game, buff);
			}
		}
		steps(3);
		String left = "";
		if (names(unit).equals(names(twin))) {
			// The two were lifted at different moments.
			left = difference(lookNow(twin).replaceAll("(?m)^.*flyHeight=.*$\n", ""),
					lookNow(unit).replaceAll("(?m)^.*flyHeight=.*$\n", ""));
		}
		steps(200);
		for (final CUnit healed : both) {
			healed.setLife(game, healed.getMaximumLife());
			healed.setMana(100);
		}
		left += difference(look(twin), look(unit));
		return clear(left.isEmpty() ? "" : first + "+" + second + " without " + (secondGoes ? second : first) + left);
	}

	/** A spell's part of the color and the one a script gives do not undo each other. */
	@Test
	void aSpellsPartOfTheColorStaysApart() throws Throwable {
		newWorld(new ArrayList<>());
		final CSimulation game = this.world.game;
		final CUnit unit = this.world.place("x001", 0, 0, 0);
		game.holdUnitAlpha(unit, 0.5f);
		unit.setTypeId(game, War3ID.fromString("x002"), true);
		assertShown(unit, 1, 0.5f);
		game.changeUnitVertexColor(unit, 1, 1, 1, 0.5f);
		assertShown(unit, 1, 0.25f);
		game.holdUnitAlpha(unit, 0);
		assertShown(unit, 1, 0);
		game.releaseUnitAlpha(unit, 0.5f);
		assertShown(unit, 1, 0);
		game.releaseUnitAlpha(unit, 0);
		assertShown(unit, 1, 0.5f);

		// A game saved while the spell's part was still in the color itself.
		game.releaseUnitAlpha(unit, 0.5f);
		assertShown(unit, 1, 1);
		game.releaseUnitAlpha(unit, 0.5f);
		assertShown(unit, 1, 1);

		final ABBuffSlow slow = new ABBuffSlow(game.getHandleIdAllocator().createId(), null, new HashMap<>(), null,
				unit, 30, 0.5f, 0.5f, false);
		unit.add(game, slow);
		unit.setTypeId(game, War3ID.fromString("x001"), true);
		assertShown(unit, 0.6f, 1);
		unit.remove(game, slow);
		assertShown(unit, 1, 1);

		// The ethereal look lies on the script's color and leaves it behind.
		game.changeUnitVertexColor(unit, 0.8f, 1, 1, 1);
		final StateModBuff ethereal = new StateModBuff(StateModBuffType.ETHEREAL, 1);
		unit.addStateModBuff(ethereal);
		unit.computeUnitState(game, StateModBuffType.ETHEREAL);
		assertShown(unit, 0.6f, 0.5f);
		unit.removeStateModBuff(ethereal);
		unit.computeUnitState(game, StateModBuffType.ETHEREAL);
		assertShown(unit, 0.8f, 1);

		// A script's color stays through a change of type, its alpha does not.
		game.setUnitScriptColor(unit, 0.7f, 0.5f, 0.25f, 0.5f);
		unit.setTypeId(game, War3ID.fromString("x001"), true);
		assertShown(unit, 0.7f, 1);

		// Turning invisible and being seen again both leave the unit its color at full alpha.
		final StateModBuff invisible = new StateModBuff(StateModBuffType.INVISIBLE, 1);
		game.setUnitScriptColor(unit, 0.7f, 0.5f, 0.25f, 0.5f);
		unit.addStateModBuff(invisible);
		unit.computeUnitState(game, StateModBuffType.INVISIBLE);
		assertShown(unit, 0.7f, 1);
		game.changeUnitVertexColor(unit, 0.7f, 0.5f, 0.25f, 0.5f);
		unit.removeStateModBuff(invisible);
		unit.computeUnitState(game, StateModBuffType.INVISIBLE);
		assertShown(unit, 0.7f, 1);

		// A pause shows a unit whose invisibility a pause breaks, and its end hides it again; both change its look.
		unit.addStateModBuff(
				new StateModBuff(StateModBuffType.INVISIBLE, 1 | StateModBuff.INVISIBLE_UNLESS_PAUSED));
		unit.computeUnitState(game, StateModBuffType.INVISIBLE);
		for (final boolean paused : new boolean[] { true, false }) {
			game.changeUnitVertexColor(unit, 0.7f, 0.5f, 0.25f, 0.5f);
			unit.pauseByScript(paused, game);
			assertShown(unit, 0.7f, 1);
		}
	}

	private static void assertShown(final CUnit unit, final float red, final float alpha) {
		final float[] color = unit.getShownVertexColor();
		assertEquals(red, color[0], 0.001f);
		assertEquals(alpha, color[3], 0.001f);
	}

	@Test
	void twoBuffsOfDifferentKindsEndInEitherOrder() throws Throwable {
		final List<String> ids = Arrays.asList("AEer", "AEsh", "AHbn", "AHtb", "AIsa", "ANab", "ANcp", "ANdh", "ANsi",
				"ANso", "AUfa", "AUim", "AUsl", "Aams", "Ablo", "Aclf", "Acri", "Acrs", "Acyc", "Aens", "Afae", "Ainf",
				"Aivs", "Apoi", "Aprg", "Aslo", "Aspl", "Auhf");
		newWorld(ids);
		final List<String> faults = new ArrayList<>();
		for (final String first : ids) {
			for (final String second : ids) {
				if (this.uses > 60) {
					newWorld(ids);
				}
				if (!first.equals(second)) {
					faults.add(leftOfTwo(first, second, false));
					faults.add(leftOfTwo(first, second, true));
				}
			}
		}
		faults.removeIf(Objects::isNull);
		assertTrue(faults.size() > 1300, faults.size() + " pairs");
		faults.removeIf(String::isEmpty);
		assertEquals("", String.join("\n", faults));
	}

	private enum Move {
		UNIT_LEAVES, SOURCE_LEAVES, ONE_SOURCE_OF_TWO_GOES
	}

	private void moveAway(final CUnit unit) {
		unit.setPoint(unit.getX() + 4000, unit.getY(), this.world.game.getWorldCollision(),
				this.world.game.getRegionManager());
	}

	private static boolean channels(final CUnit unit) {
		return (unit.getCurrentBehavior() != null) && unit.getCurrentBehavior().isChanneling();
	}

	/** What a unit keeps of an area it is no longer in while the area goes on, or null if the ability gives nothing. */
	private String keptOf(final String id, final Move move) throws Throwable {
		final CSimulation game = this.world.game;
		this.shown.clear();
		this.scales.clear();
		final CUnit[] row = row("x001", 500);
		final CUnit[] twins = row("x001", 1700);
		final CUnit second = this.world.place("Xh01", 0, 700, 350);
		final CUnit secondTwin = this.world.place("Xh01", 0, 700, 1550);
		steps(2);
		final CAbility ability = add(row[0], War3ID.fromString(id));
		use(row[0], ability, row[1]);
		if (move == Move.ONE_SOURCE_OF_TWO_GOES) {
			use(second, add(second, War3ID.fromString(id)), row[1]);
		}
		int at = -1;
		for (int i = 0; (i < LONGEST_WAIT) && (at < 0); i++) {
			steps(1);
			at = !buffs(row[1]).isEmpty() ? 1 : !buffs(row[2]).isEmpty() ? 2 : -1;
		}
		if (at < 0) {
			clear("");
			return null;
		}
		steps(3);
		final CUnit unit = row[at];
		final CUnit twin = twins[at];
		final boolean aura = buffs(unit).get(0).isAura();
		final String within = lookNow(unit);
		final boolean channeled = channels(second);
		// Nobody follows the other one out of the area.
		for (final CUnit fighter : new CUnit[] { unit, twin, row[0], twins[0], second, secondTwin }) {
			if ((fighter.getCurrentBehavior() != null) && !fighter.getCurrentBehavior().isChanneling()) {
				fighter.order(game, OrderIds.holdposition, null);
			}
		}
		String left = "";
		switch (move) {
		case UNIT_LEAVES:
			moveAway(unit);
			moveAway(twin);
			break;
		case SOURCE_LEAVES:
			moveAway(row[0]);
			moveAway(twins[0]);
			break;
		default:
			game.removeUnit(row[0]);
			game.removeUnit(twins[0]);
			steps(100);
			// An area whose spell has run out by itself holds nobody.
			if (aura && (channels(second) || !channeled)) {
				// One entry less in the lists, the same speeds and values.
				left = difference(within.replaceAll("(?m)^.*nonStacking.*$\n", ""),
						lookNow(unit).replaceAll("(?m)^.*nonStacking.*$\n", ""));
			}
			game.removeUnit(second);
			game.removeUnit(secondTwin);
			break;
		}
		steps(200);
		if (CHANGES_OWNER.contains(id)) {
			takenAlike(unit, twin);
		}
		for (final CUnit one : new CUnit[] { unit, twin }) {
			one.setLife(game, one.getMaximumLife());
			one.setMana(100);
		}
		left += difference(look(twin), look(unit));
		return clear(left.isEmpty() ? "" : id + " " + move + left);
	}

	@Test
	void anAreaKeepsNoHoldOnAUnitThatIsNoLongerInIt() throws Throwable {
		final List<String> ids = ids();
		newWorld(ids);
		final List<String> faults = new ArrayList<>();
		for (final String id : ids) {
			for (final Move move : Move.values()) {
				if (this.uses > 40) {
					newWorld(ids);
				}
				try {
					faults.add(keptOf(id, move));
				}
				catch (final Exception e) {
					faults.add(id + " " + move + " " + e + " " + Arrays.toString(Arrays.copyOf(e.getStackTrace(), 9)));
					newWorld(ids);
				}
			}
		}
		faults.removeIf(Objects::isNull);
		assertTrue(faults.size() > 250, faults.size() + " cases");
		faults.removeIf(String::isEmpty);
		assertEquals("", String.join("\n", faults));
	}

	/** A field of casters, each with one ability and with an enemy and a friend at hand. */
	private static final class Field extends World {
		private static final int IN_A_ROW = 5;
		private final List<String> ids;

		private Field(final List<String> ids) {
			super(ids, 3);
			this.ids = ids;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < this.ids.size(); i++) {
					final float x = 400 + ((i % IN_A_ROW) * 750);
					final float y = 400 + ((i / IN_A_ROW) * 750);
					final CUnit caster = game.place("Xh01", 0, x, y);
					final CUnit enemy = game.place("x001", 1, x + 200, y);
					game.place("x001", 0, x, y + 150);
					final CAbility ability = game.game.getAbilityData().getAbilityType(War3ID.fromString(this.ids.get(i)))
							.createAbility(game.game.getHandleIdAllocator().createId());
					caster.add(game.game, ability);
					enemy.order(game.game, OrderIds.holdposition, null);
				}
			}
			if (step == 5) {
				final List<CUnit> placed = new ArrayList<>(game.game.getUnits());
				for (int i = 0; i < this.ids.size(); i++) {
					final CUnit caster = placed.get(i * 3);
					final CUnit enemy = placed.get((i * 3) + 1);
					if (!cast(game.game, caster, caster.getAbilityByRawcode(War3ID.fromString(this.ids.get(i))), enemy)) {
						caster.order(game.game, OrderIds.attack, enemy);
					}
				}
			}
		}
	}

	private static List<List<String>> fields(final List<String> ids) {
		final List<List<String>> fields = new ArrayList<>();
		for (int i = 0; i < ids.size(); i += 25) {
			fields.add(new ArrayList<>(ids.subList(i, Math.min(ids.size(), i + 25))));
		}
		return fields;
	}

	@Test
	void aGameSavedWhileBuffsAreOnGoesOnTheSame() throws Exception {
		final StringBuilder faults = new StringBuilder();
		for (final List<String> ids : fields(ids())) {
			final String fault = ContinuedGame.differences(new Field(ids), 14, 74, 20, 150);
			if (!fault.isEmpty()) {
				faults.append(ids).append(fault);
			}
		}
		assertEquals("", faults.toString());
	}

	/** The saves of the test above are worth something only while the buffs are on. */
	@Test
	void theBuffsAreOnWhenTheGameIsSaved() throws Exception {
		final Set<String> on = new TreeSet<>();
		for (final List<String> ids : fields(ids())) {
			final ContinuedGame game = new ContinuedGame(new Field(ids));
			for (int step = 14; step <= 74; step += 20) {
				game.playTo(step);
				for (final CUnit unit : game.game.getUnits()) {
					buffs(unit).forEach(buff -> on.add(buff.getClass().getSimpleName() + buff.getAlias()));
				}
			}
			game.close();
		}
		assertTrue(on.size() > 100, on.size() + " " + on);
	}
}
