package cpw.mods.modlauncher;

/**
 * upstream cpw.mods:modlauncher:10.2.4 entry point. The upstream type also implements
 * net.minecraftforge.bootstrap.api.BootstrapEntryPoint, which is outside this shim's family.
 */
public class BootstrapEntry {
    public BootstrapEntry() {
    }

    public void main(String... args) {
        Launcher.main(args);
    }
}
