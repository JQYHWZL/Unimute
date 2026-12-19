package dev.unimute.contract;

import dev.unimute.compat.CompatContract;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 重生成两份**已入库**的机器可读产物：{@code contracts/compat.json} 与 {@code docs/refusal-codes.json}。
 *
 * <p>为什么需要一个 main 入口：这两件过去只能从测试里调到（{@code CompatContractTest} 与
 * {@code RefusalCodesExportTest} 各自调一次），于是「仓内产物过期」这条红只能靠跑测试发现——
 * 而测试在 CI 里要十几分钟。有了入口之后，{@code ./gradlew freezeCodegen} 一条命令就能把它们重出，
 * 且**幂等**（同一棵树上跑两遍逐字节相同）：两个产出都由表内容决定，不含时间戳与绝对路径。
 *
 * <p>它**不写**清单与锚文件——那是 {@code freezeContract} 的职责；本入口只产出被清单登记的那两个文件。
 */
public final class FreezeCodegenMain {

    private FreezeCodegenMain() {}

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args.length > 0 ? args[0] : ".").toAbsolutePath().normalize();
        CompatContract.write(root);
        Path refusal = root.resolve(RefusalCodesExport.PATH);
        Files.createDirectories(refusal.getParent());
        Files.writeString(refusal, RefusalCodesExport.json(), StandardCharsets.UTF_8);
        System.out.println("freezeCodegen: 已重出 contracts/compat.json 与 " + RefusalCodesExport.PATH);
    }
}
