package net.neoforged.neoforge.server;

import java.util.HashMap;
import java.util.Map;

/**
 * NeoForge 1.21.1 的 {@code LanguageHook}：把原版语言表与模组注入的翻译合并。
 *
 * <p>已实现 {@link #captureLanguageMap}（上游原文）：记下原版表，并把已登记的模组条目并进去。
 * 未实现：{@code loadLanguage} / {@code loadModLanguages}（依赖 1.21.1 的资源包重开与 {@code I18nManager}），
 * 所以 {@code modTable} 目前恒为空。
 */
public final class LanguageHook {

    private static Map<String, String> defaultLanguageTable = new HashMap<>();
    private static Map<String, net.minecraft.class_2561> defaultLanguageComponentTable = new HashMap<>();
    private static Map<String, String> modTable = new HashMap<>();
    private static Map<String, net.minecraft.class_2561> modComponentTable = new HashMap<>();

    private LanguageHook() {
    }

    public static void captureLanguageMap(Map<String, String> table, Map<String, net.minecraft.class_2561> componentTable) {
        defaultLanguageTable = table;
        defaultLanguageComponentTable = componentTable;
        if (!modTable.isEmpty()) {
            defaultLanguageTable.putAll(modTable);
        }
        if (!modComponentTable.isEmpty()) {
            defaultLanguageComponentTable.putAll(modComponentTable);
        }
    }
}
