// A made-up map that shows again and again what the scripts of long games show, and takes all of it away again.
type agent extends handle
type event extends agent
type player extends agent
type widget extends agent
type unit extends widget
type destructable extends widget
type item extends widget
type ability extends agent
type force extends agent
type group extends agent
type trigger extends agent
type triggercondition extends agent
type triggeraction extends handle
type timer extends agent
type location extends agent
type region extends agent
type rect extends agent
type boolexpr extends agent
type sound extends agent
type conditionfunc extends boolexpr
type filterfunc extends boolexpr
type playerunitevent extends handle
type playercolor extends handle
type effect extends agent
type effecttype extends handle
type weathereffect extends handle
type terraindeformation extends handle
type lightning extends handle
type image extends handle
type ubersplat extends handle
type texttag extends handle
type minimapicon extends handle
type fogstate extends handle
type fogmodifier extends agent
type attacktype extends handle
type damagetype extends handle
type weapontype extends handle
type camerasetup extends handle

native Player takes integer number returns player
native Rect takes real minx, real miny, real maxx, real maxy returns rect
native CreateTimer takes nothing returns timer
native TimerStart takes timer whichTimer, real timeout, boolean periodic, code handlerFunc returns nothing
native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit
native RemoveUnit takes unit whichUnit returns nothing
native KillUnit takes unit whichUnit returns nothing
native ShowUnit takes unit whichUnit, boolean show returns nothing
native SetUnitX takes unit whichUnit, real newX returns nothing
native SetUnitAnimation takes unit whichUnit, string whichAnimation returns nothing
native SetUnitVertexColor takes unit whichUnit, integer red, integer green, integer blue, integer alpha returns nothing
native SetUnitScale takes unit whichUnit, real scaleX, real scaleY, real scaleZ returns nothing
native SetUnitColor takes unit whichUnit, playercolor whichColor returns nothing
native ConvertPlayerColor takes integer i returns playercolor
native SetUnitLookAt takes unit whichUnit, string whichBone, unit lookAtTarget, real offsetX, real offsetY, real offsetZ returns nothing
native SetUnitOwner takes unit whichUnit, player whichPlayer, boolean changeColor returns nothing
native AddUnitAnimationProperties takes unit whichUnit, string animProperties, boolean add returns nothing
native IssueTargetOrder takes unit whichUnit, string order, widget targetWidget returns boolean
native IssuePointOrder takes unit whichUnit, string order, real x, real y returns boolean
native SetWidgetLife takes widget whichWidget, real newLife returns nothing
native CreateItem takes integer itemid, real x, real y returns item
native RemoveItem takes item whichItem returns nothing
native CreateDestructable takes integer objectid, real x, real y, real face, real scale, integer variation returns destructable
native RemoveDestructable takes destructable d returns nothing
native KillDestructable takes destructable d returns nothing
native DestructableRestoreLife takes destructable d, real life, boolean birth returns nothing
native SetDestructableAnimation takes destructable d, string whichAnimation returns nothing
native AddSpecialEffect takes string modelName, real x, real y returns effect
native AddSpecialEffectTarget takes string modelName, widget targetWidget, string attachPointName returns effect
native DestroyEffect takes effect whichEffect returns nothing
native AddWeatherEffect takes rect where, integer effectID returns weathereffect
native RemoveWeatherEffect takes weathereffect whichEffect returns nothing
native EnableWeatherEffect takes weathereffect whichEffect, boolean enable returns nothing
native TerrainDeformCrater takes real x, real y, real radius, real depth, integer duration, boolean permanent returns terraindeformation
native AddLightning takes string codeName, boolean checkVisibility, real x1, real y1, real x2, real y2 returns lightning
native DestroyLightning takes lightning whichBolt returns boolean
native MoveLightning takes lightning whichBolt, boolean checkVisibility, real x1, real y1, real x2, real y2 returns boolean
native CreateImage takes string file, real sizeX, real sizeY, real sizeZ, real posX, real posY, real posZ, real originX, real originY, real originZ, integer imageType returns image
native DestroyImage takes image whichImage returns nothing
native ShowImage takes image whichImage, boolean flag returns nothing
native SetImageRenderAlways takes image whichImage, boolean flag returns nothing
native SetImagePosition takes image whichImage, real x, real y, real z returns nothing
native CreateUbersplat takes real x, real y, string name, integer red, integer green, integer blue, integer alpha, boolean forcePaused, boolean noBirthTime returns ubersplat
native DestroyUbersplat takes ubersplat whichSplat returns nothing
native SetUbersplatRenderAlways takes ubersplat whichSplat, boolean flag returns nothing
native FinishUbersplat takes ubersplat whichSplat returns nothing
native SetBlight takes player whichPlayer, real x, real y, real radius, boolean addBlight returns nothing
native CreateTextTag takes nothing returns texttag
native DestroyTextTag takes texttag t returns nothing
native SetTextTagText takes texttag t, string s, real height returns nothing
native SetTextTagPos takes texttag t, real x, real y, real heightOffset returns nothing
native SetTextTagPosUnit takes texttag t, unit whichUnit, real heightOffset returns nothing
native SetTextTagVisibility takes texttag t, boolean flag returns nothing
native SetTextTagPermanent takes texttag t, boolean flag returns nothing
native SetTextTagLifespan takes texttag t, real lifespan returns nothing
native SetTextTagFadepoint takes texttag t, real fadepoint returns nothing
native CreateSound takes string fileName, boolean looping, boolean is3D, boolean stopwhenoutofrange, integer fadeInRate, integer fadeOutRate, string eaxSetting returns sound
native SetSoundPosition takes sound soundHandle, real x, real y, real z returns nothing
native AttachSoundToUnit takes sound soundHandle, unit whichUnit returns nothing
native StartSound takes sound soundHandle returns nothing
native StopSound takes sound soundHandle, boolean killWhenDone, boolean fadeOut returns nothing
native KillSoundWhenDone takes sound soundHandle returns nothing
native SetSoundVolume takes sound soundHandle, integer volume returns nothing
native SetCameraTargetController takes unit whichUnit, real xoffset, real yoffset, boolean inheritOrientation returns nothing
native SetCameraPosition takes real x, real y returns nothing
native SetSkyModel takes string skyModelFile returns nothing
native CreateFogModifierRect takes player forWhichPlayer, fogstate whichState, rect where, boolean useSharedVision, boolean afterUnits returns fogmodifier
native ConvertFogState takes integer i returns fogstate
native FogModifierStart takes fogmodifier whichFogModifier returns nothing
native DestroyFogModifier takes fogmodifier whichFogModifier returns nothing
native CreateMinimapIcon takes real x, real y, integer red, integer green, integer blue, string pingPath, fogstate fogVisibility returns minimapicon
native DestroyMinimapIcon takes minimapicon pingId returns nothing

globals
    integer cycles = 0
    // What the last round made, taken away in this one.
    unit array units
    effect array effects
    item made
    destructable tree
    destructable stump
    weathereffect rain
    lightning bolt
    image mark
    ubersplat splat
    texttag words
    sound loop1
    fogmodifier fog
    minimapicon icon
    unit mage
    unit victim
    rect area
endglobals

function Clear takes nothing returns nothing
    if units[0] == null then
        return
    endif
    call RemoveUnit(units[0])
    call KillUnit(units[1])
    call ShowUnit(units[2], false)
    call RemoveUnit(units[2])
    call KillUnit(units[3])
    call KillUnit(units[4])
    call RemoveUnit(units[5])
    call DestroyEffect(effects[0])
    call DestroyEffect(effects[1])
    call DestroyEffect(effects[2])
    call DestroyEffect(effects[3])
    call RemoveItem(made)
    call RemoveDestructable(tree)
    call KillDestructable(stump)
    call RemoveDestructable(stump)
    call RemoveWeatherEffect(rain)
    call DestroyLightning(bolt)
    call DestroyImage(mark)
    call DestroyUbersplat(splat)
    call DestroyTextTag(words)
    call StopSound(loop1, true, false)
    call DestroyFogModifier(fog)
    call DestroyMinimapIcon(icon)
endfunction

function Show takes nothing returns nothing
    local real x = 1500.0 + (cycles - (cycles / 10) * 10) * 80.0
    local texttag t
    local sound s
    set units[0] = CreateUnit(Player(0), 'x001', x, 1800.0, 0.0)
    set units[1] = CreateUnit(Player(1), 'x005', x + 100.0, 1800.0, 180.0)
    set units[2] = CreateUnit(Player(0), 'x004', x, 2000.0, 0.0)
    set units[3] = CreateUnit(Player(1), 'x001', x + 400.0, 2000.0, 180.0)
    set units[4] = CreateUnit(Player(0), 'x0b1', 2600.0, 2600.0, 270.0)
    set units[5] = CreateUnit(Player(0), 'Xh01', x, 2300.0, 0.0)
    call IssueTargetOrder(units[0], "attack", units[1])
    call IssueTargetOrder(units[2], "attack", units[3])
    call IssuePointOrder(units[5], "move", 2500.0, 2300.0)
    call SetUnitAnimation(units[3], "attack")
    call SetUnitVertexColor(units[0], 100, 200, 50, 128)
    call SetUnitScale(units[2], 1.5, 1.5, 1.5)
    call SetUnitColor(units[2], ConvertPlayerColor(3))
    call SetUnitOwner(units[1], Player(0), true)
    call SetUnitLookAt(units[0], "Chest Ref", units[3], 0.0, 0.0, 60.0)
    call AddUnitAnimationProperties(units[5], "alternate", true)
    call SetCameraTargetController(units[5], 0.0, 0.0, false)
    set effects[0] = AddSpecialEffect("own\\flash.mdl", x, 2100.0)
    set effects[1] = AddSpecialEffectTarget("own\\glow.mdl", units[0], "overhead")
    set effects[2] = AddSpecialEffectTarget("own\\glow.mdl", units[5], "hand,left")
    set effects[3] = AddSpecialEffectTarget("own\\glow.mdl", units[5], "origin")
    call DestroyEffect(AddSpecialEffect("own\\burst.mdl", x, 1700.0))
    set made = CreateItem('xi01', x, 1600.0)
    set tree = CreateDestructable('xt01', x, 2700.0, 0.0, 1.0, 0)
    set stump = CreateDestructable('xt01', x + 400.0, 2700.0, 0.0, 1.0, 0)
    call KillDestructable(tree)
    call DestructableRestoreLife(tree, 50.0, true)
    call SetDestructableAnimation(stump, "stand")
    set rain = AddWeatherEffect(area, 'XRhr')
    call EnableWeatherEffect(rain, true)
    call TerrainDeformCrater(x, 1500.0, 200.0, 50.0, 300, false)
    set bolt = AddLightning("XLIG", false, x, 1800.0, x + 300.0, 2000.0)
    call MoveLightning(bolt, false, x, 1900.0, x + 300.0, 2000.0)
    set mark = CreateImage("own\\mark.blp", 100.0, 100.0, 0.0, x, 2400.0, 0.0, 0.0, 0.0, 0.0, 1)
    call SetImageRenderAlways(mark, true)
    call ShowImage(mark, true)
    call SetImagePosition(mark, x, 2450.0, 0.0)
    set splat = CreateUbersplat(x, 1300.0, "XSPL", 255, 255, 255, 255, false, false)
    call SetUbersplatRenderAlways(splat, true)
    call FinishUbersplat(CreateUbersplat(x, 1200.0, "XSPL", 255, 255, 255, 255, false, false))
    call SetBlight(Player(0), x, 1400.0, 200.0, (cycles - (cycles / 2) * 2) == 0)
    set words = CreateTextTag()
    call SetTextTagText(words, "stays", 0.023)
    call SetTextTagPosUnit(words, units[5], 20.0)
    call SetTextTagVisibility(words, true)
    set t = CreateTextTag()
    call SetTextTagText(t, "goes", 0.023)
    call SetTextTagPos(t, x, 1800.0, 20.0)
    call SetTextTagPermanent(t, false)
    call SetTextTagLifespan(t, 1.0)
    call SetTextTagFadepoint(t, 0.5)
    set s = CreateSound("own\\cry.wav", false, true, true, 10, 10, "")
    call SetSoundPosition(s, x, 1800.0, 0.0)
    call StartSound(s)
    call KillSoundWhenDone(s)
    set loop1 = CreateSound("own\\hum.wav", true, true, true, 10, 10, "")
    call AttachSoundToUnit(loop1, units[0])
    call StartSound(loop1)
    set fog = CreateFogModifierRect(Player(0), ConvertFogState(4), area, true, false)
    call FogModifierStart(fog)
    set icon = CreateMinimapIcon(x, 1800.0, 255, 255, 255, "own\\ping.mdl", ConvertFogState(4))
    call SetSkyModel("own\\sky.mdl")
    call SetWidgetLife(victim, 600.0)
    if (cycles - (cycles / 2) * 2) == 0 then
        call IssueTargetOrder(mage, "thunderbolt", victim)
    else
        call IssuePointOrder(mage, "blizzard", 2000.0, 3000.0)
    endif
endfunction

function Round takes nothing returns nothing
    call Clear()
    call Show()
    set cycles = cycles + 1
endfunction

function main takes nothing returns nothing
    set area = Rect(1000.0, 1000.0, 3000.0, 3000.0)
    set mage = CreateUnit(Player(0), 'x006', 1800.0, 3000.0, 0.0)
    set victim = CreateUnit(Player(1), 'x001', 2200.0, 3000.0, 180.0)
    call TimerStart(CreateTimer(), 4.0, true, function Round)
endfunction

function config takes nothing returns nothing
endfunction
