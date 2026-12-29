package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** What the units of a computer player cast by themselves, noted instead of cast. */
class ComputerCastingAnswerTest {
	private static final int COMPUTER = 0;
	private static final int ENEMY = 1;
	private static final int NEUTRAL = 12;
	private static final War3ID SPELL = War3ID.fromString("Aspl");
	private static final War3ID INNER_FIRE = War3ID.fromString("Binf");
	private static final War3ID HEAL = War3ID.fromString("Bhea");
	private static final float RANGE = 600;
	private static final CBehavior SPELL_BEHAVIOR = (CBehavior) Proxy.newProxyInstance(CBehavior.class.getClassLoader(),
			new Class<?>[] { CBehavior.class },
			(proxy, method, args) -> method.getReturnType() == CBehaviorCategory.class ? CBehaviorCategory.SPELL : null);

	private CSimulation game;
	private CComputerCasting casting;
	private Element spellData;
	private int nextHandleId = 1;

	/** Notes the orders it is given. */
	private static class NotingUnit extends CUnit {
		final List<String> orders = new ArrayList<>();
		int castUnderWay;
		/** Whether an order is under way as soon as it is given. */
		boolean beginsOrders;

		NotingUnit(final int handleId, final int owner, final float x, final float life, final float mana,
				final CUnitType type) {
			super(handleId, owner, x, 1000, life, War3ID.fromString("hfoo"), 0, mana, (int) life, 0, (int) mana, 0, 0,
					0, type);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target,
				final boolean autoOrder) {
			this.orders.add(orderId + " on " + ((target instanceof CUnit) ? ((CUnit) target).getHandleId() : -1));
			if (this.beginsOrders) {
				this.castUnderWay = orderId;
			}
			return true;
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return true;
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return (this.castUnderWay == 0) ? null : SPELL_BEHAVIOR;
		}

		@Override
		public int getCurrentOrderId() {
			return this.castUnderWay;
		}
	}

	/** A spell on a unit, by its order only. */
	private static class Spell extends CAbilityTargetSpellBase {
		private final int orderId;

		Spell(final int handleId, final int orderId) {
			super(handleId, SPELL);
			this.orderId = orderId;
			setCastRange(RANGE);
		}

		@Override
		public int getBaseOrderId() {
			return this.orderId;
		}

		@Override
		public float getUIAreaOfEffect() {
			return RANGE;
		}

		@Override
		protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
				final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
			receiver.targetOk(target);
		}

		@Override
		public void populateData(final GameObject data, final int level) {
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			return false;
		}
	}

	/** A spell whose buff the unit it is cast on carries. */
	private static final class BuffSpell extends CAbilityAbilityBuilderActiveUnitTarget {
		private final int order;
		private final War3ID buff;
		private final boolean autocast;
		int coolingTicks;

		@Override
		public float getCooldownRemainingTicks(final CSimulation game, final CUnit unit) {
			return this.coolingTicks;
		}

		BuffSpell(final int handleId, final int order, final War3ID buff, final boolean autocast) {
			super(handleId, SPELL, SPELL, Collections.emptyList(),
					TestObjects.allocate(AbilityBuilderConfiguration.class),
					new HashMap<>(Collections.singletonMap(ABLocalStoreKeys.ABILITYEDITORDATA, GameObject.EMPTY)));
			this.order = order;
			this.buff = buff;
			this.autocast = autocast;
			this.range = RANGE;
		}

		@Override
		public int getBaseOrderId() {
			return this.order;
		}

		@Override
		public List<War3ID> getBuffIds() {
			return Collections.singletonList(this.buff);
		}

		@Override
		public boolean isAutoCastOn() {
			return this.autocast;
		}

		@Override
		public AutocastType getAutocastType() {
			return AutocastType.NEARESTVALID;
		}

		@Override
		protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final AbilityActivationReceiver receiver) {
			receiver.useOk();
		}

		@Override
		public void checkCanAutoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
				final int orderId, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
			if (((CUnit) target).getPlayerIndex() == unit.getPlayerIndex()) {
				receiver.targetOk(target);
			}
			else {
				receiver.orderIdNotAccepted();
			}
		}
	}

	private static final class Buff extends CBuffSpellArt {
		Buff(final int handleId, final War3ID alias) {
			super(handleId, alias, true, false);
		}

		@Override
		public boolean isMagic() {
			return true;
		}

		@Override
		public boolean isDispellable() {
			return true;
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		final DataTable constants = new DataTable(StringBundle.EMPTY);
		constants.readTXT(new ByteArrayInputStream("[Misc]\nCallForHelp=600\n".getBytes(StandardCharsets.UTF_8)), true);
		this.game = TestObjects.allocate(CSimulation.class);
		this.casting = new CComputerCasting();
		TestObjects.set(this.game, "computerCasting", this.casting);
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(constants));
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f));
		TestObjects.set(this.game, "gameTurnTick", 100);
		final DataTable abilities = new DataTable(StringBundle.EMPTY);
		this.spellData = new Element(SPELL.asStringValue(), abilities);
		abilities.put(SPELL.asStringValue(), this.spellData);
		final CAbilityData data = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(data, "abilityData", abilities);
		TestObjects.set(this.game, "abilityData", data);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = (i == j) ? EnumSet.of(CAllianceType.PASSIVE) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "mapControl", (i == COMPUTER) ? CMapControl.COMPUTER : CMapControl.USER);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		this.casting.update(this.game);
	}

	private NotingUnit unit(final int owner, final float x, final float life, final float mana) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", Collections.emptyList());
		final NotingUnit unit = new NotingUnit(this.nextHandleId++, owner, x, life, mana, type);
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private NotingUnit caster(final int... orderIds) {
		final NotingUnit caster = unit(COMPUTER, 1000, 500, 200);
		for (final int orderId : orderIds) {
			caster.abilities.add(new Spell(this.nextHandleId++, orderId));
		}
		return caster;
	}

	private void hit(final CUnit victim, final CUnit attacker, final float damage) {
		victim.setLife(this.game, victim.getLife() - damage);
		this.casting.onHit(victim, this.game, attacker, true, damage);
	}

	private static String order(final int orderId, final CUnit target) {
		return orderId + " on " + target.getHandleId();
	}

	@Test
	void abilitiesWithoutAnIdAreLeftAlone() {
		final NotingUnit caster = caster(OrderIds.hex, OrderIds.shockwave, OrderIds.summonphoenix);
		final NotingUnit enemy = unit(ENEMY, 1300, 440, 0);
		for (final CUnit unit : Arrays.asList(caster, enemy)) {
			unit.abilities.add(0, new Buff(this.nextHandleId++, null));
		}
		this.spellData.setField("UnitID1", "hphx");
		TestObjects.set(this.game, "units", new ArrayList<>(Arrays.asList(caster, enemy)));
		caster.beginsOrders = true;
		this.casting.think(this.game, caster);
		hit(caster, enemy, 10);
		this.casting.update(this.game);
		assertEquals(Collections.singletonList(OrderIds.summonphoenix + " on -1"), caster.orders);
	}

	/** Goes on to the caster's next look round, half a second after the last. */
	private void look(final NotingUnit caster) {
		do {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.casting.think(this.game, caster);
		}
		while (((this.game.getGameTurnTick() + caster.getHandleId()) % 10) != 0);
	}

	/** What the caster does once the enemy stands in its range, having looked around before. */
	private List<String> castsOnComer(final int orderId, final int owner, final float life, final float mana) {
		return castsOnComer(orderId, owner, life, mana, 1300);
	}

	private List<String> castsOnComer(final int orderId, final int owner, final float life, final float mana,
			final float x) {
		final NotingUnit caster = caster(orderId);
		look(caster);
		final NotingUnit comer = unit(owner, x, life, mana);
		look(caster);
		this.casting.update(this.game);
		for (final String ordered : caster.orders) {
			assertEquals(order(orderId, comer), ordered);
		}
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 200);
		this.game.getWorldCollision().removeUnit(caster);
		this.game.getWorldCollision().removeUnit(comer);
		return caster.orders;
	}

	@Test
	void ensnareAndCycloneAnswerAComerToo() {
		for (final int orderId : new int[] { OrderIds.cyclone, OrderIds.ensnare, OrderIds.blizzard, OrderIds.rainoffire,
				OrderIds.dreadlordinferno, OrderIds.inferno }) {
			assertTrue(CComputerCasting.isComerSpell(orderId), "order " + orderId);
		}
		for (final int orderId : new int[] { OrderIds.polymorph, OrderIds.hex, OrderIds.silence, OrderIds.drunkenhaze,
				OrderIds.starfall, OrderIds.tranquility, OrderIds.cloudoffog }) {
			assertFalse(CComputerCasting.isComerSpell(orderId), "order " + orderId);
		}
	}

	@Test
	void aComerIsAnsweredUnderTheConditionOfAHit() {
		assertEquals(1, castsOnComer(OrderIds.cyclone, ENEMY, 401, 0).size());
		assertEquals(0, castsOnComer(OrderIds.cyclone, ENEMY, 400, 0).size());
		assertEquals(1, castsOnComer(OrderIds.ensnare, ENEMY, 200, 0).size());
		assertEquals(0, castsOnComer(OrderIds.ensnare, ENEMY, 201, 0).size());
	}

	@Test
	void aComerIsNoticedALittleOutsideTheRange() {
		final float edge = 1000 + RANGE;
		assertEquals(1, castsOnComer(OrderIds.ensnare, ENEMY, 200, 0, edge + 190).size());
		assertEquals(0, castsOnComer(OrderIds.ensnare, ENEMY, 200, 0, edge + 260).size());
		assertEquals(1, castsOnComer(OrderIds.cyclone, ENEMY, 401, 0, edge + 90).size());
		assertEquals(0, castsOnComer(OrderIds.cyclone, ENEMY, 401, 0, edge + 160).size());
	}

	@Test
	void aCasterLooksRoundEveryHalfSecondAtItsOwnStep() {
		final NotingUnit caster = caster(OrderIds.cyclone);
		look(caster);
		unit(ENEMY, 1300, 600, 0);
		for (int i = 0; i < 9; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.casting.think(this.game, caster);
			this.casting.update(this.game);
		}
		assertEquals(Collections.emptyList(), caster.orders);
		look(caster);
		this.casting.update(this.game);
		assertEquals(1, caster.orders.size());
	}

	@Test
	void aNeutralComerIsNotAnswered() {
		assertEquals(0, castsOnComer(OrderIds.cyclone, NEUTRAL, 600, 200).size());
		assertEquals(0, castsOnComer(OrderIds.ensnare, NEUTRAL, 100, 200).size());
	}

	@Test
	void aComerIsAnsweredOnceUntilHeComesAgain() {
		final NotingUnit caster = caster(OrderIds.cyclone);
		final NotingUnit comer = unit(ENEMY, 1300, 600, 0);
		for (int i = 0; i < 3; i++) {
			look(caster);
			this.casting.update(this.game);
		}
		assertEquals(1, caster.orders.size());
		this.game.getWorldCollision().removeUnit(comer);
		look(caster);
		this.game.getWorldCollision().addUnit(comer);
		TestObjects.set(this.game, "gameTurnTick", 400);
		look(caster);
		this.casting.update(this.game);
		assertEquals(2, caster.orders.size());
	}

	/** What the first of the units casts because of the hit on the second one. */
	private List<String> castsOnHit(final NotingUnit caster, final CUnit victim, final CUnit attacker,
			final float damage) {
		hit(victim, attacker, damage);
		this.casting.update(this.game);
		final List<String> casts = new ArrayList<>(caster.orders);
		caster.orders.clear();
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 200);
		return casts;
	}

	@Test
	void twoEnemiesAreTooFewForSilence() {
		final NotingUnit hero = caster(OrderIds.silence);
		final NotingUnit first = unit(ENEMY, 1300, 500, 200);
		unit(ENEMY, 1350, 500, 200);
		unit(COMPUTER, 1050, 500, 200);
		assertEquals(Collections.emptyList(), castsOnHit(hero, hero, first, 10));
		unit(ENEMY, 1400, 500, 200);
		assertEquals(Collections.singletonList(order(OrderIds.silence, first)), castsOnHit(hero, hero, first, 10));
	}

	@Test
	void anAnswerSeesTheLifeBeforeTheHit() {
		// Holy Light for 200: at 500 of 500 before the hit nobody is hurt yet, whatever the hit took
		this.spellData.setField("DataA1", "200");
		final NotingUnit paladin = caster(OrderIds.holybolt);
		paladin.setMana(10);
		final NotingUnit friend = unit(COMPUTER, 1200, 500, 0);
		final NotingUnit enemy = unit(ENEMY, 1300, 5000, 0);
		assertEquals(Collections.emptyList(), castsOnHit(paladin, friend, enemy, 250));
		assertEquals(Collections.singletonList(order(OrderIds.holybolt, friend)),
				castsOnHit(paladin, friend, enemy, 10));
	}

	@Test
	void theUnitHitSeesItsOwnLifeBeforeTheHit() {
		final NotingUnit hero = caster(OrderIds.metamorphosis);
		final NotingUnit enemy = unit(ENEMY, 1300, 5000, 0);
		assertEquals(Collections.emptyList(), castsOnHit(hero, hero, enemy, 300));
		assertEquals(Collections.singletonList(OrderIds.metamorphosis + " on -1"), castsOnHit(hero, hero, enemy, 10));
	}

	@Test
	void theAttackersLifeIsHisPresentOne() {
		final NotingUnit shaman = caster(OrderIds.hex);
		final NotingUnit enemy = unit(ENEMY, 1300, 460, 0);
		this.casting.onHit(shaman, this.game, enemy, true, 10);
		enemy.setLife(this.game, 440);
		this.casting.update(this.game);
		assertEquals(Collections.emptyList(), shaman.orders);
	}

	/** Dispel Magic's part on one unit: damage for summoned units, then its buffs go. */
	private void dispel(final CUnit victim, final CUnit attacker) {
		final CGenericDamageFlags flags = new CGenericDamageFlags(false, true);
		flags.setOnlyDamageSummons(true);
		final float life = victim.getLife();
		assertEquals(0f, victim.damage(this.game, attacker, flags, CAttackType.SPELLS, CDamageType.MAGIC, null, 200f));
		assertEquals(life, victim.getLife());
		victim.abilities.removeIf((ability) -> ability instanceof CBuff);
	}

	private void nextSteps(final int ticks) {
		for (int i = 0; i < ticks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.casting.update(this.game);
		}
	}

	private NotingUnit priest(final boolean innerFireAlone) {
		final NotingUnit priest = caster();
		priest.abilities.add(new BuffSpell(this.nextHandleId++, OrderIds.innerfire, INNER_FIRE, innerFireAlone));
		if (!innerFireAlone) {
			priest.abilities.add(new BuffSpell(this.nextHandleId++, OrderIds.heal, HEAL, true));
		}
		return priest;
	}

	@Test
	void aDispelIsAnsweredWithHealAndThenInnerFire() {
		final NotingUnit priest = priest(false);
		priest.beginsOrders = true;
		final NotingUnit friend = unit(COMPUTER, 1150, 500, 0);
		friend.setLife(this.game, 300);
		friend.abilities.add(new Buff(this.nextHandleId++, INNER_FIRE));
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		dispel(friend, enemy);
		dispel(priest, enemy);
		this.casting.update(this.game);
		assertEquals(Collections.singletonList(order(OrderIds.heal, friend)), priest.orders);

		priest.castUnderWay = OrderIds.heal;
		nextSteps(40);
		assertEquals(1, priest.orders.size());
		priest.castUnderWay = 0;
		nextSteps(40);
		assertEquals(Arrays.asList(order(OrderIds.heal, friend), order(OrderIds.innerfire, priest)), priest.orders);
	}

	@Test
	void theDispelledBuffIsNotGivenBackAtOnce() {
		final NotingUnit priest = priest(true);
		final NotingUnit friend = unit(COMPUTER, 1150, 500, 0);
		friend.abilities.add(new Buff(this.nextHandleId++, INNER_FIRE));
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		dispel(friend, enemy);
		nextSteps(40);
		assertEquals(Collections.emptyList(), priest.orders);
		// the next hit finds the unit without the buff
		assertEquals(Collections.singletonList(order(OrderIds.innerfire, friend)),
				castsOnHit(priest, friend, enemy, 10));
	}

	@Test
	void anAutocastAnswerDoesNotStandInTheListOfSpells() {
		final NotingUnit priest = priest(false);
		final NotingUnit friend = unit(COMPUTER, 1150, 500, 0);
		friend.setLife(this.game, 300);
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		hit(friend, enemy, 10);
		hit(priest, enemy, 10);
		nextSteps(80);
		assertEquals(Arrays.asList(order(OrderIds.heal, friend), order(OrderIds.innerfire, priest)), priest.orders);
	}

	@Test
	void autocastAnswersDoNotWaitTheirTurn() {
		final NotingUnit priest = priest(false);
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		final List<NotingUnit> friends = new ArrayList<>();
		final List<String> expected = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			final NotingUnit friend = unit(COMPUTER, 1100 + (i * 40), 500, 0);
			friend.setLife(this.game, 300);
			friends.add(friend);
			expected.add(order(OrderIds.heal, friend));
		}
		for (final NotingUnit friend : friends) {
			hit(friend, enemy, 10);
		}
		this.casting.update(this.game);
		assertEquals(expected, priest.orders);
	}

	@Test
	void anAutocastAnswerIsGivenOnceItHasCooledDown() {
		final NotingUnit priest = priest(false);
		final BuffSpell heal = (BuffSpell) priest.abilities.get(1);
		heal.coolingTicks = 10;
		final NotingUnit friend = unit(COMPUTER, 1150, 500, 0);
		friend.setLife(this.game, 300);
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		hit(friend, enemy, 10);
		nextSteps(5);
		assertEquals(Collections.emptyList(), priest.orders);
		heal.coolingTicks = 0;
		nextSteps(1);
		assertEquals(Collections.singletonList(order(OrderIds.heal, friend)), priest.orders);
	}

	@Test
	void aComputerTakesAMomentOverItsItems() {
		assertEquals(60, stepsToUseAnItem(AIDifficulty.NEWBIE));
		assertEquals(20, stepsToUseAnItem(AIDifficulty.NORMAL));
		assertEquals(0, stepsToUseAnItem(AIDifficulty.INSANE));
	}

	/** The steps from the hit to the order that uses the item. */
	private int stepsToUseAnItem(final AIDifficulty difficulty) {
		TestObjects.set(this.game.getPlayer(COMPUTER), "aiDifficulty", difficulty);
		TestObjects.set(this.game, "gameData", TestObjects.allocate(GameDataConstants.class));
		this.spellData.setField("code", "AIda");
		final NotingUnit hero = caster();
		final CAbilityInventory inventory = new CAbilityInventory(this.nextHandleId++, SPELL, SPELL, true, true, true,
				true, 6, Collections.emptyList());
		((CItem[]) TestObjects.get(inventory, "itemsHeld"))[0] = TestObjects.allocate(CItem.class);
		((List<CAbility>[]) TestObjects.get(inventory, "itemsHeldAbilities"))[0]
				.add(new Spell(this.nextHandleId++, OrderIds.berserk));
		hero.abilities.add(inventory);
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		hit(hero, enemy, 10);
		// Further hits do not put the item off.
		int steps = 0;
		this.casting.update(this.game);
		while (hero.orders.isEmpty() && (steps < 100)) {
			hit(hero, enemy, 1);
			nextSteps(1);
			steps++;
		}
		this.game.getWorldCollision().removeUnit(hero);
		this.game.getWorldCollision().removeUnit(enemy);
		return steps;
	}

	@Test
	void anAttackThatAlsoHurtsSummonedUnitsIsOneHit() {
		final NotingUnit priest = priest(false);
		final NotingUnit friend = unit(COMPUTER, 1150, 500, 0);
		final NotingUnit enemy = unit(ENEMY, 1300, 500, 200);
		dispel(friend, enemy);
		hit(friend, enemy, 10);
		assertEquals(1, ((List<?>) TestObjects.get(this.casting, "hits")).size());
		assertEquals(true, TestObjects.get(((List<?>) TestObjects.get(this.casting, "hits")).get(0), "attack"));
		assertEquals(true, TestObjects.get(((List<?>) TestObjects.get(this.casting, "hits")).get(0), "callsOthers"));
		assertEquals(Collections.emptyList(), priest.orders);
	}

	@Test
	void aDispelOfAPersonsUnitIsNoOccasion() {
		final NotingUnit friend = unit(ENEMY, 1150, 500, 0);
		final NotingUnit priest = priest(false);
		friend.setLife(this.game, 300);
		dispel(friend, priest);
		nextSteps(40);
		assertEquals(Collections.emptyList(), priest.orders);
		assertEquals(Collections.emptyList(), friend.orders);
	}
}
