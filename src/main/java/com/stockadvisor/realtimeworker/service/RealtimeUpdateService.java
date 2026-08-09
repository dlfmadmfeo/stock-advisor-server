package com.stockadvisor.realtimeworker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockadvisor.realtimeworker.indicator.Bar;
import com.stockadvisor.realtimeworker.indicator.IndicatorCalculator;
import com.stockadvisor.realtimeworker.indicator.Screener;
import com.stockadvisor.realtimeworker.repository.StockRepository;
import com.stockadvisor.realtimeworker.web.PriceBroadcastHandler;
import com.stockadvisor.realtimeworker.web.dto.PriceUpdateMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 체결 틱 하나가 들어올 때마다 호출됩니다. DB의 다른 필드(name/sector/cap/per 등,
 * refresh-universe 배치가 채우는 값들)는 건드리지 않고, 실시간으로 재계산 가능한
 * 필드(가격/등락률/골든크로스/거래량비율/RSI/52주고저/스크리너 통과 여부)만 갱신한
 * 뒤, 같은 값을 연결된 브라우저들한테도 웹소켓으로 바로 브로드캐스트합니다.
 */
@Service
public class RealtimeUpdateService {

    private static final Logger log = LoggerFactory.getLogger(RealtimeUpdateService.class);

    private final BarHistoryService barHistoryService;
    private final StockRepository stockRepository;
    private final PriceBroadcastHandler priceBroadcastHandler;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RealtimeUpdateService(
            BarHistoryService barHistoryService,
            StockRepository stockRepository,
            PriceBroadcastHandler priceBroadcastHandler
    ) {
        this.barHistoryService = barHistoryService;
        this.stockRepository = stockRepository;
        this.priceBroadcastHandler = priceBroadcastHandler;
    }

    public void onTick(String ticker, double price, long cumulativeVolume) {
        barHistoryService.updateTodayFromTick(ticker, price, cumulativeVolume);

        List<Bar> dailyBars = barHistoryService.getDailyBarsWithToday(ticker);
        List<Bar> weeklyBars = barHistoryService.getWeeklyBars(ticker);

        IndicatorCalculator.ScreenerInputs inputs = IndicatorCalculator.computeScreenerInputs(dailyBars, weeklyBars);
        if (inputs == null) {
            // 히스토리가 아직 부족하면(시딩 실패, 신규상장 등) 이번 틱은 스킵
            return;
        }

        int screenerScoreValue = Screener.score(inputs);
        boolean screenerOk = screenerScoreValue >= 3;

        stockRepository.findById(ticker).ifPresentOrElse(stock -> {
            stock.setPrice((int) Math.round(inputs.price()));
            stock.setChg(inputs.chg());
            stock.setMa5over20(inputs.ma5over20());
            stock.setVolRatio(inputs.volRatio());
            stock.setRsi(inputs.rsi());
            stock.setHi((int) Math.round(inputs.hi()));
            stock.setLo((int) Math.round(inputs.lo()));
            stock.setScreenerOk(screenerOk);
            stock.setScreenerScore(screenerScoreValue);
            stock.setUpdatedAt(LocalDateTime.now());
            stockRepository.save(stock);

            broadcast(ticker, inputs, screenerOk);
        }, () -> log.warn("DB에 없는 종목({}) 틱이 들어왔어요 — 먼저 refresh-universe 배치로 유니버스에 추가해야 반영돼요.", ticker));
    }

    private void broadcast(String ticker, IndicatorCalculator.ScreenerInputs inputs, boolean screenerOk) {
        try {
            PriceUpdateMessage message = new PriceUpdateMessage(
                    ticker,
                    inputs.price(),
                    inputs.chg(),
                    inputs.ma5over20(),
                    inputs.volRatio(),
                    inputs.rsi(),
                    (int) Math.round(inputs.hi()),
                    (int) Math.round(inputs.lo()),
                    screenerOk
            );
            priceBroadcastHandler.broadcast(objectMapper.writeValueAsString(message));
        } catch (Exception e) {
            log.warn("브라우저 브로드캐스트 메시지 직렬화 실패: {}", e.getMessage());
        }
    }
}
