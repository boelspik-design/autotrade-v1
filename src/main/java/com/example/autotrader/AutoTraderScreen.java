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

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Click-GUI style menu: floating violet panels, glowing active rows, a tab pill at the bottom,
 * animated gradient title, drifting sparkles. Everything is painted by hand in render();
 * invisible (not drawn) buttons only provide the click areas.
 */
public class AutoTraderScreen extends Screen {
    private enum Kind { TOGGLE, INFO, BUTTON }

    private static final class Row {
        final Kind kind;
        final Supplier<String> label;
        final Item icon;
        final BooleanSupplier on;
        final Supplier<String> value;
        final Runnable click;
        final int h;
        float hover, onAnim;
        int x, y, w;

        Row(Kind kind, Supplier<String> label, Item icon, BooleanSupplier on, Supplier<String> value, Runnable click, int h) {
            this.kind = kind; this.label = label; this.icon = icon; this.on = on;
            this.value = value; this.click = click; this.h = h;
        }
    }

    private static final class Panel {
        final String title;
        final Item icon;
        final int w;
        int x, y, h;
        final List<Row> rows = new ArrayList<>();

        Panel(String title, Item icon, int w) { this.title = title; this.icon = icon; this.w = w; }
    }

    private static final int HEADER = 24, ROW_H = 18, BTN_H = 24, ROW_GAP = 2, PANEL_GAP = 16;
    private static final int TOP_MARGIN = 30, BOTTOM_MARGIN = 40;
    private static final int TAB_W = 72, TAB_H = 22;

    private static final int VIOLET = 0xFF8B5CF6, VIOLET_LIGHT = 0xFFA78BFA, CYAN = 0xFF22D3EE;
    private static final int TEXT = 0xFFEDE9FE, MUTED = 0xFF9F8FD0;
    private static final String[] TABS = {"Trade", "Settings", "Stats"};

    private final Screen parent;
    private final List<Panel> panels = new ArrayList<>();
    private int tab = 0, pendingTab = -1;
    private float tabAnimX;

    public AutoTraderScreen(Screen parent) {
        super(Text.literal("Auto Trader"));
        this.parent = parent;
    }

    // ------------------------------------------------------------- content

    private Row toggle(String label, Item icon, BooleanSupplier on, Supplier<String> value, Runnable click) {
        return new Row(Kind.TOGGLE, () -> label, icon, on, value, click, ROW_H);
    }

    private Row info(String label, Supplier<String> value) {
        return new Row(Kind.INFO, () -> label, null, null, value, null, ROW_H);
    }

    private void build() {
        panels.clear();
        TradeBot bot = AutoTraderMod.BOT;

        if (tab == 0) {
            Panel items = new Panel("Farmer Items", Items.WHEAT, 150);
            for (Item it : Config.OPTIONS) {
                items.rows.add(toggle(shortName(it), it, () -> Config.wants(it), () -> caption(it), () -> Config.toggle(it)));
            }
            Panel ctl = new Panel("Control", Items.COMPASS, 150);
            ctl.rows.add(new Row(Kind.BUTTON, () -> bot.isEnabled() ? "STOP" : "START TRADING", null,
                    bot::isEnabled, null, this::onStart, BTN_H));
            ctl.rows.add(info("State", () -> cap(bot.stateName())));
            ctl.rows.add(info("Trades", () -> String.valueOf(bot.totalTrades())));
            ctl.rows.add(info("Emeralds", () -> String.valueOf(count(Items.EMERALD))));
            ctl.rows.add(toggle("Auto /" + Config.sellCommand(), Items.HOPPER, Config::autoSell, () -> "when full", Config::toggleAutoSell));
            panels.add(items);
            panels.add(ctl);
        } else if (tab == 1) {
            Panel stock = new Panel("Stock Limit", Items.CHEST, 120);
            for (int lim : Config.LIMITS) {
                stock.rows.add(toggle(lim == 0 ? "Unlimited" : String.valueOf(lim), null,
                        () -> Config.limit() == lim, () -> "", () -> Config.setLimit(lim)));
            }
            Panel rules = new Panel("Rules", Items.GOLD_INGOT, 200);
            rules.rows.add(info("Apples", () -> "1 emerald : 4"));
            rules.rows.add(info("Golden carrots", () -> "3 emeralds : 3"));
            rules.rows.add(info("Cheaper deals", () -> "accepted"));
            rules.rows.add(info("Other items", () -> "any price"));
            rules.rows.add(toggle("Auto /" + Config.sellCommand(), Items.HOPPER, Config::autoSell, () -> "when full", Config::toggleAutoSell));
            rules.rows.add(info("Sells only", () -> "apples + g.carrots"));
            panels.add(stock);
            panels.add(rules);
        } else {
            Panel session = new Panel("Session", Items.CLOCK, 150);
            session.rows.add(info("Status", () -> bot.isEnabled() ? "Running" : "Stopped"));
            session.rows.add(info("State", () -> cap(bot.stateName())));
            session.rows.add(info("Trades", () -> String.valueOf(bot.totalTrades())));
            Panel inv = new Panel("Inventory", Items.CHEST, 150);
            inv.rows.add(info("Emeralds", () -> String.valueOf(count(Items.EMERALD))));
            inv.rows.add(info("Apples", () -> String.valueOf(count(Items.APPLE))));
            inv.rows.add(info("Golden carrots", () -> String.valueOf(count(Items.GOLDEN_CARROT))));
            inv.rows.add(info("Free slots", () -> String.valueOf(freeSlots())));
            panels.add(session);
            panels.add(inv);
        }
    }

    private void layout() {
        int total = -PANEL_GAP, maxH = 0;
        for (Panel p : panels) {
            int h = HEADER + 4;
            for (Row r : p.rows) h += r.h + ROW_GAP;
            p.h = h + 3;
            total += p.w + PANEL_GAP;
            maxH = Math.max(maxH, p.h);
        }
        int x = (width - total) / 2;
        int top = TOP_MARGIN + Math.max(0, (height - TOP_MARGIN - BOTTOM_MARGIN - maxH) / 2);
        for (Panel p : panels) {
            p.x = x;
            p.y = top;
            int ry = p.y + HEADER + 4;
            for (Row r : p.rows) {
                r.x = p.x + 5; r.w = p.w - 10; r.y = ry;
                ry += r.h + ROW_GAP;
            }
            x += p.w + PANEL_GAP;
        }
    }

    // ---------------------------------------------------------------- init

    private int pillX() { return (width - (TABS.length * TAB_W + 8)) / 2; }
    private int pillY() { return height - 34; }

    @Override
    protected void init() {
        build();
        layout();
        for (Panel p : panels) {
            for (Row r : p.rows) {
                if (r.on != null) r.onAnim = r.on.getAsBoolean() ? 1f : 0f;
                if (r.click != null) hit(r.x, r.y, r.w, r.h, r.click);
            }
        }
        for (int i = 0; i < TABS.length; i++) {
            int idx = i;
            hit(pillX() + 4 + i * TAB_W, pillY() + 4, TAB_W, TAB_H, () -> pendingTab = idx);
        }
        tabAnimX = pillX() + 4 + tab * TAB_W;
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

    // -------------------------------------------------------------- render

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (pendingTab >= 0) {
            tab = pendingTab;
            pendingTab = -1;
            clearAndInit();
        }
        super.render(c, mx, my, delta);

        long now = System.currentTimeMillis();
        double pulse = 0.5 + 0.5 * Math.sin(now / 400.0);

        // backdrop tint + drifting sparkles
        c.fillGradient(0, 0, width, height, 0x55140028, 0x99000010);
        sparkles(c, now);

        // animated title
        String brand = "AUTO TRADER";
        int bw = 0;
        for (int i = 0; i < brand.length(); i++) bw += textRenderer.getWidth(Text.literal(brand.substring(i, i + 1)).formatted(Formatting.BOLD));
        gradientText(c, brand, (width - bw) / 2, 9, now);

        for (Panel p : panels) drawPanel(c, p, mx, my, now, pulse);

        drawTabs(c, mx, my);

        String esc = "ESC  close";
        text(c, esc, width - 10 - textRenderer.getWidth(esc), 9, MUTED);
    }

    private void sparkles(DrawContext c, long now) {
        for (int i = 0; i < 36; i++) {
            int seed = i * 7919 + 13;
            float fx = ((seed * 37) % 1000) / 1000f;
            float ph = ((seed * 53) % 1000) / 1000f;
            float sp = 6 + (seed % 17);
            int x = (int) (fx * width);
            int y = (int) (height - ((now / 1000.0 * sp + ph * height) % height));
            int a = (int) (30 + 70 * (0.5 + 0.5 * Math.sin(now * 0.002 + i)));
            int col = (a << 24) | (i % 2 == 0 ? 0xA78BFA : 0x22D3EE);
            int s = i % 5 == 0 ? 2 : 1;
            c.fill(x, y, x + s, y + s, col);
        }
    }

    private void gradientText(DrawContext c, String s, int x, int y, long now) {
        for (int i = 0; i < s.length(); i++) {
            Text ch = Text.literal(s.substring(i, i + 1)).formatted(Formatting.BOLD);
            float k = (float) (0.5 + 0.5 * Math.sin(now * 0.003 + i * 0.45));
            c.drawText(textRenderer, ch, x, y, mix(VIOLET_LIGHT, CYAN, k), true);
            x += textRenderer.getWidth(ch);
        }
    }

    private void drawPanel(DrawContext c, Panel p, int mx, int my, long now, double pulse) {
        int x = p.x, y = p.y, w = p.w, h = p.h;

        rrect(c, x - 3, y - 3, w + 6, h + 6, 0x33000000);
        rrect(c, x - 1, y - 1, w + 2, h + 2, ((int) (0x30 + 0x30 * pulse) << 24) | 0xA78BFA);
        vgradRound(c, x, y, w, h, 0xF02A0F52, 0xF0170733);

        // faint animated waves (like the texture on the panels)
        for (int k = 0; k < 3; k++) {
            double base = y + h * (0.30 + 0.25 * k);
            for (int xx = x + 4; xx < x + w - 4; xx += 2) {
                int yy = (int) (base + Math.sin(xx * 0.07 + now * 0.0015 + k * 2.0) * 3);
                c.fill(xx, yy, xx + 2, yy + 1, 0x12FFFFFF);
            }
        }

        // header
        c.fill(x + 2, y + 1, x + w - 2, y + HEADER, 0x1CFFFFFF);
        c.fill(x + 6, y + HEADER, x + w - 6, y + HEADER + 1, 0x33FFFFFF);
        c.drawItem(new ItemStack(p.icon), x + 7, y + 4);
        c.drawText(textRenderer, Text.literal(p.title).formatted(Formatting.BOLD), x + 28, y + 8, 0xFFFFFFFF, true);
        chevron(c, x + w - 14, y + 10, VIOLET_LIGHT);

        for (Row r : p.rows) drawRow(c, r, mx, my, now);
    }

    private void drawRow(DrawContext c, Row r, int mx, int my, long now) {
        boolean clickable = r.click != null;
        boolean hov = clickable && inside(mx, my, r.x, r.y, r.w, r.h);
        boolean on = r.on != null && r.on.getAsBoolean();
        r.hover += ((hov ? 1f : 0f) - r.hover) * 0.25f;
        r.onAnim += ((on ? 1f : 0f) - r.onAnim) * 0.25f;

        if (r.kind == Kind.BUTTON) {
            int base = on ? 0xFFDC2626 : 0xFF10B981;
            rrect(c, r.x - 1, r.y - 1, r.w + 2, r.h + 2, (base & 0x00FFFFFF) | 0x55000000);
            rrect(c, r.x, r.y, r.w, r.h, mix(base, 0xFFFFFFFF, 0.18f * r.hover));
            c.fill(r.x + 2, r.y + 1, r.x + r.w - 2, r.y + 2, 0x44FFFFFF);
            // moving shine
            int sx = r.x + (int) ((now / 12) % (r.w + 30)) - 14;
            int x1 = Math.max(sx, r.x + 2), x2 = Math.min(sx + 8, r.x + r.w - 2);
            if (x2 > x1) c.fill(x1, r.y + 2, x2, r.y + r.h - 2, 0x22FFFFFF);
            Text t = Text.literal(r.label.get()).formatted(Formatting.BOLD);
            c.drawText(textRenderer, t, r.x + (r.w - textRenderer.getWidth(t)) / 2, r.y + (r.h - 9) / 2 + 1, 0xFFFFFFFF, true);
            return;
        }

        if (r.kind == Kind.INFO) {
            rrect(c, r.x, r.y, r.w, r.h, 0x14FFFFFF);
        } else {
            if (r.onAnim > 0.03f) {
                rrect(c, r.x - 1, r.y - 1, r.w + 2, r.h + 2, mix(0x00A78BFA, 0x66A78BFA, r.onAnim));
                rrect(c, r.x, r.y, r.w, r.h, mix(0x008B5CF6, VIOLET, r.onAnim));
                c.fill(r.x + 2, r.y + 1, r.x + r.w - 2, r.y + 2, (int) (0x38 * r.onAnim) << 24 | 0xFFFFFF);
            }
            if (r.hover > 0.03f) {
                rrect(c, r.x, r.y, r.w, r.h, (int) (0x26 * r.hover) << 24 | 0xFFFFFF);
            }
        }

        int tx = r.x + 7 + Math.round(2 * r.hover);
        if (r.icon != null) {
            c.drawItem(new ItemStack(r.icon), r.x + 3, r.y + (r.h - 16) / 2);
            tx = r.x + 23 + Math.round(2 * r.hover);
        }
        String val = r.value == null ? "" : r.value.get();
        int vw = textRenderer.getWidth(val);
        int ty = r.y + (r.h - 9) / 2 + 1;
        String label = textRenderer.trimToWidth(r.label.get(), Math.max(10, r.x + r.w - 6 - vw - 6 - tx));
        text(c, label, tx, ty, r.onAnim > 0.5f ? 0xFFFFFFFF : TEXT);
        if (!val.isEmpty()) text(c, val, r.x + r.w - 6 - vw, ty, r.kind == Kind.INFO ? 0xFFC4B5FD : (on ? 0xFFEDE9FE : 0xFF8B7AB8));
    }

    private void drawTabs(DrawContext c, int mx, int my) {
        int px = pillX(), py = pillY(), pw = TABS.length * TAB_W + 8;
        rrect(c, px - 1, py - 1, pw + 2, 30, 0x66A78BFA);
        rrect(c, px, py, pw, 28, 0xE60E0620);

        float target = px + 4 + tab * TAB_W;
        tabAnimX += (target - tabAnimX) * 0.3f;
        rrect(c, Math.round(tabAnimX), py + 4, TAB_W, TAB_H, VIOLET);
        c.fill(Math.round(tabAnimX) + 2, py + 5, Math.round(tabAnimX) + TAB_W - 2, py + 6, 0x40FFFFFF);

        for (int i = 0; i < TABS.length; i++) {
            int x = px + 4 + i * TAB_W;
            boolean sel = i == tab, hov = inside(mx, my, x, py + 4, TAB_W, TAB_H);
            centered(c, TABS[i], x + TAB_W / 2, py + 4 + (TAB_H - 9) / 2 + 1, sel ? 0xFFFFFFFF : (hov ? 0xFFE9DDFF : 0xFFBFA8F0));
        }
    }

    // ------------------------------------------------------------- helpers

    private int count(Item item) {
        if (client == null || client.player == null) return 0;
        int n = 0;
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack s = client.player.getInventory().getStack(i);
            if (s.isOf(item)) n += s.getCount();
        }
        return n;
    }

    private int freeSlots() {
        if (client == null || client.player == null) return 0;
        int n = 0, max = Math.min(36, client.player.getInventory().size());
        for (int i = 0; i < max; i++) if (client.player.getInventory().getStack(i).isEmpty()) n++;
        return n;
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String caption(Item i) {
        if (i == Items.APPLE) return "1 for 4";
        if (i == Items.GOLDEN_CARROT) return "3 for 3";
        return "any";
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

    private static void chevron(DrawContext c, int cx, int y, int col) {
        for (int i = 0; i < 4; i++) c.fill(cx - 4 + i, y + i, cx + 5 - i, y + i + 1, col);
    }

    /** Rounded rectangle (radius 2), non-overlapping fills so translucent colours stay even. */
    private static void rrect(DrawContext c, int x, int y, int w, int h, int col) {
        c.fill(x + 2, y, x + w - 2, y + 1, col);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, col);
        c.fill(x, y + 2, x + w, y + h - 2, col);
        c.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, col);
        c.fill(x + 2, y + h - 1, x + w - 2, y + h, col);
    }

    /** Rounded rectangle with a top-to-bottom colour gradient. */
    private static void vgradRound(DrawContext c, int x, int y, int w, int h, int top, int bottom) {
        for (int i = 0; i < h; i++) {
            int inset = (i == 0 || i == h - 1) ? 2 : (i == 1 || i == h - 2) ? 1 : 0;
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, mix(top, bottom, i / (float) h));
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
