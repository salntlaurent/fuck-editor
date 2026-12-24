package salntlaurent.fuckeditor.brush;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.entity.EntityLevelChangeEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.item.Item;
import cn.nukkit.item.ItemID;
import cn.nukkit.item.ItemShovelWood;
import cn.nukkit.nbt.tag.CompoundTag;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.clipboard.Aim;
import salntlaurent.fuckeditor.clipboard.ClipboardService;
import salntlaurent.fuckeditor.clipboard.Point;
import salntlaurent.fuckeditor.clipboard.Transfer;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Selections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BrushService implements Listener, Runnable {
    private static final String TAG = "fuckeditor_brush";
    private final Map<UUID, Binding> bindings = new HashMap<>();
    private final Settings settings;
    private final Messages messages;
    private final Selections selections;
    private final ClipboardService clipboard;
    private final EditQueue queue;

    private static final class Binding {
        final int radius;
        final int strength;
        Bounds displayed;
        int refreshed;
        Integer lastUse;

        Binding(int radius, int strength) {
            this.radius = radius;
            this.strength = strength;
        }
    }

    public BrushService(Settings settings, Messages messages, Selections selections, ClipboardService clipboard, EditQueue queue) {
        this.settings = settings;
        this.messages = messages;
        this.selections = selections;
        this.clipboard = clipboard;
        this.queue = queue;
    }

    private static boolean isBrush(Item item) {
        return item != null && item.getId() == ItemID.WOODEN_SHOVEL && item.hasCompoundTag()
                && item.getNamedTag().getByte(TAG) == 1;
    }

    private boolean ensureBrush(Player player) {
        var inventory = player.getInventory();
        String name = messages.text("brush-tool-name");
        for (var entry : inventory.getContents().entrySet()) {
            Item item = entry.getValue();
            if (!isBrush(item)) continue;
            if (!name.equals(item.getCustomName())) {
                inventory.setItem(entry.getKey(), item.clone().setCustomName(name));
            }
            return true;
        }
        Item shovel = new ItemShovelWood();
        shovel.setNamedTag(new CompoundTag().putByte(TAG, 1));
        shovel.setCustomName(name);
        return inventory.addItem(shovel).length == 0;
    }

    void activate(Player player, String mode, int radius, int strength) {
        if (radius == 0 && clipboard.buffer(player) == null) {
            messages.send(player, "clipboard-empty");
            return;
        }
        if (clipboard.previewing(player)) {
            messages.send(player, "paste-active");
            return;
        }
        if (!ensureBrush(player)) {
            messages.send(player, "full");
            return;
        }
        Binding binding = new Binding(radius, strength);
        Binding old = bindings.put(player.getUniqueId(), binding);
        if (old != null) hide(player, old, true);
        messages.send(player, "brush-active", "type", mode);
    }

    void off(Player player) {
        Binding binding = bindings.remove(player.getUniqueId());
        if (binding != null) hide(player, binding, true);
        messages.send(player, "brush-off");
    }

    private Bounds area(Player player, Binding binding, Point hit, Point adjacent) {
        int r = binding.radius;
        if (r == 0) return clipboard.buffer(player).bounds(adjacent, 0);
        var level = player.getLevel();
        return new Bounds(hit.x() - r, Math.max(level.getMinBlockY(), hit.y() - r), hit.z() - r,
                hit.x() + r, Math.min(level.getMaxBlockY(), hit.y() + r), hit.z() + r);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        if (event.getAction() != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        Binding binding = bindings.get(player.getUniqueId());
        if (binding == null || !Selections.real(player) || !player.hasPermission(Main.PERMISSION)
                || clipboard.previewing(player) || !isBrush(player.getInventory().getItemInHand())) return;
        event.setCancelled(true);
        int tick = player.getServer().getTick();
        if (binding.lastUse != null && tick - binding.lastUse < settings.brushCooldown()) return;
        binding.lastUse = tick;
        var block = event.getBlock();
        Point hit = new Point(block.getFloorX(), block.getFloorY(), block.getFloorZ());
        if (binding.radius == 0) {
            queue.transfer(player, Transfer.paste(clipboard.buffer(player), hit.step(event.getFace()), 0), null);
        } else {
            queue.brush(player, new Terrain(area(player, binding, hit, hit), binding.strength));
        }
    }

    private void hide(Player player, Binding binding, boolean restore) {
        if (binding.displayed == null) return;
        binding.displayed = null;
        if (!clipboard.previewing(player)) selections.endPreview(player, restore);
    }

    @Override
    public void run() {
        var server = Server.getInstance();
        int tick = server.getTick();
        bindings.forEach((id, binding) -> {
            Player player = server.getPlayer(id).orElse(null);
            if (!Selections.real(player)) return;
            if (clipboard.previewing(player) || !player.hasPermission(Main.PERMISSION)
                    || !isBrush(player.getInventory().getItemInHand())) {
                hide(player, binding, true);
                return;
            }
            Aim aim = Aim.trace(player, 6);
            if (aim.hit() == null) {
                hide(player, binding, true);
                return;
            }
            Bounds area = area(player, binding, aim.hit(), aim.adjacent());
            if (!area.equals(binding.displayed) || tick - binding.refreshed >= 20) {
                selections.preview(player, area);
                binding.displayed = area;
                binding.refreshed = tick;
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void change(EntityLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && Selections.real(player)) {
            Binding binding = bindings.get(player.getUniqueId());
            if (binding != null) hide(player, binding, false);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        bindings.remove(event.getPlayer().getUniqueId());
    }
}
