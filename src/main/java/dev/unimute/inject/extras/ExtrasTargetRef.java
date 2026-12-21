package dev.unimute.inject.extras;

import java.util.Optional;

/**
 * {@code @At.target} 的解析结果：{@code Lowner;name(desc)}（方法）、{@code Lowner;name:desc}（字段）、
 * {@code Lowner;}（构造/类型）。
 *
 * <p>为什么单独一个类型而不是继续用字符串：落点匹配要分别比 owner、name、descriptor 三段，
 * 其中任一段不符都得能说清是哪一段。拼成一个串比较时，「宿主里没有这个成员」与「描述符写错了」
 * 会在记录表上退化成同一行，而这两种事的修复动作完全不同。
 *
 * @param owner      内部名，例如 {@code net/minecraft/client/MinecraftClient}
 * @param name       成员名；{@code NEW} 这类只有类型的目标为空
 * @param descriptor 方法描述符 {@code (I)V} 或字段描述符 {@code I}
 */
public record ExtrasTargetRef(String owner, Optional<String> name, String descriptor) {

    public ExtrasTargetRef {
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("extras.target.owner 不得为空");
        }
        name = name == null ? Optional.empty() : name;
        if (descriptor == null) {
            throw new IllegalArgumentException("extras.target.descriptor 不得为空");
        }
    }

    /** 便于记录表与拒绝理由：原样拼回上游写法的形状。 */
    public String describe() {
        String suffix = name.isEmpty() ? "" : (descriptor.startsWith("(") ? name.get() + descriptor : name.get() + ":" + descriptor);
        return "L" + owner + ";" + suffix;
    }

    /**
     * 解析上游 {@code @At.target} 的字面量。
     *
     * <p>只接受带命名空间与描述符的写法：裸名会把同名重载挑错（这条判据与 {@code inject/arg} 一致）。
     *
     * @return 空表示这个字面量不是加载器认识的形态
     */
    public static Optional<ExtrasTargetRef> parse(String literal) {
        String text = java.util.Objects.requireNonNull(literal, "at.target").trim();
        if (!text.startsWith("L")) {
            return Optional.empty();
        }
        int semicolon = text.indexOf(';');
        if (semicolon < 0) {
            return Optional.empty();
        }
        String owner = text.substring(1, semicolon);
        if (owner.isEmpty() || semicolon == text.length() - 1) {
            // 只有 owner：NEW 的写法 "Lfoo/Bar;"
            return Optional.of(new ExtrasTargetRef(owner, Optional.empty(), ""));
        }
        String rest = text.substring(semicolon + 1);
        int paren = rest.indexOf('(');
        if (paren >= 0) {
            String name = rest.substring(0, paren);
            String descriptor = rest.substring(paren);
            return (name.isEmpty() || !ExtrasDescriptors.isMethodDescriptor(descriptor))
                    ? Optional.empty()
                    : Optional.of(new ExtrasTargetRef(owner, Optional.of(name), descriptor));
        }
        int colon = rest.indexOf(':');
        if (colon > 0) {
            String name = rest.substring(0, colon);
            String descriptor = rest.substring(colon + 1);
            if (descriptor.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new ExtrasTargetRef(owner, Optional.of(name), descriptor));
        }
        return Optional.empty();
    }
}
