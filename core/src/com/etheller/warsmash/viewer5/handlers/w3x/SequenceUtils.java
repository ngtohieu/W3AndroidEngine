package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleSupplier;

import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;

public class SequenceUtils {
	private static final int SECONDARY_TAGS_DECLARED_COUNT = AnimationTokens.SecondaryTag.values().length;
	public static final EnumSet<SecondaryTag> EMPTY = EnumSet.noneOf(SecondaryTag.class);
	public static final EnumSet<SecondaryTag> READY = EnumSet.of(SecondaryTag.READY);
	public static final EnumSet<SecondaryTag> ONE = EnumSet.of(SecondaryTag.ONE);
	public static final EnumSet<SecondaryTag> TWO = EnumSet.of(SecondaryTag.TWO);
	public static final EnumSet<SecondaryTag> FLESH = EnumSet.of(SecondaryTag.FLESH);
	public static final EnumSet<SecondaryTag> TALK = EnumSet.of(SecondaryTag.TALK);
	public static final EnumSet<SecondaryTag> BONE = EnumSet.of(SecondaryTag.BONE);
	public static final EnumSet<SecondaryTag> HIT = EnumSet.of(SecondaryTag.HIT);
	public static final EnumSet<SecondaryTag> SPELL = EnumSet.of(SecondaryTag.SPELL);
	public static final EnumSet<SecondaryTag> SPELL_EATTREE = EnumSet.of(SecondaryTag.SPELL, SecondaryTag.EATTREE);
	public static final EnumSet<SecondaryTag> SPELL_THROW = EnumSet.of(SecondaryTag.SPELL, SecondaryTag.THROW);
	public static final EnumSet<SecondaryTag> WORK = EnumSet.of(SecondaryTag.WORK);
	public static final EnumSet<SecondaryTag> COMPLETE = EnumSet.of(SecondaryTag.COMPLETE);
	public static final EnumSet<SecondaryTag> FAST = EnumSet.of(SecondaryTag.FAST);
	public static final EnumSet<SecondaryTag> ALTERNATE = EnumSet.of(SecondaryTag.ALTERNATE);

	/** Same as name.split("-")[0].trim().toLowerCase(Locale.ROOT).equals(type), without the strings. */
	private static boolean nameBeforeDashIs(final String name, final String type) {
		int end = name.indexOf('-');
		if (end < 0) {
			end = name.length();
		}
		int start = 0;
		while ((start < end) && (name.charAt(start) <= ' ')) {
			start++;
		}
		while ((end > start) && (name.charAt(end - 1) <= ' ')) {
			end--;
		}
		return ((end - start) == type.length()) && name.regionMatches(true, start, type, 0, end - start);
	}

	/**
	 * Whether the sequence is one of the given kind; with no kind given any sequence is, but a portrait one, which
	 * only the portrait plays: in the world it shows the backdrop plane of the model's portrait camera.
	 */
	private static boolean hasPrimaryTag(final Sequence sequence, final PrimaryTag type) {
		return (type == null) ? !sequence.getPrimaryTags().contains(PrimaryTag.PORTRAIT)
				: sequence.getPrimaryTags().contains(type);
	}

	/** Whether the sequence is one of the name, or without a name one of the kind with just these tags. */
	private static boolean matches(final Sequence sequence, final String name, final PrimaryTag type,
			final EnumSet<SecondaryTag> tags) {
		if (name != null) {
			return nameBeforeDashIs(sequence.getName(), name);
		}
		return hasPrimaryTag(sequence, type) && tags.equals(sequence.getSecondaryTags());
	}

	private static boolean anyMatches(final PrimaryTag type, final EnumSet<SecondaryTag> tags,
			final List<Sequence> sequences) {
		for (int i = 0, l = sequences.size(); i < l; i++) {
			if (matches(sequences.get(i), null, type, tags)) {
				return true;
			}
		}
		return false;
	}

	/** What a sequence is ordered by; a rarity that is no number is taken as none. */
	private static float order(final Sequence sequence) {
		final float rarity = sequence.getRarity();
		return Float.isNaN(rarity) ? 0 : rarity;
	}

	/**
	 * The matching sequence after the given one, the first for -1: the highest rarity comes first, those of one rarity
	 * in the order of the model. An animation starts many times a second in a fight, so no list is made and sorted.
	 */
	private static int next(final int before, final String name, final PrimaryTag type,
			final EnumSet<SecondaryTag> tags, final List<Sequence> sequences) {
		final float orderBefore = before == -1 ? 0 : order(sequences.get(before));
		int found = -1;
		float highest = 0;
		for (int i = 0, l = sequences.size(); i < l; i++) {
			final Sequence sequence = sequences.get(i);
			if (matches(sequence, name, type, tags)) {
				final float order = order(sequence);
				final boolean later = (before == -1) || (order < orderBefore)
						|| ((order == orderBefore) && (i > before));
				if (later && ((found == -1) || (order > highest))) {
					found = i;
					highest = order;
				}
			}
		}
		return found;
	}

	/**
	 * The place in the model of one of the matching sequences, -1 when there is none to take.
	 *
	 * @param anyWhenPassed whether one of all is taken when the roll passed every one of them because all are rare
	 */
	private static int pickByRarity(final String name, final PrimaryTag type, final EnumSet<SecondaryTag> tags,
			final List<Sequence> sequences, final boolean allowRarityVariations, final boolean anyWhenPassed,
			final DoubleSupplier source) {
		int count = 0;
		boolean noneRare = true;
		for (int i = 0, l = sequences.size(); i < l; i++) {
			final Sequence sequence = sequences.get(i);
			if (matches(sequence, name, type, tags)) {
				count++;
				noneRare &= sequence.getRarity() == 0;
			}
		}
		final double randomRoll = source.getAsDouble() * 100;
		if (count == 0) {
			return -1;
		}
		if (noneRare) {
			int left = (int) Math.floor(source.getAsDouble() * count);
			for (int i = 0;; i++) {
				if (matches(sequences.get(i), name, type, tags) && (left-- == 0)) {
					return i;
				}
			}
		}
		int passed = 0;
		int index = -1;
		for (; passed < count; passed++) {
			index = next(index, name, type, tags, sequences);
			final float rarity = sequences.get(index).getRarity();

			if (rarity == 0) {
				break;
			}

			if ((randomRoll < (10 - rarity)) && allowRarityVariations) {
				return index;
			}
		}
		int further;
		if (passed < count) {
			further = (int) Math.floor(source.getAsDouble() * (count - passed));
		}
		else if (anyWhenPassed) {
			index = next(-1, name, type, tags, sequences);
			further = (int) Math.floor(source.getAsDouble() * count);
		}
		else {
			return -1;
		}
		for (; further > 0; further--) {
			index = next(index, name, type, tags, sequences);
		}
		return index;
	}

	private static IndexedSequence indexed(final int index, final List<Sequence> sequences) {
		return index == -1 ? null : new IndexedSequence(sequences.get(index), index);
	}

	public static IndexedSequence selectSequence(final String type, final List<Sequence> sequences) {
		return indexed(pick(type, sequences), sequences);
	}

	private static int pick(final String type, final List<Sequence> sequences) {
		return pickByRarity(type, null, null, sequences, true, false, Math::random);
	}

	public static int matchCount(final EnumSet<AnimationTokens.SecondaryTag> goalTagSet,
			final EnumSet<AnimationTokens.SecondaryTag> tagsToTest) {
		int matches = 0;
		for (final AnimationTokens.SecondaryTag goalTag : goalTagSet) {
			if (tagsToTest.contains(goalTag)) {
				matches++;
			}
		}
		return matches;
	}

	public static int matchRank(final EnumSet<AnimationTokens.SecondaryTag> goalTagSet,
			final EnumSet<AnimationTokens.SecondaryTag> tagsToTest) {
		int matchRank = 0;
		for (final AnimationTokens.SecondaryTag goalTag : SecondaryTag.VALUES) {
			if (goalTagSet.contains(goalTag) && tagsToTest.contains(goalTag)) {
				matchRank += (SECONDARY_TAGS_DECLARED_COUNT - goalTag.ordinal()) + 1;
				matchRank += 200000;
			}
		}
		return matchRank;
	}

	public static IndexedSequence selectSequence(AnimationTokens.PrimaryTag type,
			final EnumSet<AnimationTokens.SecondaryTag> tags, final List<Sequence> sequences,
			final boolean allowRarityVariations) {
		return selectSequence(type, tags, sequences, allowRarityVariations, Math::random);
	}

	/** @param source values in [0, 1), so a caller can make the choice repeatable */
	public static IndexedSequence selectSequence(AnimationTokens.PrimaryTag type,
			final EnumSet<AnimationTokens.SecondaryTag> tags, final List<Sequence> sequences,
			final boolean allowRarityVariations, final DoubleSupplier source) {
		return indexed(pick(type, tags, sequences, allowRarityVariations, source), sequences);
	}

	private static int pick(AnimationTokens.PrimaryTag type, EnumSet<AnimationTokens.SecondaryTag> tags,
			final List<Sequence> sequences, final boolean allowRarityVariations, final DoubleSupplier source) {
		if (!anyMatches(type, tags, sequences)) {
			// find tags
			EnumSet<SecondaryTag> fallbackTags = null;
			int fallbackTagsMatchCount = 0;
			for (int i = 0, l = sequences.size(); i < l; i++) {
				final Sequence sequence = sequences.get(i);
				if (hasPrimaryTag(sequence, type)) {
					final int matchCount = matchRank(tags, sequence.getSecondaryTags());
					if ((matchCount > fallbackTagsMatchCount)
							|| ((matchCount > 0) && (matchCount == fallbackTagsMatchCount)
									&& (fallbackTags.size() > sequence.getSecondaryTags().size()))) {
						fallbackTags = sequence.getSecondaryTags();
						fallbackTagsMatchCount = matchCount;
					}
				}
			}
			if (fallbackTags == null) {
				if (type == null) {
					type = PrimaryTag.STAND;
				}
				for (int i = 0, l = sequences.size(); i < l; i++) {
					final Sequence sequence = sequences.get(i);
					if (hasPrimaryTag(sequence, type)) {
						if ((fallbackTags == null) || (sequence.getSecondaryTags().size() < fallbackTags.size())
								|| ((sequence.getSecondaryTags().size() == fallbackTags.size())
										&& (SecondaryTagSequenceComparator.getTagsOrdinal(sequence.getSecondaryTags(),
												tags) > SecondaryTagSequenceComparator.getTagsOrdinal(fallbackTags,
														tags)))) {
							fallbackTags = sequence.getSecondaryTags();
						}
					}
				}
			}
			if (fallbackTags != null) {
				tags = fallbackTags;
			}
		}

		return pickByRarity(null, type, tags, sequences, allowRarityVariations, true, source);
	}

	/**
	 * The sequence whose own name is the one asked for (a script's "Cinematic Listening One"), the variants of a name
	 * being the sequences that differ after a dash; null when the model has none.
	 */
	public static IndexedSequence selectSequenceByName(final String name, final List<Sequence> sequences,
			final boolean allowRarityVariations, final DoubleSupplier source) {
		final String wanted = (name == null) ? "" : name.trim();
		if (wanted.isEmpty()) {
			return null;
		}
		return indexed(pickByRarity(wanted, null, null, sequences, allowRarityVariations, true, source), sequences);
	}

	public static void randomStandSequence(final MdxComplexInstance target) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick("stand", sequences);

		if (index != -1) {
			target.setSequence(index);
		}
		else {
			target.setSequence(0);
		}
	}

	public static void randomDeathSequence(final MdxComplexInstance target) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick("death", sequences);

		if (index != -1) {
			target.setSequence(index);
		}
		else {
			target.setSequence(0);
		}
	}

	public static void randomBirthSequence(final MdxComplexInstance target) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick("birth", sequences);

		if (index != -1) {
			target.setSequence(index);
		}
		else {
			randomStandSequence(target);
		}
	}

	public static void randomSequence(final MdxComplexInstance target, final String sequenceName) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick(sequenceName, sequences);

		if (index != -1) {
			target.setSequence(index);
		}
		else {
			randomStandSequence(target);
		}
	}

	public static Sequence randomSequence(final MdxComplexInstance target, final PrimaryTag animationName,
			final boolean allowRarityVariations) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick(animationName, null, sequences, allowRarityVariations, Math::random);

		if (index != -1) {
			target.setSequence(index);
			return sequences.get(index);
		}
		else {
			return null;
		}
	}

	public static Sequence randomSequence(final MdxComplexInstance target, final PrimaryTag animationName,
			final EnumSet<SecondaryTag> secondaryAnimationTags, final boolean allowRarityVariations) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick(animationName, secondaryAnimationTags, sequences, allowRarityVariations,
				Math::random);

		if (index != -1) {
			target.setSequence(index);
			return sequences.get(index);
		}
		else {
			if ((animationName == null) || (secondaryAnimationTags.size() != 1)
					|| !secondaryAnimationTags.contains(SecondaryTag.SPELL)) {
				return null;
			}
			else {
				return randomSequence(target, null, secondaryAnimationTags, allowRarityVariations);
			}
		}
	}

	/** As above, with the choice drawn from the given values instead of the shared random source. */
	public static Sequence randomSequence(final MdxComplexInstance target, final PrimaryTag animationName,
			final EnumSet<SecondaryTag> secondaryAnimationTags, final boolean allowRarityVariations,
			final DoubleSupplier source) {
		final MdxModel model = (MdxModel) target.model;
		final List<Sequence> sequences = model.getSequences();
		final int index = pick(animationName, secondaryAnimationTags, sequences, allowRarityVariations, source);
		if (index == -1) {
			return null;
		}
		target.setSequence(index);
		return sequences.get(index);
	}

	public static Sequence randomSequence(final MdxComplexInstance target, final PrimaryTag animationName) {
		return randomSequence(target, animationName, EMPTY, false);
	}
}
