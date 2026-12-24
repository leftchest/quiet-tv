package home.quiet.tv;

import android.os.Bundle;
import java.util.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

/** Lifecycle adapter for the General settings panel. */
final class WeatherSettingsPanel extends ManagementPanel {
    private WeatherSettingsSheet weather;
    private DesktopSettingsRow weatherRow;
    private DesktopSettingsRow autoUsb, bootAds, keySounds, keySoundTheme, doubleOk, longBack, mirror;
    private DesktopKeyActionSheet doubleOkSheet, longBackSheet;
    private ScrollView pageScroll;
    private LinearLayout pageBody;
    private DesktopSettingsRow firstRow;
    private ToolsSettingsPanel tools;
    private android.app.Dialog systemSettingsSheet;
    private ManagementUi.Sheet keySoundSheet;
    private boolean entryKeyHeld, destroyed, mirrorBusy;
    private final SystemSettingsTrial systemSettingsTrial, networkSettingsTrial;
    private int scrollY;
    private String focusTag;
    private final Runnable guardChanged=()->{refreshGuard();if(tools!=null)tools.refreshTimerSheet();};
    private final ManagementAdb.Listener adbChanged=()->{refreshAdb();refreshBootAds();if(tools!=null)tools.refreshTimerSheet();};
    WeatherSettingsPanel(AppManagementActivity activity){super(activity);systemSettingsTrial=new SystemSettingsTrial(activity);networkSettingsTrial=new SystemSettingsTrial(activity,android.provider.Settings.ACTION_WIFI_SETTINGS);}
    @Override public void onCreate(Bundle state){
        pageRoot=column();
        pageScroll=activity.settingsScroll();
        pageScroll.setFocusable(false);
        pageScroll.setVerticalScrollBarEnabled(false);
        pageBody=activity.column();
        pageScroll.addView(pageBody);
        activity.addSettingsScroll(pageRoot,pageScroll);
        activity.attachPanel(pageRoot);
        weather=new WeatherSettingsSheet(activity,this::refreshWeatherRow);
        ArrayList<DesktopSettingsRow> rows=new ArrayList<>();
        pageBody.addView(activity.settingsPageHeader(activity.tr("工具","Tools")),new LinearLayout.LayoutParams(-1,px(AppManagementActivity.FILTER_TAB_HEIGHT)));activity.gap(pageBody,7.5f);
        LinearLayout toolGroup=activity.group();pageBody.addView(toolGroup);
        tools=new ToolsSettingsPanel(this,toolGroup);
        Collections.addAll(rows,tools.rows());
        gap(pageBody,12);pageBody.addView(activity.section(activity.tr("天气","Weather")));
        LinearLayout weatherGroup=activity.group();pageBody.addView(weatherGroup);
        weatherRow=activity.setting(activity.tr("天气设置","Weather settings"),"weather","weather-details");
        weatherRow.tail("arrow");
        weatherRow.setOnClickListener(v->weather.showDetails());
        activity.addSetting(weatherGroup,weatherRow);
        Collections.addAll(rows,weatherRow);
        gap(pageBody,12);pageBody.addView(activity.section(activity.tr("操作反馈","Feedback")));
        LinearLayout feedback=activity.group();pageBody.addView(feedback);
        DesktopSettingsStore soundSettings=new DesktopSettingsStore(this);
        keySounds=activity.setting(activity.tr("按键音","Key sounds"),"sound","key-sounds");keySounds.displayStyle();
        keySounds.checked(soundSettings.keySounds());
        keySounds.setOnClickListener(v->{soundSettings.keySounds(!soundSettings.keySounds());keySounds.checked(soundSettings.keySounds());PhoneSettingsSession.get(activity).configurationChanged();});
        activity.addSetting(feedback,keySounds);
        keySoundTheme=activity.setting(activity.tr("按键音色","Key sound style"),"sound","key-sound-theme");
        keySoundTheme.value(keySoundThemeLabel(soundSettings.keySoundTheme()));keySoundTheme.tail("arrow");
        keySoundTheme.setOnClickListener(v->showKeySoundTheme());
        activity.addSetting(feedback,keySoundTheme);
        doubleOk=activity.setting(activity.tr("双击 OK 键","Double OK key"),"","double-ok-action");
        refreshDoubleOk();
        doubleOk.tail("arrow");
        doubleOk.setOnClickListener(v->showDoubleOkAction());
        activity.addSetting(feedback,doubleOk);
        longBack=activity.setting(activity.tr("长按返回键","Long-press Back"),"","long-back-action");
        refreshLongBack();
        longBack.tail("arrow");
        longBack.setOnClickListener(v->showLongBackAction());
        activity.addSetting(feedback,longBack);
        gap(pageBody,12);pageBody.addView(activity.section(activity.tr("桌面与启动","Desktop and startup")));
        LinearLayout desktop=activity.group();pageBody.addView(desktop);
        autoUsb=desktopToggle(desktop,activity.tr("在桌面插入 U 盘时自动打开","Open USB drives when connected on Home"),"auto-open-usb","auto-open-usb");
        refreshDesktopSwitch();
        DesktopSettingsRow guard=activity.setting(activity.tr("桌面管理","Desktop management"),"shield","desktop-guard");guard.tail("arrow");guard.setOnClickListener(v->activity.guardTool());activity.addSetting(desktop,guard);
        DesktopSettingsRow startup=activity.setting(activity.tr("开机直达","Startup destination"),"desktop","startup-destination");BootAppStore boot=new BootAppStore(this);startup.value(boot.enabled()?boot.label():activity.tr("Quiet TV 首页","Quiet TV Home"));startup.tail("arrow");startup.setOnClickListener(v->activity.startupTool());activity.addSetting(desktop,startup);
        bootAds=activity.setting(activity.tr("开机广告","Startup ads"),"","boot-ads");
        bootAds.tail("arrow");bootAds.setOnClickListener(v->activity.bootAdTool());
        activity.addSetting(desktop,bootAds);refreshBootAds();
        gap(pageBody,12);pageBody.addView(activity.section(activity.tr("连接与信号源","Connections and inputs")));LinearLayout inputs=activity.group();pageBody.addView(inputs);
        mirror=activity.setting(activity.tr("安卓无线镜像","Android wireless mirroring"),"","android-wireless-mirroring");
        mirror.setOnClickListener(v->toggleMirror());
        activity.addSetting(inputs,mirror);refreshMirror();
        DesktopSettingsRow adb=activity.setting("ADB 管理","","adb-management");adb.tail("arrow");adb.setOnClickListener(v->activity.adbTool());activity.addSetting(inputs,adb);refreshAdb();
        DesktopSettingsRow source=activity.setting(activity.tr("信号源配置","Input configuration"),"tools","input-configuration");source.tail("arrow");source.setOnClickListener(v->activity.sourceTool());activity.addSetting(inputs,source);refreshSource();
        DesktopSettingsRow network=setupEntryRow(inputs,activity.tr("网络设置","Network settings"),"general-network-settings",networkSettingsTrial);
        DesktopSettingsRow system=setupEntryRow(inputs,activity.tr("电视系统设置","TV system settings"),"general-system-settings",systemSettingsTrial);
        Collections.addAll(rows,keySounds,keySoundTheme,doubleOk,longBack,autoUsb,guard,startup,bootAds,mirror,adb,source,network,system);
        firstRow=tools.firstRow();
        activity.wireRows(rows.toArray(new DesktopSettingsRow[0]),managementTab());
        refreshWeatherRow();
        if(state!=null){scrollY=state.getInt("scroll");focusTag=state.getString("focus");weather.restore(state);}
    }
    private void refreshBootAds(){if(bootAds!=null)bootAds.value(BootAdSheet.label(activity,BootAdSettings.get(activity).state().status));}
    private void refreshMirror(){
        if(mirror==null||mirrorBusy)return;
        boolean available=MiracastReceiver.supported(this);
        mirror.checked(available&&MiracastReceiver.enabled(this));
        mirror.value(available?"":activity.tr("当前电视不支持","Unavailable"));
        mirror.available(available);
    }
    private void toggleMirror(){
        if(mirrorBusy||!MiracastReceiver.supported(this))return;
        mirrorBusy=true;
        boolean enabled=!MiracastReceiver.enabled(this);
        MiracastReceiver.setEnabledAsync(this,enabled,(success,failure)->{
            mirrorBusy=false;
            if(destroyed)return;
            if(!success)message(failure);
            refreshMirror();
            if(success)PhoneSettingsSession.get(activity).configurationChanged();
        });
    }
    private void refreshWeatherRow(){
        if(weatherRow==null)return;
        WeatherStore store=new WeatherStore(this);
        WeatherData data=store.cached(activity.chinese());
        String place=store.automatic()||"xiaomi".equals(store.provider())?(data==null?activity.tr("自动定位","Automatic"):data.city):store.city();
        String provider="auto".equals(store.provider())?activity.tr("自动切换","Automatic fallback"):WeatherClient.providerName(store.provider());
        weatherRow.value(place.isEmpty()?provider:place+"  "+provider);
    }
    private void remember(){View focus=getCurrentFocus();if(focus!=null&&pageRoot.hasFocus()&&focus.getTag() instanceof String)focusTag=(String)focus.getTag();scrollY=pageScroll.getScrollY();}
    private final Runnable phoneChanged=this::phoneChanged;
    private String phoneWeatherKey="",phoneGeneralKey="";
    private void phoneChanged(){if(!showing)return;tools.configurationChanged();refreshDoubleOk();refreshLongBack();refreshBootAds();refreshMirror();refreshDesktopSwitch();WeatherStore store=new WeatherStore(this);WeatherData data=store.cached(activity.chinese());String weatherKey=store.key(activity.chinese())+store.enabled()+":"+(data==null?0:data.fetchedAt);if(!weatherKey.equals(phoneWeatherKey)){phoneWeatherKey=weatherKey;weather.settingsChanged();refreshWeatherRow();}String generalKey=new BootAppStore(this).target()+new BootAppStore(this).hdmiBoot()+getSharedPreferences("boot-app",0).getAll().toString()+getSharedPreferences("device-input-profile",0).getString("profile","")+new HomeGuardState(this,false).preferences.getAll().toString();if(!generalKey.equals(phoneGeneralKey)){phoneGeneralKey=generalKey;refreshSource();refreshGuard();BootAppStore boot=new BootAppStore(this);((DesktopSettingsRow)pageRoot.findViewWithTag("startup-destination")).value(boot.enabled()?boot.label():activity.tr("Quiet TV 首页","Quiet TV Home"));}}
    @Override protected void onResume(){super.onResume();PhoneSettingsSession.get(activity).observeConfiguration(phoneChanged);weather.resume();refreshDesktopSwitch();tools.resume();refreshDoubleOk();refreshLongBack();refreshMirror();ManagementAdb.get(activity).addListener(adbChanged);refreshAdb();refreshBootAds();refreshSource();DesktopSwitch.get(activity).listen(guardChanged);refreshGuard();BootAppStore boot=new BootAppStore(this);((DesktopSettingsRow)pageRoot.findViewWithTag("startup-destination")).value(boot.enabled()?boot.label():activity.tr("Quiet TV 首页","Quiet TV Home"));pageScroll.post(()->{if(showing)pageScroll.scrollTo(0,scrollY);});}
    @Override protected void onPause(){PhoneSettingsSession.get(activity).forgetConfiguration(phoneChanged);tools.pause();DesktopSwitch.get(activity).forget(guardChanged);ManagementAdb.get(activity).removeListener(adbChanged);remember();weather.pause();super.onPause();}
    @Override protected void onStop(){tools.stop();if(systemSettingsSheet!=null)systemSettingsSheet.dismiss();if(keySoundSheet!=null)keySoundSheet.dialog.dismiss();if(doubleOkSheet!=null)doubleOkSheet.close();if(longBackSheet!=null)longBackSheet.close();super.onStop();}
    @Override protected void onDestroy(){destroyed=true;if(doubleOkSheet!=null){doubleOkSheet.destroy();doubleOkSheet=null;}if(longBackSheet!=null){longBackSheet.destroy();longBackSheet=null;}tools.destroy();DesktopSwitch.get(activity).forget(guardChanged);ManagementAdb.get(activity).removeListener(adbChanged);weather.destroy();super.onDestroy();}
    @Override void permissionResult(int request,int[] results){weather.permissionResult(request);}
    @Override void resetTabEntry(){focusTag=null;scrollY=0;}
    @Override void focusManagementContent(){View target=focusTag==null?null:pageRoot.findViewWithTag(focusTag);if(target==null||!target.isShown()||!target.isEnabled())target=firstRow;target.requestFocus();}
    @Override protected void onSaveInstanceState(Bundle state){remember();state.putString("focus",focusTag);state.putInt("scroll",scrollY);weather.save(state);}
    private DesktopSettingsRow setupEntryRow(LinearLayout group,String title,String tag,SystemSettingsTrial trial){
        DesktopSettingsRow row=activity.setting(title,"tools",tag);
        row.tail("arrow");
        row.value(activity.tr("打不开时长按","Long-press if it does not open"));
        row.setOnClickListener(v->openEntry(tag,title,trial,false));
        row.setOnKeyListener((view,key,event)->{
            if(KeyFeedback.confirmKey(key)){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)entryKeyHeld=!event.isCanceled();
                else if(event.getAction()==KeyEvent.ACTION_UP)entryKeyHeld=false;
            }
            return false;
        });
        row.setOnFocusChangeListener((view,focused)->{if(!focused)entryKeyHeld=false;});
        row.setOnLongClickListener(view->{
            boolean confirm=entryKeyHeld&&systemSettingsSheet==null;
            entryKeyHeld=false;
            entryOptions(tag,title,trial);
            if(confirm)KeySounds.play(activity,KeySoundPolicy.CONFIRM);
            return true;
        });
        activity.addSetting(group,row);
        return row;
    }
    private void openEntry(String tag,String title,SystemSettingsTrial trial,boolean next){
        if(!trial.open(next)){
            boolean tried=trial.hasTried();
            if(!next&&!tried)entryOptions(tag,title,trial);
            else message(activity.tr(tried?"没有其他可用入口，可长按后重新检测":"当前电视没有可用的"+title+"入口，请使用遥控器或导出诊断日志",tried?"No further entry is available; long-press to detect again":"No entry is available; use the TV remote or export logs"));
        }
    }
    private void entryOptions(String tag,String title,SystemSettingsTrial trial){
        if(systemSettingsSheet!=null)return;
        ManagementUi.Sheet sheet=activity.new Sheet(title);
        Button close=sheet.settingsLayout(activity.tr("关闭","Close"),sheet.dialog::dismiss);
        String confirmation=trial.confirmation();
        List<SystemSettingsTrial.Candidate> candidates=trial.candidates(activity.chinese());
        LinearLayout entries=column();
        entries.setBackgroundDrawable(activity.settingsCard(12));
        sheet.body.addView(entries,new LinearLayout.LayoutParams(-1,-2));
        ArrayList<View> rows=new ArrayList<>();
        for(SystemSettingsTrial.Candidate candidate:candidates){
            String glyph;
            switch(candidate.page){
                case NETWORK: case ETHERNET: glyph="header-ethernet";break;
                case WIFI: glyph="header-wifi";break;
                default: glyph="header-settings";
            }
            DesktopSettingsRow entry=entryOption(sheet,entries,candidate.title,candidate.appName,glyph,()->{
                if(!trial.openCandidate(candidate.id))message(activity.tr("此入口暂不可用，请尝试其他入口","Entry unavailable; try another"));
            });
            if(candidate.preferred)entry.value(activity.tr("当前默认","Default"));
            rows.add(entry);
        }
        ArrayList<Button> actions=new ArrayList<>();
        if(candidates.isEmpty()){
            rows.add(entryOption(sheet,entries,activity.tr("诊断日志","Diagnostic logs"),
                activity.tr("暂未识别到可用入口，可使用电视遥控器","No entry found. Use the TV remote."),
                "note",()->activity.helpTool("logs")));
        }else{
            actions.add(entryAction(sheet,activity.tr("尝试其他打开方式","Try another way"),()->openEntry(tag,title,trial,true)));
            if(trial.hasTried())actions.add(entryAction(sheet,activity.tr("重新检测入口","Detect again"),()->openEntry(tag,title,trial,false)));
            if(trial.hasSaved())actions.add(entryAction(sheet,activity.tr("恢复默认顺序","Reset order"),()->{
                trial.reset();success(activity.tr("已恢复默认入口顺序","Default order restored"));
            }));
        }
        Button remember=null;
        if(!confirmation.isEmpty()){
            remember=entryAction(sheet,activity.tr("已正常打开，记住此方式","It worked; remember this way"),()->{
                if(trial.remember(confirmation))success(activity.tr("已记住当前电视的打开方式","Opening method saved for this TV"));
                else error(activity.tr("入口已变化或测试已过期，请重新打开设置","The entry changed or the test expired; open settings again"));
            });
            remember.setBackgroundDrawable(activity.settingsControl(999,UiPalette.CONTROL,UiPalette.EDGE,true));
            actions.add(remember);
        }
        sheet.settingsActions(!actions.isEmpty());
        sheet.contentSize(actions.size()>3?560:activity.chinese()?480:520,380);
        View first=rows.get(0), last=rows.get(rows.size()-1);
        close.setNextFocusDownId(first.getId());
        for(int i=0;i<rows.size();i++){
            View row=rows.get(i);
            row.setNextFocusUpId((i==0?close:rows.get(i-1)).getId());
            if(i+1<rows.size())row.setNextFocusDownId(rows.get(i+1).getId());
        }
        if(!actions.isEmpty())last.setNextFocusDownId(actions.get(0).getId());
        for(Button action:actions)action.setNextFocusUpId(last.getId());
        systemSettingsSheet=sheet.dialog;
        sheet.dialog.setOnDismissListener(d->{
            systemSettingsSheet=null;focusTag=tag;
            if(showing&&!isFinishing())pageRoot.findViewWithTag(tag).requestFocusFromTouch();
        });
        sheet.show(remember==null?first:remember);
    }
    private DesktopSettingsRow entryOption(ManagementUi.Sheet sheet,LinearLayout entries,String title,
            String detail,String glyph,Runnable action){
        DesktopSettingsRow row=new DesktopSettingsRow(activity,title,glyph,true);
        QuickControlIcon icon=new QuickControlIcon(glyph);
        icon.color(UiPalette.SECONDARY);
        row.icon(icon);
        if(!detail.equalsIgnoreCase(title))row.description(detail);
        row.tail("arrow");
        row.setOnClickListener(v->{sheet.dialog.dismiss();action.run();});
        entries.addView(row,new LinearLayout.LayoutParams(-1,px(47)));
        return row;
    }
    private Button entryAction(ManagementUi.Sheet sheet,String label,Runnable action){
        Button button=sheet.action(label,()->{sheet.dialog.dismiss();action.run();});
        button.setId(androidx.core.view.ViewCompat.generateViewId());
        button.setSingleLine(true);
        return button;
    }
    private DesktopSettingsRow desktopToggle(LinearLayout group,String title,String tag,String key){
        DesktopSettingsRow row=activity.setting(title,"desktop",tag);
        row.setOnClickListener(v->{
            try{
                new DesktopSettingsStore(this).savePhoneValue(key,!getSharedPreferences("desktop-settings",0).getBoolean(key,false));
                PhoneSettingsSession.get(activity).configurationChanged();
            }catch(java.io.IOException error){message(error.getMessage());}
            refreshDesktopSwitch();
        });
        activity.addSetting(group,row);
        return row;
    }
    private void refreshDesktopSwitch(){
        if(pageRoot==null)return;
        DesktopSettingsStore settings=new DesktopSettingsStore(this);
        autoUsb.checked(settings.autoOpenUsb());
        if(keySounds!=null)keySounds.checked(settings.keySounds());
        if(keySoundTheme!=null)keySoundTheme.value(keySoundThemeLabel(settings.keySoundTheme()));
    }
    private String keySoundThemeLabel(KeySoundTheme theme){return activity.chinese()?theme.zh:theme.en;}
    private void refreshLongBack(){
        if(longBack!=null)longBack.value(DesktopKeyActions.title(this,new DesktopSettingsStore(this).longBackAction(),activity.chinese()));
    }
    private void refreshDoubleOk(){
        if(doubleOk!=null)doubleOk.value(DesktopKeyActions.title(this,new DesktopSettingsStore(this).doubleOkAction(),activity.chinese()));
    }
    private void showDoubleOkAction(){
        if(doubleOkSheet==null)doubleOkSheet=new DesktopKeyActionSheet(activity,DesktopSettingsStore.DOUBLE_OK_ACTION,activity.tr("双击 OK 键","Double OK key"));
        doubleOkSheet.show(new DesktopSettingsStore(this).doubleOkAction(),()->{
            refreshDoubleOk();
            PhoneSettingsSession.get(activity).configurationChanged();
        });
    }
    private void showLongBackAction(){
        if(longBackSheet==null)longBackSheet=new DesktopKeyActionSheet(activity,DesktopSettingsStore.LONG_BACK_ACTION,activity.tr("长按返回键","Long-press Back"));
        longBackSheet.show(new DesktopSettingsStore(this).longBackAction(),()->{
            refreshLongBack();
            PhoneSettingsSession.get(activity).configurationChanged();
        });
    }
    private void showKeySoundTheme(){
        if(keySoundSheet!=null)return;
        ManagementUi.Sheet sheet=activity.new Sheet(activity.tr("按键音色","Key sound style"));
        keySoundSheet=sheet;
        DesktopSettingsStore store=new DesktopSettingsStore(this);
        DisplayAppearanceChoice choice=new DisplayAppearanceChoice(activity,"key-sound-theme",activity.tr("按键音色","Key sound style"),
                KeySoundTheme.ids(),KeySoundTheme.titles(activity.chinese()),
                new DisplayAppearanceChoice.Access(){
                    public String read(){return store.keySoundTheme().id;}
                    public void save(String value)throws java.io.IOException{
                        store.keySoundTheme(value);
                        KeySounds.play(activity,KeySoundPolicy.CONFIRM);
                        keySoundTheme.value(keySoundThemeLabel(store.keySoundTheme()));
                        PhoneSettingsSession.get(activity).configurationChanged();
                    }
                },false,new DisplayAppearanceChoice.Preview(){
                    public void value(String key,Object value){}
                    public void clear(String key){}
                },()->{}).optionsOnly().dialogStyle().solidSelection();
        sheet.body.addView(choice,new LinearLayout.LayoutParams(-1,-2));
        Button close=sheet.settingsLayout(activity.tr("关闭","Close"),()->{keySoundSheet=null;sheet.dialog.dismiss();});
        sheet.dialog.setOnDismissListener(dialog->{if(keySoundSheet==sheet)keySoundSheet=null;});
        List<View[]> navigation=choice.navigation();
        View first=navigation.isEmpty()?close:navigation.get(0)[0];
        sheet.show(first);
    }
    void settingsChanged(){weather.settingsChanged();refreshWeatherRow();}

    void startupToolReturned(){BootAppStore boot=new BootAppStore(this);DesktopSettingsRow row=(DesktopSettingsRow)pageRoot.findViewWithTag("startup-destination");row.value(boot.enabled()?boot.label():activity.tr("Quiet TV 首页","Quiet TV Home"));row.requestFocusFromTouch();}
    void backupToolReturned(){tools.backupToolReturned();}
    void filesToolReturned(){tools.filesToolReturned();}
    void toolReturned(String tag){focusTag=tag;View row=pageRoot.findViewWithTag(tag);if(showing&&row!=null&&row.isShown())row.requestFocusFromTouch();}
    private void refreshGuard(){
        JSONObject current=DesktopSwitch.get(activity).state().optJSONObject("systemDefault");
        DesktopSettingsRow row=(DesktopSettingsRow)pageRoot.findViewWithTag("desktop-guard");
        String code=current==null?"review":current.optString("status","review");
        String label=current==null?"默认桌面未确认":current.optString("summary");
        DesktopGuardSheet.guardStatus(row,label,code);
    }
    void guardToolReturned(){refreshGuard();pageRoot.findViewWithTag("desktop-guard").requestFocusFromTouch();}
    private void refreshSource(){
        DesktopSettingsRow row=(DesktopSettingsRow)pageRoot.findViewWithTag("input-configuration");
        BootAppStore boot=new BootAppStore(this);
        if(!boot.watchTarget().isEmpty()){
            String label=boot.watchLabel();
            row.value(label.isEmpty()?activity.tr("已配置","Configured"):label);
        }else{
            boolean hasMenu=new SourcePairingStore(this).entry()!=null;
            row.value(hasMenu?activity.tr("原厂信号源菜单","Original input menu"):activity.tr("尚未配置","Not configured"));
        }
    }
    private void refreshAdb(){
        if(pageRoot==null)return;
        DesktopSettingsRow row=(DesktopSettingsRow)pageRoot.findViewWithTag("adb-management");
        if(row==null)return;
        ManagementAdb connection=ManagementAdb.get(activity);String label=connection.label();
        settingsStatus(row,label,connection.tone(),"unplug");
    }
    static void settingsStatus(DesktopSettingsRow row,String label,String tone,String neutralIcon){
        switch(tone){
            case "success":row.statusValue(label,"circle-check",UiPalette.STATUS_SUCCESS,0xff146c2e);break;
            case "progress":row.statusValue(label,"loader-circle",UiPalette.STATUS_PROGRESS,0xff005bb8);break;
            case "warning":row.statusValue(label,"circle-exclamation-point",UiPalette.STATUS_WARNING,0xff7a4b00);break;
            case "error":row.statusValue(label,"circle-exclamation-point",UiPalette.STATUS_ERROR,0xffb3261e);break;
            default:row.statusValue(label,neutralIcon,UiPalette.SECONDARY,0xff525b66);
        }
    }
    void adbToolReturned(){refreshAdb();pageRoot.findViewWithTag("adb-management").requestFocusFromTouch();}
    void sourceToolReturned(){refreshSource();pageRoot.findViewWithTag("input-configuration").requestFocusFromTouch();}
}
