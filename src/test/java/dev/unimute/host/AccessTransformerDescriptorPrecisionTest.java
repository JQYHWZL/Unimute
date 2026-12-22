package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.inject.widen.WideningRule;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * AT 原文写了描述符，装配后就必须**还在**——否则同名重载会被一起改（P16 的 {@code ItemOverrides <init>}）。
 *
 * <p>类名与构造器签名照真机来（{@code ItemOverrides} → {@code class_806}，两个构造器是 {@code ()V} 与
 * {@code (class_7775, class_793, List)V}），成员名 {@code m_12345_} 是夹具里的合成名——这一条用例验的是
 * 「描述符会不会在翻译那一跳活下来」，不是某一版真实成员名。
 *
 * <p>真机证据：{@code protected net.minecraft.client.renderer.block.model.ItemOverrides <init>()V}
 * 这条规则本来只点名无参构造器，而 {@code AccessTransformers.ruleOf} 过去把描述符整段丢掉
 * （{@code new Rule(name, "", …)}），于是类里两个构造器被一起收窄，日志只留下
 * {@code access-transformers narrowing-imprecise}。数据是对的，翻译那一步把它扔了。
 *
 * <p>两条判据各挡一个方向：
 *
 * <ol>
 *   <li>描述符过得了翻译那一跳，而且类型名被投到 intermediary（否则运行期比对必然不等，精确化等于没做）；</li>
 *   <li>落到字节上只有一个成员变（只钉「描述符被保存了」不够——保存了却不参与匹配，症状一模一样）。</li>
 * </ol>
 */
class AccessTransformerDescriptorPrecisionTest {

    private static final String MOJMAP_CLASS = "net/minecraft/client/renderer/block/model/ItemOverrides";
    private static final String INTERMEDIARY_CLASS = "net/minecraft/class_806";
    private static final String MOJMAP_ARG = "net/minecraft/client/renderer/block/model/BlockModel";

    /** 真机那一版 {@code ItemOverrides} 的第二个构造器：{@code (ModelBaker, BlockModel, List)}。 */
    private static final String INTERMEDIARY_BAKER = "net/minecraft/class_7775";
    private static final String INTERMEDIARY_ARG = "net/minecraft/class_793";

    @BeforeEach
    @AfterEach
    void clear() {
        HostBridge.reset();
        ModByteProjection.resetForTest();
    }

    @Test
    void descriptorSurvivesTranslationAndItsTypesAreProjected(@TempDir Path directory) throws IOException {
        installSrgToIntermediary(directory);
        Path cfg = writeCfg(directory, String.join("\n",
                "protected " + MOJMAP_CLASS + " <init>()V",
                "public " + MOJMAP_CLASS + " m_12345_(L" + MOJMAP_ARG + ";)V"));

        AccessTransformers at = AccessTransformers.parse(List.of(), cfg);
        List<WideningRule> rules = at.plan().rules();

        assertEquals(2, rules.size(), "两条规则都该落到表里：" + rules);
        assertEquals("()V", rules.get(0).descriptor(),
                "构造器的描述符必须原样活下来；丢了它就意味着两个构造器会被一起改：" + rules.get(0).raw());
        assertEquals("(L" + INTERMEDIARY_ARG + ";)V", rules.get(1).descriptor(),
                "描述符里的类型必须投到 intermediary——留 mojmap 拼写的话，与字节比对永远不等，"
                        + "精确化就只是写了个空：" + rules.get(1).raw());
    }

    @Test
    void typesTheTableDoesNotCoverKeepTheirNameInsteadOfKillingTheDescriptor(@TempDir Path directory)
            throws IOException {
        installSrgToIntermediary(directory);
        // java/lang/String 不在「需要重命名的原版类」表里——它本来就叫这个名。一见它就把整条描述符丢掉，
        // 会让带 JDK 类型的规则全部退化成按名字匹配（实测 251 条里有 42 条带这类类型）。
        Path cfg = writeCfg(directory, "public " + MOJMAP_CLASS + " m_12345_(Ljava/lang/String;L" + MOJMAP_ARG + ";)V");

        AccessTransformers at = AccessTransformers.parse(List.of(), cfg);
        List<WideningRule> rules = at.plan().rules();

        assertEquals(1, rules.size(), "这条规则必须还在：" + rules);
        assertEquals("(Ljava/lang/String;L" + INTERMEDIARY_ARG + ";)V", rules.get(0).descriptor(),
                "表里没有的类型沿用原名，能投影的类型照投影——整条不该被丢：" + rules.get(0).raw());
    }

    @Test
    void onlyTheConstructorTheRuleNamesIsNarrowed(@TempDir Path directory) throws IOException {
        installSrgToIntermediary(directory);
        Path cfg = writeCfg(directory, "protected " + MOJMAP_CLASS + " <init>()V");

        AccessTransformers at = AccessTransformers.parse(List.of(), cfg);
        byte[] transformed = at.apply(INTERMEDIARY_CLASS, classWithTwoConstructors());

        Map<String, Integer> access = accessOf(transformed);
        assertEquals(Opcodes.ACC_PROTECTED, visibility(access.get("<init>()V")),
                "规则点名的那一个构造器必须被改成 protected：" + access);
        assertEquals(Opcodes.ACC_PUBLIC, visibility(access.get("<init>(L" + INTERMEDIARY_BAKER + ";L"
                        + INTERMEDIARY_ARG + ";Ljava/util/List;)V")),
                "另一个构造器**一个位都不许动**——它就是 P16 里被一起收窄的那条：" + access);
    }

    // ---------------------------------------------------------------- fixtures

    /** 一张 SRG 类名形态的 srg→intermediary 表：类投影与成员名两跳都由它作答（与真实表同形状）。 */
    private static void installSrgToIntermediary(Path directory) throws IOException {
        Path tiny = directory.resolve("map.tiny");
        Files.writeString(tiny, "tiny\t2\t0\tsrg\tintermediary\n"
                + "c\t" + MOJMAP_CLASS + "\t" + INTERMEDIARY_CLASS + "\n"
                + "\tm\t(L" + MOJMAP_ARG + ";)V\tm_12345_\tmethod_1\n"
                + "c\t" + MOJMAP_ARG + "\t" + INTERMEDIARY_ARG + "\n");
        HostNameMappings table = HostNameMappings.fromTinyV2AllPairs(tiny)
                .pair("srg", "intermediary")
                .orElseThrow();
        ModByteProjection.installTablesForTest(List.of(table), null);
    }

    private static Path writeCfg(Path directory, String body) throws IOException {
        Path cfg = directory.resolve("accesstransformer.cfg");
        Files.writeString(cfg, body + "\n");
        return cfg;
    }

    private static int visibility(Integer access) {
        return access == null ? -1 : access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE);
    }

    private static Map<String, Integer> accessOf(byte[] bytes) {
        Map<String, Integer> access = new java.util.TreeMap<>();
        new ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature,
                    String[] exceptions) {
                access.put(name + descriptor, flags);
                return null;
            }
        }, 0);
        return access;
    }

    private static byte[] classWithTwoConstructors() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, INTERMEDIARY_CLASS, null,
                "java/lang/Object", null);
        method(writer, "<init>", "()V");
        method(writer, "<init>", "(L" + INTERMEDIARY_BAKER + ";L" + INTERMEDIARY_ARG + ";Ljava/util/List;)V");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void method(ClassWriter writer, String name, String descriptor) {
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
    }
}
