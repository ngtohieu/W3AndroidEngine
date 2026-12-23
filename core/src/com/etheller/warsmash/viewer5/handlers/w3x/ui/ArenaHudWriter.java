package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/**
 * Writes what the Hero Arena console draws into the frame, on the thread that runs the steps: the unit the console
 * shows, the units of the selection and the minions' buttons. The console reads the copy in the frame and nothing of
 * the simulation, so it never holds the steps.
 */
final class ArenaHudWriter implements ArenaHudModel.Source {
	private volatile boolean on;
	private volatile boolean schemeOn;
	private volatile ArenaMinions minions;
	private volatile int localPlayer = -1;
	private volatile int lockTarget;
	private volatile int lockSerial;
	private volatile int aimTarget;
	private volatile int aimSerial;
	private volatile ArenaSettings settings = ArenaSettings.DEFAULTS;
	private volatile Supplier<CUnit> heroSource;
	private volatile Supplier<CUnit> chosenSource = () -> null;
	private volatile List<CTimerDialog> timerDialogs;
	private final HeroArenaRoster roster = new HeroArenaRoster();
	private HeroArenaRoster.Source rosterSource;

	/** Render thread: whether the console is up, which is all that makes the frames carry its reading. */
	void setOn(final boolean on) {
		this.on = on;
	}

	boolean isOn() {
		return this.on;
	}

	/**
	 * Render thread: whether the Hero Arena scheme is in force, which is when the teams' bar and the minions are
	 * written, whether the console is up or a script took the interface over.
	 */
	void setSchemeOn(final boolean schemeOn) {
		this.schemeOn = schemeOn;
	}

	/** Render thread: the hero the minions follow and the target the hero has locked, as the frame is written. */
	void setHero(final Supplier<CUnit> heroSource, final int lockTarget, final int lockSerial) {
		this.heroSource = heroSource;
		this.lockTarget = lockTarget;
		this.lockSerial = lockSerial;
	}

	/** Render thread: the unit or destructable under a finger that aims, 0 for none. */
	void setAim(final int aimTarget, final int aimSerial) {
		this.aimTarget = aimTarget;
		this.aimSerial = aimSerial;
	}

	/** The hero the player selected alone last, null while none was. */
	void setChosenHero(final Supplier<CUnit> chosenSource) {
		this.chosenSource = chosenSource;
	}

	/** The timer windows of the game, whose countdowns tell how long a dead hero stays dead. */
	void setTimerDialogs(final List<CTimerDialog> timerDialogs) {
		this.timerDialogs = timerDialogs;
	}

	/** Render thread: the player's Hero Arena settings, which the minions' thinks read. */
	void setSettings(final ArenaSettings settings) {
		this.settings = settings;
	}

	void setMinions(final ArenaMinions minions) {
		this.minions = minions;
	}

	void setLocalPlayer(final int localPlayer) {
		this.localPlayer = localPlayer;
	}

	@Override
	public void fill(final CSimulation game, final UiFrameState state) {
		final ArenaHudModel model = state.arena;
		model.clear();
		if (this.schemeOn) {
			final long start = PerfStats.microStart();
			writeScheme(game, state, model);
			PerfStats.micro(PerfStats.Micro.SIM_ARENA, start);
		}
		if (!this.on) {
			return;
		}
		model.written = true;
		final CPlayer localPlayer = game.getPlayer(this.localPlayer);
		model.gold = localPlayer == null ? 0 : localPlayer.getGold();
		final Supplier<CUnit> buyer = this.heroSource;
		model.buyerItems = ArenaShopWindow.itemSignature(buyer == null ? null : buyer.get());
		final int handle = state.activeUnit;
		final CUnit unit = handle == 0 ? null : game.getUnit(handle);
		if (unit != null) {
			writeUnit(game, unit, model);
		}
		model.selectedCount = state.selectedCount;
		for (int i = 0; i < state.selectedCount; i++) {
			final CUnit selected = game.getUnit(state.selected[i]);
			model.selectedUnit[i] = state.selected[i];
			model.selectedType[i] = selected == null ? null : selected.getTypeId();
			model.selectedShare[i] = selected == null ? 0
					: Math.max(0, Math.min(1, selected.getLife() / Math.max(1, selected.getMaxLife())));
		}
		final ArenaMinions minions = this.minions;
		if (minions != null) {
			minions.publish(game, model);
		}
	}

	/** The teams' bar and the minions, which the scheme has whether or not the console is up. */
	private void writeScheme(final CSimulation game, final UiFrameState state, final ArenaHudModel model) {
		if (this.rosterSource == null) {
			final List<CTimerDialog> timers = this.timerDialogs;
			this.rosterSource = new SimHeroArenaSource(game, () -> this.localPlayer, game.getGameData().getMaxPlayers(),
					timers == null ? new ArrayList<>() : timers);
		}
		this.roster.update(this.rosterSource, TimeUtils.millis());
		this.roster.refreshScriptTimes(this.rosterSource);
		this.roster.writeTo(model.roster);
		final ArenaMinions minions = this.minions;
		final Supplier<CUnit> heroSource = this.heroSource;
		if (heroSource == null) {
			return;
		}
		final CUnit hero = heroSource.get();
		model.schemeHero = hero == null ? 0 : hero.getHandleId();
		final CUnit chosen = this.chosenSource.get();
		model.chosenHeroDead = chosen != null ? chosen.isDead() : (hero != null) && hero.isDead();
		if (hero != null) {
			model.schemeHeroDead = hero.isDead();
			model.schemeHeroAttacks = hero.getFirstAbilityOfType(CAbilityAttack.class) != null;
			model.schemeHeroType = hero.getTypeId();
			model.schemeHeroX = hero.getX();
			model.schemeHeroY = hero.getY();
		}
		writeLock(game, model, hero, this.lockTarget, this.lockSerial);
		writeAim(game, model, hero, this.aimTarget, this.aimSerial);
		writeStick(game, state, model, hero);
		if (minions != null) {
			minions.setSettings(this.settings);
			minions.think(game, heroSource, this.lockTarget, this.lockSerial, state.selected, state.selectedCount);
		}
	}

	private void writeLock(final CSimulation game, final ArenaHudModel model, final CUnit hero, final int handle,
			final int serial) {
		if (handle == 0) {
			return;
		}
		model.lockTarget = handle;
		model.lockSerial = serial;
		final CUnit target = MeleeUI.arenaLockUnit(game, handle, serial);
		model.lockLost = MeleeUI.arenaLockLost(game, this.localPlayer, hero, target);
		model.lockDistance = MeleeUI.arenaLockDistance(hero, target);
		model.lockRange = hero == null ? 0 : hero.getAcquisitionRange();
	}

	/** What becomes of the unit or destructable a finger aims at when it lets go. */
	private void writeAim(final CSimulation game, final ArenaHudModel model, final CUnit hero, final int handle,
			final int serial) {
		if (handle == 0) {
			return;
		}
		model.aimTarget = handle;
		model.aimSerial = serial;
		final CWidget target = game.getWidget(handle);
		if (target instanceof CUnit) {
			final CUnit unit = (CUnit) target;
			model.aimDeniable = (unit.getCreationSerial() == serial) && MeleeUI.arenaDeniable(unit);
		}
		else if (target instanceof CDestructable) {
			final CDestructable destructable = (CDestructable) target;
			if (destructable.getCreationSerial() == serial) {
				final CAbilityAttack attack = hero == null ? null : hero.getFirstAbilityOfType(CAbilityAttack.class);
				model.aimHeroAttacks = (attack != null) && !hero.isDead()
						&& MeleeUI.arenaCanAttackDestructable(game, this.localPlayer, hero, attack, destructable);
				model.aimMinionsAttack = MeleeUI.arenaMinionsAttack(destructable);
			}
		}
	}

	/** What the stick needs of the selected units and of the hero. */
	private void writeStick(final CSimulation game, final UiFrameState state, final ArenaHudModel model,
			final CUnit hero) {
		int count = 0;
		boolean heroListed = hero == null;
		for (int i = 0; (i < state.selectedCount) && (count < ArenaHudModel.MAX_STICK); i++) {
			final CUnit unit = game.getUnit(state.selected[i]);
			if (unit != null) {
				writeStickUnit(game, model, count++, unit);
				heroListed |= unit == hero;
			}
		}
		model.stickSelected = count;
		if (!heroListed && (count < ArenaHudModel.MAX_STICK)) {
			writeStickUnit(game, model, count++, hero);
		}
		model.stickCount = count;
	}

	private void writeStickUnit(final CSimulation game, final ArenaHudModel model, final int at, final CUnit unit) {
		final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
		model.stickUnit[at] = unit.getHandleId();
		model.stickDrivable[at] = MeleeUI.arenaDrivable(game, this.localPlayer, unit);
		model.stickBusy[at] = MeleeUI.isCarryingOutSpell(unit);
		model.stickX[at] = unit.getX();
		model.stickY[at] = unit.getY();
		model.stickMove[at] = move == null ? 0 : move.getHandleId();
	}

	private void writeUnit(final CSimulation game, final CUnit unit, final ArenaHudModel model) {
		model.unit = unit.getHandleId();
		model.owned = unit.getPlayerIndex() == this.localPlayer;
		model.building = unit.isBuilding();
		model.dead = unit.isDead();
		model.typeId = unit.getTypeId();
		model.x = unit.getX();
		model.y = unit.getY();
		model.attackRange = MeleeUI.arenaAttackRange(unit);
		model.life = (int) Math.ceil(Math.max(0, unit.getLife()));
		model.maxLife = unit.getMaximumLife();
		model.mana = (int) Math.floor(Math.max(0, unit.getMana()));
		model.maxMana = unit.getMaximumMana();
		int playerRace = -1;
		final CPlayer player = game.getPlayer(unit.getPlayerIndex());
		if ((player != null) && (player.getRace() != null)) {
			playerRace = player.getRace().ordinal();
		}
		model.frameRace = ArenaFrameRace.of(unit.getUnitType().getRace(), playerRace);
		final CAbilityInventory inventory = unit.getInventoryData();
		model.itemCapacity = inventory == null ? 0 : inventory.getItemCapacity();
		final CAbilityHero hero = unit.getHeroData();
		model.hero = hero != null;
		if (hero == null) {
			return;
		}
		model.heroAbility = hero.getHandleId();
		model.heroLevel = hero.getHeroLevel();
		model.skillPoints = hero.getSkillPoints();
		final CGameplayConstants constants = game.getGameplayConstants();
		final int need = constants.getNeedHeroXP(model.heroLevel);
		model.xpRatio = need <= 0 ? 1
				: Math.max(0, Math.min(1, (hero.getXp() - constants.getNeedHeroXPSum(model.heroLevel - 1)) / (float) need));
		final List<CAbility> abilities = unit.getAbilities();
		model.abilityCount = 0;
		for (int i = 0; (i < abilities.size()) && (model.abilityCount < ArenaHudModel.MAX_ABILITIES); i++) {
			final CAbility ability = abilities.get(i);
			if (!(ability instanceof CBuff)) {
				model.abilityHandle[model.abilityCount++] = ability.getHandleId();
			}
		}
		final CAbilityData abilityData = game.getAbilityData();
		final List<War3ID> skills = hero.getCurrentSkills(unit);
		for (final War3ID skill : skills) {
			if (model.skillCount >= ArenaHudModel.MAX_SKILLS) {
				break;
			}
			final int at = model.skillCount++;
			final int level = unit.getAbilityLevel(skill);
			final int maxLevel = Math.max(1, abilityData.getLevelCount(skill));
			final int required = abilityData.getEditorData(skill.asStringValue()) == null ? 0
					: abilityData.getHeroRequiredLevel(game, skill, level);
			model.skill[at] = skill;
			model.skillLevel[at] = level;
			model.skillMaxLevel[at] = maxLevel;
			model.skillAttribute[at] = HeroArenaHud.isAttributeBonus(abilityData, skill);
			model.skillLearnable[at] = (hero.getSkillPoints() > 0) && (level < maxLevel)
					&& (hero.getHeroLevel() >= required) && hero.isIconShowing()
					&& !CAbilityHero.isUnavailable(game, unit, skill);
			model.skillAbility[at] = 0;
			if (level > 0) {
				final CLevelingAbility learned = unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(skill));
				model.skillAbility[at] = learned == null ? 0 : ((CAbility) learned).getHandleId();
			}
		}
	}
}
