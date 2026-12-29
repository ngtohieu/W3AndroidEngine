package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;

/**
 * Since 1.32 the sound tables name dialogue labels (e.g. FootmanWhat1) instead of files; the Dialogue*Base tables map
 * each label to its file.
 */
public final class DialogueLabels {
	private static final String[] GROUPS = { "Creeps", "Demon", "Human", "Naga", "NightElf", "Orc", "Undead" };
	private static final String HD_MARK = "HD_ONLY";

	/** The file of a label and what its row sets on the sound. */
	public static final class Label {
		private final String path;
		private final boolean hdOnly;
		private final String flags;
		private final Map<String, Float> values;

		private Label(final Element row) {
			this.path = row.getField("Filepath").replace('/', '\\');
			this.hdOnly = isMarkedHdOnly(row);
			this.flags = row.getField("Flags");
			this.values = new HashMap<>(4);
			for (final String name : new String[] { "Volume", "Pitch", "PitchVariance", "Channel", "MinDistance",
					"MaxDistance", "DistanceCutoff" }) {
				final String value = row.getField(name).trim();
				if (!value.isEmpty() && !"_".equals(value)) {
					this.values.put(name, row.getFieldFloatValue(name));
				}
			}
		}

		private static boolean isMarkedHdOnly(final Element row) {
			for (final String field : row.keySet()) {
				final String value = row.getField(field);
				if (value.contains(HD_MARK)) {
					for (final String mark : value.split("[,|]")) {
						if (HD_MARK.equals(mark.trim())) {
							return true;
						}
					}
				}
			}
			return false;
		}

		/** The file with its folder and extension. */
		public String getPath() {
			return this.path;
		}

		/** Whether the label belongs to the HD look alone. */
		public boolean isHdOnly() {
			return this.hdOnly;
		}

		public String getFlags() {
			return this.flags;
		}

		/** The number the row gives in this column, null when it gives none. */
		public Float getValue(final String column) {
			return this.values.get(column);
		}
	}

	private final Map<String, Label> labels = new HashMap<>();

	/** Reads the labels of the game data; data before 1.32 have none. */
	public DialogueLabels(final DataSource dataSource) throws IOException {
		final DataTable dialogue = new DataTable(StringBundle.EMPTY);
		for (final String group : GROUPS) {
			dialogue.readSLK(dataSource, "UI\\SoundInfo\\Dialogue" + group + "Base.slk");
		}
		for (final String key : dialogue.keySet()) {
			final Element row = dialogue.get(key);
			final Label label = new Label(row);
			this.labels.put(key.toLowerCase(Locale.US), label);
			// A few rows have a misspelt label (HPitLordPitLordYesYes1); the acknowledgement table names them by their
			// facial animation label, which is the label as it should be.
			final String facialLabel = row.getField("FacialAnimationLabel");
			if (!facialLabel.isEmpty() && (dialogue.get(facialLabel) == null)) {
				this.labels.put(facialLabel.toLowerCase(Locale.US), label);
			}
		}
	}

	/** The label a sound table names in place of a file; null when the name is none. */
	public Label get(final String name) {
		return name.indexOf('.') == -1 ? this.labels.get(name.toLowerCase(Locale.US)) : null;
	}

	/**
	 * Puts the files of the dialogue labels in place of the labels of a sound table.
	 *
	 * @param hdLook whether the labels of the HD look alone are heard
	 */
	void resolve(final DataTable soundTable, final boolean hdLook) {
		if (this.labels.isEmpty()) {
			return;
		}
		for (final String key : soundTable.keySet()) {
			final Element row = soundTable.get(key);
			final String directoryBase = row.getField("DirectoryBase");
			if (!directoryBase.isEmpty() && !"_".equals(directoryBase)) {
				continue;
			}
			final List<String> fileNames = new ArrayList<>();
			boolean resolved = false;
			for (final String name : row.getField("FileNames").split(",")) {
				final Label label = get(name.trim());
				if (label == null) {
					fileNames.add(name.trim());
					continue;
				}
				resolved = true;
				if (!label.hdOnly || hdLook) {
					final int extension = label.path.lastIndexOf('.');
					fileNames.add(extension == -1 ? label.path : label.path.substring(0, extension));
				}
			}
			if (resolved) {
				if (fileNames.isEmpty()) {
					fileNames.add("");
				}
				row.setField("DirectoryBase", "");
				row.setField("FileNames", fileNames);
			}
		}
	}
}
