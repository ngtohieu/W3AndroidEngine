package com.etheller.warsmash.parsers.jass;

import java.util.Collection;
import java.util.Map;
import java.util.regex.Matcher;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Calls natives in a small game with units, items and handles of the kinds they ask for. */
final class NativeCaller {
	private static final TriggerExecutionScope SCOPE = CommonTriggerExecutionScope
			.filterScope(TriggerExecutionScope.EMPTY, (CUnit) null);

	private static final int MOST_TYPES = 50;

	private final NativeTestWorld world;
	CUnit hero;
	CUnit dead;
	CUnit gone;
	final CUnit building;
	private CItem item;
	private UnitGroup group;
	private final CDestructable tree;
	/** What the last call that went through answered. */
	JassValue answer;
	/** Whether the last call waited for an answer of the render side. */
	boolean askedRenderSide;

	NativeCaller(final NativeTestWorld world) {
		this.world = world;
		this.building = world.game.createUnit(new War3ID(id("x0b1")), 0, 1024, 1024, 270);
		this.tree = world.tree();
	}

	private static int id(final String text) {
		return War3ID.fromString(text).getValue();
	}

	NativeArguments arguments(final int number, final boolean flag) {
		return new NativeArguments(this.world.program.getGlobalScope().getHandleType("handle"), number, flag,
				this.hero);
	}

	void freshUnits() {
		if (this.hero != null) {
			this.world.game.removeUnit(this.hero);
			this.world.game.removeUnit(this.dead);
			this.world.game.removeItem(this.item);
		}
		this.hero = this.world.game.createUnit(new War3ID(id("Xh01")), 0, 1500, 1024, 90);
		this.dead = this.world.game.createUnit(new War3ID(id("x001")), 0, 2000, 1024, 90);
		this.dead.kill(this.world.game);
		this.gone = this.world.game.createUnit(new War3ID(id("x001")), 0, 2500, 1024, 90);
		this.world.game.removeUnit(this.gone);
		this.item = this.world.game.createItem(new War3ID(id("xi02")), 1500, 1100);
		this.group = new UnitGroup(this.world.game.getHandleIdAllocator().createHandleId());
		this.group.add(this.hero);
		this.group.add(this.dead);
		this.world.game.update();
	}

	private Object objectOf(final Class<?> type, final CUnit unit) {
		if ((type == CUnit.class) || (type == CWidget.class)) {
			return unit;
		}
		if (type == CItem.class) {
			return this.item;
		}
		if (type == CDestructable.class) {
			return this.tree;
		}
		if (type == CPlayer.class) {
			return this.world.game.getPlayer(0);
		}
		if (type == UnitGroup.class) {
			return this.group;
		}
		if (type == Rectangle.class) {
			return new Rectangle(1000, 1000, 600, 600);
		}
		if (type == CAbility.class) {
			return this.hero.getAbilities().get(0);
		}
		if (type.isInterface() && !Collection.class.isAssignableFrom(type) && (type != Map.class)) {
			return type.isInstance(unit) ? unit : null;
		}
		return NativeNullHandlesTest.instanceOf(type);
	}

	/** What a call ended with, or null when it went through or got as far as the render side. */
	Throwable failure(final JassFunction function, final NativeArguments arguments) throws Exception {
		int learnt = 0;
		int declared = 0;
		this.askedRenderSide = false;
		while (true) {
			try {
				this.answer = function.call(arguments.values, this.world.program.getGlobalScope(), SCOPE);
				return null;
			}
			catch (final NativeTestWorld.RenderSideAsked exc) {
				this.answer = null;
				this.askedRenderSide = true;
				return null;
			}
			catch (final Exception exc) {
				if ((declared++ < MOST_TYPES) && this.world.declareMissingType(exc)) {
					continue;
				}
				// The class a handle holds is learnt from the cast the native makes on a plain object.
				final Matcher matcher = NativeNullHandlesTest.CAST.matcher(String.valueOf(exc.getMessage()));
				final int index = (exc instanceof ClassCastException) && matcher.find()
						? arguments.wronglyTyped(matcher.group(1))
						: -1;
				if ((index == -1) || (++learnt > NativeArguments.MOST_ARGUMENTS)) {
					return exc;
				}
				arguments.asked[index] = matcher.group(2);
				arguments.objects[index] = objectOf(Class.forName(matcher.group(2)), arguments.unit);
			}
		}
	}
}
