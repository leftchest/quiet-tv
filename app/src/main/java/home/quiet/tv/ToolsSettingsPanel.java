package home.quiet.tv;

import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

/** Inline tool rows share the General panel's scroll position and D-pad focus chain. */
final class ToolsSettingsPanel {
    private final WeatherSettingsPanel owner;
    private final AppManagementActivity activity;
    private final DesktopSettingsRow filesRow,foldersRow,remoteRow,backupRow,timer;
    private PowerTimerSheet timerSheet;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener timerChanged=(p,key)->{
        if("armed".equals(key)||"wakeAt".equals(key)||"revision".equals(key)||"result".equals(key))refreshTimer();
    };
    private final Runnable backupChanged=this::refreshBackup;
    private boolean destroyed;
    private final ExecutorService toolsWorker=Executors.newSingleThreadExecutor();
    private final home.quiet.components.ComponentRepository.Listener componentsChanged=this::refreshRemote;
    ToolsSettingsPanel(WeatherSettingsPanel owner,LinearLayout tools){
        this.owner=owner;
        activity=owner.activity;
        filesRow=activity.setting(activity.tr("文件传输","File transfer"),"logs","general-tool-transfer");
        filesRow.tail("arrow");filesRow.value(activity.tr("读取中","Loading"));
        filesRow.setOnClickListener(v->activity.selectManagementPage(SettingsPages.FILES));activity.addSetting(tools,filesRow);
        foldersRow=activity.setting(activity.tr("应用文件夹","App folders"),"folder","general-tool-folders");
        foldersRow.tail("arrow");foldersRow.setOnClickListener(v->new AppFolderSheets(activity,this::foldersToolReturned).manage());activity.addSetting(tools,foldersRow);
        remoteRow=activity.setting("Tailscale 组网","tools","component-tailscale");remoteRow.tail("arrow");remoteRow.value(OptionalComponentsUi.label(home.quiet.components.ComponentRepository.get(activity).state("tailscale")));remoteRow.setOnClickListener(v->OptionalComponentsUi.show(activity,"tailscale"));activity.addSetting(tools,remoteRow);
        backupRow=activity.setting(activity.tr("桌面备份与恢复","Desktop backup and restore"),"","desktop-backups");backupRow.tail("arrow");backupRow.setOnClickListener(v->activity.backupTool());activity.addSetting(tools,backupRow);
        timer=activity.setting(activity.tr("定时开关机","Power timer"),"","power-timer");timer.tail("arrow");timer.setOnClickListener(v->{if(timerSheet==null)timerSheet=new PowerTimerSheet(activity,timer,()->timerSheet=null);});activity.addSetting(tools,timer);
        refreshFolders();refreshTimer();
    }
    DesktopSettingsRow[] rows(){return new DesktopSettingsRow[]{filesRow,foldersRow,remoteRow,backupRow,timer};}
    DesktopSettingsRow firstRow(){return filesRow;}
    void resume(){
        PhonePowerReceiver.prefs(activity).registerOnSharedPreferenceChangeListener(timerChanged);
        DesktopBackups.get(activity).listen(backupChanged);
        home.quiet.components.ComponentRepository.get(activity).add(componentsChanged);
        refreshTimer();refreshBackup();configurationChanged();
    }
    void pause(){
        PhonePowerReceiver.prefs(activity).unregisterOnSharedPreferenceChangeListener(timerChanged);
        DesktopBackups.get(activity).unlisten(backupChanged);
        home.quiet.components.ComponentRepository.get(activity).remove(componentsChanged);
    }
    void stop(){if(timerSheet!=null)timerSheet.dismiss();}
    void destroy(){destroyed=true;toolsWorker.shutdown();}
    void configurationChanged(){if(!destroyed){refreshFiles();refreshFolders();}}
    void refreshTimerSheet(){if(timerSheet!=null)timerSheet.refresh();}
    private void refreshRemote(){remoteRow.value(OptionalComponentsUi.label(home.quiet.components.ComponentRepository.get(activity).state("tailscale")));}
    private void refreshTimer(){
        timer.value(PhonePowerReceiver.read(activity).summary(activity.chinese()));
        refreshTimerSheet();
    }
    private void refreshFiles(){
        if(destroyed)return;
        toolsWorker.execute(()->{int count=0;File directory=new File(activity.getFilesDir(),"received-files");if(directory.exists())try{count=new FileTransferStore(directory).list().size();}catch(IOException failure){count=-1;}final int result=count;activity.runOnUiThread(()->{if(!destroyed)filesRow.value(result<0?activity.tr("读取失败","Unavailable"):result+activity.tr(" 个文件"," files"));});});
    }
    private void refreshFolders(){
        AppFolderStore.State state=new AppFolderStore(activity).read();
        foldersRow.value(state.enabled?state.folders.size()+activity.tr(" 个文件夹"," folders"):activity.tr("已关闭","Off"));
    }
    private void refreshBackup(){
        DesktopBackups backups=DesktopBackups.get(activity);
        backups.read(store->store.entries(),(entries,failure)->{
            if(destroyed)return;
            int count=entries==null?-1:entries.size();
            String problem=failure==null?"无法读取电视上的备份。":failure.isEmpty()?backups.error():failure;
            DesktopRestoreState.BackupStatus status=backups.restoreState().backupStatus(problem,count);
            if(status==DesktopRestoreState.BackupStatus.AVAILABLE)WeatherSettingsPanel.settingsStatus(backupRow,activity.tr(status.text,"Backed up"),status.tone,"");
            else if(status==DesktopRestoreState.BackupStatus.EMPTY)WeatherSettingsPanel.settingsStatus(backupRow,activity.tr(status.text,"Not backed up"),status.tone,"");
            else WeatherSettingsPanel.settingsStatus(backupRow,"","neutral","");
        });
    }
    void filesToolReturned(){refreshFiles();toolReturned(filesRow);}
    void backupToolReturned(){refreshBackup();toolReturned(backupRow);}
    private void foldersToolReturned(){refreshFolders();toolReturned(foldersRow);}
    private void toolReturned(DesktopSettingsRow row){
        if(destroyed)return;
        owner.toolReturned((String)row.getTag());
    }
}
