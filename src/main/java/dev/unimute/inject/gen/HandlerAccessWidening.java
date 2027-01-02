package dev.unimute.inject.gen;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 把 Mixin 类里被宿主改写字节直接调用的**静态处理器**放宽为 public，交付给运行期。
 *
 * <p>上游 Mixin 在运行时把处理器方法合入目标类（因此 {@code private static} 处理器完全合法）；
 * 我们的注入引擎把这处调用写成 {@code INVOKESTATIC <Mixin类>.<handler>}，宿主与目标类不是同一个
 * 运行时包，也访问不了 Mixin 类的 private 成员——原字节不加工就会在运行期第一次执行到该指令时抛
 * {@code IllegalAccessError}。真机 c2me 的 {@code MixinNbtCompound#modifyMap(Map)} 就是
 * {@code private static}：配对的 {@code @Redirect Maps.newHashMap()} 返回 null 之后，
 * {@code CompoundTag.<init>()V} 调 {@code modifyMap} 被 JVM 拒，进而 {@code field_11515} 恒 null、
 * 引导期 {@code CompoundTag.put} NPE。
 *
 * <p>这里只改动交付给模组加载器的那一份 Mixin 类字节（且只放出带 Mixin 注入注解的静态方法），
 * 不改计划期/绑定期读的原字节，也不碰方法的名字、描述符、注解与指令体——不改变任何业务语义，
 * 只让宿主侧合法的调用指令能过 JVM 的访问控制。
 */
public final class HandlerAccessWidening {

    private static final String INJECTION_ANNOTATION_PREFIX = "Lorg/spongepowered/asm/mixin/injection/";

    private HandlerAccessWidening() {
    }

    /**
     * 对每一只 Mixin 类，在已有的改写产物（如静态 @Accessor/@Invoker 转发体）或原字节上，
     * 放宽其静态注入处理器的可见性。
     *
     * @param mixinBytes Mixin 类原字节（内部名 → 字节）
     * @param existing   本轮已经产出的 Mixin 类改写字节（内部名 → 字节）
     * @return 需要交付的放宽后字节（内部名 → 字节）；原样无需改动的类不在结果里
     */
    public static Map<String, byte[]> apply(
            Map<String, byte[]> mixinBytes, Map<String, byte[]> existing) {
        Map<String, byte[]> out = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : mixinBytes.entrySet()) {
            // mixinMap 的键是点分类名，而交付产物的键（InjectionEngine.hostKey）是斜杠内部名：
            // 两边不归一，放宽过的字节就落不到运行期那一只加载器手里。
            String internal = keyOf(entry.getKey());
            byte[] base = existing.getOrDefault(internal, entry.getValue());
            byte[] widened = widen(base);
            if (widened != null) {
                out.put(internal, widened);
            }
        }
        return out;
    }

    /** 与 {@code InjectionEngine.hostKey} 同一口径：去掉 {@code .class}、点换斜杠。 */
    private static String keyOf(String className) {
        String key = className.endsWith(".class") ? className.substring(0, className.length() - 6) : className;
        return key.replace('.', '/');
    }

    /** 返回放宽后的字节；没有任何静态处理器需要放宽时返回 null。 */
    private static byte[] widen(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) == 0
                    || (method.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE
                            | Opcodes.ACC_PROTECTED)) == Opcodes.ACC_PUBLIC
                    || !isInjectionHandler(method)) {
                continue;
            }
            method.access = (method.access | Opcodes.ACC_PUBLIC)
                    & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED);
            changed = true;
        }
        if (!changed) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean isInjectionHandler(MethodNode method) {
        return hasAnnotation(method.visibleAnnotations) || hasAnnotation(method.invisibleAnnotations);
    }

    private static boolean hasAnnotation(List<AnnotationNode> annotations) {
        return annotations != null && annotations.stream()
                .anyMatch(annotation -> annotation.desc.startsWith(INJECTION_ANNOTATION_PREFIX));
    }
}
