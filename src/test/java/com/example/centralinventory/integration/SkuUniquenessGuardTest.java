package com.example.centralinventory.integration;

import com.example.centralinventory.infrastructure.adapter.out.persistence.SkuUniquenessGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SkuUniquenessGuardTest {

    private final SingleConnectionDataSource database = new SingleConnectionDataSource("jdbc:h2:mem:", true);
    private final JdbcTemplate jdbc = new JdbcTemplate(database);
    private final SkuUniquenessGuard guard = new SkuUniquenessGuard(jdbc);

    @AfterEach
    void close() {
        database.destroy();
    }

    @Test
    void blocksLegacyDuplicatesWithoutDeletingRows() {
        jdbc.execute("create table products (sku bigint, quantity bigint, unique(sku, quantity))");
        jdbc.update("insert into products values (1, 10), (1, 20)");

        assertThatThrownBy(guard::afterSingletonsInstantiated)
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Duplicate SKUs");
        assertThat(jdbc.queryForObject("select count(*) from products", Long.class)).isEqualTo(2);
    }

    @Test
    void requiresAUniqueIndexOnSkuAlone() {
        jdbc.execute("create table products (sku bigint, quantity bigint)");
        assertThatThrownBy(guard::afterSingletonsInstantiated)
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Missing unique SKU index");

        jdbc.execute("alter table products add constraint uk_products_sku unique(sku)");
        assertThatCode(guard::afterSingletonsInstantiated).doesNotThrowAnyException();
    }
}
