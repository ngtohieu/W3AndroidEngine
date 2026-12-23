package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger.CAbilityCharm;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityPossession;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerStateEvent;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitDeathVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/** A unit in every state is given to another player, and what a script does to it while the change is under way. */
class OwnerChangeTest extends BuildingTestWorld {
	private static final War3ID TAKER = War3ID.fromString("uban");
	private static final War3ID GRUNT = War3ID.fromString("ogru");
	private static final War3ID CODE = War3ID.fromString("Apos");
	private static final int OTHER = OWNER + 1;

	private enum State {
		IDLE, WALKING, PATROLLING, FIGHTING, FIGHTING_THE_NEW_OWNER, HELD, STUNNED, PAUSED, HIDDEN, TRAINING, WAITING_FOR_FOOD,
		RESEARCHING, UPGRADING, SITE, TO_A_SITE, PASSENGER, CARRIER, LOADED_WITH_GOLD, DEVOURED, DEVOURER, SUMMONED, POSSESSING,
		POSSESSED, FARM, DYING, REMOVED
	}

	private enum Act {
		GIVEN, GIVEN_AND_BACK, GIVEN_LATER_BACK, GIVEN_THEN_KILLED, GIVEN_THEN_REMOVED, TAKEN_BY_A_SPELL
	}

	private enum Script {
		KILL, REMOVE, GIVE_BACK, GIVE_TO_THE_NEW_OWNER, GIVE_TO_A_THIRD, PAUSE, HIDE, CHANGE_TYPE, WALK, ATTACK, STOP
	}

	/** Where the script is called: at the change, or when the food of the old or the new owner changes in the middle of it. */
	private enum Moment {
		CHANGE, OLD_FOOD_USED, OLD_FOOD_CAP, NEW_FOOD_USED, NEW_FOOD_CAP
	}

	private int unit;
	private int second;
	private Script script;
	private Moment moment;
	private boolean acting;
	private final List<FoodListener> foodListeners = new ArrayList<>();

	private final class FoodListener extends CPlayerStateEvent {
		private final Moment when;

		private FoodListener(final CPlayer player, final CPlayerState state, final Moment when) {
			super(null, player, null, state, CLimitOp.GREATER_THAN_OR_EQUAL, 0);
			this.when = when;
		}

		@Override
		public void fire(final CPlayer player, final TriggerExecutionScope scope) {
			if (OwnerChangeTest.this.acting && (this.when == OwnerChangeTest.this.moment)) {
				runScript();
			}
		}
	}

	@Override
	void prepare() {
		type(TAKER, false, 1, 0, 0);
		TestObjects.set(leavesCorpse(this.types.get(TAKER)), "foodUsed", 2);
		TestObjects.set(type(ZEPPELIN, false, 1, 0, 0), "movementType", MovementType.FLY);
		TestObjects.set(this.types.get(ZEPPELIN), "targetedAs", EnumSet.of(CTargetType.AIR));
		final CUnitType armed = type(GRUNT, false, 1, 0, 100);
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT }) {
			TestObjects.set(this.types.get(id), "attacksEnabled", 1);
			TestObjects.set(this.types.get(id), "attacks", new ArrayList<>(armed.getAttacks()));
		}
		super.prepare();
		TestObjects.set(this.game.getGameplayConstants(), "grantNormalXp", new int[] { 25 });
		this.foodListeners.clear();
		listenToFood(OWNER, CPlayerState.RESOURCE_FOOD_USED, Moment.OLD_FOOD_USED);
		listenToFood(OWNER, CPlayerState.RESOURCE_FOOD_CAP, Moment.OLD_FOOD_CAP);
		listenToFood(OTHER, CPlayerState.RESOURCE_FOOD_USED, Moment.NEW_FOOD_USED);
		listenToFood(OTHER, CPlayerState.RESOURCE_FOOD_CAP, Moment.NEW_FOOD_CAP);
	}

	private void listenToFood(final int player, final CPlayerState state, final Moment when) {
		final FoodListener listener = new FoodListener(player(player), state, when);
		this.foodListeners.add(listener);
		player(player).addEvent(listener);
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		super.notSavedToo(notSaved);
		for (int i = 0; i < this.foodListeners.size(); i++) {
			notSaved.put("food listener " + i, this.foodListeners.get(i));
		}
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		super.addAbilities(simulation, unit, typeId);
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(ZEPPELIN)) {
			unit.add(simulation, new CAbilityCargoHold(id, CODE, CODE, 8, 0, 100, EnumSet.of(CTargetType.GROUND)));
		}
	}

	@Override
	void onEvent(final String name, final CUnit changed) {
		if (this.acting && name.equals("change_owner") && (this.moment == Moment.CHANGE)
				&& (changed.getHandleId() == this.unit)) {
			runScript();
		}
	}

	private void runScript() {
		this.acting = false;
		final CUnit main = at(this.unit);
		switch (this.script) {
		case KILL:
			main.kill(this.game);
			break;
		case REMOVE:
			script("RemoveUnit", handle(main));
			break;
		case GIVE_BACK:
			main.changeOwner(this.game, OWNER, true);
			break;
		case GIVE_TO_THE_NEW_OWNER:
			main.changeOwner(this.game, OTHER, true);
			break;
		case GIVE_TO_A_THIRD:
			main.changeOwner(this.game, OTHER + 1, true);
			break;
		case PAUSE:
			script("PauseUnit", handle(main), BooleanJassValue.TRUE);
			break;
		case HIDE:
			script("ShowUnit", handle(main), BooleanJassValue.FALSE);
			break;
		case CHANGE_TYPE:
			main.setTypeId(this.game, KNIGHT, true);
			break;
		case WALK:
			main.order(this.game, OrderIds.move, new AbilityPointTarget(3500, 3500));
			break;
		case ATTACK:
			main.order(this.game, OrderIds.attack, at(this.second));
			break;
		default:
			main.order(this.game, OrderIds.stop, null);
			break;
		}
	}

	/** Makes the unit and brings it into the state. */
	private void start(final State state) throws IOException {
		newGame();
		this.acting = false;
		this.second = unit(FOOTMAN, OWNER, 3000, 2500).getHandleId();
		CUnit main;
		switch (state) {
		case TRAINING:
		case RESEARCHING:
		case UPGRADING:
		case WAITING_FOR_FOOD:
			main = unit(HALL, OWNER, SITE_X, SITE_Y);
			run(1);
			if (state == State.TRAINING) {
				assertTrue(main.order(this.game, FOOTMAN.getValue(), null));
				assertTrue(main.order(this.game, KNIGHT.getValue(), null));
			}
			else if (state == State.WAITING_FOR_FOOD) {
				assertTrue(main.order(this.game, FOOTMAN.getValue(), null));
				assertTrue(main.order(this.game, KNIGHT.getValue(), null));
				for (int i = 0; player(OWNER).getFoodUsed() < player(OWNER).getFoodCap(); i++) {
					unit(Race.HUMAN.worker, OWNER, 600 + ((i % 8) * 100), 600 + ((i / 8) * 100));
				}
				run((UNIT_TIME + 1) * SECOND);
			}
			else {
				assertTrue(main.order(this.game, (state == State.RESEARCHING ? WISH : KEEP).getValue(), null));
			}
			break;
		case SITE:
			main = startSite(Race.NIGHT_ELF, unit(Race.NIGHT_ELF.worker, OWNER, SITE_X - 300, SITE_Y));
			break;
		case FARM:
			main = unit(LODGE, OWNER, SITE_X, SITE_Y);
			break;
		case TO_A_SITE:
			main = unit(Race.HUMAN.worker, OWNER, SITE_X - 1500, SITE_Y);
			main.order(this.game, LODGE.getValue(), new AbilityPointTarget(SITE_X, SITE_Y));
			break;
		case CARRIER:
			main = unit(ZEPPELIN, OWNER, SITE_X, SITE_Y);
			CAbilityLoad.loadUnit(this.game, main, at(this.second), false);
			break;
		case PASSENGER:
			main = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
			CAbilityLoad.loadUnit(this.game, unit(ZEPPELIN, OWNER, SITE_X, SITE_Y), main, false);
			break;
		case LOADED_WITH_GOLD:
			main = unit(Race.HUMAN.worker, OWNER, SITE_X, SITE_Y);
			give(main, new CAbilityHarvest(nextId(), CODE, CODE, 1, 10, 10, 100f, 1f)).setCarriedResources(ResourceType.GOLD, 10);
			break;
		case DEVOURER:
		case DEVOURED: {
			final CUnit prey = unit(FOOTMAN, state == State.DEVOURED ? OWNER : OTHER, SITE_X, SITE_Y);
			final CUnit beast = unit(TAKER, state == State.DEVOURED ? OTHER : OWNER, SITE_X + 60, SITE_Y);
			final CAbilityDevourCargo stomach = new CAbilityDevourCargo(nextId(), CODE);
			TestObjects.set(stomach, "damagePerSecond", 100f);
			give(beast, (CAbility) stomach);
			stomach.devour(this.game, beast, prey, null);
			main = state == State.DEVOURED ? prey : beast;
			break;
		}
		case SUMMONED:
			main = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
			main.add(this.game, new CBuffTimedLife(nextId(), CODE, 20, false));
			break;
		case POSSESSING:
		case POSSESSED: {
			final CUnit caster = unit(TAKER, OWNER, SITE_X, SITE_Y);
			final CUnit prey = unit(FOOTMAN, state == State.POSSESSED ? OWNER : OTHER, SITE_X + 200, SITE_Y);
			final CAbilityPossession spell = new CAbilityPossession(nextId(), CODE);
			TestObjects.set(spell, "castRange", 400f);
			TestObjects.set(spell, "duration", 4f);
			TestObjects.set(spell, "heroDuration", 4f);
			TestObjects.set(spell, "targetsAllowed", EnumSet.of(CTargetType.GROUND));
			TestObjects.set(spell, "castingSecondaryTags", EnumSet.noneOf(
					com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag.class));
			TestObjects.set(spell, "maximumCreepLevel", 5);
			TestObjects.set(spell, "projectileSpeed", 900f);
			TestObjects.set(spell, "targetBuffId", CODE);
			TestObjects.set(spell, "casterBuffId", CODE);
			if (state == State.POSSESSED) {
				caster.changeOwner(this.game, OTHER, true);
			}
			give(caster, spell);
			assertTrue(caster.order(this.game, OrderIds.possession, prey));
			main = state == State.POSSESSED ? prey : caster;
			break;
		}
		case FIGHTING:
		case FIGHTING_THE_NEW_OWNER:
			main = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
			main.order(this.game, OrderIds.attack,
					unit(LODGE, state == State.FIGHTING ? CREEPS : OTHER, SITE_X + 300, SITE_Y));
			break;
		default:
			main = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
			if (state == State.WALKING) {
				main.order(this.game, OrderIds.move, new AbilityPointTarget(1000, 1000));
			}
			else if (state == State.PATROLLING) {
				main.order(this.game, OrderIds.patrol, new AbilityPointTarget(1000, 1000));
			}
			else if (state == State.HELD) {
				main.order(this.game, OrderIds.holdposition, null);
			}
			break;
		}
		this.unit = main.getHandleId();
		run(30);
		if (state == State.STUNNED) {
			stun(at(this.unit));
		}
		else if (state == State.PAUSED) {
			script("PauseUnit", handle(at(this.unit)), BooleanJassValue.TRUE);
		}
		else if (state == State.HIDDEN) {
			script("ShowUnit", handle(at(this.unit)), BooleanJassValue.FALSE);
		}
		else if (state == State.DYING) {
			at(this.unit).kill(this.game);
		}
		run(1);
		if (state == State.REMOVED) {
			script("RemoveUnit", handle(at(this.unit)));
		}
	}

	private void act(final Act act) {
		final CUnit main = at(this.unit);
		main.changeOwner(this.game, OTHER, true);
		if (act == Act.GIVEN_AND_BACK) {
			main.changeOwner(this.game, OWNER, true);
		}
		else if (act == Act.GIVEN_THEN_KILLED) {
			main.kill(this.game);
		}
		else if (act == Act.GIVEN_THEN_REMOVED) {
			script("RemoveUnit", handle(main));
		}
		else if (act == Act.TAKEN_BY_A_SPELL) {
			main.markTakenBySpell(this.game);
		}
	}

	private String state() {
		final StringBuilder state = new StringBuilder();
		for (final CUnit unit : allUnits()) {
			state.append(tell(unit)).append(unit.getHandleId() == this.unit ? " (main) | " : " | ");
		}
		state.append(money());
		for (int i = OWNER; i <= OTHER; i++) {
			state.append(" sights ").append(sights(i));
		}
		return state.toString();
	}

	/** What the player sees with units of others, but for the last look of the dead, which ends at a fog update. */
	private int sights(final int player) {
		int count = 0;
		for (final boolean afterUnits : new boolean[] { false, true }) {
			for (final CFogModifier modifier : player(player).getFogModifiers(afterUnits)) {
				count += modifier instanceof CUnitDeathVisionFogModifier ? 0 : 1;
			}
		}
		return count;
	}

	private void assertBooks(final String when) {
		assertEquals("", accounts(), when);
	}

	private String play(final State state, final Act act, final int wait, final int saved) throws IOException {
		final String when = state + " " + act + " at " + wait + " saved " + saved;
		start(state);
		run(wait);
		if (saved == 1) {
			saveAndLoad();
		}
		if (at(this.unit) == null) {
			return "gone before";
		}
		act(act);
		assertTrue(at(this.unit).isDead() || (at(this.unit).getCurrentBehavior() == null)
				|| (at(this.unit).getCurrentBehavior() == at(this.unit).getStopBehavior())
				|| (at(this.unit).getCurrentBehavior() instanceof CBehaviorStun),
				when + " " + tell(at(this.unit)));
		if (state != State.REMOVED && (act != Act.GIVEN_THEN_REMOVED)) {
			assertBooks(when + " at once");
		}
		if (saved == 2) {
			saveAndLoad();
		}
		final StringBuilder all = new StringBuilder();
		for (int second = 0; second < 25; second++) {
			run(SECOND);
			assertBooks(when + " second " + second);
			if ((second == 2) && (act == Act.GIVEN_LATER_BACK) && (at(this.unit) != null)) {
				at(this.unit).changeOwner(this.game, OWNER, true);
				assertBooks(when + " back");
			}
			if ((second == 0) || (second == 6)) {
				all.append(state()).append(" THEN ");
			}
		}
		all.append(state());
		for (int i = OWNER; i <= OTHER; i++) {
			assertEquals(0, sights(i), when + " sight of " + i);
		}
		return all.toString();
	}

	@ParameterizedTest
	@EnumSource(State.class)
	void theBooksGoWithTheUnit(final State state) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act act : Act.values()) {
			for (final int wait : new int[] { 0, 25 }) {
				cases.add(() -> {
					final String end = play(state, act, wait, 0);
					assertEquals(end, play(state, act, wait, 1), state + " " + act + " " + wait);
					assertEquals(end, play(state, act, wait, 2), state + " " + act + " " + wait);
				});
			}
		}
		assertAll(cases);
	}

	@ParameterizedTest
	@EnumSource(Script.class)
	void aScriptActsInTheMiddleOfTheChange(final Script act) {
		final List<Executable> cases = new ArrayList<>();
		for (final State state : new State[] { State.IDLE, State.FIGHTING_THE_NEW_OWNER, State.TRAINING, State.WAITING_FOR_FOOD,
				State.RESEARCHING, State.UPGRADING, State.SITE, State.TO_A_SITE, State.CARRIER, State.PASSENGER, State.DEVOURED,
				State.POSSESSED, State.POSSESSING, State.FARM }) {
			for (final Moment when : Moment.values()) {
				cases.add(() -> {
					start(state);
					if ((act == Script.CHANGE_TYPE) && at(this.unit).isBuilding()) {
						return;
					}
					final String name = state + " " + act + " at " + when;
					this.script = act;
					this.moment = when;
					this.acting = true;
					at(this.unit).changeOwner(this.game, OTHER, true);
					this.acting = false;
					for (int second = 0; second < 25; second++) {
						run(SECOND);
						if (act != Script.CHANGE_TYPE) {
							assertBooks(name + " second " + second);
						}
					}
				});
			}
		}
		assertAll(cases);
	}

	private String charm(final State state, final int saved) throws IOException {
		final String when = state + " charmed, saved " + saved;
		start(state);
		final CUnit caster = unit(CASTER, OTHER, SITE_X + 300, SITE_Y + 300);
		caster.setMaximumMana(1000);
		caster.setMana(1000);
		final CAbilityCharm spell = new CAbilityCharm(nextId(), War3ID.fromString("ANch"));
		TestObjects.set(spell, "castRange", 700f);
		TestObjects.set(spell, "manaCost", 150);
		TestObjects.set(spell, "targetsAllowed", EnumSet.of(CTargetType.GROUND, CTargetType.AIR, CTargetType.ENEMIES));
		TestObjects.set(spell, "castingSecondaryTags",
				EnumSet.noneOf(com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag.class));
		TestObjects.set(spell, "maximumCreepLevel", 5);
		give(caster, spell);
		if (!caster.order(this.game, OrderIds.charm, at(this.unit))) {
			return "refused";
		}
		run(2);
		if (saved == 1) {
			saveAndLoad();
		}
		boolean taken = false;
		for (int i = 0; (i < (3 * SECOND)) && !taken; i++) {
			run(1);
			assertBooks(when + " before");
			taken = (at(this.unit) != null) && (at(this.unit).getPlayerIndex() == OTHER);
		}
		if (saved == 2) {
			saveAndLoad();
		}
		final StringBuilder all = new StringBuilder().append(taken).append(' ');
		for (int second = 0; second < 25; second++) {
			run(SECOND);
			assertBooks(when + " second " + second);
			if ((second % 8) == 0) {
				all.append(state()).append(" THEN ");
			}
		}
		return all.append(state()).toString();
	}

	/** The spell itself, on a unit in every state it can be cast on. */
	@Test
	void charmTakesTheUnitWithItsBooks() {
		final List<Executable> cases = new ArrayList<>();
		final Set<State> charmed = EnumSet.noneOf(State.class);
		for (final State state : State.values()) {
			if (state == State.REMOVED) {
				continue;
			}
			cases.add(() -> {
				final String end = charm(state, 0);
				if (end.startsWith("true")) {
					charmed.add(state);
				}
				assertEquals(end, charm(state, 1), state.toString());
				assertEquals(end, charm(state, 2), state.toString());
			});
		}
		assertAll(cases);
		assertTrue(charmed.containsAll(EnumSet.of(State.IDLE, State.FIGHTING, State.HELD, State.CARRIER,
				State.STUNNED, State.PAUSED, State.TO_A_SITE, State.LOADED_WITH_GOLD, State.DEVOURER, State.SUMMONED)),
				charmed.toString());
	}

	/** A unit that turns on its old owner is seen by that player while it attacks, as any other attacker is. */
	@ParameterizedTest
	@EnumSource(value = State.class, names = { "IDLE", "WALKING", "FIGHTING", "FIGHTING_THE_NEW_OWNER", "HELD" })
	void theOldOwnerSeesWhoTurnsOnIt(final State state) throws IOException {
		for (int saved = 0; saved < 3; saved++) {
			start(state);
			script("PauseUnit", handle(at(this.second)), BooleanJassValue.TRUE);
			if (saved == 1) {
				saveAndLoad();
			}
			at(this.unit).changeOwner(this.game, OTHER, true);
			assertEquals(0, sights(OWNER) + sights(OTHER), "given, saved " + saved);
			assertTrue(at(this.unit).order(this.game, OrderIds.attack, at(this.second)));
			if (saved == 2) {
				saveAndLoad();
			}
			int seen = 0;
			for (int step = 0; step < (15 * SECOND); step++) {
				run(1);
				seen = Math.max(seen, sights(OWNER));
				assertEquals(0, sights(OTHER), "saved " + saved);
			}
			assertEquals(1, seen, "saved " + saved);
			at(this.unit).changeOwner(this.game, OWNER, true);
			assertEquals(0, sights(OWNER), "given back, saved " + saved);
		}
	}
}
