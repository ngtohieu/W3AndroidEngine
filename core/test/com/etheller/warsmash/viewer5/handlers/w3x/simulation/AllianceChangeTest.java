package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityPossession;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCommandEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerAllianceEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerStateEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** Scripts and players change the alliances while units are at something that asked for them. */
class AllianceChangeTest extends BuildingTestWorld {
	private static final War3ID ARCHER = War3ID.fromString("earc");
	private static final War3ID CODE = War3ID.fromString("Apos");
	private static final War3ID BUFF = War3ID.fromString("BHad");
	private static final int OTHER = OWNER + 1;
	private static final EnumSet<CAllianceType> PEACE = EnumSet.of(CAllianceType.PASSIVE);
	private static final EnumSet<CAllianceType> FULL = EnumSet.of(CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
			CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_XP, CAllianceType.SHARED_SPELLS, CAllianceType.SHARED_VISION,
			CAllianceType.SHARED_CONTROL, CAllianceType.SHARED_ADVANCED_CONTROL);

	private enum State {
		ATTACK_ORDERED, ATTACK_TAKEN, SHOOTING, ATTACK_MOVE, HOLDING, PATROL, FOLLOWING, CASTING, WALKING_THROUGH, AURA_HOLDER
	}

	private enum Change {
		PEACE_BY_BOTH, PEACE_BY_THE_ATTACKER, PEACE_BY_THE_OTHER, FULL_BY_BOTH, FULL_THEN_WAR, FULL_BY_THE_OTHER
	}

	private int unit;
	private int second;
	private final List<CPlayerAllianceEvent> allianceEvents = new ArrayList<>();
	private int allianceChanges;
	private CPlayerStateEvent goldEvent;
	private Runnable goldScript;

	private final class AllianceListener extends CPlayerAllianceEvent {
		private AllianceListener(final CPlayer player, final CAllianceType type) {
			super(null, player, null, type);
		}

		@Override
		public void fire(final CPlayer player, final TriggerExecutionScope scope) {
			AllianceChangeTest.this.allianceChanges++;
		}
	}

	private final class GoldListener extends CPlayerStateEvent {
		private GoldListener(final CPlayer player) {
			super(null, player, null, CPlayerState.RESOURCE_GOLD, CLimitOp.GREATER_THAN_OR_EQUAL, 0);
		}

		@Override
		public void fire(final CPlayer player, final TriggerExecutionScope scope) {
			if (AllianceChangeTest.this.goldScript != null) {
				final Runnable script = AllianceChangeTest.this.goldScript;
				AllianceChangeTest.this.goldScript = null;
				script.run();
			}
		}
	}

	@Override
	void prepare() {
		final CUnitAttackNormal sword = new CUnitAttackNormal(0.3f, 0.3f, CAttackType.NORMAL, 1.5f, 5, 1, 1, 0, 100, 0, true,
				EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE), "", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
		arm(this.types.get(FOOTMAN), sword);
		type(ARCHER, false, 1, 0, 100);
		arm(this.types.get(ARCHER), new CUnitAttackMissile(0.3f, 0.3f, CAttackType.NORMAL, 1.5f, 5, 1, 1, 0, 600, 250f, true,
				EnumSet.of(CTargetType.GROUND), "", CWeaponType.MISSILE, EnumSet.noneOf(SecondaryTag.class), 0f, "", true, 400));
		super.prepare();
		this.allianceEvents.clear();
		this.allianceChanges = 0;
		for (int i = OWNER; i <= OTHER; i++) {
			for (final CAllianceType type : CAllianceType.VALUES) {
				final AllianceListener listener = new AllianceListener(player(i), type);
				this.allianceEvents.add(listener);
				player(i).addEvent(listener);
			}
		}
		this.goldScript = null;
		this.goldEvent = new GoldListener(player(OWNER));
		player(OWNER).addEvent(this.goldEvent);
	}

	private static void arm(final com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType type,
			final com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack attack) {
		TestObjects.set(type, "attacksEnabled", 1);
		TestObjects.set(type, "attacks", new ArrayList<>(List.of(attack)));
		TestObjects.set(type, "defaultAcquisitionRange", 700f);
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		super.notSavedToo(notSaved);
		for (int i = 0; i < this.allianceEvents.size(); i++) {
			notSaved.put("alliance listener " + i, this.allianceEvents.get(i));
		}
		notSaved.put("gold listener", this.goldEvent);
	}

	private void set(final int from, final int to, final EnumSet<CAllianceType> wanted) {
		for (final CAllianceType type : CAllianceType.VALUES) {
			player(from).setAlliance(to, type, wanted.contains(type));
		}
	}

	private static EnumSet<CAllianceType> war() {
		return EnumSet.noneOf(CAllianceType.class);
	}

	private void change(final Change change) {
		switch (change) {
		case PEACE_BY_BOTH:
			set(OWNER, OTHER, PEACE);
			set(OTHER, OWNER, PEACE);
			break;
		case PEACE_BY_THE_ATTACKER:
			set(OWNER, OTHER, PEACE);
			break;
		case PEACE_BY_THE_OTHER:
			set(OTHER, OWNER, PEACE);
			break;
		case FULL_BY_THE_OTHER:
			set(OTHER, OWNER, FULL);
			break;
		default:
			set(OWNER, OTHER, FULL);
			set(OTHER, OWNER, FULL);
			break;
		}
	}

	private void start(final State state) throws IOException {
		newGame();
		if ((state == State.FOLLOWING) || (state == State.AURA_HOLDER)) {
			set(OWNER, OTHER, PEACE);
			set(OTHER, OWNER, PEACE);
		}
		final CUnit main = unit(state == State.SHOOTING ? ARCHER : FOOTMAN, OWNER, SITE_X, SITE_Y);
		final CUnit other = unit(state == State.WALKING_THROUGH ? LODGE : FOOTMAN, OTHER, SITE_X + 500, SITE_Y);
		this.unit = main.getHandleId();
		this.second = other.getHandleId();
		switch (state) {
		case ATTACK_ORDERED:
		case SHOOTING:
			assertTrue(main.order(this.game, OrderIds.attack, other));
			break;
		case ATTACK_MOVE:
			assertTrue(main.order(this.game, OrderIds.attack, new AbilityPointTarget(SITE_X + 1000, SITE_Y)));
			break;
		case HOLDING:
			main.order(this.game, OrderIds.holdposition, null);
			break;
		case PATROL:
			assertTrue(main.order(this.game, OrderIds.patrol, new AbilityPointTarget(SITE_X + 1000, SITE_Y)));
			break;
		case FOLLOWING:
			assertTrue(main.order(this.game, OrderIds.move, other));
			other.order(this.game, OrderIds.move, new AbilityPointTarget(SITE_X + 500, SITE_Y - 1500));
			break;
		case WALKING_THROUGH:
			assertTrue(main.order(this.game, OrderIds.move, new AbilityPointTarget(SITE_X + 1000, SITE_Y)));
			break;
		case CASTING: {
			final CAbilityPossession spell = new CAbilityPossession(nextId(), CODE);
			TestObjects.set(spell, "castRange", 700f);
			TestObjects.set(spell, "duration", 6f);
			TestObjects.set(spell, "heroDuration", 6f);
			TestObjects.set(spell, "targetsAllowed", EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES));
			TestObjects.set(spell, "castingSecondaryTags", EnumSet.noneOf(SecondaryTag.class));
			TestObjects.set(spell, "maximumCreepLevel", 5);
			TestObjects.set(spell, "projectileSpeed", 200f);
			TestObjects.set(spell, "targetBuffId", CODE);
			TestObjects.set(spell, "casterBuffId", CODE);
			give(main, spell);
			assertTrue(main.order(this.game, OrderIds.possession, other));
			break;
		}
		case AURA_HOLDER: {
			final PolymorphAuraTest.TestAura aura = new PolymorphAuraTest.TestAura();
			aura.setBuffId(BUFF);
			aura.setAreaOfEffect(900f);
			aura.setTargetsAllowed(EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND));
			give(main, (CAbility) aura);
			break;
		}
		default:
			break;
		}
	}

	private int sights(final int player) {
		return player(player).getFogModifiers(true).size() + player(player).getFogModifiers(false).size();
	}

	private static boolean hasAura(final CUnit unit) {
		return unit.getAbilities().stream().anyMatch(ability -> ability instanceof PolymorphAuraTest.TestBuff);
	}

	private String state() {
		final StringBuilder state = new StringBuilder();
		for (final CUnit unit : allUnits()) {
			state.append(tell(unit)).append(hasAura(unit) ? " aura" : "").append(" | ");
		}
		state.append("sights ").append(sights(OWNER)).append(' ').append(sights(OTHER)).append(" seen ");
		for (final int id : new int[] { this.unit, this.second }) {
			for (int i = OWNER; i <= OTHER; i++) {
				state.append((at(id) != null) && at(id).isVisible(this.game, i) ? 1 : 0);
			}
		}
		return state.toString();
	}

	private String play(final State state, final Change change, final int wait, final int saved) throws IOException {
		start(state);
		run(wait);
		if (saved == 1) {
			saveAndLoad();
		}
		this.allianceChanges = 0;
		change(change);
		final StringBuilder all = new StringBuilder("changes " + this.allianceChanges + " ");
		if (saved == 2) {
			saveAndLoad();
		}
		for (int second = 0; second < 16; second++) {
			run(SECOND);
			assertEquals("", accounts());
			if ((change == Change.FULL_THEN_WAR) && (second == 4)) {
				set(OWNER, OTHER, war());
				set(OTHER, OWNER, war());
				if (saved == 2) {
					saveAndLoad();
				}
			}
			if ((second == 0) || (second == 3) || (second == 7)) {
				all.append(state()).append(" THEN ");
			}
		}
		return all.append(state()).toString();
	}

	@ParameterizedTest
	@EnumSource(State.class)
	void theSameWithSavedGames(final State state) {
		final List<Executable> cases = new ArrayList<>();
		for (final Change change : Change.values()) {
			for (final int wait : new int[] { 2, 45, 100 }) {
				cases.add(() -> {
					final String name = state + " " + change + " " + wait;
					final String end = play(state, change, wait, 0);
					assertEquals(end, play(state, change, wait, 1), name);
					assertEquals(end, play(state, change, wait, 2), name);
				});
			}
		}
		assertAll(cases);
	}

	/** An aura for friends leaves a unit that is no friend any more, by war or by a change of its owner. */
	@Test
	void anAuraLeavesWhoIsNoFriendAnyMore() throws IOException {
		for (final boolean war : new boolean[] { true, false }) {
			for (int saved = 0; saved < 3; saved++) {
				final String when = (war ? "war" : "given away") + " saved " + saved;
				start(State.AURA_HOLDER);
				set(OWNER, OTHER, FULL);
				set(OTHER, OWNER, FULL);
				run(5 * SECOND);
				assertTrue(hasAura(at(this.second)), when);
				if (saved == 1) {
					saveAndLoad();
				}
				if (war) {
					set(OWNER, OTHER, war());
				}
				else {
					at(this.second).changeOwner(this.game, OTHER + 1, true);
				}
				if (saved == 2) {
					saveAndLoad();
				}
				run(5 * SECOND);
				assertEquals(false, hasAura(at(this.second)), when);
			}
		}
	}

	private int walking(final int id) {
		return at(id).getAbilities().stream().filter(ability -> ability instanceof CAbilityMove).findFirst().get().getHandleId();
	}

	private boolean walks(final int id) {
		return at(id).getCurrentBehavior() == at(id).getMoveBehavior();
	}

	/** Shared control counts at the moment of the order; an order given before goes on when it is taken back. */
	@Test
	void sharedControlIsAskedForAtEachOrder() throws IOException {
		for (int saved = 0; saved < 2; saved++) {
			newGame();
			TestObjects.set(this.game, "commandEvents", new CCommandEvents());
			final int own = unit(FOOTMAN, OWNER, SITE_X, SITE_Y).getHandleId();
			set(OWNER, OTHER, FULL);
			run(1);
			this.game.selectUnits(OTHER, new int[0], new int[] { own });
			if (saved == 1) {
				saveAndLoad();
			}
			new CPlayerUnitOrderExecutor(this.game, OTHER).issuePointOrder(own, walking(own), OrderIds.move, 1000,
					SITE_Y, false);
			run(5);
			assertTrue(walks(own));
			player(OWNER).setAlliance(OTHER, CAllianceType.SHARED_CONTROL, false);
			if (saved == 1) {
				saveAndLoad();
			}
			new CPlayerUnitOrderExecutor(this.game, OTHER).issueImmediateOrder(own, 0, OrderIds.stop, false);
			run(5);
			assertTrue(walks(own), "the order of a player without control does nothing");
			// a selection stays, as that of any other player's unit in sight
			assertTrue(player(OTHER).getSelection().isSelected(at(own)));
			at(own).changeOwner(this.game, OTHER, true);
			assertTrue(player(OTHER).getSelection().isSelected(at(own)));
			new CPlayerUnitOrderExecutor(this.game, OWNER).issuePointOrder(own, walking(own), OrderIds.move, 1000,
					SITE_Y, false);
			run(5);
			assertEquals(false, walks(own), "nor that of the player who had it");
		}
	}

	/** Mana tells what was cast: the autocast takes whom the alliances of the moment allow, and drops one on its way. */
	private String autocast(final boolean heal, final int wait, final int saved) throws IOException {
		newGame();
		set(OWNER, OTHER, heal ? FULL : war());
		set(OTHER, OWNER, heal ? FULL : war());
		final CUnit caster = unit(CASTER, OWNER, SITE_X, SITE_Y);
		TestObjects.set(caster.getUnitType(), "defaultAcquisitionRange", 600f);
		caster.setMaximumMana(1000);
		caster.setMana(1000);
		final int casterId = caster.getHandleId();
		// Slow goes only on one that attacks.
		final int target = unit(heal ? KNIGHT : ARCHER, OTHER, SITE_X + 450, SITE_Y).getHandleId();
		at(target).setLife(this.game, 300);
		final CAbilityAbilityBuilderActiveUnitTarget spell = heal
				? shippedOnUnit("humanUnitActives", "Ahea", EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND), 250, 1, 1, "25",
						"0", "0")
				: shippedOnUnit("humanUnitActives", "Aslo", EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES), 250, 1, 1,
						"0.6", "0.25", "1");
		TestObjects.set(((List<?>) TestObjects.get(spell, "levelData")).get(0), "manaCost", 5);
		give(caster, spell).setAutoCastOn(this.game, caster, true, true);
		final String when = (heal ? "heal" : "slow") + " " + wait + " " + saved;
		run(wait);
		if (saved == 1) {
			saveAndLoad();
		}
		set(OWNER, OTHER, heal ? war() : FULL);
		set(OTHER, OWNER, heal ? war() : FULL);
		if (saved == 2) {
			saveAndLoad();
		}
		// a cast that has begun may still end
		run(SECOND);
		final float left = at(casterId).getMana();
		final StringBuilder all = new StringBuilder().append(left);
		for (int i = 0; i < 10; i++) {
			run(SECOND);
			assertEquals(left, at(casterId).getMana(), when + " cast after the change");
		}
		assertEquals(0, at(casterId).getCurrentOrderId(), when);
		set(OWNER, OTHER, heal ? FULL : war());
		set(OTHER, OWNER, heal ? FULL : war());
		run(10 * SECOND);
		assertTrue(at(casterId).getMana() < left, when + " does not cast again");
		return all.append(' ').append(at(casterId).getMana()).append(' ').append(tell(at(casterId))).append(tell(at(target)))
				.toString();
	}

	@Test
	void anAutocastTakesWhomTheAlliancesAllow() {
		final List<Executable> cases = new ArrayList<>();
		for (final boolean heal : new boolean[] { true, false }) {
			for (final int wait : new int[] { 0, 1, 10, 25, 30, 35, 80 }) {
				cases.add(() -> {
					final String end = autocast(heal, wait, 0);
					assertEquals(end, autocast(heal, wait, 1));
					assertEquals(end, autocast(heal, wait, 2));
				});
			}
		}
		assertAll(cases);
	}

	/** Advanced control alone lets nobody order the units; with shared control it takes nothing away. */
	@Test
	void advancedControlAloneIsNoControl() throws IOException {
		for (int saved = 0; saved < 2; saved++) {
			newGame();
			TestObjects.set(this.game, "commandEvents", new CCommandEvents());
			final int own = unit(FOOTMAN, OWNER, SITE_X, SITE_Y).getHandleId();
			set(OWNER, OTHER, PEACE);
			run(1);
			new CPlayerUnitOrderExecutor(this.game, OWNER).setAlliance(OTHER,
					CAllianceType.SHARED_ADVANCED_CONTROL.ordinal(), true);
			if (saved == 1) {
				saveAndLoad();
			}
			assertTrue(player(OWNER).hasAlliance(OTHER, CAllianceType.SHARED_ADVANCED_CONTROL));
			new CPlayerUnitOrderExecutor(this.game, OTHER).issuePointOrder(own, walking(own), OrderIds.move, 1000, SITE_Y,
					false);
			run(5);
			assertEquals(false, walks(own));
			player(OWNER).setAlliance(OTHER, CAllianceType.SHARED_CONTROL, true);
			new CPlayerUnitOrderExecutor(this.game, OTHER).issuePointOrder(own, walking(own), OrderIds.move, 1000, SITE_Y,
					false);
			run(5);
			assertTrue(walks(own));
			new CPlayerUnitOrderExecutor(this.game, OWNER).setAlliance(OTHER,
					CAllianceType.SHARED_ADVANCED_CONTROL.ordinal(), false);
			new CPlayerUnitOrderExecutor(this.game, OTHER).issueImmediateOrder(own, 0, OrderIds.stop, false);
			run(5);
			assertEquals(false, walks(own));
		}
	}

	/** An ally answers a call for help while both alliances say so, also when they changed a step before. */
	@Test
	void helpIsAskedForByTheAlliancesOfTheMoment() throws IOException {
		for (int taken = 0; taken < 3; taken++) {
			newGame();
			final CUnit victim = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
			final int helper = unit(FOOTMAN, OTHER, SITE_X + 100, SITE_Y).getHandleId();
			set(OWNER, OTHER, FULL);
			set(OTHER, OWNER, FULL);
			run(1);
			if (taken == 1) {
				player(OWNER).setAlliance(OTHER, CAllianceType.HELP_REQUEST, false);
			}
			else if (taken == 2) {
				player(OTHER).setAlliance(OWNER, CAllianceType.HELP_RESPONSE, false);
			}
			saveAndLoad();
			assertEquals(taken == 0, CUnitAggro.helpersInRange(at(victim.getHandleId()), this.game, 600).contains(at(helper)));
			set(OWNER, OTHER, FULL);
			set(OTHER, OWNER, FULL);
			assertTrue(CUnitAggro.helpersInRange(at(victim.getHandleId()), this.game, 600).contains(at(helper)));
		}
	}

	/** What a script takes from the giver when the gold goes does not go to the other player as well. */
	@Test
	void aScriptSpendsTheLumberWhileTheGoldIsSent() throws IOException {
		newGame();
		TestObjects.set(this.game, "mapConfig", new War3MapConfig(PLAYERS));
		this.goldScript = () -> player(OWNER).setLumber(100);
		final int lumber = player(OTHER).getLumber();
		new CPlayerUnitOrderExecutor(this.game, OWNER).transferResources(OTHER, 300, 400);
		assertEquals(0, player(OWNER).getLumber());
		assertEquals(lumber + 100, player(OTHER).getLumber());
	}
}
