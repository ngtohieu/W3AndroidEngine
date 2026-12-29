package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Towns of two players that train, research, upgrade, revive, buy, rally, root and mine at random while a script, between
 * the steps and in the middle of any event, kills, removes, gives away, pauses, hides, stuns and damages whatever there is.
 */
class TownsByChanceTest {
	private static final int PASSIVE = 15;
	private static final int FIRST = 8;
	private static final int LAST = 300;
	private static final int END = 360;

	private enum Kind {
		BUILDING, UNIT, SHOP, HERO, WORKED_MINE
	}

	private static final class Town extends ContinuedGame.Story {
		private static final String[] COUNTED = { "x001", "x002", "x003", "x005", "x006", "x007", "x0h1", "x0b2", "x0b4", "x0b5",
				"x0r1", "x0m2", "x0m3" };
		private static final String[] IN_WORK = { "x001", "x002", "x003", "x005", "x006", "x007", "x0b2", "x0m3", "Rx01", "Rx02",
				"Xh01", "Xh02" };

		private final int seed;
		private ContinuedGame story;
		private int step;
		private int eventOfStep;
		private int depth;

		private Town(final int seed) {
			this.seed = seed;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\nlumbercost=10\nstockMax=2\nstockRegen=2\nstockStart=0\nbldtm=1\n";
			final String worker = unit + "fused=1\ntype=peon\ncargoSize=1\nabilList=";
			final String hero = unit + "STR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1.5\nINTplus=1.7\nPrimary=STR\nmanaN=100"
					+ "\nPropernames=First\nnameCount=1\nabilList=AInv\nfused=5\nstockMax=1\n";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\ntype=mechanical\npathTex=own4\nHP=1500\nrace=human\ndeath=2\nregenType=always\nregenHP=0.5\n";
			return "[x001]" + unit + "[x002]" + unit + "fused=3\nRequires=x0b5\n[x003]" + worker + "Aaha\n[x005]" + worker
					+ "Awha\n[x006]" + unit + "bldtm=0\nmovetp=fly\nfused=3\n[x007]" + unit + "movetp=float\nfused=1\n[x0t1]"
					+ unit + "abilList=Sch3\n[Xh01]" + hero + "[Xh02]" + hero + "[Xh05]" + hero + "[x0h1]" + building
					+ "fmade=40\nTrains=x003,x005\n[x0b1]" + building
					+ "Trains=x001,x002,x006,x0t1,x007\nResearches=Rx01,Rx02\nUpgrade=x0b2\n[x0b2]" + building
					+ "Trains=x001,x002\nResearches=Rx01,Rx02\ngoldcost=50\nlumbercost=20\nbldtm=2\n[x0b4]" + building
					+ "Trains=Xh01,Xh02\nRevive=1\n[x0b5]" + building + "fmade=4\nfused=1\n[x0r1]" + building
					+ "type=ancient\nTrains=x001,x005\nabilList=Aro9,Aent\nmovetp=foot\nspd=100\nturnRate=0.5\n[x0m1]" + building
					+ "abilList=Agld\n[x0m2]" + building + "abilList=Abgm\n[x0m3]" + building
					+ "fused=1\nfmade=2\nbldtm=1\nabilList=Aegm,Aenc\n[x0s1]" + building
					+ "abilList=Aneu,Apit\nSellitems=xs01,xs02,xs03\nSellunits=x001,x006\n[x0s2]" + building
					+ "abilList=Aneu,Asud,Aawa\nSellunits=Xh05,Xh02,x002\n[x0s3]" + building + "abilList=Aneu,Asud,Asid\n";
		}

		@Override
		String items() {
			final String item = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\nstockMax=3\nstockRegen=2\nabilList=AIde\n";
			return "[xs01]" + item + "goldcost=100\nlumbercost=5\nclass=Permanent\n[xs02]" + item
					+ "goldcost=50\nusable=1\nuses=1\nstackMax=3\nperishable=1\nstockStart=1\n[xs03]" + item
					+ "goldcost=70\nusable=1\npowerup=1\nuses=1\nperishable=1\n[xs09]" + item + "goldcost=10\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=300\ntargType=tree\npathTex=own4";
		}

		@Override
		String upgrades() {
			final String upgrade = "\nclass=melee\nmaxlevel=3\ngoldbase=50\ngoldmod=70\nlumberbase=10\nlumbermod=30\ntimebase=2"
					+ "\nrace=human\neffect1=ratx\nbase1=2\nmod1=2\n";
			return "[Rx01]" + upgrade + "[Rx02]" + upgrade;
		}

		@Override
		String misc() {
			// The heroes of every second town are back with the first step of their revival.
			return "HeroReviveLifeFactor=1\nReviveBaseFactor=0.4\nReviveTimeFactor=" + (this.seed % 2)
					+ "\nReviveMaxTimeFactor=2\nHeroMaxReviveTime=120\nReviveMaxFactor=4\nFoodCeiling=100\n";
		}

		@Override
		String abilities() {
			final String targets = "targs1=ground,air,structure,friend,player,neutral,organic,tree,vuln,invu\n";
			return String.join("\n", "[Aneu]", "code=Aneu", "levels=1", "DataA1=900", "DataB1=4", "DataC1=1", "DataD1=1",
					"[Apit]", "code=Apit", "levels=1", "[Asud]", "code=Asud", "levels=1", "[Asid]", "code=Asid", "levels=1",
					"[Aawa]", "code=Aawa", "levels=1", "Rng1=3000", "targs1=ground,friend,self,player,dead,hero", "[AInv]",
					"code=AInv", "levels=1", "DataA1=6", "DataB1=0", "DataC1=1", "DataD1=1", "DataE1=1", "[AIde]",
					"code=AIde", "levels=1", "DataA1=4", "[Agld]", "code=Agld", "levels=1", "DataA1=300", "DataB1=0.6",
					"DataC1=1", "[Aaha]", "code=Aaha", "levels=1", "Rng1=250", "Dur1=0.5", targets + "[Abgm]", "code=Abgm",
					"levels=1", "DataA1=10", "DataB1=0.7", "DataC1=5", "DataD1=200", targets + "[Awha]", "code=Awha",
					"levels=1", "DataA1=5", "Dur1=0.9", "Rng1=600", targets + "[Aegm]", "code=Aegm", "levels=1", "DataA1=10",
					"DataB1=0.4", targets + "[Aenc]", "code=Aenc", "levels=1", "DataA1=5", "Rng1=300", "Dur1=0.5",
					targets + "[Aent]", "code=Aent", "levels=1", "Rng1=1200", "UnitID1=x0m3",
					"targs1=ground,structure,neutral", "[Aro9]", "code=Aroo", "levels=1", "DataA1=1", "DataB1=2", "DataC1=1",
					"DataD1=1", "Dur1=0.6", "HeroDur1=0.6", "[Sch3]", "code=Sch3", "levels=1", "DataA1=4", "Rng1=200",
					"Area1=200", "Dur1=0.1", targets);
		}

		@Override
		void placed(final ContinuedGame game) {
			this.story = game;
			for (int i = 0; i < 3; i++) {
				game.game.createDestructable(id("xt01"), 1900 + (200 * i), 1900, 0, 1, 0);
			}
			TestObjects.set(game, "said", new ArrayList<String>() {
				@Override
				public boolean add(final String line) {
					super.add(line);
					inEvent();
					return true;
				}
			});
		}

		private CUnit put(final String type, final int player, final float x, final float y) {
			final CUnit unit = this.story.place(type, player, x, y);
			if (player < 2) {
				final CPlayer owner = this.story.game.getPlayer(player);
				owner.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
				owner.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
				owner.addTechtreeUnlocked(this.story.game, unit.getTypeId());
			}
			return unit;
		}

		private void build() {
			for (int player = 0; player < 2; player++) {
				money(player, 3000);
				final String[] row = { "x0h1", "x0b1", "x0b1", "x0b4", "x0b5", "x0r1" };
				for (int i = 0; i < row.length; i++) {
					put(row[i], player, 500 + (i * 400), 500 + (player * 2300));
				}
				final String[] units = { "x001", "x0t1", "x003", "x005", "Xh01" };
				for (int i = 0; i < units.length; i++) {
					put(units[i], player, 1000 + (i * 100), 1300 + (player * 200));
				}
				put("x0m1", PASSIVE, 2900, 700 + (player * 1800));
				put("x005", player, 2700, 900 + (player * 1800));
				final CUnit beneath = put("x0m1", PASSIVE, 2500, 1200 + (player * 900));
				put("x0m2", player, 2500, 1200 + (player * 900)).getOverlayedGoldMineData().setParentMine(beneath,
						beneath.getGoldMineData());
				beneath.setHidden(true);
				beneath.setPaused(true, story.game);
			}
			put("x0s1", PASSIVE, 1500, 1200);
			put("x0s2", PASSIVE, 1900, 1200);
			put("x0s3", PASSIVE, 1500, 2100);
		}

		private void money(final int player, final int amount) {
			this.story.game.getPlayer(player).setGold(amount);
			this.story.game.getPlayer(player).setLumber(amount / 2);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			this.story = game;
			this.step = step;
			this.eventOfStep = 0;
			if (step == 1) {
				build();
			}
			if (step == 5) {
				stock();
			}
			if ((step >= FIRST) && (step <= LAST)) {
				// Of the step alone, as a loaded game has no random numbers to go on with.
				final Random random = new Random((this.seed * 1000003L) + step);
				random.nextInt();
				for (int i = random.nextInt(4); i > 0; i--) {
					act(random);
				}
			}
		}

		private void inEvent() {
			this.eventOfStep++;
			if ((this.depth > 0) || (this.step < FIRST) || (this.step > LAST)) {
				return;
			}
			final Random random = new Random((this.seed * 7919L) + (this.step * 131L) + (this.eventOfStep * 31L));
			random.nextInt();
			if (random.nextInt(12) == 0) {
				this.depth++;
				act(random);
				this.depth--;
			}
		}

		private void stock() {
			for (final CUnit unit : all("x0s3", PASSIVE)) {
				this.story.game.getItemStock(unit, true).addToStock(this.story.game, id("xs09"), 1, 2);
				this.story.game.getUnitStock(unit, true).addToStock(this.story.game, id("x001"), 1, 2);
			}
		}

		private static boolean isThere(final CUnit unit) {
			return !unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending();
		}

		private List<CUnit> all(final String types, final int player) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (isThere(unit) && (unit.getPlayerIndex() == player) && unit.getTypeId().toString().matches(types)) {
					found.add(unit);
				}
			}
			return found;
		}

		/** One of them, of any player for -1, or null. */
		private CUnit any(final Random random, final int player, final Kind kind) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : this.story.game.getUnitsIncludingNew()) {
				if (!isThere(unit) || ((player >= 0) && (unit.getPlayerIndex() != player))) {
					continue;
				}
				final String type = unit.getTypeId().toString();
				final boolean fits = switch (kind) {
				case BUILDING -> unit.isBuilding() && (unit.getPlayerIndex() < 2);
				case UNIT -> !unit.isBuilding();
				case SHOP -> type.startsWith("x0s");
				case HERO -> unit.isHero();
				case WORKED_MINE -> type.matches("x0m[23]");
				};
				if (fits) {
					found.add(unit);
				}
			}
			return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
		}

		private void act(final Random random) {
			final CSimulation game = this.story.game;
			final int player = random.nextInt(2);
			final CUnit building = any(random, player, Kind.BUILDING);
			final int chance = random.nextInt(100);
			if (chance < 60) {
				if (building == null) {
					return;
				}
				if (chance < 24) {
					make(random, building);
				}
				else if (chance < 32) {
					if (building.isUpgrading()) {
						building.order(game, OrderIds.cancel, null);
					}
					else {
						building.cancelBuildQueueItem(game, random.nextInt(7));
					}
				}
				else if (chance < 42) {
					final AbilityTarget goal = goal(random, player);
					if ((building.getRallyPoint() != null) && (goal != null)) {
						building.order(game, OrderIds.setrally, goal);
					}
				}
				else if (chance < 56) {
					buy(random, player);
				}
				else if (any(random, player, Kind.HERO) != null) {
					any(random, player, Kind.HERO).kill(game);
				}
			}
			else if (chance < 67) {
				final CUnit dead = deadHero(player);
				for (final CUnit altar : all("x0b4", player)) {
					if (dead != null) {
						altar.order(game, OrderIds.revive, dead);
					}
				}
			}
			else if (chance < 78) {
				final CUnit unit = any(random, player, random.nextInt(3) == 0 ? Kind.BUILDING : Kind.UNIT);
				if (unit != null) {
					befall(random, unit, player);
				}
			}
			else if (chance < 89) {
				change(random, player);
			}
			else {
				work(random, player);
			}
		}

		private CUnit deadHero(final int player) {
			for (final CUnit hero : this.story.game.getPlayerHeroes(player)) {
				if (hero.isDead() && !hero.isRemovedFromGame()) {
					return hero;
				}
			}
			return null;
		}

		private void make(final Random random, final CUnit building) {
			final List<War3ID> makes = new ArrayList<>(building.getUnitType().getUnitsTrained());
			makes.addAll(building.getUnitType().getResearchesAvailable());
			makes.addAll(building.getUnitType().getUpgradesTo());
			if (makes.isEmpty()) {
				return;
			}
			final int what = makes.get(random.nextInt(makes.size())).getValue();
			for (int i = random.nextInt(3); i >= 0; i--) {
				building.order(this.story.game, what, null);
			}
		}

		private AbilityTarget goal(final Random random, final int player) {
			switch (random.nextInt(6)) {
			case 0:
				return any(random, -1, Kind.UNIT);
			case 1:
				return any(random, -1, Kind.BUILDING);
			case 2:
				return this.story.game.getDestructables().get(random.nextInt(3));
			case 3:
				return this.story.game.getItems().isEmpty() ? null : this.story.item(0);
			case 4:
				return any(random, player, Kind.WORKED_MINE);
			default:
				return new AbilityPointTarget(random.nextInt(3000), random.nextInt(3000));
			}
		}

		private void buy(final Random random, final int player) {
			final CUnit shop = any(random, PASSIVE, Kind.SHOP);
			if (shop == null) {
				return;
			}
			final CAbilitySellUnits units = this.story.game.getUnitStock(shop, false);
			final CAbilitySellItems items = this.story.game.getItemStock(shop, false);
			final List<War3ID> sold = new ArrayList<>();
			final List<CAbility> sellers = new ArrayList<>();
			if (units != null) {
				for (final War3ID type : units.getUnitsSold()) {
					sold.add(type);
					sellers.add(units);
				}
			}
			if (items != null) {
				for (final War3ID type : items.getItemsSold()) {
					sold.add(type);
					sellers.add(items);
				}
			}
			if (!sold.isEmpty()) {
				final int what = random.nextInt(sold.size());
				this.story.game.getDefaultPlayerUnitOrderExecutor(player).issueImmediateOrder(shop.getHandleId(),
						sellers.get(what).getHandleId(), sold.get(what).getValue(), false);
			}
		}

		private void befall(final Random random, final CUnit unit, final int player) {
			final CSimulation game = this.story.game;
			switch (random.nextInt(8)) {
			case 0:
				unit.kill(game);
				break;
			case 1:
				game.removeUnit(unit);
				break;
			case 2:
				unit.changeOwner(game, 1 - player, true);
				break;
			case 3:
				unit.setPaused(!unit.isPaused(), game);
				break;
			case 4:
				unit.setHidden(!unit.isHidden());
				break;
			case 5:
				unit.addStateModBuff(new StateModBuff(StateModBuffType.STUN, 1));
				unit.computeUnitState(game, StateModBuffType.STUN);
				break;
			case 6:
				unit.setLife(game, unit.getMaximumLife() * 0.1f);
				break;
			default:
				unit.setPointAndCheckUnstuck(random.nextInt(2800) + 100, random.nextInt(2800) + 100, game);
				break;
			}
		}

		/** What the player has, may have or could get. */
		private void change(final Random random, final int player) {
			final CSimulation game = this.story.game;
			final CPlayer owner = game.getPlayer(player);
			switch (random.nextInt(8)) {
			case 0:
				money(player, random.nextInt(3) == 0 ? 0 : 3000);
				break;
			case 1:
				owner.setTechtreeMaxAllowedByScript(game,
						id(new String[] { "x001", "x002", "Xh01", "Rx01", "x0b2" }[random.nextInt(5)]), random.nextInt(3) - 1);
				break;
			case 2:
				owner.setTechResearched(game, id("Rx01"), random.nextInt(4));
				break;
			case 3:
				owner.setHeroTokens(random.nextInt(3));
				break;
			case 4:
				owner.setFoodCapCeiling(random.nextInt(2) == 0 ? 20 : 100);
				break;
			case 5:
				stock();
				break;
			case 6:
				for (final CUnit shop : all("x0s3", PASSIVE)) {
					game.getUnitStock(shop, true).removeFromStock(id("x001"));
					game.getItemStock(shop, true).removeFromStock(id("xs09"));
				}
				break;
			default:
				final CUnit dead = deadHero(player);
				if (dead == null) {
					break;
				}
				if (random.nextBoolean()) {
					dead.reviveHeroAtPoint(game, 1500, 1700, false);
				}
				else {
					for (final CUnit tavern : all("x0s2", PASSIVE)) {
						tavern.order(game, OrderIds.awaken, dead);
					}
				}
				break;
			}
		}

		private void work(final Random random, final int player) {
			final CSimulation game = this.story.game;
			final CUnit unit = any(random, player, Kind.UNIT);
			final CUnit mine = any(random, player, Kind.WORKED_MINE);
			switch (random.nextInt(6)) {
			case 0:
				for (final CUnit worker : all("x00[35]", player)) {
					if (mine != null) {
						worker.order(game, OrderIds.smart, mine);
					}
				}
				break;
			case 1:
				for (final CUnit tree : all("x0r1", player)) {
					for (final CUnit free : all("x0m1", PASSIVE)) {
						if (!free.isHidden()) {
							tree.order(game, random.nextBoolean() ? OrderIds.entangle : OrderIds.entangleinstant, free);
						}
					}
				}
				break;
			case 2:
				for (final CUnit tree : all("x0r1", player)) {
					tree.order(game, random.nextBoolean() ? OrderIds.unroot : OrderIds.root,
							new AbilityPointTarget(2500, 800 + (64 * random.nextInt(8)) + (player * 1200)));
				}
				break;
			case 3:
				for (final CUnit any : all("x0m1", PASSIVE)) {
					any.getGoldMineData().setGold(random.nextInt(20));
				}
				break;
			case 4:
				if (unit != null) {
					unit.order(game, OrderIds.smart, any(random, -1, Kind.UNIT));
				}
				break;
			default:
				if (unit != null) {
					unit.order(game, OrderIds.move, new AbilityPointTarget(random.nextInt(3000), random.nextInt(3000)));
				}
				break;
			}
		}

		/** What the books of the players, the queues and the shops say wrong. */
		String faults() {
			final StringBuilder faults = new StringBuilder();
			for (int player = 0; player < 2; player++) {
				countPlayer(faults, player);
			}
			for (final CUnit shop : all("x0s.", PASSIVE)) {
				final CAbilitySellUnits units = this.story.game.getUnitStock(shop, false);
				if (units != null) {
					for (final War3ID type : units.getUnitsSold()) {
						if ((units.getStock(type) < 0) || (units.getStock(type) > 2)) {
							faults.append(units.getStock(type)).append(" of ").append(type).append(" in stock; ");
						}
					}
				}
			}
			return faults.toString();
		}

		private void countPlayer(final StringBuilder faults, final int player) {
			final CSimulation game = this.story.game;
			final CPlayer owner = game.getPlayer(player);
			final Map<String, Integer> has = new TreeMap<>();
			final Map<String, Integer> makes = new TreeMap<>();
			final Set<CUnit> reviving = new HashSet<>();
			int used = 0;
			int made = 0;
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if ((unit.getPlayerIndex() != player) || unit.isRemovedFromGame()) {
					continue;
				}
				final Object production = TestObjects.get(unit, "production");
				final War3ID[] queue = unit.getBuildQueue();
				final QueueItemType[] kinds = (QueueItemType[]) TestObjects.get(production, "buildQueueTypes");
				if (!unit.isDead()) {
					final boolean begun = unit.isConstructing() && !unit.isUpgrading();
					final War3ID upgrade = unit.isUpgrading() ? (War3ID) TestObjects.get(production, "upgradeIdType") : null;
					(begun ? makes : has).merge(unit.getTypeId().toString(), 1, Integer::sum);
					if (upgrade != null) {
						makes.merge(upgrade.toString(), 1, Integer::sum);
					}
					// What one that is to be removed uses and makes counts until it is gone.
					used += unit.isRemovalPending() ? unit.getFoodUsed()
							: upgrade != null ? game.getUnitData().getUnitType(upgrade).getFoodUsed()
									: unit.getUnitType().getFoodUsed();
					made += unit.isRemovalPending() || begun ? unit.getFoodMade() : unit.getUnitType().getFoodMade();
				}
				for (int i = 0; i < queue.length; i++) {
					if (queue[i] == null) {
						continue;
					}
					if (!isThere(unit) || ((i > 0) && (queue[i - 1] == null))) {
						faults.append("the queue of ").append(unit.getTypeId()).append("; ");
					}
					final boolean paid = (i == 0) && (Boolean) TestObjects.get(production, "queuedUnitFoodPaid");
					if (kinds[i] == QueueItemType.HERO_REVIVE) {
						final CUnit hero = game.getUnit(queue[i].getValue());
						if (!hero.isDead() || !hero.getHeroData().isReviving() || !reviving.add(hero)) {
							faults.append("the revival of ").append(hero.getTypeId()).append("; ");
						}
						used += paid ? hero.getUnitType().getFoodUsed() : 0;
					}
					else {
						makes.merge(queue[i].toString(), 1, Integer::sum);
						if (paid && (kinds[i] == QueueItemType.UNIT)) {
							used += game.getUnitData().getUnitType(queue[i]).getFoodUsed();
						}
					}
				}
			}
			if ((used != owner.getFoodUsed()) || (made != owner.getFoodCap())) {
				faults.append("player ").append(player).append(" has ").append(owner.getFoodUsed()).append("/")
						.append(owner.getFoodCap()).append(" and not ").append(used).append("/").append(made).append("; ");
			}
			for (final String type : COUNTED) {
				compare(faults, player, type, owner.getTechtreeUnlocked(id(type)), has.getOrDefault(type, 0));
			}
			for (final String type : IN_WORK) {
				compare(faults, player, type + " in work", owner.getTechtreeInProgress(id(type)), makes.getOrDefault(type, 0));
			}
			if ((owner.getGold() < 0) || (owner.getLumber() < 0)) {
				faults.append("player ").append(player).append(" owes; ");
			}
		}

		private static void compare(final StringBuilder faults, final int player, final String what, final int counted,
				final int there) {
			if (counted != there) {
				faults.append("player ").append(player).append(" counts ").append(counted).append(" ").append(what)
						.append(" and not ").append(there).append("; ");
			}
		}

		private static War3ID id(final String type) {
			return War3ID.fromString(type);
		}
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 20, 13, 14, 15, 16, 17, 22, 19 })
	void theBooksAreRightAfterEveryStep(final int seed) throws IOException {
		final Town town = new Town(seed);
		final ContinuedGame game = new ContinuedGame(town);
		for (int step = 3; step <= END; step++) {
			game.playTo(step);
			assertEquals("", town.faults(), "step " + step);
		}
		game.close();
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 20, 13, 14, 15, 16, 17, 22, 19 })
	void theTownGoesOnAfterASave(final int seed) throws IOException {
		assertEquals("", ContinuedGame.differences(new Town(seed), 11 + (seed * 3), LAST, 61, END));
	}
}
