package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import java.util.AbstractList;
import java.util.RandomAccess;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.IntFunction;

/**
 * The icons of an ability's levels, each made when it is first asked for: maps have abilities of thousands of levels, whose
 * texts took a frame and more to make at once, while a game shows one level at a time. An icon stays the same once it is
 * made, as scripts change its texts. Asked by the simulation's thread and by the interface's.
 */
final class LevelIcons extends AbstractList<IconUI> implements RandomAccess {
	private final AtomicReferenceArray<IconUI> icons;
	private final IntFunction<IconUI> maker;

	LevelIcons(final int levels, final IntFunction<IconUI> maker) {
		this.icons = new AtomicReferenceArray<>(levels);
		this.maker = maker;
	}

	@Override
	public IconUI get(final int index) {
		final IconUI icon = this.icons.get(index);
		if (icon != null) {
			return icon;
		}
		synchronized (this) {
			IconUI made = this.icons.get(index);
			if (made == null) {
				made = this.maker.apply(index);
				this.icons.set(index, made);
			}
			return made;
		}
	}

	@Override
	public int size() {
		return this.icons.length();
	}
}
