package net.minecraftforge.internal;

import java.util.function.Supplier;
import net.minecraftforge.common.ForgeI18n;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.I18NParser;
import net.minecraftforge.fml.IBindingsProvider;
import net.minecraftforge.fml.config.IConfigEvent;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * Forge 侧的绑定（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类，按反编译源对齐）：
 * 总线供应者指向 {@link MinecraftForge#EVENT_BUS}，消息解析走 {@link ForgeI18n}，
 * 配置事件工厂给出 Loading/Reloading/Unloading 三个构造器。
 */
public class ForgeBindings implements IBindingsProvider {

    public Supplier<IEventBus> getForgeBusSupplier() {
        return () -> MinecraftForge.EVENT_BUS;
    }

    public Supplier<I18NParser> getMessageParser() {
        return () -> new I18NParser() {
            public String parseMessage(String i18nMessage, Object... args) {
                return ForgeI18n.parseMessage(i18nMessage, args);
            }

            public String stripControlCodes(String toStrip) {
                return ForgeI18n.stripControlCodes(toStrip);
            }
        };
    }

    public Supplier<IConfigEvent.ConfigConfig> getConfigConfiguration() {
        return () -> new IConfigEvent.ConfigConfig(ModConfigEvent.Loading::new,
                ModConfigEvent.Reloading::new, ModConfigEvent.Unloading::new);
    }
public static class LazyInit {
}
}
