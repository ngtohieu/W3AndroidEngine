package com.etheller.warsmash.parsers.jass.ai;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SpellTexts;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/**
 * A long game of computer players without a window, played three times: from start to end, saved and loaded on its way,
 * and from its replay. A player of its own sends casters of the spells of the ability files, and ships between islands.
 */
final class LongComputerGames {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int COMPARED_STEPS = 10;
	private static final int MOST_CASTERS = 16;
	private static final int STANDING = 60 * SECOND;
	private static final int UNDER_WAY = 6 * MINUTE;
	private static final int IDLE = 4 * MINUTE;
	private static final long SLOW = 50000000L;

	private static final String SHIPS = String.join("\n", "", "[xBoa]", "Name=Boat", "movetp=float", "spd=270", "turnRate=0.5",
			"propWin=60", "collision=48", "HP=900", "defType=large", "targType=ground", "sight=1400", "nsight=800", "weapsOn=0",
			"abilList=Acar,Aloa,Adro", "deathType=3", "death=2", "level=2", "race=other", //
			"[xFri]", "Name=Frigate", "movetp=float", "spd=270", "turnRate=0.5", "propWin=60", "collision=48", "HP=700",
			"defType=large", "targType=ground", "sight=1400", "nsight=800", "weapsOn=1", "atkType1=siege", "weapTp1=missile",
			"cool1=2", "dmgpt1=0.3", "backSw1=0.3", "dmgplus1=25", "dice1=1", "sides1=5", "rangeN1=700", "acquire=800",
			"targs1=ground,structure", "Missilespeed=900", "MissileHoming=1", "deathType=3", "death=2", "level=2", "race=other",
			"");

	private static final List<String> SPELLS = SpellTexts.ordered();
	private static final SpellTexts TEXTS = new SpellTexts(SPELLS);

	private final Ground ground;
	private final int seed;
	private final int players;
	private final int minutes;
	/** The player with the casters and the ships. */
	private final int guest;
	private final long[] fastest;
	final List<String> findings = new ArrayList<>();

	LongComputerGames(final Ground ground, final int seed, final int players, final int minutes) {
		this.ground = ground;
		this.seed = seed;
		this.players = players;
		this.minutes = minutes;
		this.guest = players;
		this.fastest = new long[(minutes * MINUTE) + 1];
	}

	private AIPlayersWorld world() throws Exception {
		final String[] own = AIPlayersWorld.objectTexts();
		return AIPlayersWorld.on(this.ground, this.seed, this.players,
				MixedLongGameTest.without(own[0], TEXTS.units()).replace("HP=9000", "HP=700") + SHIPS,
				MixedLongGameTest.without(own[2], TEXTS.abilities()));
	}

	private List<CUnit> living(final CSimulation game, final boolean own) {
		final List<CUnit> living = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			if (!unit.isDead() && !unit.isHidden()
					&& (own ? unit.getPlayerIndex() == this.guest : unit.getPlayerIndex() < this.players)) {
				living.add(unit);
			}
		}
		return living;
	}

	private boolean hasGuest() {
		return this.guest < (AIPlayersWorld.SLOTS - 4);
	}

	private static boolean is(final CUnit unit, final String type) {
		return unit.getTypeId().equals(War3ID.fromString(type));
	}

	/** What the map does before a step. */
	private void tell(final AIPlayersWorld world) {
		final CSimulation game = world.game;
		final int step = game.getGameTurnTick();
		if (!hasGuest() || ((step % (2 * SECOND)) != 0)) {
			return;
		}
		final Random random = new Random((this.seed * 1000003L) + step);
		final List<CUnit> casters = living(game, true);
		casters.removeIf(unit -> is(unit, "xBoa") || is(unit, "xFri") || is(unit, "aFoo"));
		for (int i = 0; i < (casters.size() - MOST_CASTERS); i++) {
			casters.get(i).kill(game);
		}
		final List<CUnit> others = living(game, false);
		if (!others.isEmpty()) {
			final CUnit beside = others.get(random.nextInt(others.size()));
			final String spell = SPELLS.get((step / (2 * SECOND)) % SPELLS.size());
			game.createUnitSimple(War3ID.fromString(SpellTexts.caster(spell)), this.guest, beside.getX() + 200,
					beside.getY() + 100, 0);
		}
		if ((this.ground == Ground.ISLANDS) && ((step % (30 * SECOND)) == 0)) {
			sail(world, step / (30 * SECOND));
		}
	}

	/** A boat for each island takes six from one shore to the other and back, and frigates sail against the towns. */
	private void sail(final AIPlayersWorld world, final int round) {
		final CSimulation game = world.game;
		final int island = (round / 4) % this.players;
		final float[] channel = world.channel(island);
		CUnit boat = null;
		final List<CUnit> crew = new ArrayList<>();
		final List<CUnit> frigates = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			if (unit.isDead() || (unit.getPlayerIndex() != this.guest)) {
				continue;
			}
			if (is(unit, "xBoa")) {
				boat = unit;
			}
			else if (is(unit, "aFoo") && !unit.isHidden()) {
				crew.add(unit);
			}
			else if (is(unit, "xFri")) {
				frigates.add(unit);
			}
		}
		if (boat == null) {
			boat = game.createUnitSimple(War3ID.fromString("xBoa"), this.guest, channel[0], channel[1], 0);
		}
		final float[] near = world.shore(island, true);
		final float[] far = world.shore(island, false);
		switch (round % 4) {
		case 0:
			for (int i = crew.size(); i < 6; i++) {
				crew.add(game.createUnitSimple(War3ID.fromString("aFoo"), this.guest, near[0] + (i * 10), near[1], 0));
			}
			for (int i = 0; i < 6; i++) {
				crew.get(i).order(game, OrderIds.smart, boat);
			}
			break;
		case 2:
			boat.order(game, OrderIds.unloadall, new AbilityPointTarget(far[0], far[1]));
			break;
		case 3:
			if (frigates.size() < 4) {
				frigates.add(game.createUnitSimple(War3ID.fromString("xFri"), this.guest, channel[0], channel[1], 0));
			}
			for (final CUnit frigate : frigates) {
				frigate.order(game, OrderIds.attack, new AbilityPointTarget(far[0], far[1]));
			}
			break;
		default:
			break;
		}
	}

	/** What the player with the casters does before a step. */
	private void command(final CSimulation game, final CPlayerUnitOrderListener player) {
		final int step = game.getGameTurnTick();
		if (!hasGuest() || ((step % SECOND) != 7)) {
			return;
		}
		final Random random = new Random((this.seed * 7000003L) + step);
		for (final CUnit caster : living(game, true)) {
			if (random.nextInt(3) != 0) {
				continue;
			}
			for (final CAbility ability : new ArrayList<>(caster.getAbilities())) {
				final String id = String.valueOf(ability.getAlias());
				if (!(ability instanceof AbilityBuilderActiveAbility) || !SPELLS.contains(id)) {
					continue;
				}
				final List<CUnit> near = living(game, random.nextInt(3) == 0);
				near.removeIf(unit -> (unit == caster) || (unit.distance(caster) > 900));
				final CUnit target = near.isEmpty() ? caster : near.get(random.nextInt(near.size()));
				final int order = ((AbilityBuilderActiveAbility) ability).getUICastOrderId();
				final boolean queued = random.nextInt(4) == 0;
				switch (SpellTexts.kind(id)) {
				case "NORMAL_UNITTARGET":
					player.issueTargetOrder(caster.getHandleId(), ability.getHandleId(), order, target.getHandleId(), queued);
					break;
				case "NORMAL_POINTTARGET":
					player.issuePointOrder(caster.getHandleId(), ability.getHandleId(), order, target.getX(), target.getY(),
							queued);
					break;
				default:
					player.issueImmediateOrder(caster.getHandleId(), ability.getHandleId(), order, queued);
					break;
				}
			}
		}
	}

	private CPlayerUnitOrderListener player(final CSimulation game) {
		return new CPlayerCommandRecorder(game, this.guest, new CPlayerUnitOrderExecutor(game, this.guest));
	}

	private static JassAIEnvironment[] scripts(final AIPlayersWorld world) {
		return world.ai.toArray(new JassAIEnvironment[0]);
	}

	private void find(final int step, final String what) {
		this.findings.add("step " + step + " (" + (step / MINUTE) + " min): " + what);
	}

	private void timed(final int step, final long took) {
		this.fastest[step] = this.fastest[step] == 0 ? took : Math.min(this.fastest[step], took);
	}

	private boolean same(final AIPlayersWorld whole, final AIPlayersWorld other, final int step, final String what) {
		if (SimulationChecksum.compute(whole.game) == SimulationChecksum.compute(other.game)) {
			return true;
		}
		final List<String> expected = ComputerPlayersSaveTest.unitsOf(whole.game);
		final List<String> found = ComputerPlayersSaveTest.unitsOf(other.game);
		final Set<String> both = new HashSet<>(expected);
		both.retainAll(new HashSet<>(found));
		expected.removeAll(both);
		found.removeAll(both);
		find(step, "DIFFERS, " + what + "\n  " + String.join("\n  ", expected.subList(0, Math.min(6, expected.size())))
				+ "\n against\n  " + String.join("\n  ", found.subList(0, Math.min(6, found.size()))));
		return false;
	}

	private static final class Way {
		private COrder order;
		private float x;
		private float y;
		private int here;
		private int since;
		private int moving;
	}

	private static final class Doing {
		private int since;
		private int units;
		private int attacks;
		private Object signature = "";
	}

	private final Map<CUnit, Way> ways = new IdentityHashMap<>();
	private final Map<Integer, Doing> doings = new HashMap<>();

	private void watch(final AIPlayersWorld world, final int step) {
		for (final CUnit unit : world.game.getUnits()) {
			if (unit.isDead() || unit.isBuilding()) {
				continue;
			}
			Way way = this.ways.get(unit);
			final COrder order = unit.getCurrentOrder();
			final boolean moves = (unit.getCurrentBehavior() instanceof CBehaviorMove) && !unit.isHidden() && !unit.isPaused();
			if ((way == null) || !moves || (order != way.order)) {
				if (way == null) {
					way = new Way();
					this.ways.put(unit, way);
				}
				way.order = order;
				way.since = step;
				way.here = step;
				way.x = unit.getX();
				way.y = unit.getY();
				way.moving = 0;
				continue;
			}
			if (Math.hypot(way.x - unit.getX(), way.y - unit.getY()) > 64) {
				way.here = step;
				way.x = unit.getX();
				way.y = unit.getY();
			}
			if ((step - way.here) == STANDING) {
				find(step, "STANDS " + describe(world, unit));
			}
			if ((step - way.since) == UNDER_WAY) {
				find(step, "NEVER ARRIVES " + describe(world, unit));
			}
		}
		this.ways.keySet().removeIf(CUnit::isDead);
		for (int i = 0; i < this.players; i++) {
			final Doing doing = this.doings.computeIfAbsent(i, key -> new Doing());
			final CPlayer player = world.game.getPlayer(i);
			final AIController ai = world.ai.get(i).getController();
			int last = 0;
			int living = 0;
			int halls = 0;
			float work = 0;
			for (final CUnit unit : world.game.getUnits()) {
				if ((unit.getPlayerIndex() == i) && !unit.isDead()) {
					living++;
					last = Math.max(last, unit.getHandleId());
					work += unit.getConstructionProgress();
					halls += String.valueOf(unit.getTypeId()).matches(".Ha[l2]") ? 1 : 0;
				}
			}
			final String signature = last + " " + work + " " + ai.attackCaptain.hasGoal();
			if (!signature.equals(doing.signature) || ai.attackCaptain.hasGoal() || (halls == 0) || (player.getGold() < 800)
					|| (player.getLumber() < 400)) {
				doing.signature = signature;
				doing.since = step;
			}
			else if ((step - doing.since) == IDLE) {
				find(step, "IDLE player " + i + " " + AIPlayersWorld.race(this.seed, i) + " "
						+ AIPlayersWorld.difficulty(this.seed, i) + " with " + living + " units, " + player.getGold() + " gold, "
						+ player.getLumber() + " lumber, food " + player.getFoodUsed() + "/" + player.getFoodCap() + ", group "
						+ ai.getCaptainGroupSize() + " home " + ai.isCaptainHome());
			}
		}
	}

	private static String describe(final AIPlayersWorld world, final CUnit unit) {
		final CBehaviorMove move = (CBehaviorMove) unit.getCurrentBehavior();
		final COrder order = unit.getCurrentOrder();
		return unit.getTypeId() + " #" + unit.getHandleId() + " of " + unit.getPlayerIndex() + " at " + (int) unit.getX() + ","
				+ (int) unit.getY() + " order " + (order == null ? "none" : order.getOrderId()) + " to "
				+ (move.getTarget() == null ? "nothing" : (int) move.getTarget().getX() + "," + (int) move.getTarget().getY())
				+ (move.isPathfindingActive() ? " waits for a way" : "") + (move.getRangedBehavior() == null ? ""
						: " for " + move.getRangedBehavior().getClass().getSimpleName());
	}

	/** Plays the game three times. */
	void play() throws Exception {
		final AIPlayersWorld whole = world();
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final CReplayRecorder recorder = new CReplayRecorder(whole.game,
				new CReplayWriter(bytes,
						new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
								CMapDifficulty.NORMAL, 100, Collections.emptyList(), CGameCache.snapshot())),
				SimulationChecksum.sliced(100));
		final CPlayerUnitOrderListener wholePlayer = player(whole.game);
		AIPlayersWorld loaded = world();
		CPlayerUnitOrderListener loadedPlayer = player(loaded.game);
		final int steps = this.minutes * MINUTE;
		final int saves = Math.max(1, this.minutes / 10);
		for (int step = 1; step <= steps; step++) {
			tell(whole);
			command(whole.game, wholePlayer);
			long before = System.nanoTime();
			whole.game.update();
			timed(step, System.nanoTime() - before);
			recorder.afterStep();
			if ((step % SECOND) == 0) {
				watch(whole, step);
			}
			if (loaded == null) {
				continue;
			}
			tell(loaded);
			command(loaded.game, loadedPlayer);
			before = System.nanoTime();
			loaded.game.update();
			timed(step, System.nanoTime() - before);
			if (((step % COMPARED_STEPS) == 0) && !same(whole, loaded, step, "whole and loaded game")) {
				loaded = null;
				continue;
			}
			if (((step % (steps / (saves + 1))) == 0) && (step < steps)) {
				final AIPlayersWorld fresh = world();
				ComputerPlayersSaveTest.load(loaded.game, scripts(loaded), new Object[0], fresh.game, scripts(fresh),
						new Object[0]);
				SimulationChecksum.gameClosed(loaded.game);
				loaded = fresh;
				loadedPlayer = player(loaded.game);
			}
		}
		recorder.finish();
		for (int i = 0; i < whole.ai.size(); i++) {
			if (whole.ai.get(i).errors() != 0) {
				find(steps, "ERRORS " + whole.ai.get(i).errors() + " in the script of player " + i);
			}
		}
		final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
		final AIPlayersWorld again = world();
		final CReplayPlayer playback = new CReplayPlayer(replay, again.game, SimulationChecksum.sliced(100));
		int step = 0;
		while (playback.canStep()) {
			tell(again);
			playback.beforeStep();
			final long before = System.nanoTime();
			again.game.update();
			timed(Math.min(++step, steps), System.nanoTime() - before);
			playback.afterStep();
		}
		if (playback.getDesyncTick() != -1) {
			find(playback.getDesyncTick(), "DIFFERS, replay: " + playback.report());
		}
		same(whole, again, steps, "the end of the replay");
		for (int i = 1; i <= steps; i++) {
			if (this.fastest[i] > SLOW) {
				find(i, "SLOW " + (this.fastest[i] / 1000000) + " ms");
			}
		}
		SimulationChecksum.gameClosed(whole.game);
		SimulationChecksum.gameClosed(again.game);
		if (loaded != null) {
			SimulationChecksum.gameClosed(loaded.game);
		}
		summary(whole);
	}

	private void summary(final AIPlayersWorld whole) {
		long sum = 0;
		final int[] worst = new int[3];
		for (int i = 1; i < this.fastest.length; i++) {
			sum += this.fastest[i];
			for (int j = 0; j < worst.length; j++) {
				if (this.fastest[i] > this.fastest[worst[j]]) {
					System.arraycopy(worst, j, worst, j + 1, worst.length - 1 - j);
					worst[j] = i;
					break;
				}
			}
		}
		final StringBuilder text = new StringBuilder();
		for (final int step : worst) {
			text.append(' ').append(this.fastest[step] / 1000).append(" us at ").append(step);
		}
		final StringBuilder armies = new StringBuilder();
		for (int i = 0; i < this.players; i++) {
			final int player = i;
			armies.append(' ').append(whole.game.getUnits().stream().filter(u -> !u.isDead() && (u.getPlayerIndex() == player)).count());
		}
		System.out.println("GAME " + this.ground + " seed " + this.seed + ", " + this.players + " players, " + this.minutes
				+ " min: " + (sum / (this.fastest.length - 1) / 1000) + " us a step, longest" + text + ", units" + armies);
	}

	/** Ground, seed, players and minutes of one game after the other. */
	public static void main(final String[] args) throws Exception {
		for (int i = 0; i < args.length; i += 4) {
			final LongComputerGames game = new LongComputerGames(Ground.valueOf(args[i]), Integer.parseInt(args[i + 1]),
					Integer.parseInt(args[i + 2]), Integer.parseInt(args[i + 3]));
			try {
				game.play();
			}
			catch (final Exception | StackOverflowError exception) {
				System.out.println("GAME " + String.join(" ", List.of(args).subList(i, i + 4)) + " THROWS");
				exception.printStackTrace(System.out);
			}
			game.findings.forEach(System.out::println);
			System.out.flush();
		}
	}
}
