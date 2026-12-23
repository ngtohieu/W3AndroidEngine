package com.etheller.warsmash.parsers.w3x.unitsdoo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataOutputStream;

public class Unit {
	/**
	 * Which optional fields a units file holds. The files of one version differ in them (a Reforged save of a classic
	 * map has the skin id but not the item table and hero attributes of its version), so the layout is told apart from
	 * the file itself where its header does not say.
	 */
	public static final class Layout {
		final boolean skinId;
		final boolean itemTable;
		final boolean heroAttributes;
		final boolean v12Fields;

		public Layout(final boolean skinId, final boolean itemTable, final boolean heroAttributes,
				final boolean v12Fields) {
			this.skinId = skinId;
			this.itemTable = itemTable;
			this.heroAttributes = heroAttributes;
			this.v12Fields = v12Fields;
		}

		boolean sameAs(final Layout other) {
			return (this.skinId == other.skinId) && (this.itemTable == other.itemTable)
					&& (this.heroAttributes == other.heroAttributes) && (this.v12Fields == other.v12Fields);
		}

		/** The layout the version, the subversion and the editor version of the map tell. */
		public static Layout of(final int version, final long subversion, final War3MapW3i mapInformation) {
			return of(version, subversion,
					((mapInformation.getGameVersionMajor() * 100) + mapInformation.getGameVersionMinor()) >= 132);
		}

		/**
		 * The item table exists from the subversion 11 of format 8 on, the hero attributes also in the subversion 10
		 * of it; the formats between 8 and 12 are not known, they keep what format 8 has.
		 */
		public static Layout of(final int version, final long subversion, final boolean skinId) {
			final boolean format8 = (version > 7) && (version < 12);
			return new Layout(skinId, (format8 && (subversion >= 11)) || (version >= 13),
					(format8 && (subversion >= 10)) || (version >= 13), version >= 12);
		}
	}

	private War3ID id;
	private War3ID skinId;
	private int variation;
	private final float[] location = new float[3];
	private float angle;
	private final float[] scale = new float[3];
	private short flags;
	private int player;
	private int unknown;
	private int hitpoints = -1;
	private int mana = -1;
	/**
	 * @since 8
	 */
	private int droppedItemTable = 0;
	private final List<DroppedItemSet> droppedItemSets = new ArrayList<>();
	private int goldAmount;
	private float targetAcquisition;
	private int heroLevel;
	/**
	 * @since 8
	 */
	private int heroStrength;
	/**
	 * @since 8
	 */
	private int heroAgility;
	/**
	 * @since 8
	 */
	private int heroIntelligence;
	private final List<InventoryItem> itemsInInventory = new ArrayList<>();
	private final List<ModifiedAbility> modifiedAbilities = new ArrayList<>();
	private int randomFlag;
	private final short[] level = new short[3];
	private short itemClass;
	private long unitGroup;
	private long positionInGroup;
	private final List<RandomUnit> randomUnitTables = new ArrayList<>();
	private int customTeamColor;
	private int waygate;
	private int creationNumber;
	// Version 12 and later (the 3.0 data) add fields of unknown meaning, kept as they are; version 12 alone drops the
	// item table and hero attributes.
	private int v12AfterSkin = -1;
	private final int[] v12AfterCreationNumber = new int[2];
	private final List<short[]> v12Entries = new ArrayList<>();

	public void load(final MapFileInput stream, final Layout layout) throws IOException {
		this.id = stream.readId();
		this.variation = stream.readInt();
		stream.readFloats(this.location);
		this.angle = stream.readFloat();
		stream.readFloats(this.scale);

		if (layout.skinId) {
			this.skinId = stream.readId();
		}
		else {
			this.skinId = this.id;
		}
		if (layout.v12Fields) {
			this.v12AfterSkin = stream.readInt();
		}

		this.flags = stream.readUInt8();
		this.player = stream.readInt();
		this.unknown = stream.readUInt16();
		this.hitpoints = stream.readInt();
		this.mana = stream.readInt();

		if (layout.itemTable) {
			this.droppedItemTable = stream.readInt();
		}

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			final DroppedItemSet set = new DroppedItemSet();

			set.load(stream);

			this.droppedItemSets.add(set);
		}

		this.goldAmount = stream.readInt();
		this.targetAcquisition = stream.readFloat();
		this.heroLevel = stream.readInt();

		if (layout.heroAttributes) {
			this.heroStrength = stream.readInt();
			this.heroAgility = stream.readInt();
			this.heroIntelligence = stream.readInt();
		}

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			final InventoryItem item = new InventoryItem();

			item.load(stream);

			this.itemsInInventory.add(item);
		}

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			final ModifiedAbility modifiedAbility = new ModifiedAbility();

			modifiedAbility.load(stream);

			this.modifiedAbilities.add(modifiedAbility);
		}

		this.randomFlag = stream.readInt();

		if (this.randomFlag == 0) {
			stream.readUInt8s(this.level);
			this.itemClass = stream.readUInt8();
		}
		else if (this.randomFlag == 1) {
			this.unitGroup = stream.readUInt32();
			this.positionInGroup = stream.readUInt32();
		}
		else if (this.randomFlag == 2) {
			for (int i = 0, l = stream.readInt(); i < l; i++) {
				final RandomUnit randomUnit = new RandomUnit();

				randomUnit.load(stream);

				this.randomUnitTables.add(randomUnit);
			}
		}

		this.customTeamColor = stream.readInt();
		this.waygate = stream.readInt();
		this.creationNumber = stream.readInt();
		if (layout.v12Fields) {
			this.v12AfterCreationNumber[0] = stream.readInt();
			this.v12AfterCreationNumber[1] = stream.readInt();
			for (int i = 0, l = stream.readInt(); i < l; i++) {
				final short[] entry = new short[36];
				stream.readUInt8s(entry);
				this.v12Entries.add(entry);
			}
		}
	}

	public void save(final LittleEndianDataOutputStream stream, final Layout layout) throws IOException {
		ParseUtils.writeWar3ID(stream, this.id);
		stream.writeInt(this.variation);
		ParseUtils.writeFloatArray(stream, this.location);
		stream.writeFloat(this.angle);
		ParseUtils.writeFloatArray(stream, this.scale);

		if (layout.skinId) {
			War3ID skinToWrite = this.skinId;
			if (skinToWrite == null) {
				skinToWrite = this.id;
			}
			ParseUtils.writeWar3ID(stream, skinToWrite);
		}
		if (layout.v12Fields) {
			stream.writeInt(this.v12AfterSkin);
		}

		ParseUtils.writeUInt8(stream, this.flags);
		stream.writeInt(this.player);
		ParseUtils.writeUInt16(stream, this.unknown);
		stream.writeInt(this.hitpoints);
		stream.writeInt(this.mana);

		if (layout.itemTable) {
			stream.writeInt(this.droppedItemTable);
		}

		stream.writeInt(this.droppedItemSets.size());

		for (final DroppedItemSet droppedItemSet : this.droppedItemSets) {
			droppedItemSet.save(stream);
		}

		stream.writeInt(this.goldAmount);
		stream.writeFloat(this.targetAcquisition);
		stream.writeInt(this.heroLevel);

		if (layout.heroAttributes) {
			stream.writeInt(this.heroStrength);
			stream.writeInt(this.heroAgility);
			stream.writeInt(this.heroIntelligence);
		}

		stream.writeInt(this.itemsInInventory.size());

		for (final InventoryItem itemInInventory : this.itemsInInventory) {
			itemInInventory.save(stream);
		}

		stream.writeInt(this.modifiedAbilities.size());

		for (final ModifiedAbility modifiedAbility : this.modifiedAbilities) {
			modifiedAbility.save(stream);
		}

		stream.writeInt(this.randomFlag);

		if (this.randomFlag == 0) {
			ParseUtils.writeUInt8Array(stream, this.level);
			ParseUtils.writeUInt8(stream, this.itemClass);
		}
		else if (this.randomFlag == 1) {
			ParseUtils.writeUInt32(stream, this.unitGroup);
			ParseUtils.writeUInt32(stream, this.positionInGroup);
		}
		else if (this.randomFlag == 2) {
			stream.writeInt(this.randomUnitTables.size());

			for (final RandomUnit randomUnitTable : this.randomUnitTables) {
				randomUnitTable.save(stream);
			}
		}

		stream.writeInt(this.customTeamColor);
		stream.writeInt(this.waygate);
		stream.writeInt(this.creationNumber);
		if (layout.v12Fields) {
			stream.writeInt(this.v12AfterCreationNumber[0]);
			stream.writeInt(this.v12AfterCreationNumber[1]);
			stream.writeInt(this.v12Entries.size());
			for (final short[] entry : this.v12Entries) {
				ParseUtils.writeUInt8Array(stream, entry);
			}
		}
	}

	public int getByteLength(final Layout layout) {
		int size = 91;

		if (layout.skinId) {
			size += 4;
		}
		if (layout.itemTable) {
			size += 4;
		}
		if (layout.heroAttributes) {
			size += 12;
		}
		if (layout.v12Fields) {
			size += 16 + (36 * this.v12Entries.size());
		}

		for (final DroppedItemSet droppedItemSet : this.droppedItemSets) {
			size += droppedItemSet.getByteLength();
		}

		size += this.itemsInInventory.size() * 8;

		size += this.modifiedAbilities.size() * 12;

		if (this.randomFlag == 0) {
			size += 4;
		}
		else if (this.randomFlag == 1) {
			size += 8;
		}
		else if (this.randomFlag == 2) {
			size += 4 + (this.randomUnitTables.size() * 8);
		}

		return size;
	}

	/**
	 * Whether the fields read look like those of a placed unit: a printable raw code, a player slot, finite
	 * coordinates and one of the three random kinds. Layouts of the same size read different fields out of the same
	 * bytes; a wrong one comes out implausible.
	 */
	boolean isPlausible() {
		final String code = this.id.asStringValue();
		for (int i = 0; i < code.length(); i++) {
			if ((code.charAt(i) < 0x20) || (code.charAt(i) > 0x7E)) {
				return false;
			}
		}
		for (final float value : this.location) {
			if (Float.isNaN(value) || Float.isInfinite(value)) {
				return false;
			}
		}
		return (this.player >= 0) && (this.player < 32) && (this.randomFlag >= 0) && (this.randomFlag <= 2);
	}

	public War3ID getId() {
		return this.id;
	}

	public int getVariation() {
		return this.variation;
	}

	public float[] getLocation() {
		return this.location;
	}

	public float getAngle() {
		return this.angle;
	}

	public float[] getScale() {
		return this.scale;
	}

	public short getFlags() {
		return this.flags;
	}

	public int getPlayer() {
		return this.player;
	}

	public int getUnknown() {
		return this.unknown;
	}

	public int getHitpoints() {
		return this.hitpoints;
	}

	public int getMana() {
		return this.mana;
	}

	public int getDroppedItemTable() {
		return this.droppedItemTable;
	}

	public List<DroppedItemSet> getDroppedItemSets() {
		return this.droppedItemSets;
	}

	public int getGoldAmount() {
		return this.goldAmount;
	}

	public float getTargetAcquisition() {
		return this.targetAcquisition;
	}

	public int getHeroLevel() {
		return this.heroLevel;
	}

	public int getHeroStrength() {
		return this.heroStrength;
	}

	public int getHeroAgility() {
		return this.heroAgility;
	}

	public int getHeroIntelligence() {
		return this.heroIntelligence;
	}

	public List<InventoryItem> getItemsInInventory() {
		return this.itemsInInventory;
	}

	public List<ModifiedAbility> getModifiedAbilities() {
		return this.modifiedAbilities;
	}

	public int getRandomFlag() {
		return this.randomFlag;
	}

	public short[] getLevel() {
		return this.level;
	}

	public short getItemClass() {
		return this.itemClass;
	}

	public long getUnitGroup() {
		return this.unitGroup;
	}

	public long getPositionInGroup() {
		return this.positionInGroup;
	}

	public List<RandomUnit> getRandomUnitTables() {
		return this.randomUnitTables;
	}

	public int getCustomTeamColor() {
		return this.customTeamColor;
	}

	public int getWaygate() {
		return this.waygate;
	}

	public int getCreationNumber() {
		return this.creationNumber;
	}

	public void setId(final War3ID id) {
		this.id = id;
	}

	public void setVariation(final int variation) {
		this.variation = variation;
	}

	public void setAngle(final float angle) {
		this.angle = angle;
	}

	public void setFlags(final short flags) {
		this.flags = flags;
	}

	public void setPlayer(final int player) {
		this.player = player;
	}

	public void setUnknown(final int unknown) {
		this.unknown = unknown;
	}

	public void setHitpoints(final int hitpoints) {
		this.hitpoints = hitpoints;
	}

	public void setMana(final int mana) {
		this.mana = mana;
	}

	public void setDroppedItemTable(final int droppedItemTable) {
		this.droppedItemTable = droppedItemTable;
	}

	public void setGoldAmount(final int goldAmount) {
		this.goldAmount = goldAmount;
	}

	public void setTargetAcquisition(final float targetAcquisition) {
		this.targetAcquisition = targetAcquisition;
	}

	public void setHeroLevel(final int heroLevel) {
		this.heroLevel = heroLevel;
	}

	public void setHeroStrength(final int heroStrength) {
		this.heroStrength = heroStrength;
	}

	public void setHeroAgility(final int heroAgility) {
		this.heroAgility = heroAgility;
	}

	public void setHeroIntelligence(final int heroIntelligence) {
		this.heroIntelligence = heroIntelligence;
	}

	public void setRandomFlag(final int randomFlag) {
		this.randomFlag = randomFlag;
	}

	public void setItemClass(final short itemClass) {
		this.itemClass = itemClass;
	}

	public void setUnitGroup(final long unitGroup) {
		this.unitGroup = unitGroup;
	}

	public void setPositionInGroup(final long positionInGroup) {
		this.positionInGroup = positionInGroup;
	}

	public void setCustomTeamColor(final int customTeamColor) {
		this.customTeamColor = customTeamColor;
	}

	public void setWaygate(final int waygate) {
		this.waygate = waygate;
	}

	public void setCreationNumber(final int creationNumber) {
		this.creationNumber = creationNumber;
	}
}
