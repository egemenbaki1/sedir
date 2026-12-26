package app.sedir.home;

/**
 * The part of the day in words ("öğleden sonra"), as day clocks for people with dementia or memory loss show it:
 * the hour alone does not tell whether 7 is morning or evening, or whether it is time for lunch or for bed.
 */
final class DayPart {
    private DayPart() { }

    static final int MORNING = 0, MIDDAY = 1, AFTERNOON = 2, EVENING = 3, NIGHT = 4;

    /** Morning 05–11, midday 11–14, afternoon 14–18, evening 18–22, night 22–05. */
    static int of(int hour) {
        if (hour >= 5 && hour < 11) return MORNING;
        if (hour >= 11 && hour < 14) return MIDDAY;
        if (hour >= 14 && hour < 18) return AFTERNOON;
        if (hour >= 18 && hour < 22) return EVENING;
        return NIGHT;
    }

    static String name(int part, boolean turkish) {
        switch (part) {
            case MORNING: return turkish ? "sabah" : "morning";
            case MIDDAY: return turkish ? "öğle vakti" : "midday";
            case AFTERNOON: return turkish ? "öğleden sonra" : "afternoon";
            case EVENING: return turkish ? "akşam" : "evening";
            default: return turkish ? "gece" : "night";
        }
    }

    /** In the TV's language: Turkish and English here, others through the translation tables (L.t). */
    static String local(int part) { return L.t(name(part, true), name(part, false)); }

}
