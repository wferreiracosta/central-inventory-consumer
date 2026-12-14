package com.example.centralinventory.application.dto;

import com.example.centralinventory.domain.model.enums.OperationEnum;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record EventDTO(
        @NotNull Long sku,
        @NotNull @PositiveOrZero Long quantity,
        @NotNull OperationEnum operation
) {
}
