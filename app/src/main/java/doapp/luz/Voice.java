package doapp.luz;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import java.util.*;

final class Voice {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextToSpeech tts;
    private Runnable next, pending;
    private int generation;
    private boolean ready, closed, broken;
    private final Runnable error;
    float rate = 0.9f;

    Voice(Context c, Runnable error) {
        this.error = error;
        tts = new TextToSpeech(c, status -> handler.post(() -> {
            if (closed) return;
            if (status != TextToSpeech.SUCCESS || tts.setLanguage(new Locale("es","DO")) < 0
                    && tts.setLanguage(new Locale("es","ES")) < 0) {
                broken = true;
                error.run();
                return;
            }
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String id) {}
                public void onDone(String id) { finish(id,false); }
                public void onError(String id) { finish(id,true); }
            });
            ready = true;
            if (pending != null) pending.run();
        }));
    }
    private void finish(String id, boolean failed) {
        handler.post(() -> {
            if (closed || !id.equals(String.valueOf(generation))) return;
            Runnable done = next;
            next = null;
            if (failed) error.run();
            else if (done != null) done.run();
        });
    }
    void stop() {
        generation++;
        next = pending = null;
        if (ready) tts.stop();
    }
    void say(String s) { say(s,null); }
    void say(String s, Runnable done) {
        stop();
        if (broken) { error.run(); return; }
        if (!ready) { pending = () -> say(s,done); return; }
        tts.setSpeechRate(rate);
        next = done;
        if (tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, String.valueOf(generation)) == TextToSpeech.ERROR)
            error.run();
    }
    void close() { closed = true; stop(); tts.shutdown(); }

    static boolean listen(Activity a, int code) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"es-DO");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Te escucho");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
        try { a.startActivityForResult(i,code); return true; }
        catch (ActivityNotFoundException | SecurityException ex) { return false; }
    }
    static String result(Intent data) {
        if (data == null) return "";
        ArrayList<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        return r == null || r.isEmpty() ? "" : r.get(0);
    }
}
