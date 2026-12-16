import {
  money, plainMoney, monthKey, monthLabel, shortDate, today,
  liveProjects, livePayments, billed, paid, awaiting, due, SOURCE_OWNER
} from './ledger.js';
import { fetchCloud, recordPayment, updatePayment, deletePayment } from './cloud.js';

const ICON = {
  edit: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"/></svg>',
  trash: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>'
};

const state = {
  cloud: { schema: 2, projects: [], payments: [], updatedAt: 0 },
  tab: 'home',
  loading: false,
  error: null,
  lastSyncAt: 0,
  installEvent: null,
  storageKey: 'agency_web_v1'
};

const el = {
  view: document.getElementById('view'),
  banners: document.getElementById('banners'),
  refresh: document.getElementById('refresh'),
  toast: document.getElementById('toast'),
  modalRoot: document.getElementById('modal-root')
};

// ---------------------------------------------------------------- local cache
// The book stays readable offline, exactly like the Android app's SharedPreferences cache.
function cacheKey() {
  return state.storageKey;
}

function saveCache() {
  try {
    localStorage.setItem(cacheKey(), JSON.stringify({
      cloud: state.cloud,
      lastSyncAt: state.lastSyncAt
    }));
  } catch { /* storage full or blocked: not fatal */ }
}

function loadCache() {
  try {
    const raw = localStorage.getItem(cacheKey());
    if (!raw) return;
    const parsed = JSON.parse(raw);
    if (parsed && parsed.cloud) {
      state.cloud = parsed.cloud;
      state.lastSyncAt = Number(parsed.lastSyncAt) || 0;
    }
  } catch { /* ignore a corrupt cache */ }
}

// ---------------------------------------------------------------- helpers
function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[c]);
}

let toastTimer = null;
function toast(message) {
  el.toast.textContent = message;
  el.toast.classList.add('is-on');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.toast.classList.remove('is-on'), 3200);
}

function setBusy(busy) {
  state.loading = busy;
  el.refresh.classList.toggle('is-busy', busy);
  el.refresh.disabled = busy;
}

function formatSyncTime(ts) {
  if (!ts) return 'තවම නැත';
  const d = new Date(ts);
  const pad = (n) => String(n).padStart(2, '0');
  return `${shortDate(`${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`)} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

// ---------------------------------------------------------------- data
async function refresh({ silent = false } = {}) {
  if (state.loading) return;
  setBusy(true);
  if (!silent) render();
  try {
    state.cloud = await fetchCloud();
    state.error = null;
    state.lastSyncAt = Date.now();
    saveCache();
  } catch (err) {
    state.error = err.message || 'Cloud connection failed';
  } finally {
    setBusy(false);
    render();
  }
}

// ---------------------------------------------------------------- rendering
function renderBanners() {
  const parts = [];

  if (state.error) {
    parts.push(`
      <div class="banner banner--error" role="alert">
        <div>
          <strong>Sync අසාර්ථක විය</strong>
          <p>${escapeHtml(state.error)}</p>
          <div class="banner__actions">
            <button class="banner__btn" data-action="refresh">නැවත උත්සාහ කරන්න</button>
          </div>
        </div>
      </div>`);
  }

  const offline = typeof navigator !== 'undefined' && navigator.onLine === false;
  if (offline) {
    parts.push(`
      <div class="banner banner--warn">
        <div>
          <strong>අන්තර්ජාලය නැත</strong>
          <p>අවසාන sync කළ දත්ත පෙන්වයි. සම්බන්ධතාවය ආපසු ආ විට refresh කරන්න.</p>
        </div>
      </div>`);
  }

  if (state.installEvent) {
    parts.push(`
      <div class="banner banner--info">
        <div>
          <strong>මෙය phone එකේ ඇප් එකක් ලෙස දමන්න</strong>
          <p>හෝම් ස්ක්‍රීන් එකේ shortcut එකක් සාදා, ඇප් එක මෙන් විවෘත කරන්න.</p>
          <div class="banner__actions">
            <button class="banner__btn" data-action="install">install කරන්න</button>
            <button class="banner__btn" style="background:transparent;color:inherit" data-action="dismiss-install">පසුව</button>
          </div>
        </div>
      </div>`);
  }

  el.banners.innerHTML = parts.join('');
}

function projectRow(project) {
  return `
    <article class="card row">
      <div class="row__badge">₨</div>
      <div class="row__main">
        <p class="row__title">${escapeHtml(project.description || 'Max project')}</p>
        <p class="row__sub">${escapeHtml(shortDate(project.date))}</p>
      </div>
      <div class="row__amount">${escapeHtml(money(project.amount))}</div>
    </article>`;
}

function paymentRow(payment) {
  const verified = payment.verified;
  const who = payment.createdBy === SOURCE_OWNER ? 'ඔබ සටහන් කළා' : 'partner සටහන් කළා';
  return `
    <article class="card row">
      <div class="row__main">
        <p class="row__title">${escapeHtml(payment.note || 'Max Advertising ගෙවීම')}</p>
        <p class="row__sub">${escapeHtml(shortDate(payment.date))} • ${escapeHtml(who)}</p>
        <div class="row__actions" style="margin-top:4px">
          <button class="mini-btn" data-action="edit-payment" data-id="${escapeHtml(payment.id)}" aria-label="ගෙවීම වෙනස් කරන්න">${ICON.edit}</button>
          <button class="mini-btn mini-btn--danger" data-action="delete-payment" data-id="${escapeHtml(payment.id)}" aria-label="ගෙවීම ඉවත් කරන්න">${ICON.trash}</button>
        </div>
      </div>
      <div class="row__side">
        <div class="row__amount">${escapeHtml(money(payment.amount))}</div>
        <span class="pill ${verified ? 'pill--ok' : 'pill--pending'}">${verified ? 'ලැබුණා' : 'තහවුරු කරන්න'}</span>
      </div>
    </article>`;
}

function emptyCard(title, text, actionLabel, action) {
  return `
    <div class="card empty">
      <strong>${escapeHtml(title)}</strong>
      <p>${escapeHtml(text)}</p>
      ${action ? `<div class="banner__actions" style="justify-content:center"><button class="ghost-btn" data-action="${action}">${escapeHtml(actionLabel)}</button></div>` : ''}
    </div>`;
}

function homeScreen() {
  const cloud = state.cloud;
  const thisMonth = monthKey(today());
  const monthProjects = liveProjects(cloud)
    .filter((p) => monthKey(p.date) === thisMonth)
    .sort((a, b) => b.date.localeCompare(a.date));
  const waiting = awaiting(cloud);

  return `
    <div class="section-head" style="margin-bottom:2px">
      <div style="flex:1">
        <p class="screen-sub">ආයුබෝවන් 👋</p>
        <h2 class="screen-title">Max Advertising ගිණුම</h2>
      </div>
      <span class="pill pill--pending">OWNER</span>
    </div>

    <div class="money-cards">
      <div class="money-card">
        <span>ගෙවා ඇති මුදල</span>
        <strong>${escapeHtml(money(paid(cloud)))}</strong>
        <em>partner තහවුරු කළ ගෙවීම්</em>
      </div>
      <div class="money-card money-card--due">
        <span>ගෙවිය යුතු මුදල</span>
        <strong>${escapeHtml(money(due(cloud)))}</strong>
        <em>තවත් ගෙවිය යුතුයි</em>
      </div>
    </div>

    ${waiting > 0 ? `
      <div class="banner banner--warn" style="margin:0">
        <div>
          <strong>තහවුරු කිරීම බලාපොරොත්තුවෙන් ${escapeHtml(money(waiting))}</strong>
          <p>Partner බැංකු SMS එකෙන් තහවුරු කළ පසු ගෙවිය යුතු මුදලෙන් අඩු වේ.</p>
        </div>
      </div>` : ''}

    <div class="metrics">
      <div class="card metric"><span>මේ මාසයේ projects</span><strong>${monthProjects.length}</strong></div>
      <div class="card metric"><span>සියලු projects</span><strong>${liveProjects(cloud).length}</strong></div>
      <div class="card metric"><span>මුළු ඇණවුම්</span><strong>${escapeHtml(money(billed(cloud)))}</strong></div>
    </div>

    <div class="info-note">
      <div class="info-note__icon">i</div>
      <div>
        <h4>ගණනය වන ආකාරය</h4>
        <p>Partner එක් එක් project එකට වෙන වෙනම ගෙවීමක් නොලබයි. ඔබ මාසෙකට වරක් දෙන ගෙවීම් මෙහි සටහන් කරන්න; partner එය තහවුරු කළ විට ගෙවා ඇති මුදල වැඩි වී ගෙවිය යුතු මුදල අඩු වේ.</p>
      </div>
    </div>

    <div class="section-head">
      <div style="flex:1">
        <h3>මේ මාසයේ projects</h3>
        <p class="month-label">${escapeHtml(monthLabel(thisMonth))} • ${escapeHtml(money(monthProjects.reduce((s, p) => s + p.amount, 0)))}</p>
      </div>
      <button class="link" data-action="tab" data-tab="projects">සියල්ල</button>
    </div>

    ${monthProjects.length === 0
      ? emptyCard('මේ මාසයේ තවම projects නැත', 'Partner app එකෙන් project එකක් එකතු කළ පසු මෙහි පෙනේ.', 'නැවත refresh', 'refresh')
      : `<div class="row-list">${monthProjects.map(projectRow).join('')}</div>`}

    <p class="footnote">අවසන් sync: ${escapeHtml(formatSyncTime(state.lastSyncAt))}</p>
  `;
}

function projectsScreen() {
  const projects = liveProjects(state.cloud);
  const months = [...new Set(projects.map((p) => monthKey(p.date)))].sort().reverse();

  const body = months.map((mk) => {
    const list = projects.filter((p) => monthKey(p.date) === mk)
      .sort((a, b) => b.date.localeCompare(a.date));
    const total = list.reduce((s, p) => s + p.amount, 0);
    return `
      <div class="section-head">
        <h3>${escapeHtml(monthLabel(mk))}</h3>
        <span class="value">${escapeHtml(money(total))}</span>
      </div>
      <div class="row-list">${list.map(projectRow).join('')}</div>`;
  }).join('');

  return `
    <div>
      <h2 class="screen-title">සියලු Max projects</h2>
      <p class="screen-sub">මාස අනුව • මුළු ඇණවුම් ${escapeHtml(money(billed(state.cloud)))}</p>
    </div>
    ${projects.length === 0
      ? emptyCard('තවම project නැත', 'Partner app එකෙන් එකතු කළ projects මෙහි දිස්වේ.', 'නැවත refresh', 'refresh')
      : body}
  `;
}

function paymentsScreen() {
  const cloud = state.cloud;
  const payments = livePayments(cloud).sort((a, b) => b.date.localeCompare(a.date));
  const dueAmount = due(cloud);

  return `
    <div>
      <h2 class="screen-title">ගෙවීම්</h2>
      <p class="screen-sub">ඔබ දුන් ගෙවීම් සහ ඒවා තහවුරු වූ තත්ත්වය</p>
    </div>
    <div class="metrics" style="grid-template-columns:1fr 1fr">
      <div class="card metric"><span>ගෙවා ඇති මුදල</span><strong style="color:var(--green)">${escapeHtml(money(paid(cloud)))}</strong></div>
      <div class="card metric"><span>ගෙවිය යුතු මුදල</span><strong style="color:var(--gold)">${escapeHtml(money(dueAmount))}</strong></div>
    </div>
    <button class="primary-btn" data-action="record-payment">
      ${dueAmount > 0 ? `ගෙවීමක් සටහන් කරන්න (${escapeHtml(money(dueAmount))})` : 'ගෙවීමක් සටහන් කරන්න'}
    </button>
    ${payments.length === 0
      ? emptyCard('තවම ගෙවීම් නැත', 'ඔබ ගෙවීමක් සටහන් කළ විට එය මෙහි දිස්වේ. Partner තහවුරු කළ පසු ගෙවිය යුතු මුදලෙන් අඩු වේ.', '', '')
      : `<div class="row-list">${payments.map(paymentRow).join('')}</div>`}
    <p class="footnote">මේ app එකේ partner ගේ පෞද්ගලික බැංකු දත්ත නොමැත.</p>
  `;
}

function render() {
  renderBanners();
  document.querySelectorAll('.tab').forEach((btn) => {
    btn.classList.toggle('is-active', btn.dataset.tab === state.tab);
    btn.setAttribute('aria-selected', btn.dataset.tab === state.tab ? 'true' : 'false');
  });

  if (state.error && !state.lastSyncAt && liveProjects(state.cloud).length === 0) {
    el.view.innerHTML = `
      <div class="loading" style="padding:40px 0">
        <strong style="color:var(--ink)">දත්ත ලබාගත නොහැක</strong>
        <p style="text-align:center;margin:0">${escapeHtml(state.error)}</p>
        <button class="ghost-btn" data-action="refresh">නැවත උත්සාහ කරන්න</button>
      </div>`;
    return;
  }

  if (state.tab === 'projects') el.view.innerHTML = projectsScreen();
  else if (state.tab === 'payments') el.view.innerHTML = paymentsScreen();
  else el.view.innerHTML = homeScreen();
}

// ---------------------------------------------------------------- dialogs
function closeModal() {
  el.modalRoot.innerHTML = '';
}

function openModal(html) {
  el.modalRoot.innerHTML = `<div class="modal-backdrop" data-close="1"><div class="modal" role="dialog" aria-modal="true">${html}</div></div>`;
  const firstInput = el.modalRoot.querySelector('input');
  if (firstInput) setTimeout(() => firstInput.focus(), 60);
}

function openRecordPayment() {
  const dueAmount = due(state.cloud);
  openModal(`
    <h3>ගෙවීමක් සටහන් කරන්න</h3>
    <p class="hint">ගෙවිය යුතු මුදල ${escapeHtml(money(dueAmount))}</p>
    <form id="pay-form" novalidate>
      <div class="field">
        <label for="pay-amount">මුදල (Rs.)</label>
        <input id="pay-amount" name="amount" inputmode="decimal" autocomplete="off"
               value="${dueAmount > 0 ? escapeHtml(plainMoney(dueAmount)) : ''}" />
      </div>
      <div class="field">
        <label for="pay-note">සටහන (optional)</label>
        <input id="pay-note" name="note" maxlength="120" autocomplete="off" />
      </div>
      <p class="modal__note">Partner බැංකු SMS එකෙන් තහවුරු කළ පසු ගෙවා ඇති මුදල සහ ගෙවිය යුතු මුදල යාවත්කාලීන වේ.</p>
      <p class="modal__error" id="pay-error" hidden></p>
      <div class="modal__actions">
        <button type="button" class="ghost-btn" data-close="1">අවලංගු</button>
        <button type="submit" class="primary-btn" style="flex:1">සටහන් කරන්න</button>
      </div>
    </form>
  `);

  const form = document.getElementById('pay-form');
  const error = document.getElementById('pay-error');
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const amount = Number(String(form.amount.value).replace(/,/g, '').trim());
    if (!(amount > 0)) {
      error.textContent = 'වලංගු මුදලක් ඇතුළත් කරන්න';
      error.hidden = false;
      form.amount.setAttribute('aria-invalid', 'true');
      return;
    }
    const submit = form.querySelector('button[type=submit]');
    submit.disabled = true;
    try {
      const result = await recordPayment(amount, form.note.value, state.cloud);
      closeModal();
      toast(result
        ? 'ගෙවීම සටහන් විය. Partner තහවුරු කළ පසු ගෙවිය යුතු මුදල යාවත්කාලීන වේ.'
        : 'මේ ගෙවීම දැනටමත් සටහන් වී ඇත');
      await refresh({ silent: true });
    } catch (err) {
      error.textContent = err.message || 'සටහන් කිරීම අසාර්ථක විය';
      error.hidden = false;
      submit.disabled = false;
    }
  });
}

function openEditPayment(id) {
  const payment = state.cloud.payments.find((p) => p.id === id);
  if (!payment) return;
  openModal(`
    <h3>ගෙවීම වෙනස් කරන්න</h3>
    <p class="hint">${escapeHtml(shortDate(payment.date))}${payment.verified ? ' • දැනටමත් තහවුරු වී ඇත' : ''}</p>
    <form id="edit-form" novalidate>
      <div class="field">
        <label for="edit-amount">මුදල (Rs.)</label>
        <input id="edit-amount" name="amount" inputmode="decimal" autocomplete="off" value="${escapeHtml(plainMoney(payment.amount))}" />
      </div>
      <div class="field">
        <label for="edit-note">සටහන</label>
        <input id="edit-note" name="note" maxlength="120" autocomplete="off" value="${escapeHtml(payment.note)}" />
      </div>
      ${payment.verified
        ? '<p class="modal__note">තහවුරු කළ ගෙවීමක මුදල වෙනස් කළොත් partner නැවත තහවුරු කරන තුරු ගෙවිය යුතු මුදලට එකතු වේ.</p>'
        : ''}
      ${payment.verified ? '<p class="modal__error">තහවුරු කළ ගෙවීමක් මෙහි වෙනස් කළ නොහැක.</p>' : ''}
      <p class="modal__error" id="edit-error" hidden></p>
      <div class="modal__actions">
        <button type="button" class="ghost-btn" data-close="1">අවලංගු</button>
        <button type="submit" class="primary-btn" style="flex:1" ${payment.verified ? 'disabled' : ''}>සුරකින්න</button>
      </div>
    </form>
  `);

  const form = document.getElementById('edit-form');
  const error = document.getElementById('edit-error');
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const amount = Number(String(form.amount.value).replace(/,/g, '').trim());
    if (!(amount > 0)) {
      error.textContent = 'වලංගු මුදලක් ඇතුළත් කරන්න';
      error.hidden = false;
      return;
    }
    const submit = form.querySelector('button[type=submit]');
    submit.disabled = true;
    try {
      await updatePayment(payment.id, amount, form.note.value);
      closeModal();
      toast('ගෙවීම යාවත්කාලීන විය');
      await refresh({ silent: true });
    } catch (err) {
      error.textContent = err.message || 'වෙනස් කිරීම අසාර්ථක විය';
      error.hidden = false;
      submit.disabled = false;
    }
  });
}

function openDeletePayment(id) {
  const payment = state.cloud.payments.find((p) => p.id === id);
  if (!payment) return;
  openModal(`
    <h3>ගෙවීම ඉවත් කරන්නද?</h3>
    <p class="hint">${escapeHtml(money(payment.amount))} ගෙවීම ඉවත් කළොත් partner app එකෙත් ඉවත් වේ.</p>
    <div class="modal__actions">
      <button type="button" class="ghost-btn" data-close="1">අවලංගු</button>
      <button type="button" class="primary-btn btn-danger" style="flex:1" id="confirm-delete">ඉවත් කරන්න</button>
    </div>
  `);
  document.getElementById('confirm-delete').addEventListener('click', async (event) => {
    const btn = event.currentTarget;
    btn.disabled = true;
    try {
      await deletePayment(payment.id);
      closeModal();
      toast('ගෙවීම ඉවත් විය');
      await refresh({ silent: true });
    } catch (err) {
      btn.disabled = false;
      toast(err.message || 'ඉවත් කිරීම අසාර්ථක විය');
    }
  });
}

// ---------------------------------------------------------------- install (PWA)
function setupInstall() {
  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    state.installEvent = event;
    renderBanners();
  });
  window.addEventListener('appinstalled', () => {
    state.installEvent = null;
    renderBanners();
    toast('Phone එකේ install විය — හෝම් ස්ක්‍රීන් එකේ shortcut එක තිබේ');
  });
}

async function promptInstall() {
  if (!state.installEvent) return;
  state.installEvent.prompt();
  const choice = await state.installEvent.userChoice;
  if (choice.outcome === 'accepted') {
    state.installEvent = null;
    renderBanners();
  }
}

function setupServiceWorker() {
  if (!('serviceWorker' in navigator)) return;
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => { /* offline support only */ });
  });
}

// ---------------------------------------------------------------- events
document.addEventListener('click', (event) => {
  const target = event.target.closest('[data-action], [data-close], [data-tab]');
  if (!target) return;

  if (target.dataset.close) {
    if (target.classList.contains('modal-backdrop') && event.target !== target) return;
    closeModal();
    return;
  }

  const action = target.dataset.action;
  if (action === 'refresh') refresh();
  else if (action === 'install') promptInstall();
  else if (action === 'dismiss-install') { state.installEvent = null; renderBanners(); }
  else if (action === 'record-payment') openRecordPayment();
  else if (action === 'edit-payment') openEditPayment(target.dataset.id);
  else if (action === 'delete-payment') openDeletePayment(target.dataset.id);
  else if (action === 'tab') setTab(target.dataset.tab);
});

function setTab(tab) {
  if (!['home', 'projects', 'payments'].includes(tab)) tab = 'home';
  state.tab = tab;
  // Keep the address bar honest so a reload or an installed shortcut lands on the same tab.
  try {
    const url = new URL(window.location.href);
    if (tab === 'home') url.searchParams.delete('tab');
    else url.searchParams.set('tab', tab);
    window.history.replaceState(null, '', url);
  } catch { /* history is optional */ }
  render();
  window.scrollTo({ top: 0 });
}

document.querySelectorAll('.tab').forEach((btn) => {
  btn.addEventListener('click', () => setTab(btn.dataset.tab));
});

el.refresh.addEventListener('click', () => refresh());

document.addEventListener('keydown', (event) => {
  if (event.key === 'Escape') closeModal();
});

window.addEventListener('online', () => { renderBanners(); refresh({ silent: true }); });
window.addEventListener('offline', renderBanners);

document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible') refresh({ silent: true });
});

// ---------------------------------------------------------------- start
loadCache();

// An installed shortcut may open straight into a tab: /?tab=payments
(function readTabFromUrl() {
  const tab = new URLSearchParams(window.location.search).get('tab');
  if (tab && ['home', 'projects', 'payments'].includes(tab)) state.tab = tab;
})();

render();
setupInstall();
setupServiceWorker();
refresh();
