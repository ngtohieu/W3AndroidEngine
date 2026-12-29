package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** What single buffs leave behind when they end in an unusual way. */
class BuffEndTest extends LifeWorld {
	private CUnit caster;
	private CUnit target;

	private CAbility start(final String... ids) throws IOException {
		newWorld(Arrays.asList(ids));
		this.caster = this.world.place("Xh01", 0, 600, 600);
		this.target = this.world.place("x001", 1, 800, 600);
		steps(2);
		return add(this.caster, War3ID.fromString(ids[0]));
	}

	private static boolean isStunned(final CUnit unit) {
		return state(unit).contains("buffType=STUN\n");
	}

	private void untilBuffed(final CUnit unit) {
		for (int i = 0; (i < 90) && buffs(unit).isEmpty(); i++) {
			steps(1);
		}
		assertFalse(buffs(unit).isEmpty());
	}

	@Test
	void impaledByTwoTheUnitCanMoveAgain() throws IOException {
		for (int apart = 10; apart <= 60; apart += 10) {
			final CAbility first = start("AUim");
			final CUnit other = this.world.place("Xh01", 0, 600, 700);
			final CAbility second = add(other, War3ID.fromString("AUim"));
			cast(this.caster, first, this.target);
			steps(apart);
			assertTrue(isStunned(this.target));
			cast(other, second, this.target);
			steps(8);
			this.caster.remove(this.world.game, first);
			other.remove(this.world.game, second);
			steps(200);
			assertFalse(isStunned(this.target), apart + " steps apart");
		}
	}

	@Test
	void bloodlustGivesBackTheSizeAfterItsCasterLearnedMore() throws IOException {
		final CAbility bloodlust = start("Ablo");
		final CUnit friend = this.world.place("x001", 0, 700, 700);
		cast(this.caster, bloodlust, friend);
		untilBuffed(friend);
		final float larger = this.scales.get(friend);
		assertTrue(larger > 1, "size " + larger);
		((CLevelingAbility) bloodlust).setLevel(this.world.game, this.caster, 2);
		this.caster.remove(this.world.game, bloodlust);
		steps(200);
		assertEquals(1, this.scales.get(friend), 0.001f);
	}

	@Test
	void aUnitThatExplodesDoesSoAfterIncinerateRanOut() throws IOException {
		start("ANic");
		final War3ID own = War3ID.fromString("BIil");
		this.target.setExplodesOnDeath(true);
		this.target.setExplodesOnDeathBuffId(own);
		this.caster.order(this.world.game, OrderIds.attack, this.target);
		untilBuffed(this.target);
		this.caster.remove(this.world.game, this.caster.getAbilityByRawcode(War3ID.fromString("ANic")));
		this.caster.order(this.world.game, OrderIds.stop, null);
		steps(200);
		assertTrue(buffs(this.target).isEmpty());
		assertTrue(this.target.isExplodesOnDeath());
	}

	@Test
	void anAuraAScriptTakesOffIsGoneWithItsBonusUntilTheNextLook() throws IOException {
		start("AOae");
		final CUnit friend = this.world.place("x001", 0, 700, 700);
		final float without = friend.getSpeed();
		untilBuffed(friend);
		final float with = friend.getSpeed();
		assertTrue(with > without, without + " " + with);
		friend.removeByScript(this.world.game, buffs(friend).get(0));
		assertTrue(buffs(friend).isEmpty());
		assertEquals(without, friend.getSpeed());
		steps(45);
		assertFalse(buffs(friend).isEmpty());
		assertEquals(with, friend.getSpeed());
	}

	private void theDeadAreNotProtected(final String id, final boolean onFriend) throws IOException {
		final CAbility spell = start(id);
		final CUnit friend = this.world.place("x001", 0, 700, 700);
		cast(this.caster, spell, this.target);
		final CUnit carrier = onFriend ? friend : this.caster;
		untilBuffed(carrier);
		assertTrue(carrier.isInvulnerable() || carrier.isMagicImmune());
		carrier.kill(this.world.game);
		assertEquals(new ArrayList<>(), buffs(carrier));
		assertFalse(carrier.isInvulnerable() || carrier.isMagicImmune());
	}

	@Test
	void bladestormEndsWithItsCaster() throws IOException {
		theDeadAreNotProtected("AOww", false);
	}

	@Test
	void voodooEndsWithTheUnitItProtects() throws IOException {
		theDeadAreNotProtected("AOvd", true);
	}

	@Test
	void aStolenPurgeSlowsTheOtherUnitAndEnds() throws IOException {
		final CAbility purge = start("Aprg", "Asps");
		final CUnit thief = this.world.place("Xh01", 1, 900, 700);
		final CAbility steal = add(thief, War3ID.fromString("Asps"));
		final float before = this.target.getSpeed();
		cast(this.caster, purge, this.target);
		untilBuffed(this.target);
		assertTrue(this.target.getSpeed() < before);
		cast(thief, steal, this.target);
		steps(200);
		assertEquals(before, this.target.getSpeed());
		for (final CUnit unit : this.world.game.getUnits()) {
			assertEquals(new ArrayList<>(), buffs(unit));
		}
	}

	@Test
	void aChannelEndsWhenItsCasterIsRemoved() throws IOException {
		for (final String id : new String[] { "AEsf", "AHdr", "ANmo", "Amls" }) {
			final CAbility channel = start(id);
			cast(this.caster, channel, this.target);
			untilBuffed(this.target);
			steps(10);
			this.world.game.removeUnit(this.caster);
			steps(1);
			assertEquals(new ArrayList<>(), buffs(this.target), id);
			assertFalse(isStunned(this.target), id);
		}
	}

	@Test
	void aChannelSoundsOnceAndNoLongerThanItLasts() throws IOException {
		for (final String id : new String[] { "AHdr", "ANdr", "AUls" }) {
			final CAbility drain = start(id);
			this.loopsStarted = 0;
			cast(this.caster, drain, this.target);
			steps(40);
			assertEquals(1, this.loopsStarted, id);
			this.caster.order(this.world.game, OrderIds.stop, null);
			steps(1);
			assertEquals(0, shownOn(this.caster), id);
		}
	}

	@Test
	void aBuffThatGoesOnMakesNothingEveryStep() throws IOException {
		for (final String id : new String[] { "AHtb", "Aslo" }) {
			final CAbility spell = start(id);
			cast(this.caster, spell, this.target);
			untilBuffed(this.target);
			final CBuff buff = buffs(this.target).get(0);
			assertEquals(id.equals("AHtb") ? CBuffStun.class : ABTimedBuff.class, buff.getClass());
			assertEquals(0, AllocatedBytes.perRun(() -> buff.onTick(this.world.game, this.target)), id);
		}
	}

	/** What single casts stored in the ability. */
	private static Set<String> stored(final CAbility ability) {
		final Set<String> keys = new TreeSet<>(((Map<String, ?>) TestObjects.get(ability, "localStore")).keySet());
		keys.removeIf(key -> !key.matches(".*\\d+") || key.startsWith("_isAutoCast"));
		return keys;
	}

	/** Two casters at the same time, then once more on a target that has it, then on one that a script kills. */
	@Test
	void sleepAndBanishGivenTwiceLeaveNothing() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final String id : new String[] { "AUsl", "AHbn" }) {
			for (final String end : new String[] { "runs out", "hit", "killed", "removed", "gone at the effect" }) {
				final CAbility first = start(id);
				final CUnit other = this.world.place("Xh01", 0, 600, 500);
				final CAbility second = add(other, War3ID.fromString(id));
				final CUnit twin = this.world.place("x001", 1, 800, 1900);
				if (end.equals("killed") || end.startsWith("gone")) {
					twin.kill(this.world.game);
					twin.resurrect(this.world.game);
				}
				if (end.startsWith("gone")) {
					this.caster.addEvent(new CWidgetEvent(null, this.caster, null, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, null) {
						@Override
						public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
							BuffEndTest.this.target.kill(BuffEndTest.this.world.game);
						}
					});
				}
				for (int i = 0; i < 2; i++) {
					cast(this.caster, first, this.target);
					cast(other, second, this.target);
					steps(28);
				}
				if (end.equals("hit")) {
					this.target.damage(this.world.game, this.caster, new CGenericDamageFlags(true, false), CAttackType.CHAOS,
							CDamageType.UNIVERSAL, null, 10);
					if (id.equals("AUsl") && (look(this.target).contains("SLEEPING"))) {
						faults.add(id + " sleeps on");
					}
				}
				else if (end.equals("killed")) {
					this.target.kill(this.world.game);
				}
				else if (end.equals("removed")) {
					this.world.game.removeUnit(this.target);
				}
				steps(200);
				if (this.target.isDead()) {
					this.target.resurrect(this.world.game);
				}
				steps(20);
				this.target.setLife(this.world.game, this.target.getMaximumLife());
				if (!end.equals("removed")) {
					final String left = difference(look(twin), look(this.target))
							.replaceAll(" [-+].death.diedTurnTick=\\d+", "");
					faults.addAll(left.isEmpty() ? List.of() : List.of(id + " " + end + left));
				}
				if (!stored(first).isEmpty() || !stored(second).isEmpty()) {
					faults.add(id + " " + end + " stored " + stored(first) + " " + stored(second));
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void shacklesEndWhenTheirTargetIsGoneBeforeTheyHold() throws IOException {
		final CAbility shackles = start("Amls");
		cast(this.caster, shackles, this.target);
		untilBuffed(this.target);
		this.target.setPoint(4000, 3000, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
		steps(20);
		assertEquals(new ArrayList<>(), buffs(this.target));
		assertFalse(isStunned(this.target));
	}

	@Test
	void aBuffSwitchedOffForItsPlayerIsTakenOffOnce() throws IOException {
		final CAbility avatar = start("AHav");
		final int life = this.caster.getMaximumLife();
		final float armor = this.caster.getTemporaryDefenseBonus();
		cast(this.caster, avatar, this.caster);
		untilBuffed(this.caster);
		assertTrue(this.caster.getMaximumLife() > life);
		final CBuff buff = buffs(this.caster).get(0);
		final CPlayer player = this.world.game.getPlayer(this.caster.getPlayerIndex());
		player.setAbilityEnabled(this.world.game, buff.getAlias(), false);
		this.world.game.flushRequirementUpdates();
		assertEquals(life, this.caster.getMaximumLife());
		this.caster.removeByScript(this.world.game, buff);
		assertEquals(life, this.caster.getMaximumLife());
		assertEquals(armor, this.caster.getTemporaryDefenseBonus());
		player.setAbilityEnabled(this.world.game, buff.getAlias(), true);
		this.world.game.flushRequirementUpdates();
		assertEquals(life, this.caster.getMaximumLife());
		assertEquals(armor, this.caster.getTemporaryDefenseBonus());
		assertTrue(buffs(this.caster).isEmpty());
	}
}
