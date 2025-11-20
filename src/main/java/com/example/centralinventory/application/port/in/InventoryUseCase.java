package com.example.centralinventory.application.port.in;

import com.example.centralinventory.application.dto.EventDTO;

public interface InventoryUseCase {

    void applyEvent(EventDTO event);

}
