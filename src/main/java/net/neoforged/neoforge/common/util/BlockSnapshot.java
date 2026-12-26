// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/common/util/BlockSnapshot.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.common.util;

import java.lang.ref.WeakReference;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.util.Objects;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
/**
 * NeoForge 1.21.1 方块快照垫片。
 *
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.common.util.BlockSnapshot —— equals(Object) 遵循 Java equals 契约与上游原实现：obj == null 或类型不同返回 false（两对象不相等），不是异常或降级。
 */
public class BlockSnapshot {
    private static final boolean DEBUG = Boolean.parseBoolean(System.getProperty("neoforge.debugBlockSnapshot", "false"));
    private static final Logger LOGGER = LogManager.getLogger();

    private final net.minecraft.class_5321<net.minecraft.class_1937> dim;
    private final net.minecraft.class_2338 pos;
    private final int flags;
    private final net.minecraft.class_2680 state;
    
    private final net.minecraft.class_2487 nbt;

    private WeakReference<net.minecraft.class_1936> level;
    
    private String toString = null;

    private BlockSnapshot(net.minecraft.class_5321<net.minecraft.class_1937> dim, net.minecraft.class_1936 level, net.minecraft.class_2338 pos, net.minecraft.class_2680 state,  net.minecraft.class_2487 nbt, int flags) {
        this.dim = dim;
        this.pos = pos.method_10062();
        this.state = state;
        this.flags = flags;
        this.nbt = nbt;

        this.level = new WeakReference<>(level);

        if (DEBUG) {
            LOGGER.debug("Created " + this.toString());
        }
    }

    
    public static BlockSnapshot create(net.minecraft.class_5321<net.minecraft.class_1937> dim, net.minecraft.class_1936 level, net.minecraft.class_2338 pos, int flag) {
        return new BlockSnapshot(dim, level, pos, level.method_8320(pos), getBlockEntityTag(level, pos), flag);
    }

    
    public static BlockSnapshot create(net.minecraft.class_5321<net.minecraft.class_1937> dim, net.minecraft.class_1936 level, net.minecraft.class_2338 pos) {
        return create(dim, level, pos, 3);
    }

    
    public net.minecraft.class_5321<net.minecraft.class_1937> getDimension() {
        return this.dim;
    }

    
    public net.minecraft.class_2338 getPos() {
        return pos;
    }

    
    public int getFlags() {
        return flags;
    }

    
    
    public net.minecraft.class_2487 getTag() {
        return nbt;
    }

    
    public net.minecraft.class_2680 getState() {
        return this.state;
    }

    
    
    public net.minecraft.class_1936 getLevel() {
        net.minecraft.class_1936 level = this.level.get();
        if (level == null) {
            level = ServerLifecycleHooks.getCurrentServer().method_3847(this.dim);
            this.level = new WeakReference<net.minecraft.class_1936>(level);
        }
        return level;
    }

    
    public net.minecraft.class_2680 getCurrentState() {
        net.minecraft.class_1936 level = this.getLevel();
        return level == null ? net.minecraft.class_2246.field_10124.method_9564() : level.method_8320(this.pos);
    }

    
    
    public net.minecraft.class_2586 recreateBlockEntity(net.minecraft.class_7225.class_7874 provider) {
        return getTag() != null ? net.minecraft.class_2586.method_11005(getPos(), getState(), getTag(), provider) : null;
    }

    
    public boolean restoreToLocation(net.minecraft.class_1936 level, net.minecraft.class_2338 pos, int flags) {
        net.minecraft.class_2680 replaced = getState();

        if (!level.method_8652(pos, replaced, flags)) {
            return false;
        }

        if (level instanceof net.minecraft.class_1937 realLevel) {
            net.minecraft.class_2680 current = getCurrentState();
            realLevel.method_8413(pos, current, replaced, flags);
        }

        restoreBlockEntity(level, pos);

        if (DEBUG) {
            LOGGER.debug("Restored " + this.toString());
        }

        return true;
    }

    
    public boolean restore(int flags) {
        return restoreToLocation(getLevel(), getPos(), flags);
    }

    
    public boolean restore() {
        return restore(this.getFlags());
    }

    
    public boolean restoreBlockEntity(net.minecraft.class_1936 level, net.minecraft.class_2338 pos) {
        net.minecraft.class_2586 be = null;
        if (getTag() != null) {
            be = level.method_8321(pos);
            if (be != null) {
                be.method_58690(getTag(), ((net.minecraft.class_4538) level).method_30349());
                be.method_5431();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this)
            return true;
        if (obj == null || getClass() != obj.getClass())
            return false;

        final BlockSnapshot other = (BlockSnapshot) obj;
        return this.dim.equals(other.dim) &&
                this.pos.equals(other.pos) &&
                this.state == other.state &&
                this.flags == other.flags &&
                Objects.equals(this.nbt, other.nbt);
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 73 * hash + this.dim.hashCode();
        hash = 73 * hash + this.pos.hashCode();
        hash = 73 * hash + this.state.hashCode();
        hash = 73 * hash + this.flags;
        hash = 73 * hash + Objects.hashCode(this.getTag());
        return hash;
    }

    @Override
    public String toString() {
        if (toString == null) {
            this.toString = "BlockSnapshot[" +
                    "net.minecraft.class_1937:" + this.dim.method_29177() + ',' +
                    "Pos: " + this.pos + ',' +
                    "State: " + this.state + ',' +
                    "Flags: " + this.flags + ',' +
                    "NBT: " + (this.nbt == null ? "null" : this.nbt.toString()) +
                    ']';
        }
        return this.toString;
    }

    
    
    private static net.minecraft.class_2487 getBlockEntityTag(net.minecraft.class_1936 level, net.minecraft.class_2338 pos) {
        net.minecraft.class_2586 be = level.method_8321(pos);
        return be == null ? null : be.method_38242(((net.minecraft.class_4538) level).method_30349());
    }
}
