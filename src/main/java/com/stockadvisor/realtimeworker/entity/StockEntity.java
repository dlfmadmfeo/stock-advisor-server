package com.stockadvisor.realtimeworker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * stock-advisor(Next.js/Prisma) 쪽 prisma/schema.prisma의 Stock 모델과 같은
 * MySQL 테이블(stock_advisor.Stock)을 매핑합니다. 컬럼명은 Prisma가 만든
 * 그대로(camelCase)라 @Column(name=...)을 정확히 맞춰야 해요 — 스펠링 하나만
 * 틀려도 Hibernate가 컬럼을 못 찾습니다.
 */
@Entity
@Table(name = "Stock")
@Getter
@Setter
@NoArgsConstructor
public class StockEntity {

    @Id
    @Column(name = "ticker", length = 20)
    private String ticker;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "sector", nullable = false)
    private String sector;

    @Column(name = "market", nullable = false)
    private String market;

    @Column(name = "price", nullable = false)
    private Integer price;

    @Column(name = "chg", nullable = false)
    private Double chg;

    @Column(name = "cap", nullable = false)
    private String cap;

    @Column(name = "capEok", nullable = false)
    private Double capEok;

    @Column(name = "per")
    private Double per;

    @Column(name = "hi", nullable = false)
    private Integer hi;

    @Column(name = "lo", nullable = false)
    private Integer lo;

    @Column(name = "ma5over20", nullable = false)
    private Boolean ma5over20;

    @Column(name = "volRatio", nullable = false)
    private Double volRatio;

    @Column(name = "rsi", nullable = false)
    private Double rsi;

    @Column(name = "screenerOk", nullable = false)
    private Boolean screenerOk;

    @Column(name = "screenerScore", nullable = false)
    private Integer screenerScore;

    @Column(name = "updatedAt", nullable = false)
    private LocalDateTime updatedAt;
}
