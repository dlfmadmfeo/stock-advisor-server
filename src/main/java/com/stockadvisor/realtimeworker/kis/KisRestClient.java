package com.stockadvisor.realtimeworker.kis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

/**
 * 인증 헤더(Bearer 토큰 + appkey/appsecret/tr_id)를 붙여서 KIS REST GET을 호출하는
 * 공용 헬퍼. stock-advisor(Next.js) 쪽 kis.ts와 마찬가지로 전역 rate limiter를
 * 두고, "초당 거래건수를 초과하였습니다"(EGW00201) 에러가 나면 자동으로
 * 재시도합니다.
 */
@Component
public class KisRestClient {

    private static final Logger log = LoggerFactory.getLogger(KisRestClient.class);

    // 문서상 한도는 초당 20건이지만, 여러 종목을 짧은 간격으로 순회할 때 몰려서
    // EGW00201이 자주 나서 훨씬 보수적으로(초당 6건) 제한합니다.
    private static final int MAX_REQUESTS_PER_SECOND = 6;
    private static final int MAX_RETRIES = 5;

    private final Deque<Long> requestTimestamps = new ArrayDeque<>();

    private final KisProperties props;
    private final KisAuthService authService;
    private final RestClient restClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public KisRestClient(KisProperties props, KisAuthService authService) {
        this.props = props;
        this.authService = authService;
        this.restClient = RestClient.builder().baseUrl(authService.baseUrl()).build();
    }

    public JsonNode get(String path, String trId, Map<String, String> params) {
        StringBuilder query = new StringBuilder();
        params.forEach((k, v) -> {
            if (!query.isEmpty()) query.append('&');
            query.append(k).append('=').append(URLEncoder.encode(v, StandardCharsets.UTF_8));
        });
        String uri = query.isEmpty() ? path : path + "?" + query;

        String res = getWithRetry(uri, trId, path, 0);

        try {
            return mapper.readTree(res);
        } catch (Exception e) {
            throw new IllegalStateException("KIS 응답 파싱 실패 (" + path + "): " + res, e);
        }
    }

    private String getWithRetry(String uri, String trId, String pathForError, int attempt) {
        acquireSlot();
        try {
            return restClient.get()
                    .uri(uri)
                    .header("authorization", "Bearer " + authService.getAccessToken())
                    .header("appkey", props.getAppKey())
                    .header("appsecret", props.getAppSecret())
                    .header("tr_id", trId)
                    .header("custtype", "P")
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            String body = e.getResponseBodyAsString();
            boolean rateLimited = body != null && body.contains("EGW00201");
            if (rateLimited && attempt < MAX_RETRIES) {
                long backoffMs = 400L * (attempt + 1);
                log.warn("KIS 초당 요청 제한 초과, {}ms 뒤 재시도 ({}회차)", backoffMs, attempt + 1);
                sleep(backoffMs);
                return getWithRetry(uri, trId, pathForError, attempt + 1);
            }
            throw new IllegalStateException(
                    "KIS API 호출 실패 (" + e.getStatusCode().value() + ") " + pathForError + ": " + body, e);
        }
    }

    /** 최근 1초 안에 나간 요청이 MAX_REQUESTS_PER_SECOND개 미만일 때까지 대기. */
    private synchronized void acquireSlot() {
        for (;;) {
            long now = System.currentTimeMillis();
            while (!requestTimestamps.isEmpty() && now - requestTimestamps.peekFirst() >= 1000) {
                requestTimestamps.pollFirst();
            }
            if (requestTimestamps.size() < MAX_REQUESTS_PER_SECOND) {
                requestTimestamps.addLast(now);
                return;
            }
            sleep(1000L / MAX_REQUESTS_PER_SECOND);
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
