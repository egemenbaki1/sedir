package app.sedir.home;

/** When the "Still watching?" prompt is due; plain Java so it runs in unit tests. */
final class IdleRule {
    private IdleRule() { }

    /**
     * At night it asks even while a video plays: falling asleep in front of one is the point. In the daytime it asks
     * only when the user turned that on, and never while sound or video plays.
     */
    static boolean due(boolean night, boolean allDay, boolean playing, long idleMs, int minutes) {
        if (!night && (!allDay || playing)) return false;
        return idleMs >= minutes * 60_000L;
    }

    /** After a minute without a key, and while no sound plays, the moving background draws half as often. */
    static final long CALM_MS = 60_000L;

    static boolean calm(long idleMs, boolean sound) { return !sound && idleMs >= CALM_MS; }

    static final String STILL = "still_min";

    /** Home motion (scenes, loops, particles) stops after this long without a key; never while sound plays; 0 = never. */
    static boolean still(long idleMs, int minutes, boolean sound) {
        return minutes > 0 && !sound && idleMs >= minutes * 60_000L;
    }
}
