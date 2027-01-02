(function () {
  var KEY = 'carrydo_app_v1';
  try { delete Navigator.prototype.serviceWorker; } catch (e) {}
  // The alarms below replace the page's own reminder pop-ups.
  window.Notification = function (title, o) { if (!/Reminder/.test(title)) Android.notify(title, (o && o.body) || ''); };
  Notification.permission = 'granted';
  Notification.requestPermission = function () { return Promise.resolve('granted'); };

  function day(d) { return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2) + '-' + ('0' + d.getDate()).slice(-2); }
  function schedule(raw) {
    var s; try { s = JSON.parse(raw); } catch (e) { return; }
    if (!s) return;
    var out = [], now = Date.now();
    function add(date, time, title, text) {
      var at = new Date(date + 'T' + (time || '09:00') + ':00').getTime();
      if (at > now) out.push({ at: at, title: title, text: String(text) });
    }
    if (s.remindersEnabled) {
      (s.tasks || []).forEach(function (t) { if (!t.done && t.date) add(t.date, t.time, 'Task reminder', t.title); });
      (s.events || []).forEach(function (v) { if (v.date) add(v.date, v.time, 'Event today', v.title); });
      (s.payments || []).forEach(function (p) { if (p.dueDate && !p.paid && p.status !== 'paid') add(p.dueDate, '', 'Payment due', p.name); });
      (s.birthdays || []).forEach(function (b) {
        if (!b.date) return;
        var y = new Date().getFullYear();
        [y, y + 1].forEach(function (yy) { add(yy + b.date.slice(4), '', 'Birthday today', b.name); });
      });
      function medDue(m, d) {
        var f = m.frequency || 'daily';
        if (f === 'interval') {
          var step = Math.max(2, Number(m.intervalDays || 2));
          var p = String(m.startDate || day(new Date())).split('-');
          var anchor = new Date(Number(p[0]), (Number(p[1]) || 1) - 1, Number(p[2]) || 1);
          var cur = new Date(d.getFullYear(), d.getMonth(), d.getDate());
          var diff = Math.round((cur - anchor) / 86400000);
          return diff >= 0 && (diff % step === 0);
        }
        if (f === 'weekdays' || f === 'weekly') {
          var days = (Array.isArray(m.weekDays) && m.weekDays.length) ? m.weekDays.map(Number) : [Number(m.weekDay || 0)];
          return days.indexOf(d.getDay()) >= 0;
        }
        if (f === 'monthly') {
          var last = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate();
          return d.getDate() === Math.min(Math.max(1, Number(m.monthDay || 1)), last);
        }
        return true;
      }
      for (var i = 0; i < 35; i++) {
        var d = new Date(); d.setDate(d.getDate() + i);
        var dStr = day(d);
        (s.meds || []).forEach(function (m) {
          if (!medDue(m, d)) return;
          var slots = (Array.isArray(m.slots) && m.slots.length) ? m.slots : (m.time ? [{ key: 'morning', label: 'Dose', time: m.time }] : []);
          var takenDoses = m.takenDoses || [];
          var takenDates = m.takenDates || [];
          slots.forEach(function (sl) {
            var already = takenDoses.indexOf(dStr + '@' + sl.key) >= 0 || (slots.length === 1 && takenDates.indexOf(dStr) >= 0);
            if (sl.time && !already) add(dStr, sl.time, 'Tablet reminder (' + (sl.label || 'Dose') + ')', 'Take ' + m.name + ' (' + (m.dosage || '1 dose') + ')');
          });
        });
      }
    }
    out.sort(function (a, b) { return a.at - b.at; });
    Android.schedule(JSON.stringify(out.slice(0, 300)));
  }
  var set = Storage.prototype.setItem;
  Storage.prototype.setItem = function (k, v) { set.call(this, k, v); if (k === KEY) schedule(v); };
  schedule(localStorage.getItem(KEY));

  // Save exports to the phone's Downloads folder.
  var blobs = {}, make = URL.createObjectURL;
  URL.createObjectURL = function (b) { var u = make.call(URL, b); blobs[u] = b; return u; };
  var click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    var b = blobs[this.href], name = this.download;
    if (!b || !name) return click.call(this);
    var r = new FileReader();
    r.onload = function () { Android.save(name, b.type.split(';')[0], r.result.split(',')[1]); };
    r.readAsDataURL(b);
  };
  // Google sign-in: runs in the phone's browser, tokens come back from Android.
  var gCb;
  window.gDone = function (token, error) { if (gCb) gCb({ access_token: token, error: error }); };
  window.google = { accounts: { oauth2: {
    initTokenClient: function (c) {
      gCb = c.callback;
      return { requestAccessToken: function () { Android.signIn(c.client_id, c.scope); } };
    },
    revoke: function () { Android.signOut(); }
  } } };
  window.addEventListener('load', function () {
    var s = JSON.parse(localStorage.getItem(KEY) || '{}');
    if (s.gcalClientId && Android.hasSession()) setTimeout(function () { document.getElementById('google-signin-btn').click(); }, 500);
  });

  // Voice input through Android's speech screen.
  var rec;
  window.SpeechRecognition = window.webkitSpeechRecognition = function () {
    this.start = function () { rec = this; Android.listen(this.lang || 'en-IN'); };
  };
  window.voiceDone = function (text) {
    if (!rec) return;
    if (text) rec.onresult({ results: [[{ transcript: text }]] }); else rec.onerror();
  };

  window.appBack = function () {
    var open = document.querySelectorAll('[id$="-modal"].flex:not(.hidden), #mobile-drawer:not(.hidden)');
    if (!open.length) return false;
    var m = open[open.length - 1]; m.classList.add('hidden'); m.classList.remove('flex'); return true;
  };
})();