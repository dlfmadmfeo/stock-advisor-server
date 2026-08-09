package com.stockadvisor.realtimeworker.config;

import com.stockadvisor.realtimeworker.web.PriceBroadcastHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 브라우저가 붙을 웹소켓 엔드포인트(/ws/prices)를 등록합니다. 개발 편의를 위해
 * 모든 Origin을 허용해뒀는데(setAllowedOrigins("*")), 나중에 배포하게 되면
 * 프론트 도메인만 허용하도록 좁혀야 해요.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final PriceBroadcastHandler priceBroadcastHandler;

    public WebSocketConfig(PriceBroadcastHandler priceBroadcastHandler) {
        this.priceBroadcastHandler = priceBroadcastHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(priceBroadcastHandler, "/ws/prices")
                .setAllowedOrigins("*");
    }
}
