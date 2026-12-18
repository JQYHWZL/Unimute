package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadReport;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.MixinPreflight;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 启动摘要的三节：<b>修饰符差异</b>、<b>按条件适用跳过的注入</b>、<b>注册表默认键</b>。
 *
 * <h2>它钉的是什么</h2>
 *
 * <ol>
 *   <li><b>夹具进摘要，逐字</b>：一条例外 + 一条 plugin-gated 的输入，摘要输出必须<b>逐字</b>包含那两行
 *       ——不是「含某个词」，是整行相同。含糊的包含判据会让措辞漂移照样绿；</li>
 *   <li><b>玩家视图不带实现细节</b>：三节的所有行里不许出现码形态（{@code FORGE_PATCH_MEMBER_ABSENT} 这类）
 *       与 {@code class_123} 这种内部名。它们留在报告文件与证据行里；摘要读的人是玩家；</li>
 *   <li><b>两份不许漂</b>：产品里那 11 条必须与闸门表 {@code tools/classgate/shims/fabric/modifier-exceptions.tsv}
 *       逐条一致（码 / 成员 / 人话），且第 8 列 why-not-simple <b>一个字都不进产品</b>——那是设计推理；</li>
 *   <li><b>默认键真的答出来</b>：上游 {@code GameData#init()} 给 {@code minecraft:item} 声明了
 *       {@code minecraft:air}，我们的 {@code getDefaultKey()} 此前一律答 {@code null}，模组拿它兜底就会崩。</li>
 * </ol>
 */
class StartupGaveUpSectionsTest {

    /** 码形态：与 {@code CodeLabels} 同一条判据（大写字母 + 下划线）。 */
    private static final Pattern CODE_SHAPE = Pattern.compile("[A-Z][A-Z0-9]*_[A-Z0-9_]+");

    /** intermediary 的内部类名；模组与玩家都不认它。 */
    private static final Pattern INTERMEDIARY_CLASS = Pattern.compile("class_\\d+");

    private static final Path GATE_TABLE =
            Path.of("tools", "classgate", "shims", "fabric", "modifier-exceptions.tsv");

    @AfterEach
    void clearModDeclaredTables() {
        RegistrationDefaults.reset();
    }

    @Test
    void oneExceptionAndOnePluginGatedAppearVerbatimInTheSummary() throws IOException {
        MixinPreflight.Plan plan = planWithOneConditionalSkip();
        StartupGaveUp fixture = new StartupGaveUp(
                List.of(new ModifierExceptions.Entry("example.ExampleShim#isReady", "FORGE_PATCH_MEMBER_ABSENT",
                        "上游把实现放在补丁成员上，本加载器还没有成员注入，所以体带码抛。通道补上后改回 abstract。")),
                StartupGaveUp.pluginGated(Optional.of(plan)),
                List.of());
        List<String> lines = fixture.lines();

        String exceptionLine = "modifier-exception example.ExampleShim#isReady："
                + "上游把实现放在补丁成员上，本加载器还没有成员注入，所以体带码抛。通道补上后改回 abstract。";
        String pluginLine = "plugin-gated 模组 examplemod 的 ExampleMixin："
                + "这条注入按条件适用被跳过（@Pseudo 的目标可以不在，或由配置里的插件在运行期决定用不用），"
                + "静态计划里不做它";
        assertEquals(1, fixture.modifierExceptions().size(), "夹具只有 1 条例外: " + lines);
        assertEquals(1, fixture.pluginGated().size(), "夹具只有 1 条 plugin-gated: " + lines);
        assertTrue(lines.contains(exceptionLine), "摘要必须逐字包含那条例外，实际: " + lines);
        assertTrue(lines.contains(pluginLine), "摘要必须逐字包含那条 plugin-gated，实际: " + lines);
    }

    @Test
    void theRealSummaryCarriesEveryExceptionAndATraceableConditionalSkip() throws IOException {
        MixinPreflight.Plan plan = planWithOneConditionalSkip();
        List<String> out = summary(Optional.of(plan));

        List<String> printed = out.stream().filter(line -> line.startsWith("gaveup modifier-exception ")).toList();
        assertEquals(11, printed.size(), "11 条例外一条都不能少: " + printed);
        // 真实表里的一条，逐字（成员名 + 第 7 列人话）必须在摘要里。
        ModifierExceptions.Entry first = ModifierExceptions.entries().get(0);
        assertTrue(out.contains("gaveup modifier-exception " + ModifierExceptions.line(first)),
                "真实例外必须逐字进摘要: " + ModifierExceptions.line(first));
        // plugin-gated 那一条要点名到模组（不是只给一个计数）。
        assertTrue(out.stream().anyMatch(line -> line.startsWith("gaveup plugin-gated 模组 examplemod 的 ")),
                "被跳过的注入要点名到模组: " + out);
        assertTrue(out.contains("gaveup-section modifier-exceptions=11 plugin-gated=1 registration-defaults="
                        + RegistrationDefaults.entries().size()),
                "节头三个数必须与逐条行一致: " + out);
    }

    @Test
    void noSummaryLineCarriesACodeShapeOrAnIntermediaryClassName() throws IOException {
        MixinPreflight.Plan plan = planWithOneConditionalSkip();
        List<String> lines = new StartupGaveUp(
                ModifierExceptions.entries(),
                StartupGaveUp.pluginGated(Optional.of(plan)),
                RegistrationDefaults.entries()).lines();

        for (String line : lines) {
            assertFalse(CODE_SHAPE.matcher(line).find(), "摘要里出现了码形态（玩家读不懂内部枚举值）: " + line);
            assertFalse(INTERMEDIARY_CLASS.matcher(line).find(), "摘要里出现了 class_123 这种内部名: " + line);
        }
    }

    @Test
    void theProductTableMatchesTheGateTableAndTheWhyColumnStaysOutOfTheProduct() throws IOException {
        List<String[]> rows = gateRows();
        assertEquals(11, rows.size(), "闸门表应当正好 11 条: " + rows.size());

        List<ModifierExceptions.Entry> entries = ModifierExceptions.entries();
        assertEquals(rows.size(), entries.size(), "产品表与闸门表的条数必须一致");
        for (int index = 0; index < rows.size(); index++) {
            String[] row = rows.get(index);
            String member = row[0].replace('/', '.') + '#' + row[1].substring(0, row[1].indexOf('('));
            ModifierExceptions.Entry entry = entries.get(index);
            assertEquals(member, entry.member(), "第 " + (index + 1) + " 条的成员名与闸门表不一致");
            assertEquals(row[4], entry.code(), "第 " + (index + 1) + " 条的码与闸门表不一致");
            assertEquals(row[6], entry.human(), "第 " + (index + 1) + " 条的人话与闸门表不一致");
        }
        long debts = rows.stream().filter(row -> "FORGE_PATCH_MEMBER_ABSENT".equals(row[4])).count();
        assertEquals(debts, entries.stream().filter(ModifierExceptions.Entry::owes).count(),
                "「加载器没做到」的条数必须与闸门表一致");
        assertEquals(7, debts, "闸门表本轮是 7 条债 / 4 条别处实现；数字变了就该连带改这条断言");

        // 第 8 列 why-not-simple 是设计推理：它进产品就等于把设计讨论印在玩家屏幕旁边。
        List<String> lines = StartupGaveUp.of(Optional.empty()).lines();
        for (String[] row : rows) {
            String why = row[7];
            for (String line : lines) {
                assertFalse(line.contains(why), "第 8 列 why-not-simple 不许进产品: " + why);
            }
        }
    }

    @Test
    void upstreamDeclaredDefaultsAreAnsweredInsteadOfNull() {
        assertEquals("minecraft:air", RegistrationDefaults.declaredDefault("minecraft:item"),
                "上游 GameData.init() 给 minecraft:item 声明了 minecraft:air");
        assertEquals("minecraft:pig", RegistrationDefaults.declaredDefault("minecraft:entity_type"),
                "上游给 minecraft:entity_type 声明了 minecraft:pig");

        net.minecraft.class_2960 itemDefault =
                dev.unimute.host.shims.ForgeRegistryHandle.of("minecraft:item").getDefaultKey();
        assertNotNull(itemDefault, "模组取默认键时不能拿到 null——它拿去做 getValue(...) 的兜底");
        assertEquals("minecraft:air", itemDefault.toString(), "答的必须是上游声明的那个键");

        assertNull(dev.unimute.host.shims.ForgeRegistryHandle.of("minecraft:mob_effect").getDefaultKey(),
                "没有声明默认项的表答 null，与上游同一取值；编一个会让 getValue(getDefaultKey()) 取到无关的值");
    }

    @Test
    void aTableTheModBuiltWithADefaultKeyIsAnsweredAndListed() throws IOException {
        // 模组建表那条路：RegistryBuilder#setDefaultKey(...) 经 NewRegistryEvent#create 记进同一份数据。
        // 这里不真去建表——StandaloneForgeRegistry 的构造器要触发原版注册表静态初始化，用例里不许碰它；
        // 「create 真的把键记进来」由下面那条常量池判据盯住。
        RegistrationDefaults.declareByMod("example:custom_table", "example:fallback");

        assertEquals("example:fallback", RegistrationDefaults.declaredDefault("example:custom_table"),
                "模组自己声明的默认键必须被记住");
        List<String> lines = StartupGaveUp.of(Optional.empty()).lines();
        assertTrue(lines.contains("registration-default example:custom_table → example:fallback（来源：模组建表时声明）"),
                "摘要里要有这一行，字段与 getter 同一个来源: " + lines);

        assertTrue(newRegistryEventCallsDeclareByMod(),
                "NewRegistryEvent#create 必须把 builder.getDefault() 记进 RegistrationDefaults，"
                        + "否则模组 setDefaultKey 的值又变成没人消费的字段");
    }

    /** {@code NewRegistryEvent} 的常量池里必须出现 {@code RegistrationDefaults.declareByMod} 这个名字。 */
    private static boolean newRegistryEventCallsDeclareByMod() throws IOException {
        String resource = "net/minecraftforge/registries/NewRegistryEvent.class";
        try (java.io.InputStream in = StartupGaveUpSectionsTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "取不到 " + resource + "：测试运行期看不到主产物，判据无法成立");
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains("declareByMod");
        }
    }

    @Test
    void theTwoArgumentSummaryIsTheSameSummaryWithoutAPlan() {
        List<String> two = new ArrayList<>();
        HostLauncher.reportAbandoned(LoadReport.empty(), two::add);
        List<String> three = new ArrayList<>();
        HostLauncher.reportAbandoned(LoadReport.empty(), Optional.empty(), three::add);

        assertEquals(gaveUpLines(three), gaveUpLines(two),
                "两参数版只是「没有被拒的制品、没有计划」那一档的镜像，不许成为第二条渲染路径");
    }

    private static List<String> gaveUpLines(List<String> lines) {
        return lines.stream().filter(line -> line.startsWith("gaveup")).toList();
    }

    private static List<String> summary(Optional<MixinPreflight.Plan> plan) {
        List<String> lines = new ArrayList<>();
        HostLauncher.reportAbandoned(LoadReport.empty(), plan, lines::add);
        return List.copyOf(lines);
    }

    /** 一个「有一条按条件适用被跳过」的预检计划：目标写成 intermediary 名，用来验摘要不带它上屏。 */
    private static MixinPreflight.Plan planWithOneConditionalSkip() {
        return new MixinPreflight.Plan(
                Map.of(),
                List.of(new MixinPreflight.OptionalMixinInapplicable(
                        "com/example/examplemod/mixin/ExampleMixin",
                        "net/minecraft/class_1921#method_1()V",
                        "examplemod",
                        new UmIr.Origin("fabric", "examplemod.mixins.json", "/mixins/0"),
                        "stage=CONFIG；" + MixinPreflight.Plan.CONDITIONAL_SKIP_MARKER + "：目标类不在制品与索引里")),
                List.of());
    }

    /** 读闸门表的数据行（跳过注释与表头注释行）。 */
    private static List<String[]> gateRows() throws IOException {
        List<String[]> rows = new ArrayList<>();
        for (String line : Files.readAllLines(GATE_TABLE, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            assertEquals(8, cells.length, "闸门表每行必须是 8 列（多一列少一列都说明表头与行不一致）: " + line);
            rows.add(cells);
        }
        return List.copyOf(rows);
    }
}
