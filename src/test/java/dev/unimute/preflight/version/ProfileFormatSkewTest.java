package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 档案信封版本 + 档案被另一代解析器写出时的拒绝形态。
 *
 * <p>为什么要有这一组：{@code index.json} 的 {@code formatVersion} 从第一份索引起就写着，但此前**没有一处代码读它**。
 * 于是「旧构建的 classes + 新一代的档案」这种跨代输入不被任何一档拦住，而是落到
 * {@code MappingProfile.load} 的键检查上，抛出只提键名的 {@code IllegalArgumentException}，
 * 最后被 {@code LoaderMain} 印成 {@code [INTERNAL_DEFECT]}：输入错配长成了加载器自身崩溃。
 *
 * <p>三条用例覆盖三种结局，缺一条都不算数：信封版本不对要拒、档案体不对要拒且**说出是哪一代**、
 * 正常的档案一个字都不许多疑。
 */
class ProfileFormatSkewTest {

    private static final String PROPERTY = ProfileSpecs.PROFILES_DIR_PROPERTY;

    @TempDir
    Path directory;

    @AfterEach
    void clearProperty() {
        System.clearProperty(PROPERTY);
    }

    /** 正常档案：本构建读得懂的那一份，一条都不许多疑。 */
    @Test
    void shippedProfileStillLoads() {
        System.setProperty(PROPERTY, directory.toString());
        writeIndex(ProfileSpecs.SUPPORTED_FORMAT_VERSION, "1.20.1", "1.20.1.json");
        writeProfile("1.20.1.json", profileBody("1.20.1", ""));

        Map<String, MappingProfile> profiles = ProfileSpecs.all();

        assertEquals(List.of("1.20.1"), List.copyOf(profiles.keySet()));
        assertEquals("1.20.1", profiles.get("1.20.1").minecraftVersion());
    }

    /** 信封版本比本构建新：拒绝，且一句话里要同时出现「声明的那一代」与「我们这一代」。 */
    @Test
    void newerEnvelopeIsRefusedWithBothVersionsInTheMessage() {
        System.setProperty(PROPERTY, directory.toString());
        writeIndex(ProfileSpecs.SUPPORTED_FORMAT_VERSION + 1, "1.20.1", "1.20.1.json");
        writeProfile("1.20.1.json", profileBody("1.20.1", ""));

        IllegalStateException refused = assertThrows(IllegalStateException.class, ProfileSpecs::all);

        String message = String.valueOf(refused.getMessage());
        assertTrue(message.contains("formatVersion=" + (ProfileSpecs.SUPPORTED_FORMAT_VERSION + 1)),
                () -> "拒绝理由必须点名数据声明的信封版本，实际是：" + message);
        assertTrue(message.contains("只读得懂 " + ProfileSpecs.SUPPORTED_FORMAT_VERSION),
                () -> "拒绝理由必须点名本构建读得懂的那一代，实际是：" + message);
        assertTrue(message.contains("同一次产出"),
                () -> "拒绝理由必须把处置写到「换配套 dist」，实际是：" + message);
    }

    /** 缺信封版本：同样拒——没有版本就只能靠「哪个键不认识」猜数据是哪一代写的。 */
    @Test
    void missingEnvelopeVersionIsRefused() {
        System.setProperty(PROPERTY, directory.toString());
        write(directory.resolve("index.json"),
                "{\"profiles\":[{\"version\":\"1.20.1\",\"resource\":\"1.20.1.json\"}]}");
        writeProfile("1.20.1.json", profileBody("1.20.1", ""));

        IllegalStateException refused = assertThrows(IllegalStateException.class, ProfileSpecs::all);

        assertTrue(String.valueOf(refused.getMessage()).contains("formatVersion"),
                () -> "缺版本键时要点名 formatVersion，实际是：" + refused.getMessage());
    }

    /**
     * 档案体里多出本构建不认识的键（新一代解析器写的档案）：拒绝，且理由点名**版本键 + 资源 + 那一代**，
     * 而不是只丢一个键名。
     */
    @Test
    void newerProfileBodyNamesTheVersionAndTheSkew() {
        System.setProperty(PROPERTY, directory.toString());
        writeIndex(ProfileSpecs.SUPPORTED_FORMAT_VERSION, "1.20.1", "1.20.1.json");
        writeProfile("1.20.1.json", profileBody("1.20.1", ",\n  \"clientMappingTables\": {\"official->mojmap\": {}}"));

        IllegalStateException refused = assertThrows(IllegalStateException.class, ProfileSpecs::all);

        String message = String.valueOf(refused.getMessage());
        assertTrue(message.contains("1.20.1"), () -> "要点名是哪一份档案，实际是：" + message);
        assertTrue(message.contains("clientMappingTables"), () -> "要保留原始原因里的键名，实际是：" + message);
        assertTrue(message.contains("同一次产出"), () -> "要点明是两代二进制拼在一起，实际是：" + message);
    }

    // ------------------------------------------------------------------ 夹具

    private void writeIndex(int formatVersion, String version, String resource) {
        write(directory.resolve("index.json"), "{\"formatVersion\":" + formatVersion + ",\"profiles\":[{"
                + "\"version\":\"" + version + "\",\"resource\":\"" + resource + "\"}]}");
    }

    private void writeProfile(String name, String body) {
        write(directory.resolve(name), body);
    }

    private static String profileBody(String minecraftVersion, String extra) {
        return "{\n"
                + "  \"profile\": \"" + minecraftVersion + "\",\n"
                + "  \"minecraftVersion\": \"" + minecraftVersion + "\",\n"
                + "  \"artifactNamespaces\": {\"fabric\": \"intermediary\"},\n"
                + "  \"runtimeNamespace\": \"intermediary\",\n"
                + "  \"runtimeRemap\": \"required\",\n"
                + "  \"clientMappings\": \"present\",\n"
                + "  \"sources\": {\"official->intermediary\": {\"kind\": \"tiny-v2\", \"path\": \"maps/x.tiny\"}},\n"
                + "  \"identityAliases\": [\"mojmap\"],\n"
                + "  \"namespaceTiers\": [\"format\"],\n"
                + "  \"loaderVersionLines\": [{\"loader\": \"minecraft\", \"identityKey\": \"minecraft\",\n"
                + "    \"knownLines\": [{\"line\": \"" + minecraftVersion + "\", \"minecraftVersion\": \""
                + minecraftVersion + "\"}]}],\n"
                + "  \"formats\": {\"fabric\": {\"descriptorEntries\": [\"fabric.mod.json\"],\n"
                + "    \"apiPackages\": [], \"apiAnnotations\": []}}" + extra + "\n"
                + "}\n";
    }

    private static void write(Path file, String body) {
        try {
            Files.writeString(file, body, StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("夹具写不出来：" + file, error);
        }
    }
}
