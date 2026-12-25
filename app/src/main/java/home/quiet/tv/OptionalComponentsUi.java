package home.quiet.tv;

import android.view.*;
import android.widget.*;
import home.quiet.components.ComponentRepository;
import static home.quiet.components.ComponentManifest.WEATHER_STATIC;
import org.json.JSONObject;

/** Uses the existing native settings rows and sheets; actions are always explicit. */
final class OptionalComponentsUi {
    private static final String OFFER="下载静态天气壁纸？",OFFER_EN="Download static weather wallpapers?";
    private static final String DESCRIPTION="动态天气壁纸暂不可用。下载后，壁纸会随当地天气和昼夜自动切换。";
    private static final String DESCRIPTION_EN="Dynamic weather is unavailable. Wallpapers will follow local weather and the time of day.";

    // A runtime renderer failure can happen on HOME, outside the settings activity.
    static void offerAfterFailure(android.app.Activity activity,boolean chinese){
        if(activity.isFinishing()||UiCompat.destroyed(activity)||WeatherComponentActions.pending())return;
        ComponentRepository repository=ComponentRepository.get(activity);
        KeyFeedback.Alert dialog=new KeyFeedback.Alert(activity);
        dialog.setTitle(chinese?OFFER:OFFER_EN);
        dialog.setMessage(chinese?DESCRIPTION:DESCRIPTION_EN);
        dialog.setButton(android.app.AlertDialog.BUTTON_NEGATIVE,chinese?"暂不下载":"Not now",(d,i)->d.dismiss());
        dialog.setButton(android.app.AlertDialog.BUTTON_POSITIVE,chinese?"下载并使用":"Download and use",(d,i)->{});
        dialog.show();
        Button action=dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
        action.setOnClickListener(v->{
            try{
                if(WeatherComponentActions.pending()){
                    WeatherComponentActions.cancel(activity,WEATHER_STATIC);
                    dialog.dismiss();
                }else WeatherComponentActions.downloadAndUse(activity);
            }catch(java.io.IOException error){dialog.setMessage(error.getMessage());}
        });
        ComponentRepository.Listener listener=()->{
            JSONObject state=repository.state(WEATHER_STATIC);
            if(state.optBoolean("ready")){dialog.dismiss();return;}
            boolean running=WeatherComponentActions.pending()&&WeatherComponentActions.busy(state);
            long total=state.optLong("totalBytes");
            String percent=total>0?"  "+100*state.optLong("downloadedBytes")/total+"%":"";
            dialog.setTitle(running?(chinese?"正在下载静态天气壁纸":"Downloading static weather wallpapers"):(chinese?OFFER:OFFER_EN));
            dialog.setMessage(running?(chinese?"下载完成后自动使用":"Applies when downloaded")+percent:
                "failed".equals(state.optString("state"))?state.optString("message"):(chinese?DESCRIPTION:DESCRIPTION_EN));
            action.setText(running?(chinese?"取消下载":"Cancel download"):(chinese?"下载并使用":"Download and use"));
            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).setVisibility(running?View.GONE:View.VISIBLE);
        };
        dialog.setOnDismissListener(d->repository.remove(listener));
        repository.observe(listener);
    }
    static String title(ManagementUi ui,String id){
        return ComponentRepository.isWeather(id)?DesktopMedia.title(ui,id):"Tailscale 组网";
    }
    static String label(JSONObject s){
        if(s.optString("state").equals("removing"))return "正在卸载";if(s.optString("state").equals("remove_failed"))return "卸载未完成";
        if(!s.optBoolean("supported"))return s.optString("reason");
        if(s.optBoolean("updatePending"))return "重启应用后生效";
        switch(s.optString("state")){case "checking":return "读取组件信息";case "downloading":return "正在下载";case "verifying":return "正在校验";case "ready":return s.optBoolean("updateAvailable")?"有可用更新":"已下载";case "failed":return "下载未完成";case "cancelled":return "已取消";default:return s.optString("message").isEmpty()?"未下载":"下载未完成";}
    }
    private static String detail(ManagementUi ui,JSONObject s){
        if(s.optString("state").equals("removing")||s.optString("state").equals("remove_failed"))return s.optString("message");
        if(!s.optBoolean("supported")||s.optBoolean("updatePending"))return "";
        String status=s.optString("state"),message=s.optString("message"),error=message.toLowerCase(java.util.Locale.ROOT);
        if(java.util.Arrays.asList("checking","downloading","verifying").contains(status))return message.contains("切换")||message.contains("重试")||message.contains("继续")?message:"";
        if(error.contains("timeout")||error.contains("timed out")||error.contains("failed to connect"))return ui.tr("网络连接超时，请稍后重试","The connection timed out. Please try again.");
        if(error.contains("unable to resolve")||error.contains("unknownhost"))return ui.tr("无法连接下载服务，请检查网络","Cannot reach the download service. Check your connection.");
        if(error.contains("ssl")||error.contains("certificate")||error.contains("trust anchor"))return ui.tr("无法建立安全连接，请检查电视时间和网络","Cannot establish a secure connection. Check the TV clock and network.");
        if(!message.isEmpty()&&!status.equals("cancelled"))return message.matches("(?s).*[\\u4e00-\\u9fff].*")?message:ui.tr("下载失败，请检查网络后重试","Download failed. Check your connection and try again.");
        return ui.tr("组件就绪后继续登录与绑定","Sign in and bind after downloading.");
    }
    static ManagementUi.Sheet show(AppManagementActivity ui,String id){
        android.view.View origin=ui.getCurrentFocus();ComponentRepository repository=ComponentRepository.get(ui);
        String title=title(ui,id);
        ManagementUi.Sheet sheet=ui.new Sheet(title);Button close=sheet.settingsLayout(ui.tr("关闭","Close"),sheet.dialog::dismiss);sheet.settingsActions(true);
        sheet.body.setPadding(0,ui.px(14.4f),0,0);
        TextView statusText=ui.label("",16),message=ui.muted("",13);statusText.setTag("component-state");message.setTag("component-message");message.setLineSpacing(ui.px(4),1);
        sheet.body.addView(statusText,new LinearLayout.LayoutParams(-2,-2));
        ui.gap(sheet.body,8);sheet.body.addView(message);
        ProgressBar progress=new ProgressBar(ui,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setTag("component-progress");LinearLayout.LayoutParams progressSize=new LinearLayout.LayoutParams(-1,ui.px(5));progressSize.topMargin=ui.px(14);sheet.body.addView(progress,progressSize);
        Button use=sheet.action(ui.tr("继续组网设置","Continue remote setup"),()->{
            sheet.dialog.dismiss();
            if(android.os.Build.VERSION.SDK_INT>=26)TvRemoteController.show(ui);
        });
        Button action=sheet.action("",()->{try{JSONObject s=repository.state(id);String status=s.optString("state");if(java.util.Arrays.asList("checking","downloading","verifying").contains(status))repository.cancel(id);else repository.start(id);}catch(java.io.IOException e){ui.message(e.getMessage());}});
        sheet.prompt(true);
        for(Button button:new Button[]{use,action}){
            button.setId(androidx.core.view.ViewCompat.generateViewId());
            button.setNextFocusUpId(close.getId());button.setNextFocusDownId(button.getId());
        }
        boolean[] readyBefore={repository.state(id).optBoolean("ready")};
        use.setTag("component-return");action.setTag("component-action");action.setBackgroundDrawable(new SettingsFocusDrawable(ui.unit,999,UiPalette.SELECTED,false,UiPalette.EDGE));
        use.setNextFocusLeftId(use.getId());
        ComponentRepository.Listener listener=()->{
            JSONObject s=repository.state(id);boolean busy=java.util.Arrays.asList("checking","downloading","verifying").contains(s.optString("state"));long total=s.optLong("totalBytes"),done=s.optLong("downloadedBytes");
            statusText.setText(label(s)+(s.optBoolean("ready")&&!s.optString("version").isEmpty()?"  "+s.optString("version"):"")+(busy&&total>0?"  "+android.text.format.Formatter.formatShortFileSize(ui,done)+" / "+android.text.format.Formatter.formatShortFileSize(ui,total):""));
            OperationFeedback.status(statusText,busy||s.optString("state").equals("removing")?OperationFeedback.Kind.PROGRESS:s.optBoolean("ready")?OperationFeedback.Kind.SUCCESS:s.optString("state").equals("failed")||s.optString("state").equals("remove_failed")?OperationFeedback.Kind.ERROR:OperationFeedback.Kind.INFO);message.setText(detail(ui,s));message.setVisibility(message.length()==0?View.GONE:View.VISIBLE);
            boolean removing=s.optString("state").equals("removing");progress.setVisibility(busy||removing?android.view.View.VISIBLE:android.view.View.GONE);progress.setIndeterminate(removing||total==0);if(total>0)progress.setProgress((int)(100*done/total));
            boolean retry=s.optString("state").equals("failed")||s.optString("state").equals("cancelled")||s.optString("state").equals("missing")&&!s.optString("message").isEmpty();
            action.setEnabled(s.optBoolean("supported")&&!removing&&!s.optString("state").equals("remove_failed"));action.setText(busy?ui.tr("取消下载","Cancel download"):s.optBoolean("updateAvailable")?ui.tr("更新组网组件","Update component"):s.optBoolean("ready")?ui.tr("检查更新","Check for updates"):retry?ui.tr("重试下载","Retry download"):ui.tr("下载组网组件","Download component"));
            use.setEnabled(s.optBoolean("ready")&&!s.optBoolean("updatePending"));
            use.setNextFocusRightId(action.isEnabled()?action.getId():close.getId());
            action.setNextFocusLeftId(use.isEnabled()?use.getId():action.getId());
            close.setNextFocusDownId(action.isEnabled()?action.getId():use.isEnabled()?use.getId():close.getId());
            boolean ready=s.optBoolean("ready");
            if(ready&&!readyBefore[0])close.requestFocus();
            readyBefore[0]=ready;
        };
        sheet.dialog.setOnDismissListener(d->{
            repository.remove(listener);
            if(!ui.isFinishing()&&!UiCompat.destroyed(ui)){
                View returned=origin!=null&&origin.isShown()?origin:null;
                if(returned!=null&&returned.isShown())returned.requestFocusFromTouch();
            }
        });
        repository.add(listener);
        sheet.show(action.isEnabled()?action:use.isEnabled()?use:close);
        return sheet;
    }
}
