package home.quiet.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.widget.*;
import android.view.View;
import home.quiet.components.ComponentRepository;
import home.quiet.components.MediaPacks;
import java.io.*;
import org.json.JSONObject;
import static home.quiet.components.ComponentManifest.WEATHER_STATIC;

final class DesktopMedia {
    static final String[] IDS={"holiday","saver-holiday","rest","previews","ambience"};
    static String title(ManagementUi ui,String id){
        if("weather".equals(id))return ui.tr("动态天气壁纸组件","Dynamic weather wallpaper component");
        if(WEATHER_STATIC.equals(id))return ui.tr("静态天气壁纸组件","Static weather wallpaper component");
        if("holiday".equals(id))return ui.tr("首屏节日祝福素材","Home holiday artwork");
        if("saver-holiday".equals(id))return ui.tr("屏保节日祝福素材","Screensaver holiday artwork");
        if("rest".equals(id))return ui.tr("儿童休息背景","Rest backgrounds");
        if("previews".equals(id))return ui.tr("屏保预览图","Screensaver previews");
        return ui.tr("天气音效","Weather sounds");
    }
    static String[] weatherIds(ManagementUi ui){
        java.util.ArrayList<String> ids=new java.util.ArrayList<>();
        if(WallpaperGpuSupport.available(ui))ids.add("weather");
        if(ComponentRepository.get(ui).reason(WEATHER_STATIC).isEmpty())ids.add(WEATHER_STATIC);
        return ids.toArray(new String[0]);
    }
    static boolean isWeather(String id){return ComponentRepository.isWeather(id);}
    static String weatherStatus(ManagementUi ui,JSONObject state){
        if(!state.optBoolean("supported"))return state.optString("reason");
        switch(state.optString("state")){
            case "checking":return ui.tr("正在读取组件信息","Checking component");
            case "downloading":{
                long total=state.optLong("totalBytes"),done=state.optLong("downloadedBytes");
                return ui.tr("正在下载","Downloading")+(total>0?"  "+Math.min(99,100*done/total)+"%":"");
            }
            case "verifying":return ui.tr("正在校验","Verifying");
            case "removing":return ui.tr("正在卸载","Removing");
            case "remove_failed":return state.optString("message").isEmpty()?ui.tr("卸载未完成","Removal incomplete"):state.optString("message");
            case "failed":return state.optString("message").isEmpty()?ui.tr("下载未完成","Download incomplete"):state.optString("message");
            case "cancelled":return ui.tr("已取消","Cancelled");
            case "ready":return state.optBoolean("updateAvailable")?ui.tr("有可用更新","Update available"):ui.tr("已安装","Installed");
            default:return ui.tr("未下载","Not downloaded");
        }
    }

    static Bitmap communityCode()throws IOException{
        try{return QrCodeView.encode("https://qm.qq.com/q/LlOU3qliEO");}
        catch(com.google.zxing.WriterException e){throw new IOException(e);}
    }

    static InputStream image(Context context,String path)throws IOException{
        if(path.equals("phone-settings/assets/qq-group.png")){
            Bitmap qr=communityCode();
            try{
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                if(!qr.compress(Bitmap.CompressFormat.PNG,100,bytes))throw new IOException();
                return new ByteArrayInputStream(bytes.toByteArray());
            }finally{qr.recycle();}
        }
        if(path.startsWith("phone-settings/assets/holiday-")||path.startsWith("child-rest/")){
            String id=path.startsWith("child-rest/")?"rest":"holiday";
            return MediaPacks.get(context).image(id,path.substring(path.lastIndexOf('/')+1));
        }
        return context.getAssets().open(path);
    }

    static void use(Context context,String id){MediaPacks.get(context).use(id);}
    static String size(long bytes){
        return bytes<1000000?Math.round(bytes/1000f)+" KB":String.format(java.util.Locale.US,"%.2f MB",bytes/1000000d);
    }
    static class Thumbnail extends ImageView {
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final ManagementUi ui;
        private boolean failed;
        Thumbnail(ManagementUi ui){
            super(ui);this.ui=ui;
            paint.setColor(UiPalette.SECONDARY);
            paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            paint.setTextSize(ui.px(11));
        }
        void failed(boolean value){failed=value;invalidate();}
        @Override protected void onDraw(android.graphics.Canvas canvas){
            super.onDraw(canvas);
            if(getDrawable()==null)canvas.drawText(failed?ui.tr("暂不可用","Unavailable"):ui.tr("加载中…","Loading…"),
                getWidth()/2f,(getHeight()-paint.ascent()-paint.descent())/2,paint);
        }
    }
    static Button notice(ManagementUi ui,String id){
        MediaPacks packs=MediaPacks.get(ui);
        Button row=ui.button("",()->show(ui,id,true));
        row.setSingleLine(true);
        row.setVisibility(View.GONE);
        if(!packs.supported(id))return row;
        Runnable refresh=()->{
            row.setVisibility(packs.ready(id)?View.GONE:View.VISIBLE);
            if(packs.ready(id))return;
            String state=packs.state(id);
            String text="failed".equals(state)?ui.tr("未完成，重试或手机导入","Retry or import by phone"):
                "missing".equals(state)?ui.tr("下载","Download"):packs.label(id);
            row.setText(title(ui,id)+"  "+text);
        };
        row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View view){packs.observe(refresh);}
            public void onViewDetachedFromWindow(View view){packs.remove(refresh);}
        });
        return row;
    }
    static void show(ManagementUi ui,String id,boolean inline){
        show(ui,id,inline,null);
    }
    static void show(ManagementUi ui,String id,boolean inline,Runnable readyAction){
        boolean weather=isWeather(id);
        MediaPacks media=weather?null:MediaPacks.get(ui);
        ComponentRepository repository=weather?ComponentRepository.get(ui):null;
        if(inline&&(weather?repository.state(id).optBoolean("ready"):media.ready(id)))return;
        ManagementUi.Sheet sheet=ui.new Sheet(title(ui,id));
        TextView status=ui.label("",16);
        sheet.body.addView(status);
        TextView hint=ui.muted(ui.tr("下载后可离线使用。","Available offline after download."),13);
        sheet.body.addView(hint);
        boolean[] confirm={false};
        boolean[] readyDone={false};
        boolean[] installedBefore={weather?repository.state(id).optBoolean("ready"):media.ready(id)};
        Button close=sheet.confirmationLayout(()->{
            if(!weather)try{media.action(id,"later");}catch(IOException e){ui.message(e.getMessage());}
            sheet.dialog.dismiss();
        });
        Button phone=sheet.action(ui.tr("手机导入","Phone import"),()->hint.setText(ui.tr(
            "手机扫码设置 → 更新与帮助 → 在线素材 → "+title(ui,id)+" → 从手机导入，选择对应的 ZIP 文件。",
            "On your phone, open Updates and Help → Online media → "+title(ui,id)+" and import the matching ZIP.")));
        if(weather)phone.setVisibility(View.GONE);
        Button action=sheet.action(ui.tr("下载","Download"),()->{});
        action.setOnClickListener(view->{
            try{
                if(weather){
                    JSONObject state=repository.state(id);
                    boolean installed=state.optBoolean("ready"),update=installed&&state.optBoolean("updateAvailable");
                    if(installed&&!update&&!confirm[0]){
                        confirm[0]=true;
                        status.setText(ui.tr("移除后需重新下载。当前使用该组件时，壁纸会自动切换。",
                            "Download again to restore. The wallpaper switches automatically if this component is in use."));
                        action.setText(ui.tr("确认移除","Confirm removal"));
                        return;
                    }
                    confirm[0]=false;
                    if(WeatherComponentActions.busy(state))WeatherComponentActions.cancel(ui,id);
                    else if(installed&&!update)WeatherComponentActions.uninstall(ui,id);
                    else repository.start(id);
                    return;
                }
                boolean installed=media.ready(id);
                if(inline&&installed){sheet.dialog.dismiss();return;}
                if(installed&&!confirm[0]){
                    confirm[0]=true;
                    status.setText(ui.tr("移除后需重新下载，设置会保留。","Settings are kept. Download again to restore."));
                    action.setText(ui.tr("确认移除","Confirm removal"));
                    return;
                }
                String state=media.state(id);
                boolean cancel="downloading".equals(state)||"queued".equals(state);
                media.action(id,installed?"remove":cancel?"cancel":"start");
                confirm[0]=false;
            }catch(IOException e){ui.message(e.getMessage());}
        });
        Runnable listener=()->{
            if(weather){
                JSONObject state=repository.state(id);
                boolean installed=state.optBoolean("ready"),update=installed&&state.optBoolean("updateAvailable");
                if(readyAction!=null&&!readyDone[0]&&installed){
                    readyDone[0]=true;
                    sheet.dialog.dismiss();
                    readyAction.run();
                    return;
                }
                boolean busy=WeatherComponentActions.busy(state),failed="failed".equals(state.optString("state"));
                if(confirm[0]&&installed&&!update)return;
                confirm[0]=false;
                long total=state.optLong("totalBytes");
                status.setText(weatherStatus(ui,state)+(total>0?"  "+size(total):""));
                phone.setVisibility(View.GONE);
                action.setEnabled(state.optBoolean("supported")&&!state.optString("state").equals("removing")
                    &&!state.optString("state").equals("remove_failed"));
                action.setText(update?ui.tr("更新","Update"):installed?ui.tr("移除素材","Remove"):busy?ui.tr("取消下载","Cancel download"):
                    failed||"cancelled".equals(state.optString("state"))?ui.tr("重新下载","Retry"):ui.tr("下载","Download"));
                if(installed&&!installedBefore[0])close.requestFocus();
                installedBefore[0]=installed;
                return;
            }
            if(inline&&media.ready(id)){sheet.dialog.dismiss();return;}
            String state=media.state(id);
            boolean failed="failed".equals(state),cancel="downloading".equals(state)||"queued".equals(state);
            if(confirm[0]&&"ready".equals(state))return;
            confirm[0]=false;
            status.setText(media.label(id)+"  "+size(media.size(id)));
            phone.setVisibility(failed||"missing".equals(state)?View.VISIBLE:View.GONE);
            action.setEnabled(!state.equals("checking")&&!state.equals("importing")&&!state.equals("updating"));
            action.setText(media.ready(id)?ui.tr("移除素材","Remove"):cancel?ui.tr("取消下载","Cancel download"):
                failed?ui.tr("重新下载","Retry"):ui.tr("下载","Download"));
            boolean installed=media.ready(id);
            if(installed&&!installedBefore[0])close.requestFocus();
            installedBefore[0]=installed;
        };
        ComponentRepository.Listener weatherListener=listener::run;
        sheet.dialog.setOnDismissListener(d->{
            if(weather)repository.remove(weatherListener);else media.remove(listener);
        });
        sheet.show(action);
        if(weather)repository.observe(weatherListener);else media.observe(listener);
        if(!action.isEnabled())close.requestFocus();
    }
}
