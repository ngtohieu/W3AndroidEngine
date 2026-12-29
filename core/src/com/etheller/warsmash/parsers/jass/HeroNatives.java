package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Hero experience, levels, attributes and skills.
 */
final class HeroNatives extends CommonNatives {
	HeroNatives(final CommonEnvironment environment) {
		super(environment);
	}

	@Override
	void register() {
		jassProgramVisitor.getJassNativeManager().createNative("AddHeroXP",
				(arguments, globalScope, triggerScope) -> {
					// Todo add showEyeCandy boolean and update addXp fn and upstream fns to make
					// hero level up fx suppressable
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int xp = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final boolean showEyeCandy = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichUnit);
					if (heroData != null) {
						heroData.addXpUnscaled(this.simulation, whichUnit, xp, showEyeCandy);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetHeroXP",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CAbilityHero heroData = whichUnit == null ? null : scriptHeroData(whichUnit);
					return IntegerJassValue.of(heroData == null ? 0 : heroData.getXp());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetHeroLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					final CAbilityHero heroData = whichUnit == null ? null : scriptHeroData(whichUnit);
					return IntegerJassValue.of(heroData == null ? 0 : heroData.getHeroLevel());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetUnitLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = inGame(nullable(arguments, 0, ObjectJassValueVisitor.<CUnit>getInstance()));
					if (whichUnit == null) {
						return IntegerJassValue.ZERO;
					}
					final CAbilityHero heroData = scriptHeroData(whichUnit);
					return IntegerJassValue.of(
							heroData != null ? heroData.getHeroLevel() : whichUnit.getUnitType().getLevel());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetHeroSkillPoints",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final CAbilityHero heroData = whichUnit == null ? null : scriptHeroData(whichUnit);
					return IntegerJassValue.of(heroData == null ? 0 : heroData.getSkillPoints());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetHeroStr",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean includeBonuses = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = whichUnit == null ? null : scriptHeroData(whichUnit);
					if (heroData == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(includeBonuses ? heroData.getStrength().getCurrent()
							: heroData.getStrength().getCurrentBase());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetHeroAgi",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean includeBonuses = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = whichUnit == null ? null : scriptHeroData(whichUnit);
					if (heroData == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(includeBonuses ? heroData.getAgility().getCurrent()
							: heroData.getAgility().getCurrentBase());
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetHeroInt",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean includeBonuses = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = whichUnit == null ? null : scriptHeroData(whichUnit);
					if (heroData == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(includeBonuses ? heroData.getIntelligence().getCurrent()
							: heroData.getIntelligence().getCurrentBase());
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetHeroXP",
				(arguments, globalScope, triggerScope) -> {
					// Todo add showEyeCandy boolean and update addXp fn and upstream fns to make
					// hero level up fx suppressable
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int xp = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final boolean showEyeCandy = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichUnit);
					if (heroData != null) {
						heroData.setXp(this.simulation, whichUnit, xp, showEyeCandy);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetHeroLevel",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int level = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final boolean fx = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichUnit);
					if (heroData != null) {
						// Measured: the original treats level 1 as level 2, so a new hero set to level 1 gains a level.
						heroData.setHeroLevelByScript(this.simulation, whichUnit, Math.max(2, level), fx);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SelectHeroSkill",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int skill = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichUnit);
					if (heroData != null) {
						heroData.selectHeroSkill(this.simulation, whichUnit, new War3ID(skill));
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetHeroStr",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int str = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					// A write that is not permanent reads back like a permanent one, and can lower the value too.
					writeStat(whichUnit, scriptHeroData(whichUnit), 1, str);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetHeroAgi",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int agi = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					// A write that is not permanent reads back like a permanent one, and can lower the value too.
					writeStat(whichUnit, scriptHeroData(whichUnit), 3, agi);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetHeroInt",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
					final int intelligence = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					// A write that is not permanent reads back like a permanent one, and can lower the value too.
					writeStat(whichUnit, scriptHeroData(whichUnit), 2, intelligence);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("SuspendHeroXP",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichHero = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final boolean flag = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichHero);
					if (heroData != null) {
						heroData.setXpSuspended(flag);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("IsSuspendedXP",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichHero = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					// Measured on 1.29: a null unit or a unit that is not a hero counts as suspended.
					final CAbilityHero heroData = scriptHeroData(whichHero);
					return BooleanJassValue.of((heroData == null) || heroData.isXpSuspended());
				});
		jassProgramVisitor.getJassNativeManager().createNative("UnitModifySkillPoints",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichHero = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int delta = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichHero);
					if (heroData == null) {
						return BooleanJassValue.FALSE;
					}
					return BooleanJassValue.of(heroData.modifySkillPoints(this.simulation, whichHero, delta));
				});
		// Stat numbers of the attribute natives: 1 strength, 2 intelligence, 3 agility, as the object data names them.
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetHeroStat",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int stat = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final boolean includeBonuses = arguments.get(2).visit(BooleanJassValueVisitor.getInstance());
					final CAbilityHero heroData = scriptHeroData(whichUnit);
					final CAbilityHero.HeroStatValue value = statValue(heroData, stat);
					if (value == null) {
						return IntegerJassValue.ZERO;
					}
					return IntegerJassValue.of(includeBonuses ? value.getCurrent() : value.getCurrentBase());
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzSetHeroStatEx",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int stat = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					final int value = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					writeStat(whichUnit, scriptHeroData(whichUnit), stat, value);
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetHeroPrimaryStat",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					return IntegerJassValue.of((scriptHeroData(whichUnit) == null) ? 0
							: primaryStatNumber(whichUnit.getUnitType()));
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzGetHeroPrimaryStatById",
				(arguments, globalScope, triggerScope) -> {
					final CUnitType unitType = this.simulation.getUnitData()
							.getUnitType(new War3ID(arguments.get(0).visit(IntegerJassValueVisitor.getInstance())));
					return IntegerJassValue.of(primaryStatNumber(unitType));
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzSetHeroPrimaryStat",
				(arguments, globalScope, triggerScope) -> {
					final CUnit whichUnit = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					final int value = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
					if (scriptHeroData(whichUnit) != null) {
						writeStat(whichUnit, scriptHeroData(whichUnit), primaryStatNumber(whichUnit.getUnitType()),
								value);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("CachePlayerHeroData",
				(arguments, globalScope, triggerScope) -> {
					final CPlayer player = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (player != null) {
						player.cacheHeroData(this.simulation);
					}
					return null;
				});
	}

	private static CAbilityHero.HeroStatValue statValue(final CAbilityHero heroData, final int stat) {
		if (heroData == null) {
			return null;
		}
		switch (stat) {
		case 1:
			return heroData.getStrength();
		case 2:
			return heroData.getIntelligence();
		case 3:
			return heroData.getAgility();
		default:
			return null;
		}
	}

	/** Sets the shown base of one attribute (1 strength, 2 intelligence, 3 agility), raising life or mana with it. */
	private void writeStat(final CUnit unit, final CAbilityHero heroData, final int stat, final int value) {
		final CAbilityHero.HeroStatValue current = statValue(heroData, stat);
		if (current == null) {
			return;
		}
		final int base = value - (current.getCurrentBase() - current.getBase());
		switch (stat) {
		case 1:
			heroData.setStrengthBaseRaisingMaximums(this.simulation, unit, base);
			break;
		case 2:
			heroData.setIntelligenceBaseRaisingMaximums(this.simulation, unit, base);
			break;
		default:
			heroData.setAgilityBaseRaisingMaximums(this.simulation, unit, base);
			break;
		}
	}

	private static int primaryStatNumber(final CUnitType unitType) {
		if ((unitType == null) || !unitType.isHero() || (unitType.getPrimaryAttribute() == null)) {
			return 0;
		}
		switch (unitType.getPrimaryAttribute()) {
		case STRENGTH:
			return 1;
		case INTELLIGENCE:
			return 2;
		default:
			return 3;
		}
	}

	// Measured on 1.29: to scripts an illusion is no hero, whatever stats it copied.
	static CAbilityHero scriptHeroData(final CUnit unit) {
		return ((unit == null) || unit.isIllusion()) ? null : unit.getHeroData();
	}
}
