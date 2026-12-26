package net.minecraftforge.client.extensions;

import dev.unimute.host.patch.ForgeInterfaceState;
import net.minecraft.class_304;
import net.minecraft.class_3675;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyMappingLookup;
import net.minecraftforge.client.settings.KeyModifier;

/**
 * {@code KeyMapping} 的扩展接口（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.extensions.IForgeKeyMapping}）。
 *
 * <p><b>用途</b>：这几个成员就是 Forge 加到原版 {@code class_304} 上的那一族
 * （{@code getKey}/{@code getKeyModifier}/{@code getKeyConflictContext}/{@code isActiveAndMatches}…）。
 * 我们宿主里 {@code class_304} 没有它们，所以模组要拿到这些能力，只能通过本接口的 {@code instanceof}。
 *
 * <p>上游原文（{@code forge-1.20.1-47.4.28-sources.jar}）逐条照抄：
 * {@code isActiveAndMatches} = 「不是 UNKNOWN_KEY 且等于 getKey() 且上下文生效且修饰键生效」；
 * {@code setToDefault} = {@code setKeyModifierAndCode(getDefaultKeyModifier(), getDefaultKey())}；
 * {@code isConflictContextAndModifierActive} = 「上下文生效且修饰键生效」。
 *
 * <p><b>六个上游抽象成员的兜底</b>：上游把它们实现在补丁后的 {@code KeyMapping} 字段上
 * （{@code keyConflictContext}/{@code keyModifier}/keyModifierDefault 三个字段，构造期初值分别是
 * {@code KeyConflictContext.UNIVERSAL}、{@code KeyModifier.NONE}、{@code KeyModifier.NONE}）。
 * 本宿主没有那三个字段，所以 {@code default} 按实例身份把状态挂在
 * {@link dev.unimute.host.patch.ForgeInterfaceState} 上，初值取上游构造器那一份；
 * {@code getKey()} 读原版私有字段 {@code field_1655}；{@code setKeyModifierAndCode} 逐条照上游字节码。
 */
public interface IForgeKeyMapping {

    /**
     * 上游 {@code KeyMapping#getKey()}：读当前生效的键码。原版 {@code class_304} 只有
     * {@code method_1429()}（{@code getDefaultKey}，读的是另一个字段 {@code field_1654}），
     * 所以这里读原版那个私有字段 {@code field_1655}（Forge 的 {@code getKey()} 字节码就是 {@code getfield f_90816_}）。
     */
    default class_3675.class_306 getKey() {
        return (class_3675.class_306) ForgeInterfaceState.fieldValue(this, "field_1655");
    }

    default boolean isActiveAndMatches(class_3675.class_306 keyCode) {
        return keyCode != class_3675.field_16237
                && keyCode.equals(getKey())
                && getKeyConflictContext().isActive()
                && getKeyModifier().isActive(getKeyConflictContext());
    }

    default void setToDefault() {
        setKeyModifierAndCode(getDefaultKeyModifier(), ((class_304) this).method_1429());
    }

    /**
     * 上游 {@code KeyMapping#setKeyConflictContext}：把参数写进实例字段。
     * 本宿主没有 Forge 补在原版类上的 {@code keyConflictContext} 字段，按实例身份记在状态表里。
     */
    default void setKeyConflictContext(IKeyConflictContext keyConflictContext) {
        ForgeInterfaceState.set(this, "keymapping.conflictContext", keyConflictContext);
    }

    /** 上游构造器给的初值是 {@link KeyConflictContext#UNIVERSAL}。 */
    default IKeyConflictContext getKeyConflictContext() {
        return ForgeInterfaceState.get(this, "keymapping.conflictContext", KeyConflictContext.UNIVERSAL);
    }

    /** 上游构造器给的初值是 {@link KeyModifier#NONE}。 */
    default KeyModifier getDefaultKeyModifier() {
        return ForgeInterfaceState.get(this, "keymapping.defaultModifier", KeyModifier.NONE);
    }

    /** 上游构造器给的初值是 {@link KeyModifier#NONE}。 */
    default KeyModifier getKeyModifier() {
        return ForgeInterfaceState.get(this, "keymapping.modifier", KeyModifier.NONE);
    }

    /**
     * 上游 {@code KeyMapping#setKeyModifierAndCode}（client jar 反汇编偏移 0–59）逐条照抄：
     * 先从查找表移除本实例；{@code keyModifier == null} 时取当前键码自带的修饰键；修饰键为空、
     * 键码为 UNKNOWN 或本身是修饰键时折成 {@code NONE}；写回键码与修饰键，再放回查找表。
     */
    default void setKeyModifierAndCode(KeyModifier keyModifier, class_3675.class_306 keyCode) {
        KeyMappingLookup lookup = new KeyMappingLookup();
        lookup.remove((class_304) this);
        KeyModifier modifier = keyModifier;
        if (modifier == null) {
            modifier = KeyModifier.getModifier(getKey());
        }
        if (modifier == null || keyCode == class_3675.field_16237 || KeyModifier.isKeyCodeModifier(keyCode)) {
            modifier = KeyModifier.NONE;
        }
        ((class_304) this).method_1422(keyCode);
        ForgeInterfaceState.set(this, "keymapping.modifier", modifier);
        lookup.put(keyCode, (class_304) this);
    }

    default boolean isConflictContextAndModifierActive() {
        return getKeyConflictContext().isActive() && getKeyModifier().isActive(getKeyConflictContext());
    }

    /**
     * 上游：两边上下文互相冲突、且一方的修饰键匹配另一方的键码时算冲突
     * （universal jar 反汇编：两次 {@code conflicts} 任一为真，且
     * {@code this.modifier.matches(other.key)} 或 {@code other.modifier.matches(this.key)}）。
     */
    default boolean hasKeyModifierConflict(class_304 other) {
        IForgeKeyMapping otherMapping = (IForgeKeyMapping) (Object) other;
        return (getKeyConflictContext().conflicts(otherMapping.getKeyConflictContext())
                        || otherMapping.getKeyConflictContext().conflicts(getKeyConflictContext()))
                && (getKeyModifier().matches(otherMapping.getKey())
                        || otherMapping.getKeyModifier().matches(getKey()));
    }
}
