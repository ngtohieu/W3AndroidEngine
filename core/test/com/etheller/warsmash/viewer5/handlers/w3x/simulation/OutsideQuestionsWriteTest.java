package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.OutsideQuestions;

/**
 * What the screen, the panels and the player's hand ask the game between two steps is asked on one machine only. Of
 * every field of the game such a question may change only what is listed here: notes that each question makes anew
 * before it reads them, and answers that are the same whenever they are asked for.
 */
class OutsideQuestionsWriteTest {
	/** The next question writes these before it reads them. */
	private static final Set<String> NOTES = Set.of("BooleanAbilityActivationReceiver.ok",
			"BooleanAbilityTargetCheckReceiver.targetable", "CWidgetAbilityTargetCheckReceiver.target",
			"PointAbilityTargetCheckReceiver.target", "GetAbilityByRawcodeVisitor.rawcode",
			"BuildOnBuildingIntersector.x", "BuildOnBuildingIntersector.y", "BuildOnBuildingIntersector.unitToBuildOn",
			"CAbilityForceOfNature$AnyMatchingDestFinder.game", "CAbilityForceOfNature$AnyMatchingDestFinder.unit",
			"CWorldCollision$AnyUnitExceptTwoIntersector.firstUnit",
			"CWorldCollision$AnyUnitExceptTwoIntersector.forConstruction",
			"CWorldCollision$AnyUnitExceptTwoIntersector.ignoredControllerIndex",
			"CWorldCollision$AnyUnitExceptTwoIntersector.simulation", "Rectangle.x", "Rectangle.y", "Rectangle.width",
			"Rectangle.height",
			// each search of the map marks what it met with a number of its own
			"CUnit.enumStamp", "CWorldCollision.enumStampCounter", "CWorldCollision$EnumCollector.stamp",
			"in CWorldCollision.otherEnumSets", "in CWorldCollision.foundLists");
	/** The fog has its cells twice, and the second form is brought up to date when it is asked for. */
	private static final Set<String> SAME_WHENEVER_ASKED = Set.of("CPlayerFogOfWar.detectionChanged",
			"CPlayerFogOfWar.firstChanged", "CPlayerFogOfWar.lastChanged", "CPlayerFogOfWar.fogOfWar",
			"CPlayerFogOfWar.fogOfWarBuffer", "in CPlayerFogOfWar.fogOfWarBuffer", "in CPlayerFogOfWar.bitsOf", "in CPlayerFogOfWar.detectedByOf",
			"in CPlayerFogOfWar.detection", "in CPlayerFogOfWar.fogOfWar", "in CPlayerFogOfWar.writtenExplored",
			"in CPlayerFogOfWar.writtenVisible", "CPlayerFogOfWar.cellsVersion",
			// made at the first question, and only the interface reads them
			"CSimulation.playerCommandLog", "CSimulation.revivalProbe", "CSimulation.revivalWatch",
			// the types as the game's data has them; a loading map makes them all, in one order
			"in CUnitData.unitIdToUnitType", "in CUnitData.unitIdToUnitTypeLightweight");

	private final TreeMap<String, String> written = new TreeMap<>();
	private WholeState state;

	private void look(final CSimulation game, final String question) {
		boolean changed = false;
		for (final String field : this.state.changes()) {
			changed = true;
			// the checksum keeps the lines it wrote last
			if (!NOTES.contains(field) && !SAME_WHENEVER_ASKED.contains(field)
					&& !field.contains("SimulationChecksum") && !field.equals("CSimulation.checksumLines")) {
				this.written.putIfAbsent(field, question);
			}
		}
		if (changed) {
			// a small heap does not hold two
			this.state = null;
			this.state = WholeState.of(game);
		}
	}

	@Test
	void whatIsAskedOfEveryAbilityWritesNothingAStepReads() throws Exception {
		final EveryAbilityWorld world = new EveryAbilityWorld();
		assertTrue(world.abilities.size() > 380, "abilities: " + world.abilities.size());
		for (int i = 0; i < 30; i++) {
			world.game.update();
		}
		final List<Integer> orders = EveryAbilityWorld.orders();
		final OutsideQuestions questions = new OutsideQuestions(0, StepBenchWorld.HALL, 1);
		this.state = WholeState.of(world.game);
		for (int i = 0; i < world.abilities.size(); i++) {
			final CAbility ability = world.abilities.get(i);
			for (final int order : orders) {
				questions.ability(world.game, world.casters.get(i), ability, order, world.targets);
			}
			questions.shown(world.game, world.casters.get(i), 0);
			if (((i % 16) == 15) || (i == (world.abilities.size() - 1))) {
				look(world.game, "one of the 16 abilities up to " + ability.getAlias());
			}
		}
		assertEquals(new TreeMap<>(), this.written);
	}

	@Test
	void whatTheScreenAsksInABattleWritesNothingAStepReads() throws IOException {
		final StepBenchWorld world = new StepBenchWorld(100);
		final OutsideQuestions questions = new OutsideQuestions(0, StepBenchWorld.HALL, 1);
		for (int step = 0; step < 200; step++) {
			world.step();
			if (step == 100) {
				world.unit(StepBenchWorld.HALL, 0, 6000, 6000);
			}
			if ((step % 25) == 0) {
				for (final CUnit unit : world.game.getUnits()) {
					if (unit.getTypeId().equals(StepBenchWorld.HALL) && !unit.isDead()) {
						unit.kill(world.game);
						break;
					}
				}
				this.state = WholeState.of(world.game);
				for (final Map.Entry<String, Runnable> question : questions.questions(world.game).entrySet()) {
					question.getValue().run();
					look(world.game, question.getKey());
				}
				// of a replay that only one player records
				SimulationChecksum.compute(world.game);
				look(world.game, "checksum");
			}
		}
		SimulationChecksum.gameClosed(world.game);
		assertEquals(new TreeMap<>(), this.written);
	}

	@Test
	void aWrittenFieldIsFound() throws IOException {
		final StepBenchWorld world = new StepBenchWorld(20);
		this.state = WholeState.of(world.game);
		look(world.game, "nothing");
		assertEquals(new TreeMap<>(), this.written);
		world.game.getSeededRandom().nextInt();
		world.game.getPlayer(0).setGold(77);
		world.game.getHandleIdAllocator().createHandleId();
		look(world.game, "three");
		assertTrue(this.written.keySet().containsAll(
				Set.of("CPlayer.gold", "HandleIdAllocator.nextHandleId", "in CSimulation.seededRandom")),
				this.written.keySet().toString());
	}

	/** Every ability is ordered to act, on two machines, and only one of them asks. */
	@Test
	void theQuestionsAboutEveryAbilityAreNotSeenInTheGame() throws Exception {
		final EveryAbilityWorld asked = new EveryAbilityWorld();
		final EveryAbilityWorld alone = new EveryAbilityWorld();
		final List<Integer> orders = EveryAbilityWorld.orders();
		final OutsideQuestions questions = new OutsideQuestions(0, StepBenchWorld.HALL, 5);
		final List<String> apart = new ArrayList<>();
		int acted = 0;
		for (int step = 0; (step < 240) && apart.isEmpty(); step++) {
			acted += order(asked, orders, step);
			order(alone, orders, step);
			questions.askAll(asked.game);
			for (int i = step % 40; i < asked.abilities.size(); i += 40) {
				for (int j = step % 7; j < orders.size(); j += 7) {
					questions.ability(asked.game, asked.casters.get(i), asked.abilities.get(i), orders.get(j),
							asked.targets);
				}
				questions.shown(asked.game, asked.casters.get(i), 0);
			}
			asked.game.update();
			alone.game.update();
			if (SimulationChecksum.compute(asked.game) != SimulationChecksum.compute(alone.game)) {
				apart.add("checksum from step " + step);
			}
			for (int player = 0; player < asked.game.getGameData().getMaxPlayers(); player++) {
				if (fog(asked.game, player) != fog(alone.game, player)) {
					apart.add("fog of player " + player + " from step " + step);
				}
			}
		}
		SimulationChecksum.gameClosed(asked.game);
		SimulationChecksum.gameClosed(alone.game);
		assertEquals(new ArrayList<>(), apart);
		assertTrue(acted > 200, "orders taken: " + acted);
	}

	private static long fog(final CSimulation game, final int player) {
		final CPlayerFogOfWar fog = game.getPlayer(player).getFogOfWar();
		long sum = 1;
		for (int y = 0; y < fog.getHeight(); y++) {
			for (int x = 0; x < fog.getWidth(); x++) {
				sum = (sum * 31) + fog.getFogState(game, x, y).ordinal();
			}
		}
		return sum;
	}

	/** One of the orders to each caster whose turn it is; how many of them did something. */
	private static int order(final EveryAbilityWorld world, final List<Integer> orders, final int step) {
		int acted = 0;
		for (int i = step % 8; i < world.abilities.size(); i += 8) {
			final CUnit caster = world.casters.get(i);
			final int ability = world.abilities.get(i).getHandleId();
			if (caster.isDead() || caster.isRemovedFromGame()) {
				continue;
			}
			for (int j = 0; j < 90; j++) {
				final int order = orders.get(((step * 90) + j) % orders.size());
				final CWidget target = world.targets.get(j % world.targets.size());
				caster.order(world.game,
						new COrderTargetWidget(0, ability, order, target.getHandleId(), false), false);
				caster.order(world.game, new COrderTargetPoint(0, ability, order,
						new AbilityPointTarget(caster.getX() + 200, caster.getY()), false), false);
				caster.order(world.game, new COrderNoTarget(0, ability, order, false), false);
				acted += caster.getCurrentOrderId() == order ? 1 : 0;
			}
		}
		return acted;
	}
}
