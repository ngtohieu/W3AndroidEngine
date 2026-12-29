package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;

/**
 * Every active ability of the behaviour files, cast at every kind of target and with every kind of mishap in each phase
 * of the cast: nothing throws, mana and cooldown go with the effect, nothing stays on the caster or the target when all
 * times are over, and the caster goes on with its next order. The environment variable BEHAVIOR_CASES=all plays all
 * phases of all mishaps for every ability, which takes about two minutes.
 */
class BehaviorCastsTest {
	/** Switched on until they are switched off; Defend pays without an effect event. */
	private static final Set<String> SWITCHES = Set.of("ANms", "Adef", "Amdf");
	/** Forms that may be changed back at once. */
	private static final Set<String> WITHOUT_COOLDOWN = Set.of("Acpf", "Aetf", "Astn");
	/** Spells that go on healing as long as the target is hurt. */
	private static final Set<String> REPEATED = Set.of("Ahea", "Anhe");
	/** Hides until it gets another order. */
	private static final String HIDE = "Ahid";

	enum Target {
		PLAIN, IMMUNE, INVULNERABLE, ILLUSION, BUILDING, MACHINE, HERO, CREEP, INVISIBLE, LOADED, KILLED, REMOVED, OWN
	}

	enum Mishap {
		NONE, STUN, SILENCE, HEX, KILL, REMOVE, TARGET_KILL, TARGET_REMOVE
	}

	enum Phase {
		NONE, TURNING, CASTING, CHANNEL_EVENT, CAST_EVENT, POINT, EFFECT_EVENT, AFTER, LATER
	}

	/** Those need deep water and a unit with a buff to dispel. */
	private static final Set<String> NOT_POSSIBLE_HERE = Set.of("ANsu", "AIdc");
	/** By then the body can be raised. */
	private static final int ORDER = 60;
	private static final int END = ORDER + 255;

	static final class Case {
		final String id;
		final Target target;
		final Mishap mishap;
		final Phase phase;
		final List<String> wrong = new ArrayList<>();
		final Map<Integer, Integer> events = new TreeMap<>();
		CUnit caster;
		CUnit victim;
		boolean happened;
		ContinuedGame game;
		private BehaviorSpells spells;
		private CUnit hexer;
		private int hexed;
		private boolean paid;
		private boolean cooled;
		private boolean walked;
		/** Of the caster or, for a pair, of the one it calls. */
		private boolean effect;

		Case(final String id, final Target target, final Mishap mishap, final Phase phase) {
			this.id = id;
			this.target = target;
			this.mishap = mishap;
			this.phase = phase;
		}

		private boolean isCoolingDown() {
			return ((AbilityBuilderAbility) BehaviorSpells.ability(this.caster, this.id))
					.getCooldownRemainingTicks(this.game.game, this.caster) > 0;
		}

		private void look() {
			// Replenish may give back at once what it cost.
			this.paid |= (this.caster.getMana() < 1000) || (this.id.matches("Arp[bm]") && isCoolingDown());
			this.walked |= (this.caster.getCurrentOrder() != null)
					&& (this.caster.getCurrentOrder().getOrderId() == OrderIds.move);
			this.cooled |= this.caster.getCooldownRemainingTicks(this.game.game, War3ID.fromString(this.id)) > 0;
		}

		private void heard(final String what) {
			look();
			final String[] words = what.split(" ");
			this.effect |= what.startsWith("event " + SpellStage.EFFECT + " ");
			if (words[0].equals("event") && words[3].equals(String.valueOf(this.caster.getHandleId()))) {
				final int event = Integer.parseInt(words[1]);
				if (SpellStage.OF_A_CAST.contains(event)) {
					this.events.merge(event, 1, Integer::sum);
				}
				if (((event == SpellStage.CHANNEL) && (this.phase == Phase.CHANNEL_EVENT))
						|| ((event == SpellStage.CAST) && (this.phase == Phase.CAST_EVENT))
						|| ((event == SpellStage.EFFECT) && (this.phase == Phase.EFFECT_EVENT))) {
					happen();
				}
			}
		}

		private void happen() {
			if (this.happened) {
				return;
			}
			this.happened = true;
			switch (this.mishap) {
			case STUN:
				this.caster.add(this.game.game, new CBuffStun(this.game.game.getHandleIdAllocator().createId(),
						War3ID.fromString("BPSE"), 1));
				break;
			case SILENCE:
				silence(true);
				break;
			case HEX:
				this.hexer = this.game.place(BehaviorSpells.HEXER, 1, this.caster.getX() + 100, this.caster.getY());
				this.spells.orders.add(() -> this.game.order(this.hexer, "xply", OrderIds.polymorph,
						this.caster.getHandleId(), false));
				break;
			case KILL:
				this.caster.kill(this.game.game);
				break;
			case REMOVE:
				this.game.game.removeUnit(this.caster);
				break;
			case TARGET_KILL:
				this.victim.kill(this.game.game);
				break;
			case TARGET_REMOVE:
				this.game.game.removeUnit(this.victim);
				break;
			default:
				break;
			}
		}

		private StateModBuff silence;

		private void silence(final boolean on) {
			if (on) {
				this.silence = new StateModBuff(StateModBuffType.DISABLE_SPELLS, 1);
				this.caster.addStateModBuff(this.silence);
			}
			else {
				this.caster.removeStateModBuff(this.silence);
				this.silence = null;
			}
			this.caster.computeUnitState(this.game.game, StateModBuffType.DISABLE_SPELLS);
		}

		private String type() {
			switch (this.target) {
			case IMMUNE:
				return BehaviorSpells.IMMUNE;
			case INVULNERABLE:
				return BehaviorSpells.INVULNERABLE;
			case BUILDING:
				return BehaviorSpells.BUILDING;
			case MACHINE:
				return BehaviorSpells.MACHINE;
			case HERO:
				return BehaviorSpells.HERO;
			default:
				return BehaviorSpells.PLAIN;
			}
		}

		void run() throws IOException {
			this.spells = new BehaviorSpells(this.id, BehaviorSpells.PARTNERS.getOrDefault(this.id, this.id), "Amim", "Aply");
			this.game = new ContinuedGame(this.spells);
			this.caster = this.game.place(BehaviorSpells.caster(this.id), 0, 1000, 1000);
			this.victim = this.game.place(type(), this.target == Target.CREEP ? 12 : this.target == Target.OWN ? 0 : 1, 1100, 1300);
			final CUnit body = this.game.place(BehaviorSpells.PLAIN, 1, 900, 1100);
			final String partner = BehaviorSpells.PARTNERS.get(this.id);
			if (partner != null) {
				this.victim = this.game.place(BehaviorSpells.caster(partner), 0, 1300, 1000);
			}
			this.game.listener = this::heard;
			try {
				this.game.playTo(2);
				body.kill(this.game.game);
				if (this.target == Target.ILLUSION) {
					this.victim.makeIllusion(this.game.game, 0, 2, War3ID.fromString("BIil"));
				}
				if (this.target == Target.INVISIBLE) {
					this.victim.addStateModBuff(new StateModBuff(StateModBuffType.INVISIBLE, 1));
					this.victim.computeUnitState(this.game.game, StateModBuffType.INVISIBLE);
				}
				this.caster.setLife(this.game.game, 4000);
				this.victim.setLife(this.game.game, this.victim.getMaximumLife() - 40);
				this.victim.setMana(500);
				this.game.game.getPlayer(0).setGold(5000);
				this.game.playTo(ORDER);
				for (final CUnit unit : new CUnit[] { this.caster, this.victim }) {
					this.game.game.getPlayer(unit.getPlayerIndex()).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
				}
				final Map<String, String> casterBefore = BehaviorSpells.state(this.caster);
				final Map<String, String> victimBefore = BehaviorSpells.state(this.victim);
				this.spells.orders.add(() -> {
					BehaviorSpells.order(this.game, this.caster, this.id, this.victim, false);
					this.game.order(this.caster, "CAbilityMove", OrderIds.move, 600, 700, true);
				});
				if (this.target == Target.LOADED) {
					final CUnit transport = this.game.place(BehaviorSpells.TRANSPORT, 1, 1200, 1300);
					this.spells.orders.add(() -> this.game.order(transport, "Aloa", OrderIds.load,
							this.victim.getHandleId(), false));
				}
				int silenced = 0;
				int since = 0;
				int seen = 0;
				for (int step = ORDER + 1; step < END; step++) {
					this.game.playTo(step);
					look();
					final int stage = this.events.containsKey(SpellStage.EFFECT) ? 3 : this.events.containsKey(SpellStage.CHANNEL) ? 2 : 1;
					since = stage == seen ? since + 1 : 0;
					seen = stage;
					if (((stage == 1) && (since == 1) && (this.phase == Phase.TURNING))
							|| ((stage == 2) && (since == 3) && (this.phase == Phase.CASTING))
							|| ((stage == 2) && (since == 13) && (this.phase == Phase.POINT))
							|| ((stage == 3) && (since == 1) && (this.phase == Phase.AFTER))
							|| ((stage == 3) && (since == 12) && (this.phase == Phase.LATER))) {
						happen();
					}
					if (stage == 1 && since == 1) {
						if (this.target == Target.KILLED) {
							this.victim.kill(this.game.game);
						}
						if (this.target == Target.REMOVED) {
							this.game.game.removeUnit(this.victim);
						}
					}
					if ((this.hexer != null) && (this.hexed++ == 5)) {
						this.game.game.removeUnit(this.hexer);
					}
					if ((this.silence != null) && (silenced++ == 20)) {
						silence(false);
					}
				}
				judge(casterBefore, victimBefore);
			}
			catch (final RuntimeException | StackOverflowError exc) {
				final StringBuilder text = new StringBuilder("threw " + exc);
				for (int i = 0; i < Math.min(5, exc.getStackTrace().length); i++) {
					text.append(" < ").append(exc.getStackTrace()[i]);
				}
				this.wrong.add(text.toString());
			}
			this.game.close();
		}

		private void judge(final Map<String, String> casterBefore, final Map<String, String> victimBefore) {
			if (SWITCHES.contains(this.id)) {
				return;
			}
			final boolean effect = this.events.containsKey(SpellStage.EFFECT);
			if (this.paid != effect) {
				this.wrong.add(this.paid ? "paid without an effect" : "an effect without paying");
			}
			if ((this.cooled != effect) && !WITHOUT_COOLDOWN.contains(this.id)) {
				this.wrong.add(this.cooled ? "cools down without an effect" : "an effect without a cooldown");
			}
			if (!this.caster.isDead() && !this.caster.isRemovedFromGame() && !this.id.equals(HIDE)) {
				// The end of a Polymorph stops a unit that is on its way.
				if ((Math.hypot(this.caster.getX() - 600, this.caster.getY() - 700) > 40)
						&& ((this.mishap != Mishap.HEX) || !this.walked)) {
					this.wrong.add("did not follow the next order, "
							+ (this.caster.getCurrentOrder() == null ? "idle" : "still on order " + this.caster.getCurrentOrder().getOrderId()));
				}
				compare("caster", casterBefore, BehaviorSpells.state(this.caster));
			}
			if (!this.victim.isDead() && !this.victim.isRemovedFromGame()) {
				compare("target", victimBefore, BehaviorSpells.state(this.victim));
			}
			for (final int event : SpellStage.OF_A_CAST) {
				// A form is cast once more to change back.
				if (!BehaviorSpells.FORMS.contains(this.id) && !REPEATED.contains(this.id)
						&& (this.events.getOrDefault(event, 0) > 1)) {
					this.wrong.add("event " + event + " more than once");
				}
			}
		}

		private void compare(final String whose, final Map<String, String> before, final Map<String, String> after) {
			for (final Map.Entry<String, String> entry : after.entrySet()) {
				if (!entry.getValue().equals(before.get(entry.getKey()))
						// The buffs of a unit in a transport stand still.
						&& ((this.target != Target.LOADED) || !entry.getKey().matches("hidden|paused|stateModBuffs|abilities|nonStackingFx"))) {
					this.wrong.add(whose + " " + entry.getKey() + " " + before.get(entry.getKey()) + " -> " + entry.getValue());
				}
			}
		}

		@Override
		public String toString() {
			return this.id + " " + this.target + " " + this.mishap + " " + this.phase;
		}
	}

	@Test
	void everyCastLeavesNothingBehind() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final String before = System.setProperty("warsmash.abilityBuilderStrict", "true");
		final Map<String, List<String>> found = new TreeMap<>();
		try {
			int number = 0;
			for (final String id : BehaviorSpells.active()) {
				boolean effect = false;
				for (final Case one : cases(id, number++, all)) {
					one.run();
					effect |= one.effect || SWITCHES.contains(id);
					for (final String wrong : one.wrong) {
						found.computeIfAbsent(id + ": " + wrong, key -> new ArrayList<>()).add(one.toString());
					}
				}
				if (!effect && !NOT_POSSIBLE_HERE.contains(id)) {
					found.put(id + ": never took effect", new ArrayList<>());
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
		found.forEach((what, where) -> text.append(what).append(" <= ").append(where).append('\n'));
		assertEquals("", text.toString());
	}

	@Test
	void aCasterRemovedAfterAnyStepCastsNoMore() throws IOException {
		for (final String id : new String[] { "Ablo", "AHfs", "AHtc", "AEsh", "Acoa" }) {
			for (int step = 1; step < 30; step++) {
				final BehaviorSpells spells = new BehaviorSpells(id, BehaviorSpells.PARTNERS.getOrDefault(id, id), "Amim");
				final ContinuedGame game = new ContinuedGame(spells);
				final CUnit caster = game.place(BehaviorSpells.caster(id), 0, 1000, 1000);
				final CUnit target = game.place(id.equals("Acoa") ? BehaviorSpells.caster("Acoh") : BehaviorSpells.PLAIN,
						id.equals("Acoa") ? 0 : 1, 1100, 1300);
				game.playTo(5);
				spells.orders.add(() -> BehaviorSpells.order(game, caster, id, target, false));
				game.playTo(5 + step);
				game.game.removeUnit(caster);
				final List<String> said = new ArrayList<>();
				game.listener = what -> {
					// It is taken out in the course of the step.
					if (caster.isRemovedFromGame() && SpellStage.OF_A_CAST.subList(0, 3).stream().anyMatch(event -> what.startsWith("event " + event + " "))) {
						said.add(what);
					}
				};
				game.playTo(60);
				game.close();
				assertEquals("[]", said.toString(), id + " removed after step " + step);
			}
		}
	}

	/** Every target; and of the phases of each mishap a quarter that differs from ability to ability, or all. */
	private static List<Case> cases(final String id, final int number, final boolean all) {
		final List<Case> cases = new ArrayList<>();
		for (final Target target : Target.values()) {
			cases.add(new Case(id, target, Mishap.NONE, Phase.NONE));
		}
		for (final Mishap mishap : Mishap.values()) {
			for (final Phase phase : Phase.values()) {
				if ((mishap != Mishap.NONE) && (phase != Phase.NONE)
						&& (all || (((number + mishap.ordinal() + phase.ordinal()) % 4) == 0))) {
					cases.add(new Case(id, Target.PLAIN, mishap, phase));
				}
			}
		}
		return cases;
	}
}
