package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.patch.ForgePatchMembers;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * ③ 静态成员补丁与 ④ 接口注入都只在**有人需要**时才动字节。
 *
 * <p>两条判据（本项目最贵的一类静默是「零需求也改原版字节」）：
 * <ul>
 *   <li>需求为空 ⇒ 表里一行都不选、目标类集合为空，字节一个都不碰（{@code assertSame}）；</li>
 *   <li>需求点名一个成员/接口 ⇒ 恰好那一行生效，其余行不进计划。</li>
 * </ul>
 * 接口注入的需求有两路（本次制品 + 加载器自己的垫片），这里只验「空需求」这条路——
 * 「加载器自己」那一路由 {@code UpstreamPatchDemand.ownCodeReferences()} 扫描，单测里没有稳定输入。
 */
class UpstreamDemandWiringTest {

    @Test
    void staticMemberPatchSelectsNoRowWithoutDemand() {
        assertTrue(ForgeVanillaPatchTable.entries().size() > 0, "前置：补丁表本身有行");
        assertTrue(ForgeVanillaPatchTable.entries(Set.of()).isEmpty(),
                "需求为空时一行都不许选：选了就会去补一个没人调用的成员，原版类字节因此变掉");
        assertTrue(new ForgePatchMembers(name -> null, Set.of()).targetClasses().isEmpty(),
                "目标类集合也要为空：StaticMemberPatch 按它决定要不要碰某个类的字节");
    }

    @Test
    void staticMemberPatchSelectsExactlyTheDemandedRow() {
        ForgeVanillaPatchTable.Entry row = ForgeVanillaPatchTable.entries().get(0);
        Set<String> demand = Set.of(row.targetClass() + "#" + row.members().get(0).name());
        assertTrue(ForgeVanillaPatchTable.entries(demand).size() == 1,
                "点名一个成员就只该选它那一行，实际选了 " + ForgeVanillaPatchTable.entries(demand).size() + " 行");
        assertTrue(ForgeVanillaPatchTable.entries(demand).get(0).targetClass().equals(row.targetClass()));
    }

    @Test
    void interfaceInjectionInjectsNothingWhenNothingIsReferenced() throws Exception {
        byte[] table = Files.readAllBytes(Path.of("src/main/resources", "dev", "unimute", "host",
                "forge-interface-injection.tsv"));
        Map<String, InterfaceInjection.Row> rows = InterfaceInjection.parse(table);
        assertTrue(rows.size() > 0, "前置：接口注入表本身有行");

        InterfaceInjection.install(rows);
        int dropped = InterfaceInjection.retainReferenced(name -> false);

        assertTrue(dropped == rows.size(),
                "没有任何引用时整张表都要丢，实际丢了 " + dropped + "/" + rows.size());
        for (String target : rows.keySet()) {
            if (!Files.exists(Path.of("libs", "minecraft-1.20.1-intermediary.jar"))) {
                continue;
            }
            byte[] before = hostClass(target);
            if (before == null) {
                continue;
            }
            assertSame(before, InterfaceInjection.apply(target, before, name -> true),
                    "没有任何引用时 " + target + " 一个字节都不许改（换超类同理）");
        }
    }

    private static byte[] hostClass(String internalName) throws Exception {
        try (var zip = new java.util.zip.ZipFile(Path.of("libs", "minecraft-1.20.1-intermediary.jar").toFile())) {
            var entry = zip.getEntry(internalName + ".class");
            if (entry == null) {
                return null;
            }
            try (var input = zip.getInputStream(entry)) {
                return input.readAllBytes();
            }
        }
    }
}
