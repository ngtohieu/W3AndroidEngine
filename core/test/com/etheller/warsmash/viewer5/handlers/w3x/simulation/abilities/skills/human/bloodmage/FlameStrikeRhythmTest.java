package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The beats of the Flame Strike the engine's ability file describes; step 0 is its effect. */
class FlameStrikeRhythmTest {
	private static final War3ID ID = War3ID.fromString("AHfs");
	private static final War3ID MARK = War3ID.fromString("BHfs");
	private static final List<String> STOCK = Arrays.asList("15", "0.33", "4", "1", "0.5", "90");
	private static final double[] BEATS = { 0.80, 1.13, 1.46, 1.79, 2.12, 2.45, 2.78, 3.11, 3.44, 4.47, 5.47, 6.47,
			7.47, 8.47, 9.47 };

	private final AreaSpellGame world = new AreaSpellGame();
	private final Target target = this.world.unit(0);

	private void cast(final int handleId, final List<String> data) throws IOException {
		AbilityBuilderConfiguration config = null;
		try (Reader reader = Files.newBufferedReader(Paths.get("assets/abilityBehaviors/humanHeroActives.json"),
				StandardCharsets.UTF_8)) {
			for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
					.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
				if ("AHfs".equals(parser.getIds().get(0).getId())) {
					config = new AbilityBuilderConfiguration(parser, parser.getIds().get(0));
				}
			}
		}
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 200, 800, 0.8f, 10, 2.67f, 9f, Arrays.asList(MARK),
				Arrays.asList(ID), 0, data, null, new ArrayList<>());
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element("AHfs", new DataTable(null)));
		localStore.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		localStore.put(ABLocalStoreKeys.LEVELDATA, Arrays.asList(level));
		final CAbilityAbilityBuilderActivePointTarget spell = new CAbilityAbilityBuilderActivePointTarget(handleId, ID,
				ID, Arrays.asList(level), config, localStore);
		final Target caster = this.world.unit(3000);
		spell.setLevel(this.world.game, caster, 1);
		spell.internalBegin(this.world.game, caster, 0, spell.getBaseOrderId(), false, new AbilityPointTarget(0, 0));
		spell.runEndCastingActions(this.world.game, caster, spell.getBaseOrderId());
		this.world.turns.add(() -> {
			if (Boolean.TRUE.equals(localStore.get(ABLocalStoreKeys.CHANNELING))) {
				spell.runChannelTickActions(this.world.game, caster, spell.getBaseOrderId());
			}
		});
	}

	private void assertBeats(final Target unit, final float full, final float half) {
		assertEquals(BEATS.length, unit.hitTimes.size(), "hits at " + unit.hitTimes);
		for (int i = 0; i < BEATS.length; i++) {
			assertEquals((float) BEATS[i], unit.hitTimes.get(i), 0.002f, "hits at " + unit.hitTimes);
			assertEquals(i < 9 ? full : half, unit.hits.get(i), 1e-4f);
		}
	}

	@Test
	void nineFullBeatsThenSixHalfOnes() throws IOException {
		cast(1, STOCK);
		this.world.run(15);
		assertBeats(this.target, 15, 4);
	}

	@Test
	void theMaximumIsSharedAndABuildingTakesItsPartOfTheShare() throws IOException {
		final Target[] others = new Target[8];
		for (int i = 0; i < others.length; i++) {
			others[i] = this.world.unit(10 * i);
		}
		others[0].building = true;
		cast(1, STOCK);
		this.world.run(15);
		assertBeats(this.target, 10, 4);
		assertBeats(others[0], 5, 2);
	}

	@Test
	void twoFlameStrikesHurtNoMoreThanOneWhileBothBurnAlike() throws IOException {
		cast(1, STOCK);
		this.world.run(0.05f);
		cast(2, STOCK);
		this.world.run(3.4f);
		assertEquals(9, this.target.hits.size(), "hits at " + this.target.hitTimes);
	}

	@Test
	void theMarkOfAHalfBeatSparesTheUnitFromTheFullBeatsOfAnother() throws IOException {
		cast(1, STOCK);
		this.world.run(3.7f);
		cast(2, STOCK);
		this.world.run(1.75f);
		// 4.47 of the first marks the unit until 5.46; the second burns from 4.5 on.
		assertEquals(10, this.target.hits.size(), "hits at " + this.target.hitTimes);
	}

	@Test
	void beatsFasterThanAStepAllHurt() throws IOException {
		cast(1, Arrays.asList("15", "0.02", "4", "1", "0.5", "0"));
		this.world.run(1.8f);
		assertEquals(50, this.target.hits.size(), 1);
	}

	@Test
	void aPausedUnitTakesOnlyTheFirstBeat() throws IOException {
		cast(1, STOCK);
		this.world.run(0.9f);
		this.target.frozen = true;
		this.world.run(5);
		assertEquals(1, this.target.hits.size());
	}
}
