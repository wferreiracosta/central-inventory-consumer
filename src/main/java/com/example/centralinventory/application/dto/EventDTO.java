package com.example.centralinventory.application.dto;

import com.example.centralinventory.domain.model.enums.OperationEnum;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record EventDTO(
        @NotBlank @JsonDeserialize(using = SkuDeserializer.class) String sku,
        @NotNull @PositiveOrZero Long quantity,
        @NotNull OperationEnum operation
) {
}
