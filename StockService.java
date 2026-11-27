package com.retailmanagement.service;

import com.retailmanagement.entity.*;
import com.retailmanagement.enums.MovementType;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.exception.InsufficientStockException;
import com.retailmanagement.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ONLY place where inventory quantities change.
 * Concurrency: callers lock the inventory row (SELECT ... FOR UPDATE) before changing it, so two simultaneous
 * sales of the last unit serialise and the second one fails cleanly. The DB CHECK (quantity >= 0) is a final guard.
 * Every change writes a StockMovement row in the same transaction.
 */
@Service
@RequiredArgsConstructor
public class StockService {
    private final InventoryRepository inventory;
    private final StockMovementRepository movements;
    private final UserRepository users;
    private final NotificationService notifications;

    /** Locks (creating it first if needed) the inventory row for a product at a branch. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Inventory lock(Long productId, Long branchId) {
        // Check first so the common path never takes INSERT IGNORE's shared lock (avoids deadlocks between concurrent sales).
        if (!inventory.existsByProductIdAndBranchId(productId, branchId)) inventory.ensureRow(productId, branchId);
        return inventory.lockRow(productId, branchId).orElseThrow(() -> ApiException.notFound("Inventory record"));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Inventory apply(Inventory inv, int delta, MovementType type, String refType, Long refId, Long userId, String remarks) {
        int prev = inv.getQuantity();
        int next = prev + delta;
        if (next < 0) throw new InsufficientStockException(inv.getProduct().getName(), prev, -delta);
        if (delta == 0) return inv;
        inv.setQuantity(next);
        inventory.save(inv);
        StockMovement m = new StockMovement();
        m.setProduct(inv.getProduct()); m.setBranch(inv.getBranch());
        m.setPreviousQuantity(prev); m.setChangedQuantity(delta); m.setNewQuantity(next);
        m.setMovementType(type); m.setReferenceType(refType); m.setReferenceId(refId);
        m.setUser(users.getReferenceById(userId)); m.setRemarks(remarks);
        movements.save(m);
        notifications.checkStock(inv.getProduct(), inv.getBranch(), next);
        return inv;
    }

    @Transactional
    public Inventory change(Long productId, Long branchId, int delta, MovementType type, String refType, Long refId, Long userId, String remarks) {
        return apply(lock(productId, branchId), delta, type, refType, refId, userId, remarks);
    }
}
