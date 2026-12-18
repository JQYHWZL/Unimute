package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 装配通道的认领台账：**只认 183 那一侧标成 {@code NOT_CARRIED} 且 nature 是两类补丁目标的行**，
 * 其余一行都不许多认；每行必须写清通道、走不到时的码与原因。
 *
 * <p>为什么「多认」和「少认」都要判：少认会让目标凭空消失，多认会让两侧条数永远对不上——
 * 而条数对齐正是这条通道唯一的硬判据。
 */
class PatchedMemberClaimLedgerTest {

    private static final String HEADER =
            "kind\tverdict\tcode\tnature\tsubject\tintermediary\twritten\torigin\treason";

    @Test
    void onlyPatchOnlyRowsAreClaimedAndTheyCarryChannelCodeAndWhy() {
        String surface = String.join("\n",
                HEADER,
                "x\tNOT_CARRIED\tACCESS_TRANSFORMER_TARGET_ABSENT\tPATCHED_ONLY_CLASS"
                        + "\tnet.minecraft.world.entity.npc.Zombie\tnet/minecraft/class_1642\t-\tcfg\treason-a",
                "x\tNOT_CARRIED\tACCESS_TRANSFORMER_TARGET_ABSENT\tPATCHED_ONLY_MEMBER"
                        + "\tnet.minecraft.world.item.ItemStack#field_8020\tnet/minecraft/class_1799\t-\tcfg\treason-b",
                // 以下两行都不归本台账：一条不是 NOT_CARRIED，一条 nature 不是补丁目标。
                "x\tCARRIED\t-\tMEMBER\tnet.minecraft.Foo#bar\tnet/minecraft/class_1\t-\tcfg\treason-c",
                "x\tNOT_CARRIED\tACCESS_TRANSFORMER_TARGET_ABSENT\tPRIVATE\tnet.minecraft.Baz"
                        + "\tnet/minecraft/class_2\t-\tcfg\treason-d");

        List<PatchedMemberClaimLedger.Claim> claims = PatchedMemberClaimLedger.claims(surface);

        assertEquals(2, claims.size(), "只该认领两类补丁目标，实得：" + claims);
        // 顺序口径由产品两处（claims / claimsFromLedger）同一条比较器定死：subject 升序。
        // 字符串比较在 "net.minecraft.world." 之后先看子包名：entity < item，所以 Zombie（类那一行）在前。
        assertEquals(PatchedMemberClaimLedger.CHANNEL_CLASS, claims.get(0).channel(),
                "按 subject 升序，net.minecraft.world.entity.npc.Zombie 排在 net.minecraft.world.item.ItemStack 前："
                        + claims);
        assertEquals(PatchedMemberClaimLedger.CHANNEL_MEMBER, claims.get(1).channel(), claims.get(1).toString());
        assertTrue(claims.stream().allMatch(claim ->
                        PatchedMemberClaimLedger.REACH_FAILURE_CODE.equals(claim.code())),
                "走不到时的码必须与装配器的拒绝码同一枚：" + claims);
        assertTrue(claims.stream().allMatch(claim -> claim.why().contains("补丁后才有")),
                "每一行都要写清为什么只能是装配通道的活：" + claims);
        assertFalse(claims.stream().anyMatch(claim -> claim.subject().contains("Foo")
                        || claim.subject().contains("Baz")),
                "不归这一档的行不许多认：" + claims);
    }

    @Test
    void theTsvKeepsSevenColumnsPerRow() {
        List<PatchedMemberClaimLedger.Claim> claims = PatchedMemberClaimLedger.claims(String.join("\n",
                HEADER,
                "x\tNOT_CARRIED\tC\tPATCHED_ONLY_MEMBER\tsubject#member\tnet/minecraft/class_1\t-\tcfg\tr"));
        String[] lines = PatchedMemberClaimLedger.tsv(claims).split("\n");

        assertEquals(2, lines.length, "表头 + 一条");
        for (String line : lines) {
            assertEquals(PatchedMemberClaimLedger.COLUMNS.size(), line.split("\t", -1).length,
                    "每一行的列数必须等于表头（表头对、行错位是这类产物最常见的坏法）：" + line);
        }
    }

    @Test
    void aShortRowIsRefusedInsteadOfBeingSkipped() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> PatchedMemberClaimLedger.claims(String.join("\n", HEADER, "x\tNOT_CARRIED\ttoo-short")));

        assertTrue(refused.getMessage().contains("列数不足"),
                "半份表不许静默跳过，否则「本来不用认领」与「我们读漏了」分不开：" + refused.getMessage());
    }

    @Test
    void theSameInputGivesTheSameLedgerTwice() {
        String surface = String.join("\n",
                HEADER,
                "x\tNOT_CARRIED\tC\tPATCHED_ONLY_MEMBER\tb#two\tnet/minecraft/class_2\t-\tcfg\tr2",
                "x\tNOT_CARRIED\tC\tPATCHED_ONLY_MEMBER\ta#one\tnet/minecraft/class_1\t-\tcfg\tr1");

        assertEquals(PatchedMemberClaimLedger.tsv(PatchedMemberClaimLedger.claims(surface)),
                PatchedMemberClaimLedger.tsv(PatchedMemberClaimLedger.claims(surface)),
                "同一输入两次运行的台账必须逐字节相同（顺序按 subject 升序）");
    }
}
