package com.retailmanagement.dto;

import com.retailmanagement.entity.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class InventoryDto {
    private InventoryDto() { }

    public record AdjustRequest(@NotNull Long productId,
                                @NotBlank @Pattern(regexp = "ADD|REDUCE|SET|DAMAGE|EXPIRED", message = "Type must be ADD, REDUCE, SET, DAMAGE or EXPIRED") String type,
                                @NotNull @Min(0) Integer quantity,
                                @Size(max = 300) String remarks) { }

    public record Row(Long productId, String productName, String sku, String categoryName, String unit, int quantity, int minStock,
                      String stockStatus, BigDecimal unitCost, BigDecimal costValue, BigDecimal retailValue, Long branchId, String branchName) {
        public static Row from(Inventory i) {
            Product p = i.getProduct();
            String st = i.getQuantity() <= 0 ? "OUT" : i.getQuantity() <= p.getMinStock() ? "LOW" : "OK";
            BigDecimal q = BigDecimal.valueOf(i.getQuantity());
            return new Row(p.getId(), p.getName(), p.getSku(), p.getCategory().getName(), p.getUnit(), i.getQuantity(), p.getMinStock(), st,
                    p.getPurchasePrice(), p.getPurchasePrice().multiply(q), p.getSellingPrice().multiply(q), i.getBranch().getId(), i.getBranch().getName());
        }
    }

    public record MovementResponse(Long id, Long productId, String productName, String sku, String branchName, int previousQuantity,
                                   int changedQuantity, int newQuantity, String movementType, String referenceType, Long referenceId,
                                   String username, String remarks, LocalDateTime createdAt) {
        public static MovementResponse from(StockMovement m) {
            return new MovementResponse(m.getId(), m.getProduct().getId(), m.getProduct().getName(), m.getProduct().getSku(), m.getBranch().getName(),
                    m.getPreviousQuantity(), m.getChangedQuantity(), m.getNewQuantity(), m.getMovementType().name(), m.getReferenceType(),
                    m.getReferenceId(), m.getUser().getUsername(), m.getRemarks(), m.getCreatedAt());
        }
    }

    public record TransferItem(@NotNull Long productId, @NotNull @Min(1) Integer quantity) { }
    public record TransferRequest(@NotNull Long fromBranchId, @NotNull Long toBranchId,
                                  @NotEmpty List<@Valid TransferItem> items, @Size(max = 300) String remarks) { }
    public record TransferResponse(Long id, String transferNo, String fromBranch, String toBranch, String status, String createdBy,
                                   String remarks, LocalDateTime createdAt, List<String> items) {
        public static TransferResponse from(StockTransfer t) {
            return new TransferResponse(t.getId(), t.getTransferNo(), t.getFromBranch().getName(), t.getToBranch().getName(), t.getStatus(),
                    t.getCreatedBy().getUsername(), t.getRemarks(), t.getCreatedAt(),
                    t.getItems().stream().map(i -> i.getProduct().getName() + " x" + i.getQuantity()).toList());
        }
    }

    public record Valuation(long distinctProducts, long totalUnits, BigDecimal costValue, BigDecimal retailValue) { }
}
