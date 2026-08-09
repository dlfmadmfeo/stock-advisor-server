package com.stockadvisor.realtimeworker.web.dto;

/**
 * 브라우저로 그대로 브로드캐스트되는 메시지. stock-advisor(Next.js)의
 * LiveQuote 타입(src/stores/use-advisor-store.ts)과 필드를 맞췄습니다 —
 * 여기 필드명을 바꾸면 프론트 파싱 코드도 같이 고쳐야 해요.
 */
public record PriceUpdateMessage(
        String ticker,
        double price,
        double chg,
        boolean ma5over20,
        double volRatio,
        double rsi,
        int hi,
        int lo,
        boolean screenerOk
) {
}
