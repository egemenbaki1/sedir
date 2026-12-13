package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Pure-Java verification of Theme Engine v2 Stage 1b performance budget and reduced-effects rules.
 */
public class Stage1bMotionTest {

    @Test public void computeModePrecedenceNeverUsesApiLevel() {
        assertEquals(MotionBudget.Mode.FULL, MotionBudget.computeMode(false, false, false, false));
        assertEquals(MotionBudget.Mode.REDUCED, MotionBudget.computeMode(true, false, false, false));
        assertEquals(MotionBudget.Mode.REDUCED, MotionBudget.computeMode(false, false, true, false));
        assertEquals(MotionBudget.Mode.REDUCED, MotionBudget.computeMode(false, false, false, true));
        assertEquals(MotionBudget.Mode.OFF, MotionBudget.computeMode(true, true, true, true));
        assertEquals(MotionBudget.Mode.OFF, MotionBudget.computeMode(false, true, false, false));
    }

    @Test public void effectiveParticleCountRespectsBudget() {
        assertEquals(24, MotionBudget.effectiveParticleCount(24, MotionBudget.Mode.FULL));
        assertEquals(40, MotionBudget.effectiveParticleCount(99, MotionBudget.Mode.FULL));
        assertEquals(12, MotionBudget.effectiveParticleCount(24, MotionBudget.Mode.REDUCED));
        assertEquals(16, MotionBudget.effectiveParticleCount(40, MotionBudget.Mode.REDUCED));
        assertEquals(1, MotionBudget.effectiveParticleCount(1, MotionBudget.Mode.REDUCED));
        assertEquals(0, MotionBudget.effectiveParticleCount(24, MotionBudget.Mode.OFF));
        assertEquals(0, MotionBudget.effectiveParticleCount(0, MotionBudget.Mode.FULL));
    }

    @Test public void jankWatcherLatchesOneWayAfterSustainedSlowFrames() {
        MotionBudget.JankWatcher w = new MotionBudget.JankWatcher();
        long t = 0L;
        w.resetResumeWindow(t);

        // Initial 1.5s settle window ignores slow frames right after launch/resume.
        for (int i = 0; i < 45; i++) {
            t += 40_000_000L; // 40ms
            assertFalse(w.onFrame(t));
        }
        // Reset when fast frames appear before 2s sustained slow window finishes.
        for (int i = 0; i < 20; i++) {
            t += 33_000_000L; // 0.66s slow (< 2s)
            assertFalse(w.onFrame(t));
        }
        t += 16_000_000L; // fast frame clears slow streak
        assertFalse(w.onFrame(t));

        // Sustained >= 2s of >24ms frames latches true.
        boolean latched = false;
        for (int i = 0; i < 80 && !latched; i++) {
            t += 30_000_000L;
            latched = w.onFrame(t);
        }
        assertTrue("sustained >24ms frames for >=2s should latch reduced mode", latched);
    }

    @Test public void jankWatcherIgnoresResumeGap() {
        MotionBudget.JankWatcher w = new MotionBudget.JankWatcher();
        long t = 2_000_000_000L;
        w.resetResumeWindow(0L);
        t += 30_000_000L;
        assertFalse(w.onFrame(t));
        // >250ms sleep/pause gap resets streak instead of counting toward jank.
        t += 500_000_000L;
        assertFalse(w.onFrame(t));
    }
}
