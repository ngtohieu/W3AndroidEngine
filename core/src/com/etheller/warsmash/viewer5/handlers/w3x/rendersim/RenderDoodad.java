package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

import com.badlogic.gdx.math.Quaternion;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.UnmadeInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class RenderDoodad implements UnmadeInstance {
	private static final int SAMPLE_RADIUS = 4;
	/** Null for a lazy doodad that has not been near the view and that nobody asked for, see {@link #getInstance()}. */
	protected ModelInstance instance;
	protected final War3MapViewer map;
	private final MdxModel model;
	private final GameObject row;
	/** Its own type where it only looks like the one of the row, or null. */
	private String ownType;
	protected float x;
	protected float y;
	protected float selectionScale;
	// The map's own record of this doodad (war3map.doo), as the Blz doodad natives read it.
	private final float z;
	private final float scaleX;
	private final float scaleY;
	private final float scaleZ;
	private final float yaw;
	private float pitch;
	private float roll;
	private final int variation;

	private static final String DOODAD_COLOR_RED = "vertR"; // replaced from 'dvr1'
	private static final String DOODAD_COLOR_GREEN = "vertG"; // replaced from 'dvg1'
	private static final String DOODAD_COLOR_BLUE = "vertB"; // replaced from 'dvb1'

	private static final String TEAM_COLOR = "teamColor";

	private CFogState fogState;
	/** Whether the doodad keeps animating and emitting while its place is not in sight (data field animInFog). */
	private final boolean animatesInFog;
	private boolean fogFrozen;
	/** Whether the doodad is drawn while its place is not in sight (data field showInFog). */
	private final boolean shownInFog;
	private boolean hidden;
	/** SetDoodadAnimation with "hide", until one with "show". */
	private boolean scriptHidden;

	/**
	 * A non-looping sequence a script chose stays on its last frame (a banner that died stays gone); the stand
	 * animation only takes over again when the script picks one.
	 */
	private boolean holdsScriptedEnd;
	/** Whether a script has chosen an animation, and the colors it has given; for a saved game. */
	protected boolean scriptAnimated;
	private float[] scriptColor;
	private int scriptPlayerColor = -1;
	/** Picks among a doodad's stand animations; made from the doodad's own place so every run shows the same ones. */
	private SplittableRandom animationRandom;

	private SplittableRandom animationRandom() {
		if (this.animationRandom == null) {
			this.animationRandom = new SplittableRandom(
					(Float.floatToIntBits(this.x) * 0x9E3779B97F4A7C15L) ^ (Float.floatToIntBits(this.y) * 0xC2B2AE3D27D4EB4FL)
							^ (Float.floatToIntBits(this.z) * 0x165667B19E3779F9L)
							^ (((long) this.row.getId().hashCode() << 32) | this.variation));
		}
		return this.animationRandom;
	}

	/**
	 * Makes the doodad's animation clock run only while it is in view: what ends while it is not is played through when
	 * it is seen again, the stand animation following each end by the doodad's own picks.
	 */
	public void enableLazyClock() {
		final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
		mdxInstance.lazyClock = true;
		mdxInstance.sequenceEndObserver = this::pickStandSequence;
	}

	/** Starts the first stand animation once the model has loaded; false while it has not. */
	public boolean startStandSequence() {
		final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
		if (mdxInstance.sequence != -1) {
			return true;
		}
		pickStandSequence();
		if (mdxInstance.sequence == -1) {
			return false;
		}
		// The clock starts now, not at the time the doodad was made.
		mdxInstance.settleClock(false);
		return true;
	}

	private void pickStandSequence() {
		if (!this.holdsScriptedEnd) {
			final SplittableRandom random = animationRandom();
			SequenceUtils.randomSequence((MdxComplexInstance) this.instance, getAnimation(), SequenceUtils.EMPTY, true,
					() -> random.nextDouble());
		}
	}

	public boolean holdsScriptedEnd() {
		return this.holdsScriptedEnd;
	}

	public String getTypeName() {
		return this.ownType == null ? this.row.getId() : this.ownType;
	}

	/** Scripts and saved games know it by its own type, whatever it looks like. */
	public void setOwnType(final String ownType) {
		this.ownType = ownType;
	}

	public float getX() {
		return this.x;
	}

	public float getY() {
		return this.y;
	}

	public float getZ() {
		return this.z;
	}

	public float getScaleX() {
		return this.scaleX;
	}

	public float getScaleY() {
		return this.scaleY;
	}

	public float getScaleZ() {
		return this.scaleZ;
	}

	public float getYaw() {
		return this.yaw;
	}

	public float getPitch() {
		return this.pitch;
	}

	public float getRoll() {
		return this.roll;
	}

	public int getVariation() {
		return this.variation;
	}

	public int getTypeId() {
		return War3ID.fromString(getTypeName()).getValue();
	}

	/** What scripts have changed in the look, or null for nothing. */
	public SavedLook captureLook() {
		if (!hasScriptLook()) {
			return null;
		}
		final SavedLook look = new SavedLook();
		look.type = getTypeName();
		look.color = this.scriptColor;
		look.playerColor = this.scriptPlayerColor;
		look.hidden = this.scriptHidden;
		look.soundOff = hasSoundsOff();
		if (this.scriptAnimated) {
			captureAnimation(look);
		}
		return look;
	}

	protected boolean hasScriptLook() {
		return this.scriptAnimated || this.scriptHidden || (this.scriptColor != null) || (this.scriptPlayerColor != -1)
				|| hasSoundsOff();
	}

	private boolean hasSoundsOff() {
		return (this.instance != null) && ((MdxComplexInstance) this.instance).eventSoundsOff;
	}

	/** The model instance, made now if the doodad has none yet. */
	public ModelInstance getInstance() {
		makeInstance();
		return this.instance;
	}

	@Override
	public void makeInstance() {
		if (this.instance != null) {
			return;
		}
		final MdxComplexInstance made = (MdxComplexInstance) this.model.addLazyInstance();
		made.modelLoadedObserver = () -> {
			made.sceneryShadow = castsSceneryShadow();
			startStandSequence();
		};
		place(made);
		made.uniformScale(this.selectionScale);
		// The scene places it by its size in the world.
		made.recalculateTransformation();
		made.setScene(this.map.worldScene);
		this.instance = made;
		enableLazyClock();
		if (this.scriptColor != null) {
			made.setVertexColor(this.scriptColor[0], this.scriptColor[1], this.scriptColor[2], this.scriptColor[3]);
		}
		if (this.scriptPlayerColor != -1) {
			made.setTeamColor(this.scriptPlayerColor);
		}
		if (this.hidden) {
			made.hide();
		}
		if (this.fogFrozen) {
			freeze(made, true);
		}
	}

	@Override
	public void modelBuilt() {
		if (this.instance == null) {
			this.map.worldScene.addUnmade(this, this.model.bounds, this.x, this.y, this.scaleX * this.selectionScale,
					this.scaleY * this.selectionScale);
		}
	}

	/** What is walked on is part of the ground, which has no shadow of its own shape. */
	private boolean castsSceneryShadow() {
		return !this.row.readSLKTagBoolean("walkable")
				&& this.map.getDynamicShadowManager().castsSceneShadow(this.model, this.scaleZ);
	}

	protected void captureAnimation(final SavedLook look) {
		final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
		mdxInstance.settleClock(true);
		if (mdxInstance.sequence != -1) {
			final Sequence sequence = ((MdxModel) mdxInstance.model).getSequences().get(mdxInstance.sequence);
			look.sequence = sequence.getName();
			look.sequenceIndex = mdxInstance.sequence;
			look.sequenceTime = mdxInstance.frame - (int) sequence.getInterval()[0];
			look.held = this.holdsScriptedEnd;
		}
	}

	public void restoreLook(final SavedLook look) {
		if (look.color != null) {
			setScriptColor(look.color[0], look.color[1], look.color[2], look.color[3]);
		}
		if (look.playerColor != -1) {
			setPlayerColor(look.playerColor);
		}
		restoreAnimation(look);
		if (look.soundOff || (this.instance != null)) {
			((MdxComplexInstance) getInstance()).eventSoundsOff = look.soundOff;
		}
		// A destructable is hidden by its own switch.
		if (look.hidden && (look.destructable == null)) {
			setScriptHidden(true);
		}
	}

	protected void restoreAnimation(final SavedLook look) {
		if (look.sequence != null) {
			getInstance().loadNow();
			if (showSequence(look)) {
				this.scriptAnimated = true;
				this.holdsScriptedEnd = look.held;
			}
		}
	}

	/** False when the model has no such sequence: the game may be loaded with other graphics than it was saved with. */
	protected final boolean showSequence(final SavedLook look) {
		final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
		final List<Sequence> sequences = ((MdxModel) mdxInstance.model).getSequences();
		int index = look.sequenceIndex;
		if ((index >= sequences.size()) || !sequences.get(index).getName().equals(look.sequence)) {
			index = 0;
			while ((index < sequences.size()) && !sequences.get(index).getName().equals(look.sequence)) {
				index++;
			}
			if (index == sequences.size()) {
				return false;
			}
		}
		mdxInstance.settleClock(true);
		mdxInstance.setSequence(index);
		mdxInstance.setFrame(mdxInstance.clampFrame((int) sequences.get(index).getInterval()[0] + look.sequenceTime));
		return true;
	}

	/** SetDestructableVertexColor. */
	public void setScriptColor(final float red, final float green, final float blue, final float alpha) {
		this.scriptColor = new float[] { red, green, blue, alpha };
		if (this.instance != null) {
			((MdxComplexInstance) this.instance).setVertexColor(red, green, blue, alpha);
		}
	}

	public void setPlayerColor(final int ordinal) {
		this.scriptPlayerColor = ordinal;
		if (this.instance instanceof MdxComplexInstance) {
			((MdxComplexInstance) this.instance).setTeamColor(ordinal);
		}
	}

	/**
	 * What a script asks of a doodad by an animation's name: "hide", "show", "soundon" and "soundoff" are no
	 * animations but switches, which leave the animation as it is.
	 */
	public void playScriptAnimation(final String animation, final boolean random) {
		switch (animation.toLowerCase(Locale.ROOT)) {
		case "hide":
			setScriptHidden(true);
			break;
		case "show":
			setScriptHidden(false);
			break;
		case "soundon":
			((MdxComplexInstance) getInstance()).eventSoundsOff = false;
			break;
		case "soundoff":
			((MdxComplexInstance) getInstance()).eventSoundsOff = true;
			break;
		default:
			playAnimation(animation, random);
			break;
		}
	}

	private void setScriptHidden(final boolean scriptHidden) {
		this.scriptHidden = scriptHidden;
		applyFogAnimation();
	}

	/** An animation by name; random picks one of the sequences that share the name (Stand, Stand - 2, ...). */
	public void playAnimation(final String animation, final boolean random) {
		getInstance().loadNow();
		if (!random || !(this.instance instanceof MdxComplexInstance)) {
			playAnimation(animation);
			return;
		}
		final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
		mdxInstance.settleClock(true);
		final Sequence[] sequences = ((MdxModel) mdxInstance.model).getSequences().toArray(new Sequence[0]);
		final String prefix = animation.toLowerCase(Locale.ROOT);
		int matches = 0;
		for (final Sequence sequence : sequences) {
			if (sequence.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
				matches++;
			}
		}
		if (matches == 0) {
			return;
		}
		int pick = animationRandom().nextInt(matches);
		for (int i = 0; i < sequences.length; i++) {
			if (sequences[i].getName().toLowerCase(Locale.ROOT).startsWith(prefix) && (pick-- == 0)) {
				mdxInstance.setSequence(i);
				this.scriptAnimated = true;
				this.holdsScriptedEnd = sequences[i].getFlags() != 0;
				return;
			}
		}
	}

	public void playAnimation(final String animation) {
		getInstance().loadNow();
		if (this.instance instanceof MdxComplexInstance) {
			final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
			mdxInstance.settleClock(true);
			final Sequence[] sequences = ((MdxModel) mdxInstance.model).getSequences().toArray(new Sequence[0]);
			for (int i = 0; i < sequences.length; i++) {
				if (sequences[i].getName().toLowerCase(Locale.ROOT).startsWith(animation.toLowerCase(Locale.ROOT))) {
					mdxInstance.setSequence(i);
					this.scriptAnimated = true;
					this.holdsScriptedEnd = sequences[i].getFlags() != 0;
					return;
				}
			}
		}
	}

	public RenderDoodad(final War3MapViewer map, final MdxModel model, final GameObject row, final float[] location3D,
			final float[] scale3D, final float facingRadians, final float maxPitch, final float maxRoll,
			final float selectionScale, final int doodadVariation) {
		this(map, model, row, location3D, scale3D, facingRadians, maxPitch, maxRoll, selectionScale, doodadVariation,
				false);
	}

	/**
	 * A doodad whose instance is made when it first comes near the view, and loaded where the camera first sees it,
	 * which is when its stand animation starts too: a map with very many doodads would not fit the heap of a phone
	 * otherwise.
	 */
	public static RenderDoodad createLazy(final War3MapViewer map, final MdxModel model, final GameObject row,
			final float[] location3D, final float[] scale3D, final float facingRadians, final float maxPitch,
			final float maxRoll, final float selectionScale, final int doodadVariation) {
		final RenderDoodad doodad = new RenderDoodad(map, model, row, location3D, scale3D, facingRadians, maxPitch, maxRoll,
				selectionScale, doodadVariation, null);
		if (model.isPending()) {
			model.addUnmade(doodad);
		}
		else {
			doodad.modelBuilt();
		}
		return doodad;
	}

	/**
	 * @param waitForModel whether the instance is made before the model is built (see
	 *                     {@link MdxModel#addWaitingInstance()}); what depends on the model's contents is then left to
	 *                     the owner once it is built
	 */
	protected RenderDoodad(final War3MapViewer map, final MdxModel model, final GameObject row,
			final float[] location3D, final float[] scale3D, final float facingRadians, final float maxPitch,
			final float maxRoll, final float selectionScale, final int doodadVariation, final boolean waitForModel) {
		this(map, model, row, location3D, scale3D, facingRadians, maxPitch, maxRoll, selectionScale, doodadVariation,
				waitForModel, false);
	}

	/**
	 * @param lazy whether the instance is made empty and loads when it is first in view (see
	 *             {@code Model.addLazyInstance()}); its owner then handles it as one made before its model was built
	 */
	protected RenderDoodad(final War3MapViewer map, final MdxModel model, final GameObject row,
			final float[] location3D, final float[] scale3D, final float facingRadians, final float maxPitch,
			final float maxRoll, final float selectionScale, final int doodadVariation, final boolean waitForModel,
			final boolean lazy) {
		this(map, model, row, location3D, scale3D, facingRadians, maxPitch, maxRoll, selectionScale, doodadVariation,
				(MdxComplexInstance) (lazy ? model.addLazyInstance()
						: waitForModel ? model.addWaitingInstance() : model.addInstance()));
		final MdxComplexInstance mdxInstance = (MdxComplexInstance) this.instance;
		if (!waitForModel && !mdxInstance.isWaiting()) {
			mdxInstance.sceneryShadow = castsSceneryShadow();
		}
	}

	/** @param instance null when it is made later, see {@link #makeInstance()} */
	private RenderDoodad(final War3MapViewer map, final MdxModel model, final GameObject row, final float[] location3D,
			final float[] scale3D, final float facingRadians, final float maxPitch, final float maxRoll,
			final float selectionScale, final int doodadVariation, final MdxComplexInstance instance) {
		this.map = map;
		this.model = model;
		this.z = location3D[2];
		this.scaleX = scale3D[0];
		this.scaleY = scale3D[1];
		this.scaleZ = scale3D[2];
		this.yaw = facingRadians;
		this.variation = doodadVariation;
		this.animatesInFog = !usesAnimInFog() || row.readSLKTagBoolean("animInFog");
		this.shownInFog = !usesAnimInFog() || !"0".equals(row.readSLKTag("showInFog").trim());
		// TODO: the following pitch/roll system is a heuristic, and we probably want to
		// revisit it later.
		// Specifically, I was pretty convinced that whichever is applied first
		// (pitch/roll) should be used to do a projection onto the already-tilted plane
		// to find the angle used for the other of the two
		// (instead of measuring down from an imaginary flat ground plane, as we do
		// currently).
		float pitch, roll;
		this.x = location3D[0];
		this.y = location3D[1];
		final float pitchSampleForwardX = this.x + (SAMPLE_RADIUS * (float) Math.cos(facingRadians));
		final float pitchSampleForwardY = this.y + (SAMPLE_RADIUS * (float) Math.sin(facingRadians));
		final float pitchSampleBackwardX = this.x - (SAMPLE_RADIUS * (float) Math.cos(facingRadians));
		final float pitchSampleBackwardY = this.y - (SAMPLE_RADIUS * (float) Math.sin(facingRadians));
		final float pitchSampleGroundHeight1 = map.terrain.getGroundHeight(pitchSampleBackwardX, pitchSampleBackwardY);
		final float pitchSampleGorundHeight2 = map.terrain.getGroundHeight(pitchSampleForwardX, pitchSampleForwardY);
		pitch = Math.max(-maxPitch, Math.min(maxPitch,
				(float) Math.atan2(pitchSampleGorundHeight2 - pitchSampleGroundHeight1, SAMPLE_RADIUS * 2)));
		final double leftOfFacingAngle = facingRadians + (Math.PI / 2);
		final float rollSampleForwardX = this.x + (SAMPLE_RADIUS * (float) Math.cos(leftOfFacingAngle));
		final float rollSampleForwardY = this.y + (SAMPLE_RADIUS * (float) Math.sin(leftOfFacingAngle));
		final float rollSampleBackwardX = this.x - (SAMPLE_RADIUS * (float) Math.cos(leftOfFacingAngle));
		final float rollSampleBackwardY = this.y - (SAMPLE_RADIUS * (float) Math.sin(leftOfFacingAngle));
		final float rollSampleGroundHeight1 = map.terrain.getGroundHeight(rollSampleBackwardX, rollSampleBackwardY);
		final float rollSampleGroundHeight2 = map.terrain.getGroundHeight(rollSampleForwardX, rollSampleForwardY);
		roll = Math.max(-maxRoll, Math.min(maxRoll,
				(float) Math.atan2(rollSampleGroundHeight2 - rollSampleGroundHeight1, SAMPLE_RADIUS * 2)));
		this.pitch = pitch;
		this.roll = roll;
		this.selectionScale = selectionScale;
		this.row = row;
		if (instance != null) {
			place(instance);
			instance.setScene(map.worldScene);
			this.instance = instance;
		}

		final CPlayerFogOfWar fogOfWar = map.getFogOfWar();
		final PathingGrid pathingGrid = map.simulation.getPathingGrid();
		final int fogOfWarIndexX = pathingGrid.getFogOfWarIndexX(this.x);
		final int fogOfWarIndexY = pathingGrid.getFogOfWarIndexY(this.y);
		this.fogState = fogOfWar.getFogState(map.simulation, fogOfWarIndexX, fogOfWarIndexY);
		applyFogAnimation();
	}

	private void place(final MdxComplexInstance instance) {
		instance.setSequenceLoopMode(SequenceLoopMode.NEVER_LOOP);
		instance.move(new float[] { this.x, this.y, this.z });
		applyColor(this.row, this.variation + 1, instance);
		applyTeamColor(this.row, instance);
		// The fog of war shade is the ground's, read where each part of the model stands, so that a doodad at the
		// soft edge of the seen cells fades with the ground beside it.
		instance.groundFog = this.map.terrain;
		instance.rotate(new Quaternion().setFromAxisRad(RenderMathUtils.VEC3_UNIT_Z, this.yaw));
		instance.rotate(new Quaternion().setFromAxisRad(RenderMathUtils.VEC3_UNIT_Y, -this.pitch));
		instance.rotate(new Quaternion().setFromAxisRad(RenderMathUtils.VEC3_UNIT_X, this.roll));
//		instance.rotate(new Quaternion().setEulerAnglesRad(facingRadians, 0, 0));
		instance.scale(new float[] { this.scaleX, this.scaleY, this.scaleZ });
	}

	/** Destructable data has neither animInFog nor showInFog; they show and keep animating wherever they stand. */
	protected boolean usesAnimInFog() {
		return true;
	}

	/**
	 * A doodad that does not animate in fog stands still and stops emitting particles and ribbons while its place is
	 * out of sight; particles already in the air die out on their own. One that is not shown in fog is gone there.
	 */
	private void applyFogAnimation() {
		final boolean outOfSight = !CFogState.VISIBLE.equals(this.fogState);
		final boolean hide = this.scriptHidden || (!this.shownInFog && outOfSight);
		if (hide != this.hidden) {
			this.hidden = hide;
			if (this.instance == null) {
				// it is hidden when it is made
			}
			else if (hide) {
				this.instance.hide();
			}
			else {
				this.instance.show();
			}
		}
		final boolean freeze = !this.animatesInFog && outOfSight;
		if (freeze != this.fogFrozen) {
			this.fogFrozen = freeze;
			if (this.instance != null) {
				freeze((MdxComplexInstance) this.instance, freeze);
			}
		}
	}

	private static void freeze(final MdxComplexInstance instance, final boolean freeze) {
		instance.setAnimationSpeed(freeze ? 0f : 1f);
		instance.emittersSuppressed = freeze;
	}

	public void applyColor(final GameObject row, final int doodadVariation, final ModelInstance instance) {
		String variationString = Integer.toString(doodadVariation);
		if (variationString.length() < 2) {
			variationString = "0" + variationString;
		}
		final int vertR = colorChannel(row, DOODAD_COLOR_RED, variationString, doodadVariation);
		final int vertG = colorChannel(row, DOODAD_COLOR_GREEN, variationString, doodadVariation);
		final int vertB = colorChannel(row, DOODAD_COLOR_BLUE, variationString, doodadVariation);
		((MdxComplexInstance) instance).setVertexColor(new float[] { vertR / 255f, vertG / 255f, vertB / 255f });
	}

	/** The data of 3.0 names the team colour a doodad's model shows; older data has no such column. */
	public static void applyTeamColor(final GameObject row, final MdxComplexInstance instance) {
		if (!row.getField(TEAM_COLOR).isEmpty()) {
			final int teamColor = row.getFieldValue(TEAM_COLOR);
			if (teamColor >= 0) {
				instance.setTeamColorOnceLoaded(teamColor);
			}
		}
	}

	/**
	 * The 3.0 data lists one value per variation (vertR=255,255,...); older data and map edits have a field for each
	 * (vertR01). A missing one would read as 0, which paints the doodad solid black.
	 */
	private static int colorChannel(final GameObject row, final String field, final String variationString,
			final int doodadVariation) {
		final String perVariationField = field + variationString;
		if (!row.getField(perVariationField).isEmpty()) {
			return row.getFieldValue(perVariationField);
		}
		return row.getFieldValue(field, doodadVariation - 1);
	}

	public PrimaryTag getAnimation() {
		return PrimaryTag.STAND;
	}


	/** Follows the fog state of the doodad's place, which decides whether it animates there. */
	public void updateFog(final War3MapViewer war3MapViewer, final CPlayerFogOfWar fogOfWar,
			final PathingGrid pathingGrid) {
		this.fogState = fogOfWar.getFogState(war3MapViewer.simulation, pathingGrid.getFogOfWarIndexX(this.x),
				pathingGrid.getFogOfWarIndexY(this.y));
		applyFogAnimation();
	}

	/**
	 * The same from a copy of the fog of war cells, so that the render side never reads the game's fog.
	 *
	 * @param states the cells of the fog of war, rows of fogWidth
	 * @param stateByCell the fog state each cell value stands for
	 */
	public void updateFog(final byte[] states, final int fogWidth, final PathingGrid pathingGrid,
			final CFogState[] stateByCell) {
		final int index = (pathingGrid.getFogOfWarIndexY(this.y) * fogWidth) + pathingGrid.getFogOfWarIndexX(this.x);
		this.fogState = ((index >= 0) && (index < states.length)) ? stateByCell[states[index] & 0xFF]
				: CFogState.VISIBLE;
		applyFogAnimation();
	}

	public float[] getVertexColor() {
		return ((MdxComplexInstance) getInstance()).vertexColor;
	}
}
