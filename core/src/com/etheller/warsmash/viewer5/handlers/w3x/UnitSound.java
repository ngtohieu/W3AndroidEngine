package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.AudioBufferSource;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.AudioPanner;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundFileDuration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundLabelParams;

public final class UnitSound {
	private static final UnitSound SILENT = new UnitSound(null, 0, 0, 0, 0, 0, 0, false);

	// Decoding every sound of a unit type when its first unit appeared held up the start of a game for seconds, so a
	// sound is decoded when it is first played, unless a map's loading decoded it ahead (preload).
	private final DataSource dataSource;
	private final List<String> soundPaths = new ArrayList<>();
	private final List<Sound> sounds = new ArrayList<>();
	// Finding the file a path plays is a lookup in every data source, so it is done once for a prefetch and its play.
	private final List<FileHandle> handles = new ArrayList<>();
	private final List<Float> durations = new ArrayList<>();
	// The lengths being read off this thread, by file index.
	private final Map<Integer, Future<Float>> durationsRead = new HashMap<>();
	// A sound device has a few dozen voices, which this many plays of one file would not leave to the rest.
	private static final int MAX_SIMULTANEOUS_PLAYS = 6;
	private static final int MAX_LINE_REDRAWS = 10;
	private static final int MAX_TRACKED_VOICES = 64;
	private final List<PlayLimit> limits = new ArrayList<>();
	// The decoded files, which other labels may name too, by file index.
	private final Map<Integer, SharedSounds.File> files = new HashMap<>();
	// What this label started and may still sound, for a stop that leaves other labels' plays of the same file alone.
	private final List<Voice> voices = new ArrayList<>();
	// The plays that wait for the sound of a file to be decoded, by file index.
	private final Map<Integer, List<Runnable>> waitingPlays = new HashMap<>();
	// When the sound of a file was made or its last play ends, by file index; a loop's end is not known.
	private final Map<Integer, Long> usedUntilMillis = new HashMap<>();
	// The file names as the label has them: a duration is read from the data without graphics packages, so scripts
	// wait the same time with every graphics set.
	private final List<String> labelPaths = new ArrayList<>();
	// Finding the files of every sound of a unit type took most of the frame its first unit appeared in (dozens of
	// lookups in every data source per type), so the files are found when the sound is first asked for.
	private String[] unresolvedFiles;
	private final float volume;
	private final float pitch;
	private final float pitchVariance;
	private final float minDistance;
	private final float maxDistance;
	private final float distanceCutoff;
	private final boolean looping;
	private int channel;
	private boolean wants3D = true;

	private Sound lastPlayedSound;
	private int lastPlayedIndex;
	// The line a unit said last, noted when it is asked for: its file may still be decoding.
	private int lastLine = -1;

	public static UnitSound create(final DataSource dataSource, final DataTable unitAckSounds, final String soundName,
			final String soundType) {
		final Element row = unitAckSounds.get(soundName + soundType);
		if (row == null) {
			return SILENT;
		}
		final String fileNames = row.hasFieldValue("FileNames") ? row.getField("FileNames") : "";
		final String directoryBase = row.hasFieldValue("DirectoryBase") ? row.getField("DirectoryBase") : "";
		final float volume = row.getFieldFloatValue("Volume") / 127f;
		final float pitch = row.getFieldFloatValue("Pitch");
		final float minDistance = row.getFieldFloatValue("MinDistance");
		final float maxDistance = row.getFieldFloatValue("MaxDistance");
		// Reforged leaves the cutoff of unit responses blank, which means none beyond the maximum distance.
		final float distanceCutoff = row.hasFieldValue("DistanceCutoff") ? row.getFieldFloatValue("DistanceCutoff")
				: maxDistance;
		final String[] flags = row.getField("Flags").split("[,|]");
		boolean looping = false;
		boolean wants3D = false;
		for (final String flag : flags) {
			final String trimmedFlag = flag.trim();
			if ("LOOPING".equals(trimmedFlag)) {
				looping = true;
			}
			else if ("WANT3D".equals(trimmedFlag)) {
				wants3D = true;
			}
		}
		final float pitchVariance = SoundLabelParams.pitchVariance(row.getField("Flags"),
				row.getFieldFloatValue("PitchVariance"));
		final UnitSound sound = new UnitSound(dataSource, volume, pitch, pitchVariance, minDistance, maxDistance,
				distanceCutoff, looping);
		sound.channel = row.getFieldValue("Channel");
		sound.wants3D = wants3D;
		final String[] files = SoundLabelFiles.names(fileNames);
		for (int i = 0; i < files.length; i++) {
			files[i] = SoundLabelFiles.path(directoryBase, files[i]);
		}
		sound.unresolvedFiles = files;
		return sound;
	}

	private void resolveFiles() {
		final String[] files = this.unresolvedFiles;
		if (files == null) {
			return;
		}
		this.unresolvedFiles = null;
		String firstMissing = null;
		for (final String labelPath : files) {
			final String resolvedPath = resolveSoundPath(this.dataSource, labelPath);
			if (this.dataSource.has(resolvedPath)) {
				this.soundPaths.add(resolvedPath);
				this.sounds.add(null);
				this.handles.add(null);
				this.durations.add(null);
				this.labelPaths.add(labelPath);
			}
			else if (!labelPath.endsWith("\\") && !labelPath.isEmpty() && (firstMissing == null)) {
				firstMissing = resolvedPath;
			}
		}
		// A set that still plays something is no problem: Blizzard's own sets name files that no folder holds (the
		// Blizzard spell's "BlizzardBlizzardTarget2"), and the game plays the others.
		if ((firstMissing != null) && this.sounds.isEmpty()) {
			DataErrors.report(DataErrors.MISSING_SOUND, firstMissing, "Sound file not found: " + firstMissing);
		}
	}

	/** The number of files the sound plays one of. */
	private int fileCount() {
		resolveFiles();
		return this.sounds.size();
	}

	private static String resolveSoundPath(final DataSource dataSource, final String filePath) {
		return DataSourceFileHandle.resolveSoundPath(dataSource, AssetPathFallback.withExtension(filePath, ".wav"));
	}

	private FileHandle handle(final int index) {
		FileHandle handle = this.handles.get(index);
		if (handle == null) {
			handle = new DataSourceFileHandle(this.dataSource, this.soundPaths.get(index));
			this.handles.set(index, handle);
		}
		return handle;
	}

	private SharedSounds.File file(final int index) {
		return this.files.computeIfAbsent(index, key -> SharedSounds.file(handle(index)));
	}

	private Sound getSound(final int index) {
		Sound sound = this.sounds.get(index);
		if (sound == null) {
			final long start = PerfStats.ENABLED ? System.nanoTime() : 0;
			try {
				sound = file(index).hold(handle(index));
				if (PerfStats.ENABLED) {
					PerfStats.loaded(this.soundPaths.get(index), System.nanoTime() - start);
				}
			}
			catch (final Exception exc) {
				Log.error(exc);
				return null;
			}
			setSound(index, sound);
		}
		return sound;
	}

	private void setSound(final int index, final Sound sound) {
		this.sounds.set(index, sound);
		this.usedUntilMillis.put(index, TimeUtils.millis());
	}

	/**
	 * Lets go of the sounds that were not played for this long, for a system short of memory. The next play of one
	 * waits for its file to be read, as the first did.
	 *
	 * @return how many are gone, which those of files that another label still holds are not
	 */
	public int releaseUnplayedFor(final long idleMillis) {
		final long before = TimeUtils.millis() - idleMillis;
		int released = 0;
		for (int i = 0; i < this.sounds.size(); i++) {
			final Sound sound = this.sounds.get(i);
			if ((sound == null) || (this.usedUntilMillis.get(i) > before)) {
				continue;
			}
			this.sounds.set(i, null);
			// so that it is read ahead again before its next play
			this.handles.set(i, null);
			if (this.lastPlayedSound == sound) {
				this.lastPlayedSound = null;
			}
			if (this.files.remove(i).letGo()) {
				released++;
			}
		}
		return released;
	}

	/** Whether the sound of the file at the index is made, so that a play of it needs no waiting. */
	public boolean isMade(final int index) {
		resolveFiles();
		return this.sounds.get(index) != null;
	}

	/**
	 * Has the sound of the file at the index made off this thread, and runs the callback once it is.
	 *
	 * @return false when that cannot be done, so that the play makes the sound itself
	 */
	public boolean makeLater(final int index, final Runnable made) {
		resolveFiles();
		return decodeLater(index, made);
	}

	/**
	 * Decodes every file of this sound ahead of its first play. Where the backend decodes on a helper thread a file
	 * not decoded yet is not waited for: it is taken when it is done, and a play before that waits for it as for any
	 * sound first played.
	 */
	public void preload() {
		for (int i = 0; i < fileCount(); i++) {
			if ((this.sounds.get(i) != null) || this.waitingPlays.containsKey(i)) {
				continue;
			}
			if (!decodeLater(i, null)) {
				getSound(i);
			}
		}
	}

	/**
	 * Starts decoding every file of this sound where a backend can do it off this thread, so that its first play
	 * finds it decoded.
	 */
	public void prefetch() {
		for (int i = 0; i < fileCount(); i++) {
			prefetch(i);
		}
	}

	/** Starts decoding one file of this sound, as {@link #prefetch()} does for all of them. */
	public void prefetch(final int index) {
		resolveFiles();
		if ((this.sounds.get(index) == null) && (this.handles.get(index) == null)) {
			file(index).prefetch(handle(index));
			// The first play needs the length too, which would be read in its frame.
			if (!readDurationLater(index)) {
				getDuration(index);
			}
		}
	}

	/**
	 * @return the file a script's sound path plays, which may have another extension than the path
	 */
	public static String resolveFilePath(final DataSource dataSource, final String filePath) {
		return DataSourceFileHandle.resolveSoundPath(dataSource, AssetPathFallback.withExtension(filePath, ".wav"));
	}

	/**
	 * @return the length in seconds of the file a script's sound path plays, 0 when there is none
	 */
	public static float fileDuration(final DataSource dataSource, final String filePath) {
		final DataSource data = dataSource.graphicsIndependent();
		return SoundFileDuration.read(data, resolveFilePath(data, filePath));
	}

	/** @return the file a script's sound path plays, null when the data has no such file */
	public static FileHandle soundFile(final DataSource dataSource, final String filePath) {
		final String resolvedPath = resolveFilePath(dataSource, filePath);
		return dataSource.has(resolvedPath)
				? DataSourceFileHandle.ofResolved(dataSource, DataSourceFileHandle.resolveSoundPath(dataSource, resolvedPath))
				: null;
	}

	/**
	 * What a script's sound path plays and how long it lasts. Each is a lookup in every data source, and the length
	 * also a read of the file, so a map's loading finds them for the paths its script names rather than its first
	 * step, which made all of a campaign's dialogue.
	 */
	public static ScriptFile scriptFile(final DataSource dataSource, final String filePath) {
		final String resolvedPath = resolveFilePath(dataSource, filePath);
		final FileHandle handle = dataSource.has(resolvedPath)
				? DataSourceFileHandle.ofResolved(dataSource,
						DataSourceFileHandle.resolveSoundPath(dataSource, resolvedPath))
				: null;
		return new ScriptFile(resolvedPath, handle, fileDuration(dataSource, filePath));
	}

	public static final class ScriptFile {
		private final String resolvedPath;
		// What the resolved path plays, null when the data has no such file.
		private final FileHandle handle;
		private final String soundKey;
		private final float duration;

		private ScriptFile(final String resolvedPath, final FileHandle handle, final float duration) {
			this.resolvedPath = resolvedPath;
			this.handle = handle;
			this.soundKey = handle == null ? resolvedPath.toLowerCase(Locale.ROOT) : SharedSounds.keyOf(handle);
			this.duration = duration;
		}

		String getResolvedPath() {
			return this.resolvedPath;
		}

		/** The file, null when the data has none. */
		FileHandle getHandle() {
			return this.handle;
		}

		/** The same for all paths that play one file. */
		String getSoundKey() {
			return this.soundKey;
		}

		/** Starts reading the file ahead of the first sound a script makes of it. */
		void prefetch() {
			if (this.handle != null) {
				SharedSounds.file(this.handle).prefetch(this.handle);
			}
		}

		/** @return the length in seconds, as {@link UnitSound#fileDuration} gives it */
		public float getDuration() {
			return this.duration;
		}
	}

	public UnitSound(final DataSource dataSource, final float volume, final float pitch, final float pitchVariation,
			final float minDistance, final float maxDistance, final float distanceCutoff, final boolean looping) {
		this.dataSource = dataSource;
		this.volume = volume;
		this.pitch = pitch;
		this.pitchVariance = pitchVariation;
		this.minDistance = minDistance;
		this.maxDistance = maxDistance;
		this.distanceCutoff = distanceCutoff;
		this.looping = looping;
	}

	/** The voice of a unit, which is silent while the local player does not see where it stands. */
	public boolean playUnitResponse(final AudioContext audioContext, final RenderUnit unit) {
		return playUnitResponse(audioContext, unit, randomLine());
	}

	/** @return a random line for a unit to say, another than the last one where chance gives one */
	public int randomLine() {
		return randomLine(fileCount(), this.lastLine, Math::random);
	}

	static int randomLine(final int count, final int last, final DoubleSupplier random) {
		if (count <= 1) {
			return 0;
		}
		int line = (int) (random.getAsDouble() * count);
		for (int i = 0; (line == last) && (i < MAX_LINE_REDRAWS); i++) {
			line = (int) (random.getAsDouble() * count);
		}
		return line;
	}

	public boolean playUnitResponse(final AudioContext audioContext, final RenderUnit unit, final int index) {
		if ((audioContext != null) && (audioContext.visibility != null)
				&& !audioContext.visibility.isHeardAt(unit.location[0], unit.location[1])) {
			return false;
		}
		return playResponse(audioContext, unit, index);
	}

	/** What the interface says about an order to a unit, in place of the unit's answer; the fog has no part in it. */
	public boolean playInterfaceResponse(final AudioContext audioContext, final RenderUnit unit) {
		return playResponse(audioContext, unit, randomLine());
	}

	private boolean playResponse(final AudioContext audioContext, final RenderUnit unit, final int index) {
		final long millisTime = TimeUtils.millis();
		if (millisTime < unit.lastUnitResponseEndTimeMillis) {
			return false;
		}
		this.lastLine = index;
		if (play(audioContext, unit.location[0], unit.location[1], unit.location[2], index) != -1) {
			final float duration = getDuration(this.lastPlayedIndex);
			unit.lastUnitResponseEndTimeMillis = millisTime + (long) (1000 * duration);
			return true;
		}
		return false;
	}

	public long play(final AudioContext audioContext, final float x, final float y, final float z,
			final boolean loopOverride) {
		return play(audioContext, x, y, z, (int) (Math.random() * fileCount()), loopOverride);
	}

	public long play(final AudioContext audioContext, final float x, final float y, final float z) {
		return play(audioContext, x, y, z, (int) (Math.random() * fileCount()));
	}

	public long play(final AudioContext audioContext, final float x, final float y, final float z, final int index) {
		return play(audioContext, x, y, z, index, null);
	}

	public long play(final AudioContext audioContext, final float x, final float y, final float z, final int index,
			final Boolean loopOverride) {
		return play(audioContext, x, y, z, index, loopOverride, null);
	}

	/**
	 * Plays a random file of the sound; a loop follows the live position given, such as a unit's.
	 */
	public long playFollowing(final AudioContext audioContext, final float x, final float y, final float z,
			final Boolean loopOverride, final float[] follow) {
		return play(audioContext, x, y, z, (int) (Math.random() * fileCount()), loopOverride, follow);
	}

	/**
	 * @param follow a live position that a loop moves with (a unit's), or null for the given place
	 */
	public long play(final AudioContext audioContext, final float x, final float y, final float z, final int index,
			final Boolean loopOverride, final float[] follow) {
		if (fileCount() == 0) {
			return -1;
		}

		if (audioContext == null) {
			return -1;
		}
		final boolean loop = loopOverride == null ? this.looping : loopOverride;
		if (!loop && (this.sounds.get(index) == null)
				&& playWhenDecoded(audioContext, x, y, z, index, loopOverride, follow)) {
			return -1;
		}
		final AudioPanner panner = audioContext.createPanner();
		final AudioBufferSource source = audioContext.createBufferSource();

		// Panner settings
		panner.setPosition(x, y, z);
		panner.setDistances(this.distanceCutoff, this.minDistance);
		panner.setWants3D(this.wants3D);
		panner.followLocation = follow;
		panner.connect(audioContext.destination);

		// Source.
		source.buffer = getSound(index);
		if (source.buffer == null) {
			return -1;
		}
		source.connect(panner);

		// Make a sound.
		final float pitchNow = (this.pitch + ((float) Math.random() * this.pitchVariance * 2)) - this.pitchVariance;
		final long soundId;
		if (loop) {
			// The original plays nothing of a place the player does not see, and a loop follows the player's sight.
			soundId = source.startLoop(this.volume, this.channel, pitchNow, true);
			this.usedUntilMillis.put(index, Long.MAX_VALUE);
			started(source.buffer, soundId, Long.MAX_VALUE);
		}
		else {
			if (!limitFor(index).tryStart(TimeUtils.millis(), (long) (1000 * getDuration(index)), MAX_SIMULTANEOUS_PLAYS)) {
				return -1;
			}
			soundId = source.start(0, this.volume * CSoundMixer.audible().channelScale(this.channel), pitchNow, false);
			final long end = TimeUtils.millis() + (long) (1000 * getDuration(index));
			this.usedUntilMillis.merge(index, end, Math::max);
			started(source.buffer, soundId, end);
		}
		this.lastPlayedSound = source.buffer;
		this.lastPlayedIndex = index;
		return soundId;
	}

	/**
	 * A file first played is read and decoded on a helper thread where the backend can, and the play starts in the
	 * frame after it is done, instead of holding the frame of the first play up. A loop is not deferred: its id is
	 * given back to be stopped by.
	 *
	 * @return whether the play is waiting for the sound; false when the sound is made now by the caller
	 */
	private boolean playWhenDecoded(final AudioContext audioContext, final float x, final float y, final float z,
			final int index, final Boolean loopOverride, final float[] follow) {
		return decodeLater(index, () -> play(audioContext, x, y, z, index, loopOverride, follow));
	}

	/**
	 * Has the file at the index read and decoded off this thread, then runs the play, if any, and those that come to
	 * wait for it meanwhile.
	 *
	 * @return whether the sound is being made; false when the caller is to make it now
	 */
	private boolean decodeLater(final int index, final Runnable play) {
		final List<Runnable> waiting = this.waitingPlays.get(index);
		if (waiting != null) {
			if (play != null) {
				waiting.add(play);
			}
			return true;
		}
		final List<Runnable> plays = new ArrayList<>();
		if (play != null) {
			plays.add(play);
		}
		final boolean started;
		try {
			started = file(index).makeLater(handle(index), () -> {
				this.waitingPlays.remove(index);
				// a play that made the sound meanwhile leaves the others nothing to wait for
				if (this.sounds.get(index) == null) {
					final SharedSounds.File file = file(index);
					if (!file.isMade()) {
						DataErrors.report(DataErrors.MISSING_SOUND, this.soundPaths.get(index),
								"Sound file not read: " + this.soundPaths.get(index));
						return;
					}
					setSound(index, file.hold(handle(index)));
				}
				for (final Runnable waitingPlay : plays) {
					waitingPlay.run();
				}
			});
		}
		catch (final RuntimeException exc) {
			return false;
		}
		if (started) {
			this.waitingPlays.put(index, plays);
			readDurationLater(index);
		}
		return started;
	}

	private PlayLimit limitFor(final int index) {
		while (this.limits.size() <= index) {
			this.limits.add(new PlayLimit());
		}
		return this.limits.get(index);
	}

	/**
	 * @return the length in seconds of the label's first file, which scripts wait by; 0 when it has none
	 */
	public float getDuration() {
		return fileCount() == 0 ? 0 : getDuration(0);
	}

	/**
	 * @return the length in seconds of the file played last, 0 before any
	 */
	public float getLastPlayedDuration() {
		return this.lastPlayedSound == null ? 0 : getDuration(this.lastPlayedIndex);
	}

	/** @return false when the length has to be read by this thread */
	private boolean readDurationLater(final int index) {
		if ((this.durations.get(index) != null) || this.durationsRead.containsKey(index)) {
			return true;
		}
		final DataSource data = this.dataSource.graphicsIndependent();
		final Future<Float> reading = SoundLengths.readLater(data, resolveSoundPath(data, this.labelPaths.get(index)));
		if (reading != null) {
			this.durationsRead.put(index, reading);
		}
		return reading != null;
	}

	/** @return the length in seconds of the label's file at this index */
	public float getDuration(final int index) {
		resolveFiles();
		Float duration = this.durations.get(index);
		if (duration == null) {
			duration = SoundLengths.take(this.durationsRead.remove(index));
			if (duration == null) {
				final DataSource data = this.dataSource.graphicsIndependent();
				duration = SoundFileDuration.read(data, resolveSoundPath(data, this.labelPaths.get(index)));
			}
			this.durations.set(index, duration);
		}
		return duration;
	}

	public boolean isLooping() {
		return this.looping;
	}

	public int getSoundCount() {
		return fileCount();
	}

	public Sound getLastPlayedSound() {
		return this.lastPlayedSound;
	}

	/** @return the path of the file played last, null before any */
	public String getLastPlayedPath() {
		return (this.lastPlayedSound == null) || (this.lastPlayedIndex >= this.soundPaths.size()) ? null
				: this.soundPaths.get(this.lastPlayedIndex);
	}

	public void stop() {
		final List<Sound> shared = new ArrayList<>();
		for (int i = 0; i < this.sounds.size(); i++) {
			final Sound sound = this.sounds.get(i);
			if (sound == null) {
				continue;
			}
			if (this.files.get(i).isHeldByOthers()) {
				shared.add(sound);
			}
			else {
				SoundLoops.stopAll(sound);
			}
		}
		for (final Voice voice : this.voices) {
			if (shared.contains(voice.sound)) {
				SoundLoops.stop(voice.sound, voice.id);
			}
		}
		this.voices.clear();
	}

	private void started(final Sound sound, final long id, final long endMillis) {
		if (id == -1) {
			return;
		}
		final long now = TimeUtils.millis();
		this.voices.removeIf(voice -> (voice.endMillis < now) || !SoundLoops.isLive(voice.id));
		if (this.voices.size() >= MAX_TRACKED_VOICES) {
			// a loop heard from a place goes on until it is stopped, so it is never dropped
			for (int i = 0; i < this.voices.size(); i++) {
				if (!SoundLoops.isPlaced(this.voices.get(i).id)) {
					this.voices.remove(i);
					break;
				}
			}
		}
		this.voices.add(new Voice(sound, id, endMillis));
	}

	private static final class Voice {
		private final Sound sound;
		private final long id;
		private final long endMillis;

		private Voice(final Sound sound, final long id, final long endMillis) {
			this.sound = sound;
			this.id = id;
			this.endMillis = endMillis;
		}
	}

	/** Plays that still wait for their file to be decoded are not to start any more. */
	void cancelWaitingPlays() {
		for (final List<Runnable> plays : this.waitingPlays.values()) {
			plays.clear();
		}
	}

	public void stop(long soundId) {
		// This may misbehave if called for a list longer than 1, due to the random
		// index used when starting?
		// Not sure if IDs are unique per source
		for (final Sound sound : this.sounds) {
			if (sound != null) {
				SoundLoops.stop(sound, soundId);
			}
		}
	}
}
