package fr.senaxzzonyt.atouts;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.data.DataMutateResult;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.types.PermissionNode;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class Main extends JavaPlugin {

    private final Set<PendingPermission> pendingPermissions = ConcurrentHashMap.newKeySet();
    private Economy economy;
    private BukkitTask economyTask;
    private AtoutsGUI gui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (setupEconomy()) {
            startPlugin();
            return;
        }

        getLogger().info("Économie Vault indisponible pour le moment, nouvelle tentative dans 2 secondes.");
        economyTask = getServer().getScheduler().runTaskTimer(this, new Runnable() {
            private int attempts = 0;

            @Override
            public void run() {
                attempts++;
                if (setupEconomy()) {
                    stopTask();
                    startPlugin();
                } else if (attempts >= 5) {
                    stopTask();
                    getLogger().severe("Aucune économie Vault trouvée après 5 tentatives. Plugin désactivé.");
                    getServer().getPluginManager().disablePlugin(Main.this);
                }
            }
        }, 40L, 40L);
    }

    @Override
    public void onDisable() {
        stopTask();
        long deadline = System.currentTimeMillis() + 2000L;
        for (PendingPermission operation : new ArrayList<PendingPermission>(pendingPermissions)) {
            long remaining = Math.max(0, deadline - System.currentTimeMillis());
            Boolean saved = operation.awaitSave(remaining);
            if (saved == null) {
                getLogger().severe("Sauvegarde LuckPerms encore en cours à l'arrêt pour "
                        + operation.playerName + " : rollback et remboursement non effectués.");
                continue;
            }
            operation.finish(saved);
        }
        if (gui != null) {
            gui.saveDisabledPerks();
        }
    }

    private void stopTask() {
        if (economyTask != null) {
            economyTask.cancel();
            economyTask = null;
        }
    }

    private void startPlugin() {
        getLogger().info("Économie utilisée : " + economy.getName());
        if (!hasLuckPerms()) {
            getLogger().warning("LuckPerms est introuvable : les achats et les commandes give/delete ne fonctionneront pas.");
        }

        Messages messages = new Messages(this);
        gui = new AtoutsGUI(this, messages);
        getServer().getPluginManager().registerEvents(gui, this);

        AtoutsCommand command = new AtoutsCommand(this, gui, messages);
        PluginCommand pluginCommand = getCommand("atouts");
        if (pluginCommand == null) {
            getLogger().severe("Commande atouts introuvable dans plugin.yml.");
            return;
        }
        pluginCommand.setExecutor(command);
        pluginCommand.setTabCompleter(command);
    }

    private boolean setupEconomy() {
        Plugin vault = getServer().getPluginManager().getPlugin("Vault");
        if (vault == null || !vault.isEnabled()) {
            return false;
        }
        RegisteredServiceProvider<Economy> registration =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (registration == null) {
            return false;
        }
        economy = registration.getProvider();
        return economy != null;
    }

    public boolean hasLuckPerms() {
        Plugin luckPerms = getServer().getPluginManager().getPlugin("LuckPerms");
        return luckPerms != null && luckPerms.isEnabled();
    }

    public void setPermission(Player target, Perk perk, boolean grant, Consumer<Boolean> callback) {
        if (!hasLuckPerms()) {
            callback.accept(false);
            return;
        }
        LuckPerms luckPerms;
        try {
            luckPerms = LuckPermsProvider.get();
        } catch (IllegalStateException exception) {
            callback.accept(false);
            return;
        }
        User user = luckPerms.getUserManager().getUser(target.getUniqueId());
        if (user == null) {
            callback.accept(false);
            return;
        }

        String permission = perk.getPermission();
        PermissionNode node = PermissionNode.builder(permission).value(true).build();
        DataMutateResult result = grant ? user.data().add(node) : user.data().remove(node);
        if (!result.wasSuccessful()) {
            if (result == DataMutateResult.FAIL_ALREADY_HAS) {
                callback.accept(user.data().toCollection().contains(node));
                return;
            }
            if (result == DataMutateResult.FAIL_LACKS) {
                callback.accept(!user.data().toCollection().contains(node));
                return;
            }
            callback.accept(false);
            return;
        }
        user.getCachedData().invalidate();

        PendingPermission operation = new PendingPermission(
                luckPerms, user, node, grant, target.getName(), callback);
        pendingPermissions.add(operation);
        try {
            operation.saveFuture = luckPerms.getUserManager().saveUser(user);
        } catch (RuntimeException exception) {
            getLogger().warning("Échec de la sauvegarde LuckPerms pour " + target.getName()
                    + " : " + exception.getMessage());
            operation.finish(false);
            return;
        }
        operation.saveFuture.whenComplete((ignored, error) -> {
            Runnable finish;
            if (error != null) {
                finish = () -> {
                    getLogger().warning("Échec de la sauvegarde LuckPerms pour " + target.getName()
                            + " : " + error.getMessage());
                    operation.finish(false);
                };
            } else {
                finish = () -> operation.finish(true);
            }
            if (Bukkit.isPrimaryThread()) {
                finish.run();
            } else if (isEnabled()) {
                getServer().getScheduler().runTask(this, finish);
            }
        });
    }

    public Economy getEconomy() {
        return economy;
    }

    private class PendingPermission {

        private final LuckPerms luckPerms;
        private final User user;
        private final PermissionNode node;
        private final boolean grant;
        private final String playerName;
        private final Consumer<Boolean> callback;
        private final AtomicBoolean finished = new AtomicBoolean();
        private CompletableFuture<Void> saveFuture;

        private PendingPermission(LuckPerms luckPerms, User user, PermissionNode node,
                                  boolean grant, String playerName, Consumer<Boolean> callback) {
            this.luckPerms = luckPerms;
            this.user = user;
            this.node = node;
            this.grant = grant;
            this.playerName = playerName;
            this.callback = callback;
        }

        private Boolean awaitSave(long timeoutMillis) {
            if (saveFuture == null) {
                return Boolean.FALSE;
            }
            try {
                saveFuture.get(timeoutMillis, TimeUnit.MILLISECONDS);
                return Boolean.TRUE;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                if (saveFuture.isDone()) {
                    return saveFuture.isCompletedExceptionally() ? Boolean.FALSE : Boolean.TRUE;
                }
                return null;
            } catch (ExecutionException exception) {
                Throwable cause = exception.getCause();
                getLogger().warning("Échec de la sauvegarde LuckPerms pour " + playerName
                        + " : " + (cause != null ? cause.getMessage() : exception.getMessage()));
                return Boolean.FALSE;
            } catch (TimeoutException exception) {
                return null;
            }
        }

        private void finish(boolean success) {
            if (!finished.compareAndSet(false, true)) {
                return;
            }
            pendingPermissions.remove(this);
            if (!success) {
                rollback();
                callback.accept(false);
                return;
            }
            callback.accept(true);
        }

        private void rollback() {
            if (grant) {
                user.data().remove(node);
            } else {
                user.data().add(node);
            }
            user.getCachedData().invalidate();
            try {
                luckPerms.getUserManager().saveUser(user).exceptionally(throwable -> {
                    getLogger().severe("Échec de la sauvegarde du rollback LuckPerms pour "
                            + playerName + " : " + throwable.getMessage());
                    return null;
                });
            } catch (RuntimeException exception) {
                getLogger().severe("Échec de la sauvegarde du rollback LuckPerms pour "
                        + playerName + " : " + exception.getMessage());
            }
        }
    }
}
