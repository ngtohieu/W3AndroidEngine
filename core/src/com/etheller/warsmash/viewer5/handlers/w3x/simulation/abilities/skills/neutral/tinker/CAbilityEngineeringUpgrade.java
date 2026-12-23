package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeEngineeringUpgradeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Engineering Upgrade (Tinker): at level 1 and up the owner moves faster and hits harder, and each ability the data
 * lists is replaced on the unit by its upgraded version of that level, keeping its level (measured on 1.29: the
 * replaced ability is gone, removing the upgrade or lowering its level brings the earlier version back, and an
 * ability added to the unit later is replaced the same way).
 */
public class CAbilityEngineeringUpgrade extends AbilityGenericSingleIconPassiveAbility {
	private static final String SPEED_KEY = "engineeringUpgrade";

	private final CAbilityTypeEngineeringUpgrade type;
	private CUnit unit;
	private int appliedLevel;
	private NonStackingStatBuff speedBuff;
	private int appliedDamage;
	private CBuffEngineeringUpgrade buff;

	public CAbilityEngineeringUpgrade(final int handleId, final War3ID code, final War3ID alias,
			final CAbilityTypeEngineeringUpgrade type) {
		super(code, alias, handleId);
		this.type = type;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.unit = unit;
		apply(game, getLevel());
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		apply(game, 0);
		this.unit = null;
	}

	@Override
	public void setLevel(final CSimulation simulation, final CUnit unit, final int level) {
		super.setLevel(simulation, unit, level);
		if (this.unit != null) {
			apply(simulation, level);
		}
	}

	private void addDamageBonus(final CUnit unit) {
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			attack.setTemporaryDamageBonus(attack.getTemporaryDamageBonus() + this.appliedDamage);
		}
	}

	/** The attacks of the new type are fresh copies without the bonus. */
	@Override
	public void onSetUnitType(final CSimulation game, final CUnit unit) {
		addDamageBonus(unit);
	}

	private void apply(final CSimulation game, final int level) {
		final CUnit unit = this.unit;
		if (this.speedBuff != null) {
			unit.removeNonStackingStatBuff(game, this.speedBuff);
			this.speedBuff = null;
		}
		if (this.appliedDamage != 0) {
			for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
				attack.setTemporaryDamageBonus(attack.getTemporaryDamageBonus() - this.appliedDamage);
			}
			this.appliedDamage = 0;
		}
		if (this.buff != null) {
			unit.remove(game, this.buff);
			this.buff = null;
		}
		this.appliedLevel = level;
		if (level > 0) {
			final CAbilityTypeEngineeringUpgradeLevelData data = this.type.getLevel(level);
			if (data.getMoveSpeedBonus() != 0) {
				this.speedBuff = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, SPEED_KEY,
						data.getMoveSpeedBonus());
				unit.addNonStackingStatBuff(game, this.speedBuff);
			}
			if (data.getDamageBonus() != 0) {
				this.appliedDamage = data.getDamageBonus();
				addDamageBonus(unit);
			}
			if (data.getBuffId() != null) {
				this.buff = new CBuffEngineeringUpgrade(game.getHandleIdAllocator().createId(), data.getBuffId());
				unit.add(game, this.buff);
			}
		}
		for (final List<War3ID> ladder : this.type.getLadders()) {
			final War3ID target = ladder.get(Math.min(level, ladder.size() - 1));
			for (final War3ID rung : ladder) {
				if (!rung.equals(target)) {
					swap(game, unit, rung, target);
				}
			}
		}
	}

	/** What a skill of the list is while this upgrade is at its level. */
	private War3ID resolveHere(final War3ID id) {
		for (final List<War3ID> ladder : this.type.getLadders()) {
			if (ladder.contains(id)) {
				return ladder.get(Math.min(this.appliedLevel, ladder.size() - 1));
			}
		}
		return id;
	}

	private static void swap(final CSimulation game, final CUnit unit, final War3ID from, final War3ID to) {
		final CLevelingAbility old = unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(from));
		if (old == null) {
			return;
		}
		final CAbilityHero heroData = unit.getHeroData();
		final boolean learned = (heroData != null) && heroData.getLearnedHeroAbilities().contains(old);
		final int level = old.getLevel();
		final boolean hero = old.isHero();
		unit.remove(game, old);
		if (unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(to)) != null) {
			if (learned) {
				heroData.getLearnedHeroAbilities().remove(old);
			}
			return;
		}
		final CAbility replacement = game.getAbilityData().createAbility(to, game.getHandleIdAllocator().createId());
		replacement.setHero(hero);
		if (learned) {
			final List<CAbility> list = heroData.getLearnedHeroAbilities();
			list.set(list.indexOf(old), replacement);
		}
		unit.add(game, replacement);
		if ((level > 1) && (replacement instanceof CLevelingAbility)) {
			final CAbilityType<?> replacementType = game.getAbilityData().getAbilityType(to);
			if (replacementType != null) {
				replacementType.setLevel(game, unit, (CLevelingAbility) replacement, level);
			}
			else {
				((CLevelingAbility) replacement).setLevel(game, unit, level);
			}
		}
	}

	/** The id a skill stands for on a unit: the upgraded version when it has an Engineering Upgrade that replaces it. */
	public static War3ID resolve(final CUnit unit, final War3ID id) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CAbilityEngineeringUpgrade) {
				final War3ID resolved = ((CAbilityEngineeringUpgrade) ability).resolveHere(id);
				if (!resolved.equals(id)) {
					return resolved;
				}
			}
		}
		return id;
	}

	/** Called when an ability was added to a unit: it is replaced at once when an upgrade of the unit replaces it. */
	public static void onAbilityAdded(final CSimulation game, final CUnit unit, final CAbility added) {
		if (added instanceof CAbilityEngineeringUpgrade) {
			return;
		}
		final War3ID alias = added.getAlias();
		for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
			if (ability instanceof CAbilityEngineeringUpgrade) {
				final War3ID target = ((CAbilityEngineeringUpgrade) ability).resolveHere(alias);
				if (!target.equals(alias)) {
					swap(game, unit, alias, target);
					return;
				}
			}
		}
	}
}
