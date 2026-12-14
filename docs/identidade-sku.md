# Identidade do SKU

O consumer segue o contrato de `OperationRequest`, `EventDTO` e `InventoryProducerAdapter` do producer. O SKU é texto obrigatório, com pelo menos um caractere que não seja espaço em branco. A chave Kafka continua igual ao SKU enviado e o tópico continua `central-inventory-adjust`. Letras, zeros à esquerda, espaços e caixa são preservados. A identificação no banco usa o campo do evento.

Eventos legados com um inteiro JSON continuam aceitos, inclusive sem chave ou header. O inteiro `123` identifica o texto `"123"`. Um valor numérico não carrega informação sobre zeros perdidos. Booleanos, valores fracionários, notação exponencial, objetos e listas falham na desserialização. Eventos inválidos seguem para [recuperação](recuperacao-kafka.md).

## Verificação do leitor textual

`InventoryConsumerIntegrationTest` exercita com Kafka embarcado as três operações para cada chave. Em um banco vazio, ao criar com 5, incrementar em 2 e retirar 3 para cada uma de `123`, `00123` e `A12`, os saldos passam por 5, 7 e 4 em três linhas independentes. A suíte também cobre as três operações legadas numéricas. Kafka garante ordem por partição. Mantenha o particionamento e a chave estáveis durante a coexistência.

## Histórico do leitor numérico antes da mudança

O relatório `docs/contrato/README.md` do producer documenta a antiga conversão para `Long`. Os resultados abaixo servem para identificar riscos em dados históricos.

O ensaio usou o JAR local já disponível do producer, sem confirmação do SHA, o consumer integrado, Kafka embarcado com uma partição e um H2 inicialmente vazio. As nove requisições a `POST /api/inventory/adjust` retornaram HTTP 202 com `sent=true`. Cada série enviou `create` com 5, `increment` com 2 e `decrement` com 3 nessa ordem. O banco foi mantido entre as séries.

| Chave | Offsets na partição 0 | Saldo de 123 após create | Após increment | Após decrement |
|---|---|---:|---:|---:|
| `123` | 0, 1, 2 | 5 | 7 | 4 |
| `00123` | 3, 4, 5 | 4 | 6 | 3 |
| `A12` | 6, 7, 8 | 3 | 3 | 3 |

A criação de `00123` foi ignorada e os dois ajustes atingiram a linha de `123`. As três mensagens de `A12` foram isoladas no tópico de erro. Ao final havia uma única linha, com saldo 3. O ensaio com uma partição não comprova ordenação entre chaves em tópicos com várias partições.

## Migração offline do H2

Em uma base vazia, [schema.sql](../src/main/resources/schema.sql) cria a tabela com SKU textual e índice único. A validação do Hibernate bloqueia uma coluna numérica antes do consumo. O serviço não converte automaticamente dados antigos.

1. Suspenda publicações e escritas, registre offsets e erros pendentes e faça [backup com o banco fechado](persistencia-local.md). Ensaie o procedimento em uma cópia isolada antes de alterar qualquer base autorizada.
2. Verifique [unicidade](unicidade-sku.md), campos nulos e o catálogo. Compare todas as grafias históricas, chaves e falhas com fontes confiáveis. Nenhum histórico ou catálogo real foi consultado neste diagnóstico. Se houver saldo combinado ou identidade ambígua, bloqueie a migração e reconcilie cada ajuste com Catálogo e Estoque. Não adivinhe zeros, não divida saldos automaticamente e não reproduza eventos isolados às cegas.
3. Apenas se a representação decimal corresponder à identidade confirmada de cada linha, execute [sku-text-h2.sql](../src/main/resources/migration/sku-text-h2.sql) na conexão H2 de manutenção. O script converte a coluna existente e exige valores não nulos. Para grafias divergentes, planeje uma migração específica com o mapeamento autorizado. O DDL do H2 pode confirmar mudanças parciais.
4. Confira identificadores, quantidades por SKU e a restrição `uk_products_sku`. Inicie o consumer compatível antes de liberar publicações. Verifique os offsets e os registros antigos e novos. `InventoryRestartTest` comprova bloqueio de base numérica, conversão explícita e preservação do saldo de `123` ao criar `00123` e `A12`.

## Reversão

Em caso de falha antes da retomada, mantenha as escritas suspensas e restaure a cópia com os offsets correspondentes. Se novos ajustes já tiverem chegado, preserve o leitor textual e reconcilie primeiro as mudanças desde o backup. Não converta a coluna de volta para números nem reinstale o leitor antigo enquanto existirem identidades textuais ou eventos incompatíveis. O rollback de uma transação de estoque após escrita é verificado por `InventoryConcurrencyTest`.
