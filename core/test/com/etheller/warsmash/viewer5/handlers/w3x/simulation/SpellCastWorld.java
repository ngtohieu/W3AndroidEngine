package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitAttackVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitDeathVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Four soldiers and the spells of the ability files, each with made-up data: a caster, an enemy, a friend and a corpse. */
@SuppressWarnings("unchecked")
public abstract class SpellCastWorld {
	static final War3ID TYPE = War3ID.fromString("hfoo");
	static final int OWN = CUnitTargetChoiceTest.OWN;
	static final int ENEMY = CUnitTargetChoiceTest.ENEMY;

	public static final String ON_ENEMY = "ACtb AEer AEmb AEpa AEsh AHbn AHbz AHca AHdr AHfa AHfs AHmt AHtb AIco AIdi "
			+ "AIil AIlp AIpm AIrg AIri AIso AIwb ANab ANba ANbs ANch ANdh ANdo ANdp ANdr ANfb ANfd ANfl ANia ANin ANmr "
			+ "ANpa ANrf ANse ANsi ANso ANtm ANto AOcl AOeq AOhw AOsh AOwd AUcs AUdc AUfa AUfn AUfu AUim AUin AUsl Aabs "
			+ "Aadm Aams Ablo Acri Acrs Acyc Adch Adis Adtn Advm Aens Aeye Afae Afak Ahea Ahwd Ainf Aivs Alsh Amls Anhe "
			+ "Apos Aprg Aps2 Arej Asds Ashs Aslo Aspl Asta Aste Auco Auhf Aweb";
	public static final String ON_FRIEND = "AEer AHbn AHhb AHmt AIrg ANba ANse AOhw Aams Acyc Aens Afae Ainf Aivs Alsh "
			+ "Amls Anhe Apos Arej Aspl Auhf Ablo Aweb AHtb AUfa AUim";
	public static final String ON_POINT = "ACbf AEbl AHbz AHfs AHmt AIdi AIfa AImo AIpm AIrt AIta ANbf ANcl ANcp ANcs "
			+ "ANdp ANhs ANin ANmo ANrf ANse ANsi ANst ANto AOeq AOfs AOsh AOwd AUcs AUdd AUds AUim AUin Ablp Aclf Adch "
			+ "Adis Adtn Advm Aeye Afla Ahwd Asds Asta";
	public static final String ON_NOTHING = "ACad AEfk AEsf AEtq AHcl AHcr AHre AIan AIda AIfs AIha AImr AIpv AIra AIrs "
			+ "AIsa AIsp ANef ANlm AOmi AOvd AUa2 AUan AUls Aami Amfl Apsh Ashm Atau";
	public static final String ON_CORPSE = "Acan Arai AIrd AUcb";

	private static CAbilityData abilities;
	private static DataTable rows;

	CUnitTargetChoiceTest world;
	CSimulation game;
	CUnit caster, enemy, friend, corpse;
	List<CUnit> units;
	CAbility ability;
	/** What the picture still shows, and the unit it is on, with which it goes. */
	final Map<Object, String> shown = new IdentityHashMap<>();
	final Map<Object, CUnit> shownOn = new IdentityHashMap<>();

	/** Every ability of the engine, each with made-up data. */
	static CAbilityData abilities() {
		if (abilities == null) {
			final Files files = Gdx.files;
			Gdx.files = (Files) Proxy.newProxyInstance(Files.class.getClassLoader(), new Class<?>[] { Files.class },
					(proxy, method, args) -> new FileHandle(new File("assets/" + args[0])));
			try {
				rows = new DataTable(StringBundle.EMPTY);
				abilities = new CAbilityData(rows, 1, List.of());
			}
			finally {
				Gdx.files = files;
			}
		}
		return abilities;
	}

	static void describe(final String id, final boolean onCorpse) {
		final Element row = new Element(id, rows);
		final String[] fields = { "code", id, "levels", "1", "Rng1", "900", "Area1", "400", "Dur1", "5", "HeroDur1", "5",
				"Cost1", "0", "Cool1", "0", "Cast1", "0.5", "UnitID1", "hfoo", "Missilespeed", "300", "LightningEffect",
				"CLPB", "MissileHoming", "1" };
		for (int i = 0; i < fields.length; i += 2) {
			row.setField(fields[i], fields[i + 1]);
		}
		for (final char c : "ABCDEFGHI".toCharArray()) {
			row.setField("Data" + c + "1", onCorpse && ((c == 'C') || (c == 'D')) ? "hfoo" : "2");
		}
		final String targets = "ground,air,structure,enemies,friend,self,neutral,organic" + (onCorpse ? ",dead" : "");
		int i = 0;
		for (final String target : targets.split(",")) {
			row.setField("targs1", target, i++);
		}
		row.setField("BuffID1", "B" + id.substring(1), 0);
		row.setField("BuffID1", "C" + id.substring(1), 1);
		row.setField("EfctID1", "X" + id.substring(1), 0);
		rows.put(id, row);
	}

	/** Another row for the data of the abilities, its fields as name and value in turn. */
	static void row(final String id, final String... fields) {
		abilities();
		final Element row = new Element(id, rows);
		row.setField("levels", "1");
		for (int i = 0; i < fields.length; i += 2) {
			int part = 0;
			for (final String value : fields[i + 1].split(",")) {
				row.setField(fields[i], value, part++);
			}
		}
		rows.put(id, row);
	}

	Object draw(final Object proxy, final Method method, final Object[] args) {
		if (method.getName().equals("createUnit")) {
			return soldier((Integer) args[2], (Float) args[3], (Float) args[4]);
		}
		final Class<?> result = method.getReturnType();
		if (!result.getSimpleName().startsWith("SimulationRenderComponent")) {
			return nothing(result);
		}
		final Object[] self = new Object[1];
		self[0] = Proxy.newProxyInstance(result.getClassLoader(), new Class<?>[] { result }, (component, called, unused) -> {
			if (called.getName().startsWith("remove")) {
				this.shown.remove(self[0]);
			}
			return called.getName().equals("hashCode") ? (Object) System.identityHashCode(component)
					: nothing(called.getReturnType());
		});
		// Sounds play out, or are stopped by the name of the spell and not through this.
		if (!method.getName().endsWith("SoundEffect")) {
			this.shown.put(self[0], method.getName());
			for (final Object arg : args) {
				if ((arg instanceof CUnit) && !method.getName().contains("Lightning")) {
					this.shownOn.put(self[0], (CUnit) arg);
					break;
				}
			}
		}
		return self[0];
	}

	static Object nothing(final Class<?> type) {
		return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : type == float.class ? (Object) 0f
				: null;
	}

	void setUp() throws IOException {
		this.shown.clear();
		this.shownOn.clear();
		this.world = new CUnitTargetChoiceTest();
		this.world.setUp();
		this.game = this.world.game;
		StoredValuesOfACastTest.addWhatSpellsNeed(this.game);
		this.units = new ArrayList<>();
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		TestObjects.set(this.game, "unitInRangeEvents", new ArrayList<>());
		TestObjects.set(this.game, "abilityData", abilities());
		TestObjects.set(this.game, "handleIdToDestructable", new HashMap<>());
		TestObjects.set(this.game, "handleIdToItem", new HashMap<>());
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "facingTurns", new HashMap<>());
		TestObjects.set(this.game, "ownedTreeSet", new java.util.HashSet<>());
		TestObjects.set(this.game, "channelOrderTakesPoint", new HashMap<>());
		TestObjects.set(this.game, "terrainTypeChanges", new CTerrainTypeChanges());
		TestObjects.set(this.game, "simulationRenderController", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, this::draw));
		TestObjects.set(this.game.getUnitData(), "unitIdToUnitTypeLightweight", new HashMap<>());
		addMissingLists(((Map<War3ID, CUnitType>) TestObjects.get(this.game.getUnitData(), "types")).get(TYPE));
		for (int i = 0; i < 16; i++) {
			TestObjects.set(this.game.getPlayer(i), "handicap", 1f);
			TestObjects.set(this.game.getPlayer(i), "foodWaiters", new LinkedHashMap<>());
			TestObjects.set(this.game.getPlayer(i), "rawcodeToResearchStartLevel", new HashMap<>());
			TestObjects.set(this.game.getPlayer(i), "race", TestObjects.allocate(CRace.class));
		}
		TestObjects.set(this.game.getGameplayConstants(), "decayTime", 500f);
		TestObjects.set(this.game.getGameplayConstants(), "boneDecayTime", 500f);
		this.caster = soldier(OWN, 2000, 2500);
		this.enemy = soldier(ENEMY, 1800, 2500);
		this.friend = soldier(OWN, 2200, 2500);
		this.corpse = soldier(ENEMY, 2000, 2350);
		this.units.addAll(newUnits());
		newUnits().clear();
		this.corpse.kill(this.game);
		this.shown.clear();
		for (int i = 0; i < 16; i++) {
			this.game.getPlayer(i).setTechtreeUnlocked(this.game, TYPE, livingUnitsOf(i));
			this.game.getPlayer(i).setFoodUsed(0);
		}
	}

	private int livingUnitsOf(final int player) {
		int count = 0;
		for (final CUnit unit : this.units) {
			count += (unit.getPlayerIndex() == player) && !unit.isDead() && !unit.isRemovedFromGame()
					&& !unit.isIllusion() ? 1 : 0;
		}
		return count;
	}

	List<CUnit> newUnits() {
		return (List<CUnit>) TestObjects.get(this.game, "newUnits");
	}

	static void addMissingLists(final CUnitType type) {
		for (final java.lang.reflect.Field field : CUnitType.class.getDeclaredFields()) {
			if ((field.getType() == List.class) && (TestObjects.get(type, field.getName()) == null)) {
				TestObjects.set(type, field.getName(), new ArrayList<>());
			}
		}
	}

	CUnit soldier(final int owner, final float x, final float y) {
		final CUnit unit = this.world.unitAt(owner, x, y, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, EnumSet.of(CTargetType.GROUND)), true);
		final CUnitType type = unit.getUnitType();
		addMissingLists(type);
		TestObjects.set(type, "typeId", TYPE);
		TestObjects.set(type, "raise", true);
		TestObjects.set(type, "decay", true);
		TestObjects.set(type, "deathTime", 1f);
		TestObjects.set(type, "castPoint", .1f);
		unit.setMaximumLife(100000);
		unit.setLife(this.game, 90000);
		unit.setMaximumMana(100000);
		unit.setMana(90000);
		unit.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		unit.death.raisable = true;
		unit.death.decays = true;
		((Map<Integer, CUnit>) TestObjects.get(this.game, "handleIdToUnit")).put(unit.getHandleId(), unit);
		newUnits().add(unit);
		return unit;
	}

	/** The parts of a game step spells live on, in its order. */
	void steps(final int count) throws Exception {
		final Method finish = CSimulation.class.getDeclaredMethod("finishAddingNewUnits");
		finish.setAccessible(true);
		final List<CEffect> flying = (List<CEffect>) TestObjects.get(this.game, "projectiles");
		final List<CEffect> launched = (List<CEffect>) TestObjects.get(this.game, "newProjectiles");
		final List<Runnable> callbacks = (List<Runnable>) TestObjects.get(this.game, "postUpdateCallbacks");
		for (int i = 0; i < count; i++) {
			for (final Iterator<CUnit> iterator = this.units.iterator(); iterator.hasNext();) {
				final CUnit unit = iterator.next();
				if (unit.update(this.game)) {
					iterator.remove();
					unit.onRemove(this.game);
				}
			}
			finish.invoke(this.game);
			flying.addAll(launched);
			launched.clear();
			flying.removeIf(projectile -> projectile.update(this.game));
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			final List<Runnable> now = new ArrayList<>(callbacks);
			callbacks.clear();
			now.forEach(Runnable::run);
		}
	}

	void learn(final String id, final boolean onCorpse) throws Exception {
		abilities();
		if (!rows.keySet().contains(id)) {
			describe(id, onCorpse);
		}
		this.ability = abilities().createAbility(War3ID.fromString(id), 5000);
		this.caster.add(this.game, this.ability);
		steps(2);
	}

	/** Orders the spell; the target is a unit, a point, or null for a spell without a target. */
	void order(final Object target) throws Exception {
		final int handle = this.ability.getHandleId();
		final Method method = this.ability.getClass().getMethod("getBaseOrderId");
		method.setAccessible(true);
		final int orderId = (Integer) method.invoke(this.ability);
		final COrder order = target instanceof CUnit
				? new COrderTargetWidget(0, handle, orderId, ((CUnit) target).getHandleId(), false)
				: target != null ? new COrderTargetPoint(0, handle, orderId, (AbilityPointTarget) target, false)
						: new COrderNoTarget(0, handle, orderId, false);
		this.caster.order(this.game, order, false);
		assertTrue(this.caster.getCurrentBehavior() != this.caster.getStopBehavior(), "the order is refused");
	}

	static String buffs(final CUnit unit) {
		final List<String> buffs = new ArrayList<>();
		for (final CAbility held : unit.getAbilities()) {
			buffs.add(held.getClass().getSimpleName());
		}
		return buffs.toString();
	}

	/** Everything a spell may leave behind on the units still there, in the picture, in the sight and in its store. */
	Map<String, Object> left() {
		final Map<String, Object> left = new TreeMap<>();
		for (final Map.Entry<Object, String> entry : this.shown.entrySet()) {
			final CUnit unit = this.shownOn.get(entry.getKey());
			if ((unit == null) || (!unit.isRemovedFromGame() && (unit != this.corpse))) {
				left.merge("shown " + entry.getValue(), 1, (a, b) -> (Integer) a + (Integer) b);
			}
		}
		final Map<String, CUnit> watched = Map.of("caster", this.caster, "enemy", this.enemy, "friend", this.friend);
		for (final Map.Entry<String, CUnit> entry : watched.entrySet()) {
			final CUnit unit = entry.getValue();
			if (unit.isRemovedFromGame() || unit.isDead()) {
				continue;
			}
			final String who = entry.getKey() + " ";
			left.put(who + "abilities", buffs(unit));
			left.put(who + "hidden", unit.isHidden());
			left.put(who + "paused", unit.isPaused());
			left.put(who + "invulnerable", unit.isInvulnerable());
			left.put(who + "magic immune", unit.isMagicImmune());
			int offForNothing = 0;
			for (final CAbility ability : (List<CAbility>) TestObjects.get(unit, "disabledAbilities")) {
				offForNothing += ability.isDisabled() ? 0 : 1;
			}
			left.put(who + "abilities off for nothing", offForNothing);
			for (final String list : new String[] { "stateModBuffs", "finalDamageTakenModificationListeners",
					"behaviorChangeListeners" }) {
				left.put(who + list, ((Collection<?>) TestObjects.get(unit, list)).size());
			}
		}
		for (final int player : new int[] { OWN, ENEMY, this.game.getNeutralPassivePlayerIndex() }) {
			left.put("sight of player " + player, sights(player));
			left.put("units counted wrong for player " + player,
					this.game.getPlayer(player).getTechtreeUnlocked(TYPE) - livingUnitsOf(player));
		}
		if ((this.ability instanceof AbilityBuilderAbility) && !this.caster.isRemovedFromGame()) {
			for (final String key : ((AbilityBuilderAbility) this.ability).getLocalStore().keySet()) {
				// The inputs of the last cast stay until the next one, and how it ended.
				if (key.contains("#") && !key.startsWith("_abilityTargeted") && !key.startsWith(ABLocalStoreKeys.ISAUTOCAST)
						&& !key.equals(ABLocalStoreKeys.INTERRUPTED)) {
					left.merge("stored " + key.replaceAll("[0-9]+", ""), 1, (a, b) -> (Integer) a + (Integer) b);
				}
			}
		}
		return left;
	}

	int sights(final int player) {
		int count = 0;
		for (final Object sight : (List<?>) TestObjects.get(this.game.getPlayer(player), "fogModifiers")) {
			// The look at a fight and at a dead unit comes from the fighting and ends by itself.
			if (!(sight instanceof CUnitDeathVisionFogModifier) && !(sight instanceof CUnitAttackVisionFogModifier)) {
				count++;
			}
		}
		return count;
	}

	/** What a script does to the caster or to the target while the spell runs, and undoes five seconds later. */
	interface Act {
		void on(CUnit unit, boolean begins) throws Exception;
	}

	/** Casts the spell, and the script acts so many steps after the order; what is left when all is long over. */
	Map<String, Object> cast(final String id, final String on, final int moment, final boolean atCaster, final Act act)
			throws Exception {
		setUp();
		learn(id, on.equals("corpse"));
		if (on.equals("corpse")) {
			// Raise Dead takes no body whose death animation still plays.
			steps(22);
		}
		final CUnit target = on.equals("friend") ? this.friend : on.equals("corpse") ? this.corpse : this.enemy;
		order(on.equals("point") ? new AbilityPointTarget(1850, 2500) : on.equals("nothing") ? null : target);
		steps(moment);
		if (act != null) {
			act.on(atCaster ? this.caster : target, true);
			steps(100);
			act.on(atCaster ? this.caster : target, false);
		}
		steps(160);
		return left();
	}

	void audit(final String ids, final String on, final String name, final Act act, final List<String> faults,
			final int... moments) throws Exception {
		for (final String id : ids.split(" ")) {
			setUp();
			learn(id, on.equals("corpse"));
			final Map<String, Object> before = left();
			final Map<String, Object> undisturbed = cast(id, on, 100, false, null);
			for (int run = 0; run < (2 * moments.length); run++) {
				final int moment = moments[run / 2];
				final boolean atCaster = (run % 2) == 0;
				final Map<String, Object> after = cast(id, on, moment, atCaster, act);
				after.forEach((what, now) -> {
					final Object then = before.getOrDefault(what, 0);
					// What the spell itself leaves (a mark, a passive) is no fault of the script.
					if (!now.equals(then) && undisturbed.getOrDefault(what, 0).equals(then)) {
						faults.add(id + " on " + on + ", " + (atCaster ? "caster " : "target ") + name + " after " + moment
								+ " steps: " + what + " " + then + " -> " + now);
					}
				});
			}
		}
	}

	/** Every spell of the lists, on each kind of target. */
	void auditAll(final String name, final Act act, final List<String> faults, final int... moments) throws Exception {
		audit(ON_ENEMY, "enemy", name, act, faults, moments);
		audit(ON_FRIEND, "friend", name, act, faults, moments);
		audit(ON_POINT, "point", name, act, faults, moments);
		audit(ON_NOTHING, "nothing", name, act, faults, moments);
		audit(ON_CORPSE, "corpse", name, act, faults, moments);
	}
}
