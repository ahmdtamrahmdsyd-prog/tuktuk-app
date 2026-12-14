package com.mohmed.tuktukzabola;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.webkit.ConsoleMessage;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * توك توك زعبوله.
 *
 * Engine (2-babylon.js), loaders, the three Draco decoder files and every
 * model live in assets/www and are served to the WebView from a fake https
 * origin through shouldInterceptRequest, so the game boots from local storage
 * with no download at all.
 *
 * Only index.html (the game code) is refreshed from the server in the
 * background on every open, and the copy that was fetched is what the next
 * open runs. A new page is adopted only when every asset it references is
 * already bundled, so a server change can never point the app at a file it
 * does not ship. Offline, the last good copy (or the bundled one) is used.
 */
public class MainActivity extends Activity {

    private static final String TAG = "TUKTUK";
    private static final String HOST = "tuktuk.local";
    private static final String REMOTE = "https://ahmdtamrahmdsyd-prog.github.io/tuktuk/index.html";
    private static final String CACHE = "game.html";

    private static final Pattern REFS = Pattern.compile(
            "[\"']([A-Za-z0-9_.\\-]+\\.(?:glb|gltf|js|wasm|png|jpg|jpeg|webp|json|css|mp3|ogg))[\"']");

    private WebView web;
    private FrameLayout overlay;
    private TextView overlayStatus;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int ticks;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#1a1410"));

        WebView.setWebContentsDebuggingEnabled(true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serve(request == null ? null : request.getUrl());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                Log.i(TAG, "page finished: " + url + " h=" + view.getContentHeight());
                dumpState("onPageFinished");
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                Log.w(TAG, "load error " + error.getErrorCode() + " " + error.getDescription()
                        + " for " + (request == null ? "?" : request.getUrl()));
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                            WebResourceResponse errorResponse) {
                Log.w(TAG, "http " + errorResponse.getStatusCode() + " for "
                        + (request == null ? "?" : request.getUrl()));
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request == null ? null : request.getUrl();
                return u == null || !HOST.equals(u.getHost());
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i(TAG, "console[" + m.messageLevel() + "] " + m.message()
                        + " @" + m.sourceId() + ":" + m.lineNumber());
                return true;
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Native "still working" panel. The page's own boot bar cannot move while
        // the engine code is being parsed (the JS thread is busy), so the app
        // shows honest, moving progress of its own until the page reports ready.
        overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.parseColor("#14110e"));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = new TextView(this);
        title.setText("توك توك زعبوله");
        title.setTextColor(Color.parseColor("#f0d24a"));
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        overlayStatus = new TextView(this);
        overlayStatus.setText("بنفتح اللعبة…");
        overlayStatus.setTextColor(Color.parseColor("#c2b394"));
        overlayStatus.setTextSize(15);
        overlayStatus.setGravity(Gravity.CENTER);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        int w = (int) (240 * getResources().getDisplayMetrics().density);
        box.addView(title);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = (int) (12 * getResources().getDisplayMetrics().density);
        box.addView(overlayStatus, slp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                w, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = (int) (14 * getResources().getDisplayMetrics().density);
        box.addView(bar, blp);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(box, clp);
        root.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        immersive();
        ui.postDelayed(pollReady, 800);
        Log.i(TAG, "webview pkg: " + (android.os.Build.VERSION.SDK_INT >= 26 && WebView.getCurrentWebViewPackage() != null
                ? WebView.getCurrentWebViewPackage().versionName : "?")
                + " sdk=" + android.os.Build.VERSION.SDK_INT);

        if (overlayStatus != null) overlayStatus.setText("بندوّر على تحديث…");
        final String cached = currentHtml();
        Log.i(TAG, "cached page: " + cached.length() + " chars");

        // Ask the server first, but only for about two and a half seconds: a page
        // that arrives in that window is what this open runs, so a change shipped
        // to the server shows up on the very next open. Anything slower, or no
        // network, falls straight through to the cached copy.
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                final String page = resolvePage(cached);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (overlayStatus != null) overlayStatus.setText("بنجهّز المحرك…");
                        web.loadDataWithBaseURL("https://" + HOST + "/", page, "text/html", "utf-8", null);
                    }
                });
            }
        }, "page-resolve");
        t.setDaemon(true);
        t.start();

        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                dumpState("t+6s");
            }
        }, 6000);
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                dumpState("t+12s");
            }
        }, 12000);
    }

    private final Runnable pollReady = new Runnable() {
        @Override
        public void run() {
            ticks++;
            if (overlayStatus != null) {
                if (ticks == 5) overlayStatus.setText("بنجهّز المحرك…");
                else if (ticks == 25) overlayStatus.setText("بنبني الشارع…");
                else if (ticks == 90) overlayStatus.setText("لسه شغال… أول فتحة بتكون أبطأ من كده");
            }
            if (web != null) {
                try {
                    web.evaluateJavascript("!!(window.READY)", new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String v) {
                            if ("true".equals(v)) hideOverlay("page ready after " + ticks + " ticks");
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
            if (ticks < 900) ui.postDelayed(this, 800);
        }
    };

    private void hideOverlay(String why) {
        if (overlay == null || overlay.getVisibility() != View.VISIBLE) return;
        Log.i(TAG, "hide boot panel: " + why);
        ui.removeCallbacks(pollReady);
        overlay.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (overlay != null) {
                    overlay.setVisibility(View.GONE);
                    overlay = null;
                }
            }
        }).start();
    }

    private void dumpState(final String why) {
        if (web == null || !web.isAttachedToWindow()) return;
        try {
            dumpState0(why);
        } catch (Throwable t) {
            Log.w(TAG, "dumpState failed: " + t);
        }
    }

    private void dumpState0(final String why) {
        web.evaluateJavascript(
                "(function(){try{var o=document.getElementById('bootOverlay'),b=document.getElementById('errBox'),c=document.getElementById('c');"
                        + "return JSON.stringify({w:'" + why + "',url:location.href,"
                        + "kids:document.body?document.body.children.length:-1,"
                        + "boot:o?o.style.display:'none',bootBg:o?getComputedStyle(o).backgroundColor:'',"
                        + "err:b?b.textContent.slice(0,200):'',babylon:typeof BABYLON,ready:!!window.READY,"
                        + "canvas:c?(c.width+'x'+c.height):'none',gl:(function(){try{var x=document.createElement('canvas');"
                        + "return !!(x.getContext('webgl2')||x.getContext('webgl'));}catch(e){return 'ex';}})()"
                        + "});}catch(e){return 'DUMPERR '+e.message;}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        Log.i(TAG, "state " + why + ": " + value);
                    }
                });
    }

    /* ---------- the game page: last fetched copy, else the bundled one ---------- */

    private String currentHtml() {
        File f = new File(getFilesDir(), CACHE);
        if (f.exists() && f.length() > 1000) {
            try {
                String s = readFile(f);
                if (s != null && s.length() > 1000) return s;
            } catch (Throwable ignored) {
            }
        }
        try {
            return readAsset("www/index.html");
        } catch (Throwable e) {
            Log.e(TAG, "bundled page unreadable", e);
            return "<html><body style=\"background:#1a1410;color:#fff;font-family:sans-serif;padding:24px\">"
                    + "تعذر تحميل اللعبة.</body></html>";
        }
    }

    private String resolvePage(String cached) {
        long started = System.currentTimeMillis();
        try {
            String remote = fetch(REMOTE + "?t=" + System.currentTimeMillis());
            long took = System.currentTimeMillis() - started;
            if (remote == null || remote.length() < 1000) {
                Log.i(TAG, "page: server gave nothing in " + took + " ms, using cached (" + cached.length() + " chars)");
                return cached;
            }
            if (remote.indexOf("BABYLON") < 0 && remote.indexOf("babylon") < 0) {
                Log.w(TAG, "page: REJECTED server page - it does not look like the game");
                return cached;
            }
            String missing = missingAsset(remote);
            if (missing != null) {
                Log.w(TAG, "page: REJECTED server page - it needs " + missing
                        + ", which this build does not ship. Using cached (" + cached.length() + " chars)");
                return cached;
            }
            if (remote.equals(cached)) {
                Log.i(TAG, "page: server page is the one we already have (" + remote.length() + " chars, " + took + " ms)");
                return cached;
            }
            writeAtomic(new File(getFilesDir(), CACHE), remote);
            Log.i(TAG, "page: using the fresh page from the server for this open ("
                    + remote.length() + " chars, " + took + " ms)");
            return remote;
        } catch (Throwable t) {
            long took = System.currentTimeMillis() - started;
            Log.i(TAG, "page: fetch failed after " + took + " ms (" + t.getClass().getSimpleName()
                    + "), using cached (" + cached.length() + " chars)");
            return cached;
        }
    }

    /** null when every file the page references is bundled, otherwise the first missing name. */
    private String missingAsset(String html) {
        Set<String> have = new HashSet<String>();
        try {
            String[] list = getAssets().list("www");
            if (list == null) return "assets/www (unreadable)";
            for (String n : list) have.add(n);
        } catch (IOException e) {
            return "assets/www (" + e.getMessage() + ")";
        }
        Matcher m = REFS.matcher(html);
        while (m.find()) {
            if (!have.contains(m.group(1))) return m.group(1);
        }
        return null;
    }

    private static String fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(1500);
        c.setReadTimeout(2500);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Cache-Control", "no-cache");
        c.setRequestProperty("Accept", "text/html");
        try {
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static String readFile(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private static void writeAtomic(File f, String s) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        out.write(s.getBytes("UTF-8"));
        out.getFD().sync();
        out.close();
        if (f.exists() && !f.delete()) Log.w(TAG, "could not delete old page");
        if (!tmp.renameTo(f)) {
            Log.w(TAG, "rename failed, writing in place");
            FileOutputStream o2 = new FileOutputStream(f);
            o2.write(s.getBytes("UTF-8"));
            o2.close();
            tmp.delete();
        }
    }

    /* ---------- assets ---------- */

    private String readAsset(String path) throws IOException {
        InputStream in = getAssets().open(path);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private void immersive() {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) immersive();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.setVisibility(View.GONE);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private WebResourceResponse serve(Uri u) {
        if (u == null) return null;
        // The page itself arrives as a data: URL (that is how loadDataWithBaseURL
        // hands it to the WebView), and blob:/about: belong to the engine. Those
        // must be left to the WebView: answering them with a 404 blanks the page.
        String scheme = u.getScheme();
        if (scheme == null) return null;
        scheme = scheme.toLowerCase();
        if (!scheme.equals("http") && !scheme.equals("https")) return null;
        // Every http(s) request must be one of our own bundled files. Anything
        // else is refused, so the game can never depend on the network.
        if (!HOST.equals(u.getHost())) return notFound();

        String path = u.getPath();
        if (path == null || path.length() == 0 || path.equals("/")) path = "/index.html";
        if (path.startsWith("/")) path = path.substring(1);
        if (path.contains("..")) return notFound();

        try {
            InputStream in = getAssets().open("www/" + path);
            Map<String, String> h = new HashMap<String, String>();
            h.put("Access-Control-Allow-Origin", "*");
            h.put("Cache-Control", "no-store");
            String mime = mimeOf(path);
            String charset = (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json"))
                    ? "utf-8" : null;
            return new WebResourceResponse(mime, charset, 200, "OK", h, in);
        } catch (Exception e) {
            Log.w(TAG, "missing asset: " + path);
            return notFound();
        }
    }

    private static WebResourceResponse notFound() {
        Map<String, String> h = new HashMap<String, String>();
        h.put("Access-Control-Allow-Origin", "*");
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", h,
                new ByteArrayInputStream(new byte[0]));
    }

    private static String mimeOf(String n) {
        if (n.endsWith(".html") || n.endsWith(".htm")) return "text/html";
        if (n.endsWith(".js")) return "application/javascript";
        if (n.endsWith(".wasm")) return "application/wasm";
        if (n.endsWith(".glb")) return "model/gltf-binary";
        if (n.endsWith(".gltf")) return "model/gltf+json";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".json")) return "application/json";
        if (n.endsWith(".css")) return "text/css";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".ogg")) return "audio/ogg";
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".ttf")) return "font/ttf";
        if (n.endsWith(".woff")) return "font/woff";
        if (n.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }
}
