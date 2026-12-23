type agent extends handle
type event extends agent
type player extends agent
type widget extends agent
type unit extends widget
type destructable extends widget
type item extends widget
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
type eventid extends handle
type gamestate extends handle
type fgamestate extends gamestate
type playerunitevent extends eventid
type unitevent extends eventid
type playerevent extends eventid
type igamestate extends gamestate
type leaderboard extends agent
type multiboard extends agent
type multiboarditem extends agent
type quest extends agent
type questitem extends agent
type dialog extends agent
type button extends agent
type trackable extends agent
type unitpool extends handle
type itempool extends handle
type defeatcondition extends agent
type image extends handle
type ubersplat extends handle
type weathereffect extends handle
type terraindeformation extends handle
type gamecache extends agent
type ability extends agent

native Player takes integer number returns player
native ConvertPlayerUnitEvent takes integer i returns playerunitevent
native ConvertUnitEvent takes integer i returns unitevent
native ConvertUnitState takes integer i returns unitstate
native ConvertFogState takes integer i returns fogstate
native ConvertFGameState takes integer i returns fgamestate
native ConvertLimitOp takes integer i returns limitop
native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit
native RemoveUnit takes unit whichUnit returns nothing
native KillUnit takes unit whichUnit returns nothing
native SetUnitState takes unit whichUnit, unitstate whichUnitState, real newVal returns nothing
native ReviveHero takes unit whichHero, real x, real y, boolean doEyecandy returns boolean
native SetUnitPosition takes unit whichUnit, real newX, real newY returns nothing
native SetUnitFacingTimed takes unit whichUnit, real facingAngle, real duration returns nothing
native SetUnitFlyHeight takes unit whichUnit, real newHeight, real rate returns nothing
native SetUnitUserData takes unit whichUnit, integer data returns nothing
native SetUnitOwner takes unit whichUnit, player whichPlayer, boolean changeColor returns nothing
native UnitShareVision takes unit whichUnit, player whichPlayer, boolean share returns nothing
native UnitApplyTimedLife takes unit whichUnit, integer buffId, real duration returns nothing
native UnitAddAbility takes unit whichUnit, integer abilityId returns boolean
native UnitRemoveAbility takes unit whichUnit, integer abilityId returns boolean
native UnitDamageTarget takes unit whichUnit, widget target, real amount, boolean attack, boolean ranged, attacktype attackType, damagetype damageType, weapontype weaponType returns boolean
native ConvertAttackType takes integer i returns attacktype
native ConvertDamageType takes integer i returns damagetype
native ConvertWeaponType takes integer i returns weapontype
native IssueTargetOrder takes unit whichUnit, string order, widget targetWidget returns boolean
native IssuePointOrder takes unit whichUnit, string order, real x, real y returns boolean
native IssueImmediateOrder takes unit whichUnit, string order returns boolean
native IssueTrainOrderByIdBJ takes unit whichUnit, integer unitId returns boolean
native IssueImmediateOrderById takes unit whichUnit, integer order returns boolean
native GetTriggerUnit takes nothing returns unit
native GetEnumUnit takes nothing returns unit
native GetFilterUnit takes nothing returns unit
native GetHandleId takes handle h returns integer
native GetTriggeringTrigger takes nothing returns trigger
native GetExpiredTimer takes nothing returns timer
native CreateTrigger takes nothing returns trigger
native DestroyTrigger takes trigger whichTrigger returns nothing
native TriggerExecute takes trigger whichTrigger returns nothing
native TriggerSleepAction takes real timeout returns nothing
native TriggerAddAction takes trigger whichTrigger, code actionFunc returns triggeraction
native TriggerRemoveAction takes trigger whichTrigger, triggeraction whichAction returns nothing
native TriggerAddCondition takes trigger whichTrigger, boolexpr condition returns triggercondition
native TriggerRegisterPlayerUnitEvent takes trigger whichTrigger, player whichPlayer, playerunitevent whichPlayerUnitEvent, boolexpr filter returns event
native TriggerRegisterUnitEvent takes trigger whichTrigger, unit whichUnit, unitevent whichEvent returns event
native TriggerRegisterUnitStateEvent takes trigger whichTrigger, unit whichUnit, unitstate whichState, limitop opcode, real limitval returns event
native TriggerRegisterUnitInRange takes trigger whichTrigger, unit whichUnit, real range, boolexpr filter returns event
native TriggerRegisterEnterRegion takes trigger whichTrigger, region whichRegion, boolexpr filter returns event
native TriggerRegisterOnUnitTick takes trigger whichTrigger, unit whichUnit returns event
native TriggerRegisterTimerEvent takes trigger whichTrigger, real timeout, boolean periodic returns event
native TriggerRegisterTimerExpireEvent takes trigger whichTrigger, timer t returns event
native TriggerRegisterDeathEvent takes trigger whichTrigger, widget whichWidget returns event
native TriggerRegisterGameStateEvent takes trigger whichTrigger, gamestate whichState, limitop opcode, real limitval returns event
native Condition takes code func returns conditionfunc
native Filter takes code func returns filterfunc
native And takes boolexpr operandA, boolexpr operandB returns boolexpr
native DestroyBoolExpr takes boolexpr e returns nothing
native CreateTimer takes nothing returns timer
native DestroyTimer takes timer whichTimer returns nothing
native PauseTimer takes timer whichTimer returns nothing
native TimerStart takes timer whichTimer, real timeout, boolean periodic, code handlerFunc returns nothing
native CreateGroup takes nothing returns group
native DestroyGroup takes group whichGroup returns nothing
native GroupAddUnit takes group whichGroup, unit whichUnit returns nothing
native GroupClear takes group whichGroup returns nothing
native ForGroup takes group whichGroup, code callback returns nothing
native GroupEnumUnitsInRange takes group whichGroup, real x, real y, real radius, boolexpr filter returns nothing
native CreateForce takes nothing returns force
native ForceAddPlayer takes force whichForce, player whichPlayer returns nothing
native DestroyForce takes force whichForce returns nothing
native Location takes real x, real y returns location
native RemoveLocation takes location whichLocation returns nothing
native Rect takes real minx, real miny, real maxx, real maxy returns rect
native RemoveRect takes rect whichRect returns nothing
native CreateRegion takes nothing returns region
native RegionAddRect takes region whichRegion, rect r returns nothing
native RemoveRegion takes region whichRegion returns nothing
native CreateItem takes integer itemid, real x, real y returns item
native RemoveItem takes item whichItem returns nothing
native SetWidgetLife takes widget whichWidget, real newLife returns nothing
native UnitAddItem takes unit whichUnit, item whichItem returns boolean
native UnitRemoveItem takes unit whichUnit, item whichItem returns nothing
native UnitUseItem takes unit whichUnit, item whichItem returns boolean
native CreateDestructable takes integer objectid, real x, real y, real face, real scale, integer variation returns destructable
native KillDestructable takes destructable d returns nothing
native RemoveDestructable takes destructable d returns nothing
native DestructableRestoreLife takes destructable d, real life, boolean birth returns nothing
native AddSpecialEffect takes string modelName, real x, real y returns effect
native AddSpecialEffectTarget takes string modelName, widget targetWidget, string attachPointName returns effect
native DestroyEffect takes effect whichEffect returns nothing
native AddLightning takes string codeName, boolean checkVisibility, real x1, real y1, real x2, real y2 returns lightning
native MoveLightning takes lightning whichBolt, boolean checkVisibility, real x1, real y1, real x2, real y2 returns boolean
native DestroyLightning takes lightning whichBolt returns boolean
native CreateSound takes string fileName, boolean looping, boolean is3D, boolean stopwhenoutofrange, integer fadeInRate, integer fadeOutRate, string eaxSetting returns sound
native SetSoundVolume takes sound soundHandle, integer volume returns nothing
native StartSound takes sound soundHandle returns nothing
native StopSound takes sound soundHandle, boolean killWhenDone, boolean fadeOut returns nothing
native KillSoundWhenDone takes sound soundHandle returns nothing
native CreateTextTag takes nothing returns texttag
native SetTextTagPermanent takes texttag t, boolean flag returns nothing
native SetTextTagLifespan takes texttag t, real lifespan returns nothing
native DestroyTextTag takes texttag t returns nothing
native InitHashtable takes nothing returns hashtable
native SaveUnitHandle takes hashtable table, integer parentKey, integer childKey, unit whichUnit returns boolean
native SaveInteger takes hashtable table, integer parentKey, integer childKey, integer value returns nothing
native LoadUnitHandle takes hashtable table, integer parentKey, integer childKey returns unit
native LoadInteger takes hashtable table, integer parentKey, integer childKey returns integer
native FlushChildHashtable takes hashtable table, integer parentKey returns nothing
native CreateFogModifierRect takes player forWhichPlayer, fogstate whichState, rect where, boolean useSharedVision, boolean afterUnits returns fogmodifier
native FogModifierStart takes fogmodifier whichFogModifier returns nothing
native DestroyFogModifier takes fogmodifier whichFogModifier returns nothing
native CreateTimerDialog takes timer t returns timerdialog
native DestroyTimerDialog takes timerdialog whichDialog returns nothing
native GetRandomReal takes real lowBound, real highBound returns real
native SetPlayerState takes player whichPlayer, playerstate whichPlayerState, integer value returns nothing
native ConvertPlayerState takes integer i returns playerstate
native ExecuteFunc takes string funcName returns nothing
native R2I takes real r returns integer
native I2S takes integer i returns string
native ConvertPlayerEvent takes integer i returns playerevent
native ConvertPlayerColor takes integer i returns playercolor
native CreateLeaderboard takes nothing returns leaderboard
native DestroyLeaderboard takes leaderboard lb returns nothing
native LeaderboardAddItem takes leaderboard lb, string label, integer value, player p returns nothing
native PlayerSetLeaderboard takes player toPlayer, leaderboard lb returns nothing
native LeaderboardDisplay takes leaderboard lb, boolean show returns nothing
native CreateMultiboard takes nothing returns multiboard
native DestroyMultiboard takes multiboard lb returns nothing
native MultiboardSetRowCount takes multiboard lb, integer count returns nothing
native MultiboardSetColumnCount takes multiboard lb, integer count returns nothing
native MultiboardDisplay takes multiboard lb, boolean show returns nothing
native MultiboardGetItem takes multiboard lb, integer row, integer column returns multiboarditem
native MultiboardSetItemValue takes multiboarditem mbi, string val returns nothing
native MultiboardReleaseItem takes multiboarditem mbi returns nothing
native CreateQuest takes nothing returns quest
native DestroyQuest takes quest whichQuest returns nothing
native QuestSetTitle takes quest whichQuest, string title returns nothing
native QuestCreateItem takes quest whichQuest returns questitem
native CreateDefeatCondition takes nothing returns defeatcondition
native DestroyDefeatCondition takes defeatcondition whichCondition returns nothing
native DialogCreate takes nothing returns dialog
native DialogDestroy takes dialog whichDialog returns nothing
native DialogAddButton takes dialog whichDialog, string buttonText, integer hotkey returns button
native DialogDisplay takes player whichPlayer, dialog whichDialog, boolean flag returns nothing
native TriggerRegisterDialogEvent takes trigger whichTrigger, dialog whichDialog returns event
native TriggerRegisterDialogButtonEvent takes trigger whichTrigger, button whichButton returns event
native TriggerRegisterPlayerEvent takes trigger whichTrigger, player whichPlayer, playerevent whichPlayerEvent returns event
native TriggerRegisterPlayerStateEvent takes trigger whichTrigger, player whichPlayer, playerstate whichState, limitop opcode, real limitval returns event
native TriggerRegisterVariableEvent takes trigger whichTrigger, string varName, limitop opcode, real limitval returns event
native TriggerRegisterFilterUnitEvent takes trigger whichTrigger, unit whichUnit, unitevent whichEvent, boolexpr filter returns event
native CreateUnitPool takes nothing returns unitpool
native DestroyUnitPool takes unitpool whichPool returns nothing
native UnitPoolAddUnitType takes unitpool whichPool, integer unitId, real weight returns nothing
native PlaceRandomUnit takes unitpool whichPool, player forWhichPlayer, real x, real y, real facing returns unit
native CreateItemPool takes nothing returns itempool
native DestroyItemPool takes itempool whichItemPool returns nothing
native ItemPoolAddItemType takes itempool whichItemPool, integer itemId, real weight returns nothing
native PlaceRandomItem takes itempool whichItemPool, real x, real y returns item
native CreateImage takes string file, real sizeX, real sizeY, real sizeZ, real posX, real posY, real posZ, real originX, real originY, real originZ, integer imageType returns image
native DestroyImage takes image whichImage returns nothing
native CreateUbersplat takes real x, real y, string name, integer red, integer green, integer blue, integer alpha, boolean forcePaused, boolean noBirthTime returns ubersplat
native DestroyUbersplat takes ubersplat whichSplat returns nothing
native CreateCorpse takes player whichPlayer, integer unitid, real x, real y, real face returns unit
native SetUnitAnimation takes unit whichUnit, string whichAnimation returns nothing
native QueueUnitAnimation takes unit whichUnit, string whichAnimation returns nothing
native ShowUnit takes unit whichUnit, boolean show returns nothing
native PauseUnit takes unit whichUnit, boolean flag returns nothing
native SetUnitInvulnerable takes unit whichUnit, boolean flag returns nothing
native SetUnitVertexColor takes unit whichUnit, integer red, integer green, integer blue, integer alpha returns nothing
native SetUnitScale takes unit whichUnit, real scaleX, real scaleY, real scaleZ returns nothing
native SetUnitMoveSpeed takes unit whichUnit, real newSpeed returns nothing
native SelectUnit takes unit whichUnit, boolean flag returns nothing
native IssueBuildOrderById takes unit whichPeon, integer unitId, real x, real y returns boolean
native IssueInstantPointOrder takes unit whichUnit, string order, real x, real y, widget instantTargetWidget returns boolean
native ForForce takes force whichForce, code callback returns nothing
native TriggerRegisterDestDeathInRegionEvent takes trigger whichTrigger returns nothing
native SetPlayerTechResearched takes player whichPlayer, integer techid, integer setToLevel returns nothing
native CreateBlightedGoldmine takes player id, real x, real y, real face returns unit
native SetBlight takes player whichPlayer, real x, real y, real radius, boolean addBlight returns nothing
native SetTerrainPathable takes real x, real y, pathingtype t, boolean flag returns nothing
native ConvertPathingType takes integer i returns pathingtype
native DisplayTextToPlayer takes player toPlayer, real x, real y, string message returns nothing
native ClearTextMessages takes nothing returns nothing
native UnitDamagePoint takes unit whichUnit, real delay, real radius, real x, real y, real amount, boolean attack, boolean ranged, attacktype attackType, damagetype damageType, weapontype weaponType returns boolean
native GroupEnumUnitsOfPlayer takes group whichGroup, player whichPlayer, boolexpr filter returns nothing
native TriggerEvaluate takes trigger whichTrigger returns boolean
native TimerGetRemaining takes timer whichTimer returns real

globals
    group carelessGroup = null
    group standing = null
    trigger always = null
    trigger spells = null
    unit mage = null
    unit shaman = null
    unit worker = null
    unit forge = null
    unit victim = null
    real watched = 0.0
    integer said = 0
    integer built = 0
    integer cast = 0
    integer cycles = 0
    integer deaths = 0
    integer woken = 0
    integer entered = 0
    integer treesDown = 0
    integer dyingHandled = 0
    unit hero = null
    unit base = null
    hashtable memory = null
    group army = null
    unit array left
    unit array right
    destructable array trees
    integer wave = 0
    destructable felled = null
    destructable planted = null
    trigger waveTrigger = null
    region waveRegion = null
    rect waveRect = null
    trigger treeTrigger = null
    timerdialog dialog = null
    timer dialogTimer = null
    fogmodifier sight = null
    lightning bolt = null
    unit site = null
endglobals

function OnDeath takes nothing returns nothing
    set deaths = deaths + 1
    call TriggerSleepAction(0.5)
    set woken = woken + 1
endfunction

// The trigger of one unit alone, which it takes with it.
function OnOwnDeath takes nothing returns nothing
    local trigger mine = GetTriggeringTrigger()
    local unit dead = GetTriggerUnit()
    call FlushChildHashtable(memory, GetHandleId(dead))
    call DestroyTrigger(mine)
    set dyingHandled = dyingHandled + 1
    set mine = null
    set dead = null
endfunction

function OnEnter takes nothing returns boolean
    set entered = entered + 1
    return false
endfunction

function OnTreeDown takes nothing returns boolean
    set treesDown = treesDown + 1
    return false
endfunction

function IsAlive takes nothing returns boolean
    return GetFilterUnit() != null
endfunction

function Bruise takes nothing returns nothing
    call SetUnitUserData(GetEnumUnit(), cycles)
endfunction

function LateEnd takes nothing returns nothing
    local timer t = GetExpiredTimer()
    local unit u = LoadUnitHandle(memory, GetHandleId(t), 0)
    call UnitDamageTarget(hero, u, 5.0, true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))
    call FlushChildHashtable(memory, GetHandleId(t))
    call PauseTimer(t)
    call DestroyTimer(t)
    set t = null
    set u = null
endfunction

function Prepare takes unit u returns nothing
    local trigger own = CreateTrigger()
    local item left = CreateItem('xi01', 3500.0, 1300.0)
    local destructable grown = CreateDestructable('xt01', 3400.0, 1400.0, 0.0, 1.0, 0)
    call TriggerRegisterDeathEvent(always, left)
    call TriggerRegisterDeathEvent(always, grown)
    call RemoveItem(left)
    call RemoveDestructable(grown)
    local timer t = CreateTimer()
    call TriggerRegisterUnitEvent(own, u, ConvertUnitEvent(53))
    call TriggerRegisterUnitEvent(own, u, ConvertUnitEvent(52))
    call TriggerRegisterUnitStateEvent(own, u, ConvertUnitState(0), ConvertLimitOp(1), 10.0)
    call TriggerAddAction(own, function OnOwnDeath)
    call SaveInteger(memory, GetHandleId(u), 1, cycles)
    call SaveUnitHandle(memory, GetHandleId(t), 0, u)
    call TimerStart(t, 1.0, false, function LateEnd)
    call GroupAddUnit(army, u)
    set own = null
    set t = null
endfunction

function EndWave takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i >= 4
        call KillUnit(left[i])
        call RemoveUnit(right[i])
        set left[i] = null
        set right[i] = null
        set i = i + 1
    endloop
    call GroupClear(army)
    if waveTrigger != null then
        call DestroyTrigger(waveTrigger)
        call RemoveRegion(waveRegion)
        call RemoveRect(waveRect)
        call DestroyFogModifier(sight)
        call DestroyTimerDialog(dialog)
        call DestroyTimer(dialogTimer)
        call DestroyLightning(bolt)
        call RemoveUnit(site)
    endif
endfunction

function Things takes nothing returns nothing
    local real x = GetRandomReal(500.0, 3500.0)
    local item ring = CreateItem('xi01', x, 700.0)
    local item potion = CreateItem('xi02', 1500.0, 1500.0)
    local item lost = CreateItem('xi01', x, 900.0)
    local effect e = AddSpecialEffect("own.mdl", x, 700.0)
    local sound s = CreateSound("own.wav", false, false, false, 10, 10, "")
    local texttag tag = CreateTextTag()
    local texttag longTag = CreateTextTag()
    local location spot = Location(x, x)
    local group near = CreateGroup()
    local force f = CreateForce()
    local boolexpr alive = Filter(function IsAlive)
    local boolexpr both = And(alive, alive)
    local trigger brief = CreateTrigger()
    local triggeraction a = TriggerAddAction(brief, function Bruise)
    call UnitAddItem(hero, ring)
    call UnitAddItem(hero, potion)
    call UnitUseItem(hero, potion)
    call UnitUseItem(hero, potion)
    call UnitRemoveItem(hero, ring)
    call RemoveItem(ring)
    call RemoveItem(potion)
    call SetWidgetLife(lost, 0.0)
    call RemoveItem(lost)
    call DestroyEffect(e)
    set e = AddSpecialEffectTarget("own.mdl", hero, "origin")
    call DestroyEffect(e)
    call SetSoundVolume(s, 100)
    call StartSound(s)
    call KillSoundWhenDone(s)
    call SetTextTagPermanent(tag, false)
    call SetTextTagLifespan(tag, 1.0)
    call DestroyTextTag(longTag)
    call RemoveLocation(spot)
    call GroupEnumUnitsInRange(near, 2000.0, 2000.0, 1200.0, alive)
    call ForGroup(near, function Bruise)
    call DestroyGroup(near)
    call ForceAddPlayer(f, Player(0))
    call DestroyForce(f)
    call DestroyBoolExpr(both)
    call DestroyBoolExpr(alive)
    call TriggerRegisterPlayerUnitEvent(brief, Player(0), ConvertPlayerUnitEvent(20), null)
    call TriggerRegisterTimerEvent(brief, 0.3, true)
    call TriggerRegisterGameStateEvent(brief, ConvertFGameState(2), ConvertLimitOp(4), 12.0)
    call TriggerRegisterDeathEvent(brief, hero)
    call TriggerExecute(brief)
    call TriggerRemoveAction(brief, a)
    call DestroyTrigger(brief)
    // Dropped without being destroyed: only the script's variable held it.
    set near = CreateGroup()
    set near = null
    set ring = null
    set potion = null
    set lost = null
    set e = null
    set s = null
    set tag = null
    set longTag = null
    set spot = null
    set f = null
    set alive = null
    set both = null
    set brief = null
    set a = null
endfunction

function Trees takes nothing returns nothing
    local integer slot = cycles - (cycles / 8) * 8
    local integer older = cycles + 4 - ((cycles + 4) / 8) * 8
    if trees[slot] != null then
        call RemoveDestructable(trees[slot])
    endif
    set trees[slot] = CreateDestructable('xt01', 3200.0 + slot * 64.0, 3200.0, 270.0, 1.0, 0)
    if trees[older] != null then
        call KillDestructable(trees[older])
        if slot - (slot / 2) * 2 == 0 then
            call DestructableRestoreLife(trees[older], 50.0, true)
        endif
    endif
    if treeTrigger != null then
        call DestroyTrigger(treeTrigger)
    endif
    set treeTrigger = CreateTrigger()
    call TriggerRegisterDeathEvent(treeTrigger, trees[slot])
    call TriggerAddCondition(treeTrigger, Condition(function OnTreeDown))
    if slot - (slot / 3) * 3 == 0 then
        call KillDestructable(trees[slot])
    endif
endfunction

function Wave takes nothing returns nothing
    local integer i = 0
    local real y
    call EndWave()
    set waveTrigger = CreateTrigger()
    set waveRegion = CreateRegion()
    set waveRect = Rect(1800.0, 1800.0, 2400.0, 2400.0)
    call RegionAddRect(waveRegion, waveRect)
    call TriggerRegisterEnterRegion(waveTrigger, waveRegion, null)
    call TriggerAddCondition(waveTrigger, Condition(function OnEnter))
    set sight = CreateFogModifierRect(Player(0), ConvertFogState(4), waveRect, true, false)
    call FogModifierStart(sight)
    set dialogTimer = CreateTimer()
    call TimerStart(dialogTimer, 30.0, false, null)
    set dialog = CreateTimerDialog(dialogTimer)
    set bolt = AddLightning("CLPB", true, 100.0, 100.0, 500.0, 500.0)
    call MoveLightning(bolt, true, 100.0, 100.0, 600.0, 600.0)
    loop
        exitwhen i >= 4
        set y = 1900.0 + i * 100.0
        set left[i] = CreateUnit(Player(0), 'x001' + 3 * (i - (i / 2) * 2), 1700.0, y, 0.0)
        set right[i] = CreateUnit(Player(1), 'x001' + 3 * (i - (i / 2) * 2), 2500.0, y, 180.0)
        call Prepare(left[i])
        call Prepare(right[i])
        call IssuePointOrder(left[i], "attack", 2500.0, y)
        call IssuePointOrder(right[i], "attack", 1700.0, y)
        set i = i + 1
    endloop
    call TriggerRegisterUnitInRange(waveTrigger, left[0], 300.0, null)
    call UnitShareVision(right[0], Player(0), true)
    call SetUnitFlyHeight(left[1], 100.0, 20.0)
    call SetUnitFacingTimed(left[2], 90.0, 2.0)
    call UnitAddAbility(left[3], 'ANms')
    call UnitApplyTimedLife(right[3], 'BTLF', 6.0)
    call SetUnitOwner(right[2], Player(2), true)
    call IssueImmediateOrderById(base, 'x001')
    set site = CreateUnit(Player(0), 'x0b2', 600.0, 2600.0, 270.0)
endfunction

function Magic takes nothing returns nothing
    call SetUnitState(hero, ConvertUnitState(2), 200.0)
    if not IssueImmediateOrder(hero, "waterelemental") then
        call IssueImmediateOrder(hero, "divineshield")
    endif
endfunction

function Fall takes nothing returns nothing
    call KillUnit(hero)
    call TriggerSleepAction(3.0)
    call ReviveHero(hero, 1500.0, 1024.0, false)
endfunction

function OnSpell takes nothing returns nothing
    set cast = cast + 1
endfunction

function OnBuilt takes nothing returns nothing
    set built = built + 1
endfunction

function OnAlways takes nothing returns boolean
    set said = said + 1
    return false
endfunction

// Spells of units that live long at targets that do not.
function Spells takes nothing returns nothing
    if victim != null then
        call RemoveUnit(victim)
    endif
    set victim = CreateUnit(Player(1), 'x006', 2700.0, 900.0, 180.0)
    call SetUnitState(mage, ConvertUnitState(2), 400.0)
    call SetUnitState(shaman, ConvertUnitState(2), 400.0)
    call IssueTargetOrder(shaman, "bloodlust", mage)
endfunction

function SpellsGo takes nothing returns nothing
    if cycles - (cycles / 2) * 2 == 0 then
        call IssueTargetOrder(mage, "thunderbolt", victim)
        call IssueTargetOrder(shaman, "slow", victim)
    else
        call IssuePointOrder(mage, "blizzard", 2700.0, 900.0)
        call IssueTargetOrder(shaman, "bloodlust", mage)
    endif
endfunction

// What an interface of a long game is made of.
function Boards takes nothing returns nothing
    local leaderboard lb = CreateLeaderboard()
    local multiboard mb = CreateMultiboard()
    local multiboarditem mbi
    local quest q = CreateQuest()
    local questitem qi = QuestCreateItem(q)
    local defeatcondition dc = CreateDefeatCondition()
    local dialog d = DialogCreate()
    local button b = DialogAddButton(d, "Yes", 0)
    local trigger t = CreateTrigger()
    local boolexpr yes = Condition(function OnAlways)
    call PlayerSetLeaderboard(Player(0), lb)
    call LeaderboardAddItem(lb, "one", cycles, Player(0))
    call LeaderboardDisplay(lb, true)
    call MultiboardSetRowCount(mb, 3)
    call MultiboardSetColumnCount(mb, 3)
    call MultiboardDisplay(mb, true)
    set mbi = MultiboardGetItem(mb, 0, 0)
    call MultiboardSetItemValue(mbi, "x")
    call MultiboardReleaseItem(mbi)
    call QuestSetTitle(q, "Quest " + I2S(cycles))
    call TriggerRegisterDialogEvent(t, d)
    call TriggerRegisterDialogButtonEvent(t, b)
    call TriggerRegisterPlayerEvent(t, Player(0), ConvertPlayerEvent(17))
    call TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(1), ConvertLimitOp(4), 100.0)
    call TriggerRegisterVariableEvent(t, "watched", ConvertLimitOp(4), 0.5)
    call TriggerRegisterUnitInRange(t, hero, 200.0, yes)
    call TriggerRegisterFilterUnitEvent(t, hero, ConvertUnitEvent(56), yes)
    call TriggerAddCondition(t, yes)
    set watched = 1.0
    set watched = 0.0
    call DialogDisplay(Player(0), d, true)
    call DialogDisplay(Player(0), d, false)
    call DisplayTextToPlayer(Player(0), 0.0, 0.0, "Cycle " + I2S(cycles))
    call DestroyLeaderboard(lb)
    call DestroyMultiboard(mb)
    call DestroyQuest(q)
    call DestroyDefeatCondition(dc)
    call DialogDestroy(d)
    call DestroyTrigger(t)
    set lb = null
    set mb = null
    set mbi = null
    set q = null
    set qi = null
    set dc = null
    set d = null
    set b = null
    set t = null
    set yes = null
endfunction

function Pools takes nothing returns nothing
    local unitpool up = CreateUnitPool()
    local itempool ip = CreateItemPool()
    local image i = CreateImage("own.blp", 64.0, 64.0, 0.0, 900.0, 900.0, 0.0, 0.0, 0.0, 0.0, 1)
    local ubersplat u = CreateUbersplat(900.0, 900.0, "THND", 255, 255, 255, 255, false, false)
    local unit made
    local item found
    call UnitPoolAddUnitType(up, 'x005', 1.0)
    call ItemPoolAddItemType(ip, 'xi01', 1.0)
    set made = PlaceRandomUnit(up, Player(12), 3600.0, 600.0, 0.0)
    set found = PlaceRandomItem(ip, 3600.0, 700.0)
    call ShowUnit(made, false)
    call ShowUnit(made, true)
    call PauseUnit(made, true)
    call SetUnitInvulnerable(made, true)
    call SetUnitInvulnerable(made, false)
    call SetUnitVertexColor(made, 100, 100, 100, 255)
    call SetUnitMoveSpeed(made, 300.0)
    call SetUnitAnimation(made, "stand")
    call SetUnitPosition(made, 3500.0, 600.0)
    call KillUnit(made)
    call RemoveItem(found)
    call DestroyUnitPool(up)
    call DestroyItemPool(ip)
    call DestroyImage(i)
    call DestroyUbersplat(u)
    set up = null
    set ip = null
    set i = null
    set u = null
    set made = null
    set found = null
endfunction

// A script that never sets its variables to null and leaves its triggers and groups as they are.
function Careless takes nothing returns nothing
    local unit u = CreateUnit(Player(0), 'x005', 3600.0, 1200.0, 0.0)
    local effect e = AddSpecialEffectTarget("own.mdl", u, "origin")
    local location l = Location(1.0, 1.0)
    local group g = CreateGroup()
    local timer t = CreateTimer()
    local trigger own = CreateTrigger()
    call TriggerRegisterUnitEvent(always, u, ConvertUnitEvent(52))
    call TriggerRegisterUnitInRange(always, u, 200.0, null)
    call TriggerRegisterOnUnitTick(always, u)
    call SetUnitFlyHeight(u, 100.0, 0.005)
    call SetUnitFacingTimed(u, 170.0, 30000.0)
    call GroupAddUnit(standing, u)
    call GroupAddUnit(g, u)
    call TriggerRegisterUnitEvent(own, u, ConvertUnitEvent(53))
    call DestroyTrigger(own)
    call TimerStart(t, 0.5, false, null)
    call DestroyTimer(t)
    call DestroyEffect(e)
    call RemoveLocation(l)
    call DestroyGroup(g)
    call UnitDamageTarget(hero, u, 5.0, true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))
    if cycles - (cycles / 2) * 2 == 0 then
        call RemoveUnit(u)
    else
        call KillUnit(u)
    endif
endfunction

// Workers build, the forge trains, and what they made is taken away again.
function Work takes nothing returns nothing
    call SetPlayerState(Player(0), ConvertPlayerState(1), 5000)
    call SetPlayerState(Player(0), ConvertPlayerState(2), 5000)
    if worker != null then
        call RemoveUnit(worker)
    endif
    if forge != null then
        call KillUnit(forge)
    endif
    set worker = CreateUnit(Player(0), 'x002', 700.0, 1700.0, 0.0)
    set forge = CreateUnit(Player(0), 'x0b1', 700.0, 3300.0, 270.0)
    call IssueBuildOrderById(worker, 'x0b2', 900.0, 1900.0)
    call IssueImmediateOrderById(forge, 'x001')
    call IssueImmediateOrderById(forge, 'x004')
    call IssueImmediateOrderById(forge, 'Rx01')
endfunction

function SweepOne takes nothing returns nothing
    if GetEnumUnit() != hero and GetEnumUnit() != base and GetEnumUnit() != mage and GetEnumUnit() != shaman and GetEnumUnit() != worker and GetEnumUnit() != forge then
        call KillUnit(GetEnumUnit())
    endif
endfunction

function Sweep takes nothing returns nothing
    local group g = CreateGroup()
    call GroupEnumUnitsOfPlayer(g, Player(0), null)
    call ForGroup(g, function SweepOne)
    call DestroyGroup(g)
    set g = null
endfunction

function Cycle takes nothing returns nothing
    set cycles = cycles + 1
    call Things()
    call Trees()
    call SpellsGo()
    call Boards()
    call Pools()
    call Careless()
    if cycles - (cycles / 5) * 5 == 1 then
        call Spells()
    endif
    if cycles - (cycles / 45) * 45 == 1 then
        call Sweep()
        call Work()
    endif
    if cycles - (cycles / 6) * 6 == 0 then
        call Wave()
    endif
    if cycles - (cycles / 10) * 10 == 5 then
        call Magic()
    endif
    if cycles - (cycles / 30) * 30 == 0 then
        call SetPlayerState(Player(0), ConvertPlayerState(1), 5000)
        call ExecuteFunc("Fall")
    endif
endfunction

function main takes nothing returns nothing
    local trigger death = CreateTrigger()
    local trigger cycle = CreateTrigger()
    local integer i = 0
    set memory = InitHashtable()
    set army = CreateGroup()
    set hero = CreateUnit(Player(0), 'Xh01', 1500.0, 1024.0, 90.0)
    set base = CreateUnit(Player(0), 'x0b1', 1024.0, 1024.0, 270.0)
    loop
        exitwhen i >= 3
        call TriggerRegisterPlayerUnitEvent(death, Player(i), ConvertPlayerUnitEvent(20), null)
        set i = i + 1
    endloop
    call TriggerAddAction(death, function OnDeath)
    set standing = CreateGroup()
    set always = CreateTrigger()
    call TriggerAddCondition(always, Condition(function OnAlways))
    set spells = CreateTrigger()
    call TriggerRegisterPlayerUnitEvent(spells, Player(0), ConvertPlayerUnitEvent(274), null)
    call TriggerAddAction(spells, function OnSpell)
    set death = CreateTrigger()
    call TriggerRegisterPlayerUnitEvent(death, Player(0), ConvertPlayerUnitEvent(28), null)
    call TriggerRegisterPlayerUnitEvent(death, Player(0), ConvertPlayerUnitEvent(34), null)
    call TriggerAddAction(death, function OnBuilt)
    set mage = CreateUnit(Player(0), 'x006', 2100.0, 900.0, 0.0)
    set shaman = CreateUnit(Player(0), 'x003', 2100.0, 1000.0, 0.0)
    call TriggerRegisterTimerEvent(cycle, 2.0, true)
    call TriggerAddAction(cycle, function Cycle)
endfunction
