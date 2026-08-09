package com.stockadvisor.realtimeworker.kis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;

/**
 * KIS 인증은 두 가지가 따로 있습니다:
 *  - REST access token (/oauth2/tokenP): 시세 조회 같은 일반 REST 호출에 씀. 24시간 유효,
 *    발급 빈도 제한 있어서 캐싱함. stock-advisor(TS)의 kis.ts getAccessToken()과 동일한 로직.
 *  - 웹소켓 approval_key (/oauth2/Approval): 실시간 시세 구독할 때만 씀. REST 토큰과는
 *    완전히 별개의 값이고, 요청 바디 필드명도 다름("appsecret"이 아니라 "secretkey").
 */
@Service
public class KisAuthService {

    private final KisProperties props;
    private final RestClient restClient;
    private final ObjectMapper mapper = new ObjectMapper();

    private volatile String cachedAccessToken;
    private volatile Instant accessTokenExpiresAt = Instant.EPOCH;
    private volatile String cachedApprovalKey;

    public KisAuthService(KisProperties props) {
        this.props = props;
        this.restClient = RestClient.builder().baseUrl(baseUrl()).build();
    }

    public String baseUrl() {
        return "virtual".equals(props.getEnv())
                ? "https://openapivts.koreainvestment.com:29443"
                : "https://openapi.koreainvestment.com:9443";
    }

    public synchronized String getAccessToken() {
        if (cachedAccessToken != null && Instant.now().isBefore(accessTokenExpiresAt)) {
            return cachedAccessToken;
        }

        String body = """
                {"grant_type":"client_credentials","appkey":"%s","appsecret":"%s"}
                """.formatted(props.getAppKey(), props.getAppSecret());

        String res = restClient.post()
                .uri("/oauth2/tokenP")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = mapper.readTree(res);
            cachedAccessToken = json.get("access_token").asText();
            long expiresIn = json.has("expires_in") ? json.get("expires_in").asLong() : 86400;
            accessTokenExpiresAt = Instant.now().plusSeconds(Math.max(60, expiresIn - 60));
            return cachedAccessToken;
        } catch (Exception e) {
            throw new IllegalStateException("KIS 토큰 발급 실패: " + res, e);
        }
    }

    public synchronized String getApprovalKey() {
        if (cachedApprovalKey != null) {
            return cachedApprovalKey;
        }

        String body = """
                {"grant_type":"client_credentials","appkey":"%s","secretkey":"%s"}
                """.formatted(props.getAppKey(), props.getAppSecret());

        String res = restClient.post()
                .uri("/oauth2/Approval")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        try {
            JsonNode json = mapper.readTree(res);
            cachedApprovalKey = json.get("approval_key").asText();
            return cachedApprovalKey;
        } catch (Exception e) {
            throw new IllegalStateException("KIS 웹소켓 승인키 발급 실패: " + res, e);
        }
    }
}
