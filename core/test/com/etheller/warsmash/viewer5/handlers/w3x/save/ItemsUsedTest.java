package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** An item is used once and paid for once, whoever has it used and whatever becomes of its carrier, its target and itself. */
class ItemsUsedTest {
	enum Aim {
		NONE, FRIEND, ENEMY, POINT, HALL, ITEM
	}

	enum Way {
		HAND, SCRIPT, QUEUED, COMPUTER
	}

	enum Use {
		HEAL("AIhe", Aim.NONE, "DataA1=150"), MANA("AIma", Aim.NONE, "DataA1=50"), HEAL_AREA("AIha", Aim.NONE, "DataA1=50"),
		MANA_AREA("AImr", Aim.NONE, "DataA1=50"), RESTORE_AREA("AIra", Aim.NONE, "DataA1=50\nDataB1=50"),
		RESTORE("AIre", Aim.NONE, "DataA1=50\nDataB1=50"), REGENERATE("AIrg", Aim.NONE, "DataA1=50\nDataB1=20\nDataD1=1"),
		SALVE("AIrg", Aim.FRIEND, "DataA1=50\nDataE1=1"), REJUVENATE("Arej", Aim.FRIEND, "DataA1=50"),
		INVULNERABLE("AIvu", Aim.NONE, ""), INVISIBLE("AIvi", Aim.NONE, ""), REVEAL("AIrv", Aim.NONE, ""),
		DUST("AItb", Aim.NONE, ""), CLOCK("AIct", Aim.NONE, "DataA1=0\nDataB1=0"), DETECT("AIta", Aim.POINT, ""),
		FLARE("AIfa", Aim.POINT, "DataA1=3\nDataB1=1"), PROTECT("AIda", Aim.NONE, "DataA1=5"),
		SPEED("AIsa", Aim.NONE, "DataA1=1"), SPEED_ONE("AIsp", Aim.NONE, "DataA1=1\nArea1=0"),
		VAMPIRE("AIpv", Aim.NONE, "DataA1=10\nDataB1=0.5"), SHELL_ITEM("Aami", Aim.NONE, "DataA1=0\nDataC1=80"),
		FIGURE("AIfs", Aim.NONE, "DataA1=1\nDataC1=x001"), TROLL("AIsh", Aim.NONE, "DataA1=x001\nDataB1=1\nUnitID1=x001"),
		BOOK_OF_DEAD("AIfs", Aim.NONE, "DataA1=4\nDataB1=2\nDataC1=x001\nDataD1=x004"),
		RAISE("AIrd", Aim.NONE, "DataA1=1\nDataB1=1\nDataC1=x001\nDataD1=x004"),
		ANIMATE("AIan", Aim.NONE, "DataA1=3"), RESURRECT("AIrs", Aim.NONE, "DataA1=3"),
		PORTAL("AItp", Aim.HALL, "DataA1=5"), PORTAL_WAIT("AItp", Aim.HALL, "DataA1=5\nCast1=1"),
		RECALL("AIrt", Aim.POINT, "DataA1=5"), DARK_SUMMON("AUds", Aim.POINT, "DataA1=5\nDataB1=0.6"),
		PRESERVE("ANpr", Aim.FRIEND, ""), SANCTUARY("ANsa", Aim.FRIEND, "DataB1=1\nDataC1=1\nDataE1=15"),
		BLINK("AEbl", Aim.POINT, "DataA1=1000\nDataB1=0"), WARD("Ahwd", Aim.POINT, "UnitID1=x005"),
		EYE("Aeye", Aim.POINT, "UnitID1=x005"), MINE("AIpm", Aim.POINT, "UnitID1=x005\nDataA1=x005"),
		STASIS("Asta", Aim.POINT, "UnitID1=x005\nDataA1=1\nDataB1=100"), LURE("AImo", Aim.POINT, "UnitID1=x005\nDataB1=0.5\nDataC1=1"),
		TINY("AIbl", Aim.POINT, "UnitID1=x0b2"), BLIGHT("Ablp", Aim.POINT, "DataA1=1\nArea1=200"),
		ILLUSION("AIil", Aim.FRIEND, "DataA1=0\nDataB1=2"), SOUL("AIso", Aim.ENEMY, ""), COMMAND("AIco", Aim.ENEMY, "DataA1=5"),
		PURGE("AIlp", Aim.ENEMY, "DataA1=5\nDataB1=1"),
		DISPEL("AIdi", Aim.POINT, ""), SHIELDING("ANse", Aim.POINT, "DataA1=1"), SHIELD("Alsh", Aim.FRIEND, "DataA1=5"),
		PAIN("ANfd", Aim.ENEMY, "DataC1=20"), SLOW("Aslo", Aim.ENEMY, "DataA1=0.5\nDataB1=0.2"),
		SILENCE("ANsi", Aim.POINT, "DataA1=1"), DRAIN("ANdr", Aim.ENEMY, "DataA1=5\nDataC1=0.5"),
		CHANGE_ITEM("AIri", Aim.ITEM, ""), TRANSMUTE_GOLD("AIgo", Aim.NONE, "DataA1=30"), LUMBER("AIlu", Aim.NONE, "DataA1=30"),
		TOME("AIxm", Aim.NONE, "DataA1=1\nDataB1=1\nDataC1=1"), LIFE("AImi", Aim.NONE, "DataA1=50"),
		EXPERIENCE("AIem", Aim.NONE, "DataA1=100"), LEVEL("AIlm", Aim.NONE, "DataA1=1"), RETRAIN("Aret", Aim.NONE, ""),
		SPELL_BOOK("Aspb", Aim.NONE, "DataA1=AHtb\nDataC1=1\nDataD1=1"), SHADOW("Ashs", Aim.FRIEND, "DataA1=1"),
		REBIRTH("AIrb", Aim.NONE, ""), GLYPH("AIgl", Aim.NONE, "DataA1=Rx01\nDataB1=1"),
		WAIT("AIre", Aim.NONE, "DataA1=50\nDataB1=50\nCast1=1"), WAIT_AIMED("ANfd", Aim.ENEMY, "DataC1=20\nCast1=1");

		final String code;
		final Aim aim;
		final String data;

		Use(final String code, final Aim aim, final String data) {
			this.code = code;
			this.aim = aim;
			this.data = data;
		}
	}

	/** What the carrier is about as it uses the item. */
	enum State {
		FREE, WALKING, ATTACKING, CASTING, CHANNELLING, STUNNED, SILENCED, ASLEEP, POLYMORPHED, PAUSED, LOADED, ETHEREAL,
		INVULNERABLE, DEAD, ILLUSION, UNIT
	}

	/** The item: how many charges, whether it goes with the last, whether its cooldown runs. */
	enum Stock {
		TWO, LAST, LAST_LASTING, NONE, COOLING
	}

	/** What a script does the first time it hears a certain event of the use. */
	enum Act {
		NOTHING, REMOVE, DROP, GIVE, SLOT, BECOME, NO_CHARGES, MORE_CHARGES, KILL, REMOVE_UNIT, STOP, WALK, AGAIN, NO_INVENTORY
	}

	/** What becomes of the target, before the order or two steps after it. */
	enum Fate {
		STAYS, GONE, DIES, FAR, HIDDEN, IMMUNE
	}

	static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CHANNEL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_USE_ITEM };

	static class Scene extends ItemsInTheirEventsTest.Bag {
		final Use use;
		final Way way;
		State state = State.FREE;
		Stock stock = Stock.TWO;
		Act act = Act.NOTHING;
		String event = "";
		Fate fate = Fate.STAYS;
		int fateStep = 50;
		final List<String> heard = new ArrayList<>();
		boolean acted;
		boolean cooled;
		int hero;
		int target;
		int item;
		String issued = "";
		int orderBefore;
		int orderAfter;
		float manaBefore;

		Scene(final Use use, final Way way) {
			this.use = use;
			this.way = way;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return super.units().replace("abilList=AInv", "abilList=AInv,Xfin,Xdrn\nheroAbilList=Xski\ncastpt=0.5\ncastbsw=0.5")
					+ String.join("\n", "\n[x00i]", OldSaveWorld.FIGHTER, "acquire=0", "manaN=100", "mana0=100", "castpt=0.5", "castbsw=0.5",
							"abilList=AInv,Xfin,Xdrn", "[x004]", OldSaveWorld.FIGHTER, "acquire=0", "[x005]", OldSaveWorld.FIGHTER,
							"acquire=0", "weapsOn=0", "[x0b2]", "isbldg=1", "HP=500", "defType=fort", "collision=36", "bldtm=50",
							"targType=structure", "pathTex=own4", "death=2", "race=human", "type=mechanical", "[x0t1]",
							"isbldg=1", "HP=900", "defType=fort", "collision=72", "targType=structure", "pathTex=own4", "death=2",
							"race=human", "type=townhall,mechanical", "sight=900", "nsight=900", "[x0z1]",
							OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly"), "acquire=0", "moveHeight=200",
							"abilList=Acar,Aloa,Adro", "");
		}

		@Override
		String items() {
			final String used = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\nabilList=AIuu\nusable=1\n"
					+ "class=Charged\npickRandom=1\nmorph=1\n";
			return super.items() + "[xiu1]" + used + "uses=2\nperishable=1\n[xiu2]" + used + "uses=1\nperishable=1\n[xiu3]" + used
					+ "uses=1\nperishable=0\n[xiu4]" + used.replace("AIuu", "AIhe") + "uses=1\nperishable=1\n";
		}

		@Override
		String abilities() {
			final String data = "Rng1=600\nArea1=400\nDur1=2\nHeroDur1=2\nCost1=7\nCool1=1.5\n"
					+ "targs1=ground,air,structure,friend,enemy,player,neutral,organic,mechanical,item,self,vuln,invu,dead,alive,nonhero,hero\n"
					+ "BuffID1=BPSE,Bx01,Bx02,Bx03,Bx04\nEfctID1=Xx01\n";
			final String own = data.replace("Cost1=7", "Cost1=0").replace("Cool1=1.5", "Cool1=0");
			return super.abilities() + "\n[AIuu]\ncode=" + this.use.code + "\nlevels=1\n" + data + this.use.data
					+ "\n[AHtb]\ncode=AHtb\nlevels=1\nDataA1=5\n" + own + "\n[Xski]\ncode=AHtb\nlevels=3\nDataA1=5\n" + own
					+ "[Xfin]\ncode=ANfd\nlevels=1\nDataC1=2\n" + own + "[Xdrn]\ncode=ANdr\nlevels=1\nDataA1=1\nDataC1=0.5\n"
					+ own.replace("Dur1=2", "Dur1=9") + "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\n" + own
					+ "[Aloa]\ncode=Aloa\nlevels=1\n" + own + "[Adro]\ncode=Adro\nlevels=1\n" + own;
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=3\ntimebase=1\nrace=human\neffect1=rspi\nbase1=10\nmod1=10\n";
		}

		@Override
		String script() {
			final String script = super.script();
			final StringBuilder own = new StringBuilder("native GetSpellAbilityId takes nothing returns integer\n");
			final StringBuilder main = new StringBuilder();
			for (int i = 0; i < 5; i++) {
				own.append("function On").append(EVENTS[i]).append(" takes nothing returns nothing\ncall Say(\"").append(EVENTS[i])
						.append(" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetSpellAbilityId()))\nendfunction\n");
				main.append("set t = CreateTrigger()\ncall TriggerAddAction(t, function On").append(EVENTS[i]).append(")\n");
				for (int player = 0; player < 2; player++) {
					main.append("call TriggerRegisterPlayerUnitEvent(t, Player(").append(player)
							.append("), ConvertPlayerUnitEvent(").append(EVENTS[i].getEventId()).append("), null)\n");
				}
			}
			return script.replace("function main takes", own.append(
					"type destructable extends widget\nnative UnitUseItemPoint takes unit u, item i, real x, real y returns boolean\n"
							+ "native UnitUseItemTarget takes unit u, item i, widget t returns boolean\n"
							+ "native PauseUnit takes unit u, boolean flag returns nothing\n")
					+ "function main takes").replace("set t = null\nendfunction", main + "set t = null\nendfunction");
		}

		CItem item(final ContinuedGame game) {
			return (CItem) game.game.getWidget(this.item);
		}

		CUnit hero(final ContinuedGame game) {
			return game.game.getUnit(this.hero);
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if (!what.startsWith("EVENT_PLAYER_UNIT_") || (this.item == 0) || (game.game.getGameTurnTick() < 50)
					|| !said[1].equals("" + this.hero)) {
				return;
			}
			if (said[0].contains("SPELL") ? !said[2].equals("" + War3ID.fromString("AIuu").getValue())
					: !said[2].equals("" + this.item)) {
				return;
			}
			final String name = said[0].substring(18);
			this.heard.add(name + "@" + game.game.getGameTurnTick());
			if (this.heard.size() > 60) {
				throw new IllegalStateException("events without end");
			}
			if (this.acted || !name.equals(this.event)) {
				return;
			}
			this.acted = true;
			act(game);
		}

		private void act(final ContinuedGame game) {
			final CUnit unit = hero(game);
			final CItem it = item(game);
			if (it == null) {
				// Used up before the event.
				if (this.act == Act.BECOME) {
					game.call("UnitAddItem", unit, game.game.createItem(War3ID.fromString("xiu4"), 1000, 1000));
				}
				if ((this.act == Act.BECOME) || (this.act.compareTo(Act.KILL) < 0)) {
					return;
				}
			}
			switch (this.act) {
			case REMOVE:
				game.call("RemoveItem", it);
				break;
			case DROP:
				game.call("UnitRemoveItem", unit, it);
				break;
			case GIVE:
				game.call("UnitAddItem", game.unit("Xh02", 0, 0), it);
				break;
			case SLOT:
				game.call("UnitDropItemSlot", unit, it, 4);
				break;
			case BECOME:
				game.call("RemoveItem", it);
				game.call("UnitAddItem", unit, game.game.createItem(War3ID.fromString("xiu4"), 1000, 1000));
				break;
			case NO_CHARGES:
				game.call("SetItemCharges", it, 0);
				break;
			case MORE_CHARGES:
				game.call("SetItemCharges", it, 5);
				break;
			case KILL:
				game.call("KillUnit", unit);
				break;
			case REMOVE_UNIT:
				game.call("RemoveUnit", unit);
				break;
			case STOP:
				unit.order(game.game, OrderIds.stop, null);
				break;
			case WALK:
				unit.order(game.game, OrderIds.move, new AbilityPointTarget(700, 700));
				break;
			case AGAIN:
				if (unit.getInventoryData().getSlot(it) >= 0) {
					useAtOnce(game, unit, it);
				}
				break;
			case NO_INVENTORY:
				game.call("UnitRemoveAbility", unit, War3ID.fromString("AInv").getValue());
				break;
			default:
				break;
			}
		}

		private static void enter(final CSimulation game, final CUnit unit, final StateModBuffType type) {
			unit.addStateModBuff(new StateModBuff(type, 1));
			unit.computeUnitState(game, type);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				final CUnit unit = game.place(this.state == State.UNIT ? "x00i" : "Xh01", 0, 1000, 1000);
				this.hero = unit.getHandleId();
				final CUnit friend = game.place("x001", 0, 1150, 1000);
				final CUnit enemy = game.place("x001", 1, 1000, 1200);
				final CUnit hall = game.place("x0t1", 0, 1600, 1600);
				game.place("Xh02", 0, 850, 1150);
				game.place("x001", 0, 1100, 850).kill(game.game);
				game.call("UnitAddItem", unit, game.game.createItem(War3ID.fromString("xi01"), 1000, 1000));
				final CItem lying = game.game.createItem(War3ID.fromString("xiu4"), 900, 900);
				final CItem made = game.game.createItem(War3ID.fromString(this.stock == Stock.LAST ? "xiu2"
						: this.stock == Stock.LAST_LASTING ? "xiu3" : "xiu1"), 1000, 1000);
				game.call("UnitAddItem", unit, made);
				this.item = made.getHandleId();
				this.target = (this.use.aim == Aim.FRIEND ? friend : this.use.aim == Aim.ENEMY ? enemy
						: this.use.aim == Aim.HALL ? hall : lying).getHandleId();
				if (this.state == State.LOADED) {
					final CUnit ship = game.place("x0z1", 0, 1000, 900);
					game.order(ship, "Aloa", OrderIds.load, this.hero, false);
				}
				if (unit.getHeroData() != null) {
					unit.getHeroData().setSkillPoints(1);
					game.order(unit, "AHer", War3ID.fromString("Xski").getValue(), false);
				}
				friend.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("Bx07"), 90));
			}
			final CUnit unit = hero(game);
			final CItem it = item(game);
			if (unit == null) {
				return;
			}
			if (step == 48) {
				enterState(game, unit);
				for (final CUnit hurt : new CUnit[] { game.unit("x001", 0, 0), game.unit("x001", 1, 0) }) {
					hurt.setLife(game.game, hurt.getMaximumLife() / 2);
				}
				if (this.stock == Stock.NONE) {
					game.call("SetItemCharges", it, 0);
				}
				if (this.stock == Stock.COOLING) {
					for (final CAbility ability : unit.getInventoryData().getItemAbilities(it)) {
						unit.beginCooldown(game.game, CAbilityInventory.cooldownKey(it, ability), 1);
					}
				}
			}
			if ((step == this.fateStep) && (this.fate != Fate.STAYS)) {
				meetFate(game);
			}
			if (step == 50) {
				if (!unit.isDead()) {
					unit.setLife(game.game, unit.getMaximumLife() / 2);
				}
				this.manaBefore = unit.getMana();
				this.orderBefore = unit.getCurrentOrderId();
				use(game);
			}
			if (step == 52) {
				this.orderAfter = unit.getCurrentOrderId();
			}
			if ((step > 50) && (it != null) && (unit.getInventoryData() != null) && (unit.getInventoryData().getSlot(it) >= 0)) {
				for (final CAbility ability : unit.getInventoryData().getItemAbilities(it)) {
					this.cooled |= unit.getCooldownRemainingTicks(game.game, ability,
							CAbilityInventory.cooldownKey(it, ability)) > 0;
				}
			}
		}

		private void meetFate(final ContinuedGame game) {
			final CWidget widget = game.game.getWidget(this.target);
			final CUnit unit = widget instanceof CUnit ? (CUnit) widget : null;
			switch (this.fate) {
			case GONE:
				game.call(unit != null ? "RemoveUnit" : "RemoveItem", widget);
				break;
			case DIES:
				widget.setLife(game.game, 0);
				break;
			case FAR:
				if (unit != null) {
					unit.setPointAndCheckUnstuck(1000, 1900, game.game);
				}
				else {
					((CItem) widget).setPointAndCheckUnstuck(1000, 1900, game.game);
				}
				break;
			case HIDDEN:
				if (unit != null) {
					enter(game.game, unit, StateModBuffType.INVISIBLE);
				}
				break;
			case IMMUNE:
				if (unit != null) {
					enter(game.game, unit, StateModBuffType.UNTARGETABLE);
				}
				break;
			default:
				break;
			}
		}

		private void enterState(final ContinuedGame game, final CUnit unit) {
			final int enemy = game.unit("x001", 1, 0).getHandleId();
			switch (this.state) {
			case WALKING:
				unit.order(game.game, OrderIds.move, new AbilityPointTarget(1000, 1500));
				break;
			case ATTACKING:
				game.order(unit, "CAbilityAttack", OrderIds.attack, enemy, false);
				break;
			case CASTING:
				game.order(unit, "Xfin", OrderIds.fingerofdeath, enemy, false);
				break;
			case CHANNELLING:
				unit.setMana(100);
				game.order(unit, "Xdrn", OrderIds.drain, enemy, false);
				break;
			case STUNNED:
				unit.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("Bx07"), 2));
				break;
			case SILENCED:
				enter(game.game, unit, StateModBuffType.DISABLE_SPELLS);
				break;
			case ASLEEP:
				enter(game.game, unit, StateModBuffType.SLEEPING);
				break;
			case POLYMORPHED:
				enter(game.game, unit, StateModBuffType.POLYMORPHED);
				break;
			case PAUSED:
				game.call("PauseUnit", unit, true);
				break;
			case ETHEREAL:
				enter(game.game, unit, StateModBuffType.ETHEREAL);
				break;
			case INVULNERABLE:
				unit.setInvulnerable(game.game, true);
				break;
			case DEAD:
				unit.kill(game.game);
				break;
			case ILLUSION:
				unit.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
				break;
			default:
				break;
			}
		}

		private void useAtOnce(final ContinuedGame game, final CUnit unit, final CItem it) {
			unit.order(game.game, OrderIds.itemUseFirst(false) + unit.getInventoryData().getSlot(it),
					this.use.aim == Aim.NONE ? null : this.use.aim == Aim.POINT ? new AbilityPointTarget(1100, 1100)
							: game.game.getWidget(this.target));
		}

		void use(final ContinuedGame game) {
			final CUnit unit = hero(game);
			final CItem it = item(game);
			if ((it == null) || (unit.getInventoryData() == null) || (unit.getInventoryData().getSlot(it) < 0)) {
				this.issued = "not held";
				return;
			}
			final int order = OrderIds.itemUseFirst(false) + unit.getInventoryData().getSlot(it);
			final boolean queued = this.way == Way.QUEUED;
			final CWidget aimed = game.game.getWidget(this.target);
			switch (this.use.aim) {
			case NONE:
				if (this.way == Way.SCRIPT) {
					this.issued = "" + ItemsInTheirEventsTest.flag(game.call("UnitUseItem", unit, it));
				}
				else if (this.way == Way.COMPUTER) {
					this.issued = "" + unit.order(game.game, order, null, true);
				}
				else {
					game.order(unit, "CAbilityInventory", order, queued);
				}
				break;
			case POINT:
				if (this.way == Way.SCRIPT) {
					game.call("UnitUseItemPoint", unit, it, 1100f, 1100f);
				}
				else if (this.way == Way.COMPUTER) {
					this.issued = "" + unit.order(game.game, order, new AbilityPointTarget(1100, 1100), true);
				}
				else {
					game.order(unit, "CAbilityInventory", order, 1100, 1100, queued);
				}
				break;
			default:
				if (this.way == Way.SCRIPT) {
					if (aimed != null) {
						this.issued = "" + ItemsInTheirEventsTest.flag(game.call("UnitUseItemTarget", unit, it, aimed));
					}
				}
				else if (this.way == Way.COMPUTER) {
					this.issued = "" + ((aimed != null) && unit.order(game.game, order, aimed, true));
				}
				else {
					game.order(unit, "CAbilityInventory", order, this.target, queued);
				}
				break;
			}
		}

		int count(final String name) {
			int found = 0;
			for (final String each : this.heard) {
				found += each.startsWith(name + "@") ? 1 : 0;
			}
			return found;
		}

		int charges(final ContinuedGame game) {
			return (item(game) == null) || item(game).isRemoved() ? -1 : item(game).getCharges();
		}

		/** The events of the use, the charges left and whether the item cools down. */
		String outcome(final ContinuedGame game) {
			final StringBuilder what = new StringBuilder();
			for (final String each : this.heard) {
				what.append(each, 0, each.indexOf('@')).append(' ');
			}
			return what.append(charges(game)).append(this.cooled ? " cools" : " ready").toString();
		}

		/** What the use came to. */
		String result(final ContinuedGame game) {
			final CUnit unit = hero(game);
			String cooldown = "gone";
			final CItem it = item(game);
			if ((unit != null) && (it != null) && (unit.getInventoryData() != null)
					&& (unit.getInventoryData().getSlot(it) >= 0)) {
				for (final CAbility ability : unit.getInventoryData().getItemAbilities(it)) {
					cooldown = "" + unit.getCooldownRemainingTicks(game.game, ability, CAbilityInventory.cooldownKey(it, ability));
				}
			}
			return this.issued + " charges " + charges(game) + " paid "
					+ (unit == null ? "?" : "" + Math.round(this.manaBefore - unit.getMana())) + " cooldown " + cooldown + " " + this.heard
					+ " order " + this.orderBefore + ">" + this.orderAfter;
		}

		/** What is against the rules, null when nothing is. */
		String wrong(final ContinuedGame game) {
			final String fault = ItemsInTheirEventsTest.fault(game, true);
			if (fault != null) {
				return fault;
			}
			final int uses = count("USE_ITEM");
			for (final JassGameEventsWar3 event : EVENTS) {
				final String name = event.name().substring(18);
				if ((count(name) > 1) && (this.act != Act.AGAIN)) {
					return name + " " + count(name) + " times";
				}
			}
			if (count("SPELL_CHANNEL") != count("SPELL_ENDCAST")) {
				return "begun and not ended";
			}
			// A cast a script stops in the channel event finishes without its effect.
			if ((count("SPELL_FINISH") > count("SPELL_EFFECT")) && !((this.act == Act.STOP) && this.event.equals("SPELL_CHANNEL"))) {
				return "finished without effect";
			}
			if (this.act == Act.NOTHING) {
				if (uses != count("SPELL_EFFECT")) {
					return "effect " + count("SPELL_EFFECT") + " times, used " + uses + " times";
				}
				final int had = this.stock == Stock.TWO || this.stock == Stock.COOLING ? 2 : this.stock == Stock.NONE ? 0 : 1;
				final int left = charges(game);
				if ((this.stock == Stock.LAST) && (uses == 1) ? left != -1 : left != Math.max(0, had - uses)) {
					if (!((this.stock == Stock.NONE) && (uses == 1) && (left == -1)) && (this.state != State.ILLUSION)
							&& (this.state != State.DEAD)) {
						return "charges " + left + " after " + uses + " uses";
					}
				}
			}
			return null;
		}
	}

	/** One of each way an item's ability works. */
	private static final Set<Use> KINDS = EnumSet.of(Use.HEAL, Use.RESTORE, Use.REGENERATE, Use.FIGURE, Use.RAISE, Use.PORTAL,
			Use.WARD, Use.PAIN, Use.DRAIN, Use.WAIT, Use.WAIT_AIMED, Use.TRANSMUTE_GOLD);
	private final StringBuilder faults = new StringBuilder();
	private int faultCount;

	private void fault(final String what) {
		if (this.faultCount++ < 12) {
			this.faults.append(what).append('\n');
		}
	}

	private void noFaults() {
		assertEquals("", this.faults.toString(), this.faultCount + " faults");
	}

	/** Plays the scene and gives what the use came to: its events, the charges left and whether it cools down. */
	private String play(final Scene scene, final String what) throws IOException {
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo((scene.way == Way.QUEUED) || (scene.fate == Fate.FAR) ? 200 : 140);
		final String wrong = scene.wrong(game);
		if (wrong != null) {
			fault(what + ": " + wrong + " " + scene.result(game));
		}
		// The cooldown goes with the item, and UnitUseItem starts it whether or not the use comes about.
		final String played = scene.outcome(game);
		final boolean tellsCooldown = (scene.count("SPELL_EFFECT") > 0) && (scene.charges(game) >= 0);
		game.close();
		return tellsCooldown ? played : played.replace(" cools", "").replace(" ready", "");
	}

	@Test
	void anItemUsedByHandByAScriptOrByAComputerPlayerDoesTheSame() throws IOException {
		for (final Use use : Use.values()) {
			for (final State state : State.values()) {
				if (!KINDS.contains(use) && !EnumSet.of(State.ILLUSION, State.POLYMORPHED).contains(state)) {
					continue;
				}
				String byHand = null;
				for (final Way way : Way.values()) {
					if ((way == Way.QUEUED) && (state != State.FREE) || (way == Way.COMPUTER) && !KINDS.contains(use)) {
						continue;
					}
					final Scene scene = new Scene(use, way);
					scene.state = state;
					final String played = play(scene, use + " " + state + " " + way);
					if (byHand == null) {
						byHand = played;
					}
					// Measured on 1.29: a script's use is refused by a paused unit.
					else if (!byHand.equals(played)
							&& !((state == State.PAUSED) && ((way == Way.COMPUTER) || (way == Way.SCRIPT)))) {
						fault(use + " " + state + " " + way + ": " + played + ", by hand " + byHand);
					}
				}
			}
		}
		noFaults();
	}

	@Test
	void anItemUsedInAChannelEndsItAndLeavesTheHeroWithoutAnOrder() throws IOException {
		for (final Use use : KINDS) {
			for (final Way way : new Way[] { Way.HAND, Way.SCRIPT }) {
				final Scene scene = new Scene(use, way) {
					@Override
					void before(final int step, final ContinuedGame game) {
						if (step == 20) {
							hero(game).setMana(100);
							game.order(hero(game), "Xdrn", OrderIds.drain, game.unit("x001", 1, 0).getHandleId(), false);
						}
						else if (step == 50) {
							assertTrue(hero(game).getCurrentBehavior().isChanneling());
						}
						super.before(step, game);
					}
				};
				final ContinuedGame game = new ContinuedGame(scene);
				game.playTo(51);
				final CUnit unit = scene.hero(game);
				assertEquals(OrderIds.drain, scene.orderBefore, use + " " + way);
				game.playTo(130);
				if (scene.count("SPELL_EFFECT") > 0) {
					assertEquals(0, unit.getCurrentOrderId(), use + " " + way + " " + scene.heard);
					assertFalse(unit.getCurrentBehavior().isChanneling(), use + " " + way);
				}
				else {
					fault(use + " " + way + " not used");
				}
				game.close();
			}
		}
		noFaults();
	}

	@Test
	void anItemUsedInTheCastPointOfASpellEndsTheSpell() throws IOException {
		for (final Use use : KINDS) {
			for (final Way way : new Way[] { Way.HAND, Way.SCRIPT }) {
				for (final boolean drain : new boolean[] { false, true }) {
					final String what = use + " " + way + (drain ? " drain" : " finger");
					final CBehavior[] cast = new CBehavior[1];
					final Scene scene = new Scene(use, way) {
						@Override
						void before(final int step, final ContinuedGame game) {
							if (step == 45) {
								hero(game).setMana(100);
								game.order(hero(game), drain ? "Xdrn" : "Xfin", drain ? OrderIds.drain : OrderIds.fingerofdeath,
										game.unit("x001", 1, 0).getHandleId(), false);
							}
							else if (step == 50) {
								cast[0] = hero(game).getCurrentBehavior();
								assertTrue(cast[0].isInCastTime(), what);
							}
							else if ((step == 53) && (hero(game).getCurrentBehavior() == cast[0])) {
								fault(what + " goes on");
							}
							super.before(step, game);
						}
					};
					final ContinuedGame game = new ContinuedGame(scene);
					game.playTo(130);
					final CUnit unit = scene.hero(game);
					if (scene.count("SPELL_EFFECT") != 1) {
						fault(what + " " + scene.heard);
					}
					else if (unit.getCurrentOrderId() != 0) {
						fault(what + " leaves the order " + unit.getCurrentOrderId());
					}
					game.close();
				}
			}
		}
		noFaults();
	}

	@Test
	void anItemIsPaidForOnceWhateverItHasLeft() throws IOException {
		for (final Use use : Use.values()) {
			for (final Stock stock : KINDS.contains(use) ? Stock.values() : new Stock[] { Stock.LAST }) {
				final String[] played = new String[2];
				for (final Way way : new Way[] { Way.HAND, Way.SCRIPT }) {
					final Scene scene = new Scene(use, way);
					scene.stock = stock;
					played[way.ordinal()] = play(scene, use + " " + stock + " " + way);
				}
				if (!played[0].equals(played[1])) {
					fault(use + " " + stock + ": by hand " + played[0] + ", by a script " + played[1]);
				}
				if ((stock == Stock.COOLING) && played[0].contains("EFFECT")) {
					fault(use + " used while it cools down");
				}
				if ((stock != Stock.COOLING) && (stock != Stock.NONE) && !played[0].contains("USE_ITEM")) {
					fault(use + " " + stock + " not used");
				}
			}
		}
		noFaults();
	}

	@Test
	void whatAScriptDoesInTheEventsOfAUseLeavesNoHalfUse() throws IOException {
		for (final Use use : KINDS) {
			for (final JassGameEventsWar3 event : EVENTS) {
				for (final Act act : Act.values()) {
					// The same spell cast again inside its own events is a matter of spells, not of items.
					if ((act == Act.NOTHING) || (act == Act.AGAIN)) {
						continue;
					}
					final Scene scene = new Scene(use, Way.HAND);
					scene.act = act;
					scene.event = event.name().substring("EVENT_PLAYER_UNIT_".length());
					scene.stock = (act.ordinal() % 2) == 0 ? Stock.TWO : Stock.LAST;
					play(scene, use + " " + act + " in " + scene.event);
				}
			}
		}
		noFaults();
	}

	@Test
	void aTargetThatIsLostLeavesNoHalfUse() throws IOException {
		for (final Use use : KINDS) {
			if (use.aim == Aim.NONE) {
				continue;
			}
			for (final Fate fate : Fate.values()) {
				for (final int step : new int[] { 49, 52 }) {
					final Scene scene = new Scene(use, Way.HAND);
					scene.fate = fate;
					scene.fateStep = step;
					play(scene, use + " " + fate + " " + step);
				}
			}
		}
		noFaults();
	}

	/** A cast that begins in the step in which the walk to its target ends. */
	@Test
	void aSpellWhoseTargetWasOutOfReachEndsLikeAnyOther() throws IOException {
		for (final Use use : new Use[] { Use.PAIN, Use.SOUL, Use.PURGE, Use.PORTAL }) {
			final Scene scene = new Scene(use, Way.HAND);
			scene.fate = Fate.FAR;
			scene.fateStep = 49;
			final String played = play(scene, use.name());
			assertEquals("SPELL_ENDCAST", played.replaceAll(".*(SPELL_ENDCAST).*", "$1"), use + " " + played);
		}
		noFaults();
	}

	@Test
	void theItemThatRaisesTheDeadIsPaidForAsTheyRise() throws IOException {
		for (final Way way : Way.values()) {
			final Scene scene = new Scene(Use.RAISE, way);
			final ContinuedGame game = new ContinuedGame(scene);
			game.playTo(48);
			final int before = game.game.getUnits().size();
			game.playTo(80);
			assertEquals(before + 1, game.game.getUnits().size(), "" + way);
			assertEquals("SPELL_CHANNEL SPELL_CAST SPELL_EFFECT SPELL_FINISH SPELL_ENDCAST USE_ITEM 1 cools",
					scene.outcome(game), "" + way);
			game.close();
		}
	}

	@Test
	void aCarriedItemOfGoldLumberOrRegenerationCostsWhatItsAbilitySays() throws IOException {
		for (final Use use : new Use[] { Use.TRANSMUTE_GOLD, Use.LUMBER, Use.REGENERATE }) {
			for (final Way way : Way.values()) {
				final Scene scene = new Scene(use, way);
				final ContinuedGame game = new ContinuedGame(scene);
				game.playTo(52);
				assertEquals(7, Math.round(scene.manaBefore - scene.hero(game).getMana()), use + " " + way);
				assertEquals("SPELL_CHANNEL SPELL_CAST SPELL_EFFECT SPELL_FINISH SPELL_ENDCAST USE_ITEM 1 cools",
						scene.outcome(game), use + " " + way);
				assertEquals(use == Use.TRANSMUTE_GOLD ? 30 : 0, game.game.getPlayer(0).getGold());
				assertEquals(use == Use.LUMBER ? 30 : 0, game.game.getPlayer(0).getLumber());
				game.close();
			}
		}
	}

	/** Measured on 1.29: the channel an item ends has its end event before the events of the item. */
	@Test
	void anItemUsedDuringAChannelEndsItBeforeItsOwnEvents() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Use use : Use.values()) {
			if ((use.aim != Aim.NONE) || (use == Use.WAIT)) {
				continue;
			}
			final Scene scene = new Scene(use, Way.SCRIPT) {
				@Override
				void before(final int step, final ContinuedGame game) {
					if (step == 30) {
						hero(game).setMana(100);
						game.order(hero(game), "Xdrn", OrderIds.drain, game.unit("x001", 1, 0).getHandleId(), false);
					}
					super.before(step, game);
				}
			};
			final ContinuedGame game = new ContinuedGame(scene);
			game.playTo(49);
			game.said.clear();
			game.playTo(70);
			final StringBuilder events = new StringBuilder();
			for (final String line : game.said) {
				final String[] words = line.split(" ");
				if (words[1].contains("_SPELL_")) {
					events.append(words[1].replaceAll(".*_SPELL_", "")).append(' ')
							.append(new War3ID(Integer.parseInt(words[3]))).append(", ");
				}
			}
			if (!events.toString().equals("ENDCAST Xdrn, CHANNEL AIuu, CAST AIuu, EFFECT AIuu, FINISH AIuu, ENDCAST AIuu, ")) {
				wrong.append('\n').append(use).append(": ").append(events);
			}
			game.close();
		}
		assertEquals("", wrong.toString());
		noFaults();
	}

	@Test
	void aScrollOfTownPortalWaitsForItsCooldownGroup() throws IOException {
		final Scene scene = new Scene(Use.PORTAL, Way.HAND);
		scene.stock = Stock.COOLING;
		assertEquals("2", play(scene, "while it cools down"));
		noFaults();
	}

	@Test
	void aRandomItemThatFindsNoItemLeavesTheOldOne() throws IOException {
		final Scene scene = new Scene(Use.CHANGE_ITEM, Way.HAND) {
			@Override
			String items() {
				return super.items().replace("pickRandom=1", "pickRandom=0");
			}
		};
		play(scene, "none to choose");
		noFaults();
	}

	@Test
	void aUseGoesOnAfterALoad() throws IOException {
		for (final Use use : KINDS) {
			final String differences = ContinuedGame.differences(new Scene(use, Way.HAND), 51, 80, 3, 100);
			if (!differences.isEmpty()) {
				fault(use + ": " + differences);
			}
		}
		noFaults();
	}

	/** Who gets a power up. */
	private enum Taker {
		FREE, FULL, UNIT, NO_INVENTORY, WALKING, ATTACKING, CHANNELLING, STUNNED, ASLEEP, PAUSED, DEAD, ILLUSION, TWO
	}

	private static final class PowerUp extends Scene {
		private final Taker taker;
		private final boolean fetched;
		private final StringBuilder got = new StringBuilder();
		private int powerUp;
		private String before;
		private float lifeBefore;

		private PowerUp(final Use use, final Taker taker, final boolean fetched) {
			super(use, Way.HAND);
			this.taker = taker;
			this.fetched = fetched;
			for (final State each : State.values()) {
				if (each.name().equals(taker.name())) {
					this.state = each;
				}
			}
		}

		@Override
		String items() {
			return super.items() + "[xiup]\nHP=75\nLevel=1\nabilList=AIuu\nusable=1\nclass=PowerUp\npowerup=1\nuses=1\nperishable=1\n";
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if ((this.powerUp == 0) || !what.startsWith("EVENT_PLAYER_UNIT_")) {
				return;
			}
			if (said[0].contains("SPELL") ? said[2].equals("" + War3ID.fromString("AIuu").getValue())
					: said[2].equals("" + this.powerUp)) {
				this.got.append(said[0].substring("EVENT_PLAYER_UNIT_".length())).append(' ');
			}
		}

		private CUnit taker(final ContinuedGame game) {
			return this.taker == Taker.NO_INVENTORY ? game.unit("x001", 0, 0) : hero(game);
		}

		/** What a power up can change of its taker, without the bit of life that comes back by itself. */
		private String has(final ContinuedGame game) {
			final CUnit unit = taker(game);
			return (unit.getLife() > (this.lifeBefore + 40)) + " " + unit.getAbilities().size() + " "
					+ (unit.getHeroData() == null ? "" : unit.getHeroData().getXp() + " " + unit.getHeroData().getStrength().getCurrent())
					+ " " + game.game.getPlayer(0).getGold() + " " + game.game.getUnits().size();
		}

		@Override
		void use(final ContinuedGame game) {
			final CUnit unit = taker(game);
			if (this.taker == Taker.FULL) {
				for (int i = 0; i < 6; i++) {
					game.call("UnitAddItem", unit, game.game.createItem(War3ID.fromString("xi01"), 1000, 1000));
				}
			}
			final CItem made = game.game.createItem(War3ID.fromString("xiup"), 1040, 1000);
			this.powerUp = made.getHandleId();
			this.lifeBefore = unit.getLife();
			this.before = has(game);
			if (this.taker == Taker.TWO) {
				final CUnit other = game.unit("Xh02", 0, 0);
				other.setPointAndCheckUnstuck(1080, 1000, game.game);
				game.order(other, "AIn2", OrderIds.getitem, this.powerUp, false);
			}
			if (this.fetched) {
				game.order(unit, "AInv", OrderIds.getitem, this.powerUp, false);
			}
			else {
				game.call("UnitAddItem", unit, made);
			}
		}

		/** Whether it lies, what its taker's events were and whether it did anything. */
		private String outcomeOfPowerUp(final ContinuedGame game) {
			final CItem made = (CItem) game.game.getWidget(this.powerUp);
			return ((made == null) || made.isDead() ? "gone " : "lies ") + this.got
					+ (has(game).equals(this.before) ? "for nothing" : "for something");
		}
	}

	@Test
	void aPowerUpActsOnceOnWhoeverFetchesItOrIsGivenIt() throws IOException {
		for (final Use use : new Use[] { Use.HEAL, Use.TOME, Use.EXPERIENCE, Use.LEVEL, Use.TRANSMUTE_GOLD, Use.FIGURE, Use.TROLL,
				Use.WARD, Use.RAISE, Use.PAIN, Use.TINY, Use.INVULNERABLE }) {
			for (final Taker taker : Taker.values()) {
				final String[] played = new String[2];
				for (int i = 0; i < 2; i++) {
					if ((i == 1) && (taker == Taker.NO_INVENTORY)) {
						continue;
					}
					final PowerUp scene = new PowerUp(use, taker, i == 1);
					final ContinuedGame game = new ContinuedGame(scene);
					game.playTo(80);
					played[i] = scene.outcomeOfPowerUp(game);
					final String fault = ItemsInTheirEventsTest.fault(game, true);
					if (fault != null) {
						fault(use + " " + taker + ": " + fault);
					}
					for (final String event : scene.got.toString().trim().split(" ")) {
						if (scene.got.indexOf(event) != scene.got.lastIndexOf(event)) {
							fault(use + " " + taker + ": " + played[i]);
						}
					}
					game.close();
				}
				final boolean cannotFetch = EnumSet.of(Taker.STUNNED, Taker.ASLEEP, Taker.PAUSED, Taker.DEAD, Taker.ILLUSION)
						.contains(taker);
				if (taker == Taker.NO_INVENTORY) {
					if (!played[0].equals("lies for nothing")) {
						fault(use + " without an inventory: " + played[0]);
					}
				}
				else if (cannotFetch ? !played[1].equals("lies for nothing") : !played[0].equals(played[1])) {
					fault(use + " " + taker + ": given " + played[0] + ", fetched " + played[1]);
				}
				else if (!cannotFetch && (use != Use.PAIN) && (taker != Taker.UNIT)
						&& !played[1].endsWith("for something")) {
					fault(use + " " + taker + ": " + played[1]);
				}
			}
		}
		noFaults();
	}

	/** An order of a script in the pick up event is not lost to the end of the walk to the item. */
	@Test
	void aUnitOrderedOnAsItPicksAnItemUpGoes() throws IOException {
		final Scene scene = new Scene(Use.HEAL, Way.HAND) {
			private int lying;

			@Override
			void whileSaid(final String what, final ContinuedGame game) {
				if (what.equals("EVENT_PLAYER_UNIT_PICKUP_ITEM " + this.hero + " " + this.lying)) {
					hero(game).order(game.game, OrderIds.move, new AbilityPointTarget(700, 700));
				}
			}

			@Override
			void use(final ContinuedGame game) {
				this.lying = game.game.createItem(War3ID.fromString("xiu4"), 1300, 1000).getHandleId();
				game.order(hero(game), "AInv", OrderIds.getitem, this.lying, false);
			}
		};
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(160);
		assertEquals(700, scene.hero(game).getX(), 20);
		assertEquals(700, scene.hero(game).getY(), 20);
		game.close();
	}
}
