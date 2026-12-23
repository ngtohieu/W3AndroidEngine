package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;

/**
 * The commands a script leaves for the render thread are played later, when the script may have changed the objects it
 * passed: they draw what the script asked for at the call.
 */
class RenderCommandValuesTest implements RenderEventSink {
	/** The render side: keeps what it is told instead of drawing it. */
	private static class Viewer extends War3MapViewer {
		private LocalUiLink uiLink;
		private List<String> drawn;
		private List<CImage> looks;
		private RenderDestructable destructablePeer;

		private Viewer() throws java.io.IOException {
			super(null, null, null, null);
		}

		@Override
		public LocalUiLink localUiLink() {
			return this.uiLink;
		}

		@Override
		public RenderSpellEffect addSpecialEffect(final String modelName, final float x, final float y,
				final float yaw) {
			this.drawn.add(modelName + " " + x + " " + y);
			return null;
		}

		@Override
		public void setDoodadColor(final String doodadId, final Rectangle area, final float centerX,
				final float centerY, final float radius, final boolean nearestOnly, final int playerColor) {
			this.drawn.add(doodadId + " " + area + " " + playerColor);
		}

		@Override
		public void updateImage(final CImage image, final CImage look) {
			this.looks.add(look);
		}

		@Override
		public RenderDestructable getRenderPeer(final CDestructable dest) {
			return this.destructablePeer;
		}
	}

	private final JassProgram program = new JassProgram();
	private final GlobalScope globals = this.program.getGlobalScope();
	private final Viewer viewer = TestObjects.allocate(Viewer.class);
	private final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	private final List<Runnable> waiting = new ArrayList<>();

	RenderCommandValuesTest() {
		this.viewer.uiLink = LocalUiLink.queued(this, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final Supplier<T> call) {
				throw new AssertionError("waits for the render thread: " + why);
			}
		}, () -> 0);
		this.viewer.drawn = new ArrayList<>();
		this.viewer.looks = new ArrayList<>();
		TestObjects.set(this.simulation, "terrainData", TestObjects.allocate(CTerrainData.class));
		TestObjects.set(this.simulation, "destructableChanges", new CDestructableChanges());
		TestObjects.set(this.simulation, "handleIdAllocator", new HandleIdAllocator());
	}

	@Override
	public RenderEvent begin(final int code) {
		final RenderEvent event = new RenderEvent();
		event.code = code;
		return event;
	}

	@Override
	public void emit(final RenderEvent event) {
		this.waiting.add((Runnable) event.o0);
	}

	private void playFrame() {
		this.waiting.forEach(Runnable::run);
		this.waiting.clear();
	}

	private <T extends CommonNatives> T natives(final Class<T> type, final String... handleTypes) {
		for (final String handleType : handleTypes) {
			this.globals.registerHandleType(handleType);
		}
		final T natives = TestObjects.allocate(type);
		TestObjects.set(natives, "jassProgramVisitor", this.program);
		TestObjects.set(natives, "globals", this.globals);
		TestObjects.set(natives, "war3MapViewer", this.viewer);
		TestObjects.set(natives, "simulation", this.simulation);
		return natives;
	}

	private HandleJassValue handle(final Object value) {
		return new HandleJassValue(this.globals.registerHandleType("handle"), value);
	}

	private void call(final String name, final JassValue... arguments) {
		this.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments), this.globals, null);
	}

	@Test
	void anEffectAtALocationStaysWhereTheLocationWas() {
		final EffectNatives natives = natives(EffectNatives.class, "effect", "lightning");
		TestObjects.set(natives, "commands", this.viewer.uiLink.commands());
		natives.register();
		final AbilityPointTarget location = new AbilityPointTarget(100, 200);
		call("AddSpecialEffectLoc", StringJassValue.of("Flash.mdx"), handle(location));
		location.set(900, 800); // MoveLocation
		playFrame();
		assertEquals(Arrays.asList("Flash.mdx 100.0 200.0"), this.viewer.drawn);
	}

	@Test
	void doodadsAreColouredWhereTheRectWas() {
		final ReforgedDoodadNatives natives = TestObjects.allocate(ReforgedDoodadNatives.class);
		TestObjects.set(natives, "program", this.program);
		TestObjects.set(natives, "viewer", this.viewer);
		TestObjects.set(natives, "commands", this.viewer.uiLink.commands());
		TestObjects.call(natives, "registerSetters", new Class<?>[0]);
		final Rectangle rect = new Rectangle(10, 20, 30, 40);
		call("SetDoodadColorRect", handle(rect), IntegerJassValue.of('L' << 24 | 'T' << 16 | 'l' << 8 | 't'),
				handle(CPlayerColor.values()[3]));
		rect.set(500, 500, 1, 1); // MoveRectTo
		playFrame();
		assertEquals(Arrays.asList("LTlt [10.0,20.0,30.0,40.0] 3"), this.viewer.drawn);
	}

	@Test
	void anImageIsDrawnAsItWasAtEachCall() {
		this.globals.registerHandleType("image");
		final ScriptObjectNatives natives = TestObjects.allocate(ScriptObjectNatives.class);
		TestObjects.set(natives, "program", this.program);
		TestObjects.set(natives, "simulation", this.simulation);
		TestObjects.set(natives, "viewer", this.viewer);
		TestObjects.set(natives, "render", RenderSide.of(this.viewer));
		TestObjects.call(natives, "registerImages", new Class<?>[0]);
		final CImage image = new CImage("Splat.blp", 64, 32, 100, 200, 0, 0, 0, CImage.TYPE_SELECTION);
		image.setHandleId(7);
		call("SetImageRenderAlways", handle(image), BooleanJassValue.of(true));
		call("SetImagePosition", handle(image), RealJassValue.of(300), RealJassValue.of(400), RealJassValue.of(0));
		call("ShowImage", handle(image), BooleanJassValue.of(false));
		playFrame();
		assertEquals(3, this.viewer.looks.size());
		final CImage first = this.viewer.looks.get(0);
		assertTrue(first.isDrawn());
		assertTrue(first.isValid());
		assertEquals(100, first.getMinX());
		assertEquals(64, first.getSizeX());
		final CImage second = this.viewer.looks.get(1);
		assertTrue(second.isDrawn());
		assertEquals(300, second.getMinX());
		assertEquals(400, second.getMinY());
		assertFalse(this.viewer.looks.get(2).isDrawn());
	}

	@Test
	void aRestoredTreeIsDrawnWithTheLifeItWasGiven() {
		final DestructableNatives natives = natives(DestructableNatives.class, "destructable");
		TestObjects.set(natives, "render", RenderSide.of(this.viewer));
		natives.register();
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "maxLife", 50f);
		final CDestructable tree = new CDestructable(1, 0, 0, 0, type, null, null);
		TestObjects.set(tree, "maxLifeOverride", -1f);
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(instance, "lazyLoad", true);
		final RenderDestructable peer = TestObjects.allocate(RenderDestructable.class);
		TestObjects.set(peer, "simulationDestructable", tree);
		TestObjects.set(peer, "instance", instance);
		TestObjects.set(peer, "dead", true);
		this.viewer.destructablePeer = peer;
		call("DestructableRestoreLife", handle(tree), RealJassValue.of(30), BooleanJassValue.of(false));
		TestObjects.set(tree, "life", 0f); // cut down again before the frame
		playFrame();
		assertEquals(30f, TestObjects.get(peer, "life"));
		assertEquals(false, TestObjects.get(peer, "dead"));
	}
}
