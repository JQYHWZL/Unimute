package dev.unimute.install;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「目录可写」判据的用例：判据是**真写一个临时文件再删**，不是 {@code Files.isWritable}，
 * 也不是 Windows 的 DOS 只读属性（那个属性不阻止在目录里建文件）。
 *
 * <p>反向用例在两个平台上都跑：POSIX 用权限位去掉写权限，Windows 用 ACL 给当前用户加 DENY
 * 写权限（{@code AclFileAttributeView}），两条路都让「真写探针」抛 {@code AccessDeniedException}。
 */
class InstallerWritabilityTest {

    @Test
    void probeLeavesNoTemporaryFileBehind(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.official(temp.resolve("instance"));
        InstanceShape.detect(instance, "official", null);

        try (var entries = Files.list(instance)) {
            List<String> probes = entries.map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith(".unimute-probe-"))
                    .toList();
            assertTrue(probes.isEmpty(), "可写探针必须自己清掉：" + probes);
        }
    }

    @Test
    void readOnlyDirectoryIsRefusedWithCode(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.official(temp.resolve("instance"));
        try (UnwritableDirectory ignored = UnwritableDirectory.make(instance)) {
            InstallRefusal refusal = assertThrows(InstallRefusal.class,
                    () -> InstanceShape.detect(instance, "official", null));
            assertTrue(refusal.code() == InstallCodes.INSTALL_DIR_NOT_WRITABLE,
                    "只读目录必须以 INSTALL_DIR_NOT_WRITABLE 拒绝，实际：" + refusal.code());
        }
    }

    /** 把目录设成「当前用户不可写」，并在关闭时还原：POSIX 用权限位，Windows 用 ACL DENY。 */
    private static final class UnwritableDirectory implements AutoCloseable {
        private final PosixFileAttributeView posixView;
        private final Set<PosixFilePermission> posixOriginal;
        private final AclFileAttributeView aclView;
        private final List<AclEntry> aclOriginal;

        private UnwritableDirectory(PosixFileAttributeView posixView, Set<PosixFilePermission> posixOriginal,
                                    AclFileAttributeView aclView, List<AclEntry> aclOriginal) {
            this.posixView = posixView;
            this.posixOriginal = posixOriginal;
            this.aclView = aclView;
            this.aclOriginal = aclOriginal;
        }

        static UnwritableDirectory make(Path directory) throws IOException {
            PosixFileAttributeView posix = Files.getFileAttributeView(
                    directory, PosixFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
            if (posix != null) {
                Set<PosixFilePermission> original = posix.readAttributes().permissions();
                posix.setPermissions(EnumSet.of(
                        PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_EXECUTE));
                return new UnwritableDirectory(posix, original, null, null);
            }
            AclFileAttributeView acl = Files.getFileAttributeView(
                    directory, AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS);
            if (acl != null) {
                List<AclEntry> original = List.copyOf(acl.getAcl());
                UserPrincipal owner = Files.getOwner(directory, java.nio.file.LinkOption.NOFOLLOW_LINKS);
                AclEntry deny = AclEntry.newBuilder()
                        .setType(AclEntryType.DENY)
                        .setPrincipal(owner)
                        .setPermissions(EnumSet.of(
                                AclEntryPermission.ADD_FILE,
                                AclEntryPermission.WRITE_DATA,
                                AclEntryPermission.APPEND_DATA,
                                AclEntryPermission.ADD_SUBDIRECTORY))
                        .build();
                List<AclEntry> modified = new ArrayList<>(original.size() + 1);
                modified.add(deny);
                modified.addAll(original);
                acl.setAcl(modified);
                return new UnwritableDirectory(null, null, acl, original);
            }
            throw new AssertionError("既没有 POSIX 权限也没有 ACL，无法把目录设成不可写：" + directory);
        }

        @Override
        public void close() throws IOException {
            if (posixView != null) {
                posixView.setPermissions(posixOriginal);
            }
            if (aclView != null) {
                aclView.setAcl(aclOriginal);
            }
        }
    }
}
