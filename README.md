# aEconomy

Plugin de multi-economias para servidores **Paper 1.21+**, com banco **SQLite** (modo `WAL` + transações atômicas), cheques à prova de duplicação, menu interativo `/tops` com suporte a rankings externos (como o **aFarm**), visual **Small Caps + degradês MiniMessage**, **PlaceholderAPI** e API pública para outros plugins.

---

## Funcionalidades

- **Múltiplas moedas configuráveis (`config.yml`):** defina quantas moedas quiser (`coins`, `cash`, `tokens`, etc.) com nome, cor, ícone e regra `transferable`.
- **Banco SQLite seguro:** transações tudo-ou-nada para transferências e cheques, com `PRAGMA journal_mode=WAL` e `busy_timeout=5000`.
- **Mensagens 100% customizáveis (`messages.yml`):** suporte a Small Caps (`small-caps.enabled`), degradês `<gradient:#cor1:#cor2>`, hex `&#RRGGBB` e códigos `&`, com merge automático de chaves novas.
- **Menu `/tops` completo:**
  - Menu principal com prévia do Top 3, **seu saldo** e **sua posição atual** em cada moeda.
  - Tela de detalhes (45 slots) com Top 10 em cabeças, porcentagem de fatia do Top 10, **Sua Posição**, botão **Atualizar Ranking** e **Voltar**.
  - **Rankings externos (`ExternalTopProvider`):** exibe automaticamente rankings publicados por outros plugins (ex.: **Farm Top** do [aFarm](https://github.com/airton-web/aFarm)).
- **Sistema de Cheques seguros:**
  - Itens de papel com brilho encantado e código único no PDC (valor e moeda ficam apenas no banco, impedindo falsificação ou duplicação).
  - Jogadores criam cheques do próprio saldo; admins podem criar cheques sem custo com valor fixo (`1B`, `2.5M`) ou porcentagem da soma do Top 10 (`15%`).
  - Feedback sonoro e action bar ao resgatar.
- **Formatação abreviada (`MoneyFormat`):** `1.5K`, `2M`, `3B` ... até `N` (`10^30`), tanto na exibição quanto na entrada de comandos.
- **PlaceholderAPI** e comando **`/aeconomy reload`**.

---

## Requisitos

- **Java:** 21+
- **Servidor:** Paper 1.21+
- **Opcional:** [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) (`softdepend`)

---

## Comandos e Permissões

| Comando | Aliases | Uso | Permissão | Descrição |
| :--- | :--- | :--- | :--- | :--- |
| `/saldo` | `/balance`, `/bal` | `/saldo [moeda]` | — | Mostra todos os saldos ou o saldo de uma moeda. |
| `/saldo enviar` | — | `/saldo enviar <jogador> <moeda> <valor>` | `aeconomy.enviar` | Transfere dinheiro para outro jogador. |
| `/saldo dar` | — | `/saldo dar <jogador> <moeda> <valor>` | `aeconomy.admin` | Adiciona saldo a um jogador. |
| `/saldo remover` | — | `/saldo remover <jogador> <moeda> <valor>` | `aeconomy.admin` | Remove saldo de um jogador. |
| `/saldo setar` | — | `/saldo setar <jogador> <moeda> <valor>` | `aeconomy.admin` | Define o saldo exato de um jogador. |
| `/moneytop` | `/baltop`, `/mt` | `/moneytop [moeda]` | — | Exibe o Top 10 no chat. |
| `/tops` | — | `/tops` | — | Abre o menu gráfico de rankings (moedas + rankings externos). |
| `/cheque criar` | `/cheques` | `/cheque criar <moeda> <valor>` | `aeconomy.cheque` | Cria um cheque usando seu próprio saldo. |
| `/cheque dar` | `/cheques` | `/cheque dar <jogador> <moeda> <valor\|%>` | `aeconomy.admin` | Entrega um cheque sem custo (aceita `%` da soma do Top 10). |
| `/aeconomy` | `/aeco` | `/aeconomy reload` | `aeconomy.admin` | Recarrega `config.yml`, `messages.yml`, moedas e ranking. |

---

## Placeholders (PlaceholderAPI)

| Placeholder | Exemplo / Retorno |
| :--- | :--- |
| `%aeconomy_<moeda>%` | `1500.00` |
| `%aeconomy_<moeda>_short%` | `1.5K` |
| `%aeconomy_<moeda>_short_<0-4>%` | `1.50K` (casas decimais fixas) |
| `%aeconomy_top_<moeda>_<1-10>_name%` | Nome do jogador naquela posição |
| `%aeconomy_top_<moeda>_<1-10>_value%` | Saldo abreviado daquela posição |

---

## API para outros plugins

### 1. Economia (`Economy`)
```java
RegisteredServiceProvider<Economy> registration =
        getServer().getServicesManager().getRegistration(Economy.class);
if (registration != null) {
    Economy economy = registration.getProvider();
    economy.addBalance(player.getUniqueId(), "coins", 100);
}
```

### 2. Rankings extras no `/tops` (`ExternalTopProvider`)
```java
getServer().getServicesManager().register(
        ExternalTopProvider.class, myProvider, this, ServicePriority.Normal);
```

---

## Como compilar

```bash
mvn clean install
```

O JAR gerado ficará em `target/aEconomy.jar` (e `install` disponibiliza a API no repositório Maven local para `aSell` e `aFarm`).
