package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.common.FetchDataTypeName;
import com.etheller.warsmash.common.LoadGenericCallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.MappedData;
import com.etheller.warsmash.util.MappedDataRow;
import com.etheller.warsmash.viewer5.GenericResource;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.handlers.EmitterObject;
import com.etheller.warsmash.viewer5.handlers.w3x.DialogueLabels;
import com.etheller.warsmash.viewer5.handlers.w3x.SharedSounds;
import com.etheller.warsmash.viewer5.handlers.w3x.SoundLabelFiles;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundLabelParams;
import com.hiveworkshop.rms.parsers.mdlx.MdlxEventObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;

public class EventObjectEmitterObject extends GenericObject implements EmitterObject {
	private static final class LoadGenericSoundCallback implements LoadGenericCallback {
		private final DataSource dataSource;
		private final String filename;

		public LoadGenericSoundCallback(final DataSource dataSource, final String filename) {
			this.dataSource = dataSource;
			this.filename = filename;
		}

		@Override
		public Object call(final InputStream data) {
			// The handle names the file as a prefetch of it does (see prefetchSounds), so that a sound decoded ahead is
			// taken over; the stream given is then not opened.
			return new EventObjectSound(DataSourceFileHandle.ofResolved(this.dataSource, this.filename),
					new SoundFileHandle(this.dataSource, this.filename, data));
		}
	}

	/**
	 * A sound file named as {@link DataSourceFileHandle} names it. The first read takes the stream the viewer gave;
	 * a backend that has to convert the file reads it again, and gets it from the data source.
	 */
	static final class SoundFileHandle extends FileHandle {
		private final DataSourceFileHandle named;
		private InputStream data;

		SoundFileHandle(final DataSource dataSource, final String filename, final InputStream data) {
			this(DataSourceFileHandle.ofResolved(dataSource, filename), data);
		}

		private SoundFileHandle(final DataSourceFileHandle named, final InputStream data) {
			super(named.file());
			this.named = named;
			this.data = data;
		}

		@Override
		public String path() {
			return this.named.path();
		}

		@Override
		public InputStream read() {
			final InputStream given = this.data;
			if (given == null) {
				return this.named.read();
			}
			this.data = null;
			return given;
		}
	}

	private static final LoadGenericCallback mappedDataCallback = new LoadGenericCallback() {

		@Override
		public Object call(final InputStream data) {
			if (data == null) {
				return new MappedData();
			}
			final StringBuilder stringBuilder = new StringBuilder();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(data, "utf-8"))) {
				String line;
				while ((line = reader.readLine()) != null) {
					stringBuilder.append(line);
					stringBuilder.append("\n");
				}
			}
			catch (final UnsupportedEncodingException e) {
				throw new RuntimeException(e);
			}
			catch (final IOException e) {
				throw new RuntimeException(e);
			}
			return new MappedData(stringBuilder.toString());
		}
	};

	private int geometryEmitterType = -1;
	public final String type;
	private final String id;
	public final long[] keyFrames;
	private long globalSequence = -1;
	private final long[] defval = { 1 };
	public MdxModel internalModel;
	public Texture internalTexture;
	public float[][] colors;
	public float[] intervalTimes;
	public float scale;
	public int columns;
	public int rows;
	public float lifeSpan;
	public int blendSrc;
	public int blendDst;
	public float[][] intervals;
	public float distanceCutoff;
	private float maxDistance;
	public float minDistance;
	public float pitch;
	public float pitchVariance;
	public float volume;
	public int channel;
	public boolean footprint;
	final List<EventObjectSound> decodedBuffers = new ArrayList<>();
	/**
	 * If this is an SPL/UBR emitter object, ok will be set to true if the tables
	 * are loaded.
	 * <p>
	 * This is because, like the other geometry emitters, it is fine to use them
	 * even if the textures don't load.
	 * <p>
	 * The particles will simply be black.
	 */
	private boolean ok = false;
	private boolean soundsByEventCode;

	public EventObjectEmitterObject(final MdxModel model, final MdlxEventObject eventObject, final int index) {
		super(model, eventObject, index);

		final ModelViewer viewer = model.viewer;
		final String name = eventObject.getName();
		// Custom maps carry event objects with names shorter than type + key; they match no table row.
		final String type = name.substring(0, Math.min(name.length(), 3));
		// The table key is four characters; models number repeated events after it (SNDxDBSP01, FPTxFPR02).
		final String id = name.length() > 4 ? name.substring(4, Math.min(name.length(), 8)) : "";

		// Same thing
		if ("FPT".equals(type)) {
			this.geometryEmitterType = GeometryEmitterFuncs.EMITTER_SPLAT;
		}
		else if ("SPL".equals(type)) {
			this.geometryEmitterType = GeometryEmitterFuncs.EMITTER_SPLAT;
		}
		else if ("UBR".equals(type)) {
			this.geometryEmitterType = GeometryEmitterFuncs.EMITTER_UBERSPLAT;
		}
		else if ("SPN".equals(type)) {
			this.geometryEmitterType = GeometryEmitterFuncs.EMITTER_SPN;
		}

		this.type = type;
		this.id = id;
		this.keyFrames = eventObject.getKeyFrames();

		final int globalSequenceId = eventObject.getGlobalSequenceId();
		if ((globalSequenceId >= 0) && (globalSequenceId < model.getGlobalSequences().size())) {
			this.globalSequence = model.getGlobalSequences().get(globalSequenceId);
		}

		final List<GenericResource> tables = new ArrayList<>();
		final PathSolver pathSolver = model.pathSolver;
		final Object solverParams = model.solverParams;

		if ("SPN".equals(type)) {
			tables.add(viewer.loadGeneric(pathSolver.solve("Splats\\SpawnData.slk", solverParams).finalSrc,
					FetchDataTypeName.SLK, mappedDataCallback));
			tables.add(viewer.loadGeneric(pathSolver.solve("Splats\\SplatData.slk", solverParams).finalSrc,
					FetchDataTypeName.SLK, mappedDataCallback));
		}
		else if ("SPL".equals(type)) {
			tables.add(viewer.loadGeneric(pathSolver.solve("Splats\\SplatData.slk", solverParams).finalSrc,
					FetchDataTypeName.SLK, mappedDataCallback));
		}
		else if ("FPT".equals(type)) {
			tables.add(viewer.loadGeneric(pathSolver.solve("Splats\\SplatData.slk", solverParams).finalSrc,
					FetchDataTypeName.SLK, mappedDataCallback));
		}
		else if ("UBR".equals(type)) {
			tables.add(viewer.loadGeneric(pathSolver.solve("Splats\\UberSplatData.slk", solverParams).finalSrc,
					FetchDataTypeName.SLK, mappedDataCallback));
		}
		else if ("SND".equals(type)) {
			this.soundsByEventCode = soundTables(viewer, pathSolver, solverParams, tables);
		}
		else {
			// Units\Critters\BlackStagMale\BlackStagMale.mdx has an event object named
			// "Point01".
			return;
		}

		// TODO I am scrapping some async stuff with promises here from the JS and
		// calling load
		load(tables);
	}

	/**
	 * Loads the tables of the sound events into the list.
	 *
	 * @return whether the sounds are keyed by the event code: 2.0 and later data have no AnimLookups table, and their
	 *         AnimSounds table is keyed by the event code, whatever the model's version
	 */
	private static boolean soundTables(final ModelViewer viewer, final PathSolver pathSolver, final Object solverParams,
			final List<GenericResource> tables) {
		final String animLookups = pathSolver.solve("UI\\SoundInfo\\AnimLookups.slk", solverParams).finalSrc;
		final boolean byEventCode = !viewer.dataSource.has(animLookups);
		if (!byEventCode) {
			tables.add(viewer.loadGeneric(animLookups, FetchDataTypeName.SLK, mappedDataCallback));
		}
		tables.add(viewer.loadGeneric(pathSolver.solve("UI\\SoundInfo\\AnimSounds.slk", solverParams).finalSrc,
				FetchDataTypeName.SLK, mappedDataCallback));
		return byEventCode;
	}

	/** The sound a row of AnimLookups names; null when the row is without a label or the table of the sounds is damaged. */
	private static MappedDataRow labelledSound(final MappedDataRow row, final List<GenericResource> tables) {
		final MappedData animSounds = (MappedData) tables.get(1).data;
		final String label = text(row, "SoundLabel");
		return (animSounds == null) || (label == null) ? null : animSounds.getRow(label);
	}

	/** A cell as text: one without its quotes reads as a number. */
	private static String text(final MappedDataRow row, final String name) {
		final Object value = row.get(name);
		return value == null ? null : value.toString();
	}

	/** The files of a row of the AnimSounds table; some Reforged rows have none. */
	private static String[] soundFileNames(final MappedDataRow animSoundsRow) {
		final Object fileNamesValue = animSoundsRow.get("FileNames");
		return (fileNamesValue instanceof String) && !"_".equals(fileNamesValue)
				? SoundLabelFiles.names((String) fileNamesValue)
				: new String[0];
	}

	/** The dialogue label a row of the AnimSounds table names in place of a file; null when the name is a file. */
	private static DialogueLabels.Label dialogueLabel(final ModelViewer viewer, final MappedDataRow animSoundsRow,
			final String fileName) {
		return hasFolder(animSoundsRow) || (fileName.indexOf('.') != -1) ? null
				: viewer.getDialogueLabels().get(fileName);
	}

	private static boolean hasFolder(final MappedDataRow animSoundsRow) {
		final String directoryBase = text(animSoundsRow, "DirectoryBase");
		return (directoryBase != null) && !directoryBase.isEmpty() && !"_".equals(directoryBase);
	}

	/**
	 * The paths of the files of a row of the AnimSounds table, before the path solver and the sound formats; without
	 * those of the HD look in another one.
	 */
	private static List<String> soundFilePaths(final ModelViewer viewer, final MappedDataRow animSoundsRow) {
		final List<String> paths = new ArrayList<>();
		for (final String fileName : soundFileNames(animSoundsRow)) {
			final DialogueLabels.Label label = dialogueLabel(viewer, animSoundsRow, fileName);
			if ((label != null) && label.isHdOnly() && !viewer.isHdGraphics()) {
				continue;
			}
			String path = label != null ? label.getPath()
					: hasFolder(animSoundsRow) ? SoundLabelFiles.path(text(animSoundsRow, "DirectoryBase"), fileName)
							: fileName;
			path = path.trim();
			paths.add(DataSourceFileHandle.isSoundPath(path) ? path : path + ".wav");
		}
		return paths;
	}

	/**
	 * The row with what it leaves out taken from the first dialogue label it names. Its distances go together, as a row
	 * without a cutoff carries as far as its largest distance.
	 */
	private static MappedDataRow withLabelValues(final ModelViewer viewer, final MappedDataRow animSoundsRow) {
		DialogueLabels.Label label = null;
		for (final String fileName : soundFileNames(animSoundsRow)) {
			label = dialogueLabel(viewer, animSoundsRow, fileName);
			if (label != null) {
				break;
			}
		}
		if (label == null) {
			return animSoundsRow;
		}
		final MappedDataRow row = new MappedDataRow();
		row.putAll(animSoundsRow);
		putMissing(row, "Volume", label, 127f);
		putMissing(row, "Pitch", label, 1f);
		putMissing(row, "PitchVariance", label, null);
		putMissing(row, "Channel", label, null);
		if (!(row.get("MaxDistance") instanceof Number)) {
			putMissing(row, "MinDistance", label, null);
			putMissing(row, "MaxDistance", label, null);
			putMissing(row, "DistanceCutoff", label, null);
		}
		final String flags = text(row, "Flags");
		if ((flags == null) || flags.isEmpty() || "_".equals(flags)) {
			row.put("Flags", label.getFlags());
		}
		return row;
	}

	private static void putMissing(final MappedDataRow row, final String column, final DialogueLabels.Label label,
			final Float unset) {
		if (!(row.get(column) instanceof Number)) {
			final Float value = label.getValue(column);
			row.put(column, value != null ? value : unset);
		}
	}

	/**
	 * Starts decoding the sound files an event object of a model plays where the audio backend does that off the game
	 * thread (see {@link com.etheller.warsmash.viewer5.gl.AudioExtension#prefetchSound}), so that making the event
	 * object later, as the model is built, finds them decoded. Files already loaded, or already started (in the set),
	 * are left out.
	 */
	static void prefetchSounds(final MdxModel model, final MdlxEventObject eventObject, final Set<String> started) {
		final ModelViewer viewer = model.viewer;
		final String name = eventObject.getName();
		if (!viewer.audioEnabled || (name.length() < 4) || !"SND".equals(name.substring(0, 3))) {
			return;
		}
		final String id = name.substring(4, Math.min(name.length(), 8));
		final List<GenericResource> tables = new ArrayList<>();
		final boolean byEventCode = soundTables(viewer, model.pathSolver, model.solverParams, tables);
		final MappedData firstTable = (MappedData) tables.get(0).data;
		if (firstTable == null) {
			return;
		}
		final MappedDataRow row = firstTable.getRow(id.trim());
		if (row == null) {
			return;
		}
		MappedDataRow animSoundsRow = row;
		if (!byEventCode) {
			animSoundsRow = labelledSound(row, tables);
		}
		if (animSoundsRow == null) {
			return;
		}
		for (final String path : soundFilePaths(viewer, animSoundsRow)) {
			try {
				final String pathString = DataSourceFileHandle.resolveSoundPath(viewer.dataSource,
						model.pathSolver.solve(path, model.solverParams).finalSrc);
				if (!viewer.has(pathString) && started.add(pathString)) {
					final FileHandle handle = DataSourceFileHandle.ofResolved(viewer.dataSource, pathString);
					SharedSounds.file(handle).prefetch(handle);
				}
			}
			catch (final RuntimeException e) {
				// left to the event object, which reports it
			}
		}
	}

	/**
	 * The game never reads the blend mode of an ubersplat: it lays every one over the ground by its alpha, so the
	 * dark cracks of a row marked additive stay dark. A splat or footprint does take the mode of its row.
	 */
	static int[] splatBlendModes(final String type, final int blendMode) {
		return "UBR".equals(type) ? FilterMode.BLEND
				: FilterMode.emitterFilterMode(MdlxParticleEmitter2.FilterMode.fromId(blendMode));
	}

	static float pitchVariance(final MappedDataRow row) {
		final Object flags = row.get("Flags");
		final Object variance = row.get("PitchVariance");
		return (flags instanceof String) && (variance instanceof Number)
				? SoundLabelParams.pitchVariance((String) flags, ((Number) variance).floatValue())
				: 0f;
	}

	/** A cell without a number is 0: Reforged's tables put "_" in one that takes the default. */
	static float getFloat(final MappedDataRow row, final String name) {
		final Object x = row.get(name);
		return x instanceof Number ? ((Number) x).floatValue() : 0;
	}

	/** How far a sound carries: its cutoff, or its largest distance when the table gives none. */
	static float distanceCutoff(final MappedDataRow row) {
		return row.get("DistanceCutoff") instanceof Number ? getFloat(row, "DistanceCutoff")
				: getFloat(row, "MaxDistance");
	}

	/**
	 * The game keeps each channel of a splat colour in one byte, so the 256 some rows hold is 0: the orange rune of
	 * Flame Strike is therefore never seen, only the green one.
	 */
	static float colorByte(final float value) {
		return ((int) value) & 0xFF;
	}

	static int getInt(final MappedDataRow row, final String name) {
		final Object x = row.get(name);
		return x instanceof Number ? ((Number) x).intValue() : 0;
	}

	private void load(final List<GenericResource> tables) {
		final MappedData firstTable = (MappedData) tables.get(0).data;
		if (firstTable == null) {
			return;
		}
		final MappedDataRow row = firstTable.getRow(this.id.trim());

		if (row != null) {
			final MdxModel model = this.model;
			final ModelViewer viewer = model.viewer;
			final PathSolver pathSolver = model.pathSolver;

			if ("SPN".equals(this.type)) {
				// While the game goes on, the spawned model is read and built a few units a frame like an attachment's,
				// before the instances of the model that spawns it load; until then nothing is spawned.
				final boolean deferBefore = viewer.setDeferModelLoads(viewer.isDeferModelTextures());
				try {
					this.internalModel = War3MapViewer.loadModelMdx(viewer.dataSource, viewer, text(row, "Model"),
							pathSolver, model.solverParams);
				}
				finally {
					viewer.setDeferModelLoads(deferBefore);
				}
			}
			else if ("SPL".equals(this.type) || "FPT".equals(this.type) || "UBR".equals(this.type)) {
				final String texturesExt = (model.reforged && false) ? ".dds" : ".blp";

				this.internalTexture = (Texture) viewer.load(ImageUtils.tableTexturePath(row.get("Dir"), row.get("file")) + texturesExt,
						pathSolver, model.solverParams);

				this.scale = getFloat(row, "Scale");
				this.colors = new float[][] {
						{ colorByte(getFloat(row, "StartR")), colorByte(getFloat(row, "StartG")), colorByte(getFloat(row, "StartB")),
								colorByte(getFloat(row, "StartA")) },
						{ colorByte(getFloat(row, "MiddleR")), colorByte(getFloat(row, "MiddleG")), colorByte(getFloat(row, "MiddleB")),
								colorByte(getFloat(row, "MiddleA")) },
						{ colorByte(getFloat(row, "EndR")), colorByte(getFloat(row, "EndG")), colorByte(getFloat(row, "EndB")),
								colorByte(getFloat(row, "EndA")) } };

				if ("SPL".equals(this.type) || "FPT".equals(this.type)) {
					this.footprint = "FPT".equals(this.type);
					this.columns = Math.max(1, getInt(row, "Columns"));
					this.rows = Math.max(1, getInt(row, "Rows"));
					this.lifeSpan = getFloat(row, "Lifespan") + getFloat(row, "Decay");
					this.intervalTimes = new float[] { getFloat(row, "Lifespan"), getFloat(row, "Decay") };
					this.intervals = new float[][] {
							{ getFloat(row, "UVLifespanStart"), getFloat(row, "UVLifespanEnd"),
									getFloat(row, "LifespanRepeat") },
							{ getFloat(row, "UVDecayStart"), getFloat(row, "UVDecayEnd"),
									getFloat(row, "DecayRepeat") }, };
				}
				else {
					this.columns = 1;
					this.rows = 1;
					this.lifeSpan = getFloat(row, "BirthTime") + getFloat(row, "PauseTime") + getFloat(row, "Decay");
					this.intervalTimes = new float[] { getFloat(row, "BirthTime"), getFloat(row, "PauseTime"),
							getFloat(row, "Decay") };
				}

				final int[] blendModes = splatBlendModes(this.type, getInt(row, "BlendMode"));

				this.blendSrc = blendModes[0];
				this.blendDst = blendModes[1];

				this.ok = true;
			}
			else if ("SND".equals(this.type)) {
				// Only load sounds if audio is enabled.
				// This is mostly to save on bandwidth and loading time, especially when loading
				// full maps.
				if (viewer.audioEnabled) {

					MappedDataRow animSoundsRow;
					if (this.soundsByEventCode) {
						animSoundsRow = row;
					}
					else {
						animSoundsRow = labelledSound(row, tables);
					}

					if (animSoundsRow != null) {
						final List<String> paths = soundFilePaths(viewer, animSoundsRow);
						animSoundsRow = withLabelValues(viewer, animSoundsRow);
						this.maxDistance = getFloat(animSoundsRow, "MaxDistance");
						this.distanceCutoff = distanceCutoff(animSoundsRow);
						this.minDistance = getFloat(animSoundsRow, "MinDistance");
						this.pitch = getFloat(animSoundsRow, "Pitch");
						this.pitchVariance = pitchVariance(animSoundsRow);
						this.volume = getFloat(animSoundsRow, "Volume") / 127f;
						this.channel = (int) getFloat(animSoundsRow, "Channel");

						final GenericResource[] resources = new GenericResource[paths.size()];
						for (int i = 0; i < resources.length; i++) {
							final String path = paths.get(i);
							try {
								final String pathString = DataSourceFileHandle.resolveSoundPath(viewer.dataSource,
										pathSolver.solve(path, model.solverParams).finalSrc);
								final GenericResource genericResource = viewer.loadGeneric(pathString,
										FetchDataTypeName.ARRAY_BUFFER,
										new LoadGenericSoundCallback(viewer.dataSource, pathString));
								if (genericResource.data == null) {
									// a file that is not there never comes to the callback
									DataErrors.report(DataErrors.MISSING_SOUND, pathString,
											"Warning: missing sound file: " + pathString);
								}
								resources[i] = genericResource;
							}
							catch (final Exception exc) {
								DataErrors.record(DataErrors.MISSING_SOUND, path);
								Log.error("Failed to load sound: " + path);
								Log.error(exc);
							}
						}

						// TODO JS async removed
						for (final GenericResource resource : resources) {
							if ((resource != null) && (resource.data != null)) {
								this.decodedBuffers.add((EventObjectSound) resource.data);
							}
						}
						this.ok = true;
					}
				}
			}
			else {
				DataErrors.report(DataErrors.UNKNOWN_ID, "event object " + this.type + this.id,
						"Unknown event object type: " + this.type + this.id);
			}
		}
		else if ("SPN".equals(this.type)) {
			if (!isSplatCode(tables) && !this.model.reforged) {
				// A spawn the spawn and splat tables of the game and of the map do not define spawns nothing in the
				// original either; maps ship models whose events name codes of tools or of other games.
				Log.info("Model " + this.model.fetchUrl + ": event object " + this.type + this.id
						+ " names no row of the spawn or splat tables; nothing is spawned");
			}
		}
		else if (!"SND".equals(this.type)) {
			// (A sound event with no row in the sound tables plays nothing in the original either: models name codes
			// that neither the 1.29 nor the 2.0 table has, so it is no warning. The same holds for the footprints
			// and splats: the Seal's "FPTxSER1" names a row no version of the table has.)
			Log.info("Model " + this.model.fetchUrl + ": event object " + this.type + this.id
					+ " names no row of the splat tables; nothing is drawn");
		}
	}

	/**
	 * Blizzard's own models name a few splat codes as spawns (the Dryad's SPNxEBL0); the spawn table has no such row in
	 * any version, so nothing is spawned for them, as in the original. The 2.0 models (the HD and DE packages) name some
	 * eighty more, such as the undead buildings' SPNxUDBO, that the tables of the installed game lack as well.
	 */
	private boolean isSplatCode(final List<GenericResource> tables) {
		final MappedData splats = tables.size() > 1 ? (MappedData) tables.get(1).data : null;
		return (splats != null) && (splats.getRow(this.id.trim()) != null);
	}

	public int getValue(final long[] out, final MdxComplexInstance instance) {
		if (this.globalSequence != -1) {

			// one of length 0 stays at its start, as it does for the timelines
			return getValueAtTime(out, this.globalSequence == 0 ? 0 : instance.counter % this.globalSequence, 0,
					this.globalSequence);
		}
		else if (instance.sequence != -1) {
			final long[] interval = this.model.getSequences().get(instance.sequence).getInterval();

			return getValueAtTime(out, instance.frame, interval[0], interval[1]);
		}
		else {
			out[0] = this.defval[0];

			return -1;
		}
	}

	public int getValueAtTime(final long[] out, final long frame, final long start, final long end) {
		if ((frame >= start) && (frame <= end)) {
			for (int i = this.keyFrames.length - 1; i > -1; i--) {
				if (this.keyFrames[i] < start) {
					out[0] = 0;

					return -1;
				}
				else if (this.keyFrames[i] <= frame) {
					out[0] = 1;

					return i;
				}
			}
		}

		out[0] = 0;

		return -1;
	}

	@Override
	public boolean ok() {
		final MdxModel internalModel = this.internalModel;
		return internalModel != null ? internalModel.ok : this.ok;
	}

	@Override
	public int getGeometryEmitterType() {
		return this.geometryEmitterType;
	}
}
