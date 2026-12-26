package io.github.saysee09.carrydo;
import android.app.*; import android.os.*; import android.content.*; import android.net.Uri;
import android.webkit.*; import android.provider.MediaStore; import android.util.Base64; import android.widget.Toast;
import android.speech.RecognizerIntent; import org.json.JSONObject;
import java.io.*;

public class Main extends Activity {
  static final String HOST = "app.carrydo.local";
  WebView web; ValueCallback<Uri[]> picker;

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
        String p = r.getUrl().getPath().substring(1);
        if (p.length() == 0) p = "index.html";
        String type = p.endsWith(".js") ? "text/javascript" : p.endsWith(".css") ? "text/css" : "text/html";
        try { return new WebResourceResponse(type, "utf-8", getAssets().open(p)); }
        catch (IOException e) { return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0])); }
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
