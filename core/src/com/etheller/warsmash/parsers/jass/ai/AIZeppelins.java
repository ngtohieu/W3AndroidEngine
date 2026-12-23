package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.isIdle;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.etheller.warsmash.parsers.jass.ai.AIController.AIZepWave;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/**
 * Attack groups carried by our zeppelins, and where the zeppelins are bought.
 */
final class AIZeppelins {
	private static final float ZEPPELIN_HOME_DISTANCE = 260f;
	private static final War3ID LABORATORY = War3ID.fromString("ngad");
	private static final War3ID ZEPPELIN = War3ID.fromString("nzep");
	private static final int MOST_ZEPPELINS = 3;
	private static final float ARRIVAL_DISTANCE = 200f;

	private AIZeppelins() {
	}

	/**
	 * Sends the attack group to a Goblin Laboratory, always the same one while it stands. Nothing is bought here: a hero
	 * that gets there does it, and a group without one comes back with nothing.
	 */
	static void purchase(final AIController ai) {
		if ((ai.zeppelinShop == null) || ai.isGone(ai.zeppelinShop)) {
			ai.zeppelinShop = findLaboratory(ai);
		}
		if ((ai.zeppelinShop != null) && (sellerOfZeppelins(ai.zeppelinShop) != null)) {
			ai.attackMoveKill(ai.zeppelinShop);
		}
	}

	private static CUnit findLaboratory(final AIController ai) {
		final List<CUnit> laboratories = new ArrayList<>();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!unit.isDead() && !unit.isHidden() && LABORATORY.equals(unit.getTypeId())) {
				laboratories.add(unit);
			}
		}
		if (laboratories.isEmpty()) {
			return null;
		}
		final float homeX = ai.attackCaptain.getHomeX();
		final float homeY = ai.attackCaptain.getHomeY();
		return AIMapKnowledge.nearestBuilding(laboratories, AIWalking.of(ai, homeX, homeY), homeX, homeY);
	}

	private static CAbilitySellUnits sellerOfZeppelins(final CUnit shop) {
		final CAbilitySellUnits seller = shop.getFirstAbilityOfType(CAbilitySellUnits.class);
		return (seller != null) && seller.getUnitsSold().contains(ZEPPELIN) ? seller : null;
	}

	/** Whether the attack group has come to the laboratory it was sent to, where it waits for the purchase. */
	static boolean isAtLaboratory(final AIController ai) {
		final CUnit goal = ai.attackCaptain.getGoalUnit();
		if ((goal == null) || (goal != ai.zeppelinShop)) {
			return false;
		}
		final float dx = goal.getX() - ai.attackCaptain.getCenterX();
		final float dy = goal.getY() - ai.attackCaptain.getCenterY();
		return ((dx * dx) + (dy * dy)) <= ((2 * ARRIVAL_DISTANCE * ARRIVAL_DISTANCE) + 5000);
	}

	/**
	 * A hero of ours has come into the reach of a shop: once the script has sent for a zeppelin it buys one there if the
	 * shop can sell one now and we have fewer than three.
	 */
	static void heroAtShop(final AIController ai, final CUnit shop) {
		if (ai.zeppelinShop == null) {
			return;
		}
		final CAbilitySellUnits seller = sellerOfZeppelins(shop);
		if (seller == null) {
			return;
		}
		int owned = 0;
		for (final CUnit unit : ai.simulation.viewUnitsIncludingNew()) {
			if (ai.isOurs(unit) && ZEPPELIN.equals(unit.getTypeId())) {
				owned++;
			}
		}
		if (owned >= MOST_ZEPPELINS) {
			return;
		}
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		seller.checkCanUse(ai.simulation, shop, ai.playerIndex, ZEPPELIN.getValue(), false, receiver);
		if (receiver.isOk()) {
			shop.order(ai.simulation, new COrderNoTarget(ai.playerIndex, seller.getHandleId(), ZEPPELIN.getValue(), false),
					false);
		}
	}

	private static boolean isOwnZeppelin(final AIController ai, final CUnit unit) {
		return ai.isOurs(unit) && (unit.getCargoData() != null) && !unit.isHidden()
				&& (unit.getUnitType().getMovementType() == PathingGrid.MovementType.FLY);
	}

	static boolean isZeppelinBusy(final AIController ai, final CUnit zeppelin) {
		for (final AIZepWave wave : ai.zepWaves) {
			if (wave.zeppelin == zeppelin) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Measured: the group boards at once where it stands, the zeppelin flies straight to the point, the units land and
	 * attack-move on and the zeppelin flies home by itself. Without a zeppelin the group walks.
	 */
	static void loadZepWave(final AIController ai, final int x, final int y) {
		AIAttack.dropLostMembers(ai);
		final List<CUnit> waiting = new ArrayList<>();
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (!unit.isHidden() && !isAboard(ai, unit)
					&& (unit.getUnitType().getMovementType() != PathingGrid.MovementType.FLY)) {
				waiting.add(unit);
			}
		}
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (waiting.isEmpty()) {
				return;
			}
			if (isOwnZeppelin(ai, unit) && !isZeppelinBusy(ai, unit)) {
				final AIZepWave wave = new AIZepWave(unit, x, y);
				int free = unit.getCargoData().getCargoCapacity() - unit.getCargoData().getCargoSlotsUsed();
				for (int i = 0; (free > 0) && (i < waiting.size());) {
					final int size = waiting.get(i).getUnitType().getCargoSize();
					if ((size > 0) && (size <= free)) {
						free -= size;
						wave.cargo.add(waiting.remove(i));
					}
					else {
						i++;
					}
				}
				if (!wave.cargo.isEmpty()) {
					ai.zepWaves.add(wave);
				}
			}
		}
	}

	static boolean isAboard(final AIController ai, final CUnit unit) {
		for (final AIZepWave wave : ai.zepWaves) {
			if (wave.cargo.contains(unit)) {
				return true;
			}
		}
		return false;
	}

	static void updateZepWaves(final AIController ai) {
		for (final Iterator<AIZepWave> iterator = ai.zepWaves.iterator(); iterator.hasNext();) {
			final AIZepWave wave = iterator.next();
			final CUnit zeppelin = wave.zeppelin;
			if (!ai.isOurs(zeppelin) || (zeppelin.getCargoData() == null)) {
				iterator.remove();
				continue;
			}
			// One that went to another player on board is still put down with the others.
			wave.cargo.removeIf((unit) -> ai.isGone(unit)
					|| ((wave.flying || !ai.isOurs(unit)) && !zeppelin.getCargoData().contains(unit)));
			if (!CAbilityCargoHold.canCarry(zeppelin) || zeppelin.isScriptPaused()) {
				// Hexed or paused: the flight goes on when that is over.
				continue;
			}
			if (!wave.flying) {
				CUnit next = null;
				for (final CUnit unit : wave.cargo) {
					if (!zeppelin.getCargoData().contains(unit)) {
						next = unit;
						break;
					}
				}
				if (next == null) {
					wave.flying = true;
					flyToLanding(ai, wave);
				}
				else if (isIdle(zeppelin)
						&& (!zeppelin.getCargoData().hasCapacity(next.getUnitType().getCargoSize())
								|| !zeppelin.order(ai.simulation, OrderIds.load, next))) {
					// It went into a mine, changed its form, or somebody else took its place: the others go without it.
					wave.cargo.remove(next);
				}
			}
			else if (wave.cargo.isEmpty()) {
				sendZeppelinHome(ai, zeppelin);
				iterator.remove();
				ai.withoutPlace.add(zeppelin);
			}
			else if (isIdle(zeppelin)) {
				flyToLanding(ai, wave);
			}
		}
	}

	/**
	 * Unloading on a point without ground by it, such as the middle of a large building, is refused, and the wave would
	 * stay aboard for ever; it lands on the free ground beside it instead (not measured).
	 */
	private static void flyToLanding(final AIController ai, final AIZepWave wave) {
		AbilityPointTarget landing = new AbilityPointTarget(wave.x, wave.y);
		if (!wave.cargo.isEmpty() && !CAbilityDrop.isNearLand(ai.simulation.getPathingGrid(), wave.x, wave.y,
				PathingGrid.MovementType.FOOT)) {
			final float[] free = wave.cargo.get(0).findFreePoint(wave.x, wave.y, ai.simulation);
			landing = new AbilityPointTarget(free[0], free[1]);
		}
		wave.zeppelin.order(ai.simulation, OrderIds.unloadall, landing);
	}

	private static void sendZeppelinHome(final AIController ai, final CUnit zeppelin) {
		final AITown town = AITowns.getTown(ai, 0);
		if ((town == null) || (town.getHall() == null)) {
			return;
		}
		final float hallX = town.getHall().getX();
		final float hallY = town.getHall().getY();
		final float d = Math.max(1, distance(hallX, hallY, zeppelin.getX(), zeppelin.getY()));
		zeppelin.order(ai.simulation, OrderIds.move,
				new AbilityPointTarget(hallX + (((zeppelin.getX() - hallX) * ZEPPELIN_HOME_DISTANCE) / d),
						hallY + (((zeppelin.getY() - hallY) * ZEPPELIN_HOME_DISTANCE) / d)));
	}
}
