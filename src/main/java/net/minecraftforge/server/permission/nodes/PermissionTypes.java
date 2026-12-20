package net.minecraftforge.server.permission.nodes;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.class_2561;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionTypes}：内置的四个权限类型常量。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * F BOOLEAN  F STRING  F INTEGER  F COMPONENT  M getTypeByName(String)PermissionType
 * </pre>
 *
 * <p><b>实现了</b>：四个常量与按名字查表（名字**大小写不敏感**、查不到返回 {@code null}——上游对
 * 「没有这个类型名」的答案就是 null，不是编一个 STRING）。
 *
 * <p><b>没实现</b>：无。
 */
public final class PermissionTypes {

    public static final PermissionType<Boolean> BOOLEAN = new PermissionType<>("BOOLEAN", Boolean.class);

    public static final PermissionType<String> STRING = new PermissionType<>("STRING", String.class);

    public static final PermissionType<Integer> INTEGER = new PermissionType<>("INTEGER", Integer.class);

    public static final PermissionType<class_2561> COMPONENT = new PermissionType<>("COMPONENT", class_2561.class);

    private static final Map<String, PermissionType<?>> BY_NAME = new LinkedHashMap<>();

    static {
        BY_NAME.put("boolean", BOOLEAN);
        BY_NAME.put("string", STRING);
        BY_NAME.put("integer", INTEGER);
        BY_NAME.put("component", COMPONENT);
    }

    private PermissionTypes() {
    }

    /** 上游语义：按类型名取；没有就答 {@code null}。 */
    public static PermissionType<?> getTypeByName(String name) {
        if (name == null) {
            throw new IllegalArgumentException("类型名不得为空：空名查表只会永远落空");
        }
        return BY_NAME.get(name.toLowerCase(java.util.Locale.ROOT));
    }
}
