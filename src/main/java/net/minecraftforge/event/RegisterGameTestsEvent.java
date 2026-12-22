package net.minecraftforge.event;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 RegisterGameTestsEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class RegisterGameTestsEvent extends Event implements IModBusEvent
{
    private final Set<Method> gameTestMethods;

    public RegisterGameTestsEvent(Set<Method> gameTestMethods)
    {
        this.gameTestMethods = gameTestMethods;
    }

    public void register(Class<?> testClass)
    {
        Arrays.stream(testClass.getDeclaredMethods()).forEach(this::register);
    }

    public void register(Method testMethod)
    {
        this.gameTestMethods.add(testMethod);
    }
}
