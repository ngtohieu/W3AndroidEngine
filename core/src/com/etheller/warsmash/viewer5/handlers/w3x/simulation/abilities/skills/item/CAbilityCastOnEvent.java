package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item;

import java.util.ArrayList;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.COrderlessCast;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/**
 * A passive that has its unit cast another ability when the unit hits with an attack, casts a spell or takes damage: by
 * chance, and with a pause between two casts. A cast of this kind, and what its missiles do, sets off none of them.
 */
public class CAbilityCastOnEvent extends CAbilityPassiveSpellBase {
	public enum Event {
		ATTACK_HITS, SPELL_CAST, DAMAGE_TAKEN
	}

	/** The damage that counts for {@link Event#DAMAGE_TAKEN}. Not measured: which number stands for which. */
	public enum DamageKind {
		ANY, ATTACK, SPELL;

		private static DamageKind of(final int number) {
			return number == 1 ? ATTACK : number == 2 ? SPELL : ANY;
		}
	}

	private final Event event;
	private War3ID castAbilityId;
	private boolean castOnOther;
	private float cooldown;
	/** All chances are in percent; those that fit the hit add up. */
	private float chance;
	private float unitChance;
	private float heroChance;
	private float summonedChance;
	private float criticalChance;
	private DamageKind damageKind;
	private COrderlessCast cast;

	public CAbilityCastOnEvent(final int handleId, final War3ID alias, final Event event) {
		super(handleId, alias, alias);
		this.event = event;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		final String castId = worldEditorAbility.getFieldAsString(AbilityFields.DATA_A + level, 0);
		this.castAbilityId = (castId == null) || (castId.length() != 4) ? null : War3ID.fromString(castId);
		this.chance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.castOnOther = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0) == 1;
		this.cooldown = worldEditorAbility.getFieldAsFloat(AbilityFields.COOLDOWN + level, 0);
		if (this.event == Event.ATTACK_HITS) {
			this.unitChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
			this.heroChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
			this.summonedChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
			this.criticalChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		}
		this.damageKind = this.event == Event.DAMAGE_TAKEN
				? DamageKind.of(worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_D + level, 0))
				: DamageKind.ANY;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addEventCast(this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removeEventCast(this);
		if (this.cast != null) {
			this.cast.stop(game, unit);
		}
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		forgetCast(game, unit);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		if (this.cast != null) {
			this.cast.stop(game, unit);
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.cast != null) {
			this.cast.tick(game, unit);
		}
	}

	private void forgetCast(final CSimulation game, final CUnit unit) {
		if (this.cast != null) {
			this.cast.remove(game, unit);
			this.cast = null;
		}
	}

	/** Called for an attack of the unit that did not miss, after its damage. */
	public static void onAttackHit(final CSimulation game, final CUnit attacker, final AbilityTarget target,
			final boolean critical) {
		final CUnit victim = target.visit(AbilityTargetVisitor.UNIT);
		for (final CAbilityCastOnEvent ability : answering(game, attacker)) {
			if (ability.event == Event.ATTACK_HITS) {
				ability.tryCast(game, attacker, target, ability.chanceOfHit(victim, critical));
			}
		}
	}

	/** Called for a spell of the unit's own as it takes effect; the use of an item is none. */
	public static void onSpellCast(final CSimulation game, final CUnit caster, final CAbility spell,
			final AbilityTarget target) {
		if (spell.getItem() != null) {
			return;
		}
		for (final CAbilityCastOnEvent ability : answering(game, caster)) {
			if (ability.event == Event.SPELL_CAST) {
				ability.tryCast(game, caster, target, ability.chance);
			}
		}
	}

	/** Called for damage of another unit that this one survived. */
	public static void onDamageTaken(final CSimulation game, final CUnit unit, final CUnit source,
			final DamageKind kind) {
		for (final CAbilityCastOnEvent ability : answering(game, unit)) {
			if ((ability.event == Event.DAMAGE_TAKEN)
					&& ((ability.damageKind == DamageKind.ANY) || (ability.damageKind == kind))) {
				ability.tryCast(game, unit, source, ability.chance);
			}
		}
	}

	/** A copy, as a cast may give the unit another one or take one away. */
	private static Iterable<CAbilityCastOnEvent> answering(final CSimulation game, final CUnit unit) {
		return game.isInOrderlessCast() || unit.isIllusion() ? new ArrayList<>() : new ArrayList<>(unit.getEventCasts());
	}

	private float chanceOfHit(final CUnit victim, final boolean critical) {
		float ofKind = 0;
		if (victim != null) {
			if (victim.isHero()) {
				ofKind = this.heroChance;
			}
			else if (victim.isUnitType(CUnitTypeJass.SUMMONED) && (this.summonedChance > 0)) {
				ofKind = this.summonedChance;
			}
			else {
				ofKind = this.unitChance;
			}
		}
		return this.chance + ofKind + (critical ? this.criticalChance : 0);
	}

	private void tryCast(final CSimulation game, final CUnit unit, final AbilityTarget other, final float percent) {
		if ((this.castAbilityId == null) || (percent <= 0) || !unit.getEventCasts().contains(this)
				|| (unit.getCooldownRemainingTicks(game, this, getAlias()) > 0)
				|| ((game.getSeededRandom().nextFloat() * 100) >= percent)) {
			return;
		}
		if ((this.cast != null) && !this.cast.isOf(this.castAbilityId)) {
			forgetCast(game, unit);
		}
		if (this.cast == null) {
			this.cast = new COrderlessCast(game, unit, this.castAbilityId);
		}
		final COrderlessCast casting = this.cast;
		if (casting.cast(game, unit, this.castOnOther ? other : unit) && (this.cooldown > 0)
				&& !unit.isRemovedFromGame()) {
			unit.beginCooldown(game, getAlias(), this.cooldown);
		}
	}
}
