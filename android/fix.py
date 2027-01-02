import re, sys

p = sys.argv[1]
native = len(sys.argv) > 2
s = open(p, encoding="utf-8").read()

def sub(a, b, n=1):
    global s
    assert a in s, a
    s = s.replace(a, b, n)

# 1. Only fix stray unclosed open-auth-modal-btn if it is actually unclosed
m_open = re.search(
    r"getElementById\('open-auth-modal-btn'\)\.addEventListener\('click',\s*\(\)\s*=>\s*\{\s*document\.getElementById\('auth-client-id-input'\)\.value\s*=\s*state\.gcalClientId\s*\|\|\s*'';\s*openModal\('auth-modal'\);\s*\}\);",
    s,
)
if not m_open and re.search(r"(updateAuthUI\(\);)\s*openModal\('auth-modal'\);", s):
    a = "document.getElementById('auth-client-id-input').value = state.gcalClientId || '';"
    tail = re.search(r"(updateAuthUI\(\);)\s*openModal\('auth-modal'\);\s*\}\);", s)
    if tail:
        s = s[:tail.start()] + tail.group(1) + s[tail.end():]
        i = s.index("getElementById('open-auth-modal-btn').addEventListener")
        j = s.index(a, i) + len(a)
        s = s[:j] + "\n        openModal('auth-modal');\n      });" + s[j:]

# 2. Repeating task spawns its next copy only once
if "t.spawned" not in s:
    sub(
        "if (t.done && t.repeat && t.repeat !== 'none') {",
        "if (t.done && !t.spawned && t.repeat && t.repeat !== 'none') {\n          t.spawned = true;",
    )

if native:
    s = s.replace(
        '<script src="https://cdn.tailwindcss.com/3.4.17"></script>',
        '<link rel="stylesheet" href="tw.css"><link rel="stylesheet" href="ui.css"><script src="native.js"></script><script defer src="ui.js"></script>',
    )
    s = re.sub(r'https://unpkg\.com/lucide@[^"]*', 'lucide.min.js', s)
    s = re.sub(r'\s*<script src="https://accounts\.google\.com/gsi/client"[^>]*></script>', '', s)
    s = s.replace(
        'new Date().toISOString().slice(0, 10)',
        'new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10)',
    )
    s = s.replace(
        'now.toISOString().slice(0, 10)',
        'new Date(now - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10)',
    )
    sub(
        "const clientId = document.getElementById('auth-client-id-input').value.trim() || state.gcalClientId;",
        "const clientId = '76304529168-5gri54jolcp4rssrh0abs6hob0n4m7e7.apps.googleusercontent.com';",
    )
    sub(" https://www.googleapis.com/auth/contacts.readonly", "")
    sub(
        "showToast(`Signed in as ${state.googleUser.name}`, 'success');",
        "showToast(`Signed in as ${state.googleUser.name}`, 'success');\n                if (window.afterSignIn) window.afterSignIn(findDriveBackupFile);",
    )
    sub(
        "if (googleAccessToken) {\n            try {\n              const existing",
        "if (googleAccessToken && localStorage.getItem('cd_linked')) {\n            try {\n              const existing",
    )
    s, n = re.subn(
        r"(const metadata = \{ name: 'carrydo-backup.json', mimeType: 'application/json' \};)",
        r"\1\n              const folder = await window.carryFolder(googleAccessToken);\n              if (!existing) metadata.parents = [folder];",
        s,
    )
    assert n == 2
    s, n = re.subn(
        r"\$\{existing\.id\}\?uploadType=multipart`",
        r"${existing.id}?uploadType=multipart&addParents=${folder}`",
        s,
    )
    assert n == 2

open(p, 'w', encoding="utf-8").write(s)
