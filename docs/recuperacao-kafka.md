# Recuperação de ajustes Kafka

Crie o tópico de erro `central-inventory-adjust-error` com pelo menos tantas partições quanto a origem. Para usar outro nome, defina `INVENTORY_ERROR_TOPIC`. Conceda ao consumer permissão de escrita e restrinja a leitura aos operadores autorizados. O conteúdo pode incluir dados do evento e detalhes de exceções.

O consumer lê o tipo fixo `EventDTO` e ignora o tipo sugerido nos headers. Falhas de desserialização, violações de validação e overflow seguem para isolamento. Falhas transitórias têm até três novas tentativas separadas por um segundo antes do isolamento.

O registro de erro mantém a chave e os bytes originais quando a desserialização falha. Se houve conversão, o valor contém o evento em JSON. Consulte os headers do Spring Kafka `DLT_ORIGINAL_TOPIC`, `DLT_ORIGINAL_PARTITION` e `DLT_ORIGINAL_OFFSET` para identificar a origem.

O consumidor espera a confirmação do broker antes de avançar após uma falha definitiva. Se o envio falhar, volta ao registro afetado. Novas tentativas atrasam os registros seguintes. Quando o isolamento é confirmado, um ajuste posterior pode ser aplicado sem o anterior. Não há transação única entre publicação, banco e offset. A interrupção entre etapas pode gerar duplicatas.

**É proibido o replay automático.** Confira o histórico e o saldo do SKU, verifique possíveis duplicatas pelo tópico, partição e offset de origem, corrija a causa e reconcilie com os ajustes posteriores antes de autorizar qualquer compensação manual.
