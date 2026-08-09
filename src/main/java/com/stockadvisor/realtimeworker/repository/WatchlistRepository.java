package com.stockadvisor.realtimeworker.repository;

import com.stockadvisor.realtimeworker.entity.WatchlistEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WatchlistRepository extends JpaRepository<WatchlistEntity, String> {
}
