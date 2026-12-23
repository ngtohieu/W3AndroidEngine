package com.etheller.warsmash.launcher;

import java.nio.file.Path;

/** Lets the test in the packer's package call what {@link PackerBackend} does after a failed check. */
public final class DamagedBuild {
	private DamagedBuild() {
	}

	public static void drop(final Path target) throws GameImport.Failed {
		PackerBackend.dropDamaged(target);
	}
}
