package com.example.autotrader;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Saved to .minecraft/config/autotrader.json */
public final class Config {
    /** "Keep up to N of each item in the inventory" choices; 0 = unlimited. */
    public static final int[] LIMITS = {0, 64, 128, 256, 512, 1024};
    /** Steps for the "max emeralds per trade" setting; 64 means no limit. */
    public static final int[] LADDER = {1, 2, 3, 4, 5, 6, 8, 10, 12, 16, 20, 24, 32, 48, 64};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final class Data {
        List<String> enabled = new ArrayList<>(List.of("farmer/apple", "farmer/golden_carrot"));
        Map<String, Integer> prices = new HashMap<>();
        Map<String, float[]> pos = new HashMap<>();
        Map<String, Boolean> collapsed = new HashMap<>();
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
                if (d != null) {
                    if (d.enabled == null) d.enabled = new ArrayList<>();
                    if (d.prices == null) d.prices = new HashMap<>();
                    if (d.pos == null) d.pos = new HashMap<>();
                    if (d.collapsed == null) d.collapsed = new HashMap<>();
                    data = d;
                }
            }
        } catch (Exception ignored) {}
    }

    public static void save() {
        try { Files.writeString(file(), GSON.toJson(data)); } catch (IOException ignored) {}
    }

    // ---------------------------------------------------------------- items

    public static boolean isEnabled(Catalog.Entry e) { return data.enabled.contains(e.id()); }

    public static void toggle(Catalog.Entry e) {
        if (!data.enabled.remove(e.id())) data.enabled.add(e.id());
        save();
    }

    public static void setAll(boolean on) {
        data.enabled.clear();
        if (on) for (Catalog.Entry e : Catalog.ALL) data.enabled.add(e.id());
        save();
    }

    public static int enabledCount() {
        int n = 0;
        for (Catalog.Entry e : Catalog.ALL) if (isEnabled(e)) n++;
        return n;
    }

    public static boolean anyEnabled(String profession) {
        for (Catalog.Entry e : Catalog.ALL) if (e.profession.equals(profession) && isEnabled(e)) return true;
        return false;
    }

    // --------------------------------------------------------------- prices

    public static int maxPrice(Catalog.Entry e) {
        Integer p = data.prices.get(e.id());
        return p != null ? p : e.defaultMax;
    }

    public static void stepPrice(Catalog.Entry e, int dir) {
        int cur = maxPrice(e), best = 0, bd = Integer.MAX_VALUE;
        for (int i = 0; i < LADDER.length; i++) {
            int d = Math.abs(LADDER[i] - cur);
            if (d < bd) { bd = d; best = i; }
        }
        best = Math.max(0, Math.min(LADDER.length - 1, best + dir));
        data.prices.put(e.id(), LADDER[best]);
        save();
    }

    public static void resetPrices() { data.prices.clear(); save(); }

    // ------------------------------------------------------------- settings

    public static int limit() { return data.limit; }

    public static void setLimit(int l) { data.limit = l; save(); }

    public static void cycleLimit() {
        int idx = 0;
        for (int i = 0; i < LIMITS.length; i++) if (LIMITS[i] == data.limit) idx = i;
        data.limit = LIMITS[(idx + 1) % LIMITS.length];
        save();
    }

    public static boolean autoSell() { return data.autoSell; }

    public static void toggleAutoSell() { data.autoSell = !data.autoSell; save(); }

    /** Command without the leading slash (edit "sellCommand" in config/autotrader.json to change it). */
    public static String sellCommand() {
        String c = data.sellCommand == null ? "sell" : data.sellCommand.trim();
        while (c.startsWith("/")) c = c.substring(1);
        return c.isEmpty() ? "sell" : c;
    }

    // --------------------------------------------------------------- layout

    public static float[] pos(String id) { return data.pos.get(id); }

    public static void setPos(String id, float x, float y) { data.pos.put(id, new float[]{x, y}); save(); }

    public static Boolean collapsed(String id) { return data.collapsed.get(id); }

    public static void setCollapsed(String id, boolean c) { data.collapsed.put(id, c); save(); }

    public static void resetLayout() { data.pos.clear(); data.collapsed.clear(); save(); }
}
