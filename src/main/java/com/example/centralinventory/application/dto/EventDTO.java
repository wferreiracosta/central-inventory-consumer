package com.example.centralinventory.application.dto;

import com.example.centralinventory.domain.model.enums.OperationEnum;
import jakarta.validation.constraints.NotNull;

public record EventDTO(
        @NotNull Long sku,
        @NotNull Long quantity,
        @NotNull OperationEnum operation
) {
}
