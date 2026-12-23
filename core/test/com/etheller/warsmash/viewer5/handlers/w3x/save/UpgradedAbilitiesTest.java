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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;

/**
 * An upgrade that raises an ability or unlocks it does so for every unit of the player alike: one that was there before,
 * was hidden meanwhile, came from another player, was made later or is of a loaded game; and a script takes it back.
 * A few abilities of each kind are played; the main method plays all and shows what differs, also by its timing alone.
 */
class UpgradedAbilitiesTest {
	private static final String COPY = "Q000";
	/** Casts, passives and forms, one of which its unit has to be in from the start. */
	private static final String[] PLAYED = { "Ablo", "Ahea", "AHtb", "AEev", "AOcr", "Abrf", "Aetf", "Acpf" };
	private static final War3ID UPGRADE = War3ID.fromString("Rx01");
	private static final String[] WHO = { "old", "hidden", "given", "later", "given away", "illusion", "later illusion", "later given" };
	private static final int RESEARCHED = 40;
	private static final int SAVED = 60;
	/** The step of each look, and the level the upgrade has there. */
	private static final int[][] LOOKS = { { 35, 0 }, { 85, 2 }, { 125, 0 }, { 165, 1 }, { 205, 2 } };

	private enum Kind {
		RAISES, UNLOCKS, UNLOCKS_AT_TWO
	}

	private static final class Told extends ScriptedAbilities {
		private final int[] handles = new int[WHO.length];

		Told(final String id, final Kind kind) {
			super(id);
			copy(COPY, kind == Kind.RAISES ? new String[0]
					: new String[] { "Requires", "Rx01", "Requiresamount", kind == Kind.UNLOCKS ? "1" : "2", "checkDep", "1" });
			this.kind = kind;
		}

		private final Kind kind;

		@Override
		String units() {
			return super.units() + type("v0k1", "abilList=" + COPY, "upgrades=Rx01");
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=caster\nmaxlevel=2\nrace=human\n"
					+ (this.kind == Kind.RAISES ? "effect1=rlev\nbase1=1\nmod1=1\ncode1=" + COPY + "\n" : "");
		}

		private void place(final ContinuedGame game, final int who, final int player) {
			this.handles[who] = game.place("v0k1", player, 300 + ((who % 3) * 1500), 300 + ((who / 3) * 1500)).getHandleId();
		}

		CUnit unit(final ContinuedGame game, final int who) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getHandleId() == this.handles[who]) {
					return unit;
				}
			}
			return null;
		}

		private void illusion(final ContinuedGame game, final int who) {
			this.handles[who] = CIllusions.create(game.game, unit(game, 0), 0, 300 + ((who % 3) * 1500), 300 + ((who / 3) * 1500),
					270, 0, 2, 1000, War3ID.fromString("BIil")).getHandleId();
		}

		private static void research(final ContinuedGame game, final int level) {
			game.game.getPlayer(0).setTechResearchedByScript(game.game, UPGRADE, level);
			game.game.flushRequirementUpdates();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			switch (step) {
			case 1:
				place(game, 0, 0);
				place(game, 1, 0);
				place(game, 2, 1);
				place(game, 4, 0);
				place(game, 7, 1);
				break;
			case 10:
				illusion(game, 5);
				unit(game, 1).setHidden(true);
				break;
			case RESEARCHED:
				research(game, 1);
				break;
			case RESEARCHED + 2:
				research(game, 2);
				break;
			case RESEARCHED + 5:
				unit(game, 1).setHidden(false);
				unit(game, 2).changeOwner(game.game, 0, true);
				unit(game, 4).changeOwner(game.game, 1, true);
				place(game, 3, 0);
				break;
			case RESEARCHED + 10:
				illusion(game, 6);
				break;
			case 90:
				research(game, 0);
				break;
			case 130:
				research(game, 1);
				break;
			case 170:
				research(game, 2);
				unit(game, 7).changeOwner(game.game, 0, true);
				break;
			default:
				break;
			}
		}
	}

	private static Map<String, String> state(final CUnit unit) {
		if ((unit == null) || unit.isDead()) {
			return new TreeMap<>();
		}
		final Map<String, String> state = BehaviorSpells.state(unit);
		// how it came and what it did so far
		state.keySet().removeIf(name -> name.matches("slot|creationOrder|playerIndex|fakePlayerIndex|.*[cC]olor.*|handleId|removedFromGame"
				+ "|visibility.*|placement.*|orders.*|.*[tT]ick.*|.*Listeners|x|y|spawn.*|animation.*|food.*|formAnnounced|lastTargetedBy.*"
				+ "|death\\.serial|triggerTypeId|.*Time|corpse.*|acquisition.*"));
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getAlias().toString().equals(COPY)) {
				state.put("ability", (ability instanceof CLevelingAbility ? "level " + ((CLevelingAbility) ability).getLevel() : "")
						+ (ability.isDisabled() ? " off" : " on"));
			}
		}
		return state;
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

	private static void add(final Map<String, List<String>> wrong, final String what, final String where) {
		wrong.computeIfAbsent(what, key -> new ArrayList<>()).add(where);
	}

	private static String level(final Map<String, String> state) {
		return String.valueOf(state.get("ability"));
	}

	private static void check(final String id, final Kind kind, final Map<String, List<String>> wrong) throws IOException {
		final Told told = new Told(id, kind);
		final String name = id + " " + kind;
		int step = 0;
		ContinuedGame game = null;
		ContinuedGame loaded = null;
		try {
			game = new ContinuedGame(told);
			final List<Map<String, String>> seen = new ArrayList<>();
			for (final int[] look : LOOKS) {
				for (step = game.game.getGameTurnTick() + 1; step <= look[0]; step++) {
					game.playTo(step);
					if (loaded != null) {
						loaded.playTo(step);
						if ((step % 10 == 0) && (loaded.checksum() != game.checksum())) {
							add(wrong, "the loaded game goes another way at step " + step, name);
							return;
						}
					}
					if (step == SAVED) {
						loaded = game.savedAndLoaded();
					}
				}
				final Map<String, String> old = state(told.unit(game, 0));
				seen.add(old);
				final String at = name + " at " + look[0];
				final String leveled = level(old).replaceAll(" .*", "").isEmpty() ? "" : "level";
				final boolean known = kind == Kind.RAISES || look[1] >= (kind == Kind.UNLOCKS ? 1 : 2);
				if (level(old).endsWith("off") == known) {
					add(wrong, "old is " + level(old).replaceAll("level \\d+", "") + " with " + look[1] + " researched", at);
				}
				if (kind == Kind.RAISES && !leveled.isEmpty() && !level(old).contains("level " + Math.min(2, look[1] + 1) + " ")) {
					add(wrong, "old has " + level(old) + " with " + look[1] + " researched", at);
				}
				for (int who = 1; who < WHO.length; who++) {
					final CUnit unit = told.unit(game, who);
					if ((unit == null) || unit.isHidden()) {
						continue;
					}
					final boolean illusion = (who == 5) || (who == 6);
					final boolean foreign = unit.getPlayerIndex() != 0;
					Map<String, String> usual = old;
					if (illusion) {
						if ((who == 5) || (told.unit(game, 5) == null)) {
							continue;
						}
						usual = state(told.unit(game, 5));
					}
					else if (foreign) {
						// the other player has researched nothing
						usual = seen.get(0);
					}
					for (final String difference : differences(usual, state(unit))) {
						if (illusion && difference.startsWith("ability level")) {
							// it takes the level its unit has when it is made, and does nothing with it
							continue;
						}
						add(wrong, WHO[who] + ": " + difference, at);
					}
				}
			}
			for (final String difference : differences(seen.get(0), seen.get(2))) {
				add(wrong, "taken back: " + difference, name);
			}
			for (final String difference : differences(seen.get(1), seen.get(4))) {
				add(wrong, "researched again: " + difference, name);
			}
		}
		catch (final RuntimeException | StackOverflowError exc) {
			final StringBuilder text = new StringBuilder("threw at step " + step + " " + exc);
			for (int i = 0; i < Math.min(9, exc.getStackTrace().length); i++) {
				text.append(" < ").append(exc.getStackTrace()[i].getFileName()).append(':').append(exc.getStackTrace()[i].getLineNumber());
			}
			add(wrong, text.toString(), name);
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

	@Test
	void anUpgradeOfAnAbilityReachesEveryUnitAlike() throws IOException {
		final Map<String, List<String>> wrong = new LinkedHashMap<>();
		for (final String id : PLAYED) {
			for (final Kind kind : Kind.values()) {
				check(id, kind, wrong);
			}
		}
		assertEquals("", wrong.toString().replace("], ", "]\n").replace("{}", ""));
	}

	/** The part of the table with that remainder, each fault as it is found. */
	public static void main(final String[] args) throws IOException {
		int turn = 0;
		for (final String id : ScriptedAbilities.everyId()) {
			if (((turn++ % Integer.parseInt(args[0])) != Integer.parseInt(args[1])) || !id.matches(args[2])) {
				continue;
			}
			final Map<String, List<String>> wrong = new LinkedHashMap<>();
			for (final Kind kind : Kind.values()) {
				check(id, kind, wrong);
			}
			wrong.forEach((what, where) -> System.out.println("ODD\t" + what + "\t" + where));
			System.out.println("DONE\t" + id);
		}
	}
}
