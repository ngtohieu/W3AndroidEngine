package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.cryptlord.CAbilityLocustSwarm;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDiseaseCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;

/** A dead unit from its last step to its removal, whatever is done to it in between, and what is still counted of it. */
class CorpseLifeTest extends CorpseTestWorld {
	private enum Event {
		NOTHING, REMOVED, REMOVED_TWICE, KILLED_AGAIN, GIVEN, TYPE_CHANGED, RAISED, RAISED_TWICE, RAISED_GIVEN, RAISED_KILLED,
		ANIMATED, ANIMATED_KILLED, ANIMATED_REMOVED, ANIMATED_GIVEN, ANIMATED_TYPE_CHANGED, ANIMATED_TIME_OVER, HELD, HELD_DROPPED,
		HELD_WAGON_KILLED, HELD_WAGON_REMOVED, HELD_REMOVED, HIDDEN, SUSPENDED
	}

	private CUnit unit;
	private CUnit wagon;

	private List<CUnit> found() {
		final List<CUnit> found = new ArrayList<>();
		this.game.getWorldCollision().enumUnitsOrCorpsesInRect(new Rectangle(0, 0, SIZE, SIZE), (unit) -> {
			found.add(unit);
			return false;
		});
		return found;
	}

	private int usable() {
		final int[] count = new int[1];
		this.game.getWorldCollision().enumCorpsesInRect(new Rectangle(0, 0, SIZE, SIZE), (unit) -> {
			count[0]++;
			return false;
		});
		return count[0];
	}

	private void again() throws IOException {
		final int id = this.unit.getHandleId();
		final int wagonId = this.wagon.getHandleId();
		saveAndLoad();
		this.unit = this.game.getUnit(id);
		this.wagon = this.game.getUnit(wagonId);
	}

	private void animate() {
		this.unit.resurrectAsAnimatedCorpse(this.game);
		this.unit.add(this.game, new CBuffTimedLife(this.game.getHandleIdAllocator().createId(), War3ID.fromString("BUan"), 5f,
				false));
	}

	private void happen(final Event event) {
		final String name = event.name();
		if (name.startsWith("ANIMATED")) {
			animate();
			run(2);
		}
		else if (name.startsWith("RAISED")) {
			this.unit.resurrect(this.game);
			assertEquals("", books(), name);
		}
		else if (name.startsWith("HELD")) {
			this.wagon.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class).addCorpse(this.game, this.wagon, this.unit);
			run(2);
		}
		switch (event) {
		case REMOVED_TWICE:
			this.game.removeUnit(this.unit);
			this.game.removeUnit(this.unit);
			break;
		case REMOVED:
		case ANIMATED_REMOVED:
		case HELD_REMOVED:
			this.game.removeUnit(this.unit);
			break;
		case KILLED_AGAIN:
		case RAISED_KILLED:
		case ANIMATED_KILLED:
			this.unit.kill(this.game);
			break;
		case GIVEN:
		case RAISED_GIVEN:
		case ANIMATED_GIVEN:
			this.unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
		case ANIMATED_TYPE_CHANGED:
			this.unit.setTypeId(this.game, KNIGHT, true);
			break;
		case RAISED_TWICE:
			if (this.unit.isDead()) {
				this.unit.resurrect(this.game);
			}
			break;
		case ANIMATED_TIME_OVER:
			run(6 * SECOND);
			break;
		case HELD_DROPPED:
			this.wagon.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class).dropNextCorpse(this.game, this.wagon);
			break;
		case HELD_WAGON_KILLED:
			this.wagon.kill(this.game);
			break;
		case HELD_WAGON_REMOVED:
			this.game.removeUnit(this.wagon);
			break;
		case HIDDEN:
			this.unit.setHidden(true);
			break;
		case SUSPENDED:
			if (!this.unit.isCorpse()) {
				// still falls: nothing holds it yet
				break;
			}
			this.unit.suspendDecay(this.game, true);
			run(GONE);
			assertFalse(this.unit.isRemovedFromGame());
			this.unit.suspendDecay(this.game, false);
			break;
		default:
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(Event.class)
	void isCountedWhileItLivesAndGoneInTheEnd(final Event event) throws IOException {
		for (final int steps : new int[] { 0, 1, 20, (DEATH + 1) * SECOND, (DEATH + FLESH + 1) * SECOND }) {
			for (final boolean loaded : new boolean[] { false, true }) {
				final String when = event + " after " + steps + (loaded ? " loaded" : "");
				newGame();
				this.wagon = unit(CASTER, OWNER, X + 600, Y);
				give(this.wagon, (CAbility) new CAbilityCargoHoldCorpses(nextId(), CASTER, CASTER, 5, 0.5f, 100f, CORPSES));
				this.unit = corpse(FOOTMAN, OWNER, X, Y, steps);
				assertEquals("", books(), when);
				if (loaded) {
					again();
				}
				happen(event);
				run(1);
				assertEquals("", books(), when);
				if (loaded && !this.unit.isRemovedFromGame() && !this.wagon.isRemovedFromGame()) {
					again();
				}
				for (int i = 0; i < 10; i++) {
					run(SECOND);
					assertEquals("", books(), when + " and " + i + " s");
				}
				if (!this.unit.isDead() || (event == Event.HELD)) {
					this.wagon.kill(this.game);
					this.unit.kill(this.game);
				}
				run(2 * GONE);
				assertEquals("", books(), when + " in the end");
				if (!this.wagon.isDead()) {
					this.game.removeUnit(this.wagon);
					run(1);
				}
				assertEquals(0, this.game.getUnits().size(), when);
				assertEquals(List.of(), found(), when);
				assertEquals(0, usable(), when);
			}
		}
	}

	/** From the step after its death a corpse is found, once, until it is gone; bones need no more than their time. */
	@Test
	void theStagesHaveTheirLengths() {
		this.unit = corpse(FOOTMAN, OWNER, X, Y, 1);
		int corpse = 0;
		int bones = 0;
		int steps = 1;
		while (!this.unit.isRemovedFromGame()) {
			assertEquals(1, usable(), "step " + steps);
			corpse = (corpse == 0) && this.unit.isCorpse() ? steps : corpse;
			bones = (bones == 0) && this.unit.isBoneCorpse() ? steps : bones;
			run(1);
			steps++;
			assertTrue(steps < (2 * GONE));
		}
		assertEquals(DEATH * SECOND, corpse, 2);
		assertEquals(FLESH * SECOND, bones - corpse, 1);
		assertEquals(BONES * SECOND, steps - bones, 1);
		assertEquals(0, usable());
	}

	@Test
	void whatExplodesOrLeavesNoneIsNoCorpse() throws IOException {
		for (int kind = 0; kind < 4; kind++) {
			newGame();
			TestObjects.set(this.types.get(KNIGHT), "raise", kind == 3);
			TestObjects.set(this.types.get(KNIGHT), "decay", kind == 2);
			this.unit = unit(KNIGHT, OWNER, X, Y);
			run(1);
			this.unit.setExplodesOnDeath(kind == 0);
			this.unit.kill(this.game);
			assertEquals("", books(), "kind " + kind);
			final boolean falls = kind >= 2;
			for (int i = 0; i < (GONE + SECOND); i++) {
				run(1);
				assertEquals(0, usable(), "kind " + kind + " step " + i);
				if (!falls && (i > (DEATH * SECOND))) {
					assertTrue(this.unit.isRemovedFromGame(), "kind " + kind);
				}
			}
			assertTrue(this.unit.isRemovedFromGame(), "kind " + kind);
			assertEquals(List.of(), found());
			assertEquals("", books(), "kind " + kind);
		}
	}

	/** Measured on 1.29: the decay event is for what has flesh; machines and buildings fall apart without it. */
	@Test
	void onlyACorpseWithFleshTellsOfItsDecay() throws IOException {
		for (final War3ID type : new War3ID[] { KNIGHT, SKELETON }) {
			newGame();
			final List<CUnit> told = new ArrayList<>();
			player(OWNER).addEvent(new CPlayerEvent(null, player(OWNER), null, JassGameEventsWar3.EVENT_PLAYER_UNIT_DECAY, null) {
				@Override
				public void fire(final CUnit decaying, final TriggerExecutionScope scope) {
					told.add(decaying);
				}
			});
			this.unit = unit(type, OWNER, X, Y);
			run(1);
			this.unit.kill(this.game);
			run(GONE);
			assertTrue(this.unit.isRemovedFromGame());
			assertEquals(type == KNIGHT ? List.of(this.unit) : List.of(), told);
		}
	}

	/** Units that a cast makes by itself are taken off the count when they go, so they are put on it when they come. */
	@Test
	void aPlagueWardIsCountedAsLongAsItStands() {
		this.unit = unit(CASTER, OWNER, X, Y);
		CAbilityDiseaseCloud.spawnPlagueWard(this.game, this.unit, SKELETON, X + 100, Y, 3f);
		run(1);
		assertEquals(1, player(OWNER).getTechtreeUnlocked(SKELETON));
		run((3 + DEATH + 1) * SECOND);
		assertEquals(0, player(OWNER).getTechtreeUnlocked(SKELETON));
	}

	@Test
	void theLocustsOfASwarmAreCountedAsLongAsTheyFly() {
		this.unit = unit(CASTER, OWNER, X, Y);
		final CAbilityLocustSwarm swarm = new CAbilityLocustSwarm(nextId(), CASTER);
		TestObjects.set(swarm, "locustType", SKELETON);
		TestObjects.set(swarm, "swarmSize", 3);
		TestObjects.set(swarm, "releaseInterval", 0.1f);
		TestObjects.set(swarm, "castRange", 500f);
		TestObjects.set(swarm, "duration", 3f);
		TestObjects.set(swarm, "targetsAllowed", EnumSet.of(CTargetType.GROUND));
		give(this.unit, (CAbility) swarm);
		swarm.doEffect(this.game, this.unit, null);
		for (int i = 0; i < 20; i++) {
			swarm.doChannelTick(this.game, this.unit, null);
			run(1);
		}
		assertEquals(3, unitsOf(SKELETON).size());
		assertEquals(0, player(OWNER).getTechtreeUnlocked(SKELETON));
		swarm.doChannelEnd(this.game, this.unit, null, true);
		run((DEATH + 1) * SECOND);
		assertEquals(0, unitsOf(SKELETON).size());
		assertEquals(0, player(OWNER).getTechtreeUnlocked(SKELETON));
	}

	/** What a script does to a unit it has removed does nothing: it is no unit any more. */
	@Test
	void aRemovedUnitIsNoUnitForAScript() throws IOException {
		for (final boolean alive : new boolean[] { true, false }) {
			for (final String call : new String[] { "KillUnit", "ResurrectUnit", "SetUnitOwner", "SetUnitState" }) {
				newGame();
				this.unit = alive ? unit(FOOTMAN, OWNER, X, Y) : corpse(FOOTMAN, OWNER, X, Y, 20);
				run(1);
				this.game.removeUnit(this.unit);
				run(1);
				switch (call) {
				case "SetUnitOwner":
					script(call, handle(this.unit), handle(player(OWNER + 1)), BooleanJassValue.TRUE);
					break;
				case "SetUnitState":
					script(call, handle(this.unit), handle(CUnitState.LIFE), RealJassValue.of(0));
					break;
				default:
					script(call, handle(this.unit));
					break;
				}
				run(2);
				assertEquals("", books(), call + alive);
				assertEquals(List.of(), found(), call + alive);
				assertEquals(!alive, this.unit.isDead(), call + alive);
			}
		}
	}

	/** An illusion counts for nobody, alive, killed, over or removed. */
	@Test
	void anIllusionIsNeverCounted() throws IOException {
		for (int end = 0; end < 4; end++) {
			newGame();
			this.unit = unit(FOOTMAN, OWNER, X, Y);
			run(1);
			final CUnit image = CIllusions.create(this.game, this.unit, OWNER, X + 200, Y, 0, 0, 2, 5, FOOTMAN);
			run(2);
			assertEquals("", books(), "alive " + end);
			if (end == 0) {
				image.kill(this.game);
			}
			else if (end == 1) {
				this.game.removeUnit(image);
			}
			else if (end == 2) {
				image.changeOwner(this.game, OWNER + 1, true);
				run(1);
				assertEquals("", books(), "given");
			}
			run(8 * SECOND);
			assertTrue(image.isRemovedFromGame());
			assertEquals("", books(), "end " + end);
		}
	}
}
