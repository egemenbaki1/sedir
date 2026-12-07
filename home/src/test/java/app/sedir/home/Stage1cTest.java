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
