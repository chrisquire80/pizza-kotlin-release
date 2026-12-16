package app.pizza.coach;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;

final class ExportFiles {
    static final int MAX_BYTES = 5_000_000;
    private ExportFiles() {}

    static File writeCache(Context ctx, String name, byte[] data) throws Exception {
        File dir = new File(ctx.getCacheDir(), "export");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("cache");
        File[] old = dir.listFiles();
        if (old != null) {
            for (File f : old) { if (!f.getName().equals(name)) f.delete(); }
        }
        File out = new File(dir, name);
        try (FileOutputStream os = new FileOutputStream(out)) {
            os.write(data);
        }
        return out;
    }
}
