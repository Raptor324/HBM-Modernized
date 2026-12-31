import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.*;
import org.gradle.work.Incremental;
import org.gradle.work.InputChanges;

@CacheableTask
public abstract class GenerateMc26Resources extends DefaultTask {
    @Internal public abstract DirectoryProperty getSources();
    @Input public abstract Property<Boolean> getItems();
    @Incremental @InputFiles @IgnoreEmptyDirectories @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getInputsJson();
    @OutputDirectory public abstract DirectoryProperty getOutput();

    @TaskAction
    public void generate(InputChanges changes) throws IOException {
        Path src = getSources().get().getAsFile().toPath();
        Path gen = src.resolve("generated/resources");
        Path main = src.resolve("main/resources");
        Path out = getOutput().get().getAsFile().toPath();
        if (!getItems().get()) {
            // The converter joins features with placements. Rebuild this small set together.
            getProject().delete(out.toFile());
            GenMc26WorldgenData.generate(gen, main, out);
            return;
        }
        var dirty = new HashSet<String>();
        boolean all = !changes.isIncremental();
        for (var change : changes.getFileChanges(getInputsJson())) {
            if (change.getNormalizedPath().endsWith("/lang/en_us.json")) all = true;
            String name = change.getFile().getName();
            if (name.endsWith(".json")) dirty.add(name.substring(0, name.length() - 5));
        }
        Mc26Items.generate(gen, main, out, all ? null : dirty);
        getLogger().lifecycle("MC26 item candidates: {}", all ? "all" : dirty.size());
    }
}
