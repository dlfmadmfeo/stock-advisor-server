package com.stockadvisor.realtimeworker.web;

import com.stockadvisor.realtimeworker.kis.KisProperties;
import com.stockadvisor.realtimeworker.kis.KisWebSocketClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 간단한 헬스체크용 — 브라우저에서 http://localhost:8081/status 로 확인 가능. */
@RestController
public class StatusController {

    private final KisProperties props;
    private final KisWebSocketClient wsClient;

    public StatusController(KisProperties props, KisWebSocketClient wsClient) {
        this.props = props;
        this.wsClient = wsClient;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "env", props.getEnv(),
                // yml 기본값이 아니라 지금 실제로 구독 중인 목록(동적 추가/삭제 반영됨)
                "watchlist", wsClient.getSubscribedTickers()
        );
    }
}
