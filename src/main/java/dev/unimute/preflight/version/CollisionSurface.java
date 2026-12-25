package dev.unimute.preflight.version;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 转换输出里必须留下来的「会被别人撞的声明」——冲突检测层与合并层的输入面。
 *
 * <h2>为什么它在转换层</h2>
 *
 * <p>用户 2026-12-23 定：检测冲突层、合并层、转换层都要记到上游去。对转换层而言，这条要求的落地就是
 * **不许在转换阶段把撞车信息压掉**：注册键、网络通道名、mixin 配置键、AT 规则，这四类东西是谁和谁撞车的
 * 唯一凭据；转换输出里没有它们，后两层就只能凭类名猜。
 *
 * <h2>它取什么（只取「能复核」的那部分）</h2>
 *
 * <ol>
 *   <li>{@link #KIND_MIXIN_CONFIG}：{@code *.mixins.json} 的条目名——配置键本身就是撞车单元；</li>
 *   <li>{@link #KIND_AT_RULE}：{@code META-INF/accesstransformer.cfg} 的每一条非注释行，原样保留；</li>
 *   <li>{@link #KIND_RESOURCE_KEY}：类常量池里的 {@code 命名空间:路径} 形态字符串字面量。
 *       注册键与网络通道名在字节码里就是这个形态；这里**不猜**它属于哪一类——猜错会把两条不同的
 *       声明合并成一条，那正是后两层最不希望发生的事。</li>
 * </ol>
 *
 * <p>输出按 {@code (kind, key, where)} 排序（确定性）：同输入同输出，与遍历顺序无关。
 * 拿不到的事实一律不编：不是 zip、条目坏掉就抛 {@link IOException}，由调用方带码记「制品读不动」。
 */
public final class CollisionSurface {

    /** 一条会被别人撞的声明。 */
    public record Declaration(String kind, String key, String where) implements Comparable<Declaration> {
        public Declaration {
            if (kind.isBlank() || key.isBlank()) {
                throw new IllegalArgumentException("声明的 kind / key 不得为空白");
            }
        }

        /** 报表用的一行；冲突层按 {@code kind=} 与 {@code key=} 取值。 */
        public String line() {
            return "collision-decl kind=" + kind + " key=" + key + " where=" + where;
        }

        @Override
        public int compareTo(Declaration other) {
            int byKind = kind.compareTo(other.kind);
            if (byKind != 0) {
                return byKind;
            }
            int byKey = key.compareTo(other.key);
            return byKey != 0 ? byKey : where.compareTo(other.where);
        }
    }

    /** mixin 配置键：条目名就是撞车单元。 */
    public static final String KIND_MIXIN_CONFIG = "MIXIN_CONFIG";
    /** AT 规则：一行一条，原样。 */
    public static final String KIND_AT_RULE = "AT_RULE";
    /** 命名空间:路径 形态的字符串字面量（注册键 / 网络通道名的共同形态）。 */
    public static final String KIND_RESOURCE_KEY = "RESOURCE_KEY";

    private static final String AT_ENTRY = "META-INF/accesstransformer.cfg";
    private static final int READ_FLAGS = ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES;

    private CollisionSurface() {}

    /** 一件制品里所有「会被别人撞的声明」，按 (kind, key, where) 排序。 */
    public static List<Declaration> of(Path jar) throws IOException {
        TreeSet<Declaration> found = new TreeSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (name.endsWith(".mixins.json")) {
                    found.add(new Declaration(KIND_MIXIN_CONFIG, name, name));
                    continue;
                }
                if (AT_ENTRY.equals(name)) {
                    collectAtRules(zip, entry, found);
                    continue;
                }
                if (name.endsWith(".class") && !"module-info.class".equals(simpleNameOf(name))) {
                    collectResourceKeys(zip, entry, found);
                }
            }
        }
        return List.copyOf(found);
    }

    private static void collectAtRules(ZipFile zip, ZipEntry entry, TreeSet<Declaration> found) throws IOException {
        String text = new String(bytesOf(zip, entry), StandardCharsets.UTF_8);
        int line = 0;
        for (String raw : text.split("\n", -1)) {
            line++;
            String rule = raw.strip();
            if (rule.isEmpty() || rule.startsWith("#")) {
                continue;
            }
            found.add(new Declaration(KIND_AT_RULE, rule, AT_ENTRY + ":" + line));
        }
    }

    private static void collectResourceKeys(ZipFile zip, ZipEntry entry, TreeSet<Declaration> found)
            throws IOException {
        String owner = entry.getName().substring(0, entry.getName().length() - ".class".length());
        new ClassReader(bytesOf(zip, entry)).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof String text && looksLikeResourceKey(text)) {
                            found.add(new Declaration(KIND_RESOURCE_KEY, text, owner));
                        }
                    }
                };
            }
        }, READ_FLAGS);
    }

    /**
     * {@code 命名空间:路径} 形态：限定词只有小写字母数字与 {@code _.-}，路径里还必须有 {@code /}。
     *
     * <p>收紧到「有斜杠」是刻意的：{@code example:key} 这种没有路径段的写法在真实制品里也会出现，
     * 但它与日志、翻译键混在一起分不开；宁可漏一条，也不要把无关字符串灌进冲突层的输入面。
     */
    static boolean looksLikeResourceKey(String text) {
        if (text.length() < 5 || text.length() > 128) {
            return false;
        }
        int colon = text.indexOf(':');
        if (colon <= 0 || colon == text.length() - 1) {
            return false;
        }
        String namespace = text.substring(0, colon);
        String path = text.substring(colon + 1);
        if (path.indexOf('/') < 0) {
            return false;
        }
        for (int index = 0; index < namespace.length(); index++) {
            char ch = namespace.charAt(index);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-' || ch == '.';
            if (!ok) {
                return false;
            }
        }
        for (int index = 0; index < path.length(); index++) {
            char ch = path.charAt(index);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-'
                    || ch == '.' || ch == '/';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** 条目名里最后一段：{@code module-info.class} 不是制品自己的类，ASM 读它会抛，跳过要写在明处。 */
    private static String simpleNameOf(String entryName) {
        int slash = entryName.lastIndexOf('/');
        return slash < 0 ? entryName : entryName.substring(slash + 1);
    }

    private static byte[] bytesOf(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream stream = zip.getInputStream(entry)) {
            return stream.readAllBytes();
        }
    }

    /** 两件制品的交集：冲突检测层要的就是这个，但它**不是**判定——共用同一个键不必然是冲突。 */
    public static List<Declaration> shared(List<Declaration> left, List<Declaration> right) {
        java.util.Map<String, Declaration> byKey = new java.util.TreeMap<>();
        for (Declaration declaration : left) {
            byKey.put(identity(declaration), declaration);
        }
        TreeSet<Declaration> shared = new TreeSet<>();
        for (Declaration declaration : right) {
            Declaration hit = byKey.get(identity(declaration));
            if (hit != null) {
                shared.add(hit);
            }
        }
        return List.copyOf(shared);
    }

    /** 撞车的身份是 (kind, key)：where 说的是各自出自哪件制品/哪个类，两边本来就不同。 */
    private static String identity(Declaration declaration) {
        return declaration.kind() + " " + declaration.key();
    }

    /** 报表用：每件制品一段，逐条一行，末行计数。 */
    public static List<String> describe(String artifact, List<Declaration> declarations) {
        List<String> lines = new ArrayList<>();
        for (Declaration declaration : declarations) {
            lines.add(declaration.line());
        }
        lines.add("collision-surface artifact=" + artifact + " declarations=" + declarations.size());
        return List.copyOf(lines);
    }
}
