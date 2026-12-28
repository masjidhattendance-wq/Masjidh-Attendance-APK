package com.niis.attendance;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;

public class MainActivity extends Activity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER_RESULT_CODE = 1001;

    // Back animation: முந்தைய பக்கங்களின் படங்கள்
    private ImageView previousPage;
    private final ArrayList<Bitmap> pageShots = new ArrayList<>();
    private Bitmap lastTapShot;
    private boolean overlayOpen = false;
    private float downX, downY;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ஆப் திறந்தவுடன் வரும் வெள்ளை நிறத் திரையைக் கருப்பாக மாற்ற
        getWindow().getDecorView().setBackgroundColor(Color.BLACK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        // கீழே முந்தைய பக்கத்தின் படம், மேலே WebView
        previousPage = new ImageView(this);
        previousPage.setScaleType(ImageView.ScaleType.FIT_XY);
        previousPage.setVisibility(View.GONE);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(previousPage, new FrameLayout.LayoutParams(-1, -1));
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        registerBackGesture();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setDatabaseEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);

        // PDF மற்றும் PNG Photo டவுன்லோடிற்கான Bridge
        webView.addJavascriptInterface(new WebAppInterface(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient());

        // Photo Upload மற்றும் Backup கோப்புத் தெரிவு வேலை செய்ய onShowFileChooser
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                WebView webView,
                ValueCallback<Uri[]> filePathCallback,
                FileChooserParams fileChooserParams
            ) {
                if (MainActivity.this.filePathCallback != null) {
                    MainActivity.this.filePathCallback.onReceiveValue(null);
                }
                MainActivity.this.filePathCallback = filePathCallback;

                // HTML கேட்பது photo-வா அல்லது backup கோப்பா என்று பார்த்தல்
                boolean imagesOnly = false;
                for (String type : fileChooserParams.getAcceptTypes()) {
                    if (type != null && type.startsWith("image")) imagesOnly = true;
                }

                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType(imagesOnly ? "image/*" : "*/*");
                if (fileChooserParams.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }

                try {
                    startActivityForResult(
                        Intent.createChooser(intent, imagesOnly ? "Select Photo" : "Select Files"),
                        FILE_CHOOSER_RESULT_CODE
                    );
                } catch (Exception e) {
                    MainActivity.this.filePathCallback = null;
                    Toast.makeText(MainActivity.this, "Cannot open files", Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
        });

        // உங்கள் GitHub Pages லிங்க்
        webView.loadUrl("https://masjidhattendance-wq.github.io/Masjidh-Marking-/");
    }

    // தேர்ந்தெடுத்த கோப்புகளை WebView-க்கு அனுப்புதல் (ஒன்று அல்லது பல)
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_RESULT_CODE) {
            if (filePathCallback == null) return;
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                ClipData clip = data.getClipData();
                if (clip != null) {
                    results = new Uri[clip.getItemCount()];
                    for (int i = 0; i < clip.getItemCount(); i++) {
                        results[i] = clip.getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    // ஒரு button-ஐத் தட்டும்போது, பக்கம் மாறும் முன் அதன் படத்தை எடுத்தல்
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
        } else if (event.getAction() == MotionEvent.ACTION_UP) {
            int slop = ViewConfiguration.get(this).getScaledTouchSlop();
            if (Math.abs(event.getX() - downX) < slop && Math.abs(event.getY() - downY) < slop) {
                lastTapShot = takeShot();
            }
        }
        return super.dispatchTouchEvent(event);
    }

    private Bitmap takeShot() {
        if (Build.VERSION.SDK_INT < 34 || webView == null || webView.getWidth() == 0) return null;
        try {
            Bitmap shot = Bitmap.createBitmap(webView.getWidth() * 3 / 4, webView.getHeight() * 3 / 4, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(shot);
            canvas.scale(0.75f, 0.75f);
            canvas.translate(-webView.getScrollX(), -webView.getScrollY());
            webView.draw(canvas);
            return shot;
        } catch (Throwable e) {
            return null;
        }
    }

    private void registerBackGesture() {
        if (Build.VERSION.SDK_INT >= 34) {
            registerAnimatedBack();
        } else if (Build.VERSION.SDK_INT >= 33) {
            OnBackInvokedCallback callback = this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
        }
    }

    // Android 14+: விரலுடன் பக்கம் நகர்ந்து, பின்னால் முந்தைய பக்கம் தெரியும்
    private void registerAnimatedBack() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            new OnBackAnimationCallback() {
                private boolean showing = false;

                @Override
                public void onBackStarted(BackEvent event) {
                    showing = false;
                    resetPages();
                    if (overlayOpen || pageShots.isEmpty()) return;
                    Bitmap shot = pageShots.get(pageShots.size() - 1);
                    if (shot == null) return;
                    previousPage.setImageBitmap(shot);
                    previousPage.setAlpha(0.45f);
                    previousPage.setScaleX(0.93f);
                    previousPage.setScaleY(0.93f);
                    previousPage.setVisibility(View.VISIBLE);
                    showing = true;
                }

                @Override
                public void onBackProgressed(BackEvent event) {
                    if (!showing) return;
                    float side = event.getSwipeEdge() == BackEvent.EDGE_LEFT ? 1f : -1f;
                    float p = event.getProgress();
                    // தற்போதைய பக்கம் சற்றுச் சுருங்கி நகரும்; முந்தைய பக்கம் தெளிவாகும்
                    webView.setTranslationX(side * p * webView.getWidth() * 0.14f);
                    webView.setScaleX(1f - 0.10f * p);
                    webView.setScaleY(1f - 0.10f * p);
                    webView.setAlpha(1f - 0.20f * p);
                    previousPage.setAlpha(0.45f + 0.35f * p);
                    previousPage.setScaleX(0.93f + 0.05f * p);
                    previousPage.setScaleY(0.93f + 0.05f * p);
                }

                @Override
                public void onBackInvoked() {
                    if (!showing) {
                        handleBack();
                        return;
                    }
                    showing = false;
                    float side = webView.getTranslationX() >= 0 ? 1f : -1f;
                    DecelerateInterpolator smooth = new DecelerateInterpolator(1.6f);
                    previousPage.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(260).setInterpolator(smooth).start();
                    // பழைய பக்கம் ஒரு துண்டும் மீதமில்லாமல் முழுமையாக மறையும்
                    webView.animate().alpha(0f).scaleX(0.84f).scaleY(0.84f)
                        .translationX(side * webView.getWidth() * 0.30f)
                        .setDuration(220).setInterpolator(smooth)
                        .withEndAction(() -> {
                            previousPage.animate().cancel();
                            previousPage.setAlpha(1f);
                            previousPage.setScaleX(1f);
                            previousPage.setScaleY(1f);
                            previousPage.bringToFront();
                            resetWebView();
                            handleBack();
                            webView.postDelayed(() -> webView.postVisualStateCallback(0,
                                new WebView.VisualStateCallback() {
                                    @Override
                                    public void onComplete(long requestId) {
                                        webView.postDelayed(() -> uncoverPage(), 100);
                                    }
                                }), 60);
                            webView.postDelayed(() -> uncoverPage(), 900);
                        }).start();
                }

                @Override
                public void onBackCancelled() {
                    showing = false;
                    previousPage.animate().alpha(0.45f).setDuration(200).start();
                    webView.animate().translationX(0f).scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(200).setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> previousPage.setVisibility(View.GONE)).start();
                }
            });
    }

    // புதிய பக்கம் வரைந்து முடிந்ததும் படத்தை மெதுவாக நீக்குதல்
    private void uncoverPage() {
        if (previousPage.getVisibility() != View.VISIBLE) return;
        previousPage.animate().alpha(0f).setDuration(120).withEndAction(this::resetPages).start();
    }

    private void resetPages() {
        previousPage.animate().cancel();
        previousPage.setVisibility(View.GONE);
        previousPage.setAlpha(1f);
        previousPage.setScaleX(1f);
        previousPage.setScaleY(1f);
        resetWebView();
        webView.bringToFront();
    }

    private void resetWebView() {
        webView.animate().cancel();
        webView.setTranslationX(0f);
        webView.setScaleX(1f);
        webView.setScaleY(1f);
        webView.setAlpha(1f);
    }

    // Back-ஐ HTML-இன் window.appBack() உடன் இணைத்தல்
    private void handleBack() {
        if (webView == null) {
            finish();
            return;
        }
        webView.evaluateJavascript(
            "(function(){ return (typeof window.appBack === 'function') ? window.appBack() : false; })();",
            value -> {
                if (!"true".equals(value)) finish();
            });
    }

    // Android 12 மற்றும் பழைய phone-களுக்கு
    @Override
    public void onBackPressed() {
        handleBack();
    }

    // PDF & PNG Photo-வை Downloads ஃபோல்டரில் சேமிக்கும் Bridge
    public class WebAppInterface {
        // HTML சொல்வது: எத்தனை பக்கங்கள் பின்னால் உள்ளன, popup திறந்துள்ளதா
        @JavascriptInterface
        public void navState(int depth, boolean overlay) {
            runOnUiThread(() -> {
                overlayOpen = overlay;
                while (pageShots.size() > Math.max(depth, 0)) pageShots.remove(pageShots.size() - 1);
                while (pageShots.size() < depth) pageShots.add(lastTapShot);
                // நினைவகத்தைச் சேமிக்க, பழைய படங்களை நீக்குதல்
                for (int i = 0; i < pageShots.size() - 6; i++) pageShots.set(i, null);
            });
        }

        @JavascriptInterface
        public void downloadPdf(String dataUrl, String filename) {
            try {
                String cleanBase64 = dataUrl;
                String mimeType = "application/pdf";

                if (dataUrl.contains(",")) {
                    String[] parts = dataUrl.split(",", 2);
                    if (parts[0].contains("image/png")) {
                        mimeType = "image/png";
                    } else if (parts[0].contains("image/jpeg")) {
                        mimeType = "image/jpeg";
                    }
                    cleanBase64 = parts[1];
                }

                byte[] fileBytes = Base64.decode(cleanBase64, Base64.DEFAULT);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
                    values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                            if (out != null) {
                                out.write(fileBytes);
                                out.flush();
                            }
                        }
                    }
                } else {
                    File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (!downloadsDir.exists()) downloadsDir.mkdirs();
                    File file = new File(downloadsDir, filename);
                    try (FileOutputStream fos = new FileOutputStream(file)) {
                        fos.write(fileBytes);
                        fos.flush();
                    }
                }

                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Saved to Downloads: " + filename,
                    Toast.LENGTH_LONG
                ).show());

            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Download failed: " + e.getMessage(),
                    Toast.LENGTH_LONG
                ).show());
            }
        }
    }
}
