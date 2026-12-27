package net.minecraftforge.client.gui;

import com.google.common.collect.ImmutableMap;
import java.util.HashMap;
import java.util.function.Function;
import net.minecraft.class_5684;
import net.minecraft.class_5632;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.ModLoader;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

public final class ClientTooltipComponentManager {
    private static ImmutableMap<Class<? extends class_5632>, Function<class_5632, class_5684>> FACTORIES;

    @Nullable
    public static class_5684 createClientTooltipComponent(class_5632 component) {
        Function factory = (Function)FACTORIES.get(component.getClass());
        return factory != null ? (class_5684)factory.apply(component) : null;
    }

    @ApiStatus.Internal
    public static void init() {
        HashMap<Class<? extends class_5632>, Function<class_5632, class_5684>> factories = new HashMap<Class<? extends class_5632>, Function<class_5632, class_5684>>();
        RegisterClientTooltipComponentFactoriesEvent event = new RegisterClientTooltipComponentFactoriesEvent(factories);
        ModLoader.get().postEventWrapContainerInModOrder((Event)event);
        FACTORIES = ImmutableMap.copyOf(factories);
    }

    private ClientTooltipComponentManager() {
    }
}
