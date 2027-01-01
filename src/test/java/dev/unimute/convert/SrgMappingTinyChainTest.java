package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 两表合成链：{@code mojmap-srg-*.tiny} + {@code srg-intermediary-*.tiny}。
 *
 * <h2>它为什么存在</h2>
 *
 * <p>Forge 制品的 refmap 写的是 {@code L<mojmap 类>;<SRG 成员>}（实测原文：
 * {@code Lnet/minecraft/client/Options;f_92062_:Z}）。TSRG（{@code srg_to_official}）要另外从 MCP 的
 * {@code mcp_config} 取，评测环境与玩家机器上通常没有；这两张 tiny 是随仓带的，本来就在 {@code libs/maps/}。
 *
 * <p>四类用例，每类都问「该放的放了吗、该拒的拒了吗」：
 *
 * <ol>
 *   <li>字段与方法的正常投影（方法描述符里的类名必须翻成 intermediary）；
 *   <li>SRG 名声明在另一个类上时，按全局唯一回退认它（继承成员常写在目标类上）；类不在第一张表里仍是查不到；
 *   <li>两张表都查不到 ⇒ 拒（查不到就是查不到，交给调用方记缺口）；
 *   <li>两张表的命名空间不对 ⇒ 抛（拿错表查会整批查空，而看起来完全正常）。
 * </ol>
 */
class SrgMappingTinyChainTest {

    private static final String MOJMAP_SRG = String.join("\n",
            "tiny\t2\t0\tmojmap\tsrg",
            "c\tnet/minecraft/client/Options\tnet/minecraft/src/C_3401_",
            "\tf\tZ\thideGui\tf_92062_",
            "\tm\t(Lnet/minecraft/world/entity/Entity;)V\ttick\tm_5773_",
            "c\tnet/minecraft/world/entity/Entity\tnet/minecraft/src/C_1193_",
            "\tm\t()V\tkill\tm_6075_");

    private static final String SRG_INTERMEDIARY = String.join("\n",
            "tiny\t2\t0\tsrg\tintermediary",
            "c\tnet/minecraft/src/C_3401_\tnet/minecraft/class_3469",
            "\tf\tZ\tf_92062_\tfield_1842",
            "\tm\t(Lnet/minecraft/src/C_1193_;)V\tm_5773_\tmethod_5773",
            "c\tnet/minecraft/src/C_1193_\tnet/minecraft/class_1297",
            "\tm\t()V\tm_6075_\tmethod_15401");

    @Test
    void fieldAndMethodProjectIntoTheRuntimeNamespace(@TempDir Path directory) throws IOException {
        SrgMapping mapping = chain(directory);

        assertEquals(
                Optional.of("field_1842:Z"),
                mapping.projectMember("net.minecraft.client.Options", "f_92062_:Z"),
                "字段：SRG 名要换成 intermediary 名，描述符后缀原样保留");
        assertEquals(
                Optional.of("method_5773(Lnet/minecraft/class_1297;)V"),
                mapping.projectMember("net.minecraft.client.Options", "m_5773_(Lnet/minecraft/world/entity/Entity;)V"),
                "方法：描述符里的类名也要从 srg 翻到 intermediary，否则索引按 name+descriptor 查不中");
        assertEquals(
                Optional.of("field_1842:Z"),
                mapping.projectMember("net.minecraft.client.Options", "f_92062_F"),
                "MCP 的「SRG + 类型后缀」写法（f_92940_F）要先剥后缀再查");
    }

    @Test
    void inheritedMemberIsResolvedByItsGloballyUniqueSrgName(@TempDir Path directory) throws IOException {
        SrgMapping mapping = chain(directory);

        assertEquals(
                Optional.of("method_15401()V"),
                mapping.projectMember("net.minecraft.world.entity.Entity", "m_6075_()V"),
                "正例：这个 SRG 名在第一张表里就属于 Entity");
        assertEquals(
                Optional.of("method_15401()V"),
                mapping.projectMember("net.minecraft.client.Options", "m_6075_()V"),
                "继承形态：目标类写的是继承者、SRG 名声明在另一个类上；SRG 名全局唯一，回退认它");
    }

    @Test
    void unknownSrgNameStaysUnknown(@TempDir Path directory) throws IOException {
        SrgMapping mapping = chain(directory);

        assertFalse(
                mapping.projectMember("net.minecraft.client.Options", "f_99999_:Z").isPresent(),
                "两张表都没有这个名字：查不到不等于不存在，返回空让调用方如实记缺口");
        assertFalse(
                mapping.projectMember("net.minecraft.client.NotAClass", "f_92062_:Z").isPresent(),
                "类不在表里同样是查不到，不许按名字单独命中");
    }

    /**
     * 真实的 {m_6973_} 在 46 个类上各有一行（{@code HumanoidModel} 的 {@code setupAnim} 与它的所有子类），
     * {m_5874_} 在 16 个类上各有一行。只按 SRG 名全局查会得到多个候选并放弃，于是这些 refmap 条目全部
     * 投影不到——即便目标类自己的那一行就在表里。按 owner 查才落在目标类自己声明（或重载）的那一条上。
     */
    private static final String MOJMAP_SRG_SHARED_NAME = String.join("\n",
            "tiny\t2\t0\tmojmap\tsrg",
            "c\tnet/minecraft/client/model/HumanoidModel\tnet/minecraft/src/C_3829_",
            "\tm\t(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V\tsetupAnim\tm_6973_",
            "\tm\t(Lnet/minecraft/world/entity/Entity;FFFFF)V\tsetupAnim\tm_6973_",
            "c\tnet/minecraft/client/model/ZombieModel\tnet/minecraft/src/C_1000_",
            "\tm\t(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V\tsetupAnim\tm_6973_",
            "c\tnet/minecraft/world/entity/LivingEntity\tnet/minecraft/src/C_524_",
            "c\tnet/minecraft/world/entity/Entity\tnet/minecraft/src/C_900_");

    private static final String SRG_INTERMEDIARY_SHARED_NAME = String.join("\n",
            "tiny\t2\t0\tsrg\tintermediary",
            "c\tnet/minecraft/src/C_3829_\tnet/minecraft/class_572",
            "\tm\t(Lnet/minecraft/src/C_524_;FFFFF)V\tm_6973_\tmethod_17087",
            "\tm\t(Lnet/minecraft/src/C_900_;FFFFF)V\tm_6973_\tmethod_17088",
            "c\tnet/minecraft/src/C_1000_\tnet/minecraft/class_1001",
            "\tm\t(Lnet/minecraft/src/C_524_;FFFFF)V\tm_6973_\tmethod_99999",
            "c\tnet/minecraft/src/C_524_\tnet/minecraft/class_1309",
            "c\tnet/minecraft/src/C_900_\tnet/minecraft/class_9000");

    @Test
    void srgNameSharedAcrossOwnersResolvesThroughTheTargetClass(@TempDir Path directory) throws IOException {
        Path mojmapSrg = write(directory, "mojmap-srg-shared.tiny", MOJMAP_SRG_SHARED_NAME);
        Path srgIntermediary = write(directory, "srg-intermediary-shared.tiny", SRG_INTERMEDIARY_SHARED_NAME);
        SrgMapping mapping = SrgMapping.parseTinyChain(mojmapSrg, srgIntermediary);
        String living = "(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V";
        String entity = "(Lnet/minecraft/world/entity/Entity;FFFFF)V";

        assertEquals(
                Optional.of("method_17087(Lnet/minecraft/class_1309;FFFFF)V"),
                mapping.projectMember("net/minecraft/client/model/HumanoidModel", "m_6973_" + living),
                "同名 SRG 有多个 owner 时，必须按目标类自己的行消歧（不能因全局多于一条就放弃）");
        assertEquals(
                Optional.of("method_17088(Lnet/minecraft/class_9000;FFFFF)V"),
                mapping.projectMember("net/minecraft/client/model/HumanoidModel", "m_6973_" + entity),
                "同一个 owner 名下同名重载也必须能按描述符（先换成 srg 拼写）精确落到对应那一条");
        assertEquals(
                Optional.of("method_99999(Lnet/minecraft/class_1309;FFFFF)V"),
                mapping.projectMember("net/minecraft/client/model/ZombieModel", "m_6973_" + living),
                "另一个 owner 指向它自己的 intermediary 名，不能串到 HumanoidModel 那一条");
    }

    @Test
    void tablesWithWrongNamespacesAreRejected(@TempDir Path directory) throws IOException {
        Path swapped = directory.resolve("swapped.tiny");
        Files.writeString(swapped, String.join("\n",
                "tiny\t2\t0\tmojmap\tintermediary",
                "c\tnet/minecraft/src/C_1193_\tnet/minecraft/class_1297"), StandardCharsets.UTF_8);
        Path mojmapSrg = write(directory, "mojmap-srg-test.tiny", MOJMAP_SRG);

        IOException refused = assertThrows(
                IOException.class,
                () -> SrgMapping.parseTinyChain(mojmapSrg, swapped),
                "把 srg→intermediary 那张当 srg 侧的表喂进来，必须当场拒：查空却看起来正常是最难查的一种坏");
        assertTrue(
                refused.getMessage().contains("命名空间"),
                () -> "拒绝理由要点名命名空间不对，实际: " + refused.getMessage());
        assertTrue(chain(directory).projectMember("net.minecraft.client.Options", "f_92062_:Z").isPresent(),
                "反向自证：同一份夹具在命名空间正确时确实投影得出来");
    }

    /**
     * 同名桥的材料：{@code accept = m_6411_} 在两个命名空间里同名（intermediary 里仍叫 {@code accept}），
     * 于是 yarn 的 tiny 只在接口 {@code FormattedCharSink} 上写一行 {@code accept accept}、覆写类
     * {@code Font$StringRenderOutput} 上不写行；{@code srg-intermediary} 按「混淆名 + 描述符」联结时
     * 那条接口行对不上，整条 {@code m_6411_} 缺席（真表里是 {@code skipped.member.no.intermediary.name}）。
     */
    private static final String MOJMAP_SRG_IDENTITY = String.join("\n",
            "tiny\t2\t0\tmojmap\tsrg",
            "c\tnet/minecraft/util/FormattedCharSink\tnet/minecraft/src/C_179_",
            "\tm\t(ILnet/minecraft/network/chat/Style;I)Z\taccept\tm_6411_",
            "c\tnet/minecraft/client/gui/Font$StringRenderOutput\tnet/minecraft/src/C_3429_$C_3430_",
            "\tm\t(ILnet/minecraft/network/chat/Style;I)Z\taccept\tm_6411_",
            "\tm\t(IF)F\tfinish\tm_27531_",
            "c\tnet/minecraft/client/Gui\tnet/minecraft/src/C_400_");

    private static final String SRG_INTERMEDIARY_IDENTITY = String.join("\n",
            "tiny\t2\t0\tsrg\tintermediary",
            "c\tnet/minecraft/src/C_3429_$C_3430_\tnet/minecraft/class_327$class_5232",
            "\tm\t(IF)F\tm_27531_\tmethod_27531",
            "c\tnet/minecraft/src/C_179_\tnet/minecraft/class_5224",
            "c\tnet/minecraft/src/C_400_\tnet/minecraft/class_400");

    private static final String MOJMAP_INTERMEDIARY_IDENTITY = String.join("\n",
            "tiny\t2\t0\tmojmap\tintermediary",
            "c\tnet/minecraft/client/gui/Font$StringRenderOutput\tnet/minecraft/class_327$class_5232",
            "\tm\t(IF)F\tfinish\tmethod_27531",
            "c\tnet/minecraft/util/FormattedCharSink\tnet/minecraft/class_5224",
            "c\tnet/minecraft/network/chat/Style\tnet/minecraft/class_2583",
            "c\tnet/minecraft/client/Gui\tnet/minecraft/class_400");

    private static final String YARN_INTERMEDIARY_IDENTITY = String.join("\n",
            "tiny\t2\t0\tintermediary\tnamed",
            "c\tnet/minecraft/class_5224\tnet/minecraft/text/CharacterVisitor",
            "\tm\t(ILnet/minecraft/class_2583;I)Z\taccept\taccept",
            "c\tnet/minecraft/class_327$class_5232\tnet/minecraft/client/font/TextRenderer$Drawer",
            "\tm\t(IF)F\tmethod_27531\tdrawLayer");

    @Test
    void memberWhoseIntermediaryNameEqualsItsOwnIsBridgedThroughYarn(@TempDir Path directory) throws IOException {
        String accept = "(ILnet/minecraft/network/chat/Style;I)Z";
        SrgMapping withoutBridge = SrgMapping.parseTinyChain(
                write(directory, "mojmap-srg-id.tiny", MOJMAP_SRG_IDENTITY),
                write(directory, "srg-intermediary-id.tiny", SRG_INTERMEDIARY_IDENTITY));
        assertFalse(
                withoutBridge.projectMember("net/minecraft/client/gui/Font$StringRenderOutput", "m_6411_" + accept)
                        .isPresent(),
                "反例自证：只有两表时这条确实投影不到（srg-intermediary 整条 m_6411_ 缺席）——夹具复现了缺口本身");
        SrgMapping mapping = bridged(directory);
        assertEquals(
                Optional.of("accept(ILnet/minecraft/class_2583;I)Z"),
                mapping.projectMember("net/minecraft/client/gui/Font$StringRenderOutput", "m_6411_" + accept),
                "覆写类自己没有 yarn 行，接口类 FormattedCharSink 上的 accept accept 行给出同名桥，"
                        + "描述符按 mojmap→intermediary 类表翻成 intermediary");
        assertEquals(
                Optional.of("accept(ILnet/minecraft/class_2583;I)Z"),
                mapping.projectMember("net/minecraft/util/FormattedCharSink", "m_6411_" + accept),
                "接口类自己那条同样成立");
        assertEquals(
                Optional.of("method_27531(IF)F"),
                mapping.projectMember("net/minecraft/client/gui/Font$StringRenderOutput", "m_27531_(IF)F"),
                "对照：srg-intermediary 里真有的行仍走上游表那条路，不经过桥");
        assertFalse(
                mapping.projectMember("net/minecraft/client/Gui", "m_6411_" + accept).isPresent(),
                "owner 不在这个 SRG 名的 mojmap 行里（不是它的声明类/覆写类）不许借桥认领");
    }

    @Test
    void bridgeDoesNotGuessWhenYarnGivesTwoNames(@TempDir Path directory) throws IOException {
        String accept = "(ILnet/minecraft/network/chat/Style;I)Z";
        String doubled = String.join("\n",
                "tiny\t2\t0\tintermediary\tnamed",
                "c\tnet/minecraft/class_5224\tnet/minecraft/text/CharacterVisitor",
                "\tm\t" + "(ILnet/minecraft/class_2583;I)Z" + "\taccept\taccept",
                "\tm\t" + "(ILnet/minecraft/class_2583;I)Z" + "\tmethod_9999\taccept");
        SrgMapping mapping = SrgMapping.parseTinyChainWithIdentityBridge(
                write(directory, "mojmap-srg-id.tiny", MOJMAP_SRG_IDENTITY),
                write(directory, "srg-intermediary-id.tiny", SRG_INTERMEDIARY_IDENTITY),
                write(directory, "mojmap-intermediary-id.tiny", MOJMAP_INTERMEDIARY_IDENTITY),
                write(directory, "yarn-intermediary-id-ambiguous.tiny", doubled));
        assertFalse(
                mapping.projectMember("net/minecraft/client/gui/Font$StringRenderOutput", "m_6411_" + accept)
                        .isPresent(),
                "yarn 表在同名同描述符下给出两个 intermediary 名：桥不猜，交回调用方照旧记缺口");
    }

    @Test
    void bareCandidatesIncludeMembersOnlyTheBridgeCanName(@TempDir Path directory) throws IOException {
        SrgMapping.BareLookup lookup = bridged(directory).projectBareCandidates("m_6411_");
        assertTrue(lookup instanceof SrgMapping.BareLookup.Candidates,
                () -> "桥开的裸名查询应给出候选而不是 NotInTable，实际: " + lookup);
        assertEquals(
                java.util.List.of("accept(ILnet/minecraft/class_2583;I)Z"),
                ((SrgMapping.BareLookup.Candidates) lookup).members(),
                "两条 mojmap 行（接口 + 覆写）给出同一个答案，去重后只剩一条");
    }

    private static SrgMapping bridged(Path directory) throws IOException {
        return SrgMapping.parseTinyChainWithIdentityBridge(
                write(directory, "mojmap-srg-id.tiny", MOJMAP_SRG_IDENTITY),
                write(directory, "srg-intermediary-id.tiny", SRG_INTERMEDIARY_IDENTITY),
                write(directory, "mojmap-intermediary-id.tiny", MOJMAP_INTERMEDIARY_IDENTITY),
                write(directory, "yarn-intermediary-id.tiny", YARN_INTERMEDIARY_IDENTITY));
    }

    private static SrgMapping chain(Path directory) throws IOException {
        Path mojmapSrg = write(directory, "mojmap-srg-test.tiny", MOJMAP_SRG);
        Path srgIntermediary = write(directory, "srg-intermediary-test.tiny", SRG_INTERMEDIARY);
        return SrgMapping.parseTinyChain(mojmapSrg, srgIntermediary);
    }

    private static Path write(Path directory, String name, String content) throws IOException {
        Path file = directory.resolve(name);
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

}
