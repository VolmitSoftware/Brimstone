package com.volmit.brimstone.presentation;

import art.arcane.volmlib.util.bukkit.BukkitInventoryViews;
import art.arcane.volmlib.util.inventorygui.BukkitInventoryShutdown;
import art.arcane.volmlib.util.plugin.LegacyLoreLayout;
import art.arcane.volmlib.util.scheduling.FoliaScheduler;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;

public final class ChoiceMenu implements Listener {
    private static final int SIZE = 54;
    private static final int PAGE_SIZE = 45;
    private static final int BACK = 45;
    private static final int PREVIOUS = 48;
    private static final int CLOSE = 49;
    private static final int NEXT = 50;
    private static final int[] FOOTER = {46, 47, 51, 52};
    private final JavaPlugin plugin;
    private final BiFunction<Player, String, String> text;
    private final Map<UUID, Inventory> open = new ConcurrentHashMap<>();
    private volatile boolean closed;

    public ChoiceMenu(JavaPlugin plugin, BiFunction<Player, String, String> text) {
        this.plugin = plugin;
        this.text = text;
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void close() {
        closed = true;
        HandlerList.unregisterAll(this);
        List<BukkitInventoryShutdown.View> views = new ArrayList<>();
        for (Map.Entry<UUID, Inventory> entry : open.entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            if (player != null) {
                views.add(new BukkitInventoryShutdown.View(player, entry.getValue()));
            }
        }
        open.clear();
        BukkitInventoryShutdown.drain(plugin, views);
    }

    public void open(Player player, Page page) {
        FoliaScheduler.runEntity(plugin, player, () -> show(player, page, 0));
    }

    public static ItemStack icon(Material material, String name, List<String> lore, boolean glint) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.setDisplayName(name);
        List<String> lines = new ArrayList<>();
        for (String line : lore) {
            lines.addAll(LegacyLoreLayout.wrap(line, 44));
        }
        meta.setLore(lines);
        meta.addItemFlags(ItemFlag.values());
        if (glint) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    private void show(Player player, Page page, int requested) {
        if (closed || !player.isOnline()) {
            return;
        }
        int pages = Math.max(1, (page.options().size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int index = Math.clamp(requested, 0, pages - 1);
        Holder holder = new Holder(this, player.getUniqueId(), page, index);
        Inventory inventory = plugin.getServer().createInventory(holder, SIZE, page.title());
        holder.inventory = inventory;
        ItemStack filler = icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        for (int slot = PAGE_SIZE; slot < SIZE; slot++) {
            inventory.setItem(slot, filler);
        }
        int start = index * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < page.options().size(); slot++) {
            inventory.setItem(slot, page.options().get(start + slot).icon());
        }
        for (int slot = 0; slot < FOOTER.length && slot < page.footer().size(); slot++) {
            inventory.setItem(FOOTER[slot], page.footer().get(slot).icon());
        }
        if (page.back() != null) {
            inventory.setItem(BACK, icon(Material.ARROW, text.apply(player, "menu.back"), List.of(), false));
        }
        if (index > 0) {
            inventory.setItem(PREVIOUS, icon(Material.ARROW, text.apply(player, "menu.previous"), List.of(), false));
        }
        if (index < pages - 1) {
            inventory.setItem(NEXT, icon(Material.ARROW, text.apply(player, "menu.next"), List.of(), false));
        }
        inventory.setItem(CLOSE, icon(Material.BARRIER, text.apply(player, "menu.close"), List.of(), false));
        open.put(player.getUniqueId(), inventory);
        player.openInventory(inventory);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(BukkitInventoryViews.top(event.getView()).getHolder() instanceof Holder holder) || holder.menu != this) {
            return;
        }
        event.setCancelled(true);
        if (closed || !(event.getWhoClicked() instanceof Player player) || !player.getUniqueId().equals(holder.owner)) {
            return;
        }
        int slot = event.getRawSlot();
        ClickType type = event.getClick();
        if (slot < 0 || slot >= SIZE) {
            return;
        }
        FoliaScheduler.runEntity(plugin, player, () -> {
            if (!closed && BukkitInventoryViews.top(player.getOpenInventory()).getHolder() == holder) {
                click(player, holder, slot, type);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (BukkitInventoryViews.top(event.getView()).getHolder() instanceof Holder holder && holder.menu == this) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        open.remove(event.getPlayer().getUniqueId(), event.getInventory());
    }

    private void click(Player player, Holder holder, int slot, ClickType type) {
        Page page = holder.page;
        Option option = null;
        if (slot < PAGE_SIZE) {
            int index = holder.index * PAGE_SIZE + slot;
            option = index < page.options().size() ? page.options().get(index) : null;
        } else if (slot == BACK && page.back() != null) {
            page.back().accept(player);
            return;
        } else if (slot == PREVIOUS || slot == NEXT) {
            show(player, page, holder.index + (slot == NEXT ? 1 : -1));
            return;
        } else if (slot == CLOSE) {
            player.closeInventory();
            return;
        } else {
            for (int index = 0; index < FOOTER.length && index < page.footer().size(); index++) {
                if (FOOTER[index] == slot) {
                    option = page.footer().get(index);
                }
            }
        }
        if (option != null) {
            option.action().accept(new Click(player, type.isRightClick(), type.isShiftClick()));
        }
    }

    public record Page(String title, List<Option> options, List<Option> footer, Consumer<Player> back) {
        public Page {
            options = List.copyOf(options);
            footer = List.copyOf(footer);
        }
    }

    public record Option(ItemStack icon, Consumer<Click> action) {
    }

    public record Click(Player player, boolean right, boolean shift) {
    }

    private static final class Holder implements InventoryHolder {
        private final ChoiceMenu menu;
        private final UUID owner;
        private final Page page;
        private final int index;
        private Inventory inventory;

        private Holder(ChoiceMenu menu, UUID owner, Page page, int index) {
            this.menu = menu;
            this.owner = owner;
            this.page = page;
            this.index = index;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
