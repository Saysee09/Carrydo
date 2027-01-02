package io.github.saysee09.carrydo;
import android.app.*; import android.os.*; import android.content.*; import android.net.Uri;
import android.webkit.*; import android.provider.MediaStore; import android.util.Base64; import android.widget.Toast;
import android.speech.RecognizerIntent; import org.json.JSONObject;
import java.io.*; import java.net.*; import java.util.Scanner; import java.util.regex.*;

public class Main extends Activity {
  static final String HOST = "app.carrydo.local";
  static final String REMOTE_URL = "https://saysee09.github.io/Carrydo/index.html";
  static final String CLIENT_ID = "76304529168-5gri54jolcp4rssrh0abs6hob0n4m7e7.apps.googleusercontent.com";
  WebView web; ValueCallback<Uri[]> picker;

  File otaDir() {
    File d = new File(getFilesDir(), "ota");
    if (!d.exists()) d.mkdirs();
    return d;
  }
  File otaFile() { return new File(otaDir(), "index.html"); }
  File otaPendingFile() { return new File(otaDir(), "index.pending.html"); }

  protected void onCreate(Bundle state) {
    super.onCreate(state);
    web = new WebView(this);
    setContentView(web);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setMediaPlaybackRequiresUserGesture(false);
    web.addJavascriptInterface(new Bridge(), "Android");
    web.setWebViewClient(new WebViewClient() {
      public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        if (!HOST.equals(r.getUrl().getHost())) return null;
        String p = r.getUrl().getPath();
        if (p == null || p.length() <= 1) p = "index.html";
        else p = p.substring(1);
        String type = p.endsWith(".js") ? "text/javascript" : p.endsWith(".css") ? "text/css" : "text/html";
        try {
          if ("index.html".equals(p)) {
            File localOta = otaFile();
            if (localOta.exists() && localOta.length() > 1000) {
              return new WebResourceResponse("text/html", "utf-8", new FileInputStream(localOta));
            }
          }
          return new WebResourceResponse(type, "utf-8", getAssets().open(p));
        } catch (IOException e) {
          return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        }
      }
      public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if (HOST.equals(r.getUrl().getHost())) return false;
        open(r.getUrl()); return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (picker != null) picker.onReceiveValue(null);
        picker = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, 1);
        return true;
      }
    });
    web.loadUrl("https://" + HOST + "/index.html");
    onNewIntent(getIntent());
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
  }

  void open(Uri u) {
    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
    catch (Exception e) { Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show(); }
  }

  protected void onActivityResult(int code, int result, Intent data) {
    if (code == 3) {
      java.util.ArrayList<String> said = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      js("voiceDone(" + JSONObject.quote(said == null || said.isEmpty() ? "" : said.get(0)) + ")");
      return;
    }
    if (code != 1 || picker == null) return;
    picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
    picker = null;
  }

  public void onBackPressed() {
    web.evaluateJavascript("window.appBack && appBack()", new ValueCallback<String>() {
      public void onReceiveValue(String handled) { if (!"true".equals(handled)) moveTaskToBack(true); }
    });
  }

  void js(final String code) {
    runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(code, null); } });
  }

  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    Uri u = i.getData();
    if (u != null && getPackageName().equals(u.getScheme())) Auth.redirect(this, u);
  }

  String readStream(InputStream in) throws IOException {
    Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A");
    String out = s.hasNext() ? s.next() : "";
    s.close();
    return out;
  }

  String extractVersion(String html) {
    Matcher m = Pattern.compile("<meta\\s+name=[\"']carrydo-version[\"']\\s+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE).matcher(html);
    return m.find() ? m.group(1).trim() : "";
  }

  String getCurrentVersion() {
    try {
      File f = otaFile();
      InputStream in = (f.exists() && f.length() > 1000) ? new FileInputStream(f) : getAssets().open("index.html");
      return extractVersion(readStream(in));
    } catch (Exception e) {
      return "";
    }
  }

  // Safely mirrors android/fix.py patches onto downloaded GitHub Pages HTML so native login,
  // Drive folder backup, local icons, and new Tailwind classes work seamlessly inside the APK.
  String patchForNative(String s) {
    if (s.contains("ui.css") && s.contains("native.js")) return s;
    String inject = "<link rel=\"stylesheet\" href=\"tw.css\"><link rel=\"stylesheet\" href=\"ui.css\">"
        + "<script src=\"native.js\"></script><script defer src=\"ui.js\"></script>";
    String twTag = "<script src=\"https://cdn.tailwindcss.com/3.4.17\"></script>";
    if (s.contains(twTag)) {
      // Keep Tailwind CDN right after local tw.css so any brand-new classes in future updates render too.
      s = s.replace(twTag, twTag + inject);
    } else {
      s = s.replaceFirst("(?i)</head>", inject + "</head>");
    }
    s = s.replaceAll("https://unpkg\\.com/lucide@[^\"]*", "lucide.min.js");
    s = s.replaceAll("\\s*<script src=\"https://accounts\\.google\\.com/gsi/client\"[^>]*></script>", "");
    s = s.replace("new Date().toISOString().slice(0, 10)",
        "new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10)");
    s = s.replace("now.toISOString().slice(0, 10)",
        "new Date(now - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10)");
    s = s.replace(
        "const clientId = document.getElementById('auth-client-id-input').value.trim() || state.gcalClientId;",
        "const clientId = '" + CLIENT_ID + "';");
    s = s.replace(" https://www.googleapis.com/auth/contacts.readonly", "");
    s = s.replace(
        "showToast(`Signed in as ${state.googleUser.name}`, 'success');",
        "showToast(`Signed in as ${state.googleUser.name}`, 'success');\n                if (window.afterSignIn) window.afterSignIn(findDriveBackupFile);");
    s = s.replace(
        "if (googleAccessToken) {\n            try {\n              const existing",
        "if (googleAccessToken && localStorage.getItem('cd_linked')) {\n            try {\n              const existing");
    s = s.replace(
        "const metadata = { name: 'carrydo-backup.json', mimeType: 'application/json' };",
        "const metadata = { name: 'carrydo-backup.json', mimeType: 'application/json' };\n              const folder = await window.carryFolder(googleAccessToken);\n              if (!existing) metadata.parents = [folder];");
    s = s.replace("${existing.id}?uploadType=multipart`", "${existing.id}?uploadType=multipart&addParents=${folder}`");
    return s;
  }

  class Bridge {
    @JavascriptInterface public void bar(final boolean dark) {
      runOnUiThread(new Runnable() { public void run() {
        getWindow().setStatusBarColor(dark ? 0xFF0F172A : 0xFF4338CA);
        getWindow().setNavigationBarColor(dark ? 0xFF0F172A : 0xFF4338CA);
      }});
    }
    @JavascriptInterface public void signIn(String clientId, String scope) { Auth.start(Main.this, clientId.trim(), scope); }
    @JavascriptInterface public void signOut() { Auth.prefs(Main.this).edit().clear().apply(); }
    @JavascriptInterface public boolean hasSession() { return Auth.prefs(Main.this).contains("refresh"); }
    @JavascriptInterface public String getAppVersion() { return getCurrentVersion(); }
    @JavascriptInterface public void checkUpdate(final boolean manual) {
      new Thread() { public void run() {
        try {
          HttpURLConnection h = (HttpURLConnection) new URL(REMOTE_URL + "?t=" + System.currentTimeMillis()).openConnection();
          h.setUseCaches(false);
          h.setRequestProperty("Cache-Control", "no-cache");
          h.setConnectTimeout(15000);
          h.setReadTimeout(20000);
          if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
          String remoteHtml = readStream(h.getInputStream());
          String remoteVer = extractVersion(remoteHtml);
          String currentVer = getCurrentVersion();
          if (remoteVer.length() == 0 || remoteHtml.length() < 5000) {
            throw new IOException("Invalid HTML");
          }
          if (!remoteVer.equals(currentVer)) {
            String patched = patchForNative(remoteHtml);
            FileOutputStream fos = new FileOutputStream(otaPendingFile());
            fos.write(patched.getBytes("UTF-8"));
            fos.close();
            js("window.cdOtaResult && window.cdOtaResult('update'," + JSONObject.quote(remoteVer) + "," + manual + ")");
          } else {
            File pending = otaPendingFile();
            if (pending.exists()) pending.delete();
            js("window.cdOtaResult && window.cdOtaResult('uptodate'," + JSONObject.quote(currentVer) + "," + manual + ")");
          }
        } catch (Exception e) {
          js("window.cdOtaResult && window.cdOtaResult('error',''," + manual + ")");
        }
      }}.start();
    }
    @JavascriptInterface public void applyUpdate() {
      File pending = otaPendingFile();
      File active = otaFile();
      if (!pending.exists() || pending.length() < 5000) {
        js("window.cdOtaResult && window.cdOtaResult('error','',true)");
        return;
      }
      if (active.exists()) active.delete();
      boolean moved = pending.renameTo(active);
      if (!moved) {
        try {
          FileInputStream in = new FileInputStream(pending);
          FileOutputStream out = new FileOutputStream(active);
          byte[] buf = new byte[8192]; int n;
          while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
          in.close(); out.close(); pending.delete();
        } catch (Exception e) {
          js("window.cdOtaResult && window.cdOtaResult('error','',true)");
          return;
        }
      }
      runOnUiThread(new Runnable() { public void run() {
        web.loadUrl("https://" + HOST + "/index.html?v=" + System.currentTimeMillis());
      }});
    }
    @JavascriptInterface public void listen(final String lang) {
      runOnUiThread(new Runnable() { public void run() {
        try {
          startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
              .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang), 3);
        } catch (ActivityNotFoundException e) {
          Toast.makeText(Main.this, "No speech service on this phone", Toast.LENGTH_LONG).show();
          js("voiceDone('')");
        }
      }});
    }
    @JavascriptInterface public void schedule(String json) { Alarms.replace(Main.this, json); }
    @JavascriptInterface public void notify(String title, String text) { Alarms.show(Main.this, 9999, title, text); }
    @JavascriptInterface public void save(final String name, String mime, String b64) {
      String msg = "Saved to Downloads: " + name;
      try {
        byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
        OutputStream out;
        if (Build.VERSION.SDK_INT >= 29) {
          ContentValues cv = new ContentValues();
          cv.put("_display_name", name); cv.put("mime_type", mime);
          Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
          out = getContentResolver().openOutputStream(u);
        } else {
          File f = new File(getExternalFilesDir(null), name);
          out = new FileOutputStream(f); msg = "Saved: " + f.getPath();
        }
        out.write(bytes); out.close();
      } catch (Exception e) { msg = "Could not save file"; }
      final String m = msg;
      runOnUiThread(new Runnable() { public void run() { Toast.makeText(Main.this, m, Toast.LENGTH_LONG).show(); } });
    }
  }
}
