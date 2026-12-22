package io.github.alicediogoal.eixo.widgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDateTime;
import java.util.List;
import org.json.JSONObject;

/** Desenho dos três widgets e base comum dos providers. */
abstract class Widgets extends AppWidgetProvider {
    static final Class<?>[] ALL = {DayWidget.class, PayWidget.class, NextWidget.class};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, getClass(), m.getAppWidgetOptions(id), LocalDateTime.now()));
        SyncJob.ensure(c);
        if (System.currentTimeMillis() - Store.lastSync(c) > 10 * 60_000L) SyncJob.soon(c, 0);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        m.updateAppWidget(id, build(c, getClass(), o, LocalDateTime.now()));
    }

    static void renderAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : ALL)
            for (int id : m.getAppWidgetIds(new ComponentName(c, k)))
                m.updateAppWidget(id, build(c, k, m.getAppWidgetOptions(id), LocalDateTime.now()));
    }

    static RemoteViews build(Context c, Class<?> kind, Bundle o, LocalDateTime now) {
        if (Store.auth(c) == null) return notice(c, "Entre no Eixo", "Toque aqui para entrar com a sua conta.", MainActivity.class);
        JSONObject d = Store.data(c);
        if (d == null) return notice(c, "Carregando", "Buscando seus dados na nuvem.", OpenActivity.class);
        Model m = new Model(d, now);
        float font = c.getResources().getConfiguration().fontScale;
        int h = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        RemoteViews v = kind == DayWidget.class ? day(c, m, h <= 0 ? 11 : (int) ((h - 58) / (25 * font)))
                : kind == PayWidget.class ? pay(c, m, h > 0 && h < 125 * font) : next(c, m, h > 0 && h < 155 * font);
        // Letra grande em widget baixo: sai o rótulo para o conteúdo não ser cortado
        if (kind != DayWidget.class && h > 0 && h < 105 * font) v.setViewVisibility(R.id.label, View.GONE);
        v.setOnClickPendingIntent(android.R.id.background, tap(c, OpenActivity.class));
        return v;
    }

    private static RemoteViews day(Context c, Model m, int units) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_day);
        v.setTextViewText(R.id.date, m.date);
        v.removeAllViews(R.id.list);
        List<Model.Group> groups = m.fit(units);
        v.setViewVisibility(R.id.empty, groups.isEmpty() ? View.VISIBLE : View.GONE);
        for (Model.Group g : groups) {
            RemoteViews h = new RemoteViews(c.getPackageName(), g.late ? R.layout.head_late : R.layout.head);
            int more = g.items.size() - g.shown;
            h.setTextViewText(R.id.h, g.title + (more > 0 ? " (mais " + more + ")" : ""));
            v.addView(R.id.list, h);
            for (Model.Row i : g.items.subList(0, g.shown)) {
                RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.row);
                r.setInt(R.id.dot, "setColorFilter", i.color);
                r.setTextViewText(R.id.left, i.left);
                r.setTextViewText(R.id.text, i.text);
                v.addView(R.id.list, r);
            }
        }
        return v;
    }

    private static RemoteViews pay(Context c, Model m, boolean compact) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_pay);
        v.setTextViewText(R.id.total, Model.brl(m.payTotal));
        boolean any = m.payCount > 0;
        v.setViewVisibility(R.id.name, any && !m.payLate ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.name_late, any && m.payLate ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.name, m.payName);
        v.setTextViewText(R.id.name_late, m.payName);
        v.setTextViewText(R.id.when, any ? m.payWhen : "Nada em aberto.");
        v.setViewVisibility(R.id.more, m.payCount > 1 && !compact ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.more, m.payCount == 2 ? "e mais 1 conta" : "e mais " + (m.payCount - 1) + " contas");
        return v;
    }

    private static RemoteViews next(Context c, Model m, boolean compact) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_next);
        boolean any = m.nextTime != null;
        if (compact) v.setTextViewText(R.id.label, "Próximo");
        v.setInt(R.id.title, "setMaxLines", compact ? 1 : 2);
        v.setViewVisibility(R.id.time, any ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.time, m.nextTime);
        v.setTextViewText(R.id.title, any ? m.nextTitle : "Nada marcado");
        v.setTextViewText(R.id.when, any ? m.nextWhen : "Agenda livre.");
        return v;
    }

    private static RemoteViews notice(Context c, String title, String text, Class<?> target) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_notice);
        v.setTextViewText(R.id.title, title);
        v.setTextViewText(R.id.text, text);
        v.setOnClickPendingIntent(android.R.id.background, tap(c, target));
        return v;
    }
    private static PendingIntent tap(Context c, Class<?> target) {
        return PendingIntent.getActivity(c, 0, new Intent(c, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
