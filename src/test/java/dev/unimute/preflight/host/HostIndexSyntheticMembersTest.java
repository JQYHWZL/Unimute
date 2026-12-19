package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 索引产物必须保住**由编译器生成的成员**：枚举的 {@code values()} / {@code valueOf(String)} 与 {@code $VALUES}、
 * 桥接方法、{@code $SwitchMap} 持有类里的方法。
 *
 * <p>为什么这一格值得单独钉：判据本身写在 {@link HostIndexJarBuilder} 里是「全收、不过滤」，而**过滤**这个动作
 * 最容易以「产物更干净」的名义被加回来。一旦滤掉，索引看上去完全正常——只有两类东西坏掉：
 *
 * <ul>
 *   <li>按枚举 {@code values()} 写的模组代码编译/链接不过（真机：{@code NoSuchMethodError: class_2350[] …values()}）；</li>
 *   <li>按泛型父类型的签名调用的桥接方法解析不到（{@code AbstractList} 那一类）。</li>
 * </ul>
 *
 * <p>判据按 Captain 口径取「拿产物字节自己数」，不靠我们内部的 {@code SourceClass} 记录：
 * 读者手里那份 jar 里有没有，才是这句话的真假。
 */
class HostIndexSyntheticMembersTest {

    private static final String ENUM = "net/minecraft/SyntheticDirection";
    private static final String ENUM_OWNER = "net/minecraft/SyntheticDirection";
    private static final String SWITCH_MAP = "net/minecraft/SyntheticHolder$1";

    @Test
    void enumSynthesisedMembersSurviveTheProjection(@TempDir Path directory) throws IOException {
        Path clientJar = clientJar(directory, ENUM);

        HostIndexJarBuilder.Projection projection = HostIndexJarBuilder.project(
                clientJar,
                directory.resolve("index.jar"),
                HostNameMappings.fromTinyV2("intermediary", naming(directory)));

        Map<String, Integer> access = members(projection.jar(), ENUM_OWNER + ".class");
        assertTrue(access.containsKey("values()[L" + ENUM + ";"), "枚举的 values() 必须留在索引里（编译器生成的，模组代码直接调）：" + access.keySet());
        assertTrue(
                access.keySet().stream().anyMatch(key -> key.startsWith("valueOf(Ljava/lang/String;)")),
                "枚举的 valueOf(String) 同样必须留着：" + access.keySet());
        assertTrue(access.containsKey("$values()[L" + ENUM + ";"),
                "私有的合成 $values() 也要留：缺它说明我们开始按 access 位筛成员了：" + access.keySet());
        assertTrue(fields(projection.jar(), ENUM_OWNER + ".class").contains("$VALUES"),
                "枚举常量数组 $VALUES 是合成字段，删掉会让 values() 的实现无处可依");
    }

    @Test
    void bridgeMethodsSurviveTheProjection(@TempDir Path directory) throws IOException {
        Path clientJar = clientJar(directory, ENUM);

        HostIndexJarBuilder.Projection projection = HostIndexJarBuilder.project(
                clientJar,
                directory.resolve("index.jar"),
                HostNameMappings.fromTinyV2("intermediary", naming(directory)));

        Map<String, Integer> access = members(projection.jar(), "net/minecraft/SyntheticBridge.class");
        assertEquals(
                Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC,
                access.get("compareTo(Ljava/lang/Object;)I") & (Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC),
                "桥接方法的 ACC_BRIDGE|ACC_SYNTHETIC 位必须原样带出来（它是泛型父类型的调用入口）：" + access);
    }

    @Test
    void aSwitchMapHolderClassIsIndexedToo(@TempDir Path directory) throws IOException {
        Path clientJar = clientJar(directory, ENUM);

        HostIndexJarBuilder.Projection projection = HostIndexJarBuilder.project(
                clientJar,
                directory.resolve("index.jar"),
                HostNameMappings.fromTinyV2("intermediary", naming(directory)));

        assertTrue(
                fields(projection.jar(), SWITCH_MAP + ".class").stream()
                        .anyMatch(name -> name.startsWith("$SwitchMap")),
                "javac 为 switch 枚举生成的持有类也是类条目，索引不许把它当「非宿主类」丢掉——"
                        + "它被丢掉时，编译视图里那个 switch 的字节引用就指向一个不存在的类");
    }

    @Test
    void provenanceStatesThatSyntheticMembersWereKept(@TempDir Path directory) throws IOException {
        Path clientJar = clientJar(directory, ENUM);

        HostIndexJarBuilder.Projection projection = HostIndexJarBuilder.project(
                clientJar,
                directory.resolve("index.jar"),
                HostNameMappings.fromTinyV2("intermediary", naming(directory)));

        Map<String, String> provenance = HostIndexJarBuilder.verifyProvenance(projection.jar());
        String recorded = provenance.get("index.synthetic.members");
        assertTrue(recorded != null && Integer.parseInt(recorded) > 0,
                "「本视图含合成成员」必须是产物自己写下的事实，而不是读者相信我们没滤：" + provenance.keySet());
        assertEquals(
                Integer.toString(HostIndexJarBuilder.syntheticMembersInJar(projection.jar())),
                recorded,
                "自称的数必须等于从落盘文件数出来的数");
    }

    // ---------------------------------------------------------------- 夹具

    /** 一只装着枚举 + 桥接方法类 + switch 持有类的客户端 jar（形态与 javac 的产物一致）。 */
    private static Path clientJar(Path directory, String enumName) throws IOException {
        Path jar = directory.resolve("client.jar");
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            entry(zip, enumName + ".class", enumBytes(enumName));
            entry(zip, "net/minecraft/SyntheticBridge.class", bridgeBytes());
            entry(zip, SWITCH_MAP + ".class", switchMapBytes());
        }
        return jar;
    }

    /** 一个枚举：常量、{@code $VALUES}、{@code values()}、{@code valueOf(String)}、私有的 {@code $values()}、{@code <clinit>}。 */
    private static byte[] enumBytes(String name) {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_ENUM,
                name, null, "java/lang/Enum", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM,
                "NORTH", "L" + name + ";", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_ENUM,
                "SOUTH", "L" + name + ";", null, null).visitEnd();
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC,
                "$VALUES", "[L" + name + ";", null, null).visitEnd();
        method(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "values", "()[L" + name + ";", false);
        method(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "valueOf", "(Ljava/lang/String;)L" + name + ";", false);
        method(writer, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "$values",
                "()[L" + name + ";", false);
        method(writer, Opcodes.ACC_STATIC, "<clinit>", "()V", true);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一个带桥接方法的类：泛型实现 + 编译器生成的 {@code compareTo(Object)} 桥接。 */
    private static byte[] bridgeBytes() {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "net/minecraft/SyntheticBridge", null, "java/lang/Object", null);
        method(writer, Opcodes.ACC_PUBLIC, "compareTo", "(Lnet/minecraft/SyntheticDirection;)I", false);
        method(writer, Opcodes.ACC_PUBLIC | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC,
                "compareTo", "(Ljava/lang/Object;)I", false);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** javac 为 {@code switch(枚举)} 生成的持有类。 */
    private static byte[] switchMapBytes() {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC,
                SWITCH_MAP, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC,
                "$SwitchMap$net$minecraft$SyntheticDirection", "[I", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static Path naming(Path directory) throws IOException {
        Path table = directory.resolve("naming.tiny");
        Files.writeString(table, String.join("\n",
                "tiny\t2\t0\tofficial\tintermediary",
                "c\tSyntheticDirection\t" + ENUM,
                "c\tSyntheticBridge\tnet/minecraft/SyntheticBridge",
                ""), StandardCharsets.UTF_8);
        return table;
    }

    private static void method(
            org.objectweb.asm.ClassWriter writer, int access, String name, String descriptor, boolean withCode) {
        MethodVisitor visitor = writer.visitMethod(access, name, descriptor, null, null);
        if (withCode) {
            visitor.visitCode();
            visitor.visitInsn(Opcodes.RETURN);
            visitor.visitMaxs(0, 0);
        }
        visitor.visitEnd();
    }

    /** 产物里某个类的方法表：{@code name(descriptor)} → access。 */
    private static Map<String, Integer> members(Path jar, String entry) throws IOException {
        Map<String, Integer> access = new java.util.TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry item = zip.getEntry(entry);
            assertTrue(item != null, "索引里没有 " + entry + "（产物条目：" + zip.size() + " 个）");
            byte[] bytes;
            try (var stream = zip.getInputStream(item)) {
                bytes = stream.readAllBytes();
            }
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int flags, String name, String descriptor, String s, String[] e) {
                    access.put(name + descriptor, flags);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return access;
    }

    private static List<String> fields(Path jar, String entry) throws IOException {
        List<String> names = new java.util.ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            byte[] bytes;
            try (var stream = zip.getInputStream(zip.getEntry(entry))) {
                bytes = stream.readAllBytes();
            }
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int flags, String name, String descriptor, String s, Object v) {
                    names.add(name);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return names;
    }
}
