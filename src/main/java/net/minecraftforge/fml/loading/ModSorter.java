package net.minecraftforge.fml.loading;

import java.util.List;

/**
 * 上游的模组文件拓扑排序（{@code net.minecraftforge:fmlloader:1.20.1-47.4.28}）。
 *
 * <p>上游 {@code sort(List<ModFile>, List<EarlyLoadingException.ExceptionData>)} 会把去重后的文件表按
 * 依赖前后关系排序，再交 {@link LoadingModList#of} 组装成加载列表。那条链只在 FML 自己的加载器里跑；
 * 本宿主的模组排序与加载列表由台账读（{@code LoadingModList.of} 同样是带码拒绝），所以这里按同一口径拒绝：
 * 调用方拿到的是「这条链不在本宿主运行」的码与理由，而不是一个空的/假的列表。
 */
public class ModSorter {

    private ModSorter() {
    }

    public static LoadingModList sort(List<?> mods, List<?> errors) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ModSorter.sort：本宿主不走 FML 的模组排序/加载列表链（LoadingModList.of 同样拒绝）");
    }
}
