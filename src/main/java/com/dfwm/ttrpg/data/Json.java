package com.dfwm.ttrpg.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.util.GsonHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Reads values from addon files. Whatever is wrong is said in words the author of the file understands. */
public final class Json {
    private Json() {}

    public static <E extends Enum<E>> E oneOf(Class<E> type, String value, String field) {
        for (E e : type.getEnumConstants()) if (e.name().equalsIgnoreCase(value)) return e;
        throw new JsonParseException("\"" + field + "\" can't be \"" + value + "\". Use one of: " + Arrays.toString(type.getEnumConstants()).toLowerCase(Locale.ROOT));
    }

    /** Null when the field isn't there. */
    public static <E extends Enum<E>> E oneOf(Class<E> type, JsonObject o, String field) {
        return o.has(field) && !o.get(field).isJsonNull() ? oneOf(type, GsonHelper.getAsString(o, field), field) : null;
    }

    public static List<String> strings(JsonObject o, String field) {
        List<String> out = new ArrayList<>();
        if (!o.has(field)) return out;
        JsonElement e = o.get(field);
        if (e.isJsonPrimitive()) out.add(e.getAsString());
        else for (JsonElement one : GsonHelper.convertToJsonArray(e, field)) out.add(GsonHelper.convertToString(one, field));
        return out;
    }

    public static <E extends Enum<E>> List<E> list(Class<E> type, JsonObject o, String field) {
        return strings(o, field).stream().map(v -> oneOf(type, v, field)).toList();
    }

    public static List<JsonObject> objects(JsonObject o, String field) {
        List<JsonObject> out = new ArrayList<>();
        JsonArray all = GsonHelper.getAsJsonArray(o, field, new JsonArray());
        for (JsonElement e : all) out.add(GsonHelper.convertToJsonObject(e, field));
        return out;
    }

    /** A whole number within limits, or the given one when the field isn't there. */
    public static int number(JsonObject o, String field, int missing, int min, int max) {
        int n = GsonHelper.getAsInt(o, field, missing);
        if (n < min || n > max) throw new JsonParseException("\"" + field + "\" must be from " + min + " to " + max + ", not " + n);
        return n;
    }

    /** Without the namespace when it is one of ours. Also the name of the picture that goes with it. */
    public static String shortId(String id) {
        return id.startsWith("dfwm_ttrpg:") ? id.substring(11) : id;
    }

    /** One of ours when it is written without a namespace. */
    public static String id(String written) {
        return written.contains(":") ? written : "dfwm_ttrpg:" + written;
    }
}
