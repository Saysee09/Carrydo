(function () {
  var KEY = 'carrydo_app_v1', $ = function (i) { return document.getElementById(i); };
  function el(tag, html, cls) { var e = document.createElement(tag); e.innerHTML = html || ''; if (cls) e.className = cls; return e; }
  function data() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } }

  function sheet(title, text, actions) {
    var m = el('div', '', 'fixed inset-0 z-[90] flex justify-center bg-slate-900/60'); m.id = 'cd-modal';
    var box = el('div', '<h3 class="text-lg font-bold"></h3><p class="cd-keep text-sm mt-2"></p>', 'bg-white dark:bg-slate-900 text-slate-800 dark:text-slate-100 w-full p-6');
    box.querySelector('h3').textContent = title; box.querySelector('p').textContent = text;
    (actions || [['Got it']]).forEach(function (a) {
      var b = el('button', a[0], 'w-full mt-3 py-3 rounded-xl font-bold bg-indigo-600 text-white');
      b.onclick = function () { m.remove(); if (a[1]) a[1](); }; box.appendChild(b);
    });
    m.appendChild(box); document.body.appendChild(m);
  }

  // Splash
  var sp = el('div', '<svg width="120" height="120" viewBox="0 0 100 100" fill="none" stroke="#fff" stroke-width="10" stroke-linecap="round" stroke-linejoin="round"><path d="M27 53 41 67 74 34"/></svg><b>CarryDo</b>');
  sp.id = 'cd-splash'; document.body.appendChild(sp); setTimeout(function () { sp.remove(); }, 2100);

  // Sync dot beside the sun / moon button
  var theme = $('mobile-theme-btn'), dot = el('button', '<i></i>'); dot.id = 'cd-dot'; dot.setAttribute('aria-label', 'Backup status');
  theme.parentNode.insertBefore(dot, theme);
  var note = '';
  function paint() {
    var t = ($('sync-status-text') || {}).textContent || '', linked = data().sheetsWebhookUrl || Android.hasSession();
    var c = t === 'Auto-Synced' ? ['#22c55e', 'Backed up.'] : t === 'Syncing...' ? ['#eab308', 'Backing up now…'] :
      linked ? ['#ef4444', 'Not backed up yet. Check your internet, or sign in again.'] : ['#94a3b8', 'Saved on this phone only. Sign in with Google to back up to Drive.'];
    dot.firstChild.style.background = c[0]; note = c[1];
  }
  dot.onclick = function () { sheet('Backup', note); };

  // Long help text goes behind an (i); web-only instructions are hidden.
  function tidy() {
    paint();
    document.querySelectorAll('p:not([id]):not(.cd-keep)').forEach(function (p) {
      var prev = p.previousElementSibling, text = p.textContent.trim().replace(/\s+/g, ' ');
      if (p.dataset.cd || !prev || !/^H[1-4]$/.test(prev.tagName) || text.length < 50) return;
      p.dataset.cd = 1; p.classList.add('cd-hide');
      var i = el('button', 'i', 'cd-i'); i.type = 'button';
      i.onclick = function (e) { e.stopPropagation(); sheet(prev.textContent.replace(/i$/, '').trim(), p.textContent.trim().replace(/\s+/g, ' ')); };
      prev.appendChild(i);
    });
    document.querySelectorAll('[id$="-modal"] h4,[id$="-modal"] h3').forEach(function (h) {
      if (/run on your phone|oauth client id/i.test(h.textContent)) h.parentElement.classList.add('cd-hide');
    });
  }
  var queued;
  new MutationObserver(function () { if (!queued) queued = setTimeout(function () { queued = 0; tidy(); }, 60); })
    .observe(document.body, { childList: true, subtree: true, characterData: true });
  tidy();
  function bar() { Android.bar(document.documentElement.classList.contains('dark')); }
  new MutationObserver(bar).observe(document.documentElement, { attributes: true, attributeFilter: ['class'] }); bar();

  // Google Drive: one CarryDo folder, then back up or restore after sign-in
  var folderId;
  window.carryFolder = async function (token) {
    if (folderId) return folderId;
    var h = { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' }, type = 'application/vnd.google-apps.folder';
    var r = await fetch('https://www.googleapis.com/drive/v3/files?q=' + encodeURIComponent("name='CarryDo' and mimeType='" + type + "' and trashed=false"), { headers: h });
    var j = await r.json(); if (!r.ok) throw new Error('drive');
    if (!j.files[0]) j.files = [await (await fetch('https://www.googleapis.com/drive/v3/files', { method: 'POST', headers: h, body: JSON.stringify({ name: 'CarryDo', mimeType: type }) })).json()];
    return (folderId = j.files[0].id);
  };
  window.afterSignIn = async function (find) {
    if (localStorage.getItem('cd_linked')) return;
    function link(button) { localStorage.setItem('cd_linked', '1'); $(button).click(); }
    try {
      if (!(await find())) return link('drive-backup-btn');
      sheet('Backup found in Drive', 'Which data do you want to keep?', [
        ['Restore my Drive backup', function () { link('drive-restore-btn'); }],
        ['Replace it with this phone’s data', function () { link('drive-backup-btn'); }]]);
    } catch (e) { sheet('Drive not reachable', 'Check your internet and that the Google Drive API is enabled.'); }
  };

  // Walkthrough and reset
  function fresh() {
    var s = data();
    ['tasks', 'meds', 'wishlist', 'kits', 'birthdays', 'events', 'payments', 'contactsCache'].forEach(function (k) { s[k] = []; });
    localStorage.removeItem('cd_linked'); localStorage.setItem('cd_tour', '1'); localStorage.setItem(KEY, JSON.stringify(s)); location.reload();
  }
  function confirmFresh() { sheet('Erase all entries?', 'Every task, tablet, kit, bill, birthday, event and wishlist item on this phone is removed. Export a backup first if you need them.', [['Cancel'], ['Erase and start fresh', fresh]]); }
  function tour(n) {
    var pages = [['✅', 'Welcome to CarryDo', 'Tasks, tablets, bills and birthdays in one place, with reminders even when the app is closed.'],
      ['🧭', 'Get around', 'Use the bar at the bottom: Today, Tasks, Take, Tablets, Buy and Calendar. Tap ⓘ for help.'],
      ['☁️', 'Stay backed up', 'Open the menu and sign in with Google once. The dot at the top turns green when your data is in Drive.'],
      ['🚀', 'Ready?', 'Explore with what is on the phone now, or clear it and enter your own.']];
    var t = el('div', '<div style="font-size:64px">' + pages[n][0] + '</div><h2>' + pages[n][1] + '</h2><p class="cd-keep">' + pages[n][2] + '</p>'); t.id = 'cd-tour';
    function btn(label, fn, cls) { var b = el('button', label, cls); b.onclick = function () { t.remove(); fn(); }; t.appendChild(b); }
    function done() { localStorage.setItem('cd_tour', '1'); }
    if (n < 3) { btn('Next', function () { tour(n + 1); }); btn('Skip', done, 'alt'); }
    else { btn('Explore first', done); btn('Start fresh', function () { done(); confirmFresh(); }, 'alt'); }
    document.body.appendChild(t);
  }
  if (!localStorage.getItem('cd_tour')) tour(0);

  var box = $('settings-modal').firstElementChild;
  [['Show walkthrough again', function () { tour(0); }, 'w-full py-3 rounded-xl font-bold bg-indigo-600 text-white'], ['Reset all data', confirmFresh, 'cd-btn']].forEach(function (a) {
    var b = el('button', a[0], a[2]); b.onclick = function () { $('close-settings-modal').click(); a[1](); }; box.appendChild(b);
  });
  $('mobile-drawer-settings').addEventListener('click', function () { $('mobile-drawer').classList.add('hidden'); });
  var id = $('auth-client-id-input'); if (id) id.parentElement.parentElement.classList.add('cd-hide');
})();
