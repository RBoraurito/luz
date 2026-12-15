package doapp.luz;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import org.json.*;

final class Library {
    private final Context context;
    private final AtomicFile catalog;
    private volatile List<Item> items;

    static final class Import {
        final List<Item> items;
        final String data;
        Import(String data) throws JSONException {
            this.data=data;
            items=Catalog.parse(data);
        }
    }

    Library(Context ctx) throws Exception {
        context = ctx;
        catalog = new AtomicFile(new File(ctx.getFilesDir(),"catalog.json"));
        if (catalog.getBaseFile().exists()) {
            try { items = Catalog.parse(Sources.read(catalog.openRead(),4000000)); return; }
            catch (Exception ignored) {}
        }
        defaults();
    }

    void defaults() throws Exception {
        items = Catalog.parse(Sources.read(context.getAssets().open("catalog.json"),4000000));
    }
    synchronized void replace(Import next) throws Exception {
        write(catalog,next.data);
        items = next.items;
    }
    synchronized void reset() throws Exception { defaults(); catalog.delete(); }

    List<Item> group(String group) {
        List<Item> list = new ArrayList<>();
        for (Item item : items) if (item.group.equals(group)) list.add(item);
        return list;
    }

    private void write(AtomicFile f, String data) throws IOException {
        FileOutputStream out = f.startWrite();
        try {
            out.write(data.getBytes("UTF-8"));
            f.finishWrite(out);
        } catch (IOException ex) {
            f.failWrite(out);
            throw ex;
        }
    }
}
