package at.mboes.handyscan;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;

public class MainActivity extends Activity {
    static final String ORIGIN = "https://appassets.androidplatform.net";
    static final String START = ORIGIN + "/assets/www/index.html";
    private static final int REQ_FILE = 1, REQ_NOTIF = 2;

    private KeepVisibleWebView web;
    private WebViewAssetLoader loader;
    private ValueCallback<Uri[]> fileCb;
    private Uri captureUri;
    private String bridgeJs;
    private boolean docStart;
    Bridge bridge;
    static volatile boolean visible;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WebView.setWebContentsDebuggingEnabled(true);
        loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new KeepVisibleWebView(this);
        web.setBackgroundColor(Color.parseColor("#f6f5f1"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setOffscreenPreRaster(true);

        // Renderer auch bei unsichtbarer App wichtig halten, damit Android ihn nicht abwürgt
        web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false);

        bridge = new Bridge(this);
        web.addJavascriptInterface(bridge, "HandyscanAndroid");
        bridgeJs = readAsset("bridge.js");
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, bridgeJs, Collections.singleton(ORIGIN));
            docStart = true;
        }

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.toString().startsWith(ORIGIN)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }

            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap fav) {
                if (!docStart && url.startsWith(ORIGIN)) v.evaluateJavascript(bridgeJs, null);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (!docStart && url.startsWith(ORIGIN)) v.evaluateJavascript(bridgeJs, null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i("Handyscan", m.message() + " @" + m.sourceId() + ":" + m.lineNumber());
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    Intent i;
                    if (p.isCaptureEnabled()) {
                        i = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
                        captureUri = newVideoUri();
                        if (captureUri != null) {
                            i.putExtra(MediaStore.EXTRA_OUTPUT, captureUri);
                            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        }
                    } else {
                        captureUri = null;
                        i = p.createIntent();
                        i.setType("video/*");
                    }
                    startActivityForResult(i, REQ_FILE);
                    return true;
                } catch (Exception e) {
                    Log.e("Handyscan", "Dateiauswahl", e);
                    fileCb = null;
                    return false;
                }
            }
        });

        if (state != null) web.restoreState(state);
        else web.loadUrl(START);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    /** Leerer Eintrag in Filme/Handyscan, damit das aufgenommene Video in der Galerie bleibt
     *  und später für „Fortsetzen“ wieder ausgewählt werden kann. */
    private Uri newVideoUri() {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Video.Media.DISPLAY_NAME, "Scan_" + System.currentTimeMillis() + ".mp4");
            cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            cv.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Handyscan");
            return getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean hasData(Uri u) {
        try (android.content.res.AssetFileDescriptor fd = getContentResolver().openAssetFileDescriptor(u, "r")) {
            return fd != null && fd.getLength() != 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_FILE) { super.onActivityResult(req, res, data); return; }
        Uri[] result = null;
        if (res == RESULT_OK) {
            if (captureUri != null) {
                if (hasData(captureUri)) result = new Uri[]{captureUri};
                else if (data != null && data.getData() != null) {
                    // Kamera-App hat den vorgegebenen Speicherort ignoriert
                    deleteQuiet(captureUri);
                    result = new Uri[]{data.getData()};
                }
            } else {
                result = WebChromeClient.FileChooserParams.parseResult(res, data);
            }
        } else if (captureUri != null) {
            deleteQuiet(captureUri);
        }
        captureUri = null;
        if (fileCb != null) fileCb.onReceiveValue(result);
        fileCb = null;
    }

    private void deleteQuiet(Uri u) {
        try { getContentResolver().delete(u, null, null); } catch (Exception ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        getSystemService(android.app.NotificationManager.class).cancel(ScanService.ID_DONE);
    }

    @Override
    protected void onPause() {
        visible = false;
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (bridge.isBusy()) {
            // Nicht beenden, sonst bricht das Zusammensetzen ab
            moveTaskToBack(true);
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        ScanService.stop(this);
        if (web != null) {
            web.removeJavascriptInterface("HandyscanAndroid");
            web.destroy();
        }
        super.onDestroy();
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }
}
