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
	@Test public void showsTheNoticeWhenClickedBeforeTheDeadlineAndLaunchesOnlyAfterASecondClick() throws Exception {
		Instant start = Instant.parse("2026-12-04T14:00:00Z");
		AtomicReference<Instant> now = new AtomicReference<>(start);
		Clock clock = new Clock() {
			@Override public Instant instant() { return now.get(); }
			@Override public ZoneId getZone() { return ZoneOffset.UTC; }
			@Override public Clock withZone(ZoneId zone) { return Clock.fixed(now.get(), zone); }
		};
		AtomicInteger launches = new AtomicInteger();
		AtomicInteger notices = new AtomicInteger();
		CountDownLatch unlocked = new CountDownLatch(1);
		AtomicReference<LaunchCountdown> countdown = new AtomicReference<>();
		AtomicReference<JButton> launchButton = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			JButton button = new JButton("起動");
			launchButton.set(button);
			button.addPropertyChangeListener(PixelStyle.LAUNCH_WAITING, event -> {
				if (Boolean.FALSE.equals(event.getNewValue())) unlocked.countDown();
			});
			LaunchCountdown active = new LaunchCountdown(button, clock);
			countdown.set(active);
			active.bindButton(launches::incrementAndGet, notices::incrementAndGet);
			active.setDeadline(start.plusSeconds(90061));
			assertEquals(Boolean.TRUE, button.getClientProperty(PixelStyle.LAUNCH_WAITING));
			assertEquals("1日 01:01:01", active.label().getText());
			button.doClick(0);
		});
		try {
			assertEquals(0, launches.get());
			assertEquals(1, notices.get());
			now.set(start.plusSeconds(90061));
			assertTrue(unlocked.await(3, TimeUnit.SECONDS));
			SwingUtilities.invokeAndWait(() -> assertFalse(countdown.get().label().isVisible()));
			assertEquals(0, launches.get());
			SwingUtilities.invokeAndWait(() -> launchButton.get().doClick(0));
			assertEquals(1, launches.get());
			assertEquals(1, notices.get());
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
