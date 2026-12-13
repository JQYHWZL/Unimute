package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 这一批**由本线程新增**的垫片的控制表：成员名与描述符逐个对齐上游字节。
 *
 * <p>范围只到 {@code TriConsumer}（log4j）。原先还有一半断言 {@code CommandRegistrationCallback} 的
 * {@code EVENT} 字段与 {@code register} 三参描述符——那一半已经**退役**：它验的对象
 * {@code net/fabricmc/fabric/api/event/Event} 及其 34 个使用者的整族垫片已撤出本加载器（Fabric API 由
 * {@code fabric-api} 模组提供，同名两份定义即缺陷），该类现在既不编译进我们的产物、也没有可断言的字节。
 * 撤出的整族由 {@link RetiredFabricApiEventShimsTest} 反向钉住（产物里不许再有它们）。
 *
 * <p>为什么必须读字节：模组对垫片的引用是 {@code 名字+描述符} 的精确匹配，编译通过说明不了链接得上。
 * 期望值取自 {@code log4j-api-2.19.0} 的 {@code javap -p -s}。
 */
class ShimFabricSurfaceBatch2Test {

    @Test
    void triConsumerMatchesTheErasedDescriptorModsActuallyReference() throws IOException {
        ClassNode node = read("org/apache/logging/log4j/util/TriConsumer");
        assertTrue((node.access & Opcodes.ACC_INTERFACE) != 0, "TriConsumer 必须是接口：模组用 lambda 实现它");
        assertEquals(expect("accept", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
                declaredMethods(node),
                "模组引用的是擦除后的三个 Object 描述符；泛型写错不会体现在这里，但擦除形态必须逐字相同");
    }

    /** 期望表：偶数位是名字，奇数位是描述符。用集合而不是名字→描述符的映射——重载必须各自占一行。 */
    private static TreeSet<String> expect(String... nameAndDescriptor) {
        assertEquals(0, nameAndDescriptor.length % 2, "期望表必须成对给出");
        TreeSet<String> expected = new TreeSet<>();
        for (int index = 0; index < nameAndDescriptor.length; index += 2) {
            expected.add(nameAndDescriptor[index] + "\u0000" + nameAndDescriptor[index + 1]);
        }
        return expected;
    }

    /** 只收 public 方法：模组只能引用 public 成员，私有助手不是公开面。 */
    private static TreeSet<String> declaredMethods(ClassNode node) {
        TreeSet<String> methods = new TreeSet<>();
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_PUBLIC) == 0) {
                continue;
            }
            if ("<clinit>".equals(method.name) || "<init>".equals(method.name)) {
                continue;
            }
            methods.add(method.name + "\u0000" + method.desc);
        }
        return methods;
    }

    private static ClassNode read(String internalName) throws IOException {
        String resource = "/" + internalName + ".class";
        try (InputStream stream = ShimFabricSurfaceBatch2Test.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "读不到编译产物: " + resource);
            ClassNode node = new ClassNode();
            new ClassReader(stream.readAllBytes()).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }
}
