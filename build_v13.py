yml = '''name: Build APK
on: [push]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'
      - name: Inject Secret
        env:
          GKEY: ${{ secrets.GEMINI_KEY }}
        run: |
          python3 -c 'import os; s=open("src/com/bitacora/app/MainActivity.java").read(); open("src/com/bitacora/app/MainActivity.java","w").write(s.replace("__SECRET_KEY__", os.environ["GKEY"].strip()))'
      - name: Compile & Sign APK
        run: |
          SDK=$(ls -d "$ANDROID_HOME/platforms/android-"* | tail -n 1)/android.jar
          BT=$(ls -d "$ANDROID_HOME/build-tools/"* | tail -n 1)
          mkdir -p build
          "$BT/aapt2" link -o build/unaligned.apk -I "$SDK" --manifest AndroidManifest.xml --java build
          javac --release 11 -cp "$SDK" -d build src/com/bitacora/app/*.java
          "$BT/d8" --lib "$SDK" --output build build/com/bitacora/app/*.class
          cd build && zip -qj unaligned.apk classes.dex && cd ..
          "$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
          "$BT/apksigner" sign --ks bitacora.jks --ks-pass pass:123456 --out BitacoraNativa.apk build/aligned.apk
      - uses: actions/upload-artifact@v4
        with:
          name: BitacoraNativa
          path: BitacoraNativa.apk
'''
open('.github/workflows/build.yml', 'w').write(yml)

s = open('src/com/bitacora/app/MainActivity.java').read()
s = s.replace('v12.0', 'v13.0')
s = s.replace('replyTxt.setText("Error API (" + code + "): " + err);',
              'String cleanErr = err.contains("API_KEY") ? "Clave API inválida: actualiza GEMINI_KEY." : "Error servidor (" + code + ")"; prefs.edit().putString("last_reply", cleanErr).apply(); replyTxt.setText(cleanErr);')
open('src/com/bitacora/app/MainActivity.java', 'w').write(s)
print("V13_COMPILADOR_LISTO")
