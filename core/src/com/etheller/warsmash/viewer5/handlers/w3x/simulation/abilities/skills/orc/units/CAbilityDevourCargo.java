package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldOverlay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractCAbilityPassiveNoOrders;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * Cargo Hold (Devour): holds the devoured unit, digests it every second, frees it when the holder dies, and lets
 * its owner see through the holder's eyes meanwhile.
 */
public class CAbilityDevourCargo extends AbstractCAbilityPassiveNoOrders implements CAbilitySpell {
	private static final CSpellDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	private static final int TICKS_PER_SECOND = CTimer.wholeSteps(1.0f);

	private float damagePerSecond;
	private int maximumCreepLevel;
	private CUnit devouredUnit;
	private CBuffDigesting digestingBuff;
	private CUnitVisionFogModifier devouredOwnerVision;
	/** Who has that sight; null in games saved before a devoured unit could change hands. */
	private CPlayer devouredOwner;
	private int nextDigestTick;
	private boolean devouredWhilePaused;

	public CAbilityDevourCargo(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populate(final GameObject abilityData, final int level) {
		final GameObject worldEditorAbility = ScriptFieldOverlay.of(this, abilityData);
		this.damagePerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.maximumCreepLevel = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
	}

	public boolean isEmpty() {
		return this.devouredUnit == null;
	}

	public int getMaximumCreepLevel() {
		return this.maximumCreepLevel;
	}

	public void devour(final CSimulation game, final CUnit holder, final CUnit target, final War3ID digestingBuffId) {
		this.devouredUnit = target;
		this.devouredWhilePaused = target.isPaused();
		target.setHidden(true);
		target.setPaused(true, game);
		this.nextDigestTick = game.getGameTurnTick() + TICKS_PER_SECOND;
		if ((digestingBuffId != null) && !War3ID.NONE.equals(digestingBuffId)) {
			this.digestingBuff = new CBuffDigesting(game.getHandleIdAllocator().createId(), digestingBuffId);
			holder.add(game, this.digestingBuff);
		}
		giveSight(game, holder);
		target.fireStopOrderEvents(game);
		// Measured on 1.29: the devoured unit is told of as loaded, its devourer being the transport.
		if ((this.devouredUnit == target) && !target.isDead()) {
			target.fireLoadedEvents(game, holder);
		}
	}

	/** The owner of the devoured unit sees around the holder. */
	private void giveSight(final CSimulation game, final CUnit holder) {
		this.devouredOwner = game.getPlayer(this.devouredUnit.getPlayerIndex());
		if (this.devouredUnit.getPlayerIndex() != holder.getPlayerIndex()) {
			this.devouredOwnerVision = new CUnitVisionFogModifier(holder, false);
			this.devouredOwner.addFogModifer(game, this.devouredOwnerVision, true);
		}
	}

	private void takeSight(final CSimulation game) {
		if (this.devouredOwnerVision != null) {
			this.devouredOwner.removeFogModifer(game, this.devouredOwnerVision);
			this.devouredOwnerVision = null;
		}
	}

	private void moveSightToOwner(final CSimulation game, final CUnit holder) {
		if (this.devouredUnit == null) {
			return;
		}
		final CPlayer owner = game.getPlayer(this.devouredUnit.getPlayerIndex());
		if (this.devouredOwner == null) {
			this.devouredOwner = owner;
		}
		else if (this.devouredOwner != owner) {
			takeSight(game);
			giveSight(game, holder);
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if ((this.devouredUnit != null) && this.devouredUnit.isRemovedFromGame()) {
			finishDigesting(game, unit);
			return;
		}
		moveSightToOwner(game, unit);
		if ((this.devouredUnit != null) && isDisabled() && !CAbilityCargoHold.isKeptThroughPolymorph(this, unit)) {
			// Something else switched it off while the unit was polymorphed, which is over now.
			release(game, unit);
			return;
		}
		if ((this.devouredUnit != null) && (this.devouredUnit.isRemovedFromGame()
				|| (this.devouredWhilePaused && this.devouredUnit.isDead()))) {
			// Killed or taken out of the game by a script.
			final CUnit victim = this.devouredUnit;
			finishDigesting(game, unit);
			if (!victim.isRemovedFromGame()) {
				game.removeUnit(victim);
			}
			return;
		}
		// A unit that was already paused when devoured is held but not digested, as in the original game.
		if ((this.devouredUnit != null) && !this.devouredWhilePaused
				&& (game.getGameTurnTick() >= this.nextDigestTick)) {
			this.nextDigestTick += TICKS_PER_SECOND;
			final CUnit victim = this.devouredUnit;
			victim.setPointAndCheckUnstuck(unit.getX(), unit.getY(), game);
			victim.damage(game, unit, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
					CWeaponSoundTypeJass.WHOKNOWS.name(), this.damagePerSecond);
			if (victim.isDead()) {
				finishDigesting(game, unit);
				game.removeUnit(victim);
			}
		}
	}

	/** The digestion stands still while a script pauses the holder, and goes on where it was. */
	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		this.nextDigestTick++;
		moveSightToOwner(game, unit);
	}

	private void finishDigesting(final CSimulation game, final CUnit unit) {
		if (this.devouredOwner == null) {
			this.devouredOwner = game.getPlayer(this.devouredUnit.getPlayerIndex());
		}
		takeSight(game);
		this.devouredOwner = null;
		this.devouredUnit = null;
		if (this.digestingBuff != null) {
			unit.remove(game, this.digestingBuff);
			this.digestingBuff = null;
		}
	}

	public void release(final CSimulation game, final CUnit unit) {
		if (this.devouredUnit != null) {
			final CUnit freed = this.devouredUnit;
			finishDigesting(game, unit);
			if (freed.isRemovedFromGame()) {
				return;
			}
			freed.setPointAndCheckUnstuck(unit.getX(), unit.getY(), game);
			freed.setHidden(false);
			freed.setPaused(this.devouredWhilePaused, game);
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		if (!CAbilityCargoHold.isKeptThroughPolymorph(this, unit)) {
			release(game, unit);
		}
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		release(game, unit);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		release(game, unit);
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		release(game, unit);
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
		return true;
	}
}
