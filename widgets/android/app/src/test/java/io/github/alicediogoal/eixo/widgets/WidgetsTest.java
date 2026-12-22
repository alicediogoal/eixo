package io.github.alicediogoal.eixo.widgets;

import static org.junit.Assert.*;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WidgetsTest {
    private Context c;

    private static JSONArray json(String name) throws Exception {
        return new JSONArray(new String(WidgetsTest.class.getResourceAsStream("/" + name).readAllBytes(), StandardCharsets.UTF_8));
    }
    private static LocalDateTime at(JSONArray n) throws Exception {
        return LocalDateTime.of(n.getInt(0), n.getInt(1), n.getInt(2), n.getInt(3), n.getInt(4));
    }

    @Before public void setUp() {
        c = RuntimeEnvironment.getApplication();
        Store.box = new Store.Box() {
            @Override public byte[] seal(byte[] b) { return b; }
            @Override public byte[] open(byte[] b) { return b; }
        };
    }

    /** Os casos foram gerados pelo código do iPhone: os dois widgets precisam dar o mesmo resultado. */
    @Test public void mesmasRegrasDoIphone() throws Exception {
        JSONArray cases = json("casos.json"), want = json("esperado.json");
        for (int i = 0; i < cases.length(); i++) {
            JSONObject k = cases.getJSONObject(i), w = want.getJSONObject(i), wm = w.getJSONObject("m"), pay = wm.getJSONObject("pay");
            Model m = new Model(k.getJSONObject("data"), at(k.getJSONArray("now")));
            assertEquals(wm.getString("date"), m.date);
            rows(wm.getJSONArray("agenda"), m.agenda);
            rows(wm.getJSONArray("tasks"), m.tasks);
            rows(wm.getJSONArray("late"), m.late);
            assertEquals(pay.getInt("count"), m.payCount);
            assertEquals(w.getString("brl"), Model.brl(m.payTotal));
            if (!pay.isNull("first")) {
                assertEquals(pay.getJSONObject("first").getString("name"), m.payName);
                assertEquals(pay.getJSONObject("first").getString("when"), m.payWhen);
                assertEquals(pay.getJSONObject("first").getBoolean("late"), m.payLate);
            }
            if (wm.isNull("next")) assertNull(m.nextTime);
            else {
                assertEquals(wm.getJSONObject("next").getString("time"), m.nextTime);
                assertEquals(wm.getJSONObject("next").getString("title"), m.nextTitle);
                assertEquals(wm.getJSONObject("next").getString("when"), m.nextWhen);
            }
            List<Model.Group> g = m.fit(11);
            JSONArray wf = w.getJSONArray("fit");
            assertEquals(wf.length(), g.size());
            for (int j = 0; j < g.size(); j++) assertEquals(wf.getJSONObject(j).getJSONArray("items").length(), g.get(j).shown);
        }
    }
    private static void rows(JSONArray w, List<Model.Row> r) throws Exception {
        assertEquals(w.length(), r.size());
        for (int i = 0; i < r.size(); i++) {
            assertEquals(w.getJSONObject(i).getString("left"), r.get(i).left);
            assertEquals(w.getJSONObject(i).getString("text"), r.get(i).text);
            assertEquals(android.graphics.Color.parseColor(w.getJSONObject(i).getString("color")), r.get(i).color);
        }
    }

    @Test public void nuvemRenovaAcessoEEncerraQuandoNegado() throws Exception {
        List<String> seen = new ArrayList<>();
        int[] refresh = {200};
        MockWebServer s = new MockWebServer();
        s.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest x) {
                seen.add(x.getMethod() + " " + x.getPath() + " " + x.getHeader("Authorization"));
                boolean auth = x.getPath().startsWith("/auth");
                return new MockResponse().setResponseCode(auth ? refresh[0] : 200).setBody(auth
                        ? "{\"access_token\":\"novo\",\"refresh_token\":\"r2\",\"expires_in\":3600,\"user\":{\"id\":\"u1\",\"email\":\"a@b.c\"}}"
                        : "[{\"data\":{\"tasks\":[{\"id\":\"1\"}]}}]");
            }
        });
        s.start();
        try {
            Cloud.url = "http://127.0.0.1:" + s.getPort();
            Cloud.login(c, "a@b.c", "x");
            assertEquals("GET /rest/v1/eixo_data?select=data&user_id=eq.u1 Bearer novo", seen.get(1));
            assertEquals(1, Store.data(c).getJSONArray("tasks").length());
            Store.saveAuth(c, Store.auth(c).put("exp", 0));
            Cloud.sync(c);
            assertTrue(seen.get(2).startsWith("POST /auth/v1/token?grant_type=refresh_token"));
            Store.saveAuth(c, Store.auth(c).put("exp", 0));
            refresh[0] = 500;
            assertThrows(Cloud.HttpError.class, () -> Cloud.sync(c));
            assertNotNull(Store.auth(c));
            refresh[0] = 400;
            assertThrows(Cloud.HttpError.class, () -> Cloud.sync(c));
            assertNull(Store.auth(c));
            assertNull(Store.data(c));
        } finally { s.shutdown(); }
    }

    @Test public void telaDeEntradaETelaConectada() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(View.VISIBLE, a.findViewById(R.id.out).getVisibility());
        save(a.findViewById(android.R.id.content), "app-entrar");
        signIn(new JSONObject());
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(View.VISIBLE, a.findViewById(R.id.in).getVisibility());
        save(a.findViewById(android.R.id.content), "app-conectado");
    }

    @Test public void desenho() throws Exception { draw("claro"); }
    @Test @Config(qualifiers = "+night") public void desenhoEscuro() throws Exception { draw("escuro"); }
    @Test public void desenhoLetraGrande() throws Exception { RuntimeEnvironment.setFontScale(1.3f); draw("letra"); }

    private void signIn(JSONObject data) throws Exception {
        Store.saveAuth(c, new JSONObject().put("email", "alice@exemplo.com").put("exp", 0));
        Store.saveData(c, data);
    }
    private void draw(String tag) throws Exception {
        JSONArray cases = json("casos.json");
        shot(DayWidget.class, 344, 380, "sem-login", tag, LocalDateTime.now());
        for (int i : new int[]{0, 1, 4}) {
            JSONObject k = cases.getJSONObject(i);
            signIn(k.getJSONObject("data"));
            LocalDateTime now = at(k.getJSONArray("now"));
            shot(DayWidget.class, 344, 380, "dia" + i, tag, now);
            shot(DayWidget.class, 300, 270, "diabaixo" + i, tag, now);
            shot(PayWidget.class, 164, 180, "pagar" + i, tag, now);
            shot(PayWidget.class, 140, 120, "pagarbaixo" + i, tag, now);
            shot(NextWidget.class, 164, 180, "proximo" + i, tag, now);
            shot(NextWidget.class, 140, 120, "proximobaixo" + i, tag, now);
        }
    }
    private void shot(Class<?> kind, int w, int h, String name, String tag, LocalDateTime now) throws Exception {
        Bundle o = new Bundle();
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h);
        FrameLayout f = new FrameLayout(c);
        View v = Widgets.build(c, kind, o, now).apply(c, f);
        f.addView(v);
        float d = c.getResources().getDisplayMetrics().density;
        f.measure(View.MeasureSpec.makeMeasureSpec((int) (w * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((int) (h * d), View.MeasureSpec.EXACTLY));
        f.layout(0, 0, f.getMeasuredWidth(), f.getMeasuredHeight());
        View list = f.findViewById(R.id.list);
        if (list != null) assertTrue(name + "/" + tag + ": a lista não cabe", list.getBottom() <= v.getHeight() - v.getPaddingBottom() + 1);
        save(f, tag + "-" + name);
    }
    private static void save(View v, String name) throws Exception {
        File dir = new File("build/telas");
        dir.mkdirs();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
    }
}
