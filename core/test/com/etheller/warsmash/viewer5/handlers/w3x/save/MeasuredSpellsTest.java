package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** What the original does with a unit under a spell, second by second. */
class MeasuredSpellsTest {
	private static final int SECOND = 20;
	private static final String BODY = "HP=2000\nspd=270\nmovetp=foot\nmoveHeight=0\ncollision=16\nturnRate=0.6\n"
			+ "targType=ground\ndefType=large\nrace=human\nsight=1400\nnsight=800\nred=255\ngreen=255\nblue=255\n";

	private OldSaveWorld world;
	private CUnit caster;
	private CUnit target;

	private void start(final String code, final String data) throws IOException {
		start(code, data, "");
	}

	private void start(final String code, final String data, final String weapon) throws IOException {
		this.world = new OldSaveWorld("[ycas]\n" + BODY + "manaN=900\nmana0=900\n" + weapon + "abilList=Aycs\n[ytar]\n" + BODY + weapon,
				"[Aycs]\ncode=" + code + "\nlevels=1\nRng1=1000\nCost1=10\nCool1=60\nMissilespeed=900\nMissileHoming=1\n"
						+ "BuffID1=Byyy\ntargs1=ground,air,enemy,neutral,organic\n" + data + "\n");
		TestObjects.set(this.world.game.getGameplayConstants(), "minUnitSpeed", 150f);
		this.caster = unit("ycas", 0, 1500);
		this.target = unit("ytar", 1, 1700);
		this.world.step(5);
	}

	private CUnit unit(final String type, final int player, final float x) {
		return this.world.game.createUnit(War3ID.fromString(type), player, x, 2000, 0);
	}

	private void cast(final int order) {
		this.caster.order(this.world.game, new COrderTargetWidget(0,
				this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), order, this.target.getHandleId(),
				false), false);
	}

	private double scriptSpeed() {
		return scriptReads("GetUnitMoveSpeed", this.target);
	}

	private double scriptReads(final String nativeName, final CUnit unit) {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		for (final String type : new String[] { "unit", "destructable", "location", "unittype", "player", "resourcetype" }) {
			globals.registerHandleType(type);
		}
		try {
			final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
			final Object environment = TestObjects.allocate(environmentType);
			TestObjects.set(environment, "jassProgramVisitor", program);
			TestObjects.set(environment, "simulation", this.world.game);
			final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
					.getDeclaredConstructor(environmentType);
			constructor.setAccessible(true);
			TestObjects.call(constructor.newInstance(environment), "registerPositionAndMovement", new Class<?>[0]);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		return ((RealJassValue) program.getJassNativeManager().getUndeclaredNative(nativeName).call(
				List.of(new HandleJassValue(globals.getHandleType("unit"), unit)), globals,
				TestObjects.allocate(TriggerExecutionScope.class))).getValue();
	}

	@Test
	void aRootedUnitIsSnaredAndHasNoSpeed() throws IOException {
		start("AEer", "DataA1=15\nDur1=3\nHeroDur1=3");
		assertEquals(270, scriptSpeed());
		cast(OrderIds.entanglingroots);
		this.world.step(2 * SECOND);
		assertTrue(this.target.getLife() < 2000);
		assertTrue(this.target.isUnitType(CUnitTypeJass.SNARED));
		assertEquals(0, scriptSpeed());
		this.world.step(3 * SECOND);
		assertFalse(this.target.isUnitType(CUnitTypeJass.SNARED));
		assertEquals(270, scriptSpeed());
	}

	/** Speeds measured on 1.29 one a second, the first at the hit. */
	@Test
	void theSlowOfAShadowStrikeWearsOffEverySecond() throws IOException {
		start("AEsh", "DataA1=0\nDataB1=0.5\nDataC1=0.5\nDataD1=3\nDataE1=75\nCast1=3\nDur1=15\nHeroDur1=15");
		cast(OrderIds.shadowstrike);
		for (int i = 0; this.target.getLife() == 2000; i++) {
			assertTrue(i < 100);
			this.world.step(1);
		}
		this.world.step(2);
		final List<Integer> speeds = new ArrayList<>();
		for (int i = 0; i < 11; i++) {
			speeds.add((int) (this.target.getSpeed() + 0.001f));
			this.world.step(SECOND);
		}
		assertEquals(List.of(150, 160, 182, 200, 216, 230, 240, 249, 256, 261, 265), speeds);
		this.world.step(5 * SECOND);
		assertEquals(270, this.target.getSpeed());
	}

	@Test
	void theCasterOfAPossessionDiesAndItsVictimIsStopped() throws IOException {
		start("Apos", "DataA1=5");
		final List<String> told = new ArrayList<>();
		listen(0, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, unit -> told.add("death " + (unit == this.caster)));
		for (int player = 0; player < 2; player++) {
			listen(player, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER, unit -> {
				if (unit == this.target) {
					told.add("order " + unit.getEventOrderId());
				}
			});
		}
		cast(OrderIds.possession);
		this.world.step(2 * SECOND);
		assertEquals(List.of("death true", "order 851972"), told);
		assertTrue(this.caster.isDead());
		assertEquals(0, this.target.getPlayerIndex());
	}

	/** Measured on 1.29. On an attack-move or in a fight of its own it casts. */
	@Test
	void aUnitOrderedToAttackCastsNothingByItself() throws IOException {
		for (final boolean ordered : new boolean[] { true, false }) {
			start("Aslo", "DataA1=0.4\nDataB1=0.25\nDur1=30\nHeroDur1=30", "weapsOn=1\nweapTp1=normal\nrangeN1=600\n"
					+ "cool1=1.5\ndmgplus1=1\ndice1=1\nsides1=1\ntargs1=ground\nacquire=600\n");
			final CUnit other = unit("ytar", 1, 1750);
			this.caster.order(this.world.game, new COrderNoTarget(0,
					this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), OrderIds.slowon, false), false);
			if (ordered) {
				this.caster.order(this.world.game, OrderIds.attack, this.target);
			}
			else {
				this.caster.order(this.world.game, OrderIds.attack, new AbilityPointTarget(1900, 2000));
			}
			this.world.step(8 * SECOND);
			assertTrue((this.target.getLife() + other.getLife()) < 4000, "fights");
			assertEquals(!ordered, (this.target.getSpeed() < 270) || (other.getSpeed() < 270), "ordered " + ordered);
		}
	}

	/** Measured on 1.29: an ally that is attacked while paused is no fighter, so the fighting caster takes itself. */
	@Test
	void aFightingCasterStrengthensItselfAndNotAPausedAlly() throws IOException {
		for (final Object[] spell : new Object[][] { { "Ainf", OrderIds.innerfireon }, { "Ablo", OrderIds.bloodluston } }) {
			for (final boolean paused : new boolean[] { true, false }) {
				start((String) spell[0], "Rng1=500\nDataA1=0.1\nDataB1=0.1\nDur1=60\nHeroDur1=60\n"
						+ "targs1=ground,air,friend,self,organic,neutral",
						"weapsOn=1\nweapTp1=normal\nrangeN1=600\ncool1=1.5\ndmgplus1=1\ndice1=1\nsides1=1\n"
								+ "targs1=ground\nacquire=600\n");
				final CUnit ally = unit("ytar", 0, 1750);
				ally.setPaused(paused, this.world.game);
				this.target.order(this.world.game, OrderIds.attack, ally);
				this.caster.order(this.world.game, new COrderNoTarget(0,
						this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), (Integer) spell[1], false),
						false);
				this.world.step(8 * SECOND);
				assertTrue(ally.getLife() < 2000, "is attacked");
				assertEquals(paused, isBuffed(this.caster), spell[0] + " on the caster, ally paused " + paused);
				assertEquals(!paused, isBuffed(ally), spell[0] + " on the ally, paused " + paused);
			}
		}
	}

	private static boolean isBuffed(final CUnit unit) {
		return unit.getAbilities().stream().anyMatch(ability -> War3ID.fromString("Byyy").equals(ability.getAlias()));
	}

	/** Measured on 1.29: a drain ends as soon as its target is dead, and the cast is over then. */
	@Test
	void aDrainWhoseTargetIsLostEndsTheCast() throws IOException {
		for (final String code : new String[] { "AHdr", "ANdr" }) {
			for (final String lost : new String[] { "hidden", "invulnerable", "dead" }) {
				start(code, (code.equals("AHdr") ? "DataA1=0\nDataB1=20" : "DataA1=20\nDataB1=0")
						+ "\nDataC1=0.5\nArea1=1000\nDur1=6\nHeroDur1=6", "castpt=0.3\ncastbsw=2.4\nmanaN=500\nmana0=500\n");
				final List<String> told = castTold();
				cast(OrderIds.drain);
				this.world.step(28);
				assertEquals(1, told.size(), code + " " + lost);
				if (lost.equals("hidden")) {
					this.target.setHidden(true);
				}
				else if (lost.equals("invulnerable")) {
					this.target.setInvulnerable(this.world.game, true);
				}
				else {
					this.target.kill(this.world.game);
				}
				this.world.step(4 * SECOND);
				final int effect = Integer.parseInt(told.get(0).split(" ")[1]);
				final int end = lost.equals("dead") ? 28 : effect + 30;
				assertEquals(List.of("FINISH " + end, "ENDCAST " + end), told.subList(1, told.size()), code + " " + lost);
			}
		}
	}

	/** The effect and the end of the casts from now on, by the steps after now. */
	private List<String> castTold() {
		final int start = this.world.game.getGameTurnTick();
		final List<String> told = new ArrayList<>();
		for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST }) {
			listen(0, event, unit -> told.add(event.name().substring("EVENT_PLAYER_UNIT_SPELL_".length()) + " "
					+ (this.world.game.getGameTurnTick() - start)));
		}
		return told;
	}

	/** Measured on 1.29: whatever ends a drain, no backswing holds the caster. */
	@Test
	void theCasterOfADrainIsFreeWhenItEnds() throws IOException {
		for (final String code : new String[] { "AHdr", "ANdr" }) {
			for (final String when : new String[] { "during", "in the step of the death", "in the endcast event", "later" }) {
				start(code, (code.equals("AHdr") ? "DataA1=0\nDataB1=20" : "DataA1=20\nDataB1=0")
						+ "\nDataC1=0.5\nArea1=1000\nDur1=2\nHeroDur1=2", "castpt=0.3\ncastbsw=2.4\nmanaN=500\nmana0=500\n");
				final String message = code + " " + when;
				final List<String> told = castTold();
				final AbilityPointTarget away = new AbilityPointTarget(1100, 2000);
				if (when.equals("in the endcast event")) {
					listen(0, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST,
							unit -> unit.order(this.world.game, OrderIds.move, away));
				}
				cast(OrderIds.drain);
				if (when.equals("during") || when.startsWith("in the step")) {
					this.world.step(20);
					if (!when.equals("during")) {
						this.target.kill(this.world.game);
					}
					this.caster.order(this.world.game, OrderIds.move, away);
				}
				else {
					for (int i = 0; told.size() < 3; i++) {
						assertTrue(i < (5 * SECOND), message);
						this.world.step(1);
					}
					final int end = Integer.parseInt(told.get(0).split(" ")[1]) + (2 * SECOND);
					assertEquals(List.of("FINISH " + end, "ENDCAST " + end), told.subList(1, 3), message);
					if (when.equals("later")) {
						assertEquals(0, this.caster.getCurrentOrderId(), message);
						this.world.step(2);
						this.caster.order(this.world.game, OrderIds.move, away);
					}
				}
				final float x = this.caster.getX();
				final double facing = this.caster.getFacing();
				this.world.step(2);
				assertTrue((this.caster.getX() != x) || (this.caster.getFacing() != facing), message);
				assertEquals(when.equals("during") || when.startsWith("in the step"), told.size() == 2, message + told);
			}
		}
	}

	/** Measured on 1.29. */
	@Test
	void aerialShacklesHoldAHiddenOrInvulnerableTargetAndLetGoOfADeadOne() throws IOException {
		for (final String lost : new String[] { "never", "hidden", "invulnerable", "dead" }) {
			start("Amls", "DataA1=30\nDur1=40\nHeroDur1=40\nBuffID1=Byyy,Byyz", "castpt=0.3\ncastbsw=0.5\n");
			final List<String> told = castTold();
			cast(OrderIds.magicleash);
			this.world.step(3 * SECOND);
			assertEquals(1, told.size(), lost + told);
			final int effect = Integer.parseInt(told.get(0).split(" ")[1]);
			final float life = this.target.getLife();
			assertTrue(life < 2000, lost);
			if (lost.equals("hidden")) {
				this.target.setHidden(true);
			}
			else if (lost.equals("invulnerable")) {
				this.target.setInvulnerable(this.world.game, true);
			}
			else if (lost.equals("dead")) {
				this.target.kill(this.world.game);
				this.world.step(1);
				assertEquals(List.of("FINISH 60", "ENDCAST 60"), told.subList(1, told.size()));
				continue;
			}
			this.world.step((effect + (39 * SECOND)) - (3 * SECOND));
			assertEquals(1, told.size(), lost + told);
			this.world.step(3 * SECOND);
			final int end = effect + (40 * SECOND);
			assertEquals(List.of("FINISH " + end, "ENDCAST " + end), told.subList(1, told.size()), lost);
			assertEquals(lost.equals("invulnerable") ? life : 2000 - (40 * 30), this.target.getLife(), 0.01f, lost);
		}
	}

	/** Measured on 1.29: the tree falls with the effect, and what becomes of it then changes nothing. */
	@Test
	void aTreeIsEatenFromTheEffectOn() throws IOException {
		for (final String killed : new String[] { "never", "before", "after" }) {
			start("Aeat", "DataA1=1.2\nDataB1=1.3\nDataC1=500\nDur1=30\nHeroDur1=30\ntargs1=tree\nCost1=0\nCool1=0",
					"castpt=0.3\ncastbsw=0.5\n");
			final List<String> told = castTold();
			final CDestructable tree = this.world.game.internalCreateDestructable(OldSaveWorld.TREE, 1600, 2000, null, null);
			tree.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
			this.world.step(1);
			this.caster.setLife(this.world.game, 1000);
			final int start = this.world.game.getGameTurnTick();
			this.caster.order(this.world.game, new COrderTargetWidget(0,
					this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), OrderIds.eattree,
					tree.getHandleId(), false), false);
			this.world.step(4);
			assertEquals(List.of(), told, killed);
			if (killed.equals("before")) {
				tree.setLife(this.world.game, 0);
				this.world.step(SECOND / 2);
				assertEquals(0, this.caster.getCurrentOrderId());
				this.world.step(35 * SECOND);
				assertEquals(1, told.size(), told.toString());
				assertTrue(told.get(0).startsWith("ENDCAST"), told.toString());
				assertEquals(1000, this.caster.getLife());
				continue;
			}
			for (int i = 0; told.isEmpty(); i++) {
				assertTrue(i < SECOND);
				assertFalse(tree.isDead(), killed);
				this.world.step(1);
			}
			assertTrue(tree.isDead(), killed);
			if (killed.equals("after")) {
				this.world.step(2);
				tree.setLife(this.world.game, 0);
			}
			this.world.step(35 * SECOND);
			final int effect = Integer.parseInt(told.get(0).split(" ")[1]);
			assertEquals(List.of("EFFECT " + effect, "FINISH " + (effect + 50), "ENDCAST " + (effect + 50)), told, killed);
			assertEquals(1500, this.caster.getLife(), 0.01f, killed);
		}
	}

	@Test
	void aPoisonArrowOrderedByHandIsOneBlow() throws IOException {
		for (final String weapon : new String[] { "normal", "missile" }) {
			start("AEpa", "DataA1=100\nDataB1=0\nDataC1=0\nDataD1=0.5\nDur1=1\nHeroDur1=1\nCool1=0",
					"weapsOn=1\nweapTp1=" + weapon + "\nrangeN1=300\ncool1=1\ndmgplus1=1\ndice1=1\nsides1=1\n"
							+ "targs1=ground\nacquire=600\n");
			cast(OrderIds.poisonarrowstarg);
			final List<Integer> blows = new ArrayList<>();
			float life = 2000;
			for (int i = 0; i < (8 * SECOND); i++) {
				this.world.step(1);
				if (this.target.getLife() < life) {
					blows.add(Math.round(life - this.target.getLife()));
					life = this.target.getLife();
				}
			}
			assertEquals(1, blows.stream().filter(blow -> blow > 50).count(), weapon + " " + blows);
			assertTrue(blows.size() > 3, weapon + " " + blows);
		}
	}

	/** The rider and the mount go on, the unit they were dies: scripts are told of its death and of the end of its cast. */
	@Test
	void aDecoupledUnitDiesAtTheEffect() throws IOException {
		start("Adec", "DataA1=ytar\nDataB1=ytar");
		final List<String> told = new ArrayList<>();
		for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST }) {
			listen(0, event, unit -> told.add(event.name().substring("EVENT_PLAYER_UNIT_".length()) + " "
					+ (unit == this.caster)));
		}
		this.caster.order(this.world.game, new COrderNoTarget(0,
				this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), OrderIds.decouple, false), false);
		this.world.step(2 * SECOND);
		assertEquals(List.of("SPELL_EFFECT true", "SPELL_ENDCAST true", "DEATH true"), told);
		assertTrue(this.caster.isDead());
		assertTrue(this.caster.isHidden());
		assertEquals(2, this.world.game.getUnits().stream()
				.filter(unit -> !unit.isDead() && (unit.getPlayerIndex() == 0)).count());
	}

	/** The cast has paid for the arrow a player orders by hand, so its launch takes no second price; a swing on autocast pays. */
	@Test
	void anArrowIsPaidOnceWhetherOrderedByHandOrOnAutocast() throws IOException {
		final Object[][] arrows = { { "AHfa", OrderIds.flamingarrowstarg, OrderIds.flamingarrows },
				{ "Afak", OrderIds.flamingattacktarg, OrderIds.flamingattack },
				{ "ANba", OrderIds.blackarrow, OrderIds.blackarrowon },
				{ "AHca", OrderIds.coldarrowstarg, OrderIds.coldarrows },
				{ "ANia", OrderIds.incineratearrow, OrderIds.incineratearrowon },
				{ "AEpa", OrderIds.poisonarrowstarg, OrderIds.poisonarrows } };
		for (final Object[] arrow : arrows) {
			for (final int mana : new int[] { 900, 10 }) {
				startArrow((String) arrow[0]);
				this.caster.setMana(mana);
				cast((Integer) arrow[1]);
				assertEquals(mana - 10, manaAfterArrow(), 0.5f, arrow[0] + " by hand with " + mana);
				assertTrue(this.target.getLife() < 1950, arrow[0] + " with " + mana + ": " + this.target.getLife());
			}
			startArrow((String) arrow[0]);
			this.caster.order(this.world.game, new COrderNoTarget(0,
					this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), (Integer) arrow[2], false), false);
			this.caster.order(this.world.game, OrderIds.attack, this.target);
			assertEquals(890, manaAfterArrow(), 0.5f, arrow[0] + " on autocast");
		}
	}

	private void startArrow(final String code) throws IOException {
		start(code, "DataA1=100\nDataB1=0\nDataC1=0\nDataD1=0.5\nDur1=1\nHeroDur1=1\nCool1=0",
				"weapsOn=1\nweapTp1=normal\nrangeN1=300\ncool1=1\ndmgplus1=1\ndice1=1\nsides1=1\n"
						+ "targs1=ground\nacquire=600\n");
	}

	private float manaAfterArrow() {
		for (int i = 0; (i < (6 * SECOND)) && (this.target.getLife() >= 1950); i++) {
			this.world.step(1);
		}
		return this.caster.getMana();
	}

	/** The mana and the cooldown a script finds in each event of a spell done inside its order. */
	@Test
	void aSpellDoneAtOnceIsPaidAfterItsEffectEventAndCoolsDownAfterItsLastEvent() throws IOException {
		for (final Object[] spell : new Object[][] { { "AHav", OrderIds.avatar, 60 }, { "AHds", OrderIds.divineshield, 60 },
				{ "AEim", OrderIds.immolation, 0 } }) {
			start((String) spell[0], "DataA1=5\nDataB1=1\nDataC1=1\nDur1=10\nHeroDur1=10\nArea1=100");
			final War3ID id = War3ID.fromString("Aycs");
			final List<String> told = new ArrayList<>();
			for (final JassGameEventsWar3 event : new JassGameEventsWar3[] {
					JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST }) {
				listen(0, event, unit -> {
					told.add(event.name().substring("EVENT_PLAYER_UNIT_SPELL_".length()) + " "
							+ Math.round(unit.getMana()) + " " + isCooling(id));
					unit.beginCooldown(this.world.game, id, 0);
				});
			}
			this.caster.order(this.world.game, new COrderNoTarget(0, this.caster.getAbilityByRawcode(id).getHandleId(),
					(Integer) spell[1], false), false);
			// An avatar has no finish event.
			told.remove("FINISH 890 false");
			assertEquals(List.of("CAST 900 false", "EFFECT 900 false", "ENDCAST 890 false"), told,
					(String) spell[0]);
			assertEquals(890, this.caster.getMana(), 0.01f);
			assertEquals((Integer) spell[2] > 0, isCooling(id), (String) spell[0]);
		}
	}

	private static final String FLIES = "movetp=fly\nmoveHeight=240\n";

	private void startForm(final String code, final String ownMoves, final String formMoves, final String data)
			throws IOException {
		final String type = BODY + "manaN=900\nmana0=900\nabilList=Aycs\n";
		this.world = new OldSaveWorld("[ycas]\n" + type + ownMoves + "[yalt]\n" + type + formMoves,
				"[Aycs]\ncode=" + code + "\nlevels=1\nDataA1=ycas\nUnitID1=yalt\n" + data + "\n");
		this.caster = unit("ycas", 0, 1500);
		this.world.step(5);
	}

	/**
	 * Orders the unit into its other form and checks after which steps it has the type, the cast ends and it is drawn at
	 * its new height, while a script reads that height from the start.
	 */
	private void changeForm(final int order, final String type, final int typeStep, final int finishStep,
			final float height, final int heightStep) {
		final List<Integer> finished = new ArrayList<>();
		final int start = this.world.game.getGameTurnTick();
		listen(0, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH,
				unit -> finished.add(this.world.game.getGameTurnTick() - start));
		this.caster.order(this.world.game, new COrderNoTarget(0,
				this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), order, false), false);
		int typeAt = 0;
		int heightAt = 0;
		for (int step = 1; step <= 60; step++) {
			this.world.step(1);
			assertEquals(height, scriptReads("GetUnitFlyHeight", this.caster), 0.001, "step " + step);
			if ((typeAt == 0) && this.caster.getTypeId().toString().equals(type)) {
				typeAt = step;
			}
			if ((heightAt == 0) && (Math.abs(this.caster.getFlyHeight() - height) < 0.01f)) {
				heightAt = step;
			}
		}
		assertEquals(typeStep, typeAt);
		assertEquals(finishStep, finished.get(0), 1);
		assertEquals(heightStep, heightAt, 1);
	}

	/** Measured on 1.29: to stone the type comes with the end at 1 s, back it comes at once and the end at half a second. */
	@Test
	void aGargoyleTurnsToStoneAndBack() throws IOException {
		startForm("Astn", FLIES, "", "Cast1=0.7\nDur1=0.5\nDataB1=7\nDataC1=0.5\nDataD1=0.5");
		changeForm(OrderIds.stoneform, "yalt", 20, 20, 0, 10);
		changeForm(OrderIds.unstoneform, "ycas", 1, 10, 240, 24);
	}

	/** Measured on 1.29: up the type comes at once and the end at 0.6 s, down both come at 1.6 s. */
	@Test
	void aDruidTurnsToACrowAndBack() throws IOException {
		startForm("Arav", "", FLIES, "Cast1=1.05\nDur1=0.6\nDataC1=1");
		changeForm(OrderIds.ravenform, "yalt", 1, 12, 240, 41);
		changeForm(OrderIds.unravenform, "ycas", 32, 32, 0, 20);
	}

	private void orderForm(final int order) {
		this.caster.order(this.world.game, new COrderNoTarget(0,
				this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), order, false), false);
	}

	private double scriptHeight() {
		return scriptReads("GetUnitFlyHeight", this.caster);
	}

	private interface FormStep {
		void run(String when, int order, float height) throws IOException;
	}

	/** Into the form and back, of a unit that takes off, one that lands and one that hovers at another height. */
	private void eachForm(final FormStep step) throws IOException {
		final String[][] forms = { { "Arav", "", FLIES, "Cast1=1.05\nDur1=0.6\nDataC1=1" },
				{ "Astn", FLIES, "", "Cast1=0.7\nDur1=0.5\nDataB1=7\nDataC1=0.5\nDataD1=0.5" },
				{ "Astn", "", "movetp=hover\nmoveHeight=60\n", "Cast1=0.7\nDur1=0.5\nDataB1=7\nDataC1=0.5\nDataD1=0.5" } };
		final int[][] orders = { { OrderIds.ravenform, OrderIds.unravenform }, { OrderIds.stoneform, OrderIds.unstoneform },
				{ OrderIds.stoneform, OrderIds.unstoneform } };
		final float[][] heights = { { 240, 0 }, { 0, 240 }, { 60, 0 } };
		for (int i = 0; i < forms.length; i++) {
			for (int way = 0; way < 2; way++) {
				startForm(forms[i][0], forms[i][1], forms[i][2], forms[i][3]);
				if (way == 1) {
					orderForm(orders[i][0]);
					this.world.step(5 * SECOND);
				}
				step.run(forms[i][0] + i + " " + way, orders[i][way], heights[i][way]);
			}
		}
	}

	private int[] finishes() {
		final int[] count = { 0 };
		listen(0, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH, unit -> count[0]++);
		return count;
	}

	/** Measured on 1.29: the height is that of the new form from the order on, whatever a script had begun. */
	@Test
	void theOrderOfAFormEndsASlowChangeOfHeight() throws IOException {
		eachForm((when, order, height) -> {
			this.world.game.setUnitFlyHeight(this.caster, 500, 50);
			assertEquals(500, scriptHeight(), 0.001, when);
			this.world.step(2 * SECOND);
			assertEquals(500, scriptHeight(), 0.001, when);
			orderForm(order);
			for (int i = 0; i < (8 * SECOND); i++) {
				this.world.step(1);
				assertEquals(height, scriptHeight(), 0.001, when + " step " + i);
			}
			assertEquals(height, this.caster.getFlyHeight(), 0.01f, when);
		});
	}

	/** Measured on 1.29: a height set on the way holds until the change of form is done, one set later for good. */
	@Test
	void theEndOfAFormChangeWritesItsHeightAgain() throws IOException {
		for (final float rate : new float[] { 0, 50 }) {
			eachForm((when, order, height) -> {
				final int[] finished = finishes();
				orderForm(order);
				this.world.step(4);
				this.world.game.setUnitFlyHeight(this.caster, 300, rate);
				for (int i = 0; finished[0] == 0; i++) {
					assertTrue(i < (3 * SECOND), when);
					assertEquals(300, scriptHeight(), 0.001, when + " step " + i);
					if (rate == 0) {
						assertEquals(300, this.caster.getFlyHeight(), 0.001f, when + " step " + i);
					}
					this.world.step(1);
				}
				for (int i = 0; i < (5 * SECOND); i++) {
					assertEquals(height, scriptHeight(), 0.001, when + " step " + i);
					this.world.step(1);
				}
				assertEquals(height, this.caster.getFlyHeight(), 0.01f, when);
				this.world.game.setUnitFlyHeight(this.caster, 300, 0);
				this.world.step(5 * SECOND);
				assertEquals(300, scriptHeight(), 0.001, when);
				assertEquals(300, this.caster.getFlyHeight(), 0.001f, when);
			});
		}
	}

	/** A net pulls a unit down that changes its form; the end of the change does not lift it again. */
	@Test
	void theEndOfAFormChangeLiftsNoUnitOutOfANet() throws IOException {
		for (final String target : new String[] { "air", "ground" }) {
			startForm("Arav", "", FLIES + "targType=" + target + "\n", "Cast1=1.05\nDur1=0.6\nDataC1=1");
			final int[] finished = finishes();
			orderForm(OrderIds.ravenform);
			this.world.step(4);
			this.world.game.setUnitFlyHeight(this.caster, 300, 0);
			this.caster.add(this.world.game, new CBuffEnsnare(this.world.game.getHandleIdAllocator().createId(),
					War3ID.fromString("Bens"), 10, true, 50));
			final float pulledDown = this.caster.getFlyHeight();
			assertTrue(pulledDown <= 50, target);
			while (finished[0] == 0) {
				this.world.step(1);
			}
			this.world.step(SECOND);
			assertEquals(pulledDown, this.caster.getFlyHeight(), 0.001f, target);
		}
	}

	/** A height set right after the end of a form's cast holds although the unit was still on its way up. */
	@Test
	void aHeightSetAfterTheFormHolds() throws IOException {
		eachForm((when, order, height) -> {
			final int[] finished = finishes();
			orderForm(order);
			while (finished[0] == 0) {
				this.world.step(1);
			}
			this.world.game.setUnitFlyHeight(this.caster, 300, 0);
			this.world.step(5 * SECOND);
			assertEquals(300, scriptHeight(), 0.001, when);
			assertEquals(300, this.caster.getFlyHeight(), 0.001f, when);
		});
	}

	/** Measured on 1.29: the armor is there within a step of the effect, the casting time adds nothing. */
	@Test
	void theArmorOfAManaFlareComesWithItsEffect() throws IOException {
		start("Amfl", "DataE1=12\nArea1=500\nCast1=0.75\nDur1=20\nHeroDur1=20", "castpt=0.3\ncastbsw=0.5\n");
		final int[] effectStep = new int[1];
		listen(0, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
				unit -> effectStep[0] = this.world.game.getGameTurnTick());
		final int start = this.world.game.getGameTurnTick();
		final float before = this.caster.getTotalTemporaryDefenseBonus();
		flare(OrderIds.manaflareon);
		for (int i = 0; this.caster.getTotalTemporaryDefenseBonus() == before; i++) {
			assertTrue(i < 60);
			this.world.step(1);
		}
		assertEquals(before + 12, this.caster.getTotalTemporaryDefenseBonus());
		assertEquals(6, effectStep[0] - start, 1);
		assertEquals(effectStep[0], this.world.game.getGameTurnTick(), 1);
		this.world.step(SECOND);
		flare(OrderIds.manaflareoff);
		assertEquals(before, this.caster.getTotalTemporaryDefenseBonus());
	}

	private void flare(final int order) {
		this.caster.order(this.world.game, new COrderNoTarget(0,
				this.caster.getAbilityByRawcode(War3ID.fromString("Aycs")).getHandleId(), order, false), false);
	}

	/** Measured on 1.29: a Sheep that swims takes a move order on land, stays where it is and has no order any more. */
	@Test
	void aSwimmingUnitOnLandDoesNotMove() throws IOException {
		this.world = new OldSaveWorld("[ycas]\n" + BODY.replace("movetp=foot", "movetp=float"), "");
		final PathingGrid grid = this.world.game.getPathingGrid();
		for (int y = 0; y < grid.getHeight(); y++) {
			for (int x = 0; x < grid.getWidth(); x++) {
				grid.setCellPathing(x, y, (short) PathingFlags.UNSWIMABLE);
			}
		}
		this.caster = unit("ycas", 0, 1500);
		this.world.step(5);
		final float x = this.caster.getX();
		final float y = this.caster.getY();
		final List<Integer> orders = new ArrayList<>();
		listen(0, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER, unit -> orders.add(unit.getEventOrderId()));
		assertTrue(this.caster.order(this.world.game, OrderIds.move, new AbilityPointTarget(x + 500, y)));
		assertEquals(List.of(OrderIds.move), orders);
		this.world.step(2);
		assertEquals(0, this.caster.getCurrentOrderId());
		this.world.step(2 * SECOND);
		assertEquals(x, this.caster.getX());
		assertEquals(y, this.caster.getY());
	}

	private boolean isCooling(final War3ID id) {
		return this.caster.getCooldownRemainingTicks(this.world.game, id) > 0;
	}

	private void listen(final int player, final JassGameEventsWar3 event, final java.util.function.Consumer<CUnit> script) {
		this.world.game.getPlayer(player).addEvent(new CPlayerEvent(null, this.world.game.getPlayer(player), null, event, null) {
			@Override
			public void fire(final CUnit unit, final TriggerExecutionScope scope) {
				script.accept(unit);
			}
		});
	}
}
