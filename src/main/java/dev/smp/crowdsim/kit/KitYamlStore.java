package dev.smp.crowdsim.kit;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

public final class KitYamlStore {
    private KitYamlStore() { }

    public static Map<String, Object> serializeItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return Map.of();
        return new LinkedHashMap<>(item.serialize());
    }

    public static ItemStack deserializeItem(Map<String, Object> serialized) {
        if (serialized == null || serialized.isEmpty()) return null;
        return ItemStack.deserialize(new LinkedHashMap<>(serialized));
    }

    public static Map<String, Object> copySerializedItem(Map<?, ?> serialized) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : serialized.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), copyValue(entry.getValue()));
        }
        return copy;
    }

    private static Object copyValue(Object value) {
        if (value instanceof ConfigurationSection section) return copySerializedItem(section.getValues(false));
        if (value instanceof Map<?, ?> map) return copySerializedItem(map);
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            for (Object item : list) copy.add(copyValue(item));
            return copy;
        }
        return value;
    }

    public static void saveAtomically(File target, YamlConfiguration yaml) throws IOException {
        Path path = target.toPath().toAbsolutePath();
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        yaml.save(temporary.toFile());
        try {
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
