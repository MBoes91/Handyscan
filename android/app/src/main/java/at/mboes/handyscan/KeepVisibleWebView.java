package at.mboes.handyscan;

import android.content.Context;
import android.view.View;
import android.webkit.WebView;

/**
 * WebView, die sich nie als „verdeckt“ meldet. Sonst drosselt bzw. pausiert Chromium
 * Timer und Videodekodierung, sobald die App im Hintergrund ist oder der Bildschirm ausgeht.
 */
public class KeepVisibleWebView extends WebView {
    public KeepVisibleWebView(Context c) {
        super(c);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(View.VISIBLE);
    }
}
