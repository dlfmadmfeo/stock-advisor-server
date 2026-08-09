package com.stockadvisor.realtimeworker.web;

import com.stockadvisor.realtimeworker.entity.WatchlistEntity;
import com.stockadvisor.realtimeworker.kis.KisWebSocketClient;
import com.stockadvisor.realtimeworker.repository.WatchlistRepository;
import com.stockadvisor.realtimeworker.service.BarHistoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

/**
 * stock-advisor(Next.js)의 /api/watchlist 라우트가 서버-사이드에서 호출하는
 * 내부 API입니다. 브라우저가 여기 직접 붙는 게 아니라 Next.js를 거쳐서
 * 오기 때문에 CORS 설정은 따로 안 뒀어요 (필요해지면 추가하면 됨).
 */
@RestController
@RequestMapping("/watchlist")
public class WatchlistController {

    private static final Logger log = LoggerFactory.getLogger(WatchlistController.class);

    private final KisWebSocketClient wsClient;
    private final BarHistoryService barHistoryService;
    private final WatchlistRepository watchlistRepository;

    public WatchlistController(KisWebSocketClient wsClient, BarHistoryService barHistoryService, WatchlistRepository watchlistRepository) {
        this.wsClient = wsClient;
        this.barHistoryService = barHistoryService;
        this.watchlistRepository = watchlistRepository;
    }

    @GetMapping
    public Set<String> list() {
        return wsClient.getSubscribedTickers();
    }

    @PostMapping("/{ticker}")
    public ResponseEntity<Map<String, Object>> add(@PathVariable String ticker) {
        if (wsClient.isSubscribed(ticker)) {
            return ResponseEntity.ok(Map.of("ok", true, "message", "이미 구독 중이에요."));
        }
        if (wsClient.getSubscribedTickers().size() >= KisWebSocketClient.MAX_SUBSCRIPTIONS) {
            return ResponseEntity.status(409).body(Map.of(
                    "ok", false,
                    "message", "실시간 구독 한도(" + KisWebSocketClient.MAX_SUBSCRIPTIONS + "개)를 초과했어요."
            ));
        }

        try {
            // 틱이 오자마자 지표 계산이 가능하도록 먼저 히스토리를 채워둠.
            // 여기서 실패하면(존재하지 않는 티커 등) 구독 자체를 안 하고 에러로 응답.
            barHistoryService.seed(ticker);
        } catch (Exception e) {
            log.error("{} 히스토리 시딩 실패", ticker, e);
            return ResponseEntity.status(400).body(Map.of(
                    "ok", false,
                    "message", "종목 히스토리 조회에 실패했어요 (존재하지 않는 종목코드일 수 있어요): " + e.getMessage()
            ));
        }

        boolean ok = wsClient.subscribe(ticker);
        if (!ok) {
            return ResponseEntity.status(409).body(Map.of("ok", false, "message", "구독 한도를 초과했어요."));
        }

        watchlistRepository.save(new WatchlistEntity(ticker));
        log.info("관심종목 추가: {}", ticker);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @DeleteMapping("/{ticker}")
    public ResponseEntity<Map<String, Object>> remove(@PathVariable String ticker) {
        wsClient.unsubscribe(ticker);
        watchlistRepository.deleteById(ticker);
        log.info("관심종목 삭제: {}", ticker);
        return ResponseEntity.ok(Map.of("ok", true));
    }
}
