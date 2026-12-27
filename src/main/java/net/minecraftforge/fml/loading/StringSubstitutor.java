package net.minecraftforge.fml.loading;

import com.google.common.collect.ImmutableMap;
import java.util.Map;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import org.apache.commons.lang3.text.StrLookup;
import org.apache.commons.lang3.text.StrSubstitutor;

/**
 * {@code mods.toml} 里的 {@code ${global.mcVersion}} / {@code ${file.jarVersion}} 这类占位符替换
 * （对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>沿用上游的 commons-lang3 {@code StrLookup}/{@code StrSubstitutor} 形态（那正是 {@code StringSubstitutor$1}
 * 这枚匿名 {@code lookup} 的来源）：键不在已知前缀下时原样返回键名，未知 {@code global.*} 返回 null
 * （替换器保留占位符）。
 */
public class StringSubstitutor {
    private static final Map<String, String> globals = ImmutableMap.of(
            "mcVersion", FMLLoader.versionInfo().mcVersion(),
            "forgeVersion", FMLLoader.versionInfo().forgeVersion());

    public static String replace(String in, ModFile file) {
        return new StrSubstitutor(getStringLookup(file)).replace(in);
    }

    private static StrLookup<String> getStringLookup(final ModFile file) {
        return new StrLookup<String>() {
            public String lookup(String key) {
                String[] parts = key.split("\\.");
                if (parts.length == 1) {
                    return key;
                }
                String pfx = parts[0];
                if ("global".equals(pfx)) {
                    return globals.get(parts[1]);
                }
                if ("file".equals(pfx) && file != null) {
                    Object substitutions = file.getSubstitutionMap().get();
                    return String.valueOf(((Map<?, ?>) substitutions).get(parts[1]));
                }
                return key;
            }
        };
    }
}
