package com.example.centralinventory.infrastructure.adapter.out.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

@Component
@RequiredArgsConstructor
public class SkuUniquenessGuard implements SmartInitializingSingleton {

    private final JdbcTemplate jdbc;

    // Schema update can silently skip a failed constraint. Check before Kafka starts.
    @Override
    public void afterSingletonsInstantiated() {
        if (!Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) this::hasUniqueSku))) {
            var duplicates = jdbc.queryForList(
                    "select sku from products group by sku having count(*) > 1 fetch first 1 row only");
            throw new IllegalStateException(duplicates.isEmpty()
                    ? "Missing unique SKU index. See docs/unicidade-sku.md"
                    : "Duplicate SKUs found. Reconcile before startup. See docs/unicidade-sku.md");
        }
    }

    private boolean hasUniqueSku(Connection connection) throws SQLException {
        var metadata = connection.getMetaData();
        String table = metadata.storesUpperCaseIdentifiers() ? "PRODUCTS" : "products";
        var indexes = new HashMap<String, List<String>>();
        try (var rows = metadata.getIndexInfo(connection.getCatalog(), connection.getSchema(), table, true, false)) {
            while (rows.next()) {
                String name = rows.getString("INDEX_NAME");
                if (name != null) {
                    indexes.computeIfAbsent(name, key -> new ArrayList<>()).add(rows.getString("COLUMN_NAME"));
                }
            }
        }
        return indexes.values().stream().anyMatch(columns -> columns.size() == 1 && "sku".equalsIgnoreCase(columns.get(0)));
    }
}
