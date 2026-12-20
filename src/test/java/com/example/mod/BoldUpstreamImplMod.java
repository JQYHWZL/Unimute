package com.example.mod;

import net.fabricmc.api.ModInitializer;

/**
 * 豪放写法样本：入口点直接引用上游加载器的<b>内部实现</b>（{@code net.fabricmc.loader.impl.*}）。
 *
 * <p>上游从不对这棵包树承诺兼容，但真实模组照样这么写（尤其 Kotlin/前置库）。我们的判据只有一条：
 * 认不出的类引用是<b>我方视野</b>的问题，要么垫上、要么记一条带码的缺口并让制品继续加载，
 * 不许因为「它依赖了别人的内部实现」就整件拒绝——那不是我们该替模组做的判断。
 */
public class BoldUpstreamImplMod implements ModInitializer {

    @Override
    public void onInitialize() {
        probe();
    }

    private static void probe() {
        try {
            Class.forName("net.fabricmc.loader.impl.FabricLoaderImpl");
        } catch (ClassNotFoundException absent) {
            // 上游内部实现缺席是运行期事实，不是制品缺陷：这一段是模组自己的分支，不是我们的判据。
            return;
        }
    }
}
