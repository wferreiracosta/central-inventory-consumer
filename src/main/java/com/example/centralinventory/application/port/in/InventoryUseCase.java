package com.example.centralinventory.application.port.in;

import com.example.centralinventory.application.dto.EventDTO;

public interface InventoryUseCase {

    AdjustmentResult applyEvent(EventDTO event);

}
