package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CAbilityAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.AbstractCAbilityAbilityBuilderAuraTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** Which passive abilities a polymorphed unit keeps, with the constant that lets it bestow auras at 0, 1 and missing. */
class PolymorphAuraTest {
	private static final War3ID AURA = War3ID.fromString("AHad");
	private static final War3ID TEMPLATE_AURA = War3ID.fromString("AOac");
	private static final War3ID BUFF = War3ID.fromString("BHad");
	private static final War3ID PASSIVE = War3ID.fromString("AHbh");
	private static final int FIVE_SECONDS = 100;

	static final class TestSimulation extends CSimulation {
		int tick;
		CWorldCollision collision;
		CGameplayConstants constants;

		TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public int getGameTurnTick() {
			return this.tick;
		}

		@Override
		public CWorldCollision getWorldCollision() {
			return this.collision;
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
	}

	static final class TestUnit extends CUnit {
		TestUnit(final int handleId, final float x, final CUnitType type) {
			super(handleId, 0, x, 500f, 100f, War3ID.fromString("hfoo"), 0f, 100f, 100, 0f, 0, 0, 0, 0, type);
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed) {
			return true;
		}
	}

	static final class TestBuff extends CBuffAuraBase {
		TestBuff(final int handleId) {
			super(handleId, BUFF, BUFF);
		}

		@Override
		protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		}

		@Override
		protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		}
	}

	static final class TestAura extends CAbilityAuraBase {
		TestAura() {
			super(1, AURA, AURA);
		}

		@Override
		protected CBuffAuraBase createBuff(final int handleId, final CUnit source, final CUnit enumUnit) {
			return new TestBuff(handleId);
		}

		@Override
		public void populateAuraData(final GameObject worldEditorAbility, final int level) {
		}
	}

	static final class TestTemplateAura extends AbstractCAbilityAbilityBuilderAuraTemplate {
		final List<CUnit> held = new ArrayList<>();

		TestTemplateAura() {
			super(2, TEMPLATE_AURA, TEMPLATE_AURA, Collections.emptyList(), new HashMap<>());
			this.range = 900f;
			this.targetsAllowed = EnumSet.of(CTargetType.GROUND);
		}

		@Override
		public void addUnitToAura(final CSimulation game, final CUnit unit) {
			this.auraGroup.add(unit);
			this.held.add(unit);
		}

		@Override
		public void removeUnitFromAura(final CSimulation game, final CUnit unit) {
			this.auraGroup.remove(unit);
			this.held.remove(unit);
		}
	}

	static final class TestPassive extends CAbilityPassiveSpellBase {
		TestPassive() {
			super(3, PASSIVE, PASSIVE);
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}
	}

	private TestSimulation game;
	private TestUnit carrier;
	private TestUnit neighbour;
	private TestAura aura;
	private TestTemplateAura templateAura;
	private TestPassive passive;

	static CGameplayConstants constants(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		return new CGameplayConstants(table);
	}

	private TestUnit unit(final int handleId, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final TestUnit unit = new TestUnit(handleId, x, type);
		unit.setUnitSpecificAttacks(new ArrayList<>());
		this.game.collision.addUnit(unit);
		return unit;
	}

	private void setUp(final String misc) {
		this.game = TestObjects.allocate(TestSimulation.class);
		this.game.constants = constants(misc);
		this.game.collision = new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "disabledAbilities", new HashSet<>());
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		this.carrier = unit(1, 500f);
		this.neighbour = unit(2, 650f);
		this.aura = new TestAura();
		this.aura.setBuffId(BUFF);
		this.aura.setAreaOfEffect(900f);
		this.aura.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		this.templateAura = new TestTemplateAura();
		this.passive = new TestPassive();
		this.carrier.add(this.game, (CAbility) this.aura);
		this.carrier.add(this.game, (CAbility) this.templateAura);
		this.carrier.add(this.game, (CAbility) this.passive);
	}

	private void fiveSeconds() {
		allSteps(FIVE_SECONDS);
	}

	private static boolean hasBuff(final CUnit unit) {
		return unit.getAbilities().stream().anyMatch(ability -> ability instanceof TestBuff);
	}

	private void assertAuras(final boolean on, final String when) {
		for (final AbstractCAbility ability : List.of(this.aura, this.templateAura)) {
			assertEquals(!on, ability.isDisabled(), when + ": " + ability.getAlias());
		}
		for (final CUnit unit : List.of(this.carrier, this.neighbour)) {
			assertEquals(on, hasBuff(unit), when + ": buff on unit " + unit.getHandleId());
			assertEquals(on, this.templateAura.held.contains(unit), when + ": template on unit " + unit.getHandleId());
		}
	}

	private void assertPolymorph(final String misc, final boolean aurasStay) {
		setUp(misc);
		fiveSeconds();
		assertAuras(true, "before");
		assertFalse(this.passive.isDisabled());

		final StateModBuff polymorph = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
		this.carrier.addStateModBuff(polymorph);
		this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		fiveSeconds();
		assertAuras(aurasStay, "polymorphed");
		assertTrue(this.passive.isDisabled(), "another passive stays switched off");

		this.carrier.removeStateModBuff(polymorph);
		this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
		fiveSeconds();
		assertAuras(true, "after");
		assertFalse(this.passive.isDisabled());
	}

	@Test
	void aPolymorphedUnitLosesItsAurasByDefault() {
		assertPolymorph("PolymorphedUnitsBestowAuras=0\n", false);
		assertPolymorph("", false);
	}

	/** Measured on 1.29: the units around a bearer turned into a sheep keep the buff another 3 s, as those of a dead one. */
	@Test
	void theUnitsAroundAPolymorphedBearerKeepTheBuffForAWhile() {
		for (int phase = 0; phase < 40; phase++) {
			setUp("");
			fiveSeconds();
			allSteps(phase);
			final StateModBuff polymorph = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
			this.carrier.addStateModBuff(polymorph);
			this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
			allSteps(39);
			assertTrue(hasBuff(this.neighbour), "buff, phase " + phase);
			assertTrue(this.templateAura.held.contains(this.neighbour), "template, phase " + phase);
			assertFalse(this.templateAura.held.contains(this.carrier), "the sheep itself, phase " + phase);
			allSteps(42);
			assertFalse(hasBuff(this.neighbour), "buff after 4 s, phase " + phase);
			assertFalse(this.templateAura.held.contains(this.neighbour), "template after 4 s, phase " + phase);
		}
	}

	/**
	 * Measured on 1.29: the bearer of an item with an aura and the units around it lose the buff together, 0.5 to 3.8 s
	 * after it was polymorphed, and have it again as soon as that ends.
	 */
	@Test
	void theAuraOfACarriedItemEndsForAllTogetherAWhileAfterThePolymorph() {
		for (int phase = 0; phase < 60; phase++) {
			setUp("");
			final CAbilityInventory inventory = TestObjects.allocate(CAbilityInventory.class);
			TestObjects.set(inventory, "itemsHeldAbilities", new List[] { List.of(this.templateAura) });
			this.carrier.getAbilities().add(inventory);
			fiveSeconds();
			steps(phase);
			final StateModBuff polymorph = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
			this.carrier.addStateModBuff(polymorph);
			this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
			assertFalse(this.templateAura.isDisabled());
			int steps = 0;
			while (!this.templateAura.held.isEmpty()) {
				assertEquals(2, this.templateAura.held.size(), "phase " + phase + " after " + steps);
				steps(1);
				steps++;
				assertTrue(steps <= 76, "phase " + phase);
			}
			assertTrue(steps >= 10, "phase " + phase + " after " + steps);
			steps(100);
			assertEquals(List.of(), this.templateAura.held, "phase " + phase);
			this.carrier.removeStateModBuff(polymorph);
			this.carrier.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
			steps(1);
			assertEquals(2, this.templateAura.held.size(), "phase " + phase);
			steps(200);
			assertEquals(2, this.templateAura.held.size(), "phase " + phase);
		}
	}

	/** Steps of all abilities of both units. */
	private void allSteps(final int count) {
		for (int i = 0; i < count; i++) {
			this.game.tick++;
			for (final CUnit unit : List.of(this.carrier, this.neighbour)) {
				for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
					ability.onTick(this.game, unit);
				}
			}
		}
	}

	@Test
	void aPolymorphedUnitKeepsItsAurasWhenAllowed() {
		assertPolymorph("PolymorphedUnitsBestowAuras=1\n", true);
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			this.game.tick++;
			this.templateAura.onTick(this.game, this.carrier);
		}
	}

	private void moveNeighbour(final float x) {
		final float shift = x - this.neighbour.getX();
		TestObjects.set(this.neighbour, "x", x);
		this.game.collision.translate(this.neighbour, shift, 0);
	}

	/** The steps until the unit is in the aura or out of it. */
	private int stepsUntil(final boolean held) {
		int steps = 0;
		while (this.templateAura.held.contains(this.neighbour) != held) {
			steps(1);
			steps++;
			assertTrue(steps <= 100, "still " + !held);
		}
		return steps;
	}

	@Test
	void anAuraLooksForItsUnitsEachHalfSecond() {
		setUp("");
		moveNeighbour(1700f);
		steps(12);
		assertEquals(List.of(this.carrier), this.templateAura.held);
		for (int look = 0; look < 30; look++) {
			steps(1);
			moveNeighbour(650f);
			steps(8);
			assertFalse(this.templateAura.held.contains(this.neighbour), "before look " + look);
			steps(1);
			assertTrue(this.templateAura.held.contains(this.neighbour), "at look " + look);
			this.templateAura.removeUnitFromAura(this.game, this.neighbour);
			moveNeighbour(1700f);
		}
	}

	@Test
	void aUnitThatLeavesLosesTheAuraOnceAndKeepsItUntilThen() {
		setUp("");
		stepsUntil(true);
		steps(200);
		assertEquals(2, this.templateAura.held.size());
		moveNeighbour(1700f);
		assertTrue(stepsUntil(false) <= 60);
		steps(200);
		assertEquals(List.of(this.carrier), this.templateAura.held);
		moveNeighbour(650f);
		assertTrue(stepsUntil(true) <= 10);
	}
}
