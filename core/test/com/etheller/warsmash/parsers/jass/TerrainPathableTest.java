package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPathingTypeJass;

/** IsTerrainPathable says true for what the ground does NOT let through. */
class TerrainPathableTest {
	private JassProgram program;

	@BeforeEach
	void aMapOfDeepWaterWithABorder() throws Exception {
		this.program = NativeNullHandlesTest.registerNatives();
		final CSimulation game = (CSimulation) NativeNullHandlesTest.instanceOf(CSimulation.class);
		final War3MapWpm water = new War3MapWpm(null);
		water.getSize()[0] = 64;
		water.getSize()[1] = 64;
		final short[] pathing = new short[64 * 64];
		Arrays.fill(pathing, (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE));
		water.setPathing(pathing);
		TestObjects.set(game, "pathingGrid", new PathingGrid(water, new float[] { 0, 0 }));
		TestObjects.set(game, "entireMapBounds", new Rectangle(0, 0, 2048, 2048));
		TestObjects.set(game, "playableMapArea", new Rectangle(512, 512, 1024, 1024));
	}

	/** The kinds of pathing the point is said to block. */
	private EnumSet<CPathingTypeJass> blocked(final float x, final float y) {
		final HandleJassType handle = this.program.getGlobalScope().getHandleType("handle");
		final EnumSet<CPathingTypeJass> blocked = EnumSet.noneOf(CPathingTypeJass.class);
		for (final CPathingTypeJass type : CPathingTypeJass.values()) {
			if (this.program.getJassNativeManager().getUndeclaredNative("IsTerrainPathable")
					.call(Arrays.asList(RealJassValue.of(x), RealJassValue.of(y), new HandleJassValue(handle, type)),
							this.program.getGlobalScope(), TriggerExecutionScope.EMPTY)
					.visit(BooleanJassValueVisitor.getInstance())) {
				blocked.add(type);
			}
		}
		return blocked;
	}

	@Test
	void theBorderBlocksEverythingButBlight() {
		final EnumSet<CPathingTypeJass> allButBlight = EnumSet.complementOf(EnumSet.of(CPathingTypeJass.BLIGHTPATHING));
		assertEquals(allButBlight, blocked(256, 256));
		assertEquals(allButBlight, blocked(1024, 2000));
	}

	@Test
	void outsideTheMapEverythingIsBlocked() {
		assertEquals(EnumSet.allOf(CPathingTypeJass.class), blocked(-32, 1024));
		assertEquals(EnumSet.allOf(CPathingTypeJass.class), blocked(1024, 2048));
	}

	@Test
	void deepWaterInsideCanBeFloatedOn() {
		assertEquals(EnumSet.of(CPathingTypeJass.ANY, CPathingTypeJass.WALKABILITY,
				CPathingTypeJass.PEONHARVESTPATHING, CPathingTypeJass.BUILDABILITY), blocked(1024, 1024));
	}
}
