package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CIllusionRules;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABGenericAuraBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABDataText;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.DataFieldLetter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.MeleeRangeTargetOverride;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffFromDataField;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CAbilityAbilityBuilderStatAuraTemplate extends AbstractCAbilityAbilityBuilderAuraTemplate {

	/** The neutral regeneration auras; the data of the mana one names no buff. */
	private static final War3ID LIFE_REGEN_AURA = War3ID.fromString("Aoar");
	private static final War3ID MANA_REGEN_AURA = War3ID.fromString("Aarm");
	private static final War3ID MANA_REGEN_BUFF = War3ID.fromString("Barm");

	private War3ID buffId;
	private CBuff buff;

	private SimulationRenderComponent fx;

	private boolean targetMelee = false;
	private boolean targetRange = false;
	private MeleeRangeTargetOverride rangeOverride;

	private String auraStackingKey;

	private List<StatBuffFromDataField> statBuffDataFields;

	private boolean leveled;
	private float[] dataBonuses;

	public CAbilityAbilityBuilderStatAuraTemplate(int handleId, War3ID code, War3ID alias,
			List<CAbilityTypeAbilityBuilderLevelData> levelData, Map<String, Object> localStore,
			List<StatBuffFromDataField> statBuffDataFields, MeleeRangeTargetOverride meleeRangeTargetOverride) {
		super(handleId, code, alias, levelData, localStore);
		this.rangeOverride = meleeRangeTargetOverride;
		this.targetsAllowed = levelData.get(getLevel() - 1).getTargetsAllowed();
		this.range = levelData.get(getLevel() - 1).getArea();
		this.auraStackingKey = "";

		this.statBuffDataFields = new ArrayList<>();
		for (StatBuffFromDataField statBuff : statBuffDataFields) {
			this.statBuffDataFields.add(new StatBuffFromDataField(statBuff));
		}

		if (!this.levelData.get(getLevel() - 1).getBuffs().isEmpty()) {
			buffId = this.levelData.get(getLevel() - 1).getBuffs().get(0);
			this.auraStackingKey = buffId.asStringValue();
		}
		else if (MANA_REGEN_AURA.equals(getCode())) {
			buffId = MANA_REGEN_BUFF;
			this.auraStackingKey = buffId.asStringValue();
		}

		for (StatBuffFromDataField statBuff : this.statBuffDataFields) {
			createNewBuffs(statBuff);
		}

		if (this.rangeOverride != null) {
			this.targetMelee = this.rangeOverride.isTargetMelee();
			this.targetRange = this.rangeOverride.isTargetRange();
		}

		this.leveled = levelData.size() > 1;
	}

	private float getDataValue(final StatBuffFromDataField statBuff) {
		final int index = statBuff.getDataField().getIndex();
		float value;
		try {
			value = ABDataText.parseFloat(levelData.get(getLevel() - 1).getData().get(index));
		} catch (NumberFormatException exc) {
			value = 0;
		}
		if (this.dataBonuses != null && index < this.dataBonuses.length) {
			value += this.dataBonuses[index];
		}
		return value;
	}

	/**
	 * Research bonus on top of a data field (raud), kept across level changes.
	 */
	public void addDataBonus(final CSimulation game, final CUnit unit, final int dataIndex, final float bonus) {
		if (this.dataBonuses == null) {
			this.dataBonuses = new float[DataFieldLetter.values().length];
		}
		this.dataBonuses[dataIndex] += bonus;
		if (this.auraGroup != null) {
			setLevel(game, unit, getLevel());
		}
		else {
			for (final StatBuffFromDataField statBuff : this.statBuffDataFields) {
				if (statBuff.getBuff() == null) {
					continue;
				}
				statBuff.getBuff().setValue(getDataValue(statBuff));
				if (statBuff.getSecondAtkBuff() != null) {
					statBuff.getSecondAtkBuff().setValue(getDataValue(statBuff));
				}
			}
		}
	}

	/**
	 * Measured: armor (Devotion Aura) and move speed (Unholy Aura) reach an illusion only while the constants allow
	 * it. Endurance Aura, which gives move and attack speed together, reached illusions with every constant off, so it
	 * is not filtered. Regeneration reaches an illusion only while it may restore life or mana.
	 */
	private boolean reaches(final CSimulation game, final CUnit unit, final StatBuffFromDataField statBuff) {
		if (!unit.isIllusion() || (statBuff.getBuff() == null)) {
			return true;
		}
		final NonStackingStatBuffType type = statBuff.getBuff().getBuffType();
		if ((type == NonStackingStatBuffType.MVSPD) || (type == NonStackingStatBuffType.MVSPDPCT)) {
			return CIllusionRules.getsMoveSpeed(game, unit) || hasBuffOfType(NonStackingStatBuffType.ATKSPD);
		}
		return CIllusionRules.getsStat(game, unit, type);
	}

	private boolean hasBuffOfType(final NonStackingStatBuffType type) {
		for (final StatBuffFromDataField statBuff : this.statBuffDataFields) {
			if ((statBuff.getBuff() != null) && (statBuff.getBuff().getBuffType() == type)) {
				return true;
			}
		}
		return false;
	}

	private void removeExistingBuffs(CSimulation game, StatBuffFromDataField statBuff) {
		if (auraGroup == null) {
			return;
		}
		if (statBuff.getBuff() == null) {
			return;
		}
		for (CUnit unit : auraGroup) {
			if (!reaches(game, unit, statBuff)) {
				CIllusionRules.removeIfGiven(game, unit, statBuff.getBuff());
				continue;
			}
			unit.removeNonStackingStatBuff(game, statBuff.getBuff());
			if (statBuff.getSecondAtkBuff() != null) {
				unit.removeNonStackingStatBuff(game, statBuff.getSecondAtkBuff());
			}
		}
	}

	private void addNewBuffs(CSimulation game, StatBuffFromDataField statBuff) {
		if (auraGroup == null) {
			return;
		}
		if (statBuff.getBuff() == null) {
			return;
		}
		for (CUnit unit : auraGroup) {
			if (!reaches(game, unit, statBuff)) {
				continue;
			}
			unit.addNonStackingStatBuff(game, statBuff.getBuff());
			if (statBuff.getSecondAtkBuff() != null) {
				unit.addNonStackingStatBuff(game, statBuff.getSecondAtkBuff());
			}
		}
	}

	private void createNewBuffs(StatBuffFromDataField parsedBuff) {
		NonStackingStatBuffType type = parsedBuff.convertToNonStackingType(levelData.get(getLevel() - 1));
		parsedBuff.setBuff(null);
		parsedBuff.setSecondAtkBuff(null);
		if (type == null) {
			// An attack bonus that names neither melee nor ranged attackers gives nothing.
			return;
		}
		NonStackingStatBuff newBuff = null;
		switch (type) {
		case RNGDATK:
		case RNGDATKPCT:
			newBuff = new NonStackingStatBuff(type, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setBuff(newBuff);
			targetRange = true;
			break;
		case MELEEATK:
		case MELEEATKPCT:
			newBuff = new NonStackingStatBuff(type, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setBuff(newBuff);
			targetMelee = true;
			break;
		case ALLATK:
			newBuff = new NonStackingStatBuff(NonStackingStatBuffType.MELEEATK, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setBuff(newBuff);
			newBuff = new NonStackingStatBuff(NonStackingStatBuffType.RNGDATK, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setSecondAtkBuff(newBuff);
			targetMelee = true;
			targetRange = true;
			break;
		case ALLATKPCT:
			newBuff = new NonStackingStatBuff(NonStackingStatBuffType.MELEEATKPCT, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setBuff(newBuff);
			newBuff = new NonStackingStatBuff(NonStackingStatBuffType.RNGDATKPCT, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setSecondAtkBuff(newBuff);
			targetMelee = true;
			targetRange = true;
			break;
		default:
			newBuff = new NonStackingStatBuff(type, this.auraStackingKey, getDataValue(parsedBuff));
			parsedBuff.setBuff(newBuff);
			targetMelee = true;
			targetRange = true;
		}
	}

	@Override
	public void setLevel(CSimulation game, CUnit unit, int level) {
		super.setLevel(game, unit, level);
		if (this.buff != null) {
			this.buff.setLevel(game, unit, level);
		}
		targetsAllowed = levelData.get(getLevel() - 1).getTargetsAllowed();
		range = levelData.get(getLevel() - 1).getArea();
		this.targetMelee = false;
		this.targetRange = false;
		for (StatBuffFromDataField statBuff : this.statBuffDataFields) {
			NonStackingStatBuffType type = statBuff.convertToNonStackingType(levelData.get(getLevel() - 1));
			if (type == null) {
				removeExistingBuffs(game, statBuff);
				createNewBuffs(statBuff);
				continue;
			}
			switch (type) {
			case ALLATK:
				if (statBuff.getSecondAtkBuff() == null) {
					removeExistingBuffs(game, statBuff);
					createNewBuffs(statBuff);
					addNewBuffs(game, statBuff);
				} else if (statBuff.getBuff() == null || statBuff.getBuff().getBuffType() != NonStackingStatBuffType.MELEEATK) {
					removeExistingBuffs(game, statBuff);
					createNewBuffs(statBuff);
					addNewBuffs(game, statBuff);
				} else {
					statBuff.getBuff().setValue(getDataValue(statBuff));
					statBuff.getSecondAtkBuff().setValue(getDataValue(statBuff));
					targetMelee = true;
					targetRange = true;
				}
				break;
			case ALLATKPCT:
				if (statBuff.getSecondAtkBuff() == null) {
					removeExistingBuffs(game, statBuff);
					createNewBuffs(statBuff);
					addNewBuffs(game, statBuff);
				} else if (statBuff.getBuff() == null || statBuff.getBuff().getBuffType() != NonStackingStatBuffType.MELEEATKPCT) {
					removeExistingBuffs(game, statBuff);
					createNewBuffs(statBuff);
					addNewBuffs(game, statBuff);
				} else {
					statBuff.getBuff().setValue(getDataValue(statBuff));
					statBuff.getSecondAtkBuff().setValue(getDataValue(statBuff));
					targetMelee = true;
					targetRange = true;
				}
				break;
			default:
				if ((statBuff.getSecondAtkBuff() != null) || (statBuff.getBuff() == null)) {
					removeExistingBuffs(game, statBuff);
					createNewBuffs(statBuff);
					addNewBuffs(game, statBuff);
				} else if (type != statBuff.getBuff().getBuffType()) {
					removeExistingBuffs(game, statBuff);
					createNewBuffs(statBuff);
					addNewBuffs(game, statBuff);
				} else {
					statBuff.getBuff().setValue(getDataValue(statBuff));
					if (type == NonStackingStatBuffType.MELEEATK || type == NonStackingStatBuffType.MELEEATKPCT) {
						targetMelee = true;
					} else if (type == NonStackingStatBuffType.RNGDATK || type == NonStackingStatBuffType.RNGDATKPCT) {
						targetRange = true;
					} else {
						targetMelee = true;
						targetRange = true;
					}
				}
			}
			// An aura added while disabled has no group until it is enabled.
			for (CUnit unitA : auraGroup == null ? Collections.<CUnit>emptySet() : auraGroup) {
				if (statBuff.getBuff().getBuffType().isHeroStat()) {
					unitA.computeDerivedHeroFields(game, statBuff.getBuff().getBuffType());
				} else {
					unitA.computeDerivedFields(statBuff.getBuff().getBuffType());
				}
				if (statBuff.getSecondAtkBuff() != null) {
					unitA.computeDerivedFields(statBuff.getSecondAtkBuff().getBuffType());
				}
			}
		}
		if (this.rangeOverride != null) {
			this.targetMelee = this.rangeOverride.isTargetMelee();
			this.targetRange = this.rangeOverride.isTargetRange();
		}
	}

	@Override
	protected void onAuraResumed(CSimulation game, CUnit unit) {
		this.fx = game.createPersistentSpellEffectOnUnit(unit, this.getAlias(), CEffectType.TARGET);
	}

	@Override
	protected void beforeAuraStarts(CSimulation game, CUnit unit) {
		if (this.buffId != null) {
			this.buff = new ABGenericAuraBuff(game.getHandleIdAllocator().createId(), this.buffId,
					localStore, this, unit,
					this.leveled, true);
		}
		game.getAbilityData().createAbility(getAlias(), game.getHandleIdAllocator().createId());
	}

	@Override
	protected void onAuraStarted(CSimulation game, CUnit unit) {
		this.fx = game.createPersistentSpellEffectOnUnit(unit, this.getAlias(), CEffectType.TARGET);
	}

	@Override
	public void onRemove(CSimulation game, CUnit unit) {
		super.onRemove(game, unit);
		releaseFx();
	}

	@Override
	public void onDeath(CSimulation game, CUnit unit) {
		super.onDeath(game, unit);
		// The buff of the carrier itself ends with its death, and its art with it.
		releaseFx();
	}

	@Override
	public void onUnitRemovedFromGame(CSimulation game, CUnit unit) {
		super.onUnitRemovedFromGame(game, unit);
		releaseFx();
	}

	@Override
	public void onTick(CSimulation game, CUnit unit) {
		if ((this.fx == null) && (this.auraGroup != null) && !isDisabled() && !unit.isDead()
				&& !unit.isRemovedFromGame()) {
			// Raised again after its art ended with its death.
			this.fx = game.createPersistentSpellEffectOnUnit(unit, this.getAlias(), CEffectType.TARGET);
		}
		super.onTick(game, unit);
	}

	private void releaseFx() {
		if (this.fx != null) {
			this.fx.remove();
			this.fx = null;
		}
	}

	@Override
	protected boolean canJoin(final CUnit enumUnit) {
		// Measured: these take a unit only while it lacks what they restore, and keep it once it is full.
		if ((LIFE_REGEN_AURA.equals(getCode()) && (enumUnit.getLife() >= enumUnit.getMaximumLife()))
				|| (MANA_REGEN_AURA.equals(getCode()) && (enumUnit.getMana() >= enumUnit.getMaximumMana()))) {
			return false;
		}
		// Measured on 1.29: a mana aura (Brilliance Aura, its item and creep kinds) passes by a unit without mana.
		if ((enumUnit.getMaximumMana() <= 0) && restoresOnlyMana()) {
			return false;
		}
		// Measured: an aura for melee and ranged alike also reaches units without an attack (Shade, Devotion Aura).
		if (targetMelee && targetRange) {
			return true;
		}
		return (targetMelee && enumUnit.isUnitType(CUnitTypeJass.MELEE_ATTACKER))
				|| (targetRange && enumUnit.isUnitType(CUnitTypeJass.RANGED_ATTACKER));
	}

	private boolean restoresOnlyMana() {
		for (final StatBuffFromDataField statBuff : this.statBuffDataFields) {
			if (statBuff.getBuff() == null) {
				return false;
			}
			switch (statBuff.getBuff().getBuffType()) {
			case MPGEN:
			case MPGENPCT:
			case MAXMPGENPCT:
				break;
			default:
				return false;
			}
		}
		return !this.statBuffDataFields.isEmpty();
	}

	@Override
	public void addUnitToAura(CSimulation game, CUnit unit) {
		for (StatBuffFromDataField statBuff : this.statBuffDataFields) {
			if ((statBuff.getBuff() == null) || !reaches(game, unit, statBuff)) {
				continue;
			}
			unit.addNonStackingStatBuff(game, statBuff.getBuff());
			if (statBuff.getSecondAtkBuff() != null) {
				unit.addNonStackingStatBuff(game, statBuff.getSecondAtkBuff());
			}
		}
		if (buff != null) {
			unit.addNonStackingDisplayBuff(game, auraStackingKey, buff);
		}
		auraGroup.add(unit);
	}

	@Override
	public void removeUnitFromAura(CSimulation game, CUnit unit) {
		if (buff != null) {
			unit.removeNonStackingDisplayBuff(game, auraStackingKey, buff);
		}
		for (StatBuffFromDataField statBuff : this.statBuffDataFields) {
			if (statBuff.getBuff() == null) {
				continue;
			}
			if (!reaches(game, unit, statBuff)) {
				CIllusionRules.removeIfGiven(game, unit, statBuff.getBuff());
				continue;
			}
			unit.removeNonStackingStatBuff(game, statBuff.getBuff());
			if (statBuff.getSecondAtkBuff() != null) {
				unit.removeNonStackingStatBuff(game, statBuff.getSecondAtkBuff());
			}
		}
		auraGroup.remove(unit);
	}
}
