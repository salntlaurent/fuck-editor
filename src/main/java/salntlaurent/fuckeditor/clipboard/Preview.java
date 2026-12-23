package salntlaurent.fuckeditor.clipboard;

import cn.nukkit.Player;
import cn.nukkit.math.BlockFace;
import salntlaurent.fuckeditor.config.Messages;
import salntlaurent.fuckeditor.config.Settings;
import salntlaurent.fuckeditor.selection.Bounds;
import salntlaurent.fuckeditor.selection.Selections;

final class Preview {
    enum Result { CONTINUE, CANCEL, CONFIRM }

    private final Clipboard clipboard;
    final int world;
    private Point anchor;
    private int turns;
    private boolean locked;
    private int lastInput;
    private int lockedAt;
    private int lastRender;
    private int swingAt;
    private boolean swinging;
    private boolean sneakSwing;
    private boolean usingItem;
    private boolean pendingUse;
    private int useAt;
    private boolean sneakUse;
    private Bounds displayed;

    Preview(Player player, Clipboard clipboard, int tick) {
        this.clipboard = clipboard;
        world = player.getLevel().getId();
        lastInput = tick - 10;
    }

    void swing(int tick, boolean sneak) {
        if (!pendingUse && !swinging && tick - lastInput >= 5) {
            swinging = true;
            swingAt = tick;
            sneakSwing = sneak;
        }
    }

    void useInput(int tick, boolean use, boolean sneak) {
        if (use && !usingItem && tick - lastInput >= 4) {
            pendingUse = true;
            useAt = tick;
            sneakUse = sneak;
            swinging = false;
        }
        usingItem = use;
    }

    boolean useDue(int tick) {
        return pendingUse && tick != useAt;
    }

    boolean sneakUse() {
        return sneakUse;
    }

    boolean locked() {
        return locked;
    }

    void lock(int tick) {
        locked = true;
        lockedAt = tick;
        lastInput = tick;
        pendingUse = false;
        swinging = false;
        displayed = null;
    }

    boolean swingDue(int tick) {
        return swinging && tick - swingAt >= 2;
    }

    boolean sneakSwing() {
        return sneakSwing;
    }

    Result click(Player player, int tick, boolean right, boolean sneak, Settings settings) {
        pendingUse = false;
        swinging = false;
        int elapsed = tick - lastInput;
        lastInput = tick;
        if (elapsed < 4) return Result.CONTINUE;
        if (sneak && !right) return Result.CANCEL;
        if (right) {
            if (!locked) {
                lock(tick);
            } else if (sneak) {
                locked = false;
            } else if (tick - lockedAt >= settings.confirmDelay()) {
                return Result.CONFIRM;
            }
        } else if (locked) {
            BlockFace face = player.pitch <= -45 ? BlockFace.UP : player.pitch >= 45 ? BlockFace.DOWN : player.getDirection();
            anchor = anchor.step(face);
        } else {
            turns = (turns + 1) & 3;
        }
        displayed = null;
        return Result.CONTINUE;
    }

    Transfer transfer() {
        return Transfer.paste(clipboard, anchor, turns);
    }

    void render(Player player, int tick, Settings settings, Selections selections, Messages messages) {
        if (!locked) anchor = Aim.trace(player, settings.previewRange()).adjacent();
        Bounds area = clipboard.bounds(anchor, turns);
        boolean refresh = displayed == null || tick - lastRender >= 20;
        if (!area.equals(displayed) || tick - lastRender >= 20) selections.preview(player, area);
        displayed = area;
        if (!refresh) return;
        lastRender = tick;
        String text = messages.format(locked ? "paste-fixed" : "paste-free",
                "width", area.width(), "height", area.height(), "depth", area.depth(),
                "x", anchor.x(), "y", anchor.y(), "z", anchor.z(), "angle", turns * 90);
        player.sendActionBar(text, 0, 30, 0);
    }
}
