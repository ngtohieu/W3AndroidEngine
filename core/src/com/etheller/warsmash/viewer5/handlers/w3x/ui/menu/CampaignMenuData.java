package com.etheller.warsmash.viewer5.handlers.w3x.ui.menu;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.FogSettings;

public class CampaignMenuData {
	private final String header;
	private final String name;
	private final boolean defaultOpen;
	private final String background;
	private final FogSettings backgroundFogSettings;
	private final int cursor;
	private final String ambientSound;
	private final CampaignMission introCinematic;
	private final CampaignMission openCinematic;
	private final CampaignMission endCinematic;
	private final List<CampaignMission> missions = new ArrayList<>();

	public CampaignMenuData(final Element element) {
		this.header = element.getField("Header");
		this.name = element.getField("Name");
		this.defaultOpen = element.getFieldValue("DefaultOpen") == 1;
		this.background = element.getField("Background");
		this.backgroundFogSettings = new FogSettings();
		final int backgroundFogStyle = element.getFieldValue("BackgroundFogStyle") + 1;
		backgroundFogSettings.setStyleByIndex(backgroundFogStyle);
		this.backgroundFogSettings.color = new Color(element.getFieldFloatValue("BackgroundFogColor", 1) / 255f,
				element.getFieldFloatValue("BackgroundFogColor", 2) / 255f,
				element.getFieldFloatValue("BackgroundFogColor", 3) / 255f,
				element.getFieldFloatValue("BackgroundFogColor", 0) / 255f);
		this.backgroundFogSettings.density = element.getFieldFloatValue("BackgroundFogDensity");
		this.backgroundFogSettings.start = element.getFieldFloatValue("BackgroundFogStart");
		this.backgroundFogSettings.end = element.getFieldFloatValue("BackgroundFogEnd");
		this.backgroundFogSettings.readSceneFields(element, "BackgroundFog", 0);
		this.cursor = element.getFieldValue("Cursor");
		this.ambientSound = element.getField("AmbientSound");
		this.introCinematic = readMission(element, "IntroCinematic");
		this.openCinematic = readMission(element, "OpenCinematic");
		this.endCinematic = readMission(element, "EndCinematic");
		int missionIndex = 0;
		CampaignMission currentMission;
		while ((currentMission = readMission(element, "Mission" + missionIndex)) != null) {
			this.missions.add(currentMission);
			missionIndex++;
		}
	}

	/**
	 * A custom campaign's data: its texts and mission buttons, shown in the look (background, fog, cursor and sound)
	 * of the game's campaign of the race whose interface it asks for.
	 *
	 * @param look the game's campaign that lends its look, or null for the default one
	 */
	public CampaignMenuData(final String header, final String name, final CampaignMenuData look,
			final List<CampaignMission> missions) {
		this(header, name, look, null, missions);
	}

	/**
	 * @param background the campaign's own background model, which replaces the look's; null or empty for the look's
	 */
	public CampaignMenuData(final String header, final String name, final CampaignMenuData look,
			final String background, final List<CampaignMission> missions) {
		this.header = header;
		this.name = name;
		this.defaultOpen = true;
		this.background = (background != null) && !background.isEmpty() ? background
				: look != null ? look.background : "TutorialBackdrop";
		this.backgroundFogSettings = look != null ? look.backgroundFogSettings : new FogSettings();
		this.cursor = look != null ? look.cursor : 0;
		this.ambientSound = look != null ? look.ambientSound : "";
		this.introCinematic = null;
		this.openCinematic = null;
		this.endCinematic = null;
		this.missions.addAll(missions);
	}

	public String getHeader() {
		return this.header;
	}

	public String getName() {
		return this.name;
	}

	public boolean isDefaultOpen() {
		return this.defaultOpen;
	}

	public String getBackground() {
		return this.background;
	}

	public FogSettings getBackgroundFogSettings() {
		return backgroundFogSettings;
	}

	public int getCursor() {
		return this.cursor;
	}

	public String getAmbientSound() {
		return this.ambientSound;
	}

	public CampaignMission getIntroCinematic() {
		return this.introCinematic;
	}

	public CampaignMission getOpenCinematic() {
		return this.openCinematic;
	}

	public CampaignMission getEndCinematic() {
		return this.endCinematic;
	}

	public List<CampaignMission> getMissions() {
		return this.missions;
	}

	private static CampaignMission readMission(final Element element, final String field) {
		if ("".equals(element.getField(field, 0))) {
			return null;
		}
		final List<String> values = element.getFieldAsList(field);
		final List<String> files = new ArrayList<>();
		for (int i = 2; (values != null) && (i < values.size()); i++) {
			if (!values.get(i).isEmpty()) {
				files.add(values.get(i));
			}
		}
		return new CampaignMission(element.getField(field, 0), element.getField(field, 1), element.getField(field, 2),
				files);
	}
}
