package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.List;
import java.util.function.IntSupplier;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** What the Hero Arena bar reads from the running game: the players, their heroes, the altars and the timer windows. */
final class SimHeroArenaSource implements HeroArenaRoster.Source {
	private static final int ALTAR_ENTRIES = 32;

	private final CSimulation simulation;
	private final IntSupplier localPlayer;
	private final int maxPlayers;
	private final List<CTimerDialog> timerDialogs;
	// The heroes that altars are reviving and the seconds each still needs, made on every pass.
	private final int[] altarHeroes = new int[ALTAR_ENTRIES];
	private final float[] altarSeconds = new float[ALTAR_ENTRIES];
	private int altarCount;
	private final float[] shownTimerSeconds = new float[16];
	private final String[] shownTimerTitles = new String[16];
	private int timerCount;

	SimHeroArenaSource(final CSimulation simulation, final IntSupplier localPlayer, final int maxPlayers,
			final List<CTimerDialog> timerDialogs) {
		this.simulation = simulation;
		this.localPlayer = localPlayer;
		this.maxPlayers = maxPlayers;
		this.timerDialogs = timerDialogs;
	}

	@Override
	public void begin() {
		this.altarCount = 0;
		this.timerCount = 0;
		// Not by index: the interface may destroy a window meanwhile, and only the iterator keeps the list as it was.
		for (final CTimerDialog dialog : this.timerDialogs) {
			if ((this.timerCount < this.shownTimerTitles.length) && dialog.isDisplayed() && (dialog.getTitle() != null)) {
				final float seconds = dialog.getRemainingSeconds(this.simulation);
				if (seconds >= 0) {
					this.shownTimerTitles[this.timerCount] = dialog.getTitle();
					this.shownTimerSeconds[this.timerCount] = seconds;
					this.timerCount++;
				}
			}
		}
		for (final CUnit unit : this.simulation.getUnits()) {
			if (!unit.isBuildQueueActive() || unit.isDead()) {
				continue;
			}
			final QueueItemType[] types = unit.getBuildQueueTypes();
			float wait = 0;
			for (int index = 0; index < types.length; index++) {
				if (types[index] == null) {
					break;
				}
				final float whole = unit.getBuildQueueItemTime(this.simulation, index);
				wait += index == 0 ? Math.max(0, whole - unit.getConstructionProgress()) : whole;
				if ((types[index] == QueueItemType.HERO_REVIVE) && (this.altarCount < ALTAR_ENTRIES)) {
					this.altarHeroes[this.altarCount] = unit.getBuildQueue()[index].getValue();
					this.altarSeconds[this.altarCount] = wait;
					this.altarCount++;
				}
			}
		}
	}

	@Override
	public int playerCount() {
		return this.maxPlayers;
	}

	@Override
	public int referencePlayer() {
		return this.localPlayer.getAsInt();
	}

	@Override
	public boolean isObserver(final int player) {
		return this.simulation.getPlayer(player).isObserver();
	}

	@Override
	public boolean isNeutral(final int player) {
		return this.simulation.isNeutralPlayer(player);
	}

	@Override
	public boolean plays(final int player) {
		final CPlayer who = this.simulation.getPlayer(player);
		final CPlayerSlotState state = who.getSlotState();
		return ((state == CPlayerSlotState.PLAYING) || (state == CPlayerSlotState.LEFT))
				&& ((who.getController() == CMapControl.USER) || (who.getController() == CMapControl.COMPUTER));
	}

	@Override
	public boolean mapComputer(final int player) {
		return this.simulation.getPlayer(player).isMapComputer();
	}

	@Override
	public boolean allied(final int a, final int b) {
		return this.simulation.getPlayer(a).hasAlliance(b, CAllianceType.PASSIVE)
				&& this.simulation.getPlayer(b).hasAlliance(a, CAllianceType.PASSIVE);
	}

	@Override
	public int heroCount(final int player) {
		return this.simulation.getPlayer(player).getHeroes().size();
	}

	@Override
	public boolean hero(final int player, final int index, final HeroArenaRoster.Hero out) {
		final List<CUnit> heroes = this.simulation.getPlayer(player).getHeroes();
		if (index >= heroes.size()) {
			return false;
		}
		final CUnit unit = heroes.get(index);
		// A hero whose owner changed is in the list of the one that made it; the bar goes by its owner now.
		if ((unit.getHeroData() == null) || unit.isIllusion() || unit.isHideHeroBar()
				|| (unit.getPlayerIndex() != player)) {
			return false;
		}
		final int reference = this.localPlayer.getAsInt();
		out.id = unit.getHandleId();
		out.player = player;
		out.type = unit.getTypeId();
		out.name = unit.getHeroData().getProperName();
		out.dead = unit.isDead();
		out.seen = unit.isSeenBy(reference);
		out.visible = !out.dead && unit.isVisible(this.simulation, reference);
		out.level = unit.getHeroData().getHeroLevel();
		out.skillPoints = unit.getHeroData().getSkillPoints();
		final int maxLife = unit.getMaximumLife();
		out.life = maxLife > 0 ? Math.max(0f, Math.min(1f, unit.getLife() / maxLife)) : 0f;
		out.deathTick = unit.getKilledTurnTick();
		return true;
	}

	@Override
	public int heroesKilled(final int player) {
		return this.simulation.getPlayer(player).getScore(CPlayerScore.HEROES_KILLED);
	}

	@Override
	public String playerName(final int player) {
		return this.simulation.getPlayer(player).getName();
	}

	@Override
	public int playerColor(final int player) {
		return this.simulation.getPlayer(player).getColor();
	}

	@Override
	public int tick() {
		return this.simulation.getGameTurnTick();
	}

	@Override
	public float secondsPerTick() {
		return WarsmashConstants.SIMULATION_STEP_TIME;
	}

	@Override
	public float altarSeconds(final int heroId) {
		for (int i = 0; i < this.altarCount; i++) {
			if (this.altarHeroes[i] == heroId) {
				return this.altarSeconds[i];
			}
		}
		return -1;
	}

	@Override
	public float scriptTimerSeconds(final int heroId) {
		final CUnit unit = this.simulation.getUnit(heroId);
		if ((unit == null) || !unit.isDead()) {
			return -1;
		}
		return this.simulation.getRevivalWatch().seconds(heroId, unit.getKilledTurnTick(),
				CTimer.currentTime(this.simulation), this.simulation.getRevivalProbe());
	}

	@Override
	public int timerCount() {
		return this.timerCount;
	}

	@Override
	public String timerTitle(final int index) {
		return this.shownTimerTitles[index];
	}

	@Override
	public float timerSeconds(final int index) {
		return this.shownTimerSeconds[index];
	}
}
