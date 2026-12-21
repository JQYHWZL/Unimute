package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRegistration;
import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.ClientScanResult;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code @Mod.EventBusSubscriber} 类**不再**被记成 {@code CLIENT_UNMAPPED}。
 *
 * <p>为什么这是归因错、不是少记一笔：
 *
 * <ol>
 *   <li>同一个类已经在事件面记过——{@link HostRunner#eventScansOf} 对每条 {@code @SubscribeEvent}
 *       给 {@code EVENT_UNMAPPED}，没有可映射回调时再补一条类级证据。同一个类挂两个不同的码，
 *       报表按码聚合时会把一件制品数两次。</li>
 *   <li>注解里的 {@code bus} 是 {@code MOD} 的类（FML 生命周期）根本不是客户端事件订阅；
 *       {@code dist} 只写 {@code DEDICATED_SERVER} 的类在客户端也不生效。事件面已经按
 *       {@code EventBusSubscribers#sideOf} 判过侧别并打过自证行，客户端这一栏无法给出更准的结论。</li>
 * </ol>
 *
 * <p>两向都钉住：订阅者**不**产客户端缺口；而真正认不出的客户端注册点**仍然**产缺口——
 * 否则这条改动会把整栏关掉，看起来「缺口归零」。
 */
class ClientSubscriberIsNotAClientGapTest {

    @Test
    void subscriberClassesAreAnsweredOnTheEventFaceNotAsClientGaps() {
        EventSubscriberScanner.Scan subscribers = new EventSubscriberScanner.Scan(
                List.of(
                        new EventSubscriberScanner.SubscriberClass("demo/ModBus", List.of(), List.of("MOD")),
                        new EventSubscriberScanner.SubscriberClass("demo/ClientBus", List.of("CLIENT"), List.of())),
                List.of(),
                3);

        List<ClientScanResult<ClientRegistration>> scans = HostRunner.clientScansOf(
                "demo", subscribers, ClientHookScanner.scan(java.util.Map.of()),
                ClientModelScanner.Scan.notScanned());

        List<UnmappedClientDeclaration> unmapped = scans.stream()
                .flatMap(scan -> scan.unmapped().stream())
                .toList();
        assertTrue(unmapped.isEmpty(),
                "订阅者类的结局由事件面作答；这一栏再记一条 CLIENT_UNMAPPED 就是同一个类两个码：" + unmapped);
    }

    @Test
    void aRealClientRegistrationGapStillComesThrough() {
        UnmappedClientDeclaration listenerGap = new UnmappedClientDeclaration(
                ClientRule.LISTENER,
                ClientRule.LISTENER.field(),
                "局部变量#1",
                "监听器在字节码里没有可静态命名的目标",
                "demo/ClientInit.java#init");
        ClientHookScanner.Scan hooks = new ClientHookScanner.Scan(List.of(), List.of(listenerGap), 1);

        List<ClientScanResult<ClientRegistration>> scans = HostRunner.clientScansOf(
                "demo", EventSubscriberScanner.scan(java.util.Map.of()), hooks,
                ClientModelScanner.Scan.notScanned());

        List<UnmappedClientDeclaration> unmapped = scans.stream()
                .flatMap(scan -> scan.unmapped().stream())
                .toList();
        assertEquals(1, unmapped.size(), "认不出的客户端注册点必须逐条留痕：" + unmapped);
        assertEquals(ClientRule.LISTENER, unmapped.get(0).rule(), unmapped.get(0).message());
    }
}
