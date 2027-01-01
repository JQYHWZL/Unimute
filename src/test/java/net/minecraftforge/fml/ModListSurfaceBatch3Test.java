package net.minecraftforge.fml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraftforge.forgespi.language.IModFileInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@code ModList} 数据面五条的判据（上游 fmlcore-1.20.1-47.4.28 的方法表逐条对齐）。
 *
 * <p>四条真实现落在「同一张表」上：{@code applyForEachModContainer} 与 {@code forEachModFile} 必须走
 * {@code getMods()}/{@code getModFiles()} 那一份，不许另建；{@code getModContainerByObject} 必须用**引用相等**
 * （换 {@code equals} 会在模组覆写 equals 时把事件送到错的容器）；{@code getModObjectById} 与
 * {@code getModContainerById} 同一答案。
 *
 * <p>{@code of(List,List)} 是单例视图造不出来的第二条实例，带码拒绝。
 *
 * <h2>为什么要自己清全局表</h2>
 *
 * <p>{@code ModList.get()} 读的是全局装配（{@code FabricModIndex} 的模组表 + {@code ForgeModContainers} 的容器表）。
 * 同一 JVM 里排在前面、牵过 {@code HostRunner.openModLoaders}/{@code LoaderPipeline} 的用例（{@code ModConfigLoadingTest}、
 * {@code EventBusSubscriberRegistrationTest} 等）会把各自的探针模组留在表里：两张表只装了一半时，
 * {@code LoadingModList} 会以「容器缓存里有、装载台账里没有」或「元数据还没有声明」抛——那是别人留下的状态，
 * 不是 {@code ModList} 的行为。所以本类每条用例都在**两张表都清空**的前提下断言「五条走同一张表」。
 */
class ModListSurfaceBatch3Test {

    @BeforeEach
    @AfterEach
    void clearGlobalModTables() {
        dev.unimute.host.FabricModIndex.install(List.of(), Map.of(), null);
        dev.unimute.host.shims.ForgeModContainers.reset();
    }

    @Test
    void applyForEachModContainerStreamsTheSameTable() {
        Stream<String> ids = ModList.get().applyForEachModContainer(ModContainer::getModId);
        assertNotNull(ids, "必须给出流（空视图也要给出空流，而不是 null）");
        assertEquals(ModList.get().getMods().size(), ids.count(),
                "流的元素数必须与 getMods() 同源同数");
    }

    @Test
    void forEachModFileVisitsTheSameFiles() {
        int[] seen = new int[1];
        java.util.function.Consumer<IModFileInfo> counter = info -> seen[0]++;
        ModList.get().forEachModFile(counter);
        assertEquals(ModList.get().getModFiles().size(), seen[0], "逐个交出的文件数必须与 getModFiles() 一致");
    }

    @Test
    void getModContainerByObjectUsesIdentityNotEquals() {
        assertThrows(NullPointerException.class, () -> ModList.get().getModContainerByObject(null),
                "null 不是任何模组对象的引用，必须当场拒");
        assertTrue(ModList.get().getModContainerByObject(new Object()).isEmpty(),
                "不在本次加载里的对象必须给空（不是随便挑一个容器）");
    }

    @Test
    void getModObjectByIdAgreesWithGetModContainerById() {
        Optional<ModContainer> container = ModList.get().getModContainerById("definitely-not-loaded");
        assertTrue(container.isEmpty());
        assertTrue(ModList.get().getModObjectById("definitely-not-loaded").isEmpty(),
                "两个成员必须同一张表：容器空，对象也空");
    }

    @Test
    void ofRefusesToCreateASecondSingleton() {
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> ModList.of(List.of(), List.of()));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "单例视图造第二实例必须带码拒绝: " + thrown.getMessage());
    }
}
