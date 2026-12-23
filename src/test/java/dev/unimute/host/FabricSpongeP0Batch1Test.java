package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * fabric/sponge P0 批次 1：把 {@code org/spongepowered} 那 13 条里**真实缺**的 6 个成员钉住。
 *
 * <h2>为什么这批只 6 条</h2>
 *
 * <p>345 的 `missing-shim-members.tsv` 对 `org/spongepowered` P0 报了 171 条，但它是**按类声明面**比对的，
 * 会把「继承来的」和「已经同描述符存在的」也算成缺——那正是「假缺口比真缺口更贵」。逐条对源码核过：
 * 13 条「REAL_GAP/MISSED/必需调用」里 7 条是假缺口（见报告），真缺的是这 6 个。断言用反射查
 * **声明的方法**（名字 + 参数个数 + 关键参数/返回类型），不碰包私有类型，正好也是模组链接时看的那张表。
 */
class FabricSpongeP0Batch1Test {

    /** (类名, 方法名, 参数个数, 第一个参数类型名或 null, 返回类型名)。 */
    private record Expect(String className, String method, int arity, String firstParamType, String returnType) {
    }

    private static final List<Expect> REQUIRED = List.of(
            new Expect("org.spongepowered.asm.mixin.transformer.ClassInfo",
                    "getClassName", 0, null, "java.lang.String"),
            new Expect("org.spongepowered.asm.mixin.injection.struct.InjectionPointData",
                    "get", 1, "java.lang.String",
                    "org.spongepowered.asm.mixin.injection.selectors.ITargetSelector"),
            new Expect("org.spongepowered.asm.mixin.injection.struct.Target",
                    "insertBefore", 2, "org.objectweb.asm.tree.AbstractInsnNode", "void"),
            new Expect("org.spongepowered.asm.mixin.injection.struct.Target",
                    "replaceNode", 2, "org.objectweb.asm.tree.AbstractInsnNode", "void"),
            new Expect("org.spongepowered.asm.mixin.injection.struct.Target",
                    "addLocalVariable", 5, "int", "void"),
            new Expect("org.spongepowered.asm.mixin.injection.InjectionPoint",
                    "parse", 10, null, "org.spongepowered.asm.mixin.injection.InjectionPoint"));

    @Test
    void upstreamP0MembersAreDeclaredWithUpstreamDescriptors() throws Exception {
        List<String> missing = new ArrayList<>();
        for (Expect e : REQUIRED) {
            if (!declares(e)) {
                missing.add(e.className() + "#" + e.method() + " (arity=" + e.arity()
                        + ", first=" + e.firstParamType() + ", ret=" + e.returnType() + ")");
            }
        }
        assertTrue(missing.isEmpty(),
                () -> "上游（mixin-0.8.5）声明、我们没声明这些成员——按名字/描述符调它们的模组会 NoSuchMethodError："
                        + missing);
    }

    private static boolean declares(Expect e) throws Exception {
        Class<?> type = Class.forName(e.className());
        for (Method m : type.getDeclaredMethods()) {
            if (!m.getName().equals(e.method()) || m.getParameterCount() != e.arity()) {
                continue;
            }
            if (e.firstParamType() != null
                    && !m.getParameterTypes()[0].getName().equals(e.firstParamType())) {
                continue;
            }
            if (!m.getReturnType().getName().equals(e.returnType())) {
                continue;
            }
            return true;
        }
        return false;
    }
}
