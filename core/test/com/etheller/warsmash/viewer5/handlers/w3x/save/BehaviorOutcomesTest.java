package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * What the abilities of the behaviour files do, in the numbers of made-up data: every value of the caster, of a friend,
 * of a foe and of what is made, with how long it lasts. A change of a file that changes one of them shows here.
 */
class BehaviorOutcomesTest {
	private static final String SUMMONED = "v0s1";
	private static final String BAG = "Vh01";
	private static final int USE = 40;
	private static final int END = 260;

	private static final class World extends BehaviorSpells {
		private final String id;
		private final String[] data;
		/** Orders given at a step. */
		private final Map<Integer, Runnable> later = new HashMap<>();
		/** The effects shown, how often each. */
		private final Map<String, Integer> effects = new TreeMap<>();

		World(final String id, final String data) {
			super(id, PARTNERS.getOrDefault(id, id.equals("AIlb") ? "AIlp" : id.equals("AIpb") ? "Apo2" : "Aply"));
			this.id = id;
			this.data = data.split(" ");
		}

		@Override
		String units() {
			// One blow of ten each, no luck, and nobody looks for a fight.
			return super.units().replaceAll("(?m)^dice1=.*$", "dice1=1").replaceAll("(?m)^sides1=.*$", "sides1=1")
					.replaceAll("(?m)^dmgplus1=.*$", "dmgplus1=9").replaceAll("(?m)^acquire=.*$", "acquire=0").replaceAll("(?m)^regenHP=.*$", this.id.equals("AUau") ? "regenHP=1" : "regenHP=0").replaceAll("(?m)^regenMana=.*$", this.id.equals("AIrm") ? "regenMana=1" : "regenMana=0")
					.replaceAll("(?m)^def=.*$", "def=0").replace("abilList=Afak", "abilList=Afak\nrangeN1=500\nweapTp1=msplash\nMissilespeed=900")
					.replace("abilList=Arbr", "abilList=Arbr\nupgrades=Rorb").replace("abilList=AIlb", "abilList=AIlb,AIlp").replace("abilList=AIpb", "abilList=AIpb,Apo2")
					.replaceAll("(?m)^cool1=.*$", "cool1=1000")
					+ type(SUMMONED, "type=summoned", "weapsOn=0", "regenHP=0") + type(BAG, "abilList=AInv", "race=human", "STR=22", "AGI=13", "INT=17", "Primary=STR",
							"Propernames=First", "nameCount=1", "regenHP=0") + type("v0m1", "race=critters", "tilesets=*");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			final Runnable order = this.later.remove(step);
			if (order != null) {
				order.run();
			}
		}

		@Override
		void shown(final String method, final Object[] args) {
			if (method.contains("SpellEffect")) {
				String id = "";
				String type = "";
				for (final Object arg : args) {
					id = arg instanceof War3ID ? arg.toString() : id;
					type = arg instanceof CEffectType ? arg.toString().toLowerCase(Locale.ROOT) : type;
				}
				this.effects.merge("effect " + id + " " + type, 1, Integer::sum);
			}
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nLevel=1\nclass=Permanent\nuses=1\nperishable=1\nabilList=" + this.id
					+ "\n[xi02]\nHP=75\nLevel=1\nclass=Permanent\nprio=1\npickRandom=1\n";
		}

		@Override
		String upgrades() {
			return "[Rorb]\nmaxlevel=1\n";
		}

		@Override
		String misc() {
			return "FrostMoveSpeedDecrease=0.4\nFrostAttackSpeedDecrease=0.3";
		}

		@Override
		String abilities() {
			final StringBuilder own = new StringBuilder();
			final String text = super.abilities();
			final int start = text.indexOf("[" + this.id + "]\n");
			final int end = text.indexOf("\n[", start);
			String mine = end < 0 ? text.substring(start) : text.substring(start, end);
			for (final String field : this.data) {
				if (!field.isEmpty()) {
					final String[] pair = field.split("=");
					final String name = pair[0].length() == 1 ? "Data" + pair[0] : pair[0];
					mine = mine.replaceAll("(?m)^" + name + "1=.*$\n?", "") + "\n" + name + "1=" + pair[1];
				}
			}
			own.append(text, 0, start).append(mine).append(end < 0 ? "" : text.substring(end));
			return own + "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n";
		}
	}

	/** A magic buff for the dispels to take, with nothing to it. */
	private static final class Mark extends CBuffTimed {
		private final boolean positive;

		private Mark(final ContinuedGame game, final String id, final boolean positive) {
			super(game.game.getHandleIdAllocator().createId(), War3ID.fromString(id), War3ID.fromString(id), 60);
			this.positive = positive;
		}

		@Override
		protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		}

		@Override
		protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		}

		@Override
		public boolean isTimedLifeBar() {
			return false;
		}

		@Override
		public boolean isPositive() {
			return this.positive;
		}

		@Override
		public boolean isDispellable() {
			return true;
		}

		@Override
		public boolean isMagic() {
			return true;
		}
	}

	/** One value of a unit over time. */
	private static final class Change {
		private static final int TOLD = 5;
		private final String before;
		private final List<String> values = new ArrayList<>();
		private final List<Integer> steps = new ArrayList<>();

		private Change(final String before) {
			this.before = before;
		}

		private void add(final String value, final int step) {
			if ((value != null) && !value.equals(this.values.isEmpty() ? this.before : this.values.get(this.values.size() - 1))) {
				this.values.add(value);
				this.steps.add(step);
			}
		}

		/** Each value and how long it held. */
		@Override
		public String toString() {
			final StringBuilder told = new StringBuilder(this.before);
			final int last = this.values.size() - 1;
			if (last > TOLD) {
				return told.append(" > ").append(this.values.get(0)).append(" .. ").append(this.values.get(last)).append(" in ").append(last + 1)
						.append(" changes, ").append(seconds(this.steps.get(last) - this.steps.get(0))).toString();
			}
			for (int i = 0; i <= last; i++) {
				told.append(i == 0 ? " > " : " " + seconds(this.steps.get(i) - this.steps.get(i - 1)) + " > ").append(this.values.get(i));
			}
			return told.toString();
		}
	}

	private static Map<String, String> values(final CUnit unit) {
		final Map<String, String> values = new LinkedHashMap<>();
		if (unit.isDead()) {
			values.put("dead", "true");
			return values;
		}
		final Map<String, String> state = BehaviorSpells.state(unit);
		values.put("dead", "false");
		values.put("type", unit.getTypeId().toString());
		values.put("life", number(unit.getLife()));
		values.put("mana", number(unit.getMana()));
		values.put("max life", number(unit.getMaximumLife()));
		values.put("max mana", number(unit.getMaximumMana()));
		values.put("armor", number(Float.parseFloat(state.get("defenseState.currentDefense"))));
		values.put("speed", number(unit.getSpeed()));
		final CUnitAttack attack = unit.getUnitSpecificAttacks().isEmpty() ? null : unit.getUnitSpecificAttacks().get(0);
		values.put("damage", attack == null ? "" : number(attack.getTotalBaseDamage() + attack.getTotalTemporaryDamageBonus()));
		values.put("attack rate", attack == null ? "" : number(attack.getTotalAttackSpeedPercent()));
		values.put("states", state.get("stateModBuffs"));
		final StringBuilder buffs = new StringBuilder();
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				buffs.append(buffs.length() == 0 ? "" : " ").append(ability.getAlias());
			}
		}
		values.put("buffs", buffs.toString());
		values.put("detects", state.get("visibility.detectorLevels"));
		return values;
	}

	private static String number(final float value) {
		final String text = String.format(Locale.ROOT, "%.2f", value);
		return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
	}

	private static final class Scene {
		private final String id;
		private final String how;
		private final World world;
		private final ContinuedGame game;
		private final Map<CUnit, String> names = new LinkedHashMap<>();
		private final CUnit caster;
		private final CUnit friend;
		private final CUnit foe;
		private final CUnit far;
		private final CItem item;
		private final Map<CUnit, Map<String, Change>> changes = new LinkedHashMap<>();
		private final Map<CUnit, Integer> made = new LinkedHashMap<>();
		private final Map<CUnit, Integer> gone = new HashMap<>();
		private int stepsSeen = 0;
		private int stepsOfFalseTime = 0;
		private float falseTime;
		private final StringBuilder told = new StringBuilder();

		private Scene(final String id, final String how, final String data) throws IOException {
			this.id = id;
			this.how = how;
			this.world = new World(id, data);
			this.game = new ContinuedGame(this.world);
			final String partner = BehaviorSpells.PARTNERS.get(id);
			this.caster = place(is("carries") ? BAG : BehaviorSpells.caster(id), 0, 1000, 1000, "caster");
			this.friend = place(partner == null ? BehaviorSpells.PLAIN : BehaviorSpells.caster(partner), 0, 1100, 1000, "friend");
			this.foe = place(BehaviorSpells.PLAIN, 1, 1000, 1100, "foe");
			if (is("summoned") || is("beside")) {
				place(is("beside") ? BehaviorSpells.PLAIN : SUMMONED, 1, 1000, 1200, "second foe");
			}
			this.far = this.game.place(BehaviorSpells.PLAIN, 0, 3500, 3500);
			this.item = is("item") || is("carries") ? this.game.game.createItem(War3ID.fromString("xi01"), 1050, 950) : null;
		}

		private boolean is(final String what) {
			return (" " + this.how + " ").contains(" " + what + " ");
		}

		private CUnit place(final String type, final int player, final float x, final float y, final String name) {
			final CUnit unit = this.game.place(type, player, x, y);
			this.names.put(unit, name);
			return unit;
		}

		private String played() {
			this.game.playTo(2);
			prepare();
			this.game.playTo(USE);
			for (final CUnit unit : this.names.keySet()) {
				final Map<String, Change> of = new LinkedHashMap<>();
				values(unit).forEach((key, value) -> of.put(key, new Change(value)));
				this.changes.put(unit, of);
			}
			if (is("has")) {
				tellWhatTheyHave();
			}
			use();
			for (int step = USE + 1; step <= END; step++) {
				this.game.playTo(step);
				look(step);
			}
			tell();
			return this.told.toString().trim();
		}

		private void prepare() {
			final CPlayer player = this.game.game.getPlayer(0);
			player.setGold(1000);
			player.setLumber(1000);
			player.setFoodCapCeiling(100);
			player.setFoodCap(100);
			for (final CUnit unit : this.names.keySet()) {
				unit.setLife(this.game.game, 5000);
				unit.setMana(500);
			}
			this.far.setLife(this.game.game, 5000);
			this.far.setMana(500);
			if (is("corpse")) {
				place(BehaviorSpells.PLAIN, 1, 900, 1000, "corpse").kill(this.game.game);
			}
			if (is("weak")) {
				this.foe.setLife(this.game.game, 8);
			}
			if (is("blessed")) {
				for (final CUnit unit : new CUnit[] { this.friend, this.foe }) {
					unit.add(this.game.game, new Mark(this.game, "Bbad", false));
					unit.add(this.game.game, new Mark(this.game, "Bgud", true));
				}
			}
			if (is("carries")) {
				this.caster.getInventoryData().giveItem(this.game.game, this.caster, this.item, false);
			}
		}

		/** What an ability gives without being used, against a unit it does not reach. */
		private void tellWhatTheyHave() {
			final Map<String, String> plain = values(this.far);
			this.names.forEach((unit, name) -> values(unit).forEach((key, value) -> {
				if (!value.equals(plain.get(key)) && !key.equals("type")) {
					this.told.append(name).append(" has ").append(key).append(' ').append(value).append("; ");
				}
			}));
		}

		private void use() {
			if (is("researches")) {
				this.told.append(this.world.effects.size()).append(" effects before; ");
				this.game.game.getPlayer(0).setTechResearchedByScript(this.game.game, War3ID.fromString("Rorb"), 1);
			}
			else if (is("hexed")) {
				final CUnit hexer = this.game.place(BehaviorSpells.HEXER, 1, 1200, 900);
				this.game.playTo(USE + 1);
				for (final int step : new int[] { 0, 50, 100 }) {
					this.world.later.put(USE + 2 + step, () -> this.game.order(hexer, "xply", OrderIds.polymorph, this.caster.getHandleId(), false));
				}
			}
			else if (is("dies")) {
				this.caster.kill(this.game.game);
			}
			else if (is("attacks")) {
				this.world.orders.add(() -> {
					final CAbility ability = BehaviorSpells.ability(this.caster, this.id);
					if (ability instanceof AbilityBuilderActiveAbility) {
						this.game.order(this.caster, this.id, ((AbilityBuilderActiveAbility) ability).getAutoCastOnOrderId(), false);
					}
					this.game.order(this.caster, "CAbilityAttack", OrderIds.attack, this.foe.getHandleId(), false);
				});
			}
			else if (is("item")) {
				this.world.orders.add(() -> this.game.order(this.caster, this.id,
						((AbilityBuilderActiveAbility) BehaviorSpells.ability(this.caster, this.id)).getUICastOrderId(), this.item.getHandleId(), false));
			}
			else if (this.id.equals("AIrd")) {
				// Raise Dead takes no body whose death animation still plays.
				this.world.later.put(USE + 45, () -> BehaviorSpells.order(this.game, this.caster, this.id, this.friend, false));
			}
			else if (!is("has")) {
				final CUnit target = is("foe") ? this.foe : is("self") ? this.caster : this.friend;
				this.world.orders.add(() -> BehaviorSpells.order(this.game, this.caster, this.id, target, false));
			}
			if (is("hit")) {
				final CUnit target = is("friend") ? this.friend : this.caster;
				this.world.later.put(USE + 20, () -> this.game.order(this.foe, "CAbilityAttack", OrderIds.attack, target.getHandleId(), false));
			}
			if (is("burnt")) {
				this.world.later.put(USE + 60, () -> this.caster.damage(this.game.game, this.foe, new CGenericDamageFlags(false, false), CAttackType.SPELLS,
						CDamageType.MAGIC, "", 100));
			}
		}

		private void look(final int step) {
			for (final CUnit unit : this.game.game.getUnitsIncludingNew()) {
				if ((unit != this.far) && !this.names.containsKey(unit) && !unit.getTypeId().toString().equals(BehaviorSpells.HEXER)) {
					this.made.putIfAbsent(unit, step);
				}
			}
			if (this.game.game.getPlayer(0).getFogOfWar().isVisible(this.game.game, this.game.game.getPathingGrid(), 100, 3900)) {
				this.stepsSeen++;
			}
			if (this.game.game.isFalseTimeOfDay()) {
				this.stepsOfFalseTime++;
				this.falseTime = this.game.game.getGameTimeOfDay();
			}
			for (final CUnit unit : this.names.keySet()) {
				if (unit.isRemovedFromGame()) {
					this.gone.putIfAbsent(unit, step);
					continue;
				}
				final Map<String, String> now = values(unit);
				this.changes.get(unit).forEach((key, change) -> change.add(now.get(key), step));
			}
			for (final CUnit unit : this.made.keySet()) {
				if (unit.isDead() || unit.isRemovedFromGame()) {
					this.gone.putIfAbsent(unit, step);
				}
			}
		}

		private void tell() {
			this.names.forEach((unit, name) -> {
				this.changes.get(unit).forEach((key, change) -> {
					if (!change.values.isEmpty()) {
						this.told.append(name).append(' ').append(key).append(' ').append(change).append("; ");
					}
				});
				if (this.gone.containsKey(unit)) {
					this.told.append(name).append(" gone; ");
				}
			});
			final Map<String, Integer> kinds = new TreeMap<>();
			this.made.forEach((unit, step) -> kinds.merge(unit.getTypeId() + " of player " + unit.getPlayerIndex()
					+ (this.gone.containsKey(unit) ? " for " + seconds(this.gone.get(unit) - step) : ""), 1, Integer::sum));
			kinds.forEach((kind, count) -> this.told.append("made ").append(count).append(' ').append(kind).append("; "));
			if (this.stepsSeen > 0) {
				this.told.append("the map is seen for ").append(seconds(this.stepsSeen)).append("; ");
			}
			if (this.stepsOfFalseTime > 0) {
				this.told.append("it is ").append(number(this.falseTime)).append(" o'clock for ").append(seconds(this.stepsOfFalseTime)).append("; ");
			}
			if (this.item != null) {
				this.told.append("item ").append(this.item.isDead() ? "used up" : this.item.getTypeId()).append("; ");
			}
			this.world.effects.forEach((effect, count) -> this.told.append(count).append("x ").append(effect).append("; "));
		}
	}

	private static String seconds(final int steps) {
		return number(steps * 0.05f) + "s";
	}

	/** Each row: the ability, what happens, its data, what it does. */
	private static void does(final String... rows) throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (int i = 0; i < rows.length; i += 4) {
			final Scene scene = new Scene(rows[i], rows[i + 1], rows[i + 2]);
			try {
				final String told = scene.played();
				if (!told.equals(rows[i + 3])) {
					wrong.append('\n').append(rows[i]).append("\n was: ").append(rows[i + 3]).append("\n now: ").append(told);
				}
			}
			finally {
				scene.game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	@Test
	void summonsBringTheirUnits() throws IOException {
		does(//
				"Asod", "dies", "A=3 Dur=2", //
				"caster dead false > true; made 3 x001 of player 0 for 1.95s; 3x effect Bsod target;", //
				"Aspd", "dies", "A=2 Dur=3", //
				"caster dead false > true; made 2 x001 of player 0 for 2.95s; 2x effect Bspd target;", //
				"Assp", "dies", "A=4 Dur=2.5", //
				"caster dead false > true; made 4 x001 of player 0 for 2.45s; 4x effect Bssp target;", //
				"ANbs", "foe weak", "A=40 B=2 C=3 HeroDur=4 Dur=2", //
				"caster life 5000 > 4990; caster mana 500 > 490; foe dead false > true; foe buffs  > BNbs; made 2 x004 of player 0 for 3s; 1x effect ANbs caster; 1x effect ANbs target; 1x effect BNbs target; 2x effect CNbs target;", //
				"AIrd", "corpse", "A=2 B=1 Dur=3", //
				"caster mana 500 > 490; corpse gone; made 2 x001 of player 0 for 3.05s; made 1 x001 of player 0 for 3s; 3x effect AIrd effect; 3x effect BIrd target;", //
				"Amec", "used", "A=2 Dur=3", //
				"caster mana 500 > 490; made 2 v0m1 of player 0 for 3s; 1x effect Amec caster; 1x effect Amec effect; 2x effect Amec target; 2x effect Bmec target;", //
				"AIpm", "friend", "Dur=3", //
				"caster mana 500 > 490; made 1 x004 of player 0; 1x effect AIpm caster; 1x effect AIpm effect;", //
				"ANto", "friend", "Dur=3", //
				"caster mana 500 > 490; made 1 x004 of player 0 for 3s; 1x effect ANto caster; 1x effect ANto effect; 1x effect BNto target;", //
				"Aeye", "friend", "Dur=3", //
				"caster mana 500 > 490; made 1 x004 of player 0 for 3s; 1x effect Aeye caster; 1x effect Aeye effect; 1x effect Beye target;", //
				"Ahwd", "friend", "Dur=3", //
				"caster mana 500 > 490; made 1 x004 of player 0 for 3s; 1x effect Ahwd caster; 1x effect Ahwd effect; 1x effect Bhwd target;", //
				"Asta", "friend", "Dur=8 A=1 B=100 C=250 D=1.5 E=0", //
				"caster mana 500 > 490; caster states [] > [STUN ] 2s > []; caster buffs  > Bsta 2s > ; friend states [] > [STUN ] 2s > []; friend buffs  > Bsta 2s > ; foe states [] > [STUN ] 2s > []; foe buffs  > Bsta 2s > ; made 1 x004 of player 0 for 3s; 1x effect Asta caster; 1x effect Asta effect; 3x effect Bsta target; 1x effect Bstt target;");
	}

	@Test
	void dispelsTakeBuffsAndMana() throws IOException {
		does(//
				"Adtn", "foe blessed summoned", "A=70 B=30", //
				"caster dead false > true; friend mana 500 > 430; friend buffs Bbad Bgud > ; foe mana 500 > 430; foe buffs Bbad Bgud > ; second foe life 5000 > 4970; second foe mana 500 > 430; 1x effect Adtn caster; 1x effect Adtn effect; 1x effect Adtn special; 4x effect Adtn target; 2x effect Bbad target; 2x effect Bgud target;", //
				"AIdi", "foe blessed summoned", "A=70 B=30", //
				"caster life 5000 > 4990; caster mana 500 > 420; friend mana 500 > 430; friend buffs Bbad Bgud > ; foe life 5000 > 4990; foe mana 500 > 430; foe buffs Bbad Bgud > ; second foe life 5000 > 4970; second foe mana 500 > 430; 1x effect AIdi caster; 1x effect AIdi effect; 4x effect AIdi target; 2x effect Bbad target; 2x effect Bgud target;", //
				"Adch", "foe blessed summoned", "A=70 B=30", //
				"caster life 5000 > 4990; caster mana 500 > 420; friend mana 500 > 430; friend buffs Bbad Bgud > ; foe life 5000 > 4990; foe mana 500 > 430; foe buffs Bbad Bgud > ; second foe life 5000 > 4970; second foe mana 500 > 430; 1x effect Adch caster; 1x effect Adch effect; 4x effect Adch target; 2x effect Bbad target; 2x effect Bgud target;", //
				"Adis", "foe blessed summoned", "A=70 B=30", //
				"caster life 5000 > 4990; caster mana 500 > 420; friend mana 500 > 430; friend buffs Bbad Bgud > ; foe life 5000 > 4990; foe mana 500 > 430; foe buffs Bbad Bgud > ; second foe life 5000 > 4970; second foe mana 500 > 430; 1x effect Adis caster; 1x effect Adis effect; 4x effect Adis target; 2x effect Bbad target; 2x effect Bgud target;", //
				"Advm", "foe blessed summoned", "A=11 B=12 C=13 D=14 E=30 F=2", //
				"caster life 5000 > 5074 0.1s > 5098 0.25s > 5088; caster mana 500 > 490 0.15s > 570 0.1s > 596; friend buffs Bbad Bgud > ; foe life 5000 > 4990; foe buffs Bbad Bgud > ; second foe life 5000 > 4970; 1x effect Advm caster; 1x effect Advm effect; 3x effect Advm target; 2x effect Bbad target; 2x effect Bgud target;", //
				"AIdc", "foe blessed summoned", "A=70 B=30 C=2", //
				"caster life 5000 > 4990; caster mana 500 > 490; foe life 5000 > 4990 0.15s > 4980; foe mana 500 > 430; foe buffs Bbad Bgud > Bbad; second foe life 5000 > 4970; second foe mana 500 > 430; 1x effect AIdc caster; 1x effect AIdc target; 2x effect Bbad target; 2x effect Bgud target;", //
				"Aadm", "foe blessed summoned", "A=70 B=30", //
				"caster life 5000 > 4990; caster mana 500 > 490; foe life 5000 > 4990; foe mana 500 > 430; foe buffs Bbad Bgud > ; 1x effect Aadm target; 2x effect Bbad target; 2x effect Bgud target;");
	}

	@Test
	void formsChangeTheirUnit() throws IOException {
		does(//
				"ANrg", "self", "E=5 F=40", //
				"caster type y066 > z066 3.95s > y066; caster mana 500 > 490; caster armor 0 > 40 3.95s > 0; caster buffs  > BNrg 1.95s > ; 1x effect ANrg caster; 1x effect ANrg effect;", //
				"Aave", "self", "", //
				"caster type y109 > z109 3.95s > y109; caster mana 500 > 490 1.95s > 1000; caster buffs  > Bave 1.95s > ; 1x effect Aave caster; 1x effect Aave effect;", //
				"Acpf", "self", "", //
				"caster type y122 > z122 3.95s > y122; caster mana 500 > 490; caster states [ETHEREAL ] > [] 3.95s > [ETHEREAL ]; caster buffs  > Bcpf 1.95s > ; 1x effect Acpf caster; 1x effect Acpf effect;", //
				"Astn", "self", "E=6", //
				"caster type y195 > z195 3.95s > y195; caster life 5000 > 5000.3 .. 5023.68 in 79 changes, 3.9s; caster mana 500 > 490; caster buffs  > Bstn 1.95s > ; 1x effect Astn caster; 1x effect Astn effect;", //
				"Arav", "self", "", //
				"caster type y175 > z175 3.95s > y175; caster mana 500 > 490; caster buffs  > Brav 1.95s > ; 1x effect Arav caster; 1x effect Arav effect;");
	}

	@Test
	void aurasReachTheUnitsAround() throws IOException {
		does(//
				"AEah", "has hit", "A=0.5", //
				"caster has buffs BEah; friend has buffs BEah; foe has buffs BEah; caster life 5000 > 4990 0.75s > 4985; friend life 5000 > 4995; foe life 5000 > 4995 0.75s > 4985 0.15s > 4975; 1x effect AEah target; 2x effect BEah target;", //
				"AEar", "has", "A=0.5 B=1 C=1 D=0", //
				"caster has damage 14; caster has buffs BEar; friend has damage 14; friend has buffs BEar; foe has damage 14; foe has buffs BEar; 1x effect AEar target; 2x effect BEar target;", //
				"AHab", "has", "A=2 B=0", //
				"caster has mana 503.8; caster has buffs BHab; friend has mana 502.8; friend has buffs BHab; foe has mana 502.8; foe has buffs BHab; caster mana 503.8 > 503.9 .. 525.8 in 220 changes, 10.95s; friend mana 502.8 > 502.9 .. 524.8 in 220 changes, 10.95s; foe mana 502.8 > 502.9 .. 524.8 in 220 changes, 10.95s; 1x effect AHab target; 2x effect BHab target;", //
				"AIrm", "has", "A=2 B=0", //
				"caster has mana 505.7; caster has buffs BIrm; caster mana 505.7 > 505.85 .. 538.7 in 220 changes, 10.95s; friend mana 501.9 > 501.95 .. 512.9 in 220 changes, 10.95s; foe mana 501.9 > 501.95 .. 512.9 in 220 changes, 10.95s; 1x effect AIrm target; 1x effect BIrm target;", //
				"AUau", "has", "A=0.1 B=2", //
				"caster has life 5005.7; caster has speed 297; caster has buffs BUau; friend has life 5004.7; friend has speed 297; friend has buffs BUau; foe has life 5004.7; foe has speed 297; foe has buffs BUau; caster life 5005.7 > 5005.85 .. 5038.67 in 220 changes, 10.95s; friend life 5004.7 > 5004.85 .. 5037.67 in 220 changes, 10.95s; foe life 5004.7 > 5004.85 .. 5037.67 in 220 changes, 10.95s; 1x effect AUau target; 2x effect BUau target;", //
				"AUav", "has attacks", "A=0.5", //
				"caster has buffs BUav; friend has buffs BUav; foe has buffs BUav; caster life 5000 > 5005 0.6s > 4995; friend life 5000 > 5005; foe life 5000 > 4990 0.6s > 4995 0.8s > 4985; 1x effect AUav target; 2x effect BUav target;", //
				"Aabr", "has", "A=0.01 B=1", //
				"caster has life 5171; caster has buffs Babr; friend has life 5126; friend has buffs Babr; foe has life 5126; foe has buffs Babr; caster life 5171 > 5175.5 .. 6161 in 220 changes, 10.95s; friend life 5126 > 5130.5 .. 6116 in 220 changes, 10.95s; foe life 5126 > 5130.5 .. 6116 in 220 changes, 10.95s; 1x effect Aabr target; 2x effect Babr target;", //
				"Aakb", "has", "A=0.5 B=1 C=1 D=0", //
				"caster has damage 14; caster has buffs Bakb; friend has damage 14; friend has buffs Bakb; foe has damage 14; foe has buffs Bakb; 1x effect Aakb target; 2x effect Bakb target;", //
				"Aarm", "has", "A=0.01 B=1", //
				"caster has mana 513.5; caster has buffs Barm; friend has mana 514; friend has buffs Barm; foe has mana 514; foe has buffs Barm; caster mana 513.5 > 514 .. 623.5 in 220 changes, 10.95s; friend mana 514 > 514.5 .. 624 in 220 changes, 10.95s; foe mana 514 > 514.5 .. 624 in 220 changes, 10.95s; 1x effect Aarm target; 2x effect Barm target;", //
				"Aasl", "has", "A=-0.2 B=-0.3", //
				"caster has speed 216; caster has attack rate 0.7; caster has buffs Basl; friend has speed 216; friend has attack rate 0.7; friend has buffs Basl; foe has speed 216; foe has attack rate 0.7; foe has buffs Basl; 1x effect Aasl target; 2x effect Basl target;", //
				"Aoar", "has", "A=0.01 B=1", //
				"caster has life 5121.5; caster has buffs Boar; friend has life 5126; friend has buffs Boar; foe has life 5126; foe has buffs Boar; caster life 5121.5 > 5126 .. 6111.5 in 220 changes, 10.95s; friend life 5126 > 5130.5 .. 6116 in 220 changes, 10.95s; foe life 5126 > 5130.5 .. 6116 in 220 changes, 10.95s; 1x effect Aoar target; 2x effect Boar target;", //
				"Arel", "has", "A=3", //
				"caster has life 5005.7; caster has buffs Brel; caster life 5005.7 > 5005.85 .. 5038.67 in 220 changes, 10.95s; 1x effect Arel target; 1x effect Brel target;");
	}

	@Test
	void passivesWork() throws IOException {
		does(//
				"Arbr", "has researches", "", //
				"0 effects before; 1x effect Arbr target;", //
				"APai", "has", "", //
				"", //
				"Agyb", "has", "", //
				"", //
				"Aimp", "has", "", //
				"", //
				"Asth", "has", "", //
				"", //
				"Aloc", "has", "", //
				"caster has states [HIDE_MINIMAP_ICON UNTARGETABLE UNSELECTABLE UNENUMERABLE INVULNERABLE MAGIC_IMMUNE ];", //
				"ACrn", "dies", "A=1.5", //
				"caster dead false > true 1.45s > false; caster life 5000 > 9000; 1x effect ACrn effect;", //
				"AIrc", "dies carries", "A=1.5 B=100 C=50", //
				"caster dead false > true 1.45s > false; caster life 5002.1 > 100 .. 110.45 in 191 changes, 9.5s; caster mana 501.62 > 50 .. 58.07 in 191 changes, 9.5s; item used up; 1x effect AIrc effect;", //
				"AIsr", "has hit burnt", "A=5 B=0.3", //
				"caster has damage 14; caster life 5000 > 4990 1.45s > 4920; foe life 5000 > 4985 0.15s > 4975; 1x effect AIsr target;", //
				"Abdt", "has", "A=4", //
				"caster has states [DETECTOR ]; caster has detects [1280 ]; 1x effect Abdt caster;", //
				"Adet", "has", "A=2", //
				"caster has states [DETECTOR ]; caster has detects [1282 ]; 1x effect Adet caster;", //
				"Adts", "has", "A=3", //
				"caster has states [DETECTOR ]; caster has detects [1407 ]; 1x effect Adts caster;", //
				"Aetl", "has hit", "", //
				"caster has states [ETHEREAL ];", //
				"Agyv", "has", "A=5", //
				"caster has states [DETECTOR ]; caster has detects [1280 ]; 1x effect Agyv caster;", //
				"ANss", "hexed", "", //
				"caster states [] > [POLYMORPHED ] 2.55s > []; caster buffs  > Bply 2.55s > ; friend life 5000 > 4990; friend states [] > [POLYMORPHED ] 2s > []; friend buffs  > Bply 2s > ; 2x effect ANss caster; 2x effect Bply target; 3x effect xply caster; 3x effect xply special;");
	}

	@Test
	void orbsAndArrowsStrikeOnce() throws IOException {
		does(//
				"AHca", "attacks", "A=7 B=0.2 C=0.3 D=0 Dur=2", //
				"caster life 5000 > 4990; caster mana 500 > 490; foe life 5000 > 4983 1.6s > 4973; foe speed 270 > 216 2s > 270; foe attack rate 1 > 0.7 2s > 1; foe buffs  > BHca 2s > ; 1x effect BHca target;", //
				"ANba", "attacks weak", "A=7 B=1 C=2 Dur=2", //
				"caster mana 500 > 490; foe dead false > true; made 1 x004 of player 0 for 2s; 1x effect BNba target; 1x effect CNba target;", //
				// The burst takes "enemy" from the unit that burnt, so it strikes the side of the caster.
				"ANia", "attacks weak beside", "A=7 B=60 C=20 D=9 E=150 F=0.2 Dur=2", //
				"caster life 5000 > 4991; caster mana 500 > 490; friend life 5000 > 4991; foe dead false > true; foe gone; 1x effect BNia target;", //
				"Afak", "attacks beside", "A=7 B=0.5 C=0.2 D=10 E=150 Area=200", //
				"caster life 5000 > 4991.5 0.55s > 4981.5 0.7s > 4971.5; caster mana 500 > 490; foe life 5000 > 4983 1.35s > 4973; second foe life 5000 > 4991.5;", //
				"AHfa", "attacks", "A=7", //
				"caster life 5000 > 4990; caster mana 500 > 490; foe life 5000 > 4983 1.4s > 4973;", //
				"AIDB", "has attacks", "A=5", //
				"caster has damage 14; caster has states [ENABLE_ATTACK ]; caster life 5000 > 4990; foe life 5000 > 4985 1.4s > 4975; 1x effect AIDB special; 1x effect AIDB target;", //
				"AIva", "has attacks", "A=0.5", //
				"caster life 5000 > 5005 0.6s > 4995; foe life 5000 > 4990 1.4s > 4980; 1x effect AIva special; 1x effect AIva target;", //
				"AIcb", "has attacks", "A=5 B=3 E=1 Dur=2", //
				"caster has damage 14; caster has states [ENABLE_ATTACK ]; caster life 5000 > 4990; foe life 5000 > 4982.46 1.4s > 4970.76; foe armor 0 > -3 2s > 0; foe buffs  > BIcb 2s > ; 1x effect AIcb special; 1x effect AIcb target; 1x effect BIcb target;", //
				"AIlb", "has attacks", "A=5 E=1", //
				"caster has damage 14; caster has states [ENABLE_ATTACK ]; caster life 5000 > 4990; caster mana 500 > 490; foe life 5000 > 4985 2.25s > 4975; foe speed 270 > 0 1s > 108 0.25s > 162 0.4s > 216 0.35s > 270; foe attack rate 1 > 0.2 0.85s > 0.4 0.4s > 0.6 0.4s > 0.8 0.35s > 1; foe states [] > [SNARED ] 1s > []; foe buffs  > BIlp BIlp 1s > BIlp 1s > ; 1x effect AIlb special; 1x effect AIlb target; 1x effect AIlp special; 1x effect BIlp target;", //
				"AIob", "has attacks", "A=5 E=1 Dur=2", //
				"caster has damage 14; caster has states [ENABLE_ATTACK ]; caster life 5000 > 4990; foe life 5000 > 4985 1.6s > 4975; foe speed 270 > 162 2s > 270; foe attack rate 1 > 0.7 2s > 1; foe buffs  > BIob 2s > ; 1x effect AIob special; 1x effect AIob target; 1x effect BIob target;", //
				"AIpb", "has attacks", "A=5 E=1 Dur=2", //
				"caster has damage 14; caster has states [ENABLE_ATTACK ]; caster life 5000 > 4990; foe life 5000 > 4985 0.05s > 4982 1s > 4979 0.55s > 4969; foe speed 270 > 189 2s > 270; foe attack rate 1 > 0.7 2s > 1; foe buffs  > Bpo2 Bpo2 2s > ; 1x effect AIpb special; 1x effect AIpb target; 1x effect Bpo2 target;", //
				"AIzb", "has attacks", "A=5 E=1 Dur=2", //
				"caster has damage 14; caster has states [ENABLE_ATTACK ]; caster life 5000 > 4990; foe life 5000 > 4985 3.4s > 4975; foe states [] > [STUN ] 2s > []; foe buffs  > BIzb 2s > ; 1x effect AIzb special; 1x effect AIzb target; 1x effect BIzb target;");
	}

	@Test
	void spellsWork() throws IOException {
		does(//
				"AIri", "item", "targs=item,ground", //
				"caster mana 500 > 490; item xi02;", //
				"ACtc", "used", "A=30 B=0 C=0.4 D=0.2 E=0 Dur=2", //
				"caster life 5000 > 4990; caster mana 500 > 490; foe life 5000 > 4970 1.45s > 4960 0.15s > 4950; foe speed 270 > 162 2s > 270; foe attack rate 1 > 0.8 2s > 1; foe buffs  > BCtc 2s > ; 1x effect ACtc caster; 1x effect ACtc effect; 1x effect BCtc target;", //
				"AUfa", "friend hit", "A=2 B=3 Dur=3", //
				"caster mana 500 > 490; friend life 5000 > 4991.53; friend armor 0 > 3 2s > 0; friend buffs  > BUfa 2s > ; foe life 5000 > 4990 0.15s > 4980; foe speed 270 > 162 3s > 270; foe attack rate 1 > 0.7 3s > 1; foe buffs  > Bfro 3s > ; 1x effect BUfa target; 1x effect Bfro target;", //
				"ANht", "used", "A=0.3 B=2 C=0 D=0 Dur=2", //
				"caster mana 500 > 490; caster armor 0 > -2 2s > 0; caster damage 9 > 7 2s > 9; caster buffs  > BNht 2s > ; friend armor 0 > -2 2s > 0; friend damage 9 > 7 2s > 9; friend buffs  > BNht 2s > ; foe armor 0 > -2 2s > 0; foe damage 9 > 7 2s > 9; foe buffs  > BNht 2s > ; 1x effect ANht caster; 1x effect ANht effect; 3x effect BNht target;", //
				"Acri", "foe", "A=0.4 B=0.3 C=0.2 Dur=2", //
				"caster life 5000 > 4991; caster mana 500 > 490; foe life 5000 > 4990 0.3s > 4980; foe speed 270 > 162 2s > 270; foe damage 9 > 8 2s > 9; foe attack rate 1 > 0.7 2s > 1; foe buffs  > Bcri 2s > ; 1x effect Acri caster; 1x effect Bcri target;", //
				"AIct", "used", "A=20 B=30", //
				"caster mana 500 > 490; it is 20.5 o'clock for 1.95s; 1x effect AIct effect;", //
				"AIre", "used", "A=30 B=5", //
				"caster life 5000 > 5030; caster mana 500 > 495; 1x effect AIre effect; 1x effect AIre target;", //
				"AIrv", "used", "Dur=2", //
				"caster mana 500 > 490; the map is seen for 2.4s; 1x effect AIrv effect;", //
				"AIvu", "used", "Dur=2", //
				"caster mana 500 > 490; caster states [] > [MAGIC_IMMUNE_TYPE INVULNERABLE ] 2s > []; caster buffs  > BIvu 2s > ; 1x effect AIvu effect; 1x effect AIvu target; 1x effect BIvu target;", //
				"ANbr", "used", "A=4 B=2 C=0 D=0 Dur=2", //
				"caster mana 500 > 490; caster armor 0 > 2 2s > 0; caster damage 9 > 13 2s > 9; caster buffs  > BNbr 2s > ; friend armor 0 > 2 2s > 0; friend damage 9 > 13 2s > 9; friend buffs  > BNbr 2s > ; foe armor 0 > 2 2s > 0; foe damage 9 > 13 2s > 9; foe buffs  > BNbr 2s > ; 1x effect ANbr caster; 1x effect ANbr effect; 3x effect BNbr target;", //
				"Aroa", "used", "A=0.3 B=2 C=0 D=0 Dur=2", //
				"caster mana 500 > 490; caster armor 0 > 2 2s > 0; caster damage 9 > 12 2s > 9; caster buffs  > Broa 2s > ; friend armor 0 > 2 2s > 0; friend damage 9 > 12 2s > 9; friend buffs  > Broa 2s > ; foe armor 0 > 2 2s > 0; foe damage 9 > 12 2s > 9; foe buffs  > Broa 2s > ; 1x effect Aroa caster; 1x effect Aroa effect; 3x effect Broa target;", //
				"Acoi", "friend", "B=1", //
				"caster gone; friend mana 500 > 490; friend gone; made 1 x004 of player 0;", //
				"Acan", "corpse", "A=20 B=300", //
				"caster life 5000 > 5001 .. 5041 in 41 changes, 2s; caster mana 500 > 490; corpse gone;", //
				"Alam", "friend", "", //
				"caster mana 500 > 490; caster gone; made 1 ushd of player 0;", //
				"Asac", "friend", "", //
				"friend mana 500 > 490; friend gone; made 1 ushd of player 0;");
	}
}
