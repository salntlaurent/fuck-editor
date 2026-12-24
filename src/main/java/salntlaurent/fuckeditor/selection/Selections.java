package salntlaurent.fuckeditor.selection;

import cn.nukkit.Player;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.entity.EntityLevelChangeEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.item.Item;
import cn.nukkit.item.ItemID;
import cn.nukkit.math.Vector3;
import cn.nukkit.nbt.tag.CompoundTag;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;

public final class Selections implements Listener {
    private static final String TAG = "fuckeditor_wand";
    private final Map<UUID, Points> points = new HashMap<>();
    private final Outline outline = new Outline();
    private final Set<UUID> previews = new HashSet<>();
    private final Messages messages;
    private final boolean visible;

    private record Point(int x, int y, int z) {
        Point shift(Move move) {
            return new Point(x + (move.to().minX() - move.from().minX()),
                    y + (move.to().minY() - move.from().minY()),
                    z + (move.to().minZ() - move.from().minZ()));
        }
    }
    private record Points(int world, Point first, Point second, boolean ignoreAir) {}

    public Selections(Messages messages, boolean visible) {
        this.messages = messages;
        this.visible = visible;
    }

    public static boolean real(Player player) {
        return player != null && player.isOnline() && player.getUniqueId() != null
                && player.getServer().getPlayer(player.getUniqueId()).orElse(null) == player;
    }

    public void give(Player player) {
        Item axe = Item.get(ItemID.WOODEN_AXE);
        axe.setNamedTag(new CompoundTag().putByte(TAG, 1));
        axe.setCustomName(messages.text("wand-name"));
        messages.send(player, player.getInventory().addItem(axe).length == 0 ? "wand" : "full");
    }

    public Bounds bounds(Player player) {
        Points pair = points.get(player.getUniqueId());
        if (pair == null || pair.world != player.getLevel().getId() || pair.first == null || pair.second == null) return null;
        Point a = pair.first;
        Point b = pair.second;
        return new Bounds(Math.min(a.x,b.x), Math.min(a.y,b.y), Math.min(a.z,b.z),
                Math.max(a.x,b.x), Math.max(a.y,b.y), Math.max(a.z,b.z));
    }

    public boolean ignoresAir(Player player) {
        Points pair = points.get(player.getUniqueId());
        return pair != null && pair.world == player.getLevel().getId() && pair.ignoreAir;
    }

    public void toggleAir(Player player) {
        if (bounds(player) == null) {
            messages.send(player, "missing");
            return;
        }
        UUID id = player.getUniqueId();
        Points pair = points.get(id);
        boolean enabled = !pair.ignoreAir;
        points.put(id, new Points(pair.world, pair.first, pair.second, enabled));
        messages.send(player, enabled ? "compress-on" : "compress-off");
    }

    public void shift(Player player, Move move) {
        if (!move.from().equals(bounds(player))) return;
        Points pair = points.get(player.getUniqueId());
        points.put(player.getUniqueId(), new Points(pair.world, pair.first.shift(move), pair.second.shift(move), pair.ignoreAir));
        show(player, move.to());
    }

    public boolean clear(Player player) {
        boolean selected = points.remove(player.getUniqueId()) != null;
        if (!previews.contains(player.getUniqueId())) outline.clearOutline(player);
        return selected;
    }

    public void preview(Player player, Bounds area) {
        previews.add(player.getUniqueId());
        outline.showOutline(player, area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ());
    }

    public void endPreview(Player player, boolean restore) {
        if (!previews.remove(player.getUniqueId())) return;
        outline.clearOutline(player);
        Bounds area = bounds(player);
        if (restore && area != null) show(player, area);
    }

    public void select(Player player, Vector3 pos, boolean first) {
        select(player, pos, first, false);
    }

    private void select(Player player, Vector3 pos, boolean first, boolean fromWand) {
        Point point = new Point(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ());
        if (!player.getLevel().isYInRange(point.y)) {
            messages.send(player, "height");
            return;
        }
        int world = player.getLevel().getId();
        Points old = points.get(player.getUniqueId());
        if (old == null || old.world != world) old = new Points(world, null, null, false);
        boolean same = point.equals(first ? old.first : old.second);
        if (fromWand && same) return;
        if (!same) points.put(player.getUniqueId(), first ? new Points(world, point, old.second, false)
                : new Points(world, old.first, point, false));
        messages.send(player, "point", "number", first ? 1 : 2, "x", point.x, "y", point.y, "z", point.z);
        Bounds b = bounds(player);
        if (b == null) return;
        messages.send(player, "size", "x", b.width(), "y", b.height(), "z", b.depth());
        show(player, b);
    }

    private void show(Player player, Bounds b) {
        if (visible && !previews.contains(player.getUniqueId())) {
            outline.showOutline(player, b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
        }
    }

    public static boolean isWand(Item item) {
        return item != null && item.getId() == ItemID.WOODEN_AXE && item.hasCompoundTag()
                && item.getNamedTag().contains(TAG);
    }

    private boolean wand(Player player, Item item) {
        return isWand(item) && real(player) && player.hasPermission(Main.PERMISSION);
    }

    @EventHandler(ignoreCancelled = true)
    public void interact(PlayerInteractEvent event) {
        var action = event.getAction();
        if (action != PlayerInteractEvent.Action.LEFT_CLICK_BLOCK && action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        if (!wand(event.getPlayer(), event.getItem())) return;
        event.setCancelled(true);
        select(event.getPlayer(), event.getBlock(), action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK, true);
    }

    @EventHandler
    public void breakBlock(BlockBreakEvent event) {
        if (wand(event.getPlayer(), event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void change(EntityLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && real(player)) {
            clear(player);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        points.remove(id);
        previews.remove(id);
        outline.removePlayer(id);
    }

    public void close() {
        outline.clearAll();
        points.clear();
        previews.clear();
    }
}
