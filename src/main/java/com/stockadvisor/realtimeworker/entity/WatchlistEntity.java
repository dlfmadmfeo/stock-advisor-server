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
 * 스키마는 Prisma가 소유하고 있으니(ddl-auto: none) 여기선 읽기만 합니다.
 *
 * PK는 Prisma가 만드는 id(cuid), (userId, ticker)가 유니크다. 이 서버는 유저 정보를
 * 받지 않으므로 초기 구독 목록을 만들 때 읽기만 한다.
 */
@Entity
@Table(name = "Watchlist")
@Getter
@Setter
@NoArgsConstructor
public class WatchlistEntity {

    @Id
    @Column(name = "id", length = 191)
    private String id;

    @Column(name = "userId", length = 191, nullable = false)
    private String userId;

    @Column(name = "ticker", length = 20, nullable = false)
    private String ticker;

    @Column(name = "addedAt", nullable = false)
    private LocalDateTime addedAt;
}
