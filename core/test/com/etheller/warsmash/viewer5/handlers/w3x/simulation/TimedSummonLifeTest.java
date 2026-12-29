package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTargetingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A summoned unit at the end of its time, whatever it is in or doing then. */
class TimedSummonLifeTest extends CorpseTestWorld {
	private static final War3ID TIMED_LIFE = War3ID.fromString("BTLF");
	private static final int TIME = 3;

	private enum State {
		FREE, TRANSPORTED, HEXED, STUNNED, PAUSED, ILLUSION, EATING, RAISING, REINCARNATING, HIDDEN, INVULNERABLE
	}

	private enum End {
		TIME_OVER, KILLED, REMOVED, GIVEN, TYPE_CHANGED, TIME_GIVEN_AGAIN, HOLDER_KILLED, HOLDER_REMOVED
	}

	private CUnit unit;
	private CUnit holder;
	private CUnit corpse;

	private int found() {
		final int[] count = new int[1];
		this.game.getWorldCollision().enumUnitsOrCorpsesInRect(new Rectangle(0, 0, SIZE, SIZE), (unit) -> {
			count[0]++;
			return false;
		});
		return count[0];
	}

	private void again() throws IOException {
		final int id = this.unit.getHandleId();
		final int holderId = this.holder.getHandleId();
		final int corpseId = this.corpse.getHandleId();
		saveAndLoad();
		this.unit = this.game.getUnit(id);
		this.holder = this.game.getUnit(holderId);
		this.corpse = this.game.getUnit(corpseId) == null ? this.corpse : this.game.getUnit(corpseId);
	}

	private void state(final StateModBuffType type) {
		this.unit.addStateModBuff(new StateModBuff(type, 1));
		this.unit.computeUnitState(this.game, type);
	}

	private void start(final State state) throws IOException {
		newGame();
		this.holder = unit(CASTER, OWNER, X + 80, Y);
		give(this.holder, (CAbility) new CAbilityCargoHold(nextId(), CASTER, CASTER, 5, 0.5f, 100f,
				EnumSet.of(CTargetType.GROUND)));
		this.corpse = corpse(FOOTMAN, OWNER, X, Y, (DEATH * SECOND) + 2);
		final CUnit original = unit(KNIGHT, OWNER, X - 80, Y);
		if (state == State.ILLUSION) {
			this.unit = CIllusions.create(this.game, original, OWNER, X - 80, Y + 80, 0, 0, 2, TIME, TIMED_LIFE);
		}
		else {
			this.unit = this.game.createUnitSimple(KNIGHT, OWNER, X - 80, Y + 80, 0);
			this.unit.addClassification(CUnitClassification.SUMMONED);
			this.unit.add(this.game, new CBuffTimedLife(this.game.getHandleIdAllocator().createId(), TIMED_LIFE, TIME, false));
		}
		this.game.removeUnit(original);
		run(1);
		this.unit.setLife(this.game, 100);
		switch (state) {
		case TRANSPORTED:
			CAbilityLoad.loadUnit(this.game, this.holder, this.unit, false);
			assertEquals(1, this.holder.getCargoData().getCargoCount());
			break;
		case HEXED:
			state(StateModBuffType.POLYMORPHED);
			break;
		case STUNNED:
			state(StateModBuffType.STUN);
			break;
		case INVULNERABLE:
			state(StateModBuffType.INVULNERABLE);
			break;
		case PAUSED:
			this.unit.setPaused(true, this.game);
			break;
		case HIDDEN:
			this.unit.setHidden(true);
			break;
		case EATING:
			give(this.unit, shipped("undeadUnitActives", "Acan", nextId(), CORPSES, 0, 900, 0, 30, "1", "800"));
			assertTrue(this.unit.order(this.game, OrderIds.cannibalize, this.corpse, false));
			break;
		case RAISING:
			give(this.unit, shipped("RaiseDead", "Arai", nextId(), CORPSES, 900, 900, 0, TIME, "1", "0", "uske", "uske"));
			assertTrue(this.unit.order(this.game, OrderIds.raisedead, this.corpse, false));
			break;
		case REINCARNATING:
			give(this.unit, shipped("generalPassives", "AOre", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 240, 0, "1"));
			break;
		default:
			break;
		}
		run(18);
		assertEquals("", books(), state + " started");
	}

	private void end(final End end) {
		switch (end) {
		case KILLED:
			this.unit.kill(this.game);
			break;
		case REMOVED:
			script("RemoveUnit", handle(this.unit));
			break;
		case GIVEN:
			this.unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
			this.unit.setTypeId(this.game, FOOTMAN, true);
			break;
		case TIME_GIVEN_AGAIN:
			script("UnitApplyTimedLife", handle(this.unit),
					IntegerJassValue.of(TIMED_LIFE.getValue()),
					RealJassValue.of(1));
			break;
		case HOLDER_KILLED:
			this.holder.kill(this.game);
			break;
		case HOLDER_REMOVED:
			this.game.removeUnit(this.holder);
			break;
		default:
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(State.class)
	void goesAtItsTimeAndLeavesNothing(final State state) throws IOException {
		for (final End end : End.values()) {
			for (int loaded = 0; loaded < 3; loaded++) {
				final String when = state + " " + end + (loaded == 0 ? "" : " loaded " + loaded);
				start(state);
				if (loaded == 1) {
					again();
				}
				end(end);
				assertEquals("", books(), when);
				run(3);
				if ((loaded == 2) && !this.unit.isRemovedFromGame() && !this.holder.isRemovedFromGame()) {
					again();
				}
				for (int i = 0; i < TIME; i++) {
					run(SECOND);
					assertEquals("", books(), when + " " + i);
				}
				if (state == State.PAUSED) {
					// The time stands still for it.
					assertEquals((end == End.KILLED) || (end == End.REMOVED), this.unit.isDead() || this.unit.isRemovedFromGame(), when);
					this.unit.setPaused(false, this.game);
					run((TIME + 1) * SECOND);
				}
				if ((state == State.TRANSPORTED) && !this.unit.isDead() && !this.holder.isRemovedFromGame() && !this.holder.isDead()) {
					this.holder.kill(this.game);
					run(2);
				}
				// Of another type it does not come back.
				if ((state == State.REINCARNATING) && (end != End.TYPE_CHANGED)) {
					run(2 * SECOND);
					if (!this.unit.isRemovedFromGame()) {
						assertFalse(this.unit.isDead(), when);
						assertNull(this.unit.getFirstAbilityOfType(CBuffTimedLife.class), when);
						assertEquals("", books(), when);
						this.unit.kill(this.game);
					}
				}
				assertTrue(this.unit.isDead() || this.unit.isRemovedFromGame(), when);
				assertFalse(this.unit.isFalseDeath(), when);
				if (!this.corpse.isRemovedFromGame()) {
					assertNull(this.corpse.getFirstAbilityOfType(ABTargetingBuff.class), when);
				}
				run((TIME + 1) * SECOND);
				run(GONE + SECOND);
				if (!this.holder.isRemovedFromGame()) {
					assertEquals(0, this.holder.getCargoData().getCargoCount(), when);
					this.game.removeUnit(this.holder);
				}
				run(1);
				assertEquals(List.of(), this.game.getUnits(), when);
				assertEquals(0, found(), when);
				assertEquals("", books(), when);
				assertEquals(0, player(OWNER).getFoodUsed() + player(OWNER + 1).getFoodUsed(), when);
			}
		}
	}

	/** A summoned unit eats nothing, one that is only given a time goes on eating until it dies. */
	@Test
	void onlyASummonIsFree() throws IOException {
		start(State.FREE);
		assertEquals(0, this.unit.getFoodUsed());
		final CUnit other = unit(KNIGHT, OWNER, X, Y + 300);
		run(1);
		script("UnitApplyTimedLife", handle(other),
				IntegerJassValue.of(TIMED_LIFE.getValue()),
				RealJassValue.of(1));
		assertEquals(FOOD, other.getFoodUsed());
		run(SECOND - 2);
		assertFalse(other.isDead());
		run(4);
		assertTrue(other.isDead());
		assertEquals("", books());
	}
}
