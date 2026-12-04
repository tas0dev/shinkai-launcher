package link.infra.packwiz.installer.ui.gui;

import org.junit.Test;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LaunchCountdownTest {
	@Test public void waitsUntilTheDeadlineThenEnablesTheButtonWithoutClickingIt() throws Exception {
		Instant start = Instant.parse("2026-12-04T14:00:00Z");
		AtomicReference<Instant> now = new AtomicReference<>(start);
		Clock clock = new Clock() {
			@Override public Instant instant() { return now.get(); }
			@Override public ZoneId getZone() { return ZoneOffset.UTC; }
			@Override public Clock withZone(ZoneId zone) { return Clock.fixed(now.get(), zone); }
		};
		AtomicInteger launches = new AtomicInteger();
		CountDownLatch unlocked = new CountDownLatch(1);
		AtomicReference<LaunchCountdown> countdown = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			JButton button = new JButton("起動");
			button.addActionListener(event -> launches.incrementAndGet());
			button.addPropertyChangeListener("enabled", event -> {
				if (button.isEnabled()) unlocked.countDown();
			});
			LaunchCountdown active = new LaunchCountdown(button, clock);
			countdown.set(active);
			active.setDeadline(start.plusSeconds(90061));
			assertFalse(button.isEnabled());
			assertEquals("1日 01:01:01", active.label().getText());
			button.doClick(0);
		});
		try {
			assertEquals(0, launches.get());
			now.set(start.plusSeconds(90061));
			assertTrue(unlocked.await(3, TimeUnit.SECONDS));
			SwingUtilities.invokeAndWait(() -> assertFalse(countdown.get().label().isVisible()));
			assertEquals(0, launches.get());
		} finally {
			SwingUtilities.invokeAndWait(() -> countdown.get().stop());
		}
	}

	@Test public void staysEnabledWithoutAFutureDeadlineAndRoundsUpTheLastSecond() throws Exception {
		Instant start = Instant.parse("2026-12-04T14:00:00Z");
		SwingUtilities.invokeAndWait(() -> {
			JButton button = new JButton("起動");
			LaunchCountdown countdown = new LaunchCountdown(button, Clock.fixed(start, ZoneOffset.UTC));
			countdown.setDeadline(null);
			assertTrue(button.isEnabled());
			assertFalse(countdown.label().isVisible());
			countdown.setDeadline(start.minusSeconds(1));
			assertTrue(button.isEnabled());
			assertFalse(countdown.label().isVisible());
		});
		assertEquals(1, LaunchCountdown.secondsRemaining(start, start.plusMillis(100)));
		assertEquals(0, LaunchCountdown.secondsRemaining(start, start));
	}
}
