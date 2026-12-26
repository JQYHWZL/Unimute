package net.neoforged.neoforge.client;

import java.util.HashMap;
import java.util.Map;

/**
 * NeoForge 1.21.1 的 {@code net.neoforged.neoforge.client.ItemDecoratorHandler}。
 *
 * <p>{@link #of}：按物品查它的装饰器处理器；没登记过的物品返回共享的空处理器（上游 {@code EMPTY}）。
 * 上游的查表来自 {@code RegisterItemDecorationsEvent}；我们还没接那张事件，表是空的——也就是说每个物品都拿空处理器。
 */
public final class ItemDecoratorHandler {

    private static final Map<net.minecraft.class_1792, ItemDecoratorHandler> DECORATOR_LOOKUP = new HashMap<>();

    private static final ItemDecoratorHandler EMPTY = new ItemDecoratorHandler();

    private ItemDecoratorHandler() {
    }

    public static ItemDecoratorHandler of(net.minecraft.class_1799 stack) {
        return DECORATOR_LOOKUP.getOrDefault(stack.method_7909(), EMPTY);
    }
}
