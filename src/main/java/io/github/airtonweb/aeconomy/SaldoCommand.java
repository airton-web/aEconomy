package io.github.airtonweb.aeconomy;

import io.github.airtonweb.aeconomy.api.Economy;
import io.github.airtonweb.aeconomy.api.MoneyFormat;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public class SaldoCommand implements CommandExecutor, TabCompleter {

    // Todos os subcomandos que existem
    private static final List<String> SUBCOMMANDS = List.of("enviar", "dar", "remover", "setar");

    private final Economy economy;
    private final CurrencyRegistry registry;

    // Construtor: recebe a economia e a lista de moedas
    public SaldoCommand(Economy economy, CurrencyRegistry registry) {
        this.economy = economy;
        this.registry = registry;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {

        if (args.length > 0) {
            String sub = args[0].toLowerCase();

            if (sub.equals("enviar")) {
                send(sender, args);
                return true;
            }
            if (sub.equals("dar")) {
                give(sender, args);
                return true;
            }
            if (sub.equals("remover")) {
                remove(sender, args);
                return true;
            }
            if (sub.equals("setar")) {
                set(sender, args);
                return true;
            }

            // Não é subcomando: então deve ser o nome de uma moeda (/saldo cash)
            showOne(sender, args[0]);
            return true;
        }

        // /saldo sozinho: todos os saldos
        showAll(sender);
        return true;
    }

    // /saldo: lista o saldo em todas as moedas
    private void showAll(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cApenas jogadores podem executar este comando");
            return;
        }
        Player player = (Player) sender;

        player.sendMessage("§6§lSEUS SALDOS");
        for (CurrencyInfo currency : registry.all()) {
            double balance = economy.getBalance(player.getUniqueId(), currency.id());
            player.sendMessage(" " + currency.display() + "§7: §f" + MoneyFormat.format(balance));
        }
    }

    // /saldo <moeda>: o saldo de uma moeda
    private void showOne(CommandSender sender, String text) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cApenas jogadores podem executar este comando");
            return;
        }
        Player player = (Player) sender;

        CurrencyInfo currency = registry.get(text.toLowerCase());
        if (currency == null) {
            player.sendMessage("§cMoeda ou subcomando desconhecido. Moedas: §f"
                    + String.join(", ", registry.ids()));
            return;
        }

        double balance = economy.getBalance(player.getUniqueId(), currency.id());
        player.sendMessage("§7Seu saldo em " + currency.display() + "§7: §f" + MoneyFormat.format(balance));
    }

    // Sugestões ao apertar Tab
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {

        // TreeSet: sem repetidos e já em ordem alfabética
        Set<String> options = new TreeSet<>();
        String sub = args[0].toLowerCase();

        if (args.length == 1) {
            // /saldo <Tab>  -> os subcomandos permitidos + as moedas
            for (String name : SUBCOMMANDS) {
                if (canUse(sender, name)) {
                    options.add(name);
                }
            }
            options.addAll(registry.ids());

        } else if (args.length == 2 && canUse(sender, sub)) {
            // /saldo enviar <Tab>  -> jogadores online
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (sub.equals("enviar") && isSamePlayer(sender, online)) {
                    continue;   // não sugere a si mesmo para enviar
                }
                options.add(online.getName());
            }

        } else if (args.length == 3 && canUse(sender, sub)) {
            // /saldo enviar Fulano <Tab>  -> moedas
            if (sub.equals("enviar") && sender instanceof Player) {
                // só as moedas que podem ser enviadas e em que o jogador tem saldo
                UUID id = ((Player) sender).getUniqueId();
                for (CurrencyInfo currency : registry.all()) {
                    if (currency.transferable() && economy.getBalance(id, currency.id()) > 0) {
                        options.add(currency.id());
                    }
                }
            } else {
                options.addAll(registry.ids());
            }
        }

        // Mantém só as sugestões que começam com o que a pessoa já digitou
        List<String> completions = new ArrayList<>();
        StringUtil.copyPartialMatches(args[args.length - 1], options, completions);
        return completions;
    }

    // A pessoa tem permissão para esse subcomando?
    private boolean canUse(CommandSender sender, String sub) {
        String name = sub.toLowerCase();

        if (name.equals("enviar")) {
            return sender.hasPermission("aeconomy.enviar");
        }
        if (name.equals("dar") || name.equals("remover") || name.equals("setar")) {
            return sender.hasPermission("aeconomy.admin");
        }
        return false;
    }

    // Quem digitou é o mesmo jogador que está na lista?
    private boolean isSamePlayer(CommandSender sender, Player other) {
        return sender instanceof Player
                && ((Player) sender).getUniqueId().equals(other.getUniqueId());
    }

    // /saldo enviar <jogador> <moeda> <valor>
    private void send(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cApenas jogadores podem enviar dinheiro.");
            return;
        }
        Player from = (Player) sender;

        if (!from.hasPermission("aeconomy.enviar")) {
            from.sendMessage("§cVocê não tem permissão para enviar dinheiro.");
            return;
        }

        if (args.length != 4) {
            from.sendMessage("§cUse: /saldo enviar <jogador> <moeda> <valor>");
            return;
        }

        // Nome EXATO: evita mandar dinheiro para o jogador errado por nome parcial
        Player to = Bukkit.getPlayerExact(args[1]);
        if (to == null) {
            from.sendMessage("§cJogador não encontrado ou offline: " + args[1]);
            return;
        }

        if (to.getUniqueId().equals(from.getUniqueId())) {
            from.sendMessage("§cVocê não pode enviar dinheiro para si mesmo.");
            return;
        }

        CurrencyInfo currency = findCurrency(from, args[2]);
        if (currency == null) {
            return;
        }

        if (!currency.transferable()) {
            from.sendMessage("§cA moeda " + currency.display() + " §cnão pode ser enviada.");
            return;
        }

        Double amount = parseAmount(from, args[3], false);
        if (amount == null) {
            return;
        }

        double balance = economy.getBalance(from.getUniqueId(), currency.id());
        if (balance < amount) {
            from.sendMessage("§cSaldo insuficiente. Você tem §f" + MoneyFormat.format(balance)
                    + " " + currency.display() + "§c.");
            return;
        }

        if (!economy.transfer(from.getUniqueId(), to.getUniqueId(), currency.id(), amount)) {
            from.sendMessage("§cNão foi possível concluir a transferência.");
            return;
        }

        String shown = MoneyFormat.format(amount);
        from.sendMessage("§7Você enviou §a" + shown + " " + currency.display() + " §7para §f" + to.getName() + "§7.");
        to.sendMessage("§7Você recebeu §a" + shown + " " + currency.display() + " §7de §f" + from.getName() + "§7.");
    }

    // /saldo dar <jogador> <moeda> <valor>
    private void give(CommandSender sender, String[] args) {
        Player target = prepare(sender, args, "/saldo dar <jogador> <moeda> <valor>");
        if (target == null) {
            return;
        }

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) {
            return;
        }

        Double amount = parseAmount(sender, args[3], false);
        if (amount == null) {
            return;
        }

        economy.addBalance(target.getUniqueId(), currency.id(), amount);

        String shown = MoneyFormat.format(amount);
        sender.sendMessage("§7Você deu §a" + shown + " " + currency.display() + " §7para §f" + target.getName() + "§7.");
        target.sendMessage("§7Você recebeu §a" + shown + " " + currency.display() + "§7.");
    }

    // /saldo remover <jogador> <moeda> <valor>
    private void remove(CommandSender sender, String[] args) {
        Player target = prepare(sender, args, "/saldo remover <jogador> <moeda> <valor>");
        if (target == null) {
            return;
        }

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) {
            return;
        }

        Double amount = parseAmount(sender, args[3], false);
        if (amount == null) {
            return;
        }

        if (!economy.removeBalance(target.getUniqueId(), currency.id(), amount)) {
            sender.sendMessage("§cNão foi possível remover: saldo insuficiente de §f" + target.getName()
                    + " §cem " + currency.display() + " §c(ou erro no banco).");
            return;
        }

        String shown = MoneyFormat.format(amount);
        sender.sendMessage("§7Você removeu §c" + shown + " " + currency.display() + " §7de §f" + target.getName() + "§7.");
        target.sendMessage("§7Foram removidos §c" + shown + " " + currency.display() + " §7do seu saldo.");
    }

    // /saldo setar <jogador> <moeda> <valor>   (aceita 0)
    private void set(CommandSender sender, String[] args) {
        Player target = prepare(sender, args, "/saldo setar <jogador> <moeda> <valor>");
        if (target == null) {
            return;
        }

        CurrencyInfo currency = findCurrency(sender, args[2]);
        if (currency == null) {
            return;
        }

        Double amount = parseAmount(sender, args[3], true);
        if (amount == null) {
            return;
        }

        if (!economy.setBalance(target.getUniqueId(), currency.id(), amount)) {
            sender.sendMessage("§cNão foi possível definir o saldo (veja o console).");
            return;
        }

        String shown = MoneyFormat.format(amount);
        sender.sendMessage("§7Saldo de §f" + target.getName() + " §7em " + currency.display()
                + " §7definido para §a" + shown + "§7.");
        target.sendMessage("§7Seu saldo em " + currency.display() + " §7agora é §a" + shown + "§7.");
    }

    // Confere permissão de admin, quantidade de argumentos e acha o jogador.
    // Devolve o jogador, ou null (depois de avisar) se algo estiver errado.
    private Player prepare(CommandSender sender, String[] args, String usage) {
        if (!sender.hasPermission("aeconomy.admin")) {
            sender.sendMessage("§cVocê não tem permissão para usar este comando.");
            return null;
        }

        if (args.length != 4) {
            sender.sendMessage("§cUse: " + usage);
            return null;
        }

        Player target = Bukkit.getPlayer(args[1]);
        if (target == null) {
            sender.sendMessage("§cJogador não encontrado ou offline: " + args[1]);
            return null;
        }
        return target;
    }

    // Procura a moeda pelo ID. Devolve null (depois de listar as válidas) se não existir.
    private CurrencyInfo findCurrency(CommandSender sender, String text) {
        CurrencyInfo currency = registry.get(text.toLowerCase());
        if (currency == null) {
            sender.sendMessage("§cMoeda inválida. Disponíveis: §f" + String.join(", ", registry.ids()));
            return null;
        }
        return currency;
    }

    // Converte o texto em número (aceita 1500, 12.5, 1.5k, 2M, 3B...).
    // Devolve null (depois de avisar) se for inválido.
    private Double parseAmount(CommandSender sender, String text, boolean allowZero) {
        Double amount = MoneyFormat.parse(text);

        if (amount == null) {
            sender.sendMessage("§cValor inválido. Exemplos: 1500, 12.5, 1.5k, 2M, 3B");
            return null;
        }

        if (amount == 0 && !allowZero) {
            sender.sendMessage("§cO valor precisa ser maior que zero.");
            return null;
        }
        return amount;
    }
}
