package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** The numbers and the gameplay constants a drain works with. Twenty steps are a second. */
class SiphonManaConstantsTest {
	private static final String BUFFS = "BuffID1=Bca0,Bca1,Bca2,Bta0,Bta1,Bta2,Bbo0,Bbo1,Bbo2\n";
	private static final String MANA_DRAIN = BUFFS + "DataB1=20\nDataC1=0.5\nDataE1=30\nDataH1=0.5\nDataI1=4\n";

	/** A unit that notes the damage it takes and loses just that much life. */
	private static final class TestUnit extends CUnit {
		private final List<String> damage = new ArrayList<>();
		private boolean targetable = true;
		private boolean illusion;
		private float damageTakenFactor = 1;

		TestUnit(final int handleId, final int playerIndex, final float x, final CUnitType type) {
			super(handleId, playerIndex, x, 0f, 100f, War3ID.fromString("hfoo"), 0f, 100f, 200, 0f, 200, 270, 522, 0,
					type);
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			this.damage.add(attackType + " " + damageType + " " + weaponSoundType + " " + damage);
			final float life = getLife() - (damage * this.damageTakenFactor);
			setLife(simulation, flags.isNonlethal() ? Math.max(1, life) : life);
			return damage;
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return this.targetable;
		}

		@Override
		public boolean isIllusion() {
			return this.illusion;
		}

		@Override
		public void kill(final CSimulation simulation) {
			this.damage.add("killed");
			TestObjects.set(this, "life", 0f);
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final TestUnit caster = unit(1, 0, 0f);
	private final TestUnit enemy = unit(2, 1, 300f);
	private final TestUnit ally = unit(3, 0, 300f);

	private static TestUnit unit(final int handleId, final int playerIndex, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return new TestUnit(handleId, playerIndex, x, type);
	}

	@SuppressWarnings("unchecked")
	private static CPlayer player(final int index) {
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		final EnumSet<CAllianceType>[] alliances = new EnumSet[2];
		alliances[index] = EnumSet.of(CAllianceType.SHARED_SPELLS);
		alliances[1 - index] = EnumSet.noneOf(CAllianceType.class);
		TestObjects.set(player, "alliances", alliances);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		return player;
	}

	private static DataTable table(final String text) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		return table;
	}

	private CAbilitySiphonMana drain(final String data, final String misc) {
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(table("[Misc]\n" + misc)));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player(0), player(1))));
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(null));
		final GameObject object = table("[ANdr]\n" + data).get("ANdr");
		final CAbilitySiphonMana drain = new CAbilitySiphonMana(10, War3ID.fromString("ANdr"));
		drain.populateData(object, 1);
		TestObjects.set(drain, "duration", 6f);
		return drain;
	}

	private void atStep(final int step) {
		TestObjects.set(this.game, "gameTurnTick", step);
	}

	private boolean tick(final CAbilitySiphonMana drain, final CUnit target, final int step) {
		atStep(step);
		return drain.doChannelTick(this.game, this.caster, target);
	}

	private static List<String> buffs(final CUnit unit) {
		final List<String> aliases = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			aliases.add(ability.getAlias().asStringValue());
		}
		return aliases;
	}

	private String targetError(final CAbilitySiphonMana drain, final CUnit target) {
		final ExternStringMsgTargetCheckReceiver<CWidget> receiver = new ExternStringMsgTargetCheckReceiver<>();
		TestObjects.call(drain, "innerCheckCanTargetSpell",
				new Class<?>[] { CSimulation.class, CUnit.class, int.class, CWidget.class,
						AbilityTargetCheckReceiver.class },
				this.game, this.caster, OrderIds.drain, target, receiver);
		return receiver.getExternStringKey();
	}

	@Test
	void aDrainTakesTheWholeAmountEachInterval() {
		final CAbilitySiphonMana drain = drain(MANA_DRAIN, "");
		assertEquals(OrderIds.drain, drain.getBaseOrderId());
		assertTrue(drain.doEffect(this.game, this.caster, this.enemy));
		assertTrue(tick(drain, this.enemy, 9));
		assertEquals(100f, this.enemy.getMana(), 0f);
		assertTrue(tick(drain, this.enemy, 10));
		assertEquals(80f, this.enemy.getMana(), 0f);
		assertEquals(120f, this.caster.getMana(), 0f);
		assertTrue(tick(drain, this.enemy, 19));
		assertEquals(80f, this.enemy.getMana(), 0f);
		assertTrue(tick(drain, this.enemy, 20));
		assertEquals(60f, this.enemy.getMana(), 0f);
		assertTrue(this.enemy.damage.isEmpty());

		// the channel lasts the duration
		assertTrue(tick(drain, this.enemy, 119));
		assertFalse(tick(drain, this.enemy, 120));
	}

	@Test
	void theChannelEndsAtOnceWhenTheTargetChangesToTheOtherSide() {
		for (final TestUnit target : new TestUnit[] { this.enemy, this.ally }) {
			final CAbilitySiphonMana drain = drain(MANA_DRAIN, "DrainTransfersMana=1\n");
			final float mana = target.getMana();
			assertTrue(drain.doEffect(this.game, this.caster, target));
			assertTrue(tick(drain, target, 3));
			TestObjects.set(target, "playerIndex", 1 - target.getPlayerIndex());
			assertFalse(tick(drain, target, 4));
			assertEquals(mana, target.getMana(), 0f);
		}
	}

	@Test
	void aManaDrainEndsWhenTheTargetHasNoneLeft() {
		final CAbilitySiphonMana drain = drain(MANA_DRAIN, "");
		drain.doEffect(this.game, this.caster, this.enemy);
		this.enemy.setMana(3f);
		assertFalse(tick(drain, this.enemy, 10));
		assertEquals(0f, this.enemy.getMana(), 0f);
		assertEquals(103f, this.caster.getMana(), 0f);
		assertEquals(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_MANA, targetError(drain, this.enemy));

		// one that takes life too goes on without mana
		final CAbilitySiphonMana both = drain(MANA_DRAIN + "DataA1=5\n", "");
		assertNull(targetError(both, this.enemy));
		atStep(0);
		both.doEffect(this.game, this.caster, this.enemy);
		assertTrue(tick(both, this.enemy, 10));
	}

	@Test
	void anIntervalIsAsShortAsTheDataSays() {
		final float[] perSecond = { 20, 14, 50, 20 };
		final String[] intervals = { "0.05", "0.07", "0.02", "0" };
		for (int i = 0; i < intervals.length; i++) {
			atStep(0);
			this.enemy.setMana(200f);
			this.caster.setMana(0f);
			final CAbilitySiphonMana drain = drain(BUFFS + "DataB1=1\nDataC1=" + intervals[i] + "\n", "");
			drain.doEffect(this.game, this.caster, this.enemy);
			for (int step = 1; step <= 20; step++) {
				tick(drain, this.enemy, step);
			}
			assertEquals(200f - perSecond[i], this.enemy.getMana(), 0f, intervals[i]);
			assertEquals(perSecond[i], this.caster.getMana(), 0f, intervals[i]);
		}
	}

	@Test
	void anIntervalPastTheEndOfTheStepsNeverDrains() {
		atStep(5);
		final CAbilitySiphonMana drain = drain(BUFFS + "DataB1=20\nDataC1=1000000000000\n", "");
		drain.doEffect(this.game, this.caster, this.enemy);
		final float mana = this.enemy.getMana();
		assertTrue(tick(drain, this.enemy, 10));
		assertEquals(mana, this.enemy.getMana(), 0f);
	}

	@Test
	void theOwnerOfADrainedUnitIsToldEverySecond() {
		final List<CUnit> told = new ArrayList<>();
		TestObjects.set(this.game, "commandErrorListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CommandErrorListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("unitAttacked")) {
						assertEquals(this.caster, args[1]);
						told.add((CUnit) args[0]);
					}
					return null;
				}));
		final CAbilitySiphonMana drain = drain(BUFFS + "DataB1=1\nDataC1=5\nDataE1=1\n", "");
		drain.doEffect(this.game, this.caster, this.enemy);
		for (int step = 1; step <= 60; step++) {
			tick(drain, this.enemy, step);
			assertEquals(step / 20, told.size());
		}
		atStep(0);
		drain.doEffect(this.game, this.caster, this.ally);
		for (int step = 1; step <= 60; step++) {
			tick(drain, this.ally, step);
		}
		assertEquals(List.of(this.enemy, this.enemy, this.enemy), told);
	}

	@Test
	void aTargetThatCouldNoLongerBeChosenIsDrainedOnceMore() {
		final CAbilitySiphonMana drain = drain(MANA_DRAIN, "");
		drain.doEffect(this.game, this.caster, this.enemy);
		this.enemy.targetable = false;
		assertTrue(tick(drain, this.enemy, 9));
		assertFalse(tick(drain, this.enemy, 10));
		assertEquals(80f, this.enemy.getMana(), 0f);
	}

	@Test
	void aLifeDrainKillsAnIllusion() {
		final CAbilitySiphonMana drain = drain(BUFFS + "DataA1=10\nDataC1=1\n", "");
		drain.doEffect(this.game, this.caster, this.enemy);
		this.enemy.illusion = true;
		assertFalse(tick(drain, this.enemy, 20));
		assertEquals("killed", this.enemy.damage.get(1));
		assertEquals(110f, this.caster.getLife(), 0f);
	}

	@Test
	void theBuffsAreThoseOfWhatTheDrainTakes() {
		final String[] rates = { "DataA1=10\nDataB1=20\n", "DataA1=10\n", "DataB1=20\n" };
		for (int kind = 0; kind < rates.length; kind++) {
			final CAbilitySiphonMana drain = drain(BUFFS + rates[kind] + "DataC1=1\nDataF1=1\nDataH1=1\n", "");
			drain.doEffect(this.game, this.caster, this.enemy);
			assertEquals(List.of("Bca" + kind, "Bbo" + kind), buffs(this.caster));
			assertEquals(List.of("Bta" + kind), buffs(this.enemy));
			drain.doChannelEnd(this.game, this.caster, this.enemy, false);
			assertEquals(List.of(), buffs(this.caster));
			assertEquals(List.of(), buffs(this.enemy));
		}
		// a friendly target gets the buffs of what is given to it, and the caster no bonus
		final CAbilitySiphonMana transfer = drain(BUFFS + "DataA1=10\nDataC1=1\nDataE1=30\nDataF1=1\nDataH1=1\n", "");
		transfer.doEffect(this.game, this.caster, this.ally);
		assertEquals(List.of("Bca2"), buffs(this.caster));
		assertEquals(List.of("Bta2"), buffs(this.ally));
	}

	@Test
	void whatACasterAtItsMaximumGetsBecomesABonusUpToItsShareAndDecays() {
		final CAbilitySiphonMana drain = drain(MANA_DRAIN, "");
		this.enemy.setMana(200f);
		this.caster.setMana(195f);
		drain.doEffect(this.game, this.caster, this.enemy);
		final CBuffDrainBonus bonus = (CBuffDrainBonus) this.caster.getAbilities().get(1);
		tick(drain, this.enemy, 10);
		assertEquals(200f, this.caster.getMana(), 0f);
		// the rest of the gain that filled the caster is lost
		assertEquals(0f, (float) TestObjects.get(bonus, "manaBonus"), 0f);
		tick(drain, this.enemy, 20);
		assertEquals(20f, (float) TestObjects.get(bonus, "manaBonus"), 0f);
		TestObjects.set(bonus, "manaBonus", 95f);
		tick(drain, this.enemy, 30);
		assertEquals(100f, (float) TestObjects.get(bonus, "manaBonus"), 0f);

		// spent mana comes back from the bonus, which decays only after the channel
		this.caster.setMana(140f);
		bonus.onTick(this.game, this.caster);
		assertEquals(200f, this.caster.getMana(), 0f);
		assertEquals(40f, (float) TestObjects.get(bonus, "manaBonus"), 0f);
		drain.doChannelEnd(this.game, this.caster, this.enemy, false);
		assertEquals(List.of("Bbo2"), buffs(this.caster));
		for (int i = 0; i < 20; i++) {
			bonus.onTick(this.game, this.caster);
		}
		assertEquals(36f, (float) TestObjects.get(bonus, "manaBonus"), 1e-3f);
		TestObjects.set(bonus, "manaBonus", 0.1f);
		bonus.onTick(this.game, this.caster);
		assertEquals(List.of(), buffs(this.caster));
	}

	@Test
	void theConstantsCanForbidTheBonus() {
		final CAbilitySiphonMana manaDrain = drain(MANA_DRAIN, "DrainGivesBonusMana=0\n");
		this.caster.setMana(200f);
		manaDrain.doEffect(this.game, this.caster, this.enemy);
		assertEquals(List.of("Bca2"), buffs(this.caster));
		tick(manaDrain, this.enemy, 10);
		assertEquals(200f, this.caster.getMana(), 0f);
		assertEquals(80f, this.enemy.getMana(), 0f);
		manaDrain.doChannelEnd(this.game, this.caster, this.enemy, false);

		final String lifeData = BUFFS + "DataA1=10\nDataC1=1\nDataF1=1\n";
		final CAbilitySiphonMana lifeDrain = drain(lifeData, "DrainGivesBonusLife=0\n");
		lifeDrain.doEffect(this.game, this.caster, this.enemy);
		assertEquals(List.of("Bca1"), buffs(this.caster));
		lifeDrain.doChannelEnd(this.game, this.caster, this.enemy, false);

		// each constant is about its own resource only
		final CAbilitySiphonMana allowed = drain(lifeData, "DrainGivesBonusMana=0\n");
		allowed.doEffect(this.game, this.caster, this.enemy);
		assertEquals(List.of("Bca1", "Bbo1"), buffs(this.caster));
	}

	@Test
	void drainedLifeIsSpellDamageAndTheCasterGetsWhatTheTargetLost() {
		final CAbilitySiphonMana drain = drain(BUFFS + "DataA1=40\nDataC1=0.5\n", "");
		drain.doEffect(this.game, this.caster, this.enemy);
		tick(drain, this.enemy, 10);
		assertEquals(List.of(CAttackType.SPELLS + " " + CDamageType.UNIVERSAL + " null 40.0"), this.enemy.damage);
		assertEquals(60f, this.enemy.getLife(), 0f);
		assertEquals(140f, this.caster.getLife(), 0f);
		assertEquals(100f, this.enemy.getMana(), 0f);
	}

	@Test
	void aTransferGivesTheTransferRatesAndStopsWhenTheAllyIsFull() {
		final CAbilitySiphonMana drain = drain(MANA_DRAIN, "");
		assertNull(targetError(drain, this.ally));
		drain.doEffect(this.game, this.caster, this.ally);
		assertTrue(tick(drain, this.ally, 10));
		assertEquals(70f, this.caster.getMana(), 0f);
		assertEquals(130f, this.ally.getMana(), 0f);
		this.ally.setMana(195f);
		assertFalse(tick(drain, this.ally, 20));
		assertEquals(200f, this.ally.getMana(), 0f);
		// the caster pays the whole amount even when less was missing
		assertEquals(40f, this.caster.getMana(), 0f);
		assertEquals(CommandStringErrorKeys.ALREADY_AT_FULL_MANA, targetError(drain, this.ally));
		this.ally.setMana(199.5f);
		assertEquals(CommandStringErrorKeys.ALREADY_AT_FULL_MANA, targetError(drain, this.ally));
		this.ally.setMana(199f);
		assertNull(targetError(drain, this.ally));
		this.caster.setMana(0.5f);
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_MANA, targetError(drain, this.ally));
	}

	@Test
	void aTransferOfLifeIsRefusedByAnAllyAtFullLife() {
		final CAbilitySiphonMana drain = drain(BUFFS + "DataC1=1\nDataD1=10\n", "");
		assertNull(targetError(drain, this.ally));
		this.ally.setLife(this.game, 199.5f);
		assertEquals(CommandStringErrorKeys.ALREADY_AT_FULL_HEALTH, targetError(drain, this.ally));
	}

	@Test
	void aTransferOfBothGoesOnWhenTheAllyIsFull() {
		final CAbilitySiphonMana drain = drain(BUFFS + "DataC1=1\nDataD1=10\nDataE1=10\n", "");
		this.ally.setMana(200f);
		this.ally.setLife(this.game, 200f);
		assertNull(targetError(drain, this.ally));
		drain.doEffect(this.game, this.caster, this.ally);
		assertTrue(tick(drain, this.ally, 20));
		assertTrue(tick(drain, this.ally, 40));
		assertEquals(80f, this.caster.getMana(), 0f);
		assertEquals(80f, this.caster.getLife(), 0f);
		assertEquals(200f, this.ally.getMana(), 0f);
		assertEquals(200f, this.ally.getLife(), 0f);
	}

	@Test
	void theAllyGetsTheLifeTheCasterReallyLost() {
		final CAbilitySiphonMana drain = drain(BUFFS + "DataC1=1\nDataD1=50\n", "");
		this.caster.damageTakenFactor = 0.3f;
		drain.doEffect(this.game, this.caster, this.ally);
		assertTrue(tick(drain, this.ally, 20));
		assertEquals(85f, this.caster.getLife(), 0f);
		assertEquals(115f, this.ally.getLife(), 0f);
	}

	@Test
	void aTransferLeavesTheCasterOneLife() {
		final CAbilitySiphonMana drain = drain(BUFFS + "DataC1=1\nDataD1=60\n", "");
		drain.doEffect(this.game, this.caster, this.ally);
		assertTrue(tick(drain, this.ally, 20));
		assertEquals(40f, this.caster.getLife(), 0f);
		assertEquals(160f, this.ally.getLife(), 0f);
		assertTrue(tick(drain, this.ally, 40));
		assertEquals(1f, this.caster.getLife(), 0f);
		assertEquals(199f, this.ally.getLife(), 0f);
	}

	@Test
	void theConstantsCanForbidATransfer() {
		final CAbilitySiphonMana mana = drain(MANA_DRAIN, "DrainTransfersMana=0\n");
		assertEquals(CommandStringErrorKeys.UNABLE_TO_TARGET_FRIENDLY_UNITS, targetError(mana, this.ally));
		assertNull(targetError(mana, this.enemy));

		final String both = MANA_DRAIN + "DataD1=20\n";
		final CAbilitySiphonMana neither = drain(both, "DrainTransfersMana=0\nDrainTransfersLife=0\n");
		assertEquals(CommandStringErrorKeys.UNABLE_TO_TARGET_FRIENDLY_UNITS, targetError(neither, this.ally));

		// with one of two forbidden only the other is given
		final CAbilitySiphonMana lifeOnly = drain(both, "DrainTransfersMana=0\n");
		assertNull(targetError(lifeOnly, this.ally));
		lifeOnly.doEffect(this.game, this.caster, this.ally);
		assertTrue(tick(lifeOnly, this.ally, 10));
		assertEquals(100f, this.ally.getMana(), 0f);
		assertEquals(120f, this.ally.getLife(), 0f);
		assertEquals(80f, this.caster.getLife(), 0f);
	}

	@Test
	void theBreakDistanceIsCheckedAfterADrainOnly() {
		final CAbilitySiphonMana drain = drain(MANA_DRAIN + "Area1=299\n", "");
		drain.doEffect(this.game, this.caster, this.enemy);
		assertTrue(tick(drain, this.enemy, 9));
		assertFalse(tick(drain, this.enemy, 10));
		assertEquals(80f, this.enemy.getMana(), 0f);

		atStep(0);
		final CAbilitySiphonMana inRange = drain(MANA_DRAIN + "Area1=300\n", "");
		inRange.doEffect(this.game, this.caster, this.enemy);
		assertTrue(tick(inRange, this.enemy, 10));
	}
}
