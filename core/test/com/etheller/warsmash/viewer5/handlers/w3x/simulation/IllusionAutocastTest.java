package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** An illusion loses the autocast its unit type starts with, and then fights like a unit that never had one. */
class IllusionAutocastTest {
	private static final class NotingAttack extends CBehaviorAttack {
		private AbilityTarget attacked;

		NotingAttack(final CUnit unit) {
			super(unit);
		}

		@Override
		public CBehavior reset(final CSimulation game, final int highlightOrderId, final CUnitAttack unitAttack,
				final AbilityTarget target, final boolean disableMove, final CBehaviorAttackListener attackListener) {
			this.attacked = target;
			return this;
		}

		@Override
		public CBehavior delayFirstSwing(final CSimulation game, final CBehavior next) {
			return next;
		}
	}

	/** Notes what it is told to do instead of doing it. */
	private static final class NotingUnit extends CUnit {
		private final List<CBehavior> begun = new ArrayList<>();
		private final List<COrder> ordered = new ArrayList<>();

		NotingUnit(final int handleId, final int playerIndex, final float x, final CUnitType type) {
			super(handleId, playerIndex, x, 500, 100, War3ID.fromString("uban"), 0, 0, 100, 0, 0, 0, 0, 0, type);
		}

		@Override
		public void beginBehavior(final CSimulation game, final CBehavior behavior, final boolean interrupted) {
			this.begun.add(behavior);
		}

		@Override
		public void order(final CSimulation game, final COrder order, final boolean queue, final boolean autoOrder) {
			this.ordered.add(order);
		}

		@Override
		public void fireAcquiredTargetEvents(final CSimulation simulation, final CUnit target) {
		}

		@Override
		void alertCreeps(final CSimulation simulation, final CUnit target) {
		}

		// who may be targeted is not what this test is about
		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return source.getPlayerIndex() != getPlayerIndex();
		}
	}

	private static CUnitType type() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "defaultAcquisitionRange", 500f);
		TestObjects.set(type, "attacks", Collections.emptyList());
		return type;
	}

	private static CSimulation game(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameplayConstants", new CGameplayConstants(table));
		TestObjects.set(game, "gameData", new GameDataConstants(1, null, 2, null, false, false, false, 0, false, false));
		TestObjects.set(game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f));
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = { EnumSet.noneOf(CAllianceType.class), EnumSet.noneOf(CAllianceType.class) };
			alliances[i] = EnumSet.allOf(CAllianceType.class);
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "heroes", new ArrayList<CUnit>());
			TestObjects.set(player, "scores", new int[64]);
			TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
			players.add(player);
		}
		TestObjects.set(game, "players", players);
		return game;
	}

	/** A unit as its type makes it: an attack, and a Web that starts with its autocast on. */
	private static NotingUnit webber(final CSimulation game, final int handleId, final float x) {
		final NotingUnit unit = new NotingUnit(handleId, 0, x, type());
		unit.abilities.add(new CAbilityAttack(handleId + 1));
		unit.attackBehavior = new NotingAttack(unit);
		final CUnitAttack attack = TestObjects.allocate(CUnitAttackInstant.class);
		attack.setTargetsAllowed(EnumSet.of(CTargetType.GROUND));
		// the unit cannot walk, so it takes only what it hits from its place
		attack.setRange(100);
		TestObjects.set(unit, "unitSpecificCurrentAttacks", Collections.singletonList(attack));
		final CAbilityWeb web = new CAbilityWeb(handleId + 2, War3ID.fromString("Aweb"));
		TestObjects.set(web, "castRange", 800f);
		unit.abilities.add(web);
		web.setAutoCastOn(game, unit, true, true);
		game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private static void assertIllusionFightsWithoutAutocast(final String misc) {
		final CSimulation game = game(misc);
		final NotingUnit original = webber(game, 10, 500);
		final NotingUnit image = webber(game, 20, 600);
		final CAbilityWeb originalWeb = original.getFirstAbilityOfType(CAbilityWeb.class);
		final CAbilityWeb imageWeb = image.getFirstAbilityOfType(CAbilityWeb.class);
		assertSame(originalWeb, original.autocastAbility);
		assertSame(imageWeb, image.autocastAbility);

		image.makeIllusion(game, 1, 1, War3ID.fromString("BIil"));

		assertNull(image.getFirstAbilityOfType(CAbilityWeb.class));
		assertNull(image.autocastAbility);
		assertFalse(imageWeb.isAutoCastOn());
		assertSame(originalWeb, original.autocastAbility);
		assertTrue(originalWeb.isAutoCastOn());
		assertTrue(image.begun.isEmpty(), "the change itself orders nothing");
		assertTrue(image.ordered.isEmpty(), "the change itself orders nothing");

		final NotingUnit enemy = new NotingUnit(30, 1, 700, type());
		game.getWorldCollision().addUnit(enemy);
		assertTrue(image.autoAcquireTargets(game, false));
		assertSame(enemy, ((NotingAttack) image.attackBehavior).attacked);
		assertSame(image.attackBehavior, image.begun.get(0));
	}

	@Test
	void anIllusionHasNoAutocastAndAttacksATargetInRange() {
		assertIllusionFightsWithoutAutocast("");
		assertIllusionFightsWithoutAutocast("IllusionsGetAutocast=0\n");
		// the ability is gone either way
		assertIllusionFightsWithoutAutocast("IllusionsGetAutocast=1\n");
	}
}
