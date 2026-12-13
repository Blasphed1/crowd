package dev.smp.crowdsim.state;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Profiles {

    public enum Rank { SOLDIER, COMMANDER, GENERAL, SPOKE }
    public record Profile(String key, Rank rank, String name, String kit, SkillTier.Mix tiers, boolean nullLook, String skinTexture, String skinSignature, int personas) {
        public void shape(CrowdState state, int slot) {            if (personas < 0) return;
            state.personalityGenome[slot] = GenomeTraits.personalityGenome(key.hashCode());
            state.combatSkillGenome[slot] = GenomeTraits.combatSkillGenome(key.hashCode());
            Persona.apply(state, slot, personas);
        }
    }

    private final Map<String, Profile> byKey;

    private Profiles(Map<String, Profile> byKey) { this.byKey = byKey; }

    public static Profiles empty() { return new Profiles(Map.of()); }
    public static Profiles parse(YamlConfiguration yaml) {        Map<String, Profile> read = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection("profiles");
        if (section != null) for (String key : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(key);
            if (entry == null) throw new IllegalArgumentException("profile '" + key + "' must be a section");
            Rank rank;
            try { rank = Rank.valueOf(entry.getString("rank", "soldier").toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException unknown) {
                throw new IllegalArgumentException("profile '" + key + "' has no rank '" + entry.getString("rank")
                        + "': use soldier, commander, general or spoke");
            }
            String name = entry.getString("name", "");
            if (!name.isEmpty() && !name.matches("[A-Za-z0-9_]{3,16}"))
                throw new IllegalArgumentException("profile '" + key + "' name must be 3..16 letters, digits or _");
            String tiers = entry.getString("tiers", "");
            SkillTier.Mix mix;
            try { mix = tiers.isBlank() ? null : SkillTier.Mix.parse(tiers); }
            catch (IllegalArgumentException bad) {
                throw new IllegalArgumentException("profile '" + key + "': " + bad.getMessage());
            }
            String kit = entry.getString("kit", "");
            List<String> three = entry.getStringList("personas");
            int personas = -1;
            if (entry.contains("personas")) {
                if (three.size() != 3)
                    throw new IllegalArgumentException("profile '" + key + "' needs exactly three personas");
                try {
                    personas = Persona.pack(Persona.byName(three.get(0)), Persona.byName(three.get(1)),
                            Persona.byName(three.get(2)));
                } catch (IllegalStateException unknown) {
                    throw new IllegalArgumentException("profile '" + key + "' has a persona that does not exist: "
                            + three);
                }
            }
            read.put(key.toLowerCase(Locale.ROOT), new Profile(key.toLowerCase(Locale.ROOT), rank,
                    name.isEmpty() ? null : name, kit.isEmpty() ? null : kit, mix, entry.getBoolean("null-look", true),
                    entry.getString("skin.texture", ""), entry.getString("skin.signature", ""), personas));
        }
        return new Profiles(read);
    }

    public Profile require(String key) {        Profile profile = byKey.get(key.toLowerCase(Locale.ROOT));
        if (profile == null) throw new IllegalArgumentException("no profile '" + key + "'; there are " + names());
        return profile;
    }

    public List<String> names() { return List.copyOf(byKey.keySet()); }}
