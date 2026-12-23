package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerEnter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** Teleports whose goal, building or caster goes in the middle, and into places that are full. */
class TeleportLifeTest extends LifeWorld {
	private static final class TeleportWorld extends World {
		TeleportWorld() {
			super(List.of("AHmt", "AEbl", "AIrt", "ANdp"), 3);
		}

		@Override
		String units() {
			final String all = super.units();
			final String unit = all.substring(all.indexOf('\n') + 1, all.indexOf("[x002]"));
			final String hero = all.substring(all.indexOf("[Xh01]\n") + 7, all.indexOf("[Xh02]"));
			return all + "[x005]\n" + unit + "type=townhall\nmovetp=\n[Xh03]\n" + hero
					+ "castpt=0\ncastbsw=0\n[x007]\n" + unit + "type=mechanical\nabilList=Awrp\nspd=0\nmovetp=\n";
		}

		@Override
		String items() {
			return super.items() + "[xi02]\nHP=75\ndroppable=1\nLevel=1\nabilList=AItp\nusable=1\nuses=3\nperishable=1\n"
					+ "class=Charged\ncooldownID=AItp\n";
		}

		@Override
		String abilities() {
			return super.abilities() + "[Awrp]\ncode=Awrp\nlevels=1\nDataA1=300\nDataB1=300\n[AItp]\ncode=AItp\nlevels=1\nRng1=99999\nArea1=700\nDataA1=24\nDataB1=1\nCast1=2\n"
					+ "targs1=ground,structure,friend,vuln,invu\n";
		}

		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			for (int level = 1; level <= numbers.length; level++) {
				text.append((code.equals("AHmt") ? "DataA#=24\nDataB#=2\nDataC#=1\nArea#=700\nRng#=9000\n"
						: code.equals("ANdp") ? "DataA#=x004\nDataB#=3\nDataC#=3\nDur#=1\nHeroDur#=1\n"
						: code.equals("AEbl") ? "DataA#=9000\nDataB#=0\nDur#=0.33\n"
								: "DataA#=24\nDataB#=1\nArea#=700\nRng#=9000\n").replace("#", "" + level));
			}
		}
	}

	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
			JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT,
			JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST };

	private static void on(final CUnit unit, final JassGameEventsWar3 event, final Runnable then) {
		unit.addEvent(new CWidgetEvent(null, unit, null, event, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				then.run();
			}
		});
	}

	private CRegion onEntering(final float x, final float y, final Consumer<CUnit> then) {
		final CRegion region = new CRegion();
		region.addRect(new Rectangle(x - 300, y - 300, 600, 600), this.world.game.getRegionManager());
		region.getEnterTriggers().add(new CRegionTriggerEnter(null, null, null) {
			@Override
			public void fire(final CUnit unit, final CRegion entered) {
				then.accept(unit);
			}
		});
		return region;
	}

	@Test
	void aMassTeleportWhoseCasterGoesInAnEventLetsItsTargetGo() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String type : new String[] { "Xh01", "Xh03" }) {
			for (final JassGameEventsWar3 event : EVENTS) {
				for (final boolean removed : new boolean[] { true, false }) {
					newWorld(new TeleportWorld());
					final CUnit caster = this.world.place(type, 0, 500, 500);
					final CUnit target = this.world.place("x001", 0, 1200, 1200);
					final CAbility spell = add(caster, War3ID.fromString("AHmt"));
					final boolean[] happened = new boolean[1];
					on(caster, event, () -> {
						happened[0] = true;
						if (removed) {
							this.world.game.removeUnit(caster);
						}
						else {
							caster.kill(this.world.game);
						}
					});
					assertTrue(cast(caster, spell, target));
					steps(120);
					assertTrue(happened[0]);
					if (target.isPaused() || !this.placed.isEmpty()) {
						faults.add(type + " " + event + " " + (removed ? "removed" : "killed") + " paused "
								+ target.isPaused() + " pictures " + this.placed.size());
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	private enum Mishap {
		NONE, DIES, REMOVED, HIDDEN, LOADED, CHANGES_OWNER, STUNNED, PAUSED, STOPPED, ORDERED, PLACED_ELSEWHERE, GOAL_DIES,
		GOAL_REMOVED, GOAL_CHANGES_OWNER, GOAL_MOVED
	}

	private void happens(final Mishap mishap, final CUnit unit, final CUnit goal) {
		final CSimulation game = this.world.game;
		switch (mishap) {
		case DIES:
			unit.kill(game);
			break;
		case REMOVED:
			game.removeUnit(unit);
			break;
		case HIDDEN:
			unit.setHidden(true);
			break;
		case LOADED: {
			final CUnit carrier = this.world.place("x003", 0, 1000, 200);
			unit.setHidden(true);
			carrier.getCargoData().addUnit(carrier, unit);
			break;
		}
		case CHANGES_OWNER:
			unit.changeOwner(game, 1, true);
			break;
		case STUNNED:
			unit.add(game, new CBuffStun(game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 0.5f));
			break;
		case PAUSED:
			unit.pauseByScript(true, game);
			break;
		case STOPPED:
			unit.order(game, OrderIds.stop, null);
			break;
		case ORDERED:
			unit.order(game, OrderIds.move, new AbilityPointTarget(1000, 1000));
			break;
		case PLACED_ELSEWHERE:
			unit.setPointAndCheckUnstuck(1000, 1900, game);
			break;
		case GOAL_DIES:
			goal.kill(game);
			break;
		case GOAL_REMOVED:
			game.removeUnit(goal);
			break;
		case GOAL_CHANGES_OWNER:
			goal.changeOwner(game, 1, true);
			break;
		case GOAL_MOVED:
			goal.setPointAndCheckUnstuck(300, 1800, game);
			break;
		default:
			break;
		}
	}

	private static double distance(final CUnit unit, final float x, final float y) {
		return Math.hypot(unit.getX() - x, unit.getY() - y);
	}

	private CUnit userOf(final String way, final float x, final float y) {
		final CUnit user = this.world.place("Xh01", 0, x, y);
		steps(3);
		if (way.equals("AItp")) {
			final CItem scroll = this.world.game.createItem(War3ID.fromString("xi02"), x, y);
			steps(1);
			user.getInventoryData().giveItem(this.world.game, user, scroll, false);
			steps(2);
		}
		return user;
	}

	private void use(final String way, final CUnit user, final CUnit goal) {
		if (way.equals("AItp")) {
			user.order(this.world.game, new COrderTargetWidget(0, user.getInventoryData().getHandleId(),
					OrderIds.itemUseFirst(false), goal.getHandleId(), false), false);
		}
		else if (way.equals("Awrp")) {
			final CUnit gate = this.world.place("x007", 0, 900, 400);
			final CAbilityWayGate ability = gate.getFirstAbilityOfType(CAbilityWayGate.class);
			ability.setDestination(new AbilityPointTarget(goal.getX(), goal.getY()));
			ability.setGateEnabled(true);
			steps(2);
			assertTrue(user.order(this.world.game, OrderIds.move, gate));
		}
		else {
			assertTrue(cast(user, add(user, War3ID.fromString(way)), goal), way);
		}
	}

	/** How many of the units stand over another one. */
	private static int overlaps(final List<CUnit> units) {
		int count = 0;
		for (final CUnit unit : units) {
			for (final CUnit other : units) {
				if ((other != unit) && (distance(unit, other.getX(), other.getY()) < 30)) {
					count++;
					break;
				}
			}
		}
		return count;
	}

	@Test
	void whatATriggerDoesWhereTheFirstUnitLandsHolds() throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(new TeleportWorld());
		for (final String way : new String[] { "AItp", "AHmt", "AIrt", "AEbl", "Awrp" }) {
			for (final Mishap mishap : Mishap.values()) {
				for (int who = 0; who < (way.equals("AEbl") || way.equals("Awrp") ? 1 : 3); who++) {
					final boolean recall = way.equals("AIrt");
					final float from = recall ? 1500 : 400;
					final float to = recall ? 400 : 1500;
					final CUnit user = userOf(way, 400, 400);
					final CUnit goal = this.world.place("x005", 0, 1500, 1500);
					final CUnit[] all = { user, this.world.place("x001", 0, from + 150, from),
							this.world.place("x001", 0, from, from + 150) };
					steps(2);
					// Of the units recalled number 1 is the one that lands first.
					final CUnit[] victims = all.clone();
					final boolean[] done = new boolean[1];
					final float[] placeOfLast = new float[1];
					final int number = who;
					final CRegion region = onEntering(to, to, unit -> {
						if (Arrays.asList(all).contains(unit) && !done[0]) {
							done[0] = true;
							if (recall && (unit == all[2])) {
								victims[1] = all[2];
								victims[2] = all[1];
							}
							placeOfLast[0] = victims[2].getX();
							happens(mishap, victims[number], goal);
						}
					});
					use(way, user, goal);
					steps(170);
					final CUnit victim = victims[who];
					final String which = way + " " + mishap + " " + who + ":";
					if (!done[0]) {
						faults.add(which + " never came");
					}
					final boolean lands = !recall || (who > 0);
					if ((mishap == Mishap.ORDERED) && lands && (who == (recall ? 1 : 0)) && (distance(victim, 1000, 1000) > 60)) {
						faults.add(which + " the order is lost, at " + victim.getX() + " " + victim.getY());
					}
					final boolean gone = (mishap == Mishap.DIES) || (mishap == Mishap.REMOVED) || (mishap == Mishap.LOADED);
					if (gone && (who == 2) && (victim.getX() != placeOfLast[0])) {
						faults.add(which + " taken along though gone, at " + victim.getX() + " " + victim.getY());
					}
					if (((mishap == Mishap.LOADED) || (mishap == Mishap.REMOVED)) && !victim.isHidden()) {
						faults.add(which + " shown");
					}
					if (((mishap == Mishap.DIES) || (mishap == Mishap.REMOVED)) && (victim.getCurrentBehavior() != null)
							&& ((mishap == Mishap.DIES) || !(victim.getCurrentBehavior() instanceof CBehaviorStop))) {
						faults.add(which + " goes on with " + victim.getCurrentBehavior().getClass().getSimpleName());
					}
					if ((mishap == Mishap.NONE) && (way.equals("AEbl") || way.equals("Awrp") ? distance(user, to, to) > 60
							: overlaps(Arrays.asList(all)) + (distance(all[1], to, to) > 200 ? 1 : 0)
									+ (distance(all[2], to, to) > 200 ? 1 : 0) > 0)) {
						faults.add(which + " not at the goal, or one over the other " + user.getX() + " " + user.getY() + " " + user.getCurrentBehavior().getClass().getSimpleName());
					}
					if (!this.placed.isEmpty()) {
						faults.add(which + " pictures stay");
						this.placed.clear();
					}
					region.getEnterTriggers().clear();
					clear("");
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** What the spell does then is as it was, but for a town hall that is gone; nothing stays of it. */
	@Test
	void aTeleportEndsWithItsUserAndATownPortalWithItsTownHall() throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(new TeleportWorld());
		for (final String way : new String[] { "AItp", "AHmt" }) {
			for (final Mishap mishap : Mishap.values()) {
				final CUnit user = userOf(way, 400, 400);
				final CUnit goal = this.world.place("x005", 0, 1500, 1500);
				final CUnit friend = this.world.place("x001", 0, 550, 400);
				steps(2);
				use(way, user, goal);
				steps(20);
				final String which = way + " " + mishap;
				assertTrue(user.getCurrentBehavior().isChanneling(), which);
				happens(mishap, user, goal);
				steps(80);
				final boolean ends = (mishap == Mishap.DIES) || (mishap == Mishap.REMOVED) || (mishap == Mishap.STOPPED)
						|| (mishap == Mishap.ORDERED) || (way.equals("AItp")
								&& ((mishap == Mishap.GOAL_DIES) || (mishap == Mishap.GOAL_REMOVED)));
				if (ends && (distance(friend, 550, 400) > 1)) {
					faults.add(which + " goes on");
				}
				if ((mishap == Mishap.NONE) && (distance(friend, 1500, 1500) > 200)) {
					faults.add(which + " does not come");
				}
				if (((mishap != Mishap.PAUSED) && !this.placed.isEmpty()) || goal.isPaused()) {
					faults.add(which + " pictures " + this.placed.size() + (goal.isPaused() ? " goal held" : ""));
				}
				this.placed.clear();
				clear("");
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void aRecalledUnitRemovedOnItsWayIsNotShownAgain() throws Throwable {
		newWorld(new TeleportWorld());
		final CUnit user = userOf("AIrt", 400, 400);
		final CUnit goal = this.world.place("x005", 0, 1500, 1500);
		final CUnit removed = this.world.place("x001", 0, 1650, 1500);
		final CUnit other = this.world.place("x001", 0, 1500, 1650);
		steps(2);
		use("AIrt", user, goal);
		int waited = 0;
		while (!removed.isHidden()) {
			steps(1);
			assertTrue(waited++ < 100);
		}
		assertTrue(other.isHidden());
		this.world.game.removeUnit(removed);
		steps(100);
		assertTrue(removed.isHidden());
		assertFalse(other.isHidden());
	}

	@Test
	void aDarkPortalSendsItsUnitsWhateverHappensToItsCaster() throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(new TeleportWorld());
		for (final Mishap mishap : Mishap.values()) {
			final CUnit caster = userOf("ANdp", 400, 400);
			final CUnit goal = this.world.place("x005", 0, 700, 700);
			steps(2);
			use("ANdp", caster, goal);
			steps(10);
			assertEquals(0, demons().size(), mishap + " too early");
			happens(mishap, caster, goal);
			steps(60);
			final List<CUnit> demons = demons();
			if ((demons.size() < 3) || (demons.size() > 4) || (overlaps(demons) > 0)
					|| demons.stream().anyMatch(demon -> distance(demon, 700, 700) > 250) || !this.placed.isEmpty()) {
				faults.add(mishap + " " + demons.size() + " overlapping " + overlaps(demons) + " pictures " + this.placed.size());
			}
			this.placed.clear();
			clear("");
		}
		assertEquals("", String.join("\n", faults));
	}

	private List<CUnit> demons() {
		final List<CUnit> demons = new ArrayList<>();
		for (final CUnit unit : this.world.game.getUnits()) {
			if (unit.getTypeId().equals(War3ID.fromString("x004"))) {
				demons.add(unit);
			}
		}
		return demons;
	}

	@Test
	void unitsLandBesideEachOtherInAFullPlaceAndThoseInsideOthersStay() throws Throwable {
		for (final String way : new String[] { "AItp", "AHmt", "AIrt" }) {
			newWorld(new TeleportWorld());
			final boolean recall = way.equals("AIrt");
			final float from = recall ? 1500 : 400;
			final float to = recall ? 400 : 1500;
			final CUnit user = userOf(way, 400, 400);
			final CUnit goal = this.world.place("x005", 0, 1500, 1500);
			final List<CUnit> going = new ArrayList<>();
			final List<CUnit> visible = new ArrayList<>();
			for (int i = 0; i < 23; i++) {
				going.add(this.world.place("x001", 0, (from - 300) + ((i % 6) * 100), from + 100 + ((i / 6) * 70)));
				visible.add(this.world.place("x001", 0, (to - 250) + ((i % 6) * 90), (to - 150) + ((i / 6) * 90)));
			}
			visible.addAll(going);
			// Made last, so that the transport is one more than the spell takes.
			final CUnit carrier = this.world.place("x003", 0, from + 560, from);
			final CUnit loaded = this.world.place("x001", 0, from + 580, from);
			final CUnit miner = this.world.place("x001", 0, from + 580, from + 60);
			steps(2);
			loaded.setHidden(true);
			carrier.getCargoData().addUnit(carrier, loaded);
			miner.setHidden(true);
			final float loadedX = loaded.getX();
			final float minerX = miner.getX();
			use(way, user, goal);
			steps(120);
			assertEquals(23, going.stream().filter(unit -> distance(unit, to, to) < 700).count(), way);
			assertEquals(0, overlaps(visible), way);
			assertEquals(loadedX, loaded.getX(), way);
			assertEquals(minerX, miner.getX(), way);
			assertTrue(loaded.isLoaded() && loaded.isHidden() && miner.isHidden(), way);
			assertEquals(0, going.stream().filter(CUnit::isHidden).count(), way);
			assertTrue(this.placed.isEmpty(), way);
		}
	}
}
