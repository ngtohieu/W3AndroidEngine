package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.commandbuttons;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.OrderButtonUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.TooltipText;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSpellBook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton.JassOrderButtonType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNagaBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNeutralBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.combat.CAbilityColdArrows;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericNoIconAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityAwakenHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass.CAbilityJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDropCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

public class CommandCardPopulatingAbilityVisitor implements CAbilityVisitor<Void> {
	private static final int COMMAND_CARD_WIDTH = 4;

	private static final boolean ENABLE_PLACEHOLDERS = false;
	public static final CommandCardPopulatingAbilityVisitor INSTANCE = new CommandCardPopulatingAbilityVisitor();
	private CSimulation game;
	private CUnit unit;

	private CommandButtonListener commandButtonListener;
	private AbilityDataUI abilityDataUI;
	private int menuBaseOrderId;
	private boolean multiSelect;
	private int localPlayerIndex;
	private boolean hasStop;
	private final CommandCardActivationReceiverPreviewCallback previewCallback = new CommandCardActivationReceiverPreviewCallback();
	private GameUI gameUI;
	private boolean hasCancel;
	private Set<String> buffVisibleGroups;

	public void setMenuBaseOrderId(final int menuBaseOrderId) {
		this.menuBaseOrderId = menuBaseOrderId;
	}

	public void release() {
		this.game = null;
		this.gameUI = null;
		this.unit = null;
		this.commandButtonListener = null;
		this.abilityDataUI = null;
		this.buffVisibleGroups = null;
		this.previewCallback.setup(null, null, null);
	}

	public CommandCardPopulatingAbilityVisitor reset(final CSimulation game, final GameUI gameUI, final CUnit unit,
			final CommandButtonListener commandButtonListener, final AbilityDataUI abilityDataUI,
			final int menuBaseOrderId, final boolean multiSelect, final int localPlayerIndex) {
		this.game = game;
		this.gameUI = gameUI;
		this.unit = unit;
		this.commandButtonListener = commandButtonListener;
		this.abilityDataUI = abilityDataUI;
		this.menuBaseOrderId = menuBaseOrderId;
		this.multiSelect = multiSelect;
		this.localPlayerIndex = localPlayerIndex;
		this.hasStop = false;
		this.hasCancel = false;
		this.buffVisibleGroups = new HashSet<>();
		this.previewCallback.setup(this.game.getUnitData(), this.game.getUpgradeData(), this.gameUI.getTemplates());
		return this;
	}

	@Override
	public Void accept(final AbilityBuilderActiveAbility ability) {
		if ((this.menuBaseOrderId == 0 || this.menuBaseOrderId == ability.getIconVisibleMenuId())
				&& ability.isIconShowing()) {
			final AbilityUI ui = this.abilityDataUI.getUI(ability.getAlias());
			if (ui == null) {
				// An ability the object data has no interface row for (a map's own hidden helper) has no button.
				return null;
			}
			final boolean autoCastOn = ability.isAutoCastOn();
			if (ability.isSeparateOnAndOff()) {
				final War3ID onTt = ability.getOnTooltipOverride();
				if ((onTt == null) || (onTt == ability.getAlias())) {
					addCommandButton(ability, ui.getOnIconUI(ability.getLevel() - 1), ability.getHandleId(),
							ability.getBaseOrderId(),
							autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn,
							ability.isMenuAbility(), ability.getUIGoldCost(), ability.getUILumberCost(),
							ability.getUIFoodCost(), ability.getUIManaCost(), ability.getUsesRemaining());
				} else {
					addCommandButton(ability, ui.getOnIconUI(ability.getLevel() - 1),
							resolveUnknownIcon(onTt, false, ability.getLevel() - 1), ability.getHandleId(),
							ability.getBaseOrderId(),
							autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn,
							ability.isMenuAbility(), ability.getUIGoldCost(), ability.getUILumberCost(),
							ability.getUIFoodCost(), ability.getUIManaCost(), ability.getUsesRemaining());
				}

				final War3ID offTt = ability.getOffTooltipOverride();
				if ((offTt == null) || (offTt == ability.getAlias())) {
					addCommandButton(ability, ui.getOffIconUI(ability.getLevel() - 1), ability.getHandleId(),
							ability.getOffOrderId(),
							autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn,
							ability.isMenuAbility(), ability.getUIGoldCost(), ability.getUILumberCost(),
							ability.getUIFoodCost(), ability.getUIManaCost(), -1);
				} else {
					addCommandButton(ability, ui.getOffIconUI(ability.getLevel() - 1),
							resolveUnknownIcon(offTt, true, ability.getLevel() - 1), ability.getHandleId(),
							ability.getOffOrderId(),
							autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn,
							ability.isMenuAbility(), ability.getUIGoldCost(), ability.getUILumberCost(),
							ability.getUIFoodCost(), ability.getUIManaCost(), -1);
				}
			} else {
				final boolean active = ability.isToggleOn();
				War3ID tt = null;
				if (active) {
					tt = ability.getOnTooltipOverride();
				} else {
					tt = ability.getOffTooltipOverride();
				}
				if ((tt == null) || (tt == ability.getAlias())) {
					addCommandButton(ability,
							active ? ui.getOffIconUI(ability.getLevel() - 1) : ui.getOnIconUI(ability.getLevel() - 1),
							ability.getHandleId(), active ? ability.getOffOrderId() : ability.getUICastOrderId(),
							autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn,
							ability.isMenuAbility(), ability.getUIGoldCost(), ability.getUILumberCost(),
							ability.getUIFoodCost(), ability.getUIManaCost(), active ? -1 : ability.getUsesRemaining());
				} else {
					addCommandButton(ability,
							active ? ui.getOffIconUI(ability.getLevel() - 1) : ui.getOnIconUI(ability.getLevel() - 1),
							resolveUnknownIcon(tt, active, ability.getLevel() - 1), ability.getHandleId(),
							active ? ability.getOffOrderId() : ability.getUICastOrderId(),
							autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn,
							ability.isMenuAbility(), ability.getUIGoldCost(), ability.getUILumberCost(),
							ability.getUIFoodCost(), ability.getUIManaCost(), active ? -1 : ability.getUsesRemaining());
				}
			}
		}
		return null;
	}

	private IconUI resolveUnknownIcon(final War3ID id, final boolean active, final int index) {
		final AbilityUI aui = this.abilityDataUI.getUI(id);
		IconUI icon = null;
		if (aui == null) {
			icon = this.abilityDataUI.getUnitUI(id);
			if (icon == null) {
				icon = this.abilityDataUI.getUpgradeUI(id, index);
			}
			if (icon == null) {
				final ItemUI item = this.abilityDataUI.getItemUI(id);
				if (item != null) {
					icon = item.getIconUI();
				}
			}
			if (icon == null) {
				final BuffUI buff = this.abilityDataUI.getBuffUI(id);
				if (buff != null) {
					icon = buff.getOnIconUI();
				}
			}
		} else {
			if (active) {
				icon = aui.getOffIconUI(index);
			} else {
				icon = aui.getOnIconUI(index);
			}
		}
		return icon;
	}

	@Override
	public Void accept(final CAbilityAttack ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			boolean attackGroundEnabled = false;
			boolean showUI = false;
			for (final CUnitAttack attack : this.unit.getCurrentAttacks()) {
				if (attack.getWeaponType().isAttackGroundSupported()) {
					attackGroundEnabled = true;
				}
				if (attack.isShowUI()) {
					showUI = true;
				}
			}
			if (showUI) {
				addCommandButton(ability, this.abilityDataUI.getAttackUI(), ability.getHandleId(), OrderIds.attack, 0,
						false, false);
				if (attackGroundEnabled) {
					addCommandButton(ability, this.abilityDataUI.getAttackGroundUI(), ability.getHandleId(),
							OrderIds.attackground, 0, false, false);
				}
				if (!this.hasStop) {
					this.hasStop = true;
					addCommandButton(ability, this.abilityDataUI.getStopUI(), 0, OrderIds.stop, 0, false, false);
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityMove ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			addCommandButton(ability, this.abilityDataUI.getMoveUI(), ability.getHandleId(), OrderIds.move, 0, false,
					false);
			addCommandButton(ability, this.abilityDataUI.getHoldPosUI(), 0, OrderIds.holdposition, 0, false, false);
			addCommandButton(ability, this.abilityDataUI.getPatrolUI(), ability.getHandleId(), OrderIds.patrol, 0,
					false, false);
			if (!this.hasStop) {
				this.hasStop = true;
				addCommandButton(ability, this.abilityDataUI.getStopUI(), 0, OrderIds.stop, 0, false, false);
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityGenericDoNothing ability) {
		if (ENABLE_PLACEHOLDERS) {
			if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
				final AbilityUI abilityUI = this.abilityDataUI.getUI(ability.getAlias());
				if (abilityUI != null) {
					addCommandButton(ability, abilityUI.getOnIconUI(ability.getLevel() - 1), ability.getHandleId(), 0,
							0, false, false);
				} else {
					addCommandButton(ability, this.abilityDataUI.getStopUI(), ability.getHandleId(), 0, 0, false,
							false);
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final GenericSingleIconActiveAbility ability) {
		if (ability instanceof CAbilityItemSpellBook) {
			// Measured: the book has no button on the command card; its menu opens from the inventory slot.
			return null;
		}
		if ((ability instanceof CAbilityDropCorpses) && !CAbilityDropCorpses.hasCorpses(this.unit)) {
			return null;
		}
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			final AbilityUI ui = this.abilityDataUI.getUI(ability.getAlias());
			if (ui == null) {
				// An ability the object data has no interface row for (a map's own hidden helper) has no button.
				return null;
			}
			final boolean autoCastOn = ability.isAutoCastOn();
			addCommandButton(ability,
					ability.isToggleOn() ? ui.getOffIconUI(ability.getLevel() - 1)
							: ui.getOnIconUI(ability.getLevel() - 1),
					ability.getHandleId(), ability.getBaseOrderId(),
					autoCastOn ? ability.getAutoCastOffOrderId() : ability.getAutoCastOnOrderId(), autoCastOn, false,
					ability.getUIGoldCost(), ability.getUILumberCost(), ability.getUIFoodCost(),
					ability.getUIManaCost(), ability.getUsesRemaining());
		}
		return null;
	}

	@Override
	public Void accept(final GenericSingleIconPassiveAbility ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			final AbilityUI abilityUI = this.abilityDataUI.getUI(ability.getAlias());
			// A passive whose data names no place on the card (Item Life Regeneration, a map's helper aura) has no button.
			if ((abilityUI != null) && abilityUI.hasButtonPosition()) {
				addCommandButton(ability, abilityUI.getOnIconUI(ability.getLevel() - 1), ability.getHandleId(), 0, 0,
						false, false);
			}
		}
		return null;
	}

	@Override
	public Void accept(final CBuff ability) {
		final BuffUI buffUI = this.abilityDataUI.getBuffUI(ability.getAlias());
		if (buffUI != null) {
			addBuffIcon(ability, buffUI.getOnIconUI());
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityRoot ability) {
		return accept((GenericSingleIconActiveAbility) ability);
	}

	@Override
	public Void accept(final GenericNoIconAbility ability) {
		return null;
	}

	@Override
	public Void accept(final CAbilityReturnResources ability) {
		return null;
	}

	@Override
	public Void accept(final CAbilityNeutralBuilding ability) {
		if (this.menuBaseOrderId == 0) {
			if (ability.isShowSelectUnitButton()) {
				addCommandButton(ability, this.abilityDataUI.getNeutralInteractUI(), ability.getHandleId(),
						OrderIds.neutralinteract, 0, false, false);
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityRally ability) {
		if (this.menuBaseOrderId == 0) {
			addCommandButton(ability, this.abilityDataUI.getRallyUI(), ability.getHandleId(), ability.getBaseOrderId(),
					0, false, false);
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityColdArrows ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			final boolean autoCastActive = ability.isAutoCastActive();
			int autoCastId;
			if (autoCastActive) {
				autoCastId = OrderIds.coldarrows;
			} else {
				autoCastId = OrderIds.uncoldarrows;
			}
			final AbilityUI autoCastUI = this.abilityDataUI.getUI(ability.getAlias());
			if (autoCastUI == null) {
				return null;
			}
			final IconUI onIconUI = autoCastUI.getOnIconUI(ability.getLevel() - 1);
			addCommandButton(ability, onIconUI, ability.getHandleId(), OrderIds.coldarrowstarg, autoCastId,
					autoCastActive, false);
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityJass ability) {
		if (ability.isIconShowing()) {
			for (final COrderButton order : ability.getOrderButtons()) {
				if ((this.menuBaseOrderId == order.getContainerMenuOrderId()) && !order.isHidden()) {
					final OrderButtonUI renderPeer = this.abilityDataUI.getRenderPeer(order);
					if (renderPeer == null) {
						continue;
					}
					addCommandButton(ability, renderPeer.getIcon(), renderPeer.getIconDisabled(), renderPeer.getTip(),
							renderPeer.getUberTip(), renderPeer.getButtonPositionX(), renderPeer.getButtonPositionY(),
							ability.getHandleId(), order.getOrderId(),
							order.isAutoCastActive() ? order.getAutoCastOrderId() : order.getAutoCastUnOrderId(),
							order.isAutoCastActive(), order.getType() == JassOrderButtonType.MENU, order.getGoldCost(),
							order.getLumberCost(), order.getFoodCost(), order.getManaCost(), order.getCharges(),
							renderPeer.getHotkey());
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityOrcBuild ability) {
		handleBuildMenu(ability, this.abilityDataUI.getBuildOrcUI());
		return null;
	}

	@Override
	public Void accept(final CAbilityHumanBuild ability) {
		handleBuildMenu(ability, this.abilityDataUI.getBuildHumanUI());
		return null;
	}

	@Override
	public Void accept(final CAbilityNightElfBuild ability) {
		handleBuildMenu(ability, this.abilityDataUI.getBuildNightElfUI());
		return null;
	}

	@Override
	public Void accept(final CAbilityUndeadBuild ability) {
		handleBuildMenu(ability, this.abilityDataUI.getBuildUndeadUI());
		return null;
	}

	@Override
	public Void accept(final CAbilityNagaBuild ability) {
		handleBuildMenu(ability, this.abilityDataUI.getBuildNagaUI());
		return null;
	}

	@Override
	public Void accept(final CAbilityNeutralBuild ability) {
		handleBuildMenu(ability, this.abilityDataUI.getBuildNeutralUI());
		return null;
	}

	private void handleBuildMenu(final AbstractCAbilityBuild ability, final IconUI buildUI) {
		if ((this.menuBaseOrderId == ability.getBaseOrderId()) && ability.isIconShowing()) {
			for (final War3ID unitType : ability.getStructuresBuilt()) {
				final IconUI unitUI = this.abilityDataUI.getUnitUI(unitType);
				if (unitUI != null) {
					final CUnitType simulationUnitType = this.game.getUnitData().getUnitType(unitType);
					addCommandButton(ability, unitUI, ability.getHandleId(), unitType.getValue(), 0, false, false,
							simulationUnitType.getGoldCost(), simulationUnitType.getLumberCost(),
							simulationUnitType.getFoodUsed(), 0, -1);
				}
			}
		} else if (this.menuBaseOrderId == 0) {
			if (ability.isIconShowing()) {
				addCommandButton(ability, buildUI, ability.getHandleId(), ability.getBaseOrderId(), 0, false, true);
			}
		}
	}

	private void addBuffIcon(final CBuff buff, final IconUI iconUI) {
		if (!this.multiSelect) {
			if (buff.isTimedLifeBar()) {
				if (this.unit.getPlayerIndex() == this.localPlayerIndex) {
					this.commandButtonListener.timedLifeBar(buff.getLevel(), iconUI.getToolTip(),
							buff.getDurationRemaining(this.game, this.unit), buff.getDurationMax());
					if (this.unit.isIllusion() && (iconUI != null)) {
						this.commandButtonListener.buff(iconUI.getIcon(), buff.getLevel(), iconUI.getToolTip(),
								iconUI.getUberTip(), buff.isPositive(), buff.isLeveled());
					}
				}
			} else {
				if (buff.isIconShowing()) {
					String group = buff.getVisibilityGroup();
					if (group != null && this.buffVisibleGroups.contains(group)) {
						return;
					}
					// A buff whose data names no icon has none in the status row.
					if ((iconUI != null) && !iconUI.getIconPath().isEmpty()) {
						this.commandButtonListener.buff(iconUI.getIcon(), buff.getLevel(), iconUI.getToolTip(),
								iconUI.getUberTip(), buff.isPositive(), buff.isLeveled());
					}
					this.buffVisibleGroups.add(group);
				}
			}
		}
	}

	private void addCommandButton(final CAbility ability, final IconUI iconUI, final int handleId, final int orderId,
			final int autoCastOrderId, final boolean autoCastActive, final boolean menuButton) {
		if (iconUI == null) {
			return;
		}
		addCommandButton(ability, iconUI, handleId, orderId, autoCastOrderId, autoCastActive, menuButton, 0, 0, 0, 0,
				-1);
	}

	private void addCommandButton(final CAbility ability, final IconUI iconUI, final int handleId, final int orderId,
			final int autoCastOrderId, final boolean autoCastActive, final boolean menuButton, final int goldCost,
			final int lumberCost, final int foodCost, final int manaCost, final int numberOverlay) {
		if (iconUI == null) {
			// An ability without an interface row in the object data has no button.
			return;
		}
		addCommandButton(ability, iconUI, iconUI.getToolTip(), iconUI.getButtonPositionX(), iconUI.getButtonPositionY(),
				handleId, orderId, autoCastOrderId, autoCastActive, menuButton, goldCost, lumberCost, foodCost,
				manaCost, numberOverlay);
	}

	private void addCommandButton(final CAbility ability, final IconUI iconUI, final IconUI tooltipOverride,
			final int handleId, final int orderId, final int autoCastOrderId, final boolean autoCastActive,
			final boolean menuButton, final int goldCost, final int lumberCost, final int foodCost, final int manaCost,
			final int numberOverlay) {
		if ((iconUI == null) || (tooltipOverride == null)) {
			return;
		}
		addCommandButton(ability, iconUI.getIcon(), iconUI.getIconDisabled(), tooltipOverride.getToolTip(),
				tooltipOverride.getUberTip(), iconUI.getButtonPositionX(), iconUI.getButtonPositionY(), handleId,
				orderId, autoCastOrderId, autoCastActive, menuButton, goldCost, lumberCost, foodCost, manaCost,
				numberOverlay, iconUI.getHotkey());
	}

	private void addCommandButton(final CAbility ability, final IconUI iconUI, final String toolTip,
			final int buttonPosX, final int buttonPosY, final int handleId, final int orderId,
			final int autoCastOrderId, final boolean autoCastActive, final boolean menuButton, final int goldCost,
			final int lumberCost, final int foodCost, final int manaCost, final int numberOverlay) {
		if (iconUI == null) {
			return;
		}
		addCommandButton(ability, iconUI.getIcon(), iconUI.getIconDisabled(), toolTip, iconUI.getUberTip(), buttonPosX,
				buttonPosY, handleId, orderId, autoCastOrderId, autoCastActive, menuButton, goldCost, lumberCost,
				foodCost, manaCost, numberOverlay, iconUI.getHotkey());
	}

	private void addCommandButton(final CAbility ability, final Texture icon, final Texture iconDisabled,
			final String toolTip, String uberTip, final int buttonPosX, final int buttonPosY, final int handleId,
			final int orderId, final int autoCastOrderId, final boolean autoCastActive, final boolean menuButton,
			int goldCost, int lumberCost, int foodCost, int manaCost, final int numberOverlay, final char hotkey) {
		if ((ability instanceof AbstractCAbility)
				&& ((AbstractCAbility) ability).isDisabled(CAbilityDisableType.PLAYER)) {
			// An ability the player's script made unavailable has no button and leaves its place to the others: maps
			// keep many spells in one slot and enable only the one to show (DotA's Invoker).
			return;
		}
		boolean requiresPatron = false;
		if (this.unit.getPlayerIndex() != this.localPlayerIndex) {
			boolean controlShared = this.game.getPlayer(this.unit.getPlayerIndex()).hasAlliance(this.localPlayerIndex,
					CAllianceType.SHARED_CONTROL);
			if (!controlShared) {
				final CAbilityNeutralBuilding neutralBuildingData = this.unit.getNeutralBuildingData();
				if (neutralBuildingData != null) {
					final CUnit selectedPlayerUnit = neutralBuildingData.getSelectedPlayerUnit(this.localPlayerIndex);
					if (selectedPlayerUnit != null) {
						controlShared = true;
					} else {
						requiresPatron = true;
					}
				}
			}
			if (!controlShared && !requiresPatron) {
				return;
			}
		}
		ability.checkCanUse(this.game, this.unit, this.localPlayerIndex, orderId, false, this.previewCallback.reset());
		if ((ability instanceof CAbilityShadowmeld) && !((CAbilityShadowmeld) ability).isDark(this.game)) {
			this.previewCallback.disabled();
		}
		if (!this.previewCallback.isOmitIconEntirely()) {
			if (requiresPatron) {
				this.previewCallback
						.missingRequirement(this.gameUI.getTemplates().getDecoratedString("REQUIRESNEARPATRON"));
			}
			final boolean active = (this.unit.getCurrentBehavior() != null)
					&& (orderId == this.unit.getCurrentBehavior().getHighlightOrderId());
			final boolean disabled = ((ability != null) && ability.isDisabled()) || this.previewCallback.isDisabled();
			// Measured on 1.29 (Web, Abolish Magic): no frame of the autocast while the research is missing.
			final int autoCastShown = (ability instanceof AbstractCAbility)
					&& ((AbstractCAbility) ability).isDisabled(CAbilityDisableType.REQUIREMENTS) ? 0 : autoCastOrderId;
			final boolean clickDisabled = ((ability != null) && ability.isClickDisabled())
					|| this.previewCallback.isDisabled();
			final float cooldownRemaining = this.previewCallback.getCooldownRemaining();
			final float cooldownMax = this.previewCallback.getCooldownMax();
			if (disabled || this.previewCallback.isOutOfStock()) {
				// dont show these on disabled
				goldCost = 0;
				lumberCost = 0;
				foodCost = 0;
				manaCost = 0;
			}
			manaCost = CUnitBonuses.manaCost(this.unit, manaCost);
			if (this.previewCallback.isOutOfStock()) {
				uberTip = "|cffaaaaaa|r" + this.gameUI.getTemplates().getDecoratedString("COOLDOWNSTOCKTOOLTIP")
						+ "|r|n" + uberTip;
			}
			if (this.previewCallback.isShowingRequirements()) {
				uberTip = this.previewCallback.getRequirementsText() + "|r" + uberTip;
			}
			this.commandButtonListener.commandButton(buttonPosX, buttonPosY,
					(disabled || clickDisabled) ? iconDisabled : icon, handleId,
					(disabled || clickDisabled) ? 0 : orderId, autoCastShown, active, autoCastActive, menuButton,
					toolTip, uberTip, hotkey, goldCost, lumberCost, foodCost, manaCost, cooldownRemaining, cooldownMax,
					numberOverlay);
		}

	}

	@Override
	public Void accept(final CAbilityBuildInProgress ability) {
		if (this.menuBaseOrderId == 0) {
			addCommandButton(ability, this.abilityDataUI.getCancelBuildUI(), ability.getHandleId(), OrderIds.cancel, 0,
					false, false);
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityReviveHero ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			int heroIndex = 0;
			final List<CUnit> playerHeroes = this.game.getPlayerHeroes(this.unit.getPlayerIndex());
			for (int place = 0; place < playerHeroes.size(); place++) {
				final CUnit playerHero = playerHeroes.get(place);
				final int orderId = CAbilityReviveHero.getReviveOrderId(place);
				final CAbilityHero heroData = playerHero.getHeroData();
				if ((orderId != 0) && playerHero.isDead() && (heroData != null) && heroData.isAwaitingRevive()
						&& !heroData.isReviving()) {

					final UnitIconUI unitUI = this.abilityDataUI.getUnitUI(playerHero.getTypeId());
					if (unitUI != null) {
						final CUnitType simulationUnitType = playerHero.getUnitType();
						final int goldCost = this.game.getGameplayConstants()
								.getHeroReviveGoldCost(simulationUnitType.getGoldCost(), heroData.getHeroLevel());
						final int lumberCost = this.game.getGameplayConstants()
								.getHeroReviveLumberCost(simulationUnitType.getLumberCost(), heroData.getHeroLevel());
						addCommandButton(ability, unitUI, unitUI.getReviveTip() + " - " + heroData.getProperName(),
								heroIndex++, 0, ability.getHandleId(), orderId, 0, false, false,
								goldCost, lumberCost, simulationUnitType.getFoodUsed(), 0,
								playerHero.getHeroData().getHeroLevel());
					}
				}
			}
			if (this.unit.getBuildQueueTypes()[0] != null) {
				if (!this.hasCancel) {
					this.hasCancel = true;
					addCommandButton(ability, this.abilityDataUI.getCancelTrainUI(), ability.getHandleId(),
							OrderIds.cancel, 0, false, false);
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityQueue ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			for (final War3ID unitType : ability.getUnitsTrained()) {
				final IconUI unitUI = this.abilityDataUI.getUnitUI(unitType);
				if (unitUI != null) {
					final CUnitType simulationUnitType = this.game.getUnitData().getUnitType(unitType);
					int goldCost, lumberCost;
					if (simulationUnitType.isHero()
							&& (this.game.getPlayer(this.unit.getPlayerIndex()).getHeroTokens() > 0)) {
						goldCost = 0;
						lumberCost = 0;
					} else {
						goldCost = simulationUnitType.getGoldCost();
						lumberCost = simulationUnitType.getLumberCost();
					}
					addCommandButton(ability, unitUI, ability.getHandleId(), unitType.getValue(), 0, false, false,
							goldCost, lumberCost, simulationUnitType.getFoodUsed(), 0, -1);
				}
			}
			for (final War3ID unitType : ability.getResearchesAvailable()) {
				final CPlayer player = this.game.getPlayer(this.unit.getPlayerIndex());
				final int unlockCount = player.getTechtreeUnlocked(unitType);
				final IconUI unitUI = this.abilityDataUI.getUpgradeUI(unitType, unlockCount);
				if (unitUI != null) {
					final CUpgradeType simulationUpgradeType = this.game.getUpgradeData().getType(unitType);
					final int goldCost = simulationUpgradeType.getGoldCost(unlockCount);
					final int lumberCost = simulationUpgradeType.getLumberCost(unlockCount);
					addCommandButton(ability, unitUI, ability.getHandleId(), unitType.getValue(), 0, false, false,
							goldCost, lumberCost, 0, 0, -1);
				}
			}
			if (this.unit.getBuildQueueTypes()[0] != null) {
				if (!this.hasCancel) {
					this.hasCancel = true;
					addCommandButton(ability, this.abilityDataUI.getCancelTrainUI(), ability.getHandleId(),
							OrderIds.cancel, 0, false, false);
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilitySellItems ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			for (final War3ID unitType : ability.getItemsSold()) {
				final ItemUI soldItemUI = this.abilityDataUI.getItemUI(unitType);
				final IconUI unitUI = soldItemUI == null ? null : soldItemUI.getIconUI();
				if (unitUI != null) {
					final CItemType simulationUnitType = this.game.getItemData().getItemType(unitType);
					int goldCost, lumberCost;
					goldCost = simulationUnitType.getGoldCost();
					lumberCost = simulationUnitType.getLumberCost();
					final int scriptStockSlot = ability.getScriptStockSlot(unitType);
					if (scriptStockSlot >= 0) {
						addCommandButton(ability, unitUI, unitUI.getToolTip(), scriptStockSlot % COMMAND_CARD_WIDTH,
								scriptStockSlot / COMMAND_CARD_WIDTH, ability.getHandleId(), unitType.getValue(), 0,
								false, false, goldCost, lumberCost, 0, 0, ability.getStock(unitType));
					}
					else {
						addCommandButton(ability, unitUI, ability.getHandleId(), unitType.getValue(), 0, false, false,
								goldCost, lumberCost, 0, 0, ability.getStock(unitType));
					}
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilitySellUnits ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			final CPlayer buyer = this.game.getPlayer(this.localPlayerIndex);
			for (final War3ID unitType : ability.getUnitsSold()) {
				final IconUI unitUI = this.abilityDataUI.getUnitUI(unitType);
				final CUnitType simulationUnitType = this.game.getUnitData().getUnitType(unitType);
				if ((unitUI != null) && (simulationUnitType != null)) {
					final int goldCost = CAbilitySellUnits.getGoldCost(buyer, simulationUnitType);
					final int lumberCost = CAbilitySellUnits.getLumberCost(buyer, simulationUnitType);
					final int scriptStockSlot = ability.getScriptStockSlot(unitType);
					if (scriptStockSlot >= 0) {
						addCommandButton(ability, unitUI, unitUI.getToolTip(), scriptStockSlot % COMMAND_CARD_WIDTH,
								scriptStockSlot / COMMAND_CARD_WIDTH, ability.getHandleId(), unitType.getValue(), 0,
								false, false, goldCost, lumberCost, simulationUnitType.getFoodUsed(), 0,
								ability.getStock(unitType));
					}
					else {
						addCommandButton(ability, unitUI, ability.getHandleId(), unitType.getValue(), 0, false, false,
								goldCost, lumberCost, simulationUnitType.getFoodUsed(), 0, ability.getStock(unitType));
					}
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityAwakenHero ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			// Dead heroes take the top row of the tavern; the heroes for hire use the rows below.
			int heroIndex = 0;
			for (final CUnit playerHero : this.game.getPlayerHeroes(this.localPlayerIndex)) {
				if (CAbilityAwakenHero.isAwakenable(playerHero, this.localPlayerIndex)
						&& (heroIndex < COMMAND_CARD_WIDTH)) {
					final UnitIconUI unitUI = this.abilityDataUI.getUnitUI(playerHero.getTypeId());
					if (unitUI != null) {
						final CAbilityHero heroData = playerHero.getHeroData();
						addCommandButton(ability, unitUI, unitUI.getAwakenTip() + " - " + heroData.getProperName(),
								heroIndex++, 0, ability.getHandleId(), playerHero.getHandleId(), 0, false, false,
								CAbilityAwakenHero.getGoldCost(this.game, playerHero),
								CAbilityAwakenHero.getLumberCost(this.game, playerHero),
								playerHero.getUnitType().getFoodUsed(), 0, heroData.getHeroLevel());
					}
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityUpgrade ability) {
		if ((this.menuBaseOrderId == 0) && ability.isIconShowing()) {
			for (final War3ID unitType : ability.getUpgradesTo()) {
				final IconUI unitUI = this.abilityDataUI.getUnitUI(unitType);
				if (unitUI != null) {
					int relativeOffsetGold;
					int relativeOffsetLumber;
					final CUnitType existingUnitType = this.unit.getUnitType();
					if (this.game.getGameplayConstants().isRelativeUpgradeCosts()) {
						relativeOffsetGold = existingUnitType.getGoldCost();
						relativeOffsetLumber = existingUnitType.getLumberCost();
					} else {
						relativeOffsetGold = 0;
						relativeOffsetLumber = 0;
					}
					final CUnitType simulationUnitType = this.game.getUnitData().getUnitType(unitType);
					addCommandButton(ability, unitUI, ability.getHandleId(), unitType.getValue(), 0, false, false,
							simulationUnitType.getGoldCost() - relativeOffsetGold,
							simulationUnitType.getLumberCost() - relativeOffsetLumber,
							simulationUnitType.getFoodUsed() - existingUnitType.getFoodUsed(), 0, -1);
				}
			}
			if (this.unit.getBuildQueueTypes()[0] != null) {
				if (!this.hasCancel) {
					this.hasCancel = true;
					addCommandButton(ability, this.abilityDataUI.getCancelTrainUI(), ability.getHandleId(),
							OrderIds.cancel, 0, false, false);
				}
			}
		}
		return null;
	}

	@Override
	public Void accept(final CAbilityHero ability) {
		if ((this.menuBaseOrderId == OrderIds.skillmenu) && ability.isIconShowing()) {
			for (final War3ID unitType : ability.getCurrentSkills(this.unit)) {
				final AbilityUI abilityUI = this.abilityDataUI.getUI(unitType);
				if (abilityUI != null) {
					final int nextLevel = this.unit.getAbilityLevel(unitType) + 1;
					final IconUI learnIconUI = abilityUI.getLearnIconUI();
					if (learnIconUI == null) {
						continue;
					}
					addCommandButton(ability, learnIconUI, TooltipText.learnTip(learnIconUI.getToolTip(), nextLevel),
							learnIconUI.getButtonPositionX(), learnIconUI.getButtonPositionY(), ability.getHandleId(),
							unitType.getValue(), 0, false, false, 0, 0, 0, 0, nextLevel);
				}
			}
		} else {
			final int skillPoints = ability.getSkillPoints();
			// Measured: the button is there, without a number when no points are left, while a skill is below its top
			// level, and gone once every skill is at the top. In a group it only shows while there are points to
			// spend, so a touch player can level the active hero without first selecting it alone.
			if (this.multiSelect && (skillPoints == 0)) {
				return null;
			}
			if (this.menuBaseOrderId == 0 && ability.isIconShowing() && ability.hasSkillToLearn(this.game, this.unit)) {
				addCommandButton(ability, this.abilityDataUI.getSelectSkillUI(), ability.getHandleId(),
						OrderIds.skillmenu, 0, false, true, 0, 0, 0, 0, skillPoints != 0 ? skillPoints : -1);
			}
		}
		return null;
	}
}
