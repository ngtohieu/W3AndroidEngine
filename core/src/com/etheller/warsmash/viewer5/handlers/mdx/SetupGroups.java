package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.EmitterObject;
import com.etheller.warsmash.viewer5.handlers.AbstractMdxModelViewer;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler.ShaderEnvironmentType;

public class SetupGroups {
	public static int getPrio(final Batch object) {
		return object.layer.priorityPlane;
	}

	public static int getPrio(final ParticleEmitter2Object object) {
		return object.priorityPlane;
	}

	public static int getPrio(final RibbonEmitterObject object) {
		return object.layer.priorityPlane;
	}

	public static int getPrio(final Object object) {
		if (object instanceof Batch) {
			return getPrio((Batch) object);
		}
		else if (object instanceof RibbonEmitterObject) {
			return getPrio((RibbonEmitterObject) object);
		}
		else if (object instanceof ParticleEmitter2Object) {
			return getPrio((ParticleEmitter2Object) object);
		}
		else {
			throw new IllegalArgumentException(object.getClass().getName());
		}
	}

	public static int getBackupPrio(final Batch object) {
		return object.layer.filterMode;
	}

	public static int getBackupPrio(final ParticleEmitter2Object object) {
		return object.filterModeForSort;
	}

	public static int getBackupPrio(final RibbonEmitterObject object) {
		return object.layer.filterMode;
	}

	public static float getBackup2Prio(final Batch object, final boolean menu) {
		final float result = object.geoset.centerZ;
		if (menu) {
			return -result;
		}
		return result;
	}

	public static float getBackup2Prio(final ParticleEmitter2Object object) {
		return object.pivot[2];
	}

	public static float getBackup2Prio(final RibbonEmitterObject object) {
		return object.pivot[2];
	}

	public static int getBackupPrio(final Object object) {
		if (object instanceof Batch) {
			return getBackupPrio((Batch) object);
		}
		else if (object instanceof RibbonEmitterObject) {
			return getBackupPrio((RibbonEmitterObject) object);
		}
		else if (object instanceof ParticleEmitter2Object) {
			return getBackupPrio((ParticleEmitter2Object) object);
		}
		else {
			throw new IllegalArgumentException(object.getClass().getName());
		}
	}

	public static float getBackup2Prio(final Object object, final boolean menu) {
		if (object instanceof Batch) {
			return getBackup2Prio((Batch) object, menu);
		}
		else if (object instanceof RibbonEmitterObject) {
			return getBackup2Prio((RibbonEmitterObject) object);
		}
		else if (object instanceof ParticleEmitter2Object) {
			return getBackup2Prio((ParticleEmitter2Object) object);
		}
		else {
			throw new IllegalArgumentException(object.getClass().getName());
		}
	}

	public static boolean matchingGroup(final Object group, final Object object) {
		if (group instanceof BatchGroup) {
			return (object instanceof Batch) && (((Batch) object).skinningType == ((BatchGroup) group).skinningType)
					&& (((Batch) object).hd == ((BatchGroup) group).hd);
//		} else if(group instanceof ReforgedBatch) { TODO
//		    return (object instanceof ReforgedBatch) && (object.material.shader === group.shader);
		}
		else {
			// All of the emitter objects are generic objects.
			return (object instanceof GenericObject);
		}
	}

	public static GenericGroup createMatchingGroup(final MdxModel model, final Object object) {
		if (object instanceof Batch) {
			return new BatchGroup(model, ((Batch) object).skinningType, ((Batch) object).hd);
//		} else if(object instanceof ReforgedBatch) { TODO
//			return new ReforgedBatchGroup(model, ((ReforgedBatch)object).material.shader);
		}
		else {
			return new EmitterGroup(model);
		}
	}

	public static void setupGroups(final MdxModel model) {
		final List<Batch> opaqueBatches = new ArrayList<>();
		final List<Batch> translucentBatches = new ArrayList<>();

		for (final Batch batch : model.batches) {// TODO reforged
			if (/* batch instanceof ReforgedBatch || */batch.layer.filterMode < 2) {
				opaqueBatches.add(batch);
			}
			else {
				translucentBatches.add(batch);
			}
		}

		final List<GenericGroup> opaqueGroups = model.opaqueGroups;
		final List<GenericGroup> translucentGroups = model.translucentGroups;
		GenericGroup currentGroup = null;

		for (final Batch object : opaqueBatches) {
			if ((currentGroup == null) || !matchingGroup(currentGroup, object)) {
				currentGroup = createMatchingGroup(model, object);

				opaqueGroups.add(currentGroup);
			}

			final int index = object.index;
			currentGroup.objects.add(index);
		}

		// Sort between all of the translucent batches and emitters that have priority
		// planes
		final List<Object> sorted = new ArrayList<>();
		sorted.addAll(translucentBatches);
		sorted.addAll(model.particleEmitters2);
		for (final RibbonEmitterObject ribbonEmitter : model.ribbonEmitters) {
			if (ribbonEmitter.layer != null) {
				sorted.add(ribbonEmitter);
			}
		}
		final boolean menu = (model.viewer instanceof AbstractMdxModelViewer)
				&& (((AbstractMdxModelViewer) model.viewer).shaderEnvironmentType == ShaderEnvironmentType.MENU);
		Collections.sort(sorted, new Comparator<Object>() {
			@Override
			public int compare(final Object o1, final Object o2) {
				final int priorityDifference = getPrio(o1) - getPrio(o2);
				if (priorityDifference == 0) {
					final int backupPriorityDifference = getBackupPrio(o1) - getBackupPrio(o2);
					if (backupPriorityDifference == 0) {
						final int backup2 = Float.compare(getBackup2Prio(o1, menu), getBackup2Prio(o2, menu));
						return backup2;
					}
					return backupPriorityDifference;
				}
				return priorityDifference;
			}
		});

		if (needsDepthOrder(menu, translucentBatches, !model.particleEmitters2.isEmpty())) {
			model.depthOrder = new TranslucentDepthOrder(model, sorted);
		}

		// Event objects have no priority planes, so they might as well always be
		// first/last.
		final List<Object> objects = new ArrayList<>();
		objects.addAll(model.eventObjects);
		objects.addAll(sorted);

		currentGroup = null;

		for (final Object object : objects) { // TODO reforged
			if ((object instanceof Batch /* || object instanceof ReforgedBatch */)
					|| (object instanceof EmitterObject)) {
				if ((currentGroup == null) || !matchingGroup(currentGroup, object)) {
					currentGroup = createMatchingGroup(model, object);

					translucentGroups.add(currentGroup);
				}

				final int index = ((GenericIndexed) object).getIndex();
				currentGroup.objects.add(index);
			}
		}
	}

	/**
	 * Measured on 1.29: see-through geosets are drawn by their depth, among themselves and among the emitters of their
	 * model. One geoset alone has nothing to be ordered against; menu scenes keep the fixed order.
	 */
	static boolean needsDepthOrder(final boolean menu, final List<Batch> translucent, final boolean emitters) {
		if (menu || translucent.isEmpty()) {
			return false;
		}
		if (emitters) {
			return true;
		}
		for (int i = 1, n = translucent.size(); i < n; i++) {
			if (translucent.get(i).geoset != translucent.get(0).geoset) {
				return true;
			}
		}
		return false;
	}
}
