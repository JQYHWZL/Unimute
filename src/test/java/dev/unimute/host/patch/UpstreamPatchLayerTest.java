package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 「按需应用」的三条读数：没需求 ⇒ 字节不动；有需求 ⇒ 改到点子上并留证据；两条需求相反 ⇒ 带码拒绝。
 *
 * <p>字节取自真实宿主 jar（{@code libs/minecraft-1.20.1-intermediary.jar}），需求取自**真的 jar**：
 * 用例现场用 ASM 造出「继承了 Ingredient 的类」「调用了 MappedRegistry.getKnownRegistries 的类」，
 * 写成临时 jar 再交给 {@link UpstreamPatchDemand}。这样验的是产品走的那条路——
 * 而不是「我 mock 一个需求集合」。
 */
final class UpstreamPatchLayerTest {

    private static final String INGREDIENT = "net/minecraft/class_1856";
    private static final String REGISTRY = "net/minecraft/class_2370";
    private static final Path HOST = Path.of("libs", "minecraft-1.20.1-intermediary.jar");

    @Test
    void noModsMeansNotOneByteChanges() throws Exception {
        byte[] ingredient = hostClass(INGREDIENT);
        byte[] registry = hostClass(REGISTRY);
        UpstreamPatchLayer.reset();
        UpstreamPatchLayer.install(UpstreamPatchDemand.plan(List.of()));

        assertSame(ingredient, UpstreamPatchLayer.apply(INGREDIENT, ingredient),
                "零需求时上游补丁层必须原样返回同一个数组：换了内容就说明「预先把整批补丁打上」又回来了");
        assertSame(registry, UpstreamPatchLayer.apply(REGISTRY, registry),
                "零需求时往 MappedRegistry 上补成员同样不许发生");
    }

    @Test
    void modThatInheritsIngredientGetsFinalRemovedAndProtectedConstructor() throws Exception {
        Path mod = modJar("mod-extends.jar", Map.of(
                "weird/shim/RecipeShim.class", inheritsIngredient("weird/shim/RecipeShim")));
        byte[] vanilla = hostClass(INGREDIENT);
        UpstreamPatchLayer.reset();
        UpstreamPatchLayer.install(UpstreamPatchDemand.plan(List.of(mod)));

        byte[] patched = UpstreamPatchLayer.apply(INGREDIENT, vanilla);

        assertNotSame(vanilla, patched, "有模组要继承 Ingredient 时必须改字节");
        ClassNode after = node(patched);
        assertEquals(0, after.access & Opcodes.ACC_FINAL, "Ingredient 必须不再是 final");
        assertEquals(Opcodes.ACC_PROTECTED, constructor(after).access & (Opcodes.ACC_PUBLIC
                | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE), "构造器必须放宽到 protected（子类要写 super(...)）");
        assertTrue(UpstreamPatchDemand.plan(List.of(mod)).demands("UPA-1af479b9"),
                "需求必须落在目录里那条 id 上：id 对不上时日志里的 applied 行就指向一条不存在的补丁");
    }

    @Test
    void modThatCallsGetKnownRegistriesGetsTheStaticMembers() throws Exception {
        Path mod = modJar("mod-registry.jar", Map.of(
                "weird/shim/RegistryProbe.class", callsGetKnownRegistries("weird/shim/RegistryProbe")));
        byte[] vanilla = hostClass(REGISTRY);
        UpstreamPatchLayer.reset();
        UpstreamPatchLayer.install(UpstreamPatchDemand.plan(List.of(mod)));

        byte[] patched = UpstreamPatchLayer.apply(REGISTRY, vanilla);

        assertNotSame(vanilla, patched);
        ClassNode after = node(patched);
        assertTrue(after.methods.stream().anyMatch(method -> method.name.equals("getKnownRegistries")),
                "getKnownRegistries 必须真的长在原版注册表类上：模组的 invokestatic 就打在它身上");
        assertTrue(after.methods.stream().anyMatch(method -> method.name.equals("markKnown")),
                "markKnown 一起补：只补 getter 会返回一份永远空的名单，那是假实现");
        assertEquals(2L, after.methods.stream()
                .filter(method -> method.name.equals("<init>"))
                .filter(method -> callsMarkKnown(method)).count(),
                "两个构造器都要在 return 前登记自己：注册表一造出来就该在名单里");
    }

    @Test
    void oppositeFinalRequirementsAreRefusedWithCode() throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("weird/shim/RecipeShim.class", inheritsIngredient("weird/shim/RecipeShim"));
        entries.put("META-INF/accesstransformer.cfg",
                "public+f net.minecraft.world.item.crafting.Ingredient\n".getBytes(StandardCharsets.UTF_8));
        Path mod = modJar("mod-conflict.jar", entries);
        UpstreamPatchDemand.Plan plan = UpstreamPatchDemand.plan(List.of(mod));
        UpstreamPatchLayer.reset();

        UpstreamPatchLayer.Refused refused = assertThrows(UpstreamPatchLayer.Refused.class,
                () -> UpstreamPatchLayer.install(plan), "同一目标两个相反的 final 终态必须拒绝，不许挑一个继续跑");
        assertEquals("ACCESS_TRANSFORMER_FINAL_CONFLICT", refused.code(),
                "冲突类按既有码归因；新造一个码会让它落进「其它」那一桶");
        assertTrue(refused.getMessage().contains(mod.getFileName().toString()),
                "拒绝必须点名两侧：哪条补丁、哪件制品（这里点的是制品文件名）");
        assertTrue(refused.getMessage().contains("UPA-1af479b9"), "拒绝必须点名冲突的那条补丁");
    }

    @Test
    void everyImplementedEntryExistsInTheCatalog() throws IOException {
        String catalog = Files.readString(Path.of("rules", "upstream-patches.tsv"));
        for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
            assertTrue(catalog.contains("\n" + entry.id() + "\t"),
                    "补丁 " + entry.id() + " 在 rules/upstream-patches.tsv 里查不到："
                            + "代码里写着「上游有这条补丁」而上游没有，是这一层最贵的坏法");
            for (String supporting : entry.supportingIds()) {
                assertTrue(catalog.contains("\n" + supporting + "\t"),
                        "配套条目 " + supporting + " 在目录里查不到");
            }
        }
    }

    private static boolean callsMarkKnown(MethodNode method) {
        for (var instruction : method.instructions.toArray()) {
            if (instruction instanceof MethodInsnNode call && call.name.equals("markKnown")) {
                return true;
            }
        }
        return false;
    }

    private static MethodNode constructor(ClassNode node) {
        return node.methods.stream().filter(method -> method.name.equals("<init>")).findFirst()
                .orElseThrow(() -> new AssertionError("目标类没有构造器"));
    }

    private static ClassNode node(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] hostClass(String internalName) throws IOException {
        try (ZipFile zip = new ZipFile(HOST.toFile())) {
            ZipEntry entry = zip.getEntry(internalName + ".class");
            try (var input = zip.getInputStream(entry)) {
                return input.readAllBytes();
            }
        }
    }

    private static Path modJar(String name, Map<String, byte[]> entries) throws IOException {
        Path path = Files.createTempFile(name.replace(".jar", ""), ".jar");
        try (OutputStream out = Files.newOutputStream(path); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return path;
    }

    /** 一个继承 {@code Ingredient} 的类：{@code super_class} 与构造器里的 {@code invokespecial} 就是两条需求证据。 */
    private static byte[] inheritsIngredient(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, INGREDIENT,
                new String[] {"java/util/function/Predicate"});
        var constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/util/stream/Stream;)V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitVarInsn(Opcodes.ALOAD, 1);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, INGREDIENT, "<init>",
                "(Ljava/util/stream/Stream;)V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(2, 2);
        constructor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一个 {@code invokestatic MappedRegistry.getKnownRegistries()} 的类：常量池里那条 Methodref 就是需求证据。 */
    private static byte[] callsGetKnownRegistries(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        var probe = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "probe", "()I", null, null);
        probe.visitCode();
        probe.visitMethodInsn(Opcodes.INVOKESTATIC, REGISTRY, "getKnownRegistries", "()Ljava/util/Set;", true);
        probe.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Set", "size", "()I", true);
        probe.visitInsn(Opcodes.IRETURN);
        probe.visitMaxs(1, 0);
        probe.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    void nestedJarDemandIsVisible() throws Exception {
        Path inner = modJar("inner.jar", Map.of(
                "nested/shim/RecipeShim.class", inheritsIngredient("nested/shim/RecipeShim")));
        Path outer = modJar("outer.jar", Map.of(
                "META-INF/jars/inner.jar", Files.readAllBytes(inner)));
        UpstreamPatchDemand.Plan plan = UpstreamPatchDemand.plan(List.of(outer));
        assertTrue(plan.sites().stream().anyMatch(site -> site.because().contains("META-INF/jars/inner.jar")),
                "嵌在 JiJ 里的那件模组的需求必须看得见：只扫顶层时它整个消失，而症状与「没人需要」一样");
        assertFalse(plan.demands("UP-25d24531"), "没有人引用注册表静态成员时那条补丁不许被算成需求");
    }
}
