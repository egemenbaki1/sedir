package app.sedir.home;

/** Draft values never touch the live preferences until the final confirmation. */
final class SetupDraft {
    static final String DONE = "setup_finished";
    final int originalTheme, originalWall;
    int step, theme, wall;

    SetupDraft(int savedTheme, int savedWall) {
        originalTheme = theme = savedTheme;
        originalWall = wall = savedWall;
    }

    void changeTheme(int direction, int count) {
        if (count < 2) return;
        theme = (theme + direction + count) % count;
        wall = theme == originalTheme ? originalWall : -1;
    }

    void changeWall(int direction, int photos, boolean personal) {
        int count = 1 + photos + (personal ? 1 : 0);
        int position = wall == MainActivity.CUSTOM_INDEX ? count - 1 : wall + 1;
        int next = (position + direction + count) % count;
        wall = next > photos ? MainActivity.CUSTOM_INDEX : next - 1;
    }
}
