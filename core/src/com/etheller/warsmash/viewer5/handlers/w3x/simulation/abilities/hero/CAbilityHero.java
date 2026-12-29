package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.Aliased;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CStoredUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

public class CAbilityHero extends AbstractCAbility {
	private Set<War3ID> skillsAvailable;
	private final List<CAbility> learnedAbilities;
	private int xp;
	private boolean xpSuspended;
	private int heroLevel = 0;
	private int skillPoints = 1;
	/** Skill points of levels lost in a form without skills; paid with skills once the hero has them again. */
	private int skillPointsOwed;

	private HeroStatValue strength;
	private HeroStatValue agility;
	private HeroStatValue intelligence;
	private int nameIndex;
	private String properName;
	private boolean awaitingRevive;
	/** Only while the price of an awaken is taken, within one call. */
	private transient boolean awakenBeingPaid;
	private boolean reviving;

	public CAbilityHero(final int handleId, final List<War3ID> skillsAvailable) {
		super(handleId, War3ID.fromString("AHer"));
		this.skillsAvailable = new LinkedHashSet<>(skillsAvailable);
		this.learnedAbilities = new ArrayList<>();
		// Measured: a hero with no hero skills has nothing to spend a point on.
		this.skillPoints = this.skillsAvailable.isEmpty() ? 0 : 1;
		setPermanent(true);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		if (this.heroLevel == 0) {
			this.heroLevel = 1;
			this.xp = 0;
			final CUnitType unitType = unit.getUnitType();
			this.strength = new HeroStatValue(unitType.getStartingStrength(), unitType.getStrengthPerLevel());
			this.agility = new HeroStatValue(unitType.getStartingAgility(), unitType.getAgilityPerLevel());
			this.intelligence = new HeroStatValue(unitType.getStartingIntelligence(),
					unitType.getIntelligencePerLevel());
			calculateDerivatedFields(game, unit);

			final int properNamesCount = unitType.getProperNamesCount();
			this.nameIndex = properNamesCount > 0 ? game.getSeededRandom().nextInt(properNamesCount) : 0;

			setHeroName(unitType);
			if (properNamesCount > 0) {
				takeUnusedName(game, unit);
			}
		}
	}

	/** Measured on 1.29: a name another hero of the game has is not given again while the type has others left. */
	private void takeUnusedName(final CSimulation game, final CUnit unit) {
		final Set<String> used = new HashSet<>();
		for (final CUnit other : game.viewUnitsIncludingNew()) {
			final CAbilityHero hero = other == unit ? null : other.getFirstAbilityOfType(CAbilityHero.class);
			if (hero != null) {
				used.add(hero.properName);
			}
		}
		final int drawn = this.nameIndex;
		final int names = Math.min(unit.getUnitType().getHeroProperNames().size(),
				unit.getUnitType().getProperNamesCount());
		for (int i = 1; (i < names) && used.contains(this.properName); i++) {
			this.nameIndex = (drawn + i) % names;
			setHeroName(unit.getUnitType());
		}
		if (used.contains(this.properName)) {
			this.nameIndex = drawn;
			setHeroName(unit.getUnitType());
		}
	}

	public void setHeroName(final CUnitType unitType) {
		String properName;
		final List<String> heroProperNames = unitType.getHeroProperNames();
		final int cnt = unitType.getProperNamesCount() > 0
				? Math.min(heroProperNames.size(), unitType.getProperNamesCount())
				: heroProperNames.size();
		if ((heroProperNames.size() > 0) && (cnt > 0)) {
			properName = heroProperNames.get(this.nameIndex % cnt);
		}
		else {
			properName = WarsmashConstants.DEFAULT_STRING;
		}
		this.properName = properName;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {

	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		final War3ID orderIdAsRawtype = new War3ID(orderId);
		// The order comes from a player's command: only a skill of this hero it may learn now (points, level).
		if (offersSkill(caster, orderIdAsRawtype)) {
			selectHeroSkill(game, caster, orderIdAsRawtype);
		}
		return false;
	}

	private void learnSkill(final CSimulation game, final CUnit caster, final War3ID skillId) {
		final CAbilityData abilityData = game.getAbilityData();
		// A skill whose base ability the engine has no type for is still learned: it is the object data's ability at
		// its level, and a map script reads and acts on that level.
		final int levelCount = abilityData.getLevelCount(skillId);
		if (levelCount >= 0) {
			final CAbilityType<?> abilityType = abilityData.getAbilityType(skillId);
			final CLevelingAbility existingAbility = caster
					.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(skillId));
			if ((existingAbility != null) && (existingAbility.getLevel() >= Math.max(1, levelCount))) {
				return;
			}
			this.skillPoints--;
			if (existingAbility == null) {
				final CAbility newAbility = abilityData.createAbility(skillId, game.getHandleIdAllocator().createId());
				newAbility.setHero(true);
				this.learnedAbilities.add(newAbility);
				caster.add(game, newAbility);
				caster.fireHeroSkillEvents(game, skillId, 1);
			}
			else {
				setSkillLevel(game, caster, skillId, abilityType, existingAbility, existingAbility.getLevel() + 1);
				caster.internalPublishHeroStatsChanged();
				caster.fireHeroSkillEvents(game, skillId, existingAbility.getLevel());
			}
		}
		else {
			game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
					"NOTEXTERN: Ability is not yet programmed, unable to learn!");
		}
	}

	private static void setSkillLevel(final CSimulation game, final CUnit unit, final War3ID skillId,
			final CAbilityType<?> abilityType, final CLevelingAbility ability, final int level) {
		if (abilityType != null) {
			abilityType.setLevel(game, unit, ability, level);
		}
		else {
			ability.setLevel(game, unit, level);
		}
	}

	public void copyProperName(final CAbilityHero source) {
		this.nameIndex = source.nameIndex;
		this.properName = source.properName;
	}

	/**
	 * Gives an illusion the skills its original learned, at their levels, without spending skill points.
	 */
	public void copyLearnedSkills(final CSimulation game, final CUnit unit, final CAbilityHero source) {
		for (final CAbility learned : source.learnedAbilities) {
			if (!(learned instanceof CLevelingAbility) || !(learned instanceof Aliased)) {
				continue;
			}
			final War3ID alias = ((Aliased) learned).getAlias();
			final CAbilityType<?> abilityType = game.getAbilityData().getAbilityType(alias);
			final CAbility copy = game.getAbilityData().createAbility(alias, game.getHandleIdAllocator().createId());
			copy.setHero(true);
			this.learnedAbilities.add(copy);
			unit.add(game, copy);
			final int level = ((CLevelingAbility) learned).getLevel();
			if ((level > 1) && (copy instanceof CLevelingAbility)) {
				setSkillLevel(game, unit, alias, abilityType, (CLevelingAbility) copy, level);
			}
		}
	}

	/**
	 * Gives an illusion its original's level and experience; it gains no level, so there are no level up events or
	 * effects and no experience counts for the player.
	 */
	public void copyHeroLevel(final CSimulation game, final CUnit unit, final CAbilityHero source) {
		this.xp = source.xp;
		this.heroLevel = source.heroLevel;
		this.skillPoints = 0;
		calculateDerivatedFields(game, unit);
		unit.internalPublishHeroStatsChanged();
	}

	/**
	 * A hero restored from a game cache: back at the stored experience, without level up effects.
	 */
	public void setXpQuiet(final CSimulation game, final CUnit unit, final int xp) {
		this.xp = xp;
		levelUpHero(game, unit, false, false);
		calculateDerivatedFields(game, unit);
		unit.internalPublishHeroStatsChanged();
	}

	public void restoreLearnedSkills(final CSimulation game, final CUnit unit,
			final List<CStoredUnit.StoredSkill> skills) {
		for (final CStoredUnit.StoredSkill skill : skills) {
			for (int level = 0; level < skill.level; level++) {
				learnSkill(game, unit, skill.abilityId);
			}
		}
	}

	/**
	 * UnitStripHeroLevel, measured: the hero drops to the experience the lower level starts at and loses the skill
	 * points of those levels; asking for too many stops at level 1. Measured on 1.29: the levels go one at a time;
	 * at each, skill levels the hero level no longer allows are unlearned first, then, while points are missing, a
	 * level of the highest learned skill (the first in the hero's skill list on a tie).
	 */
	public boolean stripLevels(final CSimulation game, final CUnit unit, final int levels) {
		final int newLevel = Math.max(1, this.heroLevel - levels);
		final int lost = this.heroLevel - newLevel;
		if (lost <= 0) {
			return false;
		}
		while (this.heroLevel > newLevel) {
			this.heroLevel--;
			this.skillPoints--;
			if (!isDisabled()) {
				unlearnForHeroLevel(game, unit);
			}
			else if (this.skillPoints < 0) {
				this.skillPoints = 0;
				this.skillPointsOwed++;
			}
		}
		this.xp = newLevel > 1 ? game.getGameplayConstants().getNeedHeroXPSum(newLevel - 1) : 0;
		this.skillPoints = Math.max(0, this.skillPoints);
		calculateDerivatedFields(game, unit);
		unit.internalPublishHeroStatsChanged();
		return true;
	}

	/** The unit is a hero again and has its skills back: levels it lost meanwhile take theirs now. */
	public void unlearnForLevelsLostInForm(final CSimulation game, final CUnit unit) {
		this.skillPoints -= this.skillPointsOwed;
		this.skillPointsOwed = 0;
		unlearnForHeroLevel(game, unit);
		this.skillPoints = Math.max(0, this.skillPoints);
	}

	private void unlearnForHeroLevel(final CSimulation game, final CUnit unit) {
		final CAbilityData abilityData = game.getAbilityData();
		for (final War3ID listed : this.skillsAvailable) {
			War3ID skillId = CAbilityEngineeringUpgrade.resolve(unit, listed);
			CLevelingAbility ability = learnedSkill(unit, skillId);
			while ((ability != null) && (this.heroLevel < abilityData.getHeroRequiredLevel(game, skillId,
					ability.getLevel() - 1))) {
				unlearnSkillLevel(game, unit, skillId, ability);
				skillId = CAbilityEngineeringUpgrade.resolve(unit, listed);
				ability = learnedSkill(unit, skillId);
			}
		}
		while (this.skillPoints < 0) {
			War3ID highestId = null;
			CLevelingAbility highest = null;
			for (final War3ID listed : this.skillsAvailable) {
				final War3ID skillId = CAbilityEngineeringUpgrade.resolve(unit, listed);
				final CLevelingAbility ability = learnedSkill(unit, skillId);
				if ((ability != null) && ((highest == null) || (ability.getLevel() > highest.getLevel()))) {
					highestId = skillId;
					highest = ability;
				}
			}
			if (highest == null) {
				break;
			}
			unlearnSkillLevel(game, unit, highestId, highest);
		}
	}

	private CLevelingAbility learnedSkill(final CUnit unit, final War3ID skillId) {
		final CLevelingAbility ability = unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(skillId));
		if ((ability == null) || !this.learnedAbilities.contains(ability) || (ability.getLevel() <= 0)) {
			return null;
		}
		return ability;
	}

	private void unlearnSkillLevel(final CSimulation game, final CUnit unit, final War3ID skillId,
			final CLevelingAbility ability) {
		final int level = ability.getLevel();
		if (level > 1) {
			setSkillLevel(game, unit, skillId, game.getAbilityData().getAbilityType(skillId), ability, level - 1);
		}
		else {
			this.learnedAbilities.remove(ability);
			unit.remove(game, ability);
		}
		this.skillPoints++;
	}

	/**
	 * Whether the hero has learned a skill that is not in cooldown: what the Tome of Retraining needs. A skill in
	 * cooldown is kept (measured).
	 */
	public boolean isRetrainable(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : this.learnedAbilities) {
			if (isRetrainableSkill(game, unit, ability)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isRetrainableSkill(final CSimulation game, final CUnit unit, final CAbility ability) {
		if (!(ability instanceof Aliased) || !(ability instanceof CLevelingAbility)
				|| (((CLevelingAbility) ability).getLevel() <= 0)) {
			return false;
		}
		if (ability instanceof AbilityBuilderAbility) {
			return ((AbilityBuilderAbility) ability).getCooldownRemainingTicks(game, unit) <= 0;
		}
		return !(ability instanceof CAbilitySpellBase)
				|| (unit.getCooldownRemainingTicks(game, ((CAbilitySpellBase) ability).getCooldownKey()) <= 0);
	}

	/**
	 * Forgets every learned skill that is not in cooldown and gives the skill points of their levels back.
	 */
	public void retrain(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : new ArrayList<>(this.learnedAbilities)) {
			if (!(ability instanceof CLevelingAbility) || !isRetrainableSkill(game, unit, ability)) {
				continue;
			}
			this.skillPoints += Math.max(0, ((CLevelingAbility) ability).getLevel());
			this.learnedAbilities.remove(ability);
			// In a form that is no hero the skills are off already; taken off again they would take their bonus twice.
			if (unit.getAbilities().contains(ability)) {
				unit.remove(game, ability);
			}
		}
		unit.internalPublishHeroStatsChanged();
	}

	/** BlzDeleteHeroAbility: the skill goes without giving its skill points back. */
	public void deleteAbility(final CSimulation game, final CUnit unit, final CAbility ability) {
		this.learnedAbilities.remove(ability);
		unit.remove(game, ability);
	}

	public List<CAbility> getLearnedHeroAbilities() {
		return this.learnedAbilities;
	}

	/**
	 * The skills the hero can learn now: the hero's skill list, each as the unit has it (an Engineering Upgrade stands
	 * an upgraded ability in for the one in the list; measured on 1.29, only the upgraded one can be learned).
	 */
	public List<War3ID> getCurrentSkills(final CUnit unit) {
		final List<War3ID> skills = new ArrayList<>(this.skillsAvailable.size());
		for (final War3ID skill : this.skillsAvailable) {
			skills.add(CAbilityEngineeringUpgrade.resolve(unit, skill));
		}
		return skills;
	}

	/**
	 * Whether any of the hero's skills that its player may use is below its top level; the Learn Skills button is
	 * there only then.
	 */
	public boolean hasSkillToLearn(final CSimulation game, final CUnit unit) {
		final CAbilityData abilityData = game.getAbilityData();
		for (final War3ID skill : getCurrentSkills(unit)) {
			if (isUnavailable(game, unit, skill)) {
				continue;
			}
			final int levelCount = abilityData.getLevelCount(skill);
			if ((levelCount < 0) || (unit.getAbilityLevel(skill) < Math.max(1, levelCount))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Skill levels the hero can still learn: the top levels of its skills minus what it has learned, whatever its
	 * level. Measured on 1.29: points are never given beyond this, see {@link #modifySkillPoints}.
	 */
	public int learnableLevels(final CSimulation game, final CUnit unit) {
		final CAbilityData abilityData = game.getAbilityData();
		int levels = 0;
		for (final War3ID skill : getCurrentSkills(unit)) {
			levels += Math.max(0, Math.max(1, abilityData.getLevelCount(skill)) - skillLevel(unit, skill));
		}
		return levels;
	}

	private int skillLevel(final CUnit unit, final War3ID skill) {
		if (isDisabled()) {
			// In a form that is no hero the unit has none of the skills it learned.
			for (final CAbility learned : this.learnedAbilities) {
				if ((learned instanceof CLevelingAbility) && skill.equals(learned.getAlias())) {
					return ((CLevelingAbility) learned).getLevel();
				}
			}
		}
		return unit.getAbilityLevel(skill);
	}

	/**
	 * UnitModifySkillPoints, measured on 1.29: a gain is cut to the levels the hero can still learn (a hero with every
	 * skill maxed gains none, one with five levels left gains at most five per call; points it already holds do not
	 * count against that), a loss stops at 0. The result is true whenever the request would change the points: a gain
	 * that is cut to nothing still reports true, a loss at 0 false.
	 */
	public boolean modifySkillPoints(final CSimulation game, final CUnit unit, final int delta) {
		final boolean changes = Math.max(0, this.skillPoints + delta) != this.skillPoints;
		this.skillPoints = Math.max(0, this.skillPoints + Math.min(delta, learnableLevels(game, unit)));
		unit.internalPublishHeroStatsChanged();
		return changes;
	}

	/** A script took the skill from the hero's player: it is not offered, but the script itself can still teach it. */
	public static boolean isUnavailable(final CSimulation game, final CUnit unit, final War3ID skill) {
		return game.getPlayer(unit.getPlayerIndex()).isAbilityDisabled(skill);
	}

	private boolean offersSkill(final CUnit unit, final War3ID skillId) {
		for (final War3ID skill : this.skillsAvailable) {
			if (CAbilityEngineeringUpgrade.resolve(unit, skill).equals(skillId)) {
				return true;
			}
		}
		return false;
	}

	public void selectHeroSkill(final CSimulation game, final CUnit caster, final War3ID skillId) {
		// A skill the hero does not have among its own is not learned; computer scripts ask for every one in turn.
		if (!offersSkill(caster, skillId)) {
			return;
		}
		if (!CAbilityEngineeringUpgrade.resolve(caster, skillId).equals(skillId)) {
			// An upgraded ability stands in for this one: only that one can be learned (measured on 1.29).
			return;
		}
		final BooleanAbilityActivationReceiver activationReceiver = new BooleanAbilityActivationReceiver();
		if (!isDisabled()) {
			checkCanLearn(game, caster, skillId, activationReceiver);
		}
		if (activationReceiver.isOk()) {
			learnSkill(game, caster, skillId);
		}
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		final War3ID orderIdAsRawtype = new War3ID(orderId);
		if (offersSkill(unit, orderIdAsRawtype)) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public <T> T visit(final CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		final War3ID orderIdAsRawtype = new War3ID(orderId);
		if (offersSkill(unit, orderIdAsRawtype) && isUnavailable(game, unit, orderIdAsRawtype)) {
			receiver.techtreeMaximumReached();
		}
		else {
			checkCanLearn(game, unit, orderIdAsRawtype, receiver);
		}
	}

	private void checkCanLearn(final CSimulation game, final CUnit unit, final War3ID orderIdAsRawtype,
			final AbilityActivationReceiver receiver) {
		if (offersSkill(unit, orderIdAsRawtype)) {
			if (this.skillPoints > 0) {
				final CAbilityData abilityData = game.getAbilityData();
				final int priorLevel = unit.getAbilityLevel(orderIdAsRawtype);
				final int heroRequiredLevel = abilityData.getHeroRequiredLevel(game, orderIdAsRawtype, priorLevel);
				final int levelCount = abilityData.getLevelCount(orderIdAsRawtype);
				// TODO check abilityType.getRequiredLevel() which api doesn't currently offer!!
				if ((levelCount < 0) || (priorLevel < Math.max(1, levelCount))) {
					if (this.heroLevel >= heroRequiredLevel) {
						receiver.useOk();
					}
					else {
						receiver.missingHeroLevelRequirement(heroRequiredLevel);
					}
				}
				else {
					receiver.techtreeMaximumReached();
				}
			}
			else {
				receiver.noHeroSkillPointsAvailable();
			}
		}
		else {
			receiver.useOk();
		}
	}

	public int getSkillPoints() {
		return this.skillPoints;
	}

	public void setSkillPoints(final int skillPoints) {
		this.skillPoints = skillPoints;
	}

	public int getXp() {
		return this.xp;
	}

	public boolean isXpSuspended() {
		return this.xpSuspended;
	}

	public void setXpSuspended(final boolean xpSuspended) {
		this.xpSuspended = xpSuspended;
	}

	public void setXp(final int xp) {
		this.xp = xp;
	}

	public int getHeroLevel() {
		return this.heroLevel;
	}

	public HeroStatValue getStrength() {
		return this.strength;
	}

	public HeroStatValue getAgility() {
		return this.agility;
	}

	public HeroStatValue getIntelligence() {
		return this.intelligence;
	}

	public String getProperName() {
		return this.properName;
	}

	public void setProperName(final String properName) {
		this.properName = properName;
	}

	public void setAwaitingRevive(final boolean awaitingRevive) {
		this.awaitingRevive = awaitingRevive;
	}

	public boolean isAwakenBeingPaid() {
		return this.awakenBeingPaid;
	}

	public void setAwakenBeingPaid(final boolean awakenBeingPaid) {
		this.awakenBeingPaid = awakenBeingPaid;
	}

	public boolean isAwaitingRevive() {
		return this.awaitingRevive;
	}

	public void setReviving(final boolean reviving) {
		this.reviving = reviving;
	}

	public boolean isReviving() {
		return this.reviving;
	}

	/**
	 * Measured (1.29): a level gained or an attribute set by a script raises the current life and mana by the rise of
	 * the maximums (not by their share).
	 */
	private void raisingMaximums(final CSimulation simulation, final CUnit unit, final Runnable change) {
		final int oldMaximumLife = unit.getMaximumLife();
		final float oldLife = unit.getLife();
		final int oldMaximumMana = unit.getMaximumMana();
		final float oldMana = unit.getMana();
		change.run();
		if (unit.isDead()) {
			return;
		}
		final int lifeGain = unit.getMaximumLife() - oldMaximumLife;
		final int manaGain = unit.getMaximumMana() - oldMaximumMana;
		if (lifeGain > 0) {
			unit.setLife(simulation, Math.min(unit.getMaximumLife(), oldLife + lifeGain));
		}
		if (manaGain > 0) {
			unit.setMana(Math.min(unit.getMaximumMana(), oldMana + manaGain));
		}
	}

	public void setStrengthBaseRaisingMaximums(final CSimulation game, final CUnit unit, final int strengthBase) {
		raisingMaximums(game, unit, () -> setStrengthBase(game, unit, strengthBase));
		unit.internalPublishHeroStatsChanged();
	}

	public void setAgilityBaseRaisingMaximums(final CSimulation game, final CUnit unit, final int agilityBase) {
		raisingMaximums(game, unit, () -> setAgilityBase(game, unit, agilityBase));
		unit.internalPublishHeroStatsChanged();
	}

	public void setIntelligenceBaseRaisingMaximums(final CSimulation game, final CUnit unit,
			final int intelligenceBase) {
		raisingMaximums(game, unit, () -> setIntelligenceBase(game, unit, intelligenceBase));
		unit.internalPublishHeroStatsChanged();
	}

	/**
	 * Measured on 1.29 with the natives, tomes and level items: there is one pair of level events for each gain, however
	 * many levels it is, and they read the level, the experience and the skill points the hero ends with.
	 */
	private void levelUpHero(final CSimulation simulation, final CUnit unit, final boolean showEffect,
			final boolean fillMaximumGain) {
		final CGameplayConstants gameplayConstants = simulation.getGameplayConstants();
		final int levelBefore = this.heroLevel;
		while ((this.heroLevel < gameplayConstants.getMaxHeroLevel())
				&& (this.xp >= gameplayConstants.getNeedHeroXPSum(this.heroLevel))) {
			this.heroLevel++;
			// Measured: a level gives its point only while the hero has a skill level to spend it on, and holds the
			// points it has above that back down.
			if (this.skillPointsOwed > 0) {
				this.skillPointsOwed--;
			}
			else {
				this.skillPoints = Math.min(this.skillPoints + 1, learnableLevels(simulation, unit));
			}
			if (fillMaximumGain) {
				raisingMaximums(simulation, unit, () -> calculateDerivatedFields(simulation, unit));
			}
			else {
				calculateDerivatedFields(simulation, unit);
			}
		}
		clampXpAtLevelCap(simulation);
		if (this.heroLevel > levelBefore) {
			simulation.unitGainLevelEvent(unit, showEffect);
		}
	}

	public void addXp(final CSimulation simulation, final CUnit unit, final int xp, final boolean showEffect) {
		final float gained = xp * simulation.getPlayer(unit.getPlayerIndex()).getHandicapXP();
		changeXp(simulation, unit, (int) (this.xp + gained), showEffect);
	}

	/**
	 * Measured on 1.29: the XP a script gives (AddHeroXP, SetHeroXP, SetHeroLevel) is not scaled by the player's XP
	 * handicap, which only scales what the hero earns.
	 */
	public void addXpUnscaled(final CSimulation simulation, final CUnit unit, final int xp, final boolean showEffect) {
		changeXp(simulation, unit, xpWith(xp), showEffect);
	}

	private int xpWith(final int gained) {
		return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, (long) this.xp + gained));
	}

	private void changeXp(final CSimulation simulation, final CUnit unit, final int xp, final boolean showEffect) {
		final int before = this.xp;
		this.xp = xp;
		simulation.getPlayer(unit.getPlayerIndex()).addExperienceGained(this.xp - before);
		levelUpHero(simulation, unit, showEffect, true);
		unit.internalPublishHeroStatsChanged();
	}

	// A hero at the level cap keeps exactly the experience that level needs: anything above it is dropped.
	private void clampXpAtLevelCap(final CSimulation simulation) {
		final CGameplayConstants gameplayConstants = simulation.getGameplayConstants();
		final int maxHeroLevel = gameplayConstants.getMaxHeroLevel();
		if (this.heroLevel >= maxHeroLevel) {
			final int capXp = maxHeroLevel > 1 ? gameplayConstants.getNeedHeroXPSum(maxHeroLevel - 1) : 0;
			if (this.xp > capXp) {
				this.xp = capXp;
			}
		}
	}

	// In the original engine setXp is only called if the passed xp value > the
	// hero's current xp.
	// setXp cannot be used to decrease the hero's xp or level.
	public void setXp(final CSimulation simulation, final CUnit unit, final int xp, final boolean showEyeCandy) {
		if (xp > this.xp) {
			changeXp(simulation, unit, xp, showEyeCandy);
		}
	}

	/** SetHeroLevel. Measured on 1.29: a hero whose experience is suspended does not change at all. */
	public void setHeroLevelByScript(final CSimulation simulation, final CUnit unit, final int level,
			final boolean showEffect) {
		if (!this.xpSuspended) {
			setHeroLevel(simulation, unit, level, showEffect);
		}
	}

	public void setHeroLevel(final CSimulation simulation, final CUnit unit, final int level,
			final boolean showEffect) {
		final CGameplayConstants gameplayConstants = simulation.getGameplayConstants();
		final int neededTotalXp = gameplayConstants.getNeedHeroXPSum(level - 1);
		if (this.xp < neededTotalXp) {
			changeXp(simulation, unit, neededTotalXp, showEffect);
		}
		// Measured: a level below the hero's own changes nothing; only UnitStripHeroLevel lowers a level.
	}

	public void setStrengthBase(final CSimulation game, final CUnit unit, final int strengthBase) {
		this.strength.setBase(strengthBase);
		calculateDerivatedFields(game, unit);
	}

	public void setAgilityBase(final CSimulation game, final CUnit unit, final int agilityBase) {
		this.agility.setBase(agilityBase);
		calculateDerivatedFields(game, unit);
	}

	public void setIntelligenceBase(final CSimulation game, final CUnit unit, final int intelligenceBase) {
		this.intelligence.setBase(intelligenceBase);
		calculateDerivatedFields(game, unit);
	}

	public void setStrengthBuffBonus(final CSimulation game, final CUnit unit, final int strengthBuffBonus) {
		this.strength.setBuffBonus(strengthBuffBonus);
		calculateDerivatedFields(game, unit);
	}

	public void setAgilityBuffBonus(final CSimulation game, final CUnit unit, final int agilityBuffBonus) {
		this.agility.setBuffBonus(agilityBuffBonus);
		calculateDerivatedFields(game, unit);
	}

	public void setIntelligenceBuffBonus(final CSimulation game, final CUnit unit, final int intelligenceBuffBonus) {
		this.intelligence.setBuffBonus(intelligenceBuffBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addStrengthBonus(final CSimulation game, final CUnit unit, final int strengthBonus) {
		this.strength.setBonus(this.strength.getBonus() + strengthBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addAgilityBonus(final CSimulation game, final CUnit unit, final int agilityBonus) {
		this.agility.setBonus(this.agility.getBonus() + agilityBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addIntelligenceBonus(final CSimulation game, final CUnit unit, final int intelligenceBonus) {
		this.intelligence.setBonus(this.intelligence.getBonus() + intelligenceBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addStrengthBase(final CSimulation game, final CUnit unit, final int strengthBonus) {
		this.strength.setBase(this.strength.getBase() + strengthBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addAgilityBase(final CSimulation game, final CUnit unit, final int agilityBonus) {
		this.agility.setBase(this.agility.getBase() + agilityBonus);
		calculateDerivatedFields(game, unit);
	}

	public void addIntelligenceBase(final CSimulation game, final CUnit unit, final int intelligenceBonus) {
		this.intelligence.setBase(this.intelligence.getBase() + intelligenceBonus);
		calculateDerivatedFields(game, unit);
	}

	private HeroStatValue getStat(final CPrimaryAttribute attribute) {
		switch (attribute) {
		case AGILITY:
			return this.agility;
		case INTELLIGENCE:
			return this.intelligence;
		default:
		case STRENGTH:
			return this.strength;
		}
	}

	public void calculateDerivatedFields(final CSimulation game, final CUnit unit) {
		final CGameplayConstants gameplayConstants = game.getGameplayConstants();
		final int prevStrength = this.strength.getCurrent();
		final int prevAgility = this.agility.getCurrent();
		final int prevIntelligence = this.intelligence.getCurrent();
		this.strength.calculate(this.heroLevel);
		this.agility.calculate(this.heroLevel);
		this.intelligence.calculate(this.heroLevel);
		final int currentStrength = this.strength.getCurrent();
		final int currentIntelligence = this.intelligence.getCurrent();
		final int currentAgility = this.agility.getCurrent();

		final HeroStatValue primaryAttributeStat = getStat(unit.getUnitType().getPrimaryAttribute());
		final int primaryAttributeBase = primaryAttributeStat.getCurrentBase();
		final int primaryAttributeBonus = primaryAttributeStat.getBonus() + primaryAttributeStat.getBuffBonus();
		final float agiAttackSpeedBonus = gameplayConstants.getAgiAttackSpeedBonus() * currentAgility;
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			attack.setPrimaryAttributePermanentDamageBonus(
					(int) (primaryAttributeBase * gameplayConstants.getStrAttackBonus()));
			attack.setPrimaryAttributeTemporaryDamageBonus(
					(int) (primaryAttributeBonus * gameplayConstants.getStrAttackBonus()));
			attack.setAgilityAttackSpeedBonus(agiAttackSpeedBonus);
		}

		// The whole points of the attribute before and after: rounding each change by itself would leave a rest behind.
		final int hitPointIncrease = Math.round(gameplayConstants.getStrHitPointBonus() * currentStrength)
				- Math.round(gameplayConstants.getStrHitPointBonus() * prevStrength);
		final int oldMaximumLife = unit.getMaximumLife();
		final float oldLife = unit.getLife();
		// The attribute bonus goes into the base maximum: the buffs on top (Metamorphosis) are not counted twice.
		unit.setMaximumLife(unit.getBaseMaximumLife() + hitPointIncrease);
		unit.keepLifeShare(game, oldLife, oldMaximumLife);

		final int manaPointIncrease = Math.round(gameplayConstants.getIntManaBonus() * currentIntelligence)
				- Math.round(gameplayConstants.getIntManaBonus() * prevIntelligence);
		final int oldMaximumMana = unit.getMaximumMana();
		final float oldMana = unit.getMana();
		unit.setMaximumMana(unit.getBaseMaximumMana() + manaPointIncrease);
		// A hero without mana gets an empty pool with its first Intelligence.
		final float newMana = oldMaximumMana > 0 ? (oldMana * unit.getMaximumMana()) / oldMaximumMana : 0;
		unit.setMana(newMana);

		// Read only now: the script told of the life and mana above may have set the attributes anew.
		final float agilityDefenseBonus = gameplayConstants.getAgiDefenseBase()
				+ (gameplayConstants.getAgiDefenseBonus() * this.agility.getCurrentBase());
		unit.setAgilityDefensePermanentBonus(agilityDefenseBonus);
		unit.setAgilityDefenseTemporaryBonus(gameplayConstants.getAgiDefenseBonus()
				* (this.agility.getBonus() + this.agility.getBuffBonus()));
		unit.setAgilityMoveBonus(gameplayConstants.getAgiMoveBonus() * this.agility.getCurrent());
		updateAttributeRegen(game, unit);
	}

	/** What Strength and Intelligence add to the regeneration; it depends on the owner of the hero too. */
	public void updateAttributeRegen(final CSimulation game, final CUnit unit) {
		final CGameplayConstants gameplayConstants = game.getGameplayConstants();
		final float factor = game.getPlayer(unit.getPlayerIndex()).getAttributeRegenFactor();
		unit.setLifeRegenStrengthBonus(this.strength.getCurrent() * gameplayConstants.getStrRegenBonus() * factor);
		unit.setManaRegenIntelligenceBonus(
				this.intelligence.getCurrent() * gameplayConstants.getIntRegenBonus() * factor);
	}

	public static final class HeroStatValue {
		private final float perLevelFactor;
		private int base;
		private int bonus;
		private int buffbonus = 0;
		private int currentBase;
		private int current;

		private HeroStatValue(final int base, final float perLevelFactor) {
			this.base = base;
			this.perLevelFactor = perLevelFactor;
		}

		public void calculate(final int level) {
			this.currentBase = this.base + (int) ((level - 1) * this.perLevelFactor);
			this.current = this.currentBase + (this.bonus + this.buffbonus);
		}

		public void setBase(final int base) {
			this.base = base;
		}

		public void setBonus(final int bonus) {
			this.bonus = bonus;
		}

		public void setBuffBonus(final int buffbonus) {
			this.buffbonus = buffbonus;
		}

		public int getBase() {
			return this.base;
		}

		public int getCurrentBase() {
			return this.currentBase;
		}

		public int getBonus() {
			return this.bonus;
		}

		public int getBuffBonus() {
			return this.buffbonus;
		}

		public int getCurrent() {
			return this.current;
		}

		public String getDisplayText() {
			String text = Integer.toString(this.currentBase);
			if ((this.bonus + this.buffbonus) != 0) {
				if ((this.bonus + this.buffbonus) > 0) {
					text += "|cFF00FF00 +" + (this.bonus + this.buffbonus) + "";
				}
				else {
					text += "|cFFFF0000 " + (this.bonus + this.buffbonus) + "";
				}
			}
			return text;
		}
	}

	public Set<War3ID> getSkillsAvailable() {
		return this.skillsAvailable;
	}

	public void setSkillsAvailable(final List<War3ID> skillsAvailable) {
		this.skillsAvailable = new LinkedHashSet<>(skillsAvailable);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return false;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.CORE;
	}
}
