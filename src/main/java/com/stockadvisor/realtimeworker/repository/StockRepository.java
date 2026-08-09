package com.stockadvisor.realtimeworker.repository;

import com.stockadvisor.realtimeworker.entity.StockEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockRepository extends JpaRepository<StockEntity, String> {
}
