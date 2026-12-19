package com.example.autotrader;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/**
 * Custom-drawn menu. The visible look is painted by hand in render();
 * invisible (not drawn) buttons only provide the click areas.
 */
public class AutoTraderScreen extends Screen {
    private static final int W = 340, H = 260;
    private static final int CARD_W = 76, CARD_H = 58, GAP = 5, SEG_W = 52;

    private static final int PANEL = 0xF2111827, EDGE = 0xFF263244, CARD = 0xFF182233, CARD_HOVER = 0xFF202F47,
            CARD_EDGE = 0xFF2A3548, ACCENT = 0xFF10B981, TEXT = 0xFFE5E7EB, MUTED = 0xFF8B98AB, OFF = 0xFF374151;

    private final Screen parent;
    private int px, py;
    private float[] knob = new float[0];
    private float autoKnob;

    public AutoTraderScreen(Screen parent) {
        super(Text.literal("Auto Trader"));
        this.parent = parent;
    }

    // ------------------------------------------------------------ layout

    private int cardX(int i) { return px + 10 + (i % 4) * (CARD_W + GAP); }
    private int cardY(int i) { return py + 42 + (i / 4) * (CARD_H + 6); }
    private int segX(int j)  { return px + 10 + j * (SEG_W + 1); }
    private int labelY()     { return py + 172; }
    private int segY()       { return py + 183; }
    private int autoY()      { return py + 205; }
    private int btnY()       { return py + 228; }

    // -------------------------------------------------------------- init

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(2, (height - H) / 2);

        List<Item> opts = Config.OPTIONS;
        knob = new float[opts.size()];
        for (int i = 0; i < opts.size(); i++) {
            Item item = opts.get(i);
            knob[i] = Config.wants(item) ? 1f : 0f;
            hit(cardX(i), cardY(i), CARD_W, CARD_H, () -> Config.toggle(item));
        }
        autoKnob = Config.autoSell() ? 1f : 0f;

        for (int j = 0; j < Config.LIMITS.length; j++) {
            int lim = Config.LIMITS[j];
            hit(segX(j), segY(), SEG_W, 16, () -> Config.setLimit(lim));
        }
        hit(px + 10, autoY(), 200, 18, Config::toggleAutoSell);
        hit(px + 10, btnY(), 200, 22, this::onStart);
        hit(px + 216, btnY(), 114, 22, this::close);
    }

    /** An invisible click area (selectable but never drawn). */
    private void hit(int x, int y, int w, int h, Runnable action) {
        addSelectableChild(ButtonWidget.builder(Text.empty(), b -> action.run())
                .dimensions(x, y, w, h).build());
    }

    private void onStart() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (AutoTraderMod.BOT.isEnabled()) {
            AutoTraderMod.BOT.stop(mc, "Auto Trader: OFF");
        } else {
            AutoTraderMod.BOT.start(mc);
            if (AutoTraderMod.BOT.isEnabled()) mc.setScreen(null);
        }
    }

    // ------------------------------------------------------------ render

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);

        TradeBot bot = AutoTraderMod.BOT;
        boolean running = bot.isEnabled();
        double pulse = 0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 250.0);
        String hint = "";

        // panel + shadow
        rrect(c, px - 2, py - 2, W + 4, H + 4, 0x40000000);
        rrect(c, px - 1, py - 1, W + 2, H + 2, EDGE);
        rrect(c, px, py, W, H, PANEL);

        // header
        hgrad(c, px + 1, py + 1, px + W - 1, py + 34, 0xFF047857, 0xFF0E7490);
        c.fill(px + 1, py + 34, px + W - 1, py + 35, 0x8834D399);
        c.drawText(textRenderer, Text.literal("AUTO TRADER").formatted(Formatting.BOLD), px + 12, py + 8, 0xFFFFFFFF, true);
        text(c, "Trades: " + bot.totalTrades() + "   |   " + bot.stateName(), px + 12, py + 21, 0xFFD1FAE5);

        // status pill
        String pill = running ? "RUNNING" : "STOPPED";
        int pw = textRenderer.getWidth(pill) + 24, pxx = px + W - 12 - pw, pyy = py + 10;
        rrect(c, pxx, pyy, pw, 14, 0xAA000000);
        int dot = running ? mix(0xFF047857, 0xFF6EE7B7, (float) pulse) : 0xFFEF4444;
        rrect(c, pxx + 7, pyy + 5, 4, 4, dot);
        text(c, pill, pxx + 16, pyy + 3, 0xFFFFFFFF);

        // item cards
        List<Item> opts = Config.OPTIONS;
        for (int i = 0; i < opts.size(); i++) {
            Item item = opts.get(i);
            int x = cardX(i), y = cardY(i);
            boolean on = Config.wants(item), hov = inside(mx, my, x, y, CARD_W, CARD_H);
            knob[i] += ((on ? 1f : 0f) - knob[i]) * 0.3f;

            if (on) rrect(c, x - 1, y - 1, CARD_W + 2, CARD_H + 2, 0x4410B981);
            rrect(c, x, y, CARD_W, CARD_H, on ? ACCENT : CARD_EDGE);
            rrect(c, x + 1, y + 1, CARD_W - 2, CARD_H - 2, hov ? CARD_HOVER : CARD);

            c.drawItem(new ItemStack(item), x + CARD_W / 2 - 8, y + 5);
            centered(c, textRenderer.trimToWidth(shortName(item), CARD_W - 6), x + CARD_W / 2, y + 24, TEXT);
            String cap = caption(item);
            centered(c, cap, x + CARD_W / 2, y + 34, hasLimit(item) ? 0xFF6EE7B7 : MUTED);

            int tx = x + CARD_W / 2 - 12, ty = y + 45;
            rrect(c, tx, ty, 24, 10, mix(OFF, ACCENT, knob[i]));
            rrect(c, tx + 2 + Math.round(knob[i] * 14), ty + 2, 6, 6, 0xFFF9FAFB);

            if (hov) hint = hintFor(item);
        }

        // stock limit segments
        for (int j = 0; j < Config.LIMITS.length; j++) {
            int x = segX(j), y = segY(), lim = Config.LIMITS[j];
            boolean sel = Config.limit() == lim, hov = inside(mx, my, x, y, SEG_W, 16);
            rrect(c, x, y, SEG_W, 16, sel ? ACCENT : (hov ? 0xFF2B3A52 : 0xFF1E293B));
            centered(c, lim == 0 ? "Any" : String.valueOf(lim), x + SEG_W / 2, y + 4, sel ? 0xFF03261A : TEXT);
            if (hov) hint = "Stop buying an item once you hold this many";
        }
        if (inside(mx, my, px + 10, autoY(), 200, 18))
            hint = "Runs /" + Config.sellCommand() + " when full (only apples + golden carrots)";
        else if (inside(mx, my, px + 10, btnY(), 200, 22))
            hint = running ? "Stops the bot" : "Walks to farmers and trades by itself";
        String shown = hint.isEmpty() ? "Stock limit per item" : hint;
        text(c, textRenderer.trimToWidth(shown, W - 20), px + 10, labelY(), hint.isEmpty() ? MUTED : 0xFFA7F3D0);

        // auto-sell row
        boolean autoHov = inside(mx, my, px + 10, autoY(), 200, 18);
        autoKnob += ((Config.autoSell() ? 1f : 0f) - autoKnob) * 0.3f;
        if (autoHov) rrect(c, px + 6, autoY(), 208, 18, 0xFF182233);
        rrect(c, px + 10, autoY() + 3, 24, 12, mix(OFF, ACCENT, autoKnob));
        rrect(c, px + 12 + Math.round(autoKnob * 12), autoY() + 5, 8, 8, 0xFFF9FAFB);
        text(c, "Auto /" + Config.sellCommand() + " when full", px + 42, autoY() + 5, TEXT);

        // emerald counter
        int emeralds = countEmeralds();
        String es = String.valueOf(emeralds);
        int ew = textRenderer.getWidth(es);
        c.drawItem(new ItemStack(Items.EMERALD), px + W - 10 - ew - 19, autoY() + 1);
        text(c, es, px + W - 10 - ew, autoY() + 5, 0xFF6EE7B7);

        // buttons
        boolean sh = inside(mx, my, px + 10, btnY(), 200, 22);
        int base = running ? 0xFFB91C1C : 0xFF059669;
        rrect(c, px + 10, btnY(), 200, 22, sh ? mix(base, 0xFFFFFFFF, 0.15f) : base);
        c.fill(px + 12, btnY() + 1, px + 208, btnY() + 2, 0x33FFFFFF);
        c.drawText(textRenderer, Text.literal(running ? "STOP" : "START TRADING").formatted(Formatting.BOLD),
                px + 110 - textRenderer.getWidth(running ? "STOP" : "START TRADING") / 2 - 1, btnY() + 7, 0xFFFFFFFF, true);

        boolean dh = inside(mx, my, px + 216, btnY(), 114, 22);
        rrect(c, px + 216, btnY(), 114, 22, dh ? 0xFF3A4960 : 0xFF2B3647);
        centered(c, "DONE", px + 216 + 57, btnY() + 7, TEXT);
    }

    // ----------------------------------------------------------- helpers

    private int countEmeralds() {
        if (client == null || client.player == null) return 0;
        int n = 0;
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack s = client.player.getInventory().getStack(i);
            if (s.isOf(Items.EMERALD)) n += s.getCount();
        }
        return n;
    }

    private static boolean hasLimit(Item i) { return i == Items.APPLE || i == Items.GOLDEN_CARROT; }

    private static String caption(Item i) {
        if (i == Items.APPLE) return "1 for 4";
        if (i == Items.GOLDEN_CARROT) return "3 for 3";
        return "any price";
    }

    private static String hintFor(Item i) {
        if (i == Items.APPLE) return "Apples: only at 1 emerald for 4 (or cheaper)";
        if (i == Items.GOLDEN_CARROT) return "Golden carrots: only at 3 emeralds for 3 (or less)";
        return shortName(i) + ": buys at any price";
    }

    private static String shortName(Item i) {
        if (i == Items.GLISTERING_MELON_SLICE) return "Melon Slice";
        if (i == Items.SUSPICIOUS_STEW) return "Sus. Stew";
        return i.getName().getString();
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(textRenderer, Text.literal(s), x, y, color, false);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        text(c, s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    /** Rounded rectangle (radius 2) drawn without overlapping fills, so translucent colours stay even. */
    private static void rrect(DrawContext c, int x, int y, int w, int h, int col) {
        c.fill(x + 2, y, x + w - 2, y + 1, col);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, col);
        c.fill(x, y + 2, x + w, y + h - 2, col);
        c.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, col);
        c.fill(x + 2, y + h - 1, x + w - 2, y + h, col);
    }

    /** Left-to-right gradient. */
    private static void hgrad(DrawContext c, int x1, int y1, int x2, int y2, int a, int b) {
        for (int x = x1; x < x2; x += 2) {
            c.fill(x, y1, Math.min(x + 2, x2), y2, mix(a, b, (x - x1) / (float) (x2 - x1)));
        }
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for (int s = 24; s >= 0; s -= 8) {
            int ca = (a >>> s) & 255, cb = (b >>> s) & 255;
            out |= (Math.round(ca + (cb - ca) * t) & 255) << s;
        }
        return out;
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void close() { client.setScreen(parent); }
}
