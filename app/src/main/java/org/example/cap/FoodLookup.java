package org.example.cap;

import android.net.Uri;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Public product data only. No diary, profile or account data leaves the device. */
final class FoodLookup {
    private static final String HOST="https://world.openfoodfacts.org";
    private static final String FIELDS="code,product_name,product_name_fr,brands,nutriments,product_quantity_unit,quantity";
    private long nextName, nextCode;
    synchronized JSONObject lookup(boolean barcode,String query) {
        JSONObject response=new JSONObject();
        HttpsURLConnection connection=null;
        try {
            if(query==null||query.length()>100||query.trim().length()<2||
                (barcode&&!query.matches("(?:[0-9]{8}|[0-9]{12,14})")))return response.put("error",Lang.s(R.string.msg_invalid_entry));
            long now=SystemClock.elapsedRealtime();
            if(now<(barcode?nextCode:nextName))return response.put("error",Lang.s(R.string.msg_wait_a_moment_before_searching_again));
            if(barcode)nextCode=now+4000;else nextName=now+6000;
            Uri.Builder url=Uri.parse(HOST+(barcode?"/api/v3/product/"+query:"/cgi/search.pl")).buildUpon();
            url.appendQueryParameter("fields",FIELDS);
            if(!barcode)url.appendQueryParameter("search_terms",query).appendQueryParameter("json","1")
                .appendQueryParameter("action","process").appendQueryParameter("search_simple","1").appendQueryParameter("page_size","12");
            connection=(HttpsURLConnection)new URL(url.build().toString()).openConnection();
            connection.setRequestProperty("User-Agent","Cap2027/3.3.1 (lab)");
            connection.setRequestProperty("Accept","application/json");
            connection.setConnectTimeout(7000);connection.setReadTimeout(9000);
            int status=connection.getResponseCode();
            if(status==404)return response.put("items",new JSONArray());
            if(status==429){
                long retry=SystemClock.elapsedRealtime()+60000;
                if(barcode)nextCode=retry;else nextName=retry;
                return response.put("error",Lang.s(R.string.msg_open_food_facts_is_busy_try_again_in_a_minut));
            }
            if(status!=200)throw new IOException("HTTP "+status);
            StringBuilder json=new StringBuilder();
            try(Reader reader=new InputStreamReader(connection.getInputStream(),StandardCharsets.UTF_8)){
                char[] chunk=new char[4096];int n;
                while((n=reader.read(chunk))!=-1){
                    if(json.length()+n>1024*1024)throw new IOException("Oversize response");
                    json.append(chunk,0,n);
                }
            }
            JSONObject root=new JSONObject(json.toString());
            JSONArray items=barcode?new JSONArray():root.getJSONArray("products");
            if(barcode&&root.optJSONObject("product")!=null)items.put(root.getJSONObject("product"));
            return response.put("items",items);
        }catch(Exception e){
            try{response.put("error",Lang.s(R.string.msg_catalog_unavailable_try_again_or_enter_the_l));}catch(JSONException ignored){}
            return response;
        }finally{if(connection!=null)connection.disconnect();}
    }
}
