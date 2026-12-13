package app.sedir.home;

/**
 * Modüler (the "moduler" skeleton): a screwed-down rack of synth modules at midnight.
 */
final class Moduler {
    private Moduler() { }

    // ------------------------------------------------------------------ the focus cable (pure)
    /**
     * The orange patch cable. Both plugs ride damped springs (k 210, c 22); the cable's sag and its sideways
     * swing are two more springs. The plug's horizontal speed throws the cable the other way, so it swings once
     * and settles. Canvas units; {@link #step} integrates in ≤ 1/120 s sub-steps so 30 and 60 fps look the same.
     */
    static final class Cable {
        /** How far a plug's cable leaves below the jack's centre before it starts to hang. */
        static final float TAIL = 44;
        private static final float K = 210, C = 22, SAG_K = 90, SAG_C = 9, SW_K = 55, SW_C = 3.2f, SW_C_HOME = 9, THROW = 2.2f, LIFT = 260;
        float px, py, sx, sy, sag, swing;
        private float pvx, pvy, ptx, pty, svx, svy, stx, sty, vsag, sagGoal, vswing;
        private boolean moving;

        boolean moving() { return moving; }

        /** Puts both plugs in their jacks at once (first layout, a rebuilt screen). */
        void snap(float srcX, float srcY, float plugX, float plugY, float sagGoal) {
            sx = stx = srcX; sy = sty = srcY; px = ptx = plugX; py = pty = plugY;
            svx = svy = pvx = pvy = 0;
            sag = this.sagGoal = sagGoal; vsag = 0;
            swing = vswing = 0;
            moving = false;
        }

        /** New jacks: the plug is first pushed up out of its jack, then flies and seats on the springs. */
        void aim(float srcX, float srcY, float plugX, float plugY, float sagGoal) {
            stx = srcX; sty = srcY; ptx = plugX; pty = plugY;
            this.sagGoal = sagGoal;
            pvy -= LIFT;
            moving = true;
        }

        /** Advances {@code dt} seconds; returns whether the cable is still moving. */
        boolean step(float dt) {
            if (!moving) return false;
            float left = Math.min(dt, .1f);
            while (left > 1e-6f) {
                float h = Math.min(left, 1 / 120f);
                left -= h;
                pvx += (K * (ptx - px) - C * pvx) * h; pvy += (K * (pty - py) - C * pvy) * h;
                px += pvx * h; py += pvy * h;
                svx += (K * (stx - sx) - C * svx) * h; svy += (K * (sty - sy) - C * svy) * h;
                sx += svx * h; sy += svy * h;
                vsag += (SAG_K * (sagGoal - sag) - SAG_C * vsag) * h;
                sag += vsag * h;
                // once the plug is home the cable swings out only once: more damping
                boolean home = Math.abs(ptx - px) + Math.abs(pty - py) < 2;
                vswing += (-SW_K * swing - (home ? SW_C_HOME : SW_C) * vswing - pvx * THROW) * h;
                swing += vswing * h;
            }
            float rest = Math.abs(ptx - px) + Math.abs(pty - py) + Math.abs(pvx) + Math.abs(pvy)
                    + Math.abs(stx - sx) + Math.abs(sty - sy) + Math.abs(svx) + Math.abs(svy)
                    + Math.abs(swing) + Math.abs(vswing) * .15f + Math.abs(sagGoal - sag) + Math.abs(vsag) * .15f;
            if (rest < 1.2f) snap(stx, sty, ptx, pty, sagGoal);
            return moving;
        }

        /** The cable as one cubic: {x0,y0, c1x,c1y, c2x,c2y, x1,y1}; its low point never goes below {@code floor}. */
        void curve(float[] out, float floor) {
            float y0 = sy + TAIL, y1 = py + TAIL, low = Math.min(floor, Math.max(y0, y1) + sag);
            out[0] = sx; out[1] = y0;
            out[2] = sx + swing * .5f; out[3] = low;
            out[4] = px + swing; out[5] = low;
            out[6] = px; out[7] = y1;
        }
    }

    // ------------------------------------------------------------------ the sequencer (pure)
    /** The scene's own 16-step sequencer: its tempo, the running step, the filter's envelope, the beat light. */
    static final class Seq {
        static final int[] PATTERN = {1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0, 0, 1, 0, 0};
        int step;
        float env, t, bpm = 124;

        /** Day 124 BPM; at night the acid peak, 138. */
        static int bpm(boolean night) { return night ? 138 : 124; }

        /** One step is a sixteenth note. */
        static float stepSeconds(float bpm) { return 60f / bpm / 4f; }

        /** With no music the step LED counts the seconds. */
        static int idleStep(int second) { return ((second % 16) + 16) % 16; }

        /** Moves the clock on; returns whether the step changed. A long frame catches up to a valid step, never a burst. */
        boolean advance(float dt, float bpm) {
            this.bpm = bpm;
            float sd = stepSeconds(bpm);
            t += dt;
            if (t > 4 * sd) t = sd + t % sd;
            boolean changed = false;
            while (t >= sd) {
                t -= sd;
                step = (step + 1) % 16;
                env = PATTERN[step] == 1 ? 1 : .55f;
                changed = true;
            }
            env *= (float) Math.exp(-dt * (bpm > 130 ? 5 : 7));
            return changed;
        }

        /** The filter LED: lit for the first half of every quarter note (about 2 flashes a second). */
        boolean beatLight() { return step % 4 == 0 && t < stepSeconds(bpm) / 2; }

        /**
         * The acid voice on the scope at {@code x} (cycles across the screen already applied): a falling saw with
         * a resonant ring whose pitch follows the cutoff. Between ±(.55 + .55·res)·level.
         */
        static float wave(float x, float cycles, float cut, float res, float level) {
            if (level == 0) return 0;
            float u = x * cycles, f = u - (float) Math.floor(u);
            float saw = 1 - 2 * f;
            float ring = (float) (Math.exp(-f * 4.5) * Math.sin(f * Math.PI * 2 * (3 + cut * 7))) * res;
            return (saw * .55f + ring * .55f) * level;
        }
    }

    // ------------------------------------------------------------------ 7-segment digits (pure)
    static final class Seg {
        static final int A = 1, B = 2, C = 4, D = 8, E = 16, F = 32, G = 64;
        private static final int[] DIGITS = {A | B | C | D | E | F, B | C, A | B | G | E | D, A | B | G | C | D, F | G | B | C,
                A | F | G | C | D, A | F | G | E | D | C, A | B | C, 0x7F, A | B | C | D | F | G};

        /** Lit segments of a digit; 0 for anything else. */
        static int mask(int digit) { return digit >= 0 && digit <= 9 ? DIGITS[digit] : 0; }
    }

    // ------------------------------------------------------------------ weather faders (pure)
    static final class Fader {
        /** A scale {lo, hi} on fives, at least 15° tall, that holds every value. */
        static int[] scale(int[] temps) {
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
            for (int t : temps) { if (t == Integer.MIN_VALUE) continue; min = Math.min(min, t); max = Math.max(max, t); }
            if (min == Integer.MAX_VALUE) return new int[]{0, 15};
            int span = Math.max(15, ceil5(max) - floor5(min));
            int lo = floor5(Math.round(min - (span - (max - min)) / 2f)), hi = lo + span;
            while (hi < max) hi += 5;
            if (lo > min) lo -= 5;
            return new int[]{lo, hi};
        }

        /** The cap's place on the slot: 0 at the top (hi), 1 at the bottom (lo). */
        static float pos(int t, int lo, int hi) { return 1 - Math.max(0, Math.min(1, (t - lo) / (float) (hi - lo))); }

        /** "6°", "-4°", "−4°" → the number; anything else → Integer.MIN_VALUE. */
        static int degrees(String s) {
            if (s == null) return Integer.MIN_VALUE;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[-−]?\\d+").matcher(s);
            if (!m.find()) return Integer.MIN_VALUE;
            return Integer.parseInt(m.group().replace('−', '-'));
        }

        private static int floor5(int v) { return Math.floorDiv(v, 5) * 5; }
        private static int ceil5(int v) { return -Math.floorDiv(-v, 5) * 5; }
    }
}
