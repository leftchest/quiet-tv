package home.quiet.tv;

import android.content.*;
import android.content.pm.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Xiaomi's system screensaver is package-managed and needs ADB because it is normally disabled. */
final class XiaomiScreensaver {
    static final String PACKAGE="com.xiaomi.mitv.hyper.screensaver";
    static final String SHOW="com.duokan.intent.action.show.screensaver";
    static final String EXIT="com.duokan.intent.action.exit.screensaver";
    private static final AtomicBoolean PENDING=new AtomicBoolean();
    private static final AtomicBoolean AGAIN=new AtomicBoolean();

    private XiaomiScreensaver(){}

    /** Converges the component to the saved mode; repeated calls are cheap and non-blocking. */
    static void sync(Context context){
        final Context app=context.getApplicationContext();
        ScreensaverSettings settings=ScreensaverStore.get(app).current();
        if(settings==null)return;
        boolean desired=ScreensaverSettings.XIAOMI.equals(settings.mode);
        if(enabled(app)==desired)return;
        ManagementAdb management=ManagementAdb.get(app);
        if(management.state()!=AdbConnectionKeeper.State.CONNECTED)return;
        // A running sync must not swallow this request: remember it and converge again afterwards.
        if(!PENDING.compareAndSet(false,true)){AGAIN.set(true);return;}
        management.worker.execute(()->{
            try{
                for(int i=0;i<2;i++){
                    ScreensaverSettings latest=ScreensaverStore.get(app).current();
                    boolean want=latest!=null&&ScreensaverSettings.XIAOMI.equals(latest.mode);
                    if(enabled(app)==want)break;
                    setEnabled(management.adb,want);
                }
            }catch(Exception error){DiagnosticLog.error("screensaver.xiaomi.sync_failed",error);}
            finally{
                PENDING.set(false);
                if(AGAIN.compareAndSet(true,false))sync(app);
            }
        });
    }

    /** Refuse a mode change that would leave the component enabled without ADB to disable it. */
    static void requireDisableReady(Context context) throws IOException {
        if(enabled(context)&&ManagementAdb.get(context).state()!=AdbConnectionKeeper.State.CONNECTED)
            throw new IOException("请先连接 ADB 以禁用小米屏保");
    }

    static boolean installed(Context context){
        try{context.getPackageManager().getPackageInfo(PACKAGE,0);return true;}
        catch(PackageManager.NameNotFoundException missing){return false;}
    }

    static boolean enabled(Context context){
        try{
            PackageManager manager=context.getPackageManager();
            int state=manager.getApplicationEnabledSetting(PACKAGE);
            return state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                ||(state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&manager.getApplicationInfo(PACKAGE,0).enabled);
        }
        catch(PackageManager.NameNotFoundException missing){return false;}
    }

    private static void setEnabled(AdbController adb,boolean enabled) throws Exception {
        String command=enabled?adb.capabilities.enableCommand:adb.capabilities.disableCommand;
        if(command.isEmpty())throw new IOException("系统不支持启用或禁用小米屏保");
        adb.validateUser();
        adb.shell(adb.formatPackageCommand(command,adb.user,PACKAGE));
        int expected=enabled?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER;
        AppPackageState state=AppPackageState.parse(adb.shell("dumpsys package "+PACKAGE),adb.user);
        if(!state.installed||state.enabled!=expected)throw new IOException("小米屏保组件状态未确认");
    }

    static boolean launch(Context context){
        // A disabled package silently ignores the broadcast; report it instead of fading to a stuck black screen.
        if(!enabled(context)){
            DiagnosticLog.info("screensaver.xiaomi.launch_disabled","package="+PACKAGE);
            return false;
        }
        try{
            context.sendBroadcast(new Intent(SHOW).setPackage(PACKAGE));
            DiagnosticLog.info("screensaver.xiaomi.launch","package="+PACKAGE);
            return true;
        }catch(RuntimeException unavailable){
            DiagnosticLog.error("screensaver.xiaomi.launch_failed",unavailable);
            return false;
        }
    }

    static void exit(Context context){
        try{context.sendBroadcast(new Intent(EXIT).setPackage(PACKAGE));}
        catch(RuntimeException unavailable){DiagnosticLog.error("screensaver.xiaomi.exit_failed",unavailable);}
    }
}
