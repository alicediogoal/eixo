package io.github.alicediogoal.eixo.widgets;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import org.json.JSONObject;

/** Entrar na conta e colocar os widgets na tela inicial. */
public final class MainActivity extends Activity {
    private interface Work { void run() throws Exception; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.main);
        on(R.id.login, () -> {
            EditText e = findViewById(R.id.email), p = findViewById(R.id.pass);
            String email = e.getText().toString().trim(), pass = p.getText().toString();
            if (email.isEmpty() || pass.isEmpty()) { say("Preencha o e-mail e a senha."); return; }
            work("Entrando…", "", () -> Cloud.login(this, email, pass));
        });
        on(R.id.sync, () -> work("Atualizando…", "Atualizado.", () -> Cloud.sync(this)));
        on(R.id.open, () -> startActivity(new Intent(this, OpenActivity.class)));
        on(R.id.logout, () -> { Store.clear(this); say("Você saiu da conta."); show(); });
        on(R.id.add_day, () -> pin(DayWidget.class));
        on(R.id.add_pay, () -> pin(PayWidget.class));
        on(R.id.add_next, () -> pin(NextWidget.class));
        show();
    }

    private void on(int id, Runnable r) { findViewById(id).setOnClickListener(v -> r.run()); }
    private void say(String s) { ((TextView) findViewById(R.id.msg)).setText(s); }

    private void show() {
        JSONObject a = Store.auth(this);
        findViewById(R.id.out).setVisibility(a == null ? View.VISIBLE : View.GONE);
        findViewById(R.id.in).setVisibility(a == null ? View.GONE : View.VISIBLE);
        if (a != null) {
            ((TextView) findViewById(R.id.who)).setText("Conectado como " + a.optString("email"));
            ((EditText) findViewById(R.id.pass)).setText("");
        }
        Widgets.renderAll(this);
    }

    private void work(String doing, String done, Work w) {
        say(doing);
        findViewById(R.id.login).setEnabled(false);
        findViewById(R.id.sync).setEnabled(false);
        new Thread(() -> {
            String r = done;
            boolean had = Store.auth(this) != null;
            try { w.run(); }
            catch (Cloud.HttpError e) {
                r = !e.denied() ? "O servidor não respondeu direito. Tente de novo daqui a pouco."
                        : had ? "Seu acesso venceu. Entre de novo." : "E-mail ou senha incorretos.";
            } catch (Exception e) { r = "Confira a internet e tente de novo."; }
            String msg = r;
            runOnUiThread(() -> {
                findViewById(R.id.login).setEnabled(true);
                findViewById(R.id.sync).setEnabled(true);
                say(msg);
                show();
            });
        }).start();
    }

    private void pin(Class<?> widget) {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this, widget), null, null))
            say("Segure o dedo em um espaço vazio da tela inicial, toque em Widgets e procure Eixo Widgets.");
    }
}
