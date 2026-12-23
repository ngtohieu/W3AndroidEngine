package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.IndexedSequence;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffectState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * The Reforged natives that choose the animation of a special effect (by type, by name, queued, with sub animations
 * and a blend time), scale it on the three axes, and read the length of a unit's animations. Effects are drawn on
 * this machine only, as are these changes.
 */
final class ReforgedEffectNatives {
	private final JassProgram program;
	private final War3MapViewer viewer;
	private final RenderCommands commands;

	private ReforgedEffectNatives(final JassProgram program, final War3MapViewer viewer, final WarsmashUI ui) {
		this.program = program;
		this.viewer = viewer;
		this.commands = LocalUiLink.of(viewer, ui).commands();
	}

	static void register(final JassProgram program, final War3MapViewer viewer, final WarsmashUI ui) {
		final ReforgedEffectNatives natives = new ReforgedEffectNatives(program, viewer, ui);
		natives.registerAnimations();
		natives.registerMatrix();
		natives.registerAnimationDurations();
	}

	private void add(final String name, final JassFunction function) {
		this.program.getJassNativeManager().createNative(name, function);
	}

	/** A native that changes the drawn effect and returns nothing: it runs on the render side in the frame's order. */
	private void addCommand(final String name, final JassFunction function) {
		add(name, (arguments, globalScope, triggerScope) -> {
			// a handle that holds no effect fails in the script, not where the command is played
			if (ScriptEffect.class.cast(object(arguments, 0)) == null) {
				return null;
			}
			if (!this.commands.isQueued()) {
				function.call(arguments, globalScope, triggerScope);
				return null;
			}
			final List<JassValue> copy = new ArrayList<>(arguments);
			triggerScope.keep();
			this.commands.send(() -> function.call(copy, globalScope, triggerScope));
			return null;
		});
	}

	private static <T> T object(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(ObjectJassValueVisitor.<T>getInstance());
	}

	private static String string(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		return value == null ? null : value.visit(StringJassValueVisitor.getInstance());
	}

	private static float real(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private static int constant(final List<JassValue> arguments, final int index) {
		final Object value = ReforgedEffectNatives.<Object>object(arguments, index);
		return value instanceof ConvertedConstant ? ((ConvertedConstant) value).getValue() : -1;
	}

	private static RenderSpellEffect effect(final List<JassValue> arguments) {
		final ScriptEffect handle = object(arguments, 0);
		return handle == null ? null : handle.getLiveEffect();
	}

	private void registerAnimations() {
		add("BlzGetAnimName", (arguments, globalScope, triggerScope) -> {
			final String name = ScriptAnimTypes.animName(constant(arguments, 0));
			return new StringJassValue(name == null ? "" : name);
		});
		addCommand("BlzSetSpecialEffectAnimation", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			if (effect != null) {
				effect.playScriptAnimation(string(arguments, 1));
			}
			return null;
		});
		addCommand("BlzQueueSpecialEffectAnimation", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			if (effect != null) {
				effect.queueScriptAnimation(string(arguments, 1));
			}
			return null;
		});
		addCommand("BlzPlaySpecialEffect", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			final String name = ScriptAnimTypes.animName(constant(arguments, 1));
			if ((effect != null) && (name != null)) {
				effect.playScriptAnimation(name);
			}
			return null;
		});
		addCommand("BlzPlaySpecialEffectWithTimeScale", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			final String name = ScriptAnimTypes.animName(constant(arguments, 1));
			if ((effect != null) && (name != null)) {
				effect.playScriptAnimation(name);
				// an effect whose model could not be made has nothing to play
				if (effect.getModelInstance() != null) {
					effect.getModelInstance().setAnimationSpeed(real(arguments, 2));
				}
			}
			return null;
		});
		addCommand("BlzSetSpecialEffectAnimationBlendTime", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			if ((effect != null) && (effect.getModelInstance() != null)) {
				effect.getModelInstance().setBlendTime(Math.max(0, real(arguments, 1)) * 1000.0f);
			}
			return null;
		});
		addCommand("BlzSpecialEffectAddSubAnimation", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			final SecondaryTag tag = ScriptAnimTypes.subAnim(constant(arguments, 1));
			if ((effect != null) && (tag != null)) {
				effect.addScriptSubAnimation(tag);
			}
			return null;
		});
		addCommand("BlzSpecialEffectRemoveSubAnimation", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			final SecondaryTag tag = ScriptAnimTypes.subAnim(constant(arguments, 1));
			if ((effect != null) && (tag != null)) {
				effect.removeScriptSubAnimation(tag);
			}
			return null;
		});
		addCommand("BlzSpecialEffectClearSubAnimations", (arguments, globalScope, triggerScope) -> {
			final RenderSpellEffect effect = effect(arguments);
			if (effect != null) {
				effect.clearScriptSubAnimations();
			}
			return null;
		});
	}

	private void registerMatrix() {
		add("BlzSetSpecialEffectMatrixScale", (arguments, globalScope, triggerScope) -> {
			final ScriptEffect handle = object(arguments, 0);
			final float x = real(arguments, 1), y = real(arguments, 2), z = real(arguments, 3);
			if (handle instanceof ScriptEffectState) {
				((ScriptEffectState) handle).setScale(x, y, z);
			}
			this.commands.send(() -> {
				final RenderSpellEffect effect = handle == null ? null : handle.getLiveEffect();
				if (effect != null) {
					effect.setScriptMatrixScale(x, y, z);
				}
			});
			return null;
		});
		add("BlzResetSpecialEffectMatrix", (arguments, globalScope, triggerScope) -> {
			final ScriptEffect handle = object(arguments, 0);
			if (handle instanceof ScriptEffectState) {
				((ScriptEffectState) handle).setScale(1, 1, 1);
			}
			this.commands.send(() -> {
				final RenderSpellEffect effect = handle == null ? null : handle.getLiveEffect();
				if (effect != null) {
					effect.resetScriptMatrix();
				}
			});
			return null;
		});
		add("BlzGetSpecialEffectScale", (arguments, globalScope, triggerScope) -> {
			final ScriptEffect handle = object(arguments, 0);
			if (handle instanceof ScriptEffectState) {
				return RealJassValue.of(((ScriptEffectState) handle).getScale(0));
			}
			if (handle == null) {
				return RealJassValue.ZERO;
			}
			return this.commands.call("BlzGetSpecialEffectScale", () -> {
				final RenderSpellEffect effect = handle.getLiveEffect();
				return RealJassValue.of(effect == null ? 0 : effect.getScriptScale());
			});
		});
	}

	/** The seconds an animation of the unit's model runs, or 0 when it has none by that name or number. */
	private static float duration(final List<Sequence> sequences, final int index) {
		if ((index < 0) || (index >= sequences.size())) {
			return 0;
		}
		final long[] interval = sequences.get(index).getInterval();
		return (interval[1] - interval[0]) / 1000f;
	}

	/** Of the variants of an animation always the same one, as the script's next steps hang on the answer. */
	static float duration(final List<Sequence> sequences, final String name) {
		final EnumSet<PrimaryTag> primaryTags = EnumSet.noneOf(PrimaryTag.class);
		final EnumSet<SecondaryTag> secondaryTags = EnumSet.noneOf(SecondaryTag.class);
		final boolean tagsOnly = Sequence.populateTags(primaryTags, secondaryTags, name);
		IndexedSequence sequence = tagsOnly ? null
				: SequenceUtils.selectSequenceByName(name, sequences, false, () -> 0);
		if (sequence == null) {
			sequence = SequenceUtils.selectSequence(Sequence.any(primaryTags), secondaryTags, sequences, false,
					() -> 0);
		}
		return sequence == null ? 0 : duration(sequences, sequence.index);
	}

	private void registerAnimationDurations() {
		final SharedUnitSequences unitSequences = new SharedUnitSequences(this.viewer);
		add("BlzGetUnitAnimationDuration", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			final String name = string(arguments, 1);
			return RealJassValue.of((unit == null) || (name == null) ? 0 : duration(unitSequences.of(unit), name));
		});
		add("BlzGetUnitAnimationDurationByIndex", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = object(arguments, 0);
			final int index = arguments.get(1).visit(IntegerJassValueVisitor.getInstance());
			return RealJassValue.of(unit == null ? 0 : duration(unitSequences.of(unit), index));
		});
	}
}
