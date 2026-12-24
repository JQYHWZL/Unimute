package dev.unimute.coexist;

import dev.unimute.merge.AtMerge;
import java.util.Locale;
import java.util.Objects;

/**
 * 共存模式输出表里的规范化身份键。
 *
 * <p>身份一律按规范化键比较，**不按字节比较**：
 *
 * <ul>
 *   <li>注册项 / 网络通道：{@code modid:path}；</li>
 *   <li>成员：{@code owner#name+descriptor}；</li>
 *   <li>注入点：{@code 目标类#方法描述符 @AtKind(target) ordinal=N [extra]}；</li>
 *   <li>AT 规则：{@code 目标类#成员+描述符}（只有方法带描述符，与 {@link AtMerge} 同一口径）。</li>
 * </ul>
 *
 * <p>类名统一成内部名（点和斜杠归一成斜杠），命名空间统一小写；描述符保持原样。
 */
public final class CoexistKeys {

    private CoexistKeys() {}

    static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " 不得为空");
        }
        return trimmed;
    }

    static String orEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    public static String normalizeModId(String modId) {
        return requireText(modId, "modId").toLowerCase(Locale.ROOT);
    }

    public static String normalizePath(String path) {
        return requireText(path, "path").toLowerCase(Locale.ROOT);
    }

    /** 类名规范成内部名：{@code a.b.C} 与 {@code a/b/C} 是同一个键。 */
    public static String normalizeClass(String name) {
        return requireText(name, "className").replace('.', '/');
    }

    public static String registration(String modId, String path) {
        return normalizeModId(modId) + ":" + normalizePath(path);
    }

    public static String channel(String modId, String path) {
        return registration(modId, path);
    }

    public static String member(String owner, String name, String descriptor) {
        return normalizeClass(owner) + "#" + requireText(name, "member.name") + orEmpty(descriptor);
    }

    /**
     * 与 {@code InjectionMerge.Claim#pointKey()} 同一形状：描述符进键，只按名字会把重载合成一处。
     */
    public static String injectionPoint(
            String targetClass,
            String targetMember,
            String descriptor,
            String atKind,
            String atTarget,
            int ordinal,
            String extra) {
        String tail = orEmpty(extra).isEmpty() ? "" : " " + orEmpty(extra);
        return normalizeClass(targetClass) + "#" + orEmpty(targetMember) + orEmpty(descriptor)
                + " @" + orEmpty(atKind) + "(" + orEmpty(atTarget) + ") ordinal=" + ordinal + tail;
    }

    public static String accessTransformer(
            String targetClass, String member, String descriptor, AtMerge.Target kind) {
        Objects.requireNonNull(kind, "kind");
        return normalizeClass(targetClass) + "#" + orEmpty(member)
                + (kind == AtMerge.Target.METHOD ? orEmpty(descriptor) : "");
    }
}
