package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener.CPlayerStateNotifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A tavern brings the hero back first and takes the price then: gold before lumber. */
class AwakenHeroOrderTest {
	private static final int GOLD_COST = 400;
	private static final int LUMBER_COST = 100;

	private final List<String> log = new ArrayList<>();
	private Runnable whenRevived = () -> {
	};
	private Runnable whenGoldChanges = () -> {
	};
	private CSimulation game;
	private CPlayer player;
	private CUnit hero;
	private CUnit tavern;
	private CAbilityAwakenHero ability;

	/** The way back onto the map needs a map; here the hero only lives again. */
	private final class DeadHero extends CUnit {
		private DeadHero(final CUnitType type) {
			super(1, 0, 0, 0, 0f, War3ID.fromString("Hpal"), 0f, 0, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public void reviveHeroAt(final CSimulation game, final CUnit reviver, final float lifeFactor,
				final float manaFactor, final float manaStart) {
			AwakenHeroOrderTest.this.log.add("revived with " + resources());
			TestObjects.set(this, "life", 50f);
			getHeroData().setAwaitingRevive(false);
			AwakenHeroOrderTest.this.whenRevived.run();
		}

		@Override
		public void fireHeroReviveEvents(final CSimulation game, final JassGameEventsWar3 unitEventType,
				final JassGameEventsWar3 playerEventType) {
			AwakenHeroOrderTest.this.log.add("finish event with " + resources());
		}
	}

	private static <T> T quiet(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> null));
	}

	@BeforeEach
	void makeTavern() {
		this.game = TestObjects.allocate(CSimulation.class);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		for (final String factor : new String[] { "awakenBaseFactor", "awakenBaseLumberFactor", "awakenMaxFactor" }) {
			TestObjects.set(constants, factor, 1f);
		}
		TestObjects.set(constants, "heroAwakenLifeFactor", 0.5f);
		TestObjects.set(constants, "heroMaxAwakenCostGold", 10000);
		TestObjects.set(constants, "heroMaxAwakenCostLumber", 10000);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "simulationRenderController", quiet(SimulationRenderController.class));
		this.player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(this.player, "scores", new int[CPlayerScore.VALUES.length]);
		TestObjects.set(this.player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		final CPlayerStateNotifier notifier = new CPlayerStateNotifier();
		notifier.subscribe((CPlayerStateListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerStateListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("goldChanged")) {
						this.log.add("gold changed, hero " + (this.hero.isDead() ? "dead" : "alive"));
						this.whenGoldChanges.run();
					}
					return method.getName().equals("hashCode") ? (Object) 1 : null;
				}));
		TestObjects.set(this.player, "stateNotifier", notifier);
		TestObjects.set(this.game, "players", new ArrayList<>(Collections.singletonList(this.player)));
		pay(1000, 1000);

		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "goldCost", GOLD_COST);
		TestObjects.set(type, "lumberCost", LUMBER_COST);
		this.hero = new DeadHero(type);
		final CAbilityHero heroData = new CAbilityHero(2, Collections.emptyList());
		TestObjects.set(heroData, "heroLevel", 1);
		heroData.setAwaitingRevive(true);
		this.hero.getAbilities().add(heroData);
		this.tavern = new CUnit(3, 0, 0, 0, 100f, War3ID.fromString("ntav"), 0f, 0, 100, 0f, 0, 270, 0, 0, type);
		this.ability = new CAbilityAwakenHero(4, War3ID.fromString("Aawa"), War3ID.fromString("Aawa"));
	}

	private void pay(final int gold, final int lumber) {
		TestObjects.set(this.player, "gold", gold);
		TestObjects.set(this.player, "lumber", lumber);
	}

	private String resources() {
		return this.player.getGold() + "/" + this.player.getLumber();
	}

	private void awaken() {
		this.ability.begin(this.game, this.tavern, 0, OrderIds.awaken, false, this.hero);
	}

	@Test
	void theHeroIsAliveWhenTheGoldChanges() {
		awaken();
		assertEquals(List.of("revived with 1000/1000", "gold changed, hero alive", "finish event with 600/900"), this.log);
	}

	@Test
	void theGoldGoesBeforeTheLumber() {
		this.whenGoldChanges = () -> this.log.add(resources());
		awaken();
		assertEquals("600/1000", this.log.get(2));
	}

	@Test
	void aSecondOrderFromTheGoldChangeIsAcceptedAndPaidAgain() {
		this.whenGoldChanges = () -> {
			this.whenGoldChanges = () -> {
			};
			awaken();
		};
		awaken();
		assertEquals(1, this.log.stream().filter(line -> line.startsWith("revived")).count());
		assertEquals(2, this.log.stream().filter(line -> line.startsWith("finish event")).count());
		assertEquals("200/800", resources());
		awaken();
		assertEquals("200/800", resources(), "afterwards the living hero is refused again");
	}

	@Test
	void tooLittleGoldOrLumberChangesNothing() {
		pay(GOLD_COST - 1, 1000);
		awaken();
		assertEquals("399/1000", resources());
		pay(1000, LUMBER_COST - 1);
		awaken();
		assertEquals("1000/99", resources());
		assertEquals(List.of(), this.log);
		assertEquals(true, this.hero.isDead());
	}

	@Test
	void whatAScriptSpendsDuringTheRevivalIsNotOwed() {
		this.whenRevived = () -> pay(150, 20);
		awaken();
		assertEquals("0/0", resources());
		assertEquals(false, this.hero.isDead());
	}

	@Test
	void theLifeAndManaAreThoseOfTheRevivalWhateverAScriptSetThemTo() {
		this.whenGoldChanges = () -> {
			this.hero.setLife(this.game, 7);
			this.hero.setMana(3);
		};
		awaken();
		assertEquals(50f, this.hero.getLife());
		assertEquals(0f, this.hero.getMana());
	}

	@Test
	void aHeroKilledWhileThePriceIsTakenStaysDead() {
		this.whenGoldChanges = () -> TestObjects.set(this.hero, "life", 0f);
		awaken();
		assertEquals(true, this.hero.isDead());
		assertEquals("600/900", resources());
		assertEquals(2, this.log.size(), "no finish event");
	}
}
