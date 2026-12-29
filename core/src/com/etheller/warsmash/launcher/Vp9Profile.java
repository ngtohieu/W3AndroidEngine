package com.etheller.warsmash.launcher;

/**
 * Which decoder plays a VP9 recording: a device's own, or the launcher's when the device has none for the stream's
 * profile. Some recordings of the game data are 10 bit 4:2:2 (profile 3), which phones draw as noise.
 */
public final class Vp9Profile {
	private Vp9Profile() {
	}

	/** The profile the first byte of a frame names, or -1 when it starts no VP9 frame. */
	public static int of(final byte header) {
		// two bits of frame marker (10), then the profile, low bit first
		return (header & 0xC0) != 0x80 ? -1 : ((header >> 5) & 1) | ((header >> 3) & 2);
	}

	/**
	 * @param declared the profile values the device's VP9 decoders list
	 * @return whether the launcher has to decode a stream of this profile itself
	 */
	public static boolean needsOwnDecoder(final int profile, final Iterable<Integer> declared) {
		// Every Android device that plays video decodes profile 0.
		if ((profile <= 0) || (profile > 3)) {
			return false;
		}
		for (final int value : declared) {
			if (profileOf(value) == profile) {
				return false;
			}
		}
		return true;
	}

	/** The profile a value of Android's MediaCodecInfo.CodecProfileLevel stands for, its HDR kinds included. */
	private static int profileOf(final int declared) {
		switch (declared) {
		case 0x01:
			return 0;
		case 0x02:
			return 1;
		case 0x04:
		case 0x1000:
		case 0x4000:
			return 2;
		case 0x08:
		case 0x2000:
		case 0x8000:
			return 3;
		default:
			return -1;
		}
	}
}
