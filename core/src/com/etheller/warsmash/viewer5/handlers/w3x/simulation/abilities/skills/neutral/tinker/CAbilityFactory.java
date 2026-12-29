package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CAbilityFactory extends CAbilityPassiveSpellBase {
	private War3ID spawnUnitId;
	private float leashRange;
	private float spawnInterval;
	private War3ID buffId;

	private int lastSpawnTick;

	public CAbilityFactory(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.spawnUnitId = War3ID.fromFieldValue(worldEditorAbility.getFieldAsString(AbilityFields.UNIT_ID + level, 0));
		this.leashRange = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.spawnInterval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit factory) {
		final int gameTurnTick = game.getGameTurnTick();
		if (gameTurnTick >= (lastSpawnTick
				+ CTimer.ceilSteps(this.spawnInterval))) {

			final float facing = factory.getFacing();
			final float facingRad = (float) StrictMath.toRadians(facing);
			final float x = factory.getX() + ((float) StrictMath.cos(facingRad) * getAreaOfEffect());
			final float y = factory.getY() + ((float) StrictMath.sin(facingRad) * getAreaOfEffect());

			final CUnit spawnedUnit = game.createUnitSimple(this.spawnUnitId, factory.getPlayerIndex(), x, y, facing);
			game.unitSoundEffectEvent(factory, getAlias());
			if (spawnedUnit == null) {
				lastSpawnTick = gameTurnTick;
				return;
			}
			spawnedUnit.addClassification(CUnitClassification.SUMMONED);
			game.unitSummoned(factory, spawnedUnit);
			spawnedUnit.add(game,
					new CBuffTimedLife(game.getHandleIdAllocator().createId(), this.buffId, getDuration(), false));
			final AbilityTarget rallyTarget = factory.getRallyTarget(game, spawnedUnit);
			if (rallyTarget != null) {
				spawnedUnit.order(game, OrderIds.smart, rallyTarget);
			}
			lastSpawnTick = gameTurnTick;
		}
	}

	public void setSpawnUnitId(final War3ID spawnUnitId) {
		this.spawnUnitId = spawnUnitId;
	}

	public void setLeashRange(final float leashRange) {
		this.leashRange = leashRange;
	}

	public void setSpawnInterval(final float spawnInterval) {
		this.spawnInterval = spawnInterval;
	}

	public War3ID getBuffId() {
		return buffId;
	}

	public void setBuffId(final War3ID buffId) {
		this.buffId = buffId;
	}
}
