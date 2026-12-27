/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading.targets;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * 上游 fmlloader 47.4.28 的 {@code ArgumentList}：命令行参数的有序条目表（原始参数保序、
 * 具名参数可按 key 取/改/删）。从 {@code from(String...)} 解析：{@code --} 之后全是原始参数，
 * {@code -} 是原始参数，{@code -k v} / {@code -k=v} 是具名参数。
 */
class ArgumentList {

    private static final Logger LOGGER = LogUtils.getLogger();
    private final List<Supplier<String[]>> entries = new ArrayList<>();
    private final Map<String, EntryValue> values = new HashMap<>();

    ArgumentList() {
    }

    public static ArgumentList from(String... args) {
        ArgumentList ret = new ArgumentList();
        boolean ended = false;
        for (int x = 0; x < args.length; x++) {
            if (!ended) {
                if ("--".equals(args[x])) {
                    ended = true;
                    continue;
                }
                if ("-".equals(args[x])) {
                    ret.addRaw(args[x]);
                    continue;
                }
                if (args[x].startsWith("-")) {
                    String value;
                    String key;
                    int idx = args[x].indexOf('=');
                    key = idx == -1 ? args[x] : args[x].substring(0, idx);
                    value = idx == -1 ? null : (idx == args[x].length() - 1 ? "" : args[x].substring(idx + 1));
                    if (idx == -1 && x + 1 < args.length && !args[x + 1].startsWith("-")) {
                        ret.addArg(true, key, args[x + 1]);
                        x++;
                        continue;
                    }
                    ret.addArg(false, key, value);
                    continue;
                }
                ret.addRaw(args[x]);
                continue;
            }
            ret.addRaw(args[x]);
        }
        return ret;
    }

    public void addRaw(String arg) {
        entries.add(() -> new String[] {arg});
    }

    public void addArg(boolean split, String raw, String value) {
        int idx = raw.startsWith("--") ? 2 : 1;
        String prefix = raw.substring(0, idx);
        String key = raw.substring(idx);
        EntryValue entry = new EntryValue(split, prefix, key, value);
        if (values.containsKey(key)) {
            LOGGER.info("Duplicate entries for " + key + " Unindexable");
        } else {
            values.put(key, entry);
        }
        entries.add(entry);
    }

    public String[] getArguments() {
        return entries.stream().flatMap(e -> Arrays.asList(e.get()).stream()).toArray(String[]::new);
    }

    public boolean hasValue(String key) {
        return getOrDefault(key, null) != null;
    }

    public String get(String key) {
        EntryValue ent = values.get(key);
        return ent == null ? null : ent.getValue();
    }

    public String getOrDefault(String key, String value) {
        EntryValue ent = values.get(key);
        return ent == null ? value : (ent.getValue() == null ? value : ent.getValue());
    }

    public void put(String key, String value) {
        EntryValue entry = values.get(key);
        if (entry == null) {
            entry = new EntryValue(true, "--", key, value);
            values.put(key, entry);
            entries.add(entry);
        } else {
            entry.setValue(value);
        }
    }

    public void putLazy(String key, String value) {
        EntryValue ent = values.get(key);
        if (ent == null) {
            addArg(true, "--" + key, value);
        } else if (ent.getValue() == null) {
            ent.setValue(value);
        }
    }

    public String remove(String key) {
        EntryValue ent = values.remove(key);
        if (ent == null) {
            return null;
        }
        entries.remove(ent);
        return ent.getValue();
    }

    private static class EntryValue implements Supplier<String[]> {
        private final String prefix;
        private final String key;
        private final boolean split;
        private String value;

        public EntryValue(boolean split, String prefix, String key, String value) {
            this.split = split;
            this.prefix = prefix;
            this.key = key;
            this.value = value;
        }

        public String getKey() {
            return key;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }

        @Override
        public String[] get() {
            if (getValue() == null) {
                return new String[] {prefix + getKey()};
            }
            if (split) {
                return new String[] {prefix + getKey(), getValue()};
            }
            return new String[] {prefix + getKey() + "=" + getValue()};
        }

        @Override
        public String toString() {
            return String.join(", ", get());
        }
    }
}
