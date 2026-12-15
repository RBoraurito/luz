package doapp.luz;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class BookVoice extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state==null && !Voice.listen(this,1)) complete("sin dictado");
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        complete(result==RESULT_OK?Voice.result(data):"");
    }
    private void complete(String words) {
        finish();
        Books books=Books.active();
        if (books!=null) books.afterVoice(words);
    }
}
