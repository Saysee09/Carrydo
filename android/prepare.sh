# Builds assets/ from ../index.html. Needs npm. Then add android.jar (API 34) and run build.sh.
set -e; mkdir -p assets; cp native.js ui.js ui.css assets/; cp ../index.html assets/
npm i -s tailwindcss@3.4.17 lucide@0.460.0; cp node_modules/lucide/dist/umd/lucide.min.js assets/
python3 fix.py assets/index.html native
printf '@tailwind base;@tailwind components;@tailwind utilities;' > in.css
npx tailwindcss -i in.css -o assets/tw.css --content assets/index.html,assets/ui.js --minify
