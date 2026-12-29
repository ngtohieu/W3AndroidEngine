package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Every ability that gives a unit another form does so in a small world, something happens to the unit on its way into
 * the form, in it or on its way back, and when the form is over the unit is as one that went through the same without it.
 */
class FormLifeTest extends LifeWorld {
	/** Avatar gives no other type, but size, armor, damage and life; the caster of the last two gives the form to others. */
	private static final List<String> FORMS = Arrays.asList("AEme", "ANcr", "ANrg", "Aave", "Abrf", "Arav", "Abur",
			"ANsu", "Acpf", "Aetf", "Astn", "AHav", "AOhx", "Aply");
	private static final Set<String> HEROES = Set.of("AEme", "ANcr", "ANrg", "AHav");
	private static final Set<String> CAST_BY_OTHERS = Set.of("AOhx", "Aply");
	/** The skills and spells the units have besides their form, some of them in both forms. */
	private static final List<String> OTHERS = Arrays.asList("AHds", "AHad", "AOcr", "Ablo", "Aslo", "ANso", "Adis",
			"Adch", "Aprg", "Asps", "Acha");

	private enum Moment {
		ON_THE_WAY_IN, IN_FORM, ON_THE_WAY_BACK
	}

	private enum Event {
		TIME, REMOVED_BY_ID, REMOVED_ALL, DISPELLED, CANCELLED, PURGED, STOLEN, DIES, REVIVED, REVIVED_LATE, REMOVED,
		CHANGES_TYPE, CHANGES_OWNER, LOADED, INVULNERABLE, IMMUNE, PAUSED, HIDDEN, STUNNED, LOSES_ABILITY, CHANGES_LEVEL, AGAIN,
		SILENCED, HEXED, SILENCED_AND_HEXED, HEXED_TWICE, MOVED_BY_SCRIPT
	}

	/** Units of two types for each form, unlike in all a type gives. */
	private static class FormWorld extends World {
		private final int flags;
		private final String moves;
		private final String formMoves;
		private final float morph;
		private final float time;

		FormWorld(final int flags, final String moves, final String formMoves, final float morph, final float time) {
			super(all(), 3);
			this.flags = flags;
			this.moves = moves;
			this.formMoves = formMoves;
			this.morph = morph;
			this.time = time;
		}

		private static List<String> all() {
			final List<String> ids = new ArrayList<>(FORMS);
			ids.addAll(OTHERS);
			return ids;
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			final String unit = OldSaveWorld.FIGHTER.replace("regenHP=0.25", "regenHP=0").replace("acquire=600",
					"acquire=0") + "\nHP=6000\nmanaN=5000\nmana0=5000\nred=255\ngreen=255\nblue=255\n";
			final String hero = "AGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nSTRplus=2\nAGIplus=1\nINTplus=1\n";
			for (final String id : FORMS) {
				final boolean ship = id.equals("ANsu");
				final boolean isHero = HEROES.contains(id);
				final String own = CAST_BY_OTHERS.contains(id) ? "" : id + ",";
				text.append("[" + base(id) + "]\n" + unit + "movetp=" + (ship ? "float" : this.moves) + "\n"
						+ ("fly".equals(this.moves) ? "moveHeight=200\n" : "")
						+ (isHero ? hero + "STR=22\nabilList=AInv\nheroAbilList=AEme,ANcr,ANrg,AHav,AHds,AHad\n"
								: "abilList=" + own + "Ablo,AHad,AOcr\n"));
				text.append("[" + form(id) + "]\n" + unit + "movetp=" + (ship ? "float" : this.formMoves) + "\n"
						+ ("fly".equals(this.formMoves) ? "moveHeight=200\n" : "")
						+ "HP=6500\nmanaN=5500\nmana0=5100\nspd=350\nturnRate=0.3\npropWin=40\ncollision=32\natkType1=chaos\n"
						+ "cool1=1.1\ndmgplus1=40\nrangeN1=400\nweapTp1=missile\nMissilespeed=600\nacquire=300\n"
						+ "targType=ground,ward\ndefType=fort\ntype=undead\nsight=900\nnsight=700\ndef=7\nfused=3\n"
						+ "minSpeed=50\nmaxSpeed=400\n"
						+ (isHero ? hero + "STR=22\nabilList=AInv\nheroAbilList=AEme,ANcr,ANrg,AHav,AHds,AHad\n"
								: "abilList=" + own + "AHad,Aslo\n"));
			}
			return text.append("[x005]\n" + unit + "weapsOn=0\n").toString();
		}

		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			if (code.equals("Ablo") || code.equals("AHds")) {
				text.append("Cool1=35\nCool2=35\n");
			}
			if (code.equals("Acha")) {
				text.append("UnitID1=" + (id.equals("Zcha") ? "Xh02" : "x002") + "\n");
			}
			if (!FORMS.contains(code) || code.equals("AHav")) {
				return;
			}
			final War3ID form = form(code);
			for (int level = 1; level <= numbers.length; level++) {
				if (CAST_BY_OTHERS.contains(code)) {
					for (final char data : "BCDE".toCharArray()) {
						text.append("Data" + data + level + "=" + form + "\n");
					}
					continue;
				}
				text.append("DataA" + level + "=" + base(code) + "\nUnitID" + level + "=" + form + "\nDataB"
						+ level + "=" + this.flags + "\nDataC" + level + "=0.3\nDataD" + level + "=0.2\nCast" + level
						+ "=0.1\nDur" + level + "=" + this.morph + "\nHeroDur" + level + "="
						+ (HEROES.contains(code) ? this.time : 0) + "\n");
			}
		}
	}

	private static War3ID base(final String id) {
		return War3ID.fromString((HEROES.contains(id) ? "B" : "b") + id.substring(1));
	}

	private static War3ID form(final String id) {
		return War3ID.fromString((HEROES.contains(id) ? "F" : "f") + id.substring(1));
	}

	private CUnit place(final String id, final float y) {
		final CSimulation game = this.world.game;
		final CUnit unit = this.world.place(base(id).asStringValue(), 0, 1000, y);
		game.getPlayer(0).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
		steps(1);
		final CAbilityHero hero = unit.getHeroData();
		if (hero != null) {
			hero.addXp(game, unit, 3000, false);
			for (final String skill : new String[] { id, "AHds", "AHad" }) {
				if (!CAST_BY_OTHERS.contains(id) || !skill.equals(id)) {
					hero.selectHeroSkill(game, unit, War3ID.fromString(skill));
				}
			}
		}
		steps(2);
		castOwn(unit);
		steps(12);
		return unit;
	}

	/** A spell of its own that has its cooldown while the unit goes through its forms. */
	private void castOwn(final CUnit unit) {
		cast(unit, unit.getAbilityByRawcode(War3ID.fromString(unit.isHero() ? "AHds" : "Ablo")), unit);
	}

	private void order(final CUnit unit, final CAbility ability, final int orderId) {
		unit.order(this.world.game,
				new COrderNoTarget(unit.getPlayerIndex(), ability.getHandleId(), orderId, false), false);
	}

	private void intoForm(final String id, final CUnit unit) {
		if (CAST_BY_OTHERS.contains(id)) {
			spell(id, unit);
			return;
		}
		final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) unit
				.getAbilityByRawcode(War3ID.fromString(id));
		order(unit, ability, ability.getBaseOrderId());
	}

	/** By an enemy who is there for this one cast. */
	private void spell(final String id, final CUnit unit) {
		final CUnit caster = this.world.place("Xh02", 1, unit.getX() + 200, unit.getY() + 200);
		final CAbility ability = add(caster, War3ID.fromString(id));
		cast(caster, ability, unit);
		steps(12);
		caster.remove(this.world.game, ability);
	}

	private static String behavior(final CUnit unit) {
		return unit.getCurrentBehavior() == null ? "CBehaviorStop" : unit.getCurrentBehavior().getClass().getSimpleName();
	}

	private String whole(final String id, final CUnit unit) {
		final CSimulation game = this.world.game;
		final StringBuilder text = new StringBuilder(
				id.equals("AHav") ? look(unit).replaceAll("(?m)^off .*$\n", "") : look(unit));
		text.append("type " + unit.getTypeId() + "\nmodel "
				+ (unit.getTypeId().equals(this.models.getOrDefault(unit, unit.getTypeId())) ? "its own"
						: this.models.get(unit))
				+ "\nmoves " + unit.getMovementType() + "\nsize " + unit.getUnitType().getCollisionSize() + "\nheight "
				+ Math.round(unit.getFlyHeight()) + "\nqueue " + unit.getOrderQueue().size() + "\norder " + unit.getCurrentOrderId()
				+ "\nbehavior " + behavior(unit) + "\nfood " + unit.getFoodUsed()
				+ "/" + game.getPlayer(unit.getPlayerIndex()).getFoodUsed() + "\nsight "
				+ unit.getOwnSightRadius(game) + "\nselectable " + unit.isSelectable(game, 0) + "\nformTimers "
				+ TestObjects.get(unit, "formEndTimer") + TestObjects.get(unit, "formWayBackTimer") + "\n");
		for (final CAbility ability : unit.getAbilities()) {
			text.append("ability " + ability.getAlias() + " disabled " + ability.isDisabled() + " icon "
					+ ability.isIconShowing() + " level "
					+ (ability instanceof CLevelingAbility ? ((CLevelingAbility) ability).getLevel() : 0) + "\n");
			if (ability instanceof AbilityBuilderActiveAbility) {
				text.append("toggled " + ability.getAlias() + " " + ((AbilityBuilderActiveAbility) ability).isToggleOn() + "\n");
			}
		}
		final CAbilityHero hero = unit.getHeroData();
		if (hero != null) {
			text.append("hero " + hero.getHeroLevel() + " " + hero.getSkillPoints() + " "
					+ hero.getLearnedHeroAbilities().size() + "\n");
		}
		return text.toString();
	}

	/** A script that takes a form from its unit: the unit's own type may give it the ability anew. */
	private void takeForms(final CUnit unit) {
		for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
			if (FORMS.contains(ability.getAlias().asStringValue())) {
				unit.remove(this.world.game, ability);
			}
		}
	}

	private void happens(final Event event, final CUnit[] both) throws Throwable {
		final CSimulation game = this.world.game;
		switch (event) {
		case REMOVED_BY_ID:
			for (final CUnit one : both) {
				for (List<?> on = buffs(one); !on.isEmpty(); on = buffs(one)) {
					one.removeByScript(game, buffs(one).get(0));
				}
			}
			break;
		case REMOVED_ALL:
			removeAll(both[0]);
			removeAll(both[1]);
			break;
		case DISPELLED:
			castOnBoth("Adis", both[0], both[1]);
			break;
		case CANCELLED:
			castOnBoth("Adch", both[0], both[1]);
			break;
		case PURGED:
			castOnBoth("Aprg", both[0], both[1]);
			break;
		case STOLEN:
			castOnBoth("Asps", both[0], both[1]);
			break;
		case DIES:
		case REVIVED:
		case REVIVED_LATE:
			for (final CUnit one : both) {
				one.kill(game);
			}
			if (event != Event.DIES) {
				steps(event == Event.REVIVED ? 5 : 100);
				for (final CUnit one : both) {
					if (one.isHero()) {
						one.reviveHeroAtPoint(game, one.getX(), one.getY(), false);
					}
					else {
						one.resurrect(game);
					}
				}
			}
			break;
		case REMOVED:
			game.removeUnit(both[0]);
			game.removeUnit(both[1]);
			break;
		case CHANGES_TYPE:
			for (final CUnit one : both) {
				add(one, War3ID.fromString(one.isHero() ? "Zcha" : "Acha"));
			}
			break;
		case CHANGES_OWNER:
			both[0].changeOwner(game, 2, true);
			both[1].changeOwner(game, 2, true);
			break;
		case LOADED: {
			final CUnit[] carriers = new CUnit[2];
			for (int i = 0; i < 2; i++) {
				carriers[i] = this.world.place("x003", both[i].getPlayerIndex(), both[i].getX(), both[i].getY());
				carriers[i].getCargoData().addUnit(carriers[i], both[i]);
			}
			steps(80);
			for (final CUnit carrier : carriers) {
				carrier.getCargoData().unloadAllInstant(game, carrier);
			}
			break;
		}
		case INVULNERABLE:
			for (int i = 0; i < 4; i++) {
				both[i % 2].setInvulnerable(game, i < 2);
				steps((i % 2) * 15);
			}
			break;
		case IMMUNE:
			for (int i = 0; i < 4; i++) {
				both[i % 2].setMagicImmune(i < 2);
				steps((i % 2) * 15);
			}
			break;
		case PAUSED:
			for (int i = 0; i < 4; i++) {
				both[i % 2].pauseByScript(i < 2, game);
				steps((i % 2) * 90);
			}
			break;
		case HIDDEN:
			for (int i = 0; i < 4; i++) {
				both[i % 2].setHidden(i < 2);
				steps((i % 2) * 40);
			}
			break;
		case STUNNED:
			for (final CUnit one : both) {
				one.add(game, new CBuffStun(
						game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1f));
			}
			break;
		case LOSES_ABILITY:
			for (final CUnit one : both) {
				takeForms(one);
			}
			break;
		case CHANGES_LEVEL:
			for (final CUnit one : both) {
				for (final CAbility ability : new ArrayList<>(one.getAbilities())) {
					if (FORMS.contains(ability.getAlias().asStringValue())) {
						setLevel(one, ability, 2);
					}
				}
			}
			break;
		case AGAIN:
			for (final CAbility ability : new ArrayList<>(both[0].getAbilities())) {
				if (FORMS.contains(ability.getAlias().asStringValue())) {
					order(both[0], ability, ((AbilityBuilderActiveAbility) ability).getBaseOrderId());
				}
			}
			break;
		case SILENCED:
			castOnBoth("ANso", both[0], both[1]);
			break;
		case HEXED:
			spell("AOhx", both[0]);
			spell("AOhx", both[1]);
			break;
		case HEXED_TWICE:
			for (final String id : new String[] { "AOhx", "Aply" }) {
				spell(id, both[0]);
				spell(id, both[1]);
			}
			break;
		case SILENCED_AND_HEXED:
			castOnBoth("ANso", both[0], both[1]);
			spell("AOhx", both[0]);
			spell("AOhx", both[1]);
			break;
		case MOVED_BY_SCRIPT:
			for (final CUnit one : both) {
				one.setPointAndCheckUnstuck(one.getX() + 300, one.getY(), game);
			}
			break;
		default:
			break;
		}
	}

	private void leaveOnly(final CUnit unit, final CUnit twin) {
		for (final CUnit one : new ArrayList<>(this.world.game.getUnits())) {
			if ((one != unit) && (one != twin)) {
				this.world.game.removeUnit(one);
			}
		}
	}

	private String after(final String id, final Moment moment, final Event event) throws Throwable {
		final CSimulation game = this.world.game;
		this.shown.clear();
		this.scales.clear();
		this.models.clear();
		final CUnit unit = place(id, 700);
		final CUnit twin = place(id, 2100);
		if (id.equals("ANsu")) {
			for (final CUnit one : new CUnit[] { unit, twin }) {
				for (float x = -400; x <= 800; x += 32) {
					for (float y = -400; y <= 400; y += 32) {
						game.getPathingGrid().setTerrainFlag(one.getX() + x, one.getY() + y, (short) PathingFlags.UNWALKABLE, true);
					}
				}
			}
		}
		intoForm(id, unit);
		final War3ID form = form(id);
		if (moment == Moment.ON_THE_WAY_IN) {
			steps(4);
		}
		else {
			steps(18);
			if (!id.equals("AHav") && !CAST_BY_OTHERS.contains(id) && !unit.getTypeId().equals(form)) {
				return clear(id + " " + moment + " " + event + " did not take its form: "
						+ behavior(unit));
			}
		}
		if (moment == Moment.ON_THE_WAY_BACK) {
			goBack(id, unit);
			steps(4);
		}
		happens(event, new CUnit[] { unit, twin });
		// Whoever cast at them would be fought.
		leaveOnly(unit, twin);
		steps(70);
		if (!unit.isDead() && !unit.isRemovedFromGame()) {
			goBack(id, unit);
		}
		steps(120);
		if (event == Event.LOSES_ABILITY) {
			takeForms(unit);
		}
		String left = "";
		if (!unit.isRemovedFromGame()) {
			for (final CUnit one : new CUnit[] { unit, twin }) {
				if (!one.isDead()) {
					one.setLife(game, one.getMaximumLife());
					one.setMana(100);
				}
			}
			if (event != Event.DIES) {
				left = difference(whole(id, twin), whole(id, unit));
			}
		}
		if (!unit.isRemovedFromGame() && (shownOn(unit) != shownOn(twin))) {
			left += " " + shownOn(unit) + " pictures or sounds instead of " + shownOn(twin);
		}
		return clear(left.isEmpty() ? "" : id + " " + moment + " " + event + left);
	}

	/** By its own order if the form has one, else when its time is over. */
	private void goBack(final String id, final CUnit unit) {
		final CAbility ability = unit.getAbilityByRawcode(War3ID.fromString(id));
		if (HEROES.contains(id) || CAST_BY_OTHERS.contains(id)) {
			for (int i = 0; (i < 80) && (id.equals("AHav") || CAST_BY_OTHERS.contains(id) ? !buffs(unit).isEmpty()
					: behavior(unit).equals("CBehaviorStop")
							&& unit.getTypeId().equals(form(id))); i++) {
				steps(1);
			}
		}
		else if ((ability != null) && unit.getTypeId().equals(form(id))) {
			order(unit, ability, ((AbilityBuilderActiveAbility) ability).getOffOrderId());
		}
	}

	private String faults(final FormWorld story) throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(story);
		for (final String id : FORMS) {
			for (final Moment moment : Moment.values()) {
				for (final Event event : Event.values()) {
					if ((event == Event.CHANGES_TYPE) && (HEROES.contains(id) || id.equals("Acpf"))) {
						continue;
					}
					if (this.uses > 30) {
						newWorld(story);
					}
					try {
						final String fault = after(id, moment, event);
						if (!fault.isEmpty()) {
							faults.add(fault);
						}
					}
					catch (final Throwable e) {
						faults.add(id + " " + moment + " " + event + " " + e + " "
								+ Arrays.toString(Arrays.copyOf(e.getStackTrace(), 5)));
						newWorld(story);
					}
				}
			}
		}
		return String.join("\n", faults);
	}

	@Test
	void aWalkingFormLeavesNothing() throws Throwable {
		assertEquals("", faults(new FormWorld(0, "foot", "foot", 0.5f, 3)));
	}

	@Test
	void aFlyingFormLeavesNothing() throws Throwable {
		assertEquals("", faults(new FormWorld(0, "foot", "fly", 0.5f, 3)));
	}

	@Test
	void aRisingFormThatDoesNotListItsAbilityIsTakenAsOneThatDoes() throws Throwable {
		for (final String id : FORMS) {
			if (HEROES.contains(id) || CAST_BY_OTHERS.contains(id) || id.equals("ANsu")) {
				continue;
			}
			final List<String> takes = new ArrayList<>();
			for (final boolean listed : new boolean[] { true, false }) {
				newWorld(new FormWorld(0, "foot", "fly", 0.5f, 3) {
					@Override
					String units() {
						return listed ? super.units() : super.units().replaceAll("abilList=\\w{4},AHad,Aslo", "abilList=AHad,Aslo");
					}
				});
				final CUnit unit = place(id, 700);
				intoForm(id, unit);
				final StringBuilder steps = new StringBuilder();
				for (int i = 0; i < 30; i++) {
					steps(1);
					steps.append(i + " " + unit.getTypeId() + " " + behavior(unit) + "\n");
				}
				takes.add(steps.toString());
			}
			assertEquals(takes.get(0), takes.get(1), id);
		}
	}

	@Test
	void aWalkingFormOfAFlyerLeavesNothing() throws Throwable {
		assertEquals("", faults(new FormWorld(0, "fly", "foot", 0.5f, 3)));
	}

	@Test
	void aFormWithoutAMorphLeavesNothing() throws Throwable {
		assertEquals("", faults(new FormWorld(0, "foot", "foot", 0, 3)));
	}

	@Test
	void aFormThatEndsDuringACastOrASwingLeavesNothing() throws Throwable {
		final List<String> faults = new ArrayList<>();
		newWorld(new FormWorld(0, "foot", "fly", 0.5f, 3));
		for (final String id : FORMS) {
			for (int delay = 0; delay < 24; delay++) {
				if (this.uses > 30) {
					newWorld(new FormWorld(0, "foot", "fly", 0.5f, 3));
				}
				if (id.equals("ANsu")) {
					continue;
				}
				final CUnit unit = place(id, 700);
				final CUnit twin = place(id, 2100);
				final CUnit[] enemies = { this.world.place("x005", 1, 1080, 700), this.world.place("x005", 1, 1080, 2100) };
				steps(4);
				intoForm(id, unit);
				final boolean ordered = !HEROES.contains(id) && !CAST_BY_OTHERS.contains(id);
				steps(ordered ? 20 : 36 + delay);
				final boolean casts = unit.isHero() && ((delay % 2) == 0);
				for (int i = 0; i < 2; i++) {
					final CUnit one = i == 0 ? unit : twin;
					if (casts) {
						castOwn(one);
					}
					else {
						one.order(this.world.game, OrderIds.attack, enemies[i]);
					}
				}
				if (ordered) {
					steps(delay);
					goBack(id, unit);
				}
				steps(60);
				leaveOnly(unit, twin);
				steps(60);
				for (final CUnit one : new CUnit[] { unit, twin }) {
					one.setLife(this.world.game, one.getMaximumLife());
					one.setMana(100);
				}
				final String left = difference(whole(id, twin), whole(id, unit));
				if (!left.isEmpty()) {
					faults.add(id + " " + (casts ? "casting" : "fighting") + " " + delay + left);
				}
				clear("");
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void aFormOverClosedGroundEndsBesideIt() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String id : FORMS) {
			if (id.equals("ANsu") || id.equals("AHav") || CAST_BY_OTHERS.contains(id)) {
				continue;
			}
			for (final Event event : new Event[] { Event.TIME, Event.REMOVED_ALL, Event.LOSES_ABILITY, Event.REVIVED,
					Event.SILENCED_AND_HEXED, Event.CHANGES_TYPE }) {
				if ((event == Event.CHANGES_TYPE) && HEROES.contains(id)) {
					continue;
				}
				newWorld(new FormWorld(0, "foot", "fly", 0.5f, 3));
				final CSimulation game = this.world.game;
				final CUnit unit = place(id, 700);
				intoForm(id, unit);
				steps(18);
				for (float x = -200; x <= 200; x += 32) {
					for (float y = -200; y <= 200; y += 32) {
						game.getPathingGrid().setTerrainFlag(unit.getX() + x, unit.getY() + y,
								(short) PathingFlags.UNWALKABLE, true);
					}
				}
				happens(event, new CUnit[] { unit, this.world.place("x001", 0, 2500, 2500) });
				steps(70);
				goBack(id, unit);
				steps(60);
				if ((unit.getMovementType() == MovementType.FLY) || !game.getPathingGrid().isPathable(unit.getX(),
						unit.getY(), MovementType.FOOT, unit.getUnitType().getCollisionSize())) {
					faults.add(id + " " + event + " " + unit.getMovementType() + " at " + unit.getX() + " " + unit.getY());
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void aFormOnAFormLeavesNothing() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String[] pair : new String[][] { { "AEme", "ANrg" }, { "AEme", "ANcr" }, { "ANrg", "AEme" },
				{ "ANrg", "ANcr" }, { "ANcr", "AEme" }, { "ANcr", "ANrg" }, { "AEme", "AHav" }, { "ANrg", "AHav" },
				{ "AHav", "ANcr" } }) {
			for (int delay = 2; delay < 80; delay += 13) {
				newWorld(new FormWorld(0, "foot", "fly", 0.5f, 3));
				final CUnit unit = place(pair[0], 700);
				final CUnit twin = place(pair[0], 2100);
				for (final CUnit one : new CUnit[] { unit, twin }) {
					one.getHeroData().selectHeroSkill(this.world.game, one, War3ID.fromString(pair[1]));
				}
				intoForm(pair[0], unit);
				steps(delay);
				intoForm(pair[1], unit);
				steps(200);
				for (final CUnit one : new CUnit[] { unit, twin }) {
					one.setLife(this.world.game, one.getMaximumLife());
					one.setMana(100);
				}
				final String avatar = pair[1].equals("AHav") || pair[1].equals("ANcr") ? "AHav" : pair[0];
				final String left = difference(whole(avatar, twin), whole(avatar, unit));
				if (!left.isEmpty()) {
					faults.add(pair[0] + " " + pair[1] + " " + delay + left);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void anIllusionKeepsTheFormItWasMadeInAndUsesNoFood() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String id : FORMS) {
			for (int delay = 2; delay < 70; delay += 11) {
				if (id.equals("ANsu")) {
					continue;
				}
				newWorld(new FormWorld(0, "foot", "fly", 0.5f, 3));
				final CUnit unit = place(id, 700);
				intoForm(id, unit);
				steps(delay);
				final War3ID type = unit.getTypeId();
				final CUnit image = CIllusions.create(this.world.game, unit, 0, 1500, 1500, 0, 0.5f, 2, 30, null);
				for (int i = 0; i < 100; i++) {
					steps(1);
					if (i == 90) {
						add(image, War3ID.fromString(image.isHero() ? "Zcha" : "Acha"));
					}
					if (((i < 90) && !image.getTypeId().equals(type)) || (image.getFoodUsed() != 0) || (this.world.game.getPlayer(0).getFoodUsed() != unit.getUnitType().getFoodUsed())) {
						faults.add(id + " " + delay + " after " + i + " " + image.getTypeId() + " food " + image.getFoodUsed()
								+ " of " + this.world.game.getPlayer(0).getFoodUsed());
						break;
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** Every form, taken in the same step and ordered back after a while. */
	private static final class FormField extends FormWorld {
		FormField(final String moves, final String formMoves) {
			super(0, moves, formMoves, 0.5f, 1.5f);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final CSimulation simulation = game.game;
			for (int i = 0; i < FORMS.size(); i++) {
				final String id = FORMS.get(i);
				final float x = 500 + ((i % 5) * 600);
				final float y = 500 + ((i / 5) * 600);
				if (id.equals("ANsu")) {
					continue;
				}
				if (step == 1) {
					final CUnit unit = game.place(base(id).asStringValue(), 0, x, y);
					if (CAST_BY_OTHERS.contains(id)) {
						final CUnit caster = game.place("x005", 1, x + 200, y);
						caster.add(simulation, simulation.getAbilityData().getAbilityType(War3ID.fromString(id))
								.createAbility(simulation.getHandleIdAllocator().createId()));
						caster.order(simulation, OrderIds.holdposition, null);
					}
				}
				else if ((step == 5) || (step == 7) || (step == 40)) {
					CUnit unit = null;
					CUnit caster = null;
					for (final CUnit one : simulation.getUnits()) {
						if (one.getTypeId().equals(base(id)) || one.getTypeId().equals(form(id))) {
							unit = one;
						}
						else if ((one.getPlayerIndex() == 1) && (Math.hypot(one.getX() - x - 200, one.getY() - y) < 280)) {
							caster = one;
						}
					}
					if (CAST_BY_OTHERS.contains(id)) {
						if (step == 7) {
							cast(simulation, caster, caster.getAbilityByRawcode(War3ID.fromString(id)), unit);
						}
						continue;
					}
					if ((step == 5) && unit.isHero()) {
						unit.getHeroData().addXp(simulation, unit, 3000, false);
						unit.getHeroData().selectHeroSkill(simulation, unit, War3ID.fromString(id));
					}
					if ((step == 7) || ((step == 40) && !unit.isHero())) {
						final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) unit
								.getAbilityByRawcode(War3ID.fromString(id));
						unit.order(simulation, new COrderNoTarget(0, ability.getHandleId(),
								step == 7 ? ability.getBaseOrderId() : ability.getOffOrderId(), false), false);
					}
				}
			}
		}
	}

	@Test
	void aGameSavedInOrBetweenTheFormsGoesOnTheSame() throws Exception {
		assertEquals("", ContinuedGame.differences(new FormField("foot", "fly"), 8, 62, 3, 130)
				+ ContinuedGame.differences(new FormField("fly", "foot"), 8, 62, 3, 130));
	}

	@Test
	void aFormThatRisesAndLandsAtOnceLeavesNothing() throws Throwable {
		assertEquals("", faults(new FormWorld(6, "foot", "fly", 0.5f, 3)));
	}

	@Test
	void aPermanentFormStaysAndItsAbilityGoes() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String moves : new String[] { "foot", "fly" }) {
			newWorld(new FormWorld(8, "foot", moves, 0.5f, 0));
			for (final String id : FORMS) {
				if (id.equals("ANsu") || id.equals("AHav") || CAST_BY_OTHERS.contains(id)) {
					continue;
				}
				final CUnit unit = place(id, 700);
				intoForm(id, unit);
				steps(100);
				if (!unit.getTypeId().equals(form(id)) || (unit.getAbilityByRawcode(War3ID.fromString(id)) != null)
						|| (Math.round(unit.getFlyHeight()) != unit.getUnitType().getDefaultFlyingHeight())) {
					faults.add(id + " " + moves + " " + unit.getTypeId() + " " + unit.getFlyHeight() + " "
							+ unit.getAbilityByRawcode(War3ID.fromString(id)));
				}
				clear("");
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void aSpellThatNamesNoFormEndsWithoutEffect() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final String none : new String[] { "", "-", "_", "_,-", "Q999", "Q999,Q998" }) {
			newWorld(new FormWorld(0, "foot", "foot", 0.5f, 3) {
				@Override
				void write(final StringBuilder text, final String id, final String code, final int... numbers) {
					super.write(text, id, code, numbers);
					if (CAST_BY_OTHERS.contains(code)) {
						text.append("DataB1=" + none + "\n");
					}
				}
			});
			for (final String id : CAST_BY_OTHERS) {
				final CUnit unit = place(id, 700);
				final CUnit twin = place(id, 2100);
				final CUnit caster = this.world.place("Xh02", 1, unit.getX() + 200, unit.getY() + 200);
				final CAbility ability = add(caster, War3ID.fromString(id));
				final float mana = caster.getMana();
				cast(caster, ability, unit);
				steps(12);
				caster.remove(this.world.game, ability);
				steps(20);
				if (behavior(caster).contains("AbilityBuilder") || (caster.getMana() > (mana - 5))) {
					faults.add(id + " '" + none + "' the caster has " + behavior(caster) + " " + mana + " " + caster.getMana());
				}
				leaveOnly(unit, twin);
				steps(100);
				final String left = difference(whole(id, twin), whole(id, unit));
				if (!left.isEmpty()) {
					faults.add(id + " '" + none + "'" + left);
				}
				clear("");
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** Whichever of the two types of a form the game does not have. */
	@Test
	void aFormOfAnUnknownTypeEndsWithoutEffect() throws Throwable {
		final List<String> faults = new ArrayList<>();
		final String[][] unknown = { { "UnitID" }, { "DataA" }, { "UnitID", "DataA" } };
		for (final String[] fields : unknown) {
			for (final int flags : new int[] { 0, 16 }) {
				for (final float morph : new float[] { 0, 0.5f }) {
					newWorld(new FormWorld(flags, "foot", "fly", morph, 3) {
						@Override
						void write(final StringBuilder text, final String id, final String code, final int... numbers) {
							super.write(text, id, code, numbers);
							for (final String field : fields) {
								if (code.equals("Acha") || (FORMS.contains(code) && !CAST_BY_OTHERS.contains(code)
										&& !code.equals("AHav"))) {
									text.append(field + "1=Q999\n");
								}
							}
						}
					});
					TestObjects.set(this.world.game.getGameplayConstants(), "morphLandClosest", morph == 0);
					for (final String id : FORMS) {
						if (CAST_BY_OTHERS.contains(id) || id.equals("AHav")) {
							continue;
						}
						final String name = id + " " + String.join(" ", fields) + " " + flags + " " + morph + ": ";
						try {
							final CUnit unit = place(id, 700);
							final CUnit twin = place(id, 2100);
							intoForm(id, unit);
							steps(200);
							if (fields[0].equals("UnitID") || HEROES.contains(id)) {
								// As with a list that names nothing the mana is spent.
								unit.setMana(twin.getMana());
								final String left = difference(whole(id, twin), whole(id, unit));
								faults.addAll(left.isEmpty() ? List.of() : List.of(name + left));
							}
							intoForm(id, unit);
							steps(20);
							takeForms(unit);
							add(unit, War3ID.fromString("Acha"));
							steps(20);
							final CUnit made = this.world.place(form(id).asStringValue(), 0, 1000, 3000);
							steps(20);
							takeForms(made);
							steps(20);
						}
						catch (final Exception e) {
							faults.add(name + e + " " + e.getStackTrace()[0]);
						}
						clear("");
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** Spells that bring units of a type, or the ability Rain of Chaos casts, that the game does not have. */
	@Test
	void aSummonOfAnUnknownTypeBringsNothing() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (final boolean unknown : new boolean[] { false, true }) {
			for (final String wave : new String[] { "ANin", "Q999", "" }) {
				newWorld(new World(Arrays.asList("ANin", "AUin", "ANdp", "ANrc"), 1) {
					@Override
					void write(final StringBuilder text, final String id, final String code, final int... numbers) {
						super.write(text, id, code, numbers);
						text.append("UnitID1=" + (unknown ? "Q999" : "x004") + "\n");
						if (code.equals("ANdp")) {
							text.append("DataA1=" + (unknown ? "Q999,Q998" : "x004") + "\n");
						}
						if (code.equals("ANrc")) {
							text.append("DataA1=" + wave + "\nDataB1=2\n");
						}
					}
				});
				for (final String id : new String[] { "ANin", "AUin", "ANdp", "ANrc" }) {
					final String name = id + " " + unknown + " '" + wave + "' ";
					try {
						final CUnit caster = this.world.place("Xh01", 0, 600, 600);
						final CAbility ability = add(caster, War3ID.fromString(id));
						final CUnit target = this.world.place("x001", 1, 1000, 600);
						steps(2);
						if (!cast(caster, ability, target)) {
							faults.add(name + "not cast");
						}
						steps(120);
						final long made = this.world.game.getUnits().stream()
								.filter(unit -> !unit.getTypeId().equals(caster.getTypeId()) && (unit != target)).count();
						if ((made == 0) != (unknown || (id.equals("ANrc") && !wave.equals("ANin")))) {
							faults.add(name + "made " + made);
						}
						if (behavior(caster).contains("AbilityBuilder")) {
							faults.add(name + "still in " + behavior(caster));
						}
					}
					catch (final Exception e) {
						faults.add(name + e + " " + e.getStackTrace()[0]);
					}
					clear("");
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** A building trains in both forms; a worker is changed at its building site. */
	@Test
	void aFormHarmsNoTrainingAndNoBuilder() throws Throwable {
		final List<String> faults = new ArrayList<>();
		for (int delay = 1; delay < 60; delay += 9) {
			newWorld(new FormWorld(0, "foot", "foot", 0.5f, 3) {
				@Override
				String abilities() {
					return super.abilities() + "[Arep]\ncode=Arep\nlevels=1\nRng1=100\nDataA1=0.35\nDataB1=1.5\nDataC1=0.15\n"
							+ "DataD1=0.6\nDataE1=1\ntargs1=ground,structure,mechanical,friend\n";
				}

				@Override
				String units() {
					return super.units().replace("[bstn]\n", "[bstn]\nTrains=x001\nisbldg=1\nfmade=20\n")
							.replace("[fstn]\n", "[fstn]\nTrains=x001\nisbldg=1\nfmade=20\n").replace("bldtm=20", "bldtm=4")
							.replace("[bply]\n", "[bply]\nBuilds=x0b1\nrace=human\n")
							.replace("abilList=Ablo", "abilList=Arep,Ablo")
							+ "[x0b1]\nisbldg=1\nHP=1500\ndef=5\ndefType=fort\nrace=human\ncollision=72\nsight=900\nnsight=600\n"
							+ "bldtm=4\nreptm=4\ntargType=structure\npathTex=own4\npreventPlace=unbuildable\ndeath=2\ntype=mechanical\n";
				}
			});
			final CSimulation game = this.world.game;
			game.getPlayer(0).setGold(5000);
			game.getPlayer(0).setLumber(5000);
			final CUnit[] trains = { place("Astn", 700), place("Astn", 2100) };
			final CUnit[] builds = { place("Aply", 1200), place("Aply", 2600) };
			for (int i = 0; i < 2; i++) {
				trains[i].queueTrainingUnit(game, War3ID.fromString("x001"));
				for (final CAbility ability : builds[i].getAbilities()) {
					if (ability instanceof CAbilityHumanBuild) {
						builds[i].order(game, new COrderTargetPoint(0, ability.getHandleId(), War3ID.fromString("x0b1").getValue(),
								new AbilityPointTarget(1312, builds[i].getY()), false), false);
					}
				}
			}
			steps(delay);
			intoForm("Astn", trains[0]);
			spell("Aply", builds[0]);
			steps(40);
			goBack("Astn", trains[0]);
			steps(200);
			final long made = game.getUnits().stream().filter(one -> one.getTypeId().toString().equals("x001")).count();
			if (made != 2) {
				faults.add(delay + " " + made + " trained");
			}
			for (final CUnit[] both : new CUnit[][] { trains, builds }) {
				both[0].setMana(100);
				both[1].setMana(100);
			}
			for (final CUnit[] both : new CUnit[][] { trains, builds }) {
				final String left = difference(whole("Astn", both[1]), whole("Astn", both[0]));
				if (!left.isEmpty()) {
					faults.add(delay + left);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	private enum Mishap {
		NONE, STUN, SLEEP, ORDER, PAUSE, OWNER, KILL, REMOVE
	}

	private static final int FINISH = JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH.getEventId();
	private static final int ENDCAST = JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST.getEventId();

	private void mishap(final Mishap mishap, final CUnit unit) {
		final CSimulation game = this.world.game;
		switch (mishap) {
		case STUN:
			unit.add(game, new CBuffStun(game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1f));
			break;
		case SLEEP: {
			final StateModBuff sleep = new StateModBuff(StateModBuffType.SLEEPING, 1);
			unit.addStateModBuff(sleep);
			unit.computeUnitState(game, StateModBuffType.SLEEPING);
			this.wakeUp = () -> {
				unit.removeStateModBuff(sleep);
				unit.computeUnitState(game, StateModBuffType.SLEEPING);
			};
			break;
		}
		case ORDER:
			unit.order(game, new COrderTargetPoint(unit.getPlayerIndex(),
					unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.move,
					new AbilityPointTarget(1300, unit.getY()), false), false);
			break;
		case PAUSE:
			unit.pauseByScript(true, game);
			this.wakeUp = () -> unit.pauseByScript(false, game);
			break;
		case OWNER:
			unit.changeOwner(game, 2, true);
			break;
		case KILL:
			unit.kill(game);
			break;
		case REMOVE:
			game.removeUnit(unit);
			break;
		default:
			break;
		}
	}

	private Runnable wakeUp;

	/** The unit's spell events of one change of its form, with what befalls it in one of them, and its state after. */
	private String[] changed(final String id, final boolean back, final int in, final Mishap mishap) {
		this.wakeUp = null;
		final CUnit unit = place(id, 1000);
		steps(30);
		if (back) {
			intoForm(id, unit);
			steps(30);
		}
		final StringBuilder events = new StringBuilder();
		for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
				JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT,
				JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST }) {
			unit.addEvent(new CWidgetEvent(null, unit, null, event, null) {
				@Override
				public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
					final boolean first = events.indexOf(" " + event.getEventId()) < 0;
					events.append(' ').append(event.getEventId());
					if (first && (event.getEventId() == in)) {
						mishap(mishap, unit);
					}
				}
			});
		}
		if (!back) {
			intoForm(id, unit);
		}
		else if (!HEROES.contains(id)) {
			final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) unit
					.getAbilityByRawcode(War3ID.fromString(id));
			order(unit, ability, ability.getOffOrderId());
		}
		steps(60);
		if (this.wakeUp != null) {
			this.wakeUp.run();
		}
		steps(140);
		final String state = "type " + unit.getTypeId() + "\nfood " + unit.getFoodUsed() + "/"
				+ this.world.game.getPlayer(unit.getPlayerIndex()).getFoodUsed() + "\nbuffs "
				+ buffs(unit).stream().map(buff -> buff.getClass().getSimpleName()).sorted().toList() + "\nabilities "
				+ unit.getAbilities().stream().filter(ability -> !(ability instanceof CBuff)).count() + "\nlife "
				+ Math.round(unit.getLife()) + "/" + unit.getMaximumLife() + "\nheight " + Math.round(unit.getFlyHeight());
		final String at = Math.round(unit.getX()) + " " + behavior(unit);
		clear("");
		return new String[] { events.toString(), state, at };
	}

	/** A form that is taken or left is so once and for all, and its unit does what it is told as that ends. */
	@Test
	void whatBefallsAUnitInTheLastEventsOfItsFormHolds() throws IOException {
		final List<String> faults = new ArrayList<>();
		int cases = 0;
		for (final String moves : new String[] { "foot", "fly" }) {
			newWorld(new FormWorld(0, "foot", moves, 0.5f, 4));
			for (final String id : FORMS) {
				if (CAST_BY_OTHERS.contains(id)) {
					continue;
				}
				for (final boolean back : new boolean[] { false, true }) {
					final String[] whole = changed(id, back, 0, Mishap.NONE);
					for (final int in : new int[] { FINISH, ENDCAST }) {
						if (!whole[0].contains(" " + in)) {
							continue;
						}
						for (final Mishap mishap : Mishap.values()) {
							cases++;
							final String[] is = changed(id, back, in, mishap);
							final String which = moves + " " + id + (back ? " back " : " in ") + in + " " + mishap;
							final boolean gone = (mishap == Mishap.KILL) || (mishap == Mishap.REMOVE);
							if (gone ? !whole[0].startsWith(is[0]) : !is[0].equals(whole[0])) {
								faults.add(which + " events" + is[0] + " not" + whole[0]);
							}
							if (!gone && !is[1].equals(whole[1])) {
								faults.add(which + difference(whole[1], is[1]).replace('\n', ' '));
							}
							if ((mishap == Mishap.ORDER) && !is[2].startsWith("129")) {
								faults.add(which + " is at " + is[2]);
							}
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(cases > 100, "cases " + cases);
	}

	@Test
	void aHeroBeingRevivedCountsAsTheTypeItComesBackAs() throws Throwable {
		newWorld(new ArrayList<>());
		final CSimulation game = this.world.game;
		final CUnit hero = this.world.place("Xh02", 0, 600, 600);
		final CUnit altar = this.world.place("x001", 0, 900, 600);
		steps(2);
		hero.kill(game);
		// It died in the form Xh02, its own type is Xh01.
		final ABTimedTransformationBuff form = TestObjects.allocate(ABTimedTransformationBuff.class);
		TestObjects.set(form, "targetType", game.getUnitData().getUnitType(War3ID.fromString("Xh01")));
		TestObjects.set(TestObjects.get(hero, "death"), "formUntilRevived", form);
		altar.getBuildQueue()[0] = new War3ID(hero.getHandleId());
		altar.getBuildQueueTypes()[0] = QueueItemType.HERO_REVIVE;
		assertEquals(1, native_("AINatives", "playerUnitTypeCount", game, 0, War3ID.fromString("Xh01")));
		assertEquals(0, native_("AINatives", "playerUnitTypeCount", game, 0, War3ID.fromString("Xh02")));
	}
}
