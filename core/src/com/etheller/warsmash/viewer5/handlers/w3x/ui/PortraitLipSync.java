package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.facefx.FaceFxActor;
import com.etheller.warsmash.parsers.facefx.FaceFxAnimSet;
import com.etheller.warsmash.parsers.facefx.FaceFxLibrary;
import com.etheller.warsmash.parsers.facefx.SpeechEnvelope;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.mdx.FaceFxPlayback;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;

/**
 * Matches the dialogue sound a script starts with the portrait it shows for the line and plays the line's FaceFX
 * animation on that portrait's face. A script starts the sound and sets the scene in either order, within the same
 * moment, so whichever comes second finds the other waiting. A portrait whose model is still loading (a slower
 * device reads it after the line has begun) is tried again every frame and joins the line where it has got to.
 * <p>
 * A line whose file has no animation (most lines of the recampaigns and nearly every answer of a unit) opens the
 * mouth with how loud the sound is. What a unit answers a click with is looked up beside the game, as its animations
 * are spread over the animsets of every campaign chapter and the sound has to be decoded. A portrait without the
 * character's face keeps its sequence.
 */
final class PortraitLipSync {
	/** How far apart a sound and a scene may start to belong together, in nanoseconds. */
	private static final long PAIR_WINDOW = 1_000_000_000L;
	/** How long a pair or a line waits for the portrait's model and the lookup, in nanoseconds. */
	private static final long LOAD_WINDOW = 4_000_000_000L;

	private enum Result {
		ATTACHED, WAIT, NONE
	}

	/** A line whose animation, or loudness, is being looked up beside the game. */
	private static final class Line {
		final MdxComplexInstance instance;
		final String path;
		final long at;
		/** Prepared on the game thread, run by the lookup; null when the sound cannot be measured. */
		final Supplier<SpeechEnvelope> reader;
		final boolean searchAnim;
		volatile boolean looked;
		volatile FaceFxActor actor;
		volatile FaceFxAnimSet.Anim anim;
		volatile SpeechEnvelope speech;

		Line(final MdxComplexInstance instance, final String path, final long at, final FaceFxActor actor,
				final Supplier<SpeechEnvelope> reader, final boolean searchAnim) {
			this.instance = instance;
			this.path = path;
			this.at = at;
			this.actor = actor;
			this.reader = reader;
			this.searchAnim = searchAnim;
		}
	}

	private final FaceFxLibrary library;
	private final DataSource data;
	private ExecutorService lookups;
	private Line line;
	private String soundPath;
	private long soundAt;
	private Supplier<MdxComplexInstance> portrait;
	private long portraitAt;

	PortraitLipSync(final FaceFxLibrary library, final DataSource data) {
		this.library = library;
		this.data = data;
	}

	/** Reads what the first line needs ahead, while the map is still loading. */
	void prepare() {
		this.library.prepare();
	}

	/** The game is left: a lookup that runs ends by itself, and the thread with it. */
	void dispose() {
		this.line = null;
		if (this.lookups != null) {
			this.lookups.shutdown();
			this.lookups = null;
		}
	}

	/** A script started the sound file of a line. */
	void soundStarted(final String path) {
		if (path == null) {
			return;
		}
		this.soundPath = path;
		this.soundAt = System.nanoTime();
		pair(this.soundAt);
	}

	/**
	 * A scene with a talking portrait was set up.
	 *
	 * @param portrait gives the portrait's instance, which the scene has just made
	 */
	void sceneStarted(final Supplier<MdxComplexInstance> portrait) {
		this.portrait = portrait;
		this.portraitAt = System.nanoTime();
		pair(this.portraitAt);
	}

	/**
	 * A unit answered with one of its lines.
	 *
	 * @param instance the unit's portrait, which now talks
	 * @param path     the sound file of the line
	 */
	void unitSpoke(final MdxComplexInstance instance, final String path) {
		this.line = null;
		if ((instance == null) || (path == null) || !(instance.model instanceof MdxModel)) {
			return;
		}
		lookUp(new Line(instance, path, System.nanoTime(), null, reader(path), true));
	}

	/** Once a frame: a pair that waits for its portrait's model tries again, and a looked up line is played. */
	void update() {
		if ((this.soundPath != null) && (this.portrait != null)) {
			pair(System.nanoTime());
		}
		final Line line = this.line;
		if ((line != null) && line.looked) {
			final long now = System.nanoTime();
			if (((line.anim == null) && (line.speech == null)) || ((now - line.at) >= LOAD_WINDOW)
					|| (play(line.instance, line.actor, line.anim, line.speech,
							(now - line.at) / 1e9f) != Result.WAIT)) {
				this.line = null;
			}
		}
	}

	private void pair(final long now) {
		if ((this.soundPath == null) || (this.portrait == null)) {
			return;
		}
		if (Math.abs(this.soundAt - this.portraitAt) >= PAIR_WINDOW) {
			// The older half belongs to another line.
			if (this.soundAt < this.portraitAt) {
				this.soundPath = null;
			}
			else {
				this.portrait = null;
			}
			return;
		}
		final long begun = Math.max(this.soundAt, this.portraitAt);
		Result result = Result.NONE;
		if ((now - begun) < LOAD_WINDOW) {
			result = attach(this.portrait.get(), this.soundPath, this.soundAt);
		}
		if (result != Result.WAIT) {
			this.soundPath = null;
			this.portrait = null;
		}
	}

	private Result attach(final MdxComplexInstance instance, final String path, final long soundAt) {
		if ((instance == null) || !(instance.model instanceof MdxModel)) {
			return Result.NONE;
		}
		final MdxModel model = (MdxModel) instance.model;
		if (!model.ok) {
			return Result.WAIT;
		}
		final FaceFxActor actor = this.library.actorForModel(model.fetchUrl);
		if (actor == null) {
			return Result.NONE;
		}
		final FaceFxAnimSet.Anim anim = this.library.animFor(model.fetchUrl, path);
		if (anim != null) {
			return play(instance, actor, anim, null, (System.nanoTime() - soundAt) / 1e9f);
		}
		final Supplier<SpeechEnvelope> reader = reader(path);
		if (reader == null) {
			return Result.NONE;
		}
		lookUp(new Line(instance, path, soundAt, actor, reader, false));
		return Result.ATTACHED;
	}

	private Supplier<SpeechEnvelope> reader(final String path) {
		final FileHandle file = UnitSound.soundFile(this.data, path);
		return (file == null) ? null : Extensions.audio.speechEnvelope(file);
	}

	private void lookUp(final Line line) {
		this.line = line;
		if (this.lookups == null) {
			this.lookups = Executors.newSingleThreadExecutor((task) -> {
				final Thread thread = new Thread(task, "FaceFx lookup");
				thread.setDaemon(true);
				return thread;
			});
		}
		final String modelPath = ((MdxModel) line.instance.model).fetchUrl;
		this.lookups.execute(() -> {
			try {
				if (line.searchAnim) {
					line.actor = this.library.actorForModel(modelPath);
					if (line.actor != null) {
						line.anim = this.library.animFor(modelPath, line.path);
					}
				}
				if ((line.anim == null) && (line.actor != null) && (line.reader != null)) {
					line.speech = line.reader.get();
				}
			}
			catch (final RuntimeException e) {
				line.anim = null;
				line.speech = null;
			}
			finally {
				line.looked = true;
			}
		});
	}

	private Result play(final MdxComplexInstance instance, final FaceFxActor actor, final FaceFxAnimSet.Anim anim,
			final SpeechEnvelope speech, final float elapsed) {
		if (!(instance.model instanceof MdxModel) || !((MdxModel) instance.model).ok) {
			return Result.WAIT;
		}
		final MdxModel model = (MdxModel) instance.model;
		final FaceFxPlayback playback = (anim != null) ? FaceFxPlayback.create(actor, anim, model, elapsed)
				: FaceFxPlayback.create(actor, speech, model, elapsed);
		if (playback == null) {
			return Result.NONE;
		}
		instance.setFacePlayback(playback);
		return Result.ATTACHED;
	}
}
