package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CFogMaskSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAttackBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.BuilderBench.BenchUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderNoIcon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/** The data fields of the abilities of the behavior files that change what the ability does. */
class BuilderFieldsTest {
	private static final int CREEPS = 1;

	private final BuilderBench bench = new BuilderBench();
	private final BenchUnit unit = this.bench.unit(100, 100);

	private static final class NoFog extends CPlayerFogOfWar {
		private NoFog() {
			super(null);
		}

		@Override
		public boolean isVisible(final CFogMaskSettings fogMaskSettings, final PathingGrid pathingGrid, final float x,
				final float y) {
			return true;
		}
	}

	private BenchUnit unitOfLevel(final int level, final int player) {
		TestObjects.set(this.bench.game, "players", new ArrayList<>(Collections.nCopies(CREEPS + 4, null)));
		TestObjects.set(this.bench.game.getPlayer(0), "fogOfWar", TestObjects.allocate(NoFog.class));
		final BenchUnit unit = this.bench.unit(200, 100);
		TestObjects.set(unit.getUnitType(), "level", level);
		TestObjects.set(unit, "playerIndex", player);
		return unit;
	}

	private String polymorph(final String id, final String highestLevel, final BenchUnit target) {
		final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) this.bench.realAbility(id, this.unit, 1,
				highestLevel, "nshe", "nshf", "nsha", "nshw", "0", "0", "0", "0");
		final String[] answer = { null };
		ability.checkCanTarget(this.bench.game, this.unit, 0, ability.getBaseOrderId(), false, target,
				new AbilityTargetCheckReceiver<CWidget>() {
					@Override
					public void targetOk(final CWidget target) {
						answer[0] = "ok";
					}

					@Override
					public void notAnActiveAbility() {
						answer[0] = "not active";
					}

					@Override
					public void orderIdNotAccepted() {
						answer[0] = "not accepted";
					}

					@Override
					public void targetCheckFailed(final String commandStringErrorKey) {
						answer[0] = commandStringErrorKey;
					}
				});
		return answer[0];
	}

	@Test
	void polymorphAndHexRefuseACreepAboveTheirLevel() {
		for (final String id : Arrays.asList("Aply", "AOhx")) {
			assertEquals("ok", polymorph(id, "5", unitOfLevel(5, CREEPS)), id);
			assertEquals(CommandStringErrorKeys.THAT_CREATURE_IS_TOO_POWERFUL,
					polymorph(id, "5", unitOfLevel(6, CREEPS)), id);
			assertEquals("ok", polymorph(id, "5", unitOfLevel(6, 0)), id);
			assertEquals("ok", polymorph(id, "0", unitOfLevel(6, CREEPS)), id);
		}
	}

	private static CUnitAttackInstant attack(final CWeaponType weapon) {
		return new CUnitAttackInstant(0.3f, 0.3f, CAttackType.NORMAL, 1f, 10, 0, 0, 0, 100, 0, true,
				EnumSet.noneOf(CTargetType.class), "", weapon, EnumSet.noneOf(
						SecondaryTag.class), "");
	}

	private void hit(final String id, final String[] data, final BenchUnit target, final CUnitAttack attack,
			final int damage) {
		final CAbility ability = this.bench.realAbility(id, this.unit, 1, data);
		final CUnitAttackModifier modifier = (CUnitAttackModifier) ((List<?>) TestObjects.get(this.unit, "attackModifiers"))
				.get(0);
		final CUnitAttackSettings settings = new CUnitAttackSettings();
		settings.setBaseDamage(damage);
		modifier.applyModification(this.bench.game, this.unit, target, attack, settings, new CUnitPriorityLoopData());
		this.unit.remove(this.bench.game, ability);
	}

	private long bolts() {
		return this.bench.drawn.stream().filter(call -> call.get(0).equals("createAbilityLightning")).count();
	}

	@Test
	void theBoltOfALightningAttackWaitsAsLongAsTheDataSay() {
		final BenchUnit attacked = this.bench.unit(200, 100);
		hit("Alit", new String[] { "0", "0.5", "0", "0", "0", "0", "0", "0", "0" }, attacked,
				attack(CWeaponType.INSTANT), 20);
		assertEquals(1, bolts());

		hit("Alit", new String[] { "0.25", "0.5", "0", "0", "0", "0", "0", "0", "0" }, attacked,
				attack(CWeaponType.INSTANT), 20);
		assertEquals(1, bolts());
		this.bench.steps(4);
		assertEquals(1, bolts());
		this.bench.steps(1);
		assertEquals(2, bolts());
		final List<Object> bolt = this.bench.drawn.get(this.bench.drawn.size() - 1);
		assertTrue(bolt.containsAll(Arrays.asList(this.unit, attacked, 0.5f)));
	}

	private float criticalHit(final String id, final String leaveItemsOut) {
		this.bench.ability(id, 0, 0, "100", "2", "0", "0", "0", leaveItemsOut);
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.unit);
		final CUnitAttackPreDamageListener crit = (CUnitAttackPreDamageListener) this.bench.store.entrySet().stream()
				.filter(entry -> entry.getKey().startsWith("__crit")).map(Map.Entry::getValue).findFirst().get();
		final CUnitAttackPreDamageListenerDamageModResult result = new CUnitAttackPreDamageListenerDamageModResult(50);
		final BenchUnit attacked = this.bench.unit(200, 100);
		crit.onAttack(this.bench.game, this.unit, attacked, null, attack(CWeaponType.NORMAL), null, result);
		return result.computeFinalDamage();
	}

	@Test
	void theDamageOfItemsStaysOutOfACriticalHitWhenTheDataSaySo() {
		assertEquals(100f, criticalHit("AOcr", "1"));
		this.unit.add(this.bench.game, new CAbilityItemAttackBonus(900, War3ID.fromString("AIat"), War3ID.fromString("AIat"), 9));
		for (final String id : Arrays.asList("AOcr", "ANdb")) {
			assertEquals(100f, criticalHit(id, "0"), id);
			assertEquals(91f, criticalHit(id, "1"), 0.001f, id);
		}
		final CAbilityAbilityBuilderNoIcon orb = (CAbilityAbilityBuilderNoIcon) this.bench.realAbility("AIfb", this.unit, 1,
				"5", "0", "0", "0", "0", "0", "0", "0", "0");
		assertEquals(91f, criticalHit("AOcr", "1"), 0.001f);
		orb.setItemAbility(TestObjects.allocate(CItem.class), 0);
		assertEquals(86f, criticalHit("AOcr", "1"), 0.001f);
	}

	private boolean canReplenish(final float life, final float mana) {
		final BenchUnit caster = this.bench.unit(300, 100);
		caster.setLife(this.bench.game, life);
		caster.setMana(mana);
		final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) this.bench.realAbility("Arpb", caster, 1,
				"10", "10", "40", "20", "1", "0", "0", "0", "0");
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(this.bench.game, caster, 0, ability.getBaseOrderId(), false, receiver);
		return receiver.isOk();
	}

	@Test
	void replenishNeedsTheLeastLifeAndMana() {
		assertTrue(canReplenish(40, 20));
		assertFalse(canReplenish(39, 20));
		assertFalse(canReplenish(40, 19));
	}

	@Test
	void theDefenseOfAnItemSlowsItsCarrier() {
		final CUnitAttackInstant attack = attack(CWeaponType.NORMAL);
		attack.computeDerivedFields();
		this.unit.getUnitSpecificAttacks().add(attack);
		final float speed = this.unit.getSpeed();
		final float cooldown = attack.getCooldownTime();
		final CAbility none = this.bench.realAbility("AIdd",
				this.unit, 1, "1", "1", "0", "0", "1", "0", "0", "0", "0");
		assertEquals(speed, this.unit.getSpeed());
		assertEquals(cooldown, attack.getCooldownTime());
		this.unit.remove(this.bench.game, none);
		final CAbility slow = this.bench.realAbility("AIdd",
				this.unit, 1, "1", "1", "0.3", "0.5", "1", "0", "0", "0", "0");
		assertEquals(speed * 0.7f, this.unit.getSpeed(), 1f);
		assertEquals(cooldown * 2, attack.getCooldownTime(), 0.001f);
		this.unit.remove(this.bench.game, slow);
		assertEquals(speed, this.unit.getSpeed());
		assertEquals(cooldown, attack.getCooldownTime());
	}

	@Test
	void frenzyMakesTheUnitBiggerWhileItLasts() {
		this.bench.ability("Afzy", 0, 1, "0.5", "0.25", "0.25", "0", "0");
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.unit);
		this.bench.run(this.bench.config.getOnEndCasting(), this.unit);
		final List<Object> scales = new ArrayList<>();
		this.bench.drawn.stream().filter(call -> call.get(0).equals("changeUnitScale")).forEach(call -> scales.add(call.get(2)));
		assertEquals(Arrays.asList(1.25f), scales);
		for (int i = 0; i < 25; i++) {
			this.bench.steps(1);
			new ArrayList<>(this.unit.getAbilities()).forEach(ability -> ability.onTick(this.bench.game, this.unit));
		}
		scales.clear();
		this.bench.drawn.stream().filter(call -> call.get(0).equals("changeUnitScale")).forEach(call -> scales.add(call.get(2)));
		assertEquals(Arrays.asList(1.25f, 0.8f), scales);
	}

	private boolean[] ethereal(final String morphImmune, final String throughBuildings) {
		final BenchUnit ghost = this.bench.unit(300, 100);
		this.bench.realAbility("Aeth", ghost, 1, morphImmune, throughBuildings, "0", "0", "0", "0", "0", "0", "0");
		return new boolean[] { ghost.isMorphImmune(), ghost.isNoBuildingCollision() };
	}

	@Test
	void anEtherealUnitIsImmuneToChangesByTheFirstFieldAndPassesBuildingsByTheSecond() {
		assertEquals("[true, false]", Arrays.toString(ethereal("1", "0")));
		assertEquals("[false, true]", Arrays.toString(ethereal("0", "1")));
		assertEquals("[false, false]", Arrays.toString(ethereal("0", "0")));
	}

	private List<Float> clap(final String id, final String mostDamage) {
		final BenchUnit first = this.bench.unit(1100, 1100);
		final BenchUnit second = this.bench.unit(1120, 1100);
		final BenchUnit caster = this.bench.unit(1110, 1100);
		TestObjects.set(caster, "playerIndex", 1);
		TestObjects.set(this.bench.game.getPlayer(0), "alliances", new EnumSet<?>[] {
				EnumSet.allOf(CAllianceType.class),
				EnumSet.noneOf(CAllianceType.class) });
		this.bench.ability(id, 200, 5, "40", "0", "0.5", "0.5", mostDamage);
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), caster);
		this.bench.run(this.bench.config.getOnEndCasting(), caster);
		final List<Float> damages = new ArrayList<>(first.damages);
		damages.addAll(second.damages);
		this.bench.collision.removeUnit(caster);
		this.bench.collision.removeUnit(first);
		this.bench.collision.removeUnit(second);
		return damages;
	}

	/** The bench knows no friends here, so the caster takes a share like the two others. */
	@Test
	void aThunderClapSharesItsHighestDamage() {
		assertEquals(Arrays.asList(40f, 40f), clap("AHtc", "0"));
		assertEquals(Arrays.asList(40f, 40f), clap("AHtc", "120"));
		assertEquals(Arrays.asList(25f, 25f), clap("AHtc", "75"));
		assertEquals(Arrays.asList(40f, 40f), clap("AOws", "75"));
	}

	/** Whether the area effect of the ability takes a unit of a player at peace with the caster's. */
	private boolean reachesPassive(final String id) {
		final BenchUnit caster = this.bench.unit(1110, 1100);
		final AbilityBuilderActiveAbility ability = (AbilityBuilderActiveAbility) this.bench.realAbility(id, caster, 1, "40",
				"0", "0.5", "0.5", "0", "0", "0", "0", "0");
		return this.unit.canBeAreaTargetedBy(this.bench.game, caster, CAreaTargetVisibility.ANY,
				ability.getTargetsAllowed());
	}

	@Test
	void onlyAThunderClapIsKeptToEnemiesWhateverItsDataNames() {
		assertFalse(reachesPassive("AHtc"));
		assertTrue(reachesPassive("AOws"));
	}

	@Test
	void silenceAndRainOfChaosTakeTheDataOfTheirNewLevel() {
		this.bench.laterLevels = new String[] { "8", "0", "-0.3", "-0.4", "0", "0", "0", "0", "0" };
		final CLevelingAbility silence = (CLevelingAbility) this.bench.realAbility("ANsi", this.unit, 2, "8", "0", "-0.1",
				"-0.2", "0", "0", "0", "0", "0");
		silence.setLevel(this.bench.game, this.unit, 2);
		final Map<String, Object> store = ((AbilityBuilderAbility) silence).getLocalStore();
		assertEquals(-0.3f, ((NonStackingStatBuff) store.get("__mvbuff")).getValue());
		assertEquals(-0.4f, ((NonStackingStatBuff) store.get("__asbuff")).getValue());

		final Map<War3ID, CAbilityType<?>> types = new HashMap<>();
		for (final String id : Arrays.asList("Ain1", "Ain2")) {
			types.put(War3ID.fromString(id), this.bench.abilityType("ANin", id, 1, "0", "0", "0", "0", "0", "0", "0", "0", "0"));
		}
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", types);
		TestObjects.set(this.bench.game, "abilityData", abilityData);
		this.bench.laterLevels = new String[] { "Ain2", "3", "0", "0", "0", "0", "0", "0", "0" };
		final CLevelingAbility rain = (CLevelingAbility) this.bench.realAbility("ANrc", this.unit, 2, "Ain1", "3", "0", "0",
				"0", "0", "0", "0", "0");
		rain.setLevel(this.bench.game, this.unit, 2);
		assertEquals(War3ID.fromString("Ain2"), ((CAbility) ((AbilityBuilderAbility) rain).getLocalStore()
				.get(ABLocalStoreKeys.LASTCREATEDABILITY)).getAlias());
	}
}
