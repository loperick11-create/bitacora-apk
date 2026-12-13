m = open('src/com/bitacora/app/MainActivity.java').read()
m = m.replace('v3.0', 'v3.2').replace('v3.1', 'v3.2')
m = m.replace('Intent i = new Intent(this, SpeakService.class);',
              'Intent i = new Intent(this, SpeakService.class).putExtra("FORCE_LISTEN", true);')
open('src/com/bitacora/app/MainActivity.java', 'w').write(m)

s = open('src/com/bitacora/app/SpeakService.java').read()
s = s.replace('versión 3 activa.', 'versión 3 punto 2 blindada.').replace('versión 3 punto 1 lista.', 'versión 3 punto 2 blindada.')

old_start = '''    private void startMic() {
        if (isSpeaking || isListening || recognizer == null) return;
        try { isListening = true; recognizer.startListening(speechIntent); }
        catch (Exception e) { isListening = false; handler.postDelayed(this::startMic, 1000); }
    }'''

new_start = '''    private long lastListenTs = 0;
    private Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (!isSpeaking && (!isListening || System.currentTimeMillis() - lastListenTs > 8000)) {
                isListening = false;
                startMic();
            }
            handler.postDelayed(this, 4000);
        }
    };
    private void startMic() {
        if (isSpeaking) return;
        try {
            if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ignored) {} }
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(this);
            isListening = true;
            lastListenTs = System.currentTimeMillis();
            recognizer.startListening(speechIntent);
        } catch (Exception e) { isListening = false; handler.postDelayed(this::startMic, 1000); }
    }'''

s = s.replace(old_start, new_start)
s = s.replace('startForeground(1,', 'handler.postDelayed(watchdog, 4000); startForeground(1,')
s = s.replace('else if (!isSpeaking && !isListening) startMic();',
              'else if (intent != null && intent.getBooleanExtra("FORCE_LISTEN", false)) { isSpeaking = false; isListening = false; startMic(); } else if (!isSpeaking && !isListening) startMic();')
open('src/com/bitacora/app/SpeakService.java', 'w').write(s)
print("V3_2_BLINDADA_OK")
