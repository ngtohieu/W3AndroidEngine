package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.EnumSet;
import java.util.function.Supplier;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.units.manager.MutableObjectData.WorldEditorDataType;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;

public class RenderUnitType implements RenderWidgetType {
	private MdxModel model;
	private final Supplier<MdxModel> modelLoader;
	private final Supplier<MdxModel> portraitLoader;
	private boolean portraitLoaded;
	private MdxModel portraitModel;
	/** Since when no instance of the model was seen alive, 0 while one is or the model is not loaded. */
	private long modelIdleSinceNanos;
	private final MdxModel specialArtModel;
	private final ArgbImage buildingPathingPixelMap;
	private final float maxPitch;
	private final float maxRoll;
	private final float sampleRadius;
	private final int elevationPoints;
	private final boolean allowCustomTeamColor;
	private final int teamColor;
	private final float animationRunSpeed;
	private final float scalingValue;
	private final float animationWalkSpeed;
	private final String buildingShadow;
	private final String uberSplat;
	private final float uberSplatScaleValue;
	private final EnumSet<SecondaryTag> requiredAnimationNamesForAttachments;
	private final EnumSet<SecondaryTag> requiredAnimationNames;
	private final RenderShadowType renderShadowType;
	private final UnitSoundset soundset;
	private final Vector3 tintingColor;
	/** Null when it is the one the type is drawn with. */
	private Vector3 simulationTint;
	private final float selectScale;
	private final float selectHeight;
	private final int orientationInterpolation;
	private final float blendTime;
	private War3ID[] fireArts;

	public RenderUnitType(MdxModel model, Supplier<MdxModel> modelLoader, Supplier<MdxModel> portraitLoader, MdxModel specialArtModel,
			ArgbImage buildingPathingPixelMap, final float maxPitch, final float maxRoll, final float sampleRadius,
			final int elevationPoints, final boolean allowCustomTeamColor, final int teamColor, final float animationRunSpeed,
			final float animationWalkSpeed, final float scalingValue, final String buildingShadow,
			final String uberSplat, final float uberSplatScaleValue,
			final EnumSet<SecondaryTag> requiredAnimationNamesForAttachments,
			EnumSet<SecondaryTag> requiredAnimationNames, RenderShadowType renderShadowType, UnitSoundset soundset,
			Vector3 tintingColor, float selectScale, float selectHeight, int orientationInterpolation,
			float blendTime) {
		this.model = model;
		claim(model);
		this.modelLoader = modelLoader;
		this.portraitLoader = portraitLoader;
		this.specialArtModel = specialArtModel;
		this.buildingPathingPixelMap = buildingPathingPixelMap;
		this.maxPitch = maxPitch;
		this.maxRoll = maxRoll;
		this.sampleRadius = sampleRadius;
		this.elevationPoints = elevationPoints;
		this.allowCustomTeamColor = allowCustomTeamColor;
		this.teamColor = teamColor;
		this.animationRunSpeed = animationRunSpeed;
		this.animationWalkSpeed = animationWalkSpeed;
		this.scalingValue = scalingValue;
		this.buildingShadow = buildingShadow;
		this.uberSplat = uberSplat;
		this.uberSplatScaleValue = uberSplatScaleValue;
		this.requiredAnimationNamesForAttachments = requiredAnimationNamesForAttachments;
		this.requiredAnimationNames = requiredAnimationNames;
		this.renderShadowType = renderShadowType;
		this.soundset = soundset;
		this.tintingColor = tintingColor;
		this.selectScale = selectScale;
		this.selectHeight = selectHeight;
		this.orientationInterpolation = orientationInterpolation;
		this.blendTime = blendTime;
	}

	/** The fire of a damaged unit of the type by size (see {@link UnitFire#artsOf}), null when it never burns. */
	War3ID[] getFireArts() {
		return this.fireArts;
	}

	void setFireArts(final War3ID[] fireArts) {
		this.fireArts = fireArts;
	}

	/** The model of the type, read and built again when it was let go (see {@link #releaseModel}). */
	public MdxModel getModel() {
		if (this.model == null) {
			this.model = this.modelLoader.get();
			claim(this.model);
		}
		this.modelIdleSinceNanos = 0;
		return this.model;
	}

	/** Whether the model is loaded and built, so that a unit made now shows it at once. */
	boolean isModelReady() {
		final MdxModel model = this.model;
		return (model != null) && !model.isPending();
	}

	private static void claim(final MdxModel model) {
		if ((model != null) && !"".equals(model.fetchUrl)) {
			model.claim();
		}
	}

	/** Whether the model was shown and no unit or picture of it exists now. */
	boolean isModelIdle() {
		final MdxModel model = this.model;
		return (model != null) && !"".equals(model.fetchUrl) && model.isReleasable() && model.hasBeenShown()
				&& !model.hasLiveInstances();
	}

	long getModelIdleSinceNanos() {
		return this.modelIdleSinceNanos;
	}

	void setModelIdleSinceNanos(final long nanos) {
		this.modelIdleSinceNanos = nanos;
	}

	/**
	 * Lets go of the model of an idle type, which is read again when a unit of the type comes.
	 *
	 * @return the model when no other type holds it either, so that the viewer can drop it; else null
	 */
	MdxModel releaseModel() {
		final MdxModel model = this.model;
		this.model = null;
		this.modelIdleSinceNanos = 0;
		if (this.portraitModel == model) {
			// a type with no portrait of its own shows its model: it is asked for again with the portrait
			this.portraitModel = null;
			this.portraitLoaded = false;
		}
		return model.release() ? model : null;
	}

	/** Has the models a unit is shown with built before the other pending ones: a unit of the type was just made. */
	public void prioritizeModels() {
		getModel().setUrgent(true);
		if (this.specialArtModel != null) {
			this.specialArtModel.setUrgent(true);
		}
	}

	/** Made when first asked for: most types are never selected, and their portraits would be read for nothing. */
	public MdxModel getPortraitModel() {
		if (!this.portraitLoaded) {
			this.portraitModel = this.portraitLoader.get();
			this.portraitLoaded = true;
		}
		return this.portraitModel;
	}

	public MdxModel getSpecialArtModel() {
		return this.specialArtModel;
	}

	public ArgbImage getBuildingPathingPixelMap() {
		return this.buildingPathingPixelMap;
	}

	public float getMaxPitch() {
		return this.maxPitch;
	}

	public float getMaxRoll() {
		return this.maxRoll;
	}

	public float getElevationSampleRadius() {
		return this.sampleRadius;
	}

	/** At how many points around a unit the ground is looked at for its height; with 0 or 1 it stands on its centre. */
	public int getElevationPoints() {
		return this.elevationPoints;
	}

	public boolean isAllowCustomTeamColor() {
		return this.allowCustomTeamColor;
	}

	public int getTeamColor() {
		return this.teamColor;
	}

	public float getAnimationRunSpeed() {
		return this.animationRunSpeed;
	}

	public float getAnimationWalkSpeed() {
		return this.animationWalkSpeed;
	}

	public float getScalingValue() {
		return this.scalingValue;
	}

	public String getBuildingShadow() {
		return this.buildingShadow;
	}

	public String getUberSplat() {
		return this.uberSplat;
	}

	public float getUberSplatScaleValue() {
		return this.uberSplatScaleValue;
	}

	public EnumSet<SecondaryTag> getRequiredAnimationNamesForAttachments() {
		return this.requiredAnimationNamesForAttachments;
	}

	public EnumSet<SecondaryTag> getRequiredAnimationNames() {
		return this.requiredAnimationNames;
	}

	public RenderShadowType getRenderShadowType() {
		return this.renderShadowType;
	}

	public UnitSoundset getSoundset() {
		return this.soundset;
	}

	/** The tint the simulation gives units of the type, where a graphics package draws them in another one. */
	public void setSimulationTint(final Vector3 tint) {
		this.simulationTint = tint;
	}

	/** The color a unit is drawn with: the package's own tint for one that has the tint of its type. */
	public float[] drawnColor(final float r, final float g, final float b, final float a) {
		final Vector3 tint = this.simulationTint;
		if ((tint != null) && (tint.x == r) && (tint.y == g) && (tint.z == b)) {
			return new float[] { this.tintingColor.x, this.tintingColor.y, this.tintingColor.z, a };
		}
		return new float[] { r, g, b, a };
	}

	public Vector3 getTintingColor() {
		return this.tintingColor;
	}

	public float getSelectScale() {
		return this.selectScale;
	}

	public float getSelectHeight() {
		return this.selectHeight;
	}

	public int getOrientationInterpolation() {
		return this.orientationInterpolation;
	}

	public float getBlendTime() {
		return this.blendTime;
	}

	@Override
	public WorldEditorDataType getType() {
		return WorldEditorDataType.UNITS;
	}
}
