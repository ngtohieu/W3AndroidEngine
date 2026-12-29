package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import java.util.Arrays;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericAliasedAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CAbilityNeutralBuilding extends AbstractGenericAliasedAbility {
	private final class CUnitEnumFunctionImplementation implements CUnitEnumFunction {
		private final int maxMapPlayers;
		private final CSimulation game;
		private final CUnit unit;
		private boolean updated = false;
		private int pickedPlayers;

		private CUnitEnumFunctionImplementation(final int maxMapPlayers, final CSimulation game, final CUnit unit) {
			this.maxMapPlayers = maxMapPlayers;
			this.game = game;
			this.unit = unit;
		}

		@Override
		public boolean call(final CUnit enumUnit) {
			final int playerIndex = enumUnit.getPlayerIndex();
			if (playerIndex < this.maxMapPlayers) {
				final CUnit selected = CAbilityNeutralBuilding.this.selectedPlayerUnit[playerIndex];
				// Measured on 1.29: a unit that can carry items is picked before units that cannot (a hero beside a
				// building or a worker), whoever is nearer.
				if ((selected == null) || (!isKept(this.game, playerIndex) && canCarryItems(this.game, enumUnit))) {
					if (canSelectUnit(this.game, this.unit, enumUnit)) {
						if (selected != null) {
							unselectUnit(playerIndex);
						}
						selectUnit(this.game, enumUnit, playerIndex);
						this.updated = true;
						this.pickedPlayers |= 1 << playerIndex;
					}
				}
			}
			return false;
		}
	}

	// Measured (1.29, whose data has no NeutralBuildingPollPeriod): a shop finds its patrons 2 s after it is made.
	private static final float DEFAULT_POLL_PERIOD = 2.0f;

	private static final int INTERACTION_TYPE_ANY_UNIT_W_INVENTORY = 1;
	private static final int INTERACTION_TYPE_ANY_NON_BUILDING = 2;
	private static final int INTERACTION_TYPE_ANY = 4;
	private static final int INTERACTION_TYPE_ANY_ANE2 = 16;

	private float activationRadius;
	private int interactionType;
	private boolean showSelectUnitButton;
	private boolean showUnitIndicator;
	private final boolean onlySelectAllies;

	private int nextUpdateTick = 0;
	// Sized by the game's player count on first use: the ability is created without a game at hand.
	private CUnit[] selectedPlayerUnit = new CUnit[0];
	/** Whose the unit was when it was picked; null in a game saved before this was kept. */
	private int[] selectedPlayerUnitOwner;
	/** The players who picked their unit themselves, one bit each. */
	private int playersWhoPicked;
	private SimulationRenderComponent[] selectedPlayerUnitFx = new SimulationRenderComponent[0];
	private final Rectangle recycleRect = new Rectangle();

	public CAbilityNeutralBuilding(final int handleId, final War3ID code, final War3ID alias,
			final float activationRadius, final int interactionType, final boolean showSelectUnitButton,
			final boolean showUnitIndicator, final boolean onlySelectAllies) {
		super(handleId, code, alias);
		this.activationRadius = activationRadius;
		this.interactionType = interactionType;
		this.showSelectUnitButton = showSelectUnitButton;
		this.showUnitIndicator = showUnitIndicator;
		this.onlySelectAllies = onlySelectAllies;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		// Measured (1.29): a new shop first looks for patrons one poll period after it is made, so nothing can be
		// bought from it before then.
		this.nextUpdateTick = game.getGameTurnTick() + pollPeriodTicks(game);
	}

	private static int pollPeriodTicks(final CSimulation game) {
		final float period = game.getGameplayConstants().getNeutralBuildingPollPeriod();
		return Math.max(1, CTimer.ceilSteps(period > 0 ? period : DEFAULT_POLL_PERIOD));
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unselectAllUnits();
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		unselectAllUnits();
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		ensurePlayerSlots(game);
		final int gameTurnTick = game.getGameTurnTick();
		if (gameTurnTick >= this.nextUpdateTick) {
			boolean searchUnits = false;
			final int maxMapPlayers = game.getGameData().getMaxPlayers() - 4;
			for (int i = 0; i < maxMapPlayers; i++) {
				final CUnit selectedUnit = this.selectedPlayerUnit[i];
				if (!canSelectUnit(game, unit, selectedUnit)
						|| (selectedUnit.getPlayerIndex() != this.selectedPlayerUnitOwner[i])) {
					unselectUnit(i);
					searchUnits = true;
				}
				else if (!isKept(game, i)) {
					searchUnits = true;
				}
			}
			if (searchUnits) {
				final CUnitEnumFunctionImplementation perUnitCallback = new CUnitEnumFunctionImplementation(
						maxMapPlayers, game, unit);
				game.getWorldCollision().enumUnitsInRect(this.recycleRect.set(unit.getX() - this.activationRadius,
						unit.getY() - this.activationRadius, this.activationRadius * 2, this.activationRadius * 2),
						perUnitCallback);
				unit.notifyOrdersChanged();
				for (int i = 0; i < maxMapPlayers; i++) {
					if ((perUnitCallback.pickedPlayers & (1 << i)) != 0) {
						tellComputerPlayer(game, unit, i);
					}
				}
			}
			this.nextUpdateTick = gameTurnTick + pollPeriodTicks(game);
		}
	}

	private void tellComputerPlayer(final CSimulation game, final CUnit shop, final int playerIndex) {
		final JassAIEnvironment script = game.getPlayer(playerIndex).getAiScript();
		final CUnit buyer = getPatron(playerIndex);
		if ((script != null) && (buyer != null) && (buyer.getHeroData() != null) && !buyer.isIllusion()) {
			script.getController().heroAtShop(shop);
		}
	}

	private void ensurePlayerSlots(final CSimulation game) {
		final int maxPlayers = game.getGameData().getMaxPlayers();
		if (this.selectedPlayerUnit.length < maxPlayers) {
			this.selectedPlayerUnit = Arrays.copyOf(this.selectedPlayerUnit, maxPlayers);
			this.selectedPlayerUnitFx = Arrays.copyOf(this.selectedPlayerUnitFx, maxPlayers);
		}
		if (this.selectedPlayerUnitOwner == null) {
			this.selectedPlayerUnitOwner = new int[maxPlayers];
			for (int i = 0; i < maxPlayers; i++) {
				final CUnit selected = this.selectedPlayerUnit[i];
				this.selectedPlayerUnitOwner[i] = selected == null ? i : selected.getPlayerIndex();
			}
		}
	}

	private void unselectAllUnits() {
		for (int i = 0; i < this.selectedPlayerUnit.length; i++) {
			unselectUnit(i);
		}
	}

	private void unselectUnit(final int i) {
		if (i >= this.selectedPlayerUnit.length) {
			return;
		}
		this.playersWhoPicked &= ~(1 << i);
		if (this.selectedPlayerUnit[i] != null) {
			this.selectedPlayerUnit[i].notifyOrdersChanged();
			this.selectedPlayerUnit[i] = null;
		}
		if (this.selectedPlayerUnitFx[i] != null) {
			this.selectedPlayerUnitFx[i].remove();
			this.selectedPlayerUnitFx[i] = null;
		}
	}

	/** Whether the shop does not look for a better buyer: the player picked this one, or it is one of the best. */
	private boolean isKept(final CSimulation game, final int playerIndex) {
		final CUnit selected = this.selectedPlayerUnit[playerIndex];
		return ((this.playersWhoPicked & (1 << playerIndex)) != 0) || selected.isHero()
				|| canCarryItems(game, selected);
	}

	private boolean canSelectUnit(final CSimulation game, final CUnit shop, final CUnit unit) {
		if ((unit == null) || !shop.canReach(unit, this.activationRadius) || !isUsablePatron(unit)
				|| (this.onlySelectAllies && !unit.isUnitAlly(game.getPlayer(shop.getPlayerIndex())))) {
			return false;
		}
		switch (this.interactionType) {
		case INTERACTION_TYPE_ANY:
		case INTERACTION_TYPE_ANY_ANE2:
			return true;
		case INTERACTION_TYPE_ANY_NON_BUILDING:
			return !unit.isBuilding();
		case INTERACTION_TYPE_ANY_UNIT_W_INVENTORY:
			return canCarryItems(game, unit);
		}
		return false;
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		unselectAllUnits();
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
		// TODO Auto-generated method stub

	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (this.showSelectUnitButton && (orderId == OrderIds.neutralinteract)
				&& canSelectUnit(game, caster, targetUnit)) {
			unselectUnit(playerIndex);
			selectUnit(game, targetUnit, playerIndex);
			this.playersWhoPicked |= 1 << playerIndex;
		}
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (this.showSelectUnitButton && (orderId == OrderIds.neutralinteract)
				&& canSelectUnit(game, unit, target.visit(AbilityTargetVisitor.UNIT))) {
			receiver.targetOk(target);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public <T> T visit(final CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.useOk();
	}

	public float getActivationRadius() {
		return this.activationRadius;
	}

	public int getInteractionType() {
		return this.interactionType;
	}

	public boolean isShowSelectUnitButton() {
		return this.showSelectUnitButton;
	}

	public boolean isShowUnitIndicator() {
		return this.showUnitIndicator;
	}

	public void setActivationRadius(final float activationRadius) {
		this.activationRadius = activationRadius;
	}

	public void setInteractionType(final int interactionType) {
		this.interactionType = interactionType;
	}

	public void setShowSelectUnitButton(final boolean showSelectUnitButton) {
		this.showSelectUnitButton = showSelectUnitButton;
	}

	public void setShowUnitIndicator(final boolean showUnitIndicator) {
		this.showUnitIndicator = showUnitIndicator;
	}

	/**
	 * The unit the shop picked for the player; none while that unit is dead, hidden or removed, though the shop lets go
	 * of it only when it looks for patrons again.
	 */
	public CUnit getSelectedPlayerUnit(final int playerIndex) {
		if (playerIndex >= this.selectedPlayerUnit.length) {
			return null;
		}
		final CUnit selected = this.selectedPlayerUnit[playerIndex];
		return ((selected != null) && isUsablePatron(selected)) ? selected : null;
	}

	/**
	 * Measured on 1.29: a purchase goes to the unit the shop picked, and is refused once that unit is dead or hidden,
	 * until the shop looks for patrons again.
	 */
	public CUnit getPatron(final int playerIndex) {
		return getSelectedPlayerUnit(playerIndex);
	}

	private static boolean isUsablePatron(final CUnit unit) {
		return !unit.isDead() && !unit.isHidden() && !unit.isRemovedFromGame();
	}

	/**
	 * Measured on 1.29: a Footman has an inventory ability whose requirement is not met (UnitInventorySize reads 0), and
	 * a shop that wants a unit with an inventory does not pick it.
	 */
	public static boolean canCarryItems(final CSimulation game, final CUnit unit) {
		final CAbilityInventory inventory = unit.getInventoryData();
		return (inventory != null) && inventory.isRequirementsMet(game, unit) && (inventory.getItemCapacity() > 0);
	}

	/**
	 * Other players can only buy from a neutral building while one of their units is near it; the owner of a
	 * shop does not need one.
	 */
	public static boolean hasPatron(final CUnit shop, final int playerIndex) {
		if (playerIndex == shop.getPlayerIndex()) {
			return true;
		}
		final CAbilityNeutralBuilding neutralBuildingData = shop.getNeutralBuildingData();
		return (neutralBuildingData == null) || (neutralBuildingData.getPatron(playerIndex) != null);
	}

	private void selectUnit(final CSimulation game, final CUnit enumUnit, final int playerIndex) {
		ensurePlayerSlots(game);
		this.selectedPlayerUnit[playerIndex] = enumUnit;
		this.selectedPlayerUnitOwner[playerIndex] = enumUnit.getPlayerIndex();
		if (this.showUnitIndicator) {
			this.selectedPlayerUnitFx[playerIndex] = game.createPersistentSpellEffectOnUnit(enumUnit, getAlias(),
					CEffectType.TARGET, 0);
		}
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return false;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.CORE;
	}
}
