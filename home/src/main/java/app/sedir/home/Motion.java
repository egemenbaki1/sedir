package app.sedir.home;

import android.animation.ValueAnimator;
import android.view.animation.PathInterpolator;

/** Ortak hareket eğrileri. Android'de animasyonlar kapatılmışsa (erişilebilirlik) sürekli hareketler durur. */
final class Motion {
    private Motion() { }

    /** Güçlü ease-out: giriş, dolma, sayaç. */
    static final PathInterpolator OUT = new PathInterpolator(0.23f, 1f, 0.32f, 1f);
    /** Güçlü ease-in-out: ekranda yer değiştiren ibre. */
    static final PathInterpolator IN_OUT = new PathInterpolator(0.77f, 0f, 0.175f, 1f);

    static boolean on() { return ValueAnimator.areAnimatorsEnabled(); }

    /** Set by the home after a minute without a key (never while sound plays): looping scenes draw half as often. */
    static volatile boolean calm;

    /** The delay to a looping scene's next frame; its motion follows the clock, so only the frame rate drops. */
    static long frameMs(long base) { return calm ? base * 2 : base; }
}
