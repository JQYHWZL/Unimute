package net.neoforged.neoforge.common;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.neoforge.common.NeoForgeMod}（我们只承载注入点面引用到的成员）。
 *
 * <p>{@link #getProperFilenameValidation()} 读的是上游那个开关字段（默认 {@code false}，由
 * {@link #enableProperFilenameValidation()} 打开）。
 */
public final class NeoForgeMod {

    private static boolean enableProperFilenameValidation = false;

    private NeoForgeMod() {
    }

    public static void enableProperFilenameValidation() {
        enableProperFilenameValidation = true;
    }

    public static boolean getProperFilenameValidation() {
        return enableProperFilenameValidation;
    }
}
