package com.stockadvisor.realtimeworker.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 브라우저(Next.js 프론트)가 붙는 웹소켓 엔드포인트(/ws/prices)의 핸들러.
 * KIS 쪽 체결 틱이 처리될 때마다 RealtimeUpdateService가 이 핸들러의
 * broadcast()를 호출해서, 연결된 모든 브라우저에 같은 메시지를 그대로 뿌립니다.
 * 브라우저별로 다른 데이터를 보내는 게 아니라 전체 브로드캐스트라 지금 규모
 * (혼자 쓰는 로컬 앱)에는 충분히 단순합니다.
 */
@Component
public class PriceBroadcastHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(PriceBroadcastHandler.class);

    private final Set<WebSocketSession> sessions = new CopyOnWriteArraySet<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        log.info("브라우저 연결됨 ({}). 현재 연결 수: {}", session.getId(), sessions.size());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
        log.info("브라우저 연결 종료 ({}). 현재 연결 수: {}", session.getId(), sessions.size());
    }

    public void broadcast(String json) {
        if (sessions.isEmpty()) return;
        TextMessage message = new TextMessage(json);
        for (WebSocketSession session : sessions) {
            try {
                if (session.isOpen()) {
                    session.sendMessage(message);
                }
            } catch (IOException e) {
                log.warn("브라우저({})로 전송 실패: {}", session.getId(), e.getMessage());
            }
        }
    }
}
