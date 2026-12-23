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
			if (data != null) {
				// The handle names the file as a prefetch of it does (see prefetchSounds), so that a sound decoded
				// ahead is taken over; the stream given is then not opened.
				return new EventObjectSound(DataSourceFileHandle.ofResolved(this.dataSource, this.filename),
						new SoundFileHandle(this.dataSource, this.filename, data));
			}
			else {
				DataErrors.report(DataErrors.MISSING_SOUND, this.filename, "Warning: missing sound file: " + this.filename);
				return null;
			}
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

	/** The path of a file of a row of the AnimSounds table, before the path solver and the sound formats. */
	private static String soundFilePath(final MappedDataRow animSoundsRow, final String fileName) {
		final String directoryBase = text(animSoundsRow, "DirectoryBase");
		String path;
		if ((directoryBase != null) && !"_".equals(directoryBase)) {
			path = SoundLabelFiles.path(directoryBase, fileName);
		}
		else {
			path = fileName;
		}
		path = path.trim();
		if (!DataSourceFileHandle.isSoundPath(path)) {
			// 2.0 and later tables also give a few sounds as a bare name (PeasantDeath1).
			path = path + ".wav";
		}
		return path;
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
		for (final String fileName : soundFileNames(animSoundsRow)) {
			try {
				final String pathString = DataSourceFileHandle.resolveSoundPath(viewer.dataSource,
						model.pathSolver.solve(soundFilePath(animSoundsRow, fileName), model.solverParams).finalSrc);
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
						{ getFloat(row, "StartR"), getFloat(row, "StartG"), getFloat(row, "StartB"),
								getFloat(row, "StartA") },
						{ getFloat(row, "MiddleR"), getFloat(row, "MiddleG"), getFloat(row, "MiddleB"),
								getFloat(row, "MiddleA") },
						{ getFloat(row, "EndR"), getFloat(row, "EndG"), getFloat(row, "EndB"),
								getFloat(row, "EndA") } };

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

				final int[] blendModes = FilterMode
						.emitterFilterMode(MdlxParticleEmitter2.FilterMode.fromId(getInt(row, "BlendMode")));

				this.blendSrc = blendModes[0];
				this.blendDst = blendModes[1];

				this.ok = true;
			}
			else if ("SND".equals(this.type)) {
				// Only load sounds if audio is enabled.
				// This is mostly to save on bandwidth and loading time, especially when loading
				// full maps.
				if (viewer.audioEnabled) {

					final MappedDataRow animSoundsRow;
					if (this.soundsByEventCode) {
						animSoundsRow = row;
					}
					else {
						animSoundsRow = labelledSound(row, tables);
					}

					if (animSoundsRow != null) {
						this.maxDistance = getFloat(animSoundsRow, "MaxDistance");
						this.distanceCutoff = distanceCutoff(animSoundsRow);
						this.minDistance = getFloat(animSoundsRow, "MinDistance");
						this.pitch = getFloat(animSoundsRow, "Pitch");
						this.pitchVariance = pitchVariance(animSoundsRow);
						this.volume = getFloat(animSoundsRow, "Volume") / 127f;
						this.channel = (int) getFloat(animSoundsRow, "Channel");

						final String[] fileNames = soundFileNames(animSoundsRow);
						final GenericResource[] resources = new GenericResource[fileNames.length];
						for (int i = 0; i < fileNames.length; i++) {
							final String path = soundFilePath(animSoundsRow, fileNames[i]);
							try {
								final String pathString = DataSourceFileHandle.resolveSoundPath(viewer.dataSource,
										pathSolver.solve(path, model.solverParams).finalSrc);
								final GenericResource genericResource = viewer.loadGeneric(pathString,
										FetchDataTypeName.ARRAY_BUFFER,
										new LoadGenericSoundCallback(viewer.dataSource, pathString));
								if (genericResource == null) {
									Log.warn("Null sound: " + fileNames[i]);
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
				Log.warn("Unknown event object type: " + this.type + this.id);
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
