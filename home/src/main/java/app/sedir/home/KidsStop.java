package app.sedir.home;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Child mode's stop screen (time's up, bedtime, today's limit), split out of MainActivity. */
final class KidsStop {
    private final MainActivity home;
    KidsStop(MainActivity home) { this.home = home; }

    View view;

    /** Says why the screen is going off, gives the parent a PIN key for thirty more minutes, then turns the screen off. */
    void show(String why) {
        if (Lock.stopReason(home) == null) return;
        if (view != null) { home.ui.removeCallbacks(lockSleep); home.ui.postDelayed(lockSleep, 20_000); return; }   // woken again: off again
        if (home.tube != null) home.tube.leaveHome();
        LinearLayout v = new LinearLayout(home);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundColor(0xF2070708);
        v.setClickable(true);
        TextView t = Ui.text(home, Ui.head, 64, Ui.INK);
        t.setGravity(Gravity.CENTER);
        final boolean session = Lock.STOP_SESSION.equals(why);
        t.setText(session ? L.t("Süre doldu", "Time's up") : Lock.STOP_BED.equals(why) ? L.t("Uyku vakti", "Time for bed") : L.t("Bugünlük bu kadar", "That's all for today"));
        v.addView(t);
        TextView s = Ui.text(home, Ui.sans500, 26, Ui.INK_DIM);
        s.setGravity(Gravity.CENTER);
        s.setText(session ? L.t("Verilen izleme süresi bitti. Ekran birazdan kapanacak.", "The watching time you were given is over. The screen will turn off in a moment.")
                : Lock.STOP_BED.equals(why) ? L.t("Ekran birazdan kapanacak. İyi geceler!", "The screen will turn off in a moment. Good night!")
                : L.t("Bugünkü ekran süresi doldu. Ekran birazdan kapanacak.", "Today's screen time is up. The screen will turn off in a moment."));
        s.setPadding(0, Ui.px(18), 0, Ui.px(48));
        v.addView(s);
        View more = home.todayChip(session ? L.t("Ebeveyn: 15 dakika daha (PIN)", "Parent: 15 more minutes (PIN)") : L.t("Ebeveyn: 30 dakika daha (PIN)", "Parent: 30 more minutes (PIN)"),
                x -> Lock.ask(home, session ? L.t("15 dakika daha", "15 more minutes") : L.t("30 dakika daha", "30 more minutes"), () -> {
            if (session) Lock.extendSession(home, 15);
            else if (Lock.STOP_BED.equals(why)) Lock.passBedtime(home, 30); else Lock.addExtra(home, 30);
            close();
        }, null));
        more.setOnKeyListener((x, code, e) -> code == KeyEvent.KEYCODE_BACK);   // Back does not dismiss it
        v.addView(more);
        if (session) {   // the parent takes the TV back: no more time limit
            View end = home.todayChip(L.t("Ebeveyn: süreyi bitir (PIN)", "Parent: end the timer (PIN)"), x -> Lock.ask(home, L.t("Süreyi bitir", "End the timer"), () -> {
                Lock.endSession(home);
                close();
            }, null));
            end.setOnKeyListener((x, code, e) -> code == KeyEvent.KEYCODE_BACK);
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-2, -2);
            el.topMargin = Ui.px(16);
            v.addView(end, el);
        }
        view = v;
        home.root.addView(v, new FrameLayout.LayoutParams(-1, -1));
        home.main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);   // nothing behind it can be reached
        more.requestFocus();
        home.ui.postDelayed(lockSleep, 20_000);
    }

    private final Runnable lockSleep = this::sleepNow;

    private void sleepNow() { if (view != null && Lock.stopReason(home) != null) Lock.sleep(home); }

    void close() {
        home.ui.removeCallbacks(lockSleep);
        if (view != null) home.root.removeView(view);
        view = null;
        home.main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (home.tube != null) home.tube.backHome();
        home.focusBack();
    }
}
