package com.stockadvisor.realtimeworker.repository;

import com.stockadvisor.realtimeworker.entity.WatchlistEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface WatchlistRepository extends JpaRepository<WatchlistEntity, String> {

    // 같은 종목을 여러 유저가 담을 수 있어, 구독 목록은 중복을 제거한 ticker로 만든다.
    @Query("select distinct w.ticker from WatchlistEntity w")
    List<String> findDistinctTickers();
}
