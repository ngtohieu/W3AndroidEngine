package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.handlers.mdx.Attachment;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectNode;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderImage;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderLightningEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWeatherEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.WeatherType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightningMovable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentUbersplat;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentWeather;

/**
 * Spell effects, special effects, lightning, weather and ubersplats of a map viewer.
 */
final class MapViewerEffects {
	private MapViewerEffects() {
	}

	/**
	 * The weather of the map's properties covers the whole map from the start. The w3i stores the id as four
	 * characters, which read as a little endian int are the reverse of a script rawcode.
	 */
	static void applyMapGlobalWeather(final War3MapViewer viewer, final War3MapW3i mapInfo) {
		final int stored = mapInfo.getGlobalWeather();
		if (stored == 0) {
			return;
		}
		final Rectangle map = viewer.terrain.getEntireMap();
		createWeatherEffect(viewer, new War3ID(Integer.reverseBytes(stored)), map.x, map.y, map.x + map.width,
				map.y + map.height).setEnabled(true);
	}

	static SimulationRenderComponentWeather createWeatherEffect(final War3MapViewer viewer, final War3ID weatherId, final float minX,
			final float minY, final float maxX, final float maxY) {
		final WeatherType type = viewer.weatherTypes == null ? null : viewer.weatherTypes.get(weatherId);
		if (type == null) {
			return SimulationRenderComponentWeather.DO_NOTHING;
		}
		MdxModel model = viewer.weatherModels.get(weatherId);
		if (model == null) {
			model = new MdxModel((MdxHandler) viewer.findHandler(".mdx")[0], viewer, ".mdx", viewer.mapPathSolver,
					"<weather:" + type.getKey() + ">");
			model.loadData(new ByteArrayInputStream(type.buildModel().saveMdx().array()), null);
			viewer.weatherModels.put(weatherId, model);
		}
		if (!model.ok) {
			return SimulationRenderComponentWeather.DO_NOTHING;
		}
		final RenderWeatherEffect weather = new RenderWeatherEffect(viewer, weatherId, type, model, minX, minY, maxX,
				maxY);
		viewer.weatherEffects.removeIf(RenderWeatherEffect::isRemoved);
		viewer.weatherEffects.add(weather);
		return weather;
	}

	static com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUbersplat createUbersplat(final War3MapViewer viewer, 
			final SimulationRenderComponentUbersplat.State state) {
		final com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUbersplat splat = new com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUbersplat(
				viewer, state);
		viewer.scriptUbersplats.add(splat);
		return splat;
	}

	/** Draws a script image as {@code look} has it, or stops drawing it once destroyed. */
	static void updateImage(final War3MapViewer viewer, final CImage image, final CImage look) {
		RenderImage renderImage = viewer.scriptImages.get(image);
		if (renderImage == null) {
			if (look.isDestroyed() || !look.isValid()) {
				return;
			}
			renderImage = new RenderImage(viewer);
			viewer.scriptImages.put(image, renderImage);
		}
		if (!renderImage.update(look)) {
			viewer.scriptImages.remove(image);
		}
	}

	static SimulationRenderComponentLightning createLightning(final War3MapViewer viewer, final String lightningId,
			final RenderUnit renderPeerSource, final RenderWidget renderPeerTarget) {
		return createLightning(viewer, lightningId, renderPeerSource, renderPeerTarget, null);
	}

	static SimulationRenderComponentLightning createLightning(final War3MapViewer viewer, final String lightningId,
			final RenderUnit renderPeerSource, final RenderWidget renderPeerTarget, final Float duration) {
		if ((renderPeerSource == null) || (renderPeerTarget == null)) {
			return SimulationRenderComponentLightning.DO_NOTHING;
		}
		return createLightning(viewer, lightningId, renderPeerSource, renderPeerTarget, duration,
				viewer.simulation.getUnitData()
						.getProjectileLaunchZ(viewer.simulation, renderPeerSource.getSimulationUnit()),
				viewer.simulation.getUnitData().getProjectileImpactZ(viewer.simulation,
						renderPeerTarget.getSimulationWidget()));
	}

	static SimulationRenderComponentLightning createLightning(final War3MapViewer viewer, final String lightningId,
			final RenderUnit renderPeerSource, final RenderWidget renderPeerTarget, final Float duration,
			final float sourceHeight, final float targetHeight) {
		final LightningEffectModel lightningEffectModel = viewer.lightningTypeToModel.get(lightningId);
		if ((lightningEffectModel != null) && (renderPeerSource != null) && (renderPeerTarget != null)) {
			// A negative duration lasts until removed; one of zero shows no bolt at all.
			final float lifeSpan = duration != null ? duration : lightningEffectModel.getDuration();
			if (lifeSpan == 0) {
				return SimulationRenderComponentLightning.DO_NOTHING;
			}
			final LightningEffectNode source = (LightningEffectNode) lightningEffectModel.addInstance();
			final LightningEffectNode target = (LightningEffectNode) lightningEffectModel.addInstance();
			// ----- NOTE -----
			// Automatic ingame lightnings apply their builtin durations below. For user
			// code, we DONT do the same
			// on the other arbitrary (non-unit-bound) createLightning func.
			// Later on we might want a user API for creating unit-attached lightnings that
			// have a duration specified
			// by user code
			if (lifeSpan > 0) {
				source.setLifeSpanRemaining(lifeSpan);
				target.setLifeSpanRemaining(lifeSpan);
			}
			source.setFriend(target);
			target.setFriend(source);
			source.setSource(true);
			source.setParent(renderPeerSource.getInstance());
			source.setLocation(0, 0, sourceHeight);
			target.setParent(renderPeerTarget.getInstance());
			target.setLocation(0, 0, targetHeight);
			source.setScene(viewer.worldScene);
			target.setScene(viewer.worldScene);
			return viewer.addLightning(new RenderLightningEffect(source, target, viewer, lightningId,
					renderPeerSource.getSimulationUnit(), renderPeerTarget.getSimulationWidget(), 0, 0, 0, 0, 0, 0));
		}
		return SimulationRenderComponentLightning.DO_NOTHING;
	}

	static SimulationRenderComponentLightningMovable createLightning(final War3MapViewer viewer, final String lightningId, final float x1,
			final float y1, final float z1, final float x2, final float y2, final float z2) {
		return createLightning(viewer, lightningId, x1, y1, z1, x2, y2, z2, false);
	}

	/**
	 * With checkVisibility the lightning is not drawn while both its ends are in the black mask; fog hides nothing.
	 */
	static SimulationRenderComponentLightningMovable createLightning(final War3MapViewer viewer, final String lightningId, final float x1,
			final float y1, final float z1, final float x2, final float y2, final float z2,
			final boolean checkVisibility) {
		final LightningEffectModel lightningEffectModel = viewer.lightningTypeToModel.get(lightningId);
		if (lightningEffectModel != null) {
			final LightningEffectNode source = (LightningEffectNode) lightningEffectModel.addInstance();
			final LightningEffectNode target = (LightningEffectNode) lightningEffectModel.addInstance();
			source.setFriend(target);
			target.setFriend(source);
			source.setSource(true);
			source.setLocation(x1, y1, z1);
			target.setLocation(x2, y2, z2);
			source.hiddenInMask = checkVisibility;
			target.hiddenInMask = checkVisibility;
			source.setScene(viewer.worldScene);
			target.setScene(viewer.worldScene);
			final RenderLightningEffect lightning = new RenderLightningEffect(source, target, viewer, lightningId, null,
					null, x1, y1, z1, x2, y2, z2);
			lightning.setCheckVisibility(checkVisibility);
			return viewer.addLightning(lightning);
		}
		return SimulationRenderComponentLightningMovable.DO_NOTHING;
	}

	static void spawnFxOnOrigin(final War3MapViewer viewer, final RenderUnit renderUnit, final String heroLevelUpArt) {
		final MdxModel heroLevelUpModel = loadWaitingModelMdx(viewer, heroLevelUpArt);
		if (heroLevelUpModel != null) {
			final MdxComplexInstance modelInstance = (MdxComplexInstance) heroLevelUpModel.addWaitingInstance();
			modelInstance.setTeamColor(renderUnit.playerIndex);

			final MdxModel model = (MdxModel) renderUnit.instance.model;
			int index = -1;
			for (int i = 0; i < model.attachments.size(); i++) {
				final Attachment attachment = model.attachments.get(i);
				if (attachment.getName().startsWith("origin ref")) {
					index = i;
					break;
				}
			}
			if ((index != -1) && false) {
				final MdxNode attachment = renderUnit.instance.getAttachment(index);
				modelInstance.setParent(attachment);
			} else {
				modelInstance.setLocation(renderUnit.location);
			}

			modelInstance.setScene(viewer.worldScene);
			viewer.projectiles.add(new RenderAttackInstant(modelInstance, viewer,
					(float) Math.toRadians(renderUnit.getFacing())));
		}
	}

	static RenderSpellEffect spawnSpellEffectOnUnitEx(final War3MapViewer viewer, final CWidget unit, final War3ID alias,
			final CEffectType effectType, final int index) {
		final EffectAttachmentUI effectAttachmentUI = viewer.getEffectAttachmentUI(alias, effectType, index);
		if (effectAttachmentUI == null) {
			return null;
		}
		final String modelPath = effectAttachmentUI.getModelPath();
		final List<String> attachmentPoint = effectAttachmentUI.getAttachmentPoint();
		final RenderSpellEffect specialEffect = addSpecialEffectTarget(viewer, modelPath, unit, attachmentPoint,
				getEffectAttachmentUIList(viewer, alias, effectType).size() > 1);
		return specialEffect;
	}

	static RenderSpellEffect spawnSpellEffectOnUnitEx(final War3MapViewer viewer, final CWidget unit, final War3ID alias,
			final CEffectType effectType, final int index, final String attachPointName) {
		final EffectAttachmentUI effectAttachmentUI = viewer.getEffectAttachmentUI(alias, effectType, index);
		if (effectAttachmentUI == null) {
			return null;
		}
		final String modelPath = effectAttachmentUI.getModelPath();
		final RenderSpellEffect specialEffect = addSpecialEffectTarget(viewer, modelPath, unit,
				Arrays.asList(attachPointName.split(",")));
		return specialEffect;
	}

	static List<RenderSpellEffect> spawnSpellEffectOnUnitEx(final War3MapViewer viewer, final CUnit unit, final War3ID alias,
			final CEffectType effectType) {
		final List<EffectAttachmentUI> effectAttachmentUI = getEffectAttachmentUIList(viewer, alias, effectType);
		if (effectAttachmentUI == null) {
			return null;
		}
		final List<RenderSpellEffect> renderEffects = new ArrayList<>();
		for (final EffectAttachmentUI effect : effectAttachmentUI) {
			final String modelPath = effect.getModelPath();
			final List<String> attachmentPoint = effect.getAttachmentPoint();
			final RenderSpellEffect specialEffect = addSpecialEffectTarget(viewer, modelPath, unit, attachmentPoint,
					effectAttachmentUI.size() > 1);
			if (specialEffect != null) {
				renderEffects.add(specialEffect);
			}
		}
		return renderEffects;
	}

	/** The target art of a buff on a unit for what only the picture knows of: a saved game does not keep it. */
	static List<RenderSpellEffect> attachBuffArt(final War3MapViewer viewer, final CUnit unit, final War3ID buff,
			final int most) {
		final BuffUI buffUI = viewer.abilityDataUI.getBuffUI(buff);
		if (buffUI == null) {
			return Collections.emptyList();
		}
		final List<RenderSpellEffect> renderEffects = new ArrayList<>();
		for (final EffectAttachmentUI art : buffUI.getTargetArt()) {
			if (renderEffects.size() >= most) {
				break;
			}
			final RenderSpellEffect effect = addSpecialEffectTarget(viewer, art.getModelPath(), unit,
					art.getAttachmentPoint(), buffUI.getTargetArt().size() > 1);
			if (effect != null) {
				effect.setOrigin(null, null, null, 0, 0, 0);
				renderEffects.add(effect);
			}
		}
		return renderEffects;
	}

	static RenderSpellEffect spawnSpellEffectEx(final War3MapViewer viewer, final float x, final float y, final float facing, final War3ID alias,
			final CEffectType effectType, final int index) {
		final EffectAttachmentUI effectAttachmentUI = viewer.getEffectAttachmentUI(alias, effectType, index);
		if (effectAttachmentUI == null) {
			return null;
		}
		final String modelPath = effectAttachmentUI.getModelPath();
		final List<String> attachmentPoint = effectAttachmentUI.getAttachmentPoint();
		final RenderSpellEffect specialEffect = addSpecialEffect(viewer, modelPath, x, y, (float) StrictMath.toRadians(facing));
		return specialEffect;
	}

	static List<EffectAttachmentUI> getEffectAttachmentUIList(final War3MapViewer viewer, final War3ID alias, final CEffectType effectType) {
		final AbilityUI abilityUI = viewer.abilityDataUI.getUI(alias);
		List<EffectAttachmentUI> effectAttachmentUI = null;
		if (abilityUI != null) {
			switch (effectType) {
			case EFFECT:
				effectAttachmentUI = abilityUI.getEffectArt();
				break;
			case TARGET:
				effectAttachmentUI = abilityUI.getTargetArt();
				break;
			case CASTER:
				effectAttachmentUI = abilityUI.getCasterArt();
				break;
			case SPECIAL:
				effectAttachmentUI = abilityUI.getSpecialArt();
				break;
			case AREA_EFFECT:
				effectAttachmentUI = abilityUI.getAreaEffectArt();
				break;
			case MISSILE:
				effectAttachmentUI = new ArrayList<>(abilityUI.getMissileArt());
				break;
			default:
				throw new IllegalArgumentException("Unsupported effect type: " + effectType);
			}
		} else {
			final BuffUI buffUI = viewer.abilityDataUI.getBuffUI(alias);
			if (buffUI != null) {
				switch (effectType) {
				case EFFECT:
					effectAttachmentUI = buffUI.getEffectArt();
					break;
				case TARGET:
					effectAttachmentUI = buffUI.getTargetArt();
					break;
				case SPECIAL:
					effectAttachmentUI = buffUI.getSpecialArt();
					break;
				case MISSILE:
					effectAttachmentUI = new ArrayList<>(buffUI.getMissileArt());
					break;
				default:
					throw new IllegalArgumentException("Unsupported effect type: " + effectType);
				}
			} else {
				return null;
			}
		}
		return effectAttachmentUI;
	}

	/** @param buffUI the buff of the rawcode, read only when there is no such ability */
	static EffectAttachmentUI getEffectAttachmentUI(final AbilityUI abilityUI, final BuffUI buffUI,
			final CEffectType effectType, final int index) {
		EffectAttachmentUI effectAttachmentUI = null;
		if (abilityUI != null) {
			switch (effectType) {
			case EFFECT:
				effectAttachmentUI = abilityUI.getEffectArt(index);
				break;
			case TARGET:
				effectAttachmentUI = abilityUI.getTargetArt(index);
				break;
			case CASTER:
				effectAttachmentUI = abilityUI.getCasterArt(index);
				break;
			case SPECIAL:
				effectAttachmentUI = abilityUI.getSpecialArt(index);
				break;
			case AREA_EFFECT:
				effectAttachmentUI = abilityUI.getAreaEffectArt(index);
				break;
			case MISSILE:
				effectAttachmentUI = abilityUI.getMissileArt(index);
				break;
			default:
				throw new IllegalArgumentException("Unsupported effect type: " + effectType);
			}
		} else {
			if (buffUI != null) {
				switch (effectType) {
				case EFFECT:
					effectAttachmentUI = buffUI.getEffectArt(index);
					break;
				case TARGET:
					effectAttachmentUI = buffUI.getTargetArt(index);
					break;
				case SPECIAL:
					effectAttachmentUI = buffUI.getSpecialArt(index);
					break;
				case MISSILE:
					effectAttachmentUI = buffUI.getMissileArt(index);
					break;
				default:
					break;
				}
			} else {
				return null;
			}
		}
		return effectAttachmentUI;
	}

	/**
	 * Puts an effect on the widget's attachment point that best fits the names. A widget whose model has no such point
	 * shows no effect: the script still gets its handle, but nothing is drawn.
	 *
	 * @return whether the effect sits on a point
	 */
	private static boolean attachToWidget(final MdxComplexInstance widgetInstance, final MdxComplexInstance modelInstance,
			final List<String> attachPointNames, final boolean everyName) {
		final MdxModel widgetModel = (MdxModel) widgetInstance.model;
		widgetModel.finishPending();
		final int index = AttachmentPoints.best(widgetModel.attachments, attachPointNames, everyName);
		if (index == -1) {
			return false;
		}
		modelInstance.setParent(widgetInstance.getAttachment(index));
		modelInstance.setLocation(0, 0, 0);
		return true;
	}

	/**
	 * Puts the effect on the widget's point once the widget's model is built (its points are in it); the effect goes with
	 * the widget until then, instead of the model being built in this frame (units that come with auras, many at once from
	 * a script). Without such a point the effect is not drawn.
	 */
	private static void attachWhenBuilt(final RenderSpellEffect effect, final MdxComplexInstance modelInstance,
			final MdxComplexInstance widgetInstance, final List<String> attachPointNames, final boolean everyName) {
		if (widgetInstance.isWaiting()) {
			modelInstance.setParent(widgetInstance);
			modelInstance.setLocation(0, 0, 0);
			final Runnable before = widgetInstance.modelLoadedObserver;
			widgetInstance.modelLoadedObserver = () -> {
				if (before != null) {
					before.run();
				}
				if ((modelInstance.scene != null) && !attachToWidget(widgetInstance, modelInstance, attachPointNames, everyName)) {
					drawNothing(effect, modelInstance);
				}
			};
		}
		else if (!attachToWidget(widgetInstance, modelInstance, attachPointNames, everyName)) {
			drawNothing(effect, modelInstance);
		}
	}

	/** Takes an effect that has no point to sit on off the scene; once its own model is built when it is still being read. */
	private static void drawNothing(final RenderSpellEffect effect, final MdxComplexInstance modelInstance) {
		if (modelInstance.isWaiting()) {
			final Runnable before = modelInstance.modelLoadedObserver;
			modelInstance.modelLoadedObserver = () -> {
				if (before != null) {
					before.run();
				}
				effect.release();
			};
		}
		else {
			effect.release();
		}
	}

	static RenderSpellEffect addSpecialEffectTarget(final War3MapViewer viewer, final String modelName, final CWidget targetWidget,
			final String attachPointName) {
		// A script that never assigned the attachment point passes null, which names none, as the empty text does.
		return addSpecialEffectTarget(viewer, modelName, targetWidget,
				attachPointName == null ? Collections.<String>emptyList() : Arrays.asList(attachPointName.split("\\s+")));
	}

	static RenderSpellEffect addSpecialEffectTarget(final War3MapViewer viewer, final String modelName, final CWidget targetWidget,
			final List<String> attachPointNames) {
		return addSpecialEffectTarget(viewer, modelName, targetWidget, attachPointNames, false);
	}

	/** @param everyName see {@link AttachmentPoints#best} */
	static RenderSpellEffect addSpecialEffectTarget(final War3MapViewer viewer, final String modelName, final CWidget targetWidget,
			List<String> attachPointNames, final boolean everyName) {
		if (targetWidget instanceof CUnit) {
			if (attachPointNames.isEmpty() || ((attachPointNames.size() == 1) && attachPointNames.get(0).isEmpty())) {
				attachPointNames = War3MapViewer.ORIGIN_STRING_LIST;
			}
			final RenderUnit renderUnit = viewer.unitToRenderPeer.get(targetWidget);
			if ((renderUnit == null) && ((CUnit) targetWidget).isRemovedFromGame()) {
				// A unit that left the game has no model to put an effect on.
				return null;
			}
			if (renderUnit == null) {
				final NullPointerException nullPointerException = new NullPointerException(
						"renderUnit is null! targetWidget is \"" + ((CUnit) targetWidget).getUnitType().getName()
								+ "\", attachPointName=\"" + attachPointNames + "\"");
				if (WarsmashConstants.ENABLE_DEBUG) {
					throw nullPointerException;
				} else {
					Log.error(nullPointerException);
					return null;
				}
			}
			final MdxModel spawnedEffectModel = loadWaitingModelMdx(viewer, modelName);
			if (spawnedEffectModel != null) {
				final MdxComplexInstance modelInstance = (MdxComplexInstance) spawnedEffectModel.addWaitingInstance();
				if (renderUnit != null) {
					modelInstance.setTeamColor(renderUnit.playerIndex);
				}
				modelInstance.setLocation(0, 0, 0);
				modelInstance.setScene(viewer.worldScene);
				final EnumSet<SecondaryTag> requiredAnimationNamesForAttachments = renderUnit == null
						? SequenceUtils.EMPTY
						: renderUnit.getTypeData().getRequiredAnimationNamesForAttachments();
				final RenderSpellEffect renderAttackInstant = new RenderSpellEffect(modelInstance, viewer,
						0, RenderSpellEffect.DEFAULT_ANIMATION_QUEUE, requiredAnimationNamesForAttachments);
				renderAttackInstant.setOrigin(modelName, targetWidget, attachPointNames, 0, 0, 0)
						.setEveryAttachPoint(everyName);
				if (renderUnit != null) {
					attachWhenBuilt(renderAttackInstant, modelInstance, renderUnit.instance, attachPointNames,
							everyName);
				}
				viewer.projectiles.add(renderAttackInstant);
				return renderAttackInstant;
			}
		} else if (targetWidget instanceof CItem) {
			if (attachPointNames.isEmpty() || ((attachPointNames.size() == 1) && attachPointNames.get(0).isEmpty())) {
				attachPointNames = War3MapViewer.ORIGIN_STRING_LIST;
			}
			final RenderItem renderItem = viewer.itemToRenderPeer.get(targetWidget);
			if (renderItem == null) {
				// An item that left the game has no model to put an effect on.
				return null;
			}
			final MdxModel spawnedEffectModel = loadWaitingModelMdx(viewer, modelName);
			if (spawnedEffectModel == null) {
				return null;
			}
			final MdxComplexInstance modelInstance = (MdxComplexInstance) spawnedEffectModel.addWaitingInstance();
			modelInstance.setLocation(0, 0, 0);
			modelInstance.setScene(viewer.worldScene);
			final RenderSpellEffect renderAttackInstant = new RenderSpellEffect(modelInstance, viewer, 0,
					RenderSpellEffect.DEFAULT_ANIMATION_QUEUE, SequenceUtils.EMPTY);
			renderAttackInstant.setOrigin(modelName, targetWidget, attachPointNames, 0, 0, 0)
					.setEveryAttachPoint(everyName);
			// An effect on an item is never drawn, wherever the item is or whatever point is asked for; the script still
			// gets its handle.
			drawNothing(renderAttackInstant, modelInstance);
			viewer.projectiles.add(renderAttackInstant);
			return renderAttackInstant;
		} else if (targetWidget instanceof CDestructable) {
			if (attachPointNames.isEmpty() || ((attachPointNames.size() == 1) && attachPointNames.get(0).isEmpty())) {
				attachPointNames = War3MapViewer.ORIGIN_STRING_LIST;
			}
			final RenderDestructable renderDest = viewer.destructableToRenderPeer.get(targetWidget);

			if ((renderDest == null) && ((CDestructable) targetWidget).isRemovedFromGame()) {
				return null;
			}
			if (renderDest == null) {
				final NullPointerException nullPointerException = new NullPointerException(
						"renderDest is null! targetWidget is \""
								+ ((CDestructable) targetWidget).getDestType().getName() + "\", attachPointName=\""
								+ attachPointNames + "\"");
				if (WarsmashConstants.ENABLE_DEBUG) {
					throw nullPointerException;
				} else {
					Log.error(nullPointerException);
				}
			}
			final MdxModel spawnedEffectModel = loadWaitingModelMdx(viewer, modelName);
			if (spawnedEffectModel != null) {
				final MdxComplexInstance modelInstance = (MdxComplexInstance) spawnedEffectModel.addWaitingInstance();
				modelInstance.setLocation(0, 0, 0);
				modelInstance.setScene(viewer.worldScene);
				final RenderSpellEffect renderAttackInstant = new RenderSpellEffect(modelInstance, viewer,
						0, RenderSpellEffect.DEFAULT_ANIMATION_QUEUE, SequenceUtils.EMPTY);
				renderAttackInstant.setOrigin(modelName, targetWidget, attachPointNames, 0, 0, 0)
						.setEveryAttachPoint(everyName);
				if (renderDest != null) {
					attachWhenBuilt(renderAttackInstant, modelInstance, renderDest.getInstance(), attachPointNames,
							everyName);
				}
				viewer.projectiles.add(renderAttackInstant);
				return renderAttackInstant;
			}
		}
		return null;
	}

	static RenderSpellEffect addSpecialEffect(final War3MapViewer viewer, final String modelName, final float x, final float y, final float yaw) {
		return createSpecialEffect(viewer, modelName, x, y, yaw, true);
	}

	/** {@link #addSpecialEffect} for a script, whose effect exists also with an empty model path. */
	static RenderSpellEffect addScriptSpecialEffect(final War3MapViewer viewer, final String modelName, final float x,
			final float y, final float yaw) {
		if ((modelName != null) && modelName.isEmpty()) {
			// Measured: AddSpecialEffect with an empty model path still makes an effect, one that shows nothing.
			return createSpecialEffect(viewer, viewer.emptyModel(), modelName, x, y, yaw, true);
		}
		return addSpecialEffect(viewer, modelName, x, y, yaw);
	}

	static RenderSpellEffect createSpecialEffect(final War3MapViewer viewer, final String modelName, final float x,
			final float y, final float yaw, final boolean register) {
		return createSpecialEffect(viewer, loadWaitingModelMdx(viewer, modelName), modelName, x, y, yaw, register);
	}

	private static RenderSpellEffect createSpecialEffect(final War3MapViewer viewer, final MdxModel spawnedEffectModel,
			final String modelName, final float x, final float y, final float yaw, final boolean register) {
		if (spawnedEffectModel != null) {
			final MdxComplexInstance modelInstance = (MdxComplexInstance) spawnedEffectModel.addWaitingInstance();
			{
				modelInstance.setLocation(x, y,
						Math.max(viewer.getWalkableRenderHeight(x, y), viewer.terrain.getGroundHeight(x, y)));
			}
			modelInstance.setScene(viewer.worldScene);
			final RenderSpellEffect renderAttackInstant = new RenderSpellEffect(modelInstance, viewer, yaw,
					RenderSpellEffect.DEFAULT_ANIMATION_QUEUE, SequenceUtils.EMPTY);
			renderAttackInstant.setOrigin(modelName, null, null, x, y, yaw);
			if (register) {
				viewer.projectiles.add(renderAttackInstant);
			}
			return renderAttackInstant;
		}
		return null;
	}

	private static final String NO_MODEL_FILE = "IntentionallyLeftBlank";

	/** A model field with no file name, also once a caller has put the extension on it (".mdx", "_.mdl"). */
	static boolean isNoModelPath(final String path) {
		String name = path.trim();
		final String lower = name.toLowerCase(java.util.Locale.ROOT);
		if (lower.endsWith(".mdx") || lower.endsWith(".mdl")) {
			name = name.substring(0, name.length() - 4);
		}
		// The data's own "no model" file name: Blizzard names it for units (the line of sight blockers) and ships no file.
		return name.isEmpty() || "_".equals(name)
				|| name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
						.equalsIgnoreCase(NO_MODEL_FILE);
	}

	/**
	 * The model of an effect, which may be read in the background while the game goes on: only an instance made with
	 * {@link MdxModel#addWaitingInstance()} may be made of it before it is built.
	 */
	static MdxModel loadWaitingModelMdx(final War3MapViewer viewer, final String path) {
		final boolean before = viewer.setDeferModelLoadsInGame(true);
		try {
			return loadModelMdx(viewer, path);
		}
		finally {
			viewer.setDeferModelLoadsInGame(before);
		}
	}

	static MdxModel loadModelMdx(final War3MapViewer viewer, final String path) {
		return loadModelMdx(viewer.dataSource, viewer, path, viewer.mapPathSolver, viewer.solverParams);
	}

	static MdxModel loadModelMdx(final DataSource dataSource, final ModelViewer modelViewer, final String path,
			final PathSolver pathSolver, final Object solverParams) {
		// "_" is the data's "no model" entry (e.g. empty art fields in the 1.29 SLKs).
		if ((path == null) || isNoModelPath(path)) {
			return null;
		}
		final String mdxPath = War3MapViewer.mdx(path);
		if (dataSource.has(mdxPath)) {
			return (MdxModel) modelViewer.load(mdxPath, pathSolver, solverParams);
		} else {
			final String mdlPath = War3MapViewer.mdl(mdxPath);
			if (dataSource.has(mdlPath)) {
				return (MdxModel) modelViewer.load(mdlPath, pathSolver, solverParams);
			}
		}
		return (MdxModel) modelViewer.load(mdxPath, pathSolver, solverParams);
	}

}
