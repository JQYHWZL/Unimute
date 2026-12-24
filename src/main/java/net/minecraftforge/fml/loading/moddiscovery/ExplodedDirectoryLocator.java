package net.minecraftforge.fml.loading.moddiscovery;

import java.nio.file.Path;
import java.util.List;

/**
 * 展开目录形式模组的定位器（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.fml.loading.moddiscovery.ExplodedDirectoryLocator}）。
 *
 * <p>本文件只写上游嵌套 record {@code ExplodedMod}：模组 id + 组成这个模组的若干路径，纯数据。
 * 外层定位器逻辑由生成器线补齐。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class ExplodedDirectoryLocator {

    /** 上游 {@code ExplodedDirectoryLocator.ExplodedMod}（record）：一个展开目录模组的 id 与路径表。 */
    public record ExplodedMod(String modid, List<Path> paths) {
    }
}
