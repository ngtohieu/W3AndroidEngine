package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** The waves of a Rain of Fire, and the burn each of them lights. */
class RainOfFireRhythmTest {
	private static final War3ID BURN = War3ID.fromString("BNrd");

	private final AreaSpellGame world = new AreaSpellGame();
	private final Target caster = this.world.unit(3000);
	private final Target target = this.world.unit(0);

	private void cast(final int waves) {
		this.world.cast(new CAbilityBlizzard(1, War3ID.fromString("ANrf"), OrderIds.rainoffire, CDamageType.FIRE),
				this.caster, "DataA1=" + waves + "\nDataB1=20\nDataC1=6\nDataD1=0.5\nDataE1=5\nDataF1=120\nCast1=1\n"
						+ "Area1=200\nDur1=3\nBuffID1=BNrd,BNrf\n");
	}

	private CAbility burn() {
		for (final CAbility ability : this.target.getAbilities()) {
			if (BURN.equals(ability.getAlias())) {
				return ability;
			}
		}
		return null;
	}

	@Test
	void aWaveBurnsForTheDurationAndAMomentMore() {
		cast(1);
		this.world.run(0.95f);
		assertNotNull(burn());
		assertEquals(3.01f, ((CBuff) burn())
				.getDurationMax(), 1e-5f);
		this.world.run(2.95f);
		assertNotNull(burn());
		this.world.run(0.1f);
		assertNull(burn());
		assertEquals(List.of(20f, 5f, 5f, 5f), this.target.hits);
	}

	@Test
	void theWavesHurtOnTheBeatOfTheCastingTime() {
		cast(6);
		this.world.run(20);
		int waves = 0;
		for (int i = 0; i < this.target.hits.size(); i++) {
			if (this.target.hits.get(i) == 20f) {
				assertEquals(0.9f + waves, this.target.hitTimes.get(i), 1e-3f);
				waves++;
			}
		}
		assertEquals(6, waves);
	}
}
