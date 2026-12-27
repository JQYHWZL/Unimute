package net.minecraftforge.fml.loading;

import java.util.Map;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;

/**
 * {@code mods.toml} 里的 {@code ${global.mcVersion}} / {@code ${file.jarVersion}} 这类占位符替换
 * （对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>上游用 commons-lang3 的 {@code StrLookup}/{@code StrSubstitutor} 做替换；这里按同一语义
 * （{@code ${key}}，未知解析结果保留原文）自己实现，避免依赖弃用的 {@code org.apache.commons.lang3.text} 包。
 * 已知键两枚：{@code global.mcVersion}/{@code global.forgeVersion} 取 {@link FMLLoader#versionInfo()}，
 * {@code file.<key>} 取 {@link ModFile#getSubstitutionMap()}。
 */
public class StringSubstitutor {

    private static final Map<String, String> GLOBALS = Map.of(
            "mcVersion", FMLLoader.versionInfo().mcVersion(),
            "forgeVersion", FMLLoader.versionInfo().forgeVersion());

    public static String replace(String in, ModFile file) {
        return substitute(in, key -> lookup(key, file));
    }

    /** 上游 {@code StrLookup} 的 {@code lookup}：认不出的键返回键名本身（{@code file} 缺文件时返回键名）。 */
    private static String lookup(String key, ModFile file) {
        String[] parts = key.split("\\.");
        if (parts.length == 1) {
            return key;
        }
        String pfx = parts[0];
        if ("global".equals(pfx)) {
            return GLOBALS.get(parts[1]);
        }
        if ("file".equals(pfx) && file != null) {
            Object substitutions = file.getSubstitutionMap().get();
            return String.valueOf(((java.util.Map<?, ?>) substitutions).get(parts[1]));
        }
        return key;
    }

    /** commons-lang3 {@code StrSubstitutor.replace} 的同义读法：{@code lookup} 为 null 时保留 {@code ${key}}。 */
    private static String substitute(String in, java.util.function.Function<String, String> resolver) {
        if (in == null || in.indexOf("${") < 0) {
            return in;
        }
        StringBuilder out = new StringBuilder(in.length());
        int i = 0;
        while (i < in.length()) {
            int start = in.indexOf("${", i);
            if (start < 0) {
                out.append(in, i, in.length());
                break;
            }
            int end = in.indexOf('}', start + 2);
            if (end < 0) {
                out.append(in, i, in.length());
                break;
            }
            out.append(in, i, start);
            String key = in.substring(start + 2, end);
            String value = resolver.apply(key);
            if (value != null) {
                out.append(value);
            } else {
                out.append("${").append(key).append('}');
            }
            i = end + 1;
        }
        return out.toString();
    }
}
