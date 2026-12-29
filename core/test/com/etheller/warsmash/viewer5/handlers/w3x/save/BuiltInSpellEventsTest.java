package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Every spell written in the engine and every one of the behaviour files, its caster stopped in one way or another in
 * each of the spell's five events: in reach of its target or after a walk to it, with a cast point and without. A caster
 * stunned, asleep, ordered elsewhere or given away in the channel, cast or effect event ends its cast there, once, and
 * does not take it up again; what happens to it in the finish and endcast events holds. A part of all cases is played;
 * the environment variable BEHAVIOR_CASES=all plays them all, which takes about ten minutes.
 */
class BuiltInSpellEventsTest {
	private static final int END = 330;

	private enum Mishap {
		NONE, STUN, SLEEP, HEX, PAUSE, KILL, REMOVE, GIVE_AWAY, ORDER
	}

	private static final class Case {
		private final String id;
		private final Mishap mishap;
		private final int event;
		/** The target is out of range at first. */
		private final boolean walks;
		/** Without a cast point and a backswing, so that the whole cast fits into one step. */
		private final boolean quick;
		private final Map<Integer, Integer> events = new TreeMap<>();
		private final List<String> wrong = new ArrayList<>();
		private final List<Map<String, String>> before = new ArrayList<>();
		private final List<Map<String, String>> after = new ArrayList<>();
		private final StringBuilder order = new StringBuilder();
		private ContinuedGame game;
		private BuiltInSpells spells;
		private CUnit caster;
		private CUnit hexer;
		private String refused;
		private boolean happened;
		private boolean paid;
		private int hexed;
		private int held;
		private int since;
		private boolean moved;
		private boolean arrived;
		private boolean instant;
		private StateModBuff sleep;

		private Case(final String id, final boolean walks, final boolean quick, final Mishap mishap, final int event) {
			this.walks = walks;
			this.quick = quick;
			this.id = id;
			this.mishap = mishap;
			this.event = event;
		}

		private void heard(final String what) {
			final String[] words = what.split(" ");
			if (words[0].equals("event") && words[3].equals(String.valueOf(this.caster.getHandleId()))) {
				final int event = Integer.parseInt(words[1]);
				if (SpellStage.OF_A_CAST.contains(event)) {
					this.events.merge(event, 1, Integer::sum);
					this.order.append(' ').append(event);
					if (event == SpellStage.CHANNEL) {
						// Such a spell is cast in the moment of its order, before what the unit was doing ends.
						this.instant = (this.caster.getCurrentBehavior() == this.caster.getStopBehavior());
					}
					if ((event == this.event) && !this.happened) {
						this.happened = true;
						happen();
					}
				}
			}
		}

		private void happen() {
			switch (this.mishap) {
			case STUN:
				this.caster.add(this.game.game, new CBuffStun(this.game.game.getHandleIdAllocator().createId(),
						War3ID.fromString("BPSE"), 1));
				break;
			case SLEEP:
				this.sleep = new StateModBuff(StateModBuffType.SLEEPING, 1);
				this.caster.addStateModBuff(this.sleep);
				this.caster.computeUnitState(this.game.game, StateModBuffType.SLEEPING);
				this.held = 21;
				break;
			case HEX:
				this.hexer = this.game.place(BehaviorSpells.HEXER, 1, this.caster.getX() + 100, this.caster.getY());
				this.spells.orders.add(() -> this.game.order(this.hexer, "xply", OrderIds.polymorph,
						this.caster.getHandleId(), false));
				break;
			case PAUSE:
				this.caster.setPaused(true, game.game);
				this.held = 21;
				break;
			case KILL:
				this.caster.kill(this.game.game);
				break;
			case REMOVE:
				this.game.game.removeUnit(this.caster);
				break;
			case GIVE_AWAY:
				this.caster.changeOwner(this.game.game, 1, true);
				break;
			case ORDER:
				this.caster.order(this.game.game, new COrderTargetPoint(0, this.caster.getFirstAbilityOfType(CAbilityMove.class).getHandleId(),
						OrderIds.move, new AbilityPointTarget(700, 1500), false), false);
				break;
			default:
				break;
			}
		}

		void run() throws IOException {
			this.spells = new BuiltInSpells(this.id);
			this.game = new ContinuedGame(this.spells);
			this.game.listener = this::heard;
			this.caster = this.game.place(this.quick ? BuiltInSpells.QUICK : BuiltInSpells.CASTER, 0, this.walks ? 100 : 1000, 1000);
			final CUnit enemy = this.game.place(BehaviorSpells.PLAIN, 1, 1100, 1300);
			final CUnit friend = this.game.place(BehaviorSpells.PLAIN, 0, 1200, 1100);
			final CUnit body = this.game.place(BehaviorSpells.PLAIN, 1, 900, 1100);
			final CUnit creep = this.game.place(BehaviorSpells.PLAIN, 12, 900, 1300);
			final CUnit fallen = this.game.place(BehaviorSpells.PLAIN, 0, 1000, 700);
			final CUnit undead = this.game.place(BuiltInSpells.UNDEAD, 0, 800, 1000);
			final CUnit hall = this.game.place(BuiltInSpells.HALL, 0, 700, 1200);
			final CDestructable tree = this.game.game.createDestructable(War3ID.fromString("xt01"), 1300, 900, 0, 1, 0);
			try {
				this.game.playTo(2);
				body.kill(this.game.game);
				fallen.kill(this.game.game);
				this.caster.setLife(this.game.game, 4000);
				enemy.setMana(500);
				enemy.setLife(this.game.game, 5000);
				friend.setLife(this.game.game, 5000);
				friend.setMana(500);
				this.game.playTo(60);
				final CAbility ability = BehaviorSpells.ability(this.caster, this.id);
				if (ability == null) {
					this.refused = "is not on the unit";
					return;
				}
				if (!(ability instanceof SingleOrderAbility) && !(ability instanceof AbilityBuilderActiveAbility)) {
					this.refused = "has no single order: " + ability.getClass().getSimpleName();
					return;
				}
				final CUnit[] all = { this.caster, enemy, friend, creep, undead, hall };
				for (final CUnit unit : all) {
					this.before.add(BehaviorSpells.state(unit));
				}
				this.spells.orders.add(() -> {
					this.refused = BuiltInSpells.order(this.game, this.caster, ability,
							ability instanceof AbilityBuilderActiveAbility ? ((AbilityBuilderActiveAbility) ability).getUICastOrderId() : ((SingleOrderAbility) ability).getBaseOrderId(), enemy, friend, this.caster, body, creep, tree, fallen, undead, hall);
					if (this.mishap != Mishap.ORDER) {
						this.game.order(this.caster, "CAbilityMove", OrderIds.move, 600, 700, true);
					}
				});
				String stood = null;
				for (int step = 61; step < END; step++) {
					this.game.playTo(step);
					if (this.happened && ((this.mishap == Mishap.STUN) || (this.mishap == Mishap.PAUSE)) && (this.since++ < 18)) {
						final String stands = this.caster.getX() + " " + this.caster.getY() + this.order;
						this.moved |= (this.since > 1) && !stands.equals(stood);
						stood = stands;
					}
					// It may turn to a foe close by after that.
					this.arrived |= Math.hypot(this.caster.getX() - (this.mishap == Mishap.ORDER ? 700 : 600),
							this.caster.getY() - (this.mishap == Mishap.ORDER ? 1500 : 700)) < 40;
					this.paid |= this.caster.getMana() < 1000;
					if ((this.hexer != null) && (this.hexed++ == 5)) {
						this.game.game.removeUnit(this.hexer);
					}
					if ((this.held > 0) && (--this.held == 0)) {
						release();
					}
				}
				if (this.refused != null) {
					this.refused += " " + ability.getClass().getSimpleName();
					return;
				}
				for (final CUnit unit : all) {
					this.after.add(unit.isDead() || unit.isRemovedFromGame() ? null : BehaviorSpells.state(unit));
				}
				judge();
			}
			catch (final RuntimeException | StackOverflowError exc) {
				final StringBuilder text = new StringBuilder("threw " + exc);
				for (int i = 0; i < Math.min(5, exc.getStackTrace().length); i++) {
					text.append(" < ").append(exc.getStackTrace()[i]);
				}
				this.wrong.add(text.toString());
			}
			finally {
				this.game.close();
			}
		}

		/** The events the cast has, null if that is another matter. */
		private String expected(final String whole) {
			switch (this.mishap) {
			case STUN:
			case SLEEP:
			case ORDER:
			case GIVE_AWAY:
				if (REPEATED.contains(this.id) && (this.event >= SpellStage.FINISH)) {
					return told(SpellStage.OF_A_CAST);
				}
				if (this.instant || (this.event >= SpellStage.FINISH)) {
					return whole;
				}
				return told(SpellStage.OF_A_CAST.subList(0, SpellStage.OF_A_CAST.indexOf(this.event) + 1)) + told(List.of(SpellStage.ENDCAST))
						+ ((this.event == SpellStage.CHANNEL) && (this.mishap == Mishap.GIVE_AWAY) ? told(List.of(SpellStage.FINISH)) : "");
			case PAUSE:
				return REPEATED.contains(this.id) ? null : whole;
			default:
				return null;
			}
		}

		private void release() {
			if (this.mishap == Mishap.PAUSE) {
				this.caster.setPaused(false, game.game);
			}
			else {
				this.caster.removeStateModBuff(this.sleep);
				this.caster.computeUnitState(this.game.game, StateModBuffType.SLEEPING);
			}
		}

		private void judge() {
			for (final Map.Entry<Integer, Integer> event : (this.mishap == Mishap.GIVE_AWAY ? Map.<Integer, Integer>of() : this.events).entrySet()) {
				if (event.getValue() > 1) {
					this.wrong.add("event " + event.getKey() + " more than once");
				}
			}
			if (REPEATED.contains(this.id)) {
				this.wrong.removeIf(wrong -> wrong.startsWith("event "));
			}
			if (this.id.equals(DIVES)) {
				return;
			}
			if (this.moved) {
				this.wrong.add("acts while it is held");
			}
			if (!this.events.isEmpty() && (this.paid != this.events.containsKey(SpellStage.EFFECT))) {
				this.wrong.add(this.paid ? "paid without an effect" : "an effect without paying");
			}
			if (!this.caster.isDead() && !this.caster.isRemovedFromGame() && (this.mishap != Mishap.GIVE_AWAY) && (this.mishap != Mishap.HEX)
					&& !this.arrived && ((this.mishap != Mishap.ORDER) || this.happened)) {
				this.wrong.add("did not follow the next order, " + (this.caster.getCurrentOrder() == null ? "idle"
						: "still on order " + this.caster.getCurrentOrder().getOrderId()));
			}
		}
	}

	private static final Set<String> FORMS = Set.of("AEme", "ANrg", "Aave", "Abrf", "Abur", "Acpf", "Aetf", "Arav", "Astn", "ANcr", "AHav");

	private static final String[] WHOSE = { "caster", "enemy", "friend", "creep", "undead", "hall" };

	/** The events as a case writes them down. */
	private static String told(final List<Integer> events) {
		return events.stream().map(event -> " " + event).collect(Collectors.joining());
	}

	/** What is wrong with the case and not with the undisturbed spell; every value is as before the spell or as after it. */
	private static List<String> compared(final Case one, final Case undisturbed) {
		final List<String> wrong = new ArrayList<>(one.wrong);
		wrong.removeAll(undisturbed.wrong);
		final String whole = undisturbed.order.toString();
		final String expected = whole.contains(told(List.of(SpellStage.FINISH))) ? one.expected(whole) : null;
		if ((expected != null) && !one.order.toString().startsWith(expected)) {
			wrong.add("events" + one.order);
		}
		// The computer player that got the unit goes on casting.
		final boolean goesOn = (one.mishap == Mishap.GIVE_AWAY) || REPEATED.contains(one.id)
				|| one.id.equals(DIVES);
		for (int i = 0; (i < one.after.size()) && !goesOn; i++) {
			if (one.after.get(i) == null) {
				continue;
			}
			for (final Map.Entry<String, String> value : one.after.get(i).entrySet()) {
				final Map<String, String> after = undisturbed.after.get(i);
				if (!value.getValue().equals(one.before.get(i).get(value.getKey()))
						&& ((after == null) || !value.getValue().equals(after.get(value.getKey())))) {
					wrong.add(WHOSE[i] + " " + value.getKey() + " " + one.before.get(i).get(value.getKey()) + " -> "
							+ value.getValue());
				}
			}
		}
		return wrong;
	}

	/** Spells that go on healing as long as the target is hurt. */
	private static final Set<String> REPEATED = Set.of("Ahea", "Anhe", "AHgh");
	/** Unstable Concoction flies its caster into the target, whatever happens to it. */
	private static final String DIVES = "Auco";

	@Test
	void whatHappensToTheCasterInAnEventOfABuiltInSpellHolds() throws IOException {
		playedWith(BuiltInSpells.codes(), 100, 5);
	}

	@Test
	void whatHappensToTheCasterInAnEventOfASpellOfTheFilesHolds() throws IOException {
		playedWith(BehaviorSpells.active(), 95, 7);
	}

	/** What it casts still acts in that step, but nothing of it is put on a unit that is going. */
	@Test
	void aCasterRemovedInAnEventOfItsManaFlareEndsTheFlare() throws IOException {
		for (final int event : SpellStage.OF_A_CAST.subList(0, 3)) {
			for (final boolean quick : new boolean[] { false, true }) {
				final Case one = new Case("Amfl", false, quick, Mishap.REMOVE, event);
				one.run();
				assertEquals(List.of(), one.wrong);
				assertTrue(one.happened);
			}
		}
	}

	/**
	 * Known and not a matter of the cast's events: a permanent gain of life brings a dead unit back, a Mass Teleport whose
	 * caster is removed as it begins holds its units, a form ends in its own way. Measured on 1.29: while Mirror Image
	 * hides its caster, as it does from the effect on and so in the events of its end, the caster takes no order.
	 * Surge of Healing also heals at each attack, and a hexed caster fights when it is itself again.
	 */
	private static boolean isElsewhere(final String id, final Mishap mishap, final int event) {
		return ((mishap == Mishap.KILL) && id.equals("AImi")) || ((mishap == Mishap.REMOVE) && id.equals("AHmt"))
				|| ((mishap == Mishap.ORDER) && (event >= SpellStage.FINISH) && id.equals("AOmi"))
				|| ((mishap == Mishap.HEX) && id.equals("AHsl"))
				|| ((mishap != Mishap.ORDER) && (event >= SpellStage.FINISH) && FORMS.contains(id));
	}

	private static void playedWith(final List<String> ids, final int atLeast, final int part) throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final Map<String, List<String>> found = new TreeMap<>();
		final Set<String> cast = new TreeSet<>();
		int number = 0;
		for (final String id : ids) {
			for (int way = 0; way < 4; way++) {
				number++;
				if (!all && (((number / 4) % 4) != way)) {
					continue;
				}
				final Case undisturbed = new Case(id, way % 2 == 1, way >= 2, Mishap.NONE, 0);
				undisturbed.run();
				if (!undisturbed.events.containsKey(SpellStage.EFFECT)) {
					continue;
				}
				cast.add(id);
				for (final Mishap mishap : Mishap.values()) {
					for (final int event : mishap == Mishap.NONE ? List.<Integer>of() : SpellStage.OF_A_CAST) {
						if ((!all && ((number++ % part) != 0)) || isElsewhere(id, mishap, event)) {
							continue;
						}
						final Case one = new Case(id, way % 2 == 1, way >= 2, mishap, event);
						one.run();
						for (final String wrong : compared(one, undisturbed)) {
							found.computeIfAbsent(mishap + " in " + event + (way % 2 == 1 ? " after a walk" : "") + (way >= 2 ? " at once" : "") + ": " + wrong, key -> new ArrayList<>()).add(id);
						}
					}
				}
			}
		}
		assertEquals(Map.of(), found);
		assertTrue(cast.size() >= atLeast, cast.toString());
	}
}
