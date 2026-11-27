package com.hwizz.yihuan;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String TAG = "Yihuan";
    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final int REQ_FILE = 1001;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    /** 沉浸式状态栏相关：安全区高度（物理像素）与图标明暗 */
    private int satPx = 0, sabPx = 0;
    private boolean darkIcons = false;
    private boolean pageReady = false;
    /** 屏幕密度：把物理像素换算成网页 CSS 像素（WebView 里 1 CSS px = 1 dp） */
    private float density = 3f;

    private static final Map<String, String> MIME = new HashMap<String, String>();
    static {
        MIME.put("html", "text/html");
        MIME.put("htm", "text/html");
        MIME.put("js", "application/javascript");
        MIME.put("css", "text/css");
        MIME.put("json", "application/json");
        MIME.put("png", "image/png");
        MIME.put("jpg", "image/jpeg");
        MIME.put("jpeg", "image/jpeg");
        MIME.put("webp", "image/webp");
        MIME.put("gif", "image/gif");
        MIME.put("svg", "image/svg+xml");
        MIME.put("woff", "font/woff");
        MIME.put("woff2", "font/woff2");
        MIME.put("ttf", "font/ttf");
        MIME.put("otf", "font/otf");
        MIME.put("mp4", "video/mp4");
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window win = getWindow();
        win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        // 沉浸式：状态栏 / 导航栏全透明，界面画到状态栏下面
        win.setStatusBarColor(Color.TRANSPARENT);
        win.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            win.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            win.setStatusBarContrastEnforced(false);
            win.setNavigationBarContrastEnforced(false);
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        density = getResources().getDisplayMetrics().density;
        if (density <= 0) density = 3f;
        satPx = systemDimen("status_bar_height");

        web = new WebView(this);
        web.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccess(false);
        s.setLoadsImagesAutomatically(true);
        s.setUseWideViewPort(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        if (Build.VERSION.SDK_INT >= 26) {
            s.setSafeBrowsingEnabled(false);
        }
        // 页面自己管理深浅色，禁止 WebView 的「强制深色」二次上色
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                s.setAlgorithmicDarkeningAllowed(false);
            } catch (Throwable ignored) {
            }
        }

        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new AssetClient());
        web.setWebChromeClient(new ChromeClient());

        setContentView(web);

        // 把系统栏安全区交给网页处理：顶部状态栏高度、底部导航栏高度各留出对应内边距
        web.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top, bottom;
                boolean ime = false;
                if (Build.VERSION.SDK_INT >= 30) {
                    top = InsetsApi30.top(insets);
                    bottom = InsetsApi30.bottom(insets);
                    ime = InsetsApi30.imeVisible(insets);
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                    ime = bottom > dp(90);
                }
                if (ime) bottom = 0; // 键盘弹起时由 adjustResize 处理，不再额外留白
                if (top != satPx || bottom != sabPx) {
                    satPx = top;
                    sabPx = bottom;
                    pushInsets();
                }
                return insets;
            }
        });

        applySystemUi();

        if (savedInstanceState == null) {
            web.loadUrl(START_URL);
        } else {
            web.restoreState(savedInstanceState);
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 读取系统尺寸（如 status_bar_height），拿不到就返回 0 */
    private int systemDimen(String name) {
        try {
            int id = getResources().getIdentifier(name, "dimen", "android");
            if (id > 0) return getResources().getDimensionPixelSize(id);
        } catch (Exception ignored) {
        }
        return 0;
    }

    /** Android 11+ 的 Insets 接口单独放一个类，避免旧系统上加载到不存在的方法 */
    private static final class InsetsApi30 {
        static int top(WindowInsets in) {
            return in.getInsets(WindowInsets.Type.systemBars()).top;
        }
        static int bottom(WindowInsets in) {
            return in.getInsets(WindowInsets.Type.systemBars()).bottom;
        }
        static boolean imeVisible(WindowInsets in) {
            return in.isVisible(WindowInsets.Type.ime());
        }
    }

    /** 按当前界面底色调整状态栏 / 导航栏图标明暗，内容仍延伸到栏下方 */
    private void applySystemUi() {
        Window win = getWindow();
        View decor = win.getDecorView();
        int vis = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (darkIcons && Build.VERSION.SDK_INT >= 23) {
            vis |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (darkIcons && Build.VERSION.SDK_INT >= 26) {
            vis |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(vis);
        // 6.0 以下没有深色图标，用半透明黑衬底保证白色图标可见
        win.setStatusBarColor(darkIcons && Build.VERSION.SDK_INT < 23 ? 0x4D000000 : Color.TRANSPARENT);
        win.setNavigationBarColor(darkIcons && Build.VERSION.SDK_INT < 26 ? 0x4D000000 : Color.TRANSPARENT);
    }

    /** 物理像素 → 网页 CSS 像素字符串（110px @3x → "36.67px"） */
    private String cssPx(int px) {
        return String.format(java.util.Locale.US, "%.2f", px / density);
    }

    /** 当前系统是否处于深色模式 */
    private boolean systemDark() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 把安全区高度写进网页的 CSS 变量 --sat / --sab */
    private void pushInsets() {
        if (!pageReady || web == null) return;
        final String js = "(function(){var r=document.documentElement.style;" +
                "r.setProperty('--sat','" + cssPx(satPx) + "px');" +
                "r.setProperty('--sab','" + cssPx(sabPx) + "px');})();";
        web.evaluateJavascript(js, null);
    }

    /** 把 assets 目录通过虚拟 https 域名提供，保证 localStorage 有稳定的 origin */
    private class AssetClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri u = request.getUrl();
            if (u != null && HOST.equals(u.getHost())) {
                String path = u.getPath();
                if (path == null || path.equals("/")) path = "/index.html";
                if (path.startsWith("/")) path = path.substring(1);
                try {
                    if ("index.html".equalsIgnoreCase(path)) {
                        InputStream is = getAssets().open(path);
                        String html = readAll(is);
                        is.close();
                        int i = html.toLowerCase().indexOf("<head>");
                        if (i >= 0) {
                            i += 6;
                            html = html.substring(0, i) + BOOT_JS + html.substring(i);
                        }
                        return new WebResourceResponse("text/html", "utf-8",
                                new ByteArrayInputStream(html.getBytes("utf-8")));
                    }
                    InputStream is = getAssets().open(path);
                    return new WebResourceResponse(mimeOf(path), "utf-8", is);
                } catch (IOException e) {
                    Log.w(TAG, "asset miss: " + path);
                    return new WebResourceResponse("text/plain", "utf-8", null);
                }
            }
            return null;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            if (url != null && url.startsWith("https://" + HOST)) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception ignored) {
            }
            return true;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            pageReady = true;
            view.evaluateJavascript("document.documentElement.classList.add('apk');", null);
            pushInsets();
            applySystemUi();
            view.evaluateJavascript(PATCH_JS, null);
        }
    }

    private class ChromeClient extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                         FileChooserParams params) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(null);
            }
            fileCallback = callback;
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(Intent.createChooser(i, "选择文件"), REQ_FILE);
                return true;
            } catch (Exception e) {
                fileCallback = null;
                return false;
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{ data.getData() };
            }
            if (fileCallback != null) {
                fileCallback.onReceiveValue(result);
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    /** 供网页调用的原生能力：保存导出的备份文件 */
    private class Bridge {
        @JavascriptInterface
        public String saveFile(String name, String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                String safe = name == null ? "backup.json" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS + "/异环抽卡记录");
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri == null) return null;
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    os.write(bytes);
                    os.flush();
                    os.close();
                    return "下载/异环抽卡记录/" + safe;
                }
                File dir = new File(getExternalFilesDir(null), "backup");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, safe);
                FileOutputStream fos = new FileOutputStream(f);
                fos.write(bytes);
                fos.flush();
                fos.close();
                return f.getAbsolutePath();
            } catch (Exception e) {
                Log.e(TAG, "saveFile failed", e);
                return null;
            }
        }

        @JavascriptInterface
        public void toast(final String msg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        }

        /** 网页根据当前底色告诉原生：状态栏图标要深色（"1"）还是浅色（"0"） */
        @JavascriptInterface
        public void setSystemBars(final String mode) {
            final boolean dark = "1".equals(mode);
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (dark == darkIcons) return;
                    darkIcons = dark;
                    applySystemUi();
                }
            });
        }

        @JavascriptInterface
        public String platform() {
            return "android";
        }

        /** 系统深浅色：网页的「跟随系统」以此为准（WebView 的 prefers-color-scheme 不可靠） */
        @JavascriptInterface
        public String systemTheme() {
            return systemDark() ? "dark" : "light";
        }

        /** 解析阶段就能取到的安全区高度："顶部,底部"（已换算成 CSS 像素） */
        @JavascriptInterface
        public String insets() {
            return cssPx(satPx) + "," + cssPx(sabPx);
        }
    }

    /** 系统切换深色 / 浅色时通知网页重新取色 */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        density = getResources().getDisplayMetrics().density;
        if (density <= 0) density = 3f;
        if (web != null) {
            web.evaluateJavascript(
                    "window.onSystemTheme&&window.onSystemTheme('" + (systemDark() ? "dark" : "light") + "')",
                    null);
        }
        applySystemUi();
        pushInsets();
    }

    /** 让网页里的「导出备份」在 WebView 里真正落盘 */
    private static final String PATCH_JS =
            "(function(){" +
            "if(window.__apkPatched)return;window.__apkPatched=true;" +
            "var orig=HTMLAnchorElement.prototype.click;" +
            "HTMLAnchorElement.prototype.click=function(){" +
            "try{var href=this.getAttribute('href')||'';" +
            "if(this.hasAttribute('download')&&href.indexOf('blob:')===0){" +
            "var name=this.getAttribute('download')||'backup.json';" +
            "fetch(href).then(function(r){return r.blob();}).then(function(b){" +
            "var fr=new FileReader();" +
            "fr.onload=function(){try{var s=String(fr.result);var i=s.indexOf(',');" +
            "var out=Android.saveFile(name,s.substring(i+1));" +
            "Android.toast(out?('已保存到 '+out):'保存失败');}catch(e){Android.toast('保存失败');}};" +
            "fr.readAsDataURL(b);});return;}}catch(e){}" +
            "return orig.apply(this,arguments);};" +
            "})();";

    private static String readAll(InputStream is) throws IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), "utf-8");
    }

    /** 页面解析阶段就把安全区高度写进 CSS 变量，避免第一帧被状态栏压住 */
    private static final String BOOT_JS =
            "<script>(function(){try{var a=Android.insets().split(',');" +
            "var r=document.documentElement.style;" +
            "r.setProperty('--sat',a[0]+'px');r.setProperty('--sab',a[1]+'px');" +
            "}catch(e){}})();</script>";

    private static String mimeOf(String path) {
        int i = path.lastIndexOf('.');
        if (i >= 0) {
            String ext = path.substring(i + 1).toLowerCase();
            String m = MIME.get(ext);
            if (m != null) return m;
        }
        return "application/octet-stream";
    }

    @Override
    public void onBackPressed() {
        // 先关掉网页里打开的弹窗 / 面板，都没有才退出应用
        web.evaluateJavascript(BACK_JS, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null || value.contains("none")) {
                    finish();
                }
            }
        });
    }

    private static final String BACK_JS =
            "(function(){" +
            "var d=document.querySelector('.dlg-mask');" +
            "if(d){var b=d.querySelector('.dlg-btn[data-ans=\\\"0\\\"]');if(b){b.click();return 'dlg';}d.remove();return 'dlg';}" +
            "var s=document.querySelector('.set-sub');" +
            "if(s){var b=s.querySelector('#subBack');if(b){b.click();return 'sub';}s.remove();return 'sub';}" +
            "var m=document.querySelector('.set-mask');" +
            "if(m){var b=m.querySelector('#setClose');if(b){b.click();return 'set';}m.remove();return 'set';}" +
            "return 'none';})()";

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web != null) web.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }
}
