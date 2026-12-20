package com.example.mod;

import net.fabricmc.api.ModInitializer;
import net.minecraftforge.fml.ModList;

/**
 * 豪放写法样本：Fabric 制品（{@code fabric.mod.json}）的入口点里直接用了 Forge 的 API。
 *
 * <p>真实生态里这不是罕见形态——作者为了「一份代码两种加载器都能跑」在同一个类里两边都引用。
 * 我们的运行期<b>同时提供两侧垫片</b>，所以这种写法应当照常加载；「它按 Fabric 装载」不等于
 * 「它只能用 Fabric 的类」。相反口径（按描述符把另一侧的类拒掉）会把这类正常制品判死。
 */
public class BoldCrossLoaderMod implements ModInitializer {

    @Override
    public void onInitialize() {
        ModList.get().isLoaded("examplemod");
    }
}
