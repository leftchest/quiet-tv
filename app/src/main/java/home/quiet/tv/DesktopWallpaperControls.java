package home.quiet.tv;

import static home.quiet.components.ComponentManifest.WEATHER_STATIC;
import home.quiet.components.ComponentRepository;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Confirmed wallpaper choices apply immediately; focus previews remain temporary. */
final class DesktopWallpaperControls {
    interface Preview {void show(String id,boolean weather,boolean dayNight,boolean muted,String error);}
    private final AppManagementActivity ui;
    private final DesktopSettingsStore desktop;
    private final LinearLayout group;
    private final WallpaperStore store;
    private final DesktopMediaLibrary media;
    private final DailyWallpaperController daily;
    private final Preview preview;
    private final Runnable rewired;
    private final Runnable refreshDailyState=this::refreshDaily;
    private final Runnable dailyStateChanged=this::scheduleDailyRefresh;
    private final WeatherSettingsSheet weatherEditor;
    private static final String IMAGE="image",VIDEO="video",WEATHER="weather";
    private static final String[] SOURCES={IMAGE,VIDEO,WallpaperCatalog.BING,WallpaperCatalog.MICROSOFT,WallpaperCatalog.MOVIE,WEATHER};
    private final Map<String,Button> buttons=new LinkedHashMap<>();
    private LinearLayout options;
    private DisplayAppearanceChoice qualityChoice;
    private DesktopSettingsRow choose,changeMedia,rotationRow,dayNight,weatherSound,dailyDetails,movieInfo,sharedWeather,sound,volume,component,staticComponent,intervalRow,rotateAll;
    private boolean componentsListening;
    private final ComponentRepository.Listener componentsChanged=this::refreshComponent;
    private TextView rotationNote,lowNote,summary,summaryDetail;
    private LinearLayout weatherSummary,soundNotice;
    private WallpaperIntervalEditor intervalEditor;
    private ManagementUi.Sheet details;
    private TextView dailyStatus,dailySource,dailyTitle,dailyMetadata,dailyAttribution;
    private LinearLayout dailyPicture;
    private ImageView movieLogo;
    private Button dailyRefresh;
    private Button dailyClose,dailySaveLibrary,dailySaveGallery;
    private boolean savingLibrary,exportingGallery;
    private static final int GALLERY_PERMISSION=7461;
    private static final String SAVE_STATUS_PREFS="daily-save-status";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private String error="";
    private boolean expanded,libraryOpen,libraryFromMedia,manageWeather,intervalOpen,busy,destroyed;
    private String savedStatusKey="",savedLibraryId="",savedGalleryLocator="";
    private boolean savedLibrary,savedGallery;
    private int generation;
    DesktopWallpaperControls(AppManagementActivity ui,LinearLayout group,DesktopMediaImportPanel importer,WeatherSettingsSheet weatherEditor,Preview preview,Runnable rewired){
        this.ui=ui;this.group=group;this.weatherEditor=weatherEditor;this.preview=preview;this.rewired=rewired;
        desktop=new DesktopSettingsStore(ui);store=WallpaperStore.get(ui);
        daily=new DailyWallpaperController(ui,store,ui.chinese(),()->{refresh();dailyStatus();scene();ui.refreshBackdrop();},false);
        media=new DesktopMediaLibrary(ui,"wallpaper",importer,new DesktopMediaLibrary.Actions(){
            public String selected(){return store.currentId();}
            public boolean select(String id){return !busy&&applyFixed(id);}
            public void imported(String id,boolean apply)throws IOException{DesktopWallpaperControls.this.imported(id,apply);}
            public void removed(){
                ui.refreshBackdrop();
                group.post(()->{if(!destroyed){verifyDailySaveStatus();refresh();scene();if(libraryOpen)media.focusSelected();}});
            }
        },this::libraryChanged);
        build();
    }
    private String tr(String zh,String en){return ui.tr(zh,en);}
    private void refreshDaily(){if(!destroyed)refresh();}
    private void scheduleDailyRefresh(){group.removeCallbacks(refreshDailyState);group.post(refreshDailyState);}
    private TextView note(String value){TextView text=ui.muted(value,11);QuickControlPreviewView.type(text,12.16f,19.456f,ui.unit,UiPalette.SECONDARY);if(Build.VERSION.SDK_INT>=28)text.setFallbackLineSpacing(false);text.setPadding(ui.px(10.56f),text.getPaddingTop()+ui.px(5.76f),ui.px(10.56f),text.getPaddingBottom()+ui.px(5.76f));return text;}
    private DesktopSettingsRow row(String title,String tag,Runnable action){DesktopSettingsRow item=new DesktopSettingsRow(ui,title,"",false);item.displayStyle();item.hideIcon();item.setTag(tag);item.setOnClickListener(v->{if(!busy)action.run();});group.addView(item,new LinearLayout.LayoutParams(-1,ui.px(42)));return item;}
    private String sourceOf(WallpaperCatalog state){
        if(state.weather&&WeatherWallpaperMode.supported(ui))return WEATHER;
        if(WallpaperCatalog.DAILY.equals(state.current))return DailyWallpaperLoader.source(state);
        return state.dynamic()?VIDEO:IMAGE;
    }
    private boolean local(String key){return IMAGE.equals(key)||VIDEO.equals(key);}
    private String sourceTitle(String key){
        if(IMAGE.equals(key))return tr("我的图片","My images");
        if(VIDEO.equals(key))return tr("我的视频","My videos");
        if(WEATHER.equals(key))return tr("天气壁纸","Weather");
        if(WallpaperCatalog.BING.equals(key))return tr("每日必应","Daily Bing");
        return WallpaperCatalog.sourceLabel(key,ui.chinese());
    }
    private String weatherTitle(){
        String mode=WeatherWallpaperMode.selected(ui);
        if(mode.isEmpty())return sourceTitle(WEATHER);
        return WEATHER_STATIC.equals(mode)?tr("静态天气壁纸","Static weather wallpaper"):tr("动态天气壁纸","Dynamic weather wallpaper");
    }
    private List<WallpaperCatalog.Entry> localItems(WallpaperCatalog state,String key){
        boolean video=VIDEO.equals(key);
        List<WallpaperCatalog.Entry> items=new ArrayList<>();
        // Match the media library: newest custom items first, then built-in items.
        for(int i=state.custom.size()-1;i>=0;i--){
            WallpaperCatalog.Entry entry=state.custom.get(i);
            if(entry.video()==video)items.add(entry);
        }
        for(WallpaperCatalog.Entry entry:state.entries()){
            if(entry.custom()||entry.video()!=video||WallpaperCatalog.DEFAULT.equals(entry.id)||WallpaperCatalog.DAILY.equals(entry.id)||state.builtinHidden(entry.id,false))continue;
            items.add(entry);
        }
        return items;
    }
    private void buildSources(){
        options=ui.column();
        options.setPadding(ui.px(9.6f),ui.px(5),ui.px(9.6f),ui.px(6));
        group.addView(options,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout line=null;
        for(int i=0;i<SOURCES.length;i++){
            String key=SOURCES[i];
            if(i%2==0){
                line=ui.row();
                LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,ui.px(36));
                if(i>0)size.topMargin=ui.px(5);
                options.addView(line,size);
            }
            Button button=ui.button(sourceTitle(key),()->{if(!busy)selectSource(key);});
            button.setTag("wall-source-"+key);
            button.setContentDescription(sourceTitle(key));
            button.setFocusableInTouchMode(true);
            button.setSingleLine(true);
            button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,11.52f*ui.unit);
            button.setPadding(ui.px(4),0,ui.px(4),0);
            button.setBackgroundDrawable(ui.settingsControl(12,UiPalette.CONTROL,UiPalette.EDGE,false));
            button.setTextColor(SettingsFocusDrawable.textColors(UiPalette.TEXT));
            if(WEATHER.equals(key))button.setEnabled(WeatherWallpaperMode.supported(ui));
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-1,1);
            if(i%2==1)cell.leftMargin=ui.px(6);
            line.addView(button,cell);
            buttons.put(key,button);
        }
    }
    private void build(){
        choose=row(tr("壁纸样式","Wallpaper style"),"appearance-wall-mode",this::confirm);
        choose.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(!busy&&event.getAction()==KeyEvent.ACTION_DOWN)step(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            return true;
        });
        buildSources();
        changeMedia=row(tr("更换壁纸","Change wallpaper"),"appearance-wall-media",this::openMediaLibrary);
        changeMedia.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(!busy&&event.getAction()==KeyEvent.ACTION_DOWN)stepMedia(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            return true;
        });
        rotationRow=row(tr("轮播素材","Rotation media"),"appearance-wall-rotation-media",this::openRotationPicker);
        rotationRow.tail("arrow");
        intervalRow=row(tr("轮换间隔","Rotation interval"),"appearance-wall-interval",()->{
            intervalOpen=!intervalOpen;
            if(intervalOpen)intervalEditor.reset(store.snapshot().rotationSeconds);
            refresh();
        });
        intervalEditor=new WallpaperIntervalEditor(ui,ui.unit,ui.chinese(),store.snapshot().rotationSeconds,seconds->{
            try{
                store.rotationInterval(seconds);
                intervalEditor.reset(seconds);changed();ui.refreshBackdrop();
            }catch(IOException failure){error(failure.getMessage());}
        },rewired);
        group.addView(intervalEditor,new LinearLayout.LayoutParams(-1,-2));
        dailyDetails=row(tr("当前图片详情","Current image details"),"wall-daily-details",this::details);dailyDetails.tail("arrow");
        movieInfo=row(tr("显示影片信息","Show movie information"),"wall-movie-info",()->saveHomeContent(DesktopSettingsStore.MOVIE_INFO,!movieInfo.checked()));
        weatherSummary=ui.row();weatherSummary.setGravity(Gravity.CENTER_VERTICAL);weatherSummary.setPadding(ui.px(13.44f),ui.px(10.56f),ui.px(13.44f),ui.px(10.56f));ImageView weatherIcon=new ImageView(ui);weatherIcon.setImageDrawable(new QuickControlIcon("cloud-sun"));LinearLayout.LayoutParams iconPosition=new LinearLayout.LayoutParams(ui.px(18),ui.px(18));iconPosition.rightMargin=ui.px(9.6f);weatherSummary.addView(weatherIcon,iconPosition);LinearLayout weatherCopy=ui.column();summary=ui.label("",14);QuickControlPreviewView.type(summary,19.2f,26.88f,ui.unit,UiPalette.TEXT);QuickControlPreviewView.weight(summary,500);weatherCopy.addView(summary);summaryDetail=ui.muted("",10);QuickControlPreviewView.type(summaryDetail,13.056f,20.8896f,ui.unit,UiPalette.SECONDARY);LinearLayout.LayoutParams detailPosition=new LinearLayout.LayoutParams(-1,-2);detailPosition.topMargin=ui.px(2.4f);weatherCopy.addView(summaryDetail,detailPosition);weatherSummary.addView(weatherCopy,new LinearLayout.LayoutParams(0,-2,1));group.addView(weatherSummary);
        qualityChoice=new DisplayAppearanceChoice(ui,"wall-weather-quality",tr("天气画质上限","Weather quality limit"),
                WeatherPerformance.MODES,ui.chinese()?WeatherPerformance.LABELS:new String[]{"Auto","Smooth","Standard","HD","Ultra HD"},
                new DisplayAppearanceChoice.Access(){
                    public String read(){return store.weatherQuality();}
                    public void save(String value)throws IOException{store.weatherQuality(value);scene();ui.refreshBackdrop();PhoneSettingsSession.get(ui).configurationChanged();}
                },false,new DisplayAppearanceChoice.Preview(){public void value(String key,Object value){}public void clear(String key){}},rewired)
                .solidSelection().twoColumns().errors(this::error);
        group.addView(qualityChoice);
        dayNight=row(tr("随昼夜变化","Follow day and night"),"wall-day-night",()->applyWeather(!store.snapshot().weatherDayNight));
        weatherSound=row(tr("雨声和雷声","Rain and thunder"),"wall-weather-sound",()->{
            try{
                desktop.savePhoneValue(DesktopSettingsStore.WEATHER_SOUND,!weatherSound.checked());
                changed();
            }catch(IOException failure){error(failure.getMessage());}
        });
        soundNotice=ui.column();
        soundNotice.addView(DesktopMedia.notice(ui,"ambience"),new LinearLayout.LayoutParams(-1,ui.px(34)));
        group.addView(soundNotice);
        sharedWeather=row(tr("天气设置","Weather settings"),"wall-weather-settings",weatherEditor::showDetails);sharedWeather.tail("arrow");
        rotationNote=note("");group.addView(rotationNote);
        sound=row(tr("背景声音","Background sound"),"wall-sound",()->{
            try{store.sound(!store.snapshot().sound);changed();}
            catch(IOException failure){error(failure.getMessage());}
        });
        String volumeTitle=tr("壁纸音量","Wallpaper volume");
        volume=row(volumeTitle,"wall-volume",()->VideoVolumeDialog.show(ui,ui.unit,ui.chinese(),volumeTitle,store.snapshot().volume,
                (canvas,paint)->ui.drawSheetBackdrop(canvas),ui::filterSheetBackdrop,level->{store.volume(level);changed();}));
        rotateAll=row(tr("自动轮换","Rotate"),"wall-rotate-all",this::rotateAll);
        lowNote=note(tr("此设备不支持天气动态效果，保留静态背景","Weather effects are unavailable on this device. Static backgrounds remain available."));group.addView(lowNote);
        for(DesktopSettingsRow arrow:new DesktopSettingsRow[]{choose,sharedWeather,dailyDetails})arrow.getLayoutParams().height=ui.px(44.72f);
        if(WallpaperGpuSupport.available(ui)){
            component=row(OptionalComponentsUi.title(ui,"weather"),"wall-weather-component",()->ui.componentSettings("weather"));
            component.tail("arrow");
        }
        if(ComponentRepository.get(ui).reason(WEATHER_STATIC).isEmpty()){
            staticComponent=row(OptionalComponentsUi.title(ui,WEATHER_STATIC),"wall-static-weather-component",()->ui.componentSettings(WEATHER_STATIC));
            staticComponent.tail("arrow");
        }
        group.addView(media.library);
        refresh();
    }
    private void clearError(){error="";}
    private String localSourceItem(WallpaperCatalog state,String key){
        List<WallpaperCatalog.Entry> items=localItems(state,key);
        if(items.isEmpty())return "";
        for(WallpaperCatalog.Entry item:items)if(item.id.equals(state.current))return item.id;
        return items.get(0).id;
    }
    private boolean sourceAvailable(WallpaperCatalog state,String key){
        Button button=buttons.get(key);
        if(button==null||!button.isEnabled())return false;
        if(WEATHER.equals(key))return WeatherWallpaperMode.ready(ui);
        return !local(key)||!localSourceItem(state,key).isEmpty();
    }
    private void applySource(String key){
        WallpaperCatalog state=store.snapshot();
        if(key.equals(sourceOf(state)))return;
        if(local(key)){
            String id=localSourceItem(state,key);
            if(!id.isEmpty())applyFixed(id);
        }else if(WEATHER.equals(key)){
            if(WeatherWallpaperMode.ready(ui))applyWeather(state.weatherDayNight);
        }else if(!store.dailyPending().isEmpty()){
            error(tr("正在获取壁纸，请稍候","Getting wallpaper. Please wait"));
        }else switchSource(key);
    }
    private void step(int direction){
        if(expanded)collapse();
        WallpaperCatalog state=store.snapshot();
        String current=sourceOf(state);
        int index=Arrays.asList(SOURCES).indexOf(current);
        for(int attempt=0;attempt<SOURCES.length;attempt++){
            index=(index+direction+SOURCES.length)%SOURCES.length;
            String next=SOURCES[index];
            if(!sourceAvailable(state,next)||next.equals(current))continue;
            KeyFeedback.moved(ui);
            applySource(next);
            return;
        }
    }
    private void stepMedia(int direction){
        WallpaperCatalog state=store.snapshot();
        String key=sourceOf(state);
        if(!local(key)||state.rotating)return;
        List<WallpaperCatalog.Entry> items=localItems(state,key);
        if(items.size()<2)return;
        int index=0;
        while(index<items.size()&&!items.get(index).id.equals(state.current))index++;
        if(index==items.size()&&direction>0)index=-1;
        String next=items.get((index+direction+items.size())%items.size()).id;
        if(next.equals(state.current))return;
        KeyFeedback.moved(ui);
        applyFixed(next,false);
    }
    private void openMediaLibrary(){
        WallpaperCatalog state=store.snapshot();
        String key=sourceOf(state);
        if(local(key)&&!state.rotating&&!busy){selectSource(key);libraryFromMedia=true;}
    }
    private void openRotationPicker(){
        String key=sourceOf(store.snapshot());
        if(!local(key)||busy)return;
        media.showType(VIDEO.equals(key)?"video":"image");
        media.openMulti();
    }
    private void confirm(){
        if(expanded){collapse();return;}
        expanded=true;error="";refresh();
        buttons.get(sourceOf(store.snapshot())).requestFocusFromTouch();
    }
    private void selectSource(String key){
        clearError();
        libraryFromMedia=false;
        manageWeather=false;
        intervalOpen=false;
        libraryOpen=local(key);
        if(libraryOpen){
            expanded=true;
            media.showType(key);
            refresh();scene();media.focusSelected();
            return;
        }
        WallpaperCatalog state=store.snapshot();
        if(WEATHER.equals(key)){
            if(!WeatherWallpaperMode.ready(ui)){
                manageWeather=expanded;refresh();scene();OptionalComponentsUi.missing(ui);
            }else if(!state.weather)applyWeather(state.weatherDayNight);
            else{refresh();dayNight.requestFocusFromTouch();}
        }else if(key.equals(sourceOf(state))){
            refresh();dailyDetails.requestFocusFromTouch();
        }else if(!store.dailyPending().isEmpty()){
            refresh();error(tr("正在获取壁纸，请稍候","Getting wallpaper. Please wait"));
        }else switchSource(key);
    }
    private String summary(WallpaperCatalog state){
        return sourceTitle(sourceOf(state));
    }
    void refresh(){
        if(destroyed||choose==null)return;
        WallpaperCatalog state=store.snapshot();
        String key=sourceOf(state);
        boolean settings=expanded&&!libraryOpen;
        boolean weather=settings&&WEATHER.equals(key);
        boolean rotating=settings&&state.rotating;
        boolean daily=WallpaperCatalog.dailyProvider(key);
        List<WallpaperCatalog.Entry> localItems=local(key)?localItems(state,key):Collections.emptyList();
        boolean changeVisible=local(key)&&!state.rotating&&!libraryOpen&&!localItems.isEmpty();
        changeMedia.setVisibility(changeVisible?View.VISIBLE:View.GONE);
        if(changeVisible){
            changeMedia.title(VIDEO.equals(key)?tr("更换视频","Change video"):tr("更换壁纸","Change wallpaper"));
            int index=0;
            while(index<localItems.size()&&!localItems.get(index).id.equals(state.current))index++;
            if(index==localItems.size())index=0;
            String count=String.format(Locale.ROOT,"%d / %d",index+1,localItems.size());
            changeMedia.value(localItems.size()>1?"‹  "+count+"  ›":count);
        }
        boolean rotationVisible=local(key)&&!libraryOpen&&localItems.size()>1;
        rotationRow.setVisibility(rotationVisible?View.VISIBLE:View.GONE);
        if(rotationVisible){
            String status;
            if(!state.rotating)status=tr("未开启","Off");
            else if(state.subset())status=tr("已选 ","Selected ")+state.selection.ids.size()+tr(" 项","");
            else status=VIDEO.equals(key)?tr("全部视频","All videos"):tr("全部图片","All images");
            rotationRow.value(status);
        }
        updateSummary(state);
        options.setVisibility(expanded?View.VISIBLE:View.GONE);
        if(expanded)for(Map.Entry<String,Button> entry:buttons.entrySet()){
            boolean selected=key.equals(entry.getKey());
            Button button=entry.getValue();
            if(button.isSelected()!=selected){
                button.setSelected(selected);
                button.setText(SettingsSelectionMark.label(sourceTitle(entry.getKey()),selected,ui.unit));
            }
        }
        boolean movieWallpaper=daily&&WallpaperCatalog.MOVIE.equals(key);
        boolean movie=desktop.showMovieInfo(movieWallpaper),quote=desktop.showHomeQuote(movieWallpaper);
        movieInfo.setVisibility(movieWallpaper?View.VISIBLE:View.GONE);
        movieInfo.checked(movie);
        movieInfo.available(!quote);
        movieInfo.value(quote?tr("请先关闭每日格言","Turn off daily quote first"):"");
        dailyDetails.setVisibility(daily?View.VISIBLE:View.GONE);
        if(daily){
            WallpaperCatalog.DailyImage image=state.dailyImages.get(state.dailySource);
            if(image!=null)refreshSavedStatus(image,false);else dailyDetails.value("");
        }else dailyDetails.value("");
        media.visible(expanded&&libraryOpen);
        allState(state);
        boolean components=settings&&(weather||manageWeather);
        String selected=weather?WeatherWallpaperMode.selected(ui):"";
        if(component!=null)component.setVisibility(components?View.VISIBLE:View.GONE);
        if(staticComponent!=null)staticComponent.setVisibility(components?View.VISIBLE:View.GONE);
        if(components)componentLabels(selected);
        qualityChoice.refreshConfirmed();qualityChoice.available(!busy);
        for(View v:new View[]{weatherSummary,qualityChoice,dayNight,sharedWeather})v.setVisibility(weather?View.VISIBLE:View.GONE);
        weatherSound.setVisibility("weather".equals(selected)?View.VISIBLE:View.GONE);
        weatherSound.checked(desktop.weatherSound());
        soundNotice.setVisibility("weather".equals(selected)&&desktop.weatherSound()?View.VISIBLE:View.GONE);
        if(weather){
            dayNight.checked(state.weatherDayNight);
            WeatherStore weatherStore=new WeatherStore(ui);WeatherData data=weatherStore.cached(ui.chinese());
            String weatherPlace=weatherStore.automatic()||"xiaomi".equals(weatherStore.provider())?(data==null?tr("自动定位","Automatic location"):data.city):weatherStore.city();
            String weatherSource=weatherStore.provider().equals("auto")?tr("自动切换","Automatic fallback"):WeatherClient.providerName(weatherStore.provider());
            sharedWeather.value(weatherPlace.isEmpty()?weatherSource:weatherPlace+"  "+weatherSource);
            weatherSummary(data,state.weatherDayNight);
        }
        lowNote.setVisibility(WallpaperGpuSupport.available(ui)?View.GONE:View.VISIBLE);
        if(!rotating)intervalOpen=false;
        intervalRow.setVisibility(rotating?View.VISIBLE:View.GONE);
        boolean mixed=state.subset()&&state.imageInterval()&&state.selection.has(state,true);
        intervalRow.value((mixed?tr("图片  ","Images  "):"")+WallpaperRotation.label(state.rotationSeconds,ui.chinese()));
        intervalRow.tail(intervalOpen?"settings-up":"arrow");
        intervalEditor.setVisibility(rotating&&intervalOpen?View.VISIBLE:View.GONE);
        intervalEditor.refresh(state.rotationSeconds);
        boolean videoSource=state.dynamic();
        rotationNote.setText(videoSource?tr("至少需要 2 个视频才能轮换","At least 2 videos are needed for rotation"):tr("至少需要 2 张图片才能轮换","At least 2 images are needed for rotation"));
        rotationNote.setVisibility(rotating&&!state.subset()&&state.count(videoSource)<2?View.VISIBLE:View.GONE);
        boolean video=settings&&(state.dynamic()||mixed);
        sound.setVisibility(video?View.VISIBLE:View.GONE);sound.available(!rotating&&!busy);sound.checked(state.audible());sound.displayDescription(rotating?tr("当前方式保持静音","This mode stays muted"):"");
        volume.setVisibility(video&&state.audible()?View.VISIBLE:View.GONE);
        volume.available(!busy);
        volume.value(state.volume+"%");
        if(expanded&&libraryOpen){media.syncCatalog();media.refreshSelection();}
        dailyStatus();rewired.run();
    }
    private void libraryChanged(){
        if(libraryOpen)allState(store.snapshot());
        rewired.run();
    }
    private void allState(WallpaperCatalog state){
        boolean video=VIDEO.equals(media.filter());
        boolean available=libraryOpen&&state.count(video)>=2;
        rotateAll.setVisibility(available?View.VISIBLE:View.GONE);
        if(available){
            rotateAll.value(video?tr("全部视频","All videos"):tr("全部图片","All images"));
            rotateAll.tail(state.rotating&&!state.subset()&&state.dynamic()==video?"settings-check":"");
        }
    }
    private void rotateAll(){
        try{
            store.rotateAll(VIDEO.equals(media.filter()));
            rotationApplied();
            PhoneSettingsSession.get(ui).configurationChanged();
            ui.success(tr("壁纸设置已保存","Wallpaper settings saved"));
        }catch(IOException failure){error(failure.getMessage());}
    }
    private void scene(){
        WallpaperCatalog state=store.snapshot();
        String id=state.current;
        boolean weather=WEATHER.equals(sourceOf(state)),muted=!state.audible();
        String source="";
        if(expanded&&!libraryOpen&&options.hasFocus()){
            for(Map.Entry<String,Button> option:buttons.entrySet())if(option.getValue().hasFocus())source=option.getKey();
            if(source.equals(sourceOf(state)))source="";
        }
        if(local(source)){
            List<WallpaperCatalog.Entry> pool=VIDEO.equals(source)?state.videos():state.pictures();
            if(!pool.isEmpty()){
                id=pool.get(0).id;
                for(WallpaperCatalog.Entry item:pool)if(item.id.equals(state.current))id=item.id;
                weather=false;muted=true;
            }
        }else if(WEATHER.equals(source)&&WeatherWallpaperMode.ready(ui)){
            weather=true;muted=true;
        }else if(WallpaperCatalog.dailyProvider(source)&&source.equals(state.dailySource)&&store.cached(state.dailyImages.get(source))){
            id=WallpaperCatalog.DAILY;weather=false;muted=true;
        }
        if(libraryOpen){
            String card=media.focusedId();
            if(!card.isEmpty()&&state.find(card)!=null){id=card;weather=false;muted=true;}
        }
        if(weather){
            if(state.dynamic())id=state.staticBeforeVideo;
            if(WallpaperCatalog.DAILY.equals(id))id=state.dailyFallback();
        }
        preview.show(id,weather&&WeatherWallpaperMode.ready(ui),state.weatherDayNight,muted,error);
    }
    DesktopMediaLibrary library(){return media;}
    boolean fadeVisible(){
        WallpaperCatalog state=store.snapshot();
        String source=sourceOf(state);
        return !WEATHER.equals(source)&&(WallpaperCatalog.dailyProvider(source)||state.rotating);
    }
    void insertFadeBeforeRotationNote(View view){
        if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);
        int index=rotationNote==null?-1:group.indexOfChild(rotationNote);
        if(index<0)index=group.getChildCount();
        group.addView(view,index,new LinearLayout.LayoutParams(-1,ui.px(42)));
    }
    void focusModeChoice(){choose.requestFocusFromTouch();}
    void rotationApplied(){
        collapse();ui.refreshBackdrop();choose.requestFocusFromTouch();
    }
    void showPreview(){scene();}
    boolean busy(){return busy||!store.dailyPending().isEmpty();}
    String error(){return !error.isEmpty()?error:!qualityChoice.error().isEmpty()?qualityChoice.error():daily.error();}
    String loadingMessage(){String source=store.dailyPending();String label=source.isEmpty()?tr("壁纸","wallpaper"):WallpaperCatalog.sourceLabel(source,ui.chinese())+(WallpaperCatalog.MICROSOFT.equals(source)?"":tr("壁纸"," wallpaper"));return tr("正在获取"+label+"  完成后自动切换","Getting "+label+"  Switches automatically when ready");}
    void firstDrawReady(){media.firstDrawReady();}
    String openFromQuick(){
        clearError();media.quickEntry();expanded=true;libraryFromMedia=false;
        WallpaperCatalog state=store.snapshot();
        String key=sourceOf(state);
        libraryOpen=local(key);
        if(libraryOpen)media.showType(key);
        refresh();
        if(libraryOpen){
            media.focusSelected();
            String tag="wall-media-"+state.current;
            if(media.library.findViewWithTag(tag)!=null)return tag;
        }
        return "wall-source-"+key;
    }
    private void error(String message){error=message==null||"Unable to save wallpaper settings".equals(message)?tr("背景保存失败，原设置和预览已保留","Unable to apply background. Current settings and preview kept."):message;scene();}
    private void changed(){
        clearError();refresh();scene();
        PhoneSettingsSession.get(ui).configurationChanged();
    }
    private void switchSource(String key){
        busy=true;int request=++generation;
        daily.apply(key,(success,message)->{
            if(destroyed||request!=generation)return;
            busy=false;
            if(success){changed();ui.success(tr(sourceTitle(key)+"已应用",WallpaperCatalog.sourceLabel(key,false)+" applied"));}
            else{refresh();error(message);}
        });
    }
    private void applyWeather(boolean dayNight){
        try{
            store.background(WEATHER,store.currentId(),0,dayNight);
            changed();ui.refreshBackdrop();
            String title=weatherTitle();
            ui.success(tr(title+"已应用",title+" applied"));
        }catch(IOException failure){refresh();error(failure.getMessage());}
    }
    private boolean applyFixed(String id){return applyFixed(id,true);}
    private boolean applyFixed(String id,boolean returnToMode){
        try{
            WallpaperCatalog.Entry entry=store.entry(id);
            store.background("fixed",id,0,store.snapshot().weatherDayNight);
            prepareSelectedImage(id);
            PhoneSettingsSession.get(ui).configurationChanged();
            String title=sourceTitle(entry!=null&&entry.video()?VIDEO:IMAGE);
            ui.success(tr(title+"已应用",title+" applied"));
            if(returnToMode)rotationApplied();
            else{clearError();refresh();scene();}
            return true;
        }catch(IOException failure){error(failure.getMessage());return false;}
    }
    private void prepareSelectedImage(String candidate){
        WallpaperCatalog.Entry entry=store.entry(candidate);if(entry==null||entry.video()||WallpaperCatalog.DEFAULT.equals(candidate))return;
        View art=media.library.findViewWithTag("wall-media-art-"+candidate);if(!(art instanceof ImageView))return;
        android.graphics.drawable.Drawable drawable=((ImageView)art).getDrawable();if(!(drawable instanceof android.graphics.drawable.BitmapDrawable))return;
        android.util.DisplayMetrics screen=ui.getResources().getDisplayMetrics();
        store.prepareBackdrop(WallpaperBackdropCache.key(store,candidate,screen.widthPixels,screen.heightPixels),((android.graphics.drawable.BitmapDrawable)drawable).getBitmap(),null,false);
    }
    void imported(String id,boolean apply)throws IOException{
        WallpaperCatalog.Entry entry=store.snapshot().find(id);
        if(entry==null)throw new IOException(tr("素材不可用","Media unavailable"));
        if(apply){
            store.background("fixed",id,0,store.snapshot().weatherDayNight);
            collapse();ui.refreshBackdrop();
            PhoneSettingsSession.get(ui).configurationChanged();
            choose.post(choose::requestFocusFromTouch);
            return;
        }
        clearError();expanded=true;libraryOpen=true;
        libraryFromMedia=false;
        media.chooseType(id);media.renderAll();refresh();scene();media.focus(id);
    }
    private void saveHomeContent(String key,boolean enabled){
        try{
            desktop.savePhoneValue(key,enabled);
            error="";
            refresh();
            scene();
        }catch(IOException failure){error(failure.getMessage());}
    }
    private String cityTitle(){String value=new WeatherStore(ui).city();return value.isEmpty()?tr("当前城市","Current city"):value;}
    private void weatherSummary(WeatherData data,boolean followDayNight){
        boolean usable=data!=null&&data.usable(System.currentTimeMillis());String key=(data==null?"cloudy":WeatherWallpaperScene.key(data));WeatherIllumination light=WeatherIllumination.at(System.currentTimeMillis(),data==null?Double.NaN:data.latitude,data==null?Double.NaN:data.longitude,followDayNight);
        summary.setText((data==null?cityTitle():data.city)+"  "+WeatherWallpaperScene.name(key,ui.chinese()));android.net.ConnectivityManager manager=(android.net.ConnectivityManager)ui.getApplicationContext().getSystemService(android.content.Context.CONNECTIVITY_SERVICE);android.net.NetworkInfo network=manager==null?null:manager.getActiveNetworkInfo();String state=!usable?(WeatherWallpaperMode.staticReady(ui)?tr("暂用多云图景，等待天气更新","Using cloudy scenery until weather updates"):tr("天气可用后恢复动态背景","Weather wallpaper resumes when data is available")):network==null||!network.isConnected()?tr("天气更新暂停，沿用上次天气","Updates paused; using the previous weather"):tr("跟随当前城市天气","Follows the current city's weather");String period=!followDayNight?tr("白天效果","Daytime effect"):light.period(ui.chinese());summaryDetail.setText(state+"  "+period);
    }
    private void details(){
        if(details!=null)return;details=ui.new Sheet(tr("当前图片详情","Current image details"));ManagementUi.Sheet current=details;
        Button close=details.settingsLayout(tr("关闭","Close"),details.dialog::dismiss);dailyClose=close;details.contentSize(792,480);details.box.setPadding(ui.px(32),ui.px(18),ui.px(32),ui.px(18));View dim=((ViewGroup)details.box.getParent()).getChildAt(0);dim.setBackgroundColor(0xb3000000);dim.setFocusable(false);
        LinearLayout header=(LinearLayout)details.heading.getParent();header.setGravity(Gravity.CENTER_VERTICAL);header.getLayoutParams().height=ui.px(32);details.box.getChildAt(1).getLayoutParams().height=ui.px(8);
        details.heading.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,24*ui.unit);details.heading.getLayoutParams().height=-1;
        close.getLayoutParams().width=ui.px(56);close.getLayoutParams().height=ui.px(30);close.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,14*ui.unit);
        LinearLayout.LayoutParams scrollSize=(LinearLayout.LayoutParams)details.scroll.getLayoutParams();scrollSize.setMargins(0,0,0,0);details.scroll.setPadding(0,0,0,0);
        LinearLayout sourceRow=ui.row();sourceRow.setGravity(Gravity.CENTER_VERTICAL);details.body.addView(sourceRow,new LinearLayout.LayoutParams(-1,ui.px(20)));
        movieLogo=new ImageView(ui);movieLogo.setImageDrawable(new TmdbLogoDrawable());movieLogo.setContentDescription("TMDB");sourceRow.addView(movieLogo,new LinearLayout.LayoutParams(ui.px(77),ui.px(17)));
        dailySource=ui.muted("",14);sourceRow.addView(dailySource,new LinearLayout.LayoutParams(-2,-1));
        dailyTitle=ui.label("",26);dailyTitle.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));dailyTitle.setMinHeight(ui.px(34));detailContent(dailyTitle,10);
        dailyMetadata=ui.muted("",16);dailyMetadata.setMinHeight(ui.px(22));detailContent(dailyMetadata,6);
        dailyPicture=ui.column();LinearLayout.LayoutParams overviewSize=new LinearLayout.LayoutParams(-1,-2);overviewSize.topMargin=ui.px(12);details.body.addView(dailyPicture,overviewSize);
        dailyAttribution=ui.muted("This product uses the TMDB API but is not endorsed or certified by TMDB.",12);dailyAttribution.setGravity(Gravity.START);detailContent(dailyAttribution,12);
        details.actions.getLayoutParams().height=ui.px(42);((LinearLayout.LayoutParams)details.actions.getLayoutParams()).topMargin=ui.px(12);
        dailyStatus=ui.muted("",14);dailyStatus.setMaxLines(2);dailyStatus.setEllipsize(TextUtils.TruncateAt.END);details.actions.addView(dailyStatus,new LinearLayout.LayoutParams(0,-1,1));
        dailySaveLibrary=details.action(tr("保存到壁纸目录","Save to library"),this::saveToLibrary);
        dailySaveGallery=details.action(tr("保存到本机相册","Save to gallery"),this::saveToGallery);
        dailyRefresh=details.action(tr("刷新壁纸","Refresh wallpaper"),()->{dailyRefresh.setEnabled(false);daily.refresh((ok,message)->{if(details==current){dailyStatus();dailyStatus.setText(message);}});});
        for(Button button:new Button[]{dailySaveLibrary,dailySaveGallery,dailyRefresh}){button.setMinWidth(ui.px(92));button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,14*ui.unit);button.setPadding(ui.px(12),0,ui.px(12),0);}
        details.scroll.setId(androidx.core.view.ViewCompat.generateViewId());dailySaveLibrary.setId(androidx.core.view.ViewCompat.generateViewId());dailySaveGallery.setId(androidx.core.view.ViewCompat.generateViewId());dailyRefresh.setId(androidx.core.view.ViewCompat.generateViewId());
        details.scroll.setFocusable(true);details.scroll.setNextFocusUpId(close.getId());
        details.scroll.setOnKeyListener((view,key,event)->{
            if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(key==KeyEvent.KEYCODE_DPAD_UP&&!view.canScrollVertically(-1)){if(dailyClose!=null)dailyClose.requestFocus();return true;}
            if(key==KeyEvent.KEYCODE_DPAD_DOWN&&!view.canScrollVertically(1)){View first=currentDetailAction();if(first!=null)first.requestFocus();return true;}
            return false;
        });
        View.OnLayoutChangeListener scrollFocusChanged=(v,l,t,r,b,ol,ot,or,ob)->wireDetailScrollFocus();
        details.scroll.addOnLayoutChangeListener(scrollFocusChanged);details.body.addOnLayoutChangeListener(scrollFocusChanged);
        details.dialog.setOnDismissListener(d->{if(details==current){details=null;dailyStatus=null;dailySource=null;dailyTitle=null;dailyMetadata=null;dailyPicture=null;dailyAttribution=null;dailyRefresh=null;dailySaveLibrary=null;dailySaveGallery=null;dailyClose=null;movieLogo=null;if(dailyDetails.isShown())dailyDetails.post(dailyDetails::requestFocusFromTouch);}});dailyStatus();View first=currentDetailAction();details.show(first==null?close:first);
    }
    private void detailContent(TextView text,int top){LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2);size.topMargin=ui.px(top);details.body.addView(text,size);}
    private String detailOverview(String value){
        if(value.length()<240||value.contains("\n"))return value;
        StringBuilder formatted=new StringBuilder();int length=0,paragraphs=0,target=(value.length()+2)/3;
        for(String sentence:value.split("(?<=[。！？])")){if(length>=target&&paragraphs<2){formatted.append("\n\n");length=0;paragraphs++;}formatted.append(sentence);length+=sentence.length();}
        return formatted.toString();
    }
    private void dailyStatus(){
        if(details==null||dailyStatus==null)return;WallpaperCatalog state=store.snapshot();WallpaperCatalog.DailyImage image=state.dailyImages.get(state.dailySource);MovieWallpaperFeed movie=image==null?null:image.movie;
        boolean pending=!store.dailyPending().isEmpty(),cached=store.cached(image);
        String status=daily.status(state.dailySource,false);
        refreshSavedStatus(image,true);
        if(savingLibrary)status=tr("正在保存到壁纸目录…","Saving to wallpaper library…");
        else if(exportingGallery)status=tr("正在保存到本机相册…","Saving to gallery…");
        else if(image!=null&&!pending&&daily.error().isEmpty())status=savedStatusLabel();
        dailyStatus.setText(status);movieLogo.setVisibility(movie==null?View.GONE:View.VISIBLE);dailySource.setText(WallpaperCatalog.sourceLabel(state.dailySource,ui.chinese()));
        LinearLayout.LayoutParams sourceSize=(LinearLayout.LayoutParams)dailySource.getLayoutParams();sourceSize.leftMargin=movie==null?0:ui.px(10);dailySource.setLayoutParams(sourceSize);
        dailyTitle.setText(image==null?"":image.title);dailyTitle.setVisibility(image==null?View.GONE:View.VISIBLE);
        if(movie!=null){String score=String.format(Locale.US,"%.1f",movie.rating);SpannableString metadata=new SpannableString(movie.year+"  TMDB "+score+"  "+movie.votes+tr(" 人评分"," ratings"));int start=metadata.toString().indexOf(score);metadata.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),start,start+score.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);metadata.setSpan(new android.text.style.ForegroundColorSpan(UiPalette.TEXT),start,start+score.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);dailyMetadata.setText(metadata);}else dailyMetadata.setText(image==null?"":image.copyright);
        dailyMetadata.setVisibility(dailyMetadata.length()==0?View.GONE:View.VISIBLE);dailyPicture.removeAllViews();if(movie!=null)for(String paragraph:detailOverview(movie.overview).split("\n\n")){TextView text=ui.label(paragraph,14);text.setGravity(Gravity.TOP|Gravity.START);text.setLineSpacing(ui.px(4),1);if(Build.VERSION.SDK_INT>=28)text.setFallbackLineSpacing(false);LinearLayout.LayoutParams spacing=new LinearLayout.LayoutParams(-1,-2);spacing.topMargin=dailyPicture.getChildCount()==0?0:ui.px(8);dailyPicture.addView(text,spacing);}dailyPicture.setVisibility(movie==null?View.GONE:View.VISIBLE);dailyAttribution.setVisibility(movie==null?View.GONE:View.VISIBLE);
        boolean canSave=cached&&!pending,canRefresh=!pending&&!savingLibrary&&!exportingGallery;
        dailyRefresh.setEnabled(canRefresh);dailySaveLibrary.setEnabled(canSave);dailySaveGallery.setEnabled(canSave);
        wireDailyActions(canSave,canSave,canRefresh,dailyClose);
    }
    private void wireDailyActions(boolean library,boolean gallery,boolean refresh,View close){
        View[] buttons={dailySaveLibrary,dailySaveGallery,dailyRefresh};
        boolean[] enabled={library,gallery,refresh};
        for(int i=0;i<buttons.length;i++){
            View button=buttons[i];
            button.setNextFocusUpId(close.getId());button.setNextFocusDownId(button.getId());button.setNextFocusLeftId(button.getId());button.setNextFocusRightId(button.getId());
            if(!enabled[i])continue;
            for(int j=i-1;j>=0;j--)if(enabled[j]){button.setNextFocusLeftId(buttons[j].getId());break;}
            for(int j=i+1;j<buttons.length;j++)if(enabled[j]){button.setNextFocusRightId(buttons[j].getId());break;}
        }
        View first=library?dailySaveLibrary:gallery?dailySaveGallery:refresh?dailyRefresh:null;
        close.setNextFocusDownId(first==null?details.scroll.getId():first.getId());
        details.scroll.setNextFocusDownId(first==null?details.scroll.getId():first.getId());
    }
    private View currentDetailAction(){
        if(dailySaveLibrary!=null&&dailySaveLibrary.isEnabled())return dailySaveLibrary;
        if(dailySaveGallery!=null&&dailySaveGallery.isEnabled())return dailySaveGallery;
        return dailyRefresh!=null&&dailyRefresh.isEnabled()?dailyRefresh:null;
    }
    private void wireDetailScrollFocus(){
        if(details==null||details.scroll==null)return;
        boolean scrollable=details.scroll.canScrollVertically(1)||details.scroll.canScrollVertically(-1);
        for(View button:new View[]{dailySaveLibrary,dailySaveGallery,dailyRefresh}){
            if(button!=null)button.setNextFocusDownId(scrollable?details.scroll.getId():button.getId());
        }
        if(!scrollable&&details.scroll.hasFocus()){
            View first=currentDetailAction();
            if(first!=null)first.requestFocus();else if(dailyClose!=null)dailyClose.requestFocus();
        }
    }
    private String galleryDay(WallpaperCatalog.DailyImage image){
        String day=image.dateLabel();
        return day.isEmpty()?image.day:day;
    }
    private SharedPreferences saveStatusPreferences(){
        return ui.getSharedPreferences(SAVE_STATUS_PREFS,0);
    }
    private boolean libraryCopyExists(String id){
        try{
            WallpaperCatalog.Entry entry=store.entry(id);
            return entry!=null&&entry.custom()&&store.file(id).isFile();
        }catch(RuntimeException ignored){return false;}
    }
    private boolean galleryCopyExists(String locator){
        if(Build.VERSION.SDK_INT>=23&&Build.VERSION.SDK_INT<29
                &&ui.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED
                &&ui.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED)return true;
        return WallpaperGalleryExport.exists(ui,locator);
    }
    private String savedStatusLabel(){
        if(savedLibrary&&savedGallery)return tr("已保存到壁纸目录和本机相册","Saved to wallpaper library and gallery");
        if(savedLibrary)return tr("已保存到壁纸目录","Saved to wallpaper library");
        if(savedGallery)return tr("已保存到本机相册","Saved to gallery");
        return tr("未保存","Not saved");
    }
    private void refreshSavedStatus(WallpaperCatalog.DailyImage image,boolean verify){
        if(image==null){
            savedStatusKey="";savedLibraryId="";savedGalleryLocator="";savedLibrary=false;savedGallery=false;
            return;
        }
        String key=image.key;
        boolean changed=!key.equals(savedStatusKey);
        if(changed){
            savedStatusKey=key;savedLibraryId="";savedGalleryLocator="";savedLibrary=false;savedGallery=false;
            SharedPreferences prefs=saveStatusPreferences();
            savedLibraryId=prefs.getString("library."+key,"");
            savedGalleryLocator=prefs.getString("gallery."+key,"");
        }
        if(changed||verify){
            savedLibrary=!savedLibraryId.isEmpty()&&libraryCopyExists(savedLibraryId);
            savedGallery=!savedGalleryLocator.isEmpty()&&galleryCopyExists(savedGalleryLocator);
        }
        if(changed&&(savedLibraryId.isEmpty()||savedGalleryLocator.isEmpty()))
            checkSavedCopy(image,key,savedLibraryId.isEmpty(),savedGalleryLocator.isEmpty());
        updateDailyDetailsStatus();
    }
    private void verifyDailySaveStatus(){
        WallpaperCatalog state=store.snapshot();
        WallpaperCatalog.DailyImage image=state.dailyImages.get(state.dailySource);
        if(image!=null)refreshSavedStatus(image,true);
    }
    private void updateDailyDetailsStatus(){
        if(dailyDetails!=null)dailyDetails.value(savedStatusLabel());
    }
    private void checkSavedCopy(WallpaperCatalog.DailyImage image,String key,boolean library,boolean gallery){
        worker.execute(()->{
            String libraryId="",galleryLocator="";
            if(library){
                try{WallpaperCatalog.Entry entry=store.dailyCopy(store.dailyFile(image.source,image.slot));if(entry!=null)libraryId=entry.id;}
                catch(IOException ignored){}
            }
            if(gallery)galleryLocator=WallpaperGalleryExport.findExisting(ui,image.source,galleryDay(image));
            final String foundLibrary=libraryId,foundGallery=galleryLocator;
            ui.runOnUiThread(()->{
                if(destroyed||!key.equals(savedStatusKey))return;
                SharedPreferences prefs=saveStatusPreferences();
                boolean changed=false;
                if(!foundLibrary.isEmpty()&&savedLibraryId.isEmpty()){
                    savedLibraryId=foundLibrary;savedLibrary=true;prefs.edit().putString("library."+key,foundLibrary).apply();changed=true;
                }
                if(!foundGallery.isEmpty()&&savedGalleryLocator.isEmpty()){
                    savedGalleryLocator=foundGallery;savedGallery=true;prefs.edit().putString("gallery."+key,foundGallery).apply();changed=true;
                }
                if(changed){updateDailyDetailsStatus();dailyStatus();}
            });
        });
    }
    private void rememberLibrarySaved(WallpaperCatalog.DailyImage image,String id){
        if(image==null||id.isEmpty())return;
        savedStatusKey=image.key;savedLibraryId=id;savedLibrary=true;
        saveStatusPreferences().edit().putString("library."+image.key,id).apply();
        updateDailyDetailsStatus();
    }
    private void rememberGallerySaved(WallpaperCatalog.DailyImage image,String locator){
        if(image==null||locator.isEmpty())return;
        savedStatusKey=image.key;savedGalleryLocator=locator;savedGallery=true;
        saveStatusPreferences().edit().putString("gallery."+image.key,locator).apply();
        updateDailyDetailsStatus();
    }
    private String dailyFileName(WallpaperCatalog.DailyImage image){
        String source=WallpaperCatalog.sourceLabel(image.source,ui.chinese());
        String day=image.dateLabel();if(day.isEmpty())day=image.day;
        String name=source+(day.isEmpty()?"":" "+day);
        if(image.title!=null&&!image.title.trim().isEmpty())name+=" "+image.title.trim();
        return name;
    }
    private void saveToLibrary(){
        if(savingLibrary||exportingGallery||details==null)return;
        WallpaperCatalog state=store.snapshot();WallpaperCatalog.DailyImage image=state.dailyImages.get(state.dailySource);
        if(!store.cached(image)){
            if(dailyStatus!=null)dailyStatus.setText(tr("当前图片尚未保存到本地","Current image is not cached yet"));
            return;
        }
        savingLibrary=true;dailyStatus();
        File source=store.dailyFile(image.source,image.slot);
        String name=dailyFileName(image);
        int width=image.width,height=image.height;
        worker.execute(()->{
            String failure="",savedId="";
            try{savedId=store.saveDailyCopy(source,name,width,height).id;}
            catch(IOException|RuntimeException error){failure=error.getMessage()==null?tr("保存到壁纸目录失败","Unable to save to wallpaper library"):error.getMessage();}
            final String message=failure,entryId=savedId;
            ui.runOnUiThread(()->{
                savingLibrary=false;if(destroyed)return;
                if(message.isEmpty()){
                    rememberLibrarySaved(image,entryId);
                    refresh();PhoneSettingsSession.get(ui).configurationChanged();
                    dailyStatus();
                }else if(dailyStatus!=null)dailyStatus.setText(message);
                if(message.isEmpty())ui.success(tr("已保存到壁纸目录","Saved to wallpaper library"));
                else ui.error(message);
            });
        });
    }
    private void saveToGallery(){
        if(savingLibrary||exportingGallery||details==null)return;
        WallpaperCatalog state=store.snapshot();WallpaperCatalog.DailyImage image=state.dailyImages.get(state.dailySource);
        if(!store.cached(image)){
            if(dailyStatus!=null)dailyStatus.setText(tr("当前图片尚未保存到本地","Current image is not cached yet"));
            return;
        }
        if(Build.VERSION.SDK_INT>=23&&Build.VERSION.SDK_INT<29&&ui.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED){
            ui.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},GALLERY_PERMISSION);
            return;
        }
        exportGallery(image);
    }
    void permissionResult(int request,int[] results){
        if(request!=GALLERY_PERMISSION||destroyed||details==null)return;
        if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED){
            WallpaperCatalog state=store.snapshot();WallpaperCatalog.DailyImage image=state.dailyImages.get(state.dailySource);
            if(store.cached(image))exportGallery(image);
            else ui.error(tr("当前图片尚未保存到本地","Current image is not cached yet"));
        }else{
            String message=tr("未获得存储权限，无法保存到相册","Storage permission is required to save to gallery");
            if(dailyStatus!=null&&details!=null)dailyStatus.setText(message);else ui.error(message);
        }
    }
    private void exportGallery(WallpaperCatalog.DailyImage image){
        if(exportingGallery)return;
        exportingGallery=true;dailyStatus();
        File source=store.dailyFile(image.source,image.slot);
        String day=galleryDay(image);
        String name="QuietTV_"+image.source+(day.isEmpty()?"":"_"+day)+"_"+System.currentTimeMillis()+".jpg";
        worker.execute(()->{
            String failure="",locator="";
            try{locator=WallpaperGalleryExport.save(ui,source,name);}
            catch(IOException|RuntimeException error){failure=error.getMessage()==null?tr("保存到相册失败","Unable to save to gallery"):error.getMessage();}
            final String message=failure,savedLocator=locator;
            ui.runOnUiThread(()->{
                exportingGallery=false;if(destroyed)return;
                if(message.isEmpty()){
                    rememberGallerySaved(image,savedLocator);
                    dailyStatus();
                }else if(dailyStatus!=null)dailyStatus.setText(message);
                if(message.isEmpty())ui.success(tr("已保存到本机相册","Saved to gallery"));
                else ui.error(message);
            });
        });
    }
    boolean contains(View view){while(view!=null){if(view==group)return true;view=view.getParent() instanceof View?(View)view.getParent():null;}return false;}
    boolean expanded(){return expanded;}
    void collapse(){
        expanded=false;libraryOpen=false;libraryFromMedia=false;manageWeather=false;intervalOpen=false;
        qualityChoice.cancel(false);clearError();refresh();scene();
    }
    boolean back(){
        if(qualityChoice.back())return true;
        if(intervalOpen){intervalOpen=false;refresh();intervalRow.requestFocusFromTouch();return true;}
        if(libraryOpen){
            boolean returnToMedia=libraryFromMedia;
            libraryOpen=false;libraryFromMedia=false;
            refresh();
            View target=returnToMedia&&changeMedia.isShown()?changeMedia:buttons.get(media.filter());
            if(target!=null)target.requestFocusFromTouch();
            scene();
            return true;
        }
        if(!expanded&&!busy)return false;
        cancel();choose.requestFocusFromTouch();
        return true;
    }
    void cancel(){
        if(busy){++generation;busy=false;daily.cancel();}
        collapse();
    }
    private void updateSummary(WallpaperCatalog state){
        String label=summary(state);
        choose.tail(expanded?"settings-up":"");
        choose.value(expanded?label:"‹  "+label+"  ›");
    }
    void refreshNames(){media.refreshNames();if(choose!=null)updateSummary(store.snapshot());}
    void refreshLibrary(){if(libraryOpen)media.refreshThumbnails();}
    private void refreshComponent(){
        if(destroyed)return;
        if(choose!=null&&(WEATHER.equals(sourceOf(store.snapshot()))||store.weatherEnabled())){refresh();scene();}
        else componentLabels("");
    }
    private void componentLabels(String selected){
        ComponentRepository repository=ComponentRepository.get(ui);
        if(component!=null)component.value(OptionalComponentsUi.weatherLabel(ui,repository.state("weather"),"weather".equals(selected)));
        if(staticComponent!=null)staticComponent.value(OptionalComponentsUi.weatherLabel(ui,repository.state(WEATHER_STATIC),WEATHER_STATIC.equals(selected)));
    }
    void focusComponent(String id){
        clearError();expanded=true;manageWeather=true;libraryOpen=false;libraryFromMedia=false;refresh();
        DesktopSettingsRow row=WEATHER_STATIC.equals(id)?staticComponent:component;
        if(row!=null&&row.isShown())row.requestFocusFromTouch();
        else choose.requestFocusFromTouch();
    }
    void resume(){if(!componentsListening){componentsListening=true;ComponentRepository.get(ui).add(componentsChanged);}store.observeDaily(dailyStateChanged);daily.resume();media.resume();verifyDailySaveStatus();refresh();}
    void pause(){media.pause();store.forgetDaily(dailyStateChanged);group.removeCallbacks(refreshDailyState);if(componentsListening){componentsListening=false;ComponentRepository.get(ui).remove(componentsChanged);}intervalOpen=false;qualityChoice.cancel(false);++generation;busy=false;daily.pause();}
    void save(Bundle state){
        state.putBoolean("wall-expanded",expanded);state.putBoolean("wall-library",libraryOpen);
        state.putBoolean("wall-manage-weather",manageWeather);state.putBoolean("wall-interval-open",intervalOpen);
        state.putString("wall-error",error);state.putBoolean("wall-daily-details",details!=null);media.save(state);
    }
    void restore(Bundle state){
        if(state==null)return;
        libraryOpen=state.getBoolean("wall-library");expanded=state.getBoolean("wall-expanded",libraryOpen);
        manageWeather=state.getBoolean("wall-manage-weather");intervalOpen=state.getBoolean("wall-interval-open");
        error=state.getString("wall-error","");media.restore(state);refresh();
        if(state.getBoolean("wall-daily-details"))details();
    }
    void destroy(){store.forgetDaily(dailyStateChanged);group.removeCallbacks(refreshDailyState);if(componentsListening){componentsListening=false;ComponentRepository.get(ui).remove(componentsChanged);}destroyed=true;++generation;worker.shutdownNow();if(details!=null){details.dialog.setOnDismissListener(null);details.dialog.dismiss();details=null;}daily.destroy();media.destroy();}
}
