package uz.argos.channelapp;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private static final String CHANNEL_URL = "https://t.me/s/Argos_test_savollarii";
    private static final String ALLOWED_PREFIX = "https://t.me/s/argos_test_savollarii";
    private WebView webView;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString().toLowerCase();

                // Faqat shu kanalning veb-ko'rinishi va sahifalash (?before=...) havolalariga ruxsat
                if (url.startsWith(ALLOWED_PREFIX)) {
                    return false;
                }

                // Boshqa kanal, foydalanuvchi profili, tg:// va tashqi havolalarni bloklash
                Toast.makeText(
                    MainActivity.this,
                    "Boshqa kanal yoki havolalarga o'tish cheklangan!",
                    Toast.LENGTH_SHORT
                ).show();
                return true;
            }
        });

        webView.loadUrl(CHANNEL_URL);
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
