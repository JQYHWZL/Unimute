package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 内置注入源在一次装配里只许登记一次：站点行数不得超过该类**自己声明的** {@code @Inject} 条数。
 *
 * <p>此前 {@link InjectionWiring#apply} 先把内置源放进 {@code mixins}，{@code applyForBatch} 又先加一遍再
 * {@code addAll(mixins)}：同一份内置源进引擎两次，于是同一处钩子被写两次调用、台账翻倍、priority 被顶掉。
 *
 * <p><b>为什么不能按「行文本去重」判：</b>一个钩子类常有两个 {@code @Inject}（HEAD 与 RETURN 各一条），
 * 它们对同一个目标类各产出一行，两行在 {@code builtin-site} 的字段面上逐字相同——那是两条真实站点，
 * 不是重复登记。所以判据取「行数 ≤ 该类声明的 {@code @Inject} 条数」：重复登记时行数是声明数的两倍。
 */
class BuiltinSourceRegistrationOnceTest {

    @Test
    void noBuiltinSourceIsRegisteredMoreThanOnce() throws Exception {
        InjectionWiring.Applied applied = InjectionWiring.applyForBatch(List.of(), Map.of(), List.of());

        List<String> sites = applied.builtinSites().stream()
                .filter(line -> line.startsWith("builtin-site "))
                .toList();
        assertTrue(!sites.isEmpty(), "没有宿主类时内置源也要逐条印出来: " + applied.builtinSites());

        Map<String, Long> linesByMixin = sites.stream()
                .map(line -> line.replaceAll(".*\\bmixin=(\\S+).*", "$1"))
                .collect(Collectors.groupingBy(mixin -> mixin, Collectors.counting()));
        Map<String, Integer> declared = new HashMap<>();
        for (String mixin : linesByMixin.keySet()) {
            int count = injectDeclarations(mixin);
            declared.put(mixin, count);
            assertTrue(linesByMixin.get(mixin) <= count,
                    "内置源 " + mixin + " 声明了 " + count + " 条 @Inject，却印出 " + linesByMixin.get(mixin)
                            + " 行站点——重复登记会把行数翻倍: " + applied.builtinSites());
        }

        String header = applied.builtinSites().stream()
                .filter(line -> line.startsWith("builtin-sites "))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺 builtin-sites 节头: " + applied.builtinSites()));
        int sourcesInHeader = Integer.parseInt(header.replaceAll(".*\\bsources=(\\d+).*", "$1"));
        TreeSet<String> mixinsInSites = new TreeSet<>(linesByMixin.keySet());
        assertEquals(mixinsInSites.size(), sourcesInHeader,
                "节头的 sources= 必须等于站点行里出现的不同来源数: " + header);
    }

    /** 该类自己声明了几个 {@code @Inject}：从 classpath 上的字节数，不靠反射（注解面还没补全）。 */
    private static int injectDeclarations(String className) throws Exception {
        String resource = "/" + className.replace('.', '/') + ".class";
        try (InputStream bytes = BuiltinSourceRegistrationOnceTest.class.getResourceAsStream(resource)) {
            assertTrue(bytes != null, "classpath 上找不到内置源 " + resource + "：这条用例的前提是内置源可读");
            int[] count = {0};
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions) {
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public org.objectweb.asm.AnnotationVisitor visitAnnotation(
                                String annotationDescriptor, boolean visible) {
                            if ("Lorg/spongepowered/asm/mixin/injection/Inject;".equals(annotationDescriptor)) {
                                count[0]++;
                            }
                            return null;
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return count[0];
        }
    }
}
