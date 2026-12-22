package net.minecraftforge.client.extensions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * {@code IForgeMinecraft#getLocale} 背后的算式：{@code split("_", 2)} → {@code new Locale(lang[, country])}。
 *
 * <p>期望值来源是 Forge 打在 {@code LanguageManager} 上的补丁原文（不是我们的实现）：
 * {@code langSplit.length == 1 ? new Locale(langSplit[0]) : new Locale(langSplit[0], langSplit[1])}。
 * 这一条必须钉死，因为算错的后果是「日期/数字格式化按错的地区规则走」，玩家与模组都看不出是我们干的。
 */
class CompatLocaleTest {

    @Test
    void aCodeWithoutCountryIsJustTheLanguage() {
        assertEquals(Locale.ENGLISH, CompatLocale.of("en"),
                "只有语言码时就是那个语言，不带国家");
    }

    @Test
    void aCodeWithCountryKeepsBothParts() {
        assertEquals(Locale.US, CompatLocale.of("en_us"),
                "en_us 必须落成 en/US——少了国家码，地区化的格式规则会走错");
        assertEquals(new Locale("zh", "cn"), CompatLocale.of("zh_cn"),
                "zh_cn 同理（Locale 自己会把国家码规范成大写，构造器与上游同一个）");
    }

    @Test
    void onlyTheFirstUnderscoreSplits() {
        // split("_", 2) 的第二段**整段**是国家码：`en_us_extra` → language=en、country=`us_extra`
        // （Locale 构造器把国家码折成大写）。第一版写成 new Locale("en","us") 是错的期望值——
        // 那等于断言「再切一刀」，与上游相反。
        assertEquals(new Locale("en", "us_extra"), CompatLocale.of("en_us_extra"),
                "上游用的是 split(\"_\", 2)：第二个下划线之后仍属于国家码，不许再切一刀");
    }

    @Test
    void anAbsentCodeIsRefusedInsteadOfInventingALocale() {
        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> CompatLocale.of(null),
                "取不到语言码时不许编一个 Locale：那会让格式化静默走另一套规则");
        assertEquals(true, refused.getMessage().contains("getSelected"),
                "拒绝要说清是哪一次取值出了问题: " + refused.getMessage());
    }
}
