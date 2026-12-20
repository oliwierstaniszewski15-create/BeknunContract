package pl.beknun.contracts;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ContractCommand implements CommandExecutor, TabCompleter {
    private final BeknunContracts plugin;

    public ContractCommand(BeknunContracts plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String subcommand = args[0].toLowerCase();
        switch (subcommand) {
            case "create" -> create(sender, args);
            case "cancel" -> cancel(sender, args);
            case "list" -> list(sender);
            case "top" -> top(sender);
            case "reload" -> reload(sender);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Ta komenda jest dostępna tylko dla graczy.");
            return;
        }
        if (!hasUsePermission(player)) return;
        if (args.length != 3) {
            player.sendMessage("§cUżycie: §e/contract create <gracz> <kwota>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            player.sendMessage("§cTen gracz musi być online, aby wystawić na niego kontrakt.");
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(args[2].replace(',', '.'));
        } catch (NumberFormatException exception) {
            player.sendMessage("§cNieprawidłowa kwota. Przykład: §e/contract create Steve 500");
            return;
        }
        plugin.createContract(player, target, amount);
    }

    private void cancel(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Ta komenda jest dostępna tylko dla graczy.");
            return;
        }
        if (!hasUsePermission(player)) return;
        if (args.length != 2) {
            player.sendMessage("§cUżycie: §e/contract cancel <gracz>");
            return;
        }
        plugin.cancelContracts(player, args[1]);
    }

    private void list(CommandSender sender) {
        List<BountyContract> contracts = plugin.getContracts();
        if (contracts.isEmpty()) {
            sender.sendMessage("§6§lBEKNUN CONTRACTS §8» §7Brak aktywnych kontraktów.");
            return;
        }
        sender.sendMessage("§6§lAKTYWNE KONTRAKTY §8(" + contracts.size() + ")");
        Map<String, Double> totals = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (BountyContract contract : contracts) {
            totals.merge(contract.targetName(), contract.amount(), Double::sum);
        }
        totals.forEach((name, amount) -> sender.sendMessage("§8• §c" + name + " §7— §6" + plugin.formatMoney(amount)));
    }

    private void top(CommandSender sender) {
        List<Map.Entry<UUID, HunterStats>> leaderboard = plugin.getLeaderboard();
        if (leaderboard.isEmpty()) {
            sender.sendMessage("§6§lTOP ŁOWCÓW §8» §7Ranking jest jeszcze pusty.");
            return;
        }
        int limit = Math.max(1, plugin.getConfig().getInt("leaderboard.entries", 10));
        sender.sendMessage("§6§lTOP ŁOWCÓW BEKNUN §8— §7największe wypłaty");
        for (int i = 0; i < Math.min(limit, leaderboard.size()); i++) {
            HunterStats stats = leaderboard.get(i).getValue();
            sender.sendMessage("§e" + (i + 1) + ". §f" + stats.name()
                    + " §8| §6" + plugin.formatMoney(stats.earned())
                    + " §8| §7kontrakty: §f" + stats.kills());
        }
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("beknuncontracts.admin")) {
            sender.sendMessage("§cNie masz uprawnień.");
            return;
        }
        plugin.reloadConfig();
        sender.sendMessage("§aBeknunContracts: konfiguracja przeładowana.");
    }

    private boolean hasUsePermission(Player player) {
        if (!player.hasPermission("beknuncontracts.use")) {
            player.sendMessage("§cNie masz uprawnień do używania kontraktów.");
            return false;
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§6§lBEKNUN CONTRACTS §8— §7Pomoc");
        sender.sendMessage("§e/contract create <gracz> <kwota> §7- wystaw kontrakt");
        sender.sendMessage("§e/contract cancel <gracz> §7- anuluj swój kontrakt i odzyskaj środki");
        sender.sendMessage("§e/contract list §7- pokaż aktywne kontrakty");
        sender.sendMessage("§e/contract top §7- ranking łowców");
        sender.sendMessage("§e/contract help §7- pokaż pomoc");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(List.of("create", "cancel", "list", "top", "help", "reload"), args[0]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("create") || args[0].equalsIgnoreCase("cancel"))) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
            return filter(names, args[1]);
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String prefix) {
        return values.stream().filter(value -> value.regionMatches(true, 0, prefix, 0, prefix.length())).toList();
    }
}
