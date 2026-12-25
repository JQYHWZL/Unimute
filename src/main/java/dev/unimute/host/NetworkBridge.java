package dev.unimute.host;

import dev.unimute.failure.Refusals;
import dev.unimute.merge.MergeFinding;
import dev.unimute.merge.MergeSubject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 网络面在宿主侧的落点：<b>通道声称的同名冲突</b>与<b>同进程本地投递</b>。
 *
 * <p>这一层不 import 任何垫片类型与原版类型：它只知道「谁登记了哪个通道名」「往哪个通道投一段字节」。
 * 编解码仍住在 {@code net.minecraftforge.network.simple} 的垫片里，用真的 {@code FriendlyByteBuf}；
 * 本类只持有通道名、字节与方向名。
 *
 * <h2>同名通道：按合并层的最小见证判</h2>
 *
 * <p>两个模组登记同一个通道名时，冲突结论不是本类自己拍的：它构造成合并层的 {@link MergeFinding}
 * （{@link MergeSubject#RESOURCE}，同名身份撞车），经 {@link MergeFinding#toRefusal()} 交给
 * {@code FailureClassifier} 定归因。见证成立的条件与合并层一致：两个 <b>不同</b> 的模组标识各自单独
 * 放行、同场加载即撞名。归属缺失或两侧是同一个模组时给不出跨模组见证，仍然显式拒绝，并在报文里写明
 * 「无法形成最小见证」——不静默放行，也不假装那只一个模组故障。
 *
 * <h2>本地投递</h2>
 *
 * <p>单机 / 局域网里客户端与服务端住在同一进程：{@code SimpleChannel#sendToServer} 等发出去的包
 * 直接投给本进程里同通道的接收端（那条通道自己），但字节必须先真的写进 {@code FriendlyByteBuf}
 * 再读回来——模组的编解码器会断言字节，跳过这一趟等于替它伪造结果。
 *
 * <p>没有接收端、或方向不是同进程能走的那两档时，调用方收到带码异常（{@code NETWORK_TRANSPORT_UNSUPPORTED}）。
 */
public final class NetworkBridge {

    /** 归属缺失（没有模组上下文）时用来占位的单元名；它无法与另一条无归属声称组成最小见证。 */
    public static final String UNATTRIBUTED = "<unattributed>";

    private static final Object LOCK = new Object();

    /** 通道名 → 第一个声称者。后到的同名声称呼唤本表里的那一条。 */
    private static final Map<String, ChannelClaim> CHANNELS = new LinkedHashMap<>();

    /** 通道名 → 本进程内该通道的接收端（同进程里客户端与服务端共用同一条通道）。 */
    private static final Map<String, LocalReceiver> RECEIVERS = new java.util.concurrent.ConcurrentHashMap<>();

    private NetworkBridge() {
    }

    /** 一条通道名声称：谁（模组）从哪一处登记了它。 */
    public record ChannelClaim(String channelName, String modId, String sourceRef) {

        public ChannelClaim {
            channelName = Objects.requireNonNull(channelName, "channelName");
            modId = modId == null || modId.isBlank() ? UNATTRIBUTED : modId;
            sourceRef = sourceRef == null || sourceRef.isBlank() ? "未知登记点" : sourceRef;
        }
    }

    /**
     * 一次同名通道冲突。
     *
     * @param existing 先到的声称
     * @param incoming 后到的声称
     * @param finding  跨模组最小见证；两侧归属相同或缺失时为空（报文里说明为什么）
     * @param detail   给人看的一整句
     */
    public record ChannelConflict(ChannelClaim existing, ChannelClaim incoming, MergeFinding finding, String detail) {

        public ChannelConflict {
            Objects.requireNonNull(existing, "existing");
            Objects.requireNonNull(incoming, "incoming");
            detail = Objects.requireNonNull(detail, "detail");
        }

        /** 给调用方（拒绝异常）的一行：码 + 人话 + 最小见证。 */
        public String line() {
            String classified = finding == null ? "" : " " + finding.toRefusal();
            String witness = finding == null
                    ? "（见证：无法形成跨模组最小见证——" + existing.modId() + " 与 " + incoming.modId()
                            + " 归属相同或缺失）"
                    : "（见证：最小冲突集 " + finding.minimalSet() + "，单独存在时各自放行 "
                            + finding.singletonVerdicts() + "）";
            return Refusals.NETWORK_CHANNEL_DUPLICATE + ": " + detail + classified + witness;
        }
    }

    /** 本地投递的一个包：通道名、线上字节（首字节是无符号消息编号，其后是编码器写出的负载）、方向名。 */
    public record LocalPacket(String channelName, byte[] bytes, String direction) {

        public LocalPacket {
            channelName = Objects.requireNonNull(channelName, "channelName");
            bytes = Objects.requireNonNull(bytes, "bytes").clone();
            direction = Objects.requireNonNull(direction, "direction");
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }
    }

    /** 同进程内的通道接收端：读编号、解码、交给消息处理器。 */
    public interface LocalReceiver {

        void receive(LocalPacket packet);
    }

    /**
     * 登记一个通道名声称。
     *
     * @return 冲突（同名通道已被别的声称占用）时给出；首次登记为空
     */
    public static Optional<ChannelConflict> claimChannel(String channelName, String modId, String sourceRef) {
        Objects.requireNonNull(channelName, "channelName");
        ChannelClaim incoming = new ChannelClaim(channelName, modId, sourceRef);
        synchronized (LOCK) {
            ChannelClaim existing = CHANNELS.get(channelName);
            if (existing == null) {
                CHANNELS.put(channelName, incoming);
                return Optional.empty();
            }
            return Optional.of(conflict(existing, incoming));
        }
    }

    /**
     * 同名通道冲突：两侧是不同模组时按合并层构最小见证；否则给出无法成形的原因（仍返回冲突）。
     */
    private static ChannelConflict conflict(ChannelClaim existing, ChannelClaim incoming) {
        String detail = "通道 " + existing.channelName() + " 被两个声称者登记："
                + existing.modId() + "（" + existing.sourceRef() + "）与 "
                + incoming.modId() + "（" + incoming.sourceRef() + "）。"
                + "同一通道名只能有一个主人，否则两边都以为在对端说话，收包侧只会命中其中一条的处理器";
        boolean twoDifferentMods = !UNATTRIBUTED.equals(existing.modId())
                && !UNATTRIBUTED.equals(incoming.modId())
                && !existing.modId().equals(incoming.modId());
        if (!twoDifferentMods) {
            return new ChannelConflict(existing, incoming, null, detail);
        }
        TreeMap<String, Boolean> ordered = new TreeMap<>();
        ordered.put(existing.modId(), true);
        ordered.put(incoming.modId(), true);
        MergeFinding finding = new MergeFinding(
                MergeSubject.RESOURCE,
                Refusals.NETWORK_CHANNEL_DUPLICATE,
                "CLS-022",
                existing.channelName(),
                List.copyOf(ordered.keySet()),
                Map.copyOf(ordered),
                detail);
        return new ChannelConflict(existing, incoming, finding, detail);
    }

    /** 登记一条通道的本地接收端（同进程内客户端与服务端共享同一个通道实例）。 */
    public static void registerReceiver(String channelName, LocalReceiver receiver) {
        RECEIVERS.put(Objects.requireNonNull(channelName, "channelName"), Objects.requireNonNull(receiver, "receiver"));
    }

    /**
     * 把一段字节投给本进程里的同通道接收端。
     *
     * @return 投递成功为 {@code true}；本进程里没有该通道的接收端为 {@code false}
     */
    public static boolean deliver(LocalPacket packet) {
        Objects.requireNonNull(packet, "packet");
        LocalReceiver receiver = RECEIVERS.get(packet.channelName());
        if (receiver != null) {
            receiver.receive(packet);
            return true;
        }
        return false;
    }
}
