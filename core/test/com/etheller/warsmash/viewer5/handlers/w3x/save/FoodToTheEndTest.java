package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The food a player uses and has is after every step what a new count of its units and queues gives. */
class FoodToTheEndTest {
	private static final int PASSIVE = 15;
	private static final String[] FORMS = { "Amil", "Abrf", "Arav", "Aave", "Acha" };
	private static final String[] ON = { "militia", "bearform", "ravenform", "avengerform", null };
	private static final String[] OFF = { "militiaoff", "unbearform", "unravenform", "unavengerform", null };

	/** A town that trains, hires, revives, summons and raises while its farms come and go. */
	private static class Town extends ContinuedGame.Story {
		CUnit changing;

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER.replace("type=mechanical", "type=_")
					+ "\nacquire=0\nmanaN=2000\nmana0=2000\nraise=1\n";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\ntype=mechanical\npathTex=own4\nHP=1500\nrace=human\ndeath=2\n";
			final StringBuilder forms = new StringBuilder();
			for (int i = 0; i < FORMS.length; i++) {
				forms.append("[x01" + i + "]" + unit + "fused=2\nfmade=1\nabilList=" + FORMS[i] + "\n[x02" + i + "]" + unit
						+ "fused=5\nfmade=4\nabilList=" + FORMS[i] + "\n");
			}
			return forms + "[x001]" + unit + "fused=3\nbldtm=1\nstockMax=3\nstockRegen=1\n[x002]" + unit
					+ "fused=4\n[x006]" + unit + "fused=3\nabilList=AHwe,Arai\n[Xh01]" + unit
					+ "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nfused=5\nbldtm=2\n[x0h1]" + building
					+ "fmade=30\nabilList=Amic\n[x0b1]" + building + "Trains=x001\n[x0b4]" + building
					+ "Revive=1\n[x0s1]" + building + "abilList=Aneu\nSellunits=x001\n";
		}

		@Override
		String misc() {
			return "HeroReviveLifeFactor=1\nReviveBaseFactor=0.4\nReviveTimeFactor=1\nReviveMaxTimeFactor=2\n"
					+ "HeroMaxReviveTime=120\nReviveMaxFactor=4\nFoodCeiling=100\n";
		}

		@Override
		String abilities() {
			final StringBuilder forms = new StringBuilder();
			for (int i = 0; i < FORMS.length; i++) {
				forms.append("[" + FORMS[i] + "]\ncode=" + FORMS[i] + "\nlevels=1\nDur1=1.5\nHeroDur1=1.5\nArea1=2000\n"
						+ "Rng1=2000\nCost1=10\nCast1=0.1\nUnitID1=x02" + i + "\nDataA1=x01" + i + "\nDataB1="
						+ (FORMS[i].equals("Amil") ? "x02" + i : "0") + "\ntargs1=ground,friend,self,player,structure\n"
						+ "BuffID1=Bx01\n");
			}
			final String cast = "\nlevels=1\nRng1=900\nDur1=2\nHeroDur1=2\nArea1=900\nCost1=10\nCool1=1\nCast1=0.1\n"
					+ "BuffID1=Bx01,Bx02\nEfctID1=Xx01\ntargs1=ground,friend,self,player,dead,organic\nUnitID1=x002\n"
					+ "DataA1=2\nDataB1=0\nDataC1=x002\nDataD1=x002\n";
			return forms + "[AHwe]\ncode=AHwe" + cast + "[Arai]\ncode=Arai" + cast
					+ "[Amic]\ncode=Amic\nlevels=1\nArea1=2000\nRng1=2000\ntargs1=ground,friend,self,player\n"
					+ "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=900\nDataB1=4\nDataC1=1\nDataD1=1\n";
		}

		CUnit put(final ContinuedGame game, final String type, final float x, final float y) {
			final CUnit unit = game.place(type, 0, x, y);
			final CPlayer player = game.game.getPlayer(0);
			player.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			player.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			return unit;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(9000);
				game.game.getPlayer(0).setLumber(9000);
				put(game, "x0h1", 1000, 1000);
				put(game, "x0h1", 1000, 1300);
				put(game, "x0b1", 1500, 1000);
				put(game, "x0b4", 1900, 1000);
				game.place("x0s1", PASSIVE, 1500, 1800);
				put(game, "Xh01", 1700, 1400);
				put(game, "x006", 1500, 1500);
				put(game, "x001", 1600, 1500);
			}
		}

		static void order(final ContinuedGame game, final CUnit unit, final String order) {
			if ((order != null) && !unit.isDead() && !unit.isRemovalPending() && !unit.isRemovedFromGame()) {
				unit.order(game.game, OrderIdUtils.getOrderId(order), null);
			}
		}
	}

	private static final class Life extends Town {
		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 2) {
				game.unit("Xh01", 0, 0).kill(game.game);
				game.unit("x001", 0, 0).kill(game.game);
				put(game, "x010", 1300, 1200);
				put(game, "x011", 1300, 1300);
			}
			if ((step >= 10) && ((step % 9) == 0) && (step < 180)) {
				game.unit("x0b1", 0, 0).queueTrainingUnit(game.game, War3ID.fromString("x001"));
			}
			if (step == 47) {
				// One farm falls in the step in which another stands.
				game.unit("x0h1", 0, 0).kill(game.game);
				put(game, "x0h1", 700, 1700);
			}
			if (step == 61) {
				game.game.removeUnit(game.unit("x0h1", 0, 0));
			}
			if ((step == 50) || (step == 90)) {
				game.command(0, orders -> orders.issueImmediateOrder(game.unit("x0s1", PASSIVE, 0).getHandleId(),
						game.unit("x0s1", PASSIVE, 0).getFirstAbilityOfType(CAbilitySellUnits.class).getHandleId(),
						War3ID.fromString("x001").getValue(), false));
			}
			if (step == 55) {
				order(game, game.unit("x006", 0, 0), "waterelemental");
			}
			if (step == 75) {
				order(game, game.unit("x006", 0, 0), "raisedead");
			}
			if ((step == 80) || (step == 140)) {
				order(game, game.unit(step == 80 ? "x010" : "x011", 0, 0), step == 80 ? "militia" : "bearform");
			}
			if (step == 100) {
				game.unit("x0b4", 0, 0).queueRevivingHero(game.game, game.unit("Xh01", 0, 0));
			}
			if (step == 110) {
				game.unit("x001", 0, 0).changeOwner(game.game, 1, true);
			}
			if (step == 150) {
				game.unit("x001", 1, 0).changeOwner(game.game, 0, true);
			}
			if (step == 180) {
				game.unit("x0b1", 0, 0).kill(game.game);
			}
		}
	}

	private static String count(final ContinuedGame game) {
		final StringBuilder wrong = new StringBuilder();
		for (int player = 0; player < 2; player++) {
			int used = 0;
			int made = 0;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getPlayerIndex() != player) {
					continue;
				}
				if (!unit.isDead() && !unit.isIllusion() && !unit.getClassifications().contains(CUnitClassification.SUMMONED)) {
					// What one that is to be removed uses and makes counts until it is gone.
					used += unit.isRemovalPending() ? unit.getFoodUsed() : unit.getUnitType().getFoodUsed();
					made += unit.isRemovalPending() ? unit.getFoodMade() : unit.getUnitType().getFoodMade();
				}
				final Object production = TestObjects.get(unit, "production");
				if ((Boolean) TestObjects.get(production, "queuedUnitFoodPaid")) {
					final War3ID front = ((War3ID[]) TestObjects.get(production, "buildQueue"))[0];
					final QueueItemType kind = ((QueueItemType[]) TestObjects.get(production, "buildQueueTypes"))[0];
					if (kind == QueueItemType.UNIT) {
						used += game.game.getUnitData().getUnitType(front).getFoodUsed();
					}
					else if (kind == QueueItemType.HERO_REVIVE) {
						used += game.game.getUnit(front.getValue()).getUnitType().getFoodUsed();
					}
				}
			}
			final CPlayer counted = game.game.getPlayer(player);
			if ((used != counted.getFoodUsed()) || (made != counted.getFoodCap())) {
				wrong.append("player " + player + " has " + counted.getFoodUsed() + "/" + counted.getFoodCap() + ", its units "
						+ used + "/" + made + "; ");
			}
		}
		return wrong.toString();
	}

	@Test
	void theFoodOfATownIsThatOfItsUnitsAfterEveryStep() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Life());
		for (int step = 3; step <= 260; step++) {
			game.playTo(step);
			assertEquals("", count(game), "step " + step);
			if (step == 95) {
				assertEquals("x020", game.unit("x020", 0, 0).getTypeId().toString());
				assertTrue(game.unit("x002", 0, 0) != null);
			}
			if (step == 170) {
				assertTrue(!game.unit("Xh01", 0, 0).isDead());
			}
		}
		game.close();
	}

	/** Types that take no time are ready with their first step, but not before there is food for them. */
	@Test
	void whatIsReadyAtOnceWaitsForItsFoodToo() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Town() {
			@Override
			String units() {
				return super.units() + "[x007]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nfused=3\nbldtm=0\n";
			}

			@Override
			String misc() {
				return super.misc().replace("ReviveTimeFactor=1", "ReviveTimeFactor=0");
			}

			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == 2) {
					game.unit("Xh01", 0, 0).kill(game.game);
					game.unit("x0h1", 0, 0).kill(game.game);
					game.unit("x0h1", 0, 1).kill(game.game);
				}
				if (step == 5) {
					game.unit("x0b1", 0, 0).queueTrainingUnit(game.game, War3ID.fromString("x007"));
					game.unit("x0b4", 0, 0).queueRevivingHero(game.game, game.unit("Xh01", 0, 0));
				}
				if (step == 30) {
					put(game, "x0h1", 700, 1700);
				}
			}
		});
		for (int step = 6; step <= 40; step++) {
			game.playTo(step);
			assertEquals("", count(game), "step " + step);
			assertEquals(step <= 30, game.unit("Xh01", 0, 0).isDead(), "step " + step);
		}
		assertEquals("x007", game.unit("x007", 0, 0).getTypeId().toString());
		game.close();
	}

	/** Whatever a trigger does at any event while a unit changes its form and back, and at some moments between. */
	@Test
	void aUnitThatChangesFormUsesTheFoodOfTheFormItIsIn() throws IOException {
		final BiConsumer<ContinuedGame, CUnit> kill = (game, unit) -> unit.kill(game.game);
		final BiConsumer<ContinuedGame, CUnit> remove = (game, unit) -> game.game.removeUnit(unit);
		final BiConsumer<ContinuedGame, CUnit> give = (game, unit) -> unit.changeOwner(game.game, 1, true);
		for (int form = 0; form < FORMS.length; form++) {
			boolean changed = false;
			for (final BiConsumer<ContinuedGame, CUnit> act : List.of(kill, remove, give)) {
				for (int moment = 0; moment < 14; moment++) {
					changed |= playForm(form, act, moment);
				}
			}
			assertTrue(changed, FORMS[form]);
		}
	}

	private static boolean playForm(final int form, final BiConsumer<ContinuedGame, CUnit> act, final int moment)
			throws IOException {
		// The first moments are the events of the unit, the others steps.
		final int event = moment < 8 ? moment + 1 : 0;
		final int at = moment < 8 ? 0 : 6 + ((moment - 8) * 7);
		final Town town = new Town() {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == 4) {
					this.changing = put(game, "x01" + form, 1300, 1200);
				}
				if ((step == 5) || (step == 40)) {
					order(game, this.changing, step == 5 ? ON[form] : OFF[form]);
				}
				if ((step > 4) && (step == at)) {
					act.accept(game, this.changing);
				}
			}
		};
		final ContinuedGame game = new ContinuedGame(town);
		TestObjects.set(game, "said", new ArrayList<String>() {
			private int events;

			@Override
			public boolean add(final String line) {
				super.add(line);
				if ((town.changing != null) && (++this.events == event)) {
					act.accept(game, town.changing);
				}
				return true;
			}
		});
		boolean changed = false;
		for (int step = 5; step <= 80; step++) {
			game.playTo(step);
			assertEquals("", count(game), FORMS[form] + " moment " + moment + " step " + step);
			changed |= town.changing.getTypeId().toString().equals("x02" + form);
		}
		game.close();
		return changed;
	}

	@Test
	void theFoodStaysAcrossASave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Life(), 5, 200, 3, 220));
	}
}
