package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * What becomes of a spell in the air when its target changes before it lands, with and without a save in between.
 */
class SpellMissileTargetChangeTest {
	private static final String FIGHTER = "\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nacquire=0\n";
	private static final int STEPS_UNTIL_LANDED = 40;

	private static final String SHOOTER = "weapsOn=1\nweapTp1=missile\nrangeN1=900\nMissilespeed=500\nMissileHoming=1\n"
			+ "targs1=ground\n";

	/** What the spell is cast at. */
	private enum Aim {
		UNIT, OWN_UNDEAD, OWN_WITH_MANA, SUMMONED, POINT, POINT_AT_TARGET, POINT_AT_SUMMONED, POINT_AT_OWN, NOTHING, TREE,
		/** No cast: it comes with the attack. */
		SHOT
	}

	private enum Spell {
		STORM_BOLT("AHtb", OrderIds.thunderbolt, "DataA1=100\nDur1=5\nHeroDur1=3"),
		COIL_ON_ENEMY("AUdc", OrderIds.deathcoil, "DataA1=200"),
		COIL_ON_OWN("AUdc", OrderIds.deathcoil, "DataA1=200", Aim.OWN_UNDEAD),
		CHAIN_LIGHTNING("AOcl", OrderIds.chainlightning, "DataA1=85\nDataB1=4\nDataC1=0.25\nArea1=500"),
		HEALING_WAVE("AOhw", OrderIds.healingwave, "DataA1=130\nDataB1=3\nDataC1=0.25\nArea1=500", Aim.OWN_UNDEAD),
		ACID_BOMB("ANab", OrderIds.acidbomb, "DataC1=5\nDataD1=10\nDataE1=5\nDataF1=1\nArea1=200\nDur1=5\nHeroDur1=5"),
		SHADOW_STRIKE("AEsh", OrderIds.shadowstrike,
				"DataA1=10\nDataB1=0.5\nDataC1=0.5\nDataD1=1\nDataE1=75\nCast1=1\nDur1=5\nHeroDur1=5"),
		PARASITE("ANpa", OrderIds.parasite,
				"DataA1=5\nDataB1=0.2\nDataC1=0.2\nDataD1=3\nDataE1=1\nUnitID1=yliv\nDur1=3\nHeroDur1=3"),
		POSSESSION("Apos", OrderIds.possession, "DataA1=5"),
		SHOCKWAVE("AOsh", OrderIds.shockwave, "DataA1=75\nDataB1=1000\nDataC1=700\nDataD1=125\nArea1=125", Aim.POINT),
		FIRE_BOLT("ANfb", OrderIds.firebolt, "DataA1=100\nDur1=5\nHeroDur1=3"),
		WEB("Aweb", OrderIds.web, "DataA1=1\nDataB1=60\nDur1=5\nHeroDur1=5"),
		ENSNARE("Aens", OrderIds.ensnare, "DataA1=1\nDataB1=60\nDur1=5\nHeroDur1=5"),
		TRANSMUTE("ANtm", OrderIds.transmute, "DataA1=0.8\nDataB1=0\nDataC1=5"),
		DRUNKEN_HAZE("ANdh", OrderIds.drunkenhaze, "DataB1=0.3\nDataC1=0.2\nDataD1=0.2\nArea1=200\nDur1=5\nHeroDur1=5"),
		ABSORB_MANA("Aabs", OrderIds.absorb, "DataA1=0\nDataB1=100", Aim.OWN_WITH_MANA),
		CHAIN_DISPEL("AIdc", OrderIds.itemchaindispel, "DataA1=0\nDataB1=50\nDataC1=3\nArea1=500", Aim.SUMMONED),
		DEVOUR_MAGIC("Advm", OrderIds.devourmagic,
				"DataA1=50\nDataB1=50\nDataC1=50\nDataD1=75\nDataE1=50\nArea1=300", Aim.POINT_AT_SUMMONED),
		BREATH_OF_FIRE("ANbf", OrderIds.breathoffire,
				"DataA1=65\nDataB1=900\nDataC1=700\nDataD1=125\nDataE1=10\nArea1=125\nDur1=5\nHeroDur1=5", Aim.POINT),
		CARRION_SWARM("AUcs", OrderIds.carrionswarm, "DataA1=75\nDataB1=1000\nDataC1=700\nDataD1=125\nArea1=125",
				Aim.POINT),
		IMPALE("AUim", OrderIds.impale, "DataA1=700\nDataB1=1\nDataC1=75\nDataD1=1\nArea1=125\nDur1=2\nHeroDur1=1",
				Aim.POINT),
		CLUSTER_ROCKETS("ANcs", OrderIds.clusterrockets,
				"DataA1=10\nDataB1=0.5\nDataC1=12\nDataD1=9999\nDataE1=1\nDataF1=2\nDur1=1\nHeroDur1=1\nArea1=250",
				Aim.POINT_AT_TARGET),
		HEALING_SPRAY("ANhs", OrderIds.healingspray, "DataA1=30\nDataB1=1\nDataC1=1\nDataD1=9999\nDataF1=5\nArea1=250",
				Aim.POINT_AT_OWN),
		STAMPEDE("ANst", OrderIds.stampede,
				"DataA1=2\nDataB1=60\nDataC1=60\nDataD1=200\nDataE1=0.3\nDur1=3\nHeroDur1=3\nArea1=900", Aim.POINT),
		POCKET_FACTORY("ANsy", OrderIds.summonfactory,
				"DataA1=1\nDataB1=yliv\nDataC1=5\nDataD1=100\nDataE1=500\nDur1=10\nHeroDur1=10\nUnitID1=yliv",
				Aim.POINT_AT_TARGET),
		MIRROR_IMAGE("AOmi", OrderIds.mirrorimage, "DataA1=2\nDataB1=0\nDataC1=2\nDataD1=0.5\nDur1=10\nHeroDur1=10",
				Aim.NOTHING),
		SENTINEL("Aesn", OrderIds.sentinel, "DataA1=300\nDataB1=300\nDataC1=100\nDataD1=2\nDataE1=10", Aim.TREE),
		BLACK_ARROW("ANba", OrderIds.blackarrow, "DataA1=10\nDataB1=1\nDataC1=20\nDur1=2\nHeroDur1=2\nUnitID1=yliv",
				Aim.UNIT, SHOOTER),
		BARRAGE("Aroc", OrderIds.attack, "DataA1=0\nDataB1=100\nDataC1=2\nArea1=900", Aim.SHOT, SHOOTER),
		POISON_ARROW("AEpa", OrderIds.poisonarrowstarg,
				"DataA1=10\nDataB1=5\nDataC1=0.2\nDataD1=0.3\nDur1=5\nHeroDur1=5", Aim.UNIT, SHOOTER),
		COLD_ARROW("AHca", OrderIds.coldarrowstarg, "DataA1=5\nDataB1=0.3\nDataC1=0.2\nDur1=5\nHeroDur1=5", Aim.UNIT,
				SHOOTER),
		BASH("AHbh", OrderIds.attack, "DataA1=100\nDataC1=5\nDur1=2\nHeroDur1=1", Aim.SHOT, SHOOTER),
		SLOW_ORB("AIob", OrderIds.attack, "DataA1=5\nDataE1=1\nDur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		FREEZE_ORB("AIzb", OrderIds.attack, "DataA1=5\nDataE1=1\nDur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		CORRUPTION_ORB("AIcb", OrderIds.attack, "DataA1=5\nDataB1=5\nDataE1=1\nDur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		POISON_ORB("AIpb", OrderIds.attack, "DataA1=5\nDataE1=1\nDur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		FIRE_ORB("AIfb", OrderIds.attack, "DataA1=5\nDataE1=1\nArea1=100\nDur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		FROST_ATTACK("Afra", OrderIds.attack, "Dur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		FROST_ARROW("Afrb", OrderIds.attack, "Dur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		FREEZING_BREATH("Afrz", OrderIds.attack, "Dur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		LIQUID_FIRE("Aliq", OrderIds.attack, "DataA1=8\nDataB1=0.2\nDataC1=0.3\nDur1=5\nHeroDur1=5", Aim.SHOT, SHOOTER),
		ENVENOMED("Aven", OrderIds.attack, "DataA1=4\nDataB1=0.1\nDataC1=0.1\nDataD1=1\nDur1=5\nHeroDur1=5", Aim.SHOT,
				SHOOTER),
		INCINERATE("ANic", OrderIds.attack, "DataA1=4\nDataB1=10\nDataC1=100\nDataD1=1\nDur1=5\nHeroDur1=5", Aim.SHOT,
				SHOOTER),
		INCINERATE_ARROW("ANia", OrderIds.incineratearrow,
				"DataA1=4\nDataB1=10\nDataC1=100\nDataD1=1\nDur1=5\nHeroDur1=5", Aim.UNIT, SHOOTER),
		SPINES("Aspa", OrderIds.attack, "Dur1=0.3\nHeroDur1=0.3", Aim.SHOT, SHOOTER);

		private final String code;
		private final int order;
		private final String data;
		private final Aim aim;
		private final String casterData;

		Spell(final String code, final int order, final String data) {
			this(code, order, data, Aim.UNIT);
		}

		Spell(final String code, final int order, final String data, final Aim aim) {
			this(code, order, data, aim, "");
		}

		Spell(final String code, final int order, final String data, final Aim aim, final String casterData) {
			this.code = code;
			this.order = order;
			this.data = data;
			this.aim = aim;
			this.casterData = casterData;
		}

		private String caster() {
			return "yc" + (10 + ordinal());
		}

		private String ability() {
			return "Ay" + (10 + ordinal());
		}

		private boolean onOwn() {
			return (this.aim == Aim.OWN_UNDEAD) || (this.aim == Aim.OWN_WITH_MANA) || (this.aim == Aim.POINT_AT_OWN);
		}
	}

	private OldSaveWorld world = newWorld();
	private CUnit caster;
	private CUnit target;
	private CUnit beside;
	private CDestructable tree;

	private static OldSaveWorld newWorld() {
		final StringBuilder units = new StringBuilder("[yund]" + FIGHTER + "type=undead\nHP=1000\n[yliv]" + FIGHTER
				+ "type=\nHP=1000\n[ymna]" + FIGHTER + "type=\nHP=1000\nmanaN=300\nmana0=300\n");
		final StringBuilder abilities = new StringBuilder("[Apo2]\ncode=Apo2\nlevels=1\nDataA1=5\nDataB1=0.2\n"
				+ "DataC1=0.2\nDataD1=1\nDur1=5\nHeroDur1=5\nBuffID1=Bpo2\n");
		for (final Spell spell : Spell.values()) {
			units.append("[" + spell.caster() + "]" + FIGHTER + "manaN=900\nmana0=900\n" + spell.casterData
					+ "abilList=" + spell.ability()
					// The orb puts on the poison of the ability its item has beside it.
					+ (spell == Spell.POISON_ORB ? ",Apo2" : "") + "\n");
			abilities.append("[" + spell.ability() + "]\ncode=" + spell.code + "\nlevels=1\nRng1=1000\nCost1=10\nCool1=9\n"
					+ "Missilespeed=500\nMissileHoming=1\nBuffID1=By" + (10 + spell.ordinal())
					+ "\ntargs1=ground,air,tree,enemy,neutral,friend,organic,mechanical\n" + spell.data + "\n");
		}
		try {
			final OldSaveWorld made = new OldSaveWorld(units.toString(), abilities.toString());
			final DataTable trees = new DataTable(StringBundle.EMPTY);
			trees.readTXT(new ByteArrayInputStream(
					"[ytre]\nName=Tree\nHP=50\ntargType=tree\n".getBytes(StandardCharsets.UTF_8)), true);
			final Object data = TestObjects.get(TestObjects.get(made.game, "destructableData"), "unitData");
			data.getClass().getMethod("add", DataTable.class, String.class, boolean.class).invoke(data, trees, "Profile",
					true);
			return made;
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private CUnit unit(final String type, final int player, final float x, final float y) {
		return this.world.game.createUnit(War3ID.fromString(type), player, x, y, 0);
	}

	/** Casts and stops a few steps after the spell took effect, with the missile, bolt or wave on its way. */
	private void cast(final Spell spell) {
		final String type = spell.aim == Aim.OWN_WITH_MANA ? "ymna" : spell.aim == Aim.OWN_UNDEAD ? "yund" : "yliv";
		final int player = spell.onOwn() ? 0 : 1;
		this.caster = unit(spell.caster(), 0, 1500, 2000);
		this.target = unit(type, player, 2200, 2000);
		this.beside = unit(type, player, 2200, 2120);
		if ((spell.aim == Aim.SUMMONED) || (spell.aim == Aim.POINT_AT_SUMMONED)) {
			this.target.addClassification(CUnitClassification.SUMMONED);
			this.beside.addClassification(CUnitClassification.SUMMONED);
		}
		this.tree = null;
		if (spell.aim == Aim.TREE) {
			this.tree = this.world.game.internalCreateDestructable(War3ID.fromString("ytre"), 2200, 1900, null, null);
			this.tree.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
		}
		this.target.setLife(this.world.game, 500);
		this.beside.setLife(this.world.game, 500);
		this.world.step(5);
		order(spell);
		for (int i = 0; !isUnderWay(spell); i++) {
			assertTrue(i < 60, spell + " was never cast");
			this.world.step(1);
		}
		this.world.step(3);
	}

	private void order(final Spell spell) {
		final int ability = this.caster.getAbilityByRawcode(War3ID.fromString(spell.ability())).getHandleId();
		switch (spell.aim) {
		case POINT:
		case POINT_AT_TARGET:
		case POINT_AT_SUMMONED:
		case POINT_AT_OWN:
			this.caster.order(this.world.game, new COrderTargetPoint(0, ability, spell.order,
					new AbilityPointTarget(spell.aim == Aim.POINT ? 2400 : 2200, 2000), false), false);
			break;
		case NOTHING:
			this.caster.order(this.world.game, new COrderNoTarget(0, ability, spell.order, false), false);
			break;
		case TREE:
			this.caster.order(this.world.game,
					new COrderTargetWidget(0, ability, spell.order, this.tree.getHandleId(), false), false);
			break;
		case SHOT:
			this.caster.order(this.world.game,
					new COrderTargetWidget(0, this.caster.getFirstAbilityOfType(CAbilityAttack.class).getHandleId(),
							spell.order, this.target.getHandleId(), false),
					false);
			break;
		default:
			this.caster.order(this.world.game,
					new COrderTargetWidget(0, ability, spell.order, this.target.getHandleId(), false), false);
		}
	}

	/** Possession, the rockets and the arrows send something only after the mana is paid or without any. */
	private boolean isUnderWay(final Spell spell) {
		if ((spell == Spell.POSSESSION) || !spell.casterData.isEmpty()) {
			return isAnyMissile();
		}
		return this.caster.getMana() <= 895;
	}

	private boolean isAnyMissile() {
		return !((Collection<?>) TestObjects.get(this.world.game, "projectiles")).isEmpty()
				|| !((Collection<?>) TestObjects.get(this.world.game, "newProjectiles")).isEmpty();
	}

	private void saveAndLoad() throws IOException {
		final byte[] saved = this.world.save();
		final OldSaveWorld loaded = newWorld();
		loaded.load(saved, CReplay.FORMAT_VERSION, this.world.game);
		this.world = loaded;
	}

	private boolean hasBuff(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				return true;
			}
		}
		return false;
	}

	private void state(final StateModBuffType type) {
		this.target.addStateModBuff(new StateModBuff(type, 1));
		this.target.computeUnitState(this.world.game, type);
	}

	private void load() {
		this.target.setLoadedIn(this.beside);
		this.target.setHidden(true);
		this.target.setPaused(true, this.world.game);
	}

	@Test
	void aDeathCoilDoesNotBringBackAnOwnUnitThatDiedOnItsWay() {
		cast(Spell.COIL_ON_OWN);
		this.target.kill(this.world.game);
		this.world.step(STEPS_UNTIL_LANDED);
		assertTrue(this.target.isDead());
		assertEquals(0, this.target.getLife());
	}

	@Test
	void aUnitLoadedWhileItsPossessorFliesToItIsNotStunnedForGood() {
		cast(Spell.POSSESSION);
		assertTrue(hasBuff(this.target));
		load();
		this.world.step(STEPS_UNTIL_LANDED);
		assertFalse(hasBuff(this.target));
		assertFalse(this.target.isUnitType(
				CUnitTypeJass.STUNNED));
		assertEquals(1, this.target.getPlayerIndex());
	}

	@Test
	void aPoisonThatLandsOnADeadUnitDoesNotWaitForItsReturn() {
		for (final Spell spell : new Spell[] { Spell.SHADOW_STRIKE, Spell.PARASITE }) {
			this.world = newWorld();
			cast(spell);
			this.target.kill(this.world.game);
			this.world.step(STEPS_UNTIL_LANDED);
			assertFalse(hasBuff(this.target), spell.toString());
			this.target.resurrect(this.world.game);
			final float life = this.target.getLife();
			this.world.step(STEPS_UNTIL_LANDED);
			assertTrue(this.target.getLife() >= life, spell.toString());
		}
	}

	@Test
	void anAttackThatLandsOnADeadUnitPutsNoBuffOnIt() {
		final List<Spell> onTheDead = new ArrayList<>();
		final List<Spell> notOnTheLiving = new ArrayList<>();
		for (final Spell spell : EnumSet.range(Spell.BLACK_ARROW, Spell.SPINES)) {
			if ((spell == Spell.BARRAGE) || (spell == Spell.FIRE_ORB)) {
				// Those have no buff.
				continue;
			}
			this.world = newWorld();
			cast(spell);
			this.target.kill(this.world.game);
			this.world.step(STEPS_UNTIL_LANDED);
			if (hasBuff(this.target)) {
				onTheDead.add(spell);
			}

			this.world = newWorld();
			cast(spell);
			for (int i = 0; !hasBuff(this.target); i++) {
				if (i == STEPS_UNTIL_LANDED) {
					notOnTheLiving.add(spell);
					break;
				}
				this.world.step(1);
			}
		}
		assertEquals(Collections.emptyList(), notOnTheLiving);
		assertEquals(Collections.emptyList(), onTheDead);
	}

	@Test
	void theBlackArrowThatKillsStillRaisesItsMinion() {
		cast(Spell.BLACK_ARROW);
		this.target.setLife(this.world.game, 5);
		final int units = this.world.game.getUnits().size();
		this.world.step(STEPS_UNTIL_LANDED);
		assertTrue(this.target.isDead());
		assertEquals(units + 1, this.world.game.getUnits().size());
	}

	/** Without this a spell the test world never casts would pass every test here. */
	@Test
	void everySpellSendsItsMissile() {
		for (final Spell spell : Spell.values()) {
			this.world = newWorld();
			cast(spell);
			for (int i = 0; !isAnyMissile() && (i < 40); i++) {
				this.world.step(1);
			}
			assertTrue(isAnyMissile() || (spell == Spell.CHAIN_LIGHTNING) || (spell == Spell.HEALING_WAVE),
					spell + " sent nothing");
		}
	}

	@Test
	void aSavedGameEndsEverySpellInTheAirAsTheOneThatGoesOn() throws IOException {
		final Map<String, Consumer<SpellMissileTargetChangeTest>> changes = new LinkedHashMap<>();
		changes.put("stays", test -> {
		});
		changes.put("dies", test -> {
			test.target.kill(test.world.game);
			if (test.tree != null) {
				test.tree.setLife(test.world.game, 0);
			}
		});
		changes.put("removed", test -> test.world.game.removeUnit(test.target));
		changes.put("loaded", SpellMissileTargetChangeTest::load);
		changes.put("invisible", test -> test.state(StateModBuffType.INVISIBLE));
		changes.put("magic immune", test -> test.state(StateModBuffType.MAGIC_IMMUNE));
		changes.put("other owner", test -> test.target.changeOwner(test.world.game, 2, true));
		for (final Spell spell : Spell.values()) {
			for (final Map.Entry<String, Consumer<SpellMissileTargetChangeTest>> change : changes.entrySet()) {
				final String[] ends = new String[2];
				for (int saved = 0; saved < 2; saved++) {
					this.world = newWorld();
					cast(spell);
					change.getValue().accept(this);
					if (saved == 1) {
						saveAndLoad();
					}
					this.world.step(STEPS_UNTIL_LANDED);
					ends[saved] = this.world.describe();
				}
				assertEquals(ends[0], ends[1], spell + ", target " + change.getKey());
			}
		}
	}
}
