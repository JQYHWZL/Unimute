import java.nio.file.Path;
import java.nio.file.Paths;
import net.fabricmc.tinyremapper.InputTag;
import net.fabricmc.tinyremapper.NonClassCopyMode;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;
import net.fabricmc.tinyremapper.TinyUtils;

/**
 * 把一份混淆（official）客户端 jar 按 Tiny v2 映射表重映射到目标命名空间。
 *
 * <p>为什么单独写这么一个小类而不是在构建脚本里写内嵌 Java：
 * 生成脚本要能被人单独读懂、单独跑，失败信息也要能落在「哪一步」。用 JDK 的源码模式直接执行
 * （{@code java -cp <工具 classpath> RemapView.java <参数>…}），不产生 class 文件入库。
 *
 * <p>参数：{@code <tiny映射文件> <输入jar> <输出jar> <源命名空间> <目标命名空间>}
 */
public final class RemapView {

    private RemapView() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 5) {
            System.err.println("用法: RemapView <tiny映射> <输入jar> <输出jar> <源命名空间> <目标命名空间>");
            System.exit(2);
        }
        Path tinyFile = Paths.get(args[0]);
        Path input = Paths.get(args[1]);
        Path output = Paths.get(args[2]);
        String from = args[3];
        String to = args[4];

        var provider = TinyUtils.createTinyMappingProvider(tinyFile, from, to);
        TinyRemapper tiny = TinyRemapper.newRemapper()
                .withMappings(provider)
                // 上游 MC jar 在 mapped 命名空间下本身没有冲突；开着它只是为了不因为一两个
                // 私有桥方法命名冲突整包失败（与 Fabric 官方 loom 的做法一致）。
                .ignoreConflicts(true)
                .threads(2)
                .build();
        InputTag tag = tiny.createInputTag();
        try (OutputConsumerPath consumer = new OutputConsumerPath.Builder(output).build()) {
            tiny.readInputs(tag, input);
            consumer.addNonClassFiles(input, NonClassCopyMode.FIX_META_INF, tiny);
            tiny.apply(consumer, tag);
        } finally {
            tiny.finish();
        }
        System.out.println("REMAP_VIEW_OK out=" + output);
    }
}
