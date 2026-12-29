package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A small game in which abilities and buffs are given to units, and what tells one unit from another. */
abstract class LifeWorld {
	/**
	 * Clocks, places, handles, and what is put right when next used: the list of shown buffs by the next buff of its key,
	 * the movement kind by the next step of a living unit, the form it changed back from by the next form.
	 */
	private static final Set<String> CLASS_FIELDS_LEFT_OUT = Set.of("abilities", "slot", "disabledAbilities", "handleId",
			"simulation", "worldCollisionData", "collisionRectangle", "stateNotifier", "stateListenersUpdates",
			"attackFogMod", "fogModifiers", "containingRegions", "priorContainingRegions", "lastWalkTick",
			"cooldownEndTime", "enumStamp", "location", "unitType", "appliedUpgrades", "unitAnimationListener",
			"visionStamp", "attackModifier", "lifeRegenGiven", "castOrderId", "killedTurnTick", "facing", "drawnFacing",
			"manaRegenGiven", "aggro", "orders", "lastStepX", "lastStepY", "lastStepTick", "regenTick",
			"spellRangeAbility", "collisionTrees", "localStore", "fadeTimer", "vertexColor", "seenByPlayers",
			"lifeAfterRegen", "manaAfterRegen", "acquisition", "cellEntry", "creationOrder", "creationSerial", "guardX",
			"guardY", "itemAbilityArt", "x", "y", "nonStackingDisplayBuffs", "movement", "food",
			"formChangingBack", "drawnFacingTick", "sightGlides");

	/** The same ability that has the numbers of the second level from the first. */
	static String twin(final String id) {
		return "Z" + id.substring(1);
	}

	static class World extends ContinuedGame.Story {
		private final List<String> ids;
		private final float duration;

		World(final List<String> ids, final float duration) {
			this.ids = ids;
			this.duration = duration;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER.replace("regenHP=0.25", "regenHP=0").replace("acquire=600",
					"acquire=0") + "\nHP=6000\nmanaN=5000\nmana0=5000\nred=255\ngreen=255\nblue=255\n";
			final String hero = unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\n"
					+ "abilList=AInv\nHP=3000\n";
			final String another = "rangeN1=500\nweapTp1=missile\nMissilespeed=600\n";
			return "[x001]\n" + unit + "[x002]\n" + unit + another + "[x004]\n" + unit + "[x003]\n" + unit + "abilList=Acar\n[Xh01]\n" + hero + "[Xh02]\n"
					+ hero + another;
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nLevel=1\nabilList=AIab\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=50\ntargType=tree\npathTex=own4";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(
					"[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
							+ "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.4\nRng1=150\ntargs1=ground,friend\n");
			for (final String id : this.ids) {
				write(text, id, id, 1, 2);
				write(text, twin(id), id, 2, 2);
			}
			return text.toString();
		}

		/** Each ability has buffs of its own. */
		private static String buffs(final String code) {
			return "B" + code.substring(1) + ",C" + code.substring(1);
		}

		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			text.append("[" + id + "]\ncode=" + code
					+ "\nlevels=2\nAnimnames=spell\nMissilespeed=900\nMissileHoming=1\nMissileart=x\n");
			for (int level = 1; level <= numbers.length; level++) {
				text.append("Rng#=900\nDur#=@\nHeroDur#=@\nArea#=400\nCost#=10\nCool#=1\nCast#=0\nBuffID#="
						.replace("#", "" + level).replace("@", "" + this.duration) + buffs(code) + "\n");
				text.append("EfctID#=Xx01\nUnitID#=x004\ntargs#=ground,air,structure,enemy,friend,self,mechanical,alive,"
						.replace("#", "" + level) + "organic,neutral,hero,nonhero,vuln\n");
				for (char data = 'A'; data <= 'I'; data++) {
					final double share = data == 'A' ? 0 : (data - 'A') * 0.25;
					text.append("Data" + data + level + "=" + (numbers[level - 1] + share) + "\n");
				}
			}
		}
	}

	ContinuedGame world;
	int uses;
	/** Pictures and lasting sounds on units that were made and not taken away. */
	final Set<Object> shown = new HashSet<>();
	/** The same of lightnings that do not end by themselves. */
	final Set<Object> beams = new HashSet<>();
	/** The same of pictures at a place. */
	final Set<Object> placed = new HashSet<>();
	/** How many lasting sounds of a unit were started. */
	int loopsStarted;
	/** What the models of units were made larger by. */
	final Map<CUnit, Float> scales = new HashMap<>();
	/** The type whose model a unit was last given. */
	final Map<CUnit, War3ID> models = new HashMap<>();

	@AfterEach
	void close() {
		if (this.world != null) {
			this.world.close();
		}
	}

	void newWorld(final List<String> ids) throws IOException {
		newWorld(ids, 3);
	}

	void newWorld(final List<String> ids, final float duration) throws IOException {
		newWorld(new World(ids, duration));
	}

	void newWorld(final World story) throws IOException {
		close();
		this.world = new ContinuedGame(story);
		final Object controller = this.world.game.getSimulationRenderController();
		final Class<?> type = SimulationRenderController.class;
		TestObjects.set(this.world.game, "simulationRenderController",
				Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, arguments) -> {
					final Object made = call(method, controller, arguments);
					if (method.getName().equals("changeUnitScale") && (Boolean) arguments[2]) {
						this.scales.merge((CUnit) arguments[0], (Float) arguments[1], (a, b) -> a * b);
					}
					if (method.getName().equals("unitUpdatedType")) {
						this.models.put((CUnit) arguments[0], (War3ID) arguments[1]);
					}
					if (method.getName().equals("stopAbilitySoundEffect")) {
						this.shown.remove(Arrays.asList(arguments));
					}
					if (method.getName().equals("loopAbilitySoundEffect")) {
						this.loopsStarted++;
						return watched(made, method, Arrays.asList(arguments));
					}
					if (method.getName().equals("spawnSpellEffectOnPoint")) {
						return watched(this.placed, made, method, new Object());
					}
					if ((method.getReturnType() == SimulationRenderComponentLightning.class)
							&& (!(arguments[arguments.length - 1] instanceof Float)
									|| ((Float) arguments[arguments.length - 1] < 0))) {
						return watched(this.beams, made, method, new Object());
					}
					return method.getName().startsWith("spawnPersistentSpellEffect") ? watched(made, method,
							Arrays.asList(new Object(), arguments[0], arguments[1])) : made;
				}));
		this.world.playTo(3);
		this.uses = 0;
	}

	static Object call(final Method method, final Object target, final Object[] arguments) throws Throwable {
		try {
			return method.invoke(target, arguments);
		}
		catch (final InvocationTargetException e) {
			throw e.getCause();
		}
	}

	private Object watched(final Object made, final Method method, final Object token) {
		return watched(this.shown, made, method, token);
	}

	private static Object watched(final Set<Object> shown, final Object made, final Method method, final Object token) {
		shown.add(token);
		return Proxy.newProxyInstance(method.getReturnType().getClassLoader(), new Class<?>[] { method.getReturnType() },
				(proxy, called, arguments) -> {
					if (called.getName().equals("remove")) {
						shown.remove(token);
					}
					if (called.getName().equals("equals")) {
						return proxy == arguments[0];
					}
					if (called.getName().equals("hashCode")) {
						return System.identityHashCode(proxy);
					}
					return call(called, made, arguments);
				});
	}

	/** The pictures and sounds of one unit. */
	long shownOn(final CUnit unit) {
		return this.shown.stream().filter(token -> ((List<?>) token).stream().anyMatch(part -> part == unit)).count();
	}

	void steps(final int count) {
		for (int i = 0; i < count; i++) {
			this.world.game.update();
		}
	}

	CAbility add(final CUnit unit, final War3ID id) {
		final CAbility ability = this.world.game.getAbilityData().getAbilityType(id)
				.createAbility(this.world.game.getHandleIdAllocator().createId());
		unit.add(this.world.game, ability);
		steps(2);
		return ability;
	}

	boolean cast(final CUnit unit, final CAbility ability, final CUnit target) {
		return cast(this.world.game, unit, ability, target);
	}

	static boolean cast(final CSimulation game, final CUnit unit, final CAbility ability, final CUnit target) {
		if (!(ability instanceof SingleOrderAbility)) {
			return false;
		}
		final int orderId = ((SingleOrderAbility) ability).getBaseOrderId();
		final int player = unit.getPlayerIndex();
		final BooleanAbilityActivationReceiver usable = BooleanAbilityActivationReceiver.INSTANCE.reset();
		ability.checkCanUse(game, unit, player, orderId, false, usable);
		if (!usable.isOk()) {
			return false;
		}
		final AbilityPointTarget point = new AbilityPointTarget(target.getX(), target.getY());
		final BooleanAbilityTargetCheckReceiver<Void> none = new BooleanAbilityTargetCheckReceiver<>();
		ability.checkCanTargetNoTarget(game, unit, player, orderId, false, none);
		COrder order = none.isTargetable() ? new COrderNoTarget(player, ability.getHandleId(), orderId, false) : null;
		for (final CUnit aim : new CUnit[] { target, unit }) {
			final BooleanAbilityTargetCheckReceiver<CWidget> widget = new BooleanAbilityTargetCheckReceiver<>();
			ability.checkCanTarget(game, unit, player, orderId, false, aim, widget);
			if ((order == null) && widget.isTargetable()) {
				order = new COrderTargetWidget(player, ability.getHandleId(), orderId, aim.getHandleId(), false);
			}
		}
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> place = new BooleanAbilityTargetCheckReceiver<>();
		ability.checkCanTarget(game, unit, player, orderId, false, point, place);
		if ((order == null) && place.isTargetable()) {
			order = new COrderTargetPoint(player, ability.getHandleId(), orderId, point, false);
		}
		if (order == null) {
			return false;
		}
		unit.order(game, order, false);
		return true;
	}

	static List<CBuff> buffs(final CUnit unit) {
		final List<CBuff> buffs = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				buffs.add((CBuff) ability);
			}
		}
		return buffs;
	}

	String look(final CUnit unit) {
		final float[] color = unit.getShownVertexColor();
		final String state = state(unit).replaceAll("(?m)^\\.(stats\\.drawnTurnVelocity|finishedSpell).*$\n", "")
				.replaceAll(unit.isDead() ? "(?m)^\\.(stats\\.)?mana=.*$\n" : "@@", "");
		return state + "color " + (color == null ? "[1.0, 1.0, 1.0, 1.0]" : Arrays.toString(color)) + "\nscale "
				+ this.scales.getOrDefault(unit, 1f) + "\n";
	}

	/** Without what a hit or a cast has already changed for good. */
	String lookNow(final CUnit unit) {
		return look(unit).replaceAll("(?m)^CAbility.*$\n", "").replaceAll("(?m)^\\.(stats\\.)?(life|mana)=.*$\n", "")
				.replaceAll("(?m)^\\.lastDamage.*$\n", "");
	}

	static Object native_(final String owner, final String name, final Object... arguments) throws Throwable {
		for (final Method method : Class.forName("com.etheller.warsmash.parsers.jass." + owner).getDeclaredMethods()) {
			if (method.getName().equals(name) && (method.getParameterCount() == arguments.length)) {
				method.setAccessible(true);
				return call(method, null, arguments);
			}
		}
		throw new NoSuchMethodException(name);
	}

	void setLevel(final CUnit unit, final CAbility ability, final int level) throws Throwable {
		if (ability instanceof CLevelingAbility) {
			native_("AbilityNatives", "applyLevel", this.world.game, unit, ability.getAlias(), ability, level);
		}
	}

	@SuppressWarnings("unchecked")
	static Collection<CBuff> matching(final CUnit unit) throws Throwable {
		return (Collection<CBuff>) native_("UnitNatives", "matchingBuffs", unit, true, true, false, false, true, true,
				false);
	}

	void removeAll(final CUnit unit) throws Throwable {
		for (final CBuff buff : matching(unit)) {
			unit.removeByScript(this.world.game, buff);
		}
	}

	/** The same by a caster of each side on both units, so that they differ by nothing else. */
	void castOnBoth(final String id, final CUnit unit, final CUnit twin) {
		final Map<CUnit, CAbility> casters = new LinkedHashMap<>();
		for (final CUnit target : new CUnit[] { unit, twin }) {
			for (int player = 0; player < 2; player++) {
				final CUnit caster = this.world.place("Xh01", player, target.getX() + 100, target.getY() + 300);
				final CAbility ability = add(caster, War3ID.fromString(id));
				cast(caster, ability, target);
				casters.put(caster, ability);
			}
		}
		steps(16);
		// The computer would have them cast on.
		casters.forEach((caster, ability) -> caster.remove(this.world.game, ability));
	}

	String clear(final String result) {
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		steps(3);
		this.uses++;
		return result;
	}

	static String difference(final CUnit expected, final CUnit unit) {
		return difference(state(expected), state(unit));
	}

	static String difference(final String expected, final String is) {
		final List<String> missing = new ArrayList<>(Arrays.asList(expected.split("\n")));
		final List<String> added = new ArrayList<>(Arrays.asList(is.split("\n")));
		for (final String line : is.split("\n")) {
			missing.remove(line);
		}
		for (final String line : expected.split("\n")) {
			added.remove(line);
		}
		final StringBuilder text = new StringBuilder();
		missing.stream().limit(5).forEach(line -> text.append(" -" + line));
		added.stream().limit(5).forEach(line -> text.append(" +" + line));
		return text.toString();
	}

	static String state(final CUnit unit) {
		final StringBuilder text = new StringBuilder();
		describe(text, "", unit, 0);
		for (final CAbility ability : unit.getAbilities()) {
			text.append(ability.getClass().getSimpleName() + " " + ability.getAlias() + "\n");
		}
		return text.append("off " + ((List<?>) TestObjects.get(unit, "disabledAbilities")).size() + "\n").toString();
	}

	static void describe(final StringBuilder text, final String path, final Object value, final int depth) {
		if (value instanceof Float) {
			text.append(path + "=" + (Math.round((Float) value * 100) / 100f) + "\n");
		}
		else if ((value == null) || (value instanceof Number) || (value instanceof String) || (value instanceof Boolean)
				|| (value instanceof War3ID) || (value instanceof Enum)) {
			text.append(path + "=" + value + "\n");
		}
		else if (((value instanceof CUnit) && (depth > 0)) || (value instanceof CUnitType)
				|| (value instanceof CSimulation)) {
			return;
		}
		else if (value.getClass().isArray()) {
			for (int i = 0; i < Array.getLength(value); i++) {
				describe(text, path + "[" + i + "]", Array.get(value, i), depth + 1);
			}
		}
		else if (value instanceof Map) {
			for (final Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
				if (!((entry.getValue() instanceof Collection) && ((Collection<?>) entry.getValue()).isEmpty())) {
					describe(text, path + "{" + entry.getKey() + "}", entry.getValue(), depth + 1);
				}
			}
		}
		else if (value instanceof Collection) {
			text.append(path + ".size=" + ((Collection<?>) value).size() + "\n");
			for (final Object element : (Collection<?>) value) {
				describe(text, path + "[]", element, depth + 1);
			}
		}
		else if ((value instanceof CAbility) || value.getClass().getName().contains("Behavior")
				|| !value.getClass().getName().startsWith("com.etheller") || (depth > 4)) {
			text.append(path + ":" + value.getClass().getSimpleName() + "\n");
		}
		else {
			for (Class<?> type = value.getClass(); type != Object.class; type = type.getSuperclass()) {
				for (final Field field : type.getDeclaredFields()) {
					if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()
							&& !CLASS_FIELDS_LEFT_OUT.contains(field.getName())) {
						describe(text, path + "." + field.getName(), TestObjects.get(value, field.getName()), depth + 1);
					}
				}
			}
		}
	}
}
