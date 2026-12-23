package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.MappedDataRow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundLabelParams;

/** A row of the sound tables varies the pitch the same way for a model's sounds and for a script's. */
class EventSoundPitchTest {
	private static void varies(final float expected, final Object flags, final Object variance) {
		final MappedDataRow row = new MappedDataRow();
		row.put("Flags", flags);
		row.put("PitchVariance", variance);
		assertEquals(expected, EventObjectEmitterObject.pitchVariance(row), "a model's sound");

		final Element label = new Element("Own", new DataTable(null));
		label.setField("Pitch", "1");
		label.setField("Flags", flags instanceof String ? (String) flags : "");
		label.setField("PitchVariance", variance instanceof Number ? variance.toString() : "");
		final float[] script = { -1 };
		final CSound sound = (CSound) Proxy.newProxyInstance(CSound.class.getClassLoader(),
				new Class<?>[] { CSound.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("setPitchVariance")) {
						script[0] = (Float) arguments[0];
					}
					return null;
				});
		SoundLabelParams.of(label).applyTo(sound);
		assertEquals(expected, script[0], "a script's sound");
	}


	@Test
	void onlyARowWithTheFlagVaries() {
		varies(0.2f, "WANT3D,RANDOMPITCH", 0.2f);
		varies(0.2f, "WANT3D | RANDOMPITCH", 0.2f);
		varies(0f, "WANT3D", 0.2f);
		varies(0f, "NORANDOMPITCH", 0.2f);
		varies(0f, null, 0.2f);
	}

	@Test
	void aVarianceOfOneIsNone() {
		varies(0f, "RANDOMPITCH", 1f);
		varies(0f, "RANDOMPITCH", 1);
	}

	/** Reforged's tables write "_" in a cell without a value; a pitch that is no number plays nothing. */
	@Test
	void aRowWithoutAVarianceKeepsItsPitch() {
		varies(0f, "RANDOMPITCH", "_");
		varies(0f, "RANDOMPITCH", null);
	}

	@Test
	void aSoundWithoutAPitchIsNotStarted() {
		final EventObjectEmitterObject object = TestObjects.allocate(EventObjectEmitterObject.class);
		final Sound file = (Sound) Proxy.newProxyInstance(Sound.class.getClassLoader(), new Class<?>[] { Sound.class },
				(proxy, method, arguments) -> null);
		// it would need the sound context
		EventObjectSnd.start(null, object, file, 0, 0, 0);
	}

	@Test
	void aCellWithoutANumberIsZero() {
		final MappedDataRow row = new MappedDataRow();
		row.put("Pitch", "_");
		row.put("MaxDistance", 3000f);
		row.put("DistanceCutoff", "_");
		assertEquals(0, EventObjectEmitterObject.getFloat(row, "Pitch"));
		assertEquals(0, EventObjectEmitterObject.getFloat(row, "Volume"));
		assertEquals(0, EventObjectEmitterObject.getInt(row, "Columns"));
		assertEquals(3000, EventObjectEmitterObject.distanceCutoff(row));
		row.put("DistanceCutoff", 1500f);
		assertEquals(1500, EventObjectEmitterObject.distanceCutoff(row));
		row.put("DistanceCutoff", "_");
		row.put("MaxDistance", "_");
		assertEquals(0, EventObjectEmitterObject.distanceCutoff(row));
	}
}
