package com.example.autotrader;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Click-GUI: floating violet panels you can drag by the header, collapse (click the header or
 * right-click it), and scroll. Mouse input is read by polling GLFW, so there are no widgets.
 */
public class AutoTraderScreen extends Screen {

    // ---------------------------------------------------------------- model

    private static final class R {
        final Catalog.Entry entry;           // non-null: item row with toggle + price stepper
        final Supplier<String> label;
        final Item icon;
        final BooleanSupplier on;
        final Supplier<String> value;
        final Runnable click;
        final int h;
        final boolean big;
        float onAnim, hover;
        int x, y, w;

        R(Catalog.Entry entry, Supplier<String> label, Item icon, BooleanSupplier on,
          Supplier<String> value, Runnable click, int h, boolean big) {
            this.entry = entry; this.label = label; this.icon = icon; this.on = on;
            this.value = value; this.click = click; this.h = h; this.big = big;
        }

        static R entry(Catalog.Entry e) { return new R(e, () -> e.name, e.icon, null, null, null, ROW_H, false); }
        static R action(String l, Item icon, BooleanSupplier on, Supplier<String> v, Runnable c) {
            return new R(null, () -> l, icon, on, v, c, ROW_H, false);
        }
        static R info(String l, Supplier<String> v) { return new R(null, () -> l, null, null, v, null, ROW_H, false); }
        static R big(Supplier<String> l, BooleanSupplier on, Runnable c) {
            return new R(null, l, null, on, null, c, 24, true);
        }
    }

    private static final class P {
        final String id, title;
        final Item icon;
        final int w;
        final List<R> rows = new ArrayList<>();
        float x, y, scroll, open = 1f;
        boolean collapsed;

        P(String id, String title, Item icon, int w) { this.id = id; this.title = title; this.icon = icon; this.w = w; }
    }

    private static final int HEADER = 22, ROW_H = 18, ROW_GAP = 2, PAD = 5, COLLAPSED_W = 118;
    private static final int TAB_W = 72, TAB_H = 22;

    private static final int VIOLET = 0xFF8B5CF6, VIOLET_LIGHT = 0xFFA78BFA, CYAN = 0xFF22D3EE;
    private static final int TEXT = 0xFFEDE9FE, MUTED = 0xFF9F8FD0;
    private static final String[] TABS = {"Panels", "Stats", "Config"};

    private final Screen parent;
    private final List<P> panels = new ArrayList<>();
    private int tab = 0, pendingTab = -1;
    private float tabAnimX;
    private String hint = "";
    private boolean errored;

    // mouse state (polled)
    private boolean prevL, prevR;
    private P dragP, scrollP;
    private float dragDX, dragDY;
    private int pressX, pressY;
    private boolean dragMoved;

    public AutoTraderScreen(Screen parent) {
        super(Text.literal("Auto Trader"));
        this.parent = parent;
    }

    // -------------------------------------------------------------- content

    private void build() {
        panels.clear();
        TradeBot bot = AutoTraderMod.BOT;

        if (tab == 0) {
            P ctl = new P("control", "Control", Items.COMPASS, 150);
            ctl.rows.add(R.big(() -> bot.isEnabled() ? "STOP" : "START TRADING", bot::isEnabled, this::onStart));
            ctl.rows.add(R.info("State", () -> cap(bot.stateName())));
            ctl.rows.add(R.info("Trades", () -> String.valueOf(bot.totalTrades())));
            ctl.rows.add(R.info("Emeralds", () -> String.valueOf(count(Items.EMERALD))));
            panels.add(ctl);

            P set = new P("settings", "Settings", Items.REPEATER, 150);
            set.rows.add(R.action("Auto /" + Config.sellCommand(), Items.HOPPER, Config::autoSell, () -> "when full", Config::toggleAutoSell));
            set.rows.add(R.action("Stock limit", Items.CHEST, null,
                    () -> Config.limit() == 0 ? "Any" : String.valueOf(Config.limit()), Config::cycleLimit));
            set.rows.add(R.info("Sells only", () -> "apple, g.carrot"));
            panels.add(set);

            for (String prof : Catalog.PROFESSIONS) {
                P p = new P(prof, Catalog.title(prof), Catalog.icon(prof), 190);
                for (Catalog.Entry e : Catalog.of(prof)) p.rows.add(R.entry(e));
                panels.add(p);
            }
        } else if (tab == 1) {
            P session = new P("session", "Session", Items.CLOCK, 150);
            session.rows.add(R.info("Status", () -> bot.isEnabled() ? "Running" : "Stopped"));
            session.rows.add(R.info("State", () -> cap(bot.stateName())));
            session.rows.add(R.info("Trades", () -> String.valueOf(bot.totalTrades())));
            panels.add(session);

            P inv = new P("inventory", "Inventory", Items.CHEST, 150);
            inv.rows.add(R.info("Emeralds", () -> String.valueOf(count(Items.EMERALD))));
            inv.rows.add(R.info("Apples", () -> String.valueOf(count(Items.APPLE))));
            inv.rows.add(R.info("Golden carrots", () -> String.valueOf(count(Items.GOLDEN_CARROT))));
            inv.rows.add(R.info("Free slots", () -> String.valueOf(freeSlots())));
            panels.add(inv);
        } else {
            P layout = new P("cfg_layout", "Layout", Items.PAINTING, 150);
            layout.rows.add(R.action("Reset layout", Items.BARRIER, null, () -> "", () -> { Config.resetLayout(); build(); }));
            layout.rows.add(R.action("Expand all", Items.LIME_DYE, null, () -> "", () -> setAllCollapsed(false)));
            layout.rows.add(R.action("Collapse all", Items.GRAY_DYE, null, () -> "", () -> setAllCollapsed(true)));
            panels.add(layout);

            P items = new P("cfg_items", "Items", Items.EMERALD, 150);
            items.rows.add(R.action("Enable all", Items.LIME_DYE, null, () -> Config.enabledCount() + " on", () -> Config.setAll(true)));
            items.rows.add(R.action("Disable all", Items.GRAY_DYE, null, () -> "", () -> Config.setAll(false)));
            items.rows.add(R.action("Reset prices", Items.GOLD_INGOT, null, () -> "", Config::resetPrices));
            panels.add(items);
        }
        place();
    }

    private void setAllCollapsed(boolean c) {
        Config.setCollapsed("control", c);
        Config.setCollapsed("settings", c);
        for (String prof : Catalog.PROFESSIONS) Config.setCollapsed(prof, c);
    }

    private boolean defaultCollapsed(String id) {
        if (tab != 0) return false;
        return !(id.equals("control") || id.equals("settings") || id.equals("farmer"));
    }

    /** Restore saved positions / collapse state, and flow the rest into columns. */
    private void place() {
        List<P> unplaced = new ArrayList<>();
        for (P p : panels) {
            Boolean col = Config.collapsed(p.id);
            p.collapsed = col != null ? col : defaultCollapsed(p.id);
            p.open = p.collapsed ? 0f : 1f;
            float[] pos = Config.pos(p.id);
            if (pos != null) { p.x = pos[0]; p.y = pos[1]; } else unplaced.add(p);
        }
        float x = 14, y = 34, colW = 0;
        for (P p : unplaced) {
            int h = ph(p);
            if (y + h > height - 56 && y > 34) { x += colW + 12; y = 34; colW = 0; }
            p.x = x; p.y = y;
            y += h + 8;
            colW = Math.max(colW, pw(p));
        }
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

    // ------------------------------------------------------------- geometry

    private int pillX() { return (width - (TABS.length * TAB_W + 8)) / 2; }
    private int pillY() { return height - 34; }

    private int pw(P p) { return (p.collapsed && p.open < 0.5f) ? Math.min(p.w, COLLAPSED_W) : p.w; }
    private int contentH(P p) { int h = 0; for (R r : p.rows) h += r.h + ROW_GAP; return h; }
    private int maxBody() { return Math.max(60, Math.min(250, height - 110)); }
    private int bodyFull(P p) { return Math.min(contentH(p), maxBody()); }
    private int bodyShown(P p) { return Math.round(bodyFull(p) * p.open); }
    private int ph(P p) { int b = bodyShown(p); return HEADER + (b > 0 ? 3 + b + 3 : 0); }
    private int maxScroll(P p) { return Math.max(0, contentH(p) - bodyFull(p)); }

    private static int plusX(R r) { return r.x + r.w - 14; }
    private static int minusX(R r) { return plusX(r) - 36; }

    // ----------------------------------------------------------------- init

    @Override
    protected void init() {
        build();
        prevL = leftDown();
        prevR = rightDown();
        tabAnimX = pillX() + 4 + tab * TAB_W;
    }

    private static boolean leftDown() {
        long win = GLFW.glfwGetCurrentContext();
        return win != 0L && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
    }

    private static boolean rightDown() {
        long win = GLFW.glfwGetCurrentContext();
        return win != 0L && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }

    // ---------------------------------------------------------------- input

    private void handleMouse(int mx, int my) {
        boolean l = leftDown(), r = rightDown();

        if (l && !prevL) onLeftPress(mx, my);
        if (l && dragP != null) {
            if (!dragMoved && (Math.abs(mx - pressX) > 2 || Math.abs(my - pressY) > 2)) dragMoved = true;
            if (dragMoved) { dragP.x = mx - dragDX; dragP.y = my - dragDY; }
        }
        if (l && scrollP != null) setScrollFromMouse(scrollP, my);
        if (!l && prevL) onLeftRelease();
        if (r && !prevR) onRightPress(mx, my);

        prevL = l;
        prevR = r;
    }

    private void onLeftPress(int mx, int my) {
        for (int i = 0; i < TABS.length; i++) {
            if (inside(mx, my, pillX() + 4 + i * TAB_W, pillY() + 4, TAB_W, TAB_H)) { pendingTab = i; return; }
        }
        for (int i = panels.size() - 1; i >= 0; i--) {
            P p = panels.get(i);
            int x = (int) p.x, y = (int) p.y, w = pw(p), h = ph(p);
            if (!inside(mx, my, x, y, w, h)) continue;

            panels.remove(i);          // bring to front
            panels.add(p);

            if (my < y + HEADER) {
                if (mx >= x + w - 22) toggleCollapse(p);
                else { dragP = p; dragDX = mx - p.x; dragDY = my - p.y; dragMoved = false; pressX = mx; pressY = my; }
            } else {
                bodyClick(p, mx, my);
            }
            return;
        }
    }

    private void onLeftRelease() {
        if (dragP != null) {
            if (!dragMoved) toggleCollapse(dragP);
            else Config.setPos(dragP.id, dragP.x, dragP.y);
            dragP = null;
        }
        scrollP = null;
    }

    private void onRightPress(int mx, int my) {
        for (int i = panels.size() - 1; i >= 0; i--) {
            P p = panels.get(i);
            if (inside(mx, my, (int) p.x, (int) p.y, pw(p), HEADER)) { toggleCollapse(p); return; }
            if (inside(mx, my, (int) p.x, (int) p.y, pw(p), ph(p))) return;
        }
    }

    private void toggleCollapse(P p) {
        p.collapsed = !p.collapsed;
        Config.setCollapsed(p.id, p.collapsed);
        Config.setPos(p.id, p.x, p.y);
    }

    private void bodyClick(P p, int mx, int my) {
        if (p.collapsed || p.open < 0.6f) return;
        int bodyTop = (int) p.y + HEADER + 3, shown = bodyShown(p);
        if (my < bodyTop || my >= bodyTop + shown) return;

        if (maxScroll(p) > 0 && mx >= p.x + pw(p) - 9) { scrollP = p; setScrollFromMouse(p, my); return; }

        for (R r : p.rows) {
            if (!inside(mx, my, r.x, r.y, r.w, r.h)) continue;
            if (r.entry != null) {
                if (inside(mx, my, plusX(r), r.y + 3, 12, 12)) Config.stepPrice(r.entry, +1);
                else if (inside(mx, my, minusX(r), r.y + 3, 12, 12)) Config.stepPrice(r.entry, -1);
                else Config.toggle(r.entry);
            } else if (r.click != null) {
                r.click.run();
            }
            return;
        }
    }

    private void setScrollFromMouse(P p, int my) {
        int bodyTop = (int) p.y + HEADER + 3, shown = Math.max(1, bodyShown(p));
        int thumb = Math.max(12, shown * shown / Math.max(1, contentH(p)));
        float ratio = (my - bodyTop - thumb / 2f) / Math.max(1f, shown - thumb);
        p.scroll = Math.max(0f, Math.min(1f, ratio)) * maxScroll(p);
    }

    /** Mouse wheel scrolls the panel under the cursor (no @Override: signature differs between versions). */
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        for (int i = panels.size() - 1; i >= 0; i--) {
            P p = panels.get(i);
            if (inside((int) mouseX, (int) mouseY, (int) p.x, (int) p.y, pw(p), ph(p))) {
                p.scroll = Math.max(0f, Math.min(maxScroll(p), p.scroll - (float) verticalAmount * 24f));
                return true;
            }
        }
        return false;
    }

    // --------------------------------------------------------------- render

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (pendingTab >= 0) {
            tab = pendingTab;
            pendingTab = -1;
            dragP = null; scrollP = null;
            build();
        }
        super.render(c, mx, my, delta);
        try {
            renderInner(c, mx, my);
        } catch (Throwable t) {
            if (!errored) { errored = true; t.printStackTrace(); }
            try { c.disableScissor(); } catch (Throwable ignored) {}
            text(c, "UI error: " + t.getClass().getSimpleName(), 10, 10, 0xFFFF6666);
        }
    }

    private void renderInner(DrawContext c, int mx, int my) {
        handleMouse(mx, my);
        hint = "";

        long now = System.currentTimeMillis();
        double pulse = 0.5 + 0.5 * Math.sin(now / 400.0);

        c.fillGradient(0, 0, width, height, 0x55140028, 0x99000010);
        sparkles(c, now);

        String brand = "AUTO TRADER";
        int bw = 0;
        for (int i = 0; i < brand.length(); i++) bw += textRenderer.getWidth(Text.literal(brand.substring(i, i + 1)).formatted(Formatting.BOLD));
        gradientText(c, brand, (width - bw) / 2, 9, now);

        for (P p : new ArrayList<>(panels)) {
            p.open += ((p.collapsed ? 0f : 1f) - p.open) * 0.3f;
            if (Math.abs(p.open - (p.collapsed ? 0f : 1f)) < 0.01f) p.open = p.collapsed ? 0f : 1f;
            p.scroll = Math.max(0f, Math.min(maxScroll(p), p.scroll));
            p.x = Math.max(-pw(p) + 40, Math.min(width - 40, p.x));
            p.y = Math.max(2, Math.min(height - 30, p.y));
            drawPanel(c, p, mx, my, now, pulse);
        }

        drawTabs(c, mx, my);

        if (!hint.isEmpty()) centered(c, textRenderer.trimToWidth(hint, width - 20), width / 2, height - 48, 0xFFC4B5FD);
        String esc = "ESC  close   |   drag headers to move, click to collapse";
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

    private void drawPanel(DrawContext c, P p, int mx, int my, long now, double pulse) {
        int x = (int) p.x, y = (int) p.y, w = pw(p), h = ph(p);
        boolean top = dragP == p;

        rrect(c, x - 3, y - 3, w + 6, h + 6, 0x33000000);
        rrect(c, x - 1, y - 1, w + 2, h + 2, ((int) ((top ? 0x60 : 0x30) + 0x30 * pulse) << 24) | 0xA78BFA);
        vgradRound(c, x, y, w, h, 0xF02A0F52, 0xF0170733);

        for (int k = 0; k < 3 && h > 40; k++) {                         // faint animated waves
            double base = y + h * (0.30 + 0.25 * k);
            for (int xx = x + 4; xx < x + w - 4; xx += 2) {
                int yy = (int) (base + Math.sin(xx * 0.07 + now * 0.0015 + k * 2.0) * 3);
                if (yy > y + HEADER && yy < y + h - 2) c.fill(xx, yy, xx + 2, yy + 1, 0x12FFFFFF);
            }
        }

        boolean hovHeader = inside(mx, my, x, y, w, HEADER);
        c.fill(x + 2, y + 1, x + w - 2, y + HEADER, hovHeader ? 0x30FFFFFF : 0x1CFFFFFF);
        c.drawItem(new ItemStack(p.icon), x + 4, y + 3);
        String title = textRenderer.trimToWidth(p.title, w - 50);
        c.drawText(textRenderer, Text.literal(title).formatted(Formatting.BOLD), x + 24, y + 7, 0xFFFFFFFF, true);
        if (p.collapsed && p.open < 0.5f) chevronRight(c, x + w - 12, y + 7, VIOLET_LIGHT);
        else chevronDown(c, x + w - 14, y + 9, VIOLET_LIGHT);
        if (hovHeader) hint = "Drag to move  |  click or right-click to collapse";

        int shown = bodyShown(p);
        if (shown <= 1) return;

        c.fill(x + 6, y + HEADER, x + w - 6, y + HEADER + 1, 0x33FFFFFF);
        int bodyTop = y + HEADER + 3;
        boolean scrollable = maxScroll(p) > 0;
        boolean live = !p.collapsed && p.open > 0.6f;

        c.enableScissor(x + 1, bodyTop, x + w - 1, bodyTop + shown);
        int ry = bodyTop - Math.round(p.scroll);
        for (R r : p.rows) {
            r.x = x + PAD;
            r.w = w - 2 * PAD - (scrollable ? 5 : 0);
            r.y = ry;
            if (ry + r.h > bodyTop - 2 && ry < bodyTop + shown + 2) {
                boolean inBody = live && my >= bodyTop && my < bodyTop + shown && !(dragP != null && dragMoved);
                drawRow(c, r, mx, my, inBody, now);
            }
            ry += r.h + ROW_GAP;
        }
        c.disableScissor();

        if (scrollable) {                                                // scrollbar
            int thumb = Math.max(12, shown * shown / Math.max(1, contentH(p)));
            int ty = bodyTop + Math.round((shown - thumb) * (p.scroll / Math.max(1f, maxScroll(p))));
            rrect(c, x + w - 7, bodyTop, 3, shown, 0x22FFFFFF);
            rrect(c, x + w - 7, ty, 3, thumb, VIOLET_LIGHT);
        }
    }

    private void drawRow(DrawContext c, R r, int mx, int my, boolean inBody, long now) {
        boolean clickable = r.entry != null || r.click != null;
        boolean hov = inBody && clickable && inside(mx, my, r.x, r.y, r.w, r.h);
        boolean on = r.entry != null ? Config.isEnabled(r.entry) : (r.on != null && r.on.getAsBoolean());
        r.hover += ((hov ? 1f : 0f) - r.hover) * 0.25f;
        r.onAnim += ((on ? 1f : 0f) - r.onAnim) * 0.25f;

        if (r.big) {
            int base = on ? 0xFFDC2626 : 0xFF10B981;
            rrect(c, r.x - 1, r.y - 1, r.w + 2, r.h + 2, (base & 0x00FFFFFF) | 0x55000000);
            rrect(c, r.x, r.y, r.w, r.h, mix(base, 0xFFFFFFFF, 0.18f * r.hover));
            c.fill(r.x + 2, r.y + 1, r.x + r.w - 2, r.y + 2, 0x44FFFFFF);
            int sx = r.x + (int) ((now / 12) % (r.w + 30)) - 14;           // moving shine
            int x1 = Math.max(sx, r.x + 2), x2 = Math.min(sx + 8, r.x + r.w - 2);
            if (x2 > x1) c.fill(x1, r.y + 2, x2, r.y + r.h - 2, 0x22FFFFFF);
            Text t = Text.literal(r.label.get()).formatted(Formatting.BOLD);
            c.drawText(textRenderer, t, r.x + (r.w - textRenderer.getWidth(t)) / 2, r.y + (r.h - 9) / 2 + 1, 0xFFFFFFFF, true);
            if (hov) hint = on ? "Stops the bot" : "Walks to villagers and trades by itself";
            return;
        }

        if (!clickable) {
            rrect(c, r.x, r.y, r.w, r.h, 0x14FFFFFF);
        } else {
            if (r.onAnim > 0.03f) {
                rrect(c, r.x - 1, r.y - 1, r.w + 2, r.h + 2, mix(0x00A78BFA, 0x66A78BFA, r.onAnim));
                rrect(c, r.x, r.y, r.w, r.h, mix(0x008B5CF6, VIOLET, r.onAnim));
                c.fill(r.x + 2, r.y + 1, r.x + r.w - 2, r.y + 2, (int) (0x38 * r.onAnim) << 24 | 0xFFFFFF);
            }
            if (r.hover > 0.03f) rrect(c, r.x, r.y, r.w, r.h, (int) (0x26 * r.hover) << 24 | 0xFFFFFF);
        }

        int tx = r.x + 7 + Math.round(2 * r.hover);
        if (r.icon != null) {
            c.drawItem(new ItemStack(r.icon), r.x + 1, r.y + (r.h - 16) / 2);
            tx = r.x + 19 + Math.round(2 * r.hover);
        }
        int ty = r.y + (r.h - 9) / 2 + 1;
        int labelColor = r.onAnim > 0.5f ? 0xFFFFFFFF : TEXT;

        if (r.entry != null) {
            int cur = Config.maxPrice(r.entry);
            int mX = minusX(r), pX = plusX(r), by = r.y + 3;
            boolean hm = inBody && inside(mx, my, mX, by, 12, 12), hp = inBody && inside(mx, my, pX, by, 12, 12);
            rrect(c, mX, by, 12, 12, hm ? 0x66000000 : 0x33000000);
            rrect(c, pX, by, 12, 12, hp ? 0x66000000 : 0x33000000);
            c.fill(mX + 3, by + 5, mX + 9, by + 6, 0xFFFFFFFF);
            c.fill(pX + 3, by + 5, pX + 9, by + 6, 0xFFFFFFFF);
            c.fill(pX + 5, by + 3, pX + 6, by + 9, 0xFFFFFFFF);
            String val = cur >= 64 ? "any" : String.valueOf(cur);
            centered(c, val, (mX + 12 + pX) / 2, ty, on ? 0xFFFFFFFF : 0xFFB9A8E8);
            text(c, textRenderer.trimToWidth(r.label.get(), Math.max(10, mX - tx - 3)), tx, ty, labelColor);
            if (hm || hp) hint = "Max emeralds you pay per trade for " + r.entry.name + " (any = no limit)";
            else if (hov) hint = r.entry.name + ": click to " + (on ? "stop" : "start") + " buying  |  max "
                    + (cur >= 64 ? "any" : cur) + " emeralds per trade"
                    + (r.entry.extra != null ? "  |  needs " + r.entry.extra.getName().getString() + " in inventory" : "");
            return;
        }

        String val = r.value == null ? "" : r.value.get();
        int vw = textRenderer.getWidth(val);
        text(c, textRenderer.trimToWidth(r.label.get(), Math.max(10, r.x + r.w - 6 - vw - 6 - tx)), tx, ty, labelColor);
        if (!val.isEmpty()) text(c, val, r.x + r.w - 6 - vw, ty, clickable ? (on ? 0xFFEDE9FE : 0xFF8B7AB8) : 0xFFC4B5FD);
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

    // -------------------------------------------------------------- helpers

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

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(textRenderer, Text.literal(s), x, y, color, false);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        text(c, s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private static void chevronDown(DrawContext c, int cx, int y, int col) {
        for (int i = 0; i < 4; i++) c.fill(cx - 4 + i, y + i, cx + 5 - i, y + i + 1, col);
    }

    private static void chevronRight(DrawContext c, int x, int cy, int col) {
        for (int i = 0; i < 4; i++) c.fill(x + i, cy + i, x + i + 1, cy + 9 - i, col);
    }

    /** Rounded rectangle (radius 2), non-overlapping fills so translucent colours stay even. */
    private static void rrect(DrawContext c, int x, int y, int w, int h, int col) {
        if (w < 4 || h < 4) { c.fill(x, y, x + w, y + h, col); return; }
        c.fill(x + 2, y, x + w - 2, y + 1, col);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, col);
        c.fill(x, y + 2, x + w, y + h - 2, col);
        c.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, col);
        c.fill(x + 2, y + h - 1, x + w - 2, y + h, col);
    }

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
