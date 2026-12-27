package net.minecraftforge.binarypatcher;


/**
 * upstream: net.minecraftforge:binarypatcher:1.1.1（见 tools/shim-surface/upstream-src.manifest）——由上游字节反编译源移植。
 */
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import lzma.sdk.lzma.Decoder;
import lzma.streams.LzmaInputStream;
import net.minecraftforge.binarypatcher.Patch;
import org.apache.commons.io.IOUtils;

public class Patcher {
    public static final String EXTENSION = ".lzma";
    private static final byte[] EMPTY_DATA = new byte[0];
    private Map<String, List<Patch>> patches = new HashMap<String, List<Patch>>();
    private final File clean;
    private final File output;
    private boolean keepData = false;
    private boolean patchedOnly = false;
    private boolean pack200 = false;
    private boolean legacy = false;

    public Patcher(File clean, File output) {
        this.clean = clean;
        this.output = output;
    }

    public Patcher keepData(boolean value) {
        this.keepData = value;
        return this;
    }

    public Patcher includeUnpatched(boolean value) {
        this.patchedOnly = !value;
        return this;
    }

    public Patcher pack200() {
        return this.pack200(true);
    }

    public Patcher pack200(boolean value) {
        this.pack200 = value;
        return this;
    }

    public Patcher legacy() {
        return this.legacy(true);
    }

    public Patcher legacy(boolean value) {
        this.legacy = value;
        return this;
    }

    public void loadPatches(File file, String prefix) throws IOException {
        this.log("Loading patches file: " + file);
        try (FileInputStream input = new FileInputStream(file);){
            JarEntry entry;
            Object stream = new LzmaInputStream((InputStream)input, new Decoder());
            if (this.pack200) {
                throw new IOException("Pack200 在 JDK 21 已移除，无法解包 pack200 压缩的补丁集");
            }
            JarInputStream jar = new JarInputStream((InputStream)stream);
            while ((entry = jar.getNextJarEntry()) != null) {
                String name = entry.getName();
                if (!name.endsWith(".binpatch") || prefix != null && !name.startsWith(prefix + '/')) continue;
                this.log("  Reading patch " + entry.getName());
                Patch patch = Patch.from(jar, this.legacy);
                this.log("    Checksum: " + Integer.toHexString(patch.checksum) + " Exists: " + patch.exists);
                this.patches.computeIfAbsent(patch.obf, k -> new ArrayList()).add(patch);
            }
        }
    }

    public void process() throws IOException {
        this.log("Processing: " + this.clean);
        if (this.output.exists() && !this.output.delete()) {
            throw new IOException("Failed to delete existing output file: " + this.output);
        }
        try (ZipInputStream zclean = new ZipInputStream(new FileInputStream(this.clean));
             ZipOutputStream zpatched = new ZipOutputStream(new FileOutputStream(this.output));){
            ZipEntry entry;
            HashSet<String> processed = new HashSet<String>();
            while ((entry = zclean.getNextEntry()) != null) {
                if (entry.getName().endsWith(".class")) {
                    String key = entry.getName().substring(0, entry.getName().length() - 6);
                    List<Patch> patchlist = this.patches.get(key);
                    if (patchlist != null) {
                        processed.add(key);
                        byte[] data = IOUtils.toByteArray((InputStream)zclean);
                        for (int x = 0; x < patchlist.size(); ++x) {
                            Patch patch = patchlist.get(x);
                            this.log("  Patching " + patch.getName() + " " + (x + 1) + "/" + patchlist.size());
                            data = this.patch(data, patch);
                        }
                        if (data.length == 0) continue;
                        zpatched.putNextEntry(this.getNewEntry(entry.getName()));
                        zpatched.write(data);
                        continue;
                    }
                    if (this.patchedOnly) continue;
                    this.log("  Copying " + entry.getName());
                    zpatched.putNextEntry(this.getNewEntry(entry.getName()));
                    IOUtils.copy((InputStream)zclean, (OutputStream)zpatched);
                    continue;
                }
                if (!this.keepData) continue;
                this.log("  Copying " + entry.getName());
                zpatched.putNextEntry(this.getNewEntry(entry.getName()));
                IOUtils.copy((InputStream)zclean, (OutputStream)zpatched);
            }
            for (Map.Entry<String, List<Patch>> e : this.patches.entrySet()) {
                String key = e.getKey();
                List<Patch> patchlist = e.getValue();
                if (processed.contains(key)) continue;
                byte[] data = new byte[]{};
                for (int x = 0; x < patchlist.size(); ++x) {
                    Patch patch = patchlist.get(x);
                    this.log("  Patching " + patch.getName() + " " + (x + 1) + "/" + patchlist.size());
                    data = this.patch(data, patch);
                }
                if (data.length == 0) continue;
                zpatched.putNextEntry(this.getNewEntry(key + ".class"));
                zpatched.write(data);
            }
        }
    }

    private byte[] patch(byte[] data, Patch patch) throws IOException {
        if (patch.exists && data.length == 0) {
            throw new IOException("Patch expected " + patch.getName() + " to exist, but received empty data");
        }
        if (!patch.exists && data.length > 0) {
            throw new IOException("Patch expected " + patch.getName() + " to not exist, but received " + data.length + " bytes");
        }
        int checksum = patch.checksum(data);
        if (checksum != patch.checksum) {
            throw new IOException("Patch expected " + patch.getName() + " to have the checksum " + Integer.toHexString(patch.checksum) + " but it was " + Integer.toHexString(checksum));
        }
        if (patch.data.length == 0) {
            return EMPTY_DATA;
        }
        return DeltaSupport.patch(data, patch.data);
    }

    private ZipEntry getNewEntry(String name) {
        ZipEntry ret = new ZipEntry(name);
        ret.setTime(628041600000L);
        return ret;
    }

    private void log(String message) {
        System.out.println(message);
    }
    // region forge1211gen2 net/minecraftforge/binarypatcher/Patcher
    public java.util.Map getPatches() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.binarypatcher.Patcher#getPatches()Ljava/util/Map;");
    }
    // endregion forge1211gen2
}

