package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;

/**
 * Prepares, while a game goes on, what the units in play and all they can make will show: the command card's icons for
 * the local player's, and the missiles and effects of attacks and abilities for everybody's. Asked for first by the
 * selection of a unit or by a cast, an icon and a missile's model held that frame up for their files.
 * <p>
 * Only what is drawn is prepared, which the simulation never reads, so the game plays the same either way. The types
 * are read from the object data and not from the simulation, whose unit types cost more to make. What does not fit in
 * the limits is loaded when it is first shown, as is everything until its turn comes.
 */
final class MapViewerArtPrewarm {
	private static final long MAX_ICON_BYTES = 8L << 20;
	private static final int MAX_ICONS_DECODING = 4;
	/** What an effect's model holds beside its textures. */
	private static final long MODEL_BYTES = 256L << 10;
	/** Frames between two models, whose building would else fill the slice of every frame for seconds. */
	private static final int MODEL_FRAMES = 4;

	private boolean started;
	private boolean done;
	/** The types not looked at yet, those of the local player first. */
	private final ArrayDeque<War3ID> ownTypes = new ArrayDeque<>();
	private final ArrayDeque<War3ID> otherTypes = new ArrayDeque<>();
	private final Set<War3ID> seenTypes = new HashSet<>();
	private final Set<String> seenIcons = new HashSet<>();
	private final Set<String> seenModels = new HashSet<>();
	private final Set<String> seenLightnings = new HashSet<>();
	private final ArrayDeque<IconTexture> icons = new ArrayDeque<>();
	private final List<IconTexture> decoding = new ArrayList<>();
	/** The missiles first: their first launch waits for the model, while an effect only shows a little later. */
	private final ArrayDeque<String> missiles = new ArrayDeque<>();
	private final ArrayDeque<String> effects = new ArrayDeque<>();
	private final ArrayDeque<LightningEffectModel> lightnings = new ArrayDeque<>();
	private long iconBytes;
	private long textureBytesBefore;
	private long modelBudget;
	private int models;
	private int framesToModel;

	/**
	 * A little of the work, once a frame.
	 *
	 * @param quiet whether nothing the game shows now is still loading, so that models may be loaded ahead
	 */
	void update(final War3MapViewer viewer, final boolean quiet) {
		if (this.done || (viewer.abilityDataUI == null) || War3MapViewer.NO_RENDER || (viewer.fastForwardTarget >= 0)
				|| (viewer.getPresentedTick() <= 0)) {
			return;
		}
		if (!this.started) {
			viewer.tryWhileSimulationHeld(() -> start(viewer));
			return;
		}
		uploadIcons();
		if (!this.ownTypes.isEmpty() || !this.otherTypes.isEmpty()) {
			lookAtNextType(viewer);
		}
		else if (this.icons.isEmpty() && this.decoding.isEmpty() && this.missiles.isEmpty()
				&& this.effects.isEmpty() && this.lightnings.isEmpty()) {
			this.done = true;
		}
		if (quiet && (--this.framesToModel <= 0)) {
			this.framesToModel = MODEL_FRAMES;
			loadNextModel(viewer);
		}
	}

	/**
	 * Ends the preparing for the rest of the game, which the system has too little memory for: what is let go with the
	 * warning would only make room for more of it.
	 */
	void stop() {
		this.done = true;
		this.ownTypes.clear();
		this.otherTypes.clear();
		this.icons.clear();
		this.decoding.clear();
		this.missiles.clear();
		this.effects.clear();
		this.lightnings.clear();
	}

	private void start(final War3MapViewer viewer) {
		this.started = true;
		this.textureBytesBefore = viewer.getTextureBytes();
		this.modelBudget = MapViewerPrewarm.scriptCreationBudget(GraphicsSettings.deviceMemoryMb(),
				Runtime.getRuntime().maxMemory());
		final Set<War3ID> own = new LinkedHashSet<>();
		final Set<War3ID> others = new LinkedHashSet<>();
		for (final CUnit unit : viewer.simulation.getUnits()) {
			(unit.getPlayerIndex() == viewer.localPlayerIndex ? own : others).add(unit.getTypeId());
		}
		others.removeAll(own);
		addTypes(own, this.ownTypes);
		addTypes(others, this.otherTypes);
		if (!own.isEmpty()) {
			final AbilityDataUI ui = viewer.abilityDataUI;
			for (final IconUI icon : new IconUI[] { ui.getMoveUI(), ui.getStopUI(), ui.getHoldPosUI(),
					ui.getPatrolUI(), ui.getAttackUI(), ui.getCancelUI(), ui.getRallyUI(), ui.getSelectSkillUI() }) {
				addIcon(icon);
			}
		}
	}

	private void addTypes(final Collection<War3ID> typeIds, final ArrayDeque<War3ID> to) {
		for (final War3ID typeId : typeIds) {
			if (this.seenTypes.add(typeId)) {
				to.add(typeId);
			}
		}
	}

	/** The types the type makes are looked at after it. */
	private void lookAtNextType(final War3MapViewer viewer) {
		final boolean own = !this.ownTypes.isEmpty();
		final ArrayDeque<War3ID> types = own ? this.ownTypes : this.otherTypes;
		final War3ID typeId = types.poll();
		final GameObject type = viewer.allObjectData.getUnits().get(typeId);
		if (type == null) {
			return;
		}
		addTypes(ids(type, "Builds"), types);
		addTypes(ids(type, "Trains"), types);
		addTypes(ids(type, "Upgrade"), types);
		for (final String art : type.getFieldAsList("Missileart")) {
			addModel(art, this.missiles);
		}
		final AbilityDataUI ui = viewer.abilityDataUI;
		if (own) {
			addIcon(ui.getUnitUI(typeId));
			for (final War3ID upgrade : ids(type, "Researches")) {
				addIcon(ui.getUpgradeUI(upgrade, 0));
			}
			for (final List<War3ID> items : Arrays.asList(ids(type, "Sellitems"), ids(type, "Makeitems"))) {
				for (final War3ID item : items) {
					final ItemUI itemUI = ui.getItemUI(item);
					addIcon(itemUI == null ? null : itemUI.getIconUI());
				}
			}
		}
		for (final War3ID ability : ids(type, "abilList")) {
			addAbility(viewer, ui.getUI(ability), own, false);
		}
		for (final War3ID ability : ids(type, "heroAbilList")) {
			addAbility(viewer, ui.getUI(ability), own, true);
		}
	}

	private static List<War3ID> ids(final GameObject type, final String field) {
		return CUnitData.parseIDList(type.getFieldAsList(field));
	}

	private void addAbility(final War3MapViewer viewer, final AbilityUI ability, final boolean own,
			final boolean learned) {
		if (ability == null) {
			return;
		}
		if (own && ability.hasButtonPosition()) {
			addIcon(ability.getOnIconUI(0));
			addIcon(ability.getOffIconUI(0));
			if (learned) {
				addIcon(ability.getLearnIconUI());
			}
		}
		addModels(ability.getMissileArt(), this.missiles);
		addModels(ability.getCasterArt(), this.effects);
		addModels(ability.getTargetArt(), this.effects);
		addModels(ability.getSpecialArt(), this.effects);
		addModels(ability.getEffectArt(), this.effects);
		addModels(ability.getAreaEffectArt(), this.effects);
		for (final String lightning : ability.getLightningEffects()) {
			final LightningEffectModel model = viewer.lightningTypeToModel.get(lightning);
			if ((model != null) && this.seenLightnings.add(lightning)) {
				this.lightnings.add(model);
			}
		}
	}

	private void addModels(final List<? extends EffectAttachmentUI> art, final ArrayDeque<String> to) {
		for (final EffectAttachmentUI attachment : art) {
			addModel(attachment.getModelPath(), to);
		}
	}

	private void addModel(final String path, final ArrayDeque<String> to) {
		if ((path != null) && !MapViewerEffects.isNoModelPath(path)
				&& this.seenModels.add(War3MapViewer.mdx(path).replace('/', '\\').toLowerCase(Locale.ROOT))) {
			to.add(path);
		}
	}

	private void addIcon(final IconUI icon) {
		if (icon == null) {
			return;
		}
		final List<IconTexture> textures = new ArrayList<>(2);
		icon.addTextures(textures);
		for (final IconTexture texture : textures) {
			if (this.seenIcons.add(texture.getPath().toLowerCase(Locale.ROOT))) {
				this.icons.add(texture);
			}
		}
	}

	/** Uploads one icon that is decoded and has the next ones read and decoded on the helper threads. */
	private void uploadIcons() {
		for (final Iterator<IconTexture> iterator = this.decoding.iterator(); iterator.hasNext();) {
			final IconTexture icon = iterator.next();
			if (icon.isPrefetching()) {
				continue;
			}
			iterator.remove();
			// one that could not be decoded, or was let go for memory, is left to its first showing
			if (icon.isPrefetched()) {
				final Texture texture = icon.get();
				if (texture != null) {
					this.iconBytes += (long) texture.getWidth() * texture.getHeight() * 4;
				}
				break;
			}
		}
		if (this.iconBytes >= MAX_ICON_BYTES) {
			this.icons.clear();
		}
		while (!this.icons.isEmpty() && (this.decoding.size() < MAX_ICONS_DECODING)) {
			final IconTexture icon = this.icons.poll();
			if (icon.prefetch()) {
				this.decoding.add(icon);
			}
		}
	}

	/**
	 * Whether less than half of the heap is taken. Above that the models of idle unit types are let go before long, which
	 * what is only prepared should not bring about.
	 */
	static boolean heapHasRoom(final long usedBytes, final long maxBytes) {
		return usedBytes < (maxBytes / 2);
	}

	private void loadNextModel(final War3MapViewer viewer) {
		final ArrayDeque<String> next = this.missiles.isEmpty() ? this.effects : this.missiles;
		if ((next.isEmpty() && this.lightnings.isEmpty()) || viewer.hasPendingModels()) {
			return;
		}
		if (((viewer.getTextureBytes() - this.textureBytesBefore) + (this.models * MODEL_BYTES)) >= this.modelBudget) {
			this.missiles.clear();
			this.effects.clear();
			this.lightnings.clear();
			return;
		}
		final Runtime runtime = Runtime.getRuntime();
		if (!viewer.hasTextureRoom()
				|| !heapHasRoom(runtime.totalMemory() - runtime.freeMemory(), runtime.maxMemory())) {
			// there may be room later, once what is not used is let go
			return;
		}
		if (!this.lightnings.isEmpty()) {
			final boolean before = viewer.setDeferTextureLoads(true);
			try {
				this.lightnings.poll().loadTexture();
			}
			finally {
				viewer.setDeferTextureLoads(before);
			}
			return;
		}
		final String path = next.poll();
		final String mdxPath = War3MapViewer.mdx(path);
		if (!viewer.dataSource.has(mdxPath) && !viewer.dataSource.has(War3MapViewer.mdl(mdxPath))) {
			// reported when it is shown, if it ever is
			return;
		}
		final boolean before = viewer.setDeferTextureLoads(true);
		try {
			viewer.loadWaitingModelMdx(path);
			this.models++;
		}
		catch (final RuntimeException e) {
			// It is loaded again when it is shown, if it ever is, and fails there as it would have anyway.
			Log.error(e);
		}
		finally {
			viewer.setDeferTextureLoads(before);
		}
	}
}
