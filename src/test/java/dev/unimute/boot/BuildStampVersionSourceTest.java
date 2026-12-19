package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 「版本」与「版本来源」必须是同一件事的两个说法。
 *
 * <h2>修的是什么</h2>
 *
 * <p>{@link BuildStamp#versionSource()} 原来只看包内清单，于是**戳供版本**的构建会印出
 *
 * <pre>
 * UNIMUTE_VERSION version=0.1.0-beta1 source=absent code=UNVERSIONED_SOURCE …
 * </pre>
 *
 * <p>——一条自己打自己的日志：明明读到了版本，却声明「来源缺失」。这种行比没有更糟，读的人会去修一个不缺的东西。
 * 现在两者取同一处来源：清单 / 构建期戳 / 都没有。
 *
 * <h2>为什么不用「测试 JVM 里没有清单」当前提</h2>
 *
 * <p>那一类前提会被构建脚本单方面推翻（{@code generateVersionStamp} 收进 main 资源就是这么一次），
 * 于是用例红在「前提不成立」上，而不是红在行为上。这里改成对三种情形分别给确定值：
 * 三种情形覆盖全部，任何环境都必须落进其中一支并满足其断言，不需要假设环境是哪一个。
 */
class BuildStampVersionSourceTest {

    @Test
    void theSourceNamesExactlyWhereTheVersionCameFrom() {
        Package owner = BuildStamp.class.getPackage();
        String fromManifest = owner == null ? null : owner.getImplementationVersion();
        String version = BuildStamp.version();
        String source = BuildStamp.versionSource();

        assertTrue(Set.of("manifest", "build-stamp", "absent").contains(source),
                "来源只许是这三个值之一，实际: " + source);
        if (fromManifest != null && !fromManifest.isBlank()) {
            assertEquals("manifest", source, "产物清单自带版本时来源就是清单，实际: " + source);
        } else if (BuildStamp.MISSING.equals(version)) {
            assertEquals("absent", source, "两处都没有版本时来源才许是 absent，实际: " + source);
        } else {
            assertEquals("build-stamp", source,
                    "读到了版本 " + version + " 却把来源说成 " + source + "——日志会自相矛盾");
        }
    }

    /** 反过来：来源说 absent 时，版本必须是回退值——否则那两格对不上，而报表按来源聚合。 */
    @Test
    void anAbsentSourceMeansThereReallyIsNoVersion() {
        if (!"absent".equals(BuildStamp.versionSource())) {
            return;
        }
        assertEquals(BuildStamp.MISSING, BuildStamp.version(),
                "来源说 absent，版本却不是回退值: " + BuildStamp.version());
    }
}
