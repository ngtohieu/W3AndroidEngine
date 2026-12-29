package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The types and natives that newer game versions added to common.j and that the engine has code for, and the constants
 * for them. A map made with a newer editor uses them, and game data of an older version does not declare them, so the
 * script would not compile: what the data's common.j lacks is declared after the file, before any script uses it.
 * Each entry is "type name base" or "native Name(parameter types) return type".
 */
public final class CommonSupplement {
	private static final String[] ENTRIES = {
		"type abilitybooleanfield handle",
		"type abilitybooleanlevelarrayfield handle",
		"type abilitybooleanlevelfield handle",
		"type abilityintegerfield handle",
		"type abilityintegerlevelarrayfield handle",
		"type abilityintegerlevelfield handle",
		"type abilityrealfield handle",
		"type abilityreallevelarrayfield handle",
		"type abilityreallevelfield handle",
		"type abilitystringfield handle",
		"type abilitystringlevelarrayfield handle",
		"type abilitystringlevelfield handle",
		"type animtype handle",
		"type armortype handle",
		"type commandbuttoneffect handle",
		"type defensetype handle",
		"type equipmentType handle",
		"type fogstyle handle",
		"type frameeventtype handle",
		"type framehandle agent",
		"type framepointtype handle",
		"type heroattribute handle",
		"type itemTag handle",
		"type itembooleanfield handle",
		"type itemintegerfield handle",
		"type itemrealfield handle",
		"type itemstringfield handle",
		"type loadoutslot handle",
		"type metakeytype handle",
		"type minimapicon handle",
		"type mousebuttontype handle",
		"type movetype handle",
		"type originframetype handle",
		"type oskeytype handle",
		"type pathingflag handle",
		"type regentype handle",
		"type subanimtype handle",
		"type targetflag handle",
		"type textaligntype handle",
		"type unitbooleanfield handle",
		"type unitcategory handle",
		"type unitintegerfield handle",
		"type unitrealfield handle",
		"type unitstringfield handle",
		"type unitweaponbooleanfield handle",
		"type unitweaponintegerfield handle",
		"type unitweaponrealfield handle",
		"type unitweaponstringfield handle",
		"native AddCameraBlocker(rect) nothing",
		"native AllowHeroGlowOnUnit(unit) nothing",
		"native AutomationSetTestType(string) nothing",
		"native AutomationTestingFinished() nothing",
		"native BlzAddAbilityBooleanLevelArrayField(ability,abilitybooleanlevelarrayfield,integer,boolean) boolean",
		"native BlzAddAbilityIntegerLevelArrayField(ability,abilityintegerlevelarrayfield,integer,integer) boolean",
		"native BlzAddAbilityRealLevelArrayField(ability,abilityreallevelarrayfield,integer,real) boolean",
		"native BlzAddAbilityStringLevelArrayField(ability,abilitystringlevelarrayfield,integer,string) boolean",
		"native BlzAdjustUnitAbilityCooldownPercent(unit,integer,real) nothing",
		"native BlzAdjustUnitAbilityCooldownRemaining(unit,integer,real) nothing",
		"native BlzBitAnd(integer,integer) integer",
		"native BlzBitOr(integer,integer) integer",
		"native BlzBitXor(integer,integer) integer",
		"native BlzCameraGetCameraType() integer",
		"native BlzCameraSetCameraType(integer) nothing",
		"native BlzCameraSetupApplyForceDurationSmooth(camerasetup,boolean,real,real,real,real) nothing",
		"native BlzCameraSetupGetCameraType(camerasetup) integer",
		"native BlzCameraSetupGetLabel(camerasetup) string",
		"native BlzCameraSetupSetCameraType(camerasetup,integer) nothing",
		"native BlzCameraSetupSetLabel(camerasetup,string) nothing",
		"native BlzChangeMinimapTerrainTex(string) boolean",
		"native BlzConvertColor(integer,integer,integer,integer) integer",
		"native BlzCreateDeadDestructablePitchRoll(integer,real,real,real,real,real,real,integer) destructable",
		"native BlzCreateDeadDestructablePitchRollWithColor(integer,real,real,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableWithColor(integer,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableWithSkin(integer,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDeadDestructableWithSkinColor(integer,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableWithSkinPitchRoll(integer,real,real,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDeadDestructableWithSkinPitchRollColor(integer,real,real,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableZPitchRoll(integer,real,real,real,real,real,real,real,integer) destructable",
		"native BlzCreateDeadDestructableZPitchRollWithColor(integer,real,real,real,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableZWithColor(integer,real,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableZWithSkin(integer,real,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDeadDestructableZWithSkinColor(integer,real,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDeadDestructableZWithSkinPitchRoll(integer,real,real,real,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDeadDestructableZWithSkinPitchRollColor(integer,real,real,real,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDestructablePitchRoll(integer,real,real,real,real,real,real,integer) destructable",
		"native BlzCreateDestructablePitchRollWithColor(integer,real,real,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDestructableWithColor(integer,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDestructableWithSkin(integer,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDestructableWithSkinColor(integer,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDestructableWithSkinPitchRoll(integer,real,real,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDestructableWithSkinPitchRollColor(integer,real,real,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDestructableZPitchRoll(integer,real,real,real,real,real,real,real,integer) destructable",
		"native BlzCreateDestructableZPitchRollWithColor(integer,real,real,real,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDestructableZWithColor(integer,real,real,real,real,real,integer,playercolor) destructable",
		"native BlzCreateDestructableZWithSkin(integer,real,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDestructableZWithSkinColor(integer,real,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateDestructableZWithSkinPitchRoll(integer,real,real,real,real,real,real,real,integer,integer) destructable",
		"native BlzCreateDestructableZWithSkinPitchRollColor(integer,real,real,real,real,real,real,real,integer,integer,playercolor) destructable",
		"native BlzCreateFrame(string,framehandle,integer,integer) framehandle",
		"native BlzCreateFrameByType(string,string,framehandle,string,integer) framehandle",
		"native BlzCreateItemWithSkin(integer,real,real,integer) item",
		"native BlzCreateSimpleFrame(string,framehandle,integer) framehandle",
		"native BlzCreateUnitWithSkin(player,integer,real,real,real,integer) unit",
		"native BlzDecPlayerTechResearched(player,integer,integer) nothing",
		"native BlzDeleteHeroAbility(unit,integer) nothing",
		"native BlzDestroyFrame(framehandle) nothing",
		"native BlzDisplayChatMessage(player,integer,string) nothing",
		"native BlzEnableCursor(boolean) nothing",
		"native BlzEnableSelections(boolean,boolean) nothing",
		"native BlzEnableTargetIndicator(boolean) nothing",
		"native BlzEnableUIAutoPosition(boolean) nothing",
		"native BlzEndRecording() nothing",
		"native BlzEndUnitAbilityCooldown(unit,integer) nothing",
		"native BlzForceHasPlayer(force,player) boolean",
		"native BlzFrameAddText(framehandle,string) nothing",
		"native BlzFrameCageMouse(framehandle,boolean) nothing",
		"native BlzFrameClearAllPoints(framehandle) nothing",
		"native BlzFrameClick(framehandle) nothing",
		"native BlzFrameGetAlpha(framehandle) integer",
		"native BlzFrameGetChild(framehandle,integer) framehandle",
		"native BlzFrameGetChildrenCount(framehandle) integer",
		"native BlzFrameGetEnable(framehandle) boolean",
		"native BlzFrameGetHeight(framehandle) real",
		"native BlzFrameGetName(framehandle) string",
		"native BlzFrameGetParent(framehandle) framehandle",
		"native BlzFrameGetText(framehandle) string",
		"native BlzFrameGetTextSizeLimit(framehandle) integer",
		"native BlzFrameGetValue(framehandle) real",
		"native BlzFrameGetWidth(framehandle) real",
		"native BlzFrameIsVisible(framehandle) boolean",
		"native BlzFrameSetAbsPoint(framehandle,framepointtype,real,real) nothing",
		"native BlzFrameSetAllPoints(framehandle,framehandle) nothing",
		"native BlzFrameSetAlpha(framehandle,integer) nothing",
		"native BlzFrameSetEnable(framehandle,boolean) nothing",
		"native BlzFrameSetFocus(framehandle,boolean) nothing",
		"native BlzFrameSetFont(framehandle,string,real,integer) nothing",
		"native BlzFrameSetLevel(framehandle,integer) nothing",
		"native BlzFrameSetMinMaxValue(framehandle,real,real) nothing",
		"native BlzFrameSetModel(framehandle,string,integer) nothing",
		"native BlzFrameSetParent(framehandle,framehandle) nothing",
		"native BlzFrameSetPoint(framehandle,framepointtype,framehandle,framepointtype,real,real) nothing",
		"native BlzFrameSetScale(framehandle,real) nothing",
		"native BlzFrameSetSize(framehandle,real,real) nothing",
		"native BlzFrameSetSpriteAnimate(framehandle,integer,integer) nothing",
		"native BlzFrameSetStepSize(framehandle,real) nothing",
		"native BlzFrameSetText(framehandle,string) nothing",
		"native BlzFrameSetTextAlignment(framehandle,textaligntype,textaligntype) nothing",
		"native BlzFrameSetTextColor(framehandle,integer) nothing",
		"native BlzFrameSetTextSizeLimit(framehandle,integer) nothing",
		"native BlzFrameSetTexture(framehandle,string,integer,boolean) nothing",
		"native BlzFrameSetTooltip(framehandle,framehandle) nothing",
		"native BlzFrameSetValue(framehandle,real) nothing",
		"native BlzFrameSetVertexColor(framehandle,integer) nothing",
		"native BlzFrameSetVisible(framehandle,boolean) nothing",
		"native BlzFrameToPixelX(real) integer",
		"native BlzFrameToPixelY(real) integer",
		"native BlzGetAbilityActivatedExtendedTooltip(integer,integer) string",
		"native BlzGetAbilityActivatedIcon(integer) string",
		"native BlzGetAbilityActivatedPosX(integer) integer",
		"native BlzGetAbilityActivatedPosY(integer) integer",
		"native BlzGetAbilityActivatedTooltip(integer,integer) string",
		"native BlzGetAbilityBooleanField(ability,abilitybooleanfield) boolean",
		"native BlzGetAbilityBooleanLevelArrayField(ability,abilitybooleanlevelarrayfield,integer,integer) boolean",
		"native BlzGetAbilityBooleanLevelField(ability,abilitybooleanlevelfield,integer) boolean",
		"native BlzGetAbilityCooldown(integer,integer) real",
		"native BlzGetAbilityExtendedTooltip(integer,integer) string",
		"native BlzGetAbilityIcon(integer) string",
		"native BlzGetAbilityId(ability) integer",
		"native BlzGetAbilityIntegerField(ability,abilityintegerfield) integer",
		"native BlzGetAbilityIntegerLevelArrayField(ability,abilityintegerlevelarrayfield,integer,integer) integer",
		"native BlzGetAbilityIntegerLevelField(ability,abilityintegerlevelfield,integer) integer",
		"native BlzGetAbilityManaCost(integer,integer) integer",
		"native BlzGetAbilityPosX(integer) integer",
		"native BlzGetAbilityPosY(integer) integer",
		"native BlzGetAbilityRealField(ability,abilityrealfield) real",
		"native BlzGetAbilityRealLevelArrayField(ability,abilityreallevelarrayfield,integer,integer) real",
		"native BlzGetAbilityRealLevelField(ability,abilityreallevelfield,integer) real",
		"native BlzGetAbilityResearchExtendedTooltip(integer,integer) string",
		"native BlzGetAbilityResearchTooltip(integer,integer) string",
		"native BlzGetAbilityStringField(ability,abilitystringfield) string",
		"native BlzGetAbilityStringLevelArrayField(ability,abilitystringlevelarrayfield,integer,integer) string",
		"native BlzGetAbilityStringLevelField(ability,abilitystringlevelfield,integer) string",
		"native BlzGetAbilityTooltip(integer,integer) string",
		"native BlzGetAbsorbingItem() item",
		"native BlzGetAnimName(animtype) string",
		"native BlzGetCameraAllowsHotkeyTargetLock() boolean",
		"native BlzGetDoodadId(integer) integer",
		"native BlzGetDoodadIsUsingModelAxes(integer) boolean",
		"native BlzGetDoodadPitch(integer) real",
		"native BlzGetDoodadRoll(integer) real",
		"native BlzGetDoodadScaleX(integer) real",
		"native BlzGetDoodadScaleY(integer) real",
		"native BlzGetDoodadScaleZ(integer) real",
		"native BlzGetDoodadVariation(integer) integer",
		"native BlzGetDoodadX(integer) real",
		"native BlzGetDoodadY(integer) real",
		"native BlzGetDoodadYaw(integer) real",
		"native BlzGetDoodadZ(integer) real",
		"native BlzGetEquippedItem() item",
		"native BlzGetEventAttackType() attacktype",
		"native BlzGetEventDamageTarget() unit",
		"native BlzGetEventDamageType() damagetype",
		"native BlzGetEventIsAttack() boolean",
		"native BlzGetEventWeaponType() weapontype",
		"native BlzGetFrameByName(string,integer) framehandle",
		"native BlzGetHUDScale() real",
		"native BlzGetItemAbility(item,integer) ability",
		"native BlzGetItemAbilityByIndex(item,integer) ability",
		"native BlzGetItemBooleanField(item,itembooleanfield) boolean",
		"native BlzGetItemDescription(item) string",
		"native BlzGetItemEquipmentType(item) equipmentType",
		"native BlzGetItemExtendedTooltip(item) string",
		"native BlzGetItemIconPath(item) string",
		"native BlzGetItemIntegerField(item,itemintegerfield) integer",
		"native BlzGetItemRealField(item,itemrealfield) real",
		"native BlzGetItemSkin(item) integer",
		"native BlzGetItemStringField(item,itemstringfield) string",
		"native BlzGetItemTag(item) itemTag",
		"native BlzGetItemTooltip(item) string",
		"native BlzGetLocalClientHeight() integer",
		"native BlzGetLocalClientWidth() integer",
		"native BlzGetLocalSpecialEffectX(effect) real",
		"native BlzGetLocalSpecialEffectY(effect) real",
		"native BlzGetLocalSpecialEffectZ(effect) real",
		"native BlzGetLocalUnitZ(unit) real",
		"native BlzGetLocale() string",
		"native BlzGetManipulatedItemWasAbsorbed() boolean",
		"native BlzGetMinShadowCastingPointLightCount() integer",
		"native BlzGetModelCinematicGameCurrentShot() integer",
		"native BlzGetModelCinematicGameRemainingTime() real",
		"native BlzGetModelCinematicGameShotCount() integer",
		"native BlzGetMouseFocusUnit() unit",
		"native BlzGetMouseScreenPosX() integer",
		"native BlzGetMouseScreenPosY() integer",
		"native BlzGetNumDoodads() integer",
		"native BlzGetOriginFrame(originframetype,integer) framehandle",
		"native BlzGetPlayerTownHallCount(player) integer",
		"native BlzGetSpecialEffectScale(effect) real",
		"native BlzGetStackingItemSource() item",
		"native BlzGetStackingItemTarget() item",
		"native BlzGetStackingItemTargetPreviousCharges() integer",
		"native BlzGetTriggerFrame() framehandle",
		"native BlzGetTriggerFrameEvent() frameeventtype",
		"native BlzGetTriggerFrameText() string",
		"native BlzGetTriggerFrameValue() real",
		"native BlzGetTriggerPlayerIsKeyDown() boolean",
		"native BlzGetTriggerPlayerKey() oskeytype",
		"native BlzGetTriggerPlayerMetaKey() integer",
		"native BlzGetTriggerPlayerMouseButton() mousebuttontype",
		"native BlzGetTriggerPlayerMousePosition() location",
		"native BlzGetTriggerPlayerMouseX() real",
		"native BlzGetTriggerPlayerMouseY() real",
		"native BlzGetTriggerSyncData() string",
		"native BlzGetTriggerSyncPrefix() string",
		"native BlzGetUnequippedItem() item",
		"native BlzGetUnitAbility(unit,integer) ability",
		"native BlzGetUnitAbilityByIndex(unit,integer) ability",
		"native BlzGetUnitAbilityCooldown(unit,integer,integer) real",
		"native BlzGetUnitAbilityCooldownPercent(unit,integer) real",
		"native BlzGetUnitAbilityCooldownRemaining(unit,integer) real",
		"native BlzGetUnitAbilityManaCost(unit,integer,integer) integer",
		"native BlzGetUnitAnimationDuration(unit,string) real",
		"native BlzGetUnitAnimationDurationByIndex(unit,integer) real",
		"native BlzGetUnitArmor(unit) real",
		"native BlzGetUnitAttackCooldown(unit,integer) real",
		"native BlzGetUnitBaseDamage(unit,integer) integer",
		"native BlzGetUnitBooleanField(unit,unitbooleanfield) boolean",
		"native BlzGetUnitCollisionSize(unit) real",
		"native BlzGetUnitDiceNumber(unit,integer) integer",
		"native BlzGetUnitDiceSides(unit,integer) integer",
		"native BlzGetUnitIntegerField(unit,unitintegerfield) integer",
		"native BlzGetUnitMaxHP(unit) integer",
		"native BlzGetUnitMaxMana(unit) integer",
		"native BlzGetUnitOrderCount(unit) integer",
		"native BlzGetUnitRealField(unit,unitrealfield) real",
		"native BlzGetUnitSkin(unit) integer",
		"native BlzGetUnitStringField(unit,unitstringfield) string",
		"native BlzGetUnitWeaponBooleanField(unit,unitweaponbooleanfield,integer) boolean",
		"native BlzGetUnitWeaponIntegerField(unit,unitweaponintegerfield,integer) integer",
		"native BlzGetUnitWeaponRealField(unit,unitweaponrealfield,integer) real",
		"native BlzGetUnitWeaponStringField(unit,unitweaponstringfield,integer) string",
		"native BlzGetUnitZ(unit) real",
		"native BlzGroupAddGroupFast(group,group) integer",
		"native BlzGroupGetSize(group) integer",
		"native BlzGroupRemoveGroupFast(group,group) integer",
		"native BlzGroupUnitAt(group,integer) unit",
		"native BlzHideCinematicPanels(boolean) nothing",
		"native BlzHideOriginFrames(boolean) nothing",
		"native BlzIsItemEquipped(item) boolean",
		"native BlzIsItemInBag(item) boolean",
		"native BlzIsKeyPressed(oskeytype) boolean",
		"native BlzIsLocalClientActive() boolean",
		"native BlzIsMetaKeyPressed(integer) boolean",
		"native BlzIsMouseButtonPressed(mousebuttontype) boolean",
		"native BlzIsSelectionCircleEnabled() boolean",
		"native BlzIsSelectionEnabled() boolean",
		"native BlzIsTargetIndicatorEnabled() boolean",
		"native BlzIsTerrainPathableEx(real,real,pathingtype) boolean",
		"native BlzIsUnitInvulnerable(unit) boolean",
		"native BlzIsUnitSelectable(unit) boolean",
		"native BlzItemAddAbility(item,integer) boolean",
		"native BlzItemRemoveAbility(item,integer) boolean",
		"native BlzLoadTOCFile(string) boolean",
		"native BlzLockHUDScale() nothing",
		"native BlzPauseThematicMusicOnFocusLost(boolean) nothing",
		"native BlzPauseUnitEx(unit,boolean) nothing",
		"native BlzPixelToFrameX(integer) real",
		"native BlzPixelToFrameY(integer) real",
		"native BlzPlayModelCinematicGameAtPosition(string,real,real,real,real) nothing",
		"native BlzPlaySpecialEffect(effect,animtype) nothing",
		"native BlzPlaySpecialEffectWithTimeScale(effect,animtype,real) nothing",
		"native BlzPreloadModelCinematicGame(string) boolean",
		"native BlzQueueBuildOrderById(unit,integer,real,real) boolean",
		"native BlzQueueImmediateOrderById(unit,integer) boolean",
		"native BlzQueueInstantPointOrderById(unit,integer,real,real,widget) boolean",
		"native BlzQueueInstantTargetOrderById(unit,integer,widget,widget) boolean",
		"native BlzQueueNeutralImmediateOrderById(player,unit,integer) boolean",
		"native BlzQueueNeutralPointOrderById(player,unit,integer,real,real) boolean",
		"native BlzQueueNeutralTargetOrderById(player,unit,integer,widget) boolean",
		"native BlzQueuePointOrderById(unit,integer,real,real) boolean",
		"native BlzQueueSpecialEffectAnimation(effect,string) nothing",
		"native BlzQueueTargetOrderById(unit,integer,widget) boolean",
		"native BlzRemoveAbilityBooleanLevelArrayField(ability,abilitybooleanlevelarrayfield,integer,boolean) boolean",
		"native BlzRemoveAbilityIntegerLevelArrayField(ability,abilityintegerlevelarrayfield,integer,integer) boolean",
		"native BlzRemoveAbilityRealLevelArrayField(ability,abilityreallevelarrayfield,integer,real) boolean",
		"native BlzRemoveAbilityStringLevelArrayField(ability,abilitystringlevelarrayfield,integer,string) boolean",
		"native BlzRemoveEffect(effect) nothing",
		"native BlzResetSpecialEffectMatrix(effect) nothing",
		"native BlzResetUnitAttack(unit,integer) nothing",
		"native BlzResetUnitTalents(unit) nothing",
		"native BlzSendSyncData(string,string) boolean",
		"native BlzSetAbilityActivatedExtendedTooltip(integer,string,integer) nothing",
		"native BlzSetAbilityActivatedIcon(integer,string) nothing",
		"native BlzSetAbilityActivatedPosX(integer,integer) nothing",
		"native BlzSetAbilityActivatedPosY(integer,integer) nothing",
		"native BlzSetAbilityActivatedTooltip(integer,string,integer) nothing",
		"native BlzSetAbilityBooleanField(ability,abilitybooleanfield,boolean) boolean",
		"native BlzSetAbilityBooleanLevelArrayField(ability,abilitybooleanlevelarrayfield,integer,integer,boolean) boolean",
		"native BlzSetAbilityBooleanLevelField(ability,abilitybooleanlevelfield,integer,boolean) boolean",
		"native BlzSetAbilityExtendedTooltip(integer,string,integer) nothing",
		"native BlzSetAbilityIcon(integer,string) nothing",
		"native BlzSetAbilityIntegerField(ability,abilityintegerfield,integer) boolean",
		"native BlzSetAbilityIntegerLevelArrayField(ability,abilityintegerlevelarrayfield,integer,integer,integer) boolean",
		"native BlzSetAbilityIntegerLevelField(ability,abilityintegerlevelfield,integer,integer) boolean",
		"native BlzSetAbilityPosX(integer,integer) nothing",
		"native BlzSetAbilityPosY(integer,integer) nothing",
		"native BlzSetAbilityRealField(ability,abilityrealfield,real) boolean",
		"native BlzSetAbilityRealLevelArrayField(ability,abilityreallevelarrayfield,integer,integer,real) boolean",
		"native BlzSetAbilityRealLevelField(ability,abilityreallevelfield,integer,real) boolean",
		"native BlzSetAbilityResearchExtendedTooltip(integer,string,integer) nothing",
		"native BlzSetAbilityResearchTooltip(integer,string,integer) nothing",
		"native BlzSetAbilityStringField(ability,abilitystringfield,string) boolean",
		"native BlzSetAbilityStringLevelArrayField(ability,abilitystringlevelarrayfield,integer,integer,string) boolean",
		"native BlzSetAbilityStringLevelField(ability,abilitystringlevelfield,integer,string) boolean",
		"native BlzSetAbilityTooltip(integer,string,integer) nothing",
		"native BlzSetCameraAllowsHotkeyTargetLock(boolean) nothing",
		"native BlzSetCinematicEnabledDE(boolean) nothing",
		"native BlzSetEventAttackType(attacktype) boolean",
		"native BlzSetEventDamage(real) nothing",
		"native BlzSetEventDamageType(damagetype) boolean",
		"native BlzSetEventWeaponType(weapontype) boolean",
		"native BlzSetHDWaterColor(integer,integer,integer) nothing",
		"native BlzSetHDWaterColorOverride(boolean) nothing",
		"native BlzSetHDWaterEdgeSoftness(integer) nothing",
		"native BlzSetHDWaterEmissivity(integer) nothing",
		"native BlzSetHDWaterEnvMapStrength(integer) nothing",
		"native BlzSetHDWaterMaxOpacity(integer) nothing",
		"native BlzSetHDWaterMinOpacity(integer) nothing",
		"native BlzSetHDWaterReflectivity(integer) nothing",
		"native BlzSetHDWaterVertexDisplacement(integer) nothing",
		"native BlzSetHDWaterWaveStrength(integer) nothing",
		"native BlzSetHUDScale(integer) nothing",
		"native BlzSetHeroProperName(unit,string) nothing",
		"native BlzSetItemBooleanField(item,itembooleanfield,boolean) boolean",
		"native BlzSetItemColor(item,playercolor) nothing",
		"native BlzSetItemDescription(item,string) nothing",
		"native BlzSetItemExtendedTooltip(item,string) nothing",
		"native BlzSetItemIconPath(item,string) nothing",
		"native BlzSetItemIntegerField(item,itemintegerfield,integer) boolean",
		"native BlzSetItemName(item,string) nothing",
		"native BlzSetItemRealField(item,itemrealfield,real) boolean",
		"native BlzSetItemSkin(item,integer) nothing",
		"native BlzSetItemStringField(item,itemstringfield,string) boolean",
		"native BlzSetItemTooltip(item,string) nothing",
		"native BlzSetMinShadowCastingPointLightCount(integer) nothing",
		"native BlzSetMousePos(integer,integer) nothing",
		"native BlzSetSingleDoodadAnimation(integer,string,boolean) nothing",
		"native BlzSetSingleDoodadColor(integer,playercolor) nothing",
		"native BlzSetSpecialEffectAlpha(effect,integer) nothing",
		"native BlzSetSpecialEffectAnimation(effect,string) nothing",
		"native BlzSetSpecialEffectAnimationBlendTime(effect,real) nothing",
		"native BlzSetSpecialEffectColor(effect,integer,integer,integer) nothing",
		"native BlzSetSpecialEffectColorByPlayer(effect,player) nothing",
		"native BlzSetSpecialEffectHeight(effect,real) nothing",
		"native BlzSetSpecialEffectMatrixScale(effect,real,real,real) nothing",
		"native BlzSetSpecialEffectOrientation(effect,real,real,real) nothing",
		"native BlzSetSpecialEffectPitch(effect,real) nothing",
		"native BlzSetSpecialEffectPosition(effect,real,real,real) nothing",
		"native BlzSetSpecialEffectPositionLoc(effect,location) nothing",
		"native BlzSetSpecialEffectRoll(effect,real) nothing",
		"native BlzSetSpecialEffectScale(effect,real) nothing",
		"native BlzSetSpecialEffectTime(effect,real) nothing",
		"native BlzSetSpecialEffectTimeScale(effect,real) nothing",
		"native BlzSetSpecialEffectX(effect,real) nothing",
		"native BlzSetSpecialEffectY(effect,real) nothing",
		"native BlzSetSpecialEffectYaw(effect,real) nothing",
		"native BlzSetSpecialEffectZ(effect,real) nothing",
		"native BlzSetTerrainFogColor(real,real,real) nothing",
		"native BlzSetTerrainFogDensity(real) nothing",
		"native BlzSetTerrainFogDrawOverSky(boolean) nothing",
		"native BlzSetTerrainFogHeightEnd(real) nothing",
		"native BlzSetTerrainFogHeightStart(real) nothing",
		"native BlzSetTerrainFogLinearEnd(real) nothing",
		"native BlzSetTerrainFogLinearStart(real) nothing",
		"native BlzSetTerrainFogMaxLinearDensity(real) nothing",
		"native BlzSetTerrainFogStyle(fogstyle) nothing",
		"native BlzSetTerrainFogZEnd(real) nothing",
		"native BlzSetTerrainFogZStart(real) nothing",
		"native BlzSetThematicMusicAbsoluteVolume(integer) nothing",
		"native BlzSetUnitAbilityCooldown(unit,integer,integer,real) nothing",
		"native BlzSetUnitAbilityCooldownPercent(unit,integer,real) nothing",
		"native BlzSetUnitAbilityCooldownRemaining(unit,integer,real) nothing",
		"native BlzSetUnitAbilityManaCost(unit,integer,integer,integer) nothing",
		"native BlzSetUnitArmor(unit,real) nothing",
		"native BlzSetUnitAttackCooldown(unit,real,integer) nothing",
		"native BlzSetUnitBaseDamage(unit,integer,integer) nothing",
		"native BlzSetUnitBooleanField(unit,unitbooleanfield,boolean) boolean",
		"native BlzSetUnitDiceNumber(unit,integer,integer) nothing",
		"native BlzSetUnitDiceSides(unit,integer,integer) nothing",
		"native BlzSetUnitFacingEx(unit,real) nothing",
		"native BlzSetUnitIntegerField(unit,unitintegerfield,integer) boolean",
		"native BlzSetUnitMaxHP(unit,integer) nothing",
		"native BlzSetUnitMaxMana(unit,integer) nothing",
		"native BlzSetUnitName(unit,string) nothing",
		"native BlzSetUnitRealField(unit,unitrealfield,real) boolean",
		"native BlzSetUnitSkin(unit,integer) nothing",
		"native BlzSetUnitStringField(unit,unitstringfield,string) boolean",
		"native BlzSetUnitWeaponBooleanField(unit,unitweaponbooleanfield,integer,boolean) boolean",
		"native BlzSetUnitWeaponIntegerField(unit,unitweaponintegerfield,integer,integer) boolean",
		"native BlzSetUnitWeaponRealField(unit,unitweaponrealfield,integer,real) boolean",
		"native BlzSetUnitWeaponStringField(unit,unitweaponstringfield,integer,string) boolean",
		"native BlzShowSkyBox(boolean) nothing",
		"native BlzShowTerrain(boolean) nothing",
		"native BlzShowUnitTeamGlow(unit,boolean) nothing",
		"native BlzSpecialEffectAddSubAnimation(effect,subanimtype) nothing",
		"native BlzSpecialEffectClearSubAnimations(effect) nothing",
		"native BlzSpecialEffectRemoveSubAnimation(effect,subanimtype) nothing",
		"native BlzStartRecording(integer) nothing",
		"native BlzStartUnitAbilityCooldown(unit,integer,real) nothing",
		"native BlzTextAreaFrameSetAutoScroll(framehandle,boolean) nothing",
		"native BlzTriggerInterrupt(trigger) nothing",
		"native BlzTriggerIsRunning(trigger) boolean",
		"native BlzTriggerRegisterFrameEvent(trigger,framehandle,frameeventtype) event",
		"native BlzTriggerRegisterPlayerKeyEvent(trigger,player,oskeytype,integer,boolean) event",
		"native BlzTriggerRegisterPlayerSyncEvent(trigger,player,string,boolean) event",
		"native BlzUnitCanEquipItemOfEquipmentType(unit,equipmentType) boolean",
		"native BlzUnitCancelTimedLife(unit) nothing",
		"native BlzUnitClearOrders(unit,boolean) nothing",
		"native BlzUnitDisableAbility(unit,integer,boolean,boolean) nothing",
		"native BlzUnitEnableAuras(unit,boolean,boolean) nothing",
		"native BlzUnitEquipItem(unit,item) boolean",
		"native BlzUnitExtendedInventorySize(unit) integer",
		"native BlzUnitForceStopOrder(unit,boolean) nothing",
		"native BlzUnitHasAnyItemEquipped(unit) boolean",
		"native BlzUnitHasItemBagged(unit,item) boolean",
		"native BlzUnitHasItemEquipmentOfType(unit,equipmentType) boolean",
		"native BlzUnitHasItemEquipped(unit,item) boolean",
		"native BlzUnitHasLoadoutSlotEmpty(unit,loadoutslot) boolean",
		"native BlzUnitHeal(unit,unit,real,boolean,boolean) real",
		"native BlzUnitHideAbility(unit,integer,boolean) nothing",
		"native BlzUnitInterruptAttack(unit) nothing",
		"native BlzUnitIsAlive(unit) boolean",
		"native BlzUnitItemInBagSlot(unit,integer) item",
		"native BlzUnitItemInEquipmentSlot(unit,loadoutslot) item",
		"native BlzUnitUnequipItem(unit,item) nothing",
		"native BlzUnitUnequipItemFromSlot(unit,loadoutslot) item",
		"native BlzUnlockHUDScale() nothing",
		"native CameraSetDepthOfFieldScale(real) nothing",
		"native CameraSetFocalDistance(real) nothing",
		"native ChooseRandomItemExWithFilter(itemtype,integer,equipmentType,itemTag) integer",
		"native ChooseRandomItemExWithFilterAndIncludes(itemtype,integer,equipmentType,itemTag,boolean,boolean) integer",
		"native ConvertAbilityBooleanField(integer) abilitybooleanfield",
		"native ConvertAbilityBooleanLevelArrayField(integer) abilitybooleanlevelarrayfield",
		"native ConvertAbilityBooleanLevelField(integer) abilitybooleanlevelfield",
		"native ConvertAbilityIntegerField(integer) abilityintegerfield",
		"native ConvertAbilityIntegerLevelArrayField(integer) abilityintegerlevelarrayfield",
		"native ConvertAbilityIntegerLevelField(integer) abilityintegerlevelfield",
		"native ConvertAbilityRealField(integer) abilityrealfield",
		"native ConvertAbilityRealLevelArrayField(integer) abilityreallevelarrayfield",
		"native ConvertAbilityRealLevelField(integer) abilityreallevelfield",
		"native ConvertAbilityStringField(integer) abilitystringfield",
		"native ConvertAbilityStringLevelArrayField(integer) abilitystringlevelarrayfield",
		"native ConvertAbilityStringLevelField(integer) abilitystringlevelfield",
		"native ConvertAnimType(integer) animtype",
		"native ConvertArmorType(integer) armortype",
		"native ConvertDefenseType(integer) defensetype",
		"native ConvertEquipmentType(integer) equipmentType",
		"native ConvertFogStyle(integer) fogstyle",
		"native ConvertFrameEventType(integer) frameeventtype",
		"native ConvertFramePointType(integer) framepointtype",
		"native ConvertHeroAttribute(integer) heroattribute",
		"native ConvertItemBooleanField(integer) itembooleanfield",
		"native ConvertItemIntegerField(integer) itemintegerfield",
		"native ConvertItemRealField(integer) itemrealfield",
		"native ConvertItemStringField(integer) itemstringfield",
		"native ConvertItemTag(integer) itemTag",
		"native ConvertLoadoutSlot(integer) loadoutslot",
		"native ConvertMouseButtonType(integer) mousebuttontype",
		"native ConvertMoveType(integer) movetype",
		"native ConvertOriginFrameType(integer) originframetype",
		"native ConvertOsKeyType(integer) oskeytype",
		"native ConvertPathingFlag(integer) pathingflag",
		"native ConvertRegenType(integer) regentype",
		"native ConvertSubAnimType(integer) subanimtype",
		"native ConvertTargetFlag(integer) targetflag",
		"native ConvertTextAlignType(integer) textaligntype",
		"native ConvertUnitBooleanField(integer) unitbooleanfield",
		"native ConvertUnitCategory(integer) unitcategory",
		"native ConvertUnitIntegerField(integer) unitintegerfield",
		"native ConvertUnitRealField(integer) unitrealfield",
		"native ConvertUnitStringField(integer) unitstringfield",
		"native ConvertUnitWeaponBooleanField(integer) unitweaponbooleanfield",
		"native ConvertUnitWeaponIntegerField(integer) unitweaponintegerfield",
		"native ConvertUnitWeaponRealField(integer) unitweaponrealfield",
		"native ConvertUnitWeaponStringField(integer) unitweaponstringfield",
		"native CreateCommandButtonEffect(integer,string) commandbuttoneffect",
		"native CreateLearnCommandButtonEffect(integer) commandbuttoneffect",
		"native CreateMinimapIcon(real,real,integer,integer,integer,string,fogstate) minimapicon",
		"native CreateMinimapIconAtLoc(location,integer,integer,integer,string,fogstate) minimapicon",
		"native CreateMinimapIconOnUnit(unit,integer,integer,integer,string,fogstate) minimapicon",
		"native CreateUpgradeCommandButtonEffect(integer) commandbuttoneffect",
		"native DestroyCommandButtonEffect(commandbuttoneffect) nothing",
		"native DestroyMinimapIcon(minimapicon) nothing",
		"native DisallowHeroGlowOnUnit(unit) nothing",
		"native EnableCameraBlocker(rect,boolean) nothing",
		"native GetBJMaxPlayerSlots() integer",
		"native GetBJMaxPlayers() integer",
		"native GetBJPlayerNeutralExtra() integer",
		"native GetBJPlayerNeutralVictim() integer",
		"native GetCameraFieldControlledByInput(camerafield) boolean",
		"native GetDialogueSpeakerNameKey(sound) string",
		"native GetDialogueTextKey(sound) string",
		"native GetEquippedItem() item",
		"native GetItemEquipmentType(item) equipmentType",
		"native GetItemTag(item) itemTag",
		"native GetPlayerHandicapDamage(player) real",
		"native GetPlayerHandicapReviveTime(player) real",
		"native GetPlayerNeutralAggressive() integer",
		"native GetPlayerNeutralPassive() integer",
		"native GetUnequippedItem() item",
		"native HeroGlowIsAllowedOnUnit(unit) boolean",
		"native IsItemEquipped(item) boolean",
		"native IsItemInBag(item) boolean",
		"native LoadFrameHandle(hashtable,integer,integer) framehandle",
		"native MathRound(real) integer",
		"native ParseTags(string) string",
		"native SaveFrameHandle(hashtable,integer,integer,framehandle) boolean",
		"native SaveGameCheckpoint(string,boolean) nothing",
		"native SetCameraFieldControlledByInput(camerafield,boolean) nothing",
		"native SetCinematicAudio(boolean) nothing",
		"native SetDestructableColor(destructable,playercolor) nothing",
		"native SetDestructableVertexColor(destructable,integer,integer,integer,integer) nothing",
		"native SetDialogueSpeakerNameKey(sound,string) boolean",
		"native SetDialogueTextKey(sound,string) boolean",
		"native SetDoodadColor(real,real,real,integer,boolean,playercolor) nothing",
		"native SetDoodadColorRect(rect,integer,playercolor) nothing",
		"native SetEnemyStartLocPrio(integer,integer,integer,startlocprio) nothing",
		"native SetEnemyStartLocPrioCount(integer,integer) nothing",
		"native SetHDWaterParams(integer,integer,integer,boolean,integer,integer,integer,integer,integer,integer,integer) nothing",
		"native SetHDWaterParamsEx(integer,integer,integer,boolean,integer,integer,integer,integer,integer,integer,integer,integer) nothing",
		"native SetItemColor(item,playercolor) nothing",
		"native SetMaxCheckpointSaves(integer) nothing",
		"native SetMinimapIconOrphanDestroy(minimapicon,boolean) nothing",
		"native SetMinimapIconVisible(minimapicon,boolean) nothing",
		"native SetPlayerHandicapDamage(player,real) nothing",
		"native SetPlayerHandicapReviveTime(player,real) nothing",
		"native SetPlayerRaceSkin(player,racepreference) nothing",
		"native SetPortraitLight(string) nothing",
		"native SetSoundFacialAnimationGroupLabel(sound,string) boolean",
		"native SetSoundFacialAnimationLabel(sound,string) boolean",
		"native SetSoundFacialAnimationSetFilepath(sound,string) boolean",
		"native SetTerrainFogExV(integer,real,real,real,real,real,real,real,real,real,real) nothing",
		"native SetThematicMusicVolume(integer) nothing",
		"native SkinManagerGetLocalPath(string) string",
		"native StartSoundEx(sound,boolean) nothing",
		"native TriggerRegisterCommandEvent(trigger,integer,string) event",
		"native TriggerRegisterUpgradeCommandEvent(trigger,integer) event",
		"native UnitCanEquipItemOfEquipmentType(unit,equipmentType) boolean",
		"native UnitEquipItem(unit,item) boolean",
		"native UnitExtendedInventorySize(unit) integer",
		"native UnitHasAnyItemEquiped(unit) boolean",
		"native UnitHasItemBagged(unit,item) boolean",
		"native UnitHasItemEquipmentOfType(unit,equipmentType) boolean",
		"native UnitHasItemEquipped(unit,item) boolean",
		"native UnitHasLoadoutSlotEmpty(unit,loadoutslot) boolean",
		"native UnitItemInBagSlot(unit,integer) item",
		"native UnitItemInEquipmentSlot(unit,loadoutslot) item",
		"native UnitUnequipItem(unit,item) nothing",
		"native UnitUnequipItemFromSlot(unit,loadoutslot) item"
	};

	private static final Pattern DECLARED = Pattern
			.compile("(?m)^[ \\t]*(?:constant[ \\t]+)?(native|type)[ \\t]+([A-Za-z_]\\w*)");

	private CommonSupplement() {
	}

	/** The names of every type and native the list declares. */
	public static Set<String> names() {
		final Set<String> names = new HashSet<>();
		for (final String entry : ENTRIES) {
			names.add(nameOf(entry));
		}
		return names;
	}

	/** As the other, for a map whose script is not in JASS or not known. */
	public static String missingFrom(final String commonJ) {
		return missingFrom(commonJ, "");
	}

	/**
	 * @param commonJ the text of the game data's common.j
	 * @param mapScript the JASS script of the map, or an empty string
	 * @return JASS source that declares the listed types, natives and constants the file does not, or an empty string
	 */
	public static String missingFrom(final String commonJ, final String mapScript) {
		final Set<String> declared = new HashSet<>();
		final Set<String> knownTypes = new HashSet<>(Arrays.asList("handle", "integer", "real", "boolean", "string",
				"code", "nothing"));
		final String declarations = withoutComments(commonJ);
		final Matcher matcher = DECLARED.matcher(declarations);
		while (matcher.find()) {
			declared.add(matcher.group(2).toLowerCase(Locale.US));
			if (matcher.group(1).equals("type")) {
				knownTypes.add(matcher.group(2).toLowerCase(Locale.US));
			}
		}
		final StringBuilder prefix = new StringBuilder();
		final StringBuilder source = new StringBuilder();
		final Set<String> added = new LinkedHashSet<>();
		for (final String entry : ENTRIES) {
			final String name = nameOf(entry);
			if (declared.contains(name.toLowerCase(Locale.US)) || !added.add(name)) {
				continue;
			}
			// Data older than the types a native names (agent before 1.23, mousebuttontype before 1.29) does not
			// declare them either; a type left unknown fails the whole script.
			for (final String type : typesOf(entry)) {
				if (knownTypes.add(type.toLowerCase(Locale.US))) {
					prefix.append("type ").append(type).append(" extends handle\n");
				}
			}
			if (entry.startsWith("type ")) {
				knownTypes.add(name.toLowerCase(Locale.US));
			}
			source.append(declaration(entry)).append('\n');
		}
		for (final String type : CommonConstants.types()) {
			if (knownTypes.add(type.toLowerCase(Locale.US))) {
				prefix.append("type ").append(type).append(" extends handle\n");
			}
		}
		return prefix.append(source)
				.append(CommonConstants.missingFrom(declarations + "\n" + source, mapScript)).toString();
	}

	/** Whether the file is of a version that declares the fields of the spells itself, so that no map's need is asked. */
	public static boolean hasSpellFields(final String commonJ) {
		return commonJ.contains("ABILITY_RLF_COOLDOWN");
	}

	/** Lua that gives a script the fields of single spells it names and the game data does not declare. */
	public static String spellFieldsInLua(final String mapScript) {
		final StringBuilder lua = new StringBuilder();
		for (final java.util.Map.Entry<String, String> field : CommonConstants.spellFields(mapScript).entrySet()) {
			final String value = field.getValue();
			final int open = value.indexOf('(');
			lua.append("if ").append(field.getKey()).append(" == nil then ").append(field.getKey()).append(" = ")
					.append(value, value.indexOf(' ') + 1, open).append("(FourCC").append(value, open, value.length())
					.append(") end\n");
		}
		return lua.toString();
	}

	/** The types an entry needs before it: the base of a type, the parameters and the return type of a native. */
	private static List<String> typesOf(final String entry) {
		final List<String> types = new ArrayList<>();
		if (entry.startsWith("type ")) {
			types.add(entry.split(" ")[2]);
			return types;
		}
		final int open = entry.indexOf('(');
		final int close = entry.lastIndexOf(')');
		if (close > open + 1) {
			types.addAll(Arrays.asList(entry.substring(open + 1, close).split(",")));
		}
		types.add(entry.substring(close + 2).trim());
		return types;
	}

	private static String nameOf(final String entry) {
		final int start = entry.indexOf(' ') + 1;
		int end = start;
		while ((end < entry.length()) && (Character.isLetterOrDigit(entry.charAt(end)) || (entry.charAt(end) == '_'))) {
			end++;
		}
		return entry.substring(start, end);
	}

	private static String declaration(final String entry) {
		if (entry.startsWith("type ")) {
			final String[] parts = entry.split(" ");
			return "type " + parts[1] + " extends " + parts[2];
		}
		final int open = entry.indexOf('(');
		final int close = entry.lastIndexOf(')');
		final String parameters = entry.substring(open + 1, close);
		final StringBuilder declaration = new StringBuilder(entry.substring(0, open)).append(" takes ");
		if (parameters.isEmpty()) {
			declaration.append("nothing");
		}
		else {
			final String[] types = parameters.split(",");
			for (int i = 0; i < types.length; i++) {
				declaration.append(i == 0 ? "" : ", ").append(types[i]).append(" p").append(i);
			}
		}
		return declaration.append(" returns ").append(entry.substring(close + 2).trim()).toString();
	}

	static String withoutComments(final String script) {
		final StringBuilder out = new StringBuilder(script.length());
		boolean comment = false;
		for (int i = 0; i < script.length(); i++) {
			final char c = script.charAt(i);
			if (c == '\n' || c == '\r') {
				comment = false;
			}
			else if (!comment && (c == '/') && (i + 1 < script.length()) && (script.charAt(i + 1) == '/')) {
				comment = true;
			}
			if (!comment) {
				out.append(c);
			}
		}
		return out.toString();
	}
}
