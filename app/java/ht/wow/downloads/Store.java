package ht.wow.downloads;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** Kenbe lis telechajman yo, menm apre aplikasyon an fèmen. */
final class Store {
    private static final List<Item> ITEMS = new ArrayList<>();
    private static AtomicFile file;

    static synchronized void init(Context c) {
        if (file != null) return;
        file = new AtomicFile(new File(c.getFilesDir(), "items.json"));
        try {
            JSONArray a = new JSONArray(new String(file.readFully(), StandardCharsets.UTF_8));
            for (int k = 0; k < a.length(); k++) {
                Item i = Item.fromJson(a.getJSONObject(k));
                if (i.active()) { i.status = Item.ERROR; i.error = "interrupted"; }
                ITEMS.add(i);
            }
        } catch (IOException | JSONException ignored) { /* premye fwa */ }
    }

    static synchronized void add(Item i) { ITEMS.add(0, i); save(); }
    static synchronized void remove(Item i) { ITEMS.remove(i); save(); }

    static synchronized Item get(String id) {
        for (Item i : ITEMS) if (i.id.equals(id)) return i;
        return null;
    }

    static synchronized int activeCount() {
        int n = 0;
        for (Item i : ITEMS) if (i.active()) n++;
        return n;
    }

    static synchronized Item firstRunning() {
        for (Item i : ITEMS) if (i.active() && !Item.QUEUED.equals(i.status)) return i;
        return null;
    }

    static synchronized String json() {
        JSONArray a = new JSONArray();
        try { for (Item i : ITEMS) a.put(i.toJson()); } catch (JSONException ignored) { }
        return a.toString();
    }

    static synchronized void save() {
        if (file == null) return;
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(json().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (IOException e) {
            if (out != null) file.failWrite(out);
        }
    }
    private Store() { }
}
