package com.etheller.warsmash.launcher;

/** The integer factors that turn the samples of a video frame into 8 bit RGB, by the matrix and range it names. */
public final class YuvMatrix {
	/** libvpx's names of the colour spaces a VP9 stream can give. */
	public static final int UNKNOWN = 0, BT_601 = 1, BT_709 = 2, SMPTE_170 = 3, SMPTE_240 = 4, BT_2020 = 5;

	private YuvMatrix() {
	}

	/**
	 * {luma black, chroma zero, luma scale, red of Cr, green of Cb, green of Cr, blue of Cb}, the factors in 1/65536:
	 * red = (scale * (Y - black) + redOfCr * (Cr - zero) + 32768) &gt;&gt; 16.
	 *
	 * @param bits bits per sample
	 */
	public static int[] factors(final int space, final boolean fullRange, final int bits) {
		final double kr;
		final double kb;
		switch (space) {
		case BT_601:
		case SMPTE_170:
			kr = 0.299;
			kb = 0.114;
			break;
		case SMPTE_240:
			kr = 0.212;
			kb = 0.087;
			break;
		case BT_2020:
			kr = 0.2627;
			kb = 0.0593;
			break;
		default:
			// BT.709, which the large pictures of a stream naming none are made in
			kr = 0.2126;
			kb = 0.0722;
			break;
		}
		final double kg = 1 - kr - kb;
		final int step = 1 << (bits - 8);
		final double luma = 255.0 / (fullRange ? (1 << bits) - 1 : 219 * step);
		final double chroma = 255.0 / (fullRange ? (1 << bits) - 1 : 224 * step);
		return new int[] { fullRange ? 0 : 16 * step, 128 * step, fixed(luma), fixed(2 * (1 - kr) * chroma),
			fixed((-2 * (1 - kb) * kb * chroma) / kg), fixed((-2 * (1 - kr) * kr * chroma) / kg),
			fixed(2 * (1 - kb) * chroma) };
	}

	private static int fixed(final double value) {
		return (int) Math.round(value * 65536);
	}
}
