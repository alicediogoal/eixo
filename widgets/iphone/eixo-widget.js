// Eixo: widgets para iPhone (app Scriptable)
// Parâmetro do widget: dia (grande), pagar (pequeno) ou proximo (pequeno).
// Sem parâmetro, o grande mostra "Meu dia" e o pequeno mostra "A pagar".

const CLOUD = {
  url: 'https://uifkzxidgvfokvpahxfh.supabase.co',
  key: 'sb_publishable_kpDze4eA5HDpHVllP9NQdg_e7klTKqf' // chave pública; quem protege os dados é a regra do banco
};
const APP = 'https://alicediogoal.github.io/eixo/';
const K_AUTH = 'eixo_widget_auth';

/* ---------- Regras (as mesmas do Eixo) ---------- */
const p2 = n => String(n).padStart(2, '0');
const iso = d => d.getFullYear() + '-' + p2(d.getMonth() + 1) + '-' + p2(d.getDate());
const noon = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d, 12); };
const addD = (s, n) => { const d = noon(s); d.setDate(d.getDate() + n); return iso(d); };
const df = s => s.slice(8, 10) + '/' + s.slice(5, 7);
const WD = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'];
const wd = s => WD[noon(s).getDay()];
const cap = s => s.charAt(0).toUpperCase() + s.slice(1);
const brl = v => {
  const [i, c] = Math.abs(v).toFixed(2).split('.');
  return (v < 0 ? '-' : '') + 'R$ ' + i.replace(/\B(?=(\d{3})+$)/g, '.') + ',' + c;
};
const byTime = (a, b) => (a.time || '').localeCompare(b.time || '');

function evOn(S, d) {
  return (S.events || []).filter(e => {
    if (!e.date) return false;
    if (!e.rep) return e.date === d;
    if (d < e.date || (e.until && d > e.until)) return false;
    const diff = Math.round((noon(d) - noon(e.date)) / 864e5);
    return e.rep === 'd' || (e.rep === 'w' && diff % 7 === 0) || (e.rep === '2w' && diff % 14 === 0)
      || (e.rep === 'm' && d.slice(8) === e.date.slice(8));
  }).sort(byTime);
}

function model(S, now) {
  const T = iso(now), hm = p2(now.getHours()) + ':' + p2(now.getMinutes()), W = addD(T, 7);
  const color = id => ((S.areas || []).find(a => a.id === id) || {}).c || '#8d99ae';
  const open = (S.tasks || []).filter(t => t.status !== 'done' && t.due);
  const row = (x, left) => ({ left, text: x.title || '', color: color(x.area) });

  const agenda = evOn(S, T).map(e => row(e, e.time || 'Hoje'));
  const tasks = open.filter(t => t.due === T).sort(byTime).map(t => row(t, t.time || 'Hoje'));
  const late = open.filter(t => t.due < T).sort((a, b) => a.due.localeCompare(b.due)).map(t => row(t, df(t.due)));

  const bills = (S.tx || []).filter(x => x.type === 'out' && !x.paid && x.date && x.date <= W)
    .sort((a, b) => a.date.localeCompare(b.date));
  const b = bills[0];
  const pay = {
    total: bills.reduce((s, x) => s + (Number(x.val) || 0), 0),
    count: bills.length,
    first: b ? {
      name: b.desc || 'Conta', late: b.date < T,
      when: b.date < T ? 'Venceu em ' + df(b.date) : b.date === T ? 'Vence hoje' : 'Vence em ' + df(b.date)
    } : null
  };

  let next = null;
  for (let i = 0; i <= 60 && !next; i++) {
    const d = addD(T, i), L = evOn(S, d);
    // Hoje: primeiro o que ainda tem hora pela frente, depois o que é o dia todo
    const e = i ? L[0] : L.find(x => x.time && x.time >= hm) || L.find(x => !x.time);
    if (e) next = {
      time: e.time || 'Dia todo', title: e.title || '',
      when: i === 0 ? 'Hoje, ' + wd(d) : i === 1 ? 'Amanhã, ' + wd(d) : cap(wd(d)) + ', ' + df(d)
    };
  }
  return { date: cap(wd(T)) + ', ' + df(T), agenda, tasks, late, pay, next };
}

/* Distribui as linhas do "Meu dia": cada grupo com itens garante uma linha e o resto entra em ordem.
   "units" é a altura disponível, em linhas; cada título ocupa uma. */
function fit(groups, units) {
  const G = groups.filter(g => g.items.length).map(g => ({ ...g, n: 1 }));
  let left = units - G.length * 2;
  for (let ch = true; ch && left > 0;) {
    ch = false;
    for (const g of G) if (left > 0 && g.n < g.items.length) { g.n++; left--; ch = true; }
  }
  return G.map(g => ({ title: g.title, late: g.late, items: g.items.slice(0, g.n), more: g.items.length - g.n }));
}

/* ---------- Nuvem ---------- */
const readAuth = () => { try { return Keychain.contains(K_AUTH) ? JSON.parse(Keychain.get(K_AUTH)) : null; } catch (e) { return null; } };
const fm = FileManager.local();
const cacheFile = fm.joinPath(fm.documentsDirectory(), 'eixo-widget-cache.json');
const readCache = () => { try { return fm.fileExists(cacheFile) ? JSON.parse(fm.readString(cacheFile)) : null; } catch (e) { return null; } };

async function http(method, path, token, body) {
  const r = new Request(CLOUD.url + path);
  r.method = method;
  r.timeoutInterval = 15;
  r.headers = { apikey: CLOUD.key, 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) };
  if (body) r.body = JSON.stringify(body);
  const text = await r.loadString(), status = r.response.statusCode;
  if (status >= 400) throw Object.assign(new Error('HTTP ' + status), { status });
  return JSON.parse(text);
}
function saveAuth(j) {
  const a = { at: j.access_token, rt: j.refresh_token, exp: Date.now() / 1000 + (j.expires_in || 3600), uid: j.user.id, email: j.user.email };
  Keychain.set(K_AUTH, JSON.stringify(a));
  return a;
}
async function session() {
  const a = readAuth();
  if (!a || a.exp - 60 > Date.now() / 1000) return a;
  try {
    return saveAuth(await http('POST', '/auth/v1/token?grant_type=refresh_token', null, { refresh_token: a.rt }));
  } catch (e) {
    const b = readAuth(); // outro widget pode ter renovado o acesso ao mesmo tempo
    if (b && b.rt !== a.rt) return b;
    if (e.status === 400 || e.status === 401) { signOut(); return null; }
    throw e;
  }
}
function signOut() {
  if (Keychain.contains(K_AUTH)) Keychain.remove(K_AUTH);
  if (fm.fileExists(cacheFile)) fm.remove(cacheFile);
}
/* Devolve {state:'login'|'ok'|'erro', data} e usa os últimos dados salvos quando está sem internet */
async function load() {
  try {
    const a = await session();
    if (!a) return { state: 'login' };
    const rows = await http('GET', '/rest/v1/eixo_data?select=data&user_id=eq.' + a.uid, a.at);
    const data = (rows[0] || {}).data || {};
    fm.writeString(cacheFile, JSON.stringify(data));
    return { state: 'ok', data };
  } catch (e) {
    const data = readCache();
    return data ? { state: 'ok', data } : { state: 'erro' };
  }
}

/* ---------- Visual ---------- */
const dyn = (l, d) => Color.dynamic(new Color(l), new Color(d));
const C = {
  bg: dyn('#ffffff', '#211d3c'), tx: dyn('#1f1a3d', '#f3f1ff'), mu: dyn('#625d7e', '#aca6cc'),
  no: dyn('#c2372f', '#ff918b'), ac: new Color('#5b4bdb'), w: new Color('#ffffff'), w2: new Color('#e8e5fb')
};
function text(to, s, font, color, lines = 1) {
  const t = to.addText(s);
  t.font = font; t.textColor = color; t.lineLimit = lines;
  return t;
}
const F = { sm: () => Font.systemFont(13), smB: () => Font.semiboldSystemFont(13), row: () => Font.systemFont(15), rowB: () => Font.semiboldSystemFont(14) };

function base(bg) {
  const w = new ListWidget();
  w.backgroundColor = bg;
  w.url = APP;
  w.refreshAfterDate = new Date(Date.now() + 30 * 60e3);
  return w;
}
function notice(title, msg) {
  const w = base(C.bg);
  w.setPadding(14, 14, 14, 14);
  text(w, title, Font.boldSystemFont(16), C.tx, 2);
  w.addSpacer(4);
  text(w, msg, F.sm(), C.mu, 5);
  w.addSpacer();
  return w;
}
function wDay(m) {
  const w = base(C.bg);
  w.setPadding(18, 18, 14, 18);
  const top = w.addStack();
  top.bottomAlignContent();
  text(top, 'Meu dia', Font.boldSystemFont(20), C.tx);
  top.addSpacer();
  text(top, m.date, F.sm(), C.mu);
  const G = fit([{ title: 'Agenda', items: m.agenda }, { title: 'Tarefas', items: m.tasks }, { title: 'Atrasado', late: true, items: m.late }], 11);
  if (!G.length) {
    w.addSpacer();
    text(w, 'Dia livre', Font.boldSystemFont(18), C.tx);
    w.addSpacer(2);
    text(w, 'Nada marcado para hoje.', F.row(), C.mu);
  }
  for (const g of G) {
    w.addSpacer(10);
    text(w, g.title + (g.more ? ` (mais ${g.more})` : ''), F.smB(), g.late ? C.no : C.mu);
    for (const i of g.items) {
      w.addSpacer(5);
      const r = w.addStack();
      r.centerAlignContent();
      const dot = r.addStack();
      dot.size = new Size(9, 9); dot.cornerRadius = 4.5; dot.backgroundColor = new Color(i.color);
      r.addSpacer(9);
      const l = r.addStack();
      l.size = new Size(48, 0);
      text(l, i.left, F.rowB(), C.tx);
      l.addSpacer();
      r.addSpacer(6);
      text(r, i.text, F.row(), C.tx);
      r.addSpacer();
    }
  }
  w.addSpacer();
  return w;
}
function wPay(m) {
  const w = base(C.bg), p = m.pay;
  w.setPadding(14, 14, 14, 14);
  text(w, 'A pagar em 7 dias', F.sm(), C.mu).minimumScaleFactor = 0.8;
  w.addSpacer(3);
  text(w, brl(p.total), Font.boldSystemFont(23), C.tx).minimumScaleFactor = 0.6;
  w.addSpacer();
  if (p.first) {
    text(w, p.first.name, Font.boldSystemFont(14), p.first.late ? C.no : C.tx, 2);
    text(w, p.first.when, F.sm(), C.mu);
    if (p.count > 1) text(w, p.count === 2 ? 'e mais 1 conta' : `e mais ${p.count - 1} contas`, F.sm(), C.mu);
  } else text(w, 'Nada em aberto.', F.sm(), C.mu, 2);
  return w;
}
function wNext(m) {
  const w = base(C.ac), n = m.next;
  w.setPadding(14, 14, 14, 14);
  text(w, 'Próximo compromisso', F.sm(), C.w2, 2);
  w.addSpacer(3);
  if (n) {
    text(w, n.time, Font.boldSystemFont(n.time === 'Dia todo' ? 24 : 32), C.w).minimumScaleFactor = 0.7;
    w.addSpacer();
    text(w, n.title, Font.boldSystemFont(14), C.w, 2);
    text(w, n.when, F.sm(), C.w2);
  } else {
    w.addSpacer();
    text(w, 'Nada marcado', Font.boldSystemFont(16), C.w, 2);
    w.addSpacer(2);
    text(w, 'Agenda livre.', F.sm(), C.w2);
  }
  return w;
}
function build(kind, r) {
  if (r.state === 'login') {
    const w = notice('Entre no Eixo', 'Toque aqui para abrir o Scriptable e entrar com a sua conta.');
    w.url = URLScheme.forRunningScript();
    return w;
  }
  if (r.state === 'erro') return notice('Sem conexão', 'Tento de novo daqui a pouco.');
  const m = model(r.data, new Date());
  return kind === 'dia' ? wDay(m) : kind === 'proximo' ? wNext(m) : wPay(m);
}
function kindOf(param, family) {
  const p = String(param || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLowerCase();
  if (p.startsWith('dia') || p.startsWith('meu')) return 'dia';
  if (p.startsWith('prox')) return 'proximo';
  if (p.startsWith('pag') || p.startsWith('a pag')) return 'pagar';
  return family === 'large' || family === 'extraLarge' ? 'dia' : 'pagar';
}

/* ---------- Uso dentro do Scriptable ---------- */
async function say(title, message) {
  const a = new Alert();
  a.title = title; a.message = message;
  a.addAction('OK');
  await a.presentAlert();
}
async function login() {
  const a = new Alert();
  a.title = 'Entrar no Eixo';
  a.message = 'Use o mesmo e-mail e senha do Eixo. A senha não fica guardada.';
  const mail = a.addTextField('E-mail');
  if (mail && mail.setEmailAddressKeyboard) mail.setEmailAddressKeyboard();
  a.addSecureTextField('Senha');
  a.addAction('Entrar');
  a.addCancelAction('Cancelar');
  if (await a.presentAlert() === -1) return false;
  try {
    saveAuth(await http('POST', '/auth/v1/token?grant_type=password', null, { email: a.textFieldValue(0).trim(), password: a.textFieldValue(1) }));
    await say('Tudo certo', 'Agora coloque os widgets na Tela de Início.');
    return true;
  } catch (e) {
    await say('Não deu para entrar', e.status === 400 || e.status === 401 ? 'E-mail ou senha incorretos.' : 'Confira a internet e tente de novo.');
    return false;
  }
}
async function menu() {
  if (!readAuth() && !await login()) return;
  const a = new Alert();
  a.title = 'Widgets do Eixo';
  a.message = (readAuth() || {}).email || '';
  ['Ver Meu dia', 'Ver A pagar', 'Ver Próximo compromisso'].forEach(t => a.addAction(t));
  a.addDestructiveAction('Sair da conta');
  a.addCancelAction('Fechar');
  const i = await a.presentSheet();
  if (i === 3) { signOut(); return say('Pronto', 'Você saiu da conta neste iPhone.'); }
  if (i < 0) return;
  const w = build(['dia', 'pagar', 'proximo'][i], await load());
  await (i ? w.presentSmall() : w.presentLarge());
}

if (config.runsInWidget) Script.setWidget(build(kindOf(args.widgetParameter, config.widgetFamily), await load()));
else await menu();
Script.complete();
