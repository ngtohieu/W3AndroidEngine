package com.etheller.warsmash.parsers.jass;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/**
 * The animations of a unit's model as scripts read them: those of the model every player has. The model drawn may be
 * that of a graphics package, whose animations have other lengths, or not be loaded yet.
 */
final class SharedUnitSequences {
	private static final String UNIT_FILE = "file";
	private static final String[] CLASSIC_MODEL_QUALITIES = { "sd", "de" };

	private final War3MapViewer viewer;
	private final Map<String, List<Sequence>> modelToSequences = new HashMap<>();

	SharedUnitSequences(final War3MapViewer viewer) {
		this.viewer = viewer;
	}

	List<Sequence> of(final CUnit unit) {
		if (unit.isRemovedFromGame()) {
			return Collections.emptyList();
		}
		final War3ID skin = unit.getScriptSkinId();
		GameObject row = skin == null ? null : this.viewer.getAllObjectData().getUnits().get(skin);
		if (row == null) {
			row = this.viewer.getAllObjectData().getUnits().get(unit.getTypeId());
		}
		if (row == null) {
			return Collections.emptyList();
		}
		final DataSource data = this.viewer.dataSource.graphicsIndependent();
		final String path = modelPath(data, row.getClassic());
		return path == null ? Collections.emptyList()
				: this.modelToSequences.computeIfAbsent(path, file -> read(data, file));
	}

	/** The unit's model as the Classic graphics choose it, null when no such file is there for everyone. */
	private static String modelPath(final DataSource data, final GameObject row) {
		final String base = AssetPathFallback.withoutModelExtension(row.getFieldAsString(UNIT_FILE, 0));
		final int version = row.readSLKTagInt("fileVerFlags");
		String path = null;
		if ((version == 2) || (version == 1)) {
			path = existing(data, base + (version == 2 ? "_V1" : "_V0"));
		}
		if (path == null) {
			path = existing(data, base);
		}
		for (int i = 0; (path == null) && (i < CLASSIC_MODEL_QUALITIES.length); i++) {
			final String classic = row.getFieldAsString(UNIT_FILE + ":" + CLASSIC_MODEL_QUALITIES[i], 0);
			if ((classic != null) && !classic.isEmpty()) {
				path = existing(data, AssetPathFallback.withoutModelExtension(classic));
			}
		}
		return path;
	}

	private static String existing(final DataSource data, final String base) {
		final String mdx = AssetPathFallback.findExact(data, base + ".mdx");
		return mdx != null ? mdx : AssetPathFallback.findExact(data, base + ".mdl");
	}

	private static List<Sequence> read(final DataSource data, final String path) {
		final List<Sequence> sequences = new ArrayList<>();
		try {
			final ByteBuffer file = data.read(path);
			for (final MdlxSequence sequence : new MdlxModel(file).getSequences()) {
				sequences.add(new Sequence(sequence));
			}
		}
		catch (final IOException | RuntimeException e) {
			// a damaged model of a map is drawn as nothing and has no animations
			Log.error("The animations of " + path + " do not read", e);
		}
		return sequences;
	}
}
