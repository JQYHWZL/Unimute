// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/settings/KeyModifier.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.settings;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
/**
 * NeoForge 1.21.1 按键修饰键枚举垫片。
 *
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.client.settings.KeyModifier —— valueFromString(String) 对 valueOf 抛出的 NullPointerException / IllegalArgumentException 捕获后返回 NONE（模组按键配置里出现空值或未知修饰键名时按「无修饰键」解析，不抛异常中断配置加载），catch 块非空返回 NONE 即上游原写法。
 */
public enum KeyModifier {
    CONTROL {
        private static final net.minecraft.class_3675.class_306[] KEYS = new net.minecraft.class_3675.class_306[] {
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_LEFT_CONTROL),
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_RIGHT_CONTROL)
        };
        private static final net.minecraft.class_3675.class_306[] OSX_KEYS = new net.minecraft.class_3675.class_306[] {
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_LEFT_SUPER),
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_RIGHT_SUPER)
        };

        @Override
        public boolean matches(net.minecraft.class_3675.class_306 key) {
            int keyCode = key.method_1444();
            if (net.minecraft.class_310.field_1703) {
                return keyCode == GLFW.GLFW_KEY_LEFT_SUPER || keyCode == GLFW.GLFW_KEY_RIGHT_SUPER;
            } else {
                return keyCode == GLFW.GLFW_KEY_LEFT_CONTROL || keyCode == GLFW.GLFW_KEY_RIGHT_CONTROL;
            }
        }

        @Override
        public boolean isActive( IKeyConflictContext conflictContext) {
            return net.minecraft.class_437.method_25441();
        }

        @Override
        public net.minecraft.class_2561 getCombinedName(net.minecraft.class_3675.class_306 key, Supplier<net.minecraft.class_2561> defaultLogic) {
            String localizationFormatKey = net.minecraft.class_310.field_1703 ? "neoforge.controlsgui.control.mac" : "neoforge.controlsgui.control";
            return net.minecraft.class_2561.method_43469(localizationFormatKey, defaultLogic.get());
        }

        @Override
        public net.minecraft.class_3675.class_306[] codes() {
            return net.minecraft.class_310.field_1703 ? OSX_KEYS : KEYS;
        }
    },
    SHIFT {
        private static final net.minecraft.class_3675.class_306[] KEYS = new net.minecraft.class_3675.class_306[] {
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_LEFT_SHIFT),
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_RIGHT_SHIFT)
        };

        @Override
        public boolean matches(net.minecraft.class_3675.class_306 key) {
            return key.method_1444() == GLFW.GLFW_KEY_LEFT_SHIFT || key.method_1444() == GLFW.GLFW_KEY_RIGHT_SHIFT;
        }

        @Override
        public boolean isActive( IKeyConflictContext conflictContext) {
            return net.minecraft.class_437.method_25442();
        }

        @Override
        public net.minecraft.class_2561 getCombinedName(net.minecraft.class_3675.class_306 key, Supplier<net.minecraft.class_2561> defaultLogic) {
            return net.minecraft.class_2561.method_43469("neoforge.controlsgui.shift", defaultLogic.get());
        }

        @Override
        public net.minecraft.class_3675.class_306[] codes() {
            return KEYS;
        }
    },
    ALT {
        private static final net.minecraft.class_3675.class_306[] KEYS = new net.minecraft.class_3675.class_306[] {
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_LEFT_ALT),
                net.minecraft.class_3675.class_307.field_1668.method_1447(GLFW.GLFW_KEY_RIGHT_ALT)
        };

        @Override
        public boolean matches(net.minecraft.class_3675.class_306 key) {
            return key.method_1444() == GLFW.GLFW_KEY_LEFT_ALT || key.method_1444() == GLFW.GLFW_KEY_RIGHT_ALT;
        }

        @Override
        public boolean isActive( IKeyConflictContext conflictContext) {
            return net.minecraft.class_437.method_25443();
        }

        @Override
        public net.minecraft.class_2561 getCombinedName(net.minecraft.class_3675.class_306 keyCode, Supplier<net.minecraft.class_2561> defaultLogic) {
            return net.minecraft.class_2561.method_43469("neoforge.controlsgui.alt", defaultLogic.get());
        }

        @Override
        public net.minecraft.class_3675.class_306[] codes() {
            return KEYS;
        }
    },
    NONE {
        private static final net.minecraft.class_3675.class_306[] KEYS = new net.minecraft.class_3675.class_306[0];

        @Override
        public boolean matches(net.minecraft.class_3675.class_306 key) {
            return false;
        }

        @Override
        public boolean isActive( IKeyConflictContext conflictContext) {
            if (conflictContext != null && !conflictContext.conflicts(KeyConflictContext.IN_GAME)) {
                for (KeyModifier keyModifier : MODIFIER_VALUES) {
                    if (keyModifier.isActive(conflictContext)) {
                        return false;
                    }
                }
            }
            return true;
        }

        @Override
        public net.minecraft.class_2561 getCombinedName(net.minecraft.class_3675.class_306 key, Supplier<net.minecraft.class_2561> defaultLogic) {
            return defaultLogic.get();
        }

        @Override
        public net.minecraft.class_3675.class_306[] codes() {
            return KEYS;
        }
    };

    public static final KeyModifier[] MODIFIER_VALUES = { SHIFT, CONTROL, ALT };

    
    @Deprecated(forRemoval = true, since = "1.21.4")
    public static KeyModifier getActiveModifier() {
        for (KeyModifier keyModifier : MODIFIER_VALUES) {
            if (keyModifier.isActive(null)) {
                return keyModifier;
            }
        }
        return NONE;
    }

    public static List<KeyModifier> getActiveModifiers() {
        List<KeyModifier> modifiers = new ArrayList<>();
        for (KeyModifier keyModifier : MODIFIER_VALUES) {
            if (keyModifier.isActive(null)) {
                modifiers.add(keyModifier);
            }
        }
        return modifiers;
    }

    public static KeyModifier getKeyModifier(net.minecraft.class_3675.class_306 key) {
        for (KeyModifier keyModifier : MODIFIER_VALUES) {
            if (keyModifier.matches(key)) {
                return keyModifier;
            }
        }
        return NONE;
    }

    public static boolean isKeyCodeModifier(net.minecraft.class_3675.class_306 key) {
        return getKeyModifier(key) != NONE;
    }

    public static KeyModifier valueFromString(String stringValue) {
        try {
            return valueOf(stringValue);
        } catch (NullPointerException | IllegalArgumentException ignored) {
            return NONE;
        }
    }

    public abstract boolean matches(net.minecraft.class_3675.class_306 key);

    public abstract boolean isActive( IKeyConflictContext conflictContext);

    public abstract net.minecraft.class_2561 getCombinedName(net.minecraft.class_3675.class_306 key, Supplier<net.minecraft.class_2561> defaultLogic);

    public net.minecraft.class_3675.class_306[] codes() {
        return null;
    }
}
