package fr.senaxzzonyt.atouts;

import org.bukkit.Material;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;

public enum Perk {

    FORCE("force", "Force I", "§c",
            new String[]{"DIAMOND_SWORD"},
            new String[]{"STRENGTH", "INCREASE_DAMAGE"}),
    SPEED("speed", "Speed I", "§b",
            new String[]{"FEATHER"},
            new String[]{"SPEED"}),
    HASTE("haste", "Haste I", "§e",
            new String[]{"IRON_PICKAXE"},
            new String[]{"HASTE", "FAST_DIGGING"}),
    FIRE_RESISTANCE("fireresistance", "Fire Resistance", "§6",
            new String[]{"MAGMA_CREAM"},
            new String[]{"FIRE_RESISTANCE"}),
    NIGHT_VISION("nightvision", "Night Vision", "§5",
            new String[]{"ENDER_EYE", "EYE_OF_ENDER"},
            new String[]{"NIGHT_VISION"});

    private final String key;
    private final String displayName;
    private final String color;
    private final String[] materialNames;
    private final String[] effectNames;

    Perk(String key, String displayName, String color, String[] materialNames,
         String[] effectNames) {
        this.key = key;
        this.displayName = displayName;
        this.color = color;
        this.materialNames = materialNames;
        this.effectNames = effectNames;
    }

    public String getKey() {
        return key;
    }

    public String getColoredName() {
        return color + displayName;
    }

    public String getPermission() {
        return "atouts." + key;
    }

    public String getPricePath() {
        return "prices." + key;
    }

    public Material getIcon() {
        for (String name : materialNames) {
            Material material = Material.getMaterial(name);
            if (material != null) {
                return material;
            }
        }
        return Material.PAPER;
    }

    public PotionEffectType getEffectType() {
        for (String name : effectNames) {
            PotionEffectType type = PotionEffectType.getByName(name);
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    public static Perk fromKey(String key) {
        if (key == null) {
            return null;
        }
        for (Perk perk : values()) {
            if (perk.key.equalsIgnoreCase(key)) {
                return perk;
            }
        }
        return null;
    }

    public static List<String> keys() {
        List<String> keys = new ArrayList<String>();
        for (Perk perk : values()) {
            keys.add(perk.key);
        }
        return keys;
    }

    public static String keyList() {
        return String.join(", ", keys());
    }
}
