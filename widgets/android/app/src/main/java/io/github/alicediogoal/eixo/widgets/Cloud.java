package io.github.alicediogoal.eixo.widgets;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/** Acesso à nuvem do Eixo (Supabase, por REST). Só lê os dados; nunca grava. */
final class Cloud {
    static String url = "https://uifkzxidgvfokvpahxfh.supabase.co";
    // Chave pública; quem protege os dados é a regra de segurança do banco
    private static final String KEY = "sb_publishable_kpDze4eA5HDpHVllP9NQdg_e7klTKqf";

    static final class HttpError extends IOException {
        final int status;
        HttpError(int status) { super("HTTP " + status); this.status = status; }
        boolean denied() { return status == 400 || status == 401; }
    }

    static void login(Context c, String email, String password) throws Exception {
        keep(c, new JSONObject(http("POST", "/auth/v1/token?grant_type=password", null,
                new JSONObject().put("email", email).put("password", password))));
        sync(c);
    }

    /** Atualiza a cópia local. Sem login, não faz nada; se o acesso foi encerrado, limpa a conta. */
    static synchronized void sync(Context c) throws Exception {
        JSONObject a = Store.auth(c);
        if (a == null) return;
        if (a.getLong("exp") - 60 < System.currentTimeMillis() / 1000) {
            try {
                a = keep(c, new JSONObject(http("POST", "/auth/v1/token?grant_type=refresh_token", null,
                        new JSONObject().put("refresh_token", a.getString("rt")))));
            } catch (HttpError e) {
                if (e.denied()) Store.clear(c);
                throw e;
            }
        }
        JSONArray rows = new JSONArray(http("GET", "/rest/v1/eixo_data?select=data&user_id=eq." + a.getString("uid"), a.getString("at"), null));
        JSONObject d = rows.length() > 0 ? rows.getJSONObject(0).optJSONObject("data") : null;
        if (Store.auth(c) != null) Store.saveData(c, d == null ? new JSONObject() : d);
    }

    private static JSONObject keep(Context c, JSONObject j) throws Exception {
        JSONObject u = j.getJSONObject("user"), a = new JSONObject()
                .put("at", j.getString("access_token")).put("rt", j.getString("refresh_token"))
                .put("exp", System.currentTimeMillis() / 1000 + j.optLong("expires_in", 3600))
                .put("uid", u.getString("id")).put("email", u.optString("email"));
        Store.saveAuth(c, a);
        return a;
    }

    private static String http(String method, String path, String token, JSONObject body) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url + path).openConnection();
        try {
            h.setRequestMethod(method);
            h.setConnectTimeout(15000);
            h.setReadTimeout(20000);
            h.setRequestProperty("apikey", KEY);
            h.setRequestProperty("Content-Type", "application/json");
            if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                h.setDoOutput(true);
                try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            }
            if (h.getResponseCode() >= 400) throw new HttpError(h.getResponseCode());
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally { h.disconnect(); }
    }
    private Cloud() {}
}
