package net.minecraftforge.client.model.generators;


/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28（client/model/generators；上游字节 mojmap+SRG→intermediary 投影后反编译移植）
 */
import com.google.common.base.Preconditions;
import net.minecraft.class_2960;
import net.minecraftforge.client.model.generators.ModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;

public abstract class ModelFile {
    protected class_2960 location;

    protected ModelFile(class_2960 location) {
        this.location = location;
    }

    protected abstract boolean exists();

    public class_2960 getLocation() {
        this.assertExistence();
        return this.location;
    }

    public void assertExistence() {
        Preconditions.checkState((boolean)this.exists(), (String)"Model at %s does not exist", (Object)this.location);
    }

    public class_2960 getUncheckedLocation() {
        return this.location;
    }

    public static class ExistingModelFile
    extends ModelFile {
        private final ExistingFileHelper existingHelper;

        public ExistingModelFile(class_2960 location, ExistingFileHelper existingHelper) {
            super(location);
            this.existingHelper = existingHelper;
        }

        @Override
        protected boolean exists() {
            if (this.getUncheckedLocation().method_12832().contains(".")) {
                return this.existingHelper.exists(this.getUncheckedLocation(), (ExistingFileHelper.IResourceType)ModelProvider.MODEL_WITH_EXTENSION);
            }
            return this.existingHelper.exists(this.getUncheckedLocation(), (ExistingFileHelper.IResourceType)ModelProvider.MODEL);
        }
    }

    public static class UncheckedModelFile
    extends ModelFile {
        public UncheckedModelFile(String location) {
            this(class_2960.method_60654(location));
        }

        public UncheckedModelFile(class_2960 location) {
            super(location);
        }

        @Override
        protected boolean exists() {
            return true;
        }
    }
}

