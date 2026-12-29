package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a script hears and reads of orders, spells and items, as measured with the original game. */
class MeasuredEventsTest {
	private static final int ORDER = 38;
	private static final int POINT_ORDER = 39;
	private static final int TARGET_ORDER = 40;
	private static final int PICKUP = 49;

	private static final String HERO = BehaviorSpells.type("Xh02", "STR=22", "AGI=13", "INT=17", "Primary=STR",
			"Propernames=First", "nameCount=1", "abilList=AInv");

	static class Heard extends BehaviorSpells {
		private final String more;
		private final String moreUnits;
		ContinuedGame game;
		final List<Float> read = new ArrayList<>();
		CUnit reader;
		int readCode;

		Heard(final String moreUnits, final String more, final String... ids) {
			super(ids);
			this.more = more;
			this.moreUnits = moreUnits;
		}

		@Override
		String units() {
			return super.units() + this.moreUnits;
		}

		@Override
		String abilities() {
			return super.abilities() + "\n[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ this.more;
		}

		@Override
		String items() {
			final String all = "\nHP=75\nLevel=1\ndroppable=1\nusable=1\n";
			return "[xi0g]" + all + "abilList=xglp\npowerup=1\nclass=PowerUp\n[xi0p]" + all
					+ "abilList=AIhe\npowerup=1\nclass=PowerUp\n[xi0c]" + all
					+ "abilList=xpnt\nuses=1\nperishable=1\nclass=Charged\n";
		}

		@Override
		String script() {
			return String.join("\n", "native UnitAddItem takes unit u, item i returns boolean",
					"native UnitUseItem takes unit u, item i returns boolean",
					"native UnitUseItemPoint takes unit u, item i, real x, real y returns boolean",
					"native IssueImmediateOrderById takes unit u, integer o returns boolean",
					"native IssueTargetOrderById takes unit u, integer o, widget w returns boolean",
					"native GetUnitMoveSpeed takes unit u returns real",
					"native GetUnitAcquireRange takes unit u returns real",
					"native GetUnitDefaultAcquireRange takes unit u returns real",
					"native BlzGetUnitAbilityCooldownRemaining takes unit u, integer a returns real",
					"native ConvertUnitEvent takes integer i returns unitevent",
					"function Cooled takes nothing returns nothing",
					"call Say(\"cooldown \" + R2S(BlzGetUnitAbilityCooldownRemaining(GetTriggerUnit(), 'xpnt')))", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call HearAllUnits()", "call TriggerAddAction(t, function Cooled)",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(276), null)", "set t = null",
					"endfunction").replace("native ConvertUnitEvent takes integer i returns unitevent\n", "");
		}
	}

	private static List<Integer> events(final ContinuedGame game, final CUnit unit) {
		final List<Integer> events = new ArrayList<>();
		for (final String line : game.said) {
			final String[] words = line.split(" ");
			if (words[1].equals("event") && words[4].equals(String.valueOf(unit.getHandleId()))) {
				events.add(Integer.parseInt(words[2]));
			}
		}
		game.said.clear();
		return events;
	}

	private static ContinuedGame begun(final Heard story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		return game;
	}

	private static boolean flag(final Object value) {
		return ((BooleanJassValue) value).getValue();
	}

	private static double number(final Object value) {
		return ((RealJassValue) value).getValue();
	}

	private static String at(final String code, final String more) {
		return "[" + code + "]\ncode=" + code + "\nlevels=1\nRng1=600\nDur1=2\nHeroDur1=2\nArea1=200\nCool1=9\nBuffID1=B001\n"
				+ "targs1=ground,structure,enemy,organic,mechanical\nMissilespeed=900\nDataA1=1\nDataB1=100\nDataC1=600\n"
				+ "DataD1=100\nDataE1=1\n" + more + "\n";
	}

	@Test
	void theOrderOfASpellDoneAtOnceIsToldBeforeTheSpell() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "abilList=AEim"), at("AEim", ""), "AHds", "Absk");
		for (final String id : new String[] { "AHds", "Absk", "AEim" }) {
			final ContinuedGame game = begun(story);
			final CUnit unit = game.place(id.equals("AEim") ? "x0a1" : BehaviorSpells.caster(id), 0, 1000, 1000);
			game.playTo(4);
			events(game, unit);
			final int order = id.equals("AEim") ? OrderIds.immolation : id.equals("AHds") ? OrderIds.divineshield : OrderIds.berserk;
			assertTrue(flag(game.call("IssueImmediateOrderById", unit, order)), id);
			game.playTo(30);
			final List<Integer> heard = events(game, unit);
			heard.removeIf(event -> (event != ORDER) && !SpellStage.OF_A_CAST.contains(event));
			assertEquals(List.of(ORDER, SpellStage.CHANNEL, SpellStage.CAST, SpellStage.EFFECT, SpellStage.FINISH, SpellStage.ENDCAST), sorted(heard), id);
			assertEquals(ORDER, heard.get(0), id);
			game.close();
		}
	}

	private static List<Integer> sorted(final List<Integer> events) {
		final List<Integer> sorted = new ArrayList<>(events);
		sorted.sort(null);
		return sorted;
	}

	@Test
	void aPointSpellAtAUnitIsAPointOrderAndABreathATargetOrder() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "abilList=ANbf") + BehaviorSpells.type("x0a2", "abilList=AHbz")
				+ BehaviorSpells.type("x0a3", "abilList=ACbf"), at("ANbf", "") + at("AHbz", "") + at("ACbf", ""), "AOsh");
		final Object[][] spells = { { "x0a1", OrderIds.breathoffire, TARGET_ORDER }, { "x0a3", OrderIds.breathoffrost, TARGET_ORDER },
				{ "x0a2", OrderIds.blizzard, POINT_ORDER }, { BehaviorSpells.caster("AOsh"), OrderIds.shockwave, POINT_ORDER } };
		for (final Object[] spell : spells) {
			final ContinuedGame game = begun(story);
			final CUnit unit = game.place((String) spell[0], 0, 1000, 1000);
			final CUnit foe = game.place(BehaviorSpells.PLAIN, 1, 1300, 1000);
			game.playTo(4);
			events(game, unit);
			assertTrue(flag(game.call("IssueTargetOrderById", unit, spell[1], foe)), spell[0].toString());
			game.playTo(40);
			final List<Integer> heard = events(game, unit);
			assertTrue(heard.contains(SpellStage.EFFECT), spell[0].toString());
			heard.removeIf(event -> (event < ORDER) || (event > TARGET_ORDER));
			assertEquals(List.of(spell[2]), heard, spell[0].toString());
			game.close();
		}
	}

	@Test
	void anOrderThatNeedsATargetIsAcceptedWithoutOne() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "abilList=Ahar,Arep,Auns") + BehaviorSpells.type("x0a2", "abilList=Acar,Aloa,Aren"),
				at("Ahar", "") + at("Aren", "") + at("Auns", "") + at("Acar", "") + at("Aloa", "") + at("Arep", ""), "AHds");
		final ContinuedGame game = begun(story);
		final CUnit worker = game.place("x0a1", 0, 1000, 1000);
		final CUnit ship = game.place("x0a2", 0, 1300, 1000);
		game.playTo(4);
		events(game, worker);
		for (final int order : new int[] { OrderIds.harvest, OrderIds.repair, OrderIds.unsummon }) {
			assertTrue(flag(game.call("IssueImmediateOrderById", worker, order)), "" + order);
			assertEquals(false, flag(game.call("IssueImmediateOrderById", game.place(BehaviorSpells.PLAIN, 0, 1000, 1400), order)));
		}
		assertTrue(flag(game.call("IssueImmediateOrderById", ship, OrderIds.load)));
		game.playTo(8);
		assertEquals(worker.getStopBehavior(), worker.getCurrentBehavior());
		assertEquals(List.of(), events(game, worker));
		game.close();
	}

	@Test
	void theCooldownOfAnItemThatIsUsedUpIsStillReadAtTheEndOfTheSpell() throws IOException {
		for (final String code : new String[] { "AOsh", "AEbl", "AIha", "AIda" }) {
			final Heard story = new Heard(HERO, at(code, "").replace("DataA1=1", "DataA1=900").replace("[" + code + "]", "[xpnt]"), "AOsh");
			final ContinuedGame game = begun(story);
			final CUnit hero = game.place("Xh02", 0, 1000, 1000);
			hero.setLife(game.game, 50);
			game.playTo(4);
			final CItem item = game.game.createItem(War3ID.fromString("xi0c"), 1000, 1000);
			assertTrue(flag(game.call("UnitAddItem", hero, item)));
			if (code.startsWith("AI")) {
				game.call("UnitUseItem", hero, item);
			}
			else {
				game.call("UnitUseItemPoint", hero, item, 1300f, 1000f);
			}
			game.playTo(60);
			assertEquals(-1, hero.getInventoryData().getSlot(item), code);
			final List<String> cooldowns = new ArrayList<>(game.said);
			cooldowns.removeIf(line -> !line.contains("cooldown"));
			assertEquals(1, cooldowns.size(), code + game.said);
			assertTrue(Float.parseFloat(cooldowns.get(0).split(" ")[2]) > 8, code + cooldowns);
			assertEquals(0, number(game.call("BlzGetUnitAbilityCooldownRemaining", hero, War3ID.fromString("xpnt").getValue())));
			game.close();
		}
	}

	@Test
	void aUnitThatCannotMoveHasNoSpeed() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "spd=0"), "", "AHds");
		final ContinuedGame game = begun(story);
		final CUnit burrowed = game.place("x0a1", 0, 1000, 1000);
		final CUnit unit = game.place(BehaviorSpells.PLAIN, 0, 1300, 1000);
		assertEquals(0, number(game.call("GetUnitMoveSpeed", burrowed)));
		assertEquals(270, number(game.call("GetUnitMoveSpeed", unit)));
		unit.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1));
		assertEquals(0, number(game.call("GetUnitMoveSpeed", unit)));
		game.playTo(40);
		assertEquals(270, number(game.call("GetUnitMoveSpeed", unit)));
		game.close();
	}

	@Test
	void aBuildingGivenASpeedByScriptStillReadsNone() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "isbldg=1", "spd=0"), "", "AHds");
		final ContinuedGame game = begun(story);
		final CUnit farm = game.place("x0a1", 0, 1000, 1000);
		farm.setSpeed(200);
		assertEquals(0, number(game.call("GetUnitMoveSpeed", farm)));
		game.close();
	}

	@Test
	void aUnitATornadoSpinsKeepsItsSpeed() throws IOException {
		final ContinuedGame game = begun(new Heard(BehaviorSpells.type("x0a1", "spd=0"), "", "AHds"));
		final CUnit unit = game.place(BehaviorSpells.PLAIN, 0, 1300, 1000);
		unit.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("Btsp"), 1));
		assertEquals(270, number(game.call("GetUnitMoveSpeed", unit)));
		game.close();
	}

	@Test
	void aUnitWithoutAWeaponHasTheAcquireRangeOfItsData() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "weapsOn=0", "acquire=450"), "", "AHds");
		final ContinuedGame game = begun(story);
		final CUnit unit = game.place("x0a1", 0, 1000, 1000);
		assertEquals(450, number(game.call("GetUnitAcquireRange", unit)));
		assertEquals(450, number(game.call("GetUnitDefaultAcquireRange", unit)));
		game.close();
	}

	@Test
	void aGlyphIsNotToldAsPickedUp() throws IOException {
		final Heard story = new Heard(HERO, "[xglp]\ncode=AIgl\nlevels=1\nUnitID1=Rx01\nDataA1=1\n[AIhe]\ncode=AIhe\nlevels=1\nDataA1=5\n", "AHds");
		final ContinuedGame game = begun(story);
		final CUnit hero = game.place("Xh02", 0, 1000, 1000);
		game.playTo(4);
		for (final String type : new String[] { "xi0g", "xi0p" }) {
			hero.setLife(game.game, 50);
			final CItem item = game.game.createItem(War3ID.fromString(type), 1000, 1000);
			events(game, hero);
			assertTrue(flag(game.call("UnitAddItem", hero, item)));
			assertTrue(item.isDead());
			assertEquals(type.equals("xi0p"), events(game, hero).contains(PICKUP), type);
		}
		assertEquals(1, game.game.getPlayer(0).getTechtreeUnlocked(War3ID.fromString("Rx01")));
		game.close();
	}

	@Test
	void anAutocastThatIsOnFromTheStartIsToldAsAnOrder() throws IOException {
		final Heard story = new Heard(BehaviorSpells.type("x0a1", "abilList=Ablo,Aslo", "auto=Ablo")
				+ BehaviorSpells.type("x0a2", "abilList=Aweb", "auto=Aweb") + BehaviorSpells.type("x0a3", "abilList=Ablo"),
				at("Aweb", ""), "Ablo", "Aslo");
		final ContinuedGame game = begun(story);
		events(game, game.place(BehaviorSpells.PLAIN, 0, 1000, 1200));
		assertEquals(List.of(ORDER), events(game, game.place("x0a1", 0, 1000, 1000)));
		assertEquals(List.of(ORDER), events(game, game.place("x0a2", 0, 1100, 1000)));
		assertEquals(List.of(), events(game, game.place("x0a3", 0, 1200, 1000)));
		assertEquals(List.of(), events(game, game.game.createUnit(War3ID.fromString("x0a1"), 0, 1300, 1000, 270, true)));
		game.close();
	}

	@Test
	void anAuraWorksOnItsOwnerFromTheFirstMoment() throws IOException {
		final Heard story = new Heard("", "", "AHad", "AOae", "AEah");
		final ContinuedGame game = begun(story);
		for (final String aura : new String[] { "AHad", "AOae", "AEah" }) {
			final CUnit friend = game.place(BehaviorSpells.PLAIN, 0, 1100, 1000);
			final CUnit owner = game.place(BehaviorSpells.caster(aura), 0, 1000, 1000);
			assertTrue(hasBuff(owner), aura);
			assertEquals(false, hasBuff(friend), aura);
			game.playTo(game.game.getGameTurnTick() + 11);
			assertEquals(false, hasBuff(friend), aura);
			game.playTo(game.game.getGameTurnTick() + 2);
			assertTrue(hasBuff(friend), aura);
			owner.kill(game.game);
			assertEquals(false, hasBuff(owner), aura);
			game.playTo(game.game.getGameTurnTick() + 100);
			assertEquals(false, hasBuff(friend), aura);
		}
		game.close();
	}

	@Test
	void aUnitTakenByASpellIsToldAsStopped() throws IOException {
		final Object[][] spells = { { "ANch", OrderIds.charm }, { "Apos", OrderIds.possession }, { "Adev", OrderIds.devour } };
		for (final Object[] spell : spells) {
			final String code = (String) spell[0];
			final Heard story = new Heard(
					BehaviorSpells.type("x0a1", "abilList=" + code + (code.equals("Adev") ? ",Advc" : "")),
					at(code, "DataA1=9") + "[Advc]\ncode=Advc\nlevels=1\nDataA1=1\n", "AHds");
			final ContinuedGame game = begun(story);
			final CUnit caster = game.place("x0a1", 0, 1000, 1000);
			final CUnit foe = game.place(BehaviorSpells.PLAIN, 1, 1100, 1000);
			game.playTo(4);
			events(game, foe);
			assertTrue(flag(game.call("IssueTargetOrderById", caster, spell[1], foe)), code);
			game.playTo(200);
			assertTrue(foe.isHidden() || (foe.getPlayerIndex() == 0), code);
			final List<String> orders = new ArrayList<>(game.said);
			orders.removeIf(line -> !line.contains("event " + ORDER + " ") || !line.contains(" " + foe.getHandleId()));
			assertEquals(1, orders.size(), code + orders);
			assertTrue(orders.get(0).contains("" + OrderIds.stop), code + orders);
			game.close();
		}
	}

	@Test
	void aCorpseThatASpellUsesUpIsSeenUntilItIsGone() throws IOException {
		for (final Object[] spell : new Object[][] { { "Acan", OrderIds.cannibalize }, { "AUcb", OrderIds.carrionscarabsinstant } }) {
			final CUnit[] corpse = new CUnit[1];
			final List<String> seen = new ArrayList<>();
			final Heard story = new Heard("", "", spell[0].toString()) {
				@Override
				String abilities() {
					return super.abilities().replace("alive,", "dead,");
				}

				@Override
				void whileSaid(final String what, final ContinuedGame game) {
					if ((corpse[0] != null) && what.startsWith("event ") && SpellStage.OF_A_CAST.contains(Integer.parseInt(what.split(" ")[1]))) {
						seen.add(what.substring(6, 9) + (corpse[0].isHidden() && !corpse[0].isRemovedFromGame() ? " hidden" : ""));
					}
				}
			};
			final ContinuedGame game = begun(story);
			final CUnit caster = game.place(BehaviorSpells.caster(spell[0].toString()), 0, 1000, 1000);
			corpse[0] = game.place(BehaviorSpells.PLAIN, 0, 1100, 1000);
			corpse[0].kill(game.game);
			caster.setLife(game.game, 100);
			game.playTo(150);
			assertTrue(caster.order(game.game, (Integer) spell[1], null), spell[0].toString());
			game.playTo(400);
			assertEquals(SpellStage.OF_A_CAST.stream().map(String::valueOf).collect(Collectors.toList()), seen, spell[0].toString());
			assertTrue(corpse[0].isRemovedFromGame(), spell[0].toString());
			game.close();
		}
	}

	@Test
	void aWaveMarksThoseItHitsForAMoment() throws IOException {
		final Object[][] spells = { { "ANbf", OrderIds.breathoffire }, { "ACbf", OrderIds.breathoffrost }, { "AOsh", OrderIds.shockwave },
				{ "AUcs", OrderIds.carrionswarm }, { "AOws", OrderIds.stomp } };
		for (final Object[] spell : spells) {
			final String code = (String) spell[0];
			for (final boolean named : new boolean[] { true, false }) {
				final Heard story = new Heard(BehaviorSpells.type("x0a1", "abilList=" + code, "castpt=0"),
						at(code, "").replace("DataA1=1", "DataA1=30").replace(named ? " " : "BuffID1=B001\n", ""), "AOsh", "AUcs", "AOws") {
					@Override
					String abilities() {
						// Only the text of this test for the spell.
						final String all = super.abilities();
						final int first = all.indexOf("[" + code + "]");
						final int own = all.lastIndexOf("[" + code + "]");
						return first == own ? all : all.substring(0, first) + all.substring(all.indexOf("\n[", first) + 1);
					}
				};
				final ContinuedGame game = begun(story);
				final CUnit caster = game.place("x0a1", 0, 1000, 1000);
				final CUnit foe = game.place(BehaviorSpells.PLAIN, 1, 1150, 1000);
				final CUnit beside = game.place(BehaviorSpells.PLAIN, 1, 1000, 2500);
				game.playTo(4);
				final float life = foe.getLife();
				assertTrue(caster.order(game.game, (Integer) spell[1], code.equals("AOws") ? null : new AbilityPointTarget(1300, 1000)), code);
				boolean marked = false;
				for (int step = 5; step < 60; step++) {
					game.playTo(step);
					marked |= foe.getAbilityByRawcode(War3ID.fromString("B001")) != null;
				}
				assertTrue(foe.getLife() < life, code);
				assertEquals(named, marked, code);
				assertEquals(false, hasBuff(beside), code);
				game.playTo(100);
				assertEquals(null, foe.getAbilityByRawcode(War3ID.fromString("B001")), code);
				game.close();
			}
		}
	}

	/** Says how much each damaged event of the second player's units tells, and answers one of none with damage. */
	private static ContinuedGame hurting(final String moreUnits, final String more, final String... ids) throws IOException {
		return begun(new Heard(moreUnits, more, ids) {
			@Override
			String script() {
				return String.join("\n", "native GetEventDamage takes nothing returns real",
						"native GetEventDamageSource takes nothing returns unit",
						"native ConvertAttackType takes integer i returns attacktype",
						"native ConvertDamageType takes integer i returns damagetype",
						"native ConvertWeaponType takes integer i returns weapontype",
						"native UnitDamageTarget takes unit u, widget t, real r, boolean a, boolean b, attacktype c, damagetype d, weapontype w returns boolean",
						"function Hurt takes nothing returns nothing",
						"call Say(\"hurt \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + R2S(GetEventDamage()))",
						"if GetEventDamage() == 0.0 then",
						"call UnitDamageTarget(GetEventDamageSource(), GetTriggerUnit(), 7.0, true, false, ConvertAttackType(6), ConvertDamageType(26), ConvertWeaponType(0))",
						"endif", "endfunction", "function main takes nothing returns nothing",
						"local trigger t = CreateTrigger()", "call TriggerAddAction(t, function Hurt)",
						"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(308), null)", "set t = null",
						"endfunction");
			}
		});
	}

	private static String hurts(final ContinuedGame game, final CUnit unit) {
		final StringBuilder hurts = new StringBuilder();
		for (final String line : game.said) {
			final String[] words = line.split(" ");
			if (words[1].equals("hurt") && words[2].equals(String.valueOf(unit.getHandleId()))) {
				hurts.append(words[3]).append(' ');
			}
		}
		game.said.clear();
		return hurts.toString().trim();
	}

	@Test
	void aSpellThatOnlyPutsABuffOnThoseItReachesTellsOfADamageOfNone() throws IOException {
		final Object[][] spells = { { "ANsi", OrderIds.silence }, { "ANht", OrderIds.howlofterror },
				{ "AUim", OrderIds.impale }, { "AOeq", OrderIds.earthquake }, { "Aclf", OrderIds.cloudoffog },
				{ "ANdh", OrderIds.drunkenhaze } };
		for (final Object[] spell : spells) {
			final String code = (String) spell[0];
			final ContinuedGame game = hurting(BehaviorSpells.type("x0a1", "abilList=x" + code.substring(1), "castpt=0", "weapsOn=0"),
					at(code, "Area1=400").replace("[" + code, "[x" + code.substring(1)), "ANsi", "ANht", "AUim", "AOeq");
			final CUnit caster = game.place("x0a1", 0, 1000, 1000);
			final CUnit foe = game.place(BehaviorSpells.PLAIN, 1, 1150, 1000);
			final CUnit beside = game.place(BehaviorSpells.PLAIN, 1, 1220, 1040);
			final CUnit friend = game.place(BehaviorSpells.PLAIN, 0, 1150, 920);
			game.playTo(4);
			game.said.clear();
			assertTrue(caster.order(game.game, (Integer) spell[1], code.equals("ANht") ? null
					: code.equals("ANdh") ? foe : new AbilityPointTarget(1200, 1010)), code);
			for (int step = 5; (step < 60) && !hasBuff(beside); step++) {
				game.playTo(step);
			}
			assertTrue(hasBuff(beside), code);
			assertEquals("0.000 7.000", hurts(game, beside), code);
			assertEquals(false, friend.isDead(), code);
			game.close();
		}
	}

	@Test
	void aBlowThatSlowsOrPoisonsTellsOfASecondDamageOfNone() throws IOException {
		final List<String> slowing = List.of("Aven", "Aspo", "Afra", "AIob", "AIpb", "AHca", "AEpa");
		final List<String> all = new ArrayList<>(slowing);
		all.addAll(List.of("Acor", "AIcb", "AIfb"));
		for (final String code : all) {
			final ContinuedGame game = hurting(BehaviorSpells.type("x0a1", "abilList=Apo2,x" + code.substring(1)),
					at("Apo2", "").replace("code=Apo2", "code=Aspo") + at(code, "DataD1=0").replace("[" + code, "[x" + code.substring(1)), "Aven", "Aspo", "Afra", "AIDB", "AIob", "AIpb",
					"AHfa", "AHca", "AEpa", "Acor", "AIcb", "AIfb");
			final CUnit attacker = game.place("x0a1", 0, 1000, 1000);
			final CUnit foe = game.place(BehaviorSpells.PLAIN, 1, 1100, 1000);
			game.playTo(4);
			game.said.clear();
			if (code.equals("AHca") || code.equals("AEpa")) {
				assertTrue(attacker.order(game.game, code.equals("AHca") ? OrderIds.coldarrows : OrderIds.poisonarrows, null), code);
			}
			assertTrue(attacker.order(game.game, OrderIds.attack, foe), code);
			String hurts = "";
			for (int step = 5; (step < 60) && hurts.isEmpty(); step++) {
				game.playTo(step);
				hurts = hurts(game, foe);
			}
			final String[] told = hurts.split(" ");
			final boolean slows = slowing.contains(code);
			assertEquals(slows ? 3 : 1, told.length, code + " " + hurts);
			assertTrue(Double.parseDouble(told[0]) > 7, code);
			if (slows) {
				assertEquals("0.000 7.000", told[1] + " " + told[2], code);
				assertTrue(hasBuff(foe), code);
			}
			game.close();
		}
	}

	private static boolean hasBuff(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				return true;
			}
		}
		return false;
	}
}
