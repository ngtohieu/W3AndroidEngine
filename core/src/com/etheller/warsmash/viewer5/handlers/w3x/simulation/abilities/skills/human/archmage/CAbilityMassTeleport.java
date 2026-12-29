package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTeleportPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityUnitOrPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityMassTeleport extends CAbilityUnitOrPointTargetSpellBase {
	// Only the caster's own units go along, flying ones too, whatever the data's target flags say; never wards.
	private static final Set<CTargetType> TELEPORTED_UNITS = Collections.unmodifiableSet(EnumSet.of(CTargetType.AIR,
			CTargetType.GROUND, CTargetType.PLAYERUNITS, CTargetType.VULNERABLE, CTargetType.INVULNERABLE));

	private int numberOfUnitsTeleported;
	private boolean useTeleportClustering;
	private float castingDelay;
	private float areaOfEffect;

	private int channelEndTick;
	private boolean targetPausedBefore;
	private SimulationRenderComponentModel sourceAreaEffectRenderComponent;
	private SimulationRenderComponentModel targetAreaEffectRenderComponent;

	public CAbilityMassTeleport(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	// A magic-immune unit is as good a target as any other.
	@Override
	protected boolean isResistedByMagicImmunity() {
		return false;
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.massteleport;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		numberOfUnitsTeleported = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		useTeleportClustering = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_C + level, 0);
		castingDelay = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		// Measured: the target may be a seen unit of any owner, enemies and creeps too, and the caster itself, despite
		// "player,neutral,ally".
		final EnumSet<CTargetType> targetsAllowed = EnumSet.copyOf(getTargetsAllowed());
		targetsAllowed.add(CTargetType.FRIEND);
		targetsAllowed.add(CTargetType.NEUTRAL);
		if (getItem() == null) {
			targetsAllowed.add(CTargetType.ENEMIES);
		}
		targetsAllowed.add(CTargetType.SELF);
		setTargetsAllowed(targetsAllowed);
	}

	/**
	 * Measured (1.29): the item version does not take enemies.
	 */
	@Override
	public void setItemAbility(final CItem item, final int slot) {
		super.setItemAbility(item, slot);
		if (item != null) {
			final EnumSet<CTargetType> targetsAllowed = EnumSet.copyOf(getTargetsAllowed());
			targetsAllowed.remove(CTargetType.ENEMIES);
			setTargetsAllowed(targetsAllowed);
		}
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		this.channelEndTick = simulation.getGameTurnTick()
				+ CTimer.ceilSteps(castingDelay);
		sourceAreaEffectRenderComponent = simulation.spawnSpellEffectOnPoint(caster.getX(), caster.getY(), 0,
				getAlias(), CEffectType.AREA_EFFECT, 0);
		targetAreaEffectRenderComponent = simulation.spawnSpellEffectOnPoint(target.getX(), target.getY(), 0,
				getAlias(), CEffectType.AREA_EFFECT, 0);
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit != null) && (targetUnit != caster)) {
			targetUnit.standIfWalking(simulation);
			this.targetPausedBefore = targetUnit.isPaused();
			targetUnit.setPaused(true, simulation);
		}
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int gameTurnTick = simulation.getGameTurnTick();
		if (gameTurnTick >= channelEndTick) {
			teleport(simulation, caster, target);
			return false;
		}
		return true;
	}

	private void teleport(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final List<CUnit> followers = findFollowers(simulation, caster);
		final float fromX = caster.getX();
		final float fromY = caster.getY();
		final CUnit nearest = target.visit(AbilityTargetVisitor.UNIT) == null
				? findNearestOwnUnit(simulation, caster, target.getX(), target.getY()) : null;
		final AbilityTarget goal = nearest == null ? target : nearest;
		final float[] casterPlace = CTeleportPlacement.findPlace(simulation, caster, goal.getX(), goal.getY(), false);
		if (casterPlace == null) {
			return;
		}
		spawnTeleportEffect(simulation, fromX, fromY);
		CTeleportPlacement.put(simulation, caster, casterPlace);
		final boolean clustering = this.useTeleportClustering
				&& simulation.getGameplayConstants().isMassTeleportCluster();
		final List<CUnit> arrived = new ArrayList<>();
		boolean leftBehind = false;
		for (final CUnit follower : followers) {
			if (!CTeleportPlacement.canStillGo(follower)) {
				continue;
			}
			float[] place = null;
			if (!clustering) {
				place = CTeleportPlacement.findPlace(simulation, follower, casterPlace[0] + (follower.getX() - fromX),
						casterPlace[1] + (follower.getY() - fromY), true);
			}
			if (place == null) {
				place = CTeleportPlacement.findPlace(simulation, follower, casterPlace[0], casterPlace[1], true);
			}
			if (place == null) {
				leftBehind = true;
				continue;
			}
			spawnTeleportEffect(simulation, follower.getX(), follower.getY());
			CTeleportPlacement.put(simulation, follower, place);
			follower.order(simulation, OrderIds.stop, null);
			arrived.add(follower);
		}
		for (final CUnit follower : arrived) {
			spawnTeleportEffect(simulation, follower.getX(), follower.getY());
		}
		spawnTeleportEffect(simulation, caster.getX(), caster.getY());
		if (leftBehind) {
			simulation.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
					CommandStringErrorKeys.A_UNIT_COULD_NOT_BE_TELEPORTED);
		}
	}

	/** Measured on 1.29: ordered to a point, they all arrive beside the player's unit that is nearest to it. */
	private CUnit findNearestOwnUnit(final CSimulation simulation, final CUnit caster, final float x, final float y) {
		CUnit nearest = null;
		double nearestDistance = 0;
		final List<CUnit> units = simulation.getUnits();
		for (int i = 0; i < units.size(); i++) {
			final CUnit unit = units.get(i);
			if ((unit == caster) || (unit.getPlayerIndex() != caster.getPlayerIndex()) || unit.isDead()
					|| unit.isHidden() || !unit.canBeTargetedBy(simulation, caster, getTargetsAllowed())) {
				continue;
			}
			final double distance = unit.distanceSquaredNoCollision(x, y);
			if ((nearest == null) || (distance < nearestDistance)) {
				nearest = unit;
				nearestDistance = distance;
			}
		}
		return nearest;
	}

	private void spawnTeleportEffect(final CSimulation simulation, final float x, final float y) {
		simulation.spawnTemporarySpellEffectOnPoint(x, y, 0, getAlias(), CEffectType.SPECIAL, 0);
	}

	/** The units that go along with the caster, in the order they are placed. */
	private List<CUnit> findFollowers(final CSimulation simulation, final CUnit caster) {
		final List<CUnit> followers = new ArrayList<>();
		simulation.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.areaOfEffect, (enumUnit) -> {
			if ((enumUnit != caster) && enumUnit.canBeTargetedBy(simulation, caster, TELEPORTED_UNITS)) {
				followers.add(enumUnit);
			}
			return false;
		});
		final int limit = Math.max(0, this.numberOfUnitsTeleported - 1);
		if (followers.size() <= limit) {
			// Measured: of two Footmen the one made first gets the second place, as in the order of a unit group.
			followers.sort((a, b) -> UnitGroup.precedes(a, b) ? -1 : (UnitGroup.precedes(b, a) ? 1 : 0));
			return followers;
		}
		followers.sort((a, b) -> compareRank(caster, a, b));
		return new ArrayList<>(followers.subList(0, limit));
	}

	/** Heroes first, then the higher level, then the nearer to the caster, then the one made later. */
	private static int compareRank(final CUnit caster, final CUnit a, final CUnit b) {
		final CAbilityHero heroA = a.getHeroData();
		final CAbilityHero heroB = b.getHeroData();
		if ((heroA != null) != (heroB != null)) {
			return heroA != null ? -1 : 1;
		}
		final int levelA = heroA != null ? heroA.getHeroLevel() : a.getUnitType().getLevel();
		final int levelB = heroB != null ? heroB.getHeroLevel() : b.getUnitType().getLevel();
		if (levelA != levelB) {
			return Integer.compare(levelB, levelA);
		}
		final int nearer = Float.compare(squaredDistance(caster, a), squaredDistance(caster, b));
		return nearer != 0 ? nearer : Integer.compare(b.getCreationOrder(), a.getCreationOrder());
	}

	private static float squaredDistance(final CUnit caster, final CUnit unit) {
		final float dx = unit.getX() - caster.getX();
		final float dy = unit.getY() - caster.getY();
		return (dx * dx) + (dy * dy);
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		sourceAreaEffectRenderComponent.remove();
		sourceAreaEffectRenderComponent = null;
		targetAreaEffectRenderComponent.remove();
		targetAreaEffectRenderComponent = null;
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit != null) && (targetUnit != unit) && !this.targetPausedBefore) {
			targetUnit.setPaused(false, game);
		}
	}
}
