// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/AddPackFindersEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.Optional;
import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforgespi.language.IModInfo;
public class AddPackFindersEvent extends Event implements IModBusEvent {
    private final net.minecraft.class_3264 packType;
    private final Consumer<net.minecraft.class_3285> sources;
    private final boolean trusted;

    public AddPackFindersEvent(net.minecraft.class_3264 packType, Consumer<net.minecraft.class_3285> sources, boolean trusted) {
        this.packType = packType;
        this.sources = sources;
        this.trusted = trusted;
    }

    
    public void addRepositorySource(net.minecraft.class_3285 source) {
        sources.accept(source);
    }

    
    public net.minecraft.class_3264 getPackType() {
        return packType;
    }

    
    public void addPackFinders(net.minecraft.class_2960 packLocation, net.minecraft.class_3264 packType, net.minecraft.class_2561 packNameDisplay, net.minecraft.class_5352 packSource, boolean alwaysActive, net.minecraft.class_3288.class_3289 packPosition) {
        if (getPackType() == packType) {
            IModInfo modInfo = ModList.get().getModContainerById(packLocation.method_12836()).orElseThrow(() -> new IllegalArgumentException("Mod not found: " + packLocation.method_12836())).getModInfo();

            var resourcePath = modInfo.getOwningFile().getFile().findResource(packLocation.method_12832());

            var version = modInfo.getVersion();

            var pack = net.minecraft.class_3288.method_45275(
                    new net.minecraft.class_9224("mod/" + packLocation, packNameDisplay, packSource, Optional.of(new net.minecraft.class_9226("neoforge", "mod/" + packLocation, version.toString()))),
                    new net.minecraft.class_3288.class_7680() {
                        @Override
                        public net.minecraft.class_3262 method_52424(net.minecraft.class_9224 id) {
                            return new net.minecraft.class_3259(id, resourcePath);
                        }

                        @Override
                        public net.minecraft.class_3262 method_52425(net.minecraft.class_9224 id, net.minecraft.class_3288.class_7679 known) {
                            return new net.minecraft.class_3259(id, resourcePath);
                        }
                    },
                    packType,
                    new net.minecraft.class_9225(alwaysActive, packPosition, false));

            addRepositorySource((packConsumer) -> packConsumer.accept(pack));
        }
    }

    
    public boolean isTrusted() {
        return trusted;
    }
}
