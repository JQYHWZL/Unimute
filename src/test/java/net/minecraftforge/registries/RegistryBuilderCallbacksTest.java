package net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * {@code RegistryBuilder} 六个回调槽的判据。
 *
 * <p>上游形状是「setter 存值并链式返回自己 + getter 原样交回」。所以判据落在
 * **交回的是不是同一个实例**：换过实例，模组装上去的回调就永远不会被调用，而调用点看不出差别。
 *
 * <p>另一条判据是「默认值不许是 null」：上游的 getter 之后紧跟 {@code .onBake(...)} 这类直接调用，
 * 返回 null 会把「没人装回调」变成模组侧的 {@code NullPointerException}。
 */
class RegistryBuilderCallbacksTest {

    @Test
    void sixSettersStoreAndReturnThis() {
        RegistryBuilder<Object> builder = RegistryBuilder.of();

        IForgeRegistry.AddCallback<Object> add = (owner, stage, id, key, obj, old) -> {
        };
        IForgeRegistry.ClearCallback<Object> clear = (owner, stage) -> {
        };
        IForgeRegistry.CreateCallback<Object> create = (owner, stage) -> {
        };
        IForgeRegistry.ValidateCallback<Object> validate = (owner, stage, id, key, obj) -> {
        };
        IForgeRegistry.BakeCallback<Object> bake = (owner, stage) -> {
        };
        IForgeRegistry.MissingFactory<Object> missing = (key, isNetwork) -> null;

        assertSame(builder, builder.onAdd(add));
        assertSame(builder, builder.onClear(clear));
        assertSame(builder, builder.onCreate(create));
        assertSame(builder, builder.onValidate(validate));
        assertSame(builder, builder.onBake(bake));
        assertSame(builder, builder.missing(missing));

        assertSame(add, builder.getAdd());
        assertSame(clear, builder.getClear());
        assertSame(create, builder.getCreate());
        assertSame(validate, builder.getValidate());
        assertSame(bake, builder.getBake());
        assertSame(missing, builder.getMissingFactory());
    }

    @Test
    void addOverloadsAndSetShareTheSameSlots() {
        RegistryBuilder<Object> builder = RegistryBuilder.of();

        IForgeRegistry.AddCallback<Object> add = (owner, stage, id, key, obj, old) -> {
        };
        IForgeRegistry.ClearCallback<Object> clear = (owner, stage) -> {
        };
        IForgeRegistry.CreateCallback<Object> create = (owner, stage) -> {
        };
        IForgeRegistry.ValidateCallback<Object> validate = (owner, stage, id, key, obj) -> {
        };
        IForgeRegistry.BakeCallback<Object> bake = (owner, stage) -> {
        };
        IForgeRegistry.MissingFactory<Object> missing = (key, isNetwork) -> null;

        assertSame(builder, builder.add(add));
        assertSame(builder, builder.add(clear));
        assertSame(builder, builder.add(create));
        assertSame(builder, builder.add(validate));
        assertSame(builder, builder.add(bake));
        assertSame(builder, builder.set(missing));

        assertSame(add, builder.getAdd(), "add(AddCallback) 与 onAdd 必须是同一个槽");
        assertSame(clear, builder.getClear());
        assertSame(create, builder.getCreate());
        assertSame(validate, builder.getValidate());
        assertSame(bake, builder.getBake());
        assertSame(missing, builder.getMissingFactory(), "set(MissingFactory) 与 missing 必须是同一个槽");
    }

    @Test
    void addCallbackDispatchesByCallbackType() {
        RegistryBuilder<Object> builder = RegistryBuilder.of();

        IForgeRegistry.BakeCallback<Object> bake = (owner, stage) -> {
        };
        assertSame(builder, builder.addCallback(bake));
        assertSame(bake, builder.getBake(), "addCallback(Object) 必须按类型派到对应槽");

        IForgeRegistry.MissingFactory<Object> missing = (key, isNetwork) -> null;
        builder.addCallback(missing);
        assertSame(missing, builder.getMissingFactory());
    }

    @Test
    void addCallbackRejectsObjectsThatAreNotCallbacks() {
        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> RegistryBuilder.of().addCallback("not-a-callback"));
        assertNotNull(thrown.getMessage());
    }

    @Test
    void defaultsArePresentAndInert() {
        RegistryBuilder<Object> builder = RegistryBuilder.of();
        assertNotNull(builder.getAdd());
        assertNotNull(builder.getClear());
        assertNotNull(builder.getCreate());
        assertNotNull(builder.getValidate());
        assertNotNull(builder.getBake());
        assertNotNull(builder.getMissingFactory(), "缺省工厂也必须存在（返回 null 的那一个是合法语义）");

        builder.getAdd().onAdd(null, null, 0, null, null, null);
        builder.getClear().onClear(null, null);
        builder.getCreate().onCreate(null, null);
        builder.getValidate().onValidate(null, null, 0, null, null);
        builder.getBake().onBake(null, null);
        assertNull(builder.getMissingFactory().createMissing(null, false), "没装工厂时就是「没有占位对象」");
    }
}
