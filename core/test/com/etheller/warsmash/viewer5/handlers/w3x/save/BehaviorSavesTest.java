package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;

/**
 * Every ability of the behavior files saved in the middle: while the caster turns, casts and channels, while its buffs
 * are on and after they were stolen. The loaded game goes on step by step as the one that was not left.
 */
class BehaviorSavesTest {
	private static final int ORDER = 60;
	private static final int STEAL = ORDER + 55;
	private static final int END = ORDER + 200;

	/** Told by the step alone, so that a loaded game goes on with it. */
	private static final class Told extends BehaviorSpells {
		private final String id;
		private final boolean own;

		Told(final String id, final boolean own) {
			super(id, PARTNERS.getOrDefault(id, id), "Amim", "Aply");
			this.id = id;
			this.own = own;
			withDispels().lasting(4);
		}

		private static CUnit unit(final ContinuedGame game, final int index) {
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.getHandleId() == HANDLES[index]) {
					return unit;
				}
			}
			return null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 0) {
				final String partner = PARTNERS.get(this.id);
				final CUnit[] placed = { game.place(caster(this.id), 0, 1000, 1000),
						partner != null ? game.place(caster(partner), 0, 1300, 1000)
								: game.place(PLAIN, this.own ? 0 : 1, 1100, 1300),
						game.place(PLAIN, 1, 900, 1100), game.place(dispeller(5), this.own ? 0 : 1, 1250, 1200),
						game.place(dispeller(5), 1, 850, 900) };
				for (int i = 0; i < placed.length; i++) {
					HANDLES[i] = placed[i].getHandleId();
				}
				return;
			}
			final CUnit caster = unit(game, 0);
			final CUnit target = unit(game, 1);
			if (step == 2) {
				unit(game, 2).kill(game.game);
				caster.setLife(game.game, 4000);
				target.setLife(game.game, 4900);
				target.setMana(500);
				game.game.getPlayer(0).setGold(5000);
			}
			else if (step == ORDER) {
				use(game, caster, target);
			}
			else if (step == STEAL) {
				steal(game, unit(game, 3), target);
				steal(game, unit(game, 4), caster);
			}
		}

		private static void steal(final ContinuedGame game, final CUnit thief, final CUnit from) {
			if ((thief != null) && (from != null) && !thief.isDead() && !from.isDead()) {
				dispel(game, thief, 5, from);
			}
		}

		private void use(final ContinuedGame game, final CUnit caster, final CUnit target) {
			final CAbility ability = ability(caster, this.id);
			if (KINDS.get(this.id).startsWith("NORMAL") && !ATTACKS.contains(this.id)) {
				order(game, caster, this.id, target, false);
				game.order(caster, "CAbilityMove", OrderIds.move, 600, 700, true);
				return;
			}
			if (ATTACKS.contains(this.id)) {
				game.order(caster, this.id, ((AbilityBuilderActiveAbility) ability).getAutoCastOnOrderId(), false);
			}
			game.order(caster, "CAbilityAttack", OrderIds.attack, target.getHandleId(), false);
			game.order(target, "CAbilityAttack", OrderIds.attack, caster.getHandleId(), false);
		}
	}

	/** The same in every game of a story. */
	private static final int[] HANDLES = new int[5];

	private static Map<String, String> look(final ContinuedGame game) {
		final Map<String, String> look = new HashMap<>();
		for (final CUnit unit : game.game.getUnits()) {
			final String name = unit.getTypeId() + " " + unit.getHandleId() + " ";
			BehaviorSpells.state(unit).forEach((key, value) -> look.put(name + key, value));
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof AbilityBuilderAbility) {
					stored(name + ability.getAlias() + " ", ((AbilityBuilderAbility) ability).getLocalStore(), look);
				}
			}
		}
		return look;
	}

	/** What the ability keeps for its actions. */
	private static void stored(final String name, final Map<String, Object> store, final Map<String, String> look) {
		for (final Map.Entry<String, Object> entry : store.entrySet()) {
			final Object value = entry.getValue();
			// A model on the map is another object after a load.
			String text = value == null ? "null" : (value instanceof SimulationRenderComponent)
					|| (value instanceof SimulationRenderComponentLightning) ? "shown" : value.getClass().getSimpleName();
			if ((value instanceof Number) || (value instanceof Boolean) || (value instanceof String) || (value instanceof War3ID)) {
				text = value.toString();
			}
			else if (value instanceof CHandle) {
				text += " " + ((CHandle) value).getHandleId();
			}
			else if (value instanceof Collection) {
				text += " " + ((Collection<?>) value).size();
			}
			look.put(name + entry.getKey(), text);
		}
	}

	private static void compare(final String id, final boolean own, final int apart, final Map<String, List<String>> wrong)
			throws IOException {
		final Told story = new Told(id, own);
		final ContinuedGame whole = new ContinuedGame(story);
		final int[] checksums = new int[END + 1];
		final List<Map<String, String>> looks = new ArrayList<>();
		final int[] said = new int[END + 1];
		final Map<Integer, ContinuedGame.Saved> saves = new TreeMap<>();
		whole.playTo(ORDER);
		for (int step = ORDER; step <= END; step++) {
			whole.playTo(step);
			checksums[step] = whole.checksum();
			looks.add(look(whole));
			said[step] = whole.said.size();
			if ((step > ORDER) && (step < (END - 30)) && (((step - ORDER - 1) % apart) == 0)) {
				saves.put(step, whole.save());
			}
		}
		whole.close();
		for (final Map.Entry<Integer, ContinuedGame.Saved> save : saves.entrySet()) {
			final int from = save.getKey();
			ContinuedGame loaded = null;
			String difference = null;
			try {
				loaded = ContinuedGame.load(story, save.getValue());
				for (int step = from; (step <= END) && (difference == null); step++) {
					loaded.playTo(step);
					final Map<String, String> look = look(loaded);
					final Map<String, String> expected = looks.get(step - ORDER);
					if (!look.equals(expected)) {
						final StringBuilder text = new StringBuilder();
						for (final Map.Entry<String, String> entry : new TreeMap<>(expected).entrySet()) {
							if (!entry.getValue().equals(look.get(entry.getKey()))) {
								text.append(entry).append(" -> ").append(look.get(entry.getKey())).append("; ");
							}
						}
						look.keySet().removeAll(expected.keySet());
						difference = text.append(new TreeMap<>(look)).toString();
					}
					else if (loaded.checksum() != checksums[step]) {
						difference = "checksum";
					}
				}
				if ((difference == null) && !loaded.said.equals(whole.said.subList(said[from], whole.said.size()))) {
					difference = "what the script saw";
				}
			}
			catch (final RuntimeException exc) {
				difference = exc + " < " + exc.getStackTrace()[0] + " < " + exc.getStackTrace()[1];
			}
			if (loaded != null) {
				loaded.close();
			}
			if (difference != null) {
				wrong.computeIfAbsent(id + ": " + difference, key -> new ArrayList<>()).add((own ? "own " : "foe ") + (from - ORDER));
			}
		}
	}

	@Test
	void everySpellGoesOnAfterALoad() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final Map<String, List<String>> wrong = new TreeMap<>();
		int number = 0;
		for (final String id : BehaviorSpells.KINDS.keySet()) {
			for (int own = 0; own < 2; own++) {
				if (all || ((number++ % 3) == 0)) {
					compare(id, own == 1, all ? 4 : 33, wrong);
				}
			}
		}
		final StringBuilder text = new StringBuilder();
		wrong.forEach((what, where) -> text.append(what).append(" <= ").append(where).append('\n'));
		assertEquals("", text.toString());
	}
}
