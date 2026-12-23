package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Whose units the owner words of a target list let through. */
class TargetOwnerTest {
	private final AutocastRig rig = new AutocastRig();
	private final AutocastRig.Unit caster = this.rig.unit(0, 0, 1);
	private final AutocastRig.Unit own = this.rig.unit(0, 100, 1);
	private final AutocastRig.Unit allied = this.rig.unit(1, 200, 1);
	private final AutocastRig.Unit enemy = this.rig.unit(2, 300, 1);

	TargetOwnerTest() {
		for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.SHARED_SPELLS }) {
			this.rig.game.getPlayer(0).setAlliance(1, type, true);
			this.rig.game.getPlayer(1).setAlliance(0, type, true);
		}
	}

	private void assertTargets(final String words, final boolean own, final boolean allied, final boolean enemy) {
		final var allowed = CTargetType.parseTargetTypeSet(Arrays.asList(("ground,organic," + words).split(",")));
		assertEquals(own, this.own.canBeTargetedBy(this.rig.game, this.caster, allowed), words + " on an own unit");
		assertEquals(allied, this.allied.canBeTargetedBy(this.rig.game, this.caster, allowed), words + " on an ally");
		assertEquals(enemy, this.enemy.canBeTargetedBy(this.rig.game, this.caster, allowed), words + " on an enemy");
	}

	@Test
	void playerNamesTheCastersOwnUnitsOnly() {
		assertTargets("player", true, false, false);
		assertTargets("player,enemies", true, false, true);
		assertTargets("player,neutral", true, false, false);
	}

	@Test
	void everyOtherWordKeepsItsMeaning() {
		assertTargets("player,allies", true, true, false);
		assertTargets("player,allies,enemies", true, true, true);
		assertTargets("allies", false, true, false);
		assertTargets("friend", true, true, false);
		assertTargets("friend,enemies", true, true, true);
		assertTargets("enemies", false, false, true);
	}
}
