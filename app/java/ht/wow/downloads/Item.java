package ht.wow.downloads;

import org.json.JSONException;
import org.json.JSONObject;

/** Yon telechajman nan lis la. */
final class Item {
    static final String QUEUED = "queued", PREPARING = "preparing", RUNNING = "running",
            SAVING = "saving", DONE = "done", ERROR = "error", CANCELED = "canceled";

    String id = "", url = "", referer = "", kind = "video", quality = "720";
    String title = "", mime = "", uri = "", speed = "", eta = "", error = "";
    volatile String status = QUEUED;
    volatile int progress = -1;
    long size, time;

    boolean active() {
        return QUEUED.equals(status) || PREPARING.equals(status) || RUNNING.equals(status) || SAVING.equals(status);
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("url", url).put("referer", referer).put("kind", kind)
                .put("quality", quality).put("title", title).put("mime", mime).put("uri", uri)
                .put("speed", speed).put("eta", eta).put("error", error).put("status", status)
                .put("progress", progress).put("size", size).put("time", time);
    }

    static Item fromJson(JSONObject o) {
        Item i = new Item();
        i.id = o.optString("id"); i.url = o.optString("url"); i.referer = o.optString("referer");
        i.kind = o.optString("kind", "video"); i.quality = o.optString("quality", "720");
        i.title = o.optString("title"); i.mime = o.optString("mime"); i.uri = o.optString("uri");
        i.error = o.optString("error"); i.status = o.optString("status", ERROR);
        i.progress = o.optInt("progress", -1); i.size = o.optLong("size"); i.time = o.optLong("time");
        return i;
    }
}
