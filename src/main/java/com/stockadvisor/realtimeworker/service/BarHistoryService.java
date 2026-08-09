package com.stockadvisor.realtimeworker.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockadvisor.realtimeworker.indicator.Bar;
import com.stockadvisor.realtimeworker.kis.KisRestClient;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 종목별 일봉/주봉 히스토리를 메모리에 캐시해두는 서비스.
 *
 * REST로 받아오는 "확정된" 일봉(오늘 제외)과, 웹소켓 틱으로 계속 갱신되는
 * "오늘의 잠정 봉"을 분리해서 들고 있다가, 지표 계산이 필요할 때 합쳐서
 * 돌려줍니다. 이렇게 나눈 이유는 REST 응답의 마지막 행이 "이미 끝난 하루"인지
 * "아직 진행 중인 오늘"인지 애매해서, 오늘은 항상 웹소켓 틱으로만 만들기로
 * 했기 때문입니다.
 */
@Service
public class BarHistoryService {

    private static final DateTimeFormatter YYYYMMDD = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final KisRestClient kisRestClient;

    private final Map<String, List<Bar>> dailyHistory = new ConcurrentHashMap<>();
    private final Map<String, List<Bar>> weeklyHistory = new ConcurrentHashMap<>();
    private final Map<String, Bar> todayBar = new ConcurrentHashMap<>();

    public BarHistoryService(KisRestClient kisRestClient) {
        this.kisRestClient = kisRestClient;
    }

    public void seed(String ticker) {
        LocalDate today = LocalDate.now();
        LocalDate yesterday = today.minusDays(1);

        dailyHistory.put(ticker, fetchBars(ticker, today.minusDays(140), yesterday, "D"));
        weeklyHistory.put(ticker, fetchBars(ticker, today.minusDays(370), yesterday, "W"));
    }

    private List<Bar> fetchBars(String ticker, LocalDate start, LocalDate end, String periodCode) {
        JsonNode json = kisRestClient.get(
                "/uapi/domestic-stock/v1/quotations/inquire-daily-itemchartprice",
                "FHKST03010100",
                Map.of(
                        "FID_COND_MRKT_DIV_CODE", "J",
                        "FID_INPUT_ISCD", ticker,
                        "FID_INPUT_DATE_1", start.format(YYYYMMDD),
                        "FID_INPUT_DATE_2", end.format(YYYYMMDD),
                        "FID_PERIOD_DIV_CODE", periodCode,
                        "FID_ORG_ADJ_PRC", "0"
                )
        );

        List<Bar> bars = new ArrayList<>();
        JsonNode rows = json.get("output2");
        if (rows == null || !rows.isArray()) return bars;

        for (JsonNode r : rows) {
            double close = r.path("stck_clpr").asDouble(Double.NaN);
            if (Double.isNaN(close) || close <= 0) continue;
            bars.add(new Bar(
                    r.path("stck_bsop_date").asText(),
                    r.path("stck_oprc").asDouble(),
                    r.path("stck_hgpr").asDouble(),
                    r.path("stck_lwpr").asDouble(),
                    close,
                    r.path("acml_vol").asLong()
            ));
        }
        bars.sort(Comparator.comparing(Bar::date));
        return bars;
    }

    /** 웹소켓 체결 틱이 올 때마다 호출 — 오늘의 잠정 봉을 갱신합니다. */
    public void updateTodayFromTick(String ticker, double price, long cumulativeVolume) {
        Bar prev = todayBar.get(ticker);
        double open = prev != null ? prev.open() : price;
        double high = prev != null ? Math.max(prev.high(), price) : price;
        double low = prev != null ? Math.min(prev.low(), price) : price;
        String today = LocalDate.now().format(YYYYMMDD);
        todayBar.put(ticker, new Bar(today, open, high, low, price, cumulativeVolume));
    }

    public List<Bar> getDailyBarsWithToday(String ticker) {
        List<Bar> history = dailyHistory.getOrDefault(ticker, List.of());
        Bar today = todayBar.get(ticker);
        if (today == null) return history;
        List<Bar> combined = new ArrayList<>(history);
        combined.add(today);
        return combined;
    }

    public List<Bar> getWeeklyBars(String ticker) {
        return weeklyHistory.getOrDefault(ticker, List.of());
    }
}
