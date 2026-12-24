package com.dfwm.ttrpg.sheet;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Magic items a character is attuned to, the oldest first. */
final class Attunements {
    private final Map<UUID, String> names = new LinkedHashMap<>();

    boolean has(UUID item) {
        return item != null && names.containsKey(item);
    }

    int count() {
        return names.size();
    }

    /** @return the names of older items that had to make room */
    List<String> add(UUID item, String name, int limit) {
        List<String> gone = new ArrayList<>();
        for (var oldest = names.values().iterator(); names.size() >= limit && oldest.hasNext(); ) {
            gone.add(oldest.next());
            oldest.remove();
        }
        names.put(item, name);
        return gone;
    }

    void save(CompoundTag tag) {
        ListTag list = new ListTag();
        names.forEach((id, name) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("Id", id);
            one.putString("Name", name);
            list.add(one);
        });
        tag.put("Attuned", list);
    }

    void load(CompoundTag tag) {
        names.clear();
        for (Tag t : tag.getList("Attuned", Tag.TAG_COMPOUND)) names.put(((CompoundTag) t).getUUID("Id"), ((CompoundTag) t).getString("Name"));
    }
}
