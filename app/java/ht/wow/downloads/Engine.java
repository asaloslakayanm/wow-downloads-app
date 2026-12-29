package ht.wow.downloads;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.system.Os;
import android.util.Base64;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Motè a: li lanse yt-dlp + ffmpeg epi li sere fichye yo nan telefòn nan. */
final class Engine {
    static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";
    private static final String RELEASES = "https://github.com/yt-dlp/yt-dlp/releases/";
    private static final Map<String, Process> RUNNING = new ConcurrentHashMap<>();

    private final Context app;
    private final SharedPreferences prefs;
    private final File base, python, ffmpeg, ytdlp, lib;

    private static Engine self;
    static synchronized Engine get(Context c) {
        if (self == null) self = new Engine(c.getApplicationContext());
        return self;
    }

    private Engine(Context c) {
        Links.allowHttp = c.getResources().getBoolean(R.bool.allow_http);
        app = c;
        prefs = c.getSharedPreferences("engine", Context.MODE_PRIVATE);
        base = new File(c.getNoBackupFilesDir(), "engine");
        python = new File(base, "python");
        ffmpeg = new File(base, "ffmpeg");
        ytdlp = new File(base, "yt-dlp");
        lib = new File(c.getApplicationInfo().nativeLibraryDir);
    }

    // ---------- preparasyon ----------

    synchronized void prepare() throws IOException {
        if (!base.isDirectory() && !base.mkdirs()) throw new IOException("ENOSPC engine");
        unpack("libpython.zip.so", python);
        unpack("libffmpeg.zip.so", ffmpeg);
        String bundled = readAsset("ytdlp_version.txt");
        if (!ytdlp.isFile() || version().compareTo(bundled) < 0) {
            File t = new File(base, "yt-dlp.new");
            try (InputStream in = app.getAssets().open("ytdlp.bin"); OutputStream out = new FileOutputStream(t)) { copy(in, out); }
            if (!t.renameTo(ytdlp)) throw new IOException("yt-dlp");
            prefs.edit().putString("version", bundled).commit();
        }
    }

    String version() { return prefs.getString("version", ""); }

    String shownVersion() {
        String v = version();
        try { return v.isEmpty() ? readAsset("ytdlp_version.txt") : v; } catch (IOException e) { return v; }
    }

    private String readAsset(String n) throws IOException {
        try (InputStream in = app.getAssets().open(n)) { return new String(readAll(in, 1000), StandardCharsets.UTF_8).trim(); }
    }

    private void unpack(String name, File dir) throws IOException {
        File zip = new File(lib, name);
        if (!zip.isFile()) throw new IOException("engine missing: " + name);
        String stamp = String.valueOf(zip.length());
        if (dir.isDirectory() && stamp.equals(prefs.getString(name, ""))) return;
        deleteTree(dir);
        if (!dir.mkdirs()) throw new IOException("ENOSPC " + name);
        String root = dir.getCanonicalPath() + File.separator;
        try (ZipFile z = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || e.getName().equals("__symlinks__")) continue;
                File f = new File(dir, e.getName());
                if (!f.getCanonicalPath().startsWith(root)) throw new IOException("zip");
                f.getParentFile().mkdirs();
                try (InputStream in = z.getInputStream(e); OutputStream out = new FileOutputStream(f)) { copy(in, out); }
            }
            ZipEntry links = z.getEntry("__symlinks__");
            if (links != null) {
                String text;
                try (InputStream in = z.getInputStream(links)) { text = new String(readAll(in, 1 << 20), StandardCharsets.UTF_8); }
                for (String line : text.split("\n")) {
                    int tab = line.indexOf('\t');
                    if (tab < 0) continue;
                    File f = new File(dir, line.substring(0, tab));
                    f.getParentFile().mkdirs();
                    try { Os.symlink(line.substring(tab + 1), f.getAbsolutePath()); }
                    catch (android.system.ErrnoException ex) { throw new IOException(ex); }
                }
            }
        }
        prefs.edit().putString(name, stamp).commit();
    }

    // ---------- mizajou motè a ----------

    /** Retounen vre si gen yon nouvo vèsyon ki enstale. */
    synchronized boolean update() throws IOException {
        prepare();
        HttpURLConnection c = open(RELEASES + "latest", null);
        c.setInstanceFollowRedirects(false);
        String loc = c.getHeaderField("Location");
        c.disconnect();
        if (loc == null || !loc.contains("/tag/")) throw new IOException("connection reset: github");
        String tag = loc.substring(loc.lastIndexOf('/') + 1);
        if (!tag.matches("[0-9.]+")) throw new IOException("tag");
        prefs.edit().putLong("checked", System.currentTimeMillis()).apply();
        if (tag.compareTo(version()) <= 0) return false;
        String sums = new String(fetch(RELEASES + "download/" + tag + "/SHA2-256SUMS", 1 << 20), StandardCharsets.UTF_8);
        byte[] bin = fetch(RELEASES + "download/" + tag + "/yt-dlp", 40 << 20);
        String want = "";
        for (String line : sums.split("\n")) if (line.trim().endsWith(" yt-dlp")) want = line.trim().split("\\s+")[0];
        if (want.isEmpty() || !want.equalsIgnoreCase(sha256(bin))) throw new IOException("checksum");
        File t = new File(base, "yt-dlp.new");
        try (OutputStream out = new FileOutputStream(t)) { out.write(bin); }
        if (!t.renameTo(ytdlp)) throw new IOException("rename");
        prefs.edit().putString("version", tag).commit();
        return true;
    }

    void updateIfOld() {
        if (System.currentTimeMillis() - prefs.getLong("checked", 0) < 3L * 24 * 3600 * 1000) return;
        try { update(); } catch (IOException ignored) { /* n ap eseye pita */ }
    }

    private static String sha256(byte[] b) throws IOException {
        try {
            StringBuilder s = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x & 0xff));
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    // ---------- telechajman ----------

    void cancel(String id) {
        Process p = RUNNING.get(id);
        if (p != null) p.destroy();
    }

    void download(Item it, Runnable changed) throws IOException, InterruptedException {
        it.status = Item.PREPARING;
        changed.run();
        File dir = new File(new File(app.getFilesDir(), "tmp"), it.id);
        deleteTree(dir);
        if (!dir.mkdirs()) throw new IOException("ENOSPC tmp");
        try {
            if (it.kind.equals("image")) image(it, dir, changed);
            else { prepare(); runYtdlp(it, mediaArgs(it.kind, it.quality), dir, changed); }
            stopIfCanceled(it);
            File best = null;
            File[] files = dir.listFiles();
            if (files != null) for (File f : files)
                if (f.isFile() && !Links.mime(f.getName()).isEmpty() && (best == null || f.length() > best.length())) best = f;
            if (best == null) throw new IOException("ERROR: no file");
            if (it.title.isEmpty()) it.title = best.getName().replaceFirst("\\.[^.]+$", "");
            it.status = Item.SAVING;
            changed.run();
            save(it, best);
            it.progress = 100;
            it.time = System.currentTimeMillis();
            it.status = Item.DONE;
        } finally { deleteTree(dir); }
    }

    private static void stopIfCanceled(Item it) throws InterruptedException {
        if (Item.CANCELED.equals(it.status)) throw new InterruptedException();
    }

    static List<String> mediaArgs(String kind, String quality) {
        List<String> a = new ArrayList<>();
        if (kind.equals("audio")) {
            Collections.addAll(a, "-f", "ba/b", "-S", "acodec:aac", "-x", "--audio-format", quality.equals("m4a") ? "m4a" : "mp3", "--audio-quality", "0", "--embed-metadata");
        } else {
            String res = quality.equals("best") ? "res" : "res:" + quality;
            Collections.addAll(a, "-f", "bv*+ba/b", "-S", res + ",vcodec:h264,acodec:aac,ext:mp4:m4a", "--merge-output-format", "mp4/mkv", "--remux-video", "webm>mp4/flv>mp4");
        }
        return a;
    }

    private void runYtdlp(Item it, List<String> extra, File dir, Runnable changed) throws IOException, InterruptedException {
        stopIfCanceled(it);
        List<String> cmd = new ArrayList<>(Arrays.asList(new File(lib, "libpython.so").getPath(), ytdlp.getPath(),
                "--ignore-config", "--no-playlist", "--playlist-items", "1", "--no-mtime", "--newline", "--progress", "--no-colors",
                "--socket-timeout", "30", "--retries", "10", "--fragment-retries", "10", "--concurrent-fragments", "4",
                "--windows-filenames", "--cache-dir", new File(app.getCacheDir(), "ytdlp").getPath(),
                "--js-runtimes", "quickjs:" + new File(lib, "libqjs.so").getPath(),
                "--ffmpeg-location", new File(lib, "libffmpeg.so").getPath(),
                "--print", "before_dl:WDT|%(title)s",
                "--progress-template", "download:WDP|%(progress._percent_str)s|%(progress._speed_str)s|%(progress._eta_str)s",
                "-o", new File(dir, "%(title).80B.%(ext)s").getPath()));
        cmd.addAll(extra);
        cmd.add("--");
        cmd.add(it.url);
        ProcessBuilder pb = new ProcessBuilder(cmd);
        Map<String, String> env = pb.environment();
        env.put("LD_LIBRARY_PATH", python.getPath() + "/usr/lib:" + ffmpeg.getPath() + "/usr/lib");
        env.put("SSL_CERT_FILE", python.getPath() + "/usr/etc/tls/cert.pem");
        env.put("PYTHONHOME", python.getPath() + "/usr");
        env.put("PYTHONIOENCODING", "utf-8");
        env.put("PYTHONUNBUFFERED", "1");
        env.put("HOME", base.getPath());
        env.put("TMPDIR", app.getCacheDir().getPath());
        env.put("PATH", System.getenv("PATH") + ":" + lib.getPath());
        final Process p = pb.start();
        RUNNING.put(it.id, p);
        final StringBuilder err = new StringBuilder();
        Thread t = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                String s;
                while ((s = r.readLine()) != null) synchronized (err) { if (err.length() < 20000) err.append(s).append('\n'); }
            } catch (IOException ignored) { }
        });
        t.start();
        try {
            if (Item.CANCELED.equals(it.status)) p.destroy();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String s;
                while ((s = r.readLine()) != null) { if (readLine(it, s)) changed.run(); }
            } catch (IOException e) { if (!Item.CANCELED.equals(it.status)) throw e; }
            int code = p.waitFor();
            t.join(3000);
            stopIfCanceled(it);
            synchronized (err) { if (code != 0) throw new IOException(err.toString()); }
        } finally {
            RUNNING.remove(it.id);
            p.destroy();
        }
    }

    /** Li yon liy yt-dlp ekri. Retounen vre si gen chanjman pou montre. */
    static boolean readLine(Item it, String s) {
        if (s.startsWith("WDT|")) { it.title = s.substring(4).trim(); return true; }
        if (!s.startsWith("WDP|")) return false;
        if (Item.CANCELED.equals(it.status)) return false;
        String[] f = s.split("\\|", -1);
        if (f.length < 4) return false;
        try { it.progress = (int) Float.parseFloat(f[1].replace("%", "").trim()); } catch (NumberFormatException e) { it.progress = -1; }
        it.speed = f[2].contains("N/A") || f[2].contains("Unknown") ? "" : f[2].trim();
        it.eta = f[3].contains("N/A") || f[3].contains("Unknown") ? "" : f[3].trim();
        it.status = Item.RUNNING;
        return true;
    }

    // ---------- imaj ----------

    private void image(Item it, File dir, Runnable changed) throws IOException, InterruptedException {
        if (it.url.startsWith("data:image/")) {
            int comma = it.url.indexOf(',');
            String head = it.url.substring(5, Math.max(5, comma));
            String ext = Links.imageExt(head.split(";")[0]);
            if (comma < 0 || ext.isEmpty() || !head.contains("base64")) throw new IOException("unsupported url");
            write(new File(dir, imageName("") + "." + ext), Base64.decode(it.url.substring(comma + 1), Base64.DEFAULT));
            return;
        }
        boolean video = Links.isHost(it.url, "youtube.com") || Links.isHost(it.url, "youtu.be") || Links.isHost(it.url, "tiktok.com");
        if (!video) {
            String page = grab(it, it.url, dir, changed);
            if (page == null) return;
            stopIfCanceled(it);
            String og = Links.ogImage(page);
            if (!og.isEmpty() && grab(it, Links.secure(new URL(new URL(it.url), og).toString()), dir, changed) == null) return;
        }
        stopIfCanceled(it);
        prepare();
        runYtdlp(it, Arrays.asList("--skip-download", "--write-thumbnail", "--convert-thumbnails", "jpg"), dir, changed);
    }

    private static String imageName(String url) {
        String n = url.replaceFirst("[?#].*$", "");
        n = Links.cleanName(n.substring(n.lastIndexOf('/') + 1).replaceFirst("\\.[A-Za-z0-9]{2,5}$", ""));
        return n.length() < 3 ? "Wow_" + System.currentTimeMillis() : n;
    }

    /** Si se yon imaj: li sere l epi retounen null. Si se yon paj: li retounen HTML la. */
    private String grab(Item it, String url, File dir, Runnable changed) throws IOException, InterruptedException {
        HttpURLConnection c = open(url, it.referer);
        try {
            int code = c.getResponseCode();
            if (code >= 400) {
                if (url.equals(it.url)) return "";
                throw new IOException("HTTP Error " + code);
            }
            String type = String.valueOf(c.getContentType()).split(";")[0].trim().toLowerCase(java.util.Locale.ROOT);
            try (InputStream in = c.getInputStream()) {
                if (!type.startsWith("image/")) return type.contains("html") ? new String(readAll(in, 3 << 20), StandardCharsets.UTF_8) : "";
                String ext = Links.imageExt(type);
                if (ext.isEmpty()) throw new IOException("unsupported url " + type);
                String name = imageName(url);
                if (it.title.isEmpty()) it.title = name;
                it.status = Item.RUNNING;
                changed.run();
                long total = c.getContentLength(), done = 0;
                byte[] b = new byte[65536];
                try (OutputStream out = new FileOutputStream(new File(dir, name + "." + ext))) {
                    int n;
                    while ((n = in.read(b)) > 0) {
                        stopIfCanceled(it);
                        out.write(b, 0, n);
                        done += n;
                        if (total > 0) it.progress = (int) (done * 100 / total);
                    }
                }
                return null;
            }
        } finally { c.disconnect(); }
    }

    // ---------- sere fichye a ----------

    private void save(Item it, File f) throws IOException {
        String mime = Links.mime(f.getName());
        it.mime = mime;
        it.size = f.length();
        boolean audio = mime.startsWith("audio/"), image = mime.startsWith("image/");
        String folder = audio ? Environment.DIRECTORY_MUSIC : image ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_MOVIES;
        if (Build.VERSION.SDK_INT >= 29) {
            Uri where = audio ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    : image ? MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    : MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            ContentResolver cr = app.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, f.getName());
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, folder + "/Wow Downloads");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri u = cr.insert(where, v);
            if (u == null) throw new IOException("MediaStore");
            try (InputStream in = new FileInputStream(f); OutputStream out = cr.openOutputStream(u)) {
                if (out == null) throw new IOException("MediaStore");
                copy(in, out);
            } catch (IOException e) { cr.delete(u, null, null); throw e; }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(u, done, null, null);
            it.uri = u.toString();
            return;
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(folder), "Wow Downloads");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("perm");
        String name = f.getName(), stem = name.replaceFirst("\\.[^.]+$", ""), ext = name.substring(stem.length());
        File to = new File(dir, name);
        for (int k = 1; to.exists(); k++) to = new File(dir, stem + " (" + k + ")" + ext);
        try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(to)) { copy(in, out); }
        final CountDownLatch wait = new CountDownLatch(1);
        final Uri[] got = new Uri[1];
        MediaScannerConnection.scanFile(app, new String[]{to.getPath()}, new String[]{mime}, (path, uri) -> { got[0] = uri; wait.countDown(); });
        try { wait.await(15, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        it.uri = got[0] == null ? "" : got[0].toString();
    }

    // ---------- zouti ----------

    private static HttpURLConnection open(String url, String referer) throws IOException {
        java.net.URLConnection raw = new URL(url).openConnection();
        if (!(raw instanceof HttpURLConnection)) throw new IOException("unsupported url");
        HttpURLConnection c = (HttpURLConnection) raw;
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "image/webp,image/png,image/jpeg,text/html,*/*;q=0.8");
        if (referer != null && !referer.isEmpty()) c.setRequestProperty("Referer", referer);
        return c;
    }

    private static byte[] fetch(String url, int max) throws IOException {
        HttpURLConnection c = open(url, null);
        try (InputStream in = c.getInputStream()) { return readAll(in, max); } finally { c.disconnect(); }
    }

    private static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[32768];
        int n;
        while (o.size() < max && (n = in.read(b)) > 0) o.write(b, 0, n);
        return o.toByteArray();
    }

    private static void write(File f, byte[] b) throws IOException { try (OutputStream o = new FileOutputStream(f)) { o.write(b); } }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[131072];
        int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }

    static void deleteTree(File f) {
        // Pa swiv lyen senbolik yo: File.delete() efase lyen an sèlman.
        File[] kids = isLink(f) ? null : f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }

    private static boolean isLink(File f) {
        try { return android.system.OsConstants.S_ISLNK(Os.lstat(f.getPath()).st_mode); }
        catch (android.system.ErrnoException e) { return false; }
    }
}
