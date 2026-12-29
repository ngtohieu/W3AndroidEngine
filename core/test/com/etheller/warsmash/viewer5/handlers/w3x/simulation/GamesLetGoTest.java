package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.lang.ref.WeakReference;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.testing.NoDrawing;

/** What a game, or a test, leaves in the lists of the whole process stays until the process ends. */
class GamesLetGoTest {
	private static void assertGone(final WeakReference<?> gone) throws InterruptedException {
		for (int i = 0; (i < 20) && (gone.get() != null); i++) {
			System.gc();
			Thread.sleep(20);
		}
		assertNull(gone.get());
	}

	/** Also when nobody says that it is closed. */
	@Test
	void aGameWhoseChecksumWasTakenGoesWithTheLastThatHasIt() throws Exception {
		final WeakReference<CSimulation> game = played();
		// the scratch of the target searches has the game that searched last
		played();
		assertGone(game);
	}

	private static WeakReference<CSimulation> played() throws IOException {
		final StepBenchWorld world = new StepBenchWorld(10);
		world.step();
		SimulationChecksum.compute(world.game);
		return new WeakReference<>(world.game);
	}

	@Test
	void theProgramsOfADriverGoWithIt() throws Exception {
		assertGone(drawn());
	}

	private static WeakReference<ShaderProgram> drawn() {
		final Runnable restore = new NoDrawing().install();
		try {
			final ShaderProgram program = new ShaderProgram("", "");
			return new WeakReference<>(program);
		}
		finally {
			restore.run();
		}
	}
}
