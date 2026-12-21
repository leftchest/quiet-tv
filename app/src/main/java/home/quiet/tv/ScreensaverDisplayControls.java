package home.quiet.tv;

import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Confirmed screensaver media applies inside the desktop settings column. */
final class ScreensaverDisplayControls {
    private interface Edit {ScreensaverSettings apply(ScreensaverSettings current);}
    interface Preview {void show(ScreensaverSettings settings,String candidate);}
    private final ManagementUi ui;
    private final LinearLayout group;
    private final ScreensaverStore store;
    private final WallpaperStore media;
    private final Preview preview;
    private final Runnable rewired;
    private final DesktopMediaImportPanel importer;
    private ScreensaverSettings settings;
    private DisplayAppearanceChoice waiting,content,timePosition,weatherPosition,analogStyle,digitalLayout;
    private DesktopSettingsRow choose,doubleOk,time,weather,sound,volume,quote,analog,calendar,lunar,seconds,flipSeconds,flipSound,externalStatus,xiaomiStatus;
    private DesktopSettingsRow wallMedia,movieMedia,interval,greetingText;
    private SaverLibrarySheet greetings;
    private SaverGreeting previewBase,previewGreeting;
    private LinearLayout fadeRow;
    private SeekBar fadeSlider;
    private TextView fadeLabel,fadeValue;
    private WallpaperIntervalEditor intervalEditor;
    private FeiniuMovieWallPanel moviePanel;
    private LinearLayout library;
    private DesktopMediaLibrary materials;
    private String candidate="",draftMode="",draftTimePosition="",draftWeatherPosition="",draftAnalogStyle="",draftDigitalLayout="",error="";
    private boolean expanded;
    ScreensaverDisplayControls(ManagementUi ui,LinearLayout group,DesktopMediaImportPanel importer,Preview preview,Runnable rewired){this.ui=ui;this.group=group;this.importer=importer;this.preview=preview;this.rewired=rewired;store=ScreensaverStore.get(ui);media=WallpaperStore.get(ui);read();}
    private int p(float value){return ui.px(value*.75f);}
    private String tr(String zh,String en){return ui.tr(zh,en);}
    private TextView label(String text,float size){TextView view=ui.label(text,12);view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,p(size));view.setTextColor(UiPalette.SECONDARY);return view;}
    private void read(){try{settings=store.snapshot(media.snapshot());error="";build();}catch(IOException error){this.error=tr("屏保设置无法读取，原配置已保留","Unable to read screensaver settings");group.removeAllViews();TextView message=label(tr("屏保设置无法读取，原配置已保留","Unable to read screensaver settings"),15.36f);group.addView(message);group.addView(ui.button(tr("重新读取","Read again"),this::read));}}
    private void build(){
        group.removeAllViews();
        int[] waits=ScreensaverSettings.IDLE_SECONDS;
        String[] waitValues=new String[waits.length],waitNames=new String[waits.length];
        for(int i=0;i<waits.length;i++){
            waitValues[i]=String.valueOf(waits[i]);
            waitNames[i]=ScreensaverSettings.idleLabel(waits[i],ui.chinese());
        }
        DisplayAppearanceChoice.Preview bridge=new DisplayAppearanceChoice.Preview(){public void value(String key,Object value){if(key.equals("saver-content"))draftMode=String.valueOf(value);if(key.equals("saver-clock-position"))draftTimePosition=String.valueOf(value);if(key.equals("saver-weather-position"))draftWeatherPosition=String.valueOf(value);if(key.equals("saver-analog-style"))draftAnalogStyle=String.valueOf(value);if(key.equals("saver-digital-layout"))draftDigitalLayout=String.valueOf(value);scene();}public void clear(String key){if(key.equals("saver-content"))draftMode="";if(key.equals("saver-clock-position"))draftTimePosition="";if(key.equals("saver-weather-position"))draftWeatherPosition="";if(key.equals("saver-analog-style"))draftAnalogStyle="";if(key.equals("saver-digital-layout"))draftDigitalLayout="";scene();}};
        waiting=new DisplayAppearanceChoice(ui,"saver-wait",tr("闲置等待时间","Idle timeout"),waitValues,waitNames,new DisplayAppearanceChoice.Access(){public String read(){return String.valueOf(settings.idleSeconds);}public void save(String value)throws IOException{int seconds=Integer.parseInt(value);if(ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode)){int safe=ExternalScreensaver.safeIdleSeconds(ui,seconds);if(safe<0)throw new IOException(tr("系统屏保等待时间过短，无法安全启动 Aerial Views","The system screensaver timeout is too short to start Aerial Views safely"));saveSettings(current->current.waitSeconds(safe));return;}saveSettings(current->current.waitSeconds(seconds));}},false,bridge,rewired).twoColumns();group.addView(waiting);
        doubleOk=row(tr("长按返回键进屏保","Long-press Back for screensaver"),"saver-double-ok");
        doubleOk.setOnClickListener(v->{
            try{
                boolean enabled=!doubleOk.checked();
                new DesktopSettingsStore(ui).savePhoneValue(DesktopSettingsStore.LONG_BACK_ACTION,enabled?DesktopKeyActions.SCREENSAVER:DesktopKeyActions.NONE);
                refresh();scene();PhoneSettingsSession.get(ui).configurationChanged();
            }catch(IOException failure){ui.error(failure.getMessage());}
        });
        group.addView(doubleOk,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        content=new DisplayAppearanceChoice(ui,"saver-content",tr("屏保模式","Screensaver mode"),new String[]{ScreensaverSettings.FOLLOW,ScreensaverSettings.CUSTOM,ScreensaverSettings.FLIP,ScreensaverSettings.CLOCK,ScreensaverSettings.WALL,ScreensaverSettings.MOVIE_WALL,ScreensaverSettings.GREETING,ScreensaverSettings.XIAOMI,ScreensaverSettings.AERIAL_VIEWS},new String[]{tr("跟随桌面","Follow desktop"),tr("自定义","Custom"),tr("翻页时钟","Flip clock"),tr("数字时间","Digital time"),tr("壁纸墙","Wallpaper wall"),tr("影视墙","Movie poster wall"),tr("节日祝福","Holiday greetings"),tr("小米屏保","Xiaomi screensaver"),tr("Aeri屏保","Aerial Views")},new DisplayAppearanceChoice.Access(){public String read(){return settings.mode;}public void save(String value)throws IOException{if(ScreensaverSettings.AERIAL_VIEWS.equals(value)){if(!ExternalScreensaver.available(ui))throw new IOException(tr("请先安装 Aerial Views 屏保程序","Install Aerial Views first"));int idle=ExternalScreensaver.safeIdleSeconds(ui,settings.idleSeconds);if(idle<0)throw new IOException(tr("系统屏保等待时间过短，无法安全启动 Aerial Views","The system screensaver timeout is too short to start Aerial Views safely"));writeSettings(current->current.content(value).waitSeconds(idle));}else if(ScreensaverSettings.XIAOMI.equals(value)){if(!XiaomiScreensaver.installed(ui))throw new IOException(tr("未安装小米屏保","Xiaomi screensaver is not installed"));if(ManagementAdb.get(ui).state()!=AdbConnectionKeeper.State.CONNECTED)throw new IOException(tr("请先在 ADB 管理中连接电视","Connect ADB first"));writeSettings(current->current.content(value));}else if(ScreensaverSettings.GREETING.equals(value)){openGreeting();return;}else writeSettings(current->current.content(value));candidate="";draftMode="";expanded=false;renderLibrary();refresh();scene();}},false,bridge,rewired).twoColumns();group.addView(content);
        greetingText=row(tr("祝福文字","Greeting text"),"saver-greeting-text");
        greetingText.tail("arrow");
        greetingText.setOnClickListener(v->openGreeting());
        group.addView(greetingText,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        externalStatus=row(tr("Aerial Views 屏保","Aerial Views screensaver"),"saver-external-status");
        externalStatus.setFocusable(false);
        externalStatus.setClickable(false);
        group.addView(externalStatus,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        xiaomiStatus=row(tr("小米屏保","Xiaomi screensaver"),"saver-xiaomi-status");
        xiaomiStatus.setFocusable(false);
        xiaomiStatus.setClickable(false);
        group.addView(xiaomiStatus,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        choose=row(tr("选择屏保素材","Screensaver media"),"saver-media");choose.tail("arrow");choose.setOnClickListener(v->{expanded=!expanded;renderLibrary();refresh();scene();});group.addView(choose,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        materials=new DesktopMediaLibrary(ui,"screensaver",importer,new DesktopMediaLibrary.Actions(){public String selected(){return ScreensaverDisplayControls.this.selected();}public boolean select(String id){candidate=id;return apply();}public void imported(String id,boolean apply)throws IOException{ScreensaverDisplayControls.this.imported(id,apply);}public void removed(){candidate="";settings=store.current();refresh();scene();choose.requestFocusFromTouch();}},rewired);library=materials.library;group.addView(library);
        interval=row(tr("轮换间隔","Rotation interval"),"saver-rotation-interval");
        group.addView(interval,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        intervalEditor=new WallpaperIntervalEditor(ui,ui.unit,ui.chinese(),settings.imageSeconds,seconds->{
            try{
                saveSettings(current->current.interval(seconds));
                PhoneSettingsSession.get(ui).configurationChanged();
            }catch(IOException failure){ui.error(failure.getMessage());}
        },rewired);
        intervalEditor.setVisibility(View.GONE);
        group.addView(intervalEditor,new LinearLayout.LayoutParams(-1,-2));
        fadeRow=new LinearLayout(ui);
        fadeRow.setGravity(Gravity.CENTER_VERTICAL);
        fadeRow.setClipChildren(false);
        fadeRow.setClipToPadding(false);
        fadeRow.setPadding(ui.px(9.6f),0,ui.px(9.6f),0);
        fadeRow.setBackgroundDrawable(new SettingsFocusDrawable(ui.unit,12,Color.TRANSPARENT,true));
        fadeLabel=label(tr("淡入时间","Fade in"),16.64f);
        fadeLabel.setTextColor(UiPalette.TEXT);
        fadeLabel.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,12.48f*ui.unit);
        fadeRow.addView(fadeLabel,new LinearLayout.LayoutParams(0,-1,1));
        fadeSlider=new SeekBar(ui){
            @Override public void onWindowFocusChanged(boolean hasWindowFocus){
                super.onWindowFocusChanged(hasWindowFocus);
                styleFade();
            }
        };
        fadeSlider.setId(androidx.core.view.ViewCompat.generateViewId());
        fadeSlider.setTag("saver-fade");
        fadeSlider.setMax(16);
        fadeSlider.setKeyProgressIncrement(1);
        fadeSlider.setFocusable(true);
        fadeSlider.setFocusableInTouchMode(true);
        fadeSlider.setBackgroundColor(Color.TRANSPARENT);
        int inset=ui.px(9),padding=QuickControlSliderGlass.paddingForThumb(inset),extra=padding-inset;
        GradientDrawable track=new GradientDrawable();track.setColor(0x33ffffff);track.setCornerRadius(ui.px(2));track.setSize(ui.px(1),ui.px(4));
        GradientDrawable progress=new GradientDrawable();progress.setColor(UiPalette.SLIDER_PROGRESS);progress.setCornerRadius(ui.px(2));progress.setSize(ui.px(1),ui.px(4));
        LayerDrawable rail=new LayerDrawable(new Drawable[]{track,new ClipDrawable(progress,Gravity.START,ClipDrawable.HORIZONTAL)}){
            @Override protected void onBoundsChange(Rect bounds){int top=bounds.centerY()-ui.px(2);super.onBoundsChange(new Rect(bounds.left,top,bounds.right,top+ui.px(4)));}
        };
        rail.setId(0,android.R.id.background);rail.setId(1,android.R.id.progress);fadeSlider.setProgressDrawable(rail);
        GradientDrawable thumb=new GradientDrawable();thumb.setColor(Color.WHITE);thumb.setCornerRadius(ui.px(9));thumb.setSize(ui.px(18),ui.px(18));fadeSlider.setThumb(thumb);fadeSlider.setThumbOffset(inset);fadeSlider.setPadding(padding,0,padding,0);if(Build.VERSION.SDK_INT>=21)fadeSlider.setSplitTrack(false);
        LinearLayout.LayoutParams sliderSize=new LinearLayout.LayoutParams(ui.px(86.4f)+2*extra,-1);sliderSize.leftMargin=sliderSize.rightMargin=-extra;
        fadeRow.addView(fadeSlider,sliderSize);
        fadeValue=ui.muted("1.0s",13);fadeValue.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,10.08f*ui.unit);fadeValue.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams valueSize=new LinearLayout.LayoutParams(ui.px(30.72f),-1);valueSize.leftMargin=ui.px(6.24f);fadeRow.addView(fadeValue,valueSize);
        fadeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int amount,boolean fromUser){renderFade(amount*100);if(fromUser)saveFade(amount*100);}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        fadeSlider.setOnFocusChangeListener((view,focused)->styleFade());
        group.addView(fadeRow,new LinearLayout.LayoutParams(-1,ui.px(42)));
        flipSeconds=toggle(tr("显示秒","Show seconds"),"saver-flip-seconds",current->current.flipSeconds(!current.flipShowSeconds));
        flipSound=toggle(tr("翻页声音","Flip sound"),"saver-flip-sound",current->current.flipSound(!current.flipSound));
        analog=toggle(tr("模拟时钟","Analog clock"),"saver-analog",current->current.clock(current.clock.analog(!current.clock.analog)));
        analogStyle=clockChoice(true,bridge);
        group.addView(analogStyle);
        digitalLayout=clockChoice(false,bridge);
        group.addView(digitalLayout);
        calendar=toggle(tr("日历","Calendar"),"saver-calendar",current->current.clock(current.clock.calendar(!current.clock.calendar)));
        lunar=toggle(tr("显示农历","Show lunar date"),"saver-lunar",current->current.clock(current.clock.lunar(!current.clock.lunar)));
        seconds=toggle(tr("显示秒","Show seconds"),"saver-seconds",current->current.clock(current.clock.seconds(!current.clock.seconds)));
        interval.setOnClickListener(v->{
            boolean open=intervalEditor.getVisibility()!=View.VISIBLE;
            if(open)intervalEditor.reset(settings.imageSeconds);
            intervalEditor.setVisibility(open?View.VISIBLE:View.GONE);
            refresh();
        });
        wallMedia=row(tr("壁纸素材","Wallpapers"),"saver-wall-media");
        wallMedia.tail("arrow");
        wallMedia.setOnClickListener(v->importer.show("wall","image",(target,id,apply)->wallImported()));
        group.addView(wallMedia,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        moviePanel=new FeiniuMovieWallPanel(ui);
        movieMedia=row(tr("电影海报来源","Movie poster source"),"saver-movie-media");
        movieMedia.setOnClickListener(moviePanel::open);
        final Runnable updateMovies=()->movieMedia.value(moviePanel.summary());
        movieMedia.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View view){FeiniuMovieWall.get(ui).addStatusListener(updateMovies);updateMovies.run();}
            public void onViewDetachedFromWindow(View view){FeiniuMovieWall.get(ui).removeStatusListener(updateMovies);}
        });
        group.addView(movieMedia,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        time=toggle(tr("显示时钟","Show clock"),"saver-clock",current->current.time(!current.showTime));
        timePosition=positionChoice(true,bridge);group.addView(timePosition);
        sound=row(tr("屏保声音","Screensaver sound"),"saver-sound");sound.setOnClickListener(v->{try{saveSettings(current->current.sound(!current.sound));PhoneSettingsSession.get(ui).configurationChanged();}catch(IOException error){ui.error(error.getMessage());}});group.addView(sound,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        String volumeTitle=tr("屏保音量","Screensaver volume");
        volume=row(volumeTitle,"saver-volume");
        volume.setOnClickListener(v->VideoVolumeDialog.show(ui,ui.unit,ui.chinese(),volumeTitle,settings.volume,
                (canvas,paint)->ui.drawSheetBackdrop(canvas),ui::filterSheetBackdrop,level->{
                    saveSettings(current->current.volume(level));
                    PhoneSettingsSession.get(ui).configurationChanged();
                }));
        group.addView(volume,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        quote=row(tr("显示每日格言","Show daily quote"),"saver-quote");
        quote.setOnClickListener(v->{
            try{
                new DesktopSettingsStore(ui).savePhoneValue(DailyQuote.SAVER,!quote.checked());
                refresh();
                scene();
            }catch(IOException failure){ui.error(failure.getMessage());}
        });
        group.addView(quote,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        weather=toggle(tr("显示天气","Show weather"),"saver-weather",current->current.weather(!current.showWeather));
        weatherPosition=positionChoice(false,bridge);group.addView(weatherPosition);
        refresh();
    }
    private DisplayAppearanceChoice positionChoice(boolean clock,DisplayAppearanceChoice.Preview bridge){return new DisplayAppearanceChoice(ui,clock?"saver-clock-position":"saver-weather-position",clock?tr("时钟位置","Clock position"):tr("天气位置","Weather position"),ScreensaverSettings.POSITIONS,new String[]{tr("左上角","Top left"),tr("右上角","Top right"),tr("居中","Center"),tr("左下角","Bottom left"),tr("右下角","Bottom right")},new DisplayAppearanceChoice.Access(){public String read(){return clock?settings.timePosition:settings.weatherPosition;}public void save(String value)throws IOException{saveSettings(current->clock?current.timePosition(value):current.weatherPosition(value));}},false,bridge,rewired).twoColumns();}
    private DisplayAppearanceChoice clockChoice(boolean style,DisplayAppearanceChoice.Preview bridge){
        String[] values=style?ScreensaverSettings.ClockOptions.STYLES:ScreensaverSettings.ClockOptions.LAYOUTS;
        String[] labels=style?new String[]{tr("圆形","Round"),tr("方形","Square")}:
            new String[]{tr("标准时间","Standard time"),tr("大字日期","Large date")};
        return new DisplayAppearanceChoice(ui,style?"saver-analog-style":"saver-digital-layout",
            style?tr("表盘样式","Clock face"):tr("数字排版","Digital layout"),values,labels,
            new DisplayAppearanceChoice.Access(){
                public String read(){return style?settings.clock.style:settings.clock.layout;}
                public void save(String value)throws IOException{
                    saveSettings(current->current.clock(style?current.clock.style(value):current.clock.layout(value)));
                }
            },false,bridge,rewired).twoColumns();
    }
    private DesktopSettingsRow toggle(String title,String tag,Edit edit){
        DesktopSettingsRow row=row(title,tag);
        row.setOnClickListener(v->{try{saveSettings(edit);}catch(IOException failure){ui.error(failure.getMessage());}});
        group.addView(row,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        return row;
    }
    private DesktopSettingsRow row(String name,String tag){DesktopSettingsRow row=new DesktopSettingsRow(ui,name,"",false);row.displayStyle();row.hideIcon();row.setTag(tag);row.setId(androidx.core.view.ViewCompat.generateViewId());return row;}
    private void writeSettings(Edit edit)throws IOException{
        try{
            String previous;
            synchronized(store){
                previous=store.current().mode;
                ScreensaverSettings next=edit.apply(store.current());
                store.save(next);
                settings=next;
            }
            error="";
            if(ScreensaverSettings.XIAOMI.equals(settings.mode))XiaomiScreensaver.sync(ui);
            else if(ScreensaverSettings.XIAOMI.equals(previous)){
                XiaomiScreensaver.requireDisableReady(ui);
                XiaomiScreensaver.sync(ui);
            }
        }catch(IOException failure){
            error=failure.getMessage();
            refresh();
            scene();
            throw failure;
        }
    }
    private void saveSettings(Edit edit)throws IOException{writeSettings(edit);draftMode="";refresh();scene();}
    void refresh(){
        if(settings==null||choose==null)return;ScreensaverSettings current=store.current();if(current!=null)settings=current;
        boolean external=ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode);
        externalStatus.setVisibility(external?View.VISIBLE:View.GONE);
        externalStatus.value(ExternalScreensaver.available(ui)?tr("已安装","Installed"):tr("未安装，选择时会提示","Not installed"));
        externalStatus.setAlpha(ExternalScreensaver.available(ui)?1f:.65f);
        boolean xiaomi=ScreensaverSettings.XIAOMI.equals(settings.mode);
        xiaomiStatus.setVisibility(xiaomi?View.VISIBLE:View.GONE);
        boolean xiaomiInstalled=XiaomiScreensaver.installed(ui);
        xiaomiStatus.value(!xiaomiInstalled?tr("未安装","Not installed"):ManagementAdb.get(ui).state()==AdbConnectionKeeper.State.CONNECTED?tr("已启用，系统闲置时启动","Enabled; starts on system idle"):tr("已安装，需连接 ADB","Installed; ADB required"));
        xiaomiStatus.setAlpha(xiaomiInstalled&&ManagementAdb.get(ui).state()==AdbConnectionKeeper.State.CONNECTED?1f:.65f);
        boolean custom=ScreensaverSettings.CUSTOM.equals(settings.mode);doubleOk.checked(DesktopKeyActions.SCREENSAVER.equals(new DesktopSettingsStore(ui).longBackAction()));choose.setVisibility(custom?View.VISIBLE:View.GONE);choose.tail(expanded?"settings-up":"arrow");library.setVisibility(custom&&expanded?View.VISIBLE:View.GONE);if(custom&&expanded&&materials!=null)materials.syncCatalog();time.setVisibility(settings.clockOnly()?View.GONE:View.VISIBLE);time.checked(settings.showTime);weather.checked(settings.showWeather);
        movieMedia.setVisibility(settings.movieWall()?View.VISIBLE:View.GONE);
        movieMedia.value(moviePanel.summary());
        boolean wall=settings.wall();
        wallMedia.setVisibility(wall?View.VISIBLE:View.GONE);
        if(wall){
            int count=WallpaperWall.ids(media.snapshot()).size();
            int columns=WallpaperWall.columns(count),rows=WallpaperWall.rows(count);
            wallMedia.value(count==0?tr("上传静态壁纸","Upload wallpapers"):
                count+tr(" 张"," images")+"  "+columns+" × "+rows);
        }
        boolean digital=settings.digitalMode();
        greetingText.setVisibility(settings.greetingMode()?View.VISIBLE:View.GONE);
        if(settings.greetingMode())greetingText.value(settings.greeting.heading(ui.chinese()));
        quote.setVisibility(digital?View.GONE:View.VISIBLE);
        quote.checked(!digital&&new DesktopSettingsStore(ui).showScreensaverQuote());
        analog.setVisibility(digital?View.VISIBLE:View.GONE);
        analog.checked(settings.clock.analog);
        analogStyle.setVisibility(settings.analogVisible()?View.VISIBLE:View.GONE);
        digitalLayout.setVisibility(digital&&!settings.clock.analog?View.VISIBLE:View.GONE);
        calendar.setVisibility(digital?View.VISIBLE:View.GONE);
        calendar.checked(settings.clock.calendar);
        lunar.setVisibility(settings.lunarAvailable()?View.VISIBLE:View.GONE);
        lunar.checked(settings.clock.lunar);
        seconds.setVisibility(digital&&!settings.largeDateVisible()?View.VISIBLE:View.GONE);
        seconds.checked(settings.clock.seconds);
        WallpaperCatalog catalog=media.snapshot();
        boolean images=settings.rotating()&&settings.selection.has(catalog,false);
        interval.setVisibility(images?View.VISIBLE:View.GONE);
        if(!images)intervalEditor.setVisibility(View.GONE);
        fadeRow.setVisibility(images?View.VISIBLE:View.GONE);
        if(images){
            fadeSlider.setProgress(settings.fadeMillis/100);
            renderFade(settings.fadeMillis);
        }else if(fadeSlider.hasFocus()){
            if(choose.getVisibility()==View.VISIBLE)choose.requestFocusFromTouch();else content.requestFocusFromTouch();
        }
        interval.tail(intervalEditor.getVisibility()==View.VISIBLE?"settings-up":"arrow");
        interval.value(WallpaperRotation.label(settings.imageSeconds,ui.chinese()));
        boolean video=settings.hasVideo(catalog);
        sound.setVisibility(video?View.VISIBLE:View.GONE);sound.checked(settings.sound);
        volume.setVisibility(video&&settings.sound?View.VISIBLE:View.GONE);
        volume.value(settings.volume+"%");
        flipSeconds.setVisibility(settings.flipping()?View.VISIBLE:View.GONE);flipSeconds.checked(settings.flipShowSeconds);flipSound.setVisibility(settings.flipping()?View.VISIBLE:View.GONE);flipSound.checked(settings.flipSound);
        boolean positionFocused=timePosition.hasFocus();if(settings.flipping()&&timePosition.getVisibility()==View.VISIBLE){timePosition.cancel(false);draftTimePosition="";}
        timePosition.setVisibility(!settings.greetingMode()&&!settings.flipping()&&!settings.composedClock()&&(settings.showTime||settings.clockOnly())?View.VISIBLE:View.GONE);weatherPosition.setVisibility(!settings.greetingMode()&&settings.showWeather?View.VISIBLE:View.GONE);
        WallpaperCatalog.Entry entry=media.snapshot().find(selected());choose.value(settings.rotating()?tr("已选 "+settings.selection.ids.size()+" 项",settings.selection.ids.size()+" selected"):ScreensaverSettings.NO_MEDIA.equals(selected())?ScreensaverSettings.blackBackgroundLabel(ui.chinese()):entry==null?tr("素材不可用","Unavailable"):entry.label(ui.chinese()));waiting.refresh();content.refresh();timePosition.refresh();weatherPosition.refresh();analogStyle.refresh();digitalLayout.refresh();rewired.run();if(positionFocused&&settings.flipping())flipSeconds.requestFocus();
        if(external||xiaomi){
            choose.setVisibility(View.GONE);library.setVisibility(View.GONE);interval.setVisibility(View.GONE);intervalEditor.setVisibility(View.GONE);fadeRow.setVisibility(View.GONE);
            sound.setVisibility(View.GONE);volume.setVisibility(View.GONE);flipSeconds.setVisibility(View.GONE);flipSound.setVisibility(View.GONE);quote.setVisibility(View.GONE);
            analog.setVisibility(View.GONE);analogStyle.setVisibility(View.GONE);digitalLayout.setVisibility(View.GONE);calendar.setVisibility(View.GONE);lunar.setVisibility(View.GONE);seconds.setVisibility(View.GONE);
            time.setVisibility(View.GONE);timePosition.setVisibility(View.GONE);weather.setVisibility(View.GONE);weatherPosition.setVisibility(View.GONE);movieMedia.setVisibility(View.GONE);wallMedia.setVisibility(View.GONE);
        }
    }
    private void renderFade(int millis){
        String text=String.format(Locale.ROOT,"%.1fs",millis/1000f);
        fadeValue.setText(text);
        fadeSlider.setContentDescription(tr("屏保图片淡入时间","Screensaver image fade")+"  "+text);
    }
    private void styleFade(){
        if(fadeSlider==null||fadeRow==null||fadeLabel==null||fadeValue==null)return;
        boolean focused=fadeSlider.hasFocus()&&fadeSlider.hasWindowFocus();
        fadeRow.setActivated(focused);
        fadeLabel.setTextColor(focused?UiPalette.INK:UiPalette.TEXT);
        fadeValue.setTextColor(focused?UiPalette.INK_SECONDARY:UiPalette.SECONDARY);
        SettingsFocusMotion.row(fadeRow,focused);
    }
    private void saveFade(int millis){
        try{
            saveSettings(current->current.fadeMillis(millis));
            PhoneSettingsSession.get(ui).configurationChanged();
        }catch(IOException failure){ui.error(failure.getMessage());}
    }
    private void openGreeting(){
        if(greetings==null){
            greetings=new SaverLibrarySheet(ui,this::scene,rewired,this::finishGreeting);
            group.addView(greetings,new LinearLayout.LayoutParams(-1,-2));
        }
        greetings.open(SaverLibrary.get(ui).previewId(settings.greeting.artwork));
        content.setVisibility(View.GONE);
        rewired.run();
        scene();
    }
    private void finishGreeting(){
        if(greetings!=null)greetings.close();
        content.setVisibility(View.VISIBLE);
        refresh();
        scene();
        View trigger=content.findViewWithTag("appearance-saver-content");
        if(trigger!=null&&trigger.isShown())trigger.requestFocusFromTouch();
    }
    private SaverGreeting greetingPreview(SaverGreeting base){
        SaverLibrary repository=SaverLibrary.get(ui);
        String id=repository.previewId(greetings!=null&&greetings.opened()?greetings.focusedId():base.artwork);
        if(previewBase!=base||previewGreeting==null||!id.equals(previewGreeting.artwork)){
            previewBase=base;
            previewGreeting=repository.preview(base,id);
        }
        return previewGreeting;
    }
    private void scene(){if(settings==null)return;ScreensaverSettings shown=draftMode.isEmpty()?settings:settings.content(draftMode);if(shown.greetingMode())shown=shown.greeting(greetingPreview(shown.greeting));if(!draftTimePosition.isEmpty())shown=shown.timePosition(draftTimePosition);if(!draftWeatherPosition.isEmpty())shown=shown.weatherPosition(draftWeatherPosition);if(!draftAnalogStyle.isEmpty())shown=shown.clock(shown.clock.style(draftAnalogStyle));if(!draftDigitalLayout.isEmpty())shown=shown.clock(shown.clock.layout(draftDigitalLayout));preview.show(shown,candidate);}
    DesktopMediaLibrary library(){return materials;}
    void rotationApplied(){settings=store.current();finishMediaSelection();}
    void showPreview(){scene();}
    boolean drafting(){if(settings==null||content==null)return false;return !candidate.isEmpty()&&!candidate.equals(settings.mediaId)||content.drafting()||timePosition.drafting()||weatherPosition.drafting()||analogStyle.drafting()||digitalLayout.drafting();}
    private DisplayAppearanceChoice[] choices(){return new DisplayAppearanceChoice[]{content,waiting,timePosition,weatherPosition,analogStyle,digitalLayout};}
    String error(){if(!error.isEmpty())return error;for(DisplayAppearanceChoice choice:choices())if(choice!=null&&!choice.error().isEmpty())return choice.error();return "";}
    boolean contains(View view){while(view!=null){if(view==group)return true;view=view.getParent() instanceof View?(View)view.getParent():null;}return false;}
    private boolean apply(){
        if(candidate.isEmpty())return false;
        try{
            writeSettings(current->current.media(candidate));
            finishMediaSelection();
            ui.success(tr("屏保素材已应用","Screensaver media applied"));
            return true;
        }catch(IOException error){
            ui.error(error.getMessage());
            return false;
        }
    }
    private void finishMediaSelection(){
        candidate="";
        draftMode="";
        expanded=false;
        refresh();
        scene();
        choose.post(choose::requestFocusFromTouch);
    }
    void wallImported(){refresh();scene();PhoneSettingsSession.get(ui).configurationChanged();}
    void imported(String id,boolean apply)throws IOException{
        WallpaperCatalog.Entry entry=media.snapshot().find(id);
        if(entry==null)throw new IOException("素材不可用");
        if(apply){
            writeSettings(current->current.media(id));
            finishMediaSelection();
            return;
        }
        candidate=id;
        expanded=true;
        materials.chooseType(id);
        renderLibrary();
        refresh();
        scene();
        materials.focus(id);
    }
    boolean back(){
        if(greetings!=null&&greetings.opened()){finishGreeting();return true;}
        if(intervalEditor!=null&&intervalEditor.getVisibility()==View.VISIBLE){
            intervalEditor.setVisibility(View.GONE);refresh();interval.requestFocusFromTouch();return true;
        }
        for(DisplayAppearanceChoice choice:choices())if(choice!=null&&choice.back())return true;if(expanded){expanded=false;renderLibrary();refresh();choose.requestFocusFromTouch();return true;}if(!candidate.isEmpty()){candidate="";refresh();scene();return true;}return false;}
    void pause(){for(DisplayAppearanceChoice choice:choices())if(choice!=null)choice.cancel(false);if(greetings!=null)greetings.close();draftMode=draftTimePosition=draftWeatherPosition=draftAnalogStyle=draftDigitalLayout="";}
    private String selected(){return candidate.isEmpty()?settings.customMediaId(media.snapshot()):candidate;}
    private void renderLibrary(){if(materials!=null&&expanded)materials.render();}
    private void refreshSelection(){if(materials!=null)materials.refreshSelection();}
    void refreshNames(){if(materials!=null)materials.refreshNames();WallpaperCatalog.Entry entry=media.snapshot().find(selected());if(choose!=null&&entry!=null&&!settings.rotating())choose.value(entry.label(ui.chinese()));}
    void refreshLibrary(){if(materials!=null&&expanded)materials.refreshThumbnails();}
    void save(Bundle state){state.putString("saver-media-candidate",candidate);state.putBoolean("saver-library-open",expanded);if(materials!=null)materials.save(state);}
    void restore(Bundle state){if(state==null)return;candidate=state.getString("saver-media-candidate","");WallpaperCatalog catalog=media.snapshot();if(WallpaperCatalog.DEFAULT.equals(candidate)||!ScreensaverSettings.NO_MEDIA.equals(candidate)&&catalog.find(candidate)==null||catalog.builtinHidden(candidate,true))candidate="";expanded=state.getBoolean("saver-library-open");if(materials!=null)materials.restore(state);refresh();}

    void destroy(){if(materials!=null)materials.destroy();if(greetings!=null)greetings.close();}
}
