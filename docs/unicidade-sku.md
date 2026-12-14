# Verificação de unicidade do SKU

Antes de iniciar esta versão sobre uma base existente, suspenda as escritas e faça backup. Com uma conexão autorizada, verifique a tabela de produtos.

```sql
SELECT sku, COUNT(*) AS total
FROM products
GROUP BY sku
HAVING COUNT(*) > 1;
```

Se houver resultados, interrompa a atualização e encaminhe as divergências para reconciliação pelo responsável pelo estoque. Não apague nem some linhas automaticamente.

Para uma tabela existente sem restrição e sem duplicatas, aplique a alteração antes de retomar as escritas.

```sql
ALTER TABLE products ADD CONSTRAINT uk_products_sku UNIQUE (sku);
```

Confirme a presença da restrição no catálogo do banco. Em uma base nova, `schema.sql` cria a restrição e o Hibernate valida a estrutura. Para converter dados numéricos antigos, consulte a [migração do SKU](identidade-sku.md).

A recuperação de uma criação simultânea reconhece o SQLState 23505 e o nome da restrição ou do índice gerado pelo H2. Ao mudar de banco, valide essa identificação e o bloqueio de escrita com o driver de destino.

Após a inicialização do JPA e antes dos listeners Kafka, a aplicação exige um índice único sobre a coluna sku isolada. Se faltar o índice, o serviço verifica se há duplicatas e interrompe a inicialização sem alterar os registros.
