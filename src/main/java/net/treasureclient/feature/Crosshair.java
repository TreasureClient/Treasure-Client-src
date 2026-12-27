package net.treasureclient.feature;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.treasureclient.compat.Gfx;
import net.treasureclient.compat.V;
import net.treasureclient.core.Config;
import net.treasureclient.core.Mods;
import net.treasureclient.ui.Ui;

/** Custom Crosshair (replaces Minecraft's) and Crosshair Addons (drawn around either one). */
public final class Crosshair {
    private Crosshair() {}

    private static long hitAt, shieldBreakAt, boostAt, boostUntil;
    // shield break: your axe hit a player who was blocking; if their shield drops right after, it broke
    private static int shieldTarget = -1;
    private static long shieldHitAt;

    public static boolean ours() {
        return Config.get().on("crosshair");
    }

    /** Minecraft only draws the crosshair in first person, and not for a spectator looking at nothing. */
    private static boolean visible(Minecraft mc) {
        return mc.player != null && !V.hudHidden() && mc.options.getCameraType().isFirstPerson()
            && !(mc.player.isSpectator() && mc.crosshairPickEntity == null);
    }

    // ------------------------------------------------------------------ the crosshair

    public static void draw() {
        Minecraft mc = Minecraft.getInstance();
        if (!visible(mc)) return;
        Ui.begin();
        try {
            Config c = Config.get();
            float cx = Ui.vw / 2f, cy = Ui.vh / 2f;
            float size = clamp(c.num("crosshairSize", 22), 12, 40);
            float t = clamp(c.num("crosshairThickness", 2), 1, 5);
            float gap = clamp(c.num("crosshairGap", 3), 0, 8);
            int a = Math.round(255 * clamp(c.num("crosshairOpacity", 100), 20, 100) / 100f);
            int col = a << 24 | Mods.color("crosshairColor");
            float half = size / 2f, arm = Math.max(1f, half - gap);
            switch (c.str("crosshairStyle", "cross")) {
                case "dot" -> Ui.circle(cx, cy, Math.max(t, size / 8f), col);
                case "tshape" -> {
                    Ui.rect(cx - half, cy - t / 2f, arm, t, col);
                    Ui.rect(cx + gap, cy - t / 2f, arm, t, col);
                    Ui.rect(cx - t / 2f, cy + gap, t, arm, col);
                }
                default -> {
                    Ui.rect(cx - half, cy - t / 2f, arm, t, col);
                    Ui.rect(cx + gap, cy - t / 2f, arm, t, col);
                    Ui.rect(cx - t / 2f, cy - half, t, arm, col);
                    Ui.rect(cx - t / 2f, cy + gap, t, arm, col);
                }
            }
            // the attack cooldown, when Minecraft's Attack Indicator is set to Crosshair
            if (mc.options.attackIndicator().get() == AttackIndicatorStatus.CROSSHAIR) {
                float f = mc.player.getAttackStrengthScale(0f);
                if (f < 1f) {
                    float w = 16, y = cy + half + 4;
                    Ui.rect(cx - w / 2, y, w, 2, 0x66000000);
                    Ui.rect(cx - w / 2, y, w * f, 2, col | 0xFF000000);
                }
            }
        } finally {
            Ui.end();
        }
    }

    // ------------------------------------------------------------------ the addons

    /** An arrow you shot hit a player (Minecraft plays the "ding" for this). */
    public static void arrowHit() {
        if (Config.get().flag("chHit", true)) hitAt = System.currentTimeMillis();
    }

    /** One of your melee hits landed (the hit marker is for hits on players, like the browser client). */
    public static void meleeHit(int entityId) {
        if (!Config.get().flag("chHitMelee", false)) return;
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(entityId) instanceof Player) hitAt = System.currentTimeMillis();
    }

    /** You swung at an entity. */
    public static void attacked(Player you, Entity target) {
        if (target instanceof Player p && p.isBlocking() && you.getMainHandItem().is(ItemTags.AXES)) {
            shieldTarget = p.getId();
            shieldHitAt = System.currentTimeMillis();
        }
    }

    /** You used an item: a firework while gliding is a boost. */
    public static void usedItem(Player you, ItemStack stack) {
        if (!stack.is(Items.FIREWORK_ROCKET) || !you.isFallFlying()) return;
        Fireworks fw = stack.get(DataComponents.FIREWORKS);
        int flight = fw == null ? 1 : fw.flightDuration();
        long ticks = 10L * (flight + 1) + 5; // Minecraft adds 0-11 random ticks: use the middle
        boostAt = System.currentTimeMillis();
        boostUntil = boostAt + ticks * 50;
    }

    public static void tick(Minecraft mc) {
        if (shieldTarget < 0 || mc.level == null) return;
        long now = System.currentTimeMillis();
        if (now - shieldHitAt > 600) {
            shieldTarget = -1;
            return;
        }
        Entity e = mc.level.getEntity(shieldTarget);
        if (e instanceof Player p && !p.isBlocking() && now - shieldHitAt > 50) {
            shieldTarget = -1;
            if (Config.get().flag("chShieldBreak", false)) shieldBreakAt = now;
        }
    }

    // The browser client's icons: pixels on the 15 x 15 crosshair grid (x, y pairs, 0,0 = the crosshair's
    // top-left corner), drawn like the crosshair itself, inverting what's behind them, so they're see-through.
    private static final int[] TARGET = {4,4,5,4,9,4,10,4,4,5,10,5,4,10,5,10,9,10,10,10,4,9,10,9};
    private static final int[] ELYTRA = {1,4,1,5,1,6,1,7,2,3,2,8,2,9,3,3,3,10,3,11,4,2,4,11,5,2,5,10,6,2,6,3,6,4,6,5,6,6,6,7,6,8,6,9,
        7,2,7,3,8,2,8,3,8,4,8,5,8,6,8,7,8,8,8,9,9,2,9,10,10,2,10,11,11,3,11,10,11,11,12,3,12,8,12,9,13,4,13,5,13,6,13,7};
    private static final int[] ROCKET = {12,5,2,6,3,6,4,6,5,6,6,6,7,6,8,6,9,6,10,6,11,6,12,6,13,6,1,7,2,7,3,7,4,7,5,7,6,7,7,7,8,7,9,7,
        10,7,11,7,12,7,13,7,1,8,12,8,2,9,2,10};
    private static final int[] HIT = {3,3,11,3,4,4,10,4,5,5,9,5,5,9,9,9,4,10,10,10,3,11,11,11};
    private static final int[] SHIELD = {4,5,5,5,6,5,7,5,8,5,9,5,10,5,4,6,10,6,4,7,10,7,4,8,10,8,4,9,10,9,4,10,10,10,5,11,9,11,6,12,7,12,8,12};
    private static final int[][] SHIELD_BREAK = {SHIELD,
        {3,5,4,5,5,5,9,5,10,5,11,5,3,6,11,6,3,7,11,7,3,8,11,8,3,9,11,9,3,10,11,10,4,11,10,11,5,12,9,12,6,12,8,12},
        {2,5,4,5,10,5,11,5,2,6,12,6,2,7,12,7,12,8,2,9,12,9,2,10,12,10,3,11,10,12},
        {1,5,3,5,11,5,1,7,13,7,1,9,13,9,13,10,2,11,10,12},
        {2,5,0,7,14,7,14,9,1,11,12,12}};
    private static final int OFF_ELYTRA = 11, OFF_ROCKET = 19;
    private static final float OFF_SHIELD = 8.5f;
    private static final long HIT_MS = 400, BREAK_FRAME_MS = 70;

    public static void addons() {
        Minecraft mc = Minecraft.getInstance();
        if (!Config.get().on("chAddons") || !visible(mc)) return;
        Config c = Config.get();
        LocalPlayer you = mc.player;
        long now = System.currentTimeMillis();
        var win = mc.getWindow();
        int left = (win.getGuiScaledWidth() - 15) / 2, top = (win.getGuiScaledHeight() - 15) / 2; // like Minecraft's crosshair
        Entity t = mc.crosshairPickEntity;
        if (c.flag("chTarget", true) && t instanceof net.minecraft.world.entity.LivingEntity le && le.isAlive() && !t.isInvisible()
            && (t instanceof Player || (c.flag("chMobs", false) && t instanceof Enemy)))
            put(TARGET, left, top);
        if (c.flag("chElytra", true) && you.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA))
            put(ELYTRA, left, top + OFF_ELYTRA);
        if (c.flag("chRocket", true) && you.isFallFlying() && now < boostUntil) {
            float prog = Math.max(0.07f, (boostUntil - now) / (float) Math.max(1, boostUntil - boostAt));
            putCut(ROCKET, left, top + OFF_ROCKET, prog);
        } else if (now >= boostUntil) {
            boostUntil = 0;
        }
        if (hitAt > 0 && now - hitAt < HIT_MS) put(HIT, left, top);
        boolean breaking = c.flag("chShieldBreak", false) && shieldBreakAt > 0 && now - shieldBreakAt < BREAK_FRAME_MS * SHIELD_BREAK.length;
        int[] shield = breaking ? SHIELD_BREAK[(int) ((now - shieldBreakAt) / BREAK_FRAME_MS)]
            : c.flag("chShieldUp", false) && t instanceof Player p && p.isBlocking() ? SHIELD : null;
        if (shield != null) {
            var pose = Gfx.pose();
            pose.pushMatrix();
            pose.translate(0, OFF_SHIELD - (int) OFF_SHIELD); // the half pixel
            put(shield, left, top + (int) OFF_SHIELD);
            pose.popMatrix();
        }
    }

    private static void put(int[] px, int x, int y) {
        for (int i = 0; i < px.length; i += 2) Gfx.fillInvert(x + px[i], y + px[i + 1], x + px[i] + 1, y + px[i + 1] + 1);
    }

    /** Only the left part of the icon ({@code prog} of its width): the rocket boost running out. */
    private static void putCut(int[] px, int x, int y, float prog) {
        int minX = 99, maxX = -1;
        for (int i = 0; i < px.length; i += 2) {
            minX = Math.min(minX, px[i]);
            maxX = Math.max(maxX, px[i]);
        }
        int cut = minX + Math.max(1, (int) Math.ceil(prog * (maxX - minX + 1)));
        for (int i = 0; i < px.length; i += 2)
            if (px[i] < cut) Gfx.fillInvert(x + px[i], y + px[i + 1], x + px[i] + 1, y + px[i + 1] + 1);
    }

    private static float clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
