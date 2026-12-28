package org.example.cap;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Context;
import android.os.Process;
import android.provider.Settings;
import org.json.JSONArray;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.animation.ValueAnimator;
import android.os.Build;
import android.content.SharedPreferences;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int EXPORT_JSON = 1201;
    private static final int IMPORT_JSON = 1202;
    private static final String PREFS = "cap2027_local";
    private WebView webView;
    private TouchHaptics touchHaptics;
    private boolean resumed;
    private String exportPending;
    private boolean exportStrength;
    private record StrengthImport(String token, String payload) {}
    private final java.util.concurrent.atomic.AtomicReference<StrengthImport> importedStrength =
            new java.util.concurrent.atomic.AtomicReference<>();
    static final Object STORE_LOCK = new Object();
    private static final String RECOVERY_PREFIX = "recovery_";
    private final ExecutorService ioWorker = Executors.newSingleThreadExecutor();
    private final java.util.concurrent.atomic.AtomicInteger reportGeneration=new java.util.concurrent.atomic.AtomicInteger();
    private final AtomicBoolean queryingUsage = new AtomicBoolean(false);

    private static final int SCAN_FOOD=1203;
    private final FoodLookup productCatalog=new FoodLookup();
    private final ExecutorService catalogWorker=Executors.newSingleThreadExecutor();
    private String pendingBarcode;
    private String scanStatus="";
    private final SharedPreferences.OnSharedPreferenceChangeListener journalObserver=(prefs,key)->{
        if("state".equals(key)||StrengthInsights.GYM.equals(key)||StrengthRestEffects.ACTIVE.equals(key)||"lift_months".equals(key))evaluate("window.capExternalState && window.capExternalState()");
    };
    private FrameLayout frame;
    private boolean ready;
    private static final int CAP_LIMITS = 7105;
    private boolean launchAnimation;
    private boolean askedPermission;
    private String pendingDestination;

    private boolean systemLight() {
        return CapTheme.systemLight(this);
    }
    private boolean light(String mode){return CapTheme.isLight(this,mode);}
    private String savedTheme(){
        return CapTheme.preference(this);
    }
    private void colors(String mode){
        boolean day=light(mode);
        int bg=day?0xfff4f6f1:0xff101915;
        setTheme(day?android.R.style.Theme_Material_Light_NoActionBar:android.R.style.Theme_Material_NoActionBar);
        android.view.View decor=getWindow().getDecorView();
        int flags=android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(day?decor.getSystemUiVisibility()|flags:decor.getSystemUiVisibility()&~flags);
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        if(frame!=null)frame.setBackgroundColor(bg);
        if(webView!=null)webView.setBackgroundColor(bg);
    }
    private void deliverDestination(){
        if(!ready||pendingDestination==null)return;
        evaluate("window.capReminderOpen("+JSONObject.quote(pendingDestination)+")");
        pendingDestination=null;
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        pendingDestination=intent.getStringExtra(ReminderReceiver.DEST);deliverDestination();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);evaluate("window.capLanguageChanged && window.capLanguageChanged()");colors(savedTheme());
        evaluate("window.capThemeChanged && window.capThemeChanged()");
    }
    @Override public void onCreate(Bundle bundle) {
        String mode=savedTheme();
        setTheme(light(mode)?android.R.style.Theme_Material_Light_NoActionBar:android.R.style.Theme_Material_NoActionBar);
        super.onCreate(bundle);
        org.example.cap.strength.data.StrengthStore.IO.execute(() -> {
            try {
                StrengthBackup.recover(this);
                StrengthInsights.syncHabit(this);
                StrengthRestEffects.reconcile(this);
            }
            catch (RuntimeException failure) { android.util.Log.w("Cap2027","Restore recovery",failure); }
        });
        launchAnimation=bundle==null;
        ReminderReceiver.channel(this);
        pendingDestination=getIntent().getStringExtra(ReminderReceiver.DEST);
        final int background = light(mode)?0xfff4f6f1:0xff101915;
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(background);
        webView = new WebView(this);
        webView.setBackgroundColor(background);
        frame.addView(webView);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            frame.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets space = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(space.left, space.top, space.right, space.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);colors(mode);
        touchHaptics = new TouchHaptics(frame);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request){
                Uri uri=request.getUrl();
                if(uri.toString().startsWith("file:///cap2027-icons/") && uri.getPathSegments().size()==2)
                    return usageIcon(uri.getLastPathSegment());
                return null;
            }
            @Override public void onPageFinished(WebView view,String url){
                ready=true;deliverDestination();deliverBarcode();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("file".equals(uri.getScheme())) return !uri.toString().startsWith("file:///android_asset/");
                try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (ActivityNotFoundException ignored) { }
                return true;
            }
        });
        getSharedPreferences(PREFS,MODE_PRIVATE).registerOnSharedPreferenceChangeListener(journalObserver);
        webView.addJavascriptInterface(new Bridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void deliverBarcode(){
        if(!ready||pendingBarcode==null)return;
        evaluate("window.capScanned && window.capScanned("+JSONObject.quote(pendingBarcode)+","+JSONObject.quote(scanStatus)+")");
        pendingBarcode=null;scanStatus="";
    }
    // WebView fetches these local images on its resource threads, off the JS and UI threads.
    private final android.util.LruCache<String,byte[]> icons = new android.util.LruCache<String,byte[]>(2*1024*1024) {
        @Override protected int sizeOf(String key, byte[] png) { return png.length+128; }
    };
    private android.webkit.WebResourceResponse usageIcon(String pkg) {
        byte[] png=icons.get(pkg);
        if(png==null){
            try{
                android.graphics.drawable.Drawable d=getPackageManager().getApplicationIcon(pkg);
                int size=Math.min(192,Math.round(40*getResources().getDisplayMetrics().density));
                android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
                try{
                    d.setBounds(0,0,size,size);
                    d.draw(new android.graphics.Canvas(b));
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                    b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
                    png=out.toByteArray();
                }finally{b.recycle();}
            }catch(android.content.pm.PackageManager.NameNotFoundException | RuntimeException missing){
                // Historical package no longer installed. Keep the row without a substitute logo.
                png=new byte[0];
            }
            icons.put(pkg,png);
        }
        return new android.webkit.WebResourceResponse("image/png",null,new java.io.ByteArrayInputStream(png));
    }

    public class Bridge {
        @JavascriptInterface public String languageMode(){return Lang.mode();}
        @JavascriptInterface public String systemLanguage(){return Lang.systemLanguage();}
        @JavascriptInterface public void setLanguage(String value){Lang.choose(value);}
        @JavascriptInterface public String strengthMonths(){return getSharedPreferences(PREFS,0).getString("lift_months","{}");}
        @JavascriptInterface public String activeLift(){return getSharedPreferences(PREFS,0).getString(StrengthRestEffects.ACTIVE,"");}
        @JavascriptInterface public void resumeLift(){openJournal(true);}
        @JavascriptInterface public void openStrength(){openJournal(false);}
        private void openJournal(boolean resume) {
            runOnUiThread(() -> {
                if (!resumed || !ready || isFinishing() || isDestroyed()
                        || !"file:///android_asset/index.html".equals(webView.getUrl())) return;
                Intent intent = new Intent(MainActivity.this, StrengthActivity.class);
                if(resume&&!activeLift().isEmpty())intent.putExtra(StrengthActivity.SESSION,activeLift());
                intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
            });
        }
        @JavascriptInterface public synchronized boolean consumeLaunchAnimation(){
            boolean first=launchAnimation;launchAnimation=false;return first;
        }
        @JavascriptInterface public void haptic(String kind){
            runOnUiThread(()->{
                if (resumed && !isFinishing() && !isDestroyed()) touchHaptics.play(kind);
            });
        }
        @JavascriptInterface public void scanFood(){
            runOnUiThread(()->{
                com.journeyapps.barcodescanner.ScanOptions options=new com.journeyapps.barcodescanner.ScanOptions();
                options.setDesiredBarcodeFormats("EAN_13","EAN_8","UPC_A","ITF");
                options.setOrientationLocked(false);
                options.addExtra(com.google.zxing.client.android.Intents.Scan.SHOW_MISSING_CAMERA_PERMISSION_DIALOG,false);
                options.setPrompt(Lang.s(R.string.msg_center_the_product_barcode));options.setBeepEnabled(false);
                try{startActivityForResult(options.createScanIntent(MainActivity.this),SCAN_FOOD);}
                catch(ActivityNotFoundException | SecurityException e){pendingBarcode="";scanStatus="unavailable";deliverBarcode();}
            });
        }
        @JavascriptInterface public void lookupFood(String token,boolean barcode,String query){
            if(token==null||token.length()>100)return;
            catalogWorker.execute(()->{
                JSONObject result=productCatalog.lookup(barcode,query);
                evaluate("window.capFoodResults && window.capFoodResults("+JSONObject.quote(token)+","+result+")");
            });
        }
        @JavascriptInterface public boolean systemLight(){return MainActivity.this.systemLight();}
        @JavascriptInterface public void applyTheme(String mode){runOnUiThread(()->colors(mode));}
        @JavascriptInterface public boolean notificationsEnabled(){return ReminderReceiver.enabled(MainActivity.this);}
        @JavascriptInterface public String reminderDiagnostics(){return ReminderAlarms.diagnostics(MainActivity.this);}
        @JavascriptInterface public String testReminder(boolean delayed){return ReminderReceiver.test(MainActivity.this,delayed);}
        @JavascriptInterface public void reminderSettings(String page){
            runOnUiThread(()->{
                try{startActivity(ReminderAlarms.settings(MainActivity.this,page));}
                catch(ActivityNotFoundException e){startActivity(ReminderAlarms.settings(MainActivity.this,"app"));}
            });
        }
        @JavascriptInterface public void requestNotifications(){
            runOnUiThread(()->{
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED &&
                   (!askedPermission||shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))){
                    askedPermission=true;requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},203);return;
                }
                if(!notificationsEnabled())reminderSettings(getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()?"channel":"notifications");
            });
        }
        @JavascriptInterface public String loadData() {
            return getSharedPreferences(PREFS, MODE_PRIVATE).getString("state", "");
        }
        @JavascriptInterface public String strengthGymDaily() {
            return getSharedPreferences(PREFS, MODE_PRIVATE).getString(StrengthInsights.GYM,"{}");
        }
        @JavascriptInterface public void saveData(String json) {
            synchronized (STORE_LOCK) {
                if (getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("state", json).commit())
                    GoalsWidget.updateAll(MainActivity.this);
            }
        }
        @JavascriptInterface public String commitState(String expected, String json, boolean protect) {
            synchronized (STORE_LOCK) {
                SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
                String original = prefs.getString("state", "");
                if (!original.equals(expected)) return "conflict";
                SharedPreferences.Editor editor = prefs.edit();
                if (protect && !original.isEmpty()) {
                    String key = RECOVERY_PREFIX + System.currentTimeMillis() + "_" + UUID.randomUUID();
                    editor.putString(key, original);
                }
                if (!editor.putString("state", json).commit()) return "failed";
                GoalsWidget.updateAll(MainActivity.this);
                try{
                    ReminderReceiver.stateChanged(MainActivity.this,original,json);
                }catch(org.json.JSONException ignored){ReminderReceiver.schedule(MainActivity.this);}
                return "ok";
            }
        }
        @JavascriptInterface public String commitStrengthRestore(String expected, String json, String token) {
            StrengthImport selected=importedStrength.get();
            if(selected==null||!selected.token().equals(token)||!importedStrength.compareAndSet(selected,null))
                return "retry";
            try {
                return org.example.cap.strength.data.StrengthStore.IO.submit(
                        () -> StrengthBackup.restore(MainActivity.this,expected,json,selected.payload())).get();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return "pending";
            } catch (java.util.concurrent.ExecutionException failure) {
                return "failed";
            }
        }
        @JavascriptInterface public String listRecoveries() {
            ArrayList<String> keys = new ArrayList<>(getSharedPreferences(PREFS, MODE_PRIVATE).getAll().keySet());
            Collections.sort(keys, Collections.reverseOrder());
            JSONArray rows = new JSONArray();
            for (String key : keys) {
                if (!key.startsWith(RECOVERY_PREFIX)) continue;
                try {
                    JSONObject row = new JSONObject();
                    row.put("id", key);
                    row.put("time", Long.parseLong(key.split("_", 3)[1]));
                    rows.put(row);
                } catch (Exception ignored) { }
            }
            return rows.toString();
        }
        @JavascriptInterface public String loadRecovery(String id) {
            if (id == null || !id.startsWith(RECOVERY_PREFIX)) return "";
            String raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(id, "");
            if (raw.isEmpty()) return raw;
            try {
                return org.example.cap.strength.data.StrengthStore.IO.submit(
                        () -> StrengthBackup.exportRecovery(MainActivity.this,id,raw)).get();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return "";
            } catch (java.util.concurrent.ExecutionException failure) {
                return raw;
            }
        }
        @JavascriptInterface public boolean isMotionReduced() { return !ValueAnimator.areAnimatorsEnabled(); }
        @JavascriptInterface public void requestScreenReport(String date,int days,int seq) {
            if(date==null || !date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || days<1 || days>31 || seq<0)return;
            int request=reportGeneration.incrementAndGet();
            ioWorker.execute(()->{
                if(reportGeneration.get()!=request)return;
                String result="null";
                try {result=org.example.focus.ScreenReport.read((Lang)getApplication(),date,days);}
                catch(Exception unavailable){((Lang)getApplication()).getCoordinator().evidenceUnavailable();}
                if(reportGeneration.get()==request)evaluate("window.capReport && window.capReport("+seq+","+JSONObject.quote(result)+")");
            });
        }
        // Navigation only. Every write and every approval stays in the internal native editor.
        @JavascriptInterface public void protectionPage(String page,String key,boolean dark) {
            if(page==null || key==null || key.length()>255 || !key.matches("[a-zA-Z0-9_.-]*") ||
                    !java.util.Arrays.asList("edit","new","global","apps","settings","strict","web","domains").contains(page))return;
            runOnUiThread(()->{
                if(!resumed || isFinishing() || isDestroyed() || !hasWindowFocus() || webView==null ||
                        !"file:///android_asset/index.html".equals(webView.getUrl()))return;
                startActivityForResult(new Intent(MainActivity.this,org.example.focus.MainActivity.class)
                    .putExtra("page",page).putExtra("key",key).putExtra("fr",!Lang.english()).putExtra("dark",dark), CAP_LIMITS);
            });
        }
        @JavascriptInterface public void openProtection() {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed() && hasWindowFocus() && webView != null
                        && "file:///android_asset/index.html".equals(webView.getUrl()))
                    startActivity(new Intent(MainActivity.this, org.example.focus.MainActivity.class));
            });
        }
        @JavascriptInterface public void requestUsageSync() {
            if (!queryingUsage.compareAndSet(false, true)) return;
            ioWorker.execute(() -> {
                String result = "null";
                try {
                    JSONObject payload = hasUsageAccess() ? ScreenUsage.read(MainActivity.this) : null;
                    if (payload != null) result = payload.toString();
                } catch (Exception ignored) { }
                queryingUsage.set(false);
                evaluate("window.capUsageResult && window.capUsageResult(" + result + ")");
            });
        }
        @JavascriptInterface public void exportData(String json) {
            openExport(json,false);
        }
        @JavascriptInterface public void exportFull(String json) {
            openExport(json,true);
        }
        private void openExport(String json,boolean includeStrength) {
            runOnUiThread(() -> {
                exportPending = json;
                exportStrength = includeStrength;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.setType("application/json");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.putExtra(Intent.EXTRA_TITLE, "cap-2027-sauvegarde.json");
                startActivityForResult(intent, EXPORT_JSON);
            });
        }
        @JavascriptInterface public void importData() {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.setType("application/json");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(intent, IMPORT_JSON);
            });
        }

        @JavascriptInterface public boolean hasUsageAccess() {
            try {
                AppOpsManager mgr = (AppOpsManager)getSystemService(Context.APP_OPS_SERVICE);
                return mgr != null && mgr.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
            } catch (Exception e) { return false; }
        }
        @JavascriptInterface public void openUsageAccessSettings() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                catch (Exception ignored) { }
            });
        }

    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if(requestCode==CAP_LIMITS){
            String tab=data==null?null:data.getStringExtra("capTab");
            if(resultCode==RESULT_OK && java.util.Arrays.asList("screen","home","goals","nutrition","lift").contains(tab))
                webView.post(()->evaluate("window.capProtectionTab && window.capProtectionTab("+JSONObject.quote(tab)+")"));
            return;
        }
        if(requestCode==SCAN_FOOD){
            pendingBarcode=resultCode==RESULT_OK && data!=null?data.getStringExtra("SCAN_RESULT"):"";
            if(pendingBarcode==null)pendingBarcode="";
            scanStatus=data!=null && data.getBooleanExtra(com.google.zxing.client.android.Intents.Scan.MISSING_CAMERA_PERMISSION,false)?"permission":"";
            deliverBarcode();return;
        }
        if (requestCode != EXPORT_JSON && requestCode != IMPORT_JSON) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == EXPORT_JSON) exportPending = null;
            return;
        }
        final Uri uri = data.getData();
        final String pending = exportPending;
        final boolean includeStrength = exportStrength;
        if (requestCode == EXPORT_JSON) exportPending = null;
        ioWorker.execute(() -> {
            try {
                if (requestCode == EXPORT_JSON && pending != null) {
                    String payload = includeStrength ? org.example.cap.strength.data.StrengthStore.IO.submit(
                            () -> StrengthBackup.export(this,pending)).get() : pending;
                    try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new java.io.IOException();
                        out.write(payload.getBytes(StandardCharsets.UTF_8));
                    }
                    fileResult(true, Lang.s(R.string.msg_json_file_exported));
                } else if (requestCode == IMPORT_JSON) {
                    importedStrength.set(null);
                    StringBuilder text = new StringBuilder();
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new java.io.IOException();
                        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                        char[] buffer = new char[8192];
                        int size;
                        while ((size = reader.read(buffer)) != -1) {
                            if (text.length() + size > org.example.cap.strength.data.StrengthBackupData.MAX_CHARS)
                                throw new java.io.IOException(Lang.s(R.string.msg_backup_too_large));
                            text.append(buffer, 0, size);
                        }
                    }
                    JSONObject root;
                    try{
                        org.json.JSONTokener json=new org.json.JSONTokener(text.toString());
                        Object parsed=json.nextValue();
                        if(!(parsed instanceof JSONObject)||json.nextClean()!=0)
                            throw new org.json.JSONException(Lang.s(R.string.msg_invalid_json_document));
                        root=(JSONObject)parsed;
                    }
                    catch(org.json.JSONException invalid){
                        fileResult(false,Lang.s(R.string.msg_invalid_backup_your_local_data_is_safe));
                        return;
                    }
                    if(root.has(StrengthBackup.BLOCK)){
                        JSONObject strength=root.optJSONObject(StrengthBackup.BLOCK);
                        if(strength==null){
                            fileResult(false,Lang.s(R.string.msg_invalid_workout_data_your_local_data_is_safe_bloc_musculation));
                            return;
                        }
                        String token=UUID.randomUUID().toString();
                        importedStrength.set(new StrengthImport(token,strength.toString()));
                        root.remove(StrengthBackup.BLOCK);
                        evaluate("window.importBackupFromAndroid("+JSONObject.quote(root.toString())+","+JSONObject.quote(token)+")");
                    }else evaluate("window.importBackupFromAndroid("+JSONObject.quote(text.toString())+")");
                }
            } catch (Exception e) { fileResult(false, Lang.s(R.string.msg_couldn_t_read_or_write_the_selected_file)); }
        });
    }
    private void fileResult(boolean ok, String message) {
        evaluate("window.capFileResult && window.capFileResult(" + ok + "," + JSONObject.quote(message) + ")");
    }
    private void evaluate(String script) {
        runOnUiThread(() -> {
            if (webView != null && !isDestroyed()) webView.evaluateJavascript(script, null);
        });
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==203){ReminderReceiver.schedule(this);evaluate("window.capPermissionChanged && window.capPermissionChanged()");}
    }
    @Override protected void onPause() {
        ((Lang)getApplication()).getCoordinator().paused();
        resumed = false;
        super.onPause();
    }
    @Override protected void onRestart() {
        super.onRestart();
        evaluate("window.capHomeReturn && window.capHomeReturn()");
    }
    @Override protected void onResume() {
        super.onResume();evaluate("window.capLanguageChanged && window.capLanguageChanged()");
        ((Lang)getApplication()).getCoordinator().resumed();
        resumed = true;
        ReminderReceiver.schedule(this);evaluate("window.capPermissionChanged && window.capPermissionChanged()");
        if (webView != null) webView.evaluateJavascript("window.syncScreenFromAndroid && window.syncScreenFromAndroid()", null);
    }
    private void navigateBack() {
        if (webView == null) { finishAfterTransition(); return; }
        webView.evaluateJavascript("Boolean(window.capBack && window.capBack())", handled -> {
            if (!"true".equals(handled) && !isFinishing()) finishAfterTransition();
        });
    }
    @Override public void onBackPressed() { navigateBack(); }
    @Override protected void onDestroy() {
        getSharedPreferences(PREFS,MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(journalObserver);
        catalogWorker.shutdownNow();ioWorker.shutdownNow();
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
