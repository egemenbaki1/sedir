package app.sedir.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Pure-Java verification of Theme Engine v2 Stage 1c transitions, fallback tint, and Format 2 runtime gating.
 */
public class Stage1cTest {

    @Test public void panelTransitionsRespectMotionBudgetModes() {
        ThemePack p = new ThemePack();
        p.transitions = new ThemePack.Transitions();
        p.transitions.panel = "scale";
        p.transitions.curve = "overshoot-soft";
        p.transitions.durationMs = 300;
        p.transitions.staggerMs = 32;

        PanelTransitions.Resolved full = PanelTransitions.resolve(p, MotionBudget.Mode.FULL);
        assertEquals("scale", full.panel);
        assertEquals(300, full.durationMs);
        assertEquals(32, full.staggerMs);
        assertEquals("overshoot-soft", full.curve);

        PanelTransitions.Resolved red = PanelTransitions.resolve(p, MotionBudget.Mode.REDUCED);
        assertEquals("fade", red.panel);
        assertEquals(0, red.staggerMs);
        assertTrue(red.durationMs <= 150);

        PanelTransitions.Resolved off = PanelTransitions.resolve(p, MotionBudget.Mode.OFF);
        assertEquals("instant", off.panel);
        assertEquals(0, off.durationMs);
        assertEquals(0, off.staggerMs);
    }

    @Test public void themeWithoutTransitionsKeepsInstantPanels() {
        ThemePack p = new ThemePack(); // every format-1 theme: no transitions block
        PanelTransitions.Resolved r = PanelTransitions.resolve(p, MotionBudget.Mode.FULL);
        assertEquals("instant", r.panel);
        assertEquals(0, r.durationMs);
        assertEquals(0, r.staggerMs);
        assertEquals("instant", PanelTransitions.resolve(null, MotionBudget.Mode.FULL).panel);
    }

    @Test public void staggerIsCapped() {
        assertEquals(8, PanelTransitions.MAX_STAGGER_STEPS);
    }

    @Test public void staggerDelayNeverExceeds300ms() {
        assertEquals(300, PanelTransitions.MAX_TOTAL_STAGGER_MS);
        // the theme maximum (80 ms a step) would reach 640 ms on the 8th cell without the total cap
        int worst = ThemePack.MAX_STAGGER_MS;
        for (int i = 0; i < 40; i++) {
            assertTrue(PanelTransitions.staggerDelay(i, worst) <= 300);
        }
        assertEquals(0, PanelTransitions.staggerDelay(0, worst));
        assertEquals(80, PanelTransitions.staggerDelay(1, worst));
        assertEquals(300, PanelTransitions.staggerDelay(4, worst));
        assertEquals(300, PanelTransitions.staggerDelay(25, worst));
        // a short stagger keeps its even steps, and still stops growing after MAX_STAGGER_STEPS
        assertEquals(32 * 3, PanelTransitions.staggerDelay(3, 32));
        assertEquals(32 * 8, PanelTransitions.staggerDelay(8, 32));
        assertEquals(32 * 8, PanelTransitions.staggerDelay(20, 32));
        // no stagger, or a bad index, means no delay
        assertEquals(0, PanelTransitions.staggerDelay(5, 0));
        assertEquals(0, PanelTransitions.staggerDelay(-1, 32));
    }

    @Test public void fallbackTintMatrixDesaturatesUniformly() {
        float[] mat = PackIcons.computeFallbackTintMatrix(0.32f, 0xFFE2BC6C);
        assertEquals(20, mat.length);
        float row0 = mat[0] + mat[1] + mat[2];
        assertTrue(row0 > 0.90f && row0 <= 1.01f);
        float row2 = mat[10] + mat[11] + mat[12];
        assertTrue(row0 > row2); // warm gold accent lifts red slightly above blue
    }

    @Test public void format2RuntimeIsNowEnabled() throws Exception {
        assertTrue(ThemePack.FORMAT_2_RUNTIME);
        ThemePack p = ThemePack.parse("{\"format\":2,\"id\":\"v2ok\",\"name\":{\"tr\":\"V2\"},\"skeleton\":\"sakin\",\"micro\":{\"clock\":\"tick-glow\"}}", f -> true);
        assertEquals(2, p.format);
        assertEquals("tick-glow", p.micro.clock);
    }
}
