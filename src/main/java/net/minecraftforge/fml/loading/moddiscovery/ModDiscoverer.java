package net.minecraftforge.fml.loading.moddiscovery;

import java.util.Map;

/**
 * 上游的模组发现链（{@code net.minecraftforge:fmlloader:1.20.1-47.4.28}）。
 *
 * <p>上游从 ModLauncher 的 service 层加载 {@code IModLocator}/{@code IDependencyLocator}，
 * 扫候选、去重、校验后产 {@link ModValidator}。本宿主不走 FML 的发现链（模组来自 UMIR 台账与宿主自己的
 * 扫描），这条链在这里没有可用的 service 层与定位器实体，按既定口径带码拒绝，不返回空列表/假校验器。
 */
public class ModDiscoverer {

    public ModDiscoverer(Map<String, ?> arguments) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ModDiscoverer#<init>：本宿主不走 FML 的模组发现链（模组来自 UMIR 台账）");
    }

    public ModValidator discoverMods() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ModDiscoverer.discoverMods：本宿主不走 FML 的模组发现链（模组来自 UMIR 台账）");
    }
}
