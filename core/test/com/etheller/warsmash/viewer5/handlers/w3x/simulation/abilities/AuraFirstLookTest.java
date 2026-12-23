package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CAbilityAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffAuraBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/**
 * An aura looks for its first units half a second after it is gained, which is on its tenth tick, and every two
 * seconds after that.
 */
class AuraFirstLookTest {
	private static final War3ID AURA = War3ID.fromString("AHas");
	private static final War3ID BUFF = War3ID.fromString("BHas");
	private static final int GAINED = 1000;
	private static final int HALF_SECOND = 10;
	private static final int TWO_SECONDS = 40;

	static final class TestSimulation extends CSimulation {
		int tick;
		CWorldCollision collision;
		HandleIdAllocator handles;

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
		public HandleIdAllocator getHandleIdAllocator() {
			return this.handles;
		}

		@Override
		public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(final CUnit unit, final War3ID alias,
				final CEffectType effectType, final int index) {
			return SimulationRenderComponentModel.DO_NOTHING;
		}
	}

	/** Notes the ticks it is given a buff on, and keeps none, so that every look of the aura gives it one. */
	static final class TestUnit extends CUnit {
		final List<Integer> buffTicks = new ArrayList<>();
		boolean weighsTargetWords;

		TestUnit(final int handleId, final float x, final CUnitType type) {
			super(handleId, 0, x, 500f, 100f, AURA, 0f, 100f, 100, 0f, 0, 0, 0, 0, type);
		}

		@Override
		public boolean bestowsAuras(final CSimulation game) {
			return true;
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed) {
			return !this.weighsTargetWords || super.canBeAreaTargetedBy(simulation, source, visibility, targetsAllowed);
		}

		@Override
		public void add(final CSimulation simulation, final CBuff buff) {
			this.buffTicks.add(simulation.getGameTurnTick());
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

	private TestSimulation game;
	private TestUnit hero;
	private TestUnit ally;
	private TestAura aura;

	private TestUnit unit(final int handleId, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final TestUnit unit = new TestUnit(handleId, x, type);
		this.game.collision.addUnit(unit);
		return unit;
	}

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(TestSimulation.class);
		this.game.tick = GAINED;
		this.game.collision = new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f);
		this.game.handles = new HandleIdAllocator();
		this.hero = unit(1, 500f);
		this.ally = unit(2, 700f);
		this.aura = new TestAura();
		this.aura.setBuffId(BUFF);
		this.aura.setAreaOfEffect(900f);
		this.aura.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		this.aura.onAdd(this.game, this.hero);
	}

	private void ticks(final int count) {
		for (int i = 0; i < count; i++) {
			this.game.tick++;
			this.aura.onTick(this.game, this.hero);
		}
	}

	private void assertLooks(final Integer... ticks) {
		assertEquals(Arrays.asList(ticks), this.ally.buffTicks);
		assertEquals(Arrays.asList(ticks), this.hero.buffTicks);
	}

	@Test
	void anAuraForPlayerUnitsTakesItsCarrierToo() {
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "alliances", new EnumSet<?>[] { EnumSet.complementOf(
				EnumSet.of(CAllianceType.RESCUABLE, CAllianceType.SHARED_VISION_FORCED)) });
		TestObjects.set(this.game, "players", List.of(player));
		this.hero.weighsTargetWords = true;
		this.ally.weighsTargetWords = true;
		this.aura.setTargetsAllowed(CTargetType.parseTargetTypeSet("ground,player"));
		ticks(HALF_SECOND);
		assertLooks(GAINED + HALF_SECOND);
	}

	@Test
	void nobodyHasTheBuffBeforeHalfASecond() {
		ticks(HALF_SECOND - 1);
		assertLooks();
	}

	@Test
	void theFirstLookComesAtHalfASecondAndTheNextTwoSecondsLater() {
		ticks(HALF_SECOND);
		assertLooks(GAINED + HALF_SECOND);
		ticks(TWO_SECONDS - 1);
		assertLooks(GAINED + HALF_SECOND);
		ticks(1);
		assertLooks(GAINED + HALF_SECOND, GAINED + HALF_SECOND + TWO_SECONDS);
	}

	@Test
	void aLevelChangeDoesNotStartTheWaitAgain() {
		ticks(5);
		this.aura.setLevel(this.game, this.hero, 2);
		ticks(HALF_SECOND - 5);
		assertLooks(GAINED + HALF_SECOND);
	}

	@Test
	void aRevivedHeroDoesNotWaitAgain() {
		ticks(HALF_SECOND);
		TestObjects.set(this.hero, "life", 0f);
		this.aura.onDeath(this.game, this.hero);
		this.game.tick += 100;
		TestObjects.set(this.hero, "life", 100f);
		ticks(1);
		assertLooks(GAINED + HALF_SECOND, GAINED + HALF_SECOND + 101);
	}

	@Test
	void anAuraThatWaitedForItsResearchLooksHalfASecondAfterIt() {
		this.aura.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
		ticks(100);
		assertLooks();
		this.aura.setDisabled(false, CAbilityDisableType.REQUIREMENTS);
		ticks(HALF_SECOND);
		assertLooks(GAINED + 100 + HALF_SECOND);
	}

	@Test
	void anAuraOfAnOldSaveKeepsItsNextLook() {
		TestObjects.set(this.aura, "nextAreaCheck", GAINED + 3);
		ticks(HALF_SECOND + 3);
		assertLooks(GAINED + 3);
	}
}
