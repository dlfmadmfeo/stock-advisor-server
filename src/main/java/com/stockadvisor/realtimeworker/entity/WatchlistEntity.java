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
 * stock-advisor(Next.js/Prisma) 쪽 prisma/schema.prisma의 Watchlist 모델과
 * 같은 MySQL 테이블(stock_advisor.Watchlist)을 매핑합니다. 이 테이블의
 * 스키마는 Prisma가 소유하고 있으니(ddl-auto: none) 여기선 읽기/쓰기만 합니다.
 */
@Entity
@Table(name = "Watchlist")
@Getter
@Setter
@NoArgsConstructor
public class WatchlistEntity {

    @Id
    @Column(name = "ticker", length = 20)
    private String ticker;

    @Column(name = "addedAt", nullable = false)
    private LocalDateTime addedAt;

    public WatchlistEntity(String ticker) {
        this.ticker = ticker;
        this.addedAt = LocalDateTime.now();
    }
}
