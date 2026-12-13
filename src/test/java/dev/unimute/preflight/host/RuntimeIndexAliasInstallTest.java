package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 运行期那条索引（{@code fromClientSources}）装的别名表**由成员投影派生**，与 `fromHostJar` 走同一处装表实现。
 *
 * <p>为什么单测只钉「派生」这一步：装表本身由 {@link HostClassIndex#answeringWithAudit} 承担（另有既有用例），
 * 本笔新增的是「运行期那条路终于有表可装」。此前别名只在 `fromHostJar`（索引 jar 自带三张表）装，
 * 而运行期与 judge 走的是 `fromClientSources`——于是同一个 yarn / mojmap 写法有时解析得到、有时解析不到。
 *
 * <p>派生规则一句话：投影两侧本来就握着「同一个类的 mojmap 名与 intermediary 名」，按 official 名对齐取两列，
 * 任何一条都不经过猜测（表里没有的类不会出现在结果里）。
 */
class RuntimeIndexAliasInstallTest {

    private static final String MOJMAP = "net/minecraft/world/Holder";
    private static final String INTERMEDIARY = "net/minecraft/class_1";

    @Test
    void theRuntimeAliasTableIsDerivedFromTheProjection(@TempDir Path dir) throws IOException {
        Path tiny = dir.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tmojmap\tintermediary",
                        "c\t" + MOJMAP + "\t" + INTERMEDIARY,
                        "\tm\t()V\ttick\tmethod_1"),
                java.nio.charset.StandardCharsets.UTF_8);
        HostMemberProjection projection = HostMemberProjection.join(
                HostNameMappings.fromTinyV2("mojmap", tiny), HostNameMappings.fromTinyV2("intermediary", tiny));

        HostTypeAliases aliases = HostTypeAliases.fromProjection(projection);

        assertEquals(
                INTERMEDIARY,
                aliases.mojmap().get(MOJMAP),
                "运行期这条路的别名必须由投影派生：mojmap 名 → intermediary 名；实际表=" + aliases.mojmap());
        assertEquals(
                0,
                aliases.yarn().size(),
                "投影里没有 yarn 那一列，派生表不许凭空造 yarn 名（那正是「yarn 名被当 mojmap 用」的来路）");
    }
}
