package com.stockadvisor.realtimeworker;

import com.stockadvisor.realtimeworker.entity.WatchlistEntity;
import com.stockadvisor.realtimeworker.kis.KisProperties;
import com.stockadvisor.realtimeworker.kis.KisWebSocketClient;
import com.stockadvisor.realtimeworker.repository.WatchlistRepository;
import com.stockadvisor.realtimeworker.service.BarHistoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;

@SpringBootApplication
@EnableConfigurationProperties(KisProperties.class)
public class RealtimeWorkerApplication {

    private static final Logger log = LoggerFactory.getLogger(RealtimeWorkerApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(RealtimeWorkerApplication.class, args);
    }

    /**
     * 앱이 뜨면: 1) 관심종목 목록을 DB(Watchlist 테이블 — 화면에서 추가/삭제하는
     * 그 테이블)에서 읽어오고, 2) 그 종목들의 일봉/주봉 히스토리를 REST로 미리
     * 받아두고(웹소켓 틱이 오자마자 지표 계산이 가능하도록), 3) 그다음에
     * 웹소켓을 연결하고 구독합니다. 순서가 바뀌면(웹소켓 먼저 붙으면) 초반
     * 틱 몇 개는 히스토리가 없어서 그냥 버려집니다.
     *
     * DB에 관심종목이 하나도 없으면(맨 처음 실행) application.yml의
     * kis.watchlist 기본값을 대신 쓰고, 그걸 그대로 DB에도 저장해서 다음부턴
     * DB가 기준이 되게 합니다.
     */
    @Bean
    CommandLineRunner startup(
            KisProperties props,
            BarHistoryService barHistoryService,
            KisWebSocketClient wsClient,
            WatchlistRepository watchlistRepository
    ) {
        return args -> {
            if (props.getAppKey() == null || props.getAppKey().isBlank()) {
                log.error("KIS_APP_KEY / KIS_APP_SECRET이 설정되지 않았어요. 환경 변수를 확인하세요.");
                return;
            }

            List<String> watchlist = watchlistRepository.findAll().stream()
                    .map(WatchlistEntity::getTicker)
                    .toList();

            if (watchlist.isEmpty()) {
                log.info("DB에 관심종목이 없어서 application.yml 기본값으로 초기화합니다.");
                watchlist = props.getWatchlist();
                for (String ticker : watchlist) {
                    watchlistRepository.save(new WatchlistEntity(ticker));
                }
            }

            log.info("관심종목 {}개 일봉/주봉 히스토리 시딩 시작...", watchlist.size());
            for (String ticker : watchlist) {
                try {
                    barHistoryService.seed(ticker);
                    log.info("  [완료] {} 히스토리 로드", ticker);
                } catch (Exception e) {
                    log.error("  [실패] {} 히스토리 로드: {}", ticker, e.getMessage());
                }
                Thread.sleep(250);
            }

            wsClient.seedInitialWatchlist(watchlist);

            log.info("KIS 웹소켓 연결 시도...");
            wsClient.connect();
        };
    }
}
