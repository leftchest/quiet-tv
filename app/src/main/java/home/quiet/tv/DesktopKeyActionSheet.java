package home.quiet.tv;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class DesktopKeyActionSheet {
    private static final int COLUMNS=4;
    private static final int FIRST_FRAME_ICONS=COLUMNS*4;
    private static final String CLOSE_FOCUS="sheet-close";
    private static final class Option {
        final String action,title,glyph;
        final boolean available;
        Drawable icon;
        Option(String action,String title,boolean available,String glyph){
            this(action,title,available,glyph,null);
        }
        Option(String action,String title,boolean available,String glyph,Drawable icon){
            this.action=action;this.title=title;this.available=available;this.glyph=glyph;this.icon=icon;
        }
    }
    private static final class AppLoad {
        final List<Option> options;
        final List<String> deferredActions;
        final List<Future<Drawable>> deferredIcons;
        final String failure;
        AppLoad(List<Option> options,List<String> deferredActions,List<Future<Drawable>> deferredIcons,String failure){
            this.options=options;this.deferredActions=deferredActions;this.deferredIcons=deferredIcons;this.failure=failure;
        }
    }
    private final ManagementUi ui;
    private final String preferenceKey,title;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService inputWorker=Executors.newSingleThreadExecutor();
    private final ExecutorService iconWorker;
    private final Map<String,ImageView> iconViews=new HashMap<>();
    private ManagementUi.Sheet sheet;
    private View origin,close;
    private Runnable saved;
    private String current=DesktopKeyActions.NONE,focus="",appFailure="",inputFailure="";
    private List<Option> quick=new ArrayList<>(),apps=new ArrayList<>(),inputs=new ArrayList<>();
    private List<String> deferredActions;
    private List<Future<Drawable>> deferredIcons;
    private boolean appsReady,inputsReady,destroyed;
    private int generation;

    DesktopKeyActionSheet(ManagementUi ui,String preferenceKey,String title){
        this.ui=ui;this.preferenceKey=preferenceKey;this.title=title;iconWorker=Executors.newFixedThreadPool(iconThreads(ui));
    }

    private static int iconThreads(Context context){
        int cores=Runtime.getRuntime().availableProcessors();
        android.app.ActivityManager memory=(android.app.ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        if(memory!=null&&(UiCompat.lowRam(memory)||memory.getMemoryClass()<256))return cores<=1?1:2;
        return Math.max(2,Math.min(4,cores));
    }

    void show(String currentAction,Runnable saved){
        if(destroyed||sheet!=null)return;
        current=DesktopKeyActions.valid(currentAction)?currentAction:DesktopKeyActions.NONE;
        this.saved=saved;origin=ui.getCurrentFocus();
        focus=tag(current);appFailure=inputFailure="";
        quick=quickOptions();apps=new ArrayList<>();inputs=new ArrayList<>();
        deferredActions=null;deferredIcons=null;
        appsReady=inputsReady=false;
        create();
        load();
    }

    void close(){
        ManagementUi.Sheet old=sheet;
        if(old==null)return;
        release();
        old.dialog.setOnDismissListener(null);
        old.dialog.dismiss();
    }

    void destroy(){
        if(destroyed)return;
        close();destroyed=true;
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();inputWorker.shutdownNow();iconWorker.shutdownNow();
    }

    private boolean open(){return !destroyed&&sheet!=null;}
    private String tr(String zh,String en){return ui.tr(zh,en);}
    private String tag(String action){return "key-action:"+action;}
    private TextView text(String value,float size,float line,int color){
        TextView view=ui.label(value,12);QuickControlPreviewView.type(view,size,line,ui.unit,color);return view;
    }
    private void identify(View view,String key){
        view.setTag(key);view.setId(androidx.core.view.ViewCompat.generateViewId());
        view.setFocusableInTouchMode(true);
        view.setOnFocusChangeListener((v,on)->{if(on)focus=key;});
    }

    private void create(){
        sheet=ui.new Sheet(title);
        close=sheet.settingsLayout(tr("关闭","Close"),this::close);
        identify(close,CLOSE_FOCUS);
        sheet.settingsActions(false);
        sheet.contentSize(448,540);
        sheet.scroll.setVerticalScrollBarEnabled(true);
        ManagementUi.Sheet own=sheet;
        sheet.dialog.setOnKeyListener((dialog,key,event)->KeyFeedback.backKey(ui,event,sheet!=null,this::close));
        sheet.dialog.setOnDismissListener(dialog->{if(sheet==own)release();});
        render();
    }

    private List<Option> quickOptions(){
        List<Option> result=new ArrayList<>();
        for(String id:QuickControlStore.PANEL_ITEMS){
            if(QuickControlStore.range(id)||ShortcutFolder.PICKER.equals(id)||!DesktopKeyActions.validQuickId(id))continue;
            result.add(new Option(DesktopKeyActions.quick(id),QuickControlStore.title(ui,id,ui.chinese()),true,QuickControlPreviewView.glyph(id)));
        }
        try{
            AppFolderStore.State state=new AppFolderStore(ui).read();
            if(state.enabled)for(AppFolderStore.Folder folder:state.folders.values())
                result.add(new Option(DesktopKeyActions.quick(folder.id),folder.name,true,"folder"));
        }catch(IllegalStateException ignored){}
        return result;
    }

    private void load(){
        int request=++generation;
        final List<HomeActivity.App> reused=HomeActivity.bootCatalog();
        worker.execute(()->{
            AppLoad loaded=loadApps(reused);
            main.post(()->{
                if(!open()||request!=generation)return;
                apps=loaded.options;appFailure=loaded.failure;appsReady=true;
                deferredActions=loaded.deferredActions;deferredIcons=loaded.deferredIcons;
                render();
                startDeferred(request);
            });
        });
        inputWorker.execute(()->{
            List<Option> found=new ArrayList<>();String failure="";
            try{
                for(HdmiTarget target:HdmiTarget.available(ui))
                    found.add(new Option(DesktopKeyActions.hdmi(target),target.label,true,"plugs"));
            }catch(RuntimeException unavailable){failure=tr("信号源读取失败，请关闭后重试","Unable to load inputs. Close and try again.");}
            List<Option> ready=found;String problem=failure;
            main.post(()->{
                if(!open()||request!=generation)return;
                inputs=ready;inputFailure=problem;inputsReady=true;render();
            });
        });
    }

    private AppLoad loadApps(List<HomeActivity.App> reused){
        List<Option> found=new ArrayList<>();
        List<String> deferredIds=null;
        List<Future<Drawable>> deferredFutures=null;
        String failure="";
        try{
            BootAppStore boot=new BootAppStore(ui);
            if(reused!=null){
                List<HomeActivity.App> selected=new ArrayList<>();
                for(HomeActivity.App app:reused)if(DesktopKeyActions.eligible(app,boot))selected.add(app);
                List<Future<Drawable>> futures=new ArrayList<>();
                for(HomeActivity.App app:selected)futures.add(iconWorker.submit(()->AppArtwork.applicationIcon(ui,app.info)));
                int firstFrame=Math.min(FIRST_FRAME_ICONS,selected.size());
                for(int i=0;i<selected.size();i++){
                    HomeActivity.App app=selected.get(i);Drawable icon=null;
                    if(i<firstFrame){
                        try{icon=futures.get(i).get();}
                        catch(Exception unavailable){icon=new QuickControlIcon("app-window");}
                    }
                    found.add(new Option(DesktopKeyActions.app(app.pkg),app.label,true,"app-window",icon));
                }
                if(selected.size()>firstFrame){
                    deferredIds=new ArrayList<>();deferredFutures=new ArrayList<>();
                    for(int i=firstFrame;i<selected.size();i++){
                        deferredIds.add(DesktopKeyActions.app(selected.get(i).pkg));
                        deferredFutures.add(futures.get(i));
                    }
                }
            }else{
                List<HomeAppCatalog.Entry> selected=new ArrayList<>();
                for(HomeAppCatalog.Entry entry:new HomeAppCatalog(ui).load(Collections.emptyList()))
                    if(DesktopKeyActions.eligible(entry,boot))selected.add(entry);
                List<Future<Drawable>> futures=new ArrayList<>();
                for(HomeAppCatalog.Entry entry:selected)futures.add(iconWorker.submit(()->AppArtwork.applicationIcon(ui,entry.info)));
                int firstFrame=Math.min(FIRST_FRAME_ICONS,selected.size());
                for(int i=0;i<selected.size();i++){
                    HomeAppCatalog.Entry entry=selected.get(i);Drawable icon=null;
                    if(i<firstFrame){
                        try{icon=futures.get(i).get();}
                        catch(Exception unavailable){icon=new QuickControlIcon("app-window");}
                    }
                    found.add(new Option(DesktopKeyActions.app(entry.id),entry.label,true,"app-window",icon));
                }
                if(selected.size()>firstFrame){
                    deferredIds=new ArrayList<>();deferredFutures=new ArrayList<>();
                    for(int i=firstFrame;i<selected.size();i++){
                        deferredIds.add(DesktopKeyActions.app(selected.get(i).id));
                        deferredFutures.add(futures.get(i));
                    }
                }
            }
        }catch(RuntimeException unavailable){
            failure=tr("应用读取失败，请关闭后重试","Unable to load apps. Close and try again.");
        }
        return new AppLoad(found,deferredIds,deferredFutures,failure);
    }

    private void startDeferred(int request){
        List<String> ids=deferredActions;List<Future<Drawable>> futures=deferredIcons;
        deferredActions=null;deferredIcons=null;
        if(ids==null||futures==null||ids.isEmpty())return;
        iconWorker.execute(()->{
            Map<String,Drawable> loaded=new HashMap<>();
            for(int i=0;i<ids.size();i++){
                try{
                    Drawable icon=futures.get(i).get();
                    if(icon!=null)loaded.put(ids.get(i),icon);
                }catch(Exception unavailable){}
            }
            if(!loaded.isEmpty())main.post(()->applyDeferredIcons(request,loaded));
        });
    }

    private void applyDeferredIcons(int request,Map<String,Drawable> loaded){
        if(!open()||request!=generation)return;
        for(Option option:apps){
            Drawable icon=loaded.get(option.action);
            if(icon==null||option.icon!=null)continue;
            option.icon=icon;
            ImageView view=iconViews.get(tag(option.action));
            if(view!=null)view.setImageDrawable(icon);
        }
    }

    private void render(){
        if(!open())return;
        View focused=sheet.dialog.getCurrentFocus();
        String keep=focused!=null&&focused.getTag() instanceof String?(String)focused.getTag():focus;
        int focusability=sheet.box.getDescendantFocusability();
        sheet.box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        sheet.body.removeAllViews();
        iconViews.clear();
        sheet.settingsActions(false);
        grid(options());
        if(!appsReady||!inputsReady){
            TextView loading=ui.muted(tr("正在读取应用和信号源…","Loading apps and inputs..."),12);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=ui.px(12);sheet.body.addView(loading,lp);
        }
        if(!appFailure.isEmpty())note(appFailure);
        if(!inputFailure.isEmpty())note(inputFailure);
        sheet.box.setDescendantFocusability(focusability);
        focus=keep;
        if(!sheet.dialog.isShowing())sheet.show(sheet.box.findViewWithTag(focus));
        restoreFocus();
    }

    private List<Option> options(){
        List<Option> result=new ArrayList<>();
        result.add(new Option(DesktopKeyActions.NONE,DesktopKeyActions.title(ui,DesktopKeyActions.NONE,ui.chinese()),true,"circle-pause"));
        result.add(new Option(DesktopKeyActions.SCREENSAVER,DesktopKeyActions.title(ui,DesktopKeyActions.SCREENSAVER,ui.chinese()),true,"monitor-play"));
        List<Option> quickRows=new ArrayList<>(quick);
        ensureCurrent(quickRows,DesktopKeyActions.QUICK_PREFIX);
        result.addAll(quickRows);
        if(appsReady){
            List<Option> appRows=new ArrayList<>(apps);
            ensureCurrent(appRows,DesktopKeyActions.APP_PREFIX);
            result.addAll(appRows);
        }else if(current.startsWith(DesktopKeyActions.APP_PREFIX)){
            result.add(new Option(current,DesktopKeyActions.title(ui,current,ui.chinese()),true,"app-window"));
        }
        if(inputsReady){
            List<Option> inputRows=new ArrayList<>(inputs);
            ensureCurrent(inputRows,DesktopKeyActions.HDMI_PREFIX);
            result.addAll(inputRows);
        }else if(current.startsWith(DesktopKeyActions.HDMI_PREFIX)){
            result.add(new Option(current,DesktopKeyActions.title(ui,current,ui.chinese()),true,"plugs"));
        }
        return result;
    }

    private void ensureCurrent(List<Option> options,String prefix){
        if(!current.startsWith(prefix))return;
        for(Option option:options)if(option.action.equals(current))return;
        String glyph=DesktopKeyActions.APP_PREFIX.equals(prefix)?"app-window"
            :DesktopKeyActions.HDMI_PREFIX.equals(prefix)?"plugs":QuickControlPreviewView.glyph(current.substring(prefix.length()));
        options.add(0,new Option(current,DesktopKeyActions.title(ui,current,ui.chinese()),false,glyph));
    }

    private void grid(List<Option> entries){
        List<View> choices=new ArrayList<>();
        View selectedCard=null;
        LinearLayout row=null;
        for(int i=0;i<entries.size();i++){
            if(i%COLUMNS==0){
                row=ui.row();
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);
                rp.bottomMargin=ui.px(10);sheet.body.addView(row,rp);
            }
            Option option=entries.get(i);
            boolean selected=option.action.equals(current);
            LinearLayout cell=ui.column();cell.setGravity(Gravity.CENTER_HORIZONTAL);
            identify(cell,tag(option.action));
            cell.setEnabled(option.available);cell.setFocusable(option.available);cell.setClickable(option.available);
            if(option.available){
                cell.setOnClickListener(v->choose(option));
                if(selected)selectedCard=cell;
            }
            cell.setContentDescription(option.title+(selected?"  "+tr("当前","Current"):"")
                +(option.available?"":"  "+tr("当前不可用","Currently unavailable")));
            FrameLayout plate=new FrameLayout(ui);plate.setDuplicateParentStateEnabled(true);
            plate.setBackgroundDrawable(new SettingsFocusDrawable(ui.unit,12,UiPalette.CONTROL,false,UiPalette.EDGE));
            cell.addView(plate,new LinearLayout.LayoutParams(-1,ui.px(59)));
            ImageView icon=new ImageView(ui);icon.setDuplicateParentStateEnabled(true);
            if(option.icon!=null)icon.setImageDrawable(option.icon);
            else icon.setImageDrawable(new QuickControlIcon(option.glyph==null?"app-window":option.glyph));
            iconViews.put(tag(option.action),icon);
            plate.addView(icon,new FrameLayout.LayoutParams(ui.px(31),ui.px(31),Gravity.CENTER));
            if(selected){
                ImageView check=new ImageView(ui);check.setDuplicateParentStateEnabled(true);
                QuickControlIcon markIcon=new QuickControlIcon("circle-check");
                markIcon.setTintList(SettingsFocusDrawable.textColors(UiPalette.STATUS_SUCCESS,0xff146c2e));
                check.setImageDrawable(markIcon);
                FrameLayout.LayoutParams mark=new FrameLayout.LayoutParams(ui.px(13),ui.px(13),Gravity.TOP|Gravity.RIGHT);
                mark.topMargin=mark.rightMargin=ui.px(5);plate.addView(check,mark);
            }
            TextView name=text(option.title,11.52f,17.28f,option.available?UiPalette.TEXT:UiPalette.FAINT);
            name.setGravity(Gravity.CENTER);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams caption=new LinearLayout.LayoutParams(-1,ui.px(19));
            caption.topMargin=ui.px(3);cell.addView(name,caption);
            androidx.core.view.ViewCompat.setImportantForAccessibility(name,androidx.core.view.ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);
            if(i%COLUMNS!=0)cp.leftMargin=ui.px(8);
            row.addView(cell,cp);choices.add(cell);
        }
        if(row!=null)for(int i=choices.size()%COLUMNS;i>0&&i<COLUMNS;i++){
            LinearLayout.LayoutParams empty=new LinearLayout.LayoutParams(0,1,1);
            empty.leftMargin=ui.px(8);row.addView(new View(ui),empty);
        }
        if(!choices.isEmpty()){
            close.setNextFocusDownId(selectedCard==null?choices.get(0).getId():selectedCard.getId());
        }
        for(int i=0;i<choices.size();i++){
            View card=choices.get(i);
            if(!card.isEnabled())continue;
            int start=i/COLUMNS*COLUMNS,end=Math.min(start+COLUMNS,choices.size());
            int left=i-1,right=i+1;
            while(left>=start&&!choices.get(left).isEnabled())left--;
            while(right<end&&!choices.get(right).isEnabled())right++;
            card.setNextFocusLeftId(left>=start?choices.get(left).getId():card.getId());
            card.setNextFocusRightId(right<end?choices.get(right).getId():card.getId());
            card.setNextFocusUpId(gridNeighbor(choices,i,-COLUMNS,close.getId()));
            card.setNextFocusDownId(gridNeighbor(choices,i,COLUMNS,card.getId()));
        }
    }

    private int gridNeighbor(List<View> choices,int index,int step,int fallback){
        int column=index%COLUMNS;
        for(int start=index-column+step;start>=0&&start<choices.size();start+=step){
            View nearest=null;int distance=COLUMNS;
            for(int c=0;c<COLUMNS&&start+c<choices.size();c++){
                View candidate=choices.get(start+c);
                if(candidate.isEnabled()&&Math.abs(c-column)<distance){nearest=candidate;distance=Math.abs(c-column);}
            }
            if(nearest!=null)return nearest.getId();
        }
        return fallback;
    }

    private void note(String text){
        TextView note=ui.muted(text,12);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=ui.px(6);lp.bottomMargin=ui.px(4);
        sheet.body.addView(note,lp);
    }

    private void restoreFocus(){
        if(!open())return;
        View target=sheet.box.findViewWithTag(focus);
        if(target==null||!target.isEnabled()||!target.isShown())target=sheet.box.findViewWithTag(tag(current));
        if(target==null||!target.isEnabled()||!target.isShown())target=sheet.box.findViewWithTag(tag(DesktopKeyActions.NONE));
        if(target==null)return;
        target.requestFocusFromTouch();
        sheet.body.post(()->{
            if(!open())return;
            View again=sheet.box.findViewWithTag(focus);
            if(again==null||!again.isEnabled()||!again.isShown())again=sheet.box.findViewWithTag(tag(current));
            if(again==null||!again.isEnabled()||!again.isShown())again=sheet.box.findViewWithTag(tag(DesktopKeyActions.NONE));
            if(again!=null){again.requestFocusFromTouch();again.requestRectangleOnScreen(new android.graphics.Rect(0,0,again.getWidth(),again.getHeight()),false);}
        });
    }

    private void choose(Option value){
        if(!value.available)return;
        if(value.action.equals(current)){close();return;}
        try{
            new DesktopSettingsStore(ui).savePhoneValue(preferenceKey,value.action);
            Runnable completed=saved;
            current=value.action;
            close();
            if(completed!=null)main.post(completed);
        }catch(IOException failure){ui.error(failure.getMessage());}
    }

    private void release(){
        sheet=null;++generation;saved=null;
        if(origin!=null&&origin.isShown())origin.requestFocusFromTouch();
        origin=null;
    }
}
