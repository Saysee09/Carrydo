set -e
rm -rf obj; mkdir obj
javac -nowarn --release 8 -cp android.jar -d obj src/app/*.java
dalvik-exchange --dex --output=classes.dex obj
aapt package -f -M AndroidManifest.xml -S res -A assets -I android.jar -F u.apk
aapt add u.apk classes.dex >/dev/null
zipalign -f 4 u.apk a.apk
[ -f carrydo.keystore ] || keytool -genkeypair -keystore carrydo.keystore -alias carrydo -keyalg RSA -keysize 2048 -validity 10000 -storepass "$KS_PASS" -keypass "$KS_PASS" -dname CN=CarryDo
apksigner sign --ks carrydo.keystore --ks-pass env:KS_PASS --out CarryDo-v2.2.apk a.apk
apksigner verify CarryDo-v2.2.apk && echo OK
