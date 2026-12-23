package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.WorldEditStrings;

/** The tables the drawn terrain and the simulation's are both made of. */
public final class TerrainTables {
	public final DataTable tiles;
	public final DataTable cliffTypes;
	public final DataTable water;
	private final DataSource dataSource;

	private TerrainTables(final DataSource dataSource, final WorldEditStrings worldEditStrings) throws IOException {
		this.dataSource = dataSource;
		this.tiles = read("TerrainArt\\Terrain.slk", worldEditStrings);
		this.cliffTypes = read("TerrainArt\\CliffTypes.slk", worldEditStrings);
		this.water = read("TerrainArt\\Water.slk", worldEditStrings);
	}

	public static TerrainTables read(final DataSource dataSource, final WorldEditStrings worldEditStrings)
			throws IOException {
		return new TerrainTables(dataSource, worldEditStrings);
	}

	private DataTable read(final String path, final WorldEditStrings worldEditStrings) throws IOException {
		final DataTable table = new DataTable(worldEditStrings);
		table.readSLK(this.dataSource, path);
		return table;
	}

	/** The tables the simulation reads: these, unless a graphics package is among their data, which it must not see. */
	public TerrainTables forSimulation(final WorldEditStrings worldEditStrings) throws IOException {
		final DataSource independent = this.dataSource.graphicsIndependent();
		return independent == this.dataSource ? this : new TerrainTables(independent, worldEditStrings);
	}

	public DataSource getDataSource() {
		return this.dataSource;
	}
}
