package io.github.saysee09.carrydo;
import android.content.*; import android.net.Uri; import android.util.Base64; import android.widget.Toast;
import org.json.JSONObject;
import java.io.*; import java.net.*; import java.security.*; import java.util.Scanner;

// OAuth code flow with PKCE, so no client secret is stored in the app.
class Auth {
  static final String REDIRECT = "io.github.saysee09.carrydo:/oauth2redirect";
  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("auth", 0); }
  static String random() {
    byte[] b = new byte[32]; new SecureRandom().nextBytes(b);
    return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
  }

  static void start(Main m, String clientId, String scope) {
    SharedPreferences p = prefs(m);
    if (clientId.equals(p.getString("client", "")) && p.contains("refresh")) {
      token(m, "grant_type=refresh_token&refresh_token=" + Uri.encode(p.getString("refresh", "")), clientId);
    } else browser(m, clientId, scope);
    p.edit().putString("scope", scope).apply();
  }

  static void browser(Main m, String clientId, String scope) {
    String verifier = random(), state = random();
    prefs(m).edit().putString("client", clientId).putString("verifier", verifier).putString("state", state).remove("refresh").apply();
    try {
      String challenge = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes("US-ASCII")),
          Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
      m.open(Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
          .appendQueryParameter("client_id", clientId).appendQueryParameter("redirect_uri", REDIRECT)
          .appendQueryParameter("response_type", "code").appendQueryParameter("scope", scope)
          .appendQueryParameter("state", state).appendQueryParameter("code_challenge", challenge)
          .appendQueryParameter("code_challenge_method", "S256").build());
    } catch (Exception e) { m.js("gDone(null,'failed')"); }
  }

  static void redirect(Main m, Uri u) {
    SharedPreferences p = prefs(m);
    Uri q = Uri.parse("x://x/?" + u.getEncodedQuery());
    String code = q.getQueryParameter("code"), state = p.getString("state", null);
    if (code == null || state == null || !state.equals(q.getQueryParameter("state"))) return;
    p.edit().remove("state").apply();
    token(m, "grant_type=authorization_code&code=" + Uri.encode(code) + "&code_verifier=" + p.getString("verifier", "")
        + "&redirect_uri=" + Uri.encode(REDIRECT), p.getString("client", ""));
  }

  static void token(final Main m, final String body, final String clientId) {
    new Thread() { public void run() {
      try {
        HttpURLConnection h = (HttpURLConnection) new URL("https://oauth2.googleapis.com/token").openConnection();
        h.setDoOutput(true); h.setConnectTimeout(15000); h.setReadTimeout(15000);
        h.getOutputStream().write((body + "&client_id=" + Uri.encode(clientId)).getBytes("UTF-8"));
        if (h.getResponseCode() != 200) {
          if (body.startsWith("grant_type=refresh")) prefs(m).edit().remove("refresh").apply();
          throw new IOException();
        }
        JSONObject j = new JSONObject(new Scanner(h.getInputStream(), "UTF-8").useDelimiter("\\A").next());
        if (j.has("refresh_token")) prefs(m).edit().putString("refresh", j.getString("refresh_token")).apply();
        // Wait for the page if Android restarted the app while the browser was open.
        final String call = "window.gDone&&gDone(" + JSONObject.quote(j.getString("access_token")) + ")";
        m.js(call);
      } catch (Exception e) {
        m.runOnUiThread(new Runnable() { public void run() {
          Toast.makeText(m, "Google sign-in failed. Tap Sign in again.", Toast.LENGTH_LONG).show();
        }});
      }
    }}.start();
  }
}
