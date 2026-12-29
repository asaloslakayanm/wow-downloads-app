package ht.wow.downloads;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView ui, web;
    private LinearLayout browser;
    private EditText address;
    private ProgressBar bar;
    private boolean uiReady;
    private String pendingUrl = "", pendingTab = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Store.init(this);
        Links.allowHttp = getResources().getBoolean(R.bool.allow_http);
        FrameLayout root = new FrameLayout(this);
        ui = new WebView(this);
        setupUi();
        root.addView(ui, new FrameLayout.LayoutParams(-1, -1));
        browser = new LinearLayout(this);
        browser.setOrientation(LinearLayout.VERTICAL);
        browser.setBackgroundColor(Color.WHITE);
        browser.setVisibility(View.GONE);
        root.addView(browser, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        ui.loadUrl("file:///android_asset/index.html");
        askPermissions();
        UpdateJob.schedule(this);
        new Thread(() -> { try { UpdateJob.check(this); } catch (IOException ignored) { /* n ap tcheke pita */ } }).start();
        if (state == null) handle(getIntent());
        new Thread(() -> {
            Engine e = Engine.get(this);
            try { e.prepare(); e.updateIfOld(); } catch (IOException ignored) { /* n ap montre erè a lè moun nan telechaje */ }
        }).start();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handle(i); }

    private void handle(Intent i) {
        if (i == null) return;
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            pendingUrl = Links.find(i.getStringExtra(Intent.EXTRA_TEXT));
            if (pendingUrl.isEmpty()) toast(t("nolink"));
        } else if (i.getStringExtra("tab") != null) pendingTab = "list".equals(i.getStringExtra("tab")) ? "list" : "home";
        else return;
        closeBrowser();
        flush();
    }

    private void flush() {
        if (!uiReady) return;
        if (!pendingUrl.isEmpty()) ui.evaluateJavascript("wdSetUrl(" + JSONObject.quote(pendingUrl) + ")", null);
        if (!pendingTab.isEmpty()) ui.evaluateJavascript("wdTab(" + JSONObject.quote(pendingTab) + ")", null);
        pendingUrl = ""; pendingTab = "";
    }

    private void askPermissions() {
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.POST_NOTIFICATIONS
                : Build.VERSION.SDK_INT <= 28 ? Manifest.permission.WRITE_EXTERNAL_STORAGE : null;
        if (p != null && checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{p}, 1);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupUi() {
        ui.getSettings().setJavaScriptEnabled(true);
        ui.getSettings().setTextZoom(100);
        ui.setOverScrollMode(View.OVER_SCROLL_NEVER);
        ui.addJavascriptInterface(new Bridge(), "WD");
        ui.setWebViewClient(new WebViewClient() {
            // Se paj aplikasyon an sèlman ki gen dwa louvri isit la.
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public void onPageFinished(WebView v, String url) { uiReady = true; flush(); }
        });
    }

    // ---------- navigatè ----------

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private Button flat(String text, String label, View.OnClickListener l) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text); b.setContentDescription(label); b.setTextColor(Color.WHITE); b.setTextSize(20);
        b.setAllCaps(false); b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(l);
        return b;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildBrowser() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFF0B0B0D);
        top.addView(flat("✕", t("close"), v -> closeBrowser()), new LinearLayout.LayoutParams(dp(48), dp(52)));
        address = new EditText(this);
        address.setSingleLine(true); address.setTextSize(14); address.setTextColor(Color.WHITE);
        address.setHintTextColor(0xFFA0A4B0); address.setHint(t("search"));
        address.setBackgroundColor(0xFF25262C); address.setPadding(dp(12), 0, dp(12), 0);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO); address.setSelectAllOnFocus(true);
        address.setOnEditorActionListener((v, a, e) -> {
            String t = address.getText().toString().trim();
            if (t.isEmpty()) return true;
            String u = Links.find(t);
            web.loadUrl(u.isEmpty() || u.startsWith("data:") ? "https://www.google.com/search?q=" + Uri.encode(t) : u);
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(), 0);
            web.requestFocus();
            return true;
        });
        top.addView(address, new LinearLayout.LayoutParams(0, dp(40), 1));
        top.addView(flat("↻", t("reload"), v -> web.reload()), new LinearLayout.LayoutParams(dp(48), dp(52)));
        browser.addView(top, new LinearLayout.LayoutParams(-1, -2));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        browser.addView(bar, new LinearLayout.LayoutParams(-1, dp(3)));

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false);
        s.setAllowContentAccess(false); s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String scheme = r.getUrl().getScheme();
                if ("https".equalsIgnoreCase(scheme)) return false;
                if (!"http".equalsIgnoreCase(scheme)) return true;
                String u = r.getUrl().toString(), safe = Links.secure(u);
                if (safe.equals(u)) return false;
                if (r.isForMainFrame()) v.loadUrl(safe);
                return true;
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) { if (!address.hasFocus()) address.setText(url); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) { bar.setProgress(p); bar.setVisibility(p >= 100 ? View.INVISIBLE : View.VISIBLE); }
        });
        web.setOnLongClickListener(v -> {
            WebView.HitTestResult h = web.getHitTestResult();
            if (h.getType() != WebView.HitTestResult.IMAGE_TYPE && h.getType() != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false;
            final String img = h.getExtra();
            if (img == null || !(img.startsWith("http") || img.startsWith("data:image/"))) return false;
            new AlertDialog.Builder(this).setTitle(t("askimg"))
                    .setPositiveButton(t("get"), (d, w) -> begin(img, web.getUrl(), "image", ""))
                    .setNegativeButton(t("no"), null).show();
            return true;
        });
        browser.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setBackgroundColor(0xFF0A4DFF);
        Button go = flat("⬇  " + t("get"), t("get"), v -> choose());
        go.setTextSize(17);
        foot.addView(go, new LinearLayout.LayoutParams(-1, dp(46)));
        TextView tip = new TextView(this);
        tip.setText(t("tip"));
        tip.setTextColor(0xFFDCE6FF); tip.setTextSize(12); tip.setGravity(Gravity.CENTER); tip.setPadding(0, 0, 0, dp(8));
        foot.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        browser.addView(foot, new LinearLayout.LayoutParams(-1, -2));
    }

    private void openBrowser(String url) {
        if (web == null) buildBrowser();
        browser.setVisibility(View.VISIBLE);
        web.onResume();
        address.setText(url);
        web.loadUrl(url);
        web.requestFocus();
    }

    private void closeBrowser() {
        if (web == null || browser.getVisibility() != View.VISIBLE) return;
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(browser.getWindowToken(), 0);
        web.loadUrl("about:blank"); // kanpe son ak videyo
        web.onPause();
        browser.setVisibility(View.GONE);
    }

    private void choose() {
        final String url = web.getUrl();
        if (url == null || !url.startsWith("http")) return;
        if (Links.isFrontPage(url)) { toast(t("first")); return; }
        final String[] names = {t("video") + " — " + t("best"), t("video") + " — 720p", t("video") + " — 360p", t("music") + " — MP3", t("image")};
        final String[][] what = {{"video", "best"}, {"video", "720"}, {"video", "360"}, {"audio", "mp3"}, {"image", ""}};
        new AlertDialog.Builder(this).setTitle(t("what"))
                .setItems(names, (d, k) -> begin(url, "", what[k][0], what[k][1])).show();
    }

    private void begin(String url, String referer, String kind, String quality) {
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            askPermissions();
            toast(t("perm"));
            return;
        }
        DownloadService.enqueue(this, Links.secure(url), referer == null ? "" : referer, kind, quality);
        toast(t("begun"));
    }

    @Override public void onBackPressed() {
        if (browser.getVisibility() == View.VISIBLE) {
            if (web.canGoBack() && !"about:blank".equals(backUrl())) web.goBack(); else closeBrowser();
            return;
        }
        ui.evaluateJavascript("wdBack()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    private String backUrl() {
        android.webkit.WebBackForwardList l = web.copyBackForwardList();
        int k = l.getCurrentIndex() - 1;
        return k < 0 ? "about:blank" : l.getItemAtIndex(k).getUrl();
    }

    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); }
    @Override protected void onResume() { super.onResume(); if (web != null && browser.getVisibility() == View.VISIBLE) web.onResume(); }
    @Override protected void onDestroy() {
        if (web != null) { ((ViewGroup) web.getParent()).removeView(web); web.destroy(); }
        ((ViewGroup) ui.getParent()).removeView(ui);
        ui.destroy();
        super.onDestroy();
    }

    private String t(String k) { return T.s(this, k); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void view(Item i, boolean share) {
        if (TextUtils.isEmpty(i.uri)) { toast(t("nofile")); return; }
        Uri u = Uri.parse(i.uri);
        Intent n;
        if (share) {
            n = new Intent(Intent.ACTION_SEND).setType(i.mime).putExtra(Intent.EXTRA_STREAM, u);
            n.setClipData(ClipData.newRawUri("", u));
        } else n = new Intent(Intent.ACTION_VIEW).setDataAndType(u, i.mime);
        n.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(share ? Intent.createChooser(n, t("share")) : n); }
        catch (ActivityNotFoundException | SecurityException e) { toast(t("noapp")); }
    }

    /** Pon ant paj index.html la ak Android. */
    private final class Bridge {
        @JavascriptInterface public String newVersion() { return UpdateJob.available(MainActivity.this); }
        @JavascriptInterface public void getNew(String how) {
            runOnUiThread(() -> {
                Toast.makeText(MainActivity.this, how, Toast.LENGTH_LONG).show();
                UpdateJob.clear(MainActivity.this);
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(UpdateJob.apkUrl(MainActivity.this)))); }
                catch (ActivityNotFoundException e) { toast(t("noapp")); }
            });
        }
        @JavascriptInterface public String lang() { return T.chosen(MainActivity.this); }
        @JavascriptInterface public void setLang(String l) {
            T.set(MainActivity.this, l);
            // Navigatè a ap rebati ak nouvo lang lan pwochen fwa a.
            runOnUiThread(() -> { if (web != null) { browser.removeAllViews(); web.destroy(); web = null; } });
        }
        @JavascriptInterface public boolean tourSeen() { return T.prefs(MainActivity.this).getBoolean("tour", false); }
        @JavascriptInterface public void tourDone() { T.prefs(MainActivity.this).edit().putBoolean("tour", true).apply(); }
        @JavascriptInterface public String list() { return Store.json(); }
        @JavascriptInterface public String version() { return Engine.get(MainActivity.this).shownVersion(); }
        @JavascriptInterface public String findLink(String t) { return Links.find(t); }

        @JavascriptInterface public void start(String text, String kind, String quality) {
            runOnUiThread(() -> {
                String u = Links.find(text);
                if (u.isEmpty()) toast(t("badlink")); else begin(u, "", kind, quality);
            });
        }
        @JavascriptInterface public void paste() {
            runOnUiThread(() -> {
                ClipData c = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
                CharSequence t = c == null || c.getItemCount() == 0 ? "" : c.getItemAt(0).coerceToText(MainActivity.this);
                String u = Links.find(String.valueOf(t));
                if (u.isEmpty()) toast(t("nocopy"));
                else ui.evaluateJavascript("wdSetUrl(" + JSONObject.quote(u) + ")", null);
            });
        }
        @JavascriptInterface public void browse(String site) {
            final String u = "youtube".equals(site) ? "https://m.youtube.com/" : "facebook".equals(site) ? "https://m.facebook.com/watch/"
                    : "instagram".equals(site) ? "https://www.instagram.com/" : "pinterest".equals(site) ? "https://www.pinterest.com/"
                    : "tiktok".equals(site) ? "https://www.tiktok.com/" : "https://www.google.com/imghp";
            runOnUiThread(() -> openBrowser(u));
        }
        @JavascriptInterface public void cancel(String id) {
            Item i = Store.get(id);
            if (i == null || !i.active()) return;
            i.status = Item.CANCELED;
            Engine.get(MainActivity.this).cancel(id);
            Store.save();
        }
        @JavascriptInterface public void retry(String id) {
            Item i = Store.get(id);
            if (i != null && !i.active()) runOnUiThread(() -> DownloadService.retry(MainActivity.this, i));
        }
        @JavascriptInterface public void remove(String id) { Item i = Store.get(id); if (i != null && !i.active()) Store.remove(i); }
        @JavascriptInterface public void open(String id) { Item i = Store.get(id); if (i != null) runOnUiThread(() -> view(i, false)); }
        @JavascriptInterface public void share(String id) { Item i = Store.get(id); if (i != null) runOnUiThread(() -> view(i, true)); }
        @JavascriptInterface public void update() {
            new Thread(() -> {
                String m;
                try { m = Engine.get(MainActivity.this).update() ? "up_new" : "up_same"; }
                catch (IOException e) { m = "up_fail"; }
                final String msg = m;
                runOnUiThread(() -> { if (!isDestroyed()) ui.evaluateJavascript("wdUpdated(" + JSONObject.quote(msg) + ")", null); });
            }).start();
        }
    }
}
