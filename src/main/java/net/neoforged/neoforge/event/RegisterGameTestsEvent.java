// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/RegisterGameTestsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
public class RegisterGameTestsEvent extends Event implements IModBusEvent {
    private final Set<Method> gameTestMethods;

    public RegisterGameTestsEvent(Set<Method> gameTestMethods) {
        this.gameTestMethods = gameTestMethods;
    }

    
    public void register(Class<?> testClass) {
        Arrays.stream(testClass.getDeclaredMethods()).forEach(this::register);
    }

    
    public void register(Method testMethod) {
        this.gameTestMethods.add(testMethod);
    }
}
