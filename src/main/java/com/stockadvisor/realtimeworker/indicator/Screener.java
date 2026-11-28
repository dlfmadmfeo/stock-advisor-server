package com.stockadvisor.realtimeworker.indicator;

/**
 * stock-advisor(Next.js) 쪽 src/lib/screener.ts + src/lib/screener-config.ts를
 * 그대로 옮긴 버전.
 *
 * 주의: 임계값과 통과 기준(PASS_THRESHOLD)은 TS의 screener-config.ts와 같아야 한다.
 * 파일을 공유할 수 없으므로 TS 쪽 값을 바꾸면 여기도 함께 바꾼다.
 */
public class Screener {

    // stock-advisor/src/lib/screener-config.ts의 SCREENER_THRESHOLDS와 동일해야 함
    private static final double VOLUME_RATIO_MIN = 1.0;
    private static final double REBOUND_FROM_LOW_RATIO = 1.1;
    private static final double REBOUND_FROM_HIGH_RATIO = 0.9;
    private static final double RSI_MIN = 30;
    private static final double RSI_MAX = 70;

    // stock-advisor/src/lib/screener-config.ts의 SCREENER_PASS_THRESHOLD와 동일해야 함
    private static final int PASS_THRESHOLD = 3;

    public static boolean passes(IndicatorCalculator.ScreenerInputs s) {
        return score(s) >= PASS_THRESHOLD;
    }

    public static int score(IndicatorCalculator.ScreenerInputs s) {
        int count = 0;
        if (s.ma5over20()) count++;
        if (s.volRatio() >= VOLUME_RATIO_MIN) count++;
        boolean recovered = s.price() >= s.lo() * REBOUND_FROM_LOW_RATIO
                || s.price() >= s.hi() * REBOUND_FROM_HIGH_RATIO;
        if (recovered) count++;
        if (s.rsi() >= RSI_MIN && s.rsi() <= RSI_MAX) count++;
        return count;
    }
}
