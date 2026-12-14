package dev.arena.pvpai.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reflection based binder that maps the parsed {@link Json} tree onto the mod's configuration
 * beans. Unknown keys are ignored so that hand-edited files with extra comments survive a load.
 */
public final class ConfigBinder {
    private ConfigBinder() {}

    public static void apply(Object bean, Object tree) {
        if (!(tree instanceof Map<?, ?> map)) return;
        for (Field f : bean.getClass().getDeclaredFields()) {
            int mod = f.getModifiers();
            if (Modifier.isStatic(mod) || Modifier.isTransient(mod) || f.isSynthetic()) continue;
            f.setAccessible(true);
            String key = f.getName();
            if (!map.containsKey(key)) continue;
            try {
                Object value = convert(map.get(key), f);
                if (value != null) f.set(bean, value);
            } catch (Exception ignored) {
                // Keep the previous (default) value when a field cannot be interpreted.
            }
        }
    }

    private static Object convert(Object raw, Field f) throws Exception {
        Class<?> t = f.getType();
        if (raw == null) return null;
        if (t == int.class || t == Integer.class) return (int) Math.round(((Number) raw).doubleValue());
        if (t == long.class || t == Long.class) return Math.round(((Number) raw).doubleValue());
        if (t == double.class || t == Double.class) return ((Number) raw).doubleValue();
        if (t == float.class || t == Float.class) return ((Number) raw).floatValue();
        if (t == boolean.class || t == Boolean.class) return (Boolean) raw;
        if (t == String.class) return String.valueOf(raw);
        if (t.isEnum()) return enumValue(t, String.valueOf(raw));
        if (List.class.isAssignableFrom(t) && raw instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            Class<?> element = Object.class;
            if (f.getGenericType() instanceof ParameterizedType pt) {
                java.lang.reflect.Type arg = pt.getActualTypeArguments()[0];
                if (arg instanceof Class<?> c) element = c;
            }
            for (Object o : list) {
                if (element == String.class) out.add(String.valueOf(o));
                else if (element == Double.class) out.add(((Number) o).doubleValue());
                else if (element == Integer.class) out.add((int) Math.round(((Number) o).doubleValue()));
                else out.add(o);
            }
            return out;
        }
        if (Map.class.isAssignableFrom(t) && raw instanceof Map<?, ?> m) {
            Map<String, String> out = new LinkedHashMap<>();
            m.forEach((k, v) -> out.put(String.valueOf(k), String.valueOf(v)));
            return out;
        }
        if (raw instanceof Map<?, ?> m) {
            Object nested = t.getDeclaredConstructor().newInstance();
            apply(nested, m);
            return nested;
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> t, String name) {
        String cleaned = name.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return Enum.valueOf((Class<? extends Enum>) t, cleaned);
    }
}
