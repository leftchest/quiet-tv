package home.quiet.tv;

import android.content.Context;
import android.content.pm.PackageManager;
import java.util.Collections;

final class DesktopKeyActions {
    static final String NONE="none";
    static final String SCREENSAVER="screensaver";
    static final String QUICK_PREFIX="quick:";
    static final String APP_PREFIX="app:";
    static final String HDMI_PREFIX="hdmi:";

    private DesktopKeyActions(){}

    static String quick(String id){return QUICK_PREFIX+id;}
    static String app(String pkg){return APP_PREFIX+pkg;}
    static String hdmi(HdmiTarget target){return HDMI_PREFIX+target.encode();}

    static boolean valid(String action){
        if(NONE.equals(action)||SCREENSAVER.equals(action))return true;
        if(action==null)return false;
        if(action.startsWith(QUICK_PREFIX))return validQuickId(action.substring(QUICK_PREFIX.length()));
        if(action.startsWith(APP_PREFIX))return AppCoverStore.packageName(action.substring(APP_PREFIX.length()));
        return action.startsWith(HDMI_PREFIX)&&HdmiTarget.decode(action.substring(HDMI_PREFIX.length()))!=null;
    }

    static boolean validQuickId(String id){
        return id!=null&&!id.isEmpty()&&!ShortcutFolder.PICKER.equals(id)&&!QuickControlStore.range(id)
            &&(QuickControlStore.PANEL_ITEMS.contains(id)||ShortcutFolder.bound(id));
    }

    static boolean available(Context context,String action){
        if(NONE.equals(action))return true;
        if(SCREENSAVER.equals(action))return true;
        if(!valid(action))return false;
        if(action.startsWith(QUICK_PREFIX)){
            String id=action.substring(QUICK_PREFIX.length());
            if(QuickControlStore.PANEL_ITEMS.contains(id))return true;
            return ShortcutFolder.bound(id)&&ShortcutFolder.available(context,id);
        }
        if(action.startsWith(APP_PREFIX)){
            String pkg=action.substring(APP_PREFIX.length());
            BootAppStore boot=new BootAppStore(context);
            for(HomeAppCatalog.Entry entry:new HomeAppCatalog(context).load(Collections.emptyList()))
                if(entry.id.equals(pkg))return eligible(entry,boot);
            return false;
        }
        if(action.startsWith(HDMI_PREFIX)){
            HdmiTarget target=HdmiTarget.decode(action.substring(HDMI_PREFIX.length()));
            return target!=null&&target.availableNow(context);
        }
        return false;
    }

    static boolean eligible(HomeActivity.App app,BootAppStore boot){
        return app!=null&&app.info!=null&&app.component!=null&&!app.system&&boot.selectable(app.pkg)&&boot.launchIntent(app.info)!=null;
    }

    static boolean eligible(HomeAppCatalog.Entry entry,BootAppStore boot){
        if(entry==null||entry.info==null||entry.info.activityInfo==null||entry.info.activityInfo.applicationInfo==null)return false;
        return (entry.info.activityInfo.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)==0
            &&boot.selectable(entry.id)&&boot.launchIntent(entry.info)!=null;
    }

    static String title(Context context,String action,boolean chinese){
        if(SCREENSAVER.equals(action))return chinese?"进入屏保":"Screensaver";
        if(action!=null&&action.startsWith(QUICK_PREFIX)){
            String id=action.substring(QUICK_PREFIX.length());
            if(ShortcutFolder.bound(id))return ShortcutFolder.title(context,id,chinese);
            String title=QuickControlStore.title(context,id,chinese);
            return title.isEmpty()?id:title;
        }
        if(action!=null&&action.startsWith(APP_PREFIX)){
            String pkg=action.substring(APP_PREFIX.length());
            String alias=new AppNameStore(context).alias(pkg);
            if(!alias.isEmpty())return alias;
            try{
                PackageManager pm=context.getPackageManager();
                return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();
            }catch(PackageManager.NameNotFoundException unavailable){return pkg;}
        }
        if(action!=null&&action.startsWith(HDMI_PREFIX)){
            HdmiTarget target=HdmiTarget.decode(action.substring(HDMI_PREFIX.length()));
            if(target!=null)return target.label;
        }
        return chinese?"不执行":"Off";
    }
}
