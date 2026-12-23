package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityUltravision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbilityDisableWhileUnderConstructionVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CCircleFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifierJassSingle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CTimedCircleFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Whatever happens to the units and the modifiers a player sees with, the next update shows each player exactly the
 * cells that a table made from nothing but the units and modifiers of that moment has.
 */
class SightTableTest extends BuildingTestWorld {
	private static final War3ID SCOUT = War3ID.fromString("nskk");
	private static final War3ID OWL = War3ID.fromString("nowl");
	private static final War3ID CODE = War3ID.fromString("Aeye");
	private static final int OTHER = OWNER + 1;
	private static final int THIRD = OWNER + 2;
	private static final int COMPUTER = OWNER + 3;
	private static final int WATCHED = COMPUTER + 1;
	private static final int TILES = CELLS / 4;
	private static final int WIDTH = TILES + 1;
	private static final int TRUE_SIGHT = (4 << 8) | 1;
	private static final int REVEAL = 512;

	private enum Act {
		NOTHING, KILL, REMOVE, GIVE, CHANGE_TYPE, HIDE, SHOW, PAUSE, UNPAUSE, LOAD, UNLOAD, TURN_NIGHT, TURN_DAY, TRUE_SIGHT_ON,
		TRUE_SIGHT_OFF, ULTRAVISION, NO_ULTRAVISION, SHARE_UNIT, UNSHARE_UNIT, ALLY, UNALLY, MODIFIER, START, STOP, DESTROY,
		ATTACK, FOLLOW, HALT, WALK, SAVE
	}

	private static final class Script {
		private final int owner;
		private final CFogState state;
		private final boolean shared;
		private final boolean afterUnits;
		private final int fromX;
		private final int fromY;
		private final int cells;
		private final boolean round;
		private boolean started;
		private int place;

		private Script(final int owner, final CFogState state, final boolean shared, final boolean afterUnits, final int fromX,
				final int fromY, final int cells, final boolean round) {
			this.owner = owner;
			this.state = state;
			this.shared = shared;
			this.afterUnits = afterUnits;
			this.fromX = fromX;
			this.fromY = fromY;
			this.cells = cells;
			this.round = round;
		}

		/** A round one reaches the same number of cells each way from the middle, but one less to the north. */
		private boolean covers(final int x, final int y) {
			if (this.round) {
				final int reach = this.cells / 2;
				final int fromMiddleY = y - this.fromY - reach;
				return (fromMiddleY < reach) && CPlayerFogOfWar.isInSight(x - this.fromX - reach, fromMiddleY, reach);
			}
			return (x < (this.fromX + this.cells)) && (y < (this.fromY + this.cells));
		}
	}

	private final List<Integer> units = new ArrayList<>();
	private final List<Script> scripts = new ArrayList<>();
	private final Set<String> shares = new HashSet<>();
	private final StringBuilder log = new StringBuilder();
	private int carrier;

	@Override
	void prepare() {
		final float[] day = { 900, 1100, 700, 1300, 1000 };
		int next = 0;
		type(SCOUT, false, 1, 0, 0);
		TestObjects.set(type(OWL, false, 1, 0, 0), "movementType", MovementType.FLY);
		TestObjects.set(this.types.get(OWL), "targetedAs", EnumSet.of(CTargetType.AIR));
		final CUnitType armed = type(War3ID.fromString("nban"), false, 1, 500, 100);
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT, SCOUT, OWL, HALL }) {
			TestObjects.set(this.types.get(id), "sightRadiusDay", (int) day[next]);
			TestObjects.set(this.types.get(id), "sightRadiusNight", (int) day[next] - 300);
			next++;
		}
		TestObjects.set(this.types.get(FOOTMAN), "attacksEnabled", 1);
		TestObjects.set(this.types.get(FOOTMAN), "attacks", new ArrayList<>(armed.getAttacks()));
		TestObjects.set(this.types.get(SCOUT), "defaultAcquisitionRange", 500f);
		super.prepare();
		final CTerrainData flat = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(flat, "columns", 1);
		TestObjects.set(flat, "rows", 1);
		TestObjects.set(flat, "corners", new CTerrainCorner[][] { { TestObjects.allocate(CTerrainCorner.class) } });
		TestObjects.set(this.game, "terrainData", flat);
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		TestObjects.set(this.game.getGameplayConstants(), "foggedAttackRevealRadius", (float) REVEAL);
		TestObjects.set(this.game.getGameplayConstants(), "grantNormalXp", new int[] { 25 });
		for (int i = 0; i < PLAYERS; i++) {
			player(i).setController(i == COMPUTER ? CMapControl.COMPUTER : CMapControl.USER);
			player(i).setFoodCap(100);
		}
		this.scripts.clear();
		this.units.clear();
		this.log.setLength(0);
		this.shares.clear();
		setDay(true);
	}

	private void start() throws IOException {
		newGame();
		final War3ID[] kinds = { FOOTMAN, KNIGHT, SCOUT, OWL, HALL };
		for (int owner = OWNER; owner <= COMPUTER; owner++) {
			for (int i = 0; i < 2; i++) {
				final int column = ((owner * 2) + i);
				this.units.add(unit(kinds[column % kinds.length], owner, 1600 + (column * 700), 1600 + ((column % 3) * 1700))
						.getHandleId());
			}
		}
		final CUnit site = this.game.createUnit(HALL, WATCHED, 6500, 7200, 0, true);
		site.add(this.game, new CAbilityBuildInProgress(nextId()));
		site.getAbilities().forEach(ability -> ability.visit(AbilityDisableWhileUnderConstructionVisitor.INSTANCE));
		player(WATCHED).addTechtreeInProgress(this.game, HALL);
		this.units.add(site.getHandleId());
		final CUnit zeppelin = unit(ZEPPELIN, WATCHED, 4000, 7000);
		give(zeppelin, new CAbilityCargoHold(nextId(), CODE, CODE, 20, 0, 100, EnumSet.of(CTargetType.GROUND)));
		this.carrier = zeppelin.getHandleId();
		for (int i = 0; i < 5; i++) {
			addScript(i % 4, i == 2 ? CFogState.MASKED : i == 4 ? CFogState.FOGGED : CFogState.VISIBLE, (i % 2) == 0, i == 1,
					8 + (i * 9), 20 + (i * 6), 6 + i, false);
		}
		addScript(OTHER, CFogState.VISIBLE, true, false, 30, 8, 10, true);
		this.scripts.get(0).started = true;
		modifier(this.scripts.get(0)).setEnabled(true);
		run(2);
	}

	private void addScript(final int owner, final CFogState state, final boolean shared, final boolean afterUnits,
			final int fromX, final int fromY, final int cells, final boolean round) {
		final Script script = new Script(owner, state, shared, afterUnits, fromX, fromY, cells, round);
		final int reach = cells / 2;
		final CFogModifier made = round
				? new CCircleFogModifier(state, (reach * 128) + 50, ((fromX + reach) * 128) + 30, ((fromY + reach) * 128) + 90)
				: new CRectFogModifier(state, new Rectangle(fromX * 128, fromY * 128, cells * 128, cells * 128));
		made.setEnabled(false);
		made.setSharedVision(shared);
		player(owner).addFogModifer(this.game, made, afterUnits);
		new CFogModifierJassSingle(owner, made).applyNow(this.game);
		script.place = made.getPlace();
		this.scripts.add(script);
	}

	private CFogModifier modifier(final Script script) {
		for (final CFogModifier modifier : player(script.owner).getFogModifiers(script.afterUnits)) {
			if (modifier.getPlace() == script.place) {
				return modifier;
			}
		}
		throw new IllegalStateException();
	}

	private boolean isShared(final CUnit unit, final int player) {
		return this.shares.contains(unit.getHandleId() + " " + player);
	}

	private boolean gives(final int from, final int to) {
		return player(from).hasAlliance(to, CAllianceType.SHARED_VISION);
	}

	private boolean isIn(final CUnit unit) {
		return (unit != null) && !unit.isDead() && !unit.isRemovedFromGame() && !unit.isHidden();
	}

	private static void circle(final boolean[] seen, final CUnit unit, final int cells) {
		final int middleX = (int) (unit.getX() / 128);
		final int middleY = (int) (unit.getY() / 128);
		for (int y = 0; y < TILES; y++) {
			for (int x = 0; x < TILES; x++) {
				if (CPlayerFogOfWar.isInSight(x - middleX, y - middleY, cells)) {
					seen[(y * WIDTH) + x] = true;
				}
			}
		}
	}

	private boolean isSeenWithByHuman(final CUnit unit) {
		for (int i = 0; i <= WATCHED; i++) {
			if ((i != COMPUTER) && ((unit.getPlayerIndex() == i) || gives(unit.getPlayerIndex(), i)
					|| isShared(unit, i))) {
				return true;
			}
		}
		return false;
	}

	private int sightOf(final CUnit unit) {
		final boolean far = this.game.isDay()
				|| unit.getAbilities().stream().anyMatch(ability -> ability instanceof CAbilityUltravision);
		float sight = far ? unit.getUnitType().getSightRadiusDay() : unit.getUnitType().getSightRadiusNight();
		if (!isSeenWithByHuman(unit) && (unit.getUnitType().getDefaultAcquisitionRange() >= 1)) {
			sight = Math.min(sight, unit.getUnitType().getDefaultAcquisitionRange() + 32);
		}
		return CPlayerFogOfWar.getSightCells(sight);
	}

	private static CUnit victimOf(final CUnit unit) {
		return unit.getCurrentBehavior() == null ? null
				: unit.getCurrentBehavior().visit(
						com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor.INSTANCE);
	}

	/** What the player's own units and modifiers show, and what a unit's player shares; not what other players give. */
	private void own(final int player, final boolean[] seen, final boolean[] detected) {
		for (final CUnit unit : allUnits()) {
			if (!isIn(unit)) {
				continue;
			}
			if ((unit.getPlayerIndex() == player) || isShared(unit, player)) {
				final int cells = sightOf(unit);
				if (cells > 0) {
					circle(seen, unit, cells);
				}
			}
			if ((unit.getPlayerIndex() == player) && isDetector(unit)) {
				for (int y = -3; y <= 3; y++) {
					for (int x = -3; x <= 3; x++) {
						if (((x * x) + (y * y)) < 16) {
							detected[((((int) (unit.getY() / 128)) + y) * WIDTH) + ((int) (unit.getX() / 128)) + x] = true;
						}
					}
				}
			}
			final CUnit victim = victimOf(unit);
			if ((victim != null) && (victim.getPlayerIndex() == player) && (unit.getPlayerIndex() != player)
					&& !gives(unit.getPlayerIndex(), player)) {
				circle(seen, unit, REVEAL / 128);
			}
		}
	}

	private static boolean isDetector(final CUnit unit) {
		return !((List<?>) TestObjects.get(TestObjects.get(unit, "visibility"), "detectorLevels")).isEmpty();
	}

	/** The modifiers of one pass on one player's cells; the seen of the first pass without those not passed on. */
	private void modify(final int player, final boolean afterUnits, final boolean[] seen, final boolean onlyPassedOn) {
		final List<Script> ordered = new ArrayList<>(this.scripts);
		ordered.sort(java.util.Comparator.comparingInt(script -> script.place));
		for (final Script script : ordered) {
			if (!script.started || (script.afterUnits != afterUnits)
					|| ((script.owner != player) && (!script.shared || !gives(script.owner, player)))) {
				continue;
			}
			for (int y = script.fromY; y <= (script.fromY + script.cells); y++) {
				for (int x = script.fromX; x <= (script.fromX + script.cells); x++) {
					if (!script.covers(x, y)) {
						continue;
					}
					final int cell = (y * WIDTH) + x;
					if (script.state != CFogState.VISIBLE) {
						seen[cell] = false;
					}
					else if (!onlyPassedOn || (script.shared && (script.owner == player))) {
						seen[cell] = true;
					}
				}
			}
		}
	}

	private String compare() {
		final StringBuilder wrong = new StringBuilder();
		final boolean[][] own = new boolean[WATCHED + 1][WIDTH * WIDTH];
		final boolean[][] detected = new boolean[WATCHED + 1][WIDTH * WIDTH];
		for (int i = 0; i <= WATCHED; i++) {
			modify(i, false, own[i], true);
			own(i, own[i], detected[i]);
		}
		for (int i = 0; i <= WATCHED; i++) {
			final boolean[] seen = new boolean[WIDTH * WIDTH];
			final boolean[] found = detected[i].clone();
			modify(i, false, seen, false);
			for (int j = 0; j <= WATCHED; j++) {
				if ((i == j) || gives(j, i)) {
					for (int cell = 0; cell < seen.length; cell++) {
						seen[cell] |= own[j][cell];
						found[cell] |= detected[j][cell] && own[j][cell];
					}
				}
			}
			modify(i, true, seen, false);
			final CPlayerFogOfWar fog = player(i).getFogOfWar();
			int more = 0;
			int less = 0;
			int detection = 0;
			for (int y = 0; y < TILES; y++) {
				for (int x = 0; x < TILES; x++) {
					final int cell = (y * WIDTH) + x;
					final boolean visible = fog.isVisible(this.game, x, y);
					more += visible && !seen[cell] ? 1 : 0;
					less += !visible && seen[cell] ? 1 : 0;
					detection += fog.isDetecting(this.game, x, y, (byte) 1) != (seen[cell] && found[cell]) ? 1 : 0;
				}
			}
			if ((more + less + detection) > 0) {
				wrong.append("player ").append(i).append(" sees ").append(more).append(" cells too many and ").append(less)
						.append(" too few, detects ").append(detection).append(" wrong; ");
			}
		}
		return wrong.toString();
	}

	private static List<?> cargo(final CUnit transport) {
		return (List<?>) TestObjects.get(transport.getCargoData(), "cargoUnits");
	}

	private boolean isCarried(final CUnit unit) {
		final CUnit transport = at(this.carrier);
		return !isGone(transport) && cargo(transport).contains(unit);
	}

	private void act(final Act act, final int which, final int player) throws IOException {
		final CUnit unit = at(this.units.get(which % this.units.size()));
		final Script script = this.scripts.get(which % this.scripts.size());
		this.log.append(act).append(' ').append(which).append(' ').append(player).append(", ");
		switch (act) {
		case TURN_NIGHT:
		case TURN_DAY:
			setDay(act == Act.TURN_DAY);
			return;
		case SAVE:
			saveAndLoad();
			return;
		case ALLY:
		case UNALLY:
			if ((which % 4) != player) {
				player(which % 4).setAlliance(player, CAllianceType.SHARED_VISION, act == Act.ALLY);
				player(which % 4).setAlliance(player, CAllianceType.PASSIVE, act == Act.ALLY);
			}
			return;
		case MODIFIER:
			addScript(player, CFogState.VALUES[which % 3], (which & 1) == 0, (which & 4) == 0, 5 + ((which * 7) % 45),
					5 + ((which * 11) % 45), ((which & 8) == 0 ? 3 : 6) + (which % 9), (which & 8) != 0);
			return;
		case START:
		case STOP:
			script.started = act == Act.START;
			modifier(script).setEnabled(script.started);
			return;
		case DESTROY:
			if (this.scripts.size() > 1) {
				new CFogModifierJassSingle(script.owner, modifier(script)).destroy(this.game);
				this.scripts.remove(script);
			}
			return;
		default:
			break;
		}
		if ((unit == null) || unit.isDead() || unit.isRemovedFromGame()) {
			return;
		}
		switch (act) {
		case KILL:
			unit.kill(this.game);
			break;
		case REMOVE:
			script("RemoveUnit", handle(unit));
			break;
		case GIVE:
			unit.changeOwner(this.game, player, true);
			break;
		case CHANGE_TYPE:
			unit.setTypeId(this.game, unit.getTypeId().equals(KNIGHT) ? SCOUT : KNIGHT, true);
			break;
		case HIDE:
		case SHOW:
			if (!isCarried(unit)) {
				script("ShowUnit", handle(unit), BooleanJassValue.of(act == Act.SHOW));
			}
			break;
		case PAUSE:
		case UNPAUSE:
			script("PauseUnit", handle(unit), BooleanJassValue.of(act == Act.PAUSE));
			break;
		default:
			actMore(act, unit, which, player);
			break;
		}
	}

	private void actMore(final Act act, final CUnit unit, final int which, final int player) {
		final CUnit other = at(this.units.get((which + 1 + player) % this.units.size()));
		switch (act) {
		case TRUE_SIGHT_ON:
			unit.addStateModBuff(new StateModBuff(StateModBuffType.DETECTOR, TRUE_SIGHT));
			unit.computeUnitState(this.game, StateModBuffType.DETECTOR);
			break;
		case TRUE_SIGHT_OFF:
			@SuppressWarnings("unchecked")
			final List<StateModBuff> buffs = (List<StateModBuff>) TestObjects.get(unit, "stateModBuffs");
			new ArrayList<>(buffs).stream().filter(buff -> buff.getBuffType() == StateModBuffType.DETECTOR)
					.forEach(unit::removeStateModBuff);
			unit.computeUnitState(this.game, StateModBuffType.DETECTOR);
			break;
		case ULTRAVISION:
			give(unit, new CAbilityUltravision(nextId(), CODE, CODE));
			break;
		case NO_ULTRAVISION:
			unit.getAbilities().stream().filter(ability -> ability instanceof CAbilityUltravision).findFirst()
					.ifPresent(ability -> unit.remove(this.game, ability));
			break;
		case SHARE_UNIT:
		case UNSHARE_UNIT:
			this.game.setUnitSharedVision(unit, player(player), act == Act.SHARE_UNIT);
			if (act == Act.SHARE_UNIT) {
				this.shares.add(unit.getHandleId() + " " + player);
			}
			else {
				this.shares.remove(unit.getHandleId() + " " + player);
			}
			break;
		case LOAD:
			if (isIn(unit) && !unit.isBuilding() && (unit.getMovementType() != MovementType.FLY)) {
				CAbilityLoad.loadUnit(this.game, at(this.carrier), unit, false);
			}
			break;
		case UNLOAD:
			if (isCarried(unit)) {
				final CUnit transport = at(this.carrier);
				transport.getCargoData().dropUnitByIndex(this.game, transport, cargo(transport).indexOf(unit));
			}
			break;
		case ATTACK:
			if (isIn(other) && (other != unit)) {
				unit.order(this.game, OrderIds.attack, other);
			}
			break;
		case FOLLOW:
			if (isIn(other) && (other != unit)) {
				unit.order(this.game, OrderIds.move, other);
			}
			break;
		case WALK:
			unit.order(this.game, OrderIds.move, new AbilityPointTarget(1500 + (which * 131), 1500 + (player * 977)));
			break;
		case HALT:
			unit.order(this.game, OrderIds.stop, null);
			break;
		default:
			break;
		}
	}

	private void check(final String when) {
		// A unit works out whom it attacks when it is its turn, so what came in between counts from the next step on.
		run(1);
		this.game.updateFogOfWar();
		assertEquals("", compare(), () -> when + ": " + this.log);
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void eachActOnEachUnit(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Act before : new Act[] { Act.NOTHING, Act.HIDE, Act.ALLY, Act.SHARE_UNIT, Act.ATTACK, Act.TRUE_SIGHT_ON,
				Act.TURN_NIGHT }) {
			for (int which = 0; which < 9; which++) {
				for (int saved = 0; saved < 3; saved++) {
					final int unit = which;
					final int save = saved;
					cases.add(() -> {
						start();
						final int player = (unit / 2) == OTHER ? THIRD : OTHER;
						act(before, before == Act.ALLY ? unit / 2 : unit, player);
						check("before");
						if (save == 1) {
							act(Act.SAVE, 0, 0);
						}
						act(act, unit, player);
						if (save == 2) {
							act(Act.SAVE, 0, 0);
						}
						check("after");
						run(8);
						check("later");
						assertTrue(this.game.getUnits().size() >= 1);
					});
				}
			}
		}
		assertAll(cases);
	}

	@Test
	void manyActsInAnyOrder() {
		final List<Executable> cases = new ArrayList<>();
		for (int seed = 0; seed < 150; seed++) {
			final int number = seed;
			cases.add(() -> {
				final Random random = new Random(number);
				start();
				for (int i = 0; i < 40; i++) {
					act(Act.values()[random.nextInt(Act.values().length)], random.nextInt(40), random.nextInt(4));
					if (random.nextInt(3) > 0) {
						check("seed " + number);
					}
				}
			});
		}
		assertAll(cases);
	}

	/** What a player gets by a modifier of an ally it does not give on, as it does not give on what the ally's units see. */
	@Test
	void anAllysModifierIsNotPassedOn() throws IOException {
		start();
		player(OWNER).setAlliance(OTHER, CAllianceType.SHARED_VISION, true);
		player(OTHER).setAlliance(THIRD, CAllianceType.SHARED_VISION, true);
		check("in a chain");
		final Script shared = this.scripts.get(0);
		assertTrue(isVisible(OTHER, shared.fromX, shared.fromY));
		assertFalse(isVisible(THIRD, shared.fromX, shared.fromY));
	}

	private boolean isVisible(final int player, final int x, final int y) {
		return player(player).getFogOfWar().isVisible(this.game, x, y);
	}

	/** What lies beyond one side of the map does not show or hide cells at the other side. */
	@Test
	void nothingReachesRoundTheEdgeOfTheMap() throws IOException {
		start();
		final CFogModifier west = new CTimedCircleFogModifier(CFogState.VISIBLE, 600, 70, 3000, 100);
		final CFogModifier east = new CTimedCircleFogModifier(CFogState.VISIBLE, 600, SIZE - 70, 5000, 100, (byte) 1);
		final CFogModifier over = new CRectFogModifier(CFogState.VISIBLE, new Rectangle(SIZE - 300, 1000, 900, 600));
		final CFogModifier before = new CRectFogModifier(CFogState.VISIBLE, new Rectangle(-900, 7000, 1100, 600));
		final CFogModifier outside = new CRectFogModifier(CFogState.VISIBLE, new Rectangle(SIZE + 300, 2200, 500, 500));
		for (final CFogModifier modifier : new CFogModifier[] { west, east, over, before, outside }) {
			player(PLAYERS - 5).addFogModifer(this.game, modifier, false);
		}
		this.game.updateFogOfWar();
		for (int y = 0; y < TILES; y++) {
			for (int x = 0; x < TILES; x++) {
				final boolean westSide = (x < 6) && (((y >= 18) && (y <= 28)) || ((y >= 54) && (y < 60)));
				final boolean eastSide = (x >= (TILES - 6)) && (((y >= 34) && (y <= 44)) || ((y >= 7) && (y < 13)));
				if (!westSide && !eastSide) {
					assertFalse(isVisible(PLAYERS - 5, x, y), x + " " + y);
				}
			}
		}
		assertTrue(isVisible(PLAYERS - 5, 0, 3000 / 128));
		assertTrue(isVisible(PLAYERS - 5, TILES - 1, 5000 / 128));
		assertTrue(isVisible(PLAYERS - 5, TILES - 1, 1100 / 128));
		assertTrue(isVisible(PLAYERS - 5, 0, 7100 / 128));
	}

	/** The id of a unit that is gone belongs to the next one made; sharing the vision of the former does not touch it. */
	@Test
	void sharingTheVisionOfAUnitThatIsGoneTouchesNoOther() throws IOException {
		start();
		final CUnit gone = unit(FOOTMAN, OWNER, 7000, 1000);
		run(1);
		script("RemoveUnit", handle(gone));
		run(2);
		this.game.setUnitSharedVision(gone, player(THIRD), true);
		final CUnit next = unit(FOOTMAN, OWNER, 7000, 1000);
		assertEquals(gone.getHandleId(), next.getHandleId());
		assertFalse(this.game.isUnitVisionShared(next, player(THIRD)));
		check("shared when gone");
		this.game.setUnitSharedVision(next, player(THIRD), true);
		this.shares.add(next.getHandleId() + " " + THIRD);
		this.game.setUnitSharedVision(gone, player(THIRD), false);
		assertTrue(this.game.isUnitVisionShared(next, player(THIRD)));
		assertFalse(this.game.isUnitVisionShared(gone, player(THIRD)));
		check("the next one shared");
	}

	/** A building sees from the moment it is begun, and as far when it is done, cancelled ones not at all. */
	@Test
	void aBuildingUnderConstruction() throws IOException {
		for (final boolean cancelled : new boolean[] { false, true }) {
			for (int saved = 0; saved < 3; saved++) {
				start();
				final int site = this.units.get(8);
				assertTrue(at(site).isConstructing());
				check("begun");
				if (saved == 1) {
					act(Act.SAVE, 0, 0);
				}
				if (cancelled) {
					assertTrue(at(site).order(this.game, OrderIds.cancel, null));
				}
				if (saved == 2) {
					act(Act.SAVE, 0, 0);
				}
				for (int i = 0; (i < 400) && !isGone(at(site)) && at(site).isConstructing(); i++) {
					run(5);
					if ((i % 10) == 0) {
						check("building " + i);
					}
				}
				check("at the end");
				assertEquals(!cancelled, isIn(at(site)) && !at(site).isConstructing());
				assertEquals(!cancelled, isVisible(WATCHED, 6500 / 128, 8000 / 128));
			}
		}
	}

	private String cells(final int player) {
		int count = 0;
		int at = 0;
		for (int y = 0; y < TILES; y++) {
			for (int x = 0; x < TILES; x++) {
				if (isVisible(player, x, y)) {
					count++;
					at += (y * TILES) + x;
				}
			}
		}
		return count + " at " + at;
	}

	/** The last sight of a dying unit is its owner's and its killer's, for as long as it lasts and no longer. */
	@Test
	void theLastSightOfADyingUnitEndsWhateverHappensToIt() throws IOException {
		for (final Act then : new Act[] { Act.NOTHING, Act.REMOVE, Act.GIVE }) {
			String unsaved = null;
			for (int saved = 0; saved < 3; saved++) {
				start();
				TestObjects.set(this.game.getGameplayConstants(), "dyingRevealRadius", 600f);
				TestObjects.set(this.game.getGameplayConstants(), "fogFlashTime", 1f);
				final StringBuilder all = new StringBuilder();
				this.game.updateFogOfWar();
				final String[] before = { cells(OWNER), cells(OTHER), cells(THIRD) };
				final int dying = unit(FOOTMAN, OWNER, 7000, 1000).getHandleId();
				final int killer = unit(FOOTMAN, OTHER, 1000, 7000).getHandleId();
				run(1);
				if (saved == 1) {
					saveAndLoad();
				}
				at(dying).damage(this.game, at(killer), new CGenericDamageFlags(false, true), CAttackType.HERO, CDamageType.UNIVERSAL, "", 100000);
				script("RemoveUnit", handle(at(killer)));
				if (saved == 2) {
					saveAndLoad();
				}
				for (int i = 0; i < 6; i++) {
					run(8);
					this.game.updateFogOfWar();
					all.append(cells(OWNER)).append(", ").append(cells(OTHER)).append("; ");
					assertEquals(before[2], cells(THIRD));
					assertEquals(i < 3, isVisible(OWNER, 7000 / 128, 1000 / 128), then + " " + i);
					assertEquals(i < 3, isVisible(OTHER, 7000 / 128, 1000 / 128), then + " " + i);
					if ((i == 0) && (then == Act.REMOVE)) {
						script("RemoveUnit", handle(at(dying)));
					}
					else if ((i == 0) && (then == Act.GIVE)) {
						at(dying).changeOwner(this.game, THIRD, true);
					}
				}
				assertEquals(before[0], cells(OWNER));
				assertEquals(before[1], cells(OTHER));
				unsaved = unsaved == null ? all.toString() : unsaved;
				assertEquals(unsaved, all.toString(), then + " saved " + saved);
			}
		}
	}
}
