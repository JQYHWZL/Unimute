package net.fabricmc.loader.util;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.LanguageAdapterException;
import net.fabricmc.loader.api.ModContainer;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.util.DefaultLanguageAdapter}
 * （已弃用的旧包名版本）：与 {@link LanguageAdapter#getDefault()} 同一个适配器。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -c}——{@code INSTANCE} 静态常量、
 * 公开无参构造器、{@code create} 转发 {@code LanguageAdapter.getDefault().create(...)}。
 * 这里的转发与上游逐字同形：两处若各写一份工厂语义，第二次就分叉。
 *
 * <p>实现情况：三个成员全部实现；未实现成员：无。
 */
@Deprecated
public final class DefaultLanguageAdapter implements LanguageAdapter {

    public static final DefaultLanguageAdapter INSTANCE = new DefaultLanguageAdapter();

    public DefaultLanguageAdapter() {
    }

    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        return LanguageAdapter.getDefault().create(mod, value, type);
    }
}
