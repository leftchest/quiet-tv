package home.quiet.tv;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;

/** Optional third-party screensaver launched as a normal exported activity, not a DreamService. */
final class ExternalScreensaver {
    static final String PACKAGE="com.neilturner.aerialviews";
    static final String ACTIVITY=PACKAGE+".ui.screensaver.TestActivity";
    private static final ComponentName COMPONENT=new ComponentName(PACKAGE,ACTIVITY);

    private ExternalScreensaver(){}

    static boolean available(Context context){
        try{
            PackageManager manager=context.getPackageManager();
            ActivityInfo activity=manager.getActivityInfo(COMPONENT,0);
            int app=manager.getApplicationEnabledSetting(PACKAGE);
            int component=manager.getComponentEnabledSetting(COMPONENT);
            return activity.exported
                &&(app==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT?activity.applicationInfo.enabled:app==PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                &&(component==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT?activity.enabled:component==PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){
            return false;
        }
    }

    static boolean launch(Activity activity){
        try{
            activity.startActivity(new Intent().setComponent(COMPONENT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            DiagnosticLog.info("screensaver.external.launch","package="+PACKAGE);
            return true;
        }catch(ActivityNotFoundException|SecurityException unavailable){
            DiagnosticLog.error("screensaver.external.launch_failed",unavailable);
            return false;
        }
    }

    /** Returns an idle time that starts before Xiaomi's system screensaver, or -1 if none is safe. */
    static int safeIdleSeconds(Context context,int requested){
        if(requested<=0)return requested;
        int timeout=systemTimeoutMs(context);
        if(timeout<=0||requested*1000L<timeout)return requested;
        for(int i=ScreensaverSettings.IDLE_SECONDS.length-1;i>0;i--){
            int seconds=ScreensaverSettings.IDLE_SECONDS[i];
            if(seconds*1000L<timeout)return seconds;
        }
        return -1;
    }

    private static int systemTimeoutMs(Context context){
        try{return Settings.System.getInt(context.getContentResolver(),"screen_saver_timeout",0);}
        catch(RuntimeException unavailable){return 0;}
    }
}
