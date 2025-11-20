# Inventory Central Consumer

O Inventory Central Consumer é um microsserviço responsável por consumir mensagens Kafka enviadas pelo produtor
inventory-central-producer e atualizar o estoque dos produtos no banco de dados de acordo com a operação recebida.

## Visão Geral

Este serviço faz parte do ecossistema de integração entre sistemas de estoque, onde o inventory-central-producer envia
eventos de alteração de inventário, e o inventory-central-consumer processa essas mensagens, garantindo a consistência
dos dados no banco.

## Fluxo de funcionamento

1. O producer (inventory-central-producer) publica mensagens no tópico Kafka:

```
central-inventory-adjust
```

2. O consumer (inventory-central-consumer) lê as mensagens no formato:

```json
{
  "sku": "3",
  "quantity": 1,
  "operation": "increment"
}

```

3.O consumer realiza as seguintes validações e ações:

- Verifica se o produto informado existe no banco de dados.

- Caso a operação seja "increment", aumenta a quantidade do produto.

- Caso a operação seja "decrement", diminui a quantidade do produto — nunca permitindo que o estoque fique abaixo de
  zero.

- Atualiza o registro do produto no banco de dados.

## Exemplo de Processamento

| Mensagem Recebida                                      | Estoque Atual | Estoque Atual            |
|:-------------------------------------------------------|:--------------|:-------------------------|
| { "sku": 5, "quantity": 2, "operation": "increment" }  | 10            | 12                       | 
| { "sku": 5, "quantity": 3, "operation": "decrement" }  | 10            | 7                        | 
| { "sku": 5, "quantity": 15, "operation": "decrement" } | 10            | 0 (estoque não negativo) |

## Estrutura da Mensagem

| Campo     | Tipo   | Descrição                                                 |
|:----------|:-------|:----------------------------------------------------------|
| sku       | String | Codigo para identificar e controlar produtos internamente |
| quantity  | Long   | Quantidade a ser ajustada                                 |
| operation | String | Tipo de operação: "increment" ou "decrement"              |

## Tecnologias Utilizadas

- Java 17
- Spring Boot
- Spring Kafka
- Spring Data JPA
- H2 Database
- JUnit 5

## Ambiente de Desenvolvimento com Docker

Para facilitar a execução do ambiente de mensageria, o projeto inclui um arquivo `docker-compose.yaml` que sobe os seguintes serviços:

- **Kafka:** O broker de mensagens para a comunicação assíncrona.
- **Kafdrop:** Uma interface web para visualizar e gerenciar o estado do Kafka.

### Como Executar

1.  **Subir os contêineres:**
    Navegue até a raiz do projeto e execute o seguinte comando para iniciar os serviços em background:
    ```bash
    docker-compose up -d
    ```

2.  **Verificar os serviços:**
    - O **Kafka** estará disponível para a aplicação na porta `9092`.
    - Você pode acessar a interface do **Kafdrop** no seu navegador para monitorar os tópicos e mensagens:
      `http://localhost:19000`

3.  **Derrubar os contêineres:**
    Quando terminar de usar, execute o comando abaixo para parar e remover os contêineres:
    ```bash
    docker-compose down
    ```

## Banco de Dados

O projeto utiliza o H2 Database (em memória) para persistir os dados de estoque.
Durante a execução, o console do H2 pode ser acessado em:

```
http://localhost:8080/h2-console
```

## Tópicos Kafka

### Ajuste Estoque

- **Nome:** central-inventory-adjust
- **Descrição:** Tópico responsável por transmitir eventos de ajuste de estoque.

