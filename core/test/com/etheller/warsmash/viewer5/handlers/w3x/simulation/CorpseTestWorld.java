package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveAutoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderPassive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** Units that leave corpses, and what makes something of them. */
abstract class CorpseTestWorld extends SimulationTestWorld {
	static final War3ID FOOTMAN = War3ID.fromString("hfoo");
	static final War3ID KNIGHT = War3ID.fromString("hkni");
	static final War3ID SKELETON = War3ID.fromString("uske");
	static final War3ID TAUREN = War3ID.fromString("otau");
	static final War3ID CASTER = War3ID.fromString("unec");
	static final int DEATH = 2;
	static final int FLESH = 4;
	static final int BONES = 6;
	static final int GONE = ((DEATH + FLESH + BONES) * SECOND) + 6;
	static final int FOOD = 2;
	static final float X = 2560;
	static final float Y = 2560;
	static final EnumSet<CTargetType> CORPSES = EnumSet.of(CTargetType.GROUND, CTargetType.DEAD);

	@BeforeEach
	void corpses() {
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT, TAUREN, SKELETON, CASTER }) {
			leavesCorpse(type(id, false, 2, 0, 0));
		}
		TestObjects.set(this.types.get(SKELETON), "raise", false);
		prepare();
	}

	static CUnitType leavesCorpse(final CUnitType type) {
		TestObjects.set(type, "raise", true);
		TestObjects.set(type, "decay", true);
		TestObjects.set(type, "cargoSize", 1);
		TestObjects.set(type, "deathTime", (float) DEATH);
		TestObjects.set(type, "foodUsed", FOOD);
		TestObjects.set(type, "maxLife", 1000);
		TestObjects.set(type, "castPoint", 0.3f);
		TestObjects.set(type, "castBackswingPoint", 0.5f);
		return type;
	}

	/** After every new game. */
	void prepare() {
		final CGameplayConstants constants = this.game.getGameplayConstants();
		TestObjects.set(constants, "decayTime", (float) FLESH);
		TestObjects.set(constants, "boneDecayTime", (float) BONES);
		TestObjects.set(constants, "dissipateTime", (float) BONES);
		TestObjects.set(constants, "foodCeiling", 100);
		for (int i = 0; i < PLAYERS; i++) {
			player(i).setAlliance(i, CAllianceType.SHARED_SPELLS, true);
			player(i).setAlliance(i, CAllianceType.SHARED_XP, true);
		}
	}

	void newGame() throws IOException {
		makeGame();
		prepare();
	}

	CPlayer player(final int index) {
		return this.game.getPlayer(index);
	}

	/** Made as a script makes it: it counts and it eats. */
	CUnit unit(final War3ID type, final int owner, final float x, final float y) {
		return this.game.createUnitSimple(type, owner, x, y, 270);
	}

	/** One that is dead since these many steps. */
	CUnit corpse(final War3ID type, final int owner, final float x, final float y, final int steps) {
		final CUnit unit = unit(type, owner, x, y);
		run(1);
		unit.kill(this.game);
		run(steps);
		return unit;
	}

	/** An ability of the shipped files with one level. */
	CAbility shipped(final String file, final String id, final int handleId, final EnumSet<CTargetType> targets,
			final float area, final float range, final float cooldown, final float duration, final String... data) {
		final Object[] config = AutocastRig.config(file, id);
		final War3ID rawcode = War3ID.fromString(id);
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(EnumSet.copyOf(targets), area,
				range, 0, cooldown, duration, duration, new ArrayList<>(List.of(War3ID.fromString("Bdef"))),
				new ArrayList<>(), 0, new ArrayList<>(Arrays.asList(data)), null, new ArrayList<>());
		final List<CAbilityTypeAbilityBuilderLevelData> levels = new ArrayList<>(Collections.singletonList(level));
		final Map<String, Object> store = new LinkedHashMap<>();
		store.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element(id, new DataTable(null)));
		store.put(ABLocalStoreKeys.LEVELDATA, levels);
		store.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		store.put(ABLocalStoreKeys.ALIAS, rawcode);
		store.put(ABLocalStoreKeys.CODE, rawcode);
		final AbilityBuilderConfiguration configuration = (AbilityBuilderConfiguration) config[0];
		return targets.isEmpty() ? new CAbilityAbilityBuilderPassive(handleId, rawcode, rawcode, levels, configuration, store)
				: new CAbilityAbilityBuilderActiveAutoTarget(handleId, rawcode, rawcode, levels, configuration, store);
	}

	/** The same for a spell that is cast on a unit; it can be cast by itself too. */
	CAbilityAbilityBuilderActiveUnitTarget shippedOnUnit(final String file, final String id, final EnumSet<CTargetType> targets,
			final float range, final float cooldown, final float duration, final String... data) {
		final CAbility shipped = shipped(file, id, nextId(), targets, 0, range, cooldown, duration, data);
		@SuppressWarnings("unchecked")
		final CAbilityAbilityBuilderActiveUnitTarget spell = new CAbilityAbilityBuilderActiveUnitTarget(nextId(),
				War3ID.fromString(id), War3ID.fromString(id),
				(List<CAbilityTypeAbilityBuilderLevelData>) TestObjects.get(shipped, "levelData"),
				(AbilityBuilderConfiguration) TestObjects.get(shipped, "config"),
				(Map<String, Object>) TestObjects.get(shipped, "localStore"));
		return spell;
	}

	<T extends CAbility> T give(final CUnit unit, final T ability) {
		unit.add(this.game, ability);
		return ability;
	}

	int nextId() {
		return this.game.getHandleIdAllocator().createHandleId();
	}

	/** Also the ones that were made in this step. */
	List<CUnit> allUnits() {
		final List<CUnit> all = new ArrayList<>(this.game.getUnits());
		for (final Object unit : (List<?>) TestObjects.get(this.game, "newUnits")) {
			all.add((CUnit) unit);
		}
		return all;
	}

	List<CUnit> unitsOf(final War3ID type) {
		final List<CUnit> found = new ArrayList<>();
		for (final CUnit unit : allUnits()) {
			if (unit.getTypeId().equals(type) && !unit.isDead()) {
				found.add(unit);
			}
		}
		return found;
	}

	/** The living count for their players and eat, and nothing else does. */
	String books() {
		return books(true);
	}

	String books(final boolean withFood) {
		final StringBuilder wrong = new StringBuilder();
		for (int i = 0; i < PLAYERS; i++) {
			int food = 0;
			for (final CUnit unit : allUnits()) {
				if ((unit.getPlayerIndex() == i) && !unit.isAnimatedCorpse() && unit.isInUnitCount()
						&& (!unit.isDead() || unit.isFalseDeath())) {
					food += unit.getFoodUsed();
				}
			}
			for (final War3ID type : this.types.keySet()) {
				int count = 0;
				for (final CUnit unit : allUnits()) {
					if ((unit.getPlayerIndex() == i) && unit.getTypeId().equals(type) && !unit.isAnimatedCorpse()
							&& unit.isInUnitCount() && (!unit.isDead() || unit.isFalseDeath())) {
						count++;
					}
				}
				// An upgraded building goes on counting for what it was.
				if (!this.types.get(type).isBuilding() && (player(i).getTechtreeUnlocked(type) != count)) {
					wrong.append(" player ").append(i).append(" counts ").append(player(i).getTechtreeUnlocked(type))
							.append(" of ").append(count).append(' ').append(type);
				}
			}
			if (withFood && (player(i).getFoodUsed() != food)) {
				wrong.append(" player ").append(i).append(" feeds ").append(player(i).getFoodUsed()).append(" of ").append(food);
			}
		}
		return wrong.toString();
	}

	long checksum() {
		long sum = this.game.getGameTurnTick();
		for (final CUnit unit : this.game.getUnits()) {
			sum = (sum * 31) + unit.getHandleId();
			sum = (sum * 31) + unit.getTypeId().getValue();
			sum = (sum * 31) + Float.floatToIntBits(unit.getX());
			sum = (sum * 31) + Float.floatToIntBits(unit.getY());
			sum = (sum * 31) + Float.floatToIntBits(unit.getLife());
			sum = (sum * 31) + (unit.isHidden() ? 1 : 0) + (unit.isUsableCorpse() ? 2 : 0) + (unit.isBoneCorpse() ? 4 : 0);
			sum = (sum * 31) + unit.getPlayerIndex() + (64 * unit.getAbilities().size());
		}
		for (int i = 0; i < PLAYERS; i++) {
			sum = (sum * 31) + player(i).getFoodUsed();
		}
		return sum;
	}

	/** Runs a native on the simulation of this test; missing types are declared as they are asked for. */
	void script(final String name, final JassValue... arguments) {
		try {
			final JassProgram program = new JassProgram();
			final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
			final Object environment = TestObjects.allocate(environmentType);
			TestObjects.set(environment, "jassProgramVisitor", program);
			TestObjects.set(environment, "simulation", this.game);
			TestObjects.set(environment, "meleeUI", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> null));
			final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
					.getDeclaredConstructor(environmentType);
			constructor.setAccessible(true);
			script(program, constructor.newInstance(environment), "register", name, arguments);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Runs one of the natives that a method of the given object registers. */
	static Object script(final JassProgram program, final Object natives, final String registering, final String name,
			final JassValue... arguments) {
		try {
			final Method register = natives.getClass().getDeclaredMethod(registering);
			register.setAccessible(true);
			for (boolean registered = false; !registered;) {
				try {
					register.invoke(natives);
					registered = true;
				}
				catch (final InvocationTargetException e) {
					final String message = String.valueOf(e.getCause().getMessage());
					if (!message.startsWith("Unknown type: ")) {
						throw e;
					}
					program.getGlobalScope().loadTypeDefinition(message.substring("Unknown type: ".length()), "handle");
				}
			}
			return program.getJassNativeManager().getUndeclaredNative(name).call(List.of(arguments), program.getGlobalScope(),
					TestObjects.allocate(TriggerExecutionScope.class));
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	static JassValue handle(final Object value) {
		final GlobalScope globals = new JassProgram().getGlobalScope();
		globals.loadTypeDefinition("unit", "handle");
		return new HandleJassValue(globals.getHandleType("handle"), value);
	}
}
