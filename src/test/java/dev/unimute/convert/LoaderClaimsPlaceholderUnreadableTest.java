package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.EventCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 占位描述符的**读不完**那一侧：读不懂就带码拒绝，不许把「认不出的形态」当成「没有这个键」。
 *
 * <p>这份 toml 决定制品按哪个格式装载，是产品输入。此前 {@code isPlaceholderDescriptor} 对
 * 「不是 {@code key = value} 的行」一律跳过，于是占位标记只要写成它不认的形态（值带引号、少了等号），
 * 包装纸就被当成实质化证据、制品按 Forge 判身份——包装纸定了身份，而日志里什么都没有。
 *
 * <p>三条方向都钉住：①认得的写法（含引号包起来的布尔）仍判成占位；②值读不出来必须带
 * {@code MOD_METADATA_UNREADABLE} 拒；③整行读不懂也必须带同一条码拒；④普通描述符（多行字符串、
 * 跨行数组、依赖表）照旧放行——拒绝面收窄到「真的读不完」。
 */
class LoaderClaimsPlaceholderUnreadableTest {

    private static final String MOD_CLASS = "com.example.neomod.ExampleMod";
    private static final String FABRIC_DESCRIPTOR = "fabric.mod.json";
    private static final String FABRIC_METADATA = """
            {
              "schemaVersion": 1,
              "id": "neomod",
              "version": "1.2.3+1.20.1",
              "entrypoints": {"main": ["com.example.neomod.ExampleMod"]}
            }
            """;

    @Test
    void unquotedTrueIsReadAsAPlaceholder(@TempDir Path directory) throws IOException {
        assertPlaceholderLine(select(directory, withProperties("connector:placeholder = true")));
    }

    /** 引号包起来的布尔是同一个值：判成「不是占位」就等于让包装纸定了身份。 */
    @Test
    void quotedTrueIsReadAsAPlaceholderToo(@TempDir Path directory) throws IOException {
        assertPlaceholderLine(select(directory, withProperties("connector:placeholder = \"true\"")));
    }

    @Test
    void aPlaceholderValueThatIsNotABooleanIsRefused(@TempDir Path directory) throws IOException {
        LoadRefusal refusal = refusal(selectTomlOnly(directory, withProperties("connector:placeholder = yes")));

        assertTrue(refusal.detail().contains("connector:placeholder = yes"),
                "拒绝理由要把读到的原文点出来，否则读的人不知道是哪种写法没认出来：" + refusal.detail());
    }

    @Test
    void aLineThatIsNeitherHeaderNorKeyValueIsRefused(@TempDir Path directory) throws IOException {
        LoadRefusal refusal = refusal(selectTomlOnly(directory, withProperties("connector:placeholder true")));

        assertTrue(refusal.detail().contains("connector:placeholder true"),
                "读不懂的那一行必须原样出现在理由里：" + refusal.detail());
        assertTrue(refusal.detail().contains("第"),
                "理由要带行号，不然「哪一行读不懂」只能靠人去数：" + refusal.detail());
    }

    /** 正例：多行字符串、跨行数组、依赖表都是合法 TOML，一条都不许被拒。 */
    @Test
    void ordinaryDescriptorWithMultilineValuesStillPasses(@TempDir Path directory) throws IOException {
        LoaderClaims.Selection selection = selectTomlOnly(directory, ORDINARY_TOML);

        assertInstanceOf(LoaderClaims.Chosen.class, selection, selection.toString());
        assertFalse(
                selection.notes().stream().anyMatch(line -> line.startsWith(EventCodes.METADATA_STUB_IGNORED)),
                "普通描述符不许凭空多出一条「我们没取」的决策行：" + selection.notes());
    }

    private static void assertPlaceholderLine(LoaderClaims.Selection selection) {
        List<String> lines = selection.notes();
        assertTrue(
                lines.stream().anyMatch(line -> line.startsWith(EventCodes.METADATA_STUB_IGNORED)
                        && line.contains("connector:placeholder")),
                "占位描述符必须留下「按定义不取 version」那一行，否则它与「读失败」不可区分：" + lines);
    }

    private static LoadRefusal refusal(LoaderClaims.Selection selection) {
        LoaderClaims.Unreadable unreadable = assertInstanceOf(
                LoaderClaims.Unreadable.class, selection, "读不完的 toml 必须带码拒绝，实际：" + selection);
        LoadRefusal refusal = unreadable.refusal();
        assertTrue(Refusals.MOD_METADATA_UNREADABLE.equals(refusal.code()),
                "码必须是「描述符读不动」（模组缺陷），实际 " + refusal.code());
        return refusal;
    }

    /** 跨平台制品的真实形态：Fabric 描述符才实质化，那份 toml 只是渠道包装（continuity 那件）。 */
    private static LoaderClaims.Selection select(Path directory, String toml) throws IOException {
        Path jar = ModJarBuilder.neoForge("neomod-1.2.3.jar", toml)
                .entry(FABRIC_DESCRIPTOR, FABRIC_METADATA)
                .modClass(MOD_CLASS, "neomod", true)
                .write(directory);
        return LoaderClaims.select(SourceJar.open(jar));
    }

    /**
     * 只有一份 toml 的制品：拒绝与放行都只看这一份描述符，免得两个来源把结论搅在一起。
     *
     * <p>两条拒绝用例与那条正例都用它——它们要判的是「这份 toml 读不读得完」，不是「两份声明谁赢」。
     */
    private static LoaderClaims.Selection selectTomlOnly(Path directory, String toml) throws IOException {
        Path jar = ModJarBuilder.neoForge("neomod-1.2.3.jar", toml)
                .modClass(MOD_CLASS, "neomod", true)
                .write(directory);
        return LoaderClaims.select(SourceJar.open(jar));
    }

    /** 在原夹具末尾追加一份 {@code [properties]} 表（占位标记住在那里）。 */
    private static String withProperties(String propertyLine) {
        return ModJarBuilder.NEOFORGE_METADATA + "\n[properties]\n" + propertyLine + "\n";
    }

    /**
     * 合法 TOML：行尾注释（含表头行上的）、多行字面量里带 `=`/方括号/`#`、跨行数组、依赖表。
     *
     * <p>行尾注释那一列是真事故：`[[mods]] #mandatory` 这种写法在 placebo / modernfix / xaerominimap 三件
     * 真实制品里都有，第一版判据把表头行当成「既不是表头也不是键值对」，三件正常制品整件被判 Unreadable。
     * 这条用例现在把它们钉在这里。
     */
    private static final String ORDINARY_TOML = """
            # 行尾注释与多行字面量都是真实制品里最常见的形态
            modLoader="javafml" #mandatory
            loaderVersion="[4,)" #mandatory
            license="MIT"
            description='''
            A description with = signs, [brackets] and # inside it.
            '''
            icon=["assets/neomod/icon_1.png",
              "assets/neomod/icon_2.png"]

            [[mods]] #mandatory
            modId="neomod" #mandatory
            version="1.2.3"

            [[dependencies.neomod]] #mandatory
            modId="neoforge"
            type="required" #mandatory
            versionRange="[47.1,48)"
            """;
}
