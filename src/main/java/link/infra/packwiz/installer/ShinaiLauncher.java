package link.infra.packwiz.installer;

import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import javax.swing.JOptionPane;

/** Entry point for the distribution JAR, including launches through the bootstrap. */
public final class ShinaiLauncher {
	private ShinaiLauncher() {}

	public static void main(String[] args) throws Exception {
		try {
			start(args);
		} catch (Exception | LinkageError failure) {
			if (!GraphicsEnvironment.isHeadless() && Arrays.stream(args).noneMatch(
					arg -> "--no-gui".equals(arg) || "-g".equals(arg) || "--help".equals(arg) || "-h".equals(arg))) {
				try {
					EventQueue.invokeAndWait(() -> JOptionPane.showMessageDialog(null,
							"ランチャーを起動できませんでした。\n\n" + failure,
							"Shinkai Launcher", JOptionPane.ERROR_MESSAGE));
				} catch (Exception | LinkageError dialogFailure) {
					failure.addSuppressed(dialogFailure);
				}
				failure.printStackTrace(System.err);
				System.exit(1);
			}
			throw failure;
		}
	}

	private static void start(String[] args) throws Exception {
		if (args.length == 0) {
			Path jar = Paths.get(ShinaiLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			String instance = System.getProperty("shinkai.instanceDir");
			Path folder = instance != null ? Paths.get(instance)
					: Files.isDirectory(jar) ? Paths.get("").toAbsolutePath() : jar.getParent();
			args = new String[] {"--pack-folder", folder.toString(), SignedPack.LATEST_URL};
		}
		new Main(args);
	}
}
