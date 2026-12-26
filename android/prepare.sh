# Builds assets/ from the web app in the repo root. Needs npm. Then add android.jar (API 34) and run build.sh.
set -e; mkdir -p assets; cp native.js assets/
npm i -s tailwindcss@3.4.17 lucide@0.460.0; cp node_modules/lucide/dist/umd/lucide.min.js assets/
python3 - <<'P'
import re
s=open('../index.html').read()
s=s.replace('<script src="https://cdn.tailwindcss.com/3.4.17"></script>','<link rel="stylesheet" href="tw.css"><script src="native.js"></script>')
s=re.sub(r'https://unpkg.com/lucide@[^"]*','lucide.min.js',s)
s=re.sub(r'\s*<script src="https://accounts.google.com/gsi/client"[^>]*></script>','',s)
s=s.replace('new Date().toISOString().slice(0, 10)','new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10)')
s=s.replace('now.toISOString().slice(0, 10)','new Date(now - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10)')
open('assets/index.html','w').write(s)
P
printf '@tailwind base;@tailwind components;@tailwind utilities;' > in.css
npx tailwindcss -i in.css -o assets/tw.css --content assets/index.html --minify
