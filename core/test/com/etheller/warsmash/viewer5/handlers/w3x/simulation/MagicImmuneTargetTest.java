package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityMassTeleport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.archimonde.CAbilityFingerOfDeath;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityTaunt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityUnstableConcoction;

/** Which spells may be aimed at, or reach, a unit with spell immunity. */
class MagicImmuneTargetTest {
	private static final War3ID ID = War3ID.fromString("Aaaa");

	private final AutocastRig rig = new AutocastRig();
	private final AutocastRig.Unit caster = this.rig.unit(0, 0, 1);

	private void assertTakesMagicImmuneUnits(final boolean expected, final CAbilitySpellBase spell,
			final int targetPlayer) {
		final AutocastRig.Unit target = this.rig.unit(targetPlayer, 200, 1);
		spell.populate(AreaSpellGame.table("[Aaaa]\ntargs1=ground,organic,enemies,friend\nAnimnames=spell\n")
				.get("Aaaa"), 1);
		assertEquals(true, target.canBeTargetedBy(this.rig.game, this.caster, spell.getTargetsAllowed()));
		TestObjects.set(target, "magicImmune", true);
		assertEquals(expected, target.canBeTargetedBy(this.rig.game, this.caster, spell.getTargetsAllowed()));
	}

	@Test
	void unstableConcoctionDivesAtThem() {
		assertTakesMagicImmuneUnits(true, new CAbilityUnstableConcoction(1, ID), 1);
	}

	@Test
	void tauntDrawsThem() {
		assertTakesMagicImmuneUnits(true, new CAbilityTaunt(1, ID), 1);
	}

	@Test
	void selfDestructBlowsThemUp() {
		assertTakesMagicImmuneUnits(true, new CAbilityKaboom(1, ID), 1);
	}

	@Test
	void massTeleportGoesToThem() {
		assertTakesMagicImmuneUnits(true, new CAbilityMassTeleport(1, ID), 0);
	}

	@Test
	void fingerOfDeathIsAcceptedOnThem() {
		assertTakesMagicImmuneUnits(true, new CAbilityFingerOfDeath(1, ID), 1);
	}

	@Test
	void stormBoltIsRefused() {
		assertTakesMagicImmuneUnits(false, new CAbilityThunderBolt(1, ID), 1);
	}
}
