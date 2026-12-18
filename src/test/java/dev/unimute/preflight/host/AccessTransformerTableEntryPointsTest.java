package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 两条选表入口必须选出**同一套**表：`--table <显式锚表>` 与 `--version <版本键>`（走映射库清单）。
 *
 * <p>为什么要这条：1.21.1 的 AT 承载面曾经出现「两个入口给两个数」——`--table` 那条装成套表、
 * 报 395/395；`--version` 那条只装了 `mojmap → intermediary` 一对，报 `TABLE_GAP=206`。
 * **两个数同时存在时，谁都能挑一个对外说**，这是本仓记过最多次的坏形态（数量看着对、性质全错）。
 *
 * <p>判据不是「两条路径都能跑」，而是**它们给出同一个答案**：同一条 SRG 成员名，两条入口必须翻到
 * 同一组 intermediary 名；拼写表在场与否也必须一致。挑 SRG 名做样本是刻意的——只有装上了
 * `srg → intermediary` 那一跳才翻得到它，这正是两条路径的分岔点。
 */
class AccessTransformerTableEntryPointsTest {

    private static final String VERSION = "1.21.1";
    private static final String ANCHOR = "libs/version-tables/maps-1.21.1/official-mojmap-intermediary-33d365d0.tiny";

    /** 一条只有 `srg → intermediary` 那一跳才翻得到的成员（1.21.1 的 AT 里就是这么写的）。 */
    private static final String SRG_OWNER = "net/minecraft/client/Minecraft";
    private static final String SRG_NAME = "f_90987_";

    @Test
    void bothTableEntryPointsAgreeOnTheSameArtifact() throws IOException {
        AccessTransformerSurfaceMain.TableChoice viaLibrary =
                AccessTransformerSurfaceMain.chooseTable(Map.of("version", List.of(VERSION)), VERSION);
        AccessTransformerSurfaceMain.TableChoice viaExplicit =
                AccessTransformerSurfaceMain.chooseTable(
                        Map.of("version", List.of(VERSION), "table", List.of(ANCHOR)), VERSION);

        // 比**身份**，不比文案：两边的措辞本来就不同（一条说「版本 1.21.1」，一条说「清单登记 + 命名空间」），
        // 那不是分叉；分叉是「选中的文件或字节不是同一份」。
        assertEquals(fileOf(viaLibrary.describe()), fileOf(viaExplicit.describe()),
                "两条入口选中的必须是同一个锚表文件：" + viaLibrary.describe() + " vs " + viaExplicit.describe());
        assertEquals(sha8Of(viaLibrary.describe()), sha8Of(viaExplicit.describe()),
                "两条入口选中的锚表字节必须同一份：" + viaLibrary.describe() + " vs " + viaExplicit.describe());
        assertEquals(viaLibrary.spelling().isPresent(), viaExplicit.spelling().isPresent(),
                "拼写表（mojmap → srg）在场与否必须一致：缺它时 m/f 描述符换算会静默走另一条路");

        AccessTransformerResolver.MemberKind kind = AccessTransformerResolver.MemberKind.FIELD;
        AccessTransformerResolver.MemberTarget fromLibrary =
                viaLibrary.resolver().resolveMember(SRG_OWNER, SRG_NAME, kind);
        AccessTransformerResolver.MemberTarget fromExplicit =
                viaExplicit.resolver().resolveMember(SRG_OWNER, SRG_NAME, kind);

        assertFalse(fromLibrary.names().isEmpty(),
                "样本 " + SRG_NAME + " 必须能翻到 intermediary：翻不到说明这条入口没装 srg→intermediary 那一跳"
                        + "（reason=" + fromLibrary.reason() + "）");
        assertEquals(fromExplicit, fromLibrary,
                "同一条 SRG 名在两条入口上必须解析成同一结果（名集合 / 是否存在 / 理由三项都要一致）");
    }

    /** 描述行里的文件名（到第一个全角括号为止）。 */
    private static String fileOf(String describe) {
        int cut = describe.indexOf('（');
        return (cut < 0 ? describe : describe.substring(0, cut)).trim();
    }

    /** 描述行里那串 sha 的前 8 位（两边的措辞不同，指纹必须相同）。 */
    private static String sha8Of(String describe) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("([0-9a-f]{8})").matcher(describe);
        return matcher.find() ? matcher.group(1) : "（描述行里没有指纹：无法比对）";
    }

    @Test
    void theVersionEntryPointRefusesInsteadOfReturningAPartialSet() throws IOException {
        // 不存在的版本：必须带码拒绝，不许「装多少算多少」地给一份看起来正常的读数。
        try {
            AccessTransformerSurfaceMain.chooseTable(Map.of("version", List.of("0.0-nonexistent")), "0.0-nonexistent");
        } catch (AccessTransformerSurfaceMain.Refused refused) {
            assertTrue(refused.code().equals("MAPPING_TABLE_ABSENT") || refused.code().startsWith("MAPPING_"),
                    "拒绝码要落在映射表这一族，实际：" + refused.code());
            return;
        }
        throw new AssertionError("不存在的版本必须拒绝，不许装出一份看起来正常的读数");
    }
}
