package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.badlogic.gdx.utils.IntMap;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;

/**
 * The minions of the Hero Arena scheme: units of the player that a skill of the hero made (summons, illusions and
 * clones), units the player hired at a camp or a tavern, and units that a spell of its own units took (Charm,
 * Possession, Control Magic) or raised (Animate Dead), for as long as they stay its own. Every few steps of the game they think by
 * {@link ArenaMinionRules} and get what follows as ordinary orders of the player, given through the same listener a
 * click gives them through; the simulation itself does nothing of its own for them. The player may give one an order
 * by hand (dragging from its button, or selecting it); it keeps to that until the order is done and then thinks again.
 * Units the player trained or had from the start are no minions.
 */
final class ArenaMinions {
	/** A minion made by a skill of the hero: a summon. */
	static final int SUMMON = 0;
	/** An illusion or a clone of the hero. */
	static final int CLONE = 1;
	/** A unit the player hired. */
	static final int HIRED = 2;
	/** A unit a spell of the player's own units took (Charm, Possession, Control Magic) or raised (Animate Dead); a script's gift is none. */
	static final int TAKEN = 3;

	/** How long after the hero's own order a new unit near it still counts as made by it, in simulation steps. */
	static final int CAST_STEPS = 80;
	/** How near the hero a unit made by its cast appears, in map units. */
	static final float CAST_REACH = 1200f;
	/** How near a camp or a tavern a hired unit appears, in map units. */
	static final float SHOP_REACH = 900f;
	/** An order given by hand is waited for this long before it counts as done, in simulation steps. */
	static final int MANUAL_GRACE_STEPS = 10;
	/** An order given by hand is let go of after this long at the latest, in simulation steps. */
	static final int MANUAL_MAX_STEPS = 600;
	/** Allied soldiers this far inside a tower's range take its shots. */
	static final float COVER_MARGIN = 150f;
	/** A step long before the game began, so that differences to it never overflow. */
	private static final int NEVER = -1_000_000;
	private static final int MAX_TOWERS = 16;
	private static final int MAX_ORDERS = 48;
	private static final int MANUAL_NONE = 0;
	private static final int MANUAL_ATTACK = 1;
	private static final int MANUAL_MOVE = 2;
	private static final int MANUAL_OTHER = 3;
	private static final int SEEN_ALIVE = 0;
	private static final int SEEN_DEAD = 1;
	/** Alive again after being a corpse of the player's without being raised: Resurrection, which gives back its own. */
	private static final int SEEN_REVIVED = 2;

	/** One minion and what it keeps between thinks. */
	static final class Minion {
		CUnit unit;
		int kind;
		/** The hero's skill that made it, null when no skill did (hired, an item, a script). */
		War3ID skill;
		final ArenaMinionRules.State state = new ArenaMinionRules.State();
		int manual;
		int manualTarget;
		int manualSince;
		boolean seenThisThink;
		/**
		 * Left where the player's own order ended: it stays there until the hero stands right by it, instead of
		 * walking back after the hero.
		 */
		boolean parked;
		/** Sent back to the hero by the player: it walks to its place by the hero whatever the leash. */
		boolean recalled;
		/** Where it was last sent to stand by the hero, valid while {@link #hasSlot}. */
		boolean hasSlot;
		float slotX;
		float slotY;
		int slotStep;
	}

	/** The minions behind one button: those of one skill, or those of one unit type without a skill. */
	static final class Group {
		War3ID skill;
		War3ID type;
		final List<CUnit> units = new ArrayList<>();

		CUnit first() {
			return this.units.isEmpty() ? null : this.units.get(0);
		}
	}

	interface Host {
		CSimulation simulation();

		CPlayer localPlayer();

		CPlayerUnitOrderListener orders();

		/** Runs the action while the simulation makes no step. */
		void held(Runnable action);
	}

	/** The orders a think came to, waiting for the interface thread to give them. */
	static final class OrderQueue {
		static final class Order {
			int unit;
			int ability;
			int order;
			int target;
			float x;
			float y;
			boolean point;
		}

		private final Order[] ring = new Order[MAX_ORDERS * 2];
		private int head;
		private int size;

		OrderQueue() {
			for (int i = 0; i < this.ring.length; i++) {
				this.ring[i] = new Order();
			}
		}

		synchronized boolean add(final int unit, final int ability, final int order, final int target, final float x,
				final float y, final boolean point) {
			if (this.size >= this.ring.length) {
				return false;
			}
			final Order slot = this.ring[(this.head + this.size) % this.ring.length];
			slot.unit = unit;
			slot.ability = ability;
			slot.order = order;
			slot.target = target;
			slot.x = x;
			slot.y = y;
			slot.point = point;
			this.size++;
			return true;
		}

		/** Takes the oldest order into {@code out}; false when none waits. */
		synchronized boolean poll(final Order out) {
			if (this.size == 0) {
				return false;
			}
			final Order slot = this.ring[this.head];
			out.unit = slot.unit;
			out.ability = slot.ability;
			out.order = slot.order;
			out.target = slot.target;
			out.x = slot.x;
			out.y = slot.y;
			out.point = slot.point;
			this.head = (this.head + 1) % this.ring.length;
			this.size--;
			return true;
		}

		synchronized void clear() {
			this.size = 0;
		}
	}

	private final Host host;
	private final IntMap<Minion> minions = new IntMap<>();
	private final List<Minion> pool = new ArrayList<>();
	private final List<Minion> order = new ArrayList<>();
	private final Map<War3ID, War3ID[]> skillUnits = new HashMap<>();
	private final ArenaMinionRules.Seen seen = new ArenaMinionRules.Seen();
	private final float[] towerX = new float[MAX_TOWERS];
	private final float[] towerY = new float[MAX_TOWERS];
	private final float[] towerRange = new float[MAX_TOWERS];
	private final int[] towerTarget = new int[MAX_TOWERS];
	private final boolean[] towerCovered = new boolean[MAX_TOWERS];
	private int towers;
	private final OrderQueue queued = new OrderQueue();
	private final OrderQueue.Order next = new OrderQueue.Order();
	private final float[] slotTemp = new float[2];
	private int[] selectedHandles = new int[0];
	private int selectedCount;
	private final List<Group> skillGroups = new ArrayList<>();
	private final List<Group> extraGroups = new ArrayList<>();
	private final List<Group> groupPool = new ArrayList<>();
	private Supplier<CUnit> heroSource;
	private CUnit hero;
	/** The hero the minions follow when the player has chosen a copy of it, which they must not follow instead. */
	private CUnit anchor;
	private int lock;
	private int lockSerial;
	private int lastThink = NEVER;
	/**
	 * The player's units seen at the last think: the step they were last seen at and what they were then (alive, a
	 * corpse, or revived without being raised). Handle ids are given again after a unit is gone, so only the unit itself
	 * tells a unit that appeared since.
	 */
	private final Map<CUnit, int[]> ownSeen = new IdentityHashMap<>();
	private boolean firstThink = true;
	private War3ID castSkill;
	private War3ID castType;
	private int castStep = NEVER;
	private boolean ownOrder;
	private int version;
	/** What the player chose; written by the interface thread, read once at the start of each think. */
	private volatile ArenaSettings settings = ArenaSettings.DEFAULTS;
	private ArenaSettings current = ArenaSettings.DEFAULTS;

	ArenaMinions(final Host host) {
		this.host = host;
	}

	/** The player's Hero Arena settings; they take effect at the next think. */
	void setSettings(final ArenaSettings settings) {
		this.settings = settings;
	}

	/** The scheme was left or the hero changed for good: everything is forgotten and thought anew. */
	void reset() {
		for (final Minion minion : this.minions.values()) {
			this.pool.add(minion);
		}
		this.minions.clear();
		this.order.clear();
		this.queued.clear();
		clearGroups();
		this.lastThink = NEVER;
		this.anchor = null;
		this.ownSeen.clear();
		this.firstThink = true;
		this.castSkill = null;
		this.castType = null;
		this.castStep = NEVER;
		this.version++;
	}

	/** Changes whenever the buttons the minions give may change. */
	int version() {
		return this.version;
	}

	/**
	 * The player double tapped the group's button: its minions stop being left where they are and walk back to their
	 * places by the hero.
	 */
	void recall(final Group group) {
		if (group == null) {
			return;
		}
		for (int i = 0; i < group.units.size(); i++) {
			final Minion minion = minion(group.units.get(i));
			if (minion != null) {
				minion.parked = false;
				minion.manual = MANUAL_NONE;
				minion.recalled = true;
				minion.hasSlot = false;
				minion.state.clear();
				TouchInputRouter.debug("arena minion " + minion.unit.getHandleId() + ": recalled");
			}
		}
		this.lastThink = NEVER;
	}

	/** The groups of the skills: the hero's skill buttons with living minions behind them. */
	List<Group> skillGroups() {
		return this.skillGroups;
	}

	/** The minions no skill made (hired ones, an item's), one group a unit type, each with a button of its own. */
	List<Group> extraGroups() {
		return this.extraGroups;
	}

	/** The group of the skill, or null when the skill has no living minion. */
	Group groupOf(final War3ID skill) {
		if (skill == null) {
			return null;
		}
		for (int i = 0; i < this.skillGroups.size(); i++) {
			final Group group = this.skillGroups.get(i);
			if (skill.equals(group.skill) && !group.units.isEmpty()) {
				return group;
			}
		}
		return null;
	}

	/** The group of minions of the unit type that no skill made, or null when none of them lives. */
	Group extraGroupOf(final War3ID type) {
		if (type == null) {
			return null;
		}
		for (int i = 0; i < this.extraGroups.size(); i++) {
			final Group group = this.extraGroups.get(i);
			if (type.equals(group.type) && !group.units.isEmpty()) {
				return group;
			}
		}
		return null;
	}

	/**
	 * Writes the buttons' data into the frame. Runs on the thread that runs the steps, between two of them: the groups
	 * change only while the simulation is held, so what it reads here is never half made.
	 */
	void publish(final CSimulation game, final ArenaHudModel model) {
		model.skillGroupCount = 0;
		for (int i = 0; (i < this.skillGroups.size()) && (i < ArenaHudModel.MAX_GROUPS); i++) {
			final Group group = this.skillGroups.get(i);
			final int at = model.skillGroupCount++;
			model.skillGroupSkill[at] = group.skill;
			model.skillGroupCountOf[at] = group.units.size();
		}
		model.typeGroupCount = 0;
		for (int i = 0; (i < this.extraGroups.size()) && (i < ArenaHudModel.MAX_GROUPS); i++) {
			final Group group = this.extraGroups.get(i);
			final int at = model.typeGroupCount++;
			final CUnit first = group.first();
			model.typeGroupType[at] = group.type;
			model.typeGroupName[at] = first == null ? null : first.getUnitType().getName();
			model.typeGroupCountOf[at] = group.units.size();
			float life = 1;
			for (int u = 0; u < group.units.size(); u++) {
				final CUnit unit = group.units.get(u);
				life = Math.min(life, unit.getLife() / Math.max(1f, unit.getMaximumLife()));
				if (u < ArenaHudModel.MAX_GROUP_UNITS) {
					model.typeGroupUnits[at][u] = unit.getHandleId();
				}
			}
			model.typeGroupLife[at] = life;
		}
		model.minionVersion = this.version;
	}

	/** The minion of the unit, null for a unit that is none. */
	Minion minion(final CUnit unit) {
		final Minion minion = unit == null ? null : this.minions.get(unit.getHandleId());
		return (minion != null) && (minion.unit == unit) ? minion : null;
	}

	/**
	 * An order went out for a unit of the player. The hero's own order tells which skill or item a unit appearing next
	 * came of; an order the player gave a minion by hand keeps it from thinking until the order is done.
	 */
	void ordered(final int unitHandleId, final int abilityHandleId, final int orderId) {
		if (this.ownOrder) {
			return;
		}
		orderedByPlayer(unitHandleId, abilityHandleId, orderId);
	}

	/** Whether the order being given now is one of the minions' own, which {@link #ordered} leaves out. */
	boolean isGivingOwnOrders() {
		return this.ownOrder;
	}

	/** {@link #ordered} for an order the player gave; the caller has left the minions' own out. */
	void orderedByPlayer(final int unitHandleId, final int abilityHandleId, final int orderId) {
		final CSimulation game = this.host.simulation();
		if ((this.hero != null) && (this.hero.getHandleId() == unitHandleId)) {
			// Only a spell or an item makes units; a walk or an attack given meanwhile must not take the credit.
			final War3ID skill = heroSkillOf(this.hero, abilityHandleId);
			if ((skill != null) || isItemUse(orderId)) {
				this.castSkill = skill;
				this.castType = null;
				this.castStep = game.getGameTurnTick();
			}
			return;
		}
		final Minion minion = this.minions.get(unitHandleId);
		if (minion != null) {
			minion.manual = MANUAL_OTHER;
			minion.manualTarget = 0;
			minion.manualSince = game.getGameTurnTick();
		}
	}

	private static boolean isItemUse(final int orderId) {
		return ((orderId >= OrderIds.itemUseFirst(false)) && (orderId <= OrderIds.itemUseLast(false)))
				|| ((orderId >= OrderIds.itemUseFirst(true)) && (orderId <= OrderIds.itemUseLast(true)));
	}

	/** The skill of the hero the ability is, null for anything else (an item, the hero's learning, a command). */
	private static War3ID heroSkillOf(final CUnit hero, final int abilityHandleId) {
		final CAbilityHero heroData = hero.getHeroData();
		if (heroData == null) {
			return null;
		}
		for (final CAbility ability : hero.getAbilities()) {
			if (ability.getHandleId() == abilityHandleId) {
				final War3ID alias = ability.getAlias();
				return heroData.getCurrentSkills(hero).contains(alias) ? alias : null;
			}
		}
		return null;
	}

	/**
	 * Simulation thread, between two steps (the thread that makes the frames): every few steps of the game the minions
	 * think. The orders that follow wait in a queue for the interface thread, which gives them through the order
	 * listener of the player as a click would.
	 *
	 * @param lockTarget the hero's locked target, 0 for none
	 * @param lockSerial the serial of the locked target, which tells it from a later unit with its handle
	 * @param selected the handles of the units the player has selected
	 */
	void think(final CSimulation game, final Supplier<CUnit> heroSource, final int lockTarget, final int lockSerial,
			final int[] selected, final int selectedCount) {
		final int step = game.getGameTurnTick();
		if ((step >= this.lastThink) && ((step - this.lastThink) < ArenaMinionRules.THINK_STEPS)) {
			return;
		}
		this.lastThink = step;
		this.heroSource = heroSource;
		this.lock = lockTarget;
		this.lockSerial = lockSerial;
		this.selectedHandles = selected;
		this.selectedCount = selectedCount;
		thinkNow();
	}

	/** Interface thread: gives the orders the thinks came to, with no hold on the simulation. */
	void giveQueued(final CPlayerUnitOrderListener orders) {
		if (orders == null) {
			this.queued.clear();
			return;
		}
		while (this.queued.poll(this.next)) {
			final OrderQueue.Order order = this.next;
			issue(orders, order.unit, order.ability, order.order, order.target, order.x, order.y, order.point);
		}
	}

	private boolean isSelected(final CUnit unit) {
		final int handle = unit.getHandleId();
		for (int i = 0; i < this.selectedCount; i++) {
			if (this.selectedHandles[i] == handle) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The hero the minions follow. The scheme acts for the hero the player selected alone last, a copy of the hero as
	 * well; the minions would then follow that copy, and the original with the other copies would turn into minions of
	 * it. They keep to the hero the copy is of, as long as it lives.
	 */
	private CUnit followed(final CUnit chosen) {
		if ((chosen == null) || (minion(chosen) == null)) {
			this.anchor = chosen;
			return chosen;
		}
		final CUnit anchor = this.anchor;
		if ((anchor != null) && (anchor != chosen) && !anchor.isDead() && !anchor.isHidden()
				&& (minion(anchor) == null)
				&& (anchor.getPlayerIndex() == this.host.localPlayer().getId())) {
			return anchor;
		}
		return chosen;
	}

	/** Reads the simulation; runs between two steps. */
	private void thinkNow() {
		final CSimulation game = this.host.simulation();
		final int step = game.getGameTurnTick();
		final CPlayer player = this.host.localPlayer();
		this.current = this.settings;
		final CUnit hero = followed(this.heroSource.get());
		this.hero = hero;
		final boolean heroAlive = (hero != null) && !hero.isDead() && !hero.isHidden();
		for (int i = 0; i < this.order.size(); i++) {
			this.order.get(i).seenThisThink = false;
		}
		this.towers = 0;
		int attacker = 0;
		float attackerDistance = Float.MAX_VALUE;
		int ownCount = 0;
		final List<CUnit> units = game.getUnits();
		for (int i = 0; i < units.size(); i++) {
			final CUnit unit = units.get(i);
			final int handle = unit.getHandleId();
			if (unit.isDead()) {
				if (unit.getPlayerIndex() == player.getId()) {
					// A corpse of the player's is kept in sight, so that a unit coming back from it is not taken for a
					// new one.
					int[] seenAt = this.ownSeen.get(unit);
					if (seenAt == null) {
						seenAt = new int[2];
						this.ownSeen.put(unit, seenAt);
					}
					seenAt[0] = step;
					seenAt[1] = SEEN_DEAD;
					ownCount++;
				}
				continue;
			}
			if (unit.getPlayerIndex() == player.getId()) {
				int[] seenAt = this.ownSeen.get(unit);
				final boolean isNew = seenAt == null;
				final boolean wasDead = !isNew && (seenAt[1] == SEEN_DEAD);
				if (isNew) {
					seenAt = new int[2];
					this.ownSeen.put(unit, seenAt);
				}
				else if (wasDead && !unit.isAnimatedCorpse()) {
					seenAt[1] = SEEN_REVIVED;
				}
				else if (wasDead) {
					seenAt[1] = SEEN_ALIVE;
				}
				seenAt[0] = step;
				ownCount++;
				final boolean taken = !this.firstThink && ArenaMinionRules.takenOver(isNew,
						unit.getSpellOwnerChangeStep() < 0 ? -1 : step - unit.getSpellOwnerChangeStep(), wasDead && unit.isAnimatedCorpse(), seenAt[1] == SEEN_REVIVED);
				Minion minion = this.minions.get(handle);
				if ((minion != null) && (minion.unit != unit)) {
					drop(this.order.indexOf(minion));
					minion = null;
				}
				// A revived unit is a hero come back from the altar, none of the minions, except a copy of the hero that
				// the map revives together with it (Meepo's).
				if ((minion == null) && heroAlive && (unit != hero)
						&& ((seenAt[1] != SEEN_REVIVED) || isHeroCopy(hero, unit))) {
					minion = classify(game, player, hero, unit, !this.firstThink && isNew, taken, step);
				}
				if (minion != null) {
					minion.seenThisThink = true;
				}
				continue;
			}
			if (!heroAlive || unit.isUnitAlly(player)) {
				continue;
			}
			final float heroDistance = (float) hero.distance(unit.getX(), unit.getY());
			if (unit.isBuilding()) {
				final float range = attackRange(unit);
				if ((range > 0) && (this.towers < MAX_TOWERS)
						&& (heroDistance <= (range + ArenaMinionRules.radius(attackRange(hero), this.current.attackReachScale()) + 1500))) {
					this.towerX[this.towers] = unit.getX();
					this.towerY[this.towers] = unit.getY();
					this.towerRange[this.towers] = range;
					this.towerTarget[this.towers] = targetOf(unit);
					this.towerCovered[this.towers] = false;
					this.towers++;
				}
			}
			if ((targetOf(unit) == hero.getHandleId()) && (heroDistance < attackerDistance)) {
				attacker = handle;
				attackerDistance = heroDistance;
			}
		}
		if (this.ownSeen.size() > ownCount) {
			for (final Iterator<int[]> seen = this.ownSeen.values().iterator(); seen.hasNext();) {
				if (seen.next()[0] != step) {
					seen.remove();
				}
			}
		}
		// Units the player has when the hero is first there are not new, whenever the map made them.
		this.firstThink &= !heroAlive;
		dropGone();
		if ((this.towers > 0) && this.current.active(ArenaSetting.MINION_TOWER_AVOID)) {
			findCover(units, player);
		}
		if (heroAlive) {
			final float radius = ArenaMinionRules.radius(attackRange(hero), this.current.attackReachScale());
			final float back = ArenaMinionRules.back(game.getGameplayConstants().getFollowRange(), radius);
			final CUnit locked = this.lock == 0 ? null : game.getUnit(this.lock);
			final CUnit lockUnit = (locked != null) && (locked.getCreationSerial() == this.lockSerial) ? locked : null;
			final CUnit attackerUnit = attacker == 0 ? null : game.getUnit(attacker);
			for (int i = 0; i < this.order.size(); i++) {
				think(game, player, this.order.get(i), i, hero, radius, back, lockUnit, attackerUnit, step);
			}
		}
		else {
			for (int i = 0; i < this.order.size(); i++) {
				this.order.get(i).state.clear();
			}
		}
		rebuildGroups();
	}

	private void think(final CSimulation game, final CPlayer player, final Minion minion, final int ordinal,
			final CUnit hero, final float radius, final float back, final CUnit lockUnit, final CUnit attackerUnit,
			final int step) {
		final CUnit unit = minion.unit;
		if (unit == hero) {
			return;
		}
		if (minion.manual != MANUAL_NONE) {
			if (!manualDone(game, minion, step)) {
				return;
			}
			TouchInputRouter.debug("arena minion " + unit.getHandleId() + ": hand order done, parked");
			minion.manual = MANUAL_NONE;
			minion.parked = true;
			minion.hasSlot = false;
		}
		if (!followsKind(minion.kind)) {
			return;
		}
		if (isSelected(unit) || unit.isHidden() || isCasting(unit)) {
			return;
		}
		final float followScale = this.current.followScale();
		if (minion.parked) {
			final float reach = ArenaFollowSlots.gap(hero.getUnitType().getCollisionSize(),
					unit.getUnitType().getCollisionSize(), followScale) + ArenaFollowSlots.PICKUP;
			if (distanceBetween(hero, unit) > reach) {
				letPast(minion, hero, step);
				return;
			}
			TouchInputRouter.debug("arena minion " + unit.getHandleId() + ": hero is by it, follows again");
			minion.parked = false;
		}
		final ArenaMinionRules.Seen seen = this.seen;
		seen.clear();
		seen.hero = true;
		seen.heroDistance = (float) unit.distance(hero.getX(), hero.getY());
		seen.radius = radius;
		seen.back = back;
		final boolean fights = this.current.active(ArenaSetting.MINION_ATTACK);
		final boolean avoidsTowers = this.current.active(ArenaSetting.MINION_TOWER_AVOID);
		if (fights && (lockUnit != null) && canAttack(game, player, unit, lockUnit)) {
			seen.lock = lockUnit.getHandleId();
			seen.lockDistance = (float) hero.distance(lockUnit.getX(), lockUnit.getY());
			seen.lockUncovered = avoidsTowers && uncovered(lockUnit);
		}
		if (fights && (attackerUnit != null) && canAttack(game, player, unit, attackerUnit)) {
			seen.attacker = attackerUnit.getHandleId();
			seen.attackerDistance = (float) hero.distance(attackerUnit.getX(), attackerUnit.getY());
			seen.attackerUncovered = avoidsTowers && uncovered(attackerUnit);
		}
		for (int t = 0; avoidsTowers && (t < this.towers); t++) {
			if (this.towerTarget[t] == unit.getHandleId()) {
				seen.towerOnMinion = true;
			}
		}
		final ArenaMinionRules.Act act = ArenaMinionRules.decide(seen, minion.state, step);
		switch (act) {
		case FOLLOW:
			follow(minion, ordinal, hero, step);
			break;
		case ATTACK:
			if (!runs(game, unit, OrderIds.attack, seen.chosen) && (targetOf(unit) != seen.chosen)) {
				queue(unit, OrderIds.attack, seen.chosen);
			}
			break;
		default:
			break;
		}
	}

	/** Whether the player lets the minions of this kind follow the hero and fight beside it. */
	private boolean followsKind(final int kind) {
		final ArenaSettings chosen = this.current;
		if (!chosen.on(ArenaSetting.MINION_FOLLOW)) {
			return false;
		}
		switch (kind) {
		case SUMMON:
			return chosen.on(ArenaSetting.FOLLOW_SUMMONS);
		case CLONE:
			return chosen.on(ArenaSetting.FOLLOW_CLONES);
		default:
			return chosen.on(ArenaSetting.FOLLOW_HIRED);
		}
	}

	/**
	 * Keeps the minion by the hero without crowding it: a minion near enough stays where it is, one farther than the
	 * leash (or one the hero walks into) walks to a place beside the hero, not to the hero itself.
	 */
	private void follow(final Minion minion, final int ordinal, final CUnit hero, final int step) {
		final CUnit unit = minion.unit;
		if (unit.getFirstAbilityOfType(CAbilityMove.class) == null) {
			return;
		}
		final float heroCollision = hero.getUnitType().getCollisionSize();
		final float collision = unit.getUnitType().getCollisionSize();
		final float followScale = this.current.followScale();
		final float gap = ArenaFollowSlots.gap(heroCollision, collision, followScale);
		final float distance = (float) Math.hypot(unit.getX() - hero.getX(), unit.getY() - hero.getY());
		final boolean heroWalks = walks(hero);
		final float facing = heading(hero);
		final ArenaMinionRules.State state = minion.state;
		final boolean urgent = (state.returningSince >= 0) || (step < state.retreatUntil);
		final boolean near = distance <= (gap + (minion.recalled ? ArenaFollowSlots.LEASH * followScale * 0.5f : ArenaFollowSlots.PICKUP));
		final boolean far = (urgent || minion.recalled) ? !near : ArenaFollowSlots.beyondLeash(distance, gap, followScale);
		if (near) {
			minion.recalled = false;
		}
		final boolean inLane = heroWalks && ArenaFollowSlots.inLane(hero.getX(), hero.getY(), facing, unit.getX(),
				unit.getY(), heroCollision, collision);
		if (!far && !inLane) {
			return;
		}
		ArenaFollowSlots.slot(hero.getX(), hero.getY(), facing, heroWalks, unit.getX(), unit.getY(), gap, ordinal,
				followScale, this.slotTemp);
		final boolean walking = walks(unit);
		if (ArenaFollowSlots.keepsOrder(minion.hasSlot,
				(float) Math.hypot(this.slotTemp[0] - minion.slotX, this.slotTemp[1] - minion.slotY), inLane, walking,
				step - minion.slotStep,
				(float) Math.hypot(this.slotTemp[0] - unit.getX(), this.slotTemp[1] - unit.getY()))) {
			return;
		}
		minion.slotStep = step;
		minion.hasSlot = true;
		minion.slotX = this.slotTemp[0];
		minion.slotY = this.slotTemp[1];
		queue(unit, OrderIds.move, 0, minion.slotX, minion.slotY, true);
	}

	private static boolean walks(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return (behavior != null) && (behavior.getBehaviorCategory() == CBehaviorCategory.MOVEMENT);
	}

	/** Where the hero looks, or, when it walks, is going, in radians. */
	private static float heading(final CUnit hero) {
		final CBehavior behavior = hero.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			// The body turns slowly after the order; the lane is where the hero is going, not where it still looks.
			final AbilityTarget goal = ((CBehaviorMove) behavior).getTarget();
			if ((goal != null) && (Math.hypot(goal.getX() - hero.getX(), goal.getY() - hero.getY()) > 1)) {
				return (float) Math.atan2(goal.getY() - hero.getY(), goal.getX() - hero.getX());
			}
		}
		return (float) Math.toRadians(hero.getFacing());
	}

	/** A minion standing idle where the player placed it steps out of the way of the hero, and stays there. */
	private void letPast(final Minion minion, final CUnit hero, final int step) {
		final CUnit unit = minion.unit;
		final CBehavior behavior = unit.getCurrentBehavior();
		if (!walks(hero) || ((behavior != null) && (behavior != unit.getStopBehavior()))
				|| (minion.hasSlot && ((step - minion.slotStep) < ArenaFollowSlots.REORDER_STEPS))) {
			return;
		}
		final float facing = heading(hero);
		final float heroCollision = hero.getUnitType().getCollisionSize();
		final float collision = unit.getUnitType().getCollisionSize();
		if (!ArenaFollowSlots.inLane(hero.getX(), hero.getY(), facing, unit.getX(), unit.getY(), heroCollision,
				collision)) {
			return;
		}
		ArenaFollowSlots.besideLane(hero.getX(), hero.getY(), facing, unit.getX(), unit.getY(), heroCollision, collision,
				this.slotTemp);
		minion.slotStep = step;
		minion.hasSlot = true;
		minion.slotX = this.slotTemp[0];
		minion.slotY = this.slotTemp[1];
		queue(unit, OrderIds.move, 0, minion.slotX, minion.slotY, true);
	}

	private static float distanceBetween(final CUnit a, final CUnit b) {
		return (float) Math.hypot(a.getX() - b.getX(), a.getY() - b.getY());
	}

	private void queue(final CUnit unit, final int orderId, final int target) {
		queue(unit, orderId, target, 0, 0, false);
	}

	private void queue(final CUnit unit, final int orderId, final int target, final float x, final float y,
			final boolean point) {
		final int ability = abilityFor(unit, orderId);
		if (ability != 0) {
			this.queued.add(unit.getHandleId(), ability, orderId, target, x, y, point);
		}
	}

	/** The ability of the unit an attack or a walk goes through, 0 for a unit that has none. */
	private static int abilityFor(final CUnit unit, final int orderId) {
		if (orderId == OrderIds.attack) {
			final CAbilityAttack attack = unit.getFirstAbilityOfType(CAbilityAttack.class);
			return attack == null ? 0 : attack.getHandleId();
		}
		final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
		return move == null ? 0 : move.getHandleId();
	}

	/**
	 * Gives one minion an order as a click would: an attack on a unit, a walk after a unit, or a walk to a point.
	 *
	 * @return whether it went out
	 */
	private boolean give(final CPlayerUnitOrderListener orders, final CUnit unit, final int orderId,
			final int target, final float x, final float y, final boolean point) {
		if ((unit == null) || unit.isDead()) {
			return false;
		}
		final int ability = abilityFor(unit, orderId);
		if (ability == 0) {
			return false;
		}
		issue(orders, unit.getHandleId(), ability, orderId, target, x, y, point);
		return true;
	}

	private static void issue(final CPlayerUnitOrderListener orders, final int unit, final int ability,
			final int orderId, final int target, final float x, final float y, final boolean point) {
		if (orderId == OrderIds.attack) {
			TouchInputRouter.debug("arena minion " + unit + ": attack " + target);
			orders.issueTargetOrder(unit, ability, OrderIds.attack, target, false);
		}
		else if (point) {
			TouchInputRouter.debug("arena minion " + unit + ": move to " + Math.round(x) + "," + Math.round(y));
			orders.issuePointOrder(unit, ability, OrderIds.move, x, y, false);
		}
		else {
			TouchInputRouter.debug("arena minion " + unit + ": follow " + target);
			orders.issueTargetOrder(unit, ability, OrderIds.move, target, false);
		}
	}

	/**
	 * The player dragged from a minion button: every minion of the group attacks the enemy or the destructable (a gate)
	 * its attack can hit, or walks to the point when no enemy was under the finger. They keep to that until it is done
	 * and then think again.
	 */
	void command(final Group group, final CWidget enemy, final float x, final float y) {
		this.host.held(() -> commandHeld(group, enemy, x, y));
	}

	private void commandHeld(final Group group, final CWidget enemy, final float x, final float y) {
		final CPlayerUnitOrderListener orders = this.host.orders();
		if ((group == null) || (orders == null)) {
			return;
		}
		final int step = this.host.simulation().getGameTurnTick();
		this.ownOrder = true;
		try {
			for (int i = 0; i < group.units.size(); i++) {
				final CUnit unit = group.units.get(i);
				final Minion minion = minion(unit);
				final boolean attack = (enemy != null) && (unit.getFirstAbilityOfType(CAbilityAttack.class) != null)
						&& ((enemy instanceof CUnit) || attacks(this.host.simulation(), unit, enemy));
				final boolean given = attack ? give(orders, unit, OrderIds.attack, enemy.getHandleId(), 0, 0, false)
						: give(orders, unit, OrderIds.move, 0, x, y, true);
				if (given && (minion != null)) {
					minion.manual = attack ? MANUAL_ATTACK : MANUAL_MOVE;
					minion.manualTarget = attack ? enemy.getHandleId() : 0;
					minion.manualSince = step;
					minion.state.clear();
				}
			}
		}
		finally {
			this.ownOrder = false;
		}
	}

	/** Whether the order given by hand is done: the target is gone, the walk ended, or the unit idles. */
	private static boolean manualDone(final CSimulation game, final Minion minion, final int step) {
		final int age = step - minion.manualSince;
		if (age < MANUAL_GRACE_STEPS) {
			return false;
		}
		if (age >= MANUAL_MAX_STEPS) {
			return true;
		}
		final CUnit unit = minion.unit;
		final CBehavior behavior = unit.getCurrentBehavior();
		if ((behavior == null) || (behavior == unit.getStopBehavior())) {
			return true;
		}
		switch (minion.manual) {
		case MANUAL_ATTACK: {
			final CWidget target = game.getWidget(minion.manualTarget);
			return (target == null) || target.isDead() || (widgetTargetOf(unit) != minion.manualTarget);
		}
		case MANUAL_MOVE:
			return behavior.getBehaviorCategory() != CBehaviorCategory.MOVEMENT;
		default:
			return false;
		}
	}

	/** Whether the unit is a hero of the hero's own type, or of a type that bears its name. */
	private static boolean isHeroCopy(final CUnit hero, final CUnit unit) {
		return unit.isHero() && (unit.getTypeId().equals(hero.getTypeId())
				|| ((unit.getUnitType().getName() != null)
						&& unit.getUnitType().getName().equals(hero.getUnitType().getName())));
	}

	/** Makes a minion of a unit of the player seen for the first time, or returns null for a unit that is none. */
	private Minion classify(final CSimulation game, final CPlayer player, final CUnit hero, final CUnit unit,
			final boolean isNew, final boolean taken, final int step) {
		if (unit.isBuilding() || (unit.getFirstAbilityOfType(CAbilityMove.class) == null)
				|| (attackRange(unit) <= 0)) {
			return null;
		}
		// A map may make the copies of a hero (Meepo's) as a unit type of their own that bears the hero's name.
		final boolean sameHero = isHeroCopy(hero, unit);
		// A cast takes the credit for one unit type only, so that units a script makes about the same time are not
		// taken for its summons.
		final boolean recentCast = isNew && ((step - this.castStep) <= CAST_STEPS)
				&& (hero.distance(unit.getX(), unit.getY()) <= CAST_REACH)
				&& ((this.castType == null) || this.castType.equals(unit.getTypeId()));
		final War3ID cast = recentCast ? this.castSkill : null;
		int kind;
		War3ID skill = null;
		if (unit.isIllusion() || sameHero) {
			kind = CLONE;
			skill = cast != null ? cast : mirrorSkill(game, hero);
			if (recentCast) {
				this.castType = unit.getTypeId();
			}
		}
		else if (taken && !unit.isHero()) {
			kind = TAKEN;
		}
		else if ((skill = dataSkill(game, hero, unit.getTypeId())) != null) {
			kind = SUMMON;
			if (recentCast && skill.equals(this.castSkill)) {
				this.castType = unit.getTypeId();
			}
		}
		else if (unit.isHero()) {
			if (isNew) {
				TouchInputRouter.debug("arena minion " + unit.getHandleId() + " " + unit.getUnitType().getName()
						+ ": none, a hero");
			}
			return null;
		}
		else if (recentCast || unit.getClassifications().contains(CUnitClassification.SUMMONED)) {
			kind = SUMMON;
			skill = cast;
			if (recentCast) {
				this.castType = unit.getTypeId();
			}
		}
		else if (isNew && hiredNear(game, player, unit)) {
			kind = HIRED;
		}
		else {
			if (isNew) {
				TouchInputRouter.debug("arena minion " + unit.getHandleId() + " " + unit.getUnitType().getName()
						+ ": none, cast " + this.castSkill + " " + (step - this.castStep) + " steps ago");
			}
			return null;
		}
		final Minion minion = this.pool.isEmpty() ? new Minion() : this.pool.remove(this.pool.size() - 1);
		minion.unit = unit;
		minion.kind = kind;
		minion.skill = skill;
		minion.state.clear();
		minion.manual = MANUAL_NONE;
		minion.manualTarget = 0;
		minion.manualSince = 0;
		minion.parked = false;
		minion.recalled = false;
		minion.hasSlot = false;
		this.minions.put(unit.getHandleId(), minion);
		this.order.add(minion);
		this.version++;
		TouchInputRouter.debug("arena minion " + unit.getHandleId() + " " + unit.getUnitType().getName() + ": kind "
				+ kind + (skill == null ? "" : " skill " + skill));
		return minion;
	}

	/** Drops the minions that died or are no longer the player's. */
	private void dropGone() {
		for (int i = this.order.size() - 1; i >= 0; i--) {
			final Minion minion = this.order.get(i);
			final CUnit unit = minion.unit;
			if (minion.seenThisThink && !unit.isDead()) {
				continue;
			}
			drop(i);
		}
	}

	private void drop(final int index) {
		final Minion minion = this.order.remove(index);
		if (this.minions.get(minion.unit.getHandleId()) == minion) {
			this.minions.remove(minion.unit.getHandleId());
		}
		minion.unit = null;
		this.pool.add(minion);
		this.version++;
	}

	/** Marks the towers under which allied soldiers stand, which take the shots instead of a minion. */
	private void findCover(final List<CUnit> units, final CPlayer player) {
		for (int i = 0; i < units.size(); i++) {
			final CUnit unit = units.get(i);
			if (unit.isDead() || unit.isHidden() || unit.isHero() || unit.isBuilding() || !unit.isUnitAlly(player)
					|| (minion(unit) != null) || (unit == this.hero)) {
				continue;
			}
			for (int t = 0; t < this.towers; t++) {
				if (!this.towerCovered[t] && (unit.distance(this.towerX[t], this.towerY[t]) <= (this.towerRange[t]
						+ COVER_MARGIN))) {
					this.towerCovered[t] = true;
				}
			}
		}
	}

	/** Whether the unit stands in reach of an enemy tower that no allied soldier stands under. */
	private boolean uncovered(final CUnit target) {
		for (int t = 0; t < this.towers; t++) {
			if (!this.towerCovered[t]
					&& (target.distance(this.towerX[t], this.towerY[t]) <= (this.towerRange[t] + COVER_MARGIN))) {
				return true;
			}
		}
		return false;
	}

	private void clearGroups() {
		for (final Group group : this.skillGroups) {
			group.units.clear();
			this.groupPool.add(group);
		}
		for (final Group group : this.extraGroups) {
			group.units.clear();
			this.groupPool.add(group);
		}
		this.skillGroups.clear();
		this.extraGroups.clear();
	}

	private void rebuildGroups() {
		clearGroups();
		for (int i = 0; i < this.order.size(); i++) {
			final Minion minion = this.order.get(i);
			final boolean bySkill = minion.skill != null;
			final List<Group> groups = bySkill ? this.skillGroups : this.extraGroups;
			Group group = null;
			for (int g = 0; g < groups.size(); g++) {
				final Group candidate = groups.get(g);
				if (bySkill ? minion.skill.equals(candidate.skill) : minion.unit.getTypeId().equals(candidate.type)) {
					group = candidate;
					break;
				}
			}
			if (group == null) {
				group = this.groupPool.isEmpty() ? new Group() : this.groupPool.remove(this.groupPool.size() - 1);
				group.skill = minion.skill;
				group.type = minion.unit.getTypeId();
				groups.add(group);
			}
			group.units.add(minion.unit);
		}
	}

	/** A skill of the hero whose data name the unit's type as the unit it summons (Summon Bear, Feral Spirit...). */
	private War3ID dataSkill(final CSimulation game, final CUnit hero, final War3ID type) {
		final CAbilityHero heroData = hero.getHeroData();
		if (heroData == null) {
			return null;
		}
		for (final War3ID skill : heroData.getCurrentSkills(hero)) {
			for (final War3ID summoned : summonedTypes(game, skill)) {
				if (summoned.equals(type)) {
					return skill;
				}
			}
		}
		return null;
	}

	private War3ID[] summonedTypes(final CSimulation game, final War3ID skill) {
		War3ID[] types = this.skillUnits.get(skill);
		if (types != null) {
			return types;
		}
		final CAbilityData abilityData = game.getAbilityData();
		final GameObject data = abilityData.getEditorData(skill.asStringValue());
		final List<War3ID> found = new ArrayList<>();
		if (data != null) {
			final int levels = Math.max(1, abilityData.getLevelCount(skill));
			for (int level = 1; level <= levels; level++) {
				for (final String value : data.getFieldAsList(AbilityFields.UNIT_ID + level)) {
					if ((value != null) && (value.trim().length() == 4)) {
						final War3ID id = War3ID.fromString(value.trim());
						if (!found.contains(id)) {
							found.add(id);
						}
					}
				}
			}
		}
		types = found.toArray(new War3ID[0]);
		this.skillUnits.put(skill, types);
		return types;
	}

	/** The hero's Mirror Image kind of skill, which an illusion seen without a cast most likely came of. */
	private static War3ID mirrorSkill(final CSimulation game, final CUnit hero) {
		final CAbilityHero heroData = hero.getHeroData();
		if (heroData == null) {
			return null;
		}
		for (final War3ID skill : heroData.getCurrentSkills(hero)) {
			final GameObject data = game.getAbilityData().getEditorData(skill.asStringValue());
			if ((data != null) && "AOmi".equals(data.readSLKTag("code")) && (hero.getAbilityLevel(skill) > 0)) {
				return skill;
			}
		}
		return null;
	}

	/** Whether a camp or a tavern of another player, which sells the unit's type, stands right by the new unit. */
	private static boolean hiredNear(final CSimulation game, final CPlayer player, final CUnit unit) {
		final List<CUnit> units = game.getUnits();
		for (int i = 0; i < units.size(); i++) {
			final CUnit shop = units.get(i);
			if (shop.isDead() || (shop.getPlayerIndex() == player.getId())
					|| (shop.distance(unit.getX(), unit.getY()) > SHOP_REACH)) {
				continue;
			}
			final CAbilitySellUnits sells = shop.getFirstAbilityOfType(CAbilitySellUnits.class);
			if ((sells != null) && sells.getUnitsSold().contains(unit.getTypeId())) {
				return true;
			}
		}
		return false;
	}

	private static boolean canAttack(final CSimulation game, final CPlayer player, final CUnit unit,
			final CUnit target) {
		if (target.isDead() || target.isHidden() || target.isInvulnerable() || target.isUnitAlly(player)
				|| !target.isVisible(game, player.getId())) {
			return false;
		}
		final CAbilityAttack attack = unit.getFirstAbilityOfType(CAbilityAttack.class);
		if (attack == null) {
			return false;
		}
		CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
		attack.checkCanTarget(game, unit, player.getId(), OrderIds.attack, false, target,
				CWidgetAbilityTargetCheckReceiver.INSTANCE);
		return CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null;
	}

	/** Whether the unit's attack can hit the destructable now: it stands and can be damaged. */
	private static boolean attacks(final CSimulation game, final CUnit unit, final CWidget destructable) {
		final CAbilityAttack attack = unit.getFirstAbilityOfType(CAbilityAttack.class);
		if ((attack == null) || destructable.isDead() || destructable.isInvulnerable()) {
			return false;
		}
		CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
		attack.checkCanTarget(game, unit, unit.getPlayerIndex(), OrderIds.attack, false, destructable,
				CWidgetAbilityTargetCheckReceiver.INSTANCE);
		return CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null;
	}

	/** The handle of the unit or destructable the unit attacks now, 0 for none. */
	private static int widgetTargetOf(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		if ((behavior == null) || (behavior.getBehaviorCategory() != CBehaviorCategory.ATTACK)) {
			return 0;
		}
		final AbilityTarget target = behavior.visit(BehaviorTargetVisitor.INSTANCE);
		return target instanceof CWidget ? ((CWidget) target).getHandleId() : 0;
	}

	/** The handle of the unit the unit attacks or walks after now, 0 for none. */
	private static int targetOf(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		if ((behavior == null) || (behavior.getBehaviorCategory() != CBehaviorCategory.ATTACK)) {
			return 0;
		}
		final CUnit target = behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
		return target == null ? 0 : target.getHandleId();
	}

	/**
	 * Whether the unit still carries out this order on this unit, walking there included, so it is not given again:
	 * an order given anew would start the walk or the swing over.
	 */
	private static boolean runs(final CSimulation game, final CUnit unit, final int orderId, final int target) {
		final COrder order = unit.getCurrentOrder();
		final CBehavior behavior = unit.getCurrentBehavior();
		if ((order == null) || (order.getOrderId() != orderId) || (behavior == null)
				|| (behavior == unit.getStopBehavior())) {
			return false;
		}
		final AbilityTarget at = order.getTarget(game);
		final CUnit targetUnit = at == null ? null : at.visit(AbilityTargetVisitor.UNIT);
		return (targetUnit != null) && (targetUnit.getHandleId() == target);
	}

	/** Whether the unit casts a spell now, which an order of the rules must not cut. */
	private static boolean isCasting(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return (behavior != null) && (behavior.getBehaviorCategory() == CBehaviorCategory.SPELL)
				&& !behavior.isInBackswing();
	}

	static float attackRange(final CUnit unit) {
		if (unit.getFirstAbilityOfType(CAbilityAttack.class) == null) {
			return 0;
		}
		final List<CUnitAttack> attacks = unit.getCurrentAttacks();
		return (attacks == null) || attacks.isEmpty() ? 0 : attacks.get(0).getRange();
	}

	/** The minions have no ability of the skill that a click could cast. */
	static final int CHAIN_NONE = 0;
	/** Some have it, none can cast it now (cooldown, mana, disabled). */
	static final int CHAIN_BUSY = 1;
	/** At least one can cast it now. */
	static final int CHAIN_READY = 2;

	/** What the minions of a group have of one skill of the hero, as {@link #chainSkill} reads it. */
	static final class ChainSkill {
		int state;
		int ready;
		int total;
		/** Whether the skill needs no target. */
		boolean instant;
		/** The radius the skill works on round its target, NaN when it names none. */
		float area = Float.NaN;

		void clear() {
			this.state = CHAIN_NONE;
			this.ready = 0;
			this.total = 0;
			this.instant = false;
			this.area = Float.NaN;
		}
	}

	/** Reads whether an ability can be used now; an ability that is no active one is told apart from one that waits. */
	private static final class ChainActivation implements AbilityActivationReceiver {
		boolean ok;
		boolean active;

		ChainActivation reset() {
			this.ok = false;
			this.active = true;
			return this;
		}

		@Override
		public void useOk() {
			this.ok = true;
		}

		@Override
		public void unknownReasonUseNotOk() {
			this.ok = false;
		}

		@Override
		public void notAnActiveAbility() {
			this.ok = false;
			this.active = false;
		}

		@Override
		public void missingRequirement(final War3ID type, final int level) {
			this.ok = false;
		}

		@Override
		public void missingHeroLevelRequirement(final int level) {
			this.ok = false;
		}

		@Override
		public void noHeroSkillPointsAvailable() {
			this.ok = false;
		}

		@Override
		public void disabled() {
			this.ok = false;
		}

		@Override
		public void techtreeMaximumReached() {
			this.ok = false;
		}

		@Override
		public void techItemAlreadyInProgress() {
			this.ok = false;
		}

		@Override
		public void cooldownNotYetReady(final float cooldownRemaining, final float cooldown) {
			this.ok = false;
		}

		@Override
		public void noChargesRemaining() {
			this.ok = false;
		}

		@Override
		public void activationCheckFailed(final String commandStringErrorKey) {
			this.ok = false;
		}
	}

	private final ChainActivation chainActivation = new ChainActivation();
	private final AbilityPointTarget chainPoint = new AbilityPointTarget();

	/** The ability of the skill on the unit, null when the unit has none. */
	private static CAbility abilityOf(final CUnit unit, final War3ID skill) {
		final List<CAbility> abilities = unit.getAbilities();
		for (int i = 0, n = abilities.size(); i < n; i++) {
			final CAbility ability = abilities.get(i);
			if (skill.equals(ability.getAlias()) && (ability instanceof SingleOrderAbility)) {
				return ability;
			}
		}
		return null;
	}

	/**
	 * What the minions of the group have of the hero's skill: the copies of a hero and the units that carry its abilities
	 * have the same ones, which they can cast by hand; units without it (most summons) have none.
	 */
	void chainSkill(final Group group, final War3ID skill, final ChainSkill out) {
		out.clear();
		if ((group == null) || (skill == null)) {
			return;
		}
		final CSimulation game = this.host.simulation();
		final int player = this.host.localPlayer().getId();
		for (int i = 0; i < group.units.size(); i++) {
			final CUnit unit = group.units.get(i);
			if (unit.isDead() || unit.isHidden()) {
				continue;
			}
			final CAbility ability = abilityOf(unit, skill);
			final int orderId = ability == null ? 0 : ((SingleOrderAbility) ability).getBaseOrderId();
			if (orderId == 0) {
				continue;
			}
			this.chainActivation.reset();
			ability.checkCanUse(game, unit, player, orderId, false, this.chainActivation);
			if (!this.chainActivation.active) {
				continue;
			}
			if (out.total == 0) {
				final BooleanAbilityTargetCheckReceiver<Void> none = BooleanAbilityTargetCheckReceiver.<Void>getInstance()
						.reset();
				ability.checkCanTargetNoTarget(game, unit, player, orderId, false, none);
				out.instant = none.isTargetable() && !ability.needsTargetFromCommandCard(orderId);
				if (ability instanceof GenericSingleIconActiveAbility) {
					out.area = ((GenericSingleIconActiveAbility) ability).getUIAreaOfEffect();
				}
			}
			out.total++;
			if (this.chainActivation.ok) {
				out.ready++;
			}
		}
		out.state = out.total == 0 ? CHAIN_NONE : out.ready == 0 ? CHAIN_BUSY : CHAIN_READY;
	}

	/**
	 * What a finger of the chain gesture may pick for the skill, as a click picks for an active command: the widgets
	 * (a unit, a gate, a tree) that a minion of the group able to cast it takes as target by the ability's own flags.
	 * One instance is reused; with the simulation held.
	 */
	CWidgetFilterFunction chainFilter(final Group group, final War3ID skill) {
		final ChainPickFilter filter = this.chainPickFilter;
		filter.casters.clear();
		filter.abilities.clear();
		filter.orders.clear();
		if ((group == null) || (skill == null)) {
			return filter;
		}
		final CSimulation game = this.host.simulation();
		final int player = this.host.localPlayer().getId();
		for (int i = 0; i < group.units.size(); i++) {
			final CUnit caster = group.units.get(i);
			if (caster.isDead() || caster.isHidden()) {
				continue;
			}
			final CAbility ability = abilityOf(caster, skill);
			final int orderId = ability == null ? 0 : ((SingleOrderAbility) ability).getBaseOrderId();
			if (orderId == 0) {
				continue;
			}
			this.chainActivation.reset();
			ability.checkCanUse(game, caster, player, orderId, false, this.chainActivation);
			if (this.chainActivation.ok) {
				filter.casters.add(caster);
				filter.abilities.add(ability);
				filter.orders.add(orderId);
			}
		}
		filter.game = game;
		filter.player = player;
		return filter;
	}

	private final ChainPickFilter chainPickFilter = new ChainPickFilter();

	private static final class ChainPickFilter implements CWidgetFilterFunction {
		final List<CUnit> casters = new ArrayList<>();
		final List<CAbility> abilities = new ArrayList<>();
		final List<Integer> orders = new ArrayList<>();
		CSimulation game;
		int player;

		@Override
		public boolean call(final CWidget widget) {
			final boolean unit = widget instanceof CUnit;
			if (!ArenaChainTarget.aimable(unit, widget.isDead(), unit && ((CUnit) widget).isHidden(),
					!unit || ((CUnit) widget).isVisible(this.game, this.player),
					(widget instanceof CDestructable) && (((CDestructable) widget).isRemovalQueued()
							|| ((CDestructable) widget).isRemovedFromGame()))) {
				return false;
			}
			for (int i = 0; i < this.casters.size(); i++) {
				final BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver
						.<CWidget>getInstance().reset();
				this.abilities.get(i).checkCanTarget(this.game, this.casters.get(i), this.player, this.orders.get(i),
						false, widget, receiver);
				if (receiver.isTargetable()) {
					return true;
				}
			}
			return false;
		}
	}

	/** How a target of a chain cast was taken: none, a widget (unit, gate, tree), or a point. */
	static final int CHAIN_NO_TARGET = 0;
	static final int CHAIN_UNIT_TARGET = 1;
	static final int CHAIN_POINT_TARGET = 2;

	/**
	 * Gives every minion of the group that can cast the skill the order to cast it: on the unit when one is given and
	 * the minion's ability takes it, else at the point. They keep to it as to any order of the player's hand.
	 *
	 * @param issue false only finds out whether the target would do
	 * @param kind receives how the target was taken, in the first element
	 * @return how many minions take the target
	 */
	int chainCast(final Group group, final War3ID skill, final CWidget unit, final float x, final float y,
			final boolean issue, final int[] kind) {
		kind[0] = CHAIN_NO_TARGET;
		final CPlayerUnitOrderListener orders = this.host.orders();
		if ((group == null) || (skill == null) || (orders == null)) {
			return 0;
		}
		final CSimulation game = this.host.simulation();
		final int player = this.host.localPlayer().getId();
		int taken = 0;
		for (int i = 0; i < group.units.size(); i++) {
			final CUnit caster = group.units.get(i);
			if (caster.isDead() || caster.isHidden()) {
				continue;
			}
			final CAbility ability = abilityOf(caster, skill);
			final int orderId = ability == null ? 0 : ((SingleOrderAbility) ability).getBaseOrderId();
			if (orderId == 0) {
				continue;
			}
			this.chainActivation.reset();
			ability.checkCanUse(game, caster, player, orderId, false, this.chainActivation);
			if (!this.chainActivation.ok) {
				continue;
			}
			if (unit != null) {
				final BooleanAbilityTargetCheckReceiver<CWidget> onUnit = BooleanAbilityTargetCheckReceiver
						.<CWidget>getInstance().reset();
				ability.checkCanTarget(game, caster, player, orderId, false, unit, onUnit);
				if (onUnit.isTargetable()) {
					taken++;
					kind[0] = CHAIN_UNIT_TARGET;
					if (issue) {
						TouchInputRouter.debug("arena minion " + caster.getHandleId() + ": cast " + skill + " on "
								+ unit.getHandleId());
						orders.issueTargetOrder(caster.getHandleId(), ability.getHandleId(), orderId, unit.getHandleId(),
								false);
					}
					continue;
				}
			}
			this.chainPoint.set(x, y);
			final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> onPoint = BooleanAbilityTargetCheckReceiver
					.<AbilityPointTarget>getInstance().reset();
			ability.checkCanTarget(game, caster, player, orderId, false, this.chainPoint, onPoint);
			if (onPoint.isTargetable()) {
				taken++;
				if (kind[0] == CHAIN_NO_TARGET) {
					kind[0] = CHAIN_POINT_TARGET;
				}
				if (issue) {
					TouchInputRouter.debug("arena minion " + caster.getHandleId() + ": cast " + skill + " at "
							+ Math.round(x) + "," + Math.round(y));
					orders.issuePointOrder(caster.getHandleId(), ability.getHandleId(), orderId, x, y, false);
				}
			}
		}
		return taken;
	}

	/** Has every minion of the group that can cast the skill, which needs no target, cast it. */
	int chainCastInstant(final Group group, final War3ID skill) {
		final CPlayerUnitOrderListener orders = this.host.orders();
		if ((group == null) || (skill == null) || (orders == null)) {
			return 0;
		}
		final CSimulation game = this.host.simulation();
		final int player = this.host.localPlayer().getId();
		int taken = 0;
		for (int i = 0; i < group.units.size(); i++) {
			final CUnit caster = group.units.get(i);
			if (caster.isDead() || caster.isHidden()) {
				continue;
			}
			final CAbility ability = abilityOf(caster, skill);
			final int orderId = ability == null ? 0 : ((SingleOrderAbility) ability).getBaseOrderId();
			if (orderId == 0) {
				continue;
			}
			this.chainActivation.reset();
			ability.checkCanUse(game, caster, player, orderId, false, this.chainActivation);
			if (!this.chainActivation.ok) {
				continue;
			}
			final BooleanAbilityTargetCheckReceiver<Void> none = BooleanAbilityTargetCheckReceiver.<Void>getInstance()
					.reset();
			ability.checkCanTargetNoTarget(game, caster, player, orderId, false, none);
			if (!none.isTargetable() || ability.needsTargetFromCommandCard(orderId)) {
				continue;
			}
			TouchInputRouter.debug("arena minion " + caster.getHandleId() + ": cast " + skill);
			orders.issueImmediateOrder(caster.getHandleId(), ability.getHandleId(), orderId, false);
			taken++;
		}
		return taken;
	}
}
