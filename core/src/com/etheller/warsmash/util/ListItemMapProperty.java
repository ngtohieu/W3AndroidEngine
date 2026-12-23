package com.etheller.warsmash.util;

import java.io.IOException;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.MapNames;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

public class ListItemMapProperty extends AbstractListItemProperty {

	public final String mapName;
	public final int playerCount;
	public final MapType mapType;
	/** Set for a map listed only to say why it cannot be played; such entries come last. */
	public final boolean unreadable;

	public ListItemMapProperty(ListItemEnum dataType, String rawValue, GameUI gameUI, DataSource data) {
		super(dataType, rawValue);

		try {
			final War3Map map = War3MapViewer.beginLoadingMap(data, rawValue);
			try {
				final War3MapW3i mapInfo = map.readMapInformation();
				if (!MapNames.isMap(map, mapInfo)) {
					throw new IOException("The map information names no player and there is no script");
				}
				final WTS wtsFile = Warcraft3MapObjectData.loadWTS(map);
				gameUI.setMapStrings(wtsFile);

				final String mapNameString = gameUI.getTrigStr(mapInfo.getName());
				this.mapName = MapNames.shown(mapNameString == null ? mapInfo.getName() : mapNameString, rawValue);
				this.playerCount = mapInfo.getPlayers().size();
				this.mapType = (mapInfo.hasFlag(War3MapW3iFlags.MELEE_MAP)) ? MapType.MELEE_MAP : MapType.CUSTOM_MAP;
			}
			finally {
				map.close();
			}
			this.unreadable = false;
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** A map whose information was read before, for a list that does not open the maps again. */
	public ListItemMapProperty(final String rawValue, final String mapName, final int playerCount,
			final boolean melee) {
		this(rawValue, mapName, playerCount, melee, false);
	}

	public ListItemMapProperty(final String rawValue, final String mapName, final int playerCount,
			final boolean melee, final boolean unreadable) {
		super(ListItemEnum.ITEM_MAP, rawValue);
		this.unreadable = unreadable;
		this.mapName = mapName;
		this.playerCount = playerCount;
		this.mapType = melee ? MapType.MELEE_MAP : MapType.CUSTOM_MAP;
	}

	@Override
	public int compare(AbstractListItemProperty itemProperty) {
		if (getItemType() != itemProperty.getItemType()) {
			throw new RuntimeException("Cannot compare with mix items");
		}
		final ListItemMapProperty mapProperty = (ListItemMapProperty) itemProperty;
		if (this.unreadable != mapProperty.unreadable) {
			return this.unreadable ? 1 : -1;
		}
		if (this.playerCount == mapProperty.playerCount) {
			return this.mapName.compareTo(mapProperty.mapName);
		}
		else {
			return Integer.compare(this.playerCount, mapProperty.playerCount);
		}
	}
}
