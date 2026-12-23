package net.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileClaimTest {
	@TempDir
	File folder;

	/** The other program: claims the file, says so and waits to be ended. */
	public static final class Other {
		public static void main(final String[] args) throws Exception {
			System.out.println(FileClaim.take(new File(args[0])) != null ? 1 : 0);
			Thread.sleep(60000);
		}
	}

	@Test
	void aFileOfAnotherRunningProgramIsNotClaimedAndIsFreeOnceThatStopped() throws Exception {
		final File file = new File(this.folder, "a");
		final Process other = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-cp",
				System.getProperty("java.class.path"), Other.class.getName(), file.getPath())
						.redirectError(ProcessBuilder.Redirect.DISCARD).start();
		try {
			assertEquals('1', other.getInputStream().read());
			assertNull(FileClaim.take(file));
		}
		finally {
			other.destroyForcibly().waitFor();
		}
		final FileClaim claim = FileClaim.take(file);
		assertNotNull(claim);
		claim.close();
		assertEquals(0, this.folder.list().length);
	}

	@Test
	void aClaimedFileIsNotClaimedTwice() throws IOException {
		final File file = new File(this.folder, "a");
		try (FileClaim claim = FileClaim.take(file)) {
			assertNotNull(claim);
			assertNull(FileClaim.take(file));
		}
	}
}
