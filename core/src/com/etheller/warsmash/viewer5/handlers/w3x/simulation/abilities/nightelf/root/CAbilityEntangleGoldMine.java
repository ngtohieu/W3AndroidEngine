package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root;

import java.util.EnumSet;
import java.util.List;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CBuildingPlaceSearch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitProduction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitScriptPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.root.CBehaviorUproot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbilityDisableWhileUnderConstructionVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CAbilityEntangleGoldMine extends CAbilityTargetSpellBase {
	private War3ID resultingTypeId;

	private RemovableTriggerEvent mineDeathEvent;
	private final Trigger mineDeathTrigger = new Trigger();
	private CUnit entangledMine;
	private SimulationRenderComponent unitRootsRenderComponent;
	private boolean instant;

	public CAbilityEntangleGoldMine(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public boolean isCastingTimeBeforeCast() {
		return false;
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		if (this.entangledMine != null) {
			unentangle(game);
		}
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.entangle;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		final String resultingType = worldEditorAbility.getFieldAsString(AbilityFields.UNIT_ID + level, 0);
		this.resultingTypeId = resultingType.length() == 4 ? War3ID.fromString(resultingType) : War3ID.NONE;

		setCastingPrimaryTag(PrimaryTag.STAND);
		setCastingSecondaryTags(SequenceUtils.EMPTY);

		final EnumSet<CTargetType> targetsAllowed = getTargetsAllowed();
		// this ability ignores vulnerabilities, and will target invulnerable mines
		targetsAllowed.add(CTargetType.INVULNERABLE);
		targetsAllowed.add(CTargetType.VULNERABLE);
		setTargetsAllowed(targetsAllowed);
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (orderId == OrderIds.entangleinstant) {
			orderId = getBaseOrderId();
		}
		super.checkCanTarget(game, unit, playerIndex, orderId, autoOrder, target, receiver);
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit unitTarget = target.visit(AbilityTargetVisitor.UNIT);
		if (unitTarget != null) {
			final CAbilityGoldMinable goldMineData = unitTarget.getGoldMineData();
			// The mine under an Entangled or Haunted Gold Mine is hidden while it is taken.
			if ((goldMineData == null) || !goldMineData.isBaseMine() || unitTarget.isHidden()) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_GOLD_MINE);
			}
			else if (unitTarget.isDead()) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
			}
			else {
				// Neither range nor the allowed targets refuse the order; from too far away the tree walks.
				receiver.targetOk(target);
			}
		}
		else {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
		}
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if ((this.entangledMine != null) || isTearingItselfOut(unit)) {
			receiver.disabled();
		}
		else {
			super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
		}
	}

	/** Measured on 1.29: the order is refused while the tree tears itself out. */
	private static boolean isTearingItselfOut(final CUnit unit) {
		final CAbilityRoot root = unit.getFirstAbilityOfType(CAbilityRoot.class);
		return (root != null) && root.isToggleOn() && (unit.getCurrentBehavior() instanceof CBehaviorUproot);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		final boolean reached = caster.canReach(target, getCastRange());
		final CAbilityRoot root = caster.getFirstAbilityOfType(CAbilityRoot.class);
		final boolean uproots = uprootsFor(caster, target);
		if (caster.isMovementDisabled() && !reached && !uproots) {
			return caster.pollNextOrderBehavior(game);
		}
		// Measured on 1.29: a tree that walks takes root by the mine first, too.
		if (uproots || ((root != null) && !root.isToggleOn())) {
			return beginRootByMine(game, caster, root, orderId, target);
		}
		this.instant = orderId == OrderIds.entangleinstant;
		if (reached && !caster.isPaused()) {
			return takeReachedMine(game, caster, target);
		}
		return super.begin(game, caster, playerIndex, orderId, autoOrder, target);
	}

	/** The tree goes to a place it reaches the mine from, takes root there and takes the mine. */
	CBehavior beginRootByMine(final CSimulation game, final CUnit tree, final CAbilityRoot root, final int orderId,
			final CWidget target) {
		this.instant = orderId == OrderIds.entangleinstant;
		final CUnit mine = target.visit(AbilityTargetVisitor.UNIT);
		final AbilityPointTarget place = CBuildingPlaceSearch.findRootPlace(game, tree, mine, getCastRange());
		if (place == null) {
			game.getCommandErrorListener().showInterfaceError(tree.getPlayerIndex(),
					CommandStringErrorKeys.UNABLE_TO_BUILD_THERE);
			return tree.pollNextOrderBehavior(game);
		}
		return root.beginRootByMine(game, place, mine, this);
	}

	/** Whether an order for the mine makes the tree leave the place it is rooted at. */
	public boolean uprootsFor(final CUnit caster, final CWidget mine) {
		final CAbilityRoot root = caster.getFirstAbilityOfType(CAbilityRoot.class);
		return (root != null) && root.canUproot(caster) && !caster.canReach(mine, getCastRange());
	}

	/** The end of an order for a mine that was out of reach: the tree has walked up to it and taken root. */
	public CBehavior takeMineAfterRooting(final CSimulation game, final CUnit caster, final CUnit mine) {
		if (caster.getAbilities().contains(this) && !isDisabled() && isFreeMine(mine)
				&& caster.canReach(mine, getCastRange())) {
			return takeReachedMine(game, caster, mine);
		}
		return caster.pollNextOrderBehavior(game);
	}

	public boolean isFreeMine(final CUnit mine) {
		final CAbilityGoldMinable goldMineData = mine.getGoldMineData();
		return (goldMineData != null) && goldMineData.isBaseMine() && !mine.isRemovedFromGame() && isMineFree(mine);
	}

	/**
	 * Measured on 1.29: a tree that reaches the mine takes it inside the order call, with no cast point or backswing;
	 * right after the order the mine is hidden and the tree has no order.
	 */
	private CBehavior takeReachedMine(final CSimulation game, final CUnit caster, final CWidget target) {
		final CBehavior behaviorBefore = caster.getCurrentBehavior();
		final COrder castOrder = caster.getCurrentOrder();
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this, target);
		final boolean endedInChannelEvent = !isStillOrdered(caster, behaviorBefore, castOrder);
		if (canStillTake(caster, target, behaviorBefore, castOrder)) {
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this, target);
		}
		boolean taken = false;
		if (canStillTake(caster, target, behaviorBefore, castOrder)) {
			final int cost = CReleaseCheats.manaCost(game, caster, getManaCost());
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this, target);
			// As for the other spells: a tree that a script stopped or ordered anew in the effect event pays, but the
			// effect does not happen.
			caster.setMana(Math.max(0, caster.getMana() - cost));
			taken = (caster.isDead() || isStillOrdered(caster, behaviorBefore, castOrder)) && isMineFree(target);
			if (taken) {
				doEffect(game, caster, target);
			}
			if (!caster.isRemovedFromGame()) {
				caster.beginCooldown(game, getCooldownKey(), getCooldown());
			}
			if (taken) {
				game.unitSoundEffectEvent(caster, getAlias());
			}
		}
		if (taken && (caster.getCurrentBehavior() == behaviorBefore)) {
			caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this, target);
		}
		caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this, target);
		if (endedInChannelEvent) {
			CUnitScriptPlacement.finishCastStoppedInChannelEvent(caster, game, this);
		}
		if (caster.getCurrentBehavior() != behaviorBefore) {
			return caster.getCurrentBehavior();
		}
		return caster.pollNextOrderBehavior(game);
	}

	/**
	 * Whether nothing a script did in the events before the effect ended this cast: an order to the tree, its death, or
	 * the end or taking of the mine (also by this tree, ordered once more).
	 */
	private boolean canStillTake(final CUnit caster, final CWidget target, final CBehavior behaviorBefore,
			final COrder castOrder) {
		return isStillOrdered(caster, behaviorBefore, castOrder) && !caster.isDead() && isMineFree(target);
	}

	/** A tree casts while it stands idle, so a stop shows only in its order, not in what it does. */
	private static boolean isStillOrdered(final CUnit caster, final CBehavior behaviorBefore, final COrder castOrder) {
		return (caster.getCurrentBehavior() == behaviorBefore) && (caster.getCurrentOrder() == castOrder);
	}

	private boolean isMineFree(final CWidget target) {
		final CUnit mine = target.visit(AbilityTargetVisitor.UNIT);
		return (mine != null) && !mine.isDead() && !mine.isHidden() && (this.entangledMine == null);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
		final CUnit unitTarget = target.visit(AbilityTargetVisitor.UNIT);
		if (unitTarget != null) {
			final CAbilityGoldMinable goldMineData = unitTarget.getGoldMineData();
			if ((goldMineData != null) && goldMineData.isBaseMine()) {
				goldMineData.letMinersOut(simulation);
				unitTarget.setHidden(true);
				unitTarget.setPaused(true, simulation);
				// == stuff copied from build behavior ==
				this.entangledMine = simulation.createUnit(this.resultingTypeId, unit.getPlayerIndex(),
						unitTarget.getX(), unitTarget.getY(), simulation.getGameplayConstants().getBuildingAngle());
				// Before the start event, whose scripts may end it: the mine under it then comes back.
				this.entangledMine.getOverlayedGoldMineData().setParentMine(unitTarget, goldMineData);

				if (!this.instant) {
					this.entangledMine.setConstructing(true);
					this.entangledMine.add(simulation,
							new CAbilityBuildInProgress(simulation.getHandleIdAllocator().createId()));
					for (final CAbility ability : this.entangledMine.getAbilities()) {
						ability.visit(AbilityDisableWhileUnderConstructionVisitor.INSTANCE);
					}
					unit.checkDisabledAbilities(simulation, true);
				}
				if (this.instant) {
					// It is finished already: nothing would ever take it out of what is in progress.
					simulation.getPlayer(unit.getPlayerIndex()).addTechtreeUnlocked(simulation, this.resultingTypeId);
				}
				else {
					simulation.getPlayer(unit.getPlayerIndex()).addTechtreeInProgress(simulation, this.resultingTypeId);
				}
				simulation.unitConstructedEvent(unit, this.entangledMine);
				if (this.entangledMine == null) {
					// a script of the event took the ability away
					return false;
				}
				if (!this.instant) {
					CUnitProduction.setStartingLife(this.entangledMine, simulation);
				}
				// == end stuff copied from build behavior (this was noted in case it refactors
				// to a common subroutine later) ==

				this.unitRootsRenderComponent = simulation.createPersistentSpellEffectOnUnit(unit, getAlias(),
						CEffectType.CASTER, 0);

				setIconShowing(false);
				setPermanent(true);
				// TODO maybe don't literally use a Trigger type (?) or else use it for
				// everything to be consistent:
				if (this.mineDeathEvent != null) {
					this.mineDeathEvent.remove();
				}
				this.mineDeathTrigger.reset();
				this.mineDeathEvent = this.entangledMine.addDeathEvent(simulation.getGlobalScope(),
						this.mineDeathTrigger);
				this.mineDeathTrigger.addAction(new JassFunction() {
					@Override
					public JassValue call(final List<JassValue> arguments, final GlobalScope globalScope,
							final TriggerExecutionScope triggerScope) {
						unentangle(simulation);
						return null;
					}
				});
				countFood(simulation, this.entangledMine);
			}

		}
		return false;
	}

	/** Each of the two runs events of the player, whose scripts may end the mine or give it away. */
	private void countFood(final CSimulation game, final CUnit mine) {
		if (this.instant && !mine.isDead() && !mine.isRemovalPending()) {
			game.getPlayer(mine.getPlayerIndex()).setUnitFoodMade(mine, mine.getUnitType().getFoodMade());
		}
		if (!mine.isDead() && !mine.isRemovalPending()) {
			game.getPlayer(mine.getPlayerIndex()).setUnitFoodUsed(mine, mine.getUnitType().getFoodUsed());
		}
	}

	/** A removed unit does not die, so the tree is not told that its mine is gone. */
	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if ((this.entangledMine != null) && this.entangledMine.isRemovedFromGame()) {
			unentangle(game);
		}
	}

	public void unentangle(final CSimulation game) {
		if (this.entangledMine != null) {
			if (!this.entangledMine.isRemovedFromGame()) {
				this.entangledMine.kill(game);
			}
			this.entangledMine = null;
		}
		if (this.unitRootsRenderComponent != null) {
			this.unitRootsRenderComponent.remove();
		}
		setIconShowing(true);
		setPermanent(false);
		if (this.mineDeathEvent != null) {
			this.mineDeathEvent.remove();
			this.mineDeathEvent = null;
		}
	}

	@Override
	public void onSetUnitType(final CSimulation game, final CUnit cUnit) {
		super.onSetUnitType(game, cUnit);
		if (this.entangledMine != null) {
			// NOTE: this is getting used here as a quick solution to a problem that is
			// better solved later by making setters (setIconShowing, etc, whatever)
			// use some type of increasing/decreasing count
			setIconShowing(false);
		}
	}

}
