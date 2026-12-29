package com.dentistry.inventory.internal;

import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    List<StockMovement> findBySupplyIdOrderByIdDesc(long supplyId, Limit limit);
}
