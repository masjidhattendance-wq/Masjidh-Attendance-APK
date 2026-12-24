
package com.niis.attendance;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.*;
import android.widget.Toast;

import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;

public class MainActivity extends Activity {

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    private static final int FILE_REQUEST = 1;

    private static final String WEBSITE =
        "https://masjidhattendance-wq.github.io/Masjidh-Marking-/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        web = new WebView(this);
        setContentView(web);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setTextZoom(100);
        settings.setAllowFileAccess(true);

        web.addJavascriptInterface(new Bridge(), "AndroidBridge");

        web.setWebViewClient(new WebViewClient());

        web.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onShowFileChooser(
                WebView view,
                ValueCallback<Uri[]> callback,
                FileChooserParams params
            ) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }

                fileCallback = callback;

                try {
                    Intent intent = params.createIntent();
                    startActivityForResult(intent, FILE_REQUEST);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        web.loadUrl(WEBSITE);
    }

    @Override
    protected void onActivityResult(
        int requestCode,
        int resultCode,
        Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_REQUEST && fileCallback != null) {
            Uri[] results =
                WebChromeClient.FileChooserParams.parseResult(
                    resultCode, data
                );

            fileCallback.onReceiveValue(results);
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript(
            "window.appBack ? window.appBack() : false",
            result -> {
                if (!"true".equals(result)) {
                    if (web.canGoBack()) {
                        web.goBack();
                    } else {
                        finish();
                    }
                }
            }
        );
    }

    private class Bridge {

        @JavascriptInterface
        public void downloadPdf(String dataUri, String name) {
            try {
                String safeName = name.replaceAll("[\\\\/:*?\"<>|]", "_");

                byte[] bytes = android.util.Base64.decode(
                    dataUri.substring(dataUri.indexOf(",") + 1),
                    android.util.Base64.DEFAULT
                );

                OutputStream output;

                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(
                        MediaStore.Downloads.DISPLAY_NAME,
                        safeName
                    );
                    values.put(
                        MediaStore.Downloads.MIME_TYPE,
                        "application/pdf"
                    );
                    values.put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS
                    );

                    Uri uri = getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        values
                    );

                    if (uri == null) {
                        throw new Exception("File creation failed");
                    }

                    output = getContentResolver().openOutputStream(uri);

                } else {
                    File folder = getExternalFilesDir(
                        Environment.DIRECTORY_DOWNLOADS
                    );

                    output = new FileOutputStream(
                        new File(folder, safeName)
                    );
                }

                if (output == null) {
                    throw new Exception("Cannot open file");
                }

                output.write(bytes);
                output.close();

                showToast("PDF saved: " + safeName);

            } catch (Exception e) {
                showToast("PDF save failed");
            }
        }
    }

    private void showToast(String message) {
        runOnUiThread(() ->
            Toast.makeText(
                MainActivity.this,
                message,
                Toast.LENGTH_LONG
            ).show()
        );
    }

    @Override
    protected void onDestroy() {
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }

        if (web != null) {
            web.destroy();
        }

        super.onDestroy();
    }
}
