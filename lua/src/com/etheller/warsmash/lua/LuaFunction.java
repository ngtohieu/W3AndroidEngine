package com.etheller.warsmash.lua;

/**
 * A Java function callable from Lua. The arguments are the stack slots 1..getTop(), and come with the call as
 * {@link LuaState#integerArgument} and the like read them; the function pushes its results and returns how many it
 * pushed, or ends with {@link LuaState#returnInteger} or one like it. A thrown exception becomes a Lua error carrying
 * it as the cause.
 */
@FunctionalInterface
public interface LuaFunction {
	int call(LuaState lua);
}
