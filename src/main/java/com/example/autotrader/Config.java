package com.example.autotrader;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved to .minecraft/config/autotrader.json */
public final class Config {
    /** Everything a farmer villager sells (all paid for with emeralds). */
    public static final List<Item> OPTIONS = List.of(
            Items.APPLE, Items.GOLDEN_CARROT, Items.BREAD, Items.PUMPKIN_PIE,
            Items.COOKIE, Items.CAKE, Items.GLISTERING_MELON_SLICE, Items.SUSPICIOUS_STEW);

    /** "Keep up to N of each item in the inventory" choices; 0 = unlimited. */
    public static final int[] LIMITS = {0, 64, 128, 256, 512, 1024};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final class Data {
        List<String> items = new ArrayList<>(List.of("minecraft:apple", "minecraft:golden_carrot"));
        int limit = 0;
        boolean autoSell = true;
        String sellCommand = "sell";
    }

    private static Data data = new Data();

    private Config() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("autotrader.json");
    }

    public static void load() {
        try {
            if (Files.exists(file())) {
                Data d = GSON.fromJson(Files.readString(file()), Data.class);
                if (d != null && d.items != null) data = d;
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        try { Files.writeString(file(), GSON.toJson(data)); } catch (IOException ignored) {}
    }

    private static String id(Item i) { return Registries.ITEM.getId(i).toString(); }

    public static boolean wants(Item i) { return data.items.contains(id(i)); }

    public static void toggle(Item i) {
        String s = id(i);
        if (!data.items.remove(s)) data.items.add(s);
        save();
    }

    public static int selectedCount() {
        int n = 0;
        for (Item i : OPTIONS) if (wants(i)) n++;
        return n;
    }

    public static int limit() { return data.limit; }

    public static boolean autoSell() { return data.autoSell; }

    public static void toggleAutoSell() { data.autoSell = !data.autoSell; save(); }

    /** Command without the leading slash (edit "sellCommand" in config/autotrader.json to change it). */
    public static String sellCommand() {
        String c = data.sellCommand == null ? "sell" : data.sellCommand.trim();
        while (c.startsWith("/")) c = c.substring(1);
        return c.isEmpty() ? "sell" : c;
    }

    public static void setLimit(int l) { data.limit = l; save(); }

    public static void cycleLimit() {
        int idx = 0;
        for (int i = 0; i < LIMITS.length; i++) if (LIMITS[i] == data.limit) idx = i;
        data.limit = LIMITS[(idx + 1) % LIMITS.length];
        save();
    }
}
