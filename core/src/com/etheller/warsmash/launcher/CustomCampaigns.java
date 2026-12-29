package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.StoredName;

/**
 * The custom campaigns (.w3n) of the player's content folder: they are kept in its Campaigns folder, listed on the
 * campaign pages and imported there from a picked file.
 */
public final class CustomCampaigns {
	/** Where the content folder keeps its campaigns. */
	public static final String FOLDER = "Campaigns";

	private CustomCampaigns() {
	}

	/**
	 * The campaigns of a content folder and of the folders in it, by file name in each: the top's first, the deeper
	 * ones last. None without a folder.
	 */
	public static List<File> list(final File root) {
		final List<File> campaigns = new ArrayList<>();
		for (final FileFolders.Found found : search(root)) {
			campaigns.add(found.facts.file);
		}
		return campaigns;
	}

	static List<FileFolders.Found> search(final File root) {
		final List<FileFolders.Found> found = root == null ? new ArrayList<>()
				: FileFolders.search(new File(root, FOLDER), War3Campaign::isCampaignFile);
		int from = 0;
		for (int to = 1; to <= found.size(); to++) {
			if ((to == found.size()) || !found.get(to).folder.equals(found.get(from).folder)) {
				found.subList(from, to).sort(Comparator.comparing(
						(final FileFolders.Found file) -> file.facts.file.getName().toLowerCase(Locale.ROOT)));
				from = to;
			}
		}
		return found;
	}

	/**
	 * The file of a campaign a save or a launch names: the file itself while it is there, else the campaign of the same
	 * name in the content folder the configuration names (a folder moved or chosen again keeps its campaigns). Of two
	 * there the one nearer to the top is taken.
	 *
	 * @return null when neither is found
	 */
	public static File find(final DataTable ini, final String path) {
		if ((path == null) || path.isEmpty()) {
			return null;
		}
		final File named = MapFiles.find(path);
		if ((named != null) && named.isFile()) {
			return named;
		}
		final File root = CustomContent.folder(ini);
		if (root != null) {
			final String name = new File(path.replace('\\', '/')).getName();
			final File kept = new File(new File(root, FOLDER), name);
			if (kept.isFile()) {
				return kept;
			}
			for (final File campaign : list(root)) {
				if (campaign.getName().equalsIgnoreCase(name)) {
					return campaign;
				}
			}
		}
		return null;
	}

	/** The file name a picked campaign is kept under: its name without folders, or null when it is not a .w3n. */
	public static String campaignFileName(final String displayName) {
		if (displayName == null) {
			return null;
		}
		final String name = CustomContent.safeName(displayName);
		if (((name.length() - War3Campaign.EXTENSION.length()) < 1) || !CustomContent.fitsFileSystem(name)
				|| !War3Campaign.isCampaignFile(name) || name.startsWith(".")) {
			return null;
		}
		return name;
	}

	/** Whether importing the picked name would replace a campaign already in the folder. */
	public static boolean wouldReplace(final File root, final String displayName) {
		final String name = campaignFileName(displayName);
		if ((name == null) || (root == null)) {
			return false;
		}
		final File folder = new File(root, FOLDER);
		return new File(folder, StoredName.of(folder, name)).isFile();
	}

	public static File importCampaign(final File root, final String displayName, final InputStream in)
			throws CustomContent.ImportException {
		return importCampaign(root, displayName, in, -1);
	}

	/**
	 * Copies a campaign into the content folder's Campaigns folder after checking it can be read as one; a file that
	 * fails the check is not kept. A campaign of the same name is replaced.
	 *
	 * @param displayName the name of the picked file
	 * @param size the size of the picked file, negative when not known
	 * @return the campaign's file in the folder
	 */
	public static File importCampaign(final File root, final String displayName, final InputStream in,
			final long size) throws CustomContent.ImportException {
		final String picked = campaignFileName(displayName);
		if (picked == null) {
			throw new CustomContent.ImportException(CustomContent.Problem.NOT_A_MAP_NAME, null);
		}
		if (!CustomContent.ensureStructure(root)) {
			throw new CustomContent.ImportException(CustomContent.Problem.NO_FOLDER, null);
		}
		final File folder = new File(root, FOLDER);
		final String name = StoredName.of(folder, picked);
		final long free = folder.getUsableSpace();
		if (!CustomContent.fits(size, free)) {
			throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, null, size, free);
		}
		// Not named like a campaign until it is checked, so that a list made meanwhile never offers half a file.
		final File partial = AtomicFileWrite.temporary(new File(folder, name), ".part");
		AtomicFileWrite.sweep(new File(folder, name), ".part");
		try {
			Files.copy(in, partial.toPath(), StandardCopyOption.REPLACE_EXISTING);
			check(partial);
			final File campaign = new File(folder, name);
			CustomContent.putInPlace(partial, campaign);
			return campaign;
		}
		catch (final CustomContent.ImportException e) {
			partial.delete();
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			final CustomContent.ImportException failure = CustomContent.failure(e, partial, size);
			partial.delete();
			throw failure;
		}
	}

	/**
	 * Deletes a campaign that was put into the content folder by importing or downloading: a file directly in its
	 * Campaigns folder. Every other file stays, and so do the campaign's saved games and progress.
	 */
	public static boolean delete(final File root, final File campaign) {
		final String name = campaign.getName();
		if ((root == null) || !name.equals(campaignFileName(name))
				|| !campaign.getAbsoluteFile().equals(new File(new File(root, FOLDER), name).getAbsoluteFile())) {
			return false;
		}
		return campaign.delete();
	}

	/** Opens the file as the campaign pages would: its information and at least one mission. */
	static void check(final File file) throws CustomContent.ImportException {
		try (War3Campaign campaign = War3Campaign.open(file)) {
			if (campaign.getInfo().getButtons().isEmpty()) {
				throw new CustomContent.ImportException(CustomContent.Problem.NO_INFORMATION, null);
			}
		}
		catch (final CustomContent.ImportException e) {
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, e);
		}
	}

	/** Whether a picked file is to be imported as a campaign rather than as a map. */
	public static boolean isCampaignName(final String displayName) {
		return campaignFileName(displayName) != null;
	}
}
