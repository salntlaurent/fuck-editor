package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.entity.EntityLevelChangeEvent;
import cn.nukkit.event.player.PlayerAnimationEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.event.server.DataPacketReceiveEvent;
import cn.nukkit.inventory.transaction.data.UseItemData;
import cn.nukkit.network.protocol.AnimatePacket;
import cn.nukkit.network.protocol.InventoryTransactionPacket;
import cn.nukkit.network.protocol.PlayerAuthInputPacket;
import cn.nukkit.network.protocol.types.AuthInputAction;
import salntlaurent.fuckeditor.Main;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.engine.EditQueue;
import salntlaurent.fuckeditor.selection.Selections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ClipboardService implements Listener, Runnable {
    private final Map<UUID, Clipboard> buffers = new HashMap<>();
    private final Map<UUID, Preview> previews = new HashMap<>();
    private final Settings settings;
    private final Messages messages;
    private final Selections selections;
    private final EditQueue queue;

    public ClipboardService(Settings settings, Messages messages, Selections selections, EditQueue queue) {
        this.settings = settings;
        this.messages = messages;
        this.selections = selections;
        this.queue = queue;
    }

    public Clipboard buffer(Player player) {
        return buffers.get(player.getUniqueId());
    }

    public boolean canLoad(Player player) {
        if (previewing(player)) {
            messages.send(player, "paste-active");
            return false;
        }
        return queue.available(player);
    }

    public boolean load(Player player, Clipboard previous, Clipboard copy) {
        if (previous != buffer(player)) {
            messages.send(player, "schem-changed");
            return false;
        }
        if (!canLoad(player)) return false;
        buffers.put(player.getUniqueId(), copy);
        return true;
    }

    public boolean previewing(Player player) {
        return previews.containsKey(player.getUniqueId());
    }

    void capture(Player player, Transfer.Kind kind) {
        UUID id = player.getUniqueId();
        if (previews.containsKey(id)) {
            messages.send(player, "paste-active");
            return;
        }
        var bounds = selections.bounds(player);
        if (bounds == null) {
            messages.send(player, "missing");
            return;
        }
        Point hit = Aim.trace(player, settings.previewRange()).hit();
        Point anchor = hit != null && bounds.contains(hit.x(), hit.y(), hit.z()) ? hit : Point.base(bounds);
        queue.transfer(player, Transfer.capture(bounds, anchor, kind, selections.ignoresAir(player)), copy -> buffers.put(id, copy));
    }

    void paste(Player player) {
        UUID id = player.getUniqueId();
        if (previews.containsKey(id)) {
            stop(player, true);
            messages.send(player, "paste-cancel");
            return;
        }
        if (!queue.available(player)) return;
        Clipboard copy = buffers.get(id);
        if (copy == null) {
            messages.send(player, "clipboard-empty");
            return;
        }
        int tick = player.getServer().getTick();
        Preview preview = new Preview(player, copy, tick);
        previews.put(id, preview);
        preview.render(player, tick, settings, selections, messages);
        messages.send(player, "paste-air-hint");
    }

    void pasteAction(Player player, boolean confirm) {
        Preview preview = previews.get(player.getUniqueId());
        if (preview == null || preview.world != player.getLevel().getId()) {
            messages.send(player, "paste-inactive");
        } else if (confirm) {
            if (preview.locked()) confirm(player, preview);
            else messages.send(player, "paste-not-fixed");
        } else {
            int tick = player.getServer().getTick();
            preview.lock(tick);
            preview.render(player, tick, settings, selections, messages);
        }
    }

    private void confirm(Player player, Preview preview) {
        if (queue.transfer(player, preview.transfer(), null)) stop(player, true);
    }

    private void stop(Player player, boolean restore) {
        if (previews.remove(player.getUniqueId()) == null) return;
        selections.endPreview(player, restore);
        player.sendActionBar("", 0, 1, 0);
    }

    private void click(Player player, Preview preview, boolean right, boolean sneak) {
        if (!Selections.real(player) || !player.hasPermission(Main.PERMISSION) || player.getLevel().getId() != preview.world) {
            stop(player, false);
            return;
        }
        int tick = player.getServer().getTick();
        switch (preview.click(player, tick, right, sneak, settings)) {
            case CANCEL -> {
                stop(player, true);
                messages.send(player, "paste-cancel");
            }
            case CONFIRM -> confirm(player, preview);
            case CONTINUE -> preview.render(player, tick, settings, selections, messages);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void input(DataPacketReceiveEvent event) {
        if (previews.isEmpty() || !(event.getPacket() instanceof PlayerAuthInputPacket input)) return;
        Player player = event.getPlayer();
        Preview preview = previews.get(player.getUniqueId());
        if (preview == null || !Selections.real(player)) return;
        var transaction = input.getItemUseTransaction();
        boolean use = transaction == null
                ? input.getInputData().contains(AuthInputAction.START_USING_ITEM)
                : transaction.transactionData instanceof UseItemData data
                && data.actionType == InventoryTransactionPacket.USE_ITEM_ACTION_CLICK_AIR;
        preview.useInput(player.getServer().getTick(), use, player.isSneaking());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void interact(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Preview preview = previews.get(player.getUniqueId());
        if (preview == null || event.getAction() == PlayerInteractEvent.Action.PHYSICAL || !Selections.real(player)) return;
        event.setCancelled(true);
        boolean right = event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                || event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_AIR;
        click(player, preview, right, player.isSneaking());
    }

    @EventHandler
    public void swing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        Preview preview = previews.get(player.getUniqueId());
        if (preview != null && event.getAnimationType() == AnimatePacket.Action.SWING_ARM && Selections.real(player)) {
            preview.swing(player.getServer().getTick(), player.isSneaking());
        }
    }

    @EventHandler
    public void breakBlock(BlockBreakEvent event) {
        if (previews.containsKey(event.getPlayer().getUniqueId()) && Selections.real(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void change(EntityLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && Selections.real(player)) stop(player, false);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        previews.remove(id);
        buffers.remove(id);
    }

    @Override
    public void run() {
        if (previews.isEmpty()) return;
        Server server = Server.getInstance();
        int tick = server.getTick();
        for (UUID id : previews.keySet().toArray(UUID[]::new)) {
            Player player = server.getPlayer(id).orElse(null);
            Preview preview = previews.get(id);
            if (!Selections.real(player)) {
                previews.remove(id);
            } else if (player.getLevel().getId() != preview.world || !player.hasPermission(Main.PERMISSION)) {
                stop(player, false);
            } else if (preview.useDue(tick)) {
                click(player, preview, true, preview.sneakUse());
            } else if (preview.swingDue(tick)) {
                click(player, preview, false, preview.sneakSwing());
            } else if ((tick & 1) == 0) {
                preview.render(player, tick, settings, selections, messages);
            }
        }
    }

    public void close() {
        for (UUID id : previews.keySet().toArray(UUID[]::new)) {
            Server.getInstance().getPlayer(id).ifPresent(player -> stop(player, false));
        }
        previews.clear();
        buffers.clear();
    }
}
