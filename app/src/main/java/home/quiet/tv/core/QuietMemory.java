package home.quiet.tv.core;

import java.util.concurrent.CopyOnWriteArrayList;

/** Process-wide memory pressure dispatcher; a failing listener must not block the others. */
public final class QuietMemory {
    public static final int LOW_MEMORY=-1;
    public interface Trimmable {void onTrimMemory(int level);}
    private static final CopyOnWriteArrayList<Trimmable> LISTENERS=new CopyOnWriteArrayList<>();
    private QuietMemory(){}
    public static void register(Trimmable listener){if(listener!=null)LISTENERS.addIfAbsent(listener);}
    public static void dispatchLowMemory(){dispatchTrim(LOW_MEMORY);}
    public static void dispatchTrim(int level){
        for(Trimmable listener:LISTENERS)try{listener.onTrimMemory(level);}catch(RuntimeException ignored){}
    }
}
