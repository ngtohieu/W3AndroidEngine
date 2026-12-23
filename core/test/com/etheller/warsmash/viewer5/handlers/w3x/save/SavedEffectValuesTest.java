package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffect;

/** Whatever a script sets on an effect, a loaded game draws and reads it as the game that was saved did. */
class SavedEffectValuesTest {
	private static final String NATIVES = String.join("\n", "type effect extends agent", "type animtype extends handle",
			"type subanimtype extends handle",
			"native AddSpecialEffect takes string m, real x, real y returns effect",
			"native ConvertSubAnimType takes integer i returns subanimtype",
			"native ConvertAnimType takes integer i returns animtype",
			"native BlzGetLocalSpecialEffectX takes effect e returns real",
			"native BlzGetLocalSpecialEffectY takes effect e returns real",
			"native BlzGetLocalSpecialEffectZ takes effect e returns real",
			"native BlzGetSpecialEffectScale takes effect e returns real",
			"native BlzSetSpecialEffectX takes effect e, real x returns nothing",
			"native BlzSetSpecialEffectY takes effect e, real y returns nothing",
			"native BlzSetSpecialEffectZ takes effect e, real z returns nothing",
			"native BlzSetSpecialEffectPosition takes effect e, real x, real y, real z returns nothing",
			"native BlzSetSpecialEffectScale takes effect e, real s returns nothing",
			"native BlzSetSpecialEffectMatrixScale takes effect e, real x, real y, real z returns nothing",
			"native BlzResetSpecialEffectMatrix takes effect e returns nothing",
			"native BlzSetSpecialEffectColor takes effect e, integer r, integer g, integer b returns nothing",
			"native BlzSetSpecialEffectAlpha takes effect e, integer a returns nothing",
			"native BlzSetSpecialEffectColorByPlayer takes effect e, player p returns nothing",
			"native BlzSetSpecialEffectTimeScale takes effect e, real s returns nothing",
			"native BlzSetSpecialEffectTime takes effect e, real t returns nothing",
			"native BlzSetSpecialEffectOrientation takes effect e, real y, real p, real r returns nothing",
			"native BlzSetSpecialEffectYaw takes effect e, real a returns nothing",
			"native BlzSetSpecialEffectPitch takes effect e, real a returns nothing",
			"native BlzSetSpecialEffectRoll takes effect e, real a returns nothing",
			"native BlzPlaySpecialEffect takes effect e, animtype t returns nothing",
			"native BlzPlaySpecialEffectWithTimeScale takes effect e, animtype t, real s returns nothing",
			"native BlzSetSpecialEffectAnimation takes effect e, string n returns nothing",
			"native BlzQueueSpecialEffectAnimation takes effect e, string n returns nothing",
			"native BlzSetSpecialEffectAnimationBlendTime takes effect e, real t returns nothing",
			"native BlzSpecialEffectAddSubAnimation takes effect e, subanimtype t returns nothing",
			"native BlzSpecialEffectClearSubAnimations takes effect e returns nothing", "globals", "effect e = null",
			"endglobals", "function Read takes nothing returns nothing",
			"call Say(R2S(BlzGetLocalSpecialEffectX(e)) + \" \" + R2S(BlzGetLocalSpecialEffectY(e)) + \" \" + R2S(BlzGetLocalSpecialEffectZ(e)) + \" \" + R2S(BlzGetSpecialEffectScale(e)))",
			"endfunction", "function main takes nothing returns nothing",
			"set e = AddSpecialEffect(\"Test.mdx\", 10, 20)", "endfunction", "");

	private static final class Effects extends ContinuedGame.Story {
		private final String set;
		private final String after;

		private Effects(final String set, final String after) {
			this.set = set;
			this.after = after;
		}

		@Override
		RenderSpellEffect effect(final float x, final float y, final float yaw) {
			// ground that rises to the east
			return SavedEffectAnimationTest.effect(x, y, x / 10, yaw);
		}

		@Override
		String script() {
			return NATIVES + "function Set takes nothing returns nothing\n" + this.set
					+ "\nendfunction\nfunction After takes nothing returns nothing\n" + this.after + "\nendfunction\n";
		}
	}

	private static void call(final ContinuedGame game, final String function) {
		final GlobalScope scope = game.game.getGlobalScope();
		scope.runThreadUntilCompletion(
				scope.createThread(function, new ArrayList<>(), TriggerExecutionScope.EMPTY));
	}

	private static void pass(final ContinuedGame game, final int milliseconds) {
		final RenderSpellEffect effect = ((ScriptEffect) game.global("e")).getLiveEffect();
		for (int time = 0; time < milliseconds; time += 100) {
			effect.getModelInstance().advanceClock(0.1f);
			effect.updateAnimations(null, 0.1f);
		}
	}

	/** What is drawn of the effect, and what the script reads of it. */
	private static String look(final ContinuedGame game) {
		final MdxComplexInstance shown = ((ScriptEffect) game.global("e")).getLiveEffect().getModelInstance();
		game.said.clear();
		call(game, "Read");
		final String said = game.said.get(0);
		return "at " + shown.localLocation + " turned " + shown.localRotation + " scale " + shown.localScale + " color "
				+ Arrays.toString(shown.vertexColor) + " team " + shown.getTeamColor() + " speed "
				+ shown.getAnimationSpeed() + " blend " + shown.getBlendTime() + " animation " + shown.sequence + " frame "
				+ shown.frame + " read" + said.substring(said.indexOf(' '));
	}

	private static ContinuedGame loaded(final ContinuedGame game) throws IOException {
		final ContinuedGame loaded = game.savedAndLoaded();
		((SavedEffect) loaded.global("e")).show(loaded.viewer());
		return loaded;
	}

	/** Sets values before the save, looks at them after loading it, and at what later calls make of them. */
	private static String difference(final String set, final String after) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Effects(set, after));
		game.playTo(3);
		pass(game, 200);
		final String before = look(game);
		call(game, "Set");
		pass(game, 100);
		assertNotEquals(before, look(game), set);
		final ContinuedGame once = loaded(game);
		final ContinuedGame twice = loaded(once);
		final List<String> report = new ArrayList<>();
		for (final String then : new String[] { null, "After" }) {
			for (final ContinuedGame one : new ContinuedGame[] { game, once, twice }) {
				if (then != null) {
					call(one, then);
					pass(one, 300);
				}
			}
			final String expected = look(game);
			if (!expected.equals(look(once)) || !expected.equals(look(twice))) {
				report.add("\n" + set + (then == null ? "" : ", then " + after) + "\n  saved  " + expected + "\n  loaded "
						+ look(once) + "\n  again  " + look(twice));
			}
		}
		game.close();
		once.close();
		twice.close();
		return String.join("", report);
	}

	private static String e(final String name, final String arguments) {
		return "call Blz" + name + "(e" + arguments + ")\n";
	}

	@Test
	void everyValueIsDrawnAndReadAsBefore() throws IOException {
		final String nothing = "";
		final StringBuilder report = new StringBuilder();
		report.append(difference(e("SetSpecialEffectScale", ", 2.5"), nothing));
		report.append(difference(e("SetSpecialEffectMatrixScale", ", 2, 3, 4"), e("SetSpecialEffectYaw", ", 1")));
		report.append(difference(e("SetSpecialEffectMatrixScale", ", 2, 3, 4") + e("SetSpecialEffectScale", ", 5"),
				e("ResetSpecialEffectMatrix", "")));
		report.append(difference(e("SetSpecialEffectColor", ", 10, 20, 30"), e("SetSpecialEffectAlpha", ", 40")));
		report.append(difference(e("SetSpecialEffectAlpha", ", 50"), e("SetSpecialEffectColor", ", 1, 2, 3")));
		report.append(difference(e("SetSpecialEffectColorByPlayer", ", Player(1)"), nothing));
		report.append(difference(e("SetSpecialEffectTimeScale", ", 0.5"), nothing));
		report.append(difference(e("SetSpecialEffectTime", ", 0.6"), nothing));
		report.append(difference(e("SetSpecialEffectTime", ", 0.6") + e("SetSpecialEffectTimeScale", ", 0"), nothing));
		report.append(difference(e("SetSpecialEffectOrientation", ", 1, 0.5, 0.25"), e("SetSpecialEffectPitch", ", 2")));
		report.append(difference(e("SetSpecialEffectYaw", ", 1"), e("SetSpecialEffectRoll", ", 2")));
		report.append(difference(e("SetSpecialEffectPitch", ", 1"), e("ResetSpecialEffectMatrix", "")));
		report.append(difference(e("SetSpecialEffectZ", ", 300"), e("SetSpecialEffectZ", ", 400")));
		report.append(difference(e("SetSpecialEffectPosition", ", 100, 200, 300"), e("SetSpecialEffectX", ", 50")));
		report.append(difference(e("SetSpecialEffectX", ", 100"), e("SetSpecialEffectZ", ", 70")));
		report.append(difference(e("SetSpecialEffectY", ", 100"), e("SetSpecialEffectX", ", 70")));
		report.append(difference(e("SetSpecialEffectAnimation", ", \"spell\""), nothing));
		report.append(difference(e("QueueSpecialEffectAnimation", ", \"attack\"") + e("SetSpecialEffectTime", ", 0.7"),
				nothing));
		report.append(difference(e("PlaySpecialEffectWithTimeScale", ", ConvertAnimType(3), 0.5"), nothing));
		report.append(difference(e("SetSpecialEffectAnimationBlendTime", ", 0.5"), e("SetSpecialEffectAnimation",
				", \"spell\"")));
		assertEquals("", report.toString());
	}
}
