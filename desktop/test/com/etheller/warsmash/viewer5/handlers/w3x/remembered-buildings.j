// A made-up map: a scout sees the buildings of another player, leaves, and comes back at the end.
type agent extends handle
type player extends agent
type widget extends agent
type unit extends widget
type timer extends agent
type rect extends agent
type playercolor extends handle
type playerstate extends handle
type fogstate extends handle
type fogmodifier extends agent

native Player takes integer number returns player
native Rect takes real minx, real miny, real maxx, real maxy returns rect
native CreateTimer takes nothing returns timer
native TimerStart takes timer whichTimer, real timeout, boolean periodic, code handlerFunc returns nothing
native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit
native RemoveUnit takes unit whichUnit returns nothing
native KillUnit takes unit whichUnit returns nothing
native SetUnitPosition takes unit whichUnit, real newX, real newY returns nothing
native SetUnitInvulnerable takes unit whichUnit, boolean flag returns nothing
native SetUnitOwner takes unit whichUnit, player whichPlayer, boolean changeColor returns nothing
native SetUnitVertexColor takes unit whichUnit, integer red, integer green, integer blue, integer alpha returns nothing
native ConvertPlayerColor takes integer i returns playercolor
native SetUnitColor takes unit whichUnit, playercolor whichColor returns nothing
native ConvertPlayerState takes integer i returns playerstate
native SetPlayerState takes player whichPlayer, playerstate whichPlayerState, integer value returns nothing
native IssueBuildOrderById takes unit whichPeon, integer unitId, real x, real y returns boolean
native ConvertFogState takes integer i returns fogstate
native CreateFogModifierRect takes player forWhichPlayer, fogstate whichState, rect where, boolean useSharedVision, boolean afterUnits returns fogmodifier
native FogModifierStart takes fogmodifier whichFogModifier returns nothing
native DestroyFogModifier takes fogmodifier whichFogModifier returns nothing

globals
    unit scout
    unit worker
    unit stays
    unit goes
    unit falls
    unit changes
    unit covered
    unit unseen
    fogmodifier mask
endglobals

function Return takes nothing returns nothing
    call SetUnitPosition(scout, 1000.0, 704.0)
endfunction

function Uncover takes nothing returns nothing
    call DestroyFogModifier(mask)
    call FogModifierStart(CreateFogModifierRect(Player(0), ConvertFogState(2), Rect(1300.0, 200.0, 1900.0, 700.0), true, false))
    call TimerStart(CreateTimer(), 2.0, false, function Return)
endfunction

// What happens where nobody looks.
function Change takes nothing returns nothing
    call RemoveUnit(goes)
    call KillUnit(falls)
    call SetUnitOwner(changes, Player(2), true)
    call SetUnitColor(changes, ConvertPlayerColor(5))
    call SetUnitColor(stays, ConvertPlayerColor(6))
    set mask = CreateFogModifierRect(Player(0), ConvertFogState(1), Rect(1300.0, 200.0, 1900.0, 700.0), true, false)
    call FogModifierStart(mask)
    call TimerStart(CreateTimer(), 4.0, false, function Uncover)
endfunction

function Leave takes nothing returns nothing
    call SetUnitPosition(scout, 3400.0, 3400.0)
    call TimerStart(CreateTimer(), 2.0, false, function Change)
endfunction

function main takes nothing returns nothing
    call SetPlayerState(Player(1), ConvertPlayerState(1), 5000)
    call SetPlayerState(Player(1), ConvertPlayerState(2), 5000)
    set scout = CreateUnit(Player(0), 'x005', 1000.0, 704.0, 0.0)
    call SetUnitInvulnerable(scout, true)
    set worker = CreateUnit(Player(1), 'x002', 576.0, 1100.0, 0.0)
    set stays = CreateUnit(Player(1), 'x0b1', 512.0, 896.0, 270.0)
    call SetUnitColor(stays, ConvertPlayerColor(3))
    call SetUnitVertexColor(stays, 200, 100, 50, 255)
    set goes = CreateUnit(Player(1), 'x0b1', 1024.0, 896.0, 270.0)
    set falls = CreateUnit(Player(1), 'x0b1', 1408.0, 896.0, 270.0)
    set changes = CreateUnit(Player(1), 'x0b2', 1024.0, 512.0, 270.0)
    set covered = CreateUnit(Player(1), 'x0b1', 1536.0, 512.0, 270.0)
    set unseen = CreateUnit(Player(1), 'x0b1', 3456.0, 512.0, 270.0)
    call IssueBuildOrderById(worker, 'x0b2', 704.0, 1216.0)
    call TimerStart(CreateTimer(), 5.0, false, function Leave)
endfunction
