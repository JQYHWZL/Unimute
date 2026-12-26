import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 对编译视图 jar 做访问放宽（相当于 1.21.1 编译期的 access widener）：只改可访问性，不改字节语义。
 *
 * <p>用法：{@code WidenView <jar> <widen.tsv>}。TSV 行格式 {@code class|method|field <TAB> owner <TAB> name}。
 */
public final class WidenView {

    private WidenView() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("用法: WidenView <jar> <widen.tsv>");
            System.exit(2);
        }
        Path jar = Paths.get(args[0]);
        Path spec = Paths.get(args[1]);
        Map<String, List<String>> classWiden = new LinkedHashMap<>();
        Map<String, List<String>> methodWiden = new LinkedHashMap<>();
        Map<String, List<String>> fieldWiden = new LinkedHashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(spec, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                String[] parts = trimmed.split("\\t");
                if (parts.length < 3) {
                    throw new IllegalArgumentException("widen 行格式坏了: " + line);
                }
                String kind = parts[0].trim();
                String owner = parts[1].trim().replace('.', '/');
                String name = parts[2].trim();
                Map<String, List<String>> target = switch (kind) {
                    case "class" -> classWiden;
                    case "method" -> methodWiden;
                    case "field" -> fieldWiden;
                    default -> throw new IllegalArgumentException("未知 widen 类型: " + kind);
                };
                target.computeIfAbsent(owner, k -> new ArrayList<>()).add(name);
            }
        }
        Path temp = jar.resolveSibling(jar.getFileName() + ".widened");
        try (ZipFile zip = new ZipFile(jar.toFile());
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp))) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                ZipEntry copy = new ZipEntry(entry.getName());
                copy.setTime(entry.getTime());
                out.putNextEntry(copy);
                try (InputStream input = zip.getInputStream(entry)) {
                    if (entry.getName().endsWith(".class")) {
                        byte[] bytes = input.readAllBytes();
                        out.write(widen(bytes, classWiden, methodWiden, fieldWiden));
                    } else {
                        input.transferTo(out);
                    }
                }
                out.closeEntry();
            }
        }
        Files.move(temp, jar, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        System.out.println("WIDEN_VIEW_OK jar=" + jar);
    }

    private static byte[] widen(byte[] bytes, Map<String, List<String>> classWiden,
            Map<String, List<String>> methodWiden, Map<String, List<String>> fieldWiden) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                int updated = classWiden.containsKey(name) ? makePublic(access) : access;
                super.visit(version, updated, name, signature, superName, interfaces);
            }

            @Override
            public void visitInnerClass(String name, String outerName, String innerName, int access) {
                int updated = classWiden.containsKey(name) ? makePublic(access) : access;
                super.visitInnerClass(name, outerName, innerName, updated);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature,
                    Object value) {
                int updated = has(fieldWiden, className(reader), name) ? makePublic(access) : access;
                return super.visitField(updated, name, descriptor, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                int updated = has(methodWiden, className(reader), name) ? makePublic(access) : access;
                return super.visitMethod(updated, name, descriptor, signature, exceptions);
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    private static String className(ClassReader reader) {
        return reader.getClassName();
    }

    private static boolean has(Map<String, List<String>> table, String owner, String name) {
        List<String> names = table.get(owner);
        return names != null && (names.contains("*") || names.contains(name));
    }

    private static int makePublic(int access) {
        return (access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
    }
}
