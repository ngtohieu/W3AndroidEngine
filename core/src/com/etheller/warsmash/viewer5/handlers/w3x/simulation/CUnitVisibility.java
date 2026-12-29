package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CSightHeights;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Who can see and target a unit, and what a unit sees.
 */
final class CUnitVisibility {
	private CUnitVisibility() {
	}

	/** Whether the set has a word for whose unit the target may be, other than "self". */
	private static boolean namesOwner(final Set<CTargetType> targetsAllowed) {
		return targetsAllowed.contains(CTargetType.PLAYERUNITS) || targetsAllowed.contains(CTargetType.FRIEND)
				|| targetsAllowed.contains(CTargetType.ALLIES) || targetsAllowed.contains(CTargetType.NEUTRAL)
				|| targetsAllowed.contains(CTargetType.ENEMIES);
	}

	static boolean canBeTargetedBy(final CUnit self, final CSimulation simulation, final CUnit source,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
		return canBeTargetedBy(self, simulation, source, true, targetsAllowed, receiver);
	}

	static boolean canBeTargetedBy(final CUnit self, final CSimulation simulation, final CUnit source, final boolean targeted,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
		return canBeTargetedBy(self, simulation, source, targeted, targetsAllowed, receiver, simulation.isScriptOrder(),
				targeted);
	}

	/** @param ordered whether the unit is the target of an order, not one of those an aura or an area effect reaches */
	static boolean canBeTargetedBy(final CUnit self, final CSimulation simulation, final CUnit source, final boolean targeted,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver,
			final boolean throughFog, final boolean ordered) {
		// Measured: of the words for whose unit it is only "self" names the caster as the target of an order, neither
		// "friend" (Lightning Shield: "friend,enemy,neutral") nor "player" (an Ensnare with "allies,friend,player") does. A
		// set without any such word takes the caster too. Not measured for auras and area effects: "player" names the
		// caster there.
		final boolean caster = (self == source) && (ordered || targetsAllowed.contains(CTargetType.SELF));
		final boolean ownerWithoutSelf = ordered ? namesOwner(targetsAllowed)
				: targetsAllowed.contains(CTargetType.FRIEND) && !targetsAllowed.contains(CTargetType.PLAYERUNITS);
		if ((self == source) && !targetsAllowed.contains(CTargetType.SELF)
				&& (targetsAllowed.contains(CTargetType.NOTSELF) || ownerWithoutSelf)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_SELF);
			return false;
		}
		// Measured: a set that names the caster and no alliance flag ("self", "self,ground,air,organic") reaches the caster only,
		// as in the auras of DotA's passives; every other unit fails it.
		if ((self != source) && targetsAllowed.contains(CTargetType.SELF) && !targetsAllowed.contains(CTargetType.FRIEND)
				&& !targetsAllowed.contains(CTargetType.ALLIES) && !targetsAllowed.contains(CTargetType.PLAYERUNITS)
				&& !targetsAllowed.contains(CTargetType.ENEMIES) && !targetsAllowed.contains(CTargetType.NEUTRAL)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT);
			return false;
		}
		// "player" alone means own units only; with "ally", "neutral" or "enemy" (Mass Teleport) it is one of the
		// alternatives that the alliance checks below weigh.
		if (targetsAllowed.contains(CTargetType.PLAYERUNITS) && (source.getPlayerIndex() != self.getPlayerIndex())
				&& !targetsAllowed.contains(CTargetType.ALLIES) && !targetsAllowed.contains(CTargetType.FRIEND)
				&& !targetsAllowed.contains(CTargetType.NEUTRAL) && !targetsAllowed.contains(CTargetType.ENEMIES)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_ONE_OF_YOUR_OWN_UNITS);
			return false;
		}
		if (targetsAllowed.contains(CTargetType.NON_MAGIC_IMMUNE) && self.isMagicImmune()) {
			receiver.targetCheckFailed(CommandStringErrorKeys.THAT_UNIT_IS_IMMUNE_TO_MAGIC);
			return false;
		}
		if (self.isLimitedMagicImmune() && targetsAllowed.contains(CTargetType.NON_MAGIC_IMMUNE)
				&& !targetsAllowed.contains(CTargetType.LIMITED_MAGIC_IMMUNE)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.THAT_UNIT_IS_IMMUNE_TO_MAGIC);
			return false;
		}
		// Measured: script attack orders may target a unit hidden only by the fog of war.
		final boolean fogOnly = throughFog && (self.visibility.invisLevels == 0);
		if (targeted && ((!fogOnly && !isVisible(self, simulation, source.getPlayerIndex()))
				|| (self.visibility.untargetablePlayers & (1 << source.getPlayerIndex())) != 0)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
			return false;
		}
		if (self.blocked.repairBlocked && targetsAllowed.contains(CTargetType.REPAIRABLE)) {
			if (self.hasUniqueFlag("b_Frozen")) {
				receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_BUILDING_HAS_BEEN_FROZEN);
			} else if (self.hasUniqueFlag("b_LFire")) {
				receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_BUILDING_HAS_LIQUID_FIRE);
			} else {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT);
			}
			return false;
		}
		if (targetsAllowed.containsAll(self.targetedAs) || (!targetsAllowed.contains(CTargetType.GROUND)
				&& !targetsAllowed.contains(CTargetType.STRUCTURE) && !targetsAllowed.contains(CTargetType.AIR))) {
			final int sourcePlayerIndex = source.getPlayerIndex();
			final CPlayer sourcePlayer = simulation.getPlayer(sourcePlayerIndex);
			// "player" names the caster's own units, "friend" those and the allies' ones. Measured on 1.29: "allies"
			// names only the units of the other players that share spells with the caster; the caster's own units and the
			// enemies are left to the other flags, and a set naming nothing else refuses them.
			final boolean friendNamed = targetsAllowed.contains(CTargetType.FRIEND)
					|| targetsAllowed.contains(CTargetType.PLAYERUNITS) || targetsAllowed.contains(CTargetType.ALLIES);
			final boolean friendAllowed = targetsAllowed.contains(CTargetType.FRIEND)
					|| targetsAllowed.contains(self.getPlayerIndex() == sourcePlayerIndex ? CTargetType.PLAYERUNITS
							: CTargetType.ALLIES);
			if (caster || !targetsAllowed.contains(CTargetType.ENEMIES)
					|| !sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.PASSIVE)
					|| (friendAllowed
							&& sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.SHARED_SPELLS))
					|| (targetsAllowed.contains(CTargetType.NEUTRAL)
							&& !sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.SHARED_SPELLS))) {
				if (caster || !friendNamed
						|| (friendAllowed && sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.SHARED_SPELLS))
						|| (targetsAllowed.contains(CTargetType.ENEMIES)
								&& !sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.PASSIVE))
						|| (targetsAllowed.contains(CTargetType.NEUTRAL)
								&& sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.PASSIVE))) {
					if (caster || !targetsAllowed.contains(CTargetType.NEUTRAL)
							|| (sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.PASSIVE)
									&& !sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.SHARED_SPELLS))
							|| (targetsAllowed.contains(CTargetType.ENEMIES)
									&& !sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.PASSIVE))
							|| (friendAllowed
									&& sourcePlayer.hasAlliance(self.fakePlayerIndex, CAllianceType.SHARED_SPELLS))) {
						// Measured on 1.29: a set naming both of an excluding pair ("mechanical,organic", "hero,nonhero")
						// allows both, like "ancient,nonancient".
						final boolean anyMechanicalness = targetsAllowed.contains(CTargetType.MECHANICAL)
								&& targetsAllowed.contains(CTargetType.ORGANIC);
						if (anyMechanicalness || !targetsAllowed.contains(CTargetType.MECHANICAL)
								|| self.classifications.contains(CUnitClassification.MECHANICAL)) {
							if (anyMechanicalness || !targetsAllowed.contains(CTargetType.ORGANIC)
									|| !self.classifications.contains(CUnitClassification.MECHANICAL)) {
								// "ancient,nonancient" (Finger of Death) allows both, like the alliance flags.
								final boolean anyAncientness = targetsAllowed.contains(CTargetType.ANCIENT)
										&& targetsAllowed.contains(CTargetType.NONANCIENT);
								if (anyAncientness || !targetsAllowed.contains(CTargetType.ANCIENT)
										|| self.classifications.contains(CUnitClassification.ANCIENT)) {
									if (anyAncientness || !targetsAllowed.contains(CTargetType.NONANCIENT)
											|| !self.classifications.contains(CUnitClassification.ANCIENT)) {
										final boolean invulnerable = self.isInvulnerable();
										if ((!invulnerable && (targetsAllowed.contains(CTargetType.VULNERABLE)
												|| !targetsAllowed.contains(CTargetType.INVULNERABLE)))
												|| (invulnerable
														&& targetsAllowed.contains(CTargetType.INVULNERABLE))) {
											final boolean anyHeroness = targetsAllowed.contains(CTargetType.HERO)
													&& targetsAllowed.contains(CTargetType.NONHERO);
											if (anyHeroness || !targetsAllowed.contains(CTargetType.HERO)
													|| (self.getHeroData() != null)) {
												if (anyHeroness || !targetsAllowed.contains(CTargetType.NONHERO)
														|| (self.getHeroData() == null)) {
													if (self.isDead()) {
														if (self.isRaisable() && self.isDecays() && self.isUsableCorpse()
																&& !self.isRemovalPending()) {
															if (targetsAllowed.contains(CTargetType.DEAD)) {
																return true;
															} else {
																receiver.targetCheckFailed(
																		CommandStringErrorKeys.TARGET_MUST_BE_LIVING);
															}
														} else {
															receiver.targetCheckFailed(
																	CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
														}
													} else {
														if (!targetsAllowed.contains(CTargetType.DEAD)
																|| targetsAllowed.contains(CTargetType.ALIVE)) {
															return true;
														} else {
															receiver.targetCheckFailed(
																	CommandStringErrorKeys.MUST_TARGET_A_CORPSE);
														}
													}
												} else {
													receiver.targetCheckFailed(
															CommandStringErrorKeys.UNABLE_TO_TARGET_HEROES);
												}
											} else {
												receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_HERO);
											}
										} else {
											if (invulnerable) {
												receiver.targetCheckFailed(
														CommandStringErrorKeys.THAT_TARGET_IS_INVULNERABLE);
											} else {
												receiver.targetCheckFailed(
														CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT);
											}
										}
									} else {
										receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_ANCIENTS);
									}
								} else {
									receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_AN_ANCIENT);
								}
							} else {
								receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_ORGANIC_UNITS);
							}
						} else {
							receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_ORGANIC_UNITS);
						}
					} else {
						receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_NEUTRAL_UNIT);
					}
				} else {
					receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_FRIENDLY_UNIT);
				}
			} else {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_AN_ENEMY_UNIT);
			}
		} else {
			if (self.targetedAs.contains(CTargetType.GROUND) && !targetsAllowed.contains(CTargetType.GROUND)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_GROUND_UNITS);
			} else if (self.targetedAs.contains(CTargetType.STRUCTURE)
					&& !targetsAllowed.contains(CTargetType.STRUCTURE)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_BUILDINGS);
			} else if (self.targetedAs.contains(CTargetType.AIR) && !targetsAllowed.contains(CTargetType.AIR)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_AIR_UNITS);
			} else if (self.targetedAs.contains(CTargetType.WARD) && !targetsAllowed.contains(CTargetType.WARD)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_WARDS);
			} else if (targetsAllowed.contains(CTargetType.GROUND)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_GROUND_UNIT);
			} else if (targetsAllowed.contains(CTargetType.STRUCTURE)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_BUILDING);
			} else if (targetsAllowed.contains(CTargetType.AIR)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_AN_AIR_UNIT);
			} else if (targetsAllowed.contains(CTargetType.WARD)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_WARD);
			} else {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT);
			}
		}
		return false;
	}

	/**
	 * Ultravision (the Night Elf ability and research effect) keeps the day sight radius at night.
	 */
	static boolean canBeAreaTargetedBy(final CUnit self, final CSimulation simulation, final CUnit source,
			final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed,
			final AbilityTargetCheckReceiver<CWidget> receiver) {
		switch (visibility) {
		case VISIBLE:
			return canBeTargetedBy(self, simulation, source, true, targetsAllowed, receiver, simulation.isScriptOrder(),
					false);
		case NOT_HIDDEN_GHOST:
			if (isGhostInvisible(self) && isHiddenByInvisibility(self, simulation, source.getPlayerIndex())) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
				return false;
			}
			return canBeTargetedBy(self, simulation, source, false, targetsAllowed, receiver);
		case NOT_INVISIBLE:
			if (isHiddenByInvisibility(self, simulation, source.getPlayerIndex())) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
				return false;
			}
			return canBeTargetedBy(self, simulation, source, false, targetsAllowed, receiver);
		default:
			return canBeTargetedBy(self, simulation, source, false, targetsAllowed, receiver);
		}
	}

	/**
	 * True while the unit is invisible through the Ghost ability, which a paused unit gives up.
	 */
	private static boolean isGhostInvisible(final CUnit self) {
		if (self.paused) {
			return false;
		}
		for (int i = 0, n = self.stateModBuffs.size(); i < n; i++) {
			final StateModBuff buff = self.stateModBuffs.get(i);
			if ((buff.getBuffType() == StateModBuffType.INVISIBLE) && (buff.getValue() != 0)
					&& ((buff.getValue() & StateModBuff.INVISIBLE_UNLESS_PAUSED) != 0)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * True when the unit's invisibility, not the fog, keeps the player from seeing it.
	 */
	static boolean isHiddenByInvisibility(final CUnit self, final CSimulation simulation, final int toPlayerIndex) {
		if ((self.visibility.invisLevels == 0) || self.isDead()
				|| ((self.visibility.detections & (1 << toPlayerIndex)) != 0)) {
			return false;
		}
		final CPlayer toPlayer = simulation.getPlayer(toPlayerIndex);
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		if ((toPlayerIndex == self.playerIndex) || owner.hasAlliance(toPlayerIndex, CAllianceType.SHARED_VISION)
				|| owner.hasAlliance(toPlayerIndex, CAllianceType.SHARED_VISION_FORCED)
				|| simulation.isUnitVisionShared(self, toPlayer)) {
			return false;
		}
		return !toPlayer.getFogOfWar().isDetecting(simulation, simulation.getPathingGrid(), self.getX(), self.getY(),
				self.visibility.invisLevels);
	}

	// Every change of the radius runs evenly over this time, and changes made meanwhile add up.
	private static final int SIGHT_GLIDE_TICKS = CTimer.wholeSteps(3f);

	static float getCurrentSightRadius(final CUnit self, final CSimulation game) {
		float radius = getSightTarget(self, game);
		final List<CUnitVisibilityState.SightGlide> glides = self.visibility.sightGlides;
		if (glides != null) {
			final int tick = game.getGameTurnTick();
			for (int i = 0, n = glides.size(); i < n; i++) {
				final CUnitVisibilityState.SightGlide glide = glides.get(i);
				if (glide.endTick > tick) {
					radius -= (glide.change * (glide.endTick - tick)) / SIGHT_GLIDE_TICKS;
				}
			}
		}
		return radius;
	}

	/** Takes what was just added to the radius the unit is to have out of the radius it has now, to come in evenly. */
	static void glideSight(final CUnit self, final CSimulation game, final float change) {
		final int tick = game.getGameTurnTick();
		// Not on the first step, which only finds out whether the game starts by day or by night.
		if ((change == 0) || !self.visibility.sightGlidesOn || (tick <= 1)) {
			return;
		}
		if (self.visibility.sightGlides == null) {
			self.visibility.sightGlides = new ArrayList<>();
		}
		self.visibility.sightGlides.removeIf((glide) -> glide.endTick <= tick);
		self.visibility.sightGlides.add(new CUnitVisibilityState.SightGlide(change, tick + SIGHT_GLIDE_TICKS));
	}

	/** The radius the unit is to have, which it has once its changes have run. */
	static float getSightTarget(final CUnit self, final CSimulation game) {
		if (game.isDay() || (self.visibility.ultravisionSources > 0)) {
			return self.unitType.getSightRadiusDay() + self.visibility.sightBonus;
		}
		return self.unitType.getSightRadiusNight() + self.visibility.sightBonus;
	}

	/**
	 * How far past its acquisition range a capped unit still sees; the sight cells are 128 wide, so any value from 32
	 * to 53 gives the same cells for every unit type.
	 */
	private static final float SIGHT_CAP_SLACK = 32;

	/**
	 * A unit no human sees with, by its owner's vision or its own shared one, sees no farther than it acquires targets.
	 * Asked when the unit is made or changes its owner and when sharing changes; a new controller alone changes nothing.
	 */
	static void initSightCap(final CUnit self, final CSimulation game) {
		self.visibility.sightCapped = !game.isSeenWithByHuman(self);
	}

	/**
	 * What the unit's own player and those who share his vision see. Measured: towers, the Tree of Life and every other
	 * structure are capped as mobile units are.
	 */
	static float getOwnSightRadius(final CUnit self, final CSimulation game) {
		final float sightRadius = getCurrentSightRadius(self, game);
		final float acquisitionRange = self.unitType.getDefaultAcquisitionRange();
		if (self.visibility.sightCapped && (acquisitionRange >= 1)) {
			return Math.min(sightRadius, acquisitionRange + SIGHT_CAP_SLACK);
		}
		return sightRadius;
	}

	/** How far a unit that died still shows what is around it. */
	static float getDyingSightRadius(final CUnit self, final CSimulation game) {
		return Math.min(getOwnSightRadius(self, game), game.getGameplayConstants().getDyingRevealRadius());
	}

	static void updateFogOfWar(final CUnit self, final CSimulation game, final CPlayerFogOfWar fogOfWar) {
		if (!self.isDead() && !self.hidden) {
			final float sightRadius = getOwnSightRadius(self, game);
			if (sightRadius > 0) {
				final MovementType movementType = self.getMovementType();
				final boolean flying = movementType == MovementType.FLY;
				final float myX = self.getX();
				final float myY = self.getY();
				final int level = flying ? 0
						: game.getTerrainData().getViewerLevel(myX, myY, movementType == MovementType.FLOAT);
				CUnitVisionStamp stamp = self.visibility.visionStamp;
				if (stamp == null) {
					stamp = new CUnitVisionStamp();
					self.visibility.visionStamp = stamp;
				}
				scanSight(game.getSightHeights(), game.getPathingGrid(), fogOfWar, myX, myY,
						CPlayerFogOfWar.getSightCells(sightRadius), flying, level, self.visibility.detectorLevels,
						stamp, self.placement.pathingInstance);
			}
		}
	}

	/**
	 * Shows the cells the viewer sees. The stamp keeps them from one update to the next while the viewer's cell, sight
	 * and level and the heights in the way stay the same.
	 */
	static void scanSight(final CSightHeights heights, final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar,
			final float myX, final float myY, final int sightCells, final boolean flying, final int level,
			final List<Integer> detectorLevels, final CUnitVisionStamp stamp, final RemovablePathingMapInstance own) {
		final int myXi = pathingGrid.getFogOfWarIndexX(myX);
		final int myYi = pathingGrid.getFogOfWarIndexY(myY);
		fogOfWar.setDetecting(myXi, myYi, CFogState.VISIBLE, (byte) 0);
		stamp.look(heights, myXi, myYi, sightCells, level, flying, own);
		fogOfWar.showCells(stamp.getFirstCells(), stamp.getMasks(), stamp.getCount());
		if (!detectorLevels.isEmpty()) {
			fogOfWar.detectCells(stamp.getFirstCells(), stamp.getMasks(), stamp.getCount(), myXi, myYi,
					detectorLevels);
		}
	}

	/** @param visionOfOwner a bit for every player who sees the units of the unit's owner without asking the fog of war */
	static void updateSeenBy(final CUnit self, final CSimulation simulation, final int playerCount,
			final long visionOfOwner) {
		// A dead unit counts as visible everywhere; dying unseen under the black mask does not make it seen (1.29).
		if (self.isDead()) {
			return;
		}
		long unseen = ~self.visibility.seenByPlayers & (-1L >>> (64 - playerCount));
		if (unseen == 0) {
			return;
		}
		final int indexX = simulation.getPathingGrid().getFogOfWarIndexX(self.getX());
		final int indexY = simulation.getPathingGrid().getFogOfWarIndexY(self.getY());
		for (; unseen != 0; unseen &= unseen - 1) {
			final int i = Long.numberOfTrailingZeros(unseen);
			// The usual case first: nothing but the fog of war could show the unit, and it does not.
			if ((((visionOfOwner >>> i) & 1) == 0)
					&& !simulation.getPlayer(i).getFogOfWar().isVisible(simulation, indexX, indexY)
					&& !simulation.isUnitVisionShared(self, simulation.getPlayer(i))) {
				continue;
			}
			if (isVisible(self, simulation, i)) {
				self.visibility.seenByPlayers |= 1L << i;
			}
		}
	}

	static boolean isVisible(final CUnit self, final CSimulation simulation, final int toPlayerIndex) {
		final CPlayer toPlayer = simulation.getPlayer(toPlayerIndex);
		final CPlayer owner = simulation.getPlayer(self.playerIndex);
		if (self.isDead() || (((toPlayerIndex == self.playerIndex)
				|| owner.hasAlliance(toPlayerIndex, CAllianceType.SHARED_VISION)
				|| owner.hasAlliance(toPlayerIndex, CAllianceType.SHARED_VISION_FORCED))
				&& (getCurrentSightRadius(self, simulation) > 0))) {
			return true;
		}
		// Takes effect at once, not at the next fog update (measured).
		if (simulation.isUnitVisionShared(self, toPlayer)) {
			return true;
		}
		if ((self.visibility.invisLevels > 0) && ((self.visibility.detections & (1 << toPlayerIndex)) == 0)) {
			return toPlayer.getFogOfWar().isDetecting(simulation, simulation.getPathingGrid(), self.getX(), self.getY(),
					self.visibility.invisLevels);
		}
		// Measured on 1.29: the neutral players see every unit, behind trees or out of any sight range alike, so
		// creeps acquire and attack without line of sight.
		if (simulation.isNeutralPlayer(toPlayerIndex)) {
			return true;
		}
		return toPlayer.getFogOfWar().isVisible(simulation, simulation.getPathingGrid(), self.getX(), self.getY());
	}

}
