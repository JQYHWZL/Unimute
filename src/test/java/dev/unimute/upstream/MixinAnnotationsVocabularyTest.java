package dev.unimute.upstream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Mixin 描述符的**词表**只有一处（{@link MixinAnnotations}）：代码里出现的每一个都必须在这张表里。
 *
 * <h2>为什么是「词表」而不是「白名单」</h2>
 *
 * <p>这些描述符此前散在十余个类里（`MixinClassReader` 七个、`ArtifactScan` 一张白名单、
 * `InjectionEngine` 一个集合、`ArgInjectionParser` 三个、`MemberAnnotations` 一个枚举、每支解析器各一个）。
 * 多份的后果不是「重复」而是「拼错一个字母、那一条判据从此恒不命中」——而「查不到」与「模组没写」
 * 在报表上一模一样。
 *
 * <p>这条用例的判据是**闭集**：扫 `src/main/java` 里所有形如
 * {@code "Lorg/spongepowered/asm/mixin/…;"} 的字面量，每一个都必须是 {@link MixinAnnotations#ALL} 的成员。
 * 想加新注解，先加进表；想拼错，测试立刻红。
 */
class MixinAnnotationsVocabularyTest {

    private static final Pattern DESCRIPTOR = Pattern.compile("\"(Lorg/spongepowered/asm/mixin/[A-Za-z0-9/$]+;)\"");
    private static final Path SOURCE = Path.of("").toAbsolutePath().normalize().resolve("src/main/java");

    @Test
    void tableCoversEveryDescriptorUsedInMainSources() throws IOException {
        assertTrue(Files.isDirectory(SOURCE), "找不到 src/main/java：" + SOURCE);
        Set<String> unknown = new LinkedHashSet<>();
        Set<String> seen = new LinkedHashSet<>();
        try (Stream<Path> files = Files.walk(SOURCE)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = DESCRIPTOR.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    String descriptor = matcher.group(1);
                    seen.add(descriptor);
                    if (!MixinAnnotations.ALL.contains(descriptor)) {
                        unknown.add(descriptor + "  ← " + SOURCE.relativize(file).toString().replace('\\', '/'));
                    }
                }
            }
        }
        assertEquals(Set.of(), unknown, "这些描述符不在词表里（拼错或不认识）：");
        assertTrue(seen.size() >= 15, "扫到的描述符太少（" + seen.size() + " 个）：判据没跑起来");
    }

    @Test
    void injectionFamilyIsExactlyTheFiveInjectorsPlusModifyArgs() {
        assertEquals(Set.of(MixinAnnotations.INJECT, MixinAnnotations.REDIRECT, MixinAnnotations.MODIFY_ARG,
                        MixinAnnotations.MODIFY_ARGS, MixinAnnotations.MODIFY_VARIABLE, MixinAnnotations.MODIFY_CONSTANT),
                MixinAnnotations.INJECTION_FAMILY,
                "注入家族＝能带 method=/at= 的那几个；多一个会让非注入注解被当注入点解析");
        assertTrue(MixinAnnotations.ALL.containsAll(MixinAnnotations.INJECTION_FAMILY));
    }
}
