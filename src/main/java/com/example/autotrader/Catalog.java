package com.example.autotrader;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Everything villagers sell for emeralds (Java Edition), grouped by profession. */
public final class Catalog {

    public static final class Entry {
        public final String profession, key, name;
        public final Item icon;
        /** Second payment item some trades need (book for enchanted books, compass for maps...), or null. */
        public final Item extra;
        /** Default "max emeralds per trade" (64 = no limit). */
        public final int defaultMax;
        private final Predicate<String> idMatch;

        Entry(String profession, String key, String name, Item icon, Item extra, int defaultMax, Predicate<String> idMatch) {
            this.profession = profession; this.key = key; this.name = name; this.icon = icon;
            this.extra = extra; this.defaultMax = defaultMax; this.idMatch = idMatch;
        }

        public String id() { return profession + "/" + key; }

        public boolean matches(ItemStack s) {
            return idMatch.test(Registries.ITEM.getId(s.getItem()).getPath());
        }
    }

    public static final List<String> PROFESSIONS = List.of(
            "farmer", "armorer", "butcher", "cartographer", "cleric", "fisherman", "fletcher",
            "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith");

    public static final List<Entry> ALL = new ArrayList<>();
    private static final Map<String, Item> ICONS = new LinkedHashMap<>();

    private Catalog() {}

    public static String title(String prof) {
        return Character.toUpperCase(prof.charAt(0)) + prof.substring(1);
    }

    public static Item icon(String prof) { return ICONS.getOrDefault(prof, Items.EMERALD); }

    public static List<Entry> of(String prof) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : ALL) if (e.profession.equals(prof)) out.add(e);
        return out;
    }

    /** The catalog entry for something a villager of this profession sells (profession null = any). */
    public static Entry find(String prof, ItemStack sell) {
        for (Entry e : ALL) {
            if ((prof == null || e.profession.equals(prof)) && e.matches(sell)) return e;
        }
        return null;
    }

    // ------------------------------------------------------------------ data

    private static void add(String prof, Item item, String name) { add(prof, item, name, null, 64); }

    private static void add(String prof, Item item, String name, Item extra, int max) {
        String path = Registries.ITEM.getId(item).getPath();
        ALL.add(new Entry(prof, path, name, item, extra, max, p -> p.equals(path)));
    }

    private static void group(String prof, String key, Item icon, String name, Predicate<String> match) {
        ALL.add(new Entry(prof, key, name, icon, null, 64, match));
    }

    static {
        ICONS.put("farmer", Items.WHEAT);
        ICONS.put("armorer", Items.IRON_CHESTPLATE);
        ICONS.put("butcher", Items.COOKED_PORKCHOP);
        ICONS.put("cartographer", Items.MAP);
        ICONS.put("cleric", Items.BREWING_STAND);
        ICONS.put("fisherman", Items.FISHING_ROD);
        ICONS.put("fletcher", Items.BOW);
        ICONS.put("leatherworker", Items.LEATHER);
        ICONS.put("librarian", Items.LECTERN);
        ICONS.put("mason", Items.STONECUTTER);
        ICONS.put("shepherd", Items.WHITE_WOOL);
        ICONS.put("toolsmith", Items.IRON_PICKAXE);
        ICONS.put("weaponsmith", Items.IRON_SWORD);

        // Farmer
        add("farmer", Items.BREAD, "Bread");
        add("farmer", Items.PUMPKIN_PIE, "Pumpkin Pie");
        add("farmer", Items.APPLE, "Apple", null, 1);
        add("farmer", Items.COOKIE, "Cookie");
        add("farmer", Items.CAKE, "Cake");
        add("farmer", Items.SUSPICIOUS_STEW, "Sus. Stew");
        add("farmer", Items.GOLDEN_CARROT, "Golden Carrot", null, 3);
        add("farmer", Items.GLISTERING_MELON_SLICE, "Melon Slice");

        // Armorer
        add("armorer", Items.IRON_HELMET, "Iron Helmet");
        add("armorer", Items.IRON_CHESTPLATE, "Iron Chestplate");
        add("armorer", Items.IRON_LEGGINGS, "Iron Leggings");
        add("armorer", Items.IRON_BOOTS, "Iron Boots");
        add("armorer", Items.BELL, "Bell");
        add("armorer", Items.CHAINMAIL_BOOTS, "Chain Boots");
        add("armorer", Items.CHAINMAIL_LEGGINGS, "Chain Leggings");
        add("armorer", Items.CHAINMAIL_HELMET, "Chain Helmet");
        add("armorer", Items.CHAINMAIL_CHESTPLATE, "Chain Chestplate");
        add("armorer", Items.SHIELD, "Shield");
        add("armorer", Items.DIAMOND_LEGGINGS, "Dia. Leggings");
        add("armorer", Items.DIAMOND_BOOTS, "Dia. Boots");
        add("armorer", Items.DIAMOND_HELMET, "Dia. Helmet");
        add("armorer", Items.DIAMOND_CHESTPLATE, "Dia. Chestplate");

        // Butcher
        add("butcher", Items.RABBIT_STEW, "Rabbit Stew");
        add("butcher", Items.COOKED_PORKCHOP, "Cooked Porkchop");
        add("butcher", Items.COOKED_CHICKEN, "Cooked Chicken");

        // Cartographer
        add("cartographer", Items.MAP, "Empty Map");
        add("cartographer", Items.FILLED_MAP, "Explorer Map", Items.COMPASS, 64);
        add("cartographer", Items.ITEM_FRAME, "Item Frame");
        group("cartographer", "banner", Items.WHITE_BANNER, "Banner", p -> p.endsWith("_banner"));
        add("cartographer", Items.GLOBE_BANNER_PATTERN, "Globe Pattern");

        // Cleric
        add("cleric", Items.REDSTONE, "Redstone");
        add("cleric", Items.LAPIS_LAZULI, "Lapis Lazuli");
        add("cleric", Items.GLOWSTONE, "Glowstone");
        add("cleric", Items.ENDER_PEARL, "Ender Pearl");
        add("cleric", Items.EXPERIENCE_BOTTLE, "XP Bottle");

        // Fisherman
        add("fisherman", Items.COD_BUCKET, "Bucket of Cod");
        add("fisherman", Items.CAMPFIRE, "Campfire");
        add("fisherman", Items.FISHING_ROD, "Fishing Rod");

        // Fletcher
        add("fletcher", Items.ARROW, "Arrow");
        add("fletcher", Items.BOW, "Bow");
        add("fletcher", Items.CROSSBOW, "Crossbow");
        add("fletcher", Items.TIPPED_ARROW, "Tipped Arrow", Items.ARROW, 64);

        // Leatherworker
        add("leatherworker", Items.LEATHER_LEGGINGS, "Leather Pants");
        add("leatherworker", Items.LEATHER_CHESTPLATE, "Leather Tunic");
        add("leatherworker", Items.LEATHER_HELMET, "Leather Cap");
        add("leatherworker", Items.LEATHER_BOOTS, "Leather Boots");
        add("leatherworker", Items.LEATHER_HORSE_ARMOR, "Horse Armor");
        add("leatherworker", Items.SADDLE, "Saddle");

        // Librarian
        add("librarian", Items.BOOKSHELF, "Bookshelf");
        add("librarian", Items.ENCHANTED_BOOK, "Enchanted Book", Items.BOOK, 64);
        add("librarian", Items.LANTERN, "Lantern");
        add("librarian", Items.GLASS, "Glass");
        add("librarian", Items.CLOCK, "Clock");
        add("librarian", Items.COMPASS, "Compass");
        add("librarian", Items.RED_CANDLE, "Red Candle");
        add("librarian", Items.YELLOW_CANDLE, "Yellow Candle");

        // Mason
        add("mason", Items.BRICK, "Brick");
        add("mason", Items.CHISELED_STONE_BRICKS, "Chiseled Bricks");
        add("mason", Items.DRIPSTONE_BLOCK, "Dripstone");
        add("mason", Items.POLISHED_ANDESITE, "Pol. Andesite");
        add("mason", Items.POLISHED_DIORITE, "Pol. Diorite");
        add("mason", Items.POLISHED_GRANITE, "Pol. Granite");
        group("mason", "terracotta", Items.TERRACOTTA, "Terracotta",
                p -> p.endsWith("terracotta") && !p.contains("glazed"));
        group("mason", "glazed_terracotta", Items.WHITE_GLAZED_TERRACOTTA, "Glazed Terracotta",
                p -> p.contains("glazed_terracotta"));
        add("mason", Items.QUARTZ_PILLAR, "Quartz Pillar");
        add("mason", Items.QUARTZ_BLOCK, "Quartz Block");

        // Shepherd
        add("shepherd", Items.SHEARS, "Shears");
        group("shepherd", "wool", Items.WHITE_WOOL, "Wool", p -> p.endsWith("_wool"));
        group("shepherd", "carpet", Items.WHITE_CARPET, "Carpet", p -> p.endsWith("_carpet"));
        group("shepherd", "bed", Items.WHITE_BED, "Bed", p -> p.endsWith("_bed"));
        group("shepherd", "banner", Items.WHITE_BANNER, "Banner", p -> p.endsWith("_banner"));
        add("shepherd", Items.PAINTING, "Painting");

        // Toolsmith
        add("toolsmith", Items.STONE_AXE, "Stone Axe");
        add("toolsmith", Items.STONE_SHOVEL, "Stone Shovel");
        add("toolsmith", Items.STONE_PICKAXE, "Stone Pickaxe");
        add("toolsmith", Items.STONE_HOE, "Stone Hoe");
        add("toolsmith", Items.BELL, "Bell");
        add("toolsmith", Items.IRON_AXE, "Iron Axe");
        add("toolsmith", Items.IRON_SHOVEL, "Iron Shovel");
        add("toolsmith", Items.IRON_PICKAXE, "Iron Pickaxe");
        add("toolsmith", Items.DIAMOND_HOE, "Diamond Hoe");
        add("toolsmith", Items.DIAMOND_AXE, "Diamond Axe");
        add("toolsmith", Items.DIAMOND_SHOVEL, "Diamond Shovel");
        add("toolsmith", Items.DIAMOND_PICKAXE, "Diamond Pickaxe");

        // Weaponsmith
        add("weaponsmith", Items.IRON_AXE, "Iron Axe");
        add("weaponsmith", Items.IRON_SWORD, "Iron Sword");
        add("weaponsmith", Items.BELL, "Bell");
        add("weaponsmith", Items.DIAMOND_AXE, "Diamond Axe");
        add("weaponsmith", Items.DIAMOND_SWORD, "Diamond Sword");
    }
}
