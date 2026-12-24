package home.quiet.tv;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.core.view.MarginLayoutParamsCompat;
import java.util.*;

/** Desktop controls share prototype geometry while HomeHeaderView keeps the original layout. */
final class DesktopDisplayPanel extends ManagementPanel implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final int SECTION_TAB_HINT_WIDTH=9;
    private boolean chinese,fixedGreeting;
    private DesktopSettingsStore desktopStore;
    private WeatherStore weatherStore;
    private GreetingEditorPanel greetingEditor;
    private HomeButtonEditor homeButtons;
    private HolidaySettingsPanel holidays;
    private ScreensaverDisplayControls saverControls;
    private DesktopWallpaperControls wallControls;
    private MediaRotationPicker rotationPicker;
    private WeatherSettingsSheet weatherEditor;
    private boolean wallScene;
    private DesktopMediaImportPanel mediaImport;
    private ScreensaverPreviewView saverPreview;
    private FrameLayout previewHost;
    private boolean previewReady;
    private boolean previewMemoryRequested;
    private ImageView previewPlaceholder;
    private androidx.core.view.OneShotPreDrawListener desktopNavigation;
    private TextView saverError;
    private boolean saverScene,mediaResumed;
    private DesktopSettingsRow homeButtonRow,addDockRow;
    private DesktopSettingsRow infoEntry,buttonsEntry,homeAppsEntry,secondScreenEntry,wallpaperEntry,effectsEntry,saverEntry,openDetails;
    private final Map<DesktopSettingsRow,LinearLayout> details=new LinkedHashMap<>();
    private final ArrayList<DisplayAppearanceChoice> appearanceChoices=new ArrayList<>();
    private final Set<View> wiredFocus=Collections.newSetFromMap(new WeakHashMap<View,Boolean>());
    private final ViewTreeObserver.OnGlobalLayoutListener desktopGeometry=this::wireDesktop;
    private HomePreviewView preview;
    private TextView previewTitle;
    private PreviewFeedbackView previewFeedback;
    private String previewFocus="",saveError="";
    private boolean previewSecond;
    private enum Section {
        HOME(2,"首屏与外观","Home & appearance"), APPS(3,"应用布局","App layout"),
        WALLPAPER(1,"屏保和壁纸","Screensaver & wallpaper");

        // Saved IDs follow the original order, independently of the tab order.
        final int savedId;
        final String chineseTitle,englishTitle;
        Section(int savedId,String chineseTitle,String englishTitle) {
            this.savedId=savedId;
            this.chineseTitle=chineseTitle;
            this.englishTitle=englishTitle;
        }

        static Section fromSavedId(int id){
            if(id==4)return APPS;
            if(id==5)return WALLPAPER;
            for(Section section:values())if(section.savedId==id)return section;
            return HOME;
        }
    }

    private final EnumMap<Section,LinearLayout> groups=new EnumMap<>(Section.class);
    private final EnumMap<Section,TextView> sectionTabs=new EnumMap<>(Section.class);
    private LinearLayout wallpaperGroup,wallpaperBody,saverGroup,homeAppsOptions,effectsBody,homeEffects,secondEffects,homeInfoGroup;
    private boolean wallpaperBuilt,saverBuilt;
    private Bundle pendingState;
    private boolean creating;
    private Section section=Section.HOME;
    private HorizontalScrollView tabScroll;
    private TextView moreLeft,moreRight;
    private ScrollView desktopScroll;
    private DesktopSettingsRow greeting,weatherRow;
    private SeekBar homeBlur,homeBrightness,homeFade;
    private View homeFadeRow,secondFadeRow;
    private SeekBar secondBlur,secondBrightness,secondFade,dockScale,dockMagnification;
    private DisplayAppearanceChoice secondGridLimitChoice,secondIconShapeChoice,homeInfoChoice;
    private String[] homeInfoOptions;
    private DisplayAppearanceChoice effectsScope,blurMode;
    private boolean effectSecond;
    private String focusTag;
    private final Map<SeekBar,WallpaperAdjustment> adjustments=new LinkedHashMap<>();
    private WallpaperAdjustment activeAdjustment;
    private boolean cancellingBack;
    private int scrollY;
    private final Map<String,DesktopSettingsRow> choices=new LinkedHashMap<>();
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refreshControlsTask=()->{if(showing)refreshControls();};
    private final Runnable changed=()->{main.removeCallbacks(refreshControlsTask);if(saverControls!=null)saverControls.refresh();refreshControls();};
    private final Runnable mediaNamesChanged=()->{if(wallControls!=null)wallControls.refreshNames();if(saverControls!=null)saverControls.refreshNames();};
    DesktopDisplayPanel(AppManagementActivity activity){super(activity);}
    private String tr(String zh,String en){return activity.tr(zh,en);}
    private void scheduleRefreshControls(){main.removeCallbacks(refreshControlsTask);main.post(refreshControlsTask);}
    @Override public void onCreate(Bundle state){
        creating=true;pendingState=state;
        chinese=activity.chinese();fixedGreeting=activity.fixedGreeting();desktopStore=new DesktopSettingsStore(this);weatherStore=new WeatherStore(this);LegacyHomeKeyService.prepare(this);
        pageRoot=column();pageRoot.setClipChildren(false);pageRoot.setClipToPadding(false);activity.attachPanel(pageRoot);mediaImport=new DesktopMediaImportPanel(activity);weatherEditor=new WeatherSettingsSheet(activity,this::scheduleRefreshControls);makeDesktop();
        if(state!=null){
            selectSection(Section.fromSavedId(state.getInt("section")));
            focusTag=state.getString("focus");
            if("desktop-section-layout".equals(focusTag))focusTag="desktop-section-home";
            else if("layout-classic".equals(focusTag)||"layout-gallery".equals(focusTag))focusTag="appearance-layout";
            else if("desktop-section-second".equals(focusTag))focusTag="second-screen-fold";
            else if("desktop-section-saver".equals(focusTag))focusTag="saver-fold";
            else if("desktop-section-wallpaper".equals(focusTag))focusTag="wallpaper-fold";
            String detail=state.getString("details");
            if(detail!=null)for(Map.Entry<DesktopSettingsRow,LinearLayout> entry:details.entrySet())
                if(detail.equals(entry.getKey().getTag())){expandDetails(entry.getKey(),false);break;}
            if(state.getBoolean("effect-second"))switchEffects(true);
            scrollY=state.getInt("scroll");greetingEditor.restoreState(state);homeButtons.restore(state);if(saverControls!=null)saverControls.restore(state);if(wallControls!=null)wallControls.restore(state);weatherEditor.restore(state);mediaImport.restore(state,(target,id,apply)->{if(target.equals("screensaver")){if(saverControls!=null)saverControls.imported(id,apply);}else if(target.equals("wall")){if(saverControls!=null)saverControls.wallImported();}else if(wallControls!=null)wallControls.imported(id,apply);});
        }
        else if(activity.getIntent().getBooleanExtra("desktop-background-entry",false)){
            selectSection(Section.WALLPAPER);
            ensureWallpaper();
            expandDetails(wallpaperEntry,false);
            focusTag=wallControls.openFromQuick();
        }else if(activity.getIntent().getBooleanExtra("desktop-clock-entry",false)){
            selectSection(Section.HOME);
            expandDetails(infoEntry,false);
            focusTag="appearance-time-display";
        }
        creating=false;
    }
    void openWallpaperSettings(){
        selectSection(Section.WALLPAPER);
        ensureWallpaper();
        expandDetails(wallpaperEntry,false);
        focusTag=wallControls.openFromQuick();
        focusManagementContent();
    }
    private DesktopSettingsRow setting(String name,String icon,String tag){return activity.setting(name,icon,tag);}
    private TextView desktopLabel(String text){return activity.section(text);}
    private LinearLayout group(LinearLayout controls,Section category){
        LinearLayout group=activity.listGroup();
        group.setVisibility(category==section?View.VISIBLE:View.GONE);
        groups.put(category,group);
        controls.addView(group,new LinearLayout.LayoutParams(-1,-2));
        return group;
    }
    private LinearLayout subgroup(LinearLayout parent){
        LinearLayout body=column();
        body.setClipChildren(false);
        parent.addView(body,new LinearLayout.LayoutParams(-1,-2));
        return body;
    }
    private DesktopSettingsRow detailsRow(LinearLayout parent,String title,String tag){
        DesktopSettingsRow row=setting(title,"",tag);
        row.displayStyle();row.tail("down");
        activity.addSetting(parent,row);
        LinearLayout body=subgroup(parent);
        body.setBackgroundDrawable(activity.surface(0x26071729,0x31041020,0x23ffffff,12));
        body.setVisibility(View.GONE);
        details.put(row,body);
        row.setOnClickListener(v->expandDetails(openDetails==row?null:row,true));
        return row;
    }
    private void expandDetails(DesktopSettingsRow entry,boolean focus){
        if(openDetails==entry)return;
        if(openDetails!=null){
            DesktopSettingsRow previous=openDetails;
            openDetails=null;
            if(focus&&entry==null)previous.requestFocusFromTouch();
            if(previous==infoEntry)holidays.home(false);
            previous.tail("down");
            details.get(previous).setVisibility(View.GONE);
        }
        openDetails=entry;
        if(entry!=null){
            if(entry==wallpaperEntry)ensureWallpaper();
            else if(entry==saverEntry)ensureSaver();
            LinearLayout body=details.get(entry);
            entry.tail("settings-up");
            body.setVisibility(View.VISIBLE);
            if(entry==infoEntry)holidays.home(section==Section.HOME);
            if(focus){
                updateDesktopNavigation();
                ArrayList<View[]> rows=new ArrayList<>();
                collectControls(body,rows);
                if(!rows.isEmpty())nearest(entry,rows.get(0),0).requestFocusFromTouch();
                revealGroup(body);
            }
        }
        wireDesktop();
    }
    private void revealGroup(LinearLayout body){
        body.post(()->{
            if(!body.isShown()||!body.hasFocus())return;
            int height=Math.min(body.getHeight()+px(8),desktopScroll.getHeight()-px(72));
            if(height>0)body.requestRectangleOnScreen(new Rect(0,0,body.getWidth(),height),true);
        });
    }

    private void makeDesktop(){
        LinearLayout desktop=row();
        desktop.setGravity(Gravity.TOP);
        desktop.setClipChildren(false);
        desktop.setClipToPadding(false);
        pageRoot.addView(desktop,new LinearLayout.LayoutParams(-1,-1));
        int inset=px(12.36f), top=px(9), headerHeight=px(AppManagementActivity.FILTER_TAB_HEIGHT), headerGap=px(7.5f);
        LinearLayout left=column();
        left.setClipChildren(false);
        LinearLayout.LayoutParams leftPosition=new LinearLayout.LayoutParams(px(286),-1);
        int overflow=px(9);
        leftPosition.setMargins(-overflow,-overflow,-overflow,-overflow);
        // Preserve the column width and the preview position when moving the settings to the tab label.
        int start=px(ManagementUi.SETTINGS_TAB_LABEL_INSET)-inset;
        MarginLayoutParamsCompat.setMarginStart(leftPosition,start);
        MarginLayoutParamsCompat.setMarginEnd(leftPosition,-2*overflow-start);
        desktop.addView(left,leftPosition);
        LinearLayout.LayoutParams tabsPosition=new LinearLayout.LayoutParams(-1,headerHeight);
        tabsPosition.setMargins(inset,top,inset,0);
        MarginLayoutParamsCompat.setMarginStart(tabsPosition,inset-px(AppManagementActivity.FILTER_TAB_LABEL_INSET));
        left.addView(makeSectionTabs(),tabsPosition);

        desktopScroll=activity.settingsScroll();
        desktopScroll.setFocusable(false);
        desktopScroll.setVerticalScrollBarEnabled(false);
        desktopScroll.setClipToPadding(false);
        desktopScroll.setClipChildren(false);
        desktopScroll.setPadding(inset,headerGap,inset,px(14.76f));
        left.addView(desktopScroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=column();
        controls.setClipChildren(false);
        controls.setClipToPadding(false);
        desktopScroll.addView(controls,new ScrollView.LayoutParams(-1,-2));
        wallpaperGroup=group(controls,Section.WALLPAPER);

        LinearLayout first=group(controls,Section.HOME);
        DisplayAppearanceChoice layout=new DisplayAppearanceChoice(activity,"layout",tr("桌面布局","Desktop layout"),
            new String[]{"classic","gallery"},new String[]{tr("经典布局","Classic"),tr("艺术画廊","Gallery")},
            new DisplayAppearanceChoice.Access(){
                public String read(){return desktopStore.layout();}
                public void save(String value){desktopStore.layout(value);refreshControls();}
            },false,new DisplayAppearanceChoice.Preview(){
                public void value(String key,Object value){if(preview!=null)preview.previewAppearance(key,value);}
                public void clear(String key){if(preview!=null)preview.clearAppearancePreview(key);}
            },this::wireDesktop).twoColumns().immediateSwitch();
        appearanceChoices.add(layout);
        first.addView(layout);
        appearanceChoice(first,GlassStyle.KEY,tr("全局玻璃效果","Global glass effect"),GlassStyle.IDS,
            chinese?new String[]{"半透明","磨砂玻璃","液态玻璃"}:new String[]{"Translucent","Frosted glass","Liquid glass"}).singleRow();
        infoEntry=detailsRow(first,tr("首屏信息","Home info"),"first-screen-info-fold");
        LinearLayout info=details.get(infoEntry);
        greeting=setting(tr("问候语与头像","Greeting and avatar"),"desktop","greeting");greeting.displayStyle();greeting.tail("arrow");
        greetingEditor=new GreetingEditorPanel(activity,desktopStore,fixedGreeting?tr("欢迎回家","Welcome home"):"",this::refreshControls);greeting.setOnClickListener(v->greetingEditor.show());activity.addSetting(info,greeting);
        appearanceChoice(info,"time-display",tr("时间","Time"),new String[]{"off","hm","hms"},
            chinese?new String[]{"关闭","时分","时分秒"}:new String[]{"Off","HH:mm","HH:mm:ss"},
            new DisplayAppearanceChoice.Access(){
                public String read(){return desktopStore.timeDisplay();}
                public void save(String value)throws java.io.IOException{desktopStore.saveTimeDisplay(value);}
            });
        appearanceChoice(info,"date-display",tr("日期","Date"),new String[]{"off","solar","lunar"},
            chinese?new String[]{"关闭","公历","公历和农历"}:new String[]{"Off","Solar","Solar + lunar"},
            new DisplayAppearanceChoice.Access(){
                public String read(){return desktopStore.dateDisplay();}
                public void save(String value)throws java.io.IOException{desktopStore.saveDateDisplay(value);}
            });
        choice(info,"weather",tr("天气","Weather"));
        weatherRow=setting(tr("天气设置","Weather settings"),"weather","weather-details");
        weatherRow.displayStyle();weatherRow.tail("arrow");weatherRow.setOnClickListener(v->weatherEditor.showDetails());
        activity.addSetting(info,weatherRow);
        homeInfoGroup=subgroup(info);
        refreshHomeInfo();
        holidays=new HolidaySettingsPanel(activity,info,chinese,fixedGreeting,()->{wireDesktop();renderPreviewFeedback();});
        buttonsEntry=detailsRow(first,tr("顶部按钮","Top buttons"),"top-buttons-fold");
        homeButtonRow=setting(tr("首页按钮","Home buttons"),"","home-button-config");homeButtonRow.displayStyle();homeButtonRow.tail("arrow");activity.addSetting(details.get(buttonsEntry),homeButtonRow);
        homeButtons=new HomeButtonEditor(activity,this::refreshControls,()->homeButtonRow.requestFocusFromTouch());
        homeButtonRow.setOnClickListener(v->homeButtons.show(null));

        LinearLayout dock=group(controls,Section.APPS);
        homeAppsEntry=detailsRow(dock,tr("首屏应用栏","Home app bar"),"home-apps-fold");
        LinearLayout homeAppsBody=details.get(homeAppsEntry);
        DesktopSettingsRow homeApps=choice(homeAppsBody,"home-apps",tr("首屏应用区域","Home app area"));
        homeApps.setPadding(px(DisplayAppearanceChoice.LABEL_INSET),0,homeApps.getPaddingRight(),homeApps.getPaddingBottom());
        homeAppsOptions=subgroup(homeAppsBody);
        appearanceChoice(homeAppsOptions,"app-title-position",tr("首屏应用名称","Home app names"),new String[]{"hidden","below","top-left"},chinese?new String[]{"不显示","下方","左上角"}:new String[]{"Hidden","Below","Top left"});
        choice(homeAppsOptions,"dock-background",tr("首屏 Dock 背景","Home Dock background"));
        appearanceChoice(homeAppsOptions,DesktopSettingsStore.APP_FOCUS_STYLE,tr("首屏应用焦点样式","Home app focus style"),DesktopSettingsStore.APP_FOCUS_STYLES,
            chinese?new String[]{"默认","高亮描边"}:new String[]{"Default","High-contrast outline"}).twoColumns();
        appearanceChoice(homeAppsOptions,"icon-size",tr("Dock 图标大小","Dock icon size"),new String[]{"small","medium","large"},new String[]{"小","中","大"});
        appearanceChoice(homeAppsOptions,"icon-shape",tr("Dock 图标外形","Dock icon shape"),new String[]{"rectangle","square","circle"},new String[]{"长方形","方形","圆形"});
        appearanceChoice(homeAppsOptions,"dock-limit",tr("Dock 应用数量","Dock app count"),new String[]{"5","7","10","12"},new String[]{"5","7","10","12"});
        addDockRow=setting(tr("添加 Dock 应用","Add Dock app"),"","dock-add");addDockRow.displayStyle();addDockRow.tail("arrow");addDockRow.setOnClickListener(v->activity.startActivity(new Intent(activity,HomeAppActionsActivity.class).putExtra("add",true).putExtra("dock",true)));activity.addSetting(homeAppsOptions,addDockRow);
        dockScale=appearanceControl(homeAppsOptions,"dock-scale",tr("Dock 栏大小","Dock size"),70,130,5);
        choice(homeAppsOptions,"dock-magnify",tr("聚焦放大","Focus magnification"));
        dockMagnification=appearanceControl(homeAppsOptions,"dock-magnification",tr("放大幅度","Magnification"),100,160,5);
        choice(homeAppsOptions,DesktopSettingsStore.TOP_SHELF,tr("顶部内容预览","Top Shelf"));

        secondScreenEntry=detailsRow(dock,tr("第二屏","Second screen"),"second-screen-fold");
        LinearLayout secondBackground=details.get(secondScreenEntry);
        choice(secondBackground,"hide-home-apps-on-second-screen",tr("隐藏首屏应用","Hide Home apps"));
        choice(secondBackground,"all-apps-names",tr("显示应用名称","Show app names"));
        choice(secondBackground,"recent-apps",tr("按最近使用排序","Sort by recent use"));
        choice(secondBackground,DesktopSettingsStore.SECOND_FOLLOW_HOME,tr("图标布局静态跟随主屏","Follow Home icon layout"));
        secondGridLimitChoice=appearanceChoice(secondBackground,"second-grid-limit",tr("图标显示列数","Icon columns"),new String[]{"5","7","10","12"},new String[]{"5","7","10","12"});
        secondIconShapeChoice=appearanceChoice(secondBackground,"second-icon-shape",tr("图标外形","Icon shape"),new String[]{"rectangle","square","circle"},new String[]{"长方形","方形","圆形"});
        appearanceChoice(secondBackground,DesktopSettingsStore.SECOND_APP_FOCUS_STYLE,tr("应用焦点样式","App focus style"),DesktopSettingsStore.APP_FOCUS_STYLES,
            chinese?new String[]{"默认","高亮描边"}:new String[]{"Default","High-contrast outline"}).twoColumns();

        wallpaperEntry=detailsRow(wallpaperGroup,tr("桌面壁纸","Desktop wallpaper"),"wallpaper-fold");
        wallpaperBody=details.get(wallpaperEntry);
        effectsEntry=detailsRow(wallpaperGroup,tr("桌面效果","Desktop effects"),"desktop-effects-fold");
        effectsBody=details.get(effectsEntry);
        effectsScope=new DisplayAppearanceChoice(activity,"effect-scope",tr("调整范围","Adjust"),
            new String[]{"home","second"},chinese?new String[]{"首屏","第二屏"}:new String[]{"Home","Second screen"},
            new DisplayAppearanceChoice.Access(){
                public String read(){return effectSecond?"second":"home";}
                public void save(String value){switchEffects("second".equals(value));}
            },false,new DisplayAppearanceChoice.Preview(){
                public void value(String key,Object value){}
                public void clear(String key){}
            },this::wireDesktop).immediateSwitch().twoColumns();
        appearanceChoices.add(effectsScope);
        effectsBody.addView(effectsScope);
        homeEffects=subgroup(effectsBody);
        secondEffects=subgroup(effectsBody);
        blurMode=new DisplayAppearanceChoice(activity,"home-blur-mode",tr("首页模糊方式","Home blur mode"),new String[]{"uniform","progressive"},new String[]{tr("均匀模糊","Uniform blur"),tr("渐进模糊","Progressive blur")},new DisplayAppearanceChoice.Access(){public String read(){return WallpaperGpuSupport.available(activity)?desktopStore.homeBlurMode():"uniform";}public void save(String value)throws java.io.IOException{desktopStore.homeBlurMode(value);}},false,new DisplayAppearanceChoice.Preview(){public void value(String key,Object value){if(preview!=null)preview.previewAppearance(key,value);}public void clear(String key){if(preview!=null)preview.clearAppearancePreview(key);}},this::wireDesktop).twoColumns().quickAdjust();
        appearanceChoices.add(blurMode);
        homeEffects.addView(blurMode);
        blurMode.available(WallpaperGpuSupport.available(activity));
        if(!WallpaperGpuSupport.available(activity)){TextView unsupported=muted(tr("此设备不支持渐进模糊，保留均匀模糊","Progressive blur is unavailable; uniform blur remains available"),11);unsupported.setPadding(px(9.6f),px(5.76f),px(9.6f),px(5.76f));homeEffects.addView(unsupported);}
        homeBlur=wallpaperControl(homeEffects,false,"blur");
        homeBrightness=wallpaperControl(homeEffects,false,"brightness");
        homeFade=wallpaperControl(homeEffects,false,"fade");
        homeFadeRow=(View)homeFade.getParent();
        secondFade=wallpaperControl(secondEffects,true,"fade");
        secondFadeRow=(View)secondFade.getParent();
        secondBlur=wallpaperControl(secondEffects,true,"blur");
        secondBrightness=wallpaperControl(secondEffects,true,"brightness");
        saverEntry=detailsRow(wallpaperGroup,tr("屏保","Screensaver"),"saver-fold");
        saverGroup=details.get(saverEntry);
        switchEffects(false);

        LinearLayout right=new LinearLayout(activity){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                super.onMeasure(widthSpec,heightSpec);if(previewHost==null||previewFeedback==null)return;
                int other=getPaddingTop()+getPaddingBottom();
                for(int i=0;i<getChildCount();i++){View child=getChildAt(i);if(child==previewHost||child.getVisibility()==View.GONE)continue;LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)child.getLayoutParams();other+=child.getMeasuredHeight()+p.topMargin+p.bottomMargin;}
                int available=Math.max(0,MeasureSpec.getSize(heightSpec)-other),width=Math.min(MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight(),Math.round(available*16f/9));
                previewHost.getLayoutParams().width=width;previewFeedback.getLayoutParams().width=width;super.onMeasure(widthSpec,heightSpec);
            }
        };right.setOrientation(LinearLayout.VERTICAL);right.setPadding(px(3.84f),top+leftPosition.topMargin,px(3.84f),0);right.setGravity(Gravity.TOP);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-1,1);rp.leftMargin=px(8);desktop.addView(right,rp);
        previewTitle=desktopLabel(tr("桌面预览","Desktop preview"));
        previewTitle.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titlePosition=new LinearLayout.LayoutParams(-2,headerHeight);
        titlePosition.bottomMargin=headerGap;
        right.addView(previewTitle,titlePosition);
        previewHost=new SurfaceCorners.Frame(activity){private final SettingsFocusDrawable border=new SettingsFocusDrawable(unit,11.52f,Color.TRANSPARENT,false,0x35ffffff);@Override protected void dispatchDraw(Canvas canvas){super.dispatchDraw(canvas);border.setBounds(0,0,getWidth(),getHeight());border.draw(canvas);}};previewHost.setBackgroundDrawable(surface(0xff000000,0xff000000,0,11.52f));UiCompat.clipOutline(previewHost);right.addView(previewHost,new LinearLayout.LayoutParams(-1,-2));
        Drawable snapshot=HomeActivity.previewSnapshot();
        if(snapshot==null){Bitmap fallback=activity.entryBackdrop();if(fallback!=null)snapshot=new BitmapDrawable(activity.getResources(),fallback);}
        showPreviewPlaceholder(snapshot);
        previewFeedback=new PreviewFeedbackView(activity);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.topMargin=px(12);right.addView(previewFeedback,fp);
        updatePreviewInsets();
        saverError=muted("",12);saverError.setTextColor(UiPalette.TEXT);saverError.setVisibility(View.GONE);right.addView(saverError);
        desktopScroll.getViewTreeObserver().addOnGlobalLayoutListener(desktopGeometry);wireDesktop();activity.afterContentReady(()->{previewReady=true;if(wallControls!=null)wallControls.firstDrawReady();if(mediaResumed)showCurrentPreview();});activity.contentReady("desktop_settings",pageRoot);
    }
    private void switchEffects(boolean second){
        effectSecond=second;
        if(second)cancelAdjustment();
        if(homeEffects!=null)homeEffects.setVisibility(second?View.GONE:View.VISIBLE);
        if(secondEffects!=null)secondEffects.setVisibility(second?View.VISIBLE:View.GONE);
        if(effectsEntry!=null&&homeFade!=null)refreshFoldSummaries();
        wireDesktop();
        if(showing&&preview!=null&&effectsBody!=null&&effectsBody.hasFocus()){
            View focus=getCurrentFocus();
            if(focus!=null)showPreview(focus);
        }
    }
    private void buildWallpaper(){
        LinearLayout wallpaper=column();
        wallpaperBody.addView(wallpaper,new LinearLayout.LayoutParams(-1,-2));
        wallControls=new DesktopWallpaperControls(activity,wallpaper,mediaImport,weatherEditor,this::showWallpaperPreview,this::wallpaperControlsChanged);
        wallControls.library().onMulti(()->openRotation(false));
    }
    private void buildSaver(){
        saverControls=new ScreensaverDisplayControls(activity,saverGroup,mediaImport,this::showSaverPreview,()->{refreshFoldSummaries();wireDesktop();});
        if(saverControls.library()!=null)saverControls.library().onMulti(()->openRotation(true));
    }
    private void ensureWallpaper(){
        if(wallpaperBuilt)return;
        wallpaperBuilt=true;
        buildWallpaper();
        if(!creating&&pendingState!=null)wallControls.restore(pendingState);
        if(mediaResumed){
            wallControls.resume();
            if(previewReady)wallControls.firstDrawReady();
        }
        refreshControls();
    }
    private void ensureSaver(){
        if(saverBuilt)return;
        saverBuilt=true;
        buildSaver();
        if(!creating&&pendingState!=null)saverControls.restore(pendingState);
        refreshControls();
    }
    private void updatePreviewInsets(){
        boolean frosted=activity.frostedSettings();
        ViewGroup.LayoutParams title=previewTitle.getLayoutParams();
        int width=frosted?ViewGroup.LayoutParams.MATCH_PARENT:ViewGroup.LayoutParams.WRAP_CONTENT;
        if(title.width!=width){title.width=width;previewTitle.setLayoutParams(title);}
        int side=frosted?0:px(8),vertical=frosted?0:px(3);
        previewTitle.setPadding(side,0,side,0);
        previewFeedback.setPadding(side,vertical,side,vertical);
    }
    private View makeSectionTabs(){
        FrameLayout bar=new FrameLayout(activity);
        int hintWidth=px(SECTION_TAB_HINT_WIDTH);
        tabScroll=new HorizontalScrollView(activity){
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                if(changed)revealSection();
                updateTabHints();
            }
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                updateTabHints();
            }
        };
        tabScroll.setFocusable(false);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setHorizontalFadingEdgeEnabled(true);
        tabScroll.setFadingEdgeLength(hintWidth);
        tabScroll.setFillViewport(true);
        bar.addView(tabScroll,new FrameLayout.LayoutParams(-1,-1));
        SettingsTabBar strip=activity.settingsTabs();
        strip.setGravity(Gravity.CENTER_VERTICAL|Gravity.CENTER_HORIZONTAL);
        tabScroll.addView(strip,new FrameLayout.LayoutParams(-2,-1));
        Section[] sections=Section.values();
        for(Section category:sections){
            String tag="desktop-section-"+category.name().toLowerCase(Locale.ROOT);
            SettingsTabBar.Tab tab=filterTab(strip,tr(category.chineseTitle,category.englishTitle),tag,()->{
                strip.requestKeyFocus(sectionTabs.get(category),true);
                selectSection(category);
                revealSection();
            });
            tab.setSelected(category==section);
            tab.setOnFocusChangeListener((view,focused)->{if(focused){selectSection(category);revealSection();}});
            tab.setOnKeyListener((view,key,event)->{
                if(key!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
                if(event.getAction()==KeyEvent.ACTION_DOWN)enterSection(view);
                return true;
            });
            sectionTabs.put(category,tab);
        }
        for(int i=0;i<sections.length;i++){
            TextView tab=sectionTabs.get(sections[i]);
            tab.setNextFocusUpId(managementTab().getId());
            tab.setNextFocusLeftId(sectionTabs.get(sections[Math.max(0,i-1)]).getId());
            tab.setNextFocusRightId(sectionTabs.get(sections[Math.min(sections.length-1,i+1)]).getId());
        }
        moreLeft=center("‹",12);
        moreRight=center("›",12);
        androidx.core.view.ViewCompat.setImportantForAccessibility(moreLeft,androidx.core.view.ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO);
        androidx.core.view.ViewCompat.setImportantForAccessibility(moreRight,androidx.core.view.ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO);
        bar.addView(moreLeft,new FrameLayout.LayoutParams(hintWidth,-1,Gravity.LEFT));
        bar.addView(moreRight,new FrameLayout.LayoutParams(hintWidth,-1,Gravity.RIGHT));
        return bar;
    }

    private void updateTabHints(){
        if(moreLeft==null)return;
        moreLeft.setVisibility(tabScroll.canScrollHorizontally(-1)?View.VISIBLE:View.INVISIBLE);
        moreRight.setVisibility(tabScroll.canScrollHorizontally(1)?View.VISIBLE:View.INVISIBLE);
    }

    private void revealSection(){
        View tab=sectionTabs.get(section);
        int start=tabScroll.getScrollX(), width=tabScroll.getWidth();
        if(width==0)return;
        // Keep the selected label clear of the overlay arrows without adding space at either end.
        int hintWidth=px(SECTION_TAB_HINT_WIDTH);
        int clearLeft=Math.max(0,tab.getLeft()-hintWidth);
        int clearRight=Math.min(tabScroll.getChildAt(0).getWidth(),tab.getRight()+hintWidth);
        if(clearLeft<start)tabScroll.scrollTo(clearLeft,0);
        else if(clearRight>start+width)tabScroll.scrollTo(clearRight-width,0);
        updateTabHints();
    }

    private void selectSection(Section next){
        if(section==next)return;
        expandDetails(null,false);
        groups.get(section).setVisibility(View.GONE);
        sectionTabs.get(section).setSelected(false);
        section=next;
        holidays.home(section==Section.HOME&&openDetails==infoEntry);
        groups.get(section).setVisibility(View.VISIBLE);
        sectionTabs.get(section).setSelected(true);
        scrollY=0;
        desktopScroll.scrollTo(0,0);
        wireDesktop();
        if(showing)showCurrentPreview();
    }

    private void enterSection(View from){
        ArrayList<View[]> rows=new ArrayList<>();
        collectControls(groups.get(section),rows);
        if(!rows.isEmpty())nearest(from,rows.get(0),0).requestFocus();
    }

    private void openRotation(boolean saver){
        if(rotationPicker!=null||!saver&&wallControls.busy())return;
        DesktopMediaLibrary library=saver?saverControls.library():wallControls.library();
        LinearLayout left=(LinearLayout)desktopScroll.getParent();
        saverScene=saver;wallScene=!saver;
        rotationPicker=new MediaRotationPicker(activity,library,saver,new MediaRotationPicker.Host(){
            @Override public void preview(String id){
                if(saver){
                    ScreensaverSettings current=ScreensaverStore.get(activity).current();
                    if(current!=null)showSaverPreview(current.media(id),id);
                }else showWallpaperPreview(id,false,true,true,"");
            }
            @Override public void hintsChanged(){renderPreviewFeedback();}
            @Override public void close(boolean applied){closeRotation(applied);}
        });
        LinearLayout.LayoutParams position=new LinearLayout.LayoutParams(-1,0,1);
        position.setMargins(px(12.36f),px(6),px(12.36f),px(14.76f));
        left.addView(rotationPicker,position);
        desktopScroll.setVisibility(View.GONE);
        rotationPicker.begin();
    }
    private void closeRotation(boolean applied){
        MediaRotationPicker editor=rotationPicker;
        rotationPicker=null;
        editor.release();
        ((ViewGroup)editor.getParent()).removeView(editor);
        desktopScroll.setVisibility(View.VISIBLE);
        if(applied){
            if(editor.saver)saverControls.rotationApplied();else wallControls.rotationApplied();
        }else{
            (editor.saver?saverControls.library():wallControls.library()).focusMulti();
            if(editor.saver)saverControls.showPreview();else wallControls.showPreview();
        }
        wireDesktop();renderPreviewFeedback();
    }
    private void showCurrentPreview(){
        if(rotationPicker!=null){rotationPicker.restorePreview();return;}
        if(desktopScroll.hasFocus()){
            showPreview(getCurrentFocus());
            return;
        }
        previewFocus="";
        showPreview(null);
    }

    private void showPreviewPlaceholder(Drawable image){
        previewPlaceholder=new ImageView(activity){
            @Override protected void onMeasure(int w,int h){
                int width=MeasureSpec.getSize(w);
                setMeasuredDimension(width,Math.round(width*9f/16));
            }
        };
        previewPlaceholder.setScaleType(ImageView.ScaleType.FIT_XY);
        previewPlaceholder.setImageDrawable(image);
        previewHost.addView(previewPlaceholder,new FrameLayout.LayoutParams(-1,-2));
    }
    private void clearPreviewPlaceholder(){
        if(previewPlaceholder==null)return;
        previewPlaceholder.setImageDrawable(null);
        previewHost.removeView(previewPlaceholder);
        previewPlaceholder=null;
    }
    private void ensureDesktopPreview(){
        if(preview!=null||!previewReady)return;
        if(previewPlaceholder==null)showPreviewPlaceholder(HomeActivity.previewSnapshot());
        HomePreviewView created=new HomePreviewView(activity,chinese,fixedGreeting);
        preview=created;
        holidays.desktop(created);
        created.showSecondScreen(previewSecond);
        created.observeDockLayout(()->{adjustments.get(dockScale).maximum(created.maximumDockScale());refreshPinnedCount();});
        previewHost.addView(created,0,new FrameLayout.LayoutParams(-1,-2));
        created.sync.observe(this::renderPreviewFeedback);
        created.observeMessages(text->{if(preview==created&&!saverScene)previewNotice(text);});
        created.observePoster(()->{if(preview==created&&wallControls!=null)wallControls.refreshLibrary();});
        created.firstFrameReady(()->{if(preview==created)clearPreviewPlaceholder();});
    }
    private void resumeMediaPreview(){
        if(!mediaResumed||!previewReady)return;
        if(saverScene){
            if(saverPreview!=null)saverPreview.resume();
        }else{
            ensureDesktopPreview();
            preview.resume();
        }
    }
    private void ensureSaverPreview(){if(saverPreview!=null)return;saverPreview=new ScreensaverPreviewView(activity,this::previewNotice,()->saverControls.refreshLibrary());saverPreview.sync.observe(this::renderPreviewFeedback);saverPreview.setVisibility(View.GONE);previewHost.addView(saverPreview,new FrameLayout.LayoutParams(-1,-2));}
    private void releaseDesktopPreview(){
        clearPreviewPlaceholder();
        HomePreviewView previous=preview;
        if(previous==null)return;
        holidays.desktop(null);
        preview=null;
        previous.destroy();
        previewHost.removeView(previous);
    }
    private void releaseSaverPreview(){
        ScreensaverPreviewView previous=saverPreview;
        if(previous==null)return;
        saverPreview=null;
        previous.destroy();
        previewHost.removeView(previous);
    }
    private final Runnable releaseStoppedPreviews=()->{
        if(mediaResumed)return;
        releaseDesktopPreview();
        releaseSaverPreview();
    };
    private SeekBar wallpaperControl(LinearLayout parent,boolean second,String property){
        boolean fade="fade".equals(property),brightness="brightness".equals(property);
        return rangeControl(parent,second,property,fade?tr("淡入时间","Fade in"):brightness?tr("亮度","Brightness"):tr("模糊度","Blur"),brightness?20:0,fade?1600:100,fade?100:5,fade?100:1,false);
    }
    private SeekBar appearanceControl(LinearLayout parent,String key,String caption,int minimum,int maximum,int step){return rangeControl(parent,false,key,caption,minimum,maximum,step,1,true);}
    private SeekBar rangeControl(LinearLayout parent,boolean second,String property,String caption,int minimum,int maximum,int step,int scale,boolean appearance){
        boolean fade="fade".equals(property);int increment=step/scale;
        LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);line.setClipChildren(false);line.setClipToPadding(false);line.setPadding(px(9.6f),0,px(9.6f),0);parent.addView(line,new LinearLayout.LayoutParams(-1,px(42)));
        LinearLayout captionBox=column();captionBox.setGravity(Gravity.CENTER_VERTICAL);TextView name=label(caption,13);name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,12.48f*unit);name.setSingleLine(true);captionBox.addView(name,new LinearLayout.LayoutParams(-1,-2));line.addView(captionBox,new LinearLayout.LayoutParams(0,-1,1));
        // Extra space lets the lens swell past either endpoint. Native SeekBar input and
        // the non-glass thumb keep their original centres and travel.
        int inset=px(9),padding=QuickControlSliderGlass.paddingForThumb(inset),extra=padding-inset;
        SeekBar slider=new SeekBar(activity){
            final QuickControlSliderGlass glass=new QuickControlSliderGlass(inset/14f);
            @Override public boolean dispatchKeyEvent(KeyEvent event){
                glass.key(this,event);
                return super.dispatchKeyEvent(event);
            }
            @Override public boolean onTouchEvent(MotionEvent event){
                glass.touch(this,event);
                return super.onTouchEvent(event);
            }
            @Override protected void onDetachedFromWindow(){glass.reset();super.onDetachedFromWindow();}
            @Override protected void onFocusChanged(boolean focused,int direction,Rect previous){
                super.onFocusChanged(focused,direction,previous);
                if(!focused&&glass!=null)glass.reset();
            }
            @Override protected synchronized void onDraw(Canvas canvas){
                if(!GlassStyle.liquidActive()){super.onDraw(canvas);return;}
                int save=canvas.save();
                if(android.os.Build.VERSION.SDK_INT>=17&&getLayoutDirection()==View.LAYOUT_DIRECTION_RTL){canvas.translate(getWidth(),0);canvas.scale(-1,1);}
                glass.draw(canvas,getWidth(),getHeight(),getMax()==0?0:getProgress()/(float)getMax(),
                        hasFocus()&&hasWindowFocus()?Color.BLACK:Color.WHITE,isEnabled());
                canvas.restoreToCount(save);
            }
            @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused)glass.reset();WallpaperAdjustment adjustment=adjustments.get(this);if(adjustment!=null){SettingsFocusMotion.row(adjustment.line,focused&&hasFocus());adjustment.style();}}};slider.setId(androidx.core.view.ViewCompat.generateViewId());slider.setTag(appearance?"appearance-"+property:(second?"second":"home")+"-wallpaper-"+property);slider.setMax((maximum-minimum)/scale);slider.setKeyProgressIncrement(increment);slider.setFocusable(true);slider.setFocusableInTouchMode(true);
        slider.setContentDescription((second?tr("第二屏应用","Second-screen apps"):tr("首页应用","Home apps"))+"  "+caption);slider.setBackgroundDrawable(ControlStyle.action(unit,9,Color.TRANSPARENT,0));
        GradientDrawable track=new GradientDrawable();track.setColor(0x33ffffff);track.setCornerRadius(px(2));track.setSize(px(1),px(4));
        GradientDrawable progress=new GradientDrawable();progress.setColor(UiPalette.SLIDER_PROGRESS);progress.setCornerRadius(px(2));progress.setSize(px(1),px(4));
        LayerDrawable rail=new LayerDrawable(new Drawable[]{track,new ClipDrawable(progress,Gravity.START,ClipDrawable.HORIZONTAL)}){
            @Override protected void onBoundsChange(Rect bounds){int top=bounds.centerY()-px(2);super.onBoundsChange(new Rect(bounds.left,top,bounds.right,top+px(4)));}
        };rail.setId(0,android.R.id.background);rail.setId(1,android.R.id.progress);slider.setProgressDrawable(rail);
        GradientDrawable thumb=new GradientDrawable();thumb.setColor(Color.WHITE);thumb.setCornerRadius(px(9));thumb.setSize(px(18),px(18));slider.setThumb(thumb);slider.setThumbOffset(inset);slider.setPadding(padding,0,padding,0);if(android.os.Build.VERSION.SDK_INT>=21)slider.setSplitTrack(false);
        LinearLayout.LayoutParams sliderSize=new LinearLayout.LayoutParams(px(86.4f)+2*extra,-1);
        sliderSize.leftMargin=sliderSize.rightMargin=-extra;
        line.addView(slider,sliderSize);TextView value=muted(fade?"1.0s":minimum+"%",13);value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,10.08f*unit);value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(px(30.72f),-1);vp.leftMargin=px(6.24f);line.addView(value,vp);
        line.setBackgroundDrawable(new SettingsFocusDrawable(unit,12,Color.TRANSPARENT,true));slider.setBackgroundColor(Color.TRANSPARENT);
        WallpaperAdjustment adjustment=new WallpaperAdjustment(slider,line,name,value,track,progress,thumb,second,property,caption,minimum,maximum,scale,step,appearance);
        adjustments.put(slider,adjustment);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int amount,boolean fromUser){int actual=minimum+amount*scale;if(fromUser){adjustment.begin();adjustment.preview(minimum+Math.round((actual-minimum)/(float)step)*step);}else adjustment.describe(actual);}
            public void onStartTrackingTouch(SeekBar bar){bar.requestFocus();showPreview(bar);adjustment.begin();}
            public void onStopTrackingTouch(SeekBar bar){adjustment.commit();}
        });
        slider.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_CANCEL)adjustment.cancel();return false;});
        slider.setOnKeyListener((v,key,event)->{
            boolean confirm=key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER;
            if(confirm){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){if(adjustment.draft.editing())adjustment.commit();else adjustment.begin();}if(event.getAction()==KeyEvent.ACTION_UP)KeyFeedback.confirm(activity);return true;}
            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
                if(event.getAction()==KeyEvent.ACTION_DOWN){adjustment.begin();int before=adjustment.draft.value();adjustment.draft.move(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1,event.getRepeatCount()>0?event.getEventTime()-event.getDownTime():0);if(before!=adjustment.draft.value()){adjustment.preview(adjustment.draft.value());KeyFeedback.moved(activity);}}return true;
            }
            if(adjustment.draft.editing()&&(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN)){if(event.getAction()==KeyEvent.ACTION_DOWN)return !adjustment.commit();return true;}return false;
        });return slider;
    }
    private final class WallpaperAdjustment {
        final SeekBar slider;final LinearLayout line;final TextView name,value;final GradientDrawable track,progress,thumb;
        final boolean second,appearance;final String property,caption;final int minimum,scale;final SettingsRangeDraft draft;
        int maximum;
        WallpaperAdjustment(SeekBar slider,LinearLayout line,TextView name,TextView value,GradientDrawable track,GradientDrawable progress,GradientDrawable thumb,boolean second,String property,String caption,int minimum,int maximum,int scale,int step,boolean appearance){
            this.slider=slider;this.line=line;this.name=name;this.value=value;this.track=track;this.progress=progress;this.thumb=thumb;this.second=second;this.appearance=appearance;this.property=property;this.caption=caption;this.minimum=minimum;this.maximum=maximum;this.scale=scale;draft=new SettingsRangeDraft(minimum,maximum,step);
        }
        int committed(){if(appearance)return desktopStore.appearance(property);return "blur".equals(property)?(second?desktopStore.secondWallpaperBlur():desktopStore.homeWallpaperBlur()):"brightness".equals(property)?(second?desktopStore.secondWallpaperBrightness():desktopStore.homeWallpaperBrightness()):(second?desktopStore.secondWallpaperFade():desktopStore.homeWallpaperFade());}
        boolean saving;
        void begin(){if(saving||activeAdjustment==this&&draft.editing())return;cancelAdjustment();showPreview(slider);draft.begin(Math.min(committed(),maximum));activeAdjustment=this;saveError="";render(draft.value());renderPreviewFeedback();}
        void preview(int candidate){draft.preview(candidate);render(draft.value());if(preview!=null){if(appearance)preview.previewAppearance(property,draft.value());else preview.previewEffect(second,property,draft.value());}renderPreviewFeedback();}
        void maximum(int limit){if(maximum==limit)return;maximum=limit;int before=draft.value();draft.maximum(limit);slider.setMax((limit-minimum)/scale);render(draft.editing()?draft.value():committed());if(draft.editing()&&before!=draft.value()&&preview!=null)preview.previewAppearance(property,draft.value());}
        void render(int current){current=Math.max(minimum,Math.min(maximum,current));slider.setProgress((current-minimum)/scale);describe(current);style();}
        void describe(int current){String text="fade".equals(property)?String.format(java.util.Locale.ROOT,"%.1fs",current/1000f):current+"%";value.setText(text);slider.setContentDescription((appearance?"":(second?tr("第二屏背景","Second-screen background"):tr("首页背景","Home background"))+"  ")+caption+"  "+text+"  "+(draft.editing()?tr("左右调整  确定保存  上下保存并切换  返回取消","Left/right to adjust, OK to save, up/down to save and move, Back to cancel"):tr("左右调整","Left/right to adjust")));}
        boolean commit(){
            if(activeAdjustment!=this||!draft.editing())return true;int candidate=draft.value(),original=draft.original();
            draft.commit();activeAdjustment=null;saveError="";
            if(candidate==original){finishSave(candidate);return true;}
            saving=true;activity.saveSetting(()->{if(appearance)desktopStore.saveAppearance(property,candidate);else desktopStore.saveWallpaperEffect(second,property,candidate,original);},error->{saving=false;if(error.isEmpty()){finishSave(candidate);success(tr("外观设置已保存","Appearance saved"));}else{if(activeAdjustment==null&&preview!=null){if(appearance)preview.clearAppearancePreview(property);else preview.clearEffectPreview();}render(committed());previewSaveFailed(error);}});
            render(candidate);renderPreviewFeedback();return true;
        }
        private void finishSave(int candidate){if(activeAdjustment==null&&preview!=null){if(appearance)preview.clearAppearancePreview(property);else preview.clearEffectPreview();if("fade".equals(property))preview.fadeIn(candidate);}render(candidate);renderPreviewFeedback();}

        void cancel(){if(activeAdjustment!=this||!draft.editing())return;draft.cancel();activeAdjustment=null;saveError="";if(preview!=null){if(appearance)preview.clearAppearancePreview(property);else preview.clearEffectPreview();}render(committed());renderPreviewFeedback();}
        void focus(boolean focused){if(!focused)cancel();line.setActivated(focused);SettingsFocusMotion.row(line,focused);style();}
        void style(){boolean focused=slider.hasFocus()&&slider.hasWindowFocus(),editing=focused&&draft.editing();name.setTextColor(focused?UiPalette.INK:UiPalette.TEXT);value.setTextColor(focused?UiPalette.INK_SECONDARY:UiPalette.SECONDARY);track.setColor(focused?0x26000000:0x33ffffff);progress.setColor(focused?UiPalette.SLIDER_PROGRESS_FOCUSED:UiPalette.SLIDER_PROGRESS);thumb.setColor(Color.WHITE);thumb.setStroke(px(editing?1.5f:.5f),editing?0x40007aff:focused?0x26000000:0x14000000);}
    }
    private void cancelAdjustment(){if(activeAdjustment!=null)activeAdjustment.cancel();}
    private DisplayAppearanceChoice appearanceChoice(LinearLayout parent,String key,String title,String[] values,String[] names){DisplayAppearanceChoice choice=new DisplayAppearanceChoice(activity,desktopStore,key,title,values,names,new DisplayAppearanceChoice.Preview(){public void value(String property,Object value){if(preview!=null)preview.previewAppearance(property,value);}public void clear(String property){if(preview!=null)preview.clearAppearancePreview(property);}},this::wireDesktop);if("dock-limit".equals(key)||"second-grid-limit".equals(key))choice.twoColumns();choice.quickAdjust();appearanceChoices.add(choice);parent.addView(choice,new LinearLayout.LayoutParams(-1,-2));return choice;}
    private DisplayAppearanceChoice appearanceChoice(LinearLayout parent,String key,String title,String[] values,String[] names,DisplayAppearanceChoice.Access access){DisplayAppearanceChoice choice=new DisplayAppearanceChoice(activity,key,title,values,names,access,false,new DisplayAppearanceChoice.Preview(){public void value(String property,Object value){if(preview!=null)preview.previewAppearance(property,value);}public void clear(String property){if(preview!=null)preview.clearAppearancePreview(property);}},this::wireDesktop).quickAdjust();appearanceChoices.add(choice);parent.addView(choice,new LinearLayout.LayoutParams(-1,-2));return choice;}
    private void refreshHomeInfo(){
        if(homeInfoGroup==null)return;
        WallpaperStore walls=WallpaperStore.get(activity);
        String[] options=desktopStore.homeInfoOptions(walls.dailyMovieSelected());
        if(homeInfoChoice!=null&&Arrays.equals(options,homeInfoOptions)){
            homeInfoChoice.refreshConfirmed();
            return;
        }
        boolean focused=homeInfoChoice!=null&&homeInfoChoice.hasFocus();
        if(homeInfoChoice!=null){
            homeInfoChoice.cancel(false);
            appearanceChoices.remove(homeInfoChoice);
            homeInfoGroup.removeView(homeInfoChoice);
        }
        homeInfoOptions=options;
        homeInfoChoice=appearanceChoice(homeInfoGroup,"home-info",tr("桌面信息","Desktop info"),options,DesktopSettingsStore.homeInfoLabels(options,chinese),
            new DisplayAppearanceChoice.Access(){
                public String read(){return desktopStore.homeInfo(WallpaperStore.get(activity).dailyMovieSelected());}
                public void save(String value)throws java.io.IOException{desktopStore.saveHomeInfo(value);}
            });
        if(focused)homeInfoChoice.focusTrigger();
    }
    private boolean checked(String key){switch(key){case DesktopSettingsStore.TOP_SHELF:return desktopStore.topShelf();case "time":return desktopStore.showTime();case "date":return desktopStore.showDate();case "seconds":return desktopStore.showSeconds();case "lunar-date":return desktopStore.showLunarDate();case DailyQuote.HOME:return desktopStore.showHomeQuote();case "weather":return weatherStore.enabled();case "home-apps":return desktopStore.showHomeApps();case "dock-background":return desktopStore.showDockBackground();case "all-apps-names":return desktopStore.showAllAppsNames();case "hide-home-apps-on-second-screen":return desktopStore.hideHomeAppsOnSecondScreen();case "recent-apps":return desktopStore.recentApps();case "dock-magnify":return desktopStore.dockMagnify();case DesktopSettingsStore.SECOND_FOLLOW_HOME:return desktopStore.secondFollowHome();default:return false;}}
    private DesktopSettingsRow choice(LinearLayout parent,String key,String title){return choice(parent,key,title,"");}
    private DesktopSettingsRow choice(LinearLayout parent,String key,String title,String hint){DesktopSettingsRow b=setting(title,"","display-"+key);b.displayStyle();if(!hint.isEmpty())b.compactDescription(hint);b.checked(false);b.setOnClickListener(v->{showPreview(v);saveError="";boolean value=!b.checked();try{switch(key){case DesktopSettingsStore.TOP_SHELF:desktopStore.savePhoneValue(key,value);break;case "time":desktopStore.showTime(value);break;case "date":desktopStore.showDate(value);break;case "seconds":desktopStore.showSeconds(value);break;case "lunar-date":desktopStore.showLunarDate(value);activity.weatherSettingsChanged();PhoneSettingsSession.get(activity).configurationChanged();break;case DailyQuote.HOME:desktopStore.savePhoneValue(key,value);PhoneSettingsSession.get(activity).configurationChanged();break;case "weather":weatherStore.enabled(value);activity.weatherSettingsChanged();PhoneSettingsSession.get(activity).configurationChanged();break;case "home-apps":desktopStore.showHomeApps(value);break;case "dock-background":desktopStore.showDockBackground(value);break;case "all-apps-names":desktopStore.showAllAppsNames(value);break;case "hide-home-apps-on-second-screen":case "recent-apps":desktopStore.savePhoneValue(key,value);PhoneSettingsSession.get(activity).configurationChanged();break;case DesktopSettingsStore.SECOND_FOLLOW_HOME:desktopStore.savePhoneValue(key,value);PhoneSettingsSession.get(activity).configurationChanged();break;case "dock-magnify":desktopStore.saveAppearance(key,value);break;}}catch(java.io.IOException error){previewSaveFailed(error.getMessage());}refreshControls();});choices.put(key,b);activity.addSetting(parent,b);return b;}
    private void collectControls(View view,List<View[]> rows){
        if(view.getVisibility()!=View.VISIBLE)return;
        if(view instanceof DisplayAppearanceChoice){
            rows.addAll(((DisplayAppearanceChoice)view).navigation());
            return;
        }
        if(view.isFocusable()&&view.isEnabled()){
            rows.add(new View[]{view});
            return;
        }
        if(view instanceof LinearLayout&&((LinearLayout)view).getOrientation()==LinearLayout.HORIZONTAL){
            ArrayList<View> segment=new ArrayList<>();
            LinearLayout line=(LinearLayout)view;
            for(int i=0;i<line.getChildCount();i++)collectHorizontalControl(line.getChildAt(i),segment);
            if(segment.size()>1){
                rows.add(segment.toArray(new View[0]));
                return;
            }
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)collectControls(group.getChildAt(i),rows);
        }
    }
    private void collectHorizontalControl(View view,List<View> segment){
        if(view.getVisibility()!=View.VISIBLE)return;
        if(view.isFocusable()&&view.isEnabled()){
            segment.add(view);
        }else if(view instanceof SettingsTabBar){
            // The capsule groups the tabs visually while their focus stays in the parent row.
            SettingsTabBar tabs=(SettingsTabBar)view;
            for(int i=0;i<tabs.getChildCount();i++)collectHorizontalControl(tabs.getChildAt(i),segment);
        }
    }
    private void wireDesktop(){
        if(desktopScroll==null||desktopNavigation!=null)return;
        desktopNavigation=androidx.core.view.OneShotPreDrawListener.add(desktopScroll,()->{desktopNavigation=null;updateDesktopNavigation();});
    }
    private void wallpaperControlsChanged(){
        refreshFoldSummaries();
        refreshHomeInfo();
        wireDesktop();
        syncHomeFade();
    }
    private void syncHomeFade(){
        if(homeFadeRow==null&&secondFadeRow==null)return;
        boolean visible=wallControls!=null?wallControls.fadeVisible():storedWallpaperFadeVisible();
        if(homeFadeRow!=null)homeFadeRow.setVisibility(visible?View.VISIBLE:View.GONE);
        if(secondFadeRow!=null)secondFadeRow.setVisibility(visible?View.VISIBLE:View.GONE);
        if(!visible&&homeFade!=null&&homeFade.hasFocus()){
            View target=homeBlur!=null&&homeBlur.isShown()?homeBlur:homeBrightness;
            if(target!=null&&target.isShown())target.requestFocusFromTouch();
        }
        if(!visible&&secondFade!=null&&secondFade.hasFocus()){
            View target=secondBlur!=null&&secondBlur.isShown()?secondBlur:secondBrightness;
            if(target!=null&&target.isShown())target.requestFocusFromTouch();
        }
    }
    private boolean storedWallpaperFadeVisible(){
        WallpaperCatalog state=WallpaperStore.get(activity).snapshot();
        boolean weather=state.weather&&WeatherWallpaperMode.supported(activity);
        return !weather&&(WallpaperCatalog.DAILY.equals(state.current)||state.rotating);
    }
    private void updateDesktopNavigation(){
        ArrayList<View[]> rows=new ArrayList<>();collectControls(groups.get(section),rows);
        for(View[] row:rows)for(View view:row)if(view.getId()==View.NO_ID)view.setId(androidx.core.view.ViewCompat.generateViewId());
        for(int r=0;r<rows.size();r++)for(int c=0;c<rows.get(r).length;c++){View v=rows.get(r)[c];if(wiredFocus.add(v)){View.OnFocusChangeListener original=v.getOnFocusChangeListener();v.setOnFocusChangeListener((view,focused)->{if(original!=null)original.onFocusChange(view,focused);WallpaperAdjustment adjustment=adjustments.get(view);if(adjustment!=null)adjustment.focus(focused);if(focused)showPreview(view);else if(view==choices.get(DesktopSettingsStore.TOP_SHELF))renderPreviewFeedback();if(preview!=null&&view==dockMagnification)preview.demoDock(focused);});}v.setNextFocusLeftId(rows.get(r)[Math.max(0,c-1)].getId());v.setNextFocusRightId(rows.get(r)[Math.min(rows.get(r).length-1,c+1)].getId());v.setNextFocusUpId(r==0?sectionTabs.get(section).getId():nearest(v,rows.get(r-1),c).getId());v.setNextFocusDownId(r==rows.size()-1?v.getId():nearest(v,rows.get(r+1),c).getId());}
        renderPreviewFeedback();
    }
    private View nearest(View from,View[] row,int fallback){
        // Enter a choice row at its saved value so vertical navigation does not preview a different one.
        for(View option:row){
            Object tag=option.getTag();
            if(!option.isSelected()||!(tag instanceof String))continue;
            String name=(String)tag;
            if(name.startsWith("appearance-")||name.contains("-library-type-"))return option;
        }
        if(from.getWidth()==0)return row[Math.min(fallback,row.length-1)];int[] location=new int[2];from.getLocationOnScreen(location);float x=location[0]+from.getWidth()/2f,best=Float.MAX_VALUE;View target=row[Math.min(fallback,row.length-1)];for(View option:row){if(option.getWidth()==0)continue;option.getLocationOnScreen(location);float distance=Math.abs(location[0]+option.getWidth()/2f-x);if(distance<best){best=distance;target=option;}}return target;
    }
    private boolean isDescendant(View child,View parent){
        for(View current=child;current!=null;current=current.getParent() instanceof View?(View)current.getParent():null)if(current==parent)return true;
        return false;
    }
    private void showPreview(View control){
        if(control!=null&&control.getTag() instanceof String)previewFocus=(String)control.getTag();
        if(wallControls!=null&&wallControls.contains(control)){if(preview!=null)preview.topShelfDemo(false);wallScene=true;saverScene=false;wallControls.showPreview();return;}
        if(wallScene){wallScene=false;if(preview!=null)preview.clearBackgroundPreview();}
        if(saverControls!=null&&saverControls.contains(control)){saverScene=true;saverControls.showPreview();renderPreviewFeedback();return;}
        weatherEditor.wallpaperPreview(WallpaperStore.get(activity).snapshot().weather||weatherStore.enabled());saverScene=false;releaseSaverPreview();saverError.setVisibility(View.GONE);resumeMediaPreview();
        String tag=control!=null&&control.getTag() instanceof String?(String)control.getTag():"";
        boolean effectControl=effectsBody!=null&&control!=null&&isDescendant(control,effectsBody);
        boolean second=effectControl?effectSecond
                :control==choices.get(DesktopSettingsStore.SECOND_FOLLOW_HOME)||control==choices.get("all-apps-names")||control==choices.get("hide-home-apps-on-second-screen")||control==choices.get("recent-apps")||control==secondBlur||control==secondBrightness||control==secondFade
                ||tag.startsWith("appearance-second-grid-limit")||tag.startsWith("appearance-second-icon-shape")||tag.startsWith("appearance-second-app-focus-style");
        if(preview==null)return;preview.topShelfDemo(control==choices.get(DesktopSettingsStore.TOP_SHELF));if(previewSecond==second){previewTitle.setText(second?tr("第二屏预览","Second-screen preview"):tr("桌面预览","Desktop preview"));renderPreviewFeedback();return;}
        previewSecond=second;
        previewTitle.setText(second?tr("第二屏预览","Second-screen preview"):tr("桌面预览","Desktop preview"));
        preview.showSecondScreen(second);renderPreviewFeedback();
    }
    private void showWallpaperPreview(String id,boolean weather,boolean dayNight,boolean muted,String error){
        if(!wallScene||!previewReady||!mediaResumed)return;View focus=getCurrentFocus();if(desktopScroll.hasFocus()&&!wallControls.contains(focus))return;
        releaseSaverPreview();previewSecond=false;ensureDesktopPreview();weatherEditor.wallpaperPreview(weather||weatherStore.enabled());previewTitle.setText(tr("桌面预览","Desktop preview"));preview.showSecondScreen(false);preview.previewBackground(id,weather,dayNight,muted);resumeMediaPreview();previewNotice(error);renderPreviewFeedback();
    }
    private void showSaverPreview(ScreensaverSettings settings,String candidate){
        if(!saverScene||previewHost==null)return;View focus=getCurrentFocus();if(desktopScroll.hasFocus()&&!saverControls.contains(focus))return;
        ensureSaverPreview();releaseDesktopPreview();
        weatherEditor.wallpaperPreview(settings.showWeather||ScreensaverSettings.FOLLOW.equals(settings.mode)&&WallpaperStore.get(activity).snapshot().weather);
        previewTitle.setText(tr("屏保预览","Screensaver preview"));saverPreview.setVisibility(View.VISIBLE);saverPreview.show(settings,candidate);resumeMediaPreview();renderPreviewFeedback();
    }
    private void previewNotice(String text){if(saverError!=null){saverError.setText(text);saverError.setVisibility(View.GONE);}renderPreviewFeedback();}
    private void previewSaveFailed(String text){saveError=text;error(text);renderPreviewFeedback();}
    private void renderPreviewFeedback(){
        if(previewFeedback==null)return;
        PreviewSyncState state=saverScene?(saverPreview==null?null:saverPreview.sync):(preview==null?null:preview.sync);
        if(state==null)return;
        String error=saveError;
        if(error.isEmpty()&&wallScene&&wallControls!=null)error=wallControls.error();
        if(error.isEmpty()&&saverScene&&saverControls!=null)error=saverControls.error();
        if(error.isEmpty())for(DisplayAppearanceChoice choice:appearanceChoices)if(choice.hasFocus()&&!choice.error().isEmpty()){error=choice.error();break;}
        if(error.isEmpty())error=state.error();
        boolean busy=wallScene&&wallControls!=null&&wallControls.busy();
        boolean draft=activeAdjustment!=null||wallScene&&wallControls.drafting()||saverScene&&saverControls.drafting();
        for(DisplayAppearanceChoice choice:appearanceChoices)draft|=choice.drafting();
        boolean visual=!previewFocus.startsWith("appearance-saver-wait")&&!previewFocus.equals("saver-double-ok");
        String hint=previewHint();
        if(draft&&!busy)hint=tr("未保存  确定保存  返回取消","Not saved  OK to save  Back to cancel");
        if(activeAdjustment!=null)hint=tr("未保存  左右调整  确定保存  上下保存并切换  返回取消","Not saved  Left/right to adjust  OK to save  Up/down to save and move  Back to cancel");
        if(rotationPicker!=null){hint=rotationPicker.hint();draft=true;}
        if(busy)hint=wallControls.loadingMessage();
        if(!error.isEmpty())hint=error;
        PreviewSyncState.Status phase=!error.isEmpty()?PreviewSyncState.Status.FAILED:busy?PreviewSyncState.Status.SYNCING:state.status();
        previewFeedback.render(hint,phase,mediaResumed&&visual&&(!draft||busy||!error.isEmpty()),busy?tr("获取中","Loading"):null);
        DesktopSettingsRow shelf=choices.get(DesktopSettingsStore.TOP_SHELF);
        String support=shelf!=null&&shelf.hasFocus()
                ?tr("当前支持读取  ","Supported apps  ")+android.text.TextUtils.join(chinese?"、":", ",TopShelfContent.supportedApps(chinese)):"";
        previewFeedback.supportingText(support);
    }
    private String previewHint(){
        String tag=previewFocus;
        if(section==Section.HOME&&holidays.expanded()&&tag.startsWith("holiday-"))return holidays.hint();
        if("appearance-effect-scope".equals(tag))return tr("左右切换  确定展开选项","Left/right to switch  OK to open options");
        if("appearance-layout".equals(tag))return tr("左右切换  确定展开选项","Left/right to switch  OK to open options");
        for(DisplayAppearanceChoice choice:appearanceChoices)if(choice.quickFocused())
            return tr("左右切换  确定展开选项","Left/right to switch  OK to open options");
        if(tag.equals("wall-daily-details"))return tr("查看图片信息，也可手动刷新今日壁纸。","View image details or manually refresh today's wallpaper.");
        if(tag.startsWith("appearance-saver-wait"))return tr("无操作达到此时间后进入屏保。","Starts the screensaver after this idle time.");
        if(tag.equals("saver-double-ok"))return tr("长按返回键进入屏保。","Long-press Back to start the screensaver.");
        if(tag.equals("saver-fade"))return tr("调整屏保图片切换时的淡入时间。","Adjust the fade-in duration when screensaver images change.");
        if(tag.startsWith("saver-")||tag.startsWith("appearance-saver-content"))return tr("设置闲置时显示的画面。","Choose what appears while the TV is idle.");
        if(tag.contains("wallpaper-blur"))return tr("调整背景模糊程度，预览随之更新。","Adjust background blur and view the result.");
        if(tag.contains("wallpaper-brightness"))return tr("调整背景亮度，文字与应用保持清晰。","Adjust background brightness while keeping text and apps clear.");
        if(tag.contains("wallpaper-fade"))return tr("调整桌面淡入时间。","Adjust the desktop fade-in duration.");
        if(tag.contains("home-blur-mode"))return tr("选择背景的模糊方式。","Choose how the background is blurred.");
        if(tag.equals("display-"+DesktopSettingsStore.TOP_SHELF))return tr("选中支持的首页应用时，内容封面覆盖首屏壁纸。","Show content as the wallpaper when a supported home app is focused.");
        if(tag.equals("display-"+DailyQuote.HOME))return tr("在首屏显示每日格言，与影片信息二选一。","Show the daily quote on Home; use it instead of movie information.");
        if(tag.equals("display-"+DesktopSettingsStore.SECOND_FOLLOW_HOME))return tr("第二屏与首屏使用相同的列数、图标外形、Dock 大小和聚焦放大。","Use the Home screen's columns, icon shape, Dock size and focus magnification on the second screen.");
        if(tag.equals("display-hide-home-apps-on-second-screen")||tag.equals("display-recent-apps"))return tr("调整第二屏的应用显示与排序。","Adjust apps and sorting on the second screen.");
        if(tag.startsWith("appearance-second-grid-limit"))return tr("关闭图标布局静态跟随主屏后，单独设置图标显示列数。","Set the icon column count when Follow Home icon layout is off.");
        if(tag.startsWith("appearance-second-icon-shape"))return tr("关闭图标布局静态跟随主屏后，单独设置图标外形。","Set the icon shape when Follow Home icon layout is off.");
        if(tag.startsWith("appearance-second-app-focus-style"))return tr("单独设置第二屏聚焦应用的样式。","Set the focus style for apps on the second screen.");
        if(tag.startsWith("appearance-"+GlassStyle.KEY))return tr("应用于菜单栏、顶部按钮和弹窗。","Applies to the Dock, top buttons, and dialogs.");
        if(tag.startsWith("appearance-wall-")||tag.startsWith("wall-"))return tr("选择桌面背景的来源与更新方式。","Choose the desktop background and update mode.");
        if(tag.startsWith("appearance-dock")||tag.startsWith("display-dock")||tag.startsWith("dock-"))return tr("调整 Dock 的大小、外观与应用显示。","Adjust Dock size, appearance and displayed apps.");
        if(tag.startsWith("appearance-icon"))return tr("调整应用图标的大小与外形。","Adjust app icon size and shape.");
        if(tag.equals("greeting"))return tr("设置桌面问候语与头像。","Set the desktop greeting and avatar.");
        return tr("调整左侧设置，查看右侧预览效果。","Adjust the settings and view the preview.");
    }
    private void refreshControls(){
        holidays.refresh();
        updatePreviewInsets();
        for(WallpaperAdjustment adjustment:adjustments.values())if(!adjustment.draft.editing())adjustment.render(adjustment.committed());
        for(Map.Entry<String,DesktopSettingsRow> entry:choices.entrySet())entry.getValue().checked(checked(entry.getKey()));
        boolean showHomeApps=desktopStore.showHomeApps();
        if(homeAppsOptions!=null){
            if(!showHomeApps&&homeAppsOptions.findFocus()!=null){
                DesktopSettingsRow showHomeAppsRow=choices.get("home-apps");
                if(showHomeAppsRow!=null)showHomeAppsRow.requestFocusFromTouch();
            }
            homeAppsOptions.setVisibility(showHomeApps?View.VISIBLE:View.GONE);
        }
        DesktopSettingsRow hideSecond=choices.get("hide-home-apps-on-second-screen");
        if(hideSecond!=null)hideSecond.available(showHomeApps);
        refreshHomeInfo();
        refreshWeatherRow();
        boolean weatherVisible=weatherStore.enabled();
        if(showing&&!wallScene&&!saverScene)weatherEditor.wallpaperPreview(WallpaperStore.get(activity).snapshot().weather||weatherVisible);
        weatherRow.setVisibility(weatherVisible?View.VISIBLE:View.GONE);
        if(!weatherVisible&&weatherRow.hasFocus())choices.get("weather").requestFocusFromTouch();
        for(DisplayAppearanceChoice choice:appearanceChoices)choice.refresh();
        if(blurMode!=null){
            boolean visible=desktopStore.homeWallpaperBlur()>0;
            if(!visible&&blurMode.hasFocus()&&homeBlur!=null)homeBlur.requestFocusFromTouch();
            blurMode.setVisibility(visible?View.VISIBLE:View.GONE);
        }
        boolean secondFollow=desktopStore.secondFollowHome();
        if(secondGridLimitChoice!=null)secondGridLimitChoice.setVisibility(secondFollow?View.GONE:View.VISIBLE);
        if(secondIconShapeChoice!=null)secondIconShapeChoice.setVisibility(secondFollow?View.GONE:View.VISIBLE);
        if(secondFollow&&secondGridLimitChoice!=null&&secondIconShapeChoice!=null&&(secondGridLimitChoice.findFocus()!=null||secondIconShapeChoice.findFocus()!=null))
            choices.get(DesktopSettingsStore.SECOND_FOLLOW_HOME).requestFocusFromTouch();
        if(dockMagnification!=null)((View)dockMagnification.getParent()).setVisibility(desktopStore.dockMagnify()?View.VISIBLE:View.GONE);
        try{homeButtonRow.value((new HomeButtonStore(this).read().ids.size()+1)+tr(" 个按钮"," buttons"));}catch(java.io.IOException error){homeButtonRow.value(tr("读取失败","Read failed"));}
        refreshPinnedCount();
        if(wallControls!=null)wallControls.refresh();
        syncHomeFade();
        refreshFoldSummaries();
        wireDesktop();
        String text=desktopStore.greetingText(fixedGreeting?tr("欢迎回家","Welcome home"):"");greeting.value(!desktopStore.greetingEnabled()?(desktopStore.avatarEnabled()?tr("仅头像","Avatar only"):tr("已关闭","Off")):text.isEmpty()?tr("跟随时间","By time"):text);
        if(showing){if(rotationPicker!=null)rotationPicker.restorePreview();else if(wallScene)wallControls.showPreview();else if(saverScene)saverControls.showPreview();else if(preview!=null)preview.refresh();}renderPreviewFeedback();
    }
    private void refreshWeatherRow(){
        if(weatherRow==null)return;
        WeatherData data=weatherStore.cached(chinese);
        String place=weatherStore.automatic()||"xiaomi".equals(weatherStore.provider())?data==null?tr("自动定位","Automatic"):data.city:weatherStore.city();
        String service=weatherStore.provider().equals("auto")?tr("自动切换","Automatic fallback"):WeatherClient.providerName(weatherStore.provider());
        weatherRow.value(place.isEmpty()?service:place+"  "+service);
    }
    private void refreshFoldSummaries(){
        if(infoEntry==null||homeButtonRow==null||addDockRow==null)return;
        ArrayList<String> info=new ArrayList<>();
        if(desktopStore.greetingEnabled()||desktopStore.avatarEnabled())info.add(tr("问候","Greeting"));
        if(desktopStore.showTime())info.add(tr("时间","Time"));
        if(desktopStore.showDate())info.add(tr("日期","Date"));
        if(desktopStore.showLunarDate())info.add(tr("农历","Lunar"));
        if(weatherStore.enabled())info.add(tr("天气","Weather"));
        String homeInfo=desktopStore.homeInfo(WallpaperStore.get(activity).dailyMovieSelected());
        if("quote".equals(homeInfo))info.add(tr("格言","Quote"));
        else if("movie".equals(homeInfo))info.add(tr("影片信息","Movie info"));
        infoEntry.value(info.isEmpty()?tr("已关闭","Off"):android.text.TextUtils.join("  ",info));
        buttonsEntry.value(homeButtonRow.value());
        homeAppsEntry.value(desktopStore.showHomeApps()
                ?desktopStore.appearance("dock-limit")+tr(" 个应用"," apps"):tr("已关闭","Off"));
        secondScreenEntry.value(desktopStore.secondFollowHome()?tr("跟随首屏","Follow Home")
                :tr("每行 ","Per row ")+desktopStore.appearance("second-grid-limit")+tr(" 个",""));
        WallpaperCatalog walls=WallpaperStore.get(activity).snapshot();
        String wallpaper=walls.weather&&WeatherWallpaperMode.supported(activity)?tr("随天气变化","Follow weather")
                :WallpaperCatalog.DAILY.equals(walls.current)?tr("每日更新","Daily update")
                :walls.rotating?tr("自动轮换","Automatic rotation")
                :tr("固定一张","Fixed")+(walls.find(walls.current)==null?"":"  "+walls.find(walls.current).label(chinese));
        wallpaperEntry.value(wallpaper);
        int blur=effectSecond?desktopStore.secondWallpaperBlur():desktopStore.homeWallpaperBlur();
        int brightness=effectSecond?desktopStore.secondWallpaperBrightness():desktopStore.homeWallpaperBrightness();
        effectsEntry.value((effectSecond?tr("第二屏","Second screen"):tr("首屏","Home"))+tr("  模糊 ","  Blur ")+blur+"%  "+tr("亮度 ","Brightness ")+brightness+"%");
        ScreensaverSettings saver=ScreensaverStore.get(activity).current();
        saverEntry.value(saver==null?tr("读取中","Loading"):screensaverModeLabel(saver.mode)+"  "+ScreensaverSettings.idleLabel(saver.idleSeconds,chinese));
    }
    private String screensaverModeLabel(String mode){
        if(ScreensaverSettings.FOLLOW.equals(mode))return tr("跟随桌面","Follow desktop");
        switch(mode){
            case ScreensaverSettings.CUSTOM:return tr("自定义","Custom");
            case ScreensaverSettings.FLIP:return tr("翻页时钟","Flip clock");
            case ScreensaverSettings.CLOCK:return tr("数字时间","Digital time");
            case ScreensaverSettings.WALL:return tr("壁纸墙","Wallpaper wall");
            case ScreensaverSettings.MOVIE_WALL:return tr("影视墙","Movie poster wall");
            case ScreensaverSettings.GREETING:return tr("节日祝福","Holiday greetings");
            case ScreensaverSettings.XIAOMI:return tr("小米屏保","Xiaomi screensaver");
            case ScreensaverSettings.AERIAL_VIEWS:return tr("Aeri 屏保","Aerial Views");
            default:return mode;
        }
    }
    private void refreshPinnedCount(){
        int pinned=preview==null?-1:preview.availablePinnedCount();
        addDockRow.value(pinned<0?"":pinned+tr(" 个已固定"," pinned"));
        addDockRow.available(pinned<0||pinned<desktopStore.appearance("dock-limit"));
    }
    private void remember(){View focus=getCurrentFocus();if(focus!=null&&pageRoot.hasFocus()&&focus.getTag() instanceof String)focusTag=(String)focus.getTag();scrollY=desktopScroll.getScrollY();}
    @Override void managementMoreOptions(LinearLayout menu){managementMoreOption(menu,tr("设为桌面","Set as Home"),()->startActivity(new Intent(activity,MaintenanceHelpActivity.class)));super.managementMoreOptions(menu);}
    void weatherComponent(String id){selectSection(Section.WALLPAPER);ensureWallpaper();expandDetails(wallpaperEntry,false);revealSection();wallControls.focusComponent(id);OptionalComponentsUi.show(activity,id);}
    @Override void resetTabEntry(){
        focusTag=null;
        selectSection(Section.HOME);
        scrollY=0;
        desktopScroll.scrollTo(0,0);
        tabScroll.scrollTo(0,0);
        updateTabHints();
    }
    @Override void focusManagementContent(){View target=focusTag==null?null:pageRoot.findViewWithTag(focusTag);if(target==null||!target.isShown()||!target.isEnabled())target=sectionTabs.get(section);target.requestFocus();}
    @Override protected void onResume(){
        super.onResume();
        if(!previewMemoryRequested&&DiagnosticLog.recording()){
            previewMemoryRequested=true;
            DiagnosticProbe.startPreviewMemory();
        }
        holidays.home(section==Section.HOME&&openDetails==infoEntry);
        mediaResumed=true;mediaImport.resume();weatherEditor.resume();if(wallControls!=null)wallControls.resume();PhoneSettingsSession.get(activity).observeConfiguration(changed);PhoneSettingsSession.get(activity).observeMediaNames(mediaNamesChanged);mediaNamesChanged.run();getSharedPreferences("desktop-settings",0).registerOnSharedPreferenceChangeListener(this);getSharedPreferences("weather",0).registerOnSharedPreferenceChangeListener(this);resumeMediaPreview();if(saverControls!=null)saverControls.refresh();showCurrentPreview();refreshControls();desktopScroll.post(()->{if(showing){desktopScroll.scrollTo(0,scrollY);View target=focusTag==null?null:pageRoot.findViewWithTag(focusTag);if(target!=null&&target.isShown()&&target.isEnabled())target.requestFocusFromTouch();}});greetingEditor.restoreFocus();
    }
    @Override protected void onPause(){holidays.pause();mediaResumed=false;if(previewFeedback!=null)previewFeedback.stop();mediaImport.pause();weatherEditor.pause();if(wallControls!=null)wallControls.pause();PhoneSettingsSession.get(activity).forgetConfiguration(changed);PhoneSettingsSession.get(activity).forgetMediaNames(mediaNamesChanged);if(saverPreview!=null)saverPreview.pause();if(saverControls!=null)saverControls.pause();cancelAdjustment();for(DisplayAppearanceChoice choice:appearanceChoices)choice.cancel(false);remember();getSharedPreferences("desktop-settings",0).unregisterOnSharedPreferenceChangeListener(this);getSharedPreferences("weather",0).unregisterOnSharedPreferenceChangeListener(this);main.removeCallbacks(changed);main.removeCallbacks(refreshControlsTask);if(preview!=null)preview.pause();greetingEditor.pause();super.onPause();}
    @Override protected void onStop(){main.post(releaseStoppedPreviews);}
    @Override protected void onDestroy(){main.removeCallbacks(releaseStoppedPreviews);main.removeCallbacks(changed);main.removeCallbacks(refreshControlsTask);desktopScroll.getViewTreeObserver().removeGlobalOnLayoutListener(desktopGeometry);if(desktopNavigation!=null){desktopNavigation.removeListener();desktopNavigation=null;}releaseDesktopPreview();releaseSaverPreview();if(saverControls!=null)saverControls.destroy();if(wallControls!=null)wallControls.destroy();weatherEditor.destroy();mediaImport.destroy();greetingEditor.destroy();homeButtons.destroy();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle state){cancelAdjustment();remember();state.putString("focus",focusTag);state.putInt("scroll",scrollY);state.putInt("section",section.savedId);if(openDetails!=null)state.putString("details",(String)openDetails.getTag());state.putBoolean("effect-second",effectSecond);greetingEditor.saveState(state);homeButtons.saveState(state);if(saverControls!=null)saverControls.save(state);if(wallControls!=null)wallControls.save(state);weatherEditor.save(state);mediaImport.saveState(state);}
    @Override void activityResult(int request,int result,Intent data){super.activityResult(request,result,data);mediaImport.activityResult(request,result,data);}
    @Override void permissionResult(int request,int[] results){super.permissionResult(request,results);mediaImport.permissionResult(request);weatherEditor.permissionResult(request);if(wallControls!=null)wallControls.permissionResult(request,results);}
    @Override public void handleBack(){
        if(rotationPicker!=null){closeRotation(false);return;}
        if(activeAdjustment!=null)cancelAdjustment();
        else if(desktopScroll.hasFocus()){
            if(!cancelChoice())sectionTabs.get(section).requestFocusFromTouch();
        }else if(!managementTabFocused())managementTab().requestFocus();
        else super.handleBack();
    }
    private boolean cancelChoice(){if(section==Section.HOME&&holidays.back())return true;if(wallScene&&wallControls!=null&&wallControls.back())return true;if(saverScene&&saverControls!=null&&saverControls.back())return true;for(DisplayAppearanceChoice choice:appearanceChoices)if(choice.back())return true;if(openDetails!=null){expandDetails(null,true);return true;}return false;}
    @Override void leaveManagement(Runnable action){cancelAdjustment();if(wallControls!=null)wallControls.cancel();action.run();}
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(rotationPicker!=null)return rotationPicker.remote(event);
        int key=event.getKeyCode();
        if((key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE)&&event.getAction()==KeyEvent.ACTION_DOWN&&activeAdjustment==null&&desktopScroll.hasFocus()&&cancelChoice())cancellingBack=true;
        if((key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE)&&(activeAdjustment!=null||cancellingBack)){
            if(event.getAction()==KeyEvent.ACTION_DOWN){cancellingBack=true;cancelAdjustment();}else if(event.getAction()==KeyEvent.ACTION_UP){
                if(cancellingBack&&!event.isCanceled())KeyFeedback.returned(activity);
                cancellingBack=false;
            }
            return true;
        }
        return key==KeyEvent.KEYCODE_ESCAPE&&KeyFeedback.backKey(activity,event,true,this::handleBack);
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences prefs,String key){
        if(preview!=null&&("show-home-apps".equals(key)||"show-watch-tv".equals(key)))preview.reloadScene();
        main.removeCallbacks(changed);main.post(changed);
    }
}
