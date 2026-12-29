package com.etheller.warsmash.viewer5.handlers.w3x;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.BuildingShadow;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferingRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.WorldPeerData;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.SpellEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUIMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws and sounds what the simulation does on a map viewer. The simulation reads nothing back from it that
 * changes the game.
 */
public class War3MapRenderController implements SimulationRenderController, RenderEventPlayer.ValueTarget {
	/** The game draws the text it makes for a unit this far below a script tag put at the same point. */
	private static final float UNIT_TEXT_TAG_DROP = 19f;
	private final War3MapViewer viewer;
	private static final int CASTER_LOOPS_PRUNE_FROM = 64;
	private final CasterSoundLoops<War3ID> casterLoops = new CasterSoundLoops<>();
	private int casterLoopsPruneAt = CASTER_LOOPS_PRUNE_FROM;
	private final Map<String, UnitSound> keyToCombatSound = new HashMap<>();

	public War3MapRenderController(final War3MapViewer viewer) {
		this.viewer = viewer;
	}

	@Override
	public void spawnProjectileArt(final CProjectile projectile, final CUnit source,
			final CUnitAttackSettings settings, final int bounceIndex) {
		final float launchZ = settings.getZ() != null ? settings.getZ()
				: source.getFlyHeight() + this.viewer.simulation.getUnitData().getProjectileLaunchZ(this.viewer.simulation, source);
		launchProjectileArt(projectile, null, settings, bounceIndex, projectile.getX(), projectile.getY(), launchZ,
				this.viewer.getMissileTeamColor(source), War3MapViewer.isDrawnOnFlyerHeight(source));
	}

	@Override
	public void spawnProjectileArt(final CUnit source, final CUnitAttackSettings settings, final int bounceIndex,
			final WorldPeerData.ProjectileLaunch launch) {
		final float launchZ = settings.getZ() != null ? settings.getZ() : launch.flyHeight + launch.typeLaunchZ;
		launchProjectileArt(null, launch, settings, bounceIndex, launch.x, launch.y, launchZ,
				missileTeamColor(source, launch), launch.sourceFlyer);
	}

	private int missileTeamColor(final CUnit source, final WorldPeerData.ProjectileLaunch launch) {
		final RenderUnit renderPeer = this.viewer.getRenderPeer(source);
		// Missiles outlive their source: a bounce or a delayed launch can come after the unit was removed.
		return renderPeer != null ? renderPeer.playerIndex : launch.playerColor;
	}

	/** @param launch what the missile was when launched, for a missile the simulation may be done with; else null */
	private void launchProjectileArt(final CProjectile projectile, final WorldPeerData.ProjectileLaunch launch,
			final CUnitAttackSettings settings, final int bounceIndex, final float x, final float y, final float launchZ, final int teamColor,
			final boolean flyer) {
		final float height = this.viewer.getFlyHeightBase(flyer, x, y) + launchZ;
		final MdxModel model = this.viewer.loadModelMdx(settings.getProjectileArt());
		if (model == null) {
			return;
		}
		final MdxComplexInstance modelInstance = (MdxComplexInstance) model.addInstance();
		modelInstance.setTeamColor(teamColor);
		modelInstance.setScene(this.viewer.worldScene);
		if (bounceIndex == 0) {
			SequenceUtils.randomBirthSequence(modelInstance);
		}
		else {
			SequenceUtils.randomStandSequence(modelInstance);
		}
		modelInstance.setLocation(x, y, height);
		final RenderProjectile renderProjectile = launch != null
				? new RenderProjectile(launch, modelInstance, height, settings.getProjectileArc(), this.viewer)
				: new RenderProjectile(projectile, modelInstance, height, settings.getProjectileArc(), this.viewer);
		if (launch == null) {
			renderProjectile.setFrameId(this.viewer.projectileFrameId(projectile));
		}
		if (settings.getImpactZ() != null) {
			renderProjectile.setImpactZ(this.viewer, settings.getImpactZ());
		}
		if (settings.getArtDeathTime() != null) {
			renderProjectile.setDeathTime(settings.getArtDeathTime());
		}
		this.viewer.projectiles.add(renderProjectile);
	}

	@Override
	public void spawnProjectileArt(final CProjectile projectile, final CUnit source, final War3ID spellAlias) {
		launchSpellProjectileArt(projectile, null, spellAlias, projectile.getX(), projectile.getY(), source.getFlyHeight(),
				this.viewer.simulation.getUnitData().getProjectileLaunchZ(this.viewer.simulation, source),
				this.viewer.getMissileTeamColor(source), War3MapViewer.isDrawnOnFlyerHeight(source));
	}

	@Override
	public void spawnProjectileArt(final CUnit source, final War3ID spellAlias,
			final WorldPeerData.ProjectileLaunch launch) {
		launchSpellProjectileArt(null, launch, spellAlias, launch.x, launch.y, launch.flyHeight, launch.typeLaunchZ,
				missileTeamColor(source, launch), launch.sourceFlyer);
	}

	private void launchSpellProjectileArt(final CProjectile projectile, final WorldPeerData.ProjectileLaunch launch,
			final War3ID spellAlias, final float x, final float y, final float flyHeight, final float typeLaunchZ, final int teamColor,
			final boolean flyer) {
		final AbilityUI spellDataUI = this.viewer.abilityDataUI.getUI(spellAlias);
		final EffectAttachmentUIMissile missileArt = spellDataUI == null ? null : spellDataUI.getMissileArt(0);
		if (missileArt == null) {
			return;
		}
		final MdxModel model = this.viewer.loadModelMdx(missileArt.getModelPath());
		if (model == null) {
			return;
		}
		final float height = this.viewer.getFlyHeightBase(flyer, x, y) + flyHeight + typeLaunchZ;
		final MdxComplexInstance modelInstance = (MdxComplexInstance) model.addInstance();
		modelInstance.setTeamColor(teamColor);
		modelInstance.setScene(this.viewer.worldScene);
		SequenceUtils.randomBirthSequence(modelInstance);
		modelInstance.setLocation(x, y, height);
		final RenderProjectile renderProjectile = launch != null
				? new RenderProjectile(launch, modelInstance, height, missileArt.getArc(), this.viewer)
				: new RenderProjectile(projectile, modelInstance, height, missileArt.getArc(), this.viewer);
		if (launch == null) {
			renderProjectile.setFrameId(this.viewer.projectileFrameId(projectile));
		}
		this.viewer.projectiles.add(renderProjectile);
	}

	@Override
	public void createInstantAttackEffect(final CSimulation cSimulation, final CUnit source,
			final CUnitAttackInstant unitAttack, final CWidget target) {
		final War3ID typeId = source.getTypeId();

		final float projectileLaunchX = this.viewer.simulation.getUnitData()
				.getProjectileLaunchX(typeId);
		final float projectileLaunchY = this.viewer.simulation.getUnitData()
				.getProjectileLaunchY(typeId);
		final float facing = (float) Math.toRadians(source.getFacing());
		final float sinFacing = (float) Math.sin(facing);
		final float cosFacing = (float) Math.cos(facing);
		final float x = source.getX() + (projectileLaunchY * cosFacing)
				+ (projectileLaunchX * sinFacing);
		final float y = (source.getY() + (projectileLaunchY * sinFacing))
				- (projectileLaunchX * cosFacing);

		spawnInstantAttackEffect(unitAttack.getProjectileArt(), x, y, target.getX(), target.getY(),
				target.getFlyHeight(), cSimulation.getUnitData().getProjectileImpactZ(cSimulation, target),
				source.getPlayerIndex(),
				War3MapViewer.isDrawnOnFlyerHeight(target));
	}

	@Override
	public void createInstantAttackEffect(final CUnit source, final WorldPeerData.InstantAttack attack,
			final CWidget target) {
		spawnInstantAttackEffect(attack.missileArt, attack.sourceX, attack.sourceY, attack.targetX, attack.targetY,
				attack.targetFlyHeight, attack.targetImpactZ, attack.sourcePlayerIndex, attack.targetFlyer);
	}

	private void spawnInstantAttackEffect(final String missileArt, final float x, final float y, final float targetX,
			final float targetY, final float targetFlyHeight, final float targetImpactZ,
			final int sourcePlayerIndex, final boolean targetFlyer) {
		final float angleToTarget = (float) Math.atan2(targetY - y, targetX - x);

		final float height = this.viewer.getFlyHeightBase(targetFlyer, targetX, targetY) + targetFlyHeight
				+ targetImpactZ;

		final MdxModel model = this.viewer.loadWaitingModelMdx(missileArt);
		if (model == null) {
			// An attack with no art (an empty or blank missile art field) shows nothing at the target.
			return;
		}
		final MdxComplexInstance modelInstance = (MdxComplexInstance) model.addWaitingInstance();
		modelInstance.setTeamColor(sourcePlayerIndex);
		modelInstance.setLocation(targetX, targetY, height);
		modelInstance.setScene(this.viewer.worldScene);
		this.viewer.projectiles
				.add(new RenderAttackInstant(modelInstance, this.viewer, angleToTarget));
	}

	@Override
	public SimulationRenderComponentLightning createLightning(final CSimulation simulation,
			final String lightningId, final CUnit source, final CUnit target) {
		final RenderUnit renderPeerSource = this.viewer.getRenderPeer(source);
		final RenderWidget renderPeerTarget = this.viewer.getRenderPeer(target);
		return this.viewer.createLightning(lightningId, renderPeerSource,
				renderPeerTarget);
	}

	@Override
	public SimulationRenderComponentLightning createLightning(final CSimulation simulation,
			final String lightningId, final CUnit source, final CUnit target,
			final Float duration) {
		final RenderUnit renderPeerSource = this.viewer.getRenderPeer(source);
		final RenderWidget renderPeerTarget = this.viewer.getRenderPeer(target);
		return this.viewer.createLightning(lightningId, renderPeerSource,
				renderPeerTarget, duration);
	}

	@Override
	public SimulationRenderComponentLightning createAbilityLightning(
			final CSimulation simulation, final War3ID lightningId, final CUnit source,
			final CUnit target, final int index) {
		final RenderUnit renderPeerSource = this.viewer.getRenderPeer(source);
		final RenderWidget renderPeerTarget = this.viewer.getRenderPeer(target);
		final String lightning = War3MapViewer.lightningAt(this.viewer.getLightningEffectList(lightningId), index);
		if (lightning == null) {
			return SimulationRenderComponentLightning.DO_NOTHING;
		}
		return this.viewer.createLightning(lightning, renderPeerSource, renderPeerTarget);
	}

	@Override
	public SimulationRenderComponentLightning createAbilityLightning(
			final CSimulation simulation, final War3ID lightningId, final CUnit source,
			final CUnit target, final int index, final Float duration) {
		final RenderUnit renderPeerSource = this.viewer.getRenderPeer(source);
		final RenderWidget renderPeerTarget = this.viewer.getRenderPeer(target);
		final String lightning = War3MapViewer.lightningAt(this.viewer.getLightningEffectList(lightningId), index);
		if (lightning == null) {
			return SimulationRenderComponentLightning.DO_NOTHING;
		}
		return this.viewer.createLightning(lightning, renderPeerSource, renderPeerTarget, duration);
	}

	@Override
	public SimulationRenderComponentLightning createLightning(final String lightningId, final CUnit source,
			final CUnit target, final Float duration, final float sourceHeight, final float targetHeight) {
		return this.viewer.createLightning(lightningId, this.viewer.getRenderPeer(source),
				this.viewer.getRenderPeer(target), duration, sourceHeight, targetHeight);
	}

	@Override
	public SimulationRenderComponentLightning createAbilityLightning(final War3ID lightningId, final CUnit source,
			final CUnit target, final int index, final Float duration, final float sourceHeight,
			final float targetHeight) {
		final String lightning = War3MapViewer.lightningAt(this.viewer.getLightningEffectList(lightningId), index);
		if (lightning == null) {
			return SimulationRenderComponentLightning.DO_NOTHING;
		}
		return createLightning(lightning, source, target, duration, sourceHeight, targetHeight);
	}

	@Override
	public SimulationRenderComponent createStaticUberSplat(final float x, final float y,
			final War3ID uberId) {
		if (uberId != null) {
			final Element uberSplatInfo = this.viewer.terrain.uberSplatTable
					.get(uberId.asStringValue());
			if (uberSplatInfo != null) {
				String uberSplatTexturePath = ImageUtils.tableTexturePath(uberSplatInfo.getField("Dir"),
						uberSplatInfo.getField("file")) + ".blp";
				float uberSplatScaleValue = uberSplatInfo.getFieldFloatValue("Scale");
				final SplatMover buildingUberSplatDynamicIngame = this.viewer.terrain
						.addUberSplat(uberSplatTexturePath, x, y, 1, uberSplatScaleValue, false,
								false, false, false);
				return new SimulationRenderComponent() {
					@Override
					public void remove() {
						buildingUberSplatDynamicIngame.destroy(Gdx.gl30,
								War3MapRenderController.this.viewer.terrain.centerOffset);
					}
				};
			}
		}
		return new SimulationRenderComponent() {
			@Override
			public void remove() {
			}
		};
	}

	/** {@link UnitSound#releaseUnplayedFor} of the sounds of hits. */
	int releaseHitSoundsUnplayedFor(final long idleMillis) {
		int released = 0;
		for (final UnitSound sound : this.keyToCombatSound.values()) {
			released += sound.releaseUnplayedFor(idleMillis);
		}
		return released;
	}

	@Override
	public void spawnDamageSound(final CWidget damagedDestructable, final String weaponSound,
			final String armorType) {
		final RenderWidget damagedWidget = this.viewer
				.getRenderPeer(damagedDestructable);
		if ((damagedWidget == null) || !this.viewer.isSoundHeardAt(damagedWidget.getX(), damagedWidget.getY())) {
			return;
		}
		final String key = weaponSound + armorType;
		UnitSound combatSound = this.keyToCombatSound.get(key);
		if (combatSound == null) {
			combatSound = UnitSound.create(this.viewer.dataSource,
					this.viewer.unitCombatSoundsTable, weaponSound, armorType);
			this.keyToCombatSound.put(key, combatSound);
		}
		combatSound.play(this.viewer.worldScene.audioContext, damagedWidget.getX(), damagedWidget.getY(),
				damagedWidget.getZ());
	}

	@Override
	public void spawnUnitConstructionSound(final CUnit constructingUnit,
			final CUnit constructedStructure) {
		spawnUnitConstructionSound(constructedStructure, constructedStructure.getX(), constructedStructure.getY());
	}

	@Override
	public void spawnUnitConstructionSound(final CUnit constructedStructure, final float x, final float y) {
		final UnitSound constructingBuilding = this.viewer.uiSounds
				.getSound(this.viewer.gameUI.getSkinField("ConstructingBuilding"));
		if ((constructingBuilding != null) && this.viewer.isSoundHeardAt(x, y)) {
			constructingBuilding.playUnitResponse(this.viewer.worldScene.audioContext,
					this.viewer.unitToRenderPeer.get(constructedStructure));
		}
	}

	@Override
	public void unitUpgradingEvent(final CUnit unit, final War3ID upgradeIdType) {
		BufferingRenderController.swapAnimationTags(unit.getUnitAnimationListener(),
				this.viewer.renderUnitTypeData.get(unit.getTypeId()).getRequiredAnimationNames(),
				this.viewer.renderUnitTypeData.get(upgradeIdType).getRequiredAnimationNames());
	}

	@Override
	public void unitCancelUpgradingEvent(final CUnit unit, final War3ID upgradeIdType) {
		BufferingRenderController.swapAnimationTags(unit.getUnitAnimationListener(),
				this.viewer.renderUnitTypeData.get(upgradeIdType).getRequiredAnimationNames(),
				this.viewer.renderUnitTypeData.get(unit.getTypeId()).getRequiredAnimationNames());
	}

	@Override
	public void removeUnit(final CUnit unit) {
		final RenderUnit renderUnit = this.viewer.unitToRenderPeer.remove(unit);
		if (renderUnit == null) {
			Log.warn("Attempted to remove a null unit!");
			return;
		}
		this.viewer.widgets.remove(renderUnit);
		this.viewer.units.remove(renderUnit);
		if (!this.viewer.worldScene.leaveGroundMarks(renderUnit.instance)) {
			this.viewer.worldScene.removeInstance(renderUnit.instance);
		}
		renderUnit.onRemove(this.viewer);
		stopCasterLoops(this.casterLoops.takeAll(unit));
	}

	private void addCasterLoop(final CUnit caster, final War3ID alias, final String sound, final long id) {
		this.casterLoops.add(caster, alias, sound, id);
		if (this.casterLoops.size() > this.casterLoopsPruneAt) {
			this.casterLoops.prune(SoundLoops::isLive);
			this.casterLoopsPruneAt = Math.max(CASTER_LOOPS_PRUNE_FROM, this.casterLoops.size() * 2);
		}
	}

	/** Ends every looped sound still started for a caster or buff, as when the map ends. */
	public void releaseSounds() {
		stopCasterLoops(this.casterLoops.takeEvery());
	}

	private void stopCasterLoops(final List<CasterSoundLoops.Loop> loops) {
		for (final CasterSoundLoops.Loop loop : loops) {
			final UnitSound sound = this.viewer.uiSounds.getSound(loop.sound);
			if (sound != null) {
				sound.stop(loop.id);
			}
		}
	}

	@Override
	public void removeItem(final CItem item) {
		final RenderItem renderItem = this.viewer.itemToRenderPeer.remove(item);
		if (renderItem == null) {
			return;
		}
		this.viewer.widgets.remove(renderItem);
		this.viewer.worldScene.removeInstance(renderItem.instance);
		renderItem.onRemove(this.viewer);
	}

	@Override
	public void removeDestructable(final CDestructable dest) {
		this.viewer.createdDestructables.remove(dest);
		MapViewerDoodads.removeDestructablePeer(this.viewer, dest);
	}

	@Override
	public void spawnUnitConstructionFinishSound(final CUnit constructedStructure) {
		spawnStructureFinishSound(constructedStructure, false, constructedStructure.getPlayerIndex(),
				constructedStructure.getX(), constructedStructure.getY());
	}

	@Override
	public void spawnUnitUpgradeFinishSound(final CUnit constructedStructure) {
		spawnStructureFinishSound(constructedStructure, true, constructedStructure.getPlayerIndex(),
				constructedStructure.getX(), constructedStructure.getY());
	}

	@Override
	public void spawnStructureFinishSound(final CUnit structure, final boolean upgrade, final int playerIndex,
			final float x, final float y) {
		final UnitSound sound = this.viewer.uiSounds
				.getSound(this.viewer.gameUI.getSkinField(upgrade ? "UpgradeComplete" : "JobDoneSound"));
		final RenderUnit renderUnit = this.viewer.unitToRenderPeer.get(structure);
		if ((sound != null) && (renderUnit != null) && (playerIndex == this.viewer.localPlayerIndex)) {
			sound.play(this.viewer.worldScene.audioContext, x, y, renderUnit.getZ());
		}
	}

	@Override
	public CUnit createUnit(final CSimulation simulation, final War3ID typeId,
			final int playerIndex, final float x, final float y, final float facing) {
		final WorldPeerData.Unit data = (WorldPeerData.Unit) MapViewerUnits.spawn(this.viewer, this.viewer.allObjectData,
				typeId, x, y, playerIndex, playerIndex, (float) Math.toRadians(facing), -1, -1, true);
		if (data == null) {
			return null;
		}
		MapViewerUnits.buildUnitPeer(this.viewer, data);
		if (data.creepLevel != WorldPeerData.NO_CREEP) {
			this.viewer.addInitialCreep(data.unit, data.requestedX, data.requestedY, data.creepLevel);
		}
		return data.unit;
	}

	@Override
	public CDestructable createDestructable(final War3ID typeId, final float requestedX, final float requestedY,
			final float facing, final float scale, final int variation) {
		final GameObject row = this.viewer.allObjectData.getDestructibles().get(typeId);
		final float x = row == null ? requestedX : this.viewer.snapRunTimeDestructableX(row, requestedX, facing);
		final float y = row == null ? requestedY : this.viewer.snapRunTimeDestructableY(row, requestedY, facing);
		return createDestructableZ(typeId, x, y,
				MapViewerDoodads.getScriptedHeight(this.viewer.simulation, row, requestedX, requestedY), facing, scale,
				variation);
	}

	@Override
	public CDestructable createDestructableZ(final War3ID typeId, final float requestedX, final float requestedY,
			final float z, final float facing, final float scale, final int variation) {
		final WorldPeerData.Destructable data = MapViewerDoodads.spawnRunTimeDestructable(this.viewer, typeId,
				requestedX, requestedY, z, facing, scale, variation);
		MapViewerDoodads.buildRunTimeDestructablePeer(this.viewer, data);
		return data.destructable;
	}

	@Override
	public CItem createItem(final CSimulation simulation, final War3ID typeId, final float x,
			final float y) {
		return (CItem) this.viewer.createNewUnit(this.viewer.allObjectData, typeId, x, y, -1, -1,
				(float) Math.toRadians(this.viewer.simulation.getGameplayConstants()
						.getBuildingAngle()));
	}

	@Override
	public void updateItemModel(final CItem item) {
		updateItemModel(item, item.getTypeId());
	}

	@Override
	public void updateItemModel(final CItem item, final War3ID typeId) {
		final RenderItem ri = this.viewer.getRenderPeer(item);
		final RenderItemType rit = this.viewer.renderItemTypeData.get(typeId);
		if (ri != null && rit != null) {
			ri.updateItemModel(this.viewer, rit);
			this.viewer.widgets.touch(ri);
		}
	}

	@Override
	public void spawnDeathExplodeEffect(final CUnit source,
			final War3ID explodesOnDeathBuffId) {
		if (source != null) {
			spawnDeathExplodeEffect(source, explodesOnDeathBuffId, source.getPlayerIndex(), source.getFacing());
		}
	}

	@Override
	public void spawnDeathExplodeEffect(final CUnit source, final War3ID explodesOnDeathBuffId,
			final int playerIndex, final float facing) {
		final RenderUnit renderUnit = this.viewer.unitToRenderPeer.get(source);
		if (renderUnit == null) {
			return;
		}
		MdxComplexInstance modelInstance = null;
		if (explodesOnDeathBuffId != null) {
			EffectAttachmentUI effectAttachmentUI = this.viewer.getEffectAttachmentUI(explodesOnDeathBuffId,
					CEffectType.EFFECT, 0);
			String modelPath = effectAttachmentUI.getModelPath();
			if (modelPath == null || modelPath.isEmpty()) {
				effectAttachmentUI = this.viewer.getEffectAttachmentUI(explodesOnDeathBuffId,
						CEffectType.SPECIAL, 0);
				modelPath = effectAttachmentUI.getModelPath();
			}
			final MdxModel spawnedEffectModel = this.viewer.loadWaitingModelMdx(modelPath);
			if (spawnedEffectModel != null) {
				modelInstance = (MdxComplexInstance) spawnedEffectModel.addWaitingInstance();
			}
		}
		if ((modelInstance == null) && (renderUnit.specialArtModel != null)) {
			modelInstance = (MdxComplexInstance) renderUnit.specialArtModel.addWaitingInstance();
		}
		if (modelInstance != null) {
			modelInstance.setTeamColor(playerIndex);
			modelInstance.setLocation(renderUnit.location);
			modelInstance.setScene(this.viewer.worldScene);
			this.viewer.projectiles.add(new RenderAttackInstant(modelInstance,
					this.viewer,
					(float) Math.toRadians(facing)));
		}
	}

	@Override
	public void spawnGainLevelEffect(final CUnit source) {
		final AbilityUI heroUI = this.viewer.abilityDataUI.getUI(War3MapViewer.ABILITY_HERO_RAWCODE);
		final RenderUnit renderUnit = this.viewer.unitToRenderPeer.get(source);
		final EffectAttachmentUI heroLevelUpEffect = heroUI == null ? null : heroUI.getCasterArt(0);
		if (renderUnit == null || heroLevelUpEffect == null) {
			return;
		}
		final String heroLevelUpArt = heroLevelUpEffect.getModelPath();
		// TODO use addSpellEffectTarget
		this.viewer.spawnFxOnOrigin(renderUnit, heroLevelUpArt);
	}

	@Override
	public void heroRevived(final CUnit source, final boolean doEyecandy) {
		if (source != null) {
			heroRevived(source, doEyecandy,
					this.viewer.simulation.getPlayer(source.getPlayerIndex()).getRace().ordinal(), source.getX(),
					source.getY());
		}
	}

	@Override
	public void heroRevived(final CUnit source, final boolean doEyecandy, final int race, final float x,
			final float y) {
		final RenderUnit renderUnit = this.viewer.unitToRenderPeer.get(source);
		if (renderUnit == null) {
			return;
		}
		renderUnit.instance.additiveOverrideMeshMode = false;
		renderUnit.instance.setVertexAlpha(1.0f);
		// Otherwise the model keeps the last frame of its death or dissipate animation, which floats out of sight.
		renderUnit.resetAnimation();
		if (doEyecandy && (race >= 0)) {
			final AbilityUI reviveUI = this.viewer.abilityDataUI
					.getUI(War3MapViewer.ABILITY_REVIVE_RAWCODE);
			final EffectAttachmentUI heroReviveEffect = reviveUI == null ? null
					: reviveUI.getTargetArt(race);
			if (heroReviveEffect != null) {
				// TODO use addSpellEffectTarget, maybe?
				this.viewer.spawnFxOnOrigin(renderUnit, heroReviveEffect.getModelPath());
			}
		}

		// A script can revive a hero before the renderer saw it die, while it still has its shadow.
		if (renderUnit.shadow != null) {
			renderUnit.shadow.destroy(Gdx.gl30, this.viewer.terrain.centerOffset);
		}
		// It lies where the unit is drawn, which may still be where it died: it goes along when the unit is put here.
		renderUnit.assignShadow(this.viewer.createUnitShadow(renderUnit.getTypeData().getRenderShadowType(),
				renderUnit.location[0], renderUnit.location[1]));
		if ((renderUnit.shadow != null) && renderUnit.instance.hidden()) {
			renderUnit.shadow.hide();
		}
	}

	@Override
	public void heroDeathEvent(final CUnit source) {
		final RenderUnit renderUnit = this.viewer.unitToRenderPeer.get(source);
		if (renderUnit == null) {
			return;
		}
		renderUnit.instance.additiveOverrideMeshMode = true;
	}

	@Override
	public void spawnBountyEffect(final float x, final float y, final int playerIndex) {
		if (playerIndex == this.viewer.localPlayerIndex) {
			final RenderSpellEffect coins = this.viewer.addSpecialEffect("UI\\Feedback\\GoldCredit\\GoldCredit.mdl", x,
					y, 0);
			if (coins != null) {
				coins.setKillWhenDone(true);
			}
		}
	}

	@Override
	public void spawnEffectOnUnit(final CUnit unit, final String effectPath) {
		final RenderSpellEffect spellEffect = this.viewer.addSpecialEffectTarget(effectPath, unit, "");
		if (spellEffect != null) {
			spellEffect.setKillWhenDone(true);
		}
	}

	@Override
	public void spawnTemporarySpellEffectOnUnit(final CUnit unit, final War3ID alias,
			final CEffectType effectType) {
		final RenderSpellEffect spellEffect = this.viewer.spawnSpellEffectOnUnitEx(unit, alias, effectType,
				0);
		if (spellEffect != null) {
			spellEffect.setKillWhenDone(true);
		}
	}

	@Override
	public SimulationRenderComponentModel spawnPersistentSpellEffectOnUnit(final CUnit unit,
			final War3ID alias, final CEffectType effectType) {
		final List<RenderSpellEffect> specialEffects = this.viewer.spawnSpellEffectOnUnitEx(unit, alias,
				effectType);
		if ((specialEffects == null) || specialEffects.isEmpty()) {
			return SimulationRenderComponentModel.DO_NOTHING;
		}
		return new SpellEffectModel(specialEffects, 0);
	}

	@Override
	public SimulationRenderComponentModel spawnPersistentSpellEffectOnUnit(final CUnit unit,
			final War3ID alias, final CEffectType effectType, final int index) {
		final RenderSpellEffect specialEffect = this.viewer.spawnSpellEffectOnUnitEx(unit, alias,
				effectType, index);
		if (specialEffect == null) {
			return SimulationRenderComponentModel.DO_NOTHING;
		}
		return new SpellEffectModel(Collections.singletonList(specialEffect), 0);
	}

	@Override
	public SimulationRenderComponentModel createSpellEffectOverDestructable(final CUnit source,
			final CDestructable target, final War3ID alias, final float artAttachmentHeight) {
		return createSpellEffectOverDestructable(source, target, alias, artAttachmentHeight,
				this.viewer.simulation.getPlayer(source.getPlayerIndex()).getColor());
	}

	@Override
	public SimulationRenderComponentModel createSpellEffectOverDestructable(final CUnit source,
			final CDestructable target, final War3ID alias, final float artAttachmentHeight, final int color) {
		final AbilityUI abilityUI = this.viewer.abilityDataUI.getUI(alias);
		final EffectAttachmentUI targetEffect = abilityUI == null ? null : abilityUI.getTargetArt(0);
		if (targetEffect == null) {
			return null;
		}
		final String effectPath = targetEffect.getModelPath();
		// TODO use addSpellEffectTarget maybe?
		final RenderDestructable renderDestructable = this.viewer.destructableToRenderPeer
				.get(target);
		final MdxModel spawnedEffectModel = this.viewer.loadWaitingModelMdx(effectPath);
		if (spawnedEffectModel != null) {
			final MdxComplexInstance modelInstance = (MdxComplexInstance) spawnedEffectModel
					.addWaitingInstance();
			modelInstance.setTeamColor(color);
			final float startingHeight = renderDestructable.getZ() + artAttachmentHeight;
			modelInstance.setLocation(renderDestructable.getX(), renderDestructable.getY(),
					startingHeight);
			modelInstance.setScene(this.viewer.worldScene);
			final RenderSpellEffect renderAttackInstant = new RenderSpellEffect(modelInstance,
					this.viewer, 0, RenderSpellEffect.STAND_ONLY, SequenceUtils.EMPTY);
			renderAttackInstant.setAnimations(RenderSpellEffect.STAND_ONLY, false);
			this.viewer.projectiles.add(renderAttackInstant);
			return new SimulationRenderComponentModel() {
				@Override
				public void remove() {
					renderAttackInstant.setAnimations(RenderSpellEffect.DEATH_ONLY, true);
				}

				@Override
				public void setHeight(final float height) {
					renderAttackInstant.setHeight(startingHeight + height);
				}
			};
		}
		return null;
	}

	@Override
	public SimulationRenderComponentModel spawnSpellEffectOnPoint(final float x, final float y,
			final float facing, final War3ID alias, final CEffectType effectType,
			final int index) {
		final RenderSpellEffect specialEffect = this.viewer.spawnSpellEffectEx(x, y, facing, alias,
				effectType, index);
		if (specialEffect == null) {
			return SimulationRenderComponentModel.DO_NOTHING;
		}
		return new SpellEffectModel(Collections.singletonList(specialEffect),
				Math.max(this.viewer.getWalkableRenderHeight(x, y),
						this.viewer.terrain.getGroundHeight(x, y)));
	}

	@Override
	public void spawnTemporarySpellEffectOnPoint(final float x, final float y,
			final float facing, final War3ID alias, final CEffectType effectType,
			final int index) {
		final RenderSpellEffect specialEffect = this.viewer.spawnSpellEffectEx(x, y, facing, alias,
				effectType, index);
		if (specialEffect != null) {
			specialEffect.setKillWhenDone(true);
		}
	}

	@Override
	public void spawnUnitReadySound(final CUnit trainedUnit) {
		spawnUnitReadySound(trainedUnit, trainedUnit.getPlayerIndex());
	}

	@Override
	public void spawnUnitReadySound(final CUnit trainedUnit, final int playerIndex) {
		if (playerIndex == this.viewer.localPlayerIndex) {
			final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(trainedUnit);
			if (renderPeer != null) {
				renderPeer.soundset.ready.playUnitResponse(this.viewer.worldScene.audioContext, renderPeer);
			}
		}
	}

	@Override
	public void unitRepositioned(final CUnit cUnit) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(cUnit);
		if (renderPeer != null) {
			renderPeer.repositioned(this.viewer);
		}
	}

	@Override
	public void unitUpdatedType(final CUnit simulationUnit, final War3ID typeId,
			final boolean updatePortrait) {
		updateUnitType(simulationUnit, typeId, updatePortrait,
				simulationUnit.getTeamColorOverride() != -1 ? simulationUnit.getTeamColorOverride()
						: this.viewer.simulation.getPlayer(simulationUnit.getPlayerIndex()).getColor(),
				simulationUnit.getX(), simulationUnit.getY(), simulationUnit.getFlyHeight(), simulationUnit.getFacing(),
				simulationUnit.isBuilding(), simulationUnit.getScalingOverride(),
				simulationUnit.getAnimationWalkSpeedOverride(),
				simulationUnit.getAnimationRunSpeedOverride());
	}

	@Override
	public void unitUpdatedType(final CUnit simulationUnit, final War3ID typeId, final boolean updatePortrait,
			final WorldPeerData.TypeChange change) {
		updateUnitType(simulationUnit, typeId, updatePortrait, change.playerColor, change.x, change.y,
				change.flyHeight, change.facing, change.building, change.scalingOverride, change.walkSpeedOverride,
				change.runSpeedOverride);
	}

	private void updateUnitType(final CUnit simulationUnit, final War3ID typeId, final boolean updatePortrait,
			final int customTeamColor, final float unitX, final float unitY, final float flyHeight,
			final float facing, final boolean building, final Float scalingOverride, final Float walkSpeedOverride,
			final Float runSpeedOverride) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(simulationUnit);
		if (renderPeer == null) {
			return;
		}

		final RenderUnitType typeData = this.viewer.getUnitTypeData(typeId);
		final float unitZ = Math.max(this.viewer.getWalkableRenderHeight(unitX, unitY),
				this.viewer.terrain.getGroundHeight(unitX, unitY))
				+ flyHeight;

		BuildingShadow buildingShadowInstance = null;
		final String buildingShadow = typeData.getBuildingShadow();
		if (buildingShadow != null) {
			buildingShadowInstance = this.viewer.terrain.addShadow(buildingShadow, unitX,
					unitY);
		}

		if (renderPeer.shadow != null) {
			renderPeer.shadow.destroy(Gdx.gl30, this.viewer.terrain.centerOffset);
			renderPeer.shadow = null;
		}
		renderPeer.shadow = this.viewer.createUnitShadow(typeData.getRenderShadowType(), unitX, unitY);
		if ((renderPeer.shadow != null) && renderPeer.instance.hidden()) {
			renderPeer.shadow.hide();
		}

		renderPeer.resetRenderUnit(this.viewer, unitX, unitY, unitZ, facing, flyHeight, building,
				customTeamColor /* renderPeer.playerIndex */, simulationUnit, typeData,
				updatePortrait, buildingShadowInstance,
				this.viewer.selectionCircleScaleFactor,
				animationSpeed(walkSpeedOverride, typeData.getAnimationWalkSpeed()),
				animationSpeed(runSpeedOverride, typeData.getAnimationRunSpeed()),
				(scalingOverride != null) ? scalingOverride : typeData.getScalingValue());
		typeData.prioritizeModels();
		this.viewer.widgets.touch(renderPeer);
	}

	/** Walk and run speeds a script gave the unit stay with it when the unit changes its type. */
	static float animationSpeed(final Float override, final float typeSpeed) {
		return (override != null) ? override : typeSpeed;
	}

	@Override
	public void changeUnitScale(final CUnit unit, final float scale, final boolean multiplier) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if (renderPeer == null) {
			return;
		}
		if (multiplier) {
			renderPeer.selectionScale *= scale;
			Vector3 newScale = new Vector3(renderPeer.instance.localScale);
			newScale.scl(scale);
			renderPeer.instance.setScale(new float[] { newScale.x, newScale.y, newScale.z });
		} else {
			renderPeer.selectionScale = scale;
			renderPeer.instance.setScale(new float[] { scale, scale, scale });
		}

	}

	@Override
	public void changeUnitColor(final CUnit unit, final int playerIndex) {
		changeUnitColorTo(unit, this.viewer.simulation.getPlayer(playerIndex).getColor());
	}

	@Override
	public void changeUnitColorTo(final CUnit unit, final int color) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if (renderPeer != null) {
			renderPeer.setPlayerColor(color);
		}
	}

	@Override
	public void setUnitTeamColor(final CUnit unit, final int color) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if (renderPeer != null) {
			renderPeer.setPlayerColor(color);
		}
	}

	@Override
	public void changeUnitVertexColor(final CUnit unit, final Color color) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if (renderPeer != null) {
			renderPeer.setVertexColoring(this.viewer, color);
		}
	}

	@Override
	public void changeUnitVertexColor(final CUnit unit, final float r, final float g,
			final float b) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if (renderPeer != null) {
			renderPeer.setVertexColoring(this.viewer, r, g, b);
		}
	}

	@Override
	public void changeUnitVertexColor(final CUnit unit, final float r, final float g,
			final float b, final float a) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if (renderPeer != null) {
			renderPeer.setVertexColoring(this.viewer, r, g, b, a);
		}
	}

	@Override
	public TextTag spawnTextTag(final CUnit unit, final TextTagConfigType configType,
			final int displayAmount) {
		return spawnTextTag(unit, configType, amountText(configType, displayAmount));
	}

	private static String amountText(final TextTagConfigType configType, final int displayAmount) {
		String text;
		switch (configType) {
		case GOLD:
		case GOLD_BOUNTY:
		case LUMBER:
		case LUMBER_BOUNTY:
		case XP: {
			text = "+" + displayAmount;
			break;
		}
		case MISS_TEXT:
			text = "miss!";
			break;
		case MANA_BURN:
			text = "-" + displayAmount;
			break;
		default:
		case CRITICAL_STRIKE:
		case SHADOW_STRIKE:
		case BASH: {
			text = displayAmount + "!";
			break;
		}
		}
		return text;
	}

	@Override
	public TextTag spawnTextTag(final CUnit unit, final TextTagConfigType configType,
			final String message) {
		return spawnTextTag(unit, configType, message, unit != null, unit == null ? 0 : unit.getX(),
				unit == null ? 0 : unit.getY());
	}

	@Override
	public TextTag spawnTextTag(final CUnit unit, final TextTagConfigType configType, final String message,
			final int displayAmount, final boolean placed, final float x, final float y) {
		return spawnTextTag(unit, configType, message != null ? message : amountText(configType, displayAmount),
				placed, x, y);
	}

	private TextTag spawnTextTag(final CUnit unit, final TextTagConfigType configType, final String message,
			final boolean placed, final float x, final float y) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		final TextTagConfig textTagConfig = this.viewer.getTextTagConfig(configType.getKey());
		final Vector3 unitPosition;
		if (renderPeer != null) {
			unitPosition = new Vector3(renderPeer.location);
		} else if (placed) {
			// try to fudge it and spawn in place of stale unit
			unitPosition = new Vector3(x, y, this.viewer.terrain.getGroundHeight(x, y));
		} else {
			unitPosition = new Vector3(0, 0, 0);
		}
		unitPosition.z -= UNIT_TEXT_TAG_DROP;
		final TextTag textTag = new TextTag(unitPosition,
				new Vector2(textTagConfig.getVelocity()[0], textTagConfig.getVelocity()[1]),
				message, textTagConfig.getColor(), textTagConfig.getLifetime(),
				textTagConfig.getFadeStart(), textTagConfig.getHeight(),
				War3MapViewer.BUILTIN_TEXT_TAG_REPORTED_HANDLE_ID);
		textTag.setCenteredOnPoint(true);
		this.viewer.textTags.add(textTag);
		return textTag;
	}

	@Override
	public TextTag createTextTag() {
		// The game gives script text tags their handle id from its own pool.
		final TextTag genericTextTag = new TextTag(new Vector3(Vector3.Zero), new Vector2(0, 0),
				"", Color.WHITE, 100, 0, War3MapViewer.DEFAULT_TEXT_TAG_HEIGHT,
				War3MapViewer.BUILTIN_TEXT_TAG_REPORTED_HANDLE_ID);
		genericTextTag.setPermanent(true);
		this.viewer.textTags.add(genericTextTag);
		return genericTextTag;
	}

	@Override
	public void destroyTextTag(final TextTag textTag) {
		this.viewer.textTags.remove(textTag);
	}

	@Override
	public void spawnUIUnitGetItemSound(final CUnit cUnit, final CItem item) {
		if (cUnit != null) {
			spawnItemSound(cUnit, true, cUnit.getPlayerIndex());
		}
	}

	@Override
	public void spawnUIUnitDropItemSound(final CUnit cUnit, final CItem item) {
		if (cUnit != null) {
			spawnItemSound(cUnit, false, cUnit.getPlayerIndex());
		}
	}

	@Override
	public void spawnItemSound(final CUnit unit, final boolean get, final int playerIndex) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(unit);
		if ((renderPeer != null) && (this.viewer.localPlayerIndex == playerIndex)) {
			this.viewer.uiSounds.getSound(get ? "ItemGet" : "ItemDrop").play(
					this.viewer.worldScene.audioContext, renderPeer.getX(),
					renderPeer.getY(), renderPeer.getZ());
		}
	}

	@Override
	public SimulationRenderComponent spawnAbilitySoundEffect(final CUnit caster,
			final War3ID alias) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(caster);
		final AbilityUI abilityUi = this.viewer.abilityDataUI.getUI(alias);
		if ((renderPeer == null) || (abilityUi == null)
				|| (abilityUi.getEffectSound() == null) || (!isLoopingSound(abilityUi.getEffectSound())
						&& !this.viewer.isSoundHeardAt(renderPeer.getX(), renderPeer.getY()))) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		final UnitSound effectSound = this.viewer.uiSounds.getSound(abilityUi.getEffectSound());
		if (effectSound == null) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		final long soundId = effectSound.playFollowing(this.viewer.worldScene.audioContext, renderPeer.getX(),
				renderPeer.getY(), renderPeer.getZ(), null, renderPeer.location);
		if (soundId == -1) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		if (!effectSound.isLooping()) {
			return new SimulationRenderComponent() {
				@Override
				public void remove() {
					effectSound.stop(soundId);
				}
			};
		}
		// Stopping the ability's sound must find this loop too.
		final String effectName = abilityUi.getEffectSound();
		addCasterLoop(caster, alias, effectName, soundId);
		return new SimulationRenderComponent() {
			@Override
			public void remove() {
				if (War3MapRenderController.this.casterLoops.remove(caster, alias, soundId)) {
					effectSound.stop(soundId);
				}
			}
		};
	}

	private boolean isLoopingSound(final String soundName) {
		final UnitSound sound = this.viewer.uiSounds.getSound(soundName);
		return (sound != null) && sound.isLooping();
	}

	@Override
	public SimulationRenderComponent loopAbilitySoundEffect(final CUnit caster,
			final War3ID alias) {
		final RenderUnit renderPeer = this.viewer.unitToRenderPeer.get(caster);
		final AbilityUI abilityUi = this.viewer.abilityDataUI.getUI(alias);
		final String loopedSound;
		if (abilityUi != null) {
			loopedSound = abilityUi.getEffectSoundLooped();
		}
		else {
			// Buffs such as Cyclone and Mana Flare carry their own looped sound.
			final BuffUI buffUi = this.viewer.abilityDataUI.getBuffUI(alias);
			loopedSound = buffUi == null ? null : buffUi.getEffectSoundLooped();
		}
		if ((renderPeer == null) || (loopedSound == null) || loopedSound.isEmpty()) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		// The loop follows the unit and the player's sight, so it starts whether or not the unit is seen now.
		final UnitSound loopSound = this.viewer.uiSounds.getSound(loopedSound);
		final long soundId = loopSound == null ? -1
				: loopSound.playFollowing(this.viewer.worldScene.audioContext, renderPeer.getX(), renderPeer.getY(),
						renderPeer.getZ(), true, renderPeer.location);
		if (soundId == -1) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		addCasterLoop(caster, alias, loopedSound, soundId);
		return new SimulationRenderComponent() {
			@Override
			public void remove() {
				// An id the caster's removal or a stop already ended may name another voice by now.
				if (War3MapRenderController.this.casterLoops.remove(caster, alias, soundId)) {
					loopSound.stop(soundId);
				}
			}
		};
	}

	@Override
	public void stopAbilitySoundEffect(final CUnit caster, final War3ID alias) {
		stopCasterLoops(this.casterLoops.take(caster, alias));
		// A loop started some other way (a looping effect sound, a script's place sound) has no owner to find; when no
		// caster follows this ability's looped sound, ending all of it cannot cut another caster's loop.
		final AbilityUI abilityUi = this.viewer.abilityDataUI.getUI(alias);
		final String looped = abilityUi == null ? null : abilityUi.getEffectSoundLooped();
		if ((looped != null) && !looped.isEmpty() && !this.casterLoops.hasSound(looped)) {
			final UnitSound sound = this.viewer.uiSounds.getSound(looped);
			if (sound != null) {
				sound.stop();
			}
		}
	}

	@Override
	public SimulationRenderComponent spawnAbilitySoundEffect(final float x, float y,
			final War3ID alias, final boolean looping) {
		final AbilityUI abilityUi = this.viewer.abilityDataUI.getUI(alias);
		if (abilityUi == null) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		final String soundName = looping ? abilityUi.getEffectSoundLooped()
				: abilityUi.getEffectSound();
		if ((soundName == null)
				|| (!isLoopingSound(soundName) && !this.viewer.isSoundHeardAt(x, y))) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		final UnitSound sound = this.viewer.uiSounds.getSound(soundName);
		if (sound == null) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		final long soundId = sound.play(
				this.viewer.worldScene.audioContext, x, y,
				this.viewer.terrain.getGroundHeight(x, y));
		if (soundId == -1) {
			return SimulationRenderComponent.DO_NOTHING;
		}
		return new SimulationRenderComponent() {
			@Override
			public void remove() {
				sound.stop(soundId);
			}
		};
	}

	@Override
	public void unitPreferredSelectionReplacement(final CUnit oldUnit, final CUnit newUnit) {
		final RenderUnit oldRenderPeer = this.viewer.unitToRenderPeer.get(oldUnit);
		final RenderUnit newRenderPeer = this.viewer.unitToRenderPeer.get(newUnit);
		oldRenderPeer.setPreferredSelectionReplacement(newRenderPeer);

	}

	@Override
	public void blightChanged(final float[] cornerPositions, final boolean blighted) {
		this.viewer.blightChanged(cornerPositions, blighted);
	}

	@Override
	public void blightGroundChanged(final float[] cornerPositions) {
		this.viewer.blightGroundChanged(cornerPositions);
	}

	@Override
	public void adjustTerrain(int[] rect, float[] modBuffer) {
		this.viewer.terrain.updateGroundBuffer(rect, modBuffer);
	}

	@Override
	public void adjustTerrain(float x, float y, float i) {
		this.viewer.terrain.updateGroundBuffer(x, y, i);
	}

	@Override
	public void setTerrainDeformation(final int column, final int row, final int width,
			final int height, final float[] offsets) {
		this.viewer.terrain.setDeformation(column, row, width, height, offsets);
	}

	@Override
	public void setTerrainTypes(final int[] cells) {
		this.viewer.terrain.setGroundTypes(cells);
	}

	@Override
	public void changeUnitPlayerColor(final CUnit unit, final int previousColor,
			final int newColor) {
		final RenderUnit renderUnit = this.viewer.getRenderPeer(unit);
		if (renderUnit.playerIndex == previousColor) {
			renderUnit.setPlayerColor(newColor);
		}

	}
}
