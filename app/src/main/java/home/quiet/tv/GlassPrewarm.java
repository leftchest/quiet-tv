package home.quiet.tv;

import android.content.Context;
import android.graphics.Bitmap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Prepares a sheet's glass while the menu window is still being created. */
final class GlassPrewarm {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(task->{
        Thread thread=new Thread(task,"sheet-glass-prewarm");
        thread.setDaemon(true);
        return thread;
    });

    private GlassPrewarm(){}

    static void menu(Context context,long id,Bitmap source,int diffuseWidth){
        if(source==null||source.isRecycled())return;
        HomePreviewCache cache=HomePreviewCache.get(context);
        if(!cache.menuGlassScheduled(id))return;
        WORKER.execute(()->{
            try{
                QuickControlGlass.Prepared prepared=QuickControlGlass.prepare(source,true,diffuseWidth,false,false,true);
                if(prepared!=null&&prepared.soft!=null)cache.keepMenuGlass(id,prepared);
                else cache.menuGlassUnavailable(id);
            }catch(RuntimeException|OutOfMemoryError error){
                cache.menuGlassUnavailable(id);
            }
        });
    }

    static void blur(Context context,long id,Bitmap source,float sigma){
        if(source==null||source.isRecycled())return;
        HomePreviewCache cache=HomePreviewCache.get(context);
        if(!cache.menuBlurScheduled(id))return;
        WORKER.execute(()->{
            Bitmap copy=source.copy(Bitmap.Config.ARGB_8888,false);
            if(copy==null){cache.menuBlurUnavailable(id);return;}
            try{
                SettingsSheetBackdrop.gaussian(copy,sigma);
                cache.keepMenuBlur(id,copy);
            }catch(RuntimeException|OutOfMemoryError error){
                copy.recycle();
                cache.menuBlurUnavailable(id);
            }
        });
    }

    static void page(Context context,Bitmap source,int diffuseWidth){
        if(source==null||source.isRecycled())return;
        WORKER.execute(()->{
            QuickControlGlass.Prepared prepared=QuickControlGlass.prepare(source,true,diffuseWidth,false,false);
            if(prepared!=null&&prepared.soft!=null)HomePreviewCache.get(context).keepSheetPageGlass(source,prepared);
        });
    }
}
