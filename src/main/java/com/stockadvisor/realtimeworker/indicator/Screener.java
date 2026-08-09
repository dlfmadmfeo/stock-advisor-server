package com.stockadvisor.realtimeworker.indicator;

/**
 * stock-advisor(Next.js) 쪽 src/lib/screener.ts + src/lib/screener-config.ts를
 * 그대로 옮긴 버전.
 *
 * ⚠️ 임계값(THRESHOLDS)과 통과 기준(PASS_THRESHOLD)은 TS의
 * screener-config.ts와 정확히 같은 값이어야 합니다. 언어가 달라서 파일을
 * 직접 공유하진 못하니, TS 쪽 값을 바꾸면 여기도 반드시 같이 바꿔주세요.
 * (실제로 이 프로젝트 초기에 여기 값(거래량비율 1.3, 반등폭 ±20%/15%)이
 * TS 쪽(1.0, ±10%)이랑 몰래 어긋나 있었던 적이 있었습니다 — 값을 상수로
 * 뽑아서 최소한 "어디를 봐야 하는지"는 명확하게 만들어뒀어요.)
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
