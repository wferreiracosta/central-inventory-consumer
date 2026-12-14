package com.example.centralinventory.integration;

import com.example.centralinventory.Application;
import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.port.in.InventoryUseCase;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;

import static com.example.centralinventory.domain.model.enums.OperationEnum.CREATE;
import static org.assertj.core.api.Assertions.assertThat;

class InventoryRestartTest {

    @Test
    void retainsStockAcrossLocalRestartsWithoutReplayingKafka(@TempDir Path directory) {
        String url = "jdbc:h2:file:" + directory.resolve("inventory").toAbsolutePath();
        try (var first = start(url)) {
            first.getBean(InventoryUseCase.class).applyEvent(new EventDTO(123L, 5L, CREATE));
        }
        assertThat(directory.resolve("inventory.mv.db")).isRegularFile();
        try (var second = start(url)) {
            var products = second.getBean(ProductRepository.class);
            assertThat(products.findBySku(123).orElseThrow().getQuantity()).isEqualTo(5);
        }
    }

    private ConfigurableApplicationContext start(String url) {
        return new SpringApplicationBuilder(Application.class)
                .web(WebApplicationType.NONE)
                .run("--spring.profiles.active=local", "--INVENTORY_DB_URL=" + url,
                        "--spring.kafka.listener.auto-startup=false",
                        "--spring.kafka.admin.auto-create=false");
    }
}
