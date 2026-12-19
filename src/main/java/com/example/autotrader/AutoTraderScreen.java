package com.example.autotrader;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

public class AutoTraderScreen extends Screen {
    private final Screen parent;
    private int top;

    public AutoTraderScreen(Screen parent) {
        super(Text.literal("Auto Trader"));
        this.parent = parent;
    }

    private static Text itemLabel(Item item) {
        boolean on = Config.wants(item);
        return Text.empty().append(item.getName())
                .append(Text.literal(on ? ": ON" : ": OFF").formatted(on ? Formatting.GREEN : Formatting.RED));
    }

    private static Text limitLabel() {
        int l = Config.limit();
        return Text.literal("Stop buying an item at: " + (l == 0 ? "Unlimited" : l + " in inventory"));
    }

    private static Text sellLabel() {
        boolean on = Config.autoSell();
        return Text.empty().append(Text.literal("Auto /" + Config.sellCommand() + " when full (apples + golden carrots): "))
                .append(Text.literal(on ? "ON" : "OFF").formatted(on ? Formatting.GREEN : Formatting.RED));
    }

    private static Text startLabel() {
        return Text.literal(AutoTraderMod.BOT.isEnabled() ? "Stop Trading" : "Start Trading");
    }

    @Override
    protected void init() {
        int cx = width / 2;
        top = height / 2 - 100;

        List<Item> opts = Config.OPTIONS;
        for (int i = 0; i < opts.size(); i++) {
            Item item = opts.get(i);
            int col = i % 2, row = i / 2;
            int x = cx - 135 + col * 160;
            int y = top + 34 + row * 24;
            addDrawableChild(ButtonWidget.builder(itemLabel(item), b -> {
                Config.toggle(item);
                b.setMessage(itemLabel(item));
            }).dimensions(x, y, 125, 20).build());
        }

        int y = top + 34 + 4 * 24 + 6;
        addDrawableChild(ButtonWidget.builder(limitLabel(), b -> {
            Config.cycleLimit();
            b.setMessage(limitLabel());
        }).dimensions(cx - 155, y, 310, 20).build());

        addDrawableChild(ButtonWidget.builder(sellLabel(), b -> {
            Config.toggleAutoSell();
            b.setMessage(sellLabel());
        }).dimensions(cx - 155, y + 26, 310, 20).build());

        addDrawableChild(ButtonWidget.builder(startLabel(), b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (AutoTraderMod.BOT.isEnabled()) {
                AutoTraderMod.BOT.stop(mc, "Auto Trader: OFF");
                b.setMessage(startLabel());
            } else {
                AutoTraderMod.BOT.start(mc);
                if (AutoTraderMod.BOT.isEnabled()) mc.setScreen(null);
            }
        }).dimensions(cx - 155, y + 52, 152, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
                .dimensions(cx + 3, y + 52, 152, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, top, 0xFFFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Choose what to buy from farmer villagers (paid in emeralds)"), cx, top + 14, 0xFFAAAAAA);

        List<Item> opts = Config.OPTIONS;
        for (int i = 0; i < opts.size(); i++) {
            int col = i % 2, row = i / 2;
            ctx.drawItem(new ItemStack(opts.get(i)), cx - 135 + col * 160 - 20, top + 34 + row * 24 + 2);
        }

        int y = top + 34 + 4 * 24 + 6 + 78;
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(AutoTraderMod.BOT.status()), cx, y, 0xFFFFFF55);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void close() { client.setScreen(parent); }
}
