package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;

/**
 * Leaderboard contents. LeaderboardGetPlayerIndex and the sort natives are measured against 1.29.
 */
public final class CLeaderboard extends AllocatedHandle implements SavedAddedFields {
	private final List<Item> items = new ArrayList<>();
	private String label = "";
	private boolean displayed;
	private boolean showLabel = true;
	private boolean showNames = true;
	private boolean showValues = true;
	private boolean showIcons = true;
	private int labelColor = -1;
	private int valueColor = -1;
	// Opaque white is -1 too, so whether a color was set is kept apart from the color.
	private boolean labelColorSet;
	private boolean valueColorSet;
	private int sizeByItemCount;
	private volatile int version;

	/**
	 * Goes up with every change; the interface, which draws on its own thread, lays the board out again when it moves. A
	 * script that writes what the board holds already, as maps do many times a second, changes nothing.
	 */
	public int getVersion() {
		return this.version;
	}

	private void changed() {
		this.version++;
	}

	private void changedIf(final boolean changed) {
		if (changed) {
			changed();
		}
	}

	public List<Item> getItems() {
		return this.items;
	}

	public int getItemCount() {
		return this.items.size();
	}

	public void addItem(final String label, final int value, final int playerIndex) {
		final int existing = getPlayerIndex(playerIndex);
		if (existing != -1) {
			setItemLabel(existing, label);
			setItemValue(existing, value);
		}
		else {
			final Item item = new Item();
			item.label = label;
			item.value = value;
			item.playerIndex = playerIndex;
			this.items.add(item);
			changed();
		}
	}

	public void removeItem(final int index) {
		if ((index >= 0) && (index < this.items.size())) {
			this.items.remove(index);
			changed();
		}
	}

	public void removePlayerItem(final int playerIndex) {
		removeItem(getPlayerIndex(playerIndex));
	}

	public void clear() {
		final boolean changed = !this.items.isEmpty();
		this.items.clear();
		changedIf(changed);
	}

	public boolean hasPlayerItem(final int playerIndex) {
		return getPlayerIndex(playerIndex) != -1;
	}

	public int getPlayerIndex(final int playerIndex) {
		for (int i = 0; i < this.items.size(); i++) {
			if (this.items.get(i).playerIndex == playerIndex) {
				return i;
			}
		}
		return -1;
	}

	public void sortByValue(final boolean ascending) {
		sort(Comparator.comparingInt(item -> item.value), ascending);
	}

	public void sortByPlayer(final boolean ascending) {
		sort(Comparator.comparingInt(item -> item.playerIndex), ascending);
	}

	public void sortByLabel(final boolean ascending) {
		sort(Comparator.comparing(item -> item.label), ascending);
	}

	private void sort(final Comparator<Item> comparator, final boolean ascending) {
		final Comparator<Item> order = ascending ? comparator : comparator.reversed();
		if (!isSorted(order)) {
			this.items.sort(order);
			changed();
		}
	}

	private boolean isSorted(final Comparator<Item> order) {
		for (int i = 1; i < this.items.size(); i++) {
			if (order.compare(this.items.get(i - 1), this.items.get(i)) > 0) {
				return false;
			}
		}
		return true;
	}

	public void setItemValue(final int index, final int value) {
		if ((index >= 0) && (index < this.items.size())) {
			final Item item = this.items.get(index);
			final boolean changed = item.value != value;
			item.value = value;
			changedIf(changed);
		}
	}

	public void setItemLabel(final int index, final String label) {
		if ((index >= 0) && (index < this.items.size())) {
			final Item item = this.items.get(index);
			final boolean changed = !Objects.equals(item.label, label);
			item.label = label;
			changedIf(changed);
		}
	}

	public void setItemStyle(final int index, final boolean showLabel, final boolean showValue,
			final boolean showIcon) {
		if ((index >= 0) && (index < this.items.size())) {
			final Item item = this.items.get(index);
			final boolean changed = (item.showLabel != showLabel) || (item.showValue != showValue)
					|| (item.showIcon != showIcon);
			item.showLabel = showLabel;
			item.showValue = showValue;
			item.showIcon = showIcon;
			changedIf(changed);
		}
	}

	public void setItemLabelColor(final int index, final int color) {
		if ((index >= 0) && (index < this.items.size())) {
			final Item item = this.items.get(index);
			final boolean changed = !item.labelColorSet || (item.labelColor != color);
			item.labelColor = color;
			item.labelColorSet = true;
			changedIf(changed);
		}
	}

	public void setItemValueColor(final int index, final int color) {
		if ((index >= 0) && (index < this.items.size())) {
			final Item item = this.items.get(index);
			final boolean changed = !item.valueColorSet || (item.valueColor != color);
			item.valueColor = color;
			item.valueColorSet = true;
			changedIf(changed);
		}
	}

	public String getLabel() {
		return this.label;
	}

	public void setLabel(final String label) {
		final String newLabel = label == null ? "" : label;
		final boolean changed = !newLabel.equals(this.label);
		this.label = newLabel;
		changedIf(changed);
	}

	public boolean isDisplayed() {
		return this.displayed;
	}

	public void setDisplayed(final boolean displayed) {
		final boolean changed = this.displayed != displayed;
		this.displayed = displayed;
		changedIf(changed);
	}

	public void setStyle(final boolean showLabel, final boolean showNames, final boolean showValues,
			final boolean showIcons) {
		final boolean changed = (this.showLabel != showLabel) || (this.showNames != showNames)
				|| (this.showValues != showValues) || (this.showIcons != showIcons);
		this.showLabel = showLabel;
		this.showNames = showNames;
		this.showValues = showValues;
		this.showIcons = showIcons;
		changedIf(changed);
	}

	public boolean isShowLabel() {
		return this.showLabel;
	}

	public boolean isShowNames() {
		return this.showNames;
	}

	public boolean isShowValues() {
		return this.showValues;
	}

	public void setLabelColor(final int color) {
		final boolean changed = !this.labelColorSet || (this.labelColor != color);
		this.labelColor = color;
		this.labelColorSet = true;
		changedIf(changed);
	}

	public int getLabelColor() {
		return this.labelColor;
	}

	public boolean isLabelColorSet() {
		return this.labelColorSet;
	}

	public void setValueColor(final int color) {
		final boolean changed = !this.valueColorSet || (this.valueColor != color);
		this.valueColor = color;
		this.valueColorSet = true;
		changedIf(changed);
	}

	public int getValueColor() {
		return this.valueColor;
	}

	public boolean isValueColorSet() {
		return this.valueColorSet;
	}

	public void setSizeByItemCount(final int count) {
		final boolean changed = this.sizeByItemCount != count;
		this.sizeByItemCount = count;
		changedIf(changed);
	}

	public int getSizeByItemCount() {
		return this.sizeByItemCount;
	}

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		this.labelColorSet = this.labelColor != -1;
		this.valueColorSet = this.valueColor != -1;
	}

	public static final class Item implements SavedAddedFields {
		public String label;
		public int value;
		public int playerIndex;
		public boolean showLabel = true;
		public boolean showValue = true;
		public boolean showIcon = true;
		public int labelColor = -1;
		public int valueColor = -1;
		public boolean labelColorSet;
		public boolean valueColorSet;

		@Override
		public void initAddedFields(final Set<String> fieldNames) {
			this.labelColorSet = this.labelColor != -1;
			this.valueColorSet = this.valueColor != -1;
		}
	}
}
