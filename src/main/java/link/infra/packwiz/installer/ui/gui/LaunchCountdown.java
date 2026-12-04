package link.infra.packwiz.installer.ui.gui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.Color;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/** The launch button's waiting state, driven by the clock rather than timer ticks. */
final class LaunchCountdown {
	private final JButton button;
	private final Clock clock;
	private final JLabel label = new JLabel("", SwingConstants.CENTER);
	private final Timer timer = new Timer(200, event -> refresh());
	private Instant deadline;

	LaunchCountdown(JButton button, Clock clock) {
		this.button = button;
		this.clock = clock;
		label.setFont(PixelStyle.font(label.getFont(), 14f));
		label.setForeground(PixelStyle.CREAM);
		label.setBackground(new Color(28, 30, 28, 235));
		label.setOpaque(true);
		label.setBorder(BorderFactory.createEmptyBorder(2, 5, 3, 5));
		label.getAccessibleContext().setAccessibleName("起動までの残り時間");
		label.setVisible(false);
	}

	JLabel label() { return label; }

	void bindButton(Runnable launch, Runnable showNotice) {
		button.addActionListener(event -> {
			if (refresh()) launch.run();
			else showNotice.run();
		});
	}

	void setDeadline(Instant deadline) {
		this.deadline = deadline;
		if (!refresh()) timer.start();
	}

	private boolean refresh() {
		long seconds = deadline == null ? 0 : secondsRemaining(clock.instant(), deadline);
		boolean waiting = seconds > 0;
		if (waiting != Boolean.TRUE.equals(button.getClientProperty(PixelStyle.LAUNCH_WAITING))) {
			button.putClientProperty(PixelStyle.LAUNCH_WAITING, waiting);
			button.getAccessibleContext().setAccessibleDescription(waiting ? "待機中のお知らせを表示します" : null);
			button.repaint();
		}
		if (waiting) label.setText(format(seconds));
		label.setVisible(waiting);
		if (!waiting) {
			deadline = null;
			stop();
		}
		return !waiting;
	}

	void stop() { timer.stop(); }

	static long secondsRemaining(Instant now, Instant deadline) {
		Duration remaining = Duration.between(now, deadline);
		return remaining.isNegative() ? 0 : remaining.getSeconds() + (remaining.getNano() > 0 ? 1 : 0);
	}

	private static String format(long seconds) {
		String time = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600 % 24, seconds / 60 % 60, seconds % 60);
		long days = seconds / 86400;
		return days == 0 ? time : days + "日 " + time;
	}
}
