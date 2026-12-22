package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRegistration;
import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.ClientScanResult;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import dev.unimute.adapt.event.EventScanResult;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code @Mod.EventBusSubscriber} 类**不再**被记成 {@code CLIENT_UNMAPPED}，而它的结局仍由事件面给出。
 *
 * <p>为什么这是归因错、不是少记一笔：
 *
 * <ol>
 *   <li>同一个类在事件面已经有结局（产出点 {@link HostRunner#eventScansOf}，由 {@code ModDeclarations#events()}
 *       带出）：可映射的 {@code @SubscribeEvent} 变成订阅，不可映射的逐条落 {@code EVENT_UNMAPPED}，
 *       类里没有可映射回调时再补一条类级证据。同一个类挂两个不同的码，报表按码聚合会把它数两次。</li>
 *   <li>注解里的 {@code bus} 是 {@code MOD} 的类挂的是 FML 生命周期总线，不是客户端事件订阅；{@code dist}
 *       只写 {@code DEDICATED_SERVER} 的类在客户端也不生效。总线与侧别的判定在运行期绑定那条
 *       （{@code EventBusSubscribers#sideOf}），不在客户端这一栏。</li>
 * </ol>
 *
 * <p>第四条用例走产品路径 {@link HostRunner#declarationsOf}：它钉的是「删掉不丢事实」——
 * 同一个订阅者类在 {@code events()} 里仍然有 {@code EVENT_UNMAPPED}。只断言客户端那栏为空是不够的，
 * 那样把整栏关掉也会绿。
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
                "demo", subscribers, ClientHookScanner.scan(Map.of()),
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
                "demo", EventSubscriberScanner.scan(Map.of()), hooks,
                ClientModelScanner.Scan.notScanned());

        List<UnmappedClientDeclaration> unmapped = scans.stream()
                .flatMap(scan -> scan.unmapped().stream())
                .toList();
        assertEquals(1, unmapped.size(), "认不出的客户端注册点必须逐条留痕：" + unmapped);
        assertEquals(ClientRule.LISTENER, unmapped.get(0).rule(), unmapped.get(0).message());
    }

    @Test
    void theSameSubscriberClassStillLandsOnTheEventFace(@TempDir Path dir) throws IOException {
        Path jar = ModJarBuilder.write(
                Files.createDirectories(dir), "sub.jar", Map.of("demo/ModBusSubscriber.class", modBusSubscriber()));
        UmIr.Mod mod = new UmIr.Mod(
                UmIr.VERSION,
                "fabric",
                UmIr.Side.BOTH,
                new UmIr.Artifact("sub.jar", "0".repeat(64), 1L),
                new UmIr.Identity("demo", "1.0.0", "demo", List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("sub.jar", jar);

        HostRunner.ModDeclarations declarations = HostRunner.declarationsOf(List.of(mod), jars).get("demo");

        List<UnmappedClientDeclaration> clientGaps = declarations.client().stream()
                .flatMap(scan -> scan.unmapped().stream())
                .toList();
        assertTrue(clientGaps.isEmpty(), "同一个类的结局由事件面作答，客户端栏不许再有它：" + clientGaps);

        List<String> eventLines = declarations.events().stream()
                .flatMap(scan -> scan.unmapped().stream())
                .map(unmapped -> unmapped.code() + " " + unmapped.message())
                .toList();
        assertFalse(eventLines.isEmpty(), "事件面必须留着这个订阅者的记录，否则删掉那栏就是丢事实");
        assertTrue(eventLines.stream().anyMatch(line -> line.contains("demo/ModBusSubscriber")),
                "事件记录要点名是哪个类：" + eventLines);
        assertTrue(eventLines.stream().anyMatch(line -> line.startsWith("EVENT_UNMAPPED")),
                "事件面给的是 EVENT_UNMAPPED（不是客户端那个码）：" + eventLines);
    }

    /**
     * 一个 {@code @Mod.EventBusSubscriber(bus = MOD)} 的类，带一个订阅不认识的事件类型的方法。
     *
     * <p>事件类型刻意选一个不在 {@code FORGE_EVENT_KINDS} 六种里的（{@code ScreenEvent$Init$Post}），
     * 这样事件面一定产 {@code EVENT_UNMAPPED}，而不是把它变成一条订阅。
     */
    private static byte[] modBusSubscriber() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/ModBusSubscriber", null, "java/lang/Object", null);
        AnnotationVisitor annotation = writer.visitAnnotation(
                "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;", true);
        AnnotationVisitor bus = annotation.visitArray("bus");
        bus.visitEnum("bus", "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber$Bus;", "MOD");
        bus.visitEnd();
        annotation.visitEnd();

        String screenEvent = "net/minecraftforge/client/event/ScreenEvent$Init$Post";
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "onScreenInit", "(L" + screenEvent + ";)V", null, null);
        AnnotationVisitor subscribe =
                method.visitAnnotation("Lnet/minecraftforge/eventbus/api/SubscribeEvent;", true);
        subscribe.visitEnd();
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
