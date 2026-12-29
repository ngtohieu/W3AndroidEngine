package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerDamagePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * One unit kills another, from the order to the decay of the body, while a script interferes inside the events of just
 * that. Whatever it does, a unit dies once and is paid for once, nothing that left the game strikes or is struck, no
 * missile stays in the air and the attacker can strike the next one.
 */
class AttackInItsEventsTest {
	static final int BOUNTY = 10;
	private static final int EXPERIENCE = 40;
	/** The step the attacker is ordered at another enemy, long after the first is dead. */
	static final int NEXT = 130;
	static final int END = 190;
	/** How deep a script's hits stand in the events of each other. */
	private static final int NESTED = 20;

	/** The attackers, each with the type of unit that attacks that way. */
	enum Kind {
		MELEE("x0a1"), AT_ONCE("x0a2"), INSTANT("x0a3"), MISSILE("x0a4"), ARTILLERY("x0a5"), GROUND("x0a5"), LINE("x0a6"),
		BOUNCE("x0a7"), SPLASH("x0a8"), TOWER("x0b1"), ILLUSION("x0a1"), SPELL("x0a9"), OVER_TIME("x0aa"), ON_HERO("x0a1"), SHELL_ON_HERO("x0a5"),
		CHASE("x0a1"), CHASE_AT_ONCE("x0a2");

		private final String type;

		Kind(final String type) {
			this.type = type;
		}

		private boolean isAttack() {
			return (this != SPELL) && (this != OVER_TIME);
		}

		private boolean isChase() {
			return (this == CHASE) || (this == CHASE_AT_ONCE);
		}

		private boolean isMissile() {
			return !((this == MELEE) || (this == AT_ONCE) || (this == INSTANT) || (this == ILLUSION) || (this == ON_HERO) || isChase());
		}
	}

	enum Act {
		NOTHING, KILL, REMOVE, HIDE, PAUSE, GIVE, OTHER_TYPE, INVULNERABLE, MOVE_FAR, STUN, NO_ATTACK, NO_ITEM, NO_LIFE,
		FULL_LIFE, HURT, REVIVE, HURT_ON, BLAST_ON
	}

	enum Whom {
		ATTACKER, TARGET, BYSTANDER, HERO
	}

	static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER, JassGameEventsWar3.EVENT_PLAYER_UNIT_ATTACKED,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, JassGameEventsWar3.EVENT_PLAYER_UNIT_DECAY,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM, JassGameEventsWar3.EVENT_PLAYER_HERO_LEVEL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CHANNEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST };
	private static final String ACQUIRED = JassGameEventsWar3.EVENT_UNIT_ACQUIRED_TARGET.name();

	static class Fight extends ContinuedGame.Story {
		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER.replace("cool1=1.4", "cool1=0.5").replace("dmgpt1=0.4", "dmgpt1=0.2")
					.replace("backSw1=0.4", "backSw1=0.2") + "\nabilList=AInv\nbountyplus=" + BOUNTY + "\nregenHP=0\n";
			final String missile = "\nrangeN1=700\nMissilespeed=700\nweapTp1=";
			final String area = "\nFarea1=50\nHarea1=100\nQarea1=200\nHfact1=0.5\nQfact1=0.2\nsplashTargs1=ground";
			final String caster = "\nweapsOn=0\nacquire=0\nmanaN=400\nmana0=400\nabilList=AInv,";
			final String hero = String.join("\n", man, "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR", "manaN=100",
					"Propernames=First", "nameCount=1", "weapsOn=0", "");
			return String.join("\n", "[x0a1]", man, "[x0a2]", man.replace("dmgpt1=0.2", "dmgpt1=0"), "[x0a3]", man,
					"rangeN1=700", "weapTp1=instant", "[x0a4]", man, missile + "missile\nMissileHoming=1", "[x0a5]", man,
					missile + "artillery" + area, "[x0a6]", man,
					missile + "mline\nspillDist1=300\nspillRadius1=60\ndamageLoss1=0.2\nsplashTargs1=ground", "[x0a7]", man,
					missile + "mbounce\nMissileHoming=1\ntargCount1=3\nFarea1=400\ndamageLoss1=0.3", "[x0a8]", man,
					missile + "msplash\nMissileHoming=1" + area, "[x0a9]", man, caster + "AHtb", "[x0aa]", man,
					caster + "ANab", "[x0b1]", man.replace("movetp=foot", ""), "isbldg=1", missile + "missile\nMissileHoming=1",
					"[x0e1]", man, "HP=20", "acquire=0", "[x0e2]", man, "HP=60", "acquire=0", "[x0e3]", man, "HP=300",
					"weapsOn=0", "acquire=0", "[x0c1]", man, "cool1=0.7", "[Xh01]", hero);
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nabilList=AIde\nclass=Permanent\nLevel=1\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AIde]", "code=AIde", "levels=1", "DataA1=0", "[AHtb]", "code=AHtb", "levels=1",
					"Rng1=1000", "Dur1=1", "HeroDur1=1", "Cost1=5", "Cool1=0", "DataA1=100", "Missilespeed=700",
					"MissileHoming=1", "targs1=ground,enemy,neutral", "BuffID1=BPSE", "[ANab]", "code=ANab", "levels=1",
					"Rng1=1000", "Dur1=2", "HeroDur1=2", "Cost1=5", "Cool1=0", "DataD1=12", "DataE1=5", "DataF1=0.5",
					"Area1=200", "Missilespeed=700", "MissileHoming=1", "targs1=ground,enemy,neutral", "BuffID1=BNab");
		}

		@Override
		String misc() {
			return String.join("\n", "GrantNormalXP=" + EXPERIENCE, "GrantHeroXP=" + EXPERIENCE, "GrantHeroXPFormulaA=0", "GrantHeroXPFormulaB=0",
					"GrantHeroXPFormulaC=" + EXPERIENCE,  "NeedHeroXP=15", "NeedHeroXPFormulaB=15",
					"NeedHeroXPFormulaA=1", "NeedHeroXPFormulaC=0", "GrantNormalXPFormulaA=0", "GrantNormalXPFormulaB=0",
					"GrantNormalXPFormulaC=" + EXPERIENCE, "MaxHeroLevel=30", "HeroExpRange=9000", "DecayTime=1",
					"BoneDecayTime=1", "HeroFactorXP=100");
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(String.join("\n", "globals", "trigger heard = null", "endglobals",
					"native KillUnit takes unit u returns nothing", "native UnitAddItem takes unit u, item i returns boolean",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native SetUnitInvulnerable takes unit u, boolean b returns nothing",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native UnitRemoveItem takes unit u, item i returns nothing",
					"native SetWidgetLife takes widget w, real r returns nothing",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
					"native ConvertAttackType takes integer i returns attacktype",
					"native ConvertDamageType takes integer i returns damagetype",
					"native UnitDamageTarget takes unit u, widget w, real r, boolean a, boolean b, attacktype t, damagetype d, weapontype s returns boolean",
					"native GetEventDamageSource takes nothing returns unit", "native GetAttacker takes nothing returns unit",
					"native GetKillingUnit takes nothing returns unit", "function OnEvent takes nothing returns nothing",
					"local unit other = GetEventDamageSource()", "if other == null then", "set other = GetAttacker()", "endif",
					"if other == null then", "set other = GetKillingUnit()", "endif",
					"call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())) + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(other)))",
					"endfunction", "function main takes nothing returns nothing", "set heard = CreateTrigger()",
					"call TriggerAddAction(heard, function OnEvent)", ""));
			for (final JassGameEventsWar3 event : EVENTS) {
				for (int player = 0; player < 3; player++) {
					script.append("call TriggerRegisterPlayerUnitEvent(heard, Player(").append(player)
							.append("), ConvertPlayerUnitEvent(").append(event.getEventId()).append("), null)\n");
				}
			}
			return script.append("endfunction\n").toString();
		}
	}

	static class Scene extends Fight {
		final Kind kind;
		final String event;
		private final int time;
		final Act act;
		final Whom whom;
		int heard;
		/** The step of the act, and which event of that step it was in. */
		int actStep = -1;
		private int actInStep;
		private ContinuedGame heardGame;
		private int heardStep;
		private int heardInStep;
		/** Set for games that go the way of an earlier one: what the story remembers is then that game's. */
		boolean repeats;
		int repeatedActs;
		/** How many of the script's own hits stand in each other. */
		private int nested;
		boolean acted;
		private boolean acting;
		private final int[] kills = new int[3];
		final int[] ids = new int[Whom.values().length];
		private int nextId;
		private final Map<Integer, String> names = new LinkedHashMap<>();
		private final Map<Integer, Integer> deaths = new LinkedHashMap<>();
		final Set<String> died = new HashSet<>();
		private final Set<Integer> gone = new HashSet<>();
		private final Set<Integer> revived = new HashSet<>();
		private final List<String> faults = new ArrayList<>();
		private boolean attackerWorks = true;

		Scene(final Kind kind, final String event, final int time, final Act act, final Whom whom) {
			this.kind = kind;
			this.event = event;
			this.time = time;
			this.act = act;
			this.whom = whom;
		}

		CUnit put(final ContinuedGame game, final String name, final String type, final int owner, final float x,
				final float y) {
			final CUnit unit = ShopsInTheirEventsTest.put(game, type, owner, x, y);
			name(unit, name);
			unit.addEvent(game.game.getGlobalScope(), (Trigger) game.global("heard"),
					JassGameEventsWar3.EVENT_UNIT_ACQUIRED_TARGET);
			return unit;
		}

		/** The id may be that of a unit that has left the game. */
		private void name(final CUnit unit, final String name) {
			this.names.put(unit.getHandleId(), name);
			this.deaths.remove(unit.getHandleId());
			this.gone.remove(unit.getHandleId());
		}

		CUnit of(final ContinuedGame game, final Whom whom) {
			return find(game, this.ids[whom.ordinal()]);
		}

		private static CUnit find(final ContinuedGame game, final int id) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getHandleId() == id) {
					return unit;
				}
			}
			return null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 3; i++) {
					game.game.getPlayer(i).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
				}
				final CUnit attacker = put(game, "attacker", this.kind.type, 0, 1100, 1100);
				final CUnit target = put(game, "target", this.kind.name().endsWith("ON_HERO") ? "Xh01" : "x0e1", 1, this.kind.isMissile() || this.kind.isChase() ? 1400 : 1190,
						1100);
				final CUnit bystander = put(game, "bystander", "x0e2", 1, target.getX() + 60, 1100);
				final CUnit hero = put(game, "hero", "Xh01", 0, 600, 1100);
				put(game, "other hero", "Xh01", 0, 600, 1300);
				final CUnit[] all = { attacker, target, bystander, hero };
				if (target.isHero()) {
					target.setLife(game.game, 20);
				}
				for (int i = 0; i < all.length; i++) {
					this.ids[i] = all[i].getHandleId();
				}
				for (int i = 0; i < 3; i++) {
					final CItem item = game.game.createItem(War3ID.fromString("xi01"), all[i].getX(), all[i].getY());
					game.call("UnitAddItem", all[i], item);
				}
				if (this.kind == Kind.ILLUSION) {
					attacker.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
				}
			}
			if ((step == 3) && !this.event.equals(ACQUIRED)) {
				attack(game, of(game, Whom.ATTACKER), of(game, Whom.TARGET));
			}
			if (((step == 30) || (step == 60)) && !this.kind.isAttack()) {
				final CUnit attacker = of(game, Whom.ATTACKER);
				final CUnit target = of(game, Whom.TARGET);
				if ((attacker != null) && !attacker.isDead() && (target != null) && !target.isDead()) {
					attack(game, attacker, target);
				}
			}
			if (step == END) {
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if (!unit.isDead()) {
						unit.setPaused(true, game.game);
					}
				}
			}
			if (step == NEXT) {
				final CUnit attacker = of(game, Whom.ATTACKER);
				this.attackerWorks = (attacker != null) && !attacker.isDead() && !attacker.isPaused() && !attacker.isHidden();
				if (this.attackerWorks) {
					for (final CUnit unit : new ArrayList<>(game.game.getUnitsIncludingNew())) {
						if ((unit != attacker) && !unit.isDead() && (unit.getAbilities().size() > 0) && !unit.isHero()) {
							unit.setPaused(true, game.game);
						}
					}
					final CUnit next = game.place("x0e3", 2, attacker.getX() + (this.kind.isMissile() ? 250 : 90),
							attacker.getY());
					name(next, "next");
					this.nextId = next.getHandleId();
					attack(game, attacker, next);
				}
			}
		}

		private void attack(final ContinuedGame game, final CUnit attacker, final CUnit at) {
			if (attacker.getFirstAbilityOfType(
					CAbilityAttack.class) == null
					&& this.kind.isAttack()) {
				return;
			}
			if (this.kind == Kind.GROUND) {
				if (attacker.getTypeId().toString().equals(this.kind.type)) {
					game.order(attacker, "CAbilityAttack", OrderIds.attackground, at.getX(), at.getY(), false);
				}
				else {
					game.order(attacker, "CAbilityAttack", OrderIds.attack, at.getHandleId(), false);
				}
			}
			else if (this.kind.isAttack()) {
				game.order(attacker, "CAbilityAttack", OrderIds.attack, at.getHandleId(), false);
			}
			else if (attacker.getTypeId().toString().equals(this.kind.type)) {
				game.order(attacker, this.kind == Kind.SPELL ? "AHtb" : "ANab",
						this.kind == Kind.SPELL ? OrderIds.thunderbolt : OrderIds.acidbomb, at.getHandleId(), false);
			}
		}

		private static boolean isGone(final ContinuedGame game, final CUnit unit) {
			return (unit == null) || unit.isRemovedFromGame() || game.game.isRemovalPending(unit);
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if (!said[0].equals("event")) {
				return;
			}
			final int heard = Integer.parseInt(said[1]);
			final JassGameEventsWar3 event = Arrays.stream(JassGameEventsWar3.values())
					.filter(one -> one.getHandleId() == heard).findFirst().orElseThrow();
			hear(game, event, Integer.parseInt(said[2]), Integer.parseInt(said[3]));
			if (this.nested > 0) {
				final CUnit hurt = of(game, this.whom);
				if ((this.nested < NESTED) && (hurt != null) && (event == JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED)) {
					act(game, hurt);
				}
				if (!this.repeats) {
					return;
				}
			}
			if (!event.name().equals(this.event)) {
				return;
			}
			final int step = game.game.getGameTurnTick();
			this.heardInStep = (step == this.heardStep) && (game == this.heardGame) ? this.heardInStep + 1 : 1;
			this.heardStep = step;
			this.heardGame = game;
			if (this.repeats) {
				if ((step == this.actStep) && (this.heardInStep == this.actInStep)) {
					this.repeatedActs++;
					act(game, of(game, this.whom));
				}
				return;
			}
			if (this.acted || (++this.heard < this.time) || (step >= NEXT)) {
				return;
			}
			final CUnit unit = of(game, this.whom);
			if (unit == null) {
				return;
			}
			this.acted = true;
			this.actStep = step;
			this.actInStep = this.heardInStep;
			this.acting = true;
			act(game, unit);
			this.acting = false;
		}

		private void hear(final ContinuedGame game, final JassGameEventsWar3 event, final int unitId, final int otherId) {
			final String name = this.names.get(unitId);
			final CUnit unit = find(game, unitId);
			final String other = this.names.get(otherId);
			final CUnit source = find(game, otherId);
			switch (event) {
			case EVENT_PLAYER_UNIT_DEATH:
				this.died.add(name);
				if ((this.deaths.merge(unitId, 1, Integer::sum) > 1) && !this.revived.remove(unitId)) {
					this.faults.add(name + " died again");
				}
				// One brought back by the events of its death still has died.
				if (!unit.isDead() && !this.revived.contains(unitId)) {
					this.faults.add(name + " has a death event, but is alive");
				}
				if ((source != null) && !unit.isIllusion() && (source.getPlayerIndex() != unit.getPlayerIndex())) {
					this.kills[source.getPlayerIndex()]++;
				}
				break;
			case EVENT_PLAYER_UNIT_ATTACKED:
			case EVENT_PLAYER_UNIT_DAMAGING:
			case EVENT_PLAYER_UNIT_DAMAGED:
				if (this.gone.contains(unitId)) {
					this.faults.add(event.name() + " of the removed " + name);
				}
				// A unit killed while it is told of a hit still hears that it took it.
				if (unit.isDead() && (event != JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED)) {
					this.faults.add(event.name() + " of the dead " + name);
				}
				if (!this.acting && ((event == JassGameEventsWar3.EVENT_PLAYER_UNIT_ATTACKED)
						|| (!this.kind.isMissile() && (event == JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING)))) {
					if (this.gone.contains(otherId)) {
						this.faults.add(event.name() + " by the removed " + other);
					}
					else if ((source != null) && source.isDead() && this.kind.isAttack()) {
						this.faults.add(event.name() + " by the dead " + other);
					}
					else if ((source != null) && (source.isPaused() || source.isStunnedBySpell()
							|| (source.getFirstAbilityOfType(CAbilityAttack.class) == null))) {
						this.faults.add(event.name() + " by the held " + other);
					}
				}
				break;
			case EVENT_PLAYER_UNIT_SPELL_ENDCAST:
				// The cast a script removes its caster in still ends.
				break;
			case EVENT_PLAYER_UNIT_DROP_ITEM:
				// A removed one still drops its items; what an illusion held is gone after that.
				break;
			default:
				if (this.gone.contains(unitId)) {
					this.faults.add(event.name() + " of the removed " + name);
				}
				break;
			}
		}

		void act(final ContinuedGame game, final CUnit unit) {
			final CSimulation simulation = game.game;
			switch (this.act) {
			case KILL:
				game.call("KillUnit", unit);
				break;
			case REMOVE:
				if (!unit.isDead()) {
					unit.beginBehavior(simulation, unit.getStopBehavior(), true);
				}
				this.gone.add(unit.getHandleId());
				simulation.removeUnit(unit);
				break;
			case HIDE:
				game.call("ShowUnit", unit, false);
				break;
			case PAUSE:
				game.call("PauseUnit", unit, true);
				break;
			case GIVE:
				game.call("SetUnitOwner", unit, simulation.getPlayer(1 - unit.getPlayerIndex()), true);
				break;
			case OTHER_TYPE:
				unit.setTypeId(simulation, War3ID.fromString("x0c1"), true);
				break;
			case INVULNERABLE:
				game.call("SetUnitInvulnerable", unit, true);
				break;
			case MOVE_FAR:
				game.call("SetUnitPosition", unit, 3000f, 3000f);
				break;
			case STUN:
				unit.add(simulation, new CBuffStun(simulation.getHandleIdAllocator().createId(),
						War3ID.fromString("BPSE"), 1));
				break;
			case NO_ATTACK:
				game.call("UnitRemoveAbility", unit, War3ID.fromString("Aatk").getValue());
				break;
			case NO_ITEM:
				if ((unit.getInventoryData() != null) && (unit.getInventoryData().getItemInSlot(0) != null)) {
					game.call("UnitRemoveItem", unit, unit.getInventoryData().getItemInSlot(0));
				}
				break;
			case NO_LIFE:
				game.call("SetWidgetLife", unit, 0f);
				break;
			case FULL_LIFE:
				game.call("SetWidgetLife", unit, 1000f);
				break;
			case HURT:
				unit.damage(simulation, of(game, unit.getHandleId() == this.ids[0] ? Whom.TARGET : Whom.ATTACKER),
						new CGenericDamageFlags(false, false),
						CAttackType.CHAOS,
						CDamageType.UNIVERSAL, "WHOKNOWS", 1000);
				break;
			case HURT_ON:
				this.nested++;
				unit.damage(simulation, of(game, unit.getHandleId() == this.ids[0] ? Whom.TARGET : Whom.ATTACKER),
						new CGenericDamageFlags(false, false), CAttackType.CHAOS, CDamageType.UNIVERSAL, "WHOKNOWS", 7);
				this.nested--;
				break;
			case BLAST_ON:
				final CUnit blaster = of(game, unit.getHandleId() == this.ids[0] ? Whom.TARGET : Whom.ATTACKER);
				if (blaster != null) {
					this.nested++;
					new CTimerDamagePoint(blaster, unit.getX(), unit.getY(), 200, 7, false, false, CAttackType.CHAOS,
							CDamageType.UNIVERSAL, "WHOKNOWS").damage(simulation);
					this.nested--;
				}
				break;
			case REVIVE:
				if (unit.isDead()) {
					this.revived.add(unit.getHandleId());
					if (unit.isHero()) {
						game.call("ReviveHero", unit, 900f, 900f, false);
					}
					else {
						unit.resurrect(simulation);
					}
				}
				break;
			default:
				break;
			}
		}

		List<String> wrong(final ContinuedGame game) {
			final List<String> wrong = new ArrayList<>(this.faults);
			int experience = 0;
			for (int i = 0; i < 3; i++) {
				final int killed = game.game.getPlayer(i).getScore(CPlayerScore.UNITS_KILLED)
						+ game.game.getPlayer(i).getScore(CPlayerScore.STRUCT_RAZED);
				final int gold = game.game.getPlayer(i).getGold();
				if (gold != (killed * BOUNTY)) {
					wrong.add("gold " + gold + " for " + killed + " kills of player " + i);
				}
				// The event names no killer that has left the game.
				if ((killed != this.kills[i]) && (this.act != Act.GIVE) && (this.act != Act.REMOVE)) {
					wrong.add(killed + " kills counted for " + this.kills[i] + " of player " + i);
				}
			}
			for (int i = 0; i < 2; i++) {
				int food = 0;
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if ((unit.getPlayerIndex() == i) && !unit.isDead() && !unit.isIllusion()) {
						food += unit.getUnitType().getFoodUsed();
					}
				}
				if (food != game.game.getPlayer(i).getFoodUsed()) {
					wrong.add("food " + game.game.getPlayer(i).getFoodUsed() + " used instead of " + food);
				}
			}
			for (final int id : this.revived) {
				if ((find(game, id) == null) && !this.gone.contains(id)) {
					wrong.add("a revived one is gone");
				}
			}
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				final String name = this.names.get(unit.getHandleId());
				if (unit.isHero()) {
					experience += unit.getHeroData().getXp();
				}
				if (unit.isDead() && (unit.getCurrentBehavior() != null) && (this.act != Act.STUN)) {
					wrong.add("the dead " + name + " does something");
				}
				if (unit.isDead() && !this.deaths.containsKey(unit.getHandleId())) {
					wrong.add(name + " is dead without a death event");
				}
				if (!unit.isDead() && this.deaths.containsKey(unit.getHandleId())
						&& !this.revived.contains(unit.getHandleId())) {
					wrong.add(name + " died and is alive");
				}
				if (!unit.isDead() && (unit.getLife() <= 0)) {
					wrong.add(name + " lives on nothing");
				}
			}
			final int byHeroesPlayer = game.game.getPlayer(0).getScore(CPlayerScore.UNITS_KILLED)
					+ game.game.getPlayer(0).getScore(CPlayerScore.STRUCT_RAZED);
			if ((experience != (byHeroesPlayer * EXPERIENCE)) && (this.whom != Whom.HERO) && (this.kind != Kind.TOWER)
					&& !this.kind.name().endsWith("ON_HERO")) {
				wrong.add("experience " + experience + " for " + byHeroesPlayer + " kills");
			}
			final CUnit next = find(game, this.nextId);
			if ((next == null) && (this.nextId != 0)) {
				wrong.add("the next one is gone");
			}
			if ((next != null) && this.attackerWorks && !next.isDead() && (next.getLife() == next.getMaximumLife())
					&& !((this.act == Act.NO_ATTACK) && (this.whom == Whom.ATTACKER))
					&& (this.kind.isAttack() || !((this.act == Act.OTHER_TYPE) && (this.whom == Whom.ATTACKER)))) {
				wrong.add("the attacker leaves the next one alone");
			}
			return wrong;
		}
	}

	@Test
	void undisturbedTheTargetDiesOnceAndIsPaidFor() throws IOException {
		final List<String> found = new ArrayList<>();
		for (final Kind kind : Kind.values()) {
			final Scene scene = new Scene(kind, "none", 1, Act.NOTHING, Whom.TARGET);
			final ContinuedGame game = new ContinuedGame(scene);
			game.playTo(END);
			for (final String fault : scene.wrong(game)) {
				found.add(kind + ": " + fault);
			}
			if (!scene.died.contains("target")) {
				found.add(kind + ": the target is alive");
			}
		}
		assertEquals("", String.join("\n", found));
	}

	private static String faults(final Scene... scenes) throws IOException {
		final StringBuilder report = new StringBuilder();
		for (final Scene scene : scenes) {
			final ContinuedGame game = new ContinuedGame(scene);
			game.playTo(END);
			assertTrue(scene.acted);
			for (final String fault : scene.wrong(game)) {
				report.append(scene.kind).append(' ').append(scene.act).append(' ').append(scene.whom).append(": ")
						.append(fault).append('\n');
			}
		}
		return report.toString();
	}

	@Test
	void aUnitRemovedInTheEventsOfAHitTakesNoMorePartInIt() throws IOException {
		assertEquals("", faults(
				new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING.name(), 1, Act.REMOVE, Whom.TARGET),
				new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING.name(), 2, Act.REMOVE, Whom.ATTACKER),
				new Scene(Kind.BOUNCE, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING.name(), 2, Act.REMOVE, Whom.BYSTANDER),
				new Scene(Kind.LINE, ACQUIRED, 3, Act.REMOVE, Whom.BYSTANDER),
				new Scene(Kind.SPELL, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT.name(), 1, Act.REMOVE, Whom.TARGET),
				new Scene(Kind.OVER_TIME, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED.name(), 2, Act.REMOVE, Whom.TARGET)));
	}

	@Test
	void anOrderDoesNotBeginForAUnitThatItsEventsEndedOrDisarmed() throws IOException {
		assertEquals("", faults(
				new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.name(), 1, Act.NO_ATTACK, Whom.ATTACKER),
				new Scene(Kind.GROUND, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER.name(), 1, Act.NO_ATTACK, Whom.ATTACKER),
				new Scene(Kind.OVER_TIME, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.name(), 2, Act.REMOVE, Whom.ATTACKER)));
	}

	@Test
	void aStunInTheEventsOfAnOrderHoldsTheUnitAndEnds() throws IOException {
		assertEquals("", faults(
				new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.name(), 1, Act.STUN, Whom.ATTACKER),
				new Scene(Kind.INSTANT, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.name(), 1, Act.STUN, Whom.ATTACKER),
				new Scene(Kind.TOWER, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.name(), 1, Act.KILL, Whom.ATTACKER)));
	}

	/** Stunned and sent away in the events of its order, whichever comes first, a unit walks off when the stun ends. */
	@Test
	void anOrderGivenWithAStunAsItsBlowBeginsIsWhatTheUnitDoesAfterIt() throws IOException {
		for (final boolean stunFirst : new boolean[] { true, false }) {
			final Scene scene = new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_ATTACKED.name(), 1, Act.STUN,
					Whom.ATTACKER) {
				@Override
				void act(final ContinuedGame game, final CUnit unit) {
					if (stunFirst) {
						super.act(game, unit);
					}
					new CPlayerUnitOrderExecutor(game.game, 0).issuePointOrder(unit.getHandleId(),
							unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.move, 700, 900, false);
					if (!stunFirst) {
						super.act(game, unit);
					}
				}
			};
			final String what = stunFirst ? "stun first" : "order first";
			final ContinuedGame game = new ContinuedGame(scene);
			game.playTo(65);
			final CUnit attacker = game.unit("x0a1", 0, 0);
			assertTrue(scene.acted, what);
			assertTrue(Math.hypot(attacker.getX() - 700, attacker.getY() - 900) < 200,
					what + ": " + attacker.getX() + ", " + attacker.getY());
			assertTrue(!scene.died.contains("target"), what);
		}
	}

	@Test
	void stunnedAgainAsItsOrderBeginsAtTheEndOfAStunItWaits() throws IOException {
		final Scene scene = new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.name(), 1,
				Act.STUN, Whom.ATTACKER) {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == 2) {
					game.unit("x0a1", 0, 0).add(game.game, new CBuffStun(
							game.game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1));
				}
			}
		};
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(40);
		assertTrue(scene.acted);
		assertTrue(game.unit("x0a1", 0, 0).isStunnedBySpell());
		assertEquals(OrderIds.stunned, game.unit("x0a1", 0, 0).getCurrentBehavior().getHighlightOrderId());
		game.playTo(END);
		assertEquals(List.of(), scene.wrong(game));
		assertTrue(scene.died.contains("target"));
	}

	@Test
	void anAttackerPausedInTheStepOfItsHitDoesNotHit() throws IOException {
		assertEquals("", faults(
				new Scene(Kind.AT_ONCE, JassGameEventsWar3.EVENT_PLAYER_UNIT_ATTACKED.name(), 1, Act.PAUSE, Whom.ATTACKER),
				new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING.name(), 2, Act.PAUSE, Whom.ATTACKER)));
	}

	@Test
	void aUnitBroughtBackByTheEventsOfItsDeathIsFed() throws IOException {
		assertEquals("", faults(
				new Scene(Kind.MELEE, JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM.name(), 2, Act.REVIVE, Whom.BYSTANDER),
				new Scene(Kind.ON_HERO, JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM.name(), 1, Act.REVIVE, Whom.TARGET)));
	}

	@Test
	void aGameSavedAroundTheActGoesOnTheSame() throws IOException {
		final StringBuilder report = new StringBuilder();
		int scenes = 0;
		int turn = 0;
		for (final Kind kind : Kind.values()) {
			for (final Act act : Act.values()) {
				// one event and one unit for each, taken in turns; the first that the scene comes to
				for (int tries = 0; tries < (EVENTS.length * 3); tries++) {
					final String event = EVENTS[turn % EVENTS.length].name();
					final Whom whom = Whom.values()[turn % 3];
					turn++;
					final Scene scene = new Scene(kind, event, 1, act, whom);
					new ContinuedGame(scene).playTo(NEXT);
					if (!scene.acted) {
						continue;
					}
					scene.repeats = true;
					scenes++;
					final int first = Math.max(2, scene.actStep - 1);
					final String differences = ContinuedGame.differences(scene, first, first + 6, 2, NEXT + 30);
					// the whole game, the one never saved and the one loaded from before the act
					assertEquals(3, scene.repeatedActs, kind + " " + event + " " + act + " " + whom + differences);
					if (!differences.isEmpty()) {
						report.append(kind).append(' ').append(event).append(' ').append(act).append(' ').append(whom)
								.append(": ").append(differences);
					}
					break;
				}
			}
		}
		assertEquals("", report.toString());
		assertEquals(Kind.values().length * Act.values().length, scenes);
	}

	@Test
	void whateverAScriptDoesADeathIsOneDeath() throws IOException {
		final List<String> events = new ArrayList<>();
		for (final JassGameEventsWar3 event : EVENTS) {
			events.add(event.name());
		}
		events.add(ACQUIRED);
		final List<String> wrong = new ArrayList<>();
		int scenes = 0;
		for (final Kind kind : Kind.values()) {
			for (final String event : events) {
				// Up to the act every scene goes the way of the undisturbed one.
				final Scene undisturbed = new Scene(kind, event, 1000, Act.NOTHING, Whom.TARGET);
				new ContinuedGame(undisturbed).playTo(NEXT);
				final int times = Math.min(3, undisturbed.heard);
				for (final Whom whom : Whom.values()) {
					for (final Act act : Act.values()) {
						for (int time = 1; time <= times; time++) {
							final Scene scene = new Scene(kind, event, time, act, whom);
							final String name = kind + " " + event + " " + time + " " + act + " " + whom;
							try {
								final ContinuedGame game = new ContinuedGame(scene);
								game.playTo(END);
								if (!scene.acted) {
									break;
								}
								scenes++;
								for (final String fault : scene.wrong(game)) {
									wrong.add(name + ": " + fault);
								}
								game.playTo(END + 60);
								if (!game.game.getProjectiles().isEmpty()) {
									wrong.add(name + ": a missile flies on");
								}
							}
							catch (final RuntimeException | StackOverflowError e) {
								wrong.add(name + ": " + e + " at " + e.getStackTrace()[0] + " " + e.getStackTrace()[1]);
							}
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
		assertTrue(scenes > 3000, "only " + scenes + " scenes came about");
	}
}
