package com.stockadvisor.realtimeworker.indicator;

import java.util.List;

/**
 * stock-advisor(Next.js) 쪽 src/lib/indicators.ts를 그대로 자바로 옮긴 버전입니다.
 * 계산 방식이 조금이라도 어긋나면 두 서비스가 같은 종목을 다르게 판정하게 되니,
 * 로직을 바꿀 땐 반드시 두 쪽 다 같이 고쳐야 해요.
 */
public class IndicatorCalculator {

    public static Double sma(List<Double> values, int period) {
        if (values.size() < period) return null;
        List<Double> slice = values.subList(values.size() - period, values.size());
        double sum = 0;
        for (double v : slice) sum += v;
        return sum / period;
    }

    /** Wilder's smoothing 방식의 RSI(14). */
    public static Double rsi14(List<Double> closes) {
        int period = 14;
        if (closes.size() < period + 1) return null;

        double[] changes = new double[closes.size() - 1];
        for (int i = 0; i < changes.length; i++) {
            changes[i] = closes.get(i + 1) - closes.get(i);
        }

        double avgGain = 0;
        double avgLoss = 0;
        for (int i = 0; i < period; i++) {
            double change = changes[i];
            if (change > 0) avgGain += change;
            else avgLoss += Math.abs(change);
        }
        avgGain /= period;
        avgLoss /= period;

        for (int i = period; i < changes.length; i++) {
            double change = changes[i];
            double gain = change > 0 ? change : 0;
            double loss = change < 0 ? Math.abs(change) : 0;
            avgGain = (avgGain * (period - 1) + gain) / period;
            avgLoss = (avgLoss * (period - 1) + loss) / period;
        }

        if (avgLoss == 0) return 100.0;
        double rs = avgGain / avgLoss;
        return Math.round((100 - 100 / (1 + rs)) * 10) / 10.0;
    }

    public static Double volumeRatio(List<Long> volumes, int period) {
        if (volumes.size() < period + 1) return null;
        long today = volumes.get(volumes.size() - 1);
        List<Double> prior = volumes.subList(0, volumes.size() - 1).stream()
                .map(Long::doubleValue)
                .toList();
        Double avg = sma(prior, period);
        if (avg == null || avg == 0) return null;
        return Math.round((today / avg) * 100) / 100.0;
    }

    public static Boolean ma5over20(List<Double> closes) {
        Double ma5 = sma(closes, 5);
        Double ma20 = sma(closes, 20);
        if (ma5 == null || ma20 == null) return null;
        return ma5 > ma20;
    }

    public record ScreenerInputs(
            double price,
            double chg,
            boolean ma5over20,
            double volRatio,
            double rsi,
            double hi,
            double lo
    ) {
    }

    /**
     * dailyBars: 최근 ~140일 일봉(오래된→최신 순). 마지막 원소는 "오늘"이어야 하고,
     * 웹소켓 틱을 반영해서 종가를 실시간 현재가로 바꿔치기한 상태로 넘겨야 합니다.
     * weeklyBars: 52주 고저 계산용 주봉.
     */
    public static ScreenerInputs computeScreenerInputs(List<Bar> dailyBars, List<Bar> weeklyBars) {
        if (dailyBars.size() < 21) return null;

        List<Double> closes = dailyBars.stream().map(Bar::close).toList();
        List<Long> volumes = dailyBars.stream().map(Bar::volume).toList();

        Boolean golden = ma5over20(closes);
        Double volRatioVal = volumeRatio(volumes, 20);
        Double rsiVal = rsi14(closes);
        if (golden == null || volRatioVal == null || rsiVal == null) return null;

        Bar latest = dailyBars.get(dailyBars.size() - 1);
        Bar prev = dailyBars.size() >= 2 ? dailyBars.get(dailyBars.size() - 2) : latest;
        double chg = prev.close() != 0
                ? Math.round(((latest.close() - prev.close()) / prev.close()) * 1000) / 10.0
                : 0;

        List<Bar> hiSource = weeklyBars.isEmpty() ? dailyBars : weeklyBars;
        double hi = hiSource.stream().mapToDouble(Bar::high).max().orElse(latest.close());
        double lo = hiSource.stream().mapToDouble(Bar::low).min().orElse(latest.close());

        return new ScreenerInputs(
                Math.round(latest.close()),
                chg,
                golden,
                volRatioVal,
                rsiVal,
                Math.round(hi),
                Math.round(lo)
        );
    }
}
