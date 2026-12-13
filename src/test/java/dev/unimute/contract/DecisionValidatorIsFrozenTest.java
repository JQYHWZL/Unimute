package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 记录类型的**判据本体**（{@code decision/DecisionRecordValidator}）必须被冻结根看住。
 *
 * <p>为什么单独立一条：判据不在冻结根里，等于「闸门的实现可以被改而账上看不见」。今天已经因为
 * 「判据写好了但永不触发」抓到四次（AW 引擎 `reached` 零调用、缺口表某列恒 `ABSENT`、
 * `RENDER_PIPELINE_REPLACING` 去找 `provides`、成员投影的 `Multiple` 档），那类问题的修法正是
 * **把判据本身纳入账**——否则下一个人改一行校验逻辑，全仓没有一处会红。
 *
 * <p>两个方向：①它必须在清单里；②改它一个字节，清单哈希必须变（与夹具二进制那条同形）。
 */
class DecisionValidatorIsFrozenTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();
    private static final String VALIDATOR = "src/main/java/dev/unimute/decision/DecisionRecordValidator.java";

    @Test
    void theValidationCodeItselfIsRegisteredInTheManifest() throws IOException {
        Map<String, String> manifest = ContractFreezer.readManifest(REPOSITORY_ROOT);

        assertNotNull(
                manifest.get(VALIDATOR),
                "记录类型判据的本体必须在冻结清单里，否则它的改动不会进账: " + VALIDATOR);
        assertEquals(
                ContractFreezer.coveredByRoots(VALIDATOR),
                true,
                "它必须落在冻结根内（ROOTS 里逐个文件登记的那一类）: " + VALIDATOR);
    }

    @Test
    void oneChangedByteInTheValidatorChangesItsRecordedHash(@TempDir Path directory) throws IOException {
        Path validator = directory.resolve(VALIDATOR);
        Files.createDirectories(validator.getParent());
        byte[] original = "final class DecisionRecordValidator { }".getBytes(StandardCharsets.UTF_8);
        Files.write(validator, original);

        Map<String, String> before = ContractFreezer.hashTree(directory);
        assertTrue(before.containsKey(VALIDATOR), "判据本体必须进清单: " + before.keySet());

        byte[] mutated = original.clone();
        mutated[mutated.length - 1] ^= 0x01;
        Files.write(validator, mutated);

        Map<String, String> after = ContractFreezer.hashTree(directory);
        assertNotEquals(
                before.get(VALIDATOR),
                after.get(VALIDATOR),
                "改一个字节后清单哈希必须变——不变说明这类文件根本没被看住");
    }

    @Test
    void theRootsListNamesItExplicitly() {
        assertTrue(
                ContractFreezer.ROOTS.contains(VALIDATOR),
                () -> "ROOTS 必须逐个文件点名它（decision/ 目录下只有三个判据文件受冻，不是整目录）: "
                        + List.copyOf(ContractFreezer.ROOTS));
    }
}
