package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Measured on 1.29: a tower does not turn to its target, and its missile starts where the tower itself faces. */
class TowerMissileTest {
	private static final int ORDER = 5;
	private static final int X = 1024;
	private static final int Y = 1024;
	private static final int LAUNCH = 80;
	private static final int SPEED = 900;
	private static final int DISTANCE = 500;
	/** The angle a unit takes root at in the made-up data. */
	private static final int ROOT_ANGLE = 225;

	private static class Shot extends ContinuedGame.Story {
		private final String tower;
		private final float facing;

		private Shot(final String tower, final float facing) {
			this.tower = tower;
			this.facing = facing;
		}

		@Override
		String units() {
			final String tower = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=1800\nnsight=1800\ntargType=structure\npathTex=own4"
					+ "\nHP=500\nrace=human\ndeath=2\nbldtm=1\nlaunchY=" + LAUNCH + "\nweapsOn=1\nweapTp1=missile\nrangeN1=700"
					+ "\nMissilespeed=" + SPEED + "\nMissileHoming=1\natkType1=normal\ntargs1=ground\ncool1=2\ndmgpt1=0.3"
					+ "\ndice1=1\nsides1=1\ndmgplus1=10\nabilList=";
			return "[x0t1]" + tower + "\n[x0t2]" + tower + "Aro2\nmovetp=foot\nspd=60\n[x0v1]\nHP=500\nmovetp=foot\nspd=0"
					+ "\ncollision=16\ntargType=ground\nrace=human\n";
		}

		@Override
		String abilities() {
			return "[Aro2]\ncode=Aroo\nlevels=1\nDataA1=1\nDataB1=1\nDataC1=1\nDataD1=1\nDur1=2.5\nHeroDur1=1\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.createUnit(War3ID.fromString(this.tower), 0, X, Y, this.facing);
				game.place("x0v1", 1, X + DISTANCE, Y);
			}
			if (step == ORDER) {
				game.unit(this.tower, 0, 0).order(game.game, OrderIds.attack, game.unit("x0v1", 1, 0));
			}
		}
	}

	/** Shoots east and gives the facing of the tower; the missile starts that way, not toward the target. */
	private static float facingOfAShot(final String type, final float facing) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shot(type, facing));
		int step = ORDER;
		game.playTo(step);
		while (game.game.getProjectiles().isEmpty()) {
			game.playTo(++step);
			assertTrue(step < 60);
		}
		final CUnit tower = game.unit(type, 0, 0);
		final CProjectile missile = (CProjectile) game.game.getProjectiles().get(0);
		final double angle = Math.toRadians(tower.getFacing());
		final double startX = X + (LAUNCH * Math.cos(angle));
		final double startY = Y + (LAUNCH * Math.sin(angle));
		// it has flown a step or two on the straight line to its target since
		final double way = Math.hypot((X + DISTANCE) - startX, Y - startY);
		final double left = Math.hypot((X + DISTANCE) - missile.getX(), Y - missile.getY());
		assertEquals(way, Math.hypot(missile.getX() - startX, missile.getY() - startY) + left, 0.1);
		assertEquals(way, left, 100);
		final int launched = step;
		final CUnit victim = game.unit("x0v1", 1, 0);
		while (victim.getLife() == victim.getMaxLife()) {
			game.playTo(++step);
			assertTrue(step < 60);
		}
		assertEquals(way / SPEED, (step - launched) * 0.05, 0.1);
		final float after = tower.getFacing();
		game.close();
		return after;
	}

	@Test
	void aTowerKeepsTheFacingItWasMadeWith() throws IOException {
		assertEquals(270, facingOfAShot("x0t1", 270));
		assertEquals(90, facingOfAShot("x0t1", 90));
	}

	@Test
	void anAncientStandsAtTheAngleItTakesRootAt() throws IOException {
		assertEquals(ROOT_ANGLE, facingOfAShot("x0t2", 270));
		assertEquals(ROOT_ANGLE, facingOfAShot("x0t2", 90));
	}
}
