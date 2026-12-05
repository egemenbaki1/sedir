package app.sedir.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.Calendar;

/** Küçük ay takvimi (iPad pencere öğesi gibi): ay adı, gün başlıkları, bugün vurgu renginde daire. */
final class MonthView extends View {
    private static final String[] MONTHS = {L.t("OCAK", "JANUARY"), L.t("ŞUBAT", "FEBRUARY"), L.t("MART", "MARCH"), L.t("NİSAN", "APRIL"), L.t("MAYIS", "MAY"), L.t("HAZİRAN", "JUNE"), L.t("TEMMUZ", "JULY"), L.t("AĞUSTOS", "AUGUST"), L.t("EYLÜL", "SEPTEMBER"), L.t("EKİM", "OCTOBER"), L.t("KASIM", "NOVEMBER"), L.t("ARALIK", "DECEMBER")};
    private static final String[] WD = L.tr() ? new String[]{"P", "S", "Ç", "P", "C", "C", "P"} : new String[]{"M", "T", "W", "T", "F", "S", "S"};
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG), day = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int lastDay = -1;

    MonthView(Context c) {
        super(c);
        head.setTypeface(Ui.head);
        head.setLetterSpacing(.18f);
        day.setTypeface(Ui.sans600);
        day.setTextAlign(Paint.Align.CENTER);
    }

    /** Gün değiştiyse yeniden çiz. */
    void refresh() {
        int d = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        if (d != lastDay) { lastDay = d; invalidate(); }
    }

    @Override
    protected void onDraw(Canvas c) {
        lastDay = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        float w = getWidth(), h = getHeight();
        Calendar cal = Calendar.getInstance();
        int today = cal.get(Calendar.DAY_OF_MONTH), month = cal.get(Calendar.MONTH);
        int days = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int first = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;   // Pazartesi = 0
        int rows = (first + days + 6) / 7;
        float hs = Math.min(h * .11f, Ui.px(16));
        head.setTextSize(hs);
        head.setColor(Ui.ACCENT);
        c.drawText(MONTHS[month] + " " + Calendar.getInstance().get(Calendar.YEAR), 0, hs, head);
        float top = hs * 2f, cw = w / 7f, ch = (h - top) / (rows + 1);
        day.setTextSize(Math.min(ch * .52f, Ui.px(19)));
        for (int i = 0; i < 7; i++) {
            day.setColor(i >= 5 ? Ui.INK_DIM & 0x99FFFFFF : Ui.INK_DIM);
            c.drawText(WD[i], cw * i + cw / 2, top + ch * .6f, day);
        }
        for (int d = 1; d <= days; d++) {
            int k = first + d - 1, col = k % 7, row = k / 7 + 1;
            float cx = cw * col + cw / 2, cy = top + ch * row + ch * .6f;
            if (d == today) {
                dot.setColor(Ui.ACCENT);
                c.drawCircle(cx, cy - day.getTextSize() * .35f, Math.min(cw, ch) * .46f, dot);
                day.setColor(Ui.DARK);
            } else day.setColor(d < today ? Ui.INK_DIM & 0x80FFFFFF : col >= 5 ? Ui.INK_DIM : Ui.INK);
            c.drawText(String.valueOf(d), cx, cy, day);
        }
    }
}
