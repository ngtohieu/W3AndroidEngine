package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityManaBurn;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** The skills of a hero in a changed form, with the map's MorphAlternateDisable at 0, 1 and missing. */
class MorphAlternateDisableTest {
	private static final War3ID EVASION = War3ID.fromString("AEev");
	private static final War3ID IMMOLATION = War3ID.fromString("AEim");
	private static final War3ID MANA_BURN = War3ID.fromString("AEmb");
	private static final War3ID OTHER = War3ID.fromString("AHbh");

	static final class TestSimulation extends CSimulation {
		private CGameplayConstants constants;

		TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public CGameplayConstants getGameplayConstants() {
			return this.constants;
		}

		@Override
		public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(final CUnit unit, final War3ID alias,
				final CEffectType effectType, final int index) {
			return SimulationRenderComponentModel.DO_NOTHING;
		}

		@Override
		public SimulationRenderComponent unitSoundEffectEvent(final CUnit caster, final War3ID alias) {
			return null;
		}
	}

	private static final class TestHero extends CUnit {
		private CAbilityHero hero = TestObjects.allocate(CAbilityHero.class);

		private TestHero(final CUnitType type) {
			super(1, 0, 0f, 0f, 100f, War3ID.fromString("Edem"), 0f, 100f, 100, 0f, 200, 0, 0, 0, type);
		}

		@Override
		public CAbilityHero getHeroData() {
			return this.hero;
		}

		@Override
		public void setTypeId(final CSimulation game, final War3ID typeId, final boolean keepRatios,
				final boolean updateArt) {
			// The skills of a hero stay on it from one form to the other.
		}
	}

	private static final class TestPassive extends CAbilityPassiveSpellBase {
		private int added;

		private TestPassive(final int handleId, final War3ID id) {
			super(handleId, id, id);
			TestObjects.set(this, "code", id);
		}

		@Override
		public void onAdd(final CSimulation game, final CUnit unit) {
			this.added++;
		}

		@Override
		public void onRemove(final CSimulation game, final CUnit unit) {
			this.added--;
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}
	}

	private final TestSimulation game = TestObjects.allocate(TestSimulation.class);
	private final TestPassive evasion = new TestPassive(11, EVASION);
	private final TestPassive other = new TestPassive(12, OTHER);
	private final CAbilityImmolation immolation = new CAbilityImmolation(13, IMMOLATION, IMMOLATION, 0f, 10f, 7f, 160f,
			25, 1f, EnumSet.of(CTargetType.GROUND), War3ID.fromString("BEim"));
	private final CAbilityManaBurn manaBurn = new CAbilityManaBurn(14, MANA_BURN);
	private CUnitType type;
	private TestHero hero;

	private void setUp(final String misc) {
		this.game.constants = PolymorphAuraTest.constants(misc);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		this.type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(this.type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(this.type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(this.type, "defenseType", CDefenseType.HERO);
		TestObjects.set(this.type, "movementType", MovementType.FOOT);
		TestObjects.set(this.manaBurn, "code", MANA_BURN);
		this.hero = new TestHero(this.type);
		this.hero.setUnitAnimationListener(CUnitAnimationListener.NONE);
		for (final CAbility ability : List.of(this.evasion, this.other, this.immolation, this.manaBurn)) {
			this.hero.add(this.game, ability);
		}
		this.immolation.activate(this.game, this.hero);
	}

	private void change(final boolean intoTheOtherForm) {
		TransformationHandler.setUnitID(this.game, new HashMap<>(), this.hero, this.type, true, intoTheOtherForm, null,
				this.other);
	}

	private void assertSkillsStayOn() {
		change(true);
		for (final CAbility ability : List.of(this.evasion, this.other, this.immolation, this.manaBurn)) {
			assertFalse(ability.isDisabled(), ability.getAlias().asStringValue());
		}
		assertEquals(1, this.evasion.added);
		assertTrue(this.immolation.isToggleOn());
	}

	@Test
	void theSkillsStayOnWithoutTheSwitch() {
		setUp("MorphAlternateDisable=0");
		assertSkillsStayOn();
	}

	@Test
	void theSkillsStayOnWhenTheRowIsMissing() {
		setUp("");
		assertSkillsStayOn();
	}

	@Test
	void theSkillsAreOffUntilTheHeroIsBack() {
		setUp("MorphAlternateDisable=1");
		change(true);
		for (final CAbility ability : List.of(this.evasion, this.immolation, this.manaBurn)) {
			assertTrue(ability.isDisabled(), ability.getAlias().asStringValue());
		}
		assertEquals(0, this.evasion.added);
		assertFalse(this.immolation.isToggleOn());
		assertFalse(this.other.isDisabled());
		assertEquals(1, this.other.added);

		change(false);
		for (final CAbility ability : List.of(this.evasion, this.other, this.immolation, this.manaBurn)) {
			assertFalse(ability.isDisabled(), ability.getAlias().asStringValue());
		}
		assertEquals(1, this.evasion.added);
		assertEquals(1, this.other.added);
	}

	@Test
	void aUnitThatIsNoHeroKeepsThem() {
		setUp("MorphAlternateDisable=1");
		this.hero.hero = null;
		assertSkillsStayOn();
	}
}
