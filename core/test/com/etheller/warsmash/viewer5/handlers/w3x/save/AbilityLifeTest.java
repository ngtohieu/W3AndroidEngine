package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;

/**
 * The abilities described in files, those of items and of mines: whatever happens to the unit that has one, once the
 * ability is gone the unit is like its neighbour that never had it.
 */
class AbilityLifeTest extends LifeWorld {
	private static final String ITEM_AND_MINE_ABILITIES = "AIta Aenc Aent Aegm AIil AIso AIha AImr AIra AItp AIan AIrs"
			+ " AIco AIcf Aste AIwb Aami AIfl Aret AIpv ANsa ANpr Ablp AIrt AUds Ashs AIgl Aspb AIbl AImo AIrb AIfa AIda"
			+ " AIsa AIsp Amin Agld Abgm Aaha Ahar Awha Ahrl Apit AIat AIab AIim AIsm AIam AIxm AIde AIml AImm AIsi"
			+ " AIfs AImi AIem AIgo AIlu AIlm";
	/** Gifts that stay with the unit, and those that make it another unit or give it another ability for good. */
	private static final Set<String> CHANGES_THE_UNIT = Set.of("AIim", "AIsm", "AIam", "AIxm", "AImi", "Adtn", "Acpf",
			"Acha", "Asac", "Adec");
	/** They bring the unit back to the type it had when it took the form, whatever a script made of it. */
	private static final Set<String> FORMS = Set.of("AEme", "ANcr", "ANrg", "Aave", "Abrf", "Abur", "Aetf", "Arav", "Astn");
	private static final Set<String> RISES_AGAIN = Set.of("ACrn", "AOre", "Aphx");
	/** What the test's own units have no data for: a form without a type, the soul in a trap, a bought sight. */
	private static final Set<String> NOT_CAST = Set.of("Aply", "AOhx", "AIso", "Ashs");
	/**
	 * What a new level does to the life an item gives is not known: the life bonus keeps that of the first level. Neither
	 * is what becomes of a unit in an aura for melee or ranged attackers that at its second level, by the numbers of this
	 * test, names neither.
	 */
	private static final Set<String> LEVEL_NOT_MEASURED = Set.of("AIml", "AEar", "AOac", "Aakb");

	private enum Event {
		REMOVED, LEVEL, LEVEL_WHILE_OFF, OFF_AND_ON, OFF_AND_REMOVED, TYPE, OFF_AND_TYPE, OWNER, DEATH, LOADED
	}

	static List<String> abilityIds() throws IOException {
		final Set<String> ids = new TreeSet<>(Arrays.asList(ITEM_AND_MINE_ABILITIES.split(" ")));
		try (DirectoryStream<Path> files = Files.newDirectoryStream(Path.of("assets/abilityBehaviors"), "*.json")) {
			for (final Path file : files) {
				final Matcher matcher = Pattern.compile("\"id\"\\s*:\\s*\"(A...)\"")
						.matcher(new String(Files.readAllBytes(file)));
				while (matcher.find()) {
					ids.add(matcher.group(1));
				}
			}
		}
		return new ArrayList<>(ids);
	}

	private void setAvailable(final CUnit unit, final War3ID id, final boolean available) {
		this.world.game.getPlayer(unit.getPlayerIndex()).setAbilityEnabled(this.world.game, id, available);
		steps(3);
	}

	private void setLevel(final CUnit unit, final War3ID id, final CAbility ability, final int level) throws Throwable {
		if (ability instanceof CLevelingAbility) {
			final Method method = Class.forName("com.etheller.warsmash.parsers.jass.AbilityNatives").getDeclaredMethod(
					"applyLevel", CSimulation.class, CUnit.class, War3ID.class, CLevelingAbility.class, int.class);
			method.setAccessible(true);
			call(method, null, new Object[] { this.world.game, unit, id, ability, level });
		}
	}

	private void happen(final Event event, final CUnit[] both, final War3ID id, final CAbility ability,
			final boolean hero) throws Throwable {
		final CSimulation game = this.world.game;
		final CUnit unit = both[0];
		switch (event) {
		case LEVEL:
			setLevel(unit, id, ability, 2);
			break;
		case LEVEL_WHILE_OFF:
			setAvailable(unit, id, false);
			setLevel(unit, id, ability, 2);
			setAvailable(unit, id, true);
			break;
		case OFF_AND_ON:
			setAvailable(unit, id, false);
			setAvailable(unit, id, true);
			break;
		case OFF_AND_REMOVED:
			setAvailable(unit, id, false);
			unit.remove(game, ability);
			setAvailable(unit, id, true);
			break;
		case OFF_AND_TYPE:
		case TYPE:
			if (event == Event.OFF_AND_TYPE) {
				setAvailable(unit, id, false);
			}
			for (final CUnit each : both) {
				each.setTypeId(game, War3ID.fromString(hero ? "Xh02" : "x002"), true);
			}
			steps(2);
			setAvailable(unit, id, true);
			break;
		case OWNER:
			for (final CUnit each : both) {
				each.changeOwner(game, 2, true);
			}
			break;
		case DEATH:
			for (final CUnit each : both) {
				each.kill(game);
			}
			break;
		case LOADED:
			final CUnit[] transports = new CUnit[both.length];
			for (int i = 0; i < both.length; i++) {
				transports[i] = this.world.place("x003", 0, both[i].getX(), both[i].getY());
				transports[i].getCargoData().addUnit(transports[i], both[i]);
			}
			steps(60);
			for (final CUnit transport : transports) {
				transport.getCargoData().unloadAllInstant(game, transport);
			}
			break;
		default:
			break;
		}
		steps(2);
	}

	/** What differs, for each event, between a unit that had the ability and its neighbour that did not. */
	private String leftovers(final String name, final boolean hero, final int castSteps, final Event event)
			throws Throwable {
		final CSimulation game = this.world.game;
		final War3ID id = War3ID.fromString(name);
		this.shown.clear();
		final String type = hero ? "Xh01" : "x001";
		final CUnit[] both = { this.world.place(type, 0, 600, 600), this.world.place(type, 0, 600, 1700) };
		final boolean cast = castSteps > 0;
		final CUnit[] targets = cast
				? new CUnit[] { this.world.place("x001", 1, 900, 600), this.world.place("x001", 1, 900, 1700) } : both;
		steps(2);
		final CAbility ability = add(both[0], id);
		if (cast) {
			if (!cast(both[0], ability, targets[0])) {
				return clear("");
			}
			steps(castSteps);
		}
		happen(event, both, id, ability, hero);
		if (both[0].getAbilities().contains(ability)) {
			both[0].remove(game, ability);
		}
		steps(cast ? 200 : 70);
		for (final CUnit unit : new CUnit[] { both[0], both[1], targets[0], targets[1] }) {
			if (cast) {
				if (!unit.isDead()) {
					unit.setLife(game, unit.getMaximumLife());
				}
				unit.setMana(100);
			}
		}
		final String left = difference(both[1], both[0]) + difference(targets[1], targets[0])
				+ (this.shown.isEmpty() ? "" : " pictures " + this.shown.size());
		return clear(left.isEmpty() ? "" : name + (hero ? " hero " : " ") + event + ":" + left + "\n");
	}

	private String differenceAtLevelTwo(final String name, final boolean hero, final Event event) throws Throwable {
		final String type = hero ? "Xh01" : "x001";
		final CUnit unit = this.world.place(type, 0, 600, 600);
		final CUnit neighbour = this.world.place(type, 0, 600, 1700);
		steps(2);
		final CAbility ability = add(unit, War3ID.fromString(name));
		add(neighbour, War3ID.fromString(twin(name)));
		happen(event, new CUnit[] { unit, neighbour }, War3ID.fromString(name), ability, hero);
		// an aura reaches its units on its next beat, a mine is hidden after a while
		steps(100);
		final String left = difference(state(neighbour).replace(twin(name), name), state(unit));
		return clear(left.isEmpty() ? "" : name + (hero ? " hero " : " ") + event + ":" + left + "\n");
	}

	private interface Check {
		String run(String id, boolean hero, Event event) throws Throwable;
	}

	private void assertNothing(final Set<String> leftOut, final boolean[] heroes, final Event[] events,
			final Check check) throws Throwable {
		final List<String> ids = abilityIds();
		assertTrue(ids.size() > 200);
		final StringBuilder found = new StringBuilder();
		newWorld(ids);
		for (final String id : ids) {
			for (final boolean hero : heroes) {
				for (final Event event : leftOut.contains(id) ? new Event[0] : events) {
					if (this.uses > 60) {
						newWorld(ids);
					}
					try {
						found.append(check.run(id, hero, event));
					}
					catch (final Exception | AssertionError e) {
						found.append(id + " " + event + ": " + e + "\n");
						newWorld(ids);
					}
				}
			}
		}
		assertEquals("", found.toString());
	}

	@Test
	void aCastLeavesNothingWhateverHappensToItsCaster() throws Throwable {
		final Set<String> leftOut = new HashSet<>(CHANGES_THE_UNIT);
		leftOut.addAll(NOT_CAST);
		assertNothing(leftOut, new boolean[] { true }, Event.values(),
				(id, hero, event) -> FORMS.contains(id) && ((event == Event.TYPE) || (event == Event.OFF_AND_TYPE)) ? ""
						: leftovers(id, hero, 14, event));
	}

	/** Late in the time of the spell, when an invisible unit has faded. */
	@Test
	void aCastWhoseSpellIsSwitchedOffAndOnLateLeavesNothing() throws Throwable {
		final Set<String> leftOut = new HashSet<>(CHANGES_THE_UNIT);
		leftOut.addAll(NOT_CAST);
		assertNothing(leftOut, new boolean[] { true }, new Event[] { Event.OFF_AND_ON },
				(id, hero, event) -> leftovers(id, hero, 46, event));
	}

	@Test
	void anAbilityOneHasLeavesNothingWhateverHappens() throws Throwable {
		assertNothing(CHANGES_THE_UNIT, new boolean[] { true, false }, Event.values(),
				(id, hero, event) -> RISES_AGAIN.contains(id) && (event == Event.DEATH) ? ""
						: leftovers(id, hero, 0, event));
	}

	@Test
	void aLevelSetByAScriptGivesWhatTheLevelGives() throws Throwable {
		final Set<String> leftOut = new HashSet<>(CHANGES_THE_UNIT);
		leftOut.addAll(LEVEL_NOT_MEASURED);
		assertNothing(leftOut, new boolean[] { true, false }, new Event[] { Event.LEVEL, Event.LEVEL_WHILE_OFF },
				this::differenceAtLevelTwo);
	}
}
