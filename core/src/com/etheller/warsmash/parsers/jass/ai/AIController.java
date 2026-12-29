package com.etheller.warsmash.parsers.jass.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The engine side of a computer player, what Warcraft III keeps behind the common.ai natives: towns and their
 * gold mines, the harvest assignment, production and building placement, hero skills, the attack and defense
 * captains and the map knowledge (creep camps, expansions, enemy bases) the race scripts ask for.
 * <p>
 * All of the player's AI state is kept here, where saved games find it; the work is done by the stateless helpers
 * of this package.
 */
public class AIController {
	public static final int ATTACK_CAPTAIN = 1;
	public static final int DEFENSE_CAPTAIN = 2;
	/** The captains do their work once a second, as those of 1.29 do. */
	private static final int CAPTAIN_TICKS = CTimer.wholeSteps(1);
	private static final int MEGA_TARGET_INTERVAL = 200;

	final CSimulation simulation;
	final GlobalScope globalScope;
	final int playerIndex;
	final CPlayer player;

	final List<AITown> towns = new ArrayList<>();
	AITown pendingExpansion;
	/** When the next expansion was chosen. */
	int expansionTick;
	final List<AIBuildJob> buildJobs = new ArrayList<>();
	final List<int[]> harvestRequests = new ArrayList<>();
	final Map<CUnit, int[]> harvestJobs = new LinkedHashMap<>();
	boolean harvestPassPending;
	int harvestCallTick;
	final Set<CUnit> harvestUnsent = new LinkedHashSet<>();
	/** The burrows with an enemy nearby and since when all is quiet there; null until the first one. */
	Map<CUnit, int[]> alarmedBurrows;
	final Map<CUnit, int[]> harvestLeftoverWisps = new LinkedHashMap<>();
	CUnit harvestStarter;
	boolean harvestStarterChosen;
	final Map<Integer, List<CDestructable>> townTrees = new HashMap<>();
	final Map<Integer, Integer> townTreesTick = new HashMap<>();
	final AICaptain attackCaptain = new AICaptain();
	final AICaptain defenseCaptain = new AICaptain();
	final Set<CUnit> injured = new LinkedHashSet<>();
	final Map<CUnit, float[]> lastPositions = new LinkedHashMap<>();
	final List<AIGuardPost> guardPosts = new ArrayList<>();
	final List<AIReplacement> replacements = new ArrayList<>();
	final Map<CUnit, float[]> guardPositions = new LinkedHashMap<>();
	boolean unitsSeen;
	boolean gatheringStopped;
	final List<AIZepWave> zepWaves = new ArrayList<>();
	/** The laboratory the attack group goes to for zeppelins, once one was found. */
	CUnit zeppelinShop;
	boolean stagePointSet;
	float stageX;
	float stageY;
	int stagePassedGeneration = -1;
	int stageArrivedGeneration = -1;
	int stageArrivedTick;
	final Set<CUnit> unreachable = new LinkedHashSet<>();
	final Map<CUnit, CUnit> orderedTargets = new LinkedHashMap<>();
	final Set<CUnit> gatherOrdered = new LinkedHashSet<>();
	/**
	 * The newest commands of the map that the script has not taken yet. More than these a script that reads them does not
	 * leave waiting: a map that sends one in every step of the game needs the better part of an hour for them.
	 */
	static final int MAX_COMMANDS = 1 << 16;
	private final Deque<int[]> commands = new ArrayDeque<>();
	/** How many older ones wait besides, only counted. */
	private int commandsForgotten;
	@SavedTransient
	final Map<War3ID, int[]> countCache = new HashMap<>();
	@SavedTransient
	int countCacheTick = -1;
	@SavedTransient
	java.util.List<AIMapKnowledge.Camp> campCache;
	@SavedTransient
	int campCacheTick = -1;
	private CUnit allianceTarget;
	CUnit enemyBase;
	/** The tick a search began in; its answer is held back until a later tick or a wait for it. */
	int enemyBaseSearchTick = -1;
	CodeJassValue heroLevelsFunction;
	CUnit levelingHero;
	int levelingHeroLevel;
	CUnit threat;
	/** The enemy whose hit on the town the captains were last sent against; null once that is over. */
	CUnit hitThreat;
	/** When the defenders set out against the threat that is only seen, 0 once they have; -1 without one. */
	@SavedDefault("-1")
	int threatAnswerTick = -1;
	/** The defense has answered a hit and answers the next one only after the coming pulse. */
	boolean defenseSpent;
	/** This step's calls for help. */
	private final List<CallForHelp> callsForHelp = new ArrayList<>();
	int retreatTick;
	int fightGeneration = -1;
	/** The player a SuicidePlayer wave was sent against; null for any other attack. */
	CPlayer suicideTarget;
	/** No longer used; games saved before have it. */
	boolean suicideBuildings;
	int departTick = Integer.MIN_VALUE;
	int goalProgressGeneration = -1;
	float bestGoalDistance;
	int goalProgressTick;
	/** How many looks in a row found the attack group with a goal but neither fighting nor getting on. */
	int stuckLooks;
	boolean groupActive;
	/** The members of the attack group that are out of the ring around it, and the goal it is looked at for. */
	final Set<CUnit> stragglers = new LinkedHashSet<>();
	/** Units with a place of their own (there from the start, or trained anew for one of those) rather than a guard post. */
	final Set<CUnit> ownPlaces = new LinkedHashSet<>();
	/** Units the attack group has had; one that is let go stands in no place any more. */
	final Set<CUnit> withoutPlace = new LinkedHashSet<>();
	/** How far from home each defender was when it was last sent back there. */
	final Map<CUnit, Float> defenderReturns = new LinkedHashMap<>();
	/** For units that stay home: where each stood when it was last sent, to where, when it was last on its way, and how many further tries that makes. */
	final Map<CUnit, float[]> sentFromStand = new LinkedHashMap<>();
	/** When a member of the attack group or an injured unit that stood idle was last sent home, to a well or on to the goal. */
	final Map<CUnit, Integer> homeWalks = new LinkedHashMap<>();
	int ringGeneration = -1;
	int ticks;
	final Set<CUnit> wellsTurnedOn = new LinkedHashSet<>();
	@SavedTransient
	private final AITrace trace = new AITrace();

	private boolean campaign;
	boolean targetHeroes;
	boolean peonsRepair;
	private boolean defendPlayer;
	boolean heroesFlee;
	boolean unitsFlee;
	boolean groupsFlee;
	boolean ignoreInjured;
	boolean heroesTakeItems;
	boolean newHeroes = true;
	boolean groupTimedLife = true;
	private boolean watchMegaTargets;
	private boolean slowChopping;
	private CUnit megaTarget;
	final Set<CUnit> ignoredUnits = new LinkedHashSet<>();
	final Set<CUnit> ignoredHeroes = new LinkedHashSet<>();
	final Set<CUnit> itemFetchers = new LinkedHashSet<>();
	final Map<CUnit, float[]> itemHomes = new LinkedHashMap<>();
	/** The item each hero was last sent to fetch. */
	final Map<CUnit, CItem> itemsSought = new LinkedHashMap<>();
	/** When an item was last left lying by a hero that could not get to it. */
	final Map<CItem, Integer> missedItems = new LinkedHashMap<>();
	int replacementCount = 3;
	boolean amphibious;
	AILand land;
	AIWalking walking;
	/** The search that will take the place of {@link #walking}, settled ahead in the background. */
	AIWalking walkingNext;
	/** Only arrays to use again. */
	@SavedTransient
	AIWalking walkingSpare;
	/** The last search from a place that is not the attack captain's home, which has {@link #walking} to itself. */
	AIWalking walkingElsewhere;
	boolean walkingAsked;

	static final class AIGuardPost {
		final War3ID typeId;
		final float x;
		final float y;
		CUnit unit;

		private AIGuardPost(final War3ID typeId, final float x, final float y) {
			this.typeId = typeId;
			this.x = x;
			this.y = y;
		}
	}

	/**
	 * A unit the player had when the AI started, trained anew and sent back to its place when it dies.
	 */
	static final class AIReplacement {
		final War3ID typeId;
		final float x;
		final float y;
		CUnit unit;
		int used;
		boolean pending;
		int nextAskTick;

		AIReplacement(final CUnit unit) {
			this.typeId = unit.getTypeId();
			this.x = unit.getX();
			this.y = unit.getY();
			this.unit = unit;
		}
	}

	static final class CallForHelp {
		final CUnit victim;
		final CUnit attacker;
		final float radius;

		CallForHelp(final CUnit victim, final CUnit attacker, final float radius) {
			this.victim = victim;
			this.attacker = attacker;
			this.radius = radius;
		}
	}

	static final class AIZepWave {
		final CUnit zeppelin;
		final List<CUnit> cargo = new ArrayList<>();
		final float x;
		final float y;
		boolean flying;

		AIZepWave(final CUnit zeppelin, final float x, final float y) {
			this.zeppelin = zeppelin;
			this.x = x;
			this.y = y;
		}
	}

	public AIController(final CSimulation simulation, final GlobalScope globalScope, final int playerIndex) {
		this.simulation = simulation;
		this.globalScope = globalScope;
		this.playerIndex = playerIndex;
		this.player = simulation.getPlayer(playerIndex);
	}

	/** What was read off the terrain over time a save holds as it is, packed while it is written. */
	public void beginSave() {
		for (final AIWalking search : searches()) {
			search.beginSave();
		}
		if (this.land != null) {
			this.land.beginSave();
		}
	}

	public void endSave() {
		for (final AIWalking search : searches()) {
			search.endSave();
		}
		if (this.land != null) {
			this.land.endSave();
		}
	}

	public void finishLoad() {
		// Read off the terrain, so one that the save does not hold packed is made anew.
		if ((this.walking != null) && !this.walking.isPacked()) {
			this.walking = null;
		}
		if ((this.walkingNext != null) && !this.walkingNext.isPacked()) {
			this.walkingNext = null;
		}
		if ((this.land != null) && !this.land.isPacked()) {
			this.land = null;
		}
		for (final AIWalking search : searches()) {
			search.finishLoad();
		}
		if (this.land != null) {
			this.land.finishLoad();
		}
	}

	private List<AIWalking> searches() {
		final List<AIWalking> searches = new ArrayList<>();
		if (this.walking != null) {
			searches.add(this.walking);
		}
		if (this.walkingNext != null) {
			searches.add(this.walkingNext);
		}
		for (AIWalking search = this.walkingElsewhere; search != null; search = search.older()) {
			searches.add(search);
		}
		return searches;
	}

	public CPlayer getPlayer() {
		return this.player;
	}

	public AITrace trace() {
		return this.trace;
	}

	public void update() {
		this.ticks++;
		AIWalking.warm(this);
		AILand.warm(this);
		if (this.towns.isEmpty()) {
			AITowns.initTowns(this);
		}
		if ((this.ticks % AIDefense.PULSE_TICKS) == 0) {
			AIDefense.pulse(this);
			AIDefense.placeIdleUnits(this);
		}
		if ((this.ticks % 10) == 0) {
			AIConstruction.updateBuildJobs(this);
			AIMoonWells.turnOnReplenish(this);
			AIProduction.updateHeroSkills(this);
			if (this.heroLevelsFunction != null) {
				AIHeroSystems.chooseTalents(this);
			}
			AIDefense.placeNewUnits(this);
			AIZeppelins.updateZepWaves(this);
			AIDefense.settleItemFetchers(this);
			if ((this.ticks % CAPTAIN_TICKS) == 0) {
				AIAttack.updateCaptains(this);
				traceCaptains();
			}
			else {
				AIDefense.lookForNewThreat(this);
			}
			if (this.heroesTakeItems) {
				AIHeroSystems.useCarriedItems(this);
				AIDefense.takeItems(this);
			}
		}
		if (this.watchMegaTargets && ((this.ticks % MEGA_TARGET_INTERVAL) == (MEGA_TARGET_INTERVAL - 10))) {
			this.megaTarget = AIMapKnowledge.getMegaTarget(this);
		}
		if ((this.ticks % 20) == 5) {
			AITowns.refreshTowns(this);
			AIHarvest.assignHarvesters(this);
		}
		if (!this.callsForHelp.isEmpty()) {
			for (final CallForHelp call : this.callsForHelp) {
				AIDefense.answerCall(this, call);
			}
			this.callsForHelp.clear();
		}
	}

	/** One of our units, or of an ally we defend, was hit; answered at the end of this step, when no unit is in the middle of its own. */
	public void onCallForHelp(final CUnit victim, final CUnit attacker, final float radius) {
		if (!this.defenseSpent) {
			this.callsForHelp.add(new CallForHelp(victim, attacker, radius));
		}
	}

	private void traceCaptains() {
		final AICaptain attack = this.attackCaptain;
		this.trace.captainState(this.simulation.getGameTurnTick(), attack.size(), this.defenseCaptain.size(),
				(attack.hasGoal() ? 1 : 0) | (attack.isRetreating() ? 2 : 0) | (attack.isHomeSet() ? 4 : 0),
				attack.getGoalX(), attack.getGoalY());
	}

	public void setCampaign(final boolean campaign) {
		this.campaign = campaign;
	}

	public boolean isCampaign() {
		return this.campaign;
	}

	/** With SetTargetHeroes the members of the attack group take a hero before any other enemy. */
	public boolean isSentAtHeroes(final CUnit unit) {
		return this.targetHeroes && this.attackCaptain.isMember(unit);
	}

	public void setTargetHeroes(final boolean targetHeroes) {
		this.targetHeroes = targetHeroes;
	}

	public void setPeonsRepair(final boolean peonsRepair) {
		this.peonsRepair = peonsRepair;
	}

	public void setDefendPlayer(final boolean defendPlayer) {
		this.defendPlayer = defendPlayer;
	}

	/** Whether the calls for help of allied players reach this computer player too. */
	public boolean isDefendingAllies() {
		return this.defendPlayer;
	}

	public void setHeroesFlee(final boolean heroesFlee) {
		this.heroesFlee = heroesFlee;
	}

	public boolean isHeroesFlee() {
		return this.heroesFlee;
	}

	public boolean isUnitsFlee() {
		return this.unitsFlee;
	}

	public void setUnitsFlee(final boolean unitsFlee) {
		this.unitsFlee = unitsFlee;
	}

	public void setGroupsFlee(final boolean groupsFlee) {
		this.groupsFlee = groupsFlee;
	}

	public void setIgnoreInjured(final boolean ignoreInjured) {
		this.ignoreInjured = ignoreInjured;
	}

	public void setHeroesTakeItems(final boolean heroesTakeItems) {
		this.heroesTakeItems = heroesTakeItems;
	}

	public void setSlowChopping(final boolean slowChopping) {
		this.slowChopping = slowChopping;
	}

	/**
	 * Measured: with slow chopping each load a worker brings home is a tenth of its size, at least one, for gold as
	 * well as lumber; the trips take as long as ever. A Ghoul's load of 20 lumber pays one, so the divisor never drops
	 * below the worker's own capacity.
	 */
	public int scaleHarvestedAmount(final int amount) {
		return scaleHarvestedAmount(amount, 10);
	}

	public int scaleHarvestedAmount(final int amount, final int loadCapacity) {
		return this.slowChopping ? Math.max(1, amount / Math.max(10, loadCapacity)) : amount;
	}

	public void setWatchMegaTargets(final boolean watchMegaTargets) {
		this.watchMegaTargets = watchMegaTargets;
		if (!watchMegaTargets) {
			this.megaTarget = null;
		}
	}

	public void setGroupTimedLife(final boolean groupTimedLife) {
		this.groupTimedLife = groupTimedLife;
	}

	/**
	 * Measured: the summoned units the AI has left out of its groups and the heroes the player had when the AI
	 * started, per unit type.
	 */
	public int getIgnoredUnits(final int typeIdValue) {
		final War3ID typeId = new War3ID(typeIdValue);
		int count = 0;
		for (final CUnit unit : this.ignoredUnits) {
			if (isOurs(unit) && unit.getTypeId().equals(typeId)) {
				count++;
			}
		}
		for (final CUnit unit : this.ignoredHeroes) {
			if (isOurs(unit) && unit.getTypeId().equals(typeId) && !this.attackCaptain.isMember(unit)
					&& !this.defenseCaptain.isMember(unit)) {
				count++;
			}
		}
		return count;
	}

	public void setNewHeroes(final boolean newHeroes) {
		this.newHeroes = newHeroes;
	}

	public void setReplacementCount(final int replacementCount) {
		this.replacementCount = replacementCount;
	}

	/**
	 * Measured: without it the attack captain plans for its amphibious units as if they walked, so they are not sent
	 * into water.
	 */
	public void setAmphibious() {
		this.amphibious = true;
	}

	/**
	 * From now on the attack captain plans its way as a flyer does, so no water keeps it from a target: all its plans
	 * ask of the flag SetAmphibious sets.
	 */
	public void disablePathing() {
		this.amphibious = true;
	}

	public void setHeroLevelsFunction(final CodeJassValue heroLevelsFunction) {
		this.heroLevelsFunction = heroLevelsFunction;
	}

	public int getMeleeDifficulty() {
		if (this.player.getAIDifficulty() == null) {
			return 2;
		}
		switch (this.player.getAIDifficulty()) {
		case NEWBIE:
			return 1;
		case INSANE:
			return 3;
		default:
			return 2;
		}
	}

	public void command(final int command, final int data) {
		// A save made before there was a limit can hold more.
		while (this.commands.size() >= MAX_COMMANDS) {
			this.commands.pollFirst();
			this.commandsForgotten++;
		}
		this.commands.addLast(new int[] { command, data });
	}

	public int getCommandsWaiting() {
		return this.commands.size() + this.commandsForgotten;
	}

	/** Measured: the commands come out newest first. */
	public int getLastCommand() {
		return this.commands.isEmpty() ? 0 : this.commands.peekLast()[0];
	}

	public int getLastData() {
		return this.commands.isEmpty() ? 0 : this.commands.peekLast()[1];
	}

	public void popLastCommand() {
		if ((this.commands.pollLast() == null) && (this.commandsForgotten > 0)) {
			this.commandsForgotten--;
		}
	}

	/** A reference kept between ticks is stale once its unit has died or been removed from the game. */
	boolean isGone(final CUnit unit) {
		return unit.isDead() || unit.isRemovedFromGame();
	}

	boolean isOurs(final CUnit unit) {
		return (unit.getPlayerIndex() == this.playerIndex) && !isGone(unit);
	}

	boolean isBuildJobWorker(final CUnit unit) {
		for (final AIBuildJob job : this.buildJobs) {
			if (job.getWorker() == unit) {
				return true;
			}
		}
		return false;
	}

	boolean isGuardCandidate(final CUnit unit) {
		return isOurs(unit) && !unit.isGuardPositionRemoved() && !unit.isBuilding() && !unit.isHidden() && !AIUnits.isWorkerType(unit)
				&& (unit.getUnitType().getMovementType() != PathingGrid.MovementType.DISABLED);
	}

	/**
	 * Workers and the units harvesting for us stay out of the captains, and a zeppelin while it carries a wave.
	 */
	boolean isArmyUnit(final CUnit unit) {
		return isGuardCandidate(unit) && !this.harvestJobs.containsKey(unit) && !isBuildJobWorker(unit)
				&& !this.ignoredUnits.contains(unit) && !AIZeppelins.isZeppelinBusy(this, unit);
	}

	boolean isEnemyPlayer(final int otherIndex) {
		if ((otherIndex == this.playerIndex) || this.player.hasAlliance(otherIndex, CAllianceType.PASSIVE)) {
			return false;
		}
		return (otherIndex < (this.simulation.getGameData().getMaxPlayers() - 4)) || this.simulation.isNeutralAggressive(otherIndex);
	}

	boolean isEnemy(final CUnit unit) {
		return !unit.isDead() && !unit.isHidden() && isEnemyPlayer(unit.getPlayerIndex());
	}

	boolean isOpponent(final int otherIndex) {
		if ((otherIndex >= (this.simulation.getGameData().getMaxPlayers() - 4)) || !isEnemyPlayer(otherIndex)) {
			return false;
		}
		final CPlayer other = this.simulation.getPlayer(otherIndex);
		return (other.getSlotState() == CPlayerSlotState.PLAYING)
				&& ((other.getController() == CMapControl.USER) || (other.getController() == CMapControl.COMPUTER));
	}

	public int getUnitCount(final int typeId, final boolean done) {
		return AIProduction.getUnitCount(this, typeId, done);
	}

	public int getTownUnitCount(final int typeId, final int town, final boolean done) {
		return AIProduction.countUnits(this, this.playerIndex, new War3ID(typeId), done, town);
	}

	/**
	 * Counts units of a type like the AI sees them: a structure being upgraded counts as its new type until done,
	 * queued units and heroes being revived count as not done, and so do the structures our workers are on
	 * their way to build.
	 */
	public int countUnits(final int ownerIndex, final War3ID id, final boolean done, final int town) {
		return AIProduction.countUnits(this, ownerIndex, id, done, town);
	}

	public AITown getTown(final int id) {
		return AITowns.getTown(this, id);
	}

	/**
	 * @return the id of the town nearest to the point within the town radius, or -1
	 */
	public int townOf(final float x, final float y) {
		return AITowns.townOf(this, x, y);
	}

	public boolean townHasMine(final int id) {
		return AITowns.townHasMine(this, id);
	}

	public boolean townHasHall(final int id) {
		return AITowns.townHasHall(this, id);
	}

	public int getMinesOwned() {
		return AITowns.getMinesOwned(this);
	}

	public int getGoldOwned() {
		return AITowns.getGoldOwned(this);
	}

	public int townWithMine() {
		return AITowns.townWithMine(this);
	}

	public int getNextExpansion() {
		return AITowns.getNextExpansion(this);
	}

	public CUnit getExpansionFoe() {
		return AITowns.getExpansionFoe(this);
	}

	public int getExpansionX() {
		return this.pendingExpansion == null ? -1 : (int) this.pendingExpansion.getX();
	}

	public int getExpansionY() {
		return this.pendingExpansion == null ? -1 : (int) this.pendingExpansion.getY();
	}

	public CUnit getExpansionPeon() {
		return AITowns.getExpansionPeon(this);
	}

	public boolean setExpansion(final CUnit peon, final int typeId) {
		return AITowns.setExpansion(this, peon, typeId);
	}

	public boolean setProduce(final int qty, final int typeIdValue, final int town) {
		return AIProduction.setProduce(this, qty, typeIdValue, town);
	}

	public int getUpgradeLevel(final int typeId) {
		return AIProduction.getUpgradeLevel(this, typeId);
	}

	public int getUpgradeGoldCost(final int typeId) {
		return AIProduction.getUpgradeGoldCost(this, typeId);
	}

	public int getUpgradeWoodCost(final int typeId) {
		return AIProduction.getUpgradeWoodCost(this, typeId);
	}

	public boolean setUpgrade(final int typeId) {
		return AIProduction.setUpgrade(this, typeId);
	}

	public void clearHarvestAI() {
		this.harvestRequests.clear();
		this.harvestPassPending = true;
		this.harvestCallTick = this.ticks;
	}

	public void harvestGold(final int town, final int peons) {
		AIHarvest.harvest(this, AIHarvest.GOLD, town, peons);
	}

	public void harvestWood(final int town, final int peons) {
		AIHarvest.harvest(this, AIHarvest.WOOD, town, peons);
	}

	public void stopGathering() {
		this.harvestRequests.clear();
		this.harvestPassPending = true;
		this.harvestCallTick = this.ticks;
		this.gatheringStopped = true;
	}

	public void addGuardPost(final int typeIdValue, final float x, final float y) {
		this.guardPosts.add(new AIGuardPost(new War3ID(typeIdValue), x, y));
	}

	/**
	 * Measured: moves nobody who already has a place, neither units from the start nor spare defenders, also when the
	 * post was added or vacated later. New units take their post without it.
	 */
	public void fillGuardPosts() {
		AIDefense.placeNewUnits(this);
	}

	public void returnGuardPosts() {
		AIDefense.returnGuardPosts(this);
	}

	public int getLevelingHeroId() {
		return this.levelingHero == null ? 0 : this.levelingHero.getTypeId().getValue();
	}

	public int getLevelingHeroLevel() {
		return this.levelingHeroLevel;
	}

	public void createCaptains() {
		if (this.towns.isEmpty()) {
			AITowns.initTowns(this);
		}
		else {
			AITowns.refreshTownsNow(this);
		}
		resetCaptainLocations();
	}

	public void resetCaptainLocations() {
		AIAttack.resetCaptainLocations(this);
	}

	public void setCaptainHome(final int which, final float x, final float y) {
		if ((which & ATTACK_CAPTAIN) != 0) {
			this.attackCaptain.setHome(x, y);
		}
		if ((which & DEFENSE_CAPTAIN) != 0) {
			this.defenseCaptain.setHome(x, y);
		}
	}

	public void shiftTownSpot(final float x, final float y) {
		setCaptainHome(ATTACK_CAPTAIN | DEFENSE_CAPTAIN, x, y);
	}

	public void teleportCaptain(final float x, final float y) {
		AIAttack.dropLostMembers(this);
		for (final CUnit unit : this.attackCaptain.getMembers()) {
			unit.setPointAndCheckUnstuck(x, y, this.simulation);
		}
	}

	public void initAssault() {
		this.attackCaptain.beginAssault();
	}

	public boolean addAssault(final int qty, final int typeIdValue) {
		return AIAttack.addAssault(this, qty, typeIdValue);
	}

	public boolean addDefenders(final int qty, final int typeIdValue) {
		return AIDefense.addDefenders(this, qty, typeIdValue);
	}

	public void removeInjuries() {
		AIAttack.removeInjuries(this);
	}

	public void removeSiege() {
		AIAttack.removeSiege(this);
	}

	public boolean isCaptainFull() {
		return AIAttack.isCaptainFull(this);
	}

	public boolean isCaptainEmpty() {
		AIAttack.pruneMembers(this);
		return this.attackCaptain.getMembers().isEmpty();
	}

	public int getCaptainGroupSize() {
		AIAttack.pruneMembers(this);
		return this.attackCaptain.getMembers().size();
	}

	public int getCaptainReadinessHP() {
		return AIAttack.getCaptainReadinessHP(this);
	}

	public int getCaptainReadinessMa() {
		return AIAttack.getCaptainReadinessMa(this);
	}

	public int getCaptainReadiness() {
		return getCaptainReadinessHP();
	}

	public boolean isCaptainRetreating() {
		return this.attackCaptain.isRetreating();
	}

	public boolean isCaptainAtGoal() {
		return AIAttack.isCaptainAtGoal(this);
	}

	public boolean isCaptainHome() {
		return AIAttack.isCaptainHome(this);
	}

	public boolean isCaptainInCombat(final boolean attackCaptain) {
		final boolean inCombat = AIAttack.isCaptainInCombat(this, attackCaptain);
		this.trace.combat(this.simulation.getGameTurnTick(), attackCaptain, inCombat);
		return inCombat;
	}

	public void attackMoveKill(final CUnit target) {
		this.suicideTarget = null;
		this.departTick = Integer.MIN_VALUE;
		this.trace.captainCommand(this.simulation.getGameTurnTick(), "attack-move-kill",
				target == null ? Float.NaN : target.getX(), target == null ? Float.NaN : target.getY(),
				target == null ? 0 : target.getHandleId());
		AIAttack.attackMoveKill(this, target);
	}

	public void attackMoveXY(final float x, final float y) {
		this.suicideTarget = null;
		this.departTick = Integer.MIN_VALUE;
		this.trace.captainCommand(this.simulation.getGameTurnTick(), "attack-move", x, y, 0);
		AIAttack.attackMoveXY(this, x, y);
	}

	public void captainGoHome() {
		this.suicideTarget = null;
		this.departTick = Integer.MIN_VALUE;
		this.trace.captainCommand(this.simulation.getGameTurnTick(), "go-home", this.attackCaptain.getHomeX(),
				this.attackCaptain.getHomeY(), 0);
		AIAttack.captainGoHome(this);
	}

	/**
	 * Measured: only a target unit is approached through the stage point (SuicidePlayer, AttackMoveKill); AttackMoveXY
	 * goes straight, on foot and in the air. The group moves on a few seconds after its first units get there, stragglers do not wait.
	 */
	public void setStagePoint(final float x, final float y) {
		this.stagePointSet = true;
		this.stageX = x;
		this.stageY = y;
	}

	public void purchaseZeppelin() {
		AIZeppelins.purchase(this);
	}

	/** Called by the shop that has just picked our hero as the one to buy there. */
	public void heroAtShop(final CUnit shop) {
		AIZeppelins.heroAtShop(this, shop);
	}

	public void loadZepWave(final int x, final int y) {
		AIZeppelins.loadZepWave(this, x, y);
	}

	public void clearCaptainTargets() {
		this.suicideTarget = null;
		this.departTick = Integer.MIN_VALUE;
		this.attackCaptain.clearGoal();
		this.attackCaptain.clearFight();
	}

	public boolean suicidePlayer(final CPlayer target, final boolean checkFull, final boolean buildings) {
		this.trace.captainCommand(this.simulation.getGameTurnTick(), buildings ? "suicide-buildings" : "suicide-player",
				Float.NaN, Float.NaN, target == null ? -1 : target.getId());
		return AIAttack.suicidePlayer(this, target, checkFull, buildings);
	}

	public void captainVs(final CPlayer target, final boolean buildings) {
		this.suicideTarget = null;
		this.departTick = Integer.MIN_VALUE;
		this.trace.captainCommand(this.simulation.getGameTurnTick(), buildings ? "captain-vs-buildings" : "captain-vs",
				Float.NaN, Float.NaN, target == null ? -1 : target.getId());
		AIAttack.captainVs(this, target, buildings);
	}

	public void suicideUnit(final int count, final int typeIdValue, final int targetPlayer) {
		AIAttack.suicideUnit(this, count, typeIdValue, targetPlayer);
	}

	public boolean isTownThreatened() {
		return this.threat != null;
	}

	public CUnit getCreepCamp(final int minLevel, final int maxLevel, final boolean flyersOk) {
		return AIMapKnowledge.getCreepCamp(this, minLevel, maxLevel, flyersOk);
	}

	public boolean creepsOnMap() {
		return AIMapKnowledge.creepsOnMap(this);
	}

	public void startGetEnemyBase() {
		this.enemyBase = AIMapKnowledge.findEnemyBase(this, -1);
		this.enemyBaseSearchTick = this.simulation.getGameTurnTick();
	}

	public void waitEnemyBase() {
		this.enemyBaseSearchTick = -1;
	}

	public CUnit getEnemyBase() {
		return AIMapKnowledge.getEnemyBase(this);
	}

	public CUnit getEnemyExpansion() {
		return AIMapKnowledge.getEnemyExpansion(this);
	}

	public int getEnemyPower() {
		return AIMapKnowledge.getEnemyPower(this);
	}

	/**
	 * Measured: only a script that watches mega targets gets one, and it is judged every ten seconds, the first time
	 * about ten seconds after the script starts.
	 */
	public CUnit getMegaTarget() {
		// Measured: a target that has died is still returned until the next judgement; only one removed from the game
		// is dropped at once.
		if ((this.megaTarget != null) && this.megaTarget.isRemovedFromGame()) {
			this.megaTarget = null;
		}
		return this.megaTarget;
	}

	public boolean isTowered(final CUnit target) {
		return AIMapKnowledge.isTowered(this, target);
	}

	public CUnit getBuilding(final CPlayer owner) {
		if (owner == null) {
			return null;
		}
		// Measured: the answers come newest building first, and one removed a moment ago is no longer given.
		CUnit newest = null;
		for (final CUnit unit : this.simulation.getUnits()) {
			if ((unit.getPlayerIndex() == owner.getId()) && !unit.isDead() && unit.isBuilding()
					&& !this.simulation.isRemovalPending(unit)) {
				newest = unit;
			}
		}
		return newest;
	}

	public void setAllianceTarget(final CUnit target) {
		this.allianceTarget = target;
	}

	public CUnit getOwnAllianceTarget() {
		if ((this.allianceTarget != null) && isGone(this.allianceTarget)) {
			this.allianceTarget = null;
		}
		return this.allianceTarget;
	}

	public boolean mergeUnits(final int qty, final int typeA, final int typeB, final int result) {
		return AIProduction.mergeUnits(this, qty, typeA, typeB, result);
	}

	public boolean convertUnits(final int qty, final int typeIdValue) {
		return AIProduction.convertUnits(this, qty, typeIdValue);
	}

	public void unsummon(final CUnit building) {
		AIProduction.unsummon(this, building);
	}
}
