package zen.probe;
import android.app.Activity;
import android.net.*;
import android.os.*;
import android.util.Log;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

// Fixed public names, no content or answers recorded. No production permissions.
public class Probe extends Activity {
 public void onCreate(Bundle b){
  super.onCreate(b);
  ConnectivityManager cm=getSystemService(ConnectivityManager.class);
  Network n=cm.getActiveNetwork();
  NetworkCapabilities c=cm.getNetworkCapabilities(n);
  LinkProperties lp=cm.getLinkProperties(n);
  Log.i("LabDNS","vpn="+(c!=null&&c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))+" synthetic="+(lp!=null&&lp.getDnsServers().toString().contains("10.111.42.2")));
  String[] names={"example.org","example.net","example.com","example.org","example.net","example.com","example.org","example.net","example.com","example.org","ads.cap-alpha.example","sub.ads.cap-alpha.example"};
  int count=getIntent().getIntExtra("count",48);
  for(int i=0;i<count && i<96;i++){
   final int id=i;
   new Handler(getMainLooper()).postDelayed(()->{
    long t=SystemClock.elapsedRealtimeNanos();
    try {
     DnsResolver.getInstance().rawQuery(null,names[id%names.length],1,(id/12)%2==0?1:28,DnsResolver.FLAG_NO_CACHE_LOOKUP|DnsResolver.FLAG_NO_CACHE_STORE,Runnable::run,null,new DnsResolver.Callback<byte[]>(){
      void report(int r){Log.i("LabDNS",id+" "+r+" "+((SystemClock.elapsedRealtimeNanos()-t)/1000));}
      public void onAnswer(byte[] a,int r){report(r);}
      public void onError(DnsResolver.DnsException e){report(-1);}
     });
    } catch(Exception e){Log.i("LabDNS",id+" -2 0");}
   },i*90L);
  }
 }
}
