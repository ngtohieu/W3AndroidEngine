package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;

class WeatherStreakTest {
	@Test
	void aStreakHasTheTablesLengthAndKeepsItsWidthFromEveryAngle() {
		final Element row = new Element("RAhr", new DataTable(null));
		for (final String[] field : new String[][] { { "tail", "1" }, { "taillen", "0.14" }, { "scaleStart", "2" },
				{ "scaleMid", "2" }, { "scaleEnd", "2" } }) {
			row.setField(field[0], field[1]);
		}
		final MdlxParticleEmitter2 emitter = new WeatherType("RAhr", row).buildModel().particleEmitters2.get(0);
		assertEquals(0.14f, emitter.getTailLength(), 1e-6f);
		assertEquals(1.7f, emitter.getSegmentScaling()[0], 1e-6f);
		assertEquals(ParticleEmitter2Object.TAIL_KEEPS_WIDTH, emitter.getFlags() & ParticleEmitter2Object.TAIL_KEEPS_WIDTH);
	}
}
