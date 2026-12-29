package com.etheller.warsmash.desktop.launcher;

import java.awt.Component;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

import org.lwjgl.opengl.Display;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.LauncherText;

/** Where the game data may be on a computer, and the folder chooser for the rest. */
final class GameDataFolders {
	private static final String[] INSTALL_FOLDERS = { "Program Files (x86)\\Warcraft III",
		"Program Files\\Warcraft III", "Games\\Warcraft III", "Warcraft III" };

	private GameDataFolders() {
	}

	/** The installed game in its usual folders, else null. */
	static File findInstalled() {
		final List<File> candidates = new ArrayList<>();
		final String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		if (os.contains("win")) {
			final File[] roots = File.listRoots();
			if (roots != null) {
				for (final File root : roots) {
					for (final String folder : INSTALL_FOLDERS) {
						candidates.add(new File(root, folder));
					}
				}
			}
		}
		else if (os.contains("mac")) {
			candidates.add(new File("/Applications/Warcraft III"));
		}
		else {
			final String home = System.getProperty("user.home", "");
			candidates.add(new File(home,
					".wine/drive_c/Program Files (x86)/Warcraft III"));
			candidates.add(new File(home, "Games/Warcraft III"));
		}
		for (final File candidate : candidates) {
			if (candidate.isDirectory()) {
				final File located = DataFolderCheck.locate(candidate);
				final File folder = located != null ? located : candidate;
				if (DataFolderCheck.detect(folder) != DataFolderCheck.Kind.NONE) {
					return folder;
				}
			}
		}
		return null;
	}

	/** Window thread only: a borderless window stands in for fullscreen while a chooser is open. */
	private static boolean standingIn;

	/** Event thread only. */
	private static final OneAtATime CHOOSER = new OneAtATime();

	/** Whether the window is now a stand-in for fullscreen, whose size is not the player's. */
	static boolean standingInForFullscreen() {
		return standingIn;
	}

	/** Asks for a folder, away from the window's thread; null when the player cancels. */
	static void chooseFolder(final File current, final Consumer<File> chosen) {
		show(current, chooser -> chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY), chosen);
	}

	/**
	 * Asks for a map file, away from the window's thread; null when the player cancels.
	 *
	 * @param start the folder it opens in, or null
	 */
	static void chooseMap(final File start, final Consumer<File> chosen) {
		show(start, chooser -> {
			chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
			chooser.setAcceptAllFileFilterUsed(false);
			chooser.setFileFilter(new FileNameExtensionFilter(
					LauncherText.get("launcher_choose_maps") + " (.w3x, .w3m, .w3n)", "w3x", "w3m", "w3n"));
		}, chosen);
	}

	/** Asks where to write a backup, away from the window's thread; null when the player cancels. */
	static void chooseBackupTarget(final String name, final Consumer<File> chosen) {
		show(null, chooser -> {
			onlyBackups(chooser);
			chooser.setSelectedFile(new File(chooser.getCurrentDirectory(), name));
		}, GameDataFolders::askBackupTarget, chosen);
	}

	private static File askBackupTarget(final JFileChooser chooser) {
		while (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
			final File picked = chooser.getSelectedFile();
			final File file = picked.getName().toLowerCase(Locale.ROOT).endsWith(".zip") ? picked
					: new File(picked.getPath() + ".zip");
			if (!file.exists() || replaces(file)) {
				return file;
			}
		}
		return null;
	}

	private static boolean replaces(final File file) {
		final JOptionPane question = new JOptionPane(LauncherText.get("backup_replace_file", file.getName()),
				JOptionPane.QUESTION_MESSAGE, JOptionPane.YES_NO_OPTION);
		final JDialog dialog = question.createDialog(LauncherText.get("options_group_backup"));
		dialog.setAlwaysOnTop(true);
		dialog.setVisible(true);
		dialog.dispose();
		return Integer.valueOf(JOptionPane.YES_OPTION).equals(question.getValue());
	}

	/** Asks for a backup, away from the window's thread; null when the player cancels. */
	static void chooseBackup(final Consumer<File> chosen) {
		show(null, GameDataFolders::onlyBackups, chosen);
	}

	private static void onlyBackups(final JFileChooser chooser) {
		chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
		chooser.setFileFilter(new FileNameExtensionFilter(LauncherText.get("options_group_backup") + " (.zip)", "zip"));
	}

	/**
	 * Asks for a folder, or a game data package zip, away from the window's thread; null when the player cancels.
	 */
	static void choose(final File current, final Consumer<File> chosen) {
		show(current, chooser -> {
			chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
			chooser.setAcceptAllFileFilterUsed(false);
			chooser.setFileFilter(new FileNameExtensionFilter(LauncherText.get("launcher_choose_data"), "zip"));
		}, chosen);
	}

	/**
	 * Shows the system's chooser in front of the launcher's window. A dialog with no owner opens behind the window that
	 * has the keyboard, and a fullscreen window minimizes when another one takes it, so fullscreen is left for the time
	 * of the asking. Called on the window's thread.
	 */
	private static void show(final File start, final Consumer<JFileChooser> setup, final Consumer<File> chosen) {
		show(start, setup, chooser -> chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION
				? chooser.getSelectedFile() : null, chosen);
	}

	/** @param asking opens the chooser and gives the file it was closed with, or null */
	private static void show(final File start, final Consumer<JFileChooser> setup,
			final Function<JFileChooser, File> asking, final Consumer<File> chosen) {
		final boolean fullscreen = Gdx.graphics.isFullscreen();
		if (fullscreen) {
			borderlessWindow();
		}
		final Rectangle window = new Rectangle(Display.getX(), Display.getY(), Gdx.graphics.getWidth(),
				Gdx.graphics.getHeight());
		SwingUtilities.invokeLater(() -> CHOOSER.ask(forward -> {
			final FrontChooser chooser = new FrontChooser(start, window, forward);
			setup.accept(chooser);
			final File file = asking.apply(chooser);
			Gdx.app.postRunnable(() -> {
				if (fullscreen) {
					Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
					Display.setResizable(true);
					standingIn = false;
				}
				chosen.accept(file);
			});
		}));
	}

	/** A window without a frame over the whole screen: it looks as fullscreen does and stays when others are used. */
	private static void borderlessWindow() {
		standingIn = true;
		// A resizable window keeps a thin frame even without its title.
		Display.setResizable(false);
		final String key = "org.lwjgl.opengl.Window.undecorated";
		final String before = System.setProperty(key, "true");
		final Graphics.DisplayMode screen = Gdx.graphics.getDisplayMode();
		Gdx.graphics.setWindowedMode(screen.width, screen.height);
		Display.setLocation(0, 0);
		System.setProperty(key, before == null ? "false" : before);
	}

	private static final class FrontChooser extends JFileChooser {
		private static final long serialVersionUID = 1L;
		private final transient Rectangle window;
		private final transient Consumer<Runnable> forward;

		private FrontChooser(final File start, final Rectangle window, final Consumer<Runnable> forward) {
			super(start);
			this.window = window;
			this.forward = forward;
		}

		@Override
		protected JDialog createDialog(final Component parent) {
			final JDialog dialog = super.createDialog(parent);
			dialog.setAlwaysOnTop(true);
			placeOver(dialog, this.window);
			final Runnable front = () -> {
				dialog.toFront();
				requestFocusInWindow();
			};
			dialog.addWindowListener(new WindowAdapter() {
				@Override
				public void windowOpened(final WindowEvent e) {
					front.run();
				}
			});
			this.forward.accept(front);
			return dialog;
		}
	}

	/** Centres a dialog over the window, whose place is in the screen's own pixels. */
	private static void placeOver(final Window dialog, final Rectangle window) {
		for (final GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
			final GraphicsConfiguration configuration = device.getDefaultConfiguration();
			final Rectangle bounds = configuration.getBounds();
			final double scale = configuration.getDefaultTransform().getScaleX();
			final double x = window.getCenterX() - bounds.x;
			final double y = window.getCenterY() - bounds.y;
			if ((x >= 0) && (y >= 0) && (x < (bounds.width * scale)) && (y < (bounds.height * scale))) {
				dialog.setLocation(bounds.x + (int) (x / scale) - (dialog.getWidth() / 2),
						bounds.y + (int) (y / scale) - (dialog.getHeight() / 2));
				return;
			}
		}
	}
}
