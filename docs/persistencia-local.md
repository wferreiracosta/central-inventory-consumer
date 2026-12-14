# Persistência local e reinício

O perfil padrão `local` usa H2 em arquivo. Execute o consumer sempre a partir da mesma raiz para que `jdbc:h2:file:./data/central-inventory` aponte ao mesmo banco. Uma pasta de execução diferente pode abrir uma base vazia mesmo que o grupo Kafka já tenha offsets confirmados. Para fixar o caminho, defina `INVENTORY_DB_URL` com uma URL H2 de arquivo absoluta. As variáveis `INVENTORY_DB_USER` e `INVENTORY_DB_PASSWORD` definem as credenciais, com padrão local `sa` e senha vazia. Mantenha os arquivos e segredos fora do Git.

Use uma única instância por arquivo. O H2 embarcado serve ao desenvolvimento local e não oferece alta disponibilidade. Console H2 e exibição de SQL ficam desligados por padrão. O perfil `test` usa H2 em memória. O teste `InventoryRestartTest` usa o perfil local com um arquivo temporário para conferir o saldo após duas inicializações sem consumir mensagens.

## Backup e restauração

1. Interrompa a publicação, aguarde o processamento pendente e encerre o consumer de forma controlada. Registre os offsets confirmados do grupo por tópico e partição, o instante do corte e os erros pendentes.
2. Com o banco fechado, copie o diretório de dados para armazenamento protegido junto com o registro do corte. Teste a restauração em ambiente isolado.
3. Antes de retomar, confirme a [unicidade do SKU](unicidade-sku.md) e compare os saldos restaurados, o histórico disponível, os eventos isolados e os offsets. O commit do banco e a confirmação do offset são independentes. Offsets adiantados podem omitir ajustes e offsets atrasados podem duplicá-los.
4. Se houver divergência, mantenha o consumo parado até reconciliar cada ajuste com o responsável. Não redefina offsets nem faça replay automático. Consulte o [guia de recuperação](recuperacao-kafka.md).
