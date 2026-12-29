package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** What scripts hear of power ups, raised units, pauses and levels, in its order. */
class EventsOfAbilitiesTest {
	private static class Scene extends ContinuedGame.Story {
		private final List<String> heard = new ArrayList<>();

		@Override
		String units() {
			final String hero = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "castpt=0.5", "castbsw=1.7", "");
			return String.join("\n", "[Xh01]", hero + "abilList=AInv", "[x001]", OldSaveWorld.FIGHTER, "acquire=0", "[x002]",
					OldSaveWorld.FIGHTER, "acquire=0", "abilList=Adef");
		}

		@Override
		String items() {
			final String rune = "HP=75\nLevel=1\npowerup=1\nusable=1\nuses=1\nperishable=1\nclass=PowerUp\n";
			return "[xp01]\nabilList=AIxm\n" + rune + "[xp02]\nabilList=AIrs\n" + rune + "[xp03]\nabilList=AIan\n" + rune
					+ "[xp04]\nabilList=AI05\n" + rune + "[xp05]\nabilList=AI01\n" + rune + "[xp06]\nabilList=AIl3\n" + rune;
		}

		@Override
		String abilities() {
			final String corpses = "levels=1\ntargs1=ground,dead,friend\nArea1=900\nDataA1=6\n";
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AIxm]", "code=AIxm", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1", "[AIrs]",
					"code=AIrs", corpses + "[AIan]", "code=AIan", corpses + "Dur1=40", "BuffID1=BIan", "[Adef]", "code=Adef",
					"levels=1", "[AI05]", "code=AIem", "levels=1", "DataA1=500", "[AI01]", "code=AIem", "levels=1",
					"DataA1=100", "[AIl3]", "code=AIlm", "levels=1", "DataA1=3");
		}

		@Override
		String assets() {
			return "assets";
		}

		@Override
		String script() {
			return "native UnitAddItem takes unit u, item i returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n"
					+ "native PauseUnit takes unit u, boolean b returns nothing\n"
					+ "native AddHeroXP takes unit u, integer n, boolean b returns nothing\n"
					+ "native SetHeroXP takes unit u, integer n, boolean b returns nothing\n"
					+ "native SetHeroLevel takes unit u, integer n, boolean b returns nothing\n"
					+ "native SuspendHeroXP takes unit u, boolean b returns nothing\n";
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
				if (event.name().startsWith("EVENT_PLAYER_") && (event.getHandleId() == Integer.parseInt(said[1]))) {
					this.heard.add(event.name().replaceAll("EVENT_PLAYER_(UNIT_)?", "")
							+ (said[5].equals("0") ? "" : " " + said[5]));
				}
			}
		}
	}

	private final Scene scene = new Scene();
	private final ContinuedGame game;
	private final CUnit hero;

	EventsOfAbilitiesTest() throws IOException {
		this.game = new ContinuedGame(this.scene);
		this.game.playTo(2);
		this.hero = this.game.place("Xh01", 0, 1000, 1000);
		this.game.playTo(4);
		this.scene.heard.clear();
	}

	private void take(final String item) {
		this.game.call("UnitAddItem", this.hero, this.game.game.createItem(War3ID.fromString(item), 1000, 1000));
	}

	/** What the level triggers of the player and of the hero read while the hero gains levels. */
	private static List<String> told(final BiConsumer<EventsOfAbilitiesTest, CUnit> gain) throws IOException {
		final EventsOfAbilitiesTest world = new EventsOfAbilitiesTest();
		final CUnit hero = world.hero;
		final List<String> told = new ArrayList<>();
		final BiConsumer<String, TriggerExecutionScope> trigger = (who, scope) -> {
			final CAbilityHero data = hero.getHeroData();
			assertSame(hero, ((CommonTriggerExecutionScope) scope).getLevelingUnit());
			told.add(who + " " + data.getHeroLevel() + " " + data.getXp() + " " + data.getSkillPoints());
		};
		final CPlayer owner = world.game.game.getPlayer(0);
		owner.addEvent(new CPlayerEvent(null, owner, null, JassGameEventsWar3.EVENT_PLAYER_HERO_LEVEL, null) {
			@Override
			public void fire(final CUnit unit, final TriggerExecutionScope scope) {
				trigger.accept("player", scope);
			}
		});
		hero.addEvent(new CWidgetEvent(null, hero, null, JassGameEventsWar3.EVENT_UNIT_HERO_LEVEL, null) {
			@Override
			public void fire(final CWidget unit, final TriggerExecutionScope scope) {
				trigger.accept("unit", scope);
			}
		});
		gain.accept(world, hero);
		final CAbilityHero data = hero.getHeroData();
		if (!told.isEmpty()) {
			assertEquals("unit " + data.getHeroLevel() + " " + data.getXp() + " " + data.getSkillPoints(),
					told.get(told.size() - 1), "the last event reads what the hero ends with");
		}
		return told;
	}

	private static String levels(final List<String> told) {
		return told.stream().map((event) -> event.substring(0, event.indexOf(' ', event.indexOf(' ') + 1)))
				.collect(Collectors.joining(", "));
	}

	/** Measured on 1.29: one pair of events for each call and each item, however many levels it gives. */
	@Test
	void severalLevelsAtOnceAreToldOnceWithTheLastOne() throws IOException {
		for (final boolean art : new boolean[] { true, false }) {
			assertEquals("player 4, unit 4", levels(told((world, hero) -> world.game.call("SetHeroXP", hero, 1000, art))));
			assertEquals("player 4, unit 4", levels(told((world, hero) -> world.game.call("AddHeroXP", hero, 1000, art))));
			assertEquals("player 4, unit 4", levels(told((world, hero) -> world.game.call("SetHeroLevel", hero, 4, art))));
			assertEquals("player 10, unit 10", levels(told((world, hero) -> world.game.call("AddHeroXP", hero, 9000, art))));
		}
		assertEquals("player 3, unit 3", levels(told((world, hero) -> world.take("xp04"))));
		assertEquals("player 4, unit 4", levels(told((world, hero) -> world.take("xp06"))));
		assertEquals("player 2, unit 2, player 3, unit 3", levels(told((world, hero) -> {
			for (int tome = 0; tome < 5; tome++) {
				world.take("xp05");
			}
		})));
		assertEquals("player 4, unit 4",
				levels(told((world, hero) -> hero.getHeroData().addXp(world.game.game, hero, 1000, true))));
		assertEquals("player 4, unit 4",
				levels(told((world, hero) -> hero.getHeroData().setXpQuiet(world.game.game, hero, 1000))));
	}

	@Test
	void aTomeIsPickedUpAndDroppedWithoutAnOrder() {
		take("xp01");
		assertEquals(23, this.hero.getHeroData().getStrength().getCurrent());
		assertEquals(List.of("PICKUP_ITEM", "DROP_ITEM"), this.scene.heard);
	}

	/** The dead of a unit of the hero's player, killed where the hero stands. */
	private CUnit corpse(final String type) {
		final CUnit unit = this.game.place(type, 0, 1100, 1000);
		this.game.playTo(6);
		unit.kill(this.game.game);
		this.game.playTo(100);
		this.scene.heard.clear();
		return unit;
	}

	@Test
	void theDeadStandUpAtTheTouchOfARuneAndTheHeroWalksOn() throws IOException {
		for (final String rune : new String[] { "xp02", "xp03" }) {
			final EventsOfAbilitiesTest world = new EventsOfAbilitiesTest();
			final CUnit dead = world.corpse("x001");
			final CUnit walking = world.hero;
			world.game.call("IssuePointOrderById", walking, OrderIds.move, 1800f, 1000f);
			world.take(rune);
			assertFalse(dead.isDead(), rune);
			assertEquals(OrderIds.move, walking.getCurrentOrder().getOrderId(), rune);
			assertFalse(world.scene.heard.toString().contains("SPELL"), rune);
		}
	}

	@Test
	void aRaisedUnitIsSummonedAndGivesItselfUndefend() throws IOException {
		for (final String rune : new String[] { "xp02", "xp03" }) {
			final EventsOfAbilitiesTest world = new EventsOfAbilitiesTest();
			world.corpse("x002");
			world.take(rune);
			assertEquals(List.of("SUMMON", "ISSUED_ORDER " + OrderIds.undefend, "PICKUP_ITEM", "DROP_ITEM"),
					world.scene.heard, rune);
		}
	}

	@Test
	void thePauseOfAUnitGivesItTheOrderOfAStunAndUndefend() {
		final CUnit unit = this.game.place("x002", 0, 1100, 1000);
		final CUnit other = this.game.place("x001", 0, 1200, 1000);
		this.game.playTo(6);
		this.scene.heard.clear();
		this.game.call("PauseUnit", unit, true);
		final List<String> pause = List.of("ISSUED_ORDER " + OrderIds.stunned, "ISSUED_ORDER " + OrderIds.undefend);
		assertEquals(pause, this.scene.heard);
		this.game.call("PauseUnit", unit, true);
		this.game.call("PauseUnit", unit, false);
		assertEquals(pause, this.scene.heard);
		this.scene.heard.clear();
		this.game.call("PauseUnit", other, true);
		assertEquals(pause.subList(0, 1), this.scene.heard);
	}

	@Test
	void aScriptThatSetsALevelHearsOfItOnceAndOnlyWhileTheHeroGainsExperience() {
		this.game.call("SuspendHeroXP", this.hero, true);
		this.game.call("SetHeroLevel", this.hero, 10, false);
		assertEquals(1, this.hero.getHeroData().getHeroLevel());
		assertEquals(0, this.hero.getHeroData().getXp());
		assertEquals(List.of(), this.scene.heard);
		this.game.call("SuspendHeroXP", this.hero, false);
		this.game.call("SetHeroLevel", this.hero, 10, false);
		assertEquals(10, this.hero.getHeroData().getHeroLevel());
		assertEquals(List.of("HERO_LEVEL"), this.scene.heard);
		this.game.call("SetHeroLevel", this.hero, 3, false);
		assertEquals(1, this.scene.heard.size());
	}
}
