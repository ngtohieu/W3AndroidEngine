package com.etheller.warsmash.parsers.jass;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import java.util.List;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PendingEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PendingLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CSoundType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightningMovable;

/**
 * Special effect and lightning natives.
 */
final class EffectNatives extends CommonNatives {
	private final RenderCommands commands;

	EffectNatives(final CommonEnvironment environment) {
		super(environment);
		this.commands = this.link.commands();
	}

	/**
	 * The handle of an effect the render side makes. With a simulation thread the handle is made at once and the effect
	 * by the render thread in frame order, so the script never waits for it.
	 */
	private HandleJassValue effectHandle(final HandleJassType effectType, final PendingEffect.Creation creation,
			final java.util.function.Supplier<RenderSpellEffect> create) {
		if (!this.commands.isQueued()) {
			final RenderSpellEffect made = create.get();
			if (made != null) {
				return newHandle(effectType, made);
			}
			// the original gives a handle also for a model it cannot show, as it does when the effect is made later
			final PendingEffect hidden = new PendingEffect(creation);
			hidden.place(this.simulation);
			hidden.attach(null);
			return newHandle(effectType, hidden);
		}
		final PendingEffect pending = new PendingEffect(creation);
		// the ground it is made on is kept now: found at the first read, it would differ on a computer that reads alone
		pending.place(this.simulation);
		final HandleJassValue handle = newHandle(effectType, pending);
		if (war3MapViewer.isStepUnseen()) {
			// nobody saw one that is gone by the time its step is played
			this.commands.send(() -> pending.attach(pending.isEnded() ? null : create.get()));
		}
		else {
			this.commands.send(() -> pending.attach(create.get()));
		}
		return handle;
	}

	/**
	 * How an effect of an ability's art is made, for a save that finds it not made yet: the model and the attachment
	 * points the art names (the points the script gave replace them), null when the art has none.
	 */
	private PendingEffect.Creation spellCreation(final War3ID alias, final CEffectType whichEffectType,
			final CWidget target, final java.util.List<String> attachPoints, final float x, final float y) {
		final EffectAttachmentUI art = war3MapViewer.getEffectAttachmentUI(alias, whichEffectType, 0);
		if ((art == null) || (art.getModelPath() == null)) {
			return null;
		}
		return new PendingEffect.Creation(art.getModelPath(), target,
				target == null ? null : attachPoints != null ? attachPoints : art.getAttachmentPoint(), x, y, 0);
	}

	/**
	 * A lightning that was made while the simulation had its own thread keeps what the script reads here; one a loaded
	 * game brought back lives on the render side and is asked there.
	 */
	private <T> T lightningCall(final SimulationRenderComponentLightning lightning,
			final java.util.function.Supplier<T> work) {
		return (lightning == null) || (lightning instanceof PendingLightning)
				|| (lightning == SimulationRenderComponentLightning.DO_NOTHING)
				|| (lightning == SimulationRenderComponentLightningMovable.DO_NOTHING) ? work.get()
				: this.commands.call("lightning", work);
	}

	/** The same for a lightning. */
	private HandleJassValue scriptLightning(final HandleJassType lightningType, final String lightningId,
			final float[] points, final boolean checkVisibility, final java.util.function.Supplier<SimulationRenderComponentLightningMovable> create) {
		// Measured on 1.29: a lightning of a type that does not exist is a null handle.
		if (!war3MapViewer.hasLightningType(lightningId)) {
			return newLightning(lightningType, null);
		}
		if (!this.commands.isQueued()) {
			return newLightning(lightningType, create.get());
		}
		final PendingLightning pending = new PendingLightning(this.commands, lightningId, points, checkVisibility);
		final HandleJassValue handle = newLightning(lightningType, pending);
		this.commands.send(() -> pending.attach(create.get()));
		return handle;
	}

	@Override
	void register() {
		final HandleJassType effectType = type("effect");
		final HandleJassType lightningType = type("lightning");

		jassProgramVisitor.getJassNativeManager().createNative("AddSpecialEffectTarget",
				(arguments, globalScope, triggerScope) -> {
					final String modelName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					final CWidget targetWidget = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
					final String attachPointName = arguments.get(2).visit(StringJassValueVisitor.getInstance());
					// Measured: no widget, an attachment point that is null or empty, and an item or destructable that was
					// removed make no effect (a removed unit still gets one).
					if ((targetWidget == null) || (attachPointName == null) || attachPointName.isEmpty()
							|| removedNonUnit(targetWidget)) {
						return effectType.getNullValue();
					}
					return effectHandle(effectType,
							new PendingEffect.Creation(modelName, targetWidget,
									java.util.Arrays.asList(attachPointName.split("\\s+")), 0, 0, 0),
							() -> held(war3MapViewer.addSpecialEffectTarget(modelName, targetWidget, attachPointName)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddSpecialEffectLoc",
				(arguments, globalScope, triggerScope) -> {
					final String modelName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					final AbilityPointTarget positionLoc = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					if (positionLoc == null) {
						return effectType.getNullValue();
					}
					// MoveLocation changes the location in place, maybe before the effect is drawn
					final float x = positionLoc.x;
					final float y = positionLoc.y;
					return effectHandle(effectType, new PendingEffect.Creation(modelName, null, null, x, y, 0),
							() -> held(war3MapViewer.addSpecialEffect(modelName, x, y, 0 /* facing */)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddSpecialEffect",
				(arguments, globalScope, triggerScope) -> {
					final String modelName = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					final float x = arguments.get(1).visit(RealJassValueVisitor.getInstance()).floatValue();
					final float y = arguments.get(2).visit(RealJassValueVisitor.getInstance()).floatValue();
					return effectHandle(effectType, new PendingEffect.Creation(modelName, null, null, x, y, 0),
							() -> held(war3MapViewer.addSpecialEffect(modelName, x, y, 0 /* facing */)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddSpellEffectById",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CEffectType whichEffectType = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					if (!war3MapViewer.hasSpellEffectArt(new War3ID(rawcode), whichEffectType, 0)) {
						return newHandle(effectType, null);
					}
					return effectHandle(effectType,
							spellCreation(new War3ID(rawcode), whichEffectType, null, null, (float) x, (float) y),
							() -> held(war3MapViewer.spawnSpellEffectEx((float) x, (float) y, 0 /* facing */,
									new War3ID(rawcode), whichEffectType, 0)));
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddSpellEffectTargetById",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CEffectType whichEffectType = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					final CWidget target = arguments.get(2).visit(ObjectJassValueVisitor.getInstance());
					final String attachmentPoint = nullable(arguments, 3, StringJassValueVisitor.getInstance());
					// Measured: an empty attachment point makes no effect.
					if ((attachmentPoint != null) && attachmentPoint.isEmpty()) {
						return newHandle(effectType, null);
					}
					if (!war3MapViewer.hasSpellEffectArt(new War3ID(rawcode), whichEffectType, 0)) {
						return newHandle(effectType, null);
					}
					if (attachmentPoint != null) {
						return effectHandle(effectType,
								spellCreation(new War3ID(rawcode), whichEffectType, target,
										java.util.Arrays.asList(attachmentPoint.split(",")), 0, 0),
								() -> held(war3MapViewer.spawnSpellEffectOnUnitEx(target, new War3ID(rawcode),
										whichEffectType, 0, attachmentPoint)));
					}
					else {
						return effectHandle(effectType,
								spellCreation(new War3ID(rawcode), whichEffectType, target, null, 0, 0),
								() -> held(war3MapViewer.spawnSpellEffectOnUnitEx(target, new War3ID(rawcode),
										whichEffectType, 0)));
					}
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddSpellEffectByIdLoc",
				(arguments, globalScope, triggerScope) -> {
					final int rawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CEffectType whichEffectType = arguments.get(1)
							.visit(ObjectJassValueVisitor.getInstance());
					final AbilityPointTarget loc = arguments.get(2).visit(ObjectJassValueVisitor.getInstance());
					if (loc == null) {
						return effectType.getNullValue();
					}
					final float x = loc.x;
					final float y = loc.y;
					if (!war3MapViewer.hasSpellEffectArt(new War3ID(rawcode), whichEffectType, 0)) {
						return newHandle(effectType, null);
					}
					return effectHandle(effectType,
							spellCreation(new War3ID(rawcode), whichEffectType, null, null, x, y),
							() -> held(war3MapViewer.spawnSpellEffectEx(x, y, 0 /* facing */, new War3ID(rawcode),
									whichEffectType, 0)));
				});
		// Measured: the versions that take the ability as a string make no effect and read nothing, even for abilities
		// that exist; only the rawcode versions work.
		for (final String legacy : new String[] { "AddSpellEffect", "AddSpellEffectLoc", "AddSpellEffectTarget" }) {
			jassProgramVisitor.getJassNativeManager().createNative(legacy,
					(arguments, globalScope, triggerScope) -> newHandle(effectType, null));
		}
		jassProgramVisitor.getJassNativeManager().createNative("AddLightning",
				(arguments, globalScope, triggerScope) -> {
					final String rawcode = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					final boolean checkVisibility = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double x2 = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					final double y2 = arguments.get(5).visit(RealJassValueVisitor.getInstance());
					return scriptLightning(lightningType, rawcode,
							new float[] { (float) x, (float) y, Float.NaN, (float) x2, (float) y2, Float.NaN },
							checkVisibility,
							() -> war3MapViewer.createLightning(rawcode, (float) x, (float) y,
									war3MapViewer.terrain.getGroundHeight((float) x, (float) y), (float) x2, (float) y2,
									war3MapViewer.terrain.getGroundHeight((float) x2, (float) y2), checkVisibility));
				});
		jassProgramVisitor.getJassNativeManager().createNative("AddLightningEx",
				(arguments, globalScope, triggerScope) -> {
					final String rawcode = arguments.get(0).visit(StringJassValueVisitor.getInstance());
					final boolean checkVisibility = arguments.get(1).visit(BooleanJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double z = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					final double x2 = arguments.get(5).visit(RealJassValueVisitor.getInstance());
					final double y2 = arguments.get(6).visit(RealJassValueVisitor.getInstance());
					final double z2 = arguments.get(7).visit(RealJassValueVisitor.getInstance());
					return scriptLightning(lightningType, rawcode,
							new float[] { (float) x, (float) y, (float) z, (float) x2, (float) y2, (float) z2 },
							checkVisibility,
							() -> war3MapViewer.createLightning(rawcode, (float) x, (float) y,
									(float) z, (float) x2, (float) y2, (float) z2, checkVisibility));
				});
		jassProgramVisitor.getJassNativeManager().createNative("MoveLightning",
				(arguments, globalScope, triggerScope) -> {
					final SimulationRenderComponentLightningMovable lightning = nullable(arguments, 0,
							ObjectJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double x2 = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					final double y2 = arguments.get(5).visit(RealJassValueVisitor.getInstance());
					return lightningCall(lightning, () -> {
						if ((lightning != null) && !lightning.isRemoved()) {
							lightning.move((float) x, (float) y, (float) x2, (float) y2);
							return BooleanJassValue.TRUE;
						}
						return BooleanJassValue.FALSE;
					});
				});
		jassProgramVisitor.getJassNativeManager().createNative("MoveLightningEx",
				(arguments, globalScope, triggerScope) -> {
					final SimulationRenderComponentLightningMovable lightning = nullable(arguments, 0,
							ObjectJassValueVisitor.getInstance());
					final double x = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double y = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double z = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					final double x2 = arguments.get(5).visit(RealJassValueVisitor.getInstance());
					final double y2 = arguments.get(6).visit(RealJassValueVisitor.getInstance());
					final double z2 = arguments.get(7).visit(RealJassValueVisitor.getInstance());
					return lightningCall(lightning, () -> {
						if ((lightning != null) && !lightning.isRemoved()) {
							lightning.move((float) x, (float) y, (float) z, (float) x2, (float) y2, (float) z2);
							return BooleanJassValue.TRUE;
						}
						return BooleanJassValue.FALSE;
					});
				});
		jassProgramVisitor.getJassNativeManager().createNative("DestroyLightning",
				(arguments, globalScope, triggerScope) -> {
					final SimulationRenderComponentLightning lightning = nullable(arguments, 0,
							ObjectJassValueVisitor.getInstance());
					return lightningCall(lightning, () -> {
						if ((lightning != null) && !lightning.isRemoved()) {
							lightning.remove();
							return BooleanJassValue.TRUE;
						}
						return BooleanJassValue.FALSE;
					});
				});
		jassProgramVisitor.getJassNativeManager().createNative("SetLightningColor",
				(arguments, globalScope, triggerScope) -> {
					final SimulationRenderComponentLightningMovable lightning = nullable(arguments, 0,
							ObjectJassValueVisitor.getInstance());
					final double r = arguments.get(1).visit(RealJassValueVisitor.getInstance());
					final double g = arguments.get(2).visit(RealJassValueVisitor.getInstance());
					final double b = arguments.get(3).visit(RealJassValueVisitor.getInstance());
					final double a = arguments.get(4).visit(RealJassValueVisitor.getInstance());
					return lightningCall(lightning, () -> {
						if ((lightning != null) && !lightning.isRemoved()) {
							lightning.setColor((float) r, (float) g, (float) b, (float) a);
							return BooleanJassValue.TRUE;
						}
						return BooleanJassValue.FALSE;
					});
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilityEffectById",
				(arguments, globalScope, triggerScope) -> {
					final int abilityRawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CEffectType artType = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					final int index = arguments.get(2).visit(IntegerJassValueVisitor.getInstance());
					return StringJassValue.of(abilityEffect(new War3ID(abilityRawcode), artType, index));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilityEffect",
				(arguments, globalScope, triggerScope) -> StringJassValue.of(""));
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilitySound",
				(arguments, globalScope, triggerScope) -> StringJassValue.of(""));
		jassProgramVisitor.getJassNativeManager().createNative("GetAbilitySoundById",
				(arguments, globalScope, triggerScope) -> {
					final int abilityRawcode = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
					final CSoundType soundType = nullable(arguments, 1, ObjectJassValueVisitor.getInstance());
					return StringJassValue.of(abilitySound(new War3ID(abilityRawcode), soundType));
				});
		jassProgramVisitor.getJassNativeManager().createNative("GetLightningColorR",
				(arguments, globalScope, triggerScope) -> lightningColor(arguments, 0));
		jassProgramVisitor.getJassNativeManager().createNative("GetLightningColorG",
				(arguments, globalScope, triggerScope) -> lightningColor(arguments, 1));
		jassProgramVisitor.getJassNativeManager().createNative("GetLightningColorB",
				(arguments, globalScope, triggerScope) -> lightningColor(arguments, 2));
		jassProgramVisitor.getJassNativeManager().createNative("GetLightningColorA",
				(arguments, globalScope, triggerScope) -> lightningColor(arguments, 3));
		jassProgramVisitor.getJassNativeManager().createNative("DestroyEffect",
				(arguments, globalScope, triggerScope) -> {
					final ScriptEffect fx = nullable(arguments, 0, ObjectJassValueVisitor.<ScriptEffect>getInstance());
					if (fx != null) {
						if (fx instanceof PendingEffect) {
							((PendingEffect) fx).markEnded();
						}
						if (war3MapViewer.isStepUnseen()) {
							// its death would play only when the picture is shown again, with those of all the others
							commands.send(fx::removeWithoutDeath);
						}
						else {
							commands.send(() -> fx.setKillWhenDone(true));
						}
						release(fx);
					}
					return null;
				});
		jassProgramVisitor.getJassNativeManager().createNative("BlzRemoveEffect",
				(arguments, globalScope, triggerScope) -> {
					final ScriptEffect fx = nullable(arguments, 0, ObjectJassValueVisitor.getInstance());
					if (fx != null) {
						if (fx instanceof PendingEffect) {
							((PendingEffect) fx).markEnded();
						}
						commands.send(fx::removeWithoutDeath);
						release(fx);
					}
					return null;
				});
	}

	private static boolean removedNonUnit(final CWidget widget) {
		return (widget instanceof CItem) ? ((CItem) widget).isRemoved()
				: (widget instanceof CDestructable)
						&& (((CDestructable) widget).isRemovedFromGame() || ((CDestructable) widget).isRemovalQueued());
	}

	/** An effect a script made lasts until the script destroys it. */
	private static RenderSpellEffect held(final RenderSpellEffect effect) {
		return effect == null ? null : effect.holdUntilDestroyed();
	}

	private String abilityEffect(final War3ID alias, final CEffectType artType, final int index) {
		if (artType == null) {
			return "";
		}
		if (artType == CEffectType.LIGHTNING) {
			final String lightning = War3MapViewer.lightningAt(war3MapViewer.getLightningEffectList(alias), index);
			return lightning == null ? "" : lightning;
		}
		// Measured: an index below the list reads like the first entry, one past it the last.
		final EffectAttachmentUI attachment = war3MapViewer.getSharedEffectAttachmentUI(alias, artType,
				Math.max(0, index));
		return attachment == null ? "" : attachment.getModelPath();
	}

	private String abilitySound(final War3ID alias, final CSoundType soundType) {
		final boolean looped = soundType == CSoundType.EFFECT_LOOPED;
		final AbilityDataUI abilityData = war3MapViewer.getAbilityDataUI();
		final AbilityUI abilityUI = abilityData.getUI(alias);
		if (abilityUI != null) {
			return looped ? abilityUI.getEffectSoundLooped() : abilityUI.getEffectSound();
		}
		final BuffUI buffUI = abilityData.getBuffUI(alias);
		if (buffUI != null) {
			return looped ? buffUI.getEffectSoundLooped() : buffUI.getEffectSound();
		}
		return "";
	}

	/**
	 * Measured: a lightning keeps its colour as a byte per channel (the product with 255 cut to a whole number and
	 * wrapped, so 2.0 reads back as 254 / 255), also after it was destroyed; one never coloured is white, null is 0.
	 */
	private RealJassValue lightningColor(final List<JassValue> arguments, final int channel) {
		final SimulationRenderComponentLightning lightning = nullable(arguments, 0,
				ObjectJassValueVisitor.getInstance());
		if (lightning == null) {
			return RealJassValue.of(0f);
		}
		final float[] color = lightningCall(lightning, lightning::getColor);
		return RealJassValue.of(color == null ? 1f : ((int) (color[channel] * 255f) & 0xFF) / 255f);
	}
}
