import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * 把 BEHAVIOR donor 从「官方类名 + SRG 成员名」投影成宿主命名（intermediary）。
 *
 * <h2>为什么这一步是独立的工具而不是运行期做的</h2>
 *
 * <p>donor 是我们随加载器发布的一份**数据**：它一旦投影好，运行期就只剩「按名字搬成员」这一件事，
 * 不再需要映射表在场，也就不会出现「映射表没装 ⇒ body 搬过来还是 SRG 名 ⇒ 运行期 NoSuchMethodError」。
 * 投影结果与两份输入的 sha256 一起写进产物自述，读的人可以判定它是哪一次生成的。
 *
 * <h2>只改名字</h2>
 *
 * <p>用 {@link ClassRemapper}：类名、描述符、成员引用、方法签名一起换，指令序列与帧不动——
 * 「替换后的方法体与上游补丁后的体逐字节等价」这条判据靠的就是这一点（体里的指令我们一位都没改）。
 *
 * <p>用法：{@code java BehaviorDonorRemap <donor.class> <srg-intermediary.tiny> <out.class>}
 */
public final class BehaviorDonorRemap {

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.out.println("REFUSED USAGE: BehaviorDonorRemap <donor.class> <tiny> <out.class>");
            System.exit(2);
        }
        Path donor = Path.of(args[0]);
        Path tiny = Path.of(args[1]);
        Path out = Path.of(args[2]);
        Mapping mapping = Mapping.read(tiny);
        byte[] original = Files.readAllBytes(donor);
        byte[] remapped = remap(original, mapping);
        ClassWriter writer = new ClassWriter(0);
        Files.createDirectories(out.toAbsolutePath().getParent());
        Files.write(out, remapped);
        System.out.println("REMAP out=" + out + " classes=" + mapping.classes.size()
                + " members=" + mapping.members.size()
                + " in.sha256=" + sha256(original) + " out.sha256=" + sha256(remapped)
                + " tiny.sha256=" + sha256(Files.readAllBytes(tiny)));
        System.out.println("REMAP method=" + new ClassReader(writer.getClass().getName()).getClassName());
    }

    static byte[] remap(byte[] original, Mapping mapping) {
        ClassReader reader = new ClassReader(original);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, new Remapper() {
            @Override
            public String map(String internalName) {
                return mapping.classes.getOrDefault(internalName, internalName);
            }

            @Override
            public String mapMethodName(String owner, String name, String descriptor) {
                return mapping.members.getOrDefault(name, name);
            }

            @Override
            public String mapFieldName(String owner, String name, String descriptor) {
                return mapping.members.getOrDefault(name, name);
            }
        }), 0);
        return writer.toByteArray();
    }

    static String sha256(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                text.append(String.format("%02x", digest[i]));
            }
            return text.toString();
        } catch (Exception impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** tiny v2：`c <src> <dst>` 与 `\tm <desc> <src> <dst>`。 */
    record Mapping(Map<String, String> classes, Map<String, String> members) {

        static Mapping read(Path tiny) throws IOException {
            Map<String, String> classes = new LinkedHashMap<>();
            Map<String, String> members = new LinkedHashMap<>();
            try (InputStream input = Files.newInputStream(tiny)) {
                String content = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                String current = null;
                for (String line : content.split("\n")) {
                    if (line.startsWith("c\t")) {
                        String[] cells = line.split("\t");
                        if (cells.length >= 3) {
                            classes.put(cells[1], cells[2]);
                            current = cells[1];
                        }
                        continue;
                    }
                    if (line.startsWith("\tm\t") && current != null) {
                        String[] cells = line.split("\t");
                        // 这份表是 `m <描述符> <srg 名> <intermediary 名>`（行首还有一个空列）。
                        if (cells.length >= 5) {
                            members.put(cells[3], cells[4]);
                        }
                    }
                }
            }
            if (classes.isEmpty() || members.isEmpty()) {
                throw new IllegalStateException("REFUSED EMPTY_MAPPING: " + tiny);
            }
            return new Mapping(new HashMap<>(classes), new HashMap<>(members));
        }
    }
}
