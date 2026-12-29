package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** Units that come back from death, at any moment of it, beside a twin that nobody killed. */
class RevivalLifeTest extends LifeWorld {
	/** The delay of the spells that wait, in steps. */
	private static final int DELAY = 20;

	private enum Way {
		REINCARNATION, CREEP_REINCARNATION, ANKH, RESURRECTION, SPIRIT, ALTAR, TAVERN, SCRIPT;

		boolean isHero() {
			return (this != CREEP_REINCARNATION) && (this != RESURRECTION) && (this != SPIRIT);
		}

		/** The unit has not gone from its player for good when it falls. */
		boolean isReincarnation() {
			return ordinal() <= ANKH.ordinal();
		}
	}

	private enum Moment {
		JUST_DIED, COMING_BACK, JUST_BACK
	}

	private enum Event {
		NOTHING, KILLED_AGAIN, OWNER, TYPE, HIDDEN, PAUSED, ABILITY_LOST, LOADED, SAVED, REMOVED
	}

	private static class RevivalWorld extends World {
		private RevivalWorld() {
			super(Arrays.asList("AOre", "ACrn", "AIrc", "AHre", "AUan", "Aast", "Ablo", "Aslo", "AHad", "Acha", "AHbn", "Arai",
					"Amtc", "Amel", "Acan"), 3);
		}

		@Override
		String units() {
			final String all = super.units().replace("HP=6000", "HP=6000\nunitShadow=Shadow").replace("abilList=AInv", "abilList=AInv\nheroAbilList=AOre,AHad\nfused=5");
			return all + "[otau]\n" + all.substring(all.indexOf("[x004]\n") + 7, all.indexOf("[x003]")) + "[x006]\n"
					+ all.substring(all.indexOf("[x004]\n") + 7, all.indexOf("[x003]"))
					+ "[x0b1]\nisbldg=1\nHP=1500\ndefType=fort\ncollision=72\ntargType=structure\nbldtm=60\nfmade=90\n"
					+ "death=2\ntype=mechanical\n";
		}

		@Override
		String items() {
			return super.items() + "[xi02]\nHP=75\ndroppable=1\nLevel=1\nuses=1\nperishable=1\nabilList=AIrc\n";
		}

		@Override
		String misc() {
			return "[Misc]\nHeroReviveManaStart=1\nHeroReviveManaFactor=0\nHeroReviveLifeFactor=1\n"
					+ "HeroAwakenManaStart=1\nHeroAwakenManaFactor=0\nHeroAwakenLifeFactor=0.5\n"
					+ "ReviveBaseFactor=0.4\nReviveLevelFactor=0.1\nReviveMaxFactor=4\nReviveTimeFactor=0.65\n"
					+ "ReviveMaxTimeFactor=2\nHeroMaxReviveCostGold=4000\nHeroMaxReviveCostLumber=4000\n"
					+ "HeroMaxReviveTime=3\nAwakenBaseFactor=0.8\nAwakenLevelFactor=0.1\nAwakenMaxFactor=4\n"
					+ "HeroMaxAwakenCostGold=4000\nHeroMaxAwakenCostLumber=4000\nFoodCeiling=100\n";
		}

		/** Heroes keep their items in death. */
		@Override
		String abilities() {
			return super.abilities().replace("code=AInv\nlevels=1\nDataA1=6\nDataB1=1", "code=AInv\nlevels=1\nDataA1=6\nDataB1=0");
		}

		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			if (code.equals("Acha")) {
				text.append("UnitID1=" + (id.equals("Zcha") ? "Xh02" : "x002") + "\n");
			}
			if (code.equals("AHre") || code.equals("AUan") || code.equals("Aast") || code.equals("Arai")
					|| code.equals("Amel") || code.equals("Acan")) {
				text.append("targs1=ground,air,dead,friend,enemy,self,organic,mechanical,nonhero\n");
			}
			if (code.equals("Arai")) {
				text.append("DataA1=1\nDataB1=1\nDataC1=x004\nDataD1=x004\n");
			}
			if (code.equals("Aast")) {
				text.append("DataA1=1\nDataB1=1\n");
			}
		}
	}

	private CUnit altar;

	private CUnit place(final Way way, final float y) {
		final CSimulation game = this.world.game;
		final String type = way.isHero() ? "Xh01" : way == Way.SPIRIT ? "otau" : "x001";
		final CUnit unit = game.createUnit(War3ID.fromString(type), 0, 1000, y, 270);
		game.getPlayer(0).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
		game.getPlayer(0).addTechtreeUnlocked(game, unit.getTypeId());
		final CAbilityHero hero = unit.getHeroData();
		if (hero != null) {
			game.getPlayerHeroes(0).remove(unit);
			game.getPlayerHeroes(0).add(unit);
		}
		steps(1);
		switch (way) {
		case REINCARNATION:
			add(unit, War3ID.fromString("AOre"));
			break;
		case CREEP_REINCARNATION:
			add(unit, War3ID.fromString("ACrn"));
			break;
		case ANKH:
			unit.getInventoryData().giveItem(game, unit, game.createItem(War3ID.fromString("xi02"), 1000, y), false);
			steps(2);
			break;
		default:
			steps(2);
			break;
		}
		add(unit, War3ID.fromString("Ablo"));
		add(this.world.place("x004", 0, 1200, y), War3ID.fromString("AHad"));
		return unit;
	}

	/** Starts what brings the unit back. */
	private void bringBack(final Way way, final CUnit unit) {
		final CSimulation game = this.world.game;
		switch (way) {
		case RESURRECTION:
		case SPIRIT: {
			final CUnit caster = this.world.place("Xh01", unit.getPlayerIndex(), unit.getX() + 60, unit.getY());
			final CAbility ability = add(caster, War3ID.fromString(way == Way.SPIRIT ? "Aast" : "AHre"));
			if (!cast(caster, ability, unit)) {
				throw new IllegalStateException("not cast");
			}
			break;
		}
		case ALTAR:
			unit.getHeroData().setAwaitingRevive(true);
			this.altar.queueRevivingHero(game, unit);
			break;
		case TAVERN:
			unit.getHeroData().setAwaitingRevive(true);
			unit.reviveHeroAt(game, this.altar, 1, 0, 1);
			game.getPlayer(0).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			break;
		case SCRIPT:
			unit.reviveHeroAtPoint(game, unit.getX(), unit.getY(), false);
			break;
		default:
			break;
		}
	}

	private String whole(final CUnit unit) {
		final CSimulation game = this.world.game;
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		final int[] found = { 0 };
		final int[] corpses = { 0 };
		final Rectangle all = new Rectangle(-5000, -5000, 10000, 10000);
		game.getWorldCollision().enumUnitsInRect(all, other -> {
			found[0] += other == unit ? 1 : 0;
			return false;
		});
		game.getWorldCollision().enumCorpsesInRect(all, other -> {
			corpses[0] += other == unit ? 1 : 0;
			return false;
		});
		return look(unit).replaceAll("(?m)^\\.death\\.(diedTurnTick|killedTurnTick|deathTurnTick|takesNoBuffs)=.*$\n", "")
				.replaceAll("(?m)^\\.poolImageIds.*$\n", "") + "type " + unit.getTypeId() + "\nfound " + found[0]
				+ "\ncorpse " + corpses[0] + "\nfood " + unit.getFoodUsed() + "\nsight " + unit.getOwnSightRadius(game)
				+ "\nshadow " + unit.hasShadowPoolIds() + "\norder " + unit.getCurrentOrderId() + "\nqueue "
				+ unit.getOrderQueue().size() + "\nselectable " + unit.isSelectable(game, 0) + "\nheroes "
				+ game.getPlayerHeroes(unit.getPlayerIndex()).stream().filter(hero -> hero == unit).count() + "\nknown " + (game.getUnit(unit.getHandleId()) == unit)
				+ "\nrally " + (unit.getRallyPoint() == unit) + "\nowner " + player.getId() + "\nshown "
				+ shownOn(unit) + "\nheight " + unit.getFlyHeight() + "\n";
	}

	private void happens(final Event event, final CUnit unit, final CUnit twin) throws Throwable {
		final CSimulation game = this.world.game;
		final CUnit[] both = { unit, twin };
		switch (event) {
		case KILLED_AGAIN:
			unit.kill(game);
			break;
		case REMOVED:
			game.removeUnit(unit);
			game.removeUnit(twin);
			break;
		case OWNER:
			unit.changeOwner(game, 2, true);
			twin.changeOwner(game, 2, true);
			break;
		case TYPE:
			for (final CUnit one : both) {
				add(one, War3ID.fromString(one.isHero() ? "Zcha" : "Acha"));
			}
			break;
		case HIDDEN:
			for (int i = 0; i < 4; i++) {
				both[i % 2].setHidden(i < 2);
				steps((i % 2) * 5);
			}
			break;
		case PAUSED:
			for (int i = 0; i < 4; i++) {
				both[i % 2].pauseByScript(i < 2, game);
				steps((i % 2) * 90);
			}
			break;
		case ABILITY_LOST:
			for (final CUnit one : both) {
				for (final CAbility ability : new ArrayList<>(one.getAbilities())) {
					if (Arrays.asList("AOre", "ACrn", "AIrc").contains(ability.getAlias().asStringValue())) {
						one.remove(game, ability);
					}
				}
			}
			break;
		case LOADED:
			for (final CUnit one : both) {
				final CUnit carrier = this.world.place("x003", one.getPlayerIndex(), one.getX(), one.getY());
				carrier.getCargoData().addUnit(carrier, one);
				steps(30);
				carrier.getCargoData().unloadAllInstant(game, carrier);
				game.removeUnit(carrier);
			}
			break;
		default:
			break;
		}
	}

	private String after(final Way way, final Moment moment, final Event event) throws Throwable {
		CSimulation game = this.world.game;
		this.shown.clear();
		this.placed.clear();
		this.scales.clear();
		this.models.clear();
		this.altar = this.world.place("x0b1", 0, 400, 1500);
		// Else a hero that belongs to an enemy leaves the auras its twin stands in, to attack it.
		this.altar.setInvulnerable(game, true);
		game.getPlayer(0).setUnitFoodMade(this.altar, 90);
		this.altar.add(game, new CAbilityReviveHero(game.getHandleIdAllocator().createId()));
		this.altar.add(game, new CAbilityQueue(
				game.getHandleIdAllocator().createId(), List.of(), List.of()));
		game.getPlayer(0).setGold(5000);
		game.getPlayer(0).setLumber(5000);
		CUnit unit = place(way, 700);
		CUnit twin = place(way, 2100);
		final int food = game.getPlayer(0).getFoodUsed();
		while (way.isHero() && (game.getPlayer(2).getTechtreeUnlocked(unit.getTypeId()) > 0)) {
			game.getPlayer(2).removeTechtreeUnlocked(game, unit.getTypeId());
		}
		final int types = game.getPlayer(0).getTechtreeUnlocked(unit.getTypeId());
		final String name = way + " " + moment + " " + event;
		steps(40);
		unit.kill(game);
		steps(1);
		if (!unit.isDead()) {
			return clear(name + " did not die");
		}
		if (way == Way.ANKH) {
			// Its charge is spent; the twin loses it another way.
			game.removeItem(twin.getInventoryData().getItemInSlot(0));
		}
		if (moment == Moment.JUST_DIED) {
			happens(event, unit, twin);
		}
		if (!unit.isRemovalPending() && !unit.isRemovedFromGame() && unit.isDead()) {
			bringBack(way, unit);
		}
		boolean wasDead = true;
		if (moment != Moment.JUST_DIED) {
			if (way.isReincarnation() || (way == Way.ALTAR)) {
				steps(10);
			}
			if (moment == Moment.JUST_BACK) {
				for (int i = 0; (i < 200) && unit.isDead(); i++) {
					steps(1);
				}
				if (unit.isDead()) {
					return clear(name + " is not back");
				}
			}
			wasDead = unit.isDead();
			happens(event, unit, twin);
		}
		if (event == Event.SAVED) {
			final ContinuedGame loaded = this.world.savedAndLoaded();
			final int now = this.world.game.getGameTurnTick();
			this.world.playTo(now + 150);
			loaded.playTo(now + 150);
			final boolean same = loaded.checksum() == this.world.checksum();
			final String rows = same ? "" : name + ContinuedGame.rowDifference(this.world.rows(), loaded.rows());
			loaded.close();
			return clear(rows);
		}
		steps(event == Event.KILLED_AGAIN ? 1 : 150);
		if (event == Event.KILLED_AGAIN) {
			steps(150);
			if (unit.isDead()) {
				if (wasDead) {
					return clear(name + " stays dead");
				}
				if (way.isHero()) {
					unit.reviveHeroAtPoint(game, unit.getX(), unit.getY(), false);
				}
				else if (!unit.isRemovedFromGame()) {
					unit.resurrect(game);
				}
			}
			steps(20);
		}
		if (event == Event.REMOVED) {
			final StringBuilder left = new StringBuilder();
			if (!whole(unit).contains("found 0\ncorpse 0\n") || !unit.isRemovedFromGame()
					// The pictures on it go with it.
					|| game.getUnits().contains(unit)) {
				left.append(name + " is still there");
			}
			if (!this.placed.isEmpty()) {
				left.append(name + " leaves its picture");
			}
			if (game.getPlayer(0).getTechtreeUnlocked(unit.getTypeId()) != (types - 2)) {
				left.append(name + " is counted");
			}
			if (this.altar.getBuildQueueTypes()[0] != null) {
				left.append(name + " still in the altar");
			}
			if (game.getPlayer(0).getFoodUsed() != (food - (2 * unit.getUnitType().getFoodUsed()))) {
				left.append(name + " food " + game.getPlayer(0).getFoodUsed());
			}
			return clear(left.toString());
		}
		if (way == Way.ALTAR || way == Way.TAVERN) {
			unit.setPointAndCheckUnstuck(1000, 700, game);
		}
		steps(40);
		for (final CUnit one : new CUnit[] { unit, twin }) {
			if (!one.isDead()) {
				one.setLife(game, one.getMaximumLife());
				one.setMana(one.getMaximumMana());
			}
		}
		String left = difference(whole(twin), whole(unit));
		if (this.altar.getBuildQueueTypes()[0] != null) {
			left += " still in the altar";
		}
		if ((event != Event.OWNER) && (food != game.getPlayer(0).getFoodUsed())) {
			left += " food " + food + " " + game.getPlayer(0).getFoodUsed();
		}
		if (!this.placed.isEmpty()) {
			left += " leaves its picture";
		}
		final int counted = game.getPlayer(unit.getPlayerIndex()).getTechtreeUnlocked(unit.getTypeId());
		if ((event != Event.TYPE) && ((types != counted)
				|| ((event == Event.OWNER) && (game.getPlayer(0).getTechtreeUnlocked(unit.getTypeId()) != 0)))) {
			left += " counted " + types + " " + counted;
		}
		return clear(left.isEmpty() ? "" : name + left);
	}

	private void check(final Way... ways) throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(new RevivalWorld());
		for (final Way way : ways) {
			for (final Moment moment : Moment.values()) {
				for (final Event event : Event.values()) {
					if (((event == Event.LOADED) || (event == Event.TYPE)) && (moment != Moment.JUST_BACK)) {
						// No order loads a dead unit, and Chaos waits for none.
						continue;
					}
					if ((way == Way.SPIRIT) && (moment == Moment.COMING_BACK) && (event == Event.HIDDEN)) {
						// The spell loses its target.
						continue;
					}
					String fault;
					try {
						fault = after(way, moment, event);
					}
					catch (final Exception e) {
						fault = way + " " + moment + " " + event + " " + e + " "
								+ Arrays.asList(e.getStackTrace()).subList(0, 3);
						newWorld(new RevivalWorld());
					}
					if (!fault.isEmpty()) {
						faults.add(fault);
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	private CUnit fallen(final Way way) {
		this.placed.clear();
		this.altar = this.world.place("x0b1", 0, 400, 1500);
		final CUnit hero = place(way, 700);
		hero.kill(this.world.game);
		return hero;
	}

	/** Back once, in the world once, and nothing left of the way that lost. */
	private void isBackOnce(final String name, final CUnit unit) {
		final String now = whole(unit);
		assertEquals("", unit.isDead() || unit.isFalseDeath() ? name + " dead " + unit.isDead() + " " + unit.isFalseDeath() : "");
		assertEquals(name + " true true", name + " " + now.contains("\nfound 1\ncorpse 0\n") + " " + now.contains("\nheroes 1\n"));
		assertEquals(name + " picture 0", name + " picture " + this.placed.size());
		assertEquals(name + " counted 1",
				name + " counted " + this.world.game.getPlayer(0).getTechtreeUnlocked(unit.getTypeId()));
	}

	/** Reincarnation spends no charge of an ankh; within its cooldown the ankh does the same. */
	@Test
	void reincarnationComesBeforeTheAnkh() throws Throwable {
		newWorld(new RevivalWorld());
		final CUnit hero = place(Way.ANKH, 700);
		add(hero, War3ID.fromString("AOre"));
		final CAbility reincarnation = hero.getAbilityByRawcode(War3ID.fromString("AOre"));
		hero.beginCooldown(this.world.game, reincarnation.getAlias(), 0);
		hero.kill(this.world.game);
		assertEquals("xi02", hero.getInventoryData().getItemInSlot(0).getTypeId().asStringValue());
		steps(DELAY + 3);
		isBackOnce("first", hero);
		hero.beginCooldown(this.world.game, reincarnation.getAlias(), 100);
		hero.kill(this.world.game);
		assertEquals(null, hero.getInventoryData().getItemInSlot(0));
		steps(DELAY + 3);
		isBackOnce("second", hero);
	}

	/** The script brings back a hero that waits for its reincarnation: the wait is over, for the next death too. */
	@Test
	void aScriptRevivalEndsTheWaitOfAReincarnation() throws Throwable {
		for (final Way way : new Way[] { Way.REINCARNATION, Way.ANKH }) {
			for (final int waited : new int[] { 0, 10 }) {
				newWorld(new RevivalWorld());
				final CSimulation game = this.world.game;
				final CUnit hero = fallen(way);
				steps(waited);
				hero.reviveHeroAtPoint(game, 700, 700, false);
				isBackOnce(way + " at once", hero);
				hero.setLife(game, 100);
				steps(DELAY + 3);
				isBackOnce(way + " later", hero);
				assertEquals(100, hero.getLife(), 10);
				assertEquals(700, hero.getX(), 1);
				assertEquals(5, game.getPlayer(0).getFoodUsed());
				hero.beginCooldown(game, War3ID.fromString("AOre"), 100);
				hero.kill(game);
				steps(150);
				assertEquals("true true", hero.isDead() + " " + hero.getHeroData().isAwaitingRevive());
			}
		}
	}

	/** Killed again right after a script revived it, it waits the whole time of the second ankh. */
	@Test
	void theTimeOfAnEarlierDeathDoesNotCountForTheNext() throws Throwable {
		newWorld(new RevivalWorld());
		final CSimulation game = this.world.game;
		final CUnit hero = place(Way.ANKH, 700);
		hero.getInventoryData().giveItem(game, hero, game.createItem(War3ID.fromString("xi02"), 1000, 700), false);
		hero.kill(game);
		steps(DELAY / 2);
		hero.reviveHeroAtPoint(game, 700, 700, false);
		hero.kill(game);
		steps(DELAY - 4);
		assertEquals(true, hero.isDead());
		steps(8);
		isBackOnce("second ankh", hero);
	}

	/** An altar and a script, a tavern or a removal: the altar has the hero no longer and gives back what it took. */
	@Test
	void anAltarLetsGoOfAHeroThatIsBackByOtherMeans() throws Throwable {
		for (final String other : new String[] { "script", "removed", "spell" }) {
			final boolean removed = other.equals("removed");
			for (final boolean another : new boolean[] { false, true }) {
				newWorld(new RevivalWorld());
				final CSimulation game = this.world.game;
				final CPlayer player = game.getPlayer(0);
				player.setGold(5000);
				player.setLumber(5000);
				final CUnit hero = fallen(Way.SCRIPT);
				final CUnit second = place(Way.SCRIPT, 1300);
				second.kill(game);
				player.setUnitFoodMade(this.altar, 90);
				this.altar.add(game, new CAbilityReviveHero(game.getHandleIdAllocator().createId()));
				this.altar.add(game,
						new CAbilityQueue(game.getHandleIdAllocator().createId(), List.of(), List.of()));
				this.altar.queueRevivingHero(game, another ? second : hero);
				this.altar.queueRevivingHero(game, another ? hero : second);
				steps(5);
				hero.getHeroData().setAwaitingRevive(true);
				if (removed) {
					game.removeUnit(hero);
				}
				else if (other.equals("spell")) {
					// One whose targets are heroes too.
					hero.resurrect(game);
					hero.setLife(game, 100);
				}
				else {
					hero.reviveHeroAtPoint(game, 700, 700, false);
					hero.setLife(game, 100);
				}
				steps(120);
				isBackOnceOf(second);
				assertEquals(false, second.isDead());
				assertEquals(null, this.altar.getBuildQueueTypes()[0]);
				assertEquals(removed ? 5 : 10, player.getFoodUsed());
				assertEquals(4960, player.getGold());
				if (!removed) {
					assertEquals(false, hero.getHeroData().isAwaitingRevive());
					assertEquals(100, hero.getLife(), 10);
					assertEquals(other.equals("spell") ? 1000 : 700, hero.getX(), 1);
				}
			}
		}
	}

	private void isBackOnceOf(final CUnit unit) {
		assertEquals(true, whole(unit).contains("\nfound 1\ncorpse 0\n"));
	}

	/** Every event of its death may bring the hero back; it stays, once. */
	@Test
	void aHeroRevivedInTheEventOfItsDeathIsBackOnce() throws Throwable {
		for (final Way way : new Way[] { Way.REINCARNATION, Way.ANKH, Way.SCRIPT }) {
			for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_WIDGET_DEATH,
					JassGameEventsWar3.EVENT_UNIT_DEATH }) {
				newWorld(new RevivalWorld());
				this.placed.clear();
				final CSimulation game = this.world.game;
				final CUnit hero = place(way, 700);
				final int[] revived = { 0 };
				hero.addEvent(new CWidgetEvent(null, hero, null, event, null) {
					@Override
					public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
						if (revived[0]++ == 0) {
							hero.reviveHeroAtPoint(game, 700, 700, false);
							hero.setLife(game, 100);
						}
					}
				});
				hero.kill(game);
				if (revived[0] == 0) {
					// A reincarnating unit has no such event.
					continue;
				}
				steps(DELAY + 3);
				isBackOnce(way + " " + event, hero);
				assertEquals(100, hero.getLife(), 10);
				assertEquals(1, revived[0]);
				assertEquals(5, game.getPlayer(0).getFoodUsed());
			}
		}
	}

	/** Two spells take effect on one corpse in the same step, whoever comes first. */
	@Test
	void oneSpellHasTheCorpse() throws Throwable {
		final String[] spells = { "AHre", "AUan", "Arai", "Aast", "Amel" };
		final List<String> faults = new ArrayList<>();
		for (final String first : spells) {
			for (final String second : spells) {
				newWorld(new RevivalWorld());
				final CSimulation game = this.world.game;
				final CUnit corpse = place(Way.SPIRIT, 700);
				final List<CUnit> casters = new ArrayList<>();
				for (final String id : new String[] { first, second }) {
					final CUnit caster = this.world.place("Xh01", 0, 1080 - (casters.size() * 160), 700);
					if (id.equals("Amel")) {
						add(caster, War3ID.fromString("Amtc"));
					}
					add(caster, War3ID.fromString(id));
					casters.add(caster);
				}
				steps(5);
				corpse.kill(game);
				// Raise Dead takes no body whose death animation still plays.
				steps(43);
				final int before = game.getUnitsIncludingNew().size();
				for (int i = 0; i < 2; i++) {
					if (!cast(casters.get(i), casters.get(i).getAbilityByRawcode(War3ID.fromString(i == 0 ? first : second)),
							corpse)) {
						faults.add(first + " " + second + " not cast");
					}
				}
				steps(20);
				final String now = whole(corpse);
				final int made = game.getUnitsIncludingNew().size() - before;
				final boolean back = !corpse.isDead() && !corpse.isRemovedFromGame();
				final boolean used = corpse.isRemovedFromGame() && (made > 0);
				int carried = 0;
				for (final CUnit caster : casters) {
					final CAbilityCargoHoldCorpses hold = caster.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class);
					carried += (hold != null) && !hold.isEmpty() ? 1 : 0;
				}
				if (((back ? 1 : 0) + (used ? 1 : 0) + carried != 1) || !now.contains(back ? "\nfound 1\ncorpse 0\n" : "\nfound 0\ncorpse 0\n")) {
					faults.add(first + " " + second + " back " + back + " gone " + corpse.isRemovedFromGame() + " carried " + carried + " made "
							+ made + now.substring(now.indexOf("\nfound"), now.indexOf("\nfood")).replace('\n', ' '));
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	private static boolean channels(final CUnit unit) {
		return (unit.getCurrentBehavior() != null) && unit.getCurrentBehavior().isChanneling();
	}

	/** A corpse that is being eaten and that another spell takes, or that nobody takes but another eater wants. */
	@Test
	void aCorpseBeingEatenIsTakenOnce() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String second : new String[] { "", "Acan", "AHre", "AUan", "Arai", "Aast", "Amel" }) {
			newWorld(new RevivalWorld());
			final CSimulation game = this.world.game;
			final CUnit corpse = place(Way.SPIRIT, 700);
			final CUnit eater = this.world.place("Xh01", 0, 1080, 700);
			final CAbility eats = add(eater, War3ID.fromString("Acan"));
			final CUnit other = this.world.place("Xh01", 0, 920, 700);
			CAbility takes = null;
			if (!second.isEmpty()) {
				if (second.equals("Amel")) {
					add(other, War3ID.fromString("Amtc"));
				}
				takes = add(other, War3ID.fromString(second));
			}
			steps(5);
			corpse.kill(game);
			steps(43);
			eater.setLife(game, 100);
			other.setLife(game, 100);
			final int before = game.getUnitsIncludingNew().size();
			if (!cast(eater, eats, corpse)) {
				faults.add(second + " not eaten");
			}
			steps(16);
			if (!channels(eater) || (corpse.getAbilityByRawcode(War3ID.fromString("Acan")) == null)) {
				faults.add(second + " eater has no hold of it");
			}
			if ((takes != null) && (cast(other, takes, corpse) == second.equals("Acan"))) {
				faults.add(second + " cast");
			}
			steps(30);
			final int made = game.getUnitsIncludingNew().size() - before;
			steps(200);
			final boolean back = !corpse.isDead() && !corpse.isRemovedFromGame();
			final CAbilityCargoHoldCorpses hold = other.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class);
			final String is = back ? "back" : (hold != null) && !hold.isEmpty() ? "carried" : corpse.isRemovedFromGame() ? "gone" : "lies";
			if (!is.equals(Arrays.asList("AHre", "Aast").contains(second) ? "back" : second.equals("Amel") ? "carried" : "gone")
					|| (made != (second.equals("Arai") ? 1 : 0)) || channels(eater)
					|| (back && (corpse.getAbilityByRawcode(War3ID.fromString("Acan")) != null))) {
				faults.add(second + " " + is + " made " + made + " mark "
						+ (corpse.getAbilityByRawcode(War3ID.fromString("Acan")) != null) + " eats " + channels(eater));
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** Its new master neither feeds nor counts it, whatever becomes of it. */
	@Test
	void aUnitOfAnimateDeadIsCountedNowhere() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String end : new String[] { "runs out", "killed", "removed", "given away", "given back" }) {
			newWorld(new RevivalWorld());
			final CSimulation game = this.world.game;
			final CUnit corpse = place(Way.RESURRECTION, 700);
			final CUnit caster = this.world.place("Xh01", 1, 1060, 700);
			final CAbility ability = add(caster, War3ID.fromString("AUan"));
			corpse.kill(game);
			steps(3);
			cast(caster, ability, corpse);
			steps(20);
			if (corpse.isDead() || (corpse.getPlayerIndex() != 1)) {
				faults.add("not raised");
			}
			switch (end) {
			case "killed":
				corpse.kill(game);
				break;
			case "removed":
				game.removeUnit(corpse);
				break;
			case "given away":
				corpse.changeOwner(game, 2, true);
				break;
			case "given back":
				corpse.changeOwner(game, 0, true);
				break;
			default:
				break;
			}
			for (final int wait : new int[] { 2, 200 }) {
				steps(wait);
				for (int player = 0; player < 3; player++) {
					final CPlayer one = game.getPlayer(player);
					if ((one.getTechtreeUnlocked(corpse.getTypeId()) != 0) || (one.getFoodUsed() != 0)) {
						faults.add(end + " " + wait + " player " + player + " counts "
								+ one.getTechtreeUnlocked(corpse.getTypeId()) + " food " + one.getFoodUsed());
					}
				}
			}
			if (!corpse.isRemovedFromGame() || !whole(corpse).contains("\nfound 0\ncorpse 0\n")) {
				faults.add(end + " still there");
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** Experience and bounty are for the death that lasts. */
	@Test
	void aReincarnatedHeroIsWorthOneDeath() throws Throwable {
		newWorld(new RevivalWorld() {
			@Override
			String units() {
				return super.units().replace("fused=5", "fused=5\nbountyplus=20\nbountydice=0\nbountysides=0");
			}
		});
		final CSimulation game = this.world.game;
		final CUnit victim = place(Way.REINCARNATION, 700);
		final CUnit killer = this.world.place("Xh01", 1, 1100, 700);
		game.getPlayer(0).setPlayerState(game, CPlayerState.GIVES_BOUNTY, 1);
		steps(2);
		final int xp = killer.getHeroData().getXp();
		final int gold = game.getPlayer(1).getGold();
		victim.damage(game, killer, new CGenericDamageFlags(true, false), CAttackType.CHAOS, CDamageType.UNIVERSAL, null,
				100000);
		assertEquals("true " + xp + " " + gold,
				victim.isFalseDeath() + " " + killer.getHeroData().getXp() + " " + game.getPlayer(1).getGold());
		steps(DELAY + 3);
		assertEquals(xp + " " + gold, killer.getHeroData().getXp() + " " + game.getPlayer(1).getGold());
		victim.beginCooldown(game, War3ID.fromString("AOre"), 100);
		victim.damage(game, killer, new CGenericDamageFlags(true, false), CAttackType.CHAOS, CDamageType.UNIVERSAL, null,
				100000);
		assertEquals("false 100 20", victim.isFalseDeath() + " " + (killer.getHeroData().getXp() - xp) + " "
				+ (game.getPlayer(1).getGold() - gold));
	}

	@Test
	void aReincarnatedUnitIsAsBefore() throws Throwable {
		check(Way.REINCARNATION, Way.CREEP_REINCARNATION, Way.ANKH);
	}

	@Test
	void aResurrectedUnitIsAsBefore() throws Throwable {
		check(Way.RESURRECTION, Way.SPIRIT);
	}

	@Test
	void aRevivedHeroIsAsBefore() throws Throwable {
		check(Way.ALTAR, Way.TAVERN, Way.SCRIPT);
	}
}
