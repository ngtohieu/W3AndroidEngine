package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld.FIGHTER;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * The spheres around a caster: one is used up by every attack and spell, a spell sends it to its target, and they come
 * back one by one.
 */
class CasterSpheresTest {
	private static final War3ID CASTER = War3ID.fromString("ycas");
	private static final War3ID SPHERES = War3ID.fromString("Asph");
	private static final War3ID BOLT = War3ID.fromString("Abol");
	/** From the order to the launch of the sphere, and longer than the cast takes. */
	private static final int LAUNCH_STEPS = 6;
	private static final int STEPS_AFTER = 160;
	private static final int NEVER = -1;

	private static final Map<String, Consumer<CasterSpheresTest>> CHANGES = new LinkedHashMap<>();
	static {
		CHANGES.put("nothing", test -> {
		});
		CHANGES.put("caster dies", test -> test.caster.kill(test.world.game));
		CHANGES.put("caster removed", test -> test.world.game.removeUnit(test.caster));
		CHANGES.put("target dies", test -> test.target.kill(test.world.game));
		CHANGES.put("target removed", test -> test.world.game.removeUnit(test.target));
		CHANGES.put("spheres taken away",
				test -> test.caster.remove(test.world.game, test.caster.getAbilityByRawcode(SPHERES)));
		CHANGES.put("spell taken away",
				test -> test.caster.remove(test.world.game, test.caster.getAbilityByRawcode(BOLT)));
		CHANGES.put("ordered to stop", test -> test.caster.order(test.world.game, OrderIds.stop, null));
		CHANGES.put("given away", test -> {
			// Both, or it would attack the target and use up more spheres.
			test.target.changeOwner(test.world.game, 2, true);
			test.caster.changeOwner(test.world.game, 2, true);
		});
	}

	private OldSaveWorld world;
	private CUnit caster;
	private CUnit target;
	/** Spheres shown now, by the unit they are on. */
	private final Map<Integer, Integer> shown = new TreeMap<>();
	private String strictBefore;

	@BeforeEach
	void failuresOfActionsFailTheTest() {
		this.strictBefore = System.setProperty("warsmash.abilityBuilderStrict", "true");
	}

	@AfterEach
	void asBefore() {
		if (this.strictBefore == null) {
			System.clearProperty("warsmash.abilityBuilderStrict");
		}
		else {
			System.setProperty("warsmash.abilityBuilderStrict", this.strictBefore);
		}
	}

	private OldSaveWorld newWorld(final String castPoint) {
		try {
			final OldSaveWorld made = new OldSaveWorld(
					"[ycas]" + FIGHTER + "acquire=0\ntype=\nmanaN=900\nmana0=900\nHP=1000\nabilList=Asph,Abol\ncastpt="
							+ castPoint + "\n[yliv]" + FIGHTER + "acquire=0\nweapsOn=0\ntype=\nHP=3000\nregenHP=0\n",
					"[Asph]\ncode=Asph\nlevels=1\nCool1=2\nHeroDur1=0.3\nTargetattachcount=3\nMissileart=sphere.mdx\n"
							+ "[Abol]\ncode=AHtb\nlevels=1\nRng1=1000\nCost1=10\nCool1=0.1\nDataA1=10\nDur1=1\nHeroDur1=1\n"
							+ "Missilespeed=2000\nMissileHoming=1\nBuffID1=BPSE\ntargs1=ground,enemy,friend,self,organic\n");
			TestObjects.set(made.game, "simulationRenderController", counting(OldSaveWorld.renderer()));
			return made;
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private SimulationRenderController counting(final SimulationRenderController renderer) {
		return (SimulationRenderController) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					if (method.getName().startsWith("spawnPersistentSpellEffectOnUnit")
							&& SPHERES.equals(args[1])) {
						return sphereOn(((CUnit) args[0]).getHandleId());
					}
					if (method.getName().equals("removeUnit")) {
						this.shown.remove(((CUnit) args[0]).getHandleId());
					}
					try {
						return method.invoke(renderer, args);
					}
					catch (final InvocationTargetException e) {
						throw e.getCause();
					}
				});
	}

	private Object sphereOn(final int unit) {
		this.shown.merge(unit, 1, Integer::sum);
		final boolean[] gone = new boolean[1];
		return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderComponentModel.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "remove":
						if (!gone[0]) {
							gone[0] = true;
							this.shown.computeIfPresent(unit, (id, count) -> count == 1 ? null : count - 1);
						}
						return null;
					case "hashCode":
						return System.identityHashCode(proxy);
					case "equals":
						return proxy == args[0];
					default:
						return method.getReturnType() == boolean.class ? (Object) false
								: method.getReturnType() == float.class ? (Object) 0f : null;
					}
				});
	}

	private int spheres() {
		return this.shown.getOrDefault(this.caster.getHandleId(), 0);
	}

	private Collection<?> missiles() {
		final List<Object> missiles = new ArrayList<>((Collection<?>) TestObjects.get(this.world.game, "projectiles"));
		missiles.addAll((Collection<?>) TestObjects.get(this.world.game, "newProjectiles"));
		return missiles;
	}

	private void place(final String castPoint) {
		this.shown.clear();
		this.world = newWorld(castPoint);
		this.caster = this.world.game.createUnit(CASTER, 0, 1500, 2000, 0);
		// Its own unit, which it does not attack before it is told to.
		this.target = this.world.game.createUnit(War3ID.fromString("yliv"), 0, 2100, 2000, 0);
		this.world.step(5);
		assertEquals(3, spheres());
	}

	private void cast(final CUnit at) {
		this.caster.order(this.world.game, new COrderTargetWidget(0,
				this.caster.getAbilityByRawcode(BOLT).getHandleId(), OrderIds.thunderbolt, at.getHandleId(), false), false);
	}

	private void saveAndLoad() throws IOException {
		final byte[] save = this.world.save();
		this.world = newWorld("0.5");
		this.world.load(save, CReplay.FORMAT_VERSION);
	}

	@Test
	void aSpellSendsOneSphereToItsTargetAndTheyComeBackOneByOne() {
		place("0.5");
		cast(this.target);
		this.world.step(1);
		assertEquals(2, spheres());
		assertEquals(0, missiles().size());
		this.world.step(LAUNCH_STEPS);
		assertEquals(1, missiles().size());
		this.world.step(35);
		assertEquals(3, spheres());
		assertEquals(0, missiles().size());
	}

	@Test
	void anAttackTakesASphereAndSendsNone() {
		place("0.5");
		this.target.setPoint(1580, 2000, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
		this.caster.order(this.world.game,
				new COrderTargetWidget(0, this.caster.getFirstAbilityOfType(CAbilityAttack.class).getHandleId(),
						OrderIds.attack, this.target.getHandleId(), false),
				false);
		this.world.step(2);
		assertEquals(2, spheres());
		this.world.step(LAUNCH_STEPS);
		assertEquals(0, missiles().size());
	}

	@Test
	void whatHappensToTheCasterOrTheTargetLeavesNoSphereAndNoMissileBehind() {
		for (final Map.Entry<String, Consumer<CasterSpheresTest>> change : CHANGES.entrySet()) {
			for (final int steps : new int[] { 0, 1, LAUNCH_STEPS - 1, LAUNCH_STEPS, LAUNCH_STEPS + 1, 20 }) {
				place("0.5");
				cast(this.target);
				this.world.step(steps);
				change.getValue().accept(this);
				final String when = change.getKey() + " after " + steps + " steps";
				if (!hasSpheres()) {
					assertEquals(0, spheres(), when);
				}
				this.world.step(STEPS_AFTER);
				assertEquals(0, missiles().size(), when);
				assertEquals(hasSpheres() ? Collections.singletonMap(this.caster.getHandleId(), 3) : Collections.emptyMap(),
						this.shown, when);
			}
		}
	}

	private boolean hasSpheres() {
		for (final CAbility ability : this.caster.getAbilities()) {
			if (SPHERES.equals(ability.getAlias())) {
				return this.world.game.getUnit(this.caster.getHandleId()) == this.caster;
			}
		}
		return false;
	}

	@Test
	void spheresTakenAwayDuringACastSendNoSphere() {
		place("0.5");
		cast(this.target);
		this.world.step(1);
		this.caster.remove(this.world.game, this.caster.getAbilityByRawcode(SPHERES));
		// The bolt launches its own missile later, at the cast point.
		for (int step = 0; step < LAUNCH_STEPS; step++) {
			this.world.step(1);
			assertEquals(0, missiles().size(), "step " + step);
		}
	}

	@Test
	void aCastWithoutACastPointAndOneAtTheCasterItselfSendTheSphereSomewhere() {
		for (final String castPoint : new String[] { "0", "0.5" }) {
			for (final boolean self : new boolean[] { false, true }) {
				place(castPoint);
				cast(self ? this.caster : this.target);
				this.world.step(LAUNCH_STEPS + 2);
				assertEquals(2, spheres(), castPoint + " " + self);
				this.world.step(STEPS_AFTER);
				assertEquals(0, missiles().size(), castPoint + " " + self);
				assertEquals(3, spheres(), castPoint + " " + self);
			}
		}
	}

	@Test
	void aSaveAtEveryMomentChangesNothing() throws IOException {
		for (final Map.Entry<String, Consumer<CasterSpheresTest>> change : CHANGES.entrySet()) {
			String unsaved = null;
			for (final int saveAt : new int[] { NEVER, 0, 1, LAUNCH_STEPS - 1, LAUNCH_STEPS, LAUNCH_STEPS + 1, 45 }) {
				place("0.5");
				cast(this.target);
				this.world.step(2);
				change.getValue().accept(this);
				for (int step = 0; step < STEPS_AFTER; step++) {
					if (step == saveAt) {
						saveAndLoad();
					}
					this.world.step(1);
				}
				if (saveAt == NEVER) {
					unsaved = this.world.describe();
				}
				else {
					assertEquals(unsaved, this.world.describe(), change.getKey() + ", saved " + saveAt + " steps after");
				}
			}
		}
	}
}
