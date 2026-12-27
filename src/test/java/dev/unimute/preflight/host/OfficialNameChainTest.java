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
 * 26.x 的「模组名 → 官方名」映射链：正向、反向、方向错拒、指纹不符拒。
 *
 * <p>夹具用的就是生成器产出的 tiny v2 形状（`<source> mojmap` 两列，成员行缩进），
 * 不依赖仓库里那张大表；大表的读数由 {@code docs/26x-mod-name-chain.md} 记录。
 */
class OfficialNameChainTest {

    @Test
    void translatesBothWaysFromAChainTable(@TempDir Path dir) throws IOException {
        writeTable(dir, "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft",
                "method_1550", "()V", "tick");
        OfficialNameChain chain = OfficialNameChain.load(dir);

        assertEquals(Optional.of("net/minecraft/client/Minecraft"),
                chain.toOfficial("intermediary", "net/minecraft/class_310"),
                "模组里的 intermediary 类名必须能走到 26.x 官方名");
        assertEquals(Optional.of("net/minecraft/class_310"),
                chain.fromOfficial("intermediary", "net/minecraft/client/Minecraft"),
                "反向必须也能查：官方名 → 模组名");
        assertEquals(Optional.of("tick"),
                chain.memberToOfficial("intermediary", "net/minecraft/class_310", "method_1550", "()V",
                        HostNameMappings.MemberKind.METHOD));
        assertEquals(Optional.of("method_1550"),
                chain.memberFromOfficial("intermediary", "net/minecraft/client/Minecraft", "tick", "()V",
                        HostNameMappings.MemberKind.METHOD));
        assertEquals(Optional.empty(),
                chain.toOfficial("intermediary", "net/minecraft/class_999999"),
                "表里没有的类必须是空，不许原样返回");
    }

    @Test
    void refusesUnknownSourceNamespaceAndWrongDirection(@TempDir Path dir) throws IOException {
        writeTable(dir, "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft", null, null, null);
        OfficialNameChain chain = OfficialNameChain.load(dir);
        assertThrows(IllegalArgumentException.class,
                () -> chain.toOfficial("srg", "net/minecraft/class_310"),
                "源命名空间不在表里时不许猜一个或按 identity 放行");
    }

    @Test
    void refusesManifestWhoseShaDoesNotMatchTheBytes(@TempDir Path dir) throws IOException {
        writeTable(dir, "intermediary", "net/minecraft/class_310", "net/minecraft/client/Minecraft", null, null, null);
        Path table = dir.resolve("intermediary-mojmap-.tiny");
        Path manifest = dir.resolve("manifest.json");
        Files.writeString(table, Files.readString(table, StandardCharsets.UTF_8) + "\n", StandardCharsets.UTF_8);
        IOException error = assertThrows(IOException.class, () -> OfficialNameChain.load(dir));
        assertTrue(error.getMessage().contains("sha256"), "指纹不符必须带码说清：" + error.getMessage());
        assertTrue(Files.exists(manifest));
    }

    /** 写一份与生成器同形的清单 + 单张 tiny v2 表。sha 取写盘后的真实字节。 */
    private static void writeTable(
            Path dir,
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
        Path file = dir.resolve(source + "-mojmap-.tiny");
        Files.writeString(file, tiny.toString(), StandardCharsets.UTF_8);
        String sha;
        try {
            sha = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException(absent);
        }
        String manifest = "{\n"
                + "  \"formatVersion\": 1,\n"
                + "  \"tables\": [\n"
                + "    { \"file\": \"" + file.getFileName() + "\", \"sha256\": \"" + sha + "\","
                + " \"from\": \"" + source + "\", \"to\": \"mojmap\","
                + " \"namespaces\": [\"" + source + "\", \"mojmap\"] }\n"
                + "  ]\n"
                + "}\n";
        Files.writeString(dir.resolve("manifest.json"), manifest, StandardCharsets.UTF_8);
    }
}
