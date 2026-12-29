package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemDefenseBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDropInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityStandDown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.eattree.CAbilityEatTree;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityMassTeleport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityControlMagic;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilitySunderingBlades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CAbilityBreathOfFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CAbilityStormEarthAndFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityMindRot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger.CAbilityCharm;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityCleansingFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityConsecration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilitySacredAura;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityClusterRockets;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CBuffImmolationCaster;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityTreeOfLifeArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityWarClub;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CBuffCyclone;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CAbilityMirrorImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter.CAbilityBigBadVoodoo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityUnstableConcoction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityDeathCoil;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityFrostNova;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityCreateCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityPrioritize;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityUnsummon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityCollisionProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** What stays on a unit when a script changes, switches off or takes away an ability, or its unit, while it works. */
class AbilityLeftoversTest {
	private static final War3ID ID = War3ID.fromString("A000");
	private static final War3ID BUFF = War3ID.fromString("B000");

	private final ProductionTestGame game = ProductionTestGame.create();
	private final CUnit unit = this.game.addUnit(ProductionTestGame.FOOTMAN);

	AbilityLeftoversTest() throws IOException {
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(
				(SimulationRenderController) TestObjects.get(this.game, "simulationRenderController")));
		TestObjects.set(this.game, "players",
				new ArrayList<>(List.of(new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 2), null),
						new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 2), null))));
		final float[][] fullDamage = new float[CAttackType.VALUES.length][CDefenseType.VALUES.length];
		for (final float[] row : fullDamage) {
			Arrays.fill(row, 1);
		}
		TestObjects.set(this.game.getGameplayConstants(), "damageBonusTable", fullDamage);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		final GameDataConstants gameData = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(gameData, "maxPlayers", 2);
		TestObjects.set(this.game, "gameData", gameData);
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "daytime", true);
		for (final War3ID type : new War3ID[] { ProductionTestGame.FOOTMAN, ProductionTestGame.RIFLEMAN }) {
			TestObjects.set(this.game.getUnitData().getUnitType(type), "targetedAs", EnumSet.of(CTargetType.GROUND));
			TestObjects.set(this.game.getUnitData().getUnitType(type), "unitRace", CUnitRace.NIGHTELF);
		}
		TestObjects.set(this.game.getUnitData(), "unitData", new DataTable(StringBundle.EMPTY) {
			@Override
			public Element get(final String id) {
				return new Element(id, this);
			}
		});
		final War3MapWpm openGround = new War3MapWpm(null);
		openGround.getSize()[0] = 64;
		openGround.getSize()[1] = 64;
		openGround.setPathing(new short[64 * 64]);
		final PathingGrid grid = new PathingGrid(openGround, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "regionManager", new CRegionManager(new Rectangle(0, 0, 1024, 1024), grid));
	}

	private static GameObject data(final String fields) {
		return AreaSpellGame.table("[A000]\ncode=A000\nAnimnames=spell\nlevels=3\n"
				+ (fields.contains("targs1") ? "" : "targs1=ground\n") + "targs2=ground\ntargs3=ground\n" + fields)
				.get("A000");
	}

	private <T extends CAbilitySpell> T filled(final T ability, final String fields) {
		ability.populate(data(fields), 1);
		return ability;
	}

	private void setNight(final boolean night) {
		TestObjects.set(this.game, "daytime", !night);
	}

	private void setAvailable(final CAbility ability, final boolean available) {
		this.game.getPlayer(0).setAbilityEnabled(this.game, ability.getAlias(), available);
		this.unit.checkDisabledAbilities(this.game, !available);
	}

	private void run(final CUnit unit, final float seconds) {
		final int steps = CTimer.wholeSteps(seconds);
		for (int i = 0; i < steps; i++) {
			for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
				ability.onTick(this.game, unit);
			}
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
		}
	}

	private CAbilityMoonWell well(final boolean onlyAtNight) {
		this.unit.setManaRegen(1.25f);
		this.unit.setMaximumMana(300);
		final CAbilityMoonWell well = filled(new CAbilityMoonWell(20, ID),
				"DataE1=" + (onlyAtNight ? 1 : 0) + "\nArea1=400\n");
		well.setPermanent(true);
		this.unit.add(this.game, well);
		run(this.unit, 0.05f);
		return well;
	}

	@Test
	void aMoonWellThatIsNotBoundToTheNightAlwaysRegenerates() {
		well(false);
		assertEquals(1.25f, this.unit.getManaRegen());
		setNight(true);
		run(this.unit, 0.05f);
		assertEquals(1.25f, this.unit.getManaRegen());
	}

	private void takeForm(final int maximum, final float mana) {
		final CUnitType form = this.game.getUnitData().getUnitType(ProductionTestGame.RIFLEMAN);
		TestObjects.set(this.game.getUnitData().getUnitType(ProductionTestGame.FOOTMAN), "manaMaximum", 400);
		TestObjects.set(form, "manaMaximum", maximum);
		TestObjects.set(form, "manaInitial", 75);
		TestObjects.set(TestObjects.get(this.unit, "stats"), "baseMaximumMana", 400);
		TestObjects.set(TestObjects.get(this.unit, "stats"), "maximumMana", 400);
		this.unit.setMana(mana);
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, false);
		assertEquals(maximum, this.unit.getMaximumMana());
	}

	@Test
	void aFormOfLessManaLeavesTheUnitWhatItHolds() {
		takeForm(300, 50);
		assertEquals(50, this.unit.getMana());
	}

	@Test
	void aFormOfLessManaFillsUpToItsMaximumOnly() {
		takeForm(300, 390);
		assertEquals(300, this.unit.getMana());
	}

	@Test
	void aFormWithoutManaHasNone() {
		takeForm(0, 390);
		assertEquals(0, this.unit.getMana());
	}

	@Test
	void aMoonWellSwitchedOffAndOnByDayRegeneratesInTheNextNight() {
		final CAbilityMoonWell well = well(true);
		assertEquals(0, this.unit.getManaRegen());
		setAvailable(well, false);
		run(this.unit, 1);
		assertEquals(1.25f, this.unit.getManaRegen());
		setAvailable(well, true);
		run(this.unit, 1);
		assertEquals(0, this.unit.getManaRegen());
		setNight(true);
		run(this.unit, 0.05f);
		assertEquals(1.25f, this.unit.getManaRegen());
	}

	@Test
	void aMoonWellOfAnotherTypeRegeneratesAsThatType() {
		TestObjects.set(this.game.getUnitData().getUnitType(ProductionTestGame.RIFLEMAN), "manaRegen", 2f);
		well(true);
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertEquals(0, this.unit.getManaRegen());
		run(this.unit, 0.05f);
		assertEquals(0, this.unit.getManaRegen());
		setNight(true);
		run(this.unit, 0.05f);
		assertEquals(2f, this.unit.getManaRegen());
	}

	private int stateBuffs() {
		return ((List<?>) TestObjects.get(this.unit, "stateModBuffs")).size();
	}

	@Test
	void aShadowmeldSwitchedOffDoesNotHideTheUnitAgain() {
		setNight(true);
		final CAbilityShadowmeld meld = filled(new CAbilityShadowmeld(20, ID), "DataA1=1.5\n");
		this.unit.add(this.game, meld);
		run(this.unit, 3);
		assertEquals(1, stateBuffs());
		setAvailable(meld, false);
		run(this.unit, 3);
		assertEquals(0, stateBuffs());
		setAvailable(meld, true);
		run(this.unit, 3);
		assertEquals(1, stateBuffs());
	}

	@Test
	void theRangeToATreeStaysWideWhenTheDataIsReadAgain() {
		TestObjects.set(this.game.getGameplayConstants(), "closeEnoughRange", 50f);
		for (final CAbilitySpellBase spell : new CAbilitySpellBase[] { new CAbilityWarClub(20, ID),
				new CAbilityEatTree(21, ID) }) {
			filled(spell, "Rng1=10\nRng2=20\n");
			this.unit.add(this.game, spell);
			assertEquals(60, spell.getCastRange());
			spell.populate(data("Rng1=10\nRng2=20\n"), 2);
			assertEquals(70, spell.getCastRange());
			this.unit.remove(this.game, spell);
			this.unit.add(this.game, spell);
			assertEquals(70, spell.getCastRange());
		}
	}

	@Test
	void theArtOfAGrowingTreeGoesWithTheAbility() {
		final CAbilityTreeOfLifeArt art = new CAbilityTreeOfLifeArt(20, ID, ID);
		this.unit.add(this.game, art);
		final boolean[] gone = { false };
		TestObjects.set(art, "upgradeArt", watched(gone));
		this.unit.remove(this.game, art);
		assertTrue(gone[0]);
	}

	private static SimulationRenderComponentModel watched(final boolean[] gone) {
		return (SimulationRenderComponentModel) java.lang.reflect.Proxy.newProxyInstance(
				AbilityLeftoversTest.class.getClassLoader(), new Class<?>[] { SimulationRenderComponentModel.class },
				(proxy, method, args) -> {
					if ("remove".equals(method.getName())) {
						gone[0] = true;
					}
					return null;
				});
	}

	@Test
	void aSplitHeroShownByAScriptIsNotInvulnerableForGood() {
		showWhileAway(filled(new CAbilityStormEarthAndFire(20, ID), "DataA1=hrif\nDur1=10\nBuffID1=B000\n"));
	}

	@Test
	void aHeroShownByAScriptBeforeItsImagesComeIsNotInvulnerableForGood() {
		showWhileAway(filled(new CAbilityMirrorImage(21, ID), "DataA1=1\nDataD1=0.5\nDur1=10\nBuffID1=B000\n"));
	}

	private void showWhileAway(final CAbilitySpellBase spell) {
		assertTrue(spell.doEffect(this.game, this.unit, null));
		assertTrue(this.unit.isInvulnerable());
		this.unit.setHidden(false);
		spell.doChannelEnd(this.game, this.unit, null, true);
		assertFalse(this.unit.isInvulnerable());
		assertEquals(0, stateBuffs());
	}

	@Test
	void immolationGoesOutWithAChangeOfType() {
		final CAbilityImmolation fire = immolation();
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertFalse(this.unit.getAbilities().contains(fire));
		assertTrue(this.unit.getAbilities().stream().noneMatch(CBuffImmolationCaster.class::isInstance));
	}

	@Test
	void permanentImmolationBurnsWithItsBuffAgainAfterADeath() {
		final CAbilityPermanentImmolation fire = filled(new CAbilityPermanentImmolation(20, ID),
				"BuffID1=B000\nBuffID2=B001\nDur1=1\nDur2=1\n");
		this.unit.add(this.game, fire);
		run(this.unit, 0.05f);
		assertEquals(List.of("B000"), arts());
		for (final CAbility ability : new ArrayList<>(this.unit.getAbilities())) {
			ability.onDeath(this.game, this.unit);
		}
		assertEquals(List.of(), arts());
		run(this.unit, 0.05f);
		assertEquals(List.of("B000"), arts());
		fire.populate(data("BuffID1=B000\nBuffID2=B001\nDur1=1\nDur2=1\n"), 2);
		run(this.unit, 0.05f);
		assertEquals(List.of("B001"), arts());
		this.unit.remove(this.game, fire);
		assertEquals(List.of(), arts());
	}

	private List<String> arts() {
		final List<String> arts = new ArrayList<>();
		for (final CAbility ability : this.unit.getAbilities()) {
			if (ability instanceof CBuffSpellArt) {
				arts.add(ability.getAlias().asStringValue());
			}
		}
		return arts;
	}

	private String auraLevels(final CUnit unit) {
		final StringBuilder levels = new StringBuilder();
		for (final CAbility ability : unit.getAbilities()) {
			if (BUFF.equals(ability.getAlias())) {
				levels.append(TestObjects.get(ability, "level"));
			}
		}
		return levels.toString();
	}

	@Test
	void anAuraLoweredOrSwitchedOffTakesItsBuffsBack() {
		final String fields = "BuffID1=B000\nBuffID2=B000\nBuffID3=B000\nArea1=500\nArea2=500\nArea3=500\n"
				+ "DataA1=0.1\nDataA2=0.2\nDataA3=0.3\nDataB1=0.1\nDataB2=0.2\nDataB3=0.3\n";
		final CAbilitySacredAura aura = new CAbilitySacredAura(20, ID, ID);
		aura.setLevel(this.game, this.unit, 3);
		aura.populate(data(fields), 3);
		this.game.getWorldCollision().addUnit(this.unit);
		this.unit.add(this.game, aura);
		run(this.unit, 1);
		assertEquals("3", auraLevels(this.unit));
		aura.setLevel(this.game, this.unit, 1);
		aura.populate(data(fields), 1);
		run(this.unit, 2.5f);
		assertEquals("1", auraLevels(this.unit));
		setAvailable(aura, false);
		run(this.unit, 2.5f);
		assertEquals("", auraLevels(this.unit));
	}

	@Test
	void theCodeAndNotTheOwnIdMakesAnItemCommand() {
		final GameObject table = AreaSpellGame
				.table("[A000]\ncode=AIco\nAnimnames=spell\ntargs1=ground\n[A001]\ncode=ANch\nAnimnames=spell\ntargs1=ground\n")
				.get("A000");
		final CAbilityCharm command = new CAbilityCharm(20, ID);
		command.populate(table, 1);
		assertEquals(OrderIds.itemcommand, command.getBaseOrderId());
		final CAbilityCharm charm = new CAbilityCharm(21, War3ID.fromString("A001"));
		charm.populate(table.getTable().get("A001"), 1);
		assertEquals(OrderIds.charm, charm.getBaseOrderId());
	}

	@Test
	void mindRotForFriendsStaysAwayFromEnemies() {
		assertFalse(filled(new CAbilityMindRot(20, ID), "targs1=ground,friend\n").getTargetsAllowed()
				.contains(CTargetType.ENEMIES));
		assertTrue(filled(new CAbilityMindRot(20, ID), "targs1=ground\n").getTargetsAllowed()
				.contains(CTargetType.ENEMIES));
	}

	@Test
	void aTeleportLeavesNobodyPaused() {
		final CAbilityMassTeleport teleport = filled(new CAbilityMassTeleport(20, ID), "DataA1=5\nDataB1=3\nArea1=500\n");
		assertTrue(teleport.doEffect(this.game, this.unit, this.unit));
		assertFalse(this.unit.isPaused());
		teleport.doChannelEnd(this.game, this.unit, this.unit, false);

		final CUnit target = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		teleport.doEffect(this.game, this.unit, target);
		assertTrue(target.isPaused());
		teleport.doChannelEnd(this.game, this.unit, target, false);
		assertFalse(target.isPaused());

		target.setPaused(true, this.game);
		teleport.doEffect(this.game, this.unit, target);
		teleport.doChannelEnd(this.game, this.unit, target, false);
		assertTrue(target.isPaused());
	}

	@Test
	void aTeleportItemRefusesEnemiesAtEveryLevel() {
		final CAbilityMassTeleport teleport = filled(new CAbilityMassTeleport(20, ID), "DataA1=5\n");
		assertTrue(teleport.getTargetsAllowed().contains(CTargetType.ENEMIES));
		teleport.setItemAbility(TestObjects.allocate(CItem.class), 0);
		assertFalse(teleport.getTargetsAllowed().contains(CTargetType.ENEMIES));
		teleport.populate(data("DataA1=5\n"), 2);
		assertFalse(teleport.getTargetsAllowed().contains(CTargetType.ENEMIES));
	}

	@Test
	void aBatriderKilledInItsDiveIsNotPausedWhenRaised() {
		final CAbilityUnstableConcoction dive = filled(new CAbilityUnstableConcoction(20, ID), "DataF1=0\n");
		final CUnit target = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		dive.doEffect(this.game, this.unit, target);
		assertTrue(this.unit.isPaused());
		TestObjects.set(this.unit, "life", 0f);
		run(this.unit, 0.1f);
		assertFalse(this.unit.isPaused());
	}

	@Test
	void aDevouredUnitGivenAwayTakesTheSightOfItsFormerOwnerBack() {
		final CAbilityDevourCargo cargo = filled(new CAbilityDevourCargo(20, ID), "DataB1=5\n");
		this.unit.add(this.game, cargo);
		final CUnit victim = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		CUnitOwnership.changeOwner(victim, this.game, 1, false);
		cargo.devour(this.game, this.unit, victim, null);
		assertEquals(1, sights(1));
		CUnitOwnership.changeOwner(victim, this.game, 0, false);
		cargo.release(this.game, this.unit);
		assertEquals(0, sights(1));
	}

	private int sights(final int player) {
		return ((List<?>) TestObjects.get(this.game.getPlayer(player), "fogModifiersAfterUnits")).size();
	}

	@Test
	void aPausedUnitKilledInsideMakesRoomForTheNext() {
		final CAbilityDevourCargo cargo = filled(new CAbilityDevourCargo(20, ID), "DataB1=5\n");
		this.unit.add(this.game, cargo);
		final CUnit victim = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		victim.setPaused(true, this.game);
		cargo.devour(this.game, this.unit, victim, null);
		run(this.unit, 2);
		assertFalse(cargo.isEmpty());
		assertEquals(100, victim.getLife());
		TestObjects.set(victim, "life", 0f);
		run(this.unit, 0.05f);
		assertTrue(cargo.isEmpty());
	}

	@Test
	void aUnitTakenOutOfTheGameInsideMakesRoomForTheNext() {
		final CAbilityDevourCargo cargo = filled(new CAbilityDevourCargo(20, ID), "DataB1=5\n");
		this.unit.add(this.game, cargo);
		final CUnit victim = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		cargo.devour(this.game, this.unit, victim, null);
		TestObjects.set(victim, "removedFromGame", true);
		run(this.unit, 0.05f);
		assertTrue(cargo.isEmpty());
	}

	@Test
	void theDamageOfDevourTakesValuesOfAScript() {
		final CAbilityDevourCargo cargo = filled(new CAbilityDevourCargo(20, ID), "DataB1=5\n");
		((AbstractCAbility) cargo).setScriptField("DataB1#0", "7");
		cargo.populate(data("DataB1=5\n"), 1);
		assertEquals(7f, TestObjects.get(cargo, "damagePerSecond"));
	}

	@Test
	void aNetPullsAFlyerDownFromWhereItReallyFlew() {
		this.unit.addUnitType(this.game, CUnitTypeJass.FLYING);
		this.unit.setFlyHeight(500);
		TestObjects.set(this.unit.getUnitType(), "defaultFlyingHeight", 200f);
		this.unit.add(this.game, new CBuffEnsnare(20, BUFF, 10, true, 300, 1));
		run(this.unit, 2);
		assertEquals(300, this.unit.getFlyHeight());
	}

	@Test
	void aNetMovedToAGroundUnitDoesNotMakeItAFlyer() {
		this.unit.addUnitType(this.game, CUnitTypeJass.FLYING);
		final CBuffEnsnare net = new CBuffEnsnare(20, BUFF, 10, true, 300, 1);
		this.unit.add(this.game, net);
		assertNotNull(CBuffEnsnare.getFlyingSnare(this.unit));
		this.unit.remove(this.game, net);
		final CUnit other = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		other.add(this.game, net);
		assertNull(CBuffEnsnare.getFlyingSnare(other));
	}

	@Test
	void theArtOfSunderingBladesComesBackAfterADeath() {
		final CAbilitySunderingBlades blades = filled(new CAbilitySunderingBlades(20, ID, ID), "DataC1=1\n");
		this.unit.add(this.game, blades);
		blades.onDeath(this.game, this.unit);
		assertNull(TestObjects.get(blades, "casterArt"));
		run(this.unit, 0.05f);
		assertNotNull(TestObjects.get(blades, "casterArt"));
		this.unit.remove(this.game, blades);
		assertNull(TestObjects.get(blades, "casterArt"));
	}

	@Test
	void clusterRocketsWithoutADurationLandInTheArea() {
		final CAbilityClusterRockets rockets = filled(new CAbilityClusterRockets(20, ID),
				"DataA1=5\nDataB1=1\nDataC1=3\nDataF1=0\nArea1=300\n");
		final List<CEffect> missiles = new ArrayList<>();
		TestObjects.set(this.game, "newProjectiles", missiles);
		final AbilityPointTarget target = new AbilityPointTarget(400, 0);
		rockets.doEffect(this.game, this.unit, target);
		rockets.doChannelTick(this.game, this.unit, target);
		assertEquals(1, missiles.size());
		assertEquals(400, ((AbilityPointTarget) TestObjects.get(missiles.get(0), "target")).getX(), 300);
	}

	private CAbilityImmolation immolation() {
		final CAbilityImmolation immolation = new CAbilityImmolation(20, ID, ID, 0, 5, 0, 200, 0, 1,
				EnumSet.of(CTargetType.GROUND), BUFF);
		this.unit.add(this.game, immolation);
		immolation.activate(this.game, this.unit);
		return immolation;
	}

	private int burning() {
		int count = 0;
		for (final CAbility ability : this.unit.getAbilities()) {
			if (ability instanceof CBuffImmolationCaster) {
				count++;
			}
		}
		return count;
	}

	@Test
	void immolationTakenAwayWhileItBurnsBurnsNoMore() {
		final CAbilityImmolation immolation = immolation();
		assertEquals(1, burning());
		this.unit.remove(this.game, immolation);
		assertEquals(0, burning());
	}

	@Test
	void immolationSwitchedOffForThePlayerBurnsNoMore() {
		final CAbilityImmolation immolation = immolation();
		setAvailable(immolation, false);
		assertEquals(0, burning());
		assertFalse(immolation.isToggleOn());
		setAvailable(immolation, true);
		immolation.activate(this.game, this.unit);
		assertEquals(1, burning());
		immolation.deactivate(this.game, this.unit);
		assertEquals(0, burning());
	}

	@Test
	void immolationCanBeTurnedOffAfterASilence() {
		final CAbilityImmolation immolation = immolation();
		immolation.setDisabled(true, CAbilityDisableType.DISABLED_EFFECT);
		this.unit.checkDisabledAbilities(this.game, true);
		immolation.setDisabled(false, CAbilityDisableType.DISABLED_EFFECT);
		this.unit.checkDisabledAbilities(this.game, false);
		assertEquals(1, burning());
		immolation.deactivate(this.game, this.unit);
		assertEquals(0, burning());
	}

	@Test
	void immolationOfAnotherLevelHasTheBuffOfThatLevel() {
		final CAbilityImmolation immolation = immolation();
		immolation.deactivate(this.game, this.unit);
		immolation.setBuffId(War3ID.fromString("B001"));
		immolation.activate(this.game, this.unit);
		assertNotNull(this.unit.getAbilityByRawcode(War3ID.fromString("B001")));
	}

	@Test
	void aGraveyardOfAnotherLevelHasItsNumberOfPlaces() {
		final CAbilityCreateCorpse graves = filled(new CAbilityCreateCorpse(20, ID), "DataA1=2\nUnitID1=hrif\nCool1=99\n");
		this.unit.add(this.game, graves);
		run(this.unit, 0.05f);
		graves.populate(data("DataA2=4\nUnitID2=hrif\nCool2=99\n"), 2);
		run(this.unit, 0.05f);
		assertEquals(4, ((CUnit[]) TestObjects.get(graves, "corpses")).length);
		graves.populate(data("DataA1=2\nUnitID1=hrif\nCool1=99\n"), 1);
		run(this.unit, 0.05f);
		assertEquals(2, ((CUnit[]) TestObjects.get(graves, "corpses")).length);
	}

	@Test
	void unsummonGivesTheBuffOfItsData() {
		final CUnit building = this.game.addUnit(ProductionTestGame.TOWN_HALL);
		filled(new CAbilityUnsummon(20, ID), "BuffID1=B001\nDataB1=5\n").doEffect(this.game, this.unit, building);
		assertNotNull(building.getAbilityByRawcode(War3ID.fromString("B001")));
		final CUnit other = this.game.addUnit(ProductionTestGame.TOWN_HALL);
		filled(new CAbilityUnsummon(20, ID), "DataB1=5\n").doEffect(this.game, this.unit, other);
		assertNotNull(other.getAbilityByRawcode(War3ID.fromString("Buns")));
	}

	@Test
	void unsummonOfASaveWithoutItsBuffGivesTheUsualOne() {
		final CAbilityUnsummon unsummon = filled(new CAbilityUnsummon(20, ID), "DataB1=5\n");
		TestObjects.set(unsummon, "buffId", null);
		final CUnit building = this.game.addUnit(ProductionTestGame.TOWN_HALL);
		unsummon.doEffect(this.game, this.unit, building);
		assertNotNull(building.getAbilityByRawcode(War3ID.fromString("Buns")));
	}

	@Test
	void aTransportThatLostItsHoldNeitherLoadsNorUnloads() {
		assertTrue(CAbilityCargoHold.isSwitchedOff(this.unit));
		for (final AbstractGenericSingleIconActiveAbility ability : new AbstractGenericSingleIconActiveAbility[] {
				new CAbilityDropInstant(20, ID, ID), new CAbilityStandDown(21, ID, ID) }) {
			this.unit.add(this.game, ability);
			final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE;
			ability.checkCanUse(this.game, this.unit, 0, ability.getBaseOrderId(), false, receiver);
			assertFalse(receiver.isOk());
		}
	}

	@Test
	void prioritizeFollowsItsLevel() {
		final CAbilityPrioritize prioritize = filled(new CAbilityPrioritize(20, ID),
				"targs1=ground\ntargs2=air\nDataA1=1\nDataA2=1\nBuffID1=B000\nBuffID2=B001\n");
		this.unit.add(this.game, prioritize);
		assertEquals(EnumSet.of(CTargetType.GROUND), this.unit.getPriorityAttackTargets());
		prioritize.populate(AreaSpellGame.table("[A000]\ncode=A000\nAnimnames=spell\ntargs2=air\nBuffID2=B001\n")
				.get("A000"), 2);
		run(this.unit, 0.6f);
		assertEquals(EnumSet.of(CTargetType.AIR), this.unit.getPriorityAttackTargets());
		assertNull(this.unit.getAbilityByRawcode(BUFF));
		assertNotNull(this.unit.getAbilityByRawcode(War3ID.fromString("B001")));
	}

	@Test
	void anAncientSwitchedOffAndOnCanStillWalk() {
		this.unit.setUnitSpecificAttacks(new ArrayList<>());
		final CAbilityMove move = new CAbilityMove(19);
		this.unit.add(this.game, move);
		final CBehaviorMove walk = this.unit.getMoveBehavior();
		assertNotNull(walk);
		final CAbilityRoot root = new CAbilityRoot(20, ID, ID, 1, 2, false, CDefenseType.NORMAL, 1, 1);
		this.unit.add(this.game, root);
		assertNull(this.unit.getMoveBehavior());
		setAvailable(root, false);
		setAvailable(root, true);
		assertTrue(root.isToggleOn());
		assertEquals(List.of(move), TestObjects.get(root, "uprootedAbilities"));
		assertEquals(walk, TestObjects.get(root, "moveBehavior"));
	}

	@Test
	void aDeathCoilDoesNotRaiseAUnitThatDiedOnItsWay() {
		final CUnit target = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		target.addUnitType(this.game, CUnitTypeJass.UNDEAD);
		final List<CEffect> missiles = new ArrayList<>();
		TestObjects.set(this.game, "newProjectiles", missiles);
		filled(new CAbilityDeathCoil(20, ID), "DataA1=50\n").doEffect(this.game, this.unit, target);
		TestObjects.set(target, "life", 0f);
		((CAbilityProjectileListener) TestObjects.get(missiles.get(0), "projectileListener")).onHit(this.game,
				(CProjectile) missiles.get(0), target);
		assertEquals(0, target.getLife());
	}

	@Test
	void frostNovaSlowsOnlyWhoeverItLeavesAlive() {
		final CUnit target = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		target.setPlayerIndex(this.game, 1, false);
		target.setUnitSpecificAttacks(new ArrayList<>());
		this.game.getWorldCollision().addUnit(target);
		filled(new CAbilityFrostNova(20, ID), "DataA1=40\nDataB1=20\nArea1=200\nDur1=5\nBuffID1=B000\n")
				.doEffect(this.game, this.unit, target);
		assertNotNull(target.getAbilityByRawcode(BUFF));
		target.remove(this.game, target.getAbilityByRawcode(BUFF));
		filled(new CAbilityFrostNova(20, ID), "DataA1=900\nDataB1=20\nArea1=200\nDur1=5\nBuffID1=B000\n")
				.doEffect(this.game, this.unit, target);
		assertTrue(target.isDead());
		assertNull(target.getAbilityByRawcode(BUFF));
	}

	@Test
	void breathOfFireBurnsFriendsOnlyWhenItsTargetsNameThem() {
		assertFalse(breathHitsAFriend("targs1=ground\n"));
		assertTrue(breathHitsAFriend("targs1=ground,friend\n"));
	}

	private boolean breathHitsAFriend(final String fields) {
		final CUnit friend = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		final List<CEffect> waves = new ArrayList<>();
		TestObjects.set(this.game, "newProjectiles", waves);
		filled(new CAbilityBreathOfFire(20, ID), "DataA1=5\nArea1=100\nRng1=500\n" + fields).doEffect(this.game,
				this.unit, new AbilityPointTarget(400, 0));
		return ((CAbilityCollisionProjectileListener) TestObjects.get(waves.get(0), "projectileListener"))
				.canHitTarget(this.game, friend);
	}

	@Test
	void aChannelSpellIsShownAtTheLevelsThatShowIt() {
		final CAbilityChannel channel = filled(new CAbilityChannel(20, ID), "DataC1=0\nDataF1=channel\n");
		assertFalse(channel.isIconShowing());
		channel.populate(data("DataC2=1\nDataF2=channel\n"), 2);
		assertTrue(channel.isIconShowing());
		// hidden by something else
		channel.setIconShowing(false);
		channel.populate(data("DataC3=1\nDataF3=channel\n"), 3);
		assertFalse(channel.isIconShowing());
	}

	@Test
	void aSpellWithoutABuffGivesNone() {
		filled(new CAbilityBigBadVoodoo(20, ID), "Dur1=5\nArea1=0\n").doEffect(this.game, this.unit, null);
		assertEquals(List.of(), this.unit.getAbilities());
	}

	@Test
	void controlMagicWithoutABuffGivesNone() {
		final CUnit target = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		filled(new CAbilityControlMagic(20, ID), "Dur1=5\n").doEffect(this.game, this.unit, target);
		assertEquals(List.of(), target.getAbilities());
	}

	private void setType(final War3ID type, final float flyHeight) {
		TestObjects.set(this.game.getUnitData().getUnitType(type), "defaultFlyingHeight", flyHeight);
		this.unit.setTypeId(this.game, type, true);
	}

	@Test
	void aUnitOfAnotherTypeLandsFromACycloneAtTheHeightOfThatType() {
		for (final float seconds : new float[] { 0.25f, 1 }) {
			// To the ground, to a hovering type, to one that flies as high as the cyclone lifts and to a higher one.
			for (final float height : new float[] { 0, 60, 200, 300 }) {
				for (final float before : new float[] { 0, 240 }) {
					setType(ProductionTestGame.FOOTMAN, before);
					final CBuffCyclone cyclone = new CBuffCyclone(20, ID, 5, true, false);
					this.unit.add(this.game, cyclone);
					run(this.unit, seconds);
					assertEquals(before + (seconds < 1 ? 100 : 200), this.unit.getFlyHeight(), 0.01f);
					setType(ProductionTestGame.RIFLEMAN, height);
					run(this.unit, 1);
					assertEquals(height + 200, this.unit.getFlyHeight(), 0.01f);
					this.unit.remove(this.game, cyclone);
					assertEquals(height, this.unit.getFlyHeight(), before + " to " + height);
				}
			}
		}
	}

	@Test
	void theTargetsFieldDecidesWhomConsecrationAndCleansingFireReach() {
		TestObjects.set(this.game.getUnitData().getUnitType(ProductionTestGame.RIFLEMAN), "classifications",
				EnumSet.of(CUnitClassification.UNDEAD));
		final CUnit friend = this.game.addUnit(ProductionTestGame.FOOTMAN);
		final CUnit enemy = this.game.addUnit(ProductionTestGame.RIFLEMAN);
		CUnitOwnership.changeOwner(enemy, this.game, 1, false);
		for (final CUnit reached : new CUnit[] { this.unit, friend, enemy }) {
			this.game.getWorldCollision().addUnit(reached);
			reached.setUnitSpecificAttacks(new ArrayList<>());
		}
		for (int i = 0; i < 2; i++) {
			this.game.getPlayer(i).setAlliance(i, CAllianceType.PASSIVE, true);
			this.game.getPlayer(i).setAlliance(i, CAllianceType.SHARED_SPELLS, true);
		}
		final String fields = "Area1=300\nDur1=1\nDataA1=10\nDataB1=10\nDataC1=5\nDataF1=2\ntargs1=ground,";
		for (final String named : new String[] { "friend,self,enemy", "friend,self", "enemy" }) {
			for (final CAbilitySpell spell : new CAbilitySpell[] { new CAbilityConsecration(20, ID),
					new CAbilityCleansingFire(20, ID) }) {
				filled(spell, fields + named + "\n");
				((CAbilityNoTargetSpellBase) spell).doEffect(this.game, this.unit, null);
				run(this.unit, 1.05f);
				for (final CUnit reached : new CUnit[] { this.unit, friend, enemy }) {
					final boolean marked = reached.getAbilities().stream().anyMatch(ability -> ability instanceof CBuff);
					assertEquals(named.contains(reached == enemy ? "enemy" : "friend"), marked,
							spell.getClass().getSimpleName() + " " + named + " of player " + reached.getPlayerIndex());
					for (final CAbility ability : new ArrayList<>(reached.getAbilities())) {
						if (ability instanceof CBuff) {
							reached.remove(this.game, ability);
						}
					}
				}
			}
		}
	}

	@Test
	void anAbilitySwitchedOffAndDroppedWithTheTypeTakesNothingTwice() {
		final CAbility armor = new CAbilityItemDefenseBonus(20, ID, ID, 5);
		this.unit.add(this.game, armor);
		setAvailable(armor, false);
		assertEquals(0, this.unit.getTemporaryDefenseBonus());
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertFalse(this.unit.getAbilities().contains(armor));
		assertEquals(0, this.unit.getTemporaryDefenseBonus());
		setAvailable(armor, true);
		assertEquals(0, this.unit.getTemporaryDefenseBonus());
	}

	@Test
	void theFireOfAnImmolationEndsWithTheTypeThatHadIt() {
		immolation();
		assertEquals(1, burning());
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertEquals(0, burning());
	}
}
