package com.stockadvisor.realtimeworker.kis;

import com.stockadvisor.realtimeworker.service.RealtimeUpdateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * KIS 실시간 웹소켓 클라이언트. 국내주식 실시간 체결가(H0STCNT0)만 구독합니다
 * (호가/체결통보는 지금 스크리너 계산에 안 쓰여서 뺐어요 — 그만큼 구독 슬롯도
 * 아낄 수 있고요, 세션당 40개 안팎 제한이 있어서).
 *
 * 관심종목 추가/삭제 화면이 생기면서, 시작할 때 한 번만 구독하는 게 아니라
 * 앱이 떠있는 동안에도 subscribe()/unsubscribe()로 구독 목록을 동적으로
 * 바꿀 수 있게 했습니다. 구독 상태는 이 클래스가 메모리에 들고 있는
 * subscribedTickers가 유일한 진실이고, DB(Watchlist 테이블)는 "재시작하면
 * 뭘 다시 구독해야 하는지"를 위한 영속 저장소일 뿐입니다.
 *
 * 미검증 항목 (이 세션은 네트워크가 막혀 있어서 실제로 못 붙여봤어요):
 *  - 모의투자(virtual) 포트 번호(31000)는 REST 포트(29443) 패턴을 유추한 값이라
 *    확인이 필요해요. 실전(real) 포트 21000은 KIS 공식 예제에서 확인된 값입니다.
 *  - PINGPONG 처리(그대로 에코)는 공식 예제 로직을 그대로 옮겼지만 실측은 못 했어요.
 *  - 연결이 끊겼을 때 자동 재연결 로직은 아직 없어요 (v1이라 일단 껐다 켜면
 *    다시 붙는 정도).
 *  - unsubscribe(tr_type "2")는 KIS 문서상의 스펙대로 만들었지만 실제 응답은
 *    아직 실측 못 했어요 — 안 먹으면 최소한 서버 쪽 구독 목록에서는 빠지니
 *    화면에는 안 뜨지만, KIS가 계속 데이터를 보내고 있을 가능성은 있어요.
 */
@Component
public class KisWebSocketClient extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(KisWebSocketClient.class);
    private static final String CONTRACT_TR_ID = "H0STCNT0"; // 실시간 국내주식 체결가

    /** KIS 웹소켓 세션당 구독 가능한 종목 수 한도 (공식 문서 기준 대략치). */
    public static final int MAX_SUBSCRIPTIONS = 40;

    private final KisProperties props;
    private final KisAuthService authService;
    private final RealtimeUpdateService realtimeUpdateService;

    private final Set<String> subscribedTickers = new CopyOnWriteArraySet<>();

    private WebSocketSession session;

    public KisWebSocketClient(KisProperties props, KisAuthService authService, RealtimeUpdateService realtimeUpdateService) {
        this.props = props;
        this.authService = authService;
        this.realtimeUpdateService = realtimeUpdateService;
    }

    /**
     * connect() 호출 전에 미리 구독시켜둘 초기 종목 목록을 등록합니다.
     * (RealtimeWorkerApplication이 DB에서 읽어온 관심종목을 여기에 넣어줍니다.)
     */
    public void seedInitialWatchlist(Iterable<String> tickers) {
        for (String t : tickers) subscribedTickers.add(t);
    }

    public Set<String> getSubscribedTickers() {
        return Collections.unmodifiableSet(subscribedTickers);
    }

    public boolean isSubscribed(String ticker) {
        return subscribedTickers.contains(ticker);
    }

    /**
     * 종목을 실시간 구독 목록에 추가합니다. 이미 연결된 세션이 있으면 그 자리에서
     * 바로 구독 요청을 보내고, 아직 연결 전이면(앱 기동 중) 다음 connect() 때
     * 같이 구독됩니다.
     *
     * @return 추가됐으면 true, 한도(MAX_SUBSCRIPTIONS) 초과로 거절됐으면 false
     */
    public synchronized boolean subscribe(String ticker) {
        if (subscribedTickers.contains(ticker)) return true;
        if (subscribedTickers.size() >= MAX_SUBSCRIPTIONS) {
            log.warn("구독 한도({}) 초과로 {} 구독 거절", MAX_SUBSCRIPTIONS, ticker);
            return false;
        }

        subscribedTickers.add(ticker);

        if (session != null && session.isOpen()) {
            try {
                String approvalKey = authService.getApprovalKey();
                session.sendMessage(new TextMessage(buildSubscribeMessage(approvalKey, ticker, "1")));
                log.info("  구독 요청(동적 추가): {}", ticker);
            } catch (Exception e) {
                log.error("{} 구독 요청 전송 실패", ticker, e);
            }
        }
        return true;
    }

    /** 종목을 실시간 구독 목록에서 뺍니다. 연결돼있으면 해지 요청도 같이 보냅니다. */
    public synchronized void unsubscribe(String ticker) {
        if (!subscribedTickers.remove(ticker)) return;

        if (session != null && session.isOpen()) {
            try {
                String approvalKey = authService.getApprovalKey();
                session.sendMessage(new TextMessage(buildSubscribeMessage(approvalKey, ticker, "2")));
                log.info("  구독 해지 요청: {}", ticker);
            } catch (Exception e) {
                log.error("{} 구독 해지 요청 전송 실패", ticker, e);
            }
        }
    }

    public void connect() {
        try {
            String url = "virtual".equals(props.getEnv())
                    ? "ws://ops.koreainvestment.com:31000/tryitout" // 모의투자 포트 미검증
                    : "ws://ops.koreainvestment.com:21000/tryitout";

            StandardWebSocketClient client = new StandardWebSocketClient();
            this.session = client.execute(this, url).get();
        } catch (Exception e) {
            log.error("KIS 웹소켓 연결 실패", e);
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        log.info("KIS 웹소켓 연결됨. 구독 시작... (관심종목 {}개)", subscribedTickers.size());
        String approvalKey = authService.getApprovalKey();

        for (String ticker : subscribedTickers) {
            session.sendMessage(new TextMessage(buildSubscribeMessage(approvalKey, ticker, "1")));
            log.info("  구독 요청: {}", ticker);
            Thread.sleep(100);
        }
    }

    private String buildSubscribeMessage(String approvalKey, String ticker, String trType) {
        return """
                {
                  "header": {
                    "approval_key": "%s",
                    "custtype": "P",
                    "tr_type": "%s",
                    "content-type": "utf-8"
                  },
                  "body": {
                    "input": {
                      "tr_id": "%s",
                      "tr_key": "%s"
                    }
                  }
                }
                """.formatted(approvalKey, trType, CONTRACT_TR_ID, ticker);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        if (payload.isEmpty()) return;

        char first = payload.charAt(0);
        if (first == '0' || first == '1') {
            handleRealtimeData(payload);
        } else if (payload.contains("PINGPONG")) {
            log.info("PINGPONG 수신 (연결 살아있음)");
            session.sendMessage(new PingMessage(ByteBuffer.wrap(payload.getBytes(StandardCharsets.UTF_8))));
        } else {
            // 구독 성공/실패 등 시스템 JSON 메시지 — 구독이 실제로 받아들여졌는지
            // 확인할 수 있게 info로 남깁니다 (너무 시끄러우면 나중에 debug로 낮춰도 됨)
            log.info("KIS 시스템 메시지: {}", payload);
        }
    }

    private void handleRealtimeData(String payload) {
        // 포맷: {암호화플래그}|{tr_id}|{데이터건수}|{^로 구분된 필드들}
        String[] parts = payload.split("\\|", 4);
        if (parts.length < 4) return;

        String trId = parts[1];
        if (!CONTRACT_TR_ID.equals(trId)) return;

        // KIS 공식 예제(contract_cols)의 필드 순서 기준: [0]=종목코드, [2]=현재가, [13]=누적거래량
        String[] fields = parts[3].split("\\^");
        if (fields.length < 14) return;

        try {
            String ticker = fields[0];
            double price = Double.parseDouble(fields[2]);
            long cumulativeVolume = Long.parseLong(fields[13]);
            log.info("체결 틱: {} {}원 (누적거래량 {})", ticker, price, cumulativeVolume);
            realtimeUpdateService.onTick(ticker, price, cumulativeVolume);
        } catch (NumberFormatException e) {
            log.warn("체결 데이터 파싱 실패: {}", payload);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.error("KIS 웹소켓 전송 오류", exception);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.warn("KIS 웹소켓 연결 종료: {}", status);
    }
}
