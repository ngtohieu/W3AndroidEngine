package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/**
 * What the Hero Arena console draws of the simulation: the unit it shows (its life, mana, experience, skills, items
 * and range), the units of the selection and the buttons of the minions. Writer: whoever runs the steps, with the rest
 * of the frame. Reader: the render thread, which draws from this copy and never from the units themselves.
 */
public final class ArenaHudModel {
	public static final int MAX_SKILLS = 12;
	public static final int MAX_ABILITIES = 64;
	public static final int MAX_GROUPS = 16;
	public static final int MAX_GROUP_UNITS = 24;

	/** Whoever fills the model for the frame (the interface of the Hero Arena scheme). */
	public interface Source {
		void fill(CSimulation game, UiFrameState state);
	}

	public static final int MAX_STICK = UiFrameState.MAX_SELECTED + 1;

	/** The hero the scheme acts for (a handle), 0 for none; written whenever the scheme is in force. */
	public int schemeHero;
	public boolean schemeHeroDead;
	/** The hero has an attack. */
	public boolean schemeHeroAttacks;
	public War3ID schemeHeroType;
	public float schemeHeroX;
	public float schemeHeroY;
	/** The hero the player selected alone last is dead, or, when none was chosen, the one the scheme acts for. */
	public boolean chosenHeroDead;
	/** The target the hero was locked on when the frame was written and what the lock asks of it, 0 for none. */
	public int lockTarget;
	public int lockSerial;
	/** Why the hero can attack it no more, null while it can. */
	public String lockLost;
	public float lockDistance;
	/** The hero's acquisition range. */
	public float lockRange;
	/** The unit or destructable a finger aimed at when the frame was written and what the aim asks of it, 0 for none. */
	public int aimTarget;
	public int aimSerial;
	/** A unit the hero may deny, when it is an ally. */
	public boolean aimDeniable;
	/** A destructable the hero's attack can hit. */
	public boolean aimHeroAttacks;
	/** A destructable minions sent there attack. */
	public boolean aimMinionsAttack;
	/**
	 * What the stick needs of the units it may walk: the selected units in selection order, then the hero when it is
	 * not among them.
	 */
	public int stickCount;
	/** How many of them, from the first on, are of the selection. */
	public int stickSelected;
	public final int[] stickUnit = new int[MAX_STICK];
	/** The unit is the player's (or shared), visible, alive and able to move. */
	public final boolean[] stickDrivable = new boolean[MAX_STICK];
	/** The unit carries out a spell or an item now, or walks into range for one. */
	public final boolean[] stickBusy = new boolean[MAX_STICK];
	public final float[] stickX = new float[MAX_STICK];
	public final float[] stickY = new float[MAX_STICK];
	/** Handle of the unit's move ability, 0 for none. */
	public final int[] stickMove = new int[MAX_STICK];

	/**
	 * The place among the stick's units of the one the camera follows: the hero when the stick walks it, else the first
	 * unit of the selection it walks; -1 for none.
	 */
	public int stickFocus() {
		int first = -1;
		for (int i = 0; i < this.stickSelected; i++) {
			if (this.stickDrivable[i]) {
				if (this.stickUnit[i] == this.schemeHero) {
					return i;
				}
				if (first < 0) {
					first = i;
				}
			}
		}
		if (first >= 0) {
			return first;
		}
		// the hero stands last when the selection does not hold it
		return (this.stickCount > this.stickSelected) && this.stickDrivable[this.stickSelected] ? this.stickSelected : -1;
	}

	/** The teams' heroes of the bar, written whenever the scheme is in force (the console up or not). */
	public final ArenaRosterModel roster = new ArenaRosterModel();

	/** Whether the frame carries a reading at all: the console was on when it was written. */
	public boolean written;
	/** Handle of the unit the console shows, 0 for none. */
	public int unit;
	/** The unit is the local player's. */
	public boolean owned;
	public boolean building;
	public boolean hero;
	public boolean dead;
	public War3ID typeId;
	/** The race whose frame the unit's portrait and bars wear. */
	public int frameRace;
	public float x;
	public float y;
	/** The unit's attack range, 0 for none. */
	public float attackRange;
	public int life;
	public int maxLife;
	public int mana;
	public int maxMana;
	public int heroLevel = -1;
	public int skillPoints = -1;
	/** The share of the experience the hero's next level asks for that it has, 0 to 1. */
	public float xpRatio;
	/** Handle of the hero's own ability, the one skills are learned through; 0 for a unit that is no hero. */
	public int heroAbility;
	public int itemCapacity;
	/** The local player's gold, for the shop window. */
	public int gold;
	/** Which items the hero the console acts for carries, as a number that changes when they do. */
	public long buyerItems = 17;

	public int skillCount;
	public final War3ID[] skill = new War3ID[MAX_SKILLS];
	public final int[] skillLevel = new int[MAX_SKILLS];
	public final int[] skillMaxLevel = new int[MAX_SKILLS];
	public final boolean[] skillLearnable = new boolean[MAX_SKILLS];
	public final boolean[] skillAttribute = new boolean[MAX_SKILLS];
	/** Handle of the learned skill's ability, 0 while it is not learned. */
	public final int[] skillAbility = new int[MAX_SKILLS];
	/** Handles of the unit's abilities in the order its ability list holds them. */
	public int abilityCount;
	public final int[] abilityHandle = new int[MAX_ABILITIES];

	public int selectedCount;
	public final int[] selectedUnit = new int[UiFrameState.MAX_SELECTED];
	public final War3ID[] selectedType = new War3ID[UiFrameState.MAX_SELECTED];
	public final float[] selectedShare = new float[UiFrameState.MAX_SELECTED];

	/** The minions the hero's skills made: one group a skill. */
	public int skillGroupCount;
	public final War3ID[] skillGroupSkill = new War3ID[MAX_GROUPS];
	public final int[] skillGroupCountOf = new int[MAX_GROUPS];
	/** The minions no skill made, one group a unit type. */
	public int typeGroupCount;
	public final War3ID[] typeGroupType = new War3ID[MAX_GROUPS];
	public final String[] typeGroupName = new String[MAX_GROUPS];
	public final int[] typeGroupCountOf = new int[MAX_GROUPS];
	/** The weakest unit's share of its life. */
	public final float[] typeGroupLife = new float[MAX_GROUPS];
	/** The units of each group of the types, by handle, for selecting them. */
	public final int[][] typeGroupUnits = new int[MAX_GROUPS][MAX_GROUP_UNITS];
	/** Changes whenever the buttons the minions give may change. */
	public int minionVersion;

	public void clear() {
		this.written = false;
		this.schemeHero = 0;
		this.schemeHeroDead = false;
		this.schemeHeroAttacks = false;
		this.schemeHeroType = null;
		this.schemeHeroX = 0;
		this.schemeHeroY = 0;
		this.chosenHeroDead = false;
		this.lockTarget = 0;
		this.lockSerial = 0;
		this.lockLost = null;
		this.lockDistance = 0;
		this.lockRange = 0;
		this.aimTarget = 0;
		this.aimSerial = 0;
		this.aimDeniable = false;
		this.aimHeroAttacks = false;
		this.aimMinionsAttack = false;
		this.stickCount = 0;
		this.stickSelected = 0;
		this.unit = 0;
		this.owned = false;
		this.building = false;
		this.hero = false;
		this.dead = false;
		this.typeId = null;
		this.frameRace = 0;
		this.x = 0;
		this.y = 0;
		this.attackRange = 0;
		this.life = 0;
		this.maxLife = 0;
		this.mana = 0;
		this.maxMana = 0;
		this.heroLevel = -1;
		this.skillPoints = -1;
		this.xpRatio = 0;
		this.heroAbility = 0;
		this.itemCapacity = 0;
		this.gold = 0;
		this.buyerItems = 17;
		this.skillCount = 0;
		this.abilityCount = 0;
		this.selectedCount = 0;
		this.skillGroupCount = 0;
		this.typeGroupCount = 0;
	}

	/** The place of the ability in the unit's ability list, -1 for one the list does not hold. */
	public int abilityPlace(final int handle) {
		for (int i = 0; i < this.abilityCount; i++) {
			if (this.abilityHandle[i] == handle) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Whether the ability stands in the unit's ability list after the learned skill's own ability and before the next
	 * learned skill's: a variant a map keeps beside the skill and swaps in and out of the card.
	 */
	public boolean followsSkill(final int skillIndex, final int handle) {
		final int own = this.skillAbility[skillIndex] == 0 ? -1 : abilityPlace(this.skillAbility[skillIndex]);
		final int place = abilityPlace(handle);
		if ((own < 0) || (place <= own)) {
			return false;
		}
		for (int k = 0; k < this.skillCount; k++) {
			final int other = this.skillAbility[k] == 0 ? -1 : abilityPlace(this.skillAbility[k]);
			if ((k != skillIndex) && (other > own) && (other <= place)) {
				return false;
			}
		}
		return true;
	}

	/** The group of the skill's minions, -1 for none. */
	public int skillGroupOf(final War3ID skillId) {
		if (skillId != null) {
			for (int i = 0; i < this.skillGroupCount; i++) {
				if (skillId.equals(this.skillGroupSkill[i])) {
					return i;
				}
			}
		}
		return -1;
	}

	/** The group of the unit type's minions, -1 for none. */
	public int typeGroupOf(final War3ID type) {
		if (type != null) {
			for (int i = 0; i < this.typeGroupCount; i++) {
				if (type.equals(this.typeGroupType[i])) {
					return i;
				}
			}
		}
		return -1;
	}

	/**
	 * Whether the buttons of the minions no skill made belong on the console: it shows the hero they follow, one of
	 * them, or no unit at all, but not some other unit (a courier, a ward, a building).
	 */
	public boolean showsMinionButtons() {
		if ((this.unit == 0) || (this.unit == this.schemeHero)) {
			return true;
		}
		for (int i = 0; i < this.typeGroupCount; i++) {
			final int count = Math.min(MAX_GROUP_UNITS, this.typeGroupCountOf[i]);
			for (int u = 0; u < count; u++) {
				if (this.typeGroupUnits[i][u] == this.unit) {
					return true;
				}
			}
		}
		return false;
	}

	public void copyFrom(final ArenaHudModel other) {
		this.roster.copyFrom(other.roster);
		this.schemeHero = other.schemeHero;
		this.schemeHeroDead = other.schemeHeroDead;
		this.schemeHeroAttacks = other.schemeHeroAttacks;
		this.schemeHeroType = other.schemeHeroType;
		this.schemeHeroX = other.schemeHeroX;
		this.schemeHeroY = other.schemeHeroY;
		this.chosenHeroDead = other.chosenHeroDead;
		this.lockTarget = other.lockTarget;
		this.lockSerial = other.lockSerial;
		this.lockLost = other.lockLost;
		this.lockDistance = other.lockDistance;
		this.lockRange = other.lockRange;
		this.aimTarget = other.aimTarget;
		this.aimSerial = other.aimSerial;
		this.aimDeniable = other.aimDeniable;
		this.aimHeroAttacks = other.aimHeroAttacks;
		this.aimMinionsAttack = other.aimMinionsAttack;
		this.stickCount = other.stickCount;
		this.stickSelected = other.stickSelected;
		System.arraycopy(other.stickUnit, 0, this.stickUnit, 0, other.stickCount);
		System.arraycopy(other.stickDrivable, 0, this.stickDrivable, 0, other.stickCount);
		System.arraycopy(other.stickBusy, 0, this.stickBusy, 0, other.stickCount);
		System.arraycopy(other.stickX, 0, this.stickX, 0, other.stickCount);
		System.arraycopy(other.stickY, 0, this.stickY, 0, other.stickCount);
		System.arraycopy(other.stickMove, 0, this.stickMove, 0, other.stickCount);
		this.written = other.written;
		if (!other.written) {
			return;
		}
		this.unit = other.unit;
		this.owned = other.owned;
		this.building = other.building;
		this.hero = other.hero;
		this.dead = other.dead;
		this.typeId = other.typeId;
		this.frameRace = other.frameRace;
		this.x = other.x;
		this.y = other.y;
		this.attackRange = other.attackRange;
		this.life = other.life;
		this.maxLife = other.maxLife;
		this.mana = other.mana;
		this.maxMana = other.maxMana;
		this.heroLevel = other.heroLevel;
		this.skillPoints = other.skillPoints;
		this.xpRatio = other.xpRatio;
		this.heroAbility = other.heroAbility;
		this.itemCapacity = other.itemCapacity;
		this.gold = other.gold;
		this.buyerItems = other.buyerItems;
		this.skillCount = other.skillCount;
		System.arraycopy(other.skill, 0, this.skill, 0, other.skillCount);
		System.arraycopy(other.skillLevel, 0, this.skillLevel, 0, other.skillCount);
		System.arraycopy(other.skillMaxLevel, 0, this.skillMaxLevel, 0, other.skillCount);
		System.arraycopy(other.skillLearnable, 0, this.skillLearnable, 0, other.skillCount);
		System.arraycopy(other.skillAttribute, 0, this.skillAttribute, 0, other.skillCount);
		System.arraycopy(other.skillAbility, 0, this.skillAbility, 0, other.skillCount);
		this.abilityCount = other.abilityCount;
		System.arraycopy(other.abilityHandle, 0, this.abilityHandle, 0, other.abilityCount);
		this.selectedCount = other.selectedCount;
		System.arraycopy(other.selectedUnit, 0, this.selectedUnit, 0, other.selectedCount);
		System.arraycopy(other.selectedType, 0, this.selectedType, 0, other.selectedCount);
		System.arraycopy(other.selectedShare, 0, this.selectedShare, 0, other.selectedCount);
		this.skillGroupCount = other.skillGroupCount;
		for (int i = 0; i < other.skillGroupCount; i++) {
			this.skillGroupSkill[i] = other.skillGroupSkill[i];
			this.skillGroupCountOf[i] = other.skillGroupCountOf[i];
		}
		this.typeGroupCount = other.typeGroupCount;
		for (int i = 0; i < other.typeGroupCount; i++) {
			this.typeGroupType[i] = other.typeGroupType[i];
			this.typeGroupName[i] = other.typeGroupName[i];
			this.typeGroupCountOf[i] = other.typeGroupCountOf[i];
			this.typeGroupLife[i] = other.typeGroupLife[i];
			System.arraycopy(other.typeGroupUnits[i], 0, this.typeGroupUnits[i], 0,
					Math.min(MAX_GROUP_UNITS, other.typeGroupCountOf[i]));
		}
		this.minionVersion = other.minionVersion;
	}
}
