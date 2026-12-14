# Central Inventory Consumer

O consumer aplica os ajustes de estoque do tópico Kafka `central-inventory-adjust` com Spring Boot, Spring Kafka e JPA. O grupo padrão é `central-inventory-group`. Cada ajuste atualiza o H2 em uma transação. A confirmação do offset ocorre separadamente e uma reentrega pode repetir o efeito.

## Testar com JDK 17 e Maven

Na raiz do consumer, confira o Java usado pelo Maven e execute a suíte.

```sh
mvn -version
mvn clean test
```

Os testes usam Kafka embarcado e H2 isolado. O teste de reinício usa um arquivo temporário. Não é preciso iniciar Docker ou o producer. O [workflow do GitHub Actions](.github/workflows/maven.yml) executa a suíte em Ubuntu com Temurin 17 em pushes e pull requests. O resultado local não comprova a execução remota. Confira o job `test` em Actions.

## Executar os dois serviços localmente

Antes de usar um H2 existente com SKU numérico, siga a [migração offline e o plano de reversão](docs/identidade-sku.md). A inicialização bloqueia o esquema antigo.

Use um ambiente de desenvolvimento isolado, com portas 9092, 19000, 8080 e 8081 livres. Os dois projetos definem contêineres com os mesmos nomes e portas. Suba **apenas o Compose do consumer**, que prepara os dois tópicos com uma partição cada. O Compose do producer prepara apenas o tópico de ajustes.

### 1. Iniciar o broker

Na raiz do consumer, com Docker Compose disponível, execute os comandos abaixo.

```sh
docker compose config --quiet
docker compose up -d
docker compose ps -a
docker compose exec kafka kafka-topics --bootstrap-server kafka:29092 --list
```

Confirme que `kafka` está saudável, `kafka-init` terminou com código 0 e a lista inclui `central-inventory-adjust` e `central-inventory-adjust-error`. Em caso de falha, consulte `docker compose logs kafka kafka-init`. O broker atende as aplicações em `localhost:9092` e o [Kafdrop](http://localhost:19000) permite conferir chaves, partições e offsets.

### 2. Iniciar o consumer e o producer

No terminal do consumer, use o perfil padrão `local`. O comando abaixo habilita o console H2 apenas para a demonstração e limita o servidor HTTP à interface local.

```sh
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.h2.console.enabled=true"
```

O consumer usa a porta 8081. Para executar com o console desligado, use apenas `mvn spring-boot:run`. Aguarde a atribuição da partição ao consumer antes de publicar. Em outro terminal, na raiz de `central-inventory-producer`, execute `mvn spring-boot:run` e aguarde o servidor na porta 8080.

### 3. Publicar e consultar o saldo

Abra o [console H2 do consumer](http://127.0.0.1:8081/h2-console) habilitado no passo anterior. No perfil local padrão, informe a URL JDBC `jdbc:h2:file:./data/central-inventory`, usuário `sa` e senha vazia. Se tiver alterado a conexão, use os valores configurados. Consulte a tabela diretamente.

```sql
SELECT sku, quantity FROM products WHERE sku = '123';
```

Comece sem produto 123 e sem ajustes pendentes em um banco de demonstração. Se já houver dados, use outro SKU livre em todos os passos. O H2 local persiste após reinício. Não apague saldos para repetir o exemplo.

Em um terceiro terminal PowerShell, defina o endereço do producer e envie uma requisição por vez. Após cada envio, aguarde `result=APPLIED` no consumer e repita a consulta SQL antes de continuar.

```powershell
$url = 'http://localhost:8080/api/inventory/adjust'
Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' -Body '{"sku":"123","quantity":5,"operation":"create"}'
Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' -Body '{"sku":"123","quantity":2,"operation":"increment"}'
Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' -Body '{"sku":"123","quantity":3,"operation":"decrement"}'
```

| Operação | Chave Kafka literal | Quantidade | Saldo esperado |
|---|---|---:|---:|
| create | `123` | 5 | 5 |
| increment | `123` | 2 | 7 |
| decrement | `123` | 3 | 4 |

Confira no Kafdrop os três registros com a mesma chave e partição, em offsets crescentes. O teste `InventoryConsumerIntegrationTest` reproduz o JSON, a chave e o header do producer com Kafka embarcado e verifica os três saldos. Ele não chama HTTP.

O SKU é texto literal obrigatório. `123`, `00123` e `A12` têm saldos distintos. O consumer também lê inteiros JSON legados. A quantidade deve ser inteira e não negativa. O decremento tem piso zero. Uma soma fora do limite de `Long` falha sem alterar o saldo.

## Diagnosticar uma publicação sem ajuste

1. HTTP 202 com `sent=true` confirma a publicação no Kafka. Verifique a aplicação no banco. Se houver timeout, a publicação ainda pode ocorrer. Não reenvie às cegas.
2. Localize a chave no Kafdrop e compare tópico, partição e offset com os logs do consumer. Confira o atraso do grupo com `docker compose exec kafka kafka-consumer-groups --bootstrap-server kafka:29092 --describe --group central-inventory-group`.
3. `DUPLICATE_CREATE` indica criação repetida. `SKU_NOT_FOUND` indica ajuste sem produto. Ambos preservam o saldo. `attempt=FAILED` indica falha em uma tentativa. `ISOLATED` indica confirmação no tópico de erro.
4. Confira os headers de origem do registro isolado, os ajustes posteriores e o saldo atual. Reconcilie possíveis duplicatas e corrija a causa antes de qualquer compensação autorizada. Replay automático é proibido. Consulte o [guia de recuperação](docs/recuperacao-kafka.md).

Encerre os serviços com Ctrl+C e use `docker compose stop` na raiz do consumer para parar o ambiente preservando os contêineres. Antes de migrar ou restaurar uma base, consulte [persistência e offsets](docs/persistencia-local.md) e [unicidade de SKU](docs/unicidade-sku.md).
