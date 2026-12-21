package net.minecraftforge.fml.loading;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import net.minecraftforge.forgespi.language.IConfigurable;
import org.junit.jupiter.api.Test;

/**
 * {@code ModInfo} 的隐式调用面：上游没有 {@code toString()} 覆写，我们也不该有。
 *
 * <p>上游（fmlloader 1.20.1-47.4.28，{@code javap -p} 全文）只有 {@code getModId()} 这类取值方法，
 * 没有任何 {@code toString()}。我们此前补了一条 {@code return getModId();}：缺 {@code modId} 的元数据
 * 一旦被日志/调试器打印就抛 {@code IllegalStateException}——而「这条元数据缺 modId」本来是一条要由
 * 加载流程带码拒绝的事实，不该在打印时以未捕获异常的形式出现。
 */
class ModInfoToStringTest {

    /** 只有 {@code [[mods]]} 里那些键；{@code modId} 按需给。 */
    private record Config(java.util.Map<String, Object> values) implements IConfigurable {
        @Override
        public Optional<Object> getConfigElement(String... path) {
            return Optional.ofNullable(values.get(String.join(".", path)));
        }

        @Override
        public List<Object> getConfigList(String... path) {
            return List.of();
        }
    }

    /** 修前红的这一条：缺 modId 的元数据被打印即抛。 */
    @Test
    void printingMetadataWithoutAModIdDoesNotThrow() {
        var info = new net.minecraftforge.fml.loading.moddiscovery.ModInfo(
                null, new Config(java.util.Map.of("displayName", "无名")));

        String printed = assertDoesNotThrow(() -> String.valueOf(info),
                "toString() 是隐式调用面：缺 modId 要用带码拒绝去表达，不许在打印时抛");

        assertFalse(printed.isBlank(), "至少要有 Object 的默认表示，不能是空串");
    }

    /** 本体判据不降级：缺 modId 时 {@code getModId()} 仍然抛。 */
    @Test
    void getModIdStillThrowsWhenTheKeyIsAbsent() {
        var info = new net.minecraftforge.fml.loading.moddiscovery.ModInfo(
                null, new Config(java.util.Map.of("displayName", "无名")));

        assertThrows(IllegalStateException.class, info::getModId,
                "缺 modId 这一条本来就不是模组，取值点必须带码抛");
        assertTrue(info.getConfigElement("modId").isEmpty(), "用例前提：键确实不存在");
    }

    /** 形状判据：与上游一致，本类不声明 {@code toString()}。 */
    @Test
    void noToStringOverrideLikeUpstream() {
        boolean declared = false;
        for (Method method : net.minecraftforge.fml.loading.moddiscovery.ModInfo.class.getDeclaredMethods()) {
            if (method.getName().equals("toString") && method.getParameterCount() == 0) {
                declared = true;
            }
        }

        assertFalse(declared,
                "上游 javap -p 全文没有 toString()：补一个上游没有的成员，等于自己发明公开面，"
                        + "而它的返回值在读不到 modId 时只能靠抛");
    }

    /** 有 modId 时打印也不许变：隐式面已交回 Object，因此不会出现「有时给 id、有时抛」。 */
    @Test
    void printingNeverDependsOnTheModIdBeingPresent() {
        var withId = new net.minecraftforge.fml.loading.moddiscovery.ModInfo(
                null, new Config(java.util.Map.of("modId", "example")));

        String printed = withId.toString();

        assertFalse(printed.contains(NoSuchElementException.class.getName()));
        assertTrue(printed.startsWith("net.minecraftforge.fml.loading.moddiscovery.ModInfo@")
                        || printed.contains("ModInfo"),
                "默认表示里带着类名即可： " + printed);
    }
}
