package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;

class IndicatorOfGoneUnitTest {
	@Test
	void thePulseEndsThoughNoFrameHasTheUnit() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final List<War3MapViewer.UnitIndicator> indicators = new ArrayList<>();
		TestObjects.set(viewer, "unitIndicators", indicators);
		TestObjects.set(viewer, "presentation",
				Proxy.newProxyInstance(IndicatorOfGoneUnitTest.class.getClassLoader(),
						new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> null));
		final War3MapViewer.UnitIndicator indicator = new War3MapViewer.UnitIndicator();
		indicator.unit = TestObjects.allocate(RenderUnit.class);
		indicators.add(indicator);
		MapViewerUpdate.updateUnitIndicators(viewer, War3MapViewer.UNIT_INDICATOR_SECONDS / 2);
		assertEquals(1, indicators.size());
		MapViewerUpdate.updateUnitIndicators(viewer, War3MapViewer.UNIT_INDICATOR_SECONDS);
		assertTrue(indicators.isEmpty());
	}
}
