package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.Reader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** How far the abilities that raise a corpse look for one when they cast by themselves. */
class AutoCastCorpseRangeTest {
	private static final int CAST_ID = 1;
	private static final float X = 2048;
	private static final float Y = 2048;
	private static final float AREA = 900;
	private static List<AbilityBuilderParser> parsed;

	private CWorldCollision collision;
	private CSimulation simulation;
	private float castRange;
	private CPlayer player;

	@BeforeEach
	void setUp() throws Exception {
		if (parsed == null) {
			try (Reader reader = Files.newBufferedReader(Path.of("assets/abilityBehaviors/RaiseDead.json"),
					StandardCharsets.UTF_8)) {
				parsed = AbilityBuilderGsonBuilder.create().fromJson(reader, AbilityBuilderFile.class)
						.getAbilityList();
			}
		}
		this.collision = new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f);
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "worldCollision", this.collision);
		this.player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(this.player, "mapControl", CMapControl.USER);
		TestObjects.set(this.simulation, "players", List.of(this.player));
		this.castRange = 200;
	}

	private static CUnit unit(final float x, final float y, final float collisionSize, final float typeAcquisition,
			final float life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "defaultAcquisitionRange", typeAcquisition);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "acquisitionRange", typeAcquisition);
		TestObjects.set(unit, "life", life);
		for (final String part : new String[] { "Placement", "Death", "Movement" }) {
			TestObjects.set(unit, part.toLowerCase(Locale.ROOT), newState("CUnit" + part + "State"));
		}
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		return unit;
	}

	private static Object newState(final String name) {
		try {
			final Constructor<?> constructor = Class.forName(CUnit.class.getPackage().getName() + "." + name)
					.getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static CUnit caster(final float collisionSize, final float typeAcquisition) {
		return unit(X, Y, collisionSize, typeAcquisition, 100);
	}

	/** A Footman's. */
	private CUnit corpse(final float distance) {
		return corpseAt(X + distance, Y);
	}

	private CUnit corpseAt(final float x, final float y) {
		final CUnit corpse = unit(x, y, 31, 500, 0);
		TestObjects.set(TestObjects.get(corpse, "death"), "freshCorpse", true);
		TestObjects.set(TestObjects.get(corpse, "death"), "corpse", true);
		this.collision.addUnit(corpse);
		return corpse;
	}

	/** The corpse the ability finds; its two searches, whether there is one and which, must agree. */
	@SuppressWarnings("unchecked")
	private CUnit found(final String abilityId, final CUnit caster, final boolean autoCast) {
		final AbilityBuilderParser parser = parsed.stream()
				.filter(p -> p.getIds().stream().anyMatch(dupe -> dupe.getId().equals(abilityId))).findFirst().get();
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.ABILITY,
				Proxy.newProxyInstance(AbilityBuilderActiveAbility.class.getClassLoader(),
						new Class<?>[] { AbilityBuilderActiveAbility.class }, (proxy, method, arguments) -> {
							switch (method.getName()) {
							case "getArea":
								return AREA;
							case "getCastRange":
								return this.castRange;
							case "getTargetsAllowed":
								return EnumSet.noneOf(CTargetType.class);
							default:
								throw new UnsupportedOperationException(method.getName());
							}
						}));
		if (autoCast) {
			localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, CAST_ID), true);
		}
		boolean exists = true;
		for (final ABCondition condition : parser.getExtraCastConditions()) {
			exists &= condition.callback(this.simulation, caster, localStore, CAST_ID);
		}
		for (final ABAction action : (List<ABAction>) TestObjects.get(parser.getSpecialFields(),
				"autoAquireTarget")) {
			action.runAction(this.simulation, caster, localStore, CAST_ID);
		}
		final CUnit corpse = (CUnit) localStore.get(ABLocalStoreKeys.ABILITYTARGETEDUNIT + CAST_ID);
		assertEquals(exists, corpse != null);
		return corpse;
	}

	private void assertReach(final String abilityId, final CUnit caster, final float reached, final float missed) {
		final CUnit far = corpse(missed);
		assertNull(found(abilityId, caster, true), abilityId + " at " + missed);
		this.collision.removeUnit(far);
		final CUnit near = corpse(reached);
		assertSame(near, found(abilityId, caster, true), abilityId + " at " + reached);
		this.collision.removeUnit(near);
	}

	@Test
	void raiseDeadReachesItsAcquisitionRangeBetweenTheFootprints() {
		assertReach("Arai", caster(16, 600), 660, 670);
	}

	@Test
	void theDistanceIsTheSameInEveryDirection() {
		final CUnit caster = caster(16, 600);
		final float reached = (float) (660 / Math.sqrt(2));
		final float missed = (float) (670 / Math.sqrt(2));
		final CUnit far = corpseAt(X - missed, Y + missed);
		assertNull(found("Arai", caster, true));
		this.collision.removeUnit(far);
		assertSame(corpseAt(X - reached, Y + reached), found("Arai", caster, true));
	}

	@Test
	void raiseDeadOfAnotherTypeTakesItsOwnRange() {
		assertReach("Arai", caster(16, 300), 360, 370);
		assertReach("Arai", caster(16, 300), 360, 500);
		assertReach("Arai", caster(16, 800), 860, 870);
	}

	@Test
	void vengeanceReachesItsAcquisitionRangeBetweenTheFootprints() {
		assertReach("Avng", caster(32, 500), 540, 600);
	}

	@Test
	void aComputersCasterLooksNoLessFarThanItsMinimum() {
		TestObjects.set(this.player, "mapControl", CMapControl.COMPUTER);
		assertReach("Avng", caster(32, 500), 640, 700);
		assertReach("Arai", caster(16, 300), 660, 670);
		assertReach("Arai", caster(16, 800), 860, 870);
	}

	@Test
	void aRangeChangedByATriggerDoesNotCount() {
		for (final String abilityId : new String[] { "Arai", "Avng" }) {
			final CUnit caster = caster(16, 500);
			TestObjects.set(caster, "acquisitionRange", 100f);
			assertReach(abilityId, caster, 550, 570);
			TestObjects.set(caster, "acquisitionRange", 1200f);
			assertReach(abilityId, caster, 550, 570);
		}
	}

	@Test
	void aCasterThatCannotMoveLooksNoFartherThanItCanCast() {
		for (final String abilityId : new String[] { "Arai", "AUcb", "Avng" }) {
			final CUnit caster = caster(16, 600);
			TestObjects.set(TestObjects.get(caster, "movement"), "moveDisabled", true);
			assertReach(abilityId, caster, 220, 400);
		}
		final CUnit caster = caster(16, 600);
		TestObjects.set(TestObjects.get(caster, "movement"), "moveDisabled", true);
		this.castRange = 900;
		assertReach("Arai", caster, 660, 670);
	}

	/** Measured for a Crypt Lord whose acquisition range is 500. */
	@Test
	void carrionBeetlesKeepTheirMeasuredReach() {
		assertReach("AUcb", caster(48, 500), 660, 719);
	}

	@Test
	void theNearerCorpseIsTaken() {
		final CUnit caster = caster(16, 600);
		corpse(400);
		final CUnit near = corpse(300);
		corpse(500);
		assertSame(near, found("Arai", caster, true));
	}

	@Test
	void aCastGivenByThePlayerStillTakesTheArea() {
		final CUnit corpse = corpse(850);
		assertSame(corpse, found("Arai", caster(16, 600), false));
		assertNull(found("Arai", caster(16, 600), true));
	}
}
