-- Run offline only after reconciling legacy SKUs and backing up the database.
ALTER TABLE products ALTER COLUMN sku SET DATA TYPE VARCHAR;
ALTER TABLE products ALTER COLUMN sku SET NOT NULL;
