package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CTimedCircleFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** What gives sight gives it from one fog update on and until another: none stays, and none ends too early. */
class SightLifeTest {
	static final String REVEALS = String.join("\n", "FogFlashTime=2", "DyingRevealRadius=600",
			"FoggedAttackRevealRadius=512");
	private static final int OWN = 0;
	private static final int OTHER = 2;
	private static final float X = 2000;
	private static final float Y = 2000;
	/** The most steps from one fog update to the next. */
	private static final int UPDATE = 8;

	static class Seers extends ContinuedGameTest.Scripted {
		private static final String SEER = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "weapsOn=0", "sight=1000",
				"nsight=500", "");

		Seers(final String... script) {
			super(script);
		}

		@Override
		String units() {
			return "[x001]\n" + SEER;
		}

		@Override
		String misc() {
			return REVEALS;
		}
	}

	private ContinuedGame story;
	private CSimulation game;

	private void begin(final ContinuedGame.Story story) throws IOException {
		this.story = new ContinuedGame(story);
		this.game = this.story.game;
		this.story.playTo(1);
	}

	private CUnit seer() throws IOException {
		begin(new Seers("function main takes nothing returns nothing", "endfunction"));
		final CUnit unit = this.story.place("x001", OWN, X, Y);
		update();
		return unit;
	}

	@AfterEach
	void end() {
		this.story.close();
	}

	private void step(final int steps) throws IOException {
		this.story.playTo(this.game.getGameTurnTick() + steps);
	}

	/** The steps a change of the sight radius runs over. */
	private static final int GLIDE = 60;

	private void update() throws IOException {
		step(UPDATE + 1);
	}

	private boolean sees(final int player, final float away) {
		return this.game.getPlayer(player).getFogOfWar().isVisible(this.game, this.game.getPathingGrid(), X + away, Y);
	}

	@Test
	void aNewOwnerSeesInsteadOfTheOldOne() throws IOException {
		final CUnit unit = seer();
		assertTrue(sees(OWN, 400));
		unit.changeOwner(this.game, OTHER, true);
		update();
		assertFalse(sees(OWN, 0));
		assertTrue(sees(OTHER, 0));
	}

	@Test
	void theSightRadiusFollowsDayAndNight() throws IOException {
		seer();
		assertFalse(this.game.isDay());
		assertFalse(sees(OWN, 900));
		this.game.setGameTimeOfDay(12);
		step(GLIDE);
		update();
		assertTrue(sees(OWN, 900));
		this.game.setGameTimeOfDay(20);
		step(GLIDE);
		update();
		assertFalse(sees(OWN, 900));
		assertTrue(sees(OWN, 400));
	}

	@Test
	void aHiddenOrRemovedUnitSeesNothing() throws IOException {
		final CUnit unit = seer();
		unit.setHidden(true);
		update();
		assertFalse(sees(OWN, 0));
		unit.setHidden(false);
		update();
		assertTrue(sees(OWN, 0));
		this.game.removeUnit(unit);
		update();
		assertFalse(sees(OWN, 0));
	}

	@Test
	void aDeadUnitShowsItsPlaceForItsTimeAlsoWhenItsBodyIsRemoved() throws IOException {
		final CUnit unit = seer();
		unit.kill(this.game);
		step(10);
		assertTrue(sees(OWN, 0));
		this.game.removeUnit(unit);
		step(20);
		assertTrue(sees(OWN, 0));
		step(30);
		assertFalse(sees(OWN, 0));
		assertEquals(List.of(), this.game.getPlayer(OWN).getFogModifiers(false));
	}

	@Test
	void sharedVisionStartsAndEndsWithTheAlliance() throws IOException {
		seer();
		this.game.getPlayer(OWN).setAlliance(OTHER, CAllianceType.SHARED_VISION, true);
		update();
		assertTrue(sees(OTHER, 0));
		this.game.getPlayer(OWN).setAlliance(OTHER, CAllianceType.SHARED_VISION, false);
		update();
		assertFalse(sees(OTHER, 0));
		assertTrue(sees(OWN, 0));
	}

	@Test
	void theVisionSharedOfOneUnitGoesOnWithItsNewOwnerAndEndsWithTheUnit() throws IOException {
		final CUnit unit = seer();
		this.game.setUnitSharedVision(unit, this.game.getPlayer(OTHER), true);
		update();
		assertTrue(sees(OTHER, 0));
		unit.changeOwner(this.game, 1, true);
		update();
		assertTrue(sees(OTHER, 0));
		assertFalse(sees(OWN, 0));
		this.game.removeUnit(unit);
		update();
		assertFalse(sees(OTHER, 0));
		assertEquals(List.of(), this.game.getPlayer(OTHER).getFogModifiers(false));
	}

	@Test
	void aFlareLastsItsTimeWhateverBecomesOfItsCaster() throws IOException {
		final CUnit unit = seer();
		this.game.getPlayer(OWN).addFogModifer(this.game, new CTimedCircleFogModifier(CFogState.VISIBLE, 512, X + 1500, Y,
				2), false);
		this.game.removeUnit(unit);
		step(30);
		assertTrue(sees(OWN, 1500));
		step(30);
		assertFalse(sees(OWN, 1500));
		assertEquals(List.of(), this.game.getPlayer(OWN).getFogModifiers(false));
	}

	/** Runs the lines after a modifier over 1400..1800 was made for player 0, and those after it once two updates passed. */
	private List<String> modifier(final String first, final String then) throws IOException {
		begin(new Seers("native IsVisibleToPlayer takes real x, real y, player p returns boolean",
				"native RemoveRect takes rect r returns nothing", "globals", "fogmodifier fog", "rect area", "endglobals",
				"function Look takes nothing returns nothing", "if IsVisibleToPlayer(1600, 1600, Player(0)) then",
				"call Say(\"seen\")", "else", "call Say(\"unseen\")", "endif", "endfunction",
				"function Then takes nothing returns nothing", "call Look()", then, "endfunction",
				"function main takes nothing returns nothing", "set area = Rect(1400, 1400, 1800, 1800)",
				"set fog = CreateFogModifierRect(Player(0), ConvertFogState(4), area, true, false)", first,
				"call TimerStart(CreateTimer(), 1, false, function Then)",
				"call TimerStart(CreateTimer(), 2, false, function Look)", "endfunction"));
		step(60);
		return this.story.said.stream().filter(line -> line.endsWith("seen"))
				.map(line -> line.substring(line.indexOf(' ') + 1)).toList();
	}

	@Test
	void aModifierStartedTwiceStopsWithOneStop() throws IOException {
		assertEquals(List.of("seen", "unseen"),
				modifier("call FogModifierStart(fog)\ncall FogModifierStart(fog)", "call FogModifierStop(fog)"));
	}

	@Test
	void aModifierDestroyedWhileItRunsEndsAndStartsNoMore() throws IOException {
		assertEquals(List.of("seen", "unseen"), modifier("call FogModifierStart(fog)",
				"call DestroyFogModifier(fog)\ncall DestroyFogModifier(fog)\ncall FogModifierStart(fog)"));
		assertEquals(List.of(), this.game.getPlayer(OWN).getFogModifiers(false));
	}

	@Test
	void aModifierGoesOnWithoutItsRect() throws IOException {
		assertEquals(List.of("seen", "seen"), modifier("call FogModifierStart(fog)", "call RemoveRect(area)"));
	}
}
