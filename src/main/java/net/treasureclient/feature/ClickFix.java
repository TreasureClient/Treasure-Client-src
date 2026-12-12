package net.treasureclient.feature;

/**
 * Click Fix: right clicks that Minecraft would throw away still count.
 *
 * Minecraft handles clicks 20 times a second, always left before right, and ignores a right click
 * while you're breaking a block. So a right click is lost, and you see your hand mine instead, when:
 *  - you click right then left within one tick (the left one runs first and starts mining);
 *  - you let go of left just before clicking right (mining only stops at the end of the tick);
 *  - the right click overlaps the end of a left click (fast crystals, webs, block clutching).
 *
 * Here the right click waits one tick (1/20 s) for the mining to stop, and then runs in its normal
 * place. Servers see exactly what they would see if you had pressed it that bit later. It never adds
 * a click, never repeats one, never places faster than you click and never mines and places at once.
 * Mining that has been going for a while with left held down is left alone, like in Minecraft.
 *
 * Only the decisions are in here (no Minecraft classes), see ClickFixMixin for where they're used.
 */
public final class ClickFix {
    private ClickFix() {}

    /** Mining that started longer ago than this many ticks is on purpose: right click stays ignored. */
    private static final int FRESH = 6;
    private static final int MAX = 3;

    private static long ticks, lastBegin = -10, presses;
    /** When each button was first pressed since the last tick (0 = it wasn't). */
    private static long useAt, attackAt;
    /** Clicks waiting for the next tick, and the hotbar slot the right click was meant for. */
    private static int heldUse, heldAttack, heldSlot;
    private static int replaying;
    private static boolean stopMining;
    private static int mining;

    /** A button went down (in the order you really pressed them). */
    public static void pressed(boolean attack) {
        presses++;
        if (attack && attackAt == 0) attackAt = presses;
        if (!attack && useAt == 0) useAt = presses;
    }

    public static void tick() {
        ticks++;
    }

    public static void reset() {
        heldUse = heldAttack = replaying = mining = 0;
        stopMining = false;
        useAt = attackAt = 0;
    }

    /** Click counts for this tick, after {@link #begin}. */
    public static int useClicks, attackClicks;

    /**
     * Before Minecraft handles this tick's clicks.
     * @param canSwap the left click would only start mining a block (a hit on a player or mob is never delayed)
     */
    public static void begin(int use, int attack, boolean canSwap) {
        if (lastBegin != ticks - 1) { // a menu was open in between: forget what was waiting
            heldUse = heldAttack = 0;
            stopMining = false;
            mining = 0;
        }
        lastBegin = ticks;
        int oldAttack = heldAttack, all = attack + oldAttack;
        replaying = heldUse;
        heldUse = heldAttack = 0;
        boolean useFirst = canSwap && all > 0
            && (replaying > 0 || (oldAttack == 0 && use > 0 && useAt != 0 && attackAt != 0 && useAt < attackAt));
        useAt = attackAt = 0;
        useClicks = use + replaying;
        if (useFirst) {
            heldAttack = Math.min(MAX, all);
            attackClicks = 0;
        } else {
            attackClicks = all;
            if (all > 0) stopMining = false; // you pressed left again
        }
    }

    /** Minecraft is about to use the item for one right click. False = not now (it waits, or it's void). */
    public static boolean use(boolean destroying, boolean attackDown, int slot) {
        if (replaying > 0) {
            replaying--;
            if (slot != heldSlot) return false; // you changed to another item: don't use that one by accident
        }
        if (!destroying || (attackDown && mining > FRESH)) return true;
        if (heldUse == 0) heldSlot = slot;
        if (heldUse < MAX) heldUse++;
        stopMining = true;
        return false;
    }

    /** Whether Minecraft should keep mining this tick. */
    public static boolean mine(boolean attackDown, boolean useDown, boolean destroying) {
        if (stopMining && !useDown && heldUse == 0) stopMining = false;
        boolean go = attackDown && !stopMining && heldAttack == 0;
        mining = go && destroying ? mining + 1 : 0;
        return go;
    }
}
