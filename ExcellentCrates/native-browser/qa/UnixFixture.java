import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;
import java.nio.file.Files;
import java.nio.file.Path;

/** Test-only runner for hosts without permission to create symlinks. */
public final class UnixFixture {
    public static void main(String[] args) throws Exception {
        try (var fs = Jimfs.newFileSystem(Configuration.unix())) {
            var root = Files.createDirectory(fs.getPath("/fixture"));
            Class.forName("dev.igs.crates." + args[0])
                .getMethod("runFixture", Path.class, String[].class)
                .invoke(null, root, args);
        }
    }
}
