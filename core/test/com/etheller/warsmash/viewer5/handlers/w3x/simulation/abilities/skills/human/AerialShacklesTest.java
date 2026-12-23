package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The Aerial Shackles the engine's ability file describes; step 0 is their effect. */
class AerialShacklesTest {
	private static final War3ID ID = War3ID.fromString("Amls");
	private static final War3ID CASTER_BUFF = War3ID.fromString("Bmlc");
	private static final War3ID TARGET_BUFF = War3ID.fromString("Bmlt");

	private final AreaSpellGame world = new AreaSpellGame();
	private final Target target = this.world.unit(0);
	private final Target caster = this.world.unit(300);
	private final Map<String, Object> localStore = new HashMap<>();
	private CAbilityAbilityBuilderActiveUnitTarget spell;

	private void cast(final float duration) throws IOException {
		this.target.setUnitAnimationListener(CUnitAnimationListener.NONE);
		TestObjects.set(this.target, "stopBehavior", new CBehaviorStop(this.target));
		this.target.setDefaultBehavior((CBehavior) TestObjects.get(this.target, "stopBehavior"));
		AbilityBuilderConfiguration config = null;
		try (Reader reader = Files.newBufferedReader(Paths.get("assets/abilityBehaviors/humanUnitActives.json"),
				StandardCharsets.UTF_8)) {
			for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				if ("Amls".equals(parser.getIds().get(0).getId())) {
					config = new AbilityBuilderConfiguration(parser, parser.getIds().get(0));
				}
			}
		}
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 800, 0, 10, duration, duration,
				Arrays.asList(CASTER_BUFF, TARGET_BUFF), new ArrayList<>(), 0, Arrays.asList("30"), null,
				new ArrayList<>());
		this.localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("Amls", new DataTable(null)));
		this.localStore.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		this.localStore.put(ABLocalStoreKeys.LEVELDATA, Arrays.asList(level));
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.spell = new CAbilityAbilityBuilderActiveUnitTarget(1, ID, ID, Arrays.asList(level), config,
				this.localStore);
		this.localStore.put(ABLocalStoreKeys.ABILITY, this.spell);
		this.spell.setLevel(this.world.game, this.caster, 1);
		this.spell.onAddDisabled(this.world.game, this.caster);
		this.spell.onAdd(this.world.game, this.caster);
		this.spell.internalBegin(this.world.game, this.caster, 0, this.spell.getBaseOrderId(), false, this.target);
		this.spell.runBeginCastingActions(this.world.game, this.caster, this.spell.getBaseOrderId());
		this.spell.runEndCastingActions(this.world.game, this.caster, this.spell.getBaseOrderId());
		this.world.turns.add(() -> {
			if (channeling()) {
				this.spell.runChannelTickActions(this.world.game, this.caster, this.spell.getBaseOrderId());
				if (!channeling()) {
					endChannel();
				}
			}
		});
	}

	private boolean channeling() {
		return Boolean.TRUE.equals(this.localStore.get(ABLocalStoreKeys.CHANNELING));
	}

	private void endChannel() {
		this.localStore.put(ABLocalStoreKeys.CHANNELING, false);
		this.spell.runEndChannelActions(this.world.game, this.caster, this.spell.getBaseOrderId());
	}

	private boolean carries(final War3ID buff) {
		for (final CAbility ability : this.target.getAbilities()) {
			if (buff.equals(ability.getAlias())) {
				return true;
			}
		}
		return false;
	}

	private void assertHits(final double... times) {
		assertEquals(times.length, this.target.hitTimes.size(), "hits at " + this.target.hitTimes);
		for (int i = 0; i < times.length; i++) {
			assertEquals((float) times[i], this.target.hitTimes.get(i), 0.051f, "hits at " + this.target.hitTimes);
			assertEquals(30f, this.target.hits.get(i));
		}
	}

	@Test
	void theFirstHitComesWithTheEffectThenOneEverySecond() throws IOException {
		cast(12);
		this.world.run(3.5f);
		endChannel();
		this.world.run(2);
		assertHits(0, 1, 2, 3);
	}

	@Test
	void aHoldEndsWithItsDurationAfterAsManyHitsAsSeconds() throws IOException {
		cast(4);
		this.world.run(3.9f);
		assertTrue(channeling());
		assertTrue(carries(TARGET_BUFF));
		this.world.run(3);
		assertFalse(channeling());
		assertFalse(carries(TARGET_BUFF));
		assertHits(0, 1, 2, 3);
	}

	@Test
	void aSleepingTargetIsSparedWhileTheSecondsGoOn() throws IOException {
		cast(12);
		this.world.run(0.5f);
		final StateModBuff sleep = new StateModBuff(StateModBuffType.SLEEPING, 1);
		this.target.addStateModBuff(sleep);
		this.world.run(2);
		this.target.removeStateModBuff(sleep);
		this.world.run(1);
		assertHits(0, 3);
	}

	@Test
	void aPauseOfTheTargetHoldsTheSeconds() throws IOException {
		cast(12);
		this.world.run(0.5f);
		this.target.frozen = true;
		this.world.run(3);
		this.target.frozen = false;
		this.world.run(1.6f);
		assertHits(0, 4, 5);
	}

	@Test
	void aBlockedSpellNeitherHoldsNorHurts() throws IOException {
		this.target.addAbilityEffectReactionListener((simulation, source, unit, ability) -> false);
		cast(4);
		this.world.run(6);
		assertFalse(this.target.getCurrentBehavior() instanceof CBehaviorStun);
		assertFalse(carries(TARGET_BUFF));
		assertHits();
	}
}
