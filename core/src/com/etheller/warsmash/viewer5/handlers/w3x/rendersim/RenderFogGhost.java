package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.BuildingShadow;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.AllyColorFilter;

/**
 * A building as the local player last saw it, left standing in the fog. Measured on 1.29: a building that goes into
 * fog stays drawn there, still and darkened by the fog, with the model and team colour it had when last seen, on the
 * minimap too; what happens to it in the fog (death, a new owner, an upgrade) shows only once the place is seen again.
 */
public final class RenderFogGhost {
	/** Null in a loaded game for a building that was gone when the game was saved. */
	private final CUnit unit;
	private final RenderUnitType typeData;
	private final boolean hero;
	private final float x;
	private final float y;
	private final int fakePlayerIndex;
	private final int colorIndex;
	private final boolean minimapIconHidden;
	private final boolean usesAltMinimapIcon;
	private final boolean frameMode;
	private final int teamRelation;
	private final int minimapLandmarkKind;
	private final MdxComplexInstance instance;
	private final float[] baseColor = new float[4];
	private RenderUnit renderUnit;
	private BuildingShadow buildingShadow;
	private SplatMover uberSplat;
	private int shownTeamColor = -1;
	private byte fogShade;
	private int fogMode;
	private boolean shaded;
	private final float[] fogColor = new float[3];
	private boolean masked;
	private final String buildingShadowFile;
	private boolean buildingShadowMasked;
	/** Whether the marks on the ground are its own and no more those of the building. */
	private boolean ownDecals;

	public RenderFogGhost(final War3MapViewer map, final RenderUnit source) {
		this.unit = source.getSimulationUnit();
		this.typeData = source.getTypeData();
		this.renderUnit = source;
		this.x = source.location[0];
		this.y = source.location[1];
		// with a presentation clock what the unit was when last seen comes from the frames, through its peer
		this.frameMode = map.getPresentation() != null;
		this.fakePlayerIndex = this.frameMode ? source.getFrameTeamPlayer() : this.unit.getFakePlayerIndex();
		this.teamRelation = this.frameMode ? source.getFrameTeamRelation() : 0;
		// The frames do not say it: a building is no hero but by a script's own data.
		this.hero = !this.frameMode && this.unit.isHero();
		this.colorIndex = source.playerIndex;
		this.minimapIconHidden = this.frameMode ? source.isFrameMinimapIconHidden() : this.unit.isHideMinimapIcon();
		this.usesAltMinimapIcon = this.frameMode ? source.isFrameUsesAltMinimapIcon()
				: this.unit.isUsesAltMinimapIcon();
		this.minimapLandmarkKind = this.frameMode ? source.getMinimapLandmarkKind()
				: RenderUnit.minimapLandmarkKindOf(this.unit);
		this.buildingShadowFile = source.getTypeData().getBuildingShadow();
		final MdxComplexInstance seen = source.instance;
		this.instance = (MdxComplexInstance) ((MdxModel) seen.model).addInstance();
		this.instance.setTransformation(seen.localLocation, seen.localRotation, seen.localScale);
		this.instance.copyReplaceableTexturesFrom(seen);
		System.arraycopy(seen.vertexColor, 0, this.baseColor, 0, this.baseColor.length);
		this.instance.setSequenceLoopMode(seen.sequenceLoopMode);
		this.instance.setSequence(seen.sequence);
		this.instance.setFrame(seen.frame);
		show(map);
	}

	private RenderFogGhost(final War3MapViewer map, final SavedFogGhost saved, final RenderUnitType typeData) {
		this.unit = saved.unit;
		this.typeData = typeData;
		this.x = saved.x;
		this.y = saved.y;
		this.frameMode = map.getPresentation() != null;
		this.fakePlayerIndex = saved.fakePlayerIndex;
		this.teamRelation = saved.teamRelation;
		this.hero = saved.hero;
		this.colorIndex = saved.colorIndex;
		this.minimapIconHidden = saved.minimapIconHidden;
		this.usesAltMinimapIcon = saved.usesAltMinimapIcon;
		this.minimapLandmarkKind = saved.minimapLandmarkKind;
		this.buildingShadowFile = typeData.getBuildingShadow();
		this.instance = (MdxComplexInstance) typeData.getModel().addInstance();
		final float[] placement = saved.placement;
		this.instance.setTransformation(new Vector3(placement[0], placement[1], placement[2]),
				new Quaternion(placement[3], placement[4], placement[5], placement[6]),
				new Vector3(placement[7], placement[8], placement[9]));
		System.arraycopy(saved.color, 0, this.baseColor, 0, this.baseColor.length);
		if (saved.sequence != null) {
			showSequence(saved);
		}
		show(map);
	}

	private void show(final War3MapViewer map) {
		this.instance.setAnimationSpeed(0);
		this.instance.emittersSuppressed = true;
		this.instance.setScene(map.worldScene);
		updateColors(map);
	}

	/** The game may be loaded with other graphics than it was saved with; a model without the sequence stands. */
	private void showSequence(final SavedFogGhost saved) {
		final List<Sequence> sequences = ((MdxModel) this.instance.model).getSequences();
		int index = saved.sequenceIndex;
		if ((index >= sequences.size()) || !sequences.get(index).getName().equals(saved.sequence)) {
			index = sequences.size() - 1;
			while ((index >= 0) && !sequences.get(index).getName().equals(saved.sequence)) {
				index--;
			}
		}
		if (index < 0) {
			SequenceUtils.randomStandSequence(this.instance);
			return;
		}
		this.instance.setSequence(index);
		this.instance.setFrame(
				this.instance.clampFrame((int) sequences.get(index).getInterval()[0] + saved.sequenceTime));
	}

	public SavedFogGhost capture(final War3MapViewer map) {
		final SavedFogGhost saved = new SavedFogGhost();
		saved.unit = this.renderUnit == null ? null : this.unit;
		saved.typeId = map.getUnitTypeId(this.typeData).getValue();
		saved.x = this.x;
		saved.y = this.y;
		saved.fakePlayerIndex = this.fakePlayerIndex;
		saved.colorIndex = this.colorIndex;
		saved.teamRelation = this.frameMode ? this.teamRelation
				: AllyColorFilter.relation(map.simulation, map.getLocalPlayerIndex(), this.fakePlayerIndex);
		saved.minimapLandmarkKind = this.minimapLandmarkKind;
		saved.minimapIconHidden = this.minimapIconHidden;
		saved.usesAltMinimapIcon = this.usesAltMinimapIcon;
		saved.hero = this.hero;
		final Vector3 location = this.instance.localLocation;
		final Quaternion rotation = this.instance.localRotation;
		final Vector3 scale = this.instance.localScale;
		saved.placement = new float[] { location.x, location.y, location.z, rotation.x, rotation.y, rotation.z,
				rotation.w, scale.x, scale.y, scale.z };
		saved.color = this.baseColor.clone();
		if (this.instance.sequence != -1) {
			final Sequence sequence = ((MdxModel) this.instance.model).getSequences().get(this.instance.sequence);
			saved.sequence = sequence.getName();
			saved.sequenceIndex = this.instance.sequence;
			saved.sequenceTime = this.instance.frame - (int) sequence.getInterval()[0];
		}
		// While the building is there as it was the marks on the ground are its own, unless it was taken off the map.
		final boolean ofUnit = (this.renderUnit != null) && !this.ownDecals;
		saved.shadowShown = ofUnit ? this.renderUnit.hasBuildingDecals()
				: (this.buildingShadow != null) || this.buildingShadowMasked;
		saved.uberSplatShown = ofUnit ? this.renderUnit.hasBuildingDecals() : this.uberSplat != null;
		return saved;
	}

	/** The counterpart of {@link #capture}; null when the game's data no longer has the type. */
	public static RenderFogGhost restore(final War3MapViewer map, final SavedFogGhost saved) {
		final RenderUnitType typeData = map.getUnitTypeData(new War3ID(saved.typeId));
		if (typeData == null) {
			return null;
		}
		final RenderFogGhost ghost = new RenderFogGhost(map, saved, typeData);
		final RenderUnit standing = saved.unit == null ? null : map.getRenderPeer(saved.unit);
		if ((standing != null) && standing.remembersFogGhost(ghost)) {
			ghost.renderUnit = standing;
			if (!saved.unit.isHidden()) {
				return ghost;
			}
		}
		// A building that is gone, covered by another, or no longer what was seen there, may not show that by the marks on the ground.
		ghost.ownDecals = true;
		if (saved.shadowShown && (ghost.buildingShadowFile != null)) {
			ghost.buildingShadow = map.terrain.addShadow(ghost.buildingShadowFile, ghost.x, ghost.y);
		}
		if (saved.uberSplatShown && (typeData.getUberSplat() != null)) {
			ghost.uberSplat = map.addUberSplatIngame(ghost.x, ghost.y, typeData.getUberSplat(),
					typeData.getUberSplatScaleValue());
		}
		return ghost;
	}

	RenderUnitType getTypeData() {
		return this.typeData;
	}

	/**
	 * Keeps the ground texture and shadow of the building, so that neither its removal nor a change of it shows.
	 */
	void takeBuildingDecals(final BuildingShadow buildingShadow, final SplatMover uberSplat) {
		this.buildingShadow = buildingShadow;
		this.uberSplat = uberSplat;
		this.ownDecals = true;
		// Under the mask the building had already taken its shadow away.
		this.buildingShadowMasked = (buildingShadow == null) && this.masked;
	}

	boolean hasOwnDecals() {
		return this.ownDecals;
	}

	void unitRemoved() {
		this.renderUnit = null;
	}

	/**
	 * Returns true once the place is seen again and the ghost is gone.
	 */
	public boolean update(final War3MapViewer map) {
		final PathingGrid pathingGrid = map.simulation.getPathingGrid();
		final int indexX = pathingGrid.getFogOfWarIndexX(this.x);
		final int indexY = pathingGrid.getFogOfWarIndexY(this.y);
		final CFogState state = map.getFogOfWar().getFogState(map.simulation, indexX, indexY);
		if (CFogState.VISIBLE.equals(state)) {
			remove(map);
			return true;
		}
		// Under the black mask (a fog modifier or a script can mask an explored place again) nothing is shown, not
		// even what was seen there before, on the minimap neither.
		final boolean nowMasked = CFogState.MASKED.equals(state);
		if (nowMasked != this.masked) {
			this.masked = nowMasked;
			if (nowMasked) {
				this.instance.hide();
				if (this.uberSplat != null) {
					this.uberSplat.hide();
				}
				if (this.buildingShadow != null) {
					this.buildingShadow.remove();
					this.buildingShadow = null;
					this.buildingShadowMasked = true;
				}
			}
			else {
				this.instance.show();
				if (this.uberSplat != null) {
					this.uberSplat.show(map.terrain.centerOffset);
				}
				if (this.buildingShadowMasked) {
					this.buildingShadowMasked = false;
					if (this.buildingShadowFile != null) {
						this.buildingShadow = map.terrain.addShadow(this.buildingShadowFile, this.x, this.y);
					}
				}
			}
			if (this.renderUnit != null) {
				this.renderUnit.fogGhostMaskChanged(map);
			}
		}
		updateColors(map);
		return false;
	}

	/** Whether the ghost is drawn: not while its place is under the black mask. */
	public boolean isShown() {
		return !this.masked;
	}

	public void remove(final War3MapViewer map) {
		map.worldScene.removeInstance(this.instance);
		if (this.buildingShadow != null) {
			this.buildingShadow.remove();
			this.buildingShadow = null;
		}
		if (this.uberSplat != null) {
			this.uberSplat.destroy(Gdx.gl30, map.terrain.centerOffset);
			this.uberSplat = null;
		}
		if (this.renderUnit != null) {
			this.renderUnit.fogGhostRemoved(this);
			this.renderUnit = null;
		}
	}

	private void updateColors(final War3MapViewer map) {
		final int teamColor = this.frameMode
				? map.getAllyColorFilter().worldColorOfRelation(this.teamRelation, this.colorIndex)
				: map.getAllyColorFilter().worldColor(map.simulation, map.getLocalPlayerIndex(),
						this.fakePlayerIndex, this.colorIndex);
		if (teamColor != this.shownTeamColor) {
			this.shownTeamColor = teamColor;
			this.instance.setTeamColor(teamColor);
		}
		final PathingGrid pathingGrid = map.simulation.getPathingGrid();
		final byte shade = map.getFogShade(map.getFogOfWar()
				.getFogState(map.simulation, pathingGrid.getFogOfWarIndexX(this.x), pathingGrid.getFogOfWarIndexY(this.y))
				.getMask());
		// The fog at the world's edge can be switched while the place keeps its shade.
		final int mode = map.terrain.objectFogMode(this.x, this.y);
		if (!this.shaded || (shade != this.fogShade) || (mode != this.fogMode)) {
			this.shaded = true;
			this.fogShade = shade;
			this.fogMode = mode;
			final float[] color = this.fogColor;
			map.terrain.readObjectFogColor(shade & 0xFF, this.x, this.y, color);
			this.instance.setVertexColor(this.baseColor[0] * color[0], this.baseColor[1] * color[1],
					this.baseColor[2] * color[2], this.baseColor[3]);
		}
	}

	/** Null in a loaded game for a building that was gone when the game was saved. */
	public CUnit getUnit() {
		return this.unit;
	}

	public boolean isHero() {
		return this.hero;
	}

	public float getX() {
		return this.x;
	}

	public float getY() {
		return this.y;
	}

	public int getFakePlayerIndex() {
		return this.fakePlayerIndex;
	}

	public boolean isUsesAltMinimapIcon() {
		return this.usesAltMinimapIcon;
	}

	public int getMinimapLandmarkKind() {
		return this.minimapLandmarkKind;
	}

	public boolean isMinimapIconHidden() {
		return this.minimapIconHidden;
	}
}
