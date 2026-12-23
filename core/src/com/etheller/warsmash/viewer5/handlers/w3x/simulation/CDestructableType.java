package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.EnumSet;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

public class CDestructableType {

	private final War3ID typeId;
	private final String name;
	private final float maxLife;
	private final EnumSet<CTargetType> targetedAs;
	private final String armorType;
	private final int buildTime;
	private final float occlusionHeight;
	private boolean fatLineOfSight;
	private final ArgbImage pathingPixelMap;
	private final ArgbImage pathingDeathPixelMap;

	private final int goldRepairCost;
	private final int lumberRepairCost;
	private final int repairTime;

	public CDestructableType(final War3ID typeId, final String name, final float maxLife, final EnumSet<CTargetType> targetedAs,
			final String armorType, final int buildTime, final int goldRepairCost, final int lumberRepairCost,
			final int repairTime, final float occlusionHeight, final ArgbImage pathingPixelMap,
			final ArgbImage pathingDeathPixelMap) {
		this.typeId = typeId;
		this.name = name;
		this.maxLife = maxLife;
		this.targetedAs = targetedAs;
		this.armorType = armorType;
		this.buildTime = buildTime;
		this.occlusionHeight = occlusionHeight;
		this.pathingPixelMap = pathingPixelMap;
		this.pathingDeathPixelMap = pathingDeathPixelMap;
		this.goldRepairCost = goldRepairCost;
		this.lumberRepairCost = lumberRepairCost;
		this.repairTime = repairTime;
	}

	public War3ID getTypeId() {
		return this.typeId;
	}

	public String getName() {
		return this.name;
	}

	public float getMaxLife() {
		return this.maxLife;
	}

	public EnumSet<CTargetType> getTargetedAs() {
		return this.targetedAs;
	}

	public String getArmorType() {
		return this.armorType;
	}

	public int getBuildTime() {
		return this.buildTime;
	}

	public int getGoldRepairCost() {
		return goldRepairCost;
	}

	public int getLumberRepairCost() {
		return lumberRepairCost;
	}

	public int getRepairTime() {
		return repairTime;
	}

	/** Whether it blocks sight on every cell it stands on, not only on the one its centre is in. */
	public boolean isFatLineOfSight() {
		return this.fatLineOfSight;
	}

	public void setFatLineOfSight(final boolean fatLineOfSight) {
		this.fatLineOfSight = fatLineOfSight;
	}

	public float getOcclusionHeight() {
		return occlusionHeight;
	}

	public ArgbImage getPathingPixelMap() {
		return this.pathingPixelMap;
	}

	public ArgbImage getPathingDeathPixelMap() {
		return this.pathingDeathPixelMap;
	}
}
