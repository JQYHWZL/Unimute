package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 26.x 的「模组名 → 官方名」映射链：正向、反向、多个旧版本并存、方向错拒、指纹不符拒。
 *
 * <p>夹具用的就是生成器产出的 tiny v2 形状（`<source> mojmap` 两列，成员行缩进），
 * 不依赖仓库里那张大表；大表的读数由 {@code docs/26x-mod-name-chain.md} 记录。
 */
class OfficialNameChainTest {

    @Test
    void translatesBothWaysFromAChainTable(@TempDir Path dir) throws IOException {
        writeTable(dir, "1.21.1", "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft",
                "method_1550", "()V", "tick");
        OfficialNameChain chain = OfficialNameChain.load(dir);

        assertEquals(Optional.of("net/minecraft/client/Minecraft"),
                chain.toOfficial("1.21.1", "intermediary", "net/minecraft/class_310"),
                "模组里的 intermediary 类名必须能走到 26.x 官方名");
        assertEquals(Optional.of("net/minecraft/class_310"),
                chain.fromOfficial("1.21.1", "intermediary", "net/minecraft/client/Minecraft"),
                "反向必须也能查：官方名 → 模组名");
        assertEquals(Optional.of("tick"),
                chain.memberToOfficial("1.21.1", "intermediary", "net/minecraft/class_310", "method_1550", "()V",
                        HostNameMappings.MemberKind.METHOD));
        assertEquals(Optional.of("method_1550"),
                chain.memberFromOfficial("1.21.1", "intermediary", "net/minecraft/client/Minecraft", "tick", "()V",
                        HostNameMappings.MemberKind.METHOD));
        assertEquals(Optional.empty(),
                chain.toOfficial("1.21.1", "intermediary", "net/minecraft/class_999999"),
                "表里没有的类必须是空，不许原样返回");
    }

    @Test
    void keepsTablesOfDifferentSourceVersionsApart(@TempDir Path dir) throws IOException {
        writeTable(dir, "1.21.1", "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft",
                null, null, null);
        writeTable(dir, "1.20.1", "intermediary", "net/minecraft/class_317", "net/minecraft/client/Minecraft",
                null, null, null);
        OfficialNameChain chain = OfficialNameChain.load(dir);

        assertEquals(Optional.of("net/minecraft/client/Minecraft"),
                chain.toOfficial("1.21.1", "intermediary", "net/minecraft/class_310"));
        assertEquals(Optional.of("net/minecraft/client/Minecraft"),
                chain.toOfficial("1.20.1", "intermediary", "net/minecraft/class_317"));
        assertEquals(Optional.empty(),
                chain.toOfficial("1.20.1", "intermediary", "net/minecraft/class_310"),
                "不同旧版本的映射表不许串用：1.20.1 的链里没有 1.21.1 的 intermediary 名");
        assertEquals(java.util.List.of("1.20.1", "1.21.1"), chain.sourceVersions());
    }

    @Test
    void hostMemberProjectionCanBeBuiltFromTheChain(@TempDir Path dir) throws IOException {
        writeTable(dir, "1.21.1", "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft",
                "method_1550", "()V", "tick");
        OfficialNameChain chain = OfficialNameChain.load(dir);
        HostMemberProjection projection = HostMemberProjection.fromChain(chain, "1.21.1", "intermediary");

        assertEquals("net/minecraft/client/Minecraft",
                projection.projectClass("intermediary", "net/minecraft/class_310"),
                "链式投影：intermediary → 26.x 官方名");
        assertEquals("net/minecraft/class_310",
                projection.projectClass("mojmap", "net/minecraft/client/Minecraft"),
                "反向：官方名 → intermediary");
        assertEquals("net/minecraft/client/Minecraft",
                projection.projectClassTo("mojmap", "net/minecraft/class_310"));
        assertEquals("intermediary", projection.intermediaryNamespace(),
                "26.x 链的「另一侧」命名空间是源命名空间（intermediary）");
        assertTrue(projection.mojmapToIntermediaryCount() > 0 || projection.intermediaryToMojmapCount() > 0,
                "成员表必须真的联结出至少一条（否则投影只翻类名不翻成员）");
    }

    @Test
    void refusesUnknownSourceAndWrongDirection(@TempDir Path dir) throws IOException {
        writeTable(dir, "1.21.1", "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft",
                null, null, null);
        OfficialNameChain chain = OfficialNameChain.load(dir);
        assertThrows(IllegalArgumentException.class,
                () -> chain.toOfficial("1.21.1", "srg", "net/minecraft/class_310"),
                "源命名空间不在表里时不许猜一个或按 identity 放行");
        assertThrows(IllegalArgumentException.class,
                () -> chain.toOfficial("1.19.4", "intermediary", "net/minecraft/class_310"),
                "旧版本不在链里时必须拒，不许拿别的版本的表顶上");
    }

    @Test
    void refusesManifestWhoseShaDoesNotMatchTheBytes(@TempDir Path dir) throws IOException {
        writeTable(dir, "1.21.1", "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft",
                null, null, null);
        Path table = dir.resolve("1.21.1-intermediary-mojmap-.tiny");
        Files.writeString(table, Files.readString(table, StandardCharsets.UTF_8) + "\n", StandardCharsets.UTF_8);
        IOException error = assertThrows(IOException.class, () -> OfficialNameChain.load(dir));
        assertTrue(error.getMessage().contains("sha256"), "指纹不符必须带码说清：" + error.getMessage());
    }

    /** 写一份与生成器同形的清单 + 单张 tiny v2 表（同一个操作可多次调用，清单里逐条目替换/追加）。 */
    private static void writeTable(
            Path dir,
            String sourceVersion,
            String source,
            String sourceClass,
            String targetClass,
            String sourceMember,
            String descriptor,
            String targetMember)
            throws IOException {
        StringBuilder tiny = new StringBuilder();
        tiny.append("tiny\t2\t0\t").append(source).append("\tmojmap\n");
        tiny.append("c\t").append(sourceClass).append('\t').append(targetClass).append('\n');
        if (sourceMember != null) {
            tiny.append('\t').append("m\t").append(descriptor).append('\t')
                    .append(sourceMember).append('\t').append(targetMember).append('\n');
        }
        Path file = dir.resolve(sourceVersion + "-" + source + "-mojmap-.tiny");
        Files.writeString(file, tiny.toString(), StandardCharsets.UTF_8);
        String sha;
        try {
            sha = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException(absent);
        }
        String entry = "    { \"file\": \"" + file.getFileName() + "\", \"sha256\": \"" + sha + "\","
                + " \"sourceVersion\": \"" + sourceVersion + "\", \"from\": \"" + source + "\","
                + " \"to\": \"mojmap\", \"namespaces\": [\"" + source + "\", \"mojmap\"] }";
        Path manifestPath = dir.resolve("manifest.json");
        String suffix = "\n  ]\n}\n";
        String manifest;
        if (Files.exists(manifestPath)) {
            String current = Files.readString(manifestPath, StandardCharsets.UTF_8);
            if (!current.endsWith(suffix)) {
                throw new IllegalStateException("夹具 manifest 尾部不是预期形状：" + current);
            }
            manifest = current.substring(0, current.length() - suffix.length())
                    + ",\n" + entry + suffix;
        } else {
            manifest = "{\n  \"formatVersion\": 1,\n  \"tables\": [\n" + entry + suffix;
        }
        Files.writeString(manifestPath, manifest, StandardCharsets.UTF_8);
    }
}
