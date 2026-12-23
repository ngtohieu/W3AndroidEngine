package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeedPcnt;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The move speed of a polymorphed or hexed unit, by the speed actions of the engine's own ability file. */
class PolymorphSpeedTest {
	private static final War3ID TYPE = War3ID.fromString("hfoo");
	private static final War3ID SHEEP = War3ID.fromString("nshe");
	private static final War3ID FROG = War3ID.fromString("nfro");

	private final List<ABAction> onAdd = new ArrayList<>();
	private final List<ABAction> onRemove = new ArrayList<>();
	private CSimulation game;
	private CUnit unit;

	@BeforeEach
	void setUp() throws IOException {
		try (Reader reader = Files.newBufferedReader(Paths.get("assets/abilityBehaviors/Polymorph.json"),
				StandardCharsets.UTF_8)) {
			collect(new JsonParser().parse(reader), AbilityBuilderGsonBuilder.create());
		}
		assertEquals(1, this.onAdd.size());
		assertEquals(1, this.onRemove.size());
		final Map<War3ID, CUnitType> types = new HashMap<>();
		types.put(TYPE, type(270, 0));
		types.put(SHEEP, type(100, 90));
		types.put(FROG, type(120, 80));
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		TestObjects.set(unitData, "unitIdToUnitType", types);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "minUnitSpeed", 150f);
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "unitData", unitData);
		TestObjects.set(this.game, "gameplayConstants", constants);
		this.unit = new CUnit(1, 0, 0f, 0f, 100f, TYPE, 0f, 0f, 100, 0f, 0, 270, 522, 150, types.get(TYPE));
	}

	private static CUnitType type(final int speed, final int minSpeed) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "speed", speed);
		TestObjects.set(type, "minSpeed", minSpeed);
		return type;
	}

	/** The speed actions of the buff, wherever in the file it is made. */
	private void collect(final JsonElement json, final Gson gson) {
		if (json.isJsonArray()) {
			for (final JsonElement each : json.getAsJsonArray()) {
				collect(each, gson);
			}
		}
		else if (json.isJsonObject()) {
			final JsonObject object = json.getAsJsonObject();
			speedActions(object.get("onAddActions"), this.onAdd, gson);
			speedActions(object.get("onRemoveActions"), this.onRemove, gson);
			for (final Map.Entry<String, JsonElement> entry : object.entrySet()) {
				collect(entry.getValue(), gson);
			}
		}
	}

	private static void speedActions(final JsonElement actions, final List<ABAction> out, final Gson gson) {
		if (actions != null) {
			for (final JsonElement action : actions.getAsJsonArray()) {
				if ("setSpeed".equals(action.getAsJsonObject().get("type").getAsString())) {
					out.add(gson.fromJson(action, ABAction.class));
				}
			}
		}
	}

	private Map<String, Object> cast(final War3ID form) {
		final Map<String, Object> localStore = new HashMap<>();
		localStore.put(ABLocalStoreKeys.combineUserKey("unitType", 1), form);
		this.onAdd.get(0).runAction(this.game, this.unit, localStore, 1);
		return localStore;
	}

	private void end(final Map<String, Object> cast) {
		this.onRemove.get(0).runAction(this.game, this.unit, cast, 1);
	}

	@Test
	void aSpeedUpgradeIsThereAfterwards() {
		new CUpgradeEffectMovementSpeedPcnt(0.1f, 0f).apply(this.game, this.unit, 1);
		final Map<String, Object> polymorph = cast(SHEEP);
		assertEquals(100f, this.unit.getSpeed(), 0.001f);
		end(polymorph);
		assertEquals(297f, this.unit.getSpeed(), 0.001f);
	}

	@Test
	void aScriptsSpeedIsThereAfterwards() {
		this.unit.setSpeed(333.5f);
		end(cast(SHEEP));
		assertEquals(333.5f, this.unit.getSpeed(), 0.001f);
	}

	@Test
	void anUpgradeThatComesMeanwhileStays() {
		final Map<String, Object> polymorph = cast(SHEEP);
		final CUpgradeEffectMovementSpeed upgrade = new CUpgradeEffectMovementSpeed(27, 0);
		upgrade.apply(this.game, this.unit, 1);
		assertEquals(127f, this.unit.getSpeed(), 0.001f);
		end(polymorph);
		assertEquals(297f, this.unit.getSpeed(), 0.001f);
		upgrade.unapply(this.game, this.unit, 1);
		assertEquals(270f, this.unit.getSpeed(), 0.001f);
	}

	@Test
	void twoFormsAtOnceLeaveTheSpeedFromBeforeBoth() {
		this.unit.setSpeed(300);
		for (final boolean firstEndsFirst : new boolean[] { true, false }) {
			final Map<String, Object> polymorph = cast(SHEEP);
			final Map<String, Object> hex = cast(FROG);
			assertEquals(120f, this.unit.getSpeed(), 0.001f);
			end(firstEndsFirst ? polymorph : hex);
			end(firstEndsFirst ? hex : polymorph);
			assertEquals(300f, this.unit.getSpeed(), 0.001f);
		}
	}

	@Test
	void theUnitsOwnMinimumHoldsAgain() {
		final Map<String, Object> polymorph = cast(SHEEP);
		this.unit.nonStackingStatBuffs.add(new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "slow", -0.5f));
		CUnitStats.computeDerivedFields(this.unit, NonStackingStatBuffType.MVSPDPCT);
		assertEquals(90f, this.unit.getSpeed(), 0.001f);
		end(polymorph);
		assertEquals(150f, this.unit.getSpeed(), 0.001f);
	}

	/** Such a game did not keep the unit's own speed. */
	@Test
	void aFormFromAnOlderSaveEndsWithTheTypesSpeed() {
		final Map<String, Object> polymorph = cast(SHEEP);
		this.unit.stats.formSpeeds = 0;
		this.unit.stats.speedOverForm = 0;
		end(polymorph);
		assertEquals(270f, this.unit.getSpeed(), 0.001f);
	}

	/** A saved buff keeps its action objects, so a form from such a game ends with the action of that time. */
	@Test
	void theEndActionOfAnOlderSaveEndsTheForm() {
		final String ownType = "{\"type\":\"getUnitType\",\"unit\":{\"type\":\"getBuffedUnit\"}}";
		final ABAction olderEnd = AbilityBuilderGsonBuilder.create()
				.fromJson("{\"type\":\"setSpeed\",\"unit\":{\"type\":\"getBuffedUnit\"},\"minSpeedOfType\":" + ownType
						+ ",\"value\":{\"type\":\"getUnitTypeSpeed\",\"id\":" + ownType + "}}", ABAction.class);
		final Map<String, Object> polymorph = cast(SHEEP);
		this.unit.stats.formSpeeds = 0;
		this.unit.stats.speedOverForm = 0;
		olderEnd.runAction(this.game, this.unit, polymorph, 1);
		assertEquals(270f, this.unit.getSpeed(), 0.001f);
		end(cast(SHEEP));
		assertEquals(270f, this.unit.getSpeed(), 0.001f);
	}
}
