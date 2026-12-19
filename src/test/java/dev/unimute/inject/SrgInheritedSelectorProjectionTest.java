package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.preflight.host.HostSrgMappings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * SRG 选择器**声明在父类**时，描述符不许被接两遍。
 *
 * <p>为什么会有第二遍：{@code srgMember} 最后那一步（父类声明）拿的是
 * {@code officialCandidates(...)} 的返回值——那个返回值按契约已经是 {@code 名字+描述符}（{@code tick()V}），
 * 而代码在它后面又 {@code + suffix} 接了一次请求里的描述符，于是得到 {@code tick()V()V}。
 * 落点因此不存在：**不崩，但注入报「成员不存在」——又一次把我们的缺陷记成模组的缺陷**。
 *
 * <p>夹具形态：tsrg2 里方法行挂在**声明者**（{@code test/host/Parent}）那一行，请求给的是**子类**
 * （{@code test/host/Child}，只有类行、没有成员行）——这正是「继承来的成员」在表里的样子。
 */
class SrgInheritedSelectorProjectionTest {

    private static final String PARENT = "test/host/Parent";

    private static final String CHILD = "test/host/Child";

    private static TargetNameTranslation projection(Path directory) throws IOException {
        String tsrg = "tsrg2 obf srg\n"
                + PARENT + ' ' + PARENT + '\n'
                + "\tm_1_ ()V tick\n"
                + CHILD + ' ' + CHILD + '\n';
        Path table = directory.resolve("srg.tsrg");
        Files.writeString(table, tsrg, StandardCharsets.UTF_8);
        return new SrgMemberProjection(HostSrgMappings.fromTsrg(table));
    }

    @Test
    void selectorDeclaredOnAParentKeepsExactlyOneDescriptor(@TempDir Path directory) throws IOException {
        TargetNameTranslation translation = projection(directory);

        assertEquals(
                Optional.of("tick()V"),
                translation.translateMember("example.mixin.Invoker", CHILD, "m_1_()V"),
                "父类声明走的是「全表唯一候选」那一路；它返回的已经是「名字+描述符」，再接一次就变成 tick()V()V");
    }

    @Test
    void selectorOnTheDeclaringClassItselfIsUnaffected(@TempDir Path directory) throws IOException {
        TargetNameTranslation translation = projection(directory);

        assertEquals(
                Optional.of("tick()V"),
                translation.translateMember("example.mixin.Invoker", PARENT, "m_1_()V"),
                "声明者自己那一行是精确命中，走不到「全表候选」那一路；两条路径必须给出同一个形态");
    }
}
