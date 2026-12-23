package com.etheller.warsmash.parsers.w3x.objectdata;

import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Map.Entry;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.units.custom.ObjectDataChangeEntry;
import com.etheller.warsmash.units.custom.ObjectMap;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.units.custom.War3ObjectDataChangeset;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;

/**
 * The object editor changes of a map and its campaign: the campaign's tables first, the map's over them. The art tables
 * of a custom campaign come before all of them.
 */
final class MapObjectChangesets {
	final War3ObjectDataChangeset units = new War3ObjectDataChangeset('u');
	final War3ObjectDataChangeset items = new War3ObjectDataChangeset('t');
	final War3ObjectDataChangeset doodads = new War3ObjectDataChangeset('d');
	final War3ObjectDataChangeset destructables = new War3ObjectDataChangeset('b');
	final War3ObjectDataChangeset abilities = new War3ObjectDataChangeset('a');
	final War3ObjectDataChangeset buffs = new War3ObjectDataChangeset('h');
	final War3ObjectDataChangeset upgrades = new War3ObjectDataChangeset('q');

	private final DataSource dataSource;
	private final boolean inlineWTS;

	MapObjectChangesets(final DataSource dataSource, final boolean inlineWTS) {
		this.dataSource = dataSource;
		this.inlineWTS = inlineWTS;
	}

	static MapObjectChangesets read(final DataSource dataSource, final boolean inlineWTS, final WTS wts,
			final WTS campaignWTS, final WarcraftData standardUnits, final WarcraftData standardItems)
			throws IOException {
		final MapObjectChangesets changesets = new MapObjectChangesets(dataSource, inlineWTS);
		// The art of a custom campaign's objects (a Reforged campaign keeps it in its own skin tables) comes before
		// the map's tables: a mission's own art for an object stays over the campaign's.
		changesets.load(changesets.units, "war3campaignSkin.w3u", campaignWTS);
		changesets.load(changesets.items, "war3campaignSkin.w3t", campaignWTS);
		changesets.load(changesets.doodads, "war3campaignSkin.w3d", campaignWTS);
		changesets.load(changesets.destructables, "war3campaignSkin.w3b", campaignWTS);
		changesets.load(changesets.abilities, "war3campaignSkin.w3a", campaignWTS);
		changesets.load(changesets.buffs, "war3campaignSkin.w3h", campaignWTS);
		changesets.load(changesets.upgrades, "war3campaignSkin.w3q", campaignWTS);
		// The campaign's own tables are the base of all its missions: a mission's tables, read after them, change
		// only the fields they set (a campaign lists every unit of every faction on a building, the mission keeps the
		// ones its player trains).
		final boolean campaignUnits = changesets.load(changesets.units, "war3campaign.w3u", campaignWTS);
		changesets.load(changesets.items, "war3campaign.w3t", campaignWTS);
		changesets.load(changesets.doodads, "war3campaign.w3d", campaignWTS);
		changesets.load(changesets.destructables, "war3campaign.w3b", campaignWTS);
		changesets.load(changesets.abilities, "war3campaign.w3a", campaignWTS);
		changesets.load(changesets.buffs, "war3campaign.w3h", campaignWTS);
		changesets.load(changesets.upgrades, "war3campaign.w3q", campaignWTS);
		final boolean mapUnits = changesets.load(changesets.units, "war3map.w3u", wts);
		if (campaignUnits || mapUnits) {
			// push unit changes to items.... as a Reign of Chaos support...
			changesets.moveItems(changesets.units.getOriginal(), changesets.items.getOriginal(), standardUnits,
					standardItems);
			changesets.moveItems(changesets.units.getCustom(), changesets.items.getCustom(), standardUnits,
					standardItems);
		}
		changesets.load(changesets.units, "war3mapSkin.w3u", wts);
		// ================== REMOVE LATER =====================
		changesets.load(changesets.units, "war3mod.w3u", wts);
		// =====================================================
		changesets.load(changesets.items, "war3map.w3t", wts);
		changesets.load(changesets.items, "war3mapSkin.w3t", wts);
		changesets.load(changesets.doodads, "war3map.w3d", wts);
		changesets.load(changesets.doodads, "war3mapSkin.w3d", wts);
		changesets.load(changesets.destructables, "war3map.w3b", wts);
		changesets.load(changesets.destructables, "war3mapSkin.w3b", wts);
		changesets.load(changesets.abilities, "war3map.w3a", wts);
		changesets.load(changesets.abilities, "war3mapSkin.w3a", wts);
		changesets.load(changesets.buffs, "war3map.w3h", wts);
		changesets.load(changesets.buffs, "war3mapSkin.w3h", wts);
		changesets.load(changesets.upgrades, "war3map.w3q", wts);
		changesets.load(changesets.upgrades, "war3mapSkin.w3q", wts);
		return changesets;
	}

	/**
	 * A table that cannot be read is left out instead of stopping the load, and of a damaged one only the objects before
	 * the damage are taken: the map still starts, as it does with the doodad table that map protectors scramble. The data
	 * source refuses both where all machines have to play the same game.
	 */
	private boolean load(final War3ObjectDataChangeset changeset, final String file, final WTS wts)
			throws IOException {
		try {
			return this.dataSource.has(file) && read(changeset, file, wts);
		}
		catch (final IOException e) {
			this.dataSource.leaveOut(file, "its object changes are left out", e);
			return false;
		}
	}

	boolean read(final War3ObjectDataChangeset changeset, final String file, final WTS wts)
			throws IOException {
		final InputStream stream = this.dataSource.getResourceAsStream(file);
		if (stream == null) {
			throw new IOException(file + " is listed in the map but cannot be read");
		}
		try (InputStream open = stream) {
			changeset.load(open, wts, this.inlineWTS);
		}
		catch (final IOException e) {
			throw new IOException(file + ": " + e.getMessage(), e);
		}
		for (final String problem : changeset.getProblems()) {
			DataErrors.report(DataErrors.BAD_ENTRY, file + ": " + problem, file + ": " + problem);
		}
		final IOException damage = changeset.getDamage();
		if (damage != null) {
			// Refused where all machines have to play the same game: the damage may be this one's alone.
			this.dataSource.leaveOut(file, "only what stands before the damaged place is used",
					new IOException(file + ": " + damage.getMessage(), damage));
		}
		return true;
	}

	private void moveItems(final ObjectMap unitEntries, final ObjectMap itemEntries,
			final WarcraftData standardUnits, final WarcraftData standardItems) {
		final Iterator<Entry<War3ID, ObjectDataChangeEntry>> entryIterator = unitEntries.iterator();
		while (entryIterator.hasNext()) {
			final Entry<War3ID, ObjectDataChangeEntry> entry = entryIterator.next();
			final String oldIdString = entry.getValue().getOldId().toString();
			if ((standardUnits.get(oldIdString) == null) && (standardItems.get(oldIdString) != null)) {
				itemEntries.put(entry.getKey(), entry.getValue());
				entryIterator.remove();
			}
		}
	}
}
