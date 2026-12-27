package cpw.mods.util;

import java.nio.channels.SeekableByteChannel;
import java.nio.file.FileSystem;
import java.nio.file.Path;

/**
 * upstream cpw.mods:securemodules:2.2.24 helper. The upstream implementation reflects into
 * jdk.nio.zipfs.ZipFileSystem / sun.nio.ch.FileChannelImpl; this shim declares the surface
 * and rejects at call time instead of returning fake answers.
 */
public class ZipUtils {
    public ZipUtils() {
    }

    public static SeekableByteChannel getByteChannel(FileSystem fileSystem) throws Throwable {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " cpw.mods.util.ZipUtils#getByteChannel(Ljava/nio/file/FileSystem;)Ljava/nio/channels/SeekableByteChannel;");
    }

    public static void setUninterruptible(SeekableByteChannel byteChannel) throws Throwable {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " cpw.mods.util.ZipUtils#setUninterruptible(Ljava/nio/channels/SeekableByteChannel;)V");
    }

    public static void setUninterruptible(FileSystem fileSystem) throws Throwable {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " cpw.mods.util.ZipUtils#setUninterruptible(Ljava/nio/file/FileSystem;)V");
    }

    public static boolean exists(Path path) throws Throwable {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " cpw.mods.util.ZipUtils#exists(Ljava/nio/file/Path;)Z");
    }
}
