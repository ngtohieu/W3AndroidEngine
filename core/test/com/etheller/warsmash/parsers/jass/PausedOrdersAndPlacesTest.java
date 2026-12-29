package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionCreateUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

/** What a paused unit refuses, where a summoned ward stands and which objects are numbered when made. */
class PausedOrdersAndPlacesTest {
	private NativeTestWorld world;

	@BeforeEach
	void newWorld() throws Exception {
		this.world = new NativeTestWorld();
	}

	private JassValue call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(StagedNatives.value(argument));
		}
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	private boolean ask(final String name, final Object... arguments) {
		return call(name, arguments).visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void aPausedUnitRefusesImmediateOrdersAndItsItemsButAcceptsStop() {
		final CUnit hero = this.world.game.createUnit(War3ID.fromString("Xh01"), 0, 600, 600, 270);
		final CItem potion = this.world.game.createItem(War3ID.fromString("xi02"), 600, 600);
		hero.getInventoryData().giveItem(this.world.game, hero, potion, false);
		call("PauseUnit", hero, BooleanJassValue.TRUE);
		assertFalse(ask("IssueImmediateOrder", hero, "holdposition"));
		assertTrue(ask("IssueImmediateOrder", hero, "stop"));
		assertFalse(ask("UnitUseItem", hero, potion));
		assertFalse(ask("UnitDropItemPoint", hero, potion, 700.0, 700.0));
		assertFalse(ask("UnitDropItemSlot", hero, potion, IntegerJassValue.of(1)));
		call("PauseUnit", hero, BooleanJassValue.FALSE);
		assertTrue(ask("IssueImmediateOrder", hero, "holdposition"));
		assertTrue(ask("UnitDropItemPoint", hero, potion, 700.0, 700.0));
	}

	@Test
	void aWardSummonedOntoABuildingStandsBesideIt() {
		final CUnit caster = this.world.game.createUnit(War3ID.fromString("x001"), 0, 300, 300, 270);
		final Object type = this.world.game.getUnitData().getUnitType(War3ID.fromString("x005"));
		TestObjects.set(type, "movementType", MovementType.DISABLED);
		this.world.game.getUnitData().getUnitType(War3ID.fromString("x005")).getClassifications()
				.add(CUnitClassification.WARD);
		final CUnit building = this.world.game.createUnit(War3ID.fromString("x0b1"), 0, 1024, 1024, 270);
		final CUnit onTheBuilding = summon(caster, building.getX(), building.getY());
		assertTrue(this.world.game.getPathingGrid().isPathable(onTheBuilding.getX(), onTheBuilding.getY(),
				MovementType.FOOT, 16));
		final CUnit onOpenGround = summon(caster, 1500, 1500);
		assertEquals(1500, onOpenGround.getX());
		assertEquals(1500, onOpenGround.getY());
	}

	private CUnit summon(final CUnit caster, final float x, final float y) {
		final ABActionCreateUnit action = new ABActionCreateUnit();
		TestObjects.set(action, "id", new ABIDCallback() {
			@Override
			public War3ID callback(final CSimulation game, final CUnit unit, final Map<String, Object> store,
					final int castId) {
				return War3ID.fromString("x005");
			}

			@Override
			public String generateJassEquivalent(final JassTextGenerator generator) {
				return "";
			}
		});
		TestObjects.set(action, "loc", new ABLocationCallback() {
			@Override
			public AbilityPointTarget callback(final CSimulation game, final CUnit unit,
					final Map<String, Object> store, final int castId) {
				return new AbilityPointTarget(x, y);
			}

			@Override
			public String generateJassEquivalent(final JassTextGenerator generator) {
				return "";
			}
		});
		final Map<String, Object> store = new HashMap<>();
		action.runAction(this.world.game, caster, store, 0);
		return (CUnit) store.get(ABLocalStoreKeys.LASTCREATEDUNIT);
	}

	@Test
	void cameraSetupsAndGameCachesAreNumberedWhenMade(@TempDir final File folder) {
		final Files filesBefore = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(folder);
		try {
			numberSetupAndCache();
		}
		finally {
			StorageRoot.set(null);
			Gdx.files = filesBefore;
		}
	}

	private void numberSetupAndCache() {
		final Object plain = call("Location", 0.0, 0.0).visit(ObjectJassValueVisitor.getInstance());
		final int first = this.world.game.getHandleIdAllocator().handleIdOf(plain);
		final Object setup = call("CreateCameraSetup").visit(ObjectJassValueVisitor.getInstance());
		final Object cache = call("InitGameCache", "numbers.w3v").visit(ObjectJassValueVisitor.getInstance());
		call("Location", 0.0, 0.0);
		// Asked for the first time only after a later handle was made.
		assertEquals(first + 2, this.world.game.getHandleIdAllocator().handleIdOf(cache));
		assertEquals(first + 1, this.world.game.getHandleIdAllocator().handleIdOf(setup));
		// A script makes them again and again; none stays because it was numbered.
		assertLetGo("CreateCameraSetup");
		assertLetGo("InitGameCache", "numbers.w3v");
	}

	private void assertLetGo(final String name, final Object... arguments) {
		final List<WeakReference<Object>> made = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			made.add(new WeakReference<>(call(name, arguments).visit(ObjectJassValueVisitor.getInstance())));
		}
		for (int i = 0; (i < 50) && made.stream().anyMatch((one) -> one.get() != null); i++) {
			System.gc();
		}
		assertEquals(0, made.stream().filter((one) -> one.get() != null).count(), name);
	}
}
