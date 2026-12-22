package io.github.alicediogoal.eixo.widgets;

import android.graphics.Color;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Regras do Eixo aplicadas aos dados da nuvem. Mantém o mesmo resultado de widgets/iphone/eixo-widget.js. */
final class Model {
    static final class Row {
        final String left, text;
        final int color;
        Row(String left, String text, int color) { this.left = left; this.text = text; this.color = color; }
    }
    static final class Group {
        final String title;
        final boolean late;
        final List<Row> items;
        int shown = 1;
        Group(String title, boolean late, List<Row> items) { this.title = title; this.late = late; this.items = items; }
    }

    private static final String[] WD = {"segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo"};
    private static final Comparator<JSONObject> BY_TIME = Comparator.comparing(o -> str(o, "time"));

    final String date;
    final List<Row> agenda = new ArrayList<>(), tasks = new ArrayList<>(), late = new ArrayList<>();
    double payTotal;
    int payCount;
    String payName, payWhen;
    boolean payLate;
    String nextTime, nextTitle, nextWhen;

    private final JSONObject data;

    Model(JSONObject data, LocalDateTime now) {
        this.data = data;
        LocalDate today = now.toLocalDate();
        String t = today.toString(), week = today.plusDays(7).toString();
        String time = String.format(Locale.ROOT, "%02d:%02d", now.getHour(), now.getMinute());
        date = cap(weekday(today)) + ", " + df(t);

        for (JSONObject e : eventsOn(today)) agenda.add(row(e, orToday(str(e, "time"))));

        List<JSONObject> due = new ArrayList<>(), old = new ArrayList<>();
        for (JSONObject x : list("tasks")) {
            String d = str(x, "due");
            if (d.isEmpty() || str(x, "status").equals("done")) continue;
            if (d.equals(t)) due.add(x);
            else if (d.compareTo(t) < 0) old.add(x);
        }
        due.sort(BY_TIME);
        old.sort(Comparator.comparing(o -> str(o, "due")));
        for (JSONObject x : due) tasks.add(row(x, orToday(str(x, "time"))));
        for (JSONObject x : old) late.add(row(x, df(str(x, "due"))));

        List<JSONObject> bills = new ArrayList<>();
        for (JSONObject x : list("tx")) {
            String d = str(x, "date");
            if (str(x, "type").equals("out") && !x.optBoolean("paid") && !d.isEmpty() && d.compareTo(week) <= 0) bills.add(x);
        }
        bills.sort(Comparator.comparing(o -> str(o, "date")));
        payCount = bills.size();
        for (JSONObject x : bills) payTotal += x.optDouble("val", 0);
        if (payCount > 0) {
            JSONObject b = bills.get(0);
            String d = str(b, "date");
            payName = str(b, "desc").isEmpty() ? "Conta" : str(b, "desc");
            payLate = d.compareTo(t) < 0;
            payWhen = payLate ? "Venceu em " + df(d) : d.equals(t) ? "Vence hoje" : "Vence em " + df(d);
        }

        for (int i = 0; i <= 60 && nextTime == null; i++) {
            LocalDate d = today.plusDays(i);
            JSONObject e = pick(eventsOn(d), i == 0 ? time : null);
            if (e == null) continue;
            nextTime = str(e, "time").isEmpty() ? "Dia todo" : str(e, "time");
            nextTitle = str(e, "title");
            nextWhen = i == 0 ? "Hoje, " + weekday(d) : i == 1 ? "Amanhã, " + weekday(d) : cap(weekday(d)) + ", " + df(d.toString());
        }
    }

    /** Hoje: primeiro o que ainda tem hora pela frente, depois o que é o dia todo. Nos outros dias, o primeiro. */
    private static JSONObject pick(List<JSONObject> events, String now) {
        if (now == null) return events.isEmpty() ? null : events.get(0);
        for (JSONObject e : events) if (!str(e, "time").isEmpty() && str(e, "time").compareTo(now) >= 0) return e;
        for (JSONObject e : events) if (str(e, "time").isEmpty()) return e;
        return null;
    }

    private List<JSONObject> eventsOn(LocalDate day) {
        String d = day.toString();
        List<JSONObject> r = new ArrayList<>();
        for (JSONObject e : list("events")) {
            String start = str(e, "date"), rep = str(e, "rep"), until = str(e, "until");
            if (start.isEmpty()) continue;
            if (rep.isEmpty()) {
                if (start.equals(d)) r.add(e);
                continue;
            }
            if (d.compareTo(start) < 0 || (!until.isEmpty() && d.compareTo(until) > 0)) continue;
            long diff;
            try { diff = ChronoUnit.DAYS.between(LocalDate.parse(start), day); } catch (RuntimeException x) { continue; }
            if (rep.equals("d") || (rep.equals("w") && diff % 7 == 0) || (rep.equals("2w") && diff % 14 == 0)
                    || (rep.equals("m") && d.substring(8).equals(start.substring(8)))) r.add(e);
        }
        r.sort(BY_TIME);
        return r;
    }

    /** Distribui as linhas: cada grupo com itens garante uma e o resto entra em ordem. Cada título ocupa uma linha. */
    List<Group> fit(int units) {
        List<Group> g = new ArrayList<>();
        if (!agenda.isEmpty()) g.add(new Group("Agenda", false, agenda));
        if (!tasks.isEmpty()) g.add(new Group("Tarefas", false, tasks));
        if (!late.isEmpty()) g.add(new Group("Atrasado", true, late));
        int left = units - g.size() * 2;
        for (boolean changed = true; changed && left > 0; ) {
            changed = false;
            for (Group x : g) if (left > 0 && x.shown < x.items.size()) { x.shown++; left--; changed = true; }
        }
        return g;
    }

    static String brl(double v) {
        return (v < 0 ? "-" : "") + "R$ " + String.format(new Locale("pt", "BR"), "%,.2f", Math.abs(v));
    }

    private Row row(JSONObject x, String left) {
        int c = 0xFF8D99AE;
        for (JSONObject a : list("areas")) {
            if (!str(a, "id").equals(str(x, "area"))) continue;
            try { c = Color.parseColor(str(a, "c")); } catch (RuntimeException e) { /* cor inválida: usa o cinza */ }
            break;
        }
        return new Row(left, str(x, "title"), c);
    }
    private List<JSONObject> list(String key) {
        List<JSONObject> r = new ArrayList<>();
        JSONArray a = data.optJSONArray(key);
        for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i) != null) r.add(a.optJSONObject(i));
        return r;
    }
    private static String str(JSONObject o, String k) { return o.isNull(k) ? "" : o.optString(k, ""); }
    private static String orToday(String time) { return time.isEmpty() ? "Hoje" : time; }
    private static String df(String s) { return s.length() < 10 ? s : s.substring(8, 10) + "/" + s.substring(5, 7); }
    private static String weekday(LocalDate d) { return WD[d.getDayOfWeek().getValue() - 1]; }
    private static String cap(String s) { return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }
}
