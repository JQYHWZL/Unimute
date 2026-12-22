package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.adapter.AdapterRegistry;
import dev.unimute.convert.classification.ClassificationCache;
import dev.unimute.preflight.host.MappingProfile;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 降级观测不能只进 {@code notes}：{@code reportDefect} 必须把同一行<b>立刻</b>交给调用方的输出通道（D3）。
 *
 * <p>防的是 D3：{@code reportDefect(List, String)} 只做 {@code notes.add}，方法名只是为了过 SC002。
 * 后果是「这条字符串出现在任何人眼前」取决于下游有没有遍历 notes——图上它是一格「报告缺陷」，实际没有任何
 * 确定的出口。修法是让同一行同时进调用方的 {@code out}（产品路径 {@code HostJournal.out()::println}），
 * 于是记录的那一刻就已经可见，不以「下游是否遍历 notes」为条件。
 *
 * <p>本用例把分类缓存文件指到一段坏 JSON，逼 {@code cacheOrDefault} 走 catch；断言同一行既进 notes、
 * 也进 {@code out}。修前 {@code out} 里没有它，断言必红。
 */
class NestedModulesReportDefectChannelTest {

    @Test
    void unreadableCacheLineGoesToCallerChannelNotJustNotes(@TempDir Path dir) throws IOException {
        Path jar = ModJarBuilder.minimalFabricMod(dir);
        Path malformedCache = dir.resolve("classifications.json");
        Files.writeString(malformedCache, "这不是 JSON", StandardCharsets.UTF_8);

        String previous = System.getProperty(ClassificationCache.FILE_PROPERTY);
        System.setProperty(ClassificationCache.FILE_PROPERTY, malformedCache.toString());
        try {
            AdapterRegistry adapters = AdapterRegistry.defaults(
                    MappingProfile.minecraft1201(), TargetProjection.shared(MappingProfile.minecraft1201()));
            List<String> out = new ArrayList<>();

            NestedModules.Result.Collected collected = assertInstanceOf(
                    NestedModules.Result.Collected.class, NestedModules.collect(jar, adapters, out::add));

            String line = collected.notes().stream()
                    .filter(note -> note.startsWith("INSTANCE_CACHE_UNREADABLE"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("读不出来的缓存必须留一行观测：" + collected.notes()));
            assertTrue(
                    out.contains(line),
                    "降级观测必须同时进调用方输出通道，否则可见性取决于下游有没有遍历 notes：out=" + out);
        } finally {
            if (previous == null) {
                System.clearProperty(ClassificationCache.FILE_PROPERTY);
            } else {
                System.setProperty(ClassificationCache.FILE_PROPERTY, previous);
            }
        }
    }
}
