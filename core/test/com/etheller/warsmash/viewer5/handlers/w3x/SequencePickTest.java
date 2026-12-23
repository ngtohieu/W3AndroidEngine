package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleSupplier;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The sequence is picked without lists as it was with them: the same one for the same random values, as many of them. */
class SequencePickTest {
	private static List<IndexedSequence> filterSequences(final PrimaryTag type, final EnumSet<SecondaryTag> tags,
			final List<Sequence> sequences) {
		final List<IndexedSequence> filtered = new ArrayList<>();

		for (int i = 0, l = sequences.size(); i < l; i++) {
			final Sequence sequence = sequences.get(i);
			if (hasPrimaryTag(sequence, type)
					&& (sequence.getSecondaryTags().containsAll(tags)
							&& tags.containsAll(sequence.getSecondaryTags()))) {
				filtered.add(new IndexedSequence(sequence, i));
			}
		}

		return filtered;
	}
	private static boolean hasPrimaryTag(final Sequence sequence, final PrimaryTag type) {
		return (type == null) ? !sequence.getPrimaryTags().contains(PrimaryTag.PORTRAIT)
				: sequence.getPrimaryTags().contains(type);
	}
	private static IndexedSequence listed(PrimaryTag type,
			final EnumSet<SecondaryTag> tags, final List<Sequence> sequences,
			final boolean allowRarityVariations, final DoubleSupplier source) {
		List<IndexedSequence> filtered = filterSequences(type, tags, sequences);

		if (filtered.isEmpty()) {
			// find tags
			EnumSet<SecondaryTag> fallbackTags = null;
			int fallbackTagsMatchCount = 0;
			for (int i = 0, l = sequences.size(); i < l; i++) {
				final Sequence sequence = sequences.get(i);
				if (hasPrimaryTag(sequence, type)) {
					final int matchCount = SequenceUtils.matchRank(tags, sequence.getSecondaryTags());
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
				filtered = filterSequences(type, fallbackTags, sequences);
			}
		}

		return pickByRarity(filtered, allowRarityVariations, source);
	}
	private static IndexedSequence pickByRarity(final List<IndexedSequence> filtered,
			final boolean allowRarityVariations, final DoubleSupplier source) {
		filtered.sort(new StandSequenceComparator());

		int i = 0;
		final double randomRoll = source.getAsDouble() * 100;
		for (final int l = filtered.size(); i < l; i++) {
			final Sequence sequence = filtered.get(i).sequence;
			final float rarity = sequence.getRarity();

			if (rarity == 0) {
				break;
			}

			if ((randomRoll < (10 - rarity)) && allowRarityVariations) {
				return filtered.get(i);
			}
		}

		final int sequencesLeft = filtered.size() - i;
		if (sequencesLeft <= 0) {
			if (filtered.size() > 0) {
				return filtered.get((int) Math.floor(source.getAsDouble() * filtered.size()));
			}
			return null; // new IndexedSequence(null, 0);
		}
		final int random = (int) (i + Math.floor(source.getAsDouble() * sequencesLeft));
		final IndexedSequence sequence = filtered.get(random);

		return sequence;
	}
	private static final PrimaryTag[] KINDS = { PrimaryTag.STAND, PrimaryTag.ATTACK, PrimaryTag.DEATH, PrimaryTag.PORTRAIT };
	private static final SecondaryTag[] TAGS = { SecondaryTag.READY, SecondaryTag.ALTERNATE, SecondaryTag.SPELL };
	private static final float[] RARITIES = { 0, 0, 1, 3, 3, 9, 10, 12 };

	private static EnumSet<SecondaryTag> someTags(final Random random) {
		final EnumSet<SecondaryTag> tags = EnumSet.noneOf(SecondaryTag.class);
		for (final SecondaryTag tag : TAGS) {
			if (random.nextInt(3) == 0) {
				tags.add(tag);
			}
		}
		return tags;
	}

	@Test
	void theSameSequenceForTheSameValues() {
		final Random random = new Random(7);
		int none = 0;
		int others = 0;
		for (int round = 0; round < 20000; round++) {
			final List<Sequence> sequences = new ArrayList<>();
			for (int i = random.nextInt(9); i > 0; i--) {
				final MdlxSequence file = new MdlxSequence();
				final StringBuilder name = new StringBuilder(KINDS[random.nextInt(KINDS.length)].name());
				for (final SecondaryTag tag : someTags(random)) {
					name.append(' ').append(tag.name());
				}
				file.name = name.toString();
				file.rarity = RARITIES[random.nextInt(RARITIES.length)];
				sequences.add(new Sequence(file));
			}
			final PrimaryTag kind = random.nextInt(6) == 0 ? null : KINDS[random.nextInt(KINDS.length)];
			final EnumSet<SecondaryTag> tags = someTags(random);
			final boolean variations = random.nextBoolean();
			final Random before = new Random(round);
			final Random now = new Random(round);
			final IndexedSequence expected = listed(kind, tags, sequences, variations, before::nextDouble);
			final IndexedSequence picked = SequenceUtils.selectSequence(kind, tags, sequences, variations,
					now::nextDouble);
			assertEquals(expected == null ? -1 : expected.index, picked == null ? -1 : picked.index);
			assertEquals(before.nextLong(), now.nextLong());
			none += picked == null ? 1 : 0;
			others += (picked != null) && (picked.index > 0) ? 1 : 0;
		}
		assertTrue(none > 100);
		assertTrue(others > 1000);
	}
}
