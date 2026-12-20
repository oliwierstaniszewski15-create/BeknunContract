package pl.beknun.contracts;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class BeknunContracts extends JavaPlugin implements Listener {
    private final Map<UUID, BountyContract> contracts = new LinkedHashMap<>();
    private final Map<UUID, HunterStats> hunters = new LinkedHashMap<>();

    private Economy economy;
    private File dataFile;
    private YamlConfiguration data;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadData();
        setupEconomy();

        PluginCommand command = getCommand("contract");
        if (command == null) {
            getLogger().severe("Command 'contract' is missing from plugin.yml. Disabling plugin.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        ContractCommand handler = new ContractCommand(this);
        command.setExecutor(handler);
        command.setTabCompleter(handler);
        getServer().getPluginManager().registerEvents(this, this);

        getLogger().info("BeknunContracts 1.0.0 enabled.");
        if (economy == null) {
            getLogger().warning("No Vault economy provider found. Install Vault and a compatible economy plugin before using contracts.");
        }
    }

    @Override
    public void onDisable() {
        saveData();
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            economy = null;
            return;
        }
        RegisteredServiceProvider<Economy> registration = getServer().getServicesManager().getRegistration(Economy.class);
        economy = registration == null ? null : registration.getProvider();
    }

    public boolean hasEconomy() {
        if (economy == null) {
            setupEconomy();
        }
        return economy != null;
    }

    public String formatMoney(double amount) {
        return economy == null ? String.format(java.util.Locale.US, "%.2f", amount) : economy.format(amount);
    }

    public boolean createContract(Player issuer, Player target, double amount) {
        if (!hasEconomy()) {
            issuer.sendMessage("§cSystem ekonomii jest niedostępny. Zainstaluj Vault i plugin ekonomii.");
            return false;
        }
        if (issuer.getUniqueId().equals(target.getUniqueId())) {
            issuer.sendMessage("§cNie możesz wystawić kontraktu na samego siebie.");
            return false;
        }
        if (!Double.isFinite(amount) || amount <= 0) {
            issuer.sendMessage("§cPodaj prawidłową kwotę większą od zera.");
            return false;
        }

        double minimum = getConfig().getDouble("limits.minimum-bounty", 100.0);
        double maximum = getConfig().getDouble("limits.maximum-bounty", 1_000_000.0);
        if (amount < minimum || amount > maximum) {
            issuer.sendMessage("§cKwota musi wynosić od §e" + formatMoney(minimum) + " §cdo §e" + formatMoney(maximum) + "§c.");
            return false;
        }

        long issuerCount = contracts.values().stream()
                .filter(contract -> contract.issuerId().equals(issuer.getUniqueId())).count();
        int maxPerIssuer = Math.max(1, getConfig().getInt("limits.maximum-active-per-issuer", 5));
        if (issuerCount >= maxPerIssuer) {
            issuer.sendMessage("§cMasz już maksymalną liczbę aktywnych kontraktów: §e" + maxPerIssuer + "§c.");
            return false;
        }

        long targetCount = contracts.values().stream()
                .filter(contract -> contract.targetId().equals(target.getUniqueId())).count();
        int maxPerTarget = Math.max(1, getConfig().getInt("limits.maximum-contracts-per-target", 10));
        if (targetCount >= maxPerTarget) {
            issuer.sendMessage("§cNa tego gracza jest już maksymalna liczba kontraktów.");
            return false;
        }

        boolean duplicate = contracts.values().stream().anyMatch(contract ->
                contract.issuerId().equals(issuer.getUniqueId())
                        && contract.targetId().equals(target.getUniqueId()));
        if (duplicate) {
            issuer.sendMessage("§cMasz już aktywny kontrakt na tego gracza. Możesz go anulować komendą §e/contract cancel " + target.getName() + "§c.");
            return false;
        }

        EconomyResponse response = economy.withdrawPlayer(issuer, amount);
        if (!response.transactionSuccess()) {
            issuer.sendMessage("§cNie udało się pobrać pieniędzy: §e" + response.errorMessage);
            return false;
        }

        BountyContract contract = new BountyContract(
                UUID.randomUUID(), target.getUniqueId(), target.getName(),
                issuer.getUniqueId(), issuer.getName(), amount, System.currentTimeMillis()
        );
        contracts.put(contract.id(), contract);
        saveData();

        issuer.sendMessage("§aWystawiłeś kontrakt na §e" + target.getName() + " §aza §6" + formatMoney(amount) + "§a.");
        target.sendMessage("§cNa Twoją głowę wystawiono kontrakt o wartości §6" + formatMoney(amount) + "§c!");
        Bukkit.broadcastMessage("§8[§6BeknunContracts§8] §e" + issuer.getName()
                + " §7wystawił kontrakt na §c" + target.getName()
                + " §7o wartości §6" + formatMoney(amount) + "§7.");
        return true;
    }

    public int cancelContracts(Player issuer, String targetName) {
        if (!hasEconomy()) {
            issuer.sendMessage("§cSystem ekonomii jest niedostępny. Nie można zwrócić środków.");
            return 0;
        }
        List<BountyContract> owned = contracts.values().stream()
                .filter(contract -> contract.issuerId().equals(issuer.getUniqueId()))
                .filter(contract -> contract.targetName().equalsIgnoreCase(targetName))
                .toList();
        if (owned.isEmpty()) {
            issuer.sendMessage("§cNie masz aktywnego kontraktu na gracza §e" + targetName + "§c.");
            return 0;
        }

        double refund = owned.stream().mapToDouble(BountyContract::amount).sum();
        EconomyResponse response = economy.depositPlayer(issuer, refund);
        if (!response.transactionSuccess()) {
            issuer.sendMessage("§cNie udało się zwrócić środków: §e" + response.errorMessage);
            return 0;
        }

        owned.forEach(contract -> contracts.remove(contract.id()));
        saveData();
        issuer.sendMessage("§aAnulowano kontrakt(y) na §e" + targetName + "§a. Zwrócono §6" + formatMoney(refund) + "§a.");
        return owned.size();
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player hunter = victim.getKiller();
        if (hunter == null || hunter.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        if (!hasEconomy()) {
            getLogger().severe("A contract target was killed, but no Vault economy provider is available. Contracts were kept active.");
            hunter.sendMessage("§cNie można wypłacić kontraktu: system ekonomii jest niedostępny. Zgłoś to administracji.");
            return;
        }

        List<BountyContract> completed = contracts.values().stream()
                .filter(contract -> contract.targetId().equals(victim.getUniqueId()))
                .filter(contract -> !contract.issuerId().equals(hunter.getUniqueId()))
                .toList();
        if (completed.isEmpty()) {
            return;
        }

        double reward = completed.stream().mapToDouble(BountyContract::amount).sum();
        EconomyResponse response = economy.depositPlayer(hunter, reward);
        if (!response.transactionSuccess()) {
            getLogger().severe("Could not pay contract hunter " + hunter.getName() + ": " + response.errorMessage);
            hunter.sendMessage("§cWypłata kontraktu nie powiodła się. Zgłoś to administracji; kontrakt nie został usunięty.");
            return;
        }

        completed.forEach(contract -> contracts.remove(contract.id()));
        HunterStats previous = hunters.getOrDefault(hunter.getUniqueId(), new HunterStats(hunter.getName(), 0.0, 0));
        hunters.put(hunter.getUniqueId(), new HunterStats(
                hunter.getName(), previous.earned() + reward, previous.kills() + 1
        ));
        saveData();

        hunter.sendMessage("§6§lKONTRAKT WYKONANY! §aOtrzymujesz §6" + formatMoney(reward)
                + " §aza pokonanie §e" + victim.getName() + "§a.");
        if (getConfig().getBoolean("messages.broadcast-completed-contracts", true)) {
            Bukkit.broadcastMessage("§8[§6BeknunContracts§8] §e" + hunter.getName()
                    + " §7wykonał kontrakt na §c" + victim.getName()
                    + " §7i otrzymał §6" + formatMoney(reward) + "§7!");
        }
    }

    public List<BountyContract> getContracts() {
        return List.copyOf(contracts.values());
    }

    public List<Map.Entry<UUID, HunterStats>> getLeaderboard() {
        return hunters.entrySet().stream()
                .sorted(Map.Entry.<UUID, HunterStats>comparingByValue(
                        Comparator.comparingDouble(HunterStats::earned).reversed()
                                .thenComparing(Comparator.comparingInt(HunterStats::kills).reversed())))
                .toList();
    }

    private void loadData() {
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Could not create plugin data folder.");
        }
        dataFile = new File(getDataFolder(), "data.yml");
        if (!dataFile.exists()) {
            try {
                if (!dataFile.createNewFile()) {
                    getLogger().warning("Could not create data.yml.");
                }
            } catch (IOException exception) {
                getLogger().log(Level.SEVERE, "Could not create data.yml.", exception);
            }
        }
        data = YamlConfiguration.loadConfiguration(dataFile);

        ConfigurationSection activeSection = data.getConfigurationSection("active-contracts");
        if (activeSection != null) {
            for (String key : activeSection.getKeys(false)) {
                try {
                    ConfigurationSection section = activeSection.getConfigurationSection(key);
                    if (section == null) continue;
                    UUID id = UUID.fromString(key);
                    BountyContract contract = new BountyContract(
                            id,
                            UUID.fromString(section.getString("target-uuid", "")),
                            section.getString("target-name", "Unknown"),
                            UUID.fromString(section.getString("issuer-uuid", "")),
                            section.getString("issuer-name", "Unknown"),
                            section.getDouble("amount"),
                            section.getLong("created-at")
                    );
                    if (contract.amount() > 0) contracts.put(id, contract);
                } catch (IllegalArgumentException exception) {
                    getLogger().warning("Skipping invalid contract entry: " + key);
                }
            }
        }

        ConfigurationSection hunterSection = data.getConfigurationSection("leaderboard");
        if (hunterSection != null) {
            for (String key : hunterSection.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    ConfigurationSection section = hunterSection.getConfigurationSection(key);
                    if (section == null) continue;
                    hunters.put(id, new HunterStats(
                            section.getString("name", "Unknown"),
                            section.getDouble("earned"),
                            section.getInt("kills")
                    ));
                } catch (IllegalArgumentException exception) {
                    getLogger().warning("Skipping invalid leaderboard entry: " + key);
                }
            }
        }
    }

    private void saveData() {
        if (data == null || dataFile == null) return;
        data.set("active-contracts", null);
        for (BountyContract contract : contracts.values()) {
            String path = "active-contracts." + contract.id();
            data.set(path + ".target-uuid", contract.targetId().toString());
            data.set(path + ".target-name", contract.targetName());
            data.set(path + ".issuer-uuid", contract.issuerId().toString());
            data.set(path + ".issuer-name", contract.issuerName());
            data.set(path + ".amount", contract.amount());
            data.set(path + ".created-at", contract.createdAt());
        }
        data.set("leaderboard", null);
        for (Map.Entry<UUID, HunterStats> entry : hunters.entrySet()) {
            String path = "leaderboard." + entry.getKey();
            data.set(path + ".name", entry.getValue().name());
            data.set(path + ".earned", entry.getValue().earned());
            data.set(path + ".kills", entry.getValue().kills());
        }
        try {
            data.save(dataFile);
        } catch (IOException exception) {
            getLogger().log(Level.SEVERE, "Could not save data.yml.", exception);
        }
    }
}
