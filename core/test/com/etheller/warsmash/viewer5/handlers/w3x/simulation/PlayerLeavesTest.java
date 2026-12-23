package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A player with everything under way leaves, and the map's script deals with what is left. */
class PlayerLeavesTest extends BuildingTestWorld {
	private static final int OTHER = OWNER + 1;
	private static final War3ID TIMED = War3ID.fromString("BTLF");
	private static final int VICTIM = CREEPS + 1;

	private enum Rest {
		STAYS, SHARED, TO_THE_ALLY, TO_NEUTRAL, REMOVED, KILLED, TO_THE_ALLY_THEN_REMOVED, HALF_TO_THE_ALLY, BUILDINGS_KILLED,
		TO_THE_ALLY_AND_HE_LEAVES
	}

	/** The player goes, or the map's script takes it out with a defeat. */
	private enum Exit {
		LEAVES, REMOVED, COMPUTER_REMOVED
	}

	private Rest rest;
	private int left;
	private final List<CPlayerEvent> leaveEvents = new ArrayList<>();

	private final class LeaveListener extends CPlayerEvent {
		private final int player;

		private LeaveListener(final CPlayer player, final JassGameEventsWar3 event) {
			super(null, player, null, event, null);
			this.player = player.getId();
		}

		@Override
		public void fire(final CPlayer player, final TriggerExecutionScope scope) {
			PlayerLeavesTest.this.left++;
			assertEquals(CPlayerSlotState.LEFT, player(this.player).getSlotState());
			if (this.player == OWNER) {
				script();
			}
			else {
				giveAll(OTHER, VICTIM);
			}
		}
	}

	@Override
	void prepare() {
		super.prepare();
		this.leaveEvents.clear();
		this.left = 0;
		for (int i = OWNER; i <= (OTHER + 1); i++) {
			player(i).setController(CMapControl.USER);
			player(i).setSlotState(CPlayerSlotState.PLAYING);
			for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_LEAVE,
					JassGameEventsWar3.EVENT_PLAYER_DEFEAT }) {
				final LeaveListener listener = new LeaveListener(player(i), event);
				this.leaveEvents.add(listener);
				player(i).addEvent(listener);
			}
		}
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		super.notSavedToo(notSaved);
		for (int i = 0; i < this.leaveEvents.size(); i++) {
			notSaved.put("leave listener " + i, this.leaveEvents.get(i));
		}
	}

	private List<CUnit> unitsOf(final int player) {
		final List<CUnit> units = new ArrayList<>();
		for (final CUnit unit : allUnits()) {
			if (unit.getPlayerIndex() == player) {
				units.add(unit);
			}
		}
		return units;
	}

	private void giveAll(final int from, final int to) {
		unitsOf(from).forEach(unit -> unit.changeOwner(this.game, to, false));
	}

	/** As the melee scripts and those of many maps do it. */
	private void script() {
		int index = 0;
		switch (this.rest) {
		case STAYS:
			break;
		case SHARED:
			for (final CAllianceType type : CAllianceType.VALUES) {
				player(OWNER).setAlliance(OTHER, type, true);
			}
			break;
		case TO_NEUTRAL:
			giveAll(OWNER, VICTIM);
			break;
		case REMOVED:
			unitsOf(OWNER).forEach(unit -> script("RemoveUnit", handle(unit)));
			break;
		case KILLED:
			unitsOf(OWNER).forEach(unit -> unit.kill(this.game));
			break;
		case BUILDINGS_KILLED:
			for (final CUnit unit : unitsOf(OWNER)) {
				if (unit.isBuilding()) {
					unit.kill(this.game);
				}
			}
			break;
		case HALF_TO_THE_ALLY:
			for (final CUnit unit : unitsOf(OWNER)) {
				if ((index++ % 2) == 0) {
					unit.changeOwner(this.game, OTHER, false);
				}
				else {
					script("RemoveUnit", handle(unit));
				}
			}
			break;
		case TO_THE_ALLY_THEN_REMOVED: {
			final List<CUnit> units = unitsOf(OWNER);
			units.forEach(unit -> unit.changeOwner(this.game, OTHER, true));
			units.forEach(unit -> script("RemoveUnit", handle(unit)));
			break;
		}
		default:
			giveAll(OWNER, OTHER);
			break;
		}
	}

	private void start() throws IOException {
		newGame();
		final CUnit trainer = unit(HALL, OWNER, 1000, 1000);
		final CUnit researcher = unit(HALL, OWNER, 1700, 1000);
		final CUnit upgrader = unit(HALL, OWNER, 2400, 1000);
		unit(LODGE, OWNER, 3000, 1000);
		run(1);
		assertTrue(trainer.order(this.game, FOOTMAN.getValue(), null));
		assertTrue(trainer.order(this.game, KNIGHT.getValue(), null));
		assertTrue(researcher.order(this.game, WISH.getValue(), null));
		assertTrue(upgrader.order(this.game, KEEP.getValue(), null));
		startSite(Race.NIGHT_ELF, unit(Race.NIGHT_ELF.worker, OWNER, SITE_X - 300, SITE_Y));
		final CUnit walker = unit(Race.HUMAN.worker, OWNER, 1000, 3300);
		assertTrue(walker.order(this.game, LODGE.getValue(), new AbilityPointTarget(3000, 3300)));
		final CUnit summoned = unit(FOOTMAN, OWNER, 1500, 1700);
		summoned.add(this.game, new CBuffTimedLife(nextId(), TIMED, 12, false));
		final CUnit follower = unit(FOOTMAN, OWNER, 1700, 1700);
		follower.order(this.game, OrderIds.patrol, new AbilityPointTarget(2500, 1700));
		stun(unit(FOOTMAN, OWNER, 1900, 1900));
	}

	private String state() {
		final StringBuilder state = new StringBuilder();
		for (final CUnit unit : allUnits()) {
			state.append(tell(unit)).append(" | ");
		}
		return state.append(money()).append(" third ").append(player(OTHER + 1).getGold()).toString();
	}

	/** RemovePlayer as the script of a network game calls it, on a machine whose own player is another one. */
	private void removePlayer() {
		try {
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "localPlayerIndex", OTHER);
			final JassProgram program = new JassProgram();
			final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
			final Object environment = TestObjects.allocate(environmentType);
			TestObjects.set(environment, "jassProgramVisitor", program);
			TestObjects.set(environment, "simulation", this.game);
			TestObjects.set(environment, "war3MapViewer", viewer);
			final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.PlayerNatives")
					.getDeclaredConstructor(environmentType);
			constructor.setAccessible(true);
			script(program, constructor.newInstance(environment), "registerPlayers", "RemovePlayer", handle(player(OWNER)),
					handle(CPlayerGameResult.DEFEAT));
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private String play(final Rest rest, final Exit exit, final int wait, final int saved) throws IOException {
		final String when = rest + " " + exit + " at " + wait + " saved " + saved;
		this.rest = rest;
		start();
		if (exit == Exit.COMPUTER_REMOVED) {
			player(OWNER).setController(CMapControl.COMPUTER);
		}
		run(wait);
		if (saved == 1) {
			saveAndLoad();
		}
		if (exit == Exit.LEAVES) {
			new CPlayerUnitOrderExecutor(this.game, OWNER).leaveGame();
		}
		else {
			removePlayer();
			// a second call, and the command of the player who goes then, change nothing more
			removePlayer();
			new CPlayerUnitOrderExecutor(this.game, OWNER).leaveGame();
		}
		if (rest == Rest.TO_THE_ALLY_AND_HE_LEAVES) {
			run(3);
			new CPlayerUnitOrderExecutor(this.game, OTHER).leaveGame();
			new CPlayerUnitOrderExecutor(this.game, OTHER + 1).leaveGame();
		}
		if (saved == 2) {
			saveAndLoad();
		}
		// the last human's leaving is told to nobody
		assertEquals(rest == Rest.TO_THE_ALLY_AND_HE_LEAVES ? 2 : 1, this.left, when);
		assertEquals(CPlayerGameResult.DEFEAT, player(OWNER).getRemovedResult(), when);
		for (int second = 0; second < 25; second++) {
			run(SECOND);
			assertEquals("", accounts(), when + " second " + second);
		}
		if ((rest != Rest.STAYS) && (rest != Rest.SHARED) && (rest != Rest.BUILDINGS_KILLED)) {
			assertEquals(List.of(), unitsOf(OWNER), when);
			assertEquals(0, player(OWNER).getFoodUsed(), when);
			assertEquals(FOOD_CAP, player(OWNER).getFoodCap(), when);
		}
		return state();
	}

	@ParameterizedTest
	@EnumSource(Rest.class)
	void whatIsLeftGoesOnWithRightBooks(final Rest rest) {
		final List<Executable> cases = new ArrayList<>();
		for (final Exit exit : Exit.values()) {
			for (final int wait : new int[] { 0, 1, 25, UNIT_TIME * SECOND, (UNIT_TIME * SECOND) + 1, 140 }) {
				cases.add(() -> {
					final String end = play(rest, exit, wait, 0);
					assertEquals(end, play(rest, exit, wait, 1), rest + " " + exit + " " + wait);
					assertEquals(end, play(rest, exit, wait, 2), rest + " " + exit + " " + wait);
					assertEquals(play(rest, Exit.LEAVES, wait, 0), end, rest + " " + exit + " " + wait);
				});
			}
		}
		assertAll(cases);
	}
}
