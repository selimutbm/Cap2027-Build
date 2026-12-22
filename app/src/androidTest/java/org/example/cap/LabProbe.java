package org.example.cap;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.Objects;

/** Disposable emulator. No interaction with documents, accounts or real usage histories. */
public final class LabProbe extends Instrumentation {
    private String phase;
    public void onCreate(Bundle b) {super.onCreate(b); phase=b.getString("phase"); start();}
    @Override public void onStart(){
        Bundle out = new Bundle();
        int result = Activity.RESULT_CANCELED;
        try {
            Context c=getTargetContext();
            if(!"org.example.cap.next".equals(c.getPackageName())) throw new AssertionError("Package");
            SharedPreferences p=c.getSharedPreferences("cap2027_local",0);
            String fixture="{\"version\":1,\"weight\":[],\"screen\":[],\"notes\":{\"2020-01-02\":\"sample\"}}";
            if("seed".equals(phase)){
                AlphaProbe.require(p.edit().putString("state",fixture).commit(),"fixture");
            } else if ("upgrade".equals(phase)) {
                AlphaProbe.require(Objects.equals(fixture,p.getString("state",null)),"Preference changed on upgrade");
                Intent intent=new Intent(c,org.example.focus.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity page=startActivitySync(intent);
                SystemClock.sleep(1200);
                AlphaProbe.test(this,page);
            } else if ("receipt".equals(phase)){
                AlphaProbe.receipt(c);
            } else throw new AssertionError("Unknown phase");
            result=Activity.RESULT_OK;
            out.putString("stream","LAB_OK_"+phase+"\n");
        } catch(Throwable t){
            out.putString("stream",android.util.Log.getStackTraceString(t)+"\n");
        }
        finish(result,out);
    }
}
