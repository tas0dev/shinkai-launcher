package shinkai.bootstrap;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.WindowConstants;

final class BootstrapDisplay implements AutoCloseable {
	private static final Set<String> QUIET = Set.of("--no-gui", "-g", "--help", "-h");
	private final boolean graphical;
	private JDialog progress;

	BootstrapDisplay(boolean graphical) { this.graphical = graphical; }

	static boolean canShow(String[] args) {
		for (String arg : args) if (QUIET.contains(arg)) return false;
		return !GraphicsEnvironment.isHeadless();
	}

	void installing(boolean update) {
		String message = update ? "ランチャーの更新をインストール中…" : "Shinkai Launcher を取得中…";
		System.out.println(message);
		if (!graphical) return;
		onEdt(() -> {
			progress = new JDialog();
			progress.setTitle("Shinkai Launcher");
			progress.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
			progress.setResizable(false);
			JPanel panel = new JPanel(new BorderLayout(0, 12));
			panel.setBorder(BorderFactory.createEmptyBorder(17, 20, 17, 20));
			panel.add(new JLabel(message), BorderLayout.NORTH);
			JProgressBar bar = new JProgressBar();
			bar.setIndeterminate(true);
			bar.setPreferredSize(new Dimension(280, 14));
			bar.getAccessibleContext().setAccessibleName(message);
			panel.add(bar, BorderLayout.CENTER);
			progress.setContentPane(panel);
			progress.pack();
			progress.setLocationRelativeTo(null);
			progress.setVisible(true);
		});
	}

	@Override public void close() {
		if (!graphical) return;
		onEdt(() -> {
			if (progress != null) progress.dispose();
		});
	}

	static void showFailure(Throwable failure) {
		onEdt(() -> JOptionPane.showMessageDialog(null,
				"ランチャーを起動できませんでした。\n\n" + failure,
				"Shinkai Launcher", JOptionPane.ERROR_MESSAGE));
	}

	private static void onEdt(Runnable action) {
		try {
			EventQueue.invokeAndWait(action);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (InvocationTargetException e) {
			System.err.println("Shinkai Bootstrap: could not display the window: " + e.getCause());
		}
	}
}
