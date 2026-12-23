package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.beastmaster;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Channel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityCollisionProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** When the lizards of a Stampede start; step 0 is its effect. */
class StampedeRhythmTest {
	private static final class LaunchData extends CUnitData {
		LaunchData() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public float getProjectileLaunchX(final War3ID typeId) {
			return 0;
		}

		@Override
		public float getProjectileLaunchY(final War3ID typeId) {
			return 0;
		}
	}

	private final AreaSpellGame world = new AreaSpellGame();
	private final List<CEffect> lizards = new ArrayList<>();

	/** The times at which lizards start, a time for each. */
	private List<Float> starts(final int perSecond, final float seconds, final float stoppedAt) {
		TestObjects.set(this.world.game, "newProjectiles", this.lizards);
		TestObjects.set(this.world.game, "unitData", TestObjects.allocate(LaunchData.class));
		final Channel channel = this.world.cast(new CAbilityStampede(1, War3ID.fromString("ANst")),
				this.world.unit(3000), "DataA1=" + perSecond + "\nDataB1=50\nDataC1=45\nDataD1=180\nDataE1=0.2\n"
						+ "Area1=1000\nDur1=" + seconds + "\nMissilespeed=900\n");
		final List<Float> times = new ArrayList<>();
		final int steps = Math.round((seconds + 5) / WarsmashConstants.SIMULATION_STEP_TIME);
		for (int step = 0; step < steps; step++) {
			if (channel.isRunning() && (step == Math.round(stoppedAt / WarsmashConstants.SIMULATION_STEP_TIME))) {
				channel.end(true);
			}
			this.world.run(WarsmashConstants.SIMULATION_STEP_TIME);
			while (times.size() < this.lizards.size()) {
				times.add(step * WarsmashConstants.SIMULATION_STEP_TIME);
			}
		}
		return times;
	}

	@Test
	void theFirstLizardComesWithTheEffectAndTheLastBeforeTheEnd() {
		final List<Float> times = starts(2, 30, 100);
		assertEquals(60, times.size());
		for (int i = 0; i < times.size(); i++) {
			assertEquals(i * 0.5f, times.get(i), 1e-3f);
		}
	}

	@Test
	void anotherRateKeepsItsMean() {
		assertEquals(210, starts(7, 30, 100).size());
	}

	@Test
	void noLizardComesAfterTheChannelIsStopped() {
		assertEquals(3, starts(2, 30, 1.25f).size());
	}

	@Test
	void theExplosionComesWhenTheAbilityIsGone() {
		TestObjects.set(this.world.game, "newProjectiles", this.lizards);
		TestObjects.set(this.world.game, "unitData", TestObjects.allocate(LaunchData.class));
		final AreaSpellGame.Target hero = this.world.unit(3000);
		final AreaSpellGame.Target enemy = this.world.unit(0);
		final CPlayer player = this.world.game.getPlayer(0);
		TestObjects.set(this.world.game, "players", List.of(player, player));
		final CAbilityStampede stampede = new CAbilityStampede(1, War3ID.fromString("ANst"));
		this.world.cast(stampede, hero, "DataA1=1\nDataB1=50\nDataC1=45\nDataD1=180\nDataE1=0.2\n"
				+ "Area1=100\nDur1=1\nMissilespeed=900\n");
		this.world.run(0.1f);
		final CEffect lizard = this.lizards.get(0);
		TestObjects.set(lizard, "x", 0f);
		TestObjects.set(lizard, "y", 0f);
		((CAbilityCollisionProjectileListener) TestObjects.get(lizard, "projectileListener")).onHit(this.world.game,
				(CProjectile) lizard, enemy);
		this.world.run(0.1f);
		assertEquals(List.of(), enemy.hits);
		this.world.run(0.2f);
		assertEquals(List.of(45f), enemy.hits);
	}
}
