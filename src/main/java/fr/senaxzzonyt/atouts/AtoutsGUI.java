package fr.senaxzzonyt.atouts;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class AtoutsGUI implements Listener {

    private static final String MENU_TITLE = "§6Atouts";
    private static final String CONFIRM_TITLE = "§6Confirmer l'achat";
    private static final int[] MENU_SLOTS = {11, 12, 13, 14, 15};
    private static final int BALANCE_SLOT = 22;
    private static final int CONFIRM_SLOT = 3;
    private static final int CANCEL_SLOT = 5;

    private final Main plugin;
    private final Messages messages;
    private final File disabledFile;
    private final Map<UUID, Perk> pendingPurchases = new HashMap<UUID, Perk>();
    private final Map<UUID, Set<Perk>> disabledPerks = new HashMap<UUID, Set<Perk>>();

    public AtoutsGUI(Main plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
        this.disabledFile = new File(plugin.getDataFolder(), "disabled.yml");
        loadDisabledPerks();
    }

    public void openMenu(Player player) {
        GuiHolder holder = new GuiHolder(false);
        Inventory menu = Bukkit.createInventory(holder, 27, MENU_TITLE);
        holder.inventory = menu;
        Perk[] perks = Perk.values();
        for (int i = 0; i < MENU_SLOTS.length && i < perks.length; i++) {
            menu.setItem(MENU_SLOTS[i], buildPerkItem(player, perks[i]));
        }
        menu.setItem(BALANCE_SLOT, buildBalanceItem(player));
        player.openInventory(menu);
    }

    public void giveEffect(Player player, Perk perk) {
        enable(player, perk);
        addPotionEffect(player, perk);
    }

    public void removeEffect(Player player, Perk perk) {
        enable(player, perk);
        removePotionEffect(player, perk);
    }

    private void addPotionEffect(Player player, Perk perk) {
        PotionEffectType type = perk.getEffectType();
        if (type == null) {
            plugin.getLogger().warning("Type d'effet introuvable pour " + perk.name());
            return;
        }
        player.addPotionEffect(new PotionEffect(type, Integer.MAX_VALUE, 0));
    }

    private void removePotionEffect(Player player, Perk perk) {
        PotionEffectType type = perk.getEffectType();
        if (type == null || hasOtherActivePerk(player, type, perk)) {
            return;
        }
        for (PotionEffect effect : player.getActivePotionEffects()) {
            if (effect.getType().equals(type)) {
                if (effect.getDuration() == Integer.MAX_VALUE && effect.getAmplifier() == 0) {
                    player.removePotionEffect(type);
                }
                return;
            }
        }
    }

    private boolean hasOtherActivePerk(Player player, PotionEffectType type, Perk excluded) {
        for (Perk other : Perk.values()) {
            if (other == excluded) {
                continue;
            }
            if (player.hasPermission(other.getPermission())
                    && !isDisabled(player, other)
                    && type.equals(other.getEffectType())) {
                return true;
            }
        }
        return false;
    }

    private ItemStack buildPerkItem(Player player, Perk perk) {
        double price = priceOf(perk);
        boolean owned = player.hasPermission(perk.getPermission());
        List<String> lore = new ArrayList<String>();
        lore.add("§7Effet actif en permanence.");
        lore.add("");
        lore.add("§6Prix : §a" + formatPrice(price));
        if (owned) {
            boolean active = !isDisabled(player, perk);
            lore.add("§6Statut : " + (active ? "§aActif" : "§cInactif"));
            lore.add("§eClic gauche : " + (active ? "désactiver" : "activer"));
        } else {
            lore.add("§6Statut : §cVerrouillé");
            if (balanceOf(player) < price) {
                lore.add("§cSolde insuffisant");
                lore.add("§eClic gauche : voir l'achat");
            } else {
                lore.add("§eClic gauche : acheter");
            }
        }
        return createItem(perk.getIcon(), perk.getColoredName(), lore);
    }

    private ItemStack buildBalanceItem(Player player) {
        List<String> lore = Arrays.asList("§7Argent disponible sur le serveur.");
        return createItem(Material.GOLD_INGOT, "§6Solde : §a" + formatPrice(balanceOf(player)), lore);
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void openConfirm(Player player, Perk perk) {
        if (!plugin.hasLuckPerms()) {
            messages.send(player, "luckperms-missing");
            return;
        }

        double price = priceOf(perk);
        GuiHolder holder = new GuiHolder(true);
        Inventory confirm = Bukkit.createInventory(holder, 9, CONFIRM_TITLE);
        holder.inventory = confirm;
        confirm.setItem(CONFIRM_SLOT, createItem(Material.EMERALD, "§aConfirmer l'achat", Arrays.asList(
                "§7Atout : " + perk.getColoredName(),
                "§6Prix : §a" + formatPrice(price),
                "",
                "§eClic gauche : payer et débloquer")));
        confirm.setItem(CANCEL_SLOT, createItem(Material.COAL, "§cAnnuler",
                Arrays.asList("§7Revenir au menu des atouts.")));

        pendingPurchases.put(player.getUniqueId(), perk);
        player.openInventory(confirm);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof GuiHolder)) {
            return;
        }
        event.setCancelled(true);

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= top.getSize()) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (((GuiHolder) holder).confirm) {
            handleConfirmClick(player, slot);
        } else {
            handleMenuClick(player, slot);
        }
    }

    private void handleMenuClick(Player player, int slot) {
        Perk perk = perkAtSlot(slot);
        if (perk == null) {
            return;
        }
        if (player.hasPermission(perk.getPermission())) {
            togglePerk(player, perk, slot);
        } else {
            openConfirm(player, perk);
        }
    }

    private void togglePerk(Player player, Perk perk, int slot) {
        if (isDisabled(player, perk)) {
            giveEffect(player, perk);
            messages.send(player, "perk-enabled", "perk", perk.getColoredName());
        } else {
            disable(player, perk);
            removePotionEffect(player, perk);
            messages.send(player, "perk-disabled", "perk", perk.getColoredName());
        }

        player.getOpenInventory().getTopInventory().setItem(slot, buildPerkItem(player, perk));
    }

    private void handleConfirmClick(Player player, int slot) {
        if (slot == CONFIRM_SLOT) {
            buy(player);
        } else if (slot == CANCEL_SLOT) {
            pendingPurchases.remove(player.getUniqueId());
            closeAndReopen(player);
        }
    }

    private void buy(Player player) {
        Perk perk = pendingPurchases.remove(player.getUniqueId());
        if (perk == null || player.hasPermission(perk.getPermission())) {
            player.closeInventory();
            return;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            finishPurchase(player, "economy-missing");
            return;
        }
        double price = priceOf(perk);
        double balance = economy.getBalance(player.getName());
        if (balance < price) {
            finishPurchase(player, "not-enough-money",
                    "perk", perk.getColoredName(),
                    "missing", formatPrice(price - balance));
            return;
        }

        EconomyResponse response = economy.withdrawPlayer(player.getName(), price);
        if (response == null || !response.transactionSuccess()) {
            finishPurchase(player, "purchase-failed", "perk", perk.getColoredName());
            return;
        }

        plugin.setPermission(player, perk, true, success -> {
            if (success) {
                if (player.isOnline()) {
                    giveEffect(player, perk);
                }
                finishPurchase(player, "purchase-success",
                        "perk", perk.getColoredName(),
                        "price", formatPrice(price));
                return;
            }
            EconomyResponse refund = economy.depositPlayer(player, price);
            String messageKey = "purchase-refunded";
            if (refund == null || !refund.transactionSuccess()) {
                String reason = refund == null || refund.errorMessage == null
                        ? "raison inconnue" : refund.errorMessage;
                plugin.getLogger().severe("Remboursement impossible pour " + player.getName()
                        + " (" + player.getUniqueId() + ") : " + perk.getKey()
                        + " à " + formatPrice(price) + " (" + reason + ")");
                messageKey = "refund-failed";
            }
            finishPurchase(player, messageKey,
                    "perk", perk.getColoredName(),
                    "price", formatPrice(price));
        });
    }

    private void finishPurchase(Player player, String messageKey, String... replacements) {
        if (!player.isOnline()) {
            return;
        }
        messages.send(player, messageKey, replacements);
        closeAndReopen(player);
    }

    private void closeAndReopen(Player player) {
        player.closeInventory();
        reopenMenuLater(player);
    }

    private void reopenMenuLater(final Player player) {
        if (!plugin.isEnabled()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (player.isOnline()) {
                    openMenu(player);
                }
            }
        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof GuiHolder && ((GuiHolder) holder).confirm) {
            pendingPurchases.remove(event.getView().getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        applyOwnedPerks(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(final PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (event.getPlayer().isOnline()) {
                    applyOwnedPerks(event.getPlayer());
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingPurchases.remove(event.getPlayer().getUniqueId());
    }

    private void applyOwnedPerks(Player player) {
        for (Perk perk : Perk.values()) {
            if (player.hasPermission(perk.getPermission()) && !isDisabled(player, perk)) {
                addPotionEffect(player, perk);
            }
        }
    }

    private Perk perkAtSlot(int slot) {
        Perk[] perks = Perk.values();
        for (int i = 0; i < MENU_SLOTS.length && i < perks.length; i++) {
            if (MENU_SLOTS[i] == slot) {
                return perks[i];
            }
        }
        return null;
    }

    private boolean isDisabled(Player player, Perk perk) {
        Set<Perk> perks = disabledPerks.get(player.getUniqueId());
        return perks != null && perks.contains(perk);
    }

    private void disable(Player player, Perk perk) {
        UUID playerId = player.getUniqueId();
        Set<Perk> perks = disabledPerks.get(playerId);
        if (perks == null) {
            perks = EnumSet.noneOf(Perk.class);
            disabledPerks.put(playerId, perks);
        }
        if (perks.add(perk)) {
            saveDisabledPerks();
        }
    }

    private void enable(Player player, Perk perk) {
        UUID playerId = player.getUniqueId();
        Set<Perk> perks = disabledPerks.get(playerId);
        if (perks == null || !perks.remove(perk)) {
            return;
        }
        if (perks.isEmpty()) {
            disabledPerks.remove(playerId);
        }
        saveDisabledPerks();
    }

    private void loadDisabledPerks() {
        if (!disabledFile.exists()) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(disabledFile);
        for (String rawId : config.getKeys(false)) {
            UUID playerId;
            try {
                playerId = UUID.fromString(rawId);
            } catch (IllegalArgumentException exception) {
                continue;
            }
            Set<Perk> perks = EnumSet.noneOf(Perk.class);
            for (String key : config.getStringList(rawId)) {
                Perk perk = Perk.fromKey(key);
                if (perk != null) {
                    perks.add(perk);
                }
            }
            if (!perks.isEmpty()) {
                disabledPerks.put(playerId, perks);
            }
        }
    }

    void saveDisabledPerks() {
        YamlConfiguration config = new YamlConfiguration();
        for (Map.Entry<UUID, Set<Perk>> entry : disabledPerks.entrySet()) {
            List<String> keys = new ArrayList<String>();
            for (Perk perk : entry.getValue()) {
                keys.add(perk.getKey());
            }
            config.set(entry.getKey().toString(), keys);
        }
        try {
            config.save(disabledFile);
        } catch (IOException exception) {
            plugin.getLogger().warning("Impossible de sauvegarder les atouts désactivés : " + exception.getMessage());
        }
    }

    private double priceOf(Perk perk) {
        double price = plugin.getConfig().getDouble(perk.getPricePath(), 0.0);
        if (!Double.isFinite(price) || price < 0) {
            return 0.0;
        }
        return price;
    }

    private double balanceOf(Player player) {
        Economy economy = plugin.getEconomy();
        return economy == null ? 0.0 : economy.getBalance(player.getName());
    }

    private static String formatPrice(double price) {
        if (price == Math.floor(price)) {
            return String.format(Locale.US, "%,.0f", price).replace(',', ' ') + " $";
        }
        return String.format(Locale.US, "%,.2f", price).replace(',', ' ') + " $";
    }

    private static class GuiHolder implements InventoryHolder {

        private final boolean confirm;
        private Inventory inventory;

        private GuiHolder(boolean confirm) {
            this.confirm = confirm;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
