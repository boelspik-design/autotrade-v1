package com.example.autotrader;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.SelectMerchantTradeC2SPacket;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.VillagerProfession;

import java.util.*;

/** Fully automatic loop: find farmer -> path to it (crawl tunnels included) -> trade -> next farmer. */
public final class TradeBot {
    private enum State { SEARCH, WALK, INTERACT, TRADING, SELL_WAIT, SELL }

    // ---- settings ----
    private static final double SEARCH_RADIUS = 48;      // blocks
    private static final double REACH = 2.6;             // blocks
    private static final long   TRADED_COOLDOWN = 6000;  // ticks before revisiting a villager (5 min)
    private static final long   FAIL_COOLDOWN = 1200;    // ticks before retrying a villager we couldn't reach

    private boolean enabled;
    private State state = State.SEARCH;
    private long tick;

    private VillagerEntity target;
    private List<BlockPos> path = List.of();
    private int pathIndex, pathAge, stuckTicks, repaths, interactTicks, idleTicks;
    private Vec3d lastPos = Vec3d.ZERO;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    private int tradeTicks, waitTicks, settle, selectedOffer = -1, tradesDone;

    // ------------------------------------------------------------------ control

    private int totalTrades;
    private int sellTicks, sellNoProgress, sellEndWait, lastRemaining = -1, sellCooldown;
    private boolean justSold, abortFull, skippedPrice;
    private long lastDiag = -1000;

    public boolean isEnabled() { return enabled; }

    public int totalTrades() { return totalTrades; }

    public String stateName() { return enabled ? state.name().toLowerCase().replace('_', ' ') : "idle"; }

    public String status() {
        String s = enabled ? "Running (" + state.name().toLowerCase() + ")" : "Stopped";
        return s + "  |  trades this session: " + totalTrades;
    }

    public void toggle(MinecraftClient mc) {
        if (enabled) stop(mc, "Auto Trader: OFF"); else start(mc);
    }

    public void start(MinecraftClient mc) {
        if (enabled) return;
        if (Config.selectedCount() == 0) { msg(mc, "Auto Trader: pick at least one item first (K)"); return; }
        enabled = true;
        resetTarget();
        cooldown.clear();
        msg(mc, "Auto Trader: ON");
    }

    public void stop(MinecraftClient mc, String message) {
        enabled = false;
        releaseKeys(mc);
        if (mc.player != null && (mc.currentScreen instanceof MerchantScreen || state == State.SELL)) mc.player.closeHandledScreen();
        resetTarget();
        if (message != null) msg(mc, message);
    }

    private void resetTarget() {
        target = null; path = List.of(); pathIndex = 0; pathAge = 0; stuckTicks = 0;
        repaths = 0; interactTicks = 0; state = State.SEARCH;
    }

    // --------------------------------------------------------------------- tick

    public void onTick(MinecraftClient mc) {
        if (!enabled) return;
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null || !p.isAlive()) { stop(mc, null); return; }
        tick++;

        if (mc.currentScreen instanceof MerchantScreen ms) {
            releaseKeys(mc);
            if (state != State.TRADING) {
                state = State.TRADING;
                tradeTicks = 0; waitTicks = 0; settle = 0; selectedOffer = -1; tradesDone = 0;
            }
            tickTrade(mc, ms);
            return;
        }
        if (state == State.SELL_WAIT || state == State.SELL) { releaseKeys(mc); tickSell(mc, p); return; }
        if (mc.currentScreen != null) { releaseKeys(mc); return; }   // chat, pause menu, etc.
        if (state == State.TRADING) { state = State.SEARCH; target = null; }

        switch (state) {
            case SEARCH -> tickSearch(mc, p, w);
            case WALK -> tickWalk(mc, p, w);
            case INTERACT -> tickInteract(mc, p);
            default -> {}
        }
    }

    // ------------------------------------------------------------------- search

    private void tickSearch(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w) {
        releaseKeys(mc);
        if (sellCooldown > 0) { sellCooldown--; return; }
        if (tick % 20 != 0) return;
        if (p.getInventory().getEmptySlot() < 0) {
            if (!Config.autoSell()) { stop(mc, "Auto Trader: inventory full"); return; }
            if (justSold) { stop(mc, "Auto Trader: inventory still full after selling"); return; }
            startSell(mc);
            return;
        }
        justSold = false;
        if (countItem(p, Items.EMERALD) == 0) { stop(mc, "Auto Trader: out of emeralds"); return; }
        if (Config.selectedCount() == 0) { stop(mc, "Auto Trader: no items selected"); return; }
        if (allAtLimit(p)) { stop(mc, "Auto Trader: item limit reached"); return; }

        List<VillagerEntity> farmers = w.getEntitiesByClass(VillagerEntity.class,
                p.getBoundingBox().expand(SEARCH_RADIUS), v -> isCandidate(v));
        farmers.sort(Comparator.comparingDouble(v -> v.squaredDistanceTo(p)));

        int tried = 0;
        for (VillagerEntity v : farmers) {
            if (tried++ >= 5) break;
            Vec3d goal = goalPoint(v);
            List<BlockPos> found = PathFinder.find(w, p.getBlockPos(), goal, REACH, pos -> hasLos(w, pos, v));
            if (found == null) {
                cooldown.put(v.getUuid(), tick + FAIL_COOLDOWN);
                if (tick - lastDiag > 200) {
                    lastDiag = tick;
                    chat(mc, "Auto Trader: no farmer reachable with a clear view (walls/other villagers in the way). " + PathFinder.describe(w, p.getBlockPos()));
                }
                continue;
            }
            target = v; path = found; pathIndex = 0; pathAge = 0; stuckTicks = 0; repaths = 0;
            lastPos = new Vec3d(p.getX(), p.getY(), p.getZ());
            state = State.WALK;
            msg(mc, "Auto Trader: heading to farmer");
            return;
        }
        if (idleTicks++ % 10 == 0) msg(mc, "Auto Trader: no reachable farmer, waiting...");
    }

    private boolean isCandidate(VillagerEntity v) {
        if (!v.isAlive() || v.isBaby()) return false;
        if (!v.getVillagerData().profession().matchesKey(VillagerProfession.FARMER)) return false;
        Long until = cooldown.get(v.getUuid());
        return until == null || tick >= until;
    }

    private static Vec3d goalPoint(VillagerEntity v) {
        return new Vec3d(v.getX(), v.getY() + v.getHeight() / 2.0, v.getZ());
    }

    // --------------------------------------------------------------------- walk

    private void tickWalk(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w) {
        if (target == null || !target.isAlive() || target.isRemoved()) { resetTarget(); return; }

        if (inReach(p, target) && aimPoint(w, p.getEyePos(), target) != null) {
            releaseKeys(mc);
            state = State.INTERACT; interactTicks = 0;
            return;
        }

        pathAge++;
        Vec3d pos = new Vec3d(p.getX(), p.getY(), p.getZ());
        stuckTicks = pos.squaredDistanceTo(lastPos) < 0.0004 ? stuckTicks + 1 : 0;
        lastPos = pos;

        // Re-scan: path blocked/changed, we got stuck, ran out of path, or the villager wandered off.
        boolean villagerMoved = !path.isEmpty() && pathAge % 40 == 0
                && path.get(path.size() - 1).toCenterPos().distanceTo(goalPoint(target)) > 4;
        if (stuckTicks > 30 || pathAge > 1200 || pathIndex >= path.size() || !aheadValid(w) || villagerMoved) {
            if (!repath(mc, p, w)) return;
        }

        BlockPos next = path.get(pathIndex);
        double cx = next.getX() + 0.5, cz = next.getZ() + 0.5;
        double dx = cx - p.getX(), dz = cz - p.getZ();
        double hd = Math.sqrt(dx * dx + dz * dz);
        boolean last = pathIndex == path.size() - 1;

        if (hd < (last ? 0.2 : 0.3) && Math.abs(p.getY() - next.getY()) < 0.8) {
            pathIndex++;
            return;
        }

        p.setYaw((float) (MathHelper.atan2(dz, dx) * 57.29577951308232) - 90f);
        p.setPitch(0f);
        mc.options.forwardKey.setPressed(true);
        mc.options.sprintKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
        mc.options.jumpKey.setPressed(next.getY() > p.getBlockY() && p.isOnGround());
    }

    private boolean aheadValid(ClientWorld w) {
        int end = Math.min(pathIndex + 3, path.size() - 1);
        for (int i = pathIndex; i <= end; i++) {
            if (!PathFinder.standable(w, path.get(i))) return false;
        }
        return true;
    }

    private boolean repath(MinecraftClient mc, ClientPlayerEntity p, ClientWorld w) {
        if (++repaths > 8) { giveUp(mc, FAIL_COOLDOWN); return false; }
        List<BlockPos> found = PathFinder.find(w, p.getBlockPos(), goalPoint(target), REACH,
                pos -> hasLos(w, pos, target));
        if (found == null) { giveUp(mc, FAIL_COOLDOWN); return false; }
        path = found; pathIndex = 0; pathAge = 0; stuckTicks = 0;
        return !found.isEmpty() || inReach(p, target);
    }

    private void giveUp(MinecraftClient mc, long cd) {
        if (target != null) cooldown.put(target.getUuid(), tick + cd);
        releaseKeys(mc);
        resetTarget();
    }

    private static boolean inReach(ClientPlayerEntity p, VillagerEntity v) {
        return v.getBoundingBox().squaredMagnitude(p.getEyePos()) <= REACH * REACH;
    }

    // ----------------------------------------------------------------- interact

    private void tickInteract(MinecraftClient mc, ClientPlayerEntity p) {
        releaseKeys(mc);
        if (target == null || !target.isAlive()) { resetTarget(); return; }
        Vec3d eye = p.getEyePos();
        Vec3d t = inReach(p, target) ? aimPoint(mc.world, eye, target) : null;
        if (t == null) {   // too far or something is in the way: keep walking to a spot with a clear view
            state = State.WALK; pathAge = 0; path = List.of(); pathIndex = 0;
            return;
        }

        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        p.setYaw((float) (MathHelper.atan2(dz, dx) * 57.29577951308232) - 90f);
        p.setPitch((float) -(MathHelper.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 57.29577951308232));

        interactTicks++;
        // Aim first, let the server receive the new rotation, then do a real right-click.
        if (interactTicks % 20 == 4) rightClick(mc, p);
        if (interactTicks > 70) {
            chat(mc, "Auto Trader: villager didn't open - the server may be rejecting the click");
            giveUp(mc, FAIL_COOLDOWN);
        }
    }

    // ---- line of sight (a villager behind a wall can't be clicked, like in the real game) ----

    private static Vec3d aimPoint(World w, Vec3d eye, VillagerEntity v) {
        Box b = v.getBoundingBox();
        double cx = (b.minX + b.maxX) / 2, cz = (b.minZ + b.maxZ) / 2, h = b.maxY - b.minY;
        for (double f : new double[]{0.5, 0.85, 0.2}) {
            Vec3d pt = new Vec3d(cx, b.minY + h * f, cz);
            if (clear(w, eye, pt, v)) return pt;
        }
        return null;
    }

    private static boolean hasLos(World w, BlockPos node, VillagerEntity v) {
        Vec3d eye = new Vec3d(node.getX() + 0.5, node.getY() + PathFinder.eyeHeight(w, node), node.getZ() + 0.5);
        return aimPoint(w, eye, v) != null;
    }

    /** True if nothing (no block, no other villager/mob) is between `from` and `to`. */
    private static boolean clear(World w, Vec3d from, Vec3d to, VillagerEntity target) {
        if (w.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, target)).getType() != HitResult.Type.MISS) return false;

        double maxSq = from.squaredDistanceTo(to);
        for (net.minecraft.entity.Entity e : w.getOtherEntities(target, new Box(from, to).expand(0.5),
                en -> en instanceof net.minecraft.entity.LivingEntity le && le.isAlive()
                        && !(en instanceof net.minecraft.entity.player.PlayerEntity))) {
            Optional<Vec3d> hit = e.getBoundingBox().expand(0.1).raycast(from, to);
            if (hit.isPresent() && from.squaredDistanceTo(hit.get()) < maxSq - 0.01) return false;   // someone is in front
        }
        return true;
    }

    /** Same packet sequence as a real right-click on an entity you are looking at. */
    private void rightClick(MinecraftClient mc, ClientPlayerEntity p) {
        Vec3d eye = p.getEyePos();
        Vec3d end = eye.add(p.getRotationVec(1.0f).multiply(6.0));
        Vec3d hit = target.getBoundingBox().raycast(eye, end).orElse(target.getBoundingBox().getCenter());
        EntityHitResult ehr = new EntityHitResult(target, hit);
        ActionResult r = mc.interactionManager.interactEntityAtLocation(p, target, ehr, Hand.MAIN_HAND);
        if (!r.isAccepted()) r = mc.interactionManager.interactEntity(p, target, Hand.MAIN_HAND);
        if (r.isAccepted()) p.swingHand(Hand.MAIN_HAND);
    }

    // ------------------------------------------------------------------ trading

    private void tickTrade(MinecraftClient mc, MerchantScreen ms) {
        MerchantScreenHandler h = ms.getScreenHandler();
        tradeTicks++;
        if (tradeTicks > 800) { finishTrade(mc); return; }

        TradeOfferList offers = h.getRecipes();
        if (offers.isEmpty()) { if (tradeTicks > 40) finishTrade(mc); return; }
        if (tradeTicks % 2 != 0) return;
        if (settle > 0) { settle--; return; }

        if (selectedOffer < 0) {
            if (mc.player.getInventory().getEmptySlot() < 0) { abortFull = true; finishTrade(mc); return; }
            int idx = pickOffer(mc.player, offers);
            if (idx < 0) { finishTrade(mc); return; }
            h.setRecipeIndex(idx);
            h.switchTo(idx);
            mc.getNetworkHandler().sendPacket(new SelectMerchantTradeC2SPacket(idx));
            selectedOffer = idx; waitTicks = 0;
            return;
        }

        if (h.getSlot(2).hasStack()) {
            mc.interactionManager.clickSlot(h.syncId, 2, 0, SlotActionType.QUICK_MOVE, mc.player);
            tradesDone++; selectedOffer = -1; settle = 3;
            return;
        }
        if (++waitTicks > 12) finishTrade(mc);   // trade sold out / no output
    }

    private int pickOffer(ClientPlayerEntity p, TradeOfferList offers) {
        for (int i = 0; i < offers.size(); i++) {
            TradeOffer o = offers.get(i);
            ItemStack sell = o.getSellItem();
            if (!Config.wants(sell.getItem())) continue;
            int lim = Config.limit();
            if (lim > 0 && countItem(p, sell.getItem()) >= lim) continue;
            if (o.isDisabled()) continue;
            ItemStack a = o.getDisplayedFirstBuyItem(), b = o.getDisplayedSecondBuyItem();
            if (!a.isOf(Items.EMERALD) || !(b.isEmpty() || b.isOf(Items.EMERALD))) continue;   // emerald-only trades
            if (!priceOk(sell, a, b)) { skippedPrice = true; continue; }                       // too expensive
            if (countItem(p, a.getItem()) < a.getCount()) continue;
            if (!b.isEmpty() && countItem(p, b.getItem()) < b.getCount()) continue;
            return i;
        }
        return -1;
    }

    /**
     * Price limits (never pay more than this, cheaper is fine):
     *   apples          - 1 emerald for 4 apples
     *   golden carrots  - 3 emeralds for 3 golden carrots
     * The offer shown here already includes demand / reputation changes.
     */
    private static boolean priceOk(ItemStack sell, ItemStack a, ItemStack b) {
        int cost = a.getCount() + (b.isEmpty() ? 0 : b.getCount());
        if (sell.isOf(Items.APPLE)) return sell.getCount() >= 4 && cost <= 1;
        if (sell.isOf(Items.GOLDEN_CARROT)) return sell.getCount() >= 3 && cost <= 3;
        return true;
    }

    private void finishTrade(MinecraftClient mc) {
        if (skippedPrice) {
            chat(mc, "Auto Trader: price too high on this villager (limit: apples 1 emerald for 4, golden carrots 3 emeralds for 3)");
            skippedPrice = false;
        }
        if (target != null) {
            long cd = abortFull ? 0 : (tradesDone > 0 ? TRADED_COOLDOWN : FAIL_COOLDOWN);
            cooldown.put(target.getUuid(), tick + cd);
        }
        abortFull = false;
        totalTrades += tradesDone;
        if (tradesDone > 0) msg(mc, "Auto Trader: " + tradesDone + " trades done");
        mc.player.closeHandledScreen();
        target = null; path = List.of(); state = State.SEARCH;
    }

    // --------------------------------------------------------------------- sell

    private void startSell(MinecraftClient mc) {
        String cmd = Config.sellCommand();
        mc.getNetworkHandler().sendChatCommand(cmd);
        state = State.SELL_WAIT;
        sellTicks = 0; sellNoProgress = 0; sellEndWait = 0; lastRemaining = -1;
        msg(mc, "Auto Trader: inventory full, running /" + cmd);
    }

    private static boolean isSellable(ItemStack s) {
        return s.isOf(Items.APPLE) || s.isOf(Items.GOLDEN_CARROT);
    }

    /** A container-style menu is open (not the player's own inventory, not a villager). */
    private static boolean sellMenuOpen(MinecraftClient mc) {
        return mc.currentScreen instanceof HandledScreen<?> hs
                && !(hs instanceof MerchantScreen)
                && !(hs.getScreenHandler() instanceof PlayerScreenHandler);
    }

    private void tickSell(MinecraftClient mc, ClientPlayerEntity p) {
        sellTicks++;

        if (state == State.SELL_WAIT) {
            if (sellMenuOpen(mc)) { state = State.SELL; sellTicks = 0; return; }
            if (sellTicks > 80) stop(mc, "Auto Trader: the sell menu didn't open");
            return;
        }

        if (!sellMenuOpen(mc)) { endSell(mc); return; }    // someone closed it
        if (sellTicks < 6 || sellTicks % 2 != 0) return;   // let the menu load, then pace the clicks

        ScreenHandler h = ((HandledScreen<?>) mc.currentScreen).getScreenHandler();
        Slot next = null;
        int remaining = 0;
        for (Slot s : h.slots) {
            if (s.inventory instanceof PlayerInventory && isSellable(s.getStack())) {
                remaining++;
                if (next == null) next = s;
            }
        }

        if (next == null) {                                 // everything moved; give the server a moment
            if (++sellEndWait >= 4) endSell(mc);
            return;
        }
        sellNoProgress = (remaining == lastRemaining) ? sellNoProgress + 1 : 0;
        lastRemaining = remaining;
        if (sellNoProgress > 8 || sellTicks > 400) { endSell(mc); return; }   // menu full / not accepting

        // Only apples and golden carrots are ever clicked; everything else stays put.
        mc.interactionManager.clickSlot(h.syncId, next.id, 0, SlotActionType.QUICK_MOVE, p);
    }

    /** Close the menu (same as pressing ESC / E) and go back to trading. */
    private void endSell(MinecraftClient mc) {
        if (sellMenuOpen(mc)) mc.player.closeHandledScreen();
        justSold = true;
        sellCooldown = 20;
        state = State.SEARCH;
    }

    // ------------------------------------------------------------------ helpers

    private boolean allAtLimit(ClientPlayerEntity p) {
        int lim = Config.limit();
        if (lim <= 0) return false;
        for (net.minecraft.item.Item i : Config.OPTIONS) {
            if (Config.wants(i) && countItem(p, i) < lim) return false;
        }
        return true;
    }

    private static int countItem(ClientPlayerEntity p, net.minecraft.item.Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (s.isOf(item)) n += s.getCount();
        }
        return n;
    }

    private static void releaseKeys(MinecraftClient mc) {
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
    }

    private static void chat(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal(s), false);
    }

    private static void msg(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal(s), true);
    }
}
