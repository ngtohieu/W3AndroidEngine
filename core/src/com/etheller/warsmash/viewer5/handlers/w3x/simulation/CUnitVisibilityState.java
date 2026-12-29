package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

final class CUnitVisibilityState {
	byte invisLevels = 0;
	final List<Integer> detectorLevels = new ArrayList<>(1);
	long detections = 0;
	// Players whose fog has shown this unit at least once: 1.29 reports such a unit fogged, not masked, even under
	// black mask set later.
	long seenByPlayers = 0;
	int ultravisionSources = 0;
	// Added to the sight radius by day and by night.
	float sightBonus;
	/** The changes of the sight radius still running; null if there never was one. */
	List<SightGlide> sightGlides;
	/** Off while the unit is made: what it is made with, it has at once. */
	@SavedDefault("true")
	boolean sightGlidesOn;
	// No human sees with the unit: it sees no farther than it acquires targets.
	boolean sightCapped;
	boolean hideMinimapIcon;
	// The unit's own Hide Minimap Display field (BlzSetUnitBooleanField): 0 follows the unit type, 1 hides, 2 shows.
	byte hideOnMinimapField;
	// The same for the hero fields Hide Hero Interface Icon, Hide Hero Minimap Display and Hide Hero Death Message.
	byte hideHeroBarField;
	byte hideHeroMinimapField;
	byte hideHeroDeathMsgField;
	long unselectablePlayers = 0;
	long untargetablePlayers = 0;
	@SavedTransient
	CUnitVisionStamp visionStamp;

	static final class SightGlide {
		final float change;
		final int endTick;

		SightGlide(final float change, final int endTick) {
			this.change = change;
			this.endTick = endTick;
		}
	}
}
