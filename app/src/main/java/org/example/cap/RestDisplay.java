package org.example.cap;

import java.util.Locale;

final class RestDisplay {
    static final int MAX=10000;
    static float elapsed(long left,long total) {
        if(total<=0)return 0;
        return Math.max(0,Math.min(1,(total-left)/(float)total));
    }
    static String clock(long left) {
        long s=(Math.max(0,left)+999)/1000;
        return String.format(Locale.ROOT,"%02d:%02d",s/60,s%60);
    }
    static long nextTick(long left) {
        return left<=0?0:1+(left-1)%1000;
    }
}
