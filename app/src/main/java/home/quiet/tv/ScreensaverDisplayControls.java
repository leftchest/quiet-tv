package home.quiet.tv;

import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** Confirmed screensaver media applies inside the desktop settings column. */
final class ScreensaverDisplayControls {
    private interface Edit {ScreensaverSettings apply(ScreensaverSettings current);}
    interface Preview {void show(ScreensaverSettings settings,String candidate);}
    private final ManagementUi ui;
    private final LinearLayout waitGroup,contentGroup,styleGroup;
    private final ScreensaverStore store;
    private final WallpaperStore media;
    private final Preview preview;
    private final Runnable rewired;
    private final DesktopMediaImportPanel importer;
    private ScreensaverSettings settings;
    private DisplayAppearanceChoice waiting,content,timePosition,digitalPosition,weatherPosition,analogStyle,digitalLayout;
    private DesktopSettingsRow choose,doubleOk,sound,volume,quote,analog,calendar,lunar,seconds,flipSeconds,flipSound;
    private DesktopSettingsRow greetingArtwork,greetingText,wallMedia,movieMedia,interval,externalStatus,xiaomiStatus;
    private LinearLayout fadeRow;
    private SeekBar fadeSlider;
    private TextView fadeLabel,fadeValue;
    private WallpaperIntervalEditor intervalEditor;
    private FeiniuMovieWallPanel moviePanel;
    private LinearLayout library;
    private DesktopMediaLibrary materials;
    private SaverLibrarySheet greetings;
    private SaverGreeting previewBase,previewGreeting;
    private String candidate="",draftMode="",draftTimePosition="",draftWeatherPosition="",draftAnalogStyle="",draftDigitalLayout="",greetingDraft="",error="";
    private boolean expanded;
    ScreensaverDisplayControls(ManagementUi ui,LinearLayout waitGroup,LinearLayout contentGroup,
            LinearLayout styleGroup,DesktopMediaImportPanel importer,Preview preview,Runnable rewired){
        this.ui=ui;this.waitGroup=waitGroup;this.contentGroup=contentGroup;this.styleGroup=styleGroup;
        this.importer=importer;this.preview=preview;this.rewired=rewired;store=ScreensaverStore.get(ui);media=WallpaperStore.get(ui);
        read();
    }
    private int p(float value){return ui.px(value*.75f);}
    private String tr(String zh,String en){return ui.tr(zh,en);}
    private TextView label(String text,float size){TextView view=ui.label(text,12);view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,p(size));view.setTextColor(UiPalette.SECONDARY);return view;}
    private void read(){
        waitGroup.removeAllViews();
        try{settings=store.snapshot(media.snapshot());error="";build();}
        catch(IOException failure){
            error=tr("屏保设置无法读取，原配置已保留","Unable to read screensaver settings");
            waitGroup.addView(label(error,15.36f));
            waitGroup.addView(ui.button(tr("重新读取","Read again"),this::read));
        }
    }
    private void build(){
        int[] waits=ScreensaverSettings.IDLE_SECONDS;
        String[] waitValues=new String[waits.length],waitNames=new String[waits.length];
        for(int i=0;i<waits.length;i++){
            waitValues[i]=String.valueOf(waits[i]);
            waitNames[i]=ScreensaverSettings.idleLabel(waits[i],ui.chinese());
        }
        DisplayAppearanceChoice.Preview bridge=new DisplayAppearanceChoice.Preview(){
            public void value(String key,Object value){
                String text=String.valueOf(value);
                switch(key){
                    case "saver-content":draftMode=text;break;
                    case "saver-clock-position":
                    case "saver-digital-position":draftTimePosition=text;break;
                    case "saver-weather-position":draftWeatherPosition=text;break;
                    case "saver-analog-style":draftAnalogStyle=text;break;
                    case "saver-digital-layout":draftDigitalLayout=text;break;
                }
                scene();
            }
            public void clear(String key){value(key,"");}
        };
        waiting=new DisplayAppearanceChoice(ui,"saver-wait",tr("自动屏保","Auto screensaver"),waitValues,waitNames,
            new DisplayAppearanceChoice.Access(){
                public String read(){return String.valueOf(settings.idleSeconds);}
                public void save(String value)throws IOException{
                    int seconds=Integer.parseInt(value);
                    if(ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode)){
                        int safe=ExternalScreensaver.safeIdleSeconds(ui,seconds);
                        if(safe<0)throw new IOException(tr("系统屏保等待时间过短，无法安全启动 Aerial Views","The system screensaver timeout is too short to start Aerial Views safely"));
                        saveSettings(current->current.waitSeconds(safe));
                        return;
                    }
                    saveSettings(current->current.waitSeconds(seconds));
                }
            },false,bridge,rewired).twoColumns().immediateSwitch();
        doubleOk=row(tr("长按返回键进屏保","Long-press Back for screensaver"),"saver-double-ok");
        doubleOk.setOnClickListener(v->{
            try{
                boolean enabled=!doubleOk.checked();
                new DesktopSettingsStore(ui).savePhoneValue(DesktopSettingsStore.LONG_BACK_ACTION,enabled?DesktopKeyActions.SCREENSAVER:DesktopKeyActions.NONE);
                refresh();scene();PhoneSettingsSession.get(ui).configurationChanged();
            }catch(IOException failure){ui.error(failure.getMessage());}
        });
        waitGroup.addView(waiting);
        waitGroup.addView(doubleOk,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        content=new DisplayAppearanceChoice(ui,"saver-content",tr("屏保类型","Screensaver type"),
            new String[]{ScreensaverSettings.FOLLOW,ScreensaverSettings.CLOCK,ScreensaverSettings.FLIP,
                ScreensaverSettings.WALL,ScreensaverSettings.MOVIE_WALL,ScreensaverSettings.GREETING,ScreensaverSettings.CUSTOM,
                ScreensaverSettings.XIAOMI,ScreensaverSettings.AERIAL_VIEWS},
            new String[]{tr("跟随桌面","Follow desktop"),tr("时钟","Clock"),tr("翻页时钟","Flip clock"),
                tr("壁纸墙","Wallpaper wall"),tr("影视墙","Movie poster wall"),tr("节日祝福","Holiday greetings"),tr("自定义","Custom"),
                tr("小米屏保","Xiaomi screensaver"),tr("Aeri屏保","Aerial Views")},
            new DisplayAppearanceChoice.Access(){
                public String read(){return settings.mode;}
                public void save(String value)throws IOException{
                    if(ScreensaverSettings.AERIAL_VIEWS.equals(value)){
                        if(!ExternalScreensaver.available(ui))throw new IOException(tr("请先安装 Aerial Views 屏保程序","Install Aerial Views first"));
                        int idle=ExternalScreensaver.safeIdleSeconds(ui,settings.idleSeconds);
                        if(idle<0)throw new IOException(tr("系统屏保等待时间过短，无法安全启动 Aerial Views","The system screensaver timeout is too short to start Aerial Views safely"));
                        writeSettings(current->current.content(value).waitSeconds(idle));
                        candidate="";draftMode="";expanded=false;
                        refresh();scene();
                        return;
                    }
                    if(ScreensaverSettings.XIAOMI.equals(value)){
                        if(!XiaomiScreensaver.installed(ui))throw new IOException(tr("未安装小米屏保","Xiaomi screensaver is not installed"));
                        if(ManagementAdb.get(ui).state()!=AdbConnectionKeeper.State.CONNECTED)throw new IOException(tr("请先在 ADB 管理中连接电视","Connect ADB first"));
                        writeSettings(current->current.content(value));
                        candidate="";draftMode="";expanded=false;
                        refresh();scene();
                        return;
                    }
                    writeSettings(current->current.content(value));
                    candidate="";draftMode="";expanded=false;
                    refresh();scene();
                }
            },false,bridge,rewired).twoColumns().immediateSwitch().thumbnails(mode->materials==null?null:materials.modeThumbnail(mode,settings));
        contentGroup.addView(content);
        externalStatus=row(tr("Aerial Views 屏保","Aerial Views screensaver"),"saver-external-status");
        externalStatus.setFocusable(false);
        externalStatus.setClickable(false);
        contentGroup.addView(externalStatus,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        xiaomiStatus=row(tr("小米屏保","Xiaomi screensaver"),"saver-xiaomi-status");
        xiaomiStatus.setFocusable(false);
        xiaomiStatus.setClickable(false);
        contentGroup.addView(xiaomiStatus,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        greetingArtwork=row(tr("节日素材","Holiday artwork"),"saver-greeting-artwork");
        greetingArtwork.setOnClickListener(v->{if(greetingOpen())finishGreeting();else openGreeting();});
        greetingArtwork.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN)stepGreetingArtwork(key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1);
            return true;
        });
        greetingArtwork.setOnFocusChangeListener((view,focused)->{
            if(focused||greetingOpen()||greetingDraft.isEmpty())return;
            greetingDraft="";refresh();scene();
        });
        styleGroup.addView(greetingArtwork,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        greetingText=row(tr("祝福文字","Greeting text"),"saver-greeting-text");
        greetingText.tail("arrow");greetingText.setOnClickListener(v->editGreeting());
        styleGroup.addView(greetingText,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        flipSeconds=toggle(tr("显示秒","Show seconds"),"saver-flip-seconds",current->current.flipSeconds(!current.flipShowSeconds));
        flipSound=toggle(tr("翻页声音","Flip sound"),"saver-flip-sound",current->current.flipSound(!current.flipSound));
        analog=toggle(tr("模拟时钟","Analog clock"),"saver-analog",current->current.clock(current.clock.analog(!current.clock.analog)));
        analogStyle=clockChoice(true,bridge);
        styleGroup.addView(analogStyle);
        digitalLayout=clockChoice(false,bridge);
        styleGroup.addView(digitalLayout);
        calendar=toggle(tr("日历","Calendar"),"saver-calendar",current->current.clock(current.clock.calendar(!current.clock.calendar)));
        lunar=toggle(tr("显示农历","Show lunar date"),"saver-lunar",current->current.clock(current.clock.lunar(!current.clock.lunar)));
        seconds=toggle(tr("显示秒","Show seconds"),"saver-seconds",current->current.clock(current.clock.seconds(!current.clock.seconds)));
        choose=row(tr("选择屏保素材","Screensaver media"),"saver-media");
        choose.tail("arrow");
        choose.setOnClickListener(v->{
            expanded=!expanded;
            if(expanded)materials.chooseType(selected());
            else candidate="";
            renderLibrary();refresh();scene();
            if(expanded)materials.focusSelected();
        });
        styleGroup.addView(choose,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        materials=new DesktopMediaLibrary(ui,"screensaver",importer,new DesktopMediaLibrary.Actions(){public String selected(){return ScreensaverDisplayControls.this.selected();}public boolean select(String id){candidate=id;return apply();}public void imported(String id,boolean apply)throws IOException{ScreensaverDisplayControls.this.imported(id,apply);}public void removed(){candidate="";settings=store.current();refresh();scene();choose.requestFocusFromTouch();}},rewired);library=materials.library;styleGroup.addView(library);
        interval=row(tr("图片轮换间隔","Image interval"),"saver-rotation-interval");
        styleGroup.addView(interval,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        intervalEditor=new WallpaperIntervalEditor(ui,ui.unit,ui.chinese(),settings.imageSeconds,seconds->{
            try{
                saveSettings(current->current.interval(seconds));
            }catch(IOException failure){ui.error(failure.getMessage());}
        },rewired);
        intervalEditor.setVisibility(View.GONE);
        styleGroup.addView(intervalEditor,new LinearLayout.LayoutParams(-1,-2));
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
        styleGroup.addView(fadeRow,new LinearLayout.LayoutParams(-1,ui.px(42)));
        interval.setOnClickListener(v->{
            boolean open=intervalEditor.getVisibility()!=View.VISIBLE;
            if(open)intervalEditor.reset(settings.imageSeconds);
            intervalEditor.setVisibility(open?View.VISIBLE:View.GONE);
            refresh();
        });
        wallMedia=row(tr("壁纸素材","Wallpapers"),"saver-wall-media");
        wallMedia.tail("arrow");
        wallMedia.setOnClickListener(v->importer.show("wall","image",(target,id,apply)->wallImported()));
        styleGroup.addView(wallMedia,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        moviePanel=new FeiniuMovieWallPanel(ui);
        movieMedia=row(tr("电影海报来源","Movie poster source"),"saver-movie-media");
        movieMedia.setOnClickListener(moviePanel::open);
        final Runnable updateMovies=()->{
            String value=moviePanel.summary();
            if(value.equals(movieMedia.value()))return;
            movieMedia.value(value);
            if(settings.movieWall())rewired.run();
        };
        movieMedia.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View view){FeiniuMovieWall.get(ui).addStatusListener(updateMovies);updateMovies.run();}
            public void onViewDetachedFromWindow(View view){FeiniuMovieWall.get(ui).removeStatusListener(updateMovies);}
        });
        styleGroup.addView(movieMedia,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        timePosition=positionChoice(true,false,bridge);styleGroup.addView(timePosition);
        digitalPosition=positionChoice(true,true,bridge);styleGroup.addView(digitalPosition);
        weatherPosition=positionChoice(false,false,bridge);styleGroup.addView(weatherPosition);
        sound=row(tr("屏保声音","Screensaver sound"),"saver-sound");sound.setOnClickListener(v->{try{saveSettings(current->current.sound(!current.sound));}catch(IOException error){ui.error(error.getMessage());}});styleGroup.addView(sound,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        String volumeTitle=tr("屏保音量","Screensaver volume");
        volume=row(volumeTitle,"saver-volume");
        volume.setOnClickListener(v->VideoVolumeDialog.show(ui,ui.unit,ui.chinese(),volumeTitle,settings.volume,
                (canvas,paint)->ui.drawSheetBackdrop(canvas),ui::filterSheetBackdrop,level->{
                    saveSettings(current->current.volume(level));
                }));
        styleGroup.addView(volume,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        quote=row(tr("显示每日格言","Show daily quote"),"saver-quote");
        quote.setOnClickListener(v->{
            try{
                new DesktopSettingsStore(ui).savePhoneValue(DailyQuote.SAVER,!quote.checked());
                PhoneSettingsSession.get(ui).configurationChanged();
                refresh();
                scene();
            }catch(IOException failure){ui.error(failure.getMessage());}
        });
        styleGroup.addView(quote,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        refresh();
    }
    private DisplayAppearanceChoice positionChoice(boolean clock,boolean required,DisplayAppearanceChoice.Preview bridge){
        String key=required?"saver-digital-position":clock?"saver-clock-position":"saver-weather-position";
        String title=required?tr("时钟位置","Clock position"):clock?tr("时钟","Clock"):tr("天气","Weather");
        String[] values=required?ScreensaverSettings.POSITIONS:ScreensaverSettings.PLACEMENTS;
        String[] names=new String[values.length];
        for(int i=0;i<values.length;i++){
            switch(values[i]){
                case ScreensaverSettings.TOP_LEFT:names[i]=tr("左上角","Top left");break;
                case ScreensaverSettings.TOP_RIGHT:names[i]=tr("右上角","Top right");break;
                case ScreensaverSettings.CENTER:names[i]=tr("居中","Center");break;
                case ScreensaverSettings.BOTTOM_LEFT:names[i]=tr("左下角","Bottom left");break;
                case ScreensaverSettings.BOTTOM_RIGHT:names[i]=tr("右下角","Bottom right");break;
                case "off":names[i]=tr("关闭","Off");break;
            }
        }
        return new DisplayAppearanceChoice(ui,key,title,values,names,new DisplayAppearanceChoice.Access(){
            public String read(){
                if(required)return settings.timePosition;
                if(clock)return settings.showTime?settings.timePosition:"off";
                return settings.showWeather?settings.weatherPosition:"off";
            }
            public void save(String value)throws IOException{
                // Moving the standalone clock must not enable the clock overlay in other modes.
                saveSettings(current->required?current.timePosition(value):current.placement(clock,value));
            }
        },false,bridge,rewired).twoColumns().immediateSwitch();
    }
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
            },false,bridge,rewired).twoColumns().immediateSwitch();
    }
    private void editGreeting(){
        SaverGreeting original=settings.greeting;
        ManagementUi.Sheet sheet=ui.new Sheet(tr("祝福文字","Greeting text"));
        sheet.settingsLayout(tr("取消","Cancel"),sheet.dialog::dismiss);
        sheet.contentWidth(408,448);
        EditText title=greetingField(sheet,tr("标题","Title"),original.title,
                new SaverGreeting(original.theme,"","").heading(ui.chinese()),SaverGreeting.TITLE_LIMIT);
        EditText wish=greetingField(sheet,tr("祝福语","Message"),original.message,tr("输入祝福语","Enter a message"),SaverGreeting.MESSAGE_LIMIT);
        sheet.settingsActions(true);
        sheet.action(tr("保存","Save"),()->{
            try{
                saveSettings(current->{
                    if(!current.greetingMode()||current.greeting!=original)
                        throw new IllegalArgumentException(tr("祝福已更改，请重新打开","Greeting changed. Reopen to edit."));
                    return current.greeting(original.text(title.getText().toString(),wish.getText().toString()));
                });
                sheet.dialog.dismiss();
            }catch(IOException|IllegalArgumentException problem){ui.error(problem.getMessage());}
        });
        sheet.dialog.setOnDismissListener(d->{if(greetingText.isShown())greetingText.requestFocusFromTouch();});
        sheet.show(title);
    }
    private EditText greetingField(ManagementUi.Sheet sheet,String name,String value,String hint,int max){
        sheet.body.addView(ui.muted(name,12));
        EditText input=ui.input(value,hint);input.setContentDescription(name);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,ui.px(42));
        size.topMargin=ui.px(4);size.bottomMargin=ui.px(10);sheet.body.addView(input,size);
        return input;
    }
    private DesktopSettingsRow toggle(String title,String tag,Edit edit){
        DesktopSettingsRow row=toggleRow(title,tag,edit);
        styleGroup.addView(row,new LinearLayout.LayoutParams(-1,ui.px(44.72f)));
        return row;
    }
    private DesktopSettingsRow toggleRow(String title,String tag,Edit edit){
        DesktopSettingsRow row=row(title,tag);
        row.setOnClickListener(v->{try{saveSettings(edit);}catch(IOException failure){ui.error(failure.getMessage());}});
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
            PhoneSettingsSession.get(ui).configurationChanged();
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
    private void renderFade(int millis){
        String text=String.format(java.util.Locale.ROOT,"%.1fs",millis/1000f);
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
    void refresh(){
        if(settings==null||choose==null)return;ScreensaverSettings current=store.current();if(current!=null)settings=current;
        boolean greeting=settings.greetingMode();
        boolean custom=ScreensaverSettings.CUSTOM.equals(settings.mode);
        if(!custom){candidate="";expanded=false;}
        if(!greeting&&greetingOpen())greetings.close();
        greetingArtwork.setVisibility(greeting?View.VISIBLE:View.GONE);
        updateGreetingArtworkRow();
        greetingText.setVisibility(greeting?View.VISIBLE:View.GONE);
        greetingText.value(greetingPreview(settings.greeting).heading(ui.chinese()));
        doubleOk.checked(DesktopKeyActions.SCREENSAVER.equals(new DesktopSettingsStore(ui).longBackAction()));
        boolean external=ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode);
        externalStatus.setVisibility(external?View.VISIBLE:View.GONE);
        boolean externalReady=ExternalScreensaver.available(ui);
        String externalState=!externalReady?tr("未安装或未启用","Not installed or disabled"):
            settings.idleSeconds<=0?tr("自动屏保已关闭","Auto screensaver is off"):
            ExternalScreensaver.safeIdleSeconds(ui,settings.idleSeconds)<0?tr("系统屏保时间过短","System screensaver timeout is too short"):
            tr("已启用，系统闲置时启动","Enabled; starts on system idle");
        externalStatus.value(externalState);
        externalStatus.setAlpha(externalReady&&settings.idleSeconds>0&&ExternalScreensaver.safeIdleSeconds(ui,settings.idleSeconds)>=0?1f:.65f);
        boolean xiaomi=ScreensaverSettings.XIAOMI.equals(settings.mode);
        xiaomiStatus.setVisibility(xiaomi?View.VISIBLE:View.GONE);
        boolean xiaomiInstalled=XiaomiScreensaver.installed(ui);
        boolean xiaomiReady=xiaomiInstalled&&ManagementAdb.get(ui).state()==AdbConnectionKeeper.State.CONNECTED;
        String xiaomiState=!xiaomiInstalled?tr("未安装","Not installed"):
            !xiaomiReady?tr("已安装，需连接 ADB","Installed; ADB required"):
            settings.idleSeconds<=0?tr("自动屏保已关闭","Auto screensaver is off"):
            tr("已启用，系统闲置时启动","Enabled; starts on system idle");
        xiaomiStatus.value(xiaomiState);
        xiaomiStatus.setAlpha(xiaomiReady&&settings.idleSeconds>0?1f:.65f);
        choose.setVisibility(custom?View.VISIBLE:View.GONE);
        choose.tail(expanded?"settings-up":"arrow");
        library.setVisibility(expanded?View.VISIBLE:View.GONE);
        if(expanded)materials.syncCatalog();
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
        quote.setVisibility(greeting||digital?View.GONE:View.VISIBLE);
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
        boolean positionFocused=timePosition.hasFocus()||digitalPosition.hasFocus()||weatherPosition.hasFocus();
        positionVisible(timePosition,!greeting&&!settings.clockOnly());
        positionVisible(digitalPosition,digital&&!settings.composedClock());
        positionVisible(weatherPosition,!greeting);
        WallpaperCatalog.Entry entry=catalog.find(selected());
        choose.value(settings.rotating()?tr("已选 "+settings.selection.ids.size()+" 项",settings.selection.ids.size()+" selected"):
            ScreensaverSettings.NO_MEDIA.equals(selected())?ScreensaverSettings.blackBackgroundLabel(ui.chinese()):
            entry==null?tr("素材不可用","Unavailable"):entry.label(ui.chinese()));
        if(external||xiaomi){
            choose.setVisibility(View.GONE);library.setVisibility(View.GONE);interval.setVisibility(View.GONE);intervalEditor.setVisibility(View.GONE);fadeRow.setVisibility(View.GONE);
            sound.setVisibility(View.GONE);volume.setVisibility(View.GONE);flipSeconds.setVisibility(View.GONE);flipSound.setVisibility(View.GONE);quote.setVisibility(View.GONE);
            analog.setVisibility(View.GONE);analogStyle.setVisibility(View.GONE);digitalLayout.setVisibility(View.GONE);calendar.setVisibility(View.GONE);lunar.setVisibility(View.GONE);seconds.setVisibility(View.GONE);
            timePosition.setVisibility(View.GONE);digitalPosition.setVisibility(View.GONE);weatherPosition.setVisibility(View.GONE);movieMedia.setVisibility(View.GONE);wallMedia.setVisibility(View.GONE);greetingArtwork.setVisibility(View.GONE);greetingText.setVisibility(View.GONE);
        }
        for(DisplayAppearanceChoice choice:choices())choice.refresh();
        rewired.run();
        if(positionFocused&&!timePosition.hasFocus()&&!digitalPosition.hasFocus()&&!weatherPosition.hasFocus()){
            if(settings.flipping())flipSeconds.requestFocus();
            else content.focusTrigger();
        }
    }
    private void positionVisible(DisplayAppearanceChoice row,boolean visible){
        if(!visible&&(row.hasFocus()||row.drafting()))row.cancel(false);
        row.setVisibility(visible?View.VISIBLE:View.GONE);
    }
    boolean styleAvailable(){return settings==null||!(ScreensaverSettings.XIAOMI.equals(settings.mode)||ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode));}
    String styleSummary(){
        if(settings==null)return tr("不可用","Unavailable");
        if(settings.greetingMode())return greetingText.value();
        if(settings.movieWall())return movieMedia.value();
        if(settings.wall())return wallMedia.value();
        if(ScreensaverSettings.CUSTOM.equals(settings.mode))return choose.value();
        if(settings.digitalMode()){
            String face=settings.analogVisible()?analogStyle.selectedName()+tr("表盘"," dial"):digitalLayout.selectedName();
            return settings.clock.calendar?face+"  "+tr("日历","Calendar"):face;
        }
        if(settings.flipping()){
            String digits=settings.flipShowSeconds?tr("时分秒","HH:MM:SS"):tr("时分","HH:MM");
            return settings.flipSound?digits+"  "+tr("翻页声音","Flip sound"):digits;
        }
        if(settings.showTime&&settings.showWeather)return tr("时钟  天气","Clock  Weather");
        if(settings.showTime)return tr("时钟","Clock");
        if(settings.showWeather)return tr("天气","Weather");
        return quote.checked()?tr("每日格言","Daily quote"):tr("仅背景","Background only");
    }
    private void openGreeting(){
        if(greetings==null){
            greetings=new SaverLibrarySheet(ui,this::scene,rewired,this::finishGreeting);
            styleGroup.addView(greetings,styleGroup.indexOfChild(greetingText),new LinearLayout.LayoutParams(-1,-2));
        }
        greetings.open(SaverLibrary.get(ui).previewId(!greetingDraft.isEmpty()?greetingDraft:settings.greeting.artwork));
        updateGreetingArtworkRow();rewired.run();scene();
    }
    private JSONArray greetingItems(){
        try{
            return SaverLibrary.get(ui).state(ui.chinese()).getJSONObject("saverLibrary").getJSONArray("items");
        }catch(JSONException unavailable){return new JSONArray();}
    }
    private String greetingArtworkSummary(){
        String current=!greetingDraft.isEmpty()?greetingDraft:settings.greeting.artwork;
        if(current.isEmpty())return tr("未选择","Not selected");
        JSONArray items=greetingItems();
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);
            if(item!=null&&current.equals(item.optString("id"))){
                String name=item.optString("name",tr("未下载","Not downloaded"));
                return item.optBoolean("ready")?name:name+tr("  未下载","  Not downloaded");
            }
        }
        return tr("未下载","Not downloaded");
    }
    private void updateGreetingArtworkRow(){
        if(greetingArtwork==null||settings==null)return;
        String summary=greetingArtworkSummary();
        greetingArtwork.value(greetingItems().length()>1?"‹  "+summary+"  ›":summary);
        greetingArtwork.tail("");
    }
    private void stepGreetingArtwork(int direction){
        JSONArray items=greetingItems();
        int length=items.length();
        if(length==0)return;
        if(greetingOpen())greetings.close();
        String current=!greetingDraft.isEmpty()?greetingDraft:settings.greeting.artwork;
        int index=-1;
        for(int i=0;i<length;i++){
            JSONObject item=items.optJSONObject(i);
            if(item!=null&&current.equals(item.optString("id"))){index=i;break;}
        }
        if(index<0)index=direction>0?-1:0;
        for(int attempt=0;attempt<length;attempt++){
            index=(index+direction+length)%length;
            JSONObject item=items.optJSONObject(index);
            if(item==null)continue;
            String id=item.optString("id");
            if(!item.optBoolean("ready")){
                greetingDraft=id;KeyFeedback.moved(ui);refresh();scene();
                return;
            }
            SaverGreeting next=SaverLibrary.get(ui).preview(settings.greeting,id);
            if(!id.equals(next.artwork))continue;
            try{
                greetingDraft="";
                saveSettings(store->store.content(ScreensaverSettings.GREETING).greeting(next));
                KeyFeedback.moved(ui);
            }catch(IOException failure){ui.error(failure.getMessage());}
            return;
        }
    }
    boolean greetingOpen(){return greetings!=null&&greetings.opened();}
    boolean inGreeting(View focus){
        if(!greetingOpen())return false;
        for(View v=focus;v!=null;v=v.getParent() instanceof View?(View)v.getParent():null)if(v==greetings)return true;
        return false;
    }
    void collapseGreeting(){
        if(!greetingOpen())return;
        draftMode="";greetingDraft="";
        greetings.close();
        updateGreetingArtworkRow();
        rewired.run();
    }
    private void finishGreeting(){
        collapseGreeting();
        refresh();scene();
        if(greetingArtwork.isShown())greetingArtwork.requestFocusFromTouch();
    }
    String greetingHint(){
        if(greetingOpen())return greetings.hasFocus()?greetings.hint():"";
        if(settings!=null&&settings.greetingMode()&&greetingArtwork!=null&&greetingArtwork.hasFocus())
            return tr("左右切换  确定展开选项","Left/right to switch  OK to open options");
        return "";
    }
    private SaverGreeting greetingPreview(SaverGreeting base){
        SaverLibrary repository=SaverLibrary.get(ui);
        String id=repository.previewId(greetingOpen()?greetings.focusedId():!greetingDraft.isEmpty()?greetingDraft:base.artwork);
        SaverGreeting next=repository.ready(id)?repository.preview(base,id):repository.preview(SaverGreeting.DEFAULT,id);
        // Each identity change starts an async decode. Progress and focus redraws reuse the same candidate.
        if(previewBase!=base||previewGreeting==null||!id.equals(previewGreeting.artwork)
                ||!previewGreeting.theme.equals(next.theme)||!previewGreeting.title.equals(next.title)
                ||!previewGreeting.message.equals(next.message)||previewGreeting.sample!=next.sample){
            previewBase=base;
            previewGreeting=next;
        }
        return previewGreeting;
    }
    private void scene(){
        if(settings==null)return;
        ScreensaverSettings shown=greetingOpen()?settings.content(ScreensaverSettings.GREETING):
            draftMode.isEmpty()?settings:settings.content(draftMode);
        if(shown.greetingMode()){
            shown=shown.greeting(greetingPreview(shown.greeting));
            String heading=shown.greeting.heading(ui.chinese());
            if(greetingText!=null&&!heading.equals(greetingText.value())){
                greetingText.value(heading);
                rewired.run();
            }
        }
        if(!draftTimePosition.isEmpty()){
            if(!shown.clockOnly())shown=shown.placement(true,draftTimePosition);
            else if(shown.digitalMode()&&!"off".equals(draftTimePosition))shown=shown.timePosition(draftTimePosition);
        }
        if(!draftWeatherPosition.isEmpty())shown=shown.placement(false,draftWeatherPosition);
        if(!draftAnalogStyle.isEmpty())shown=shown.clock(shown.clock.style(draftAnalogStyle));
        if(!draftDigitalLayout.isEmpty())shown=shown.clock(shown.clock.layout(draftDigitalLayout));
        String focused=expanded?materials.focusedId():"";
        if(!focused.isEmpty()&&ScreensaverSettings.CUSTOM.equals(shown.mode))preview.show(shown.media(focused),"");
        else if(shown.greetingMode())preview.show(shown,greetingOpen()?greetings.pendingUpdateId():"");
        else preview.show(shown,candidate);
    }
    DesktopMediaLibrary library(){return materials;}
    void rotationApplied(){settings=store.current();finishMediaSelection();}
    void showPreview(){scene();}
    boolean drafting(){
        if(settings==null||content==null)return false;
        for(DisplayAppearanceChoice choice:choices())if(choice.drafting())return true;
        return !candidate.isEmpty()&&!candidate.equals(settings.mediaId);
    }
    DisplayAppearanceChoice[] choices(){
        return new DisplayAppearanceChoice[]{content,waiting,timePosition,digitalPosition,weatherPosition,analogStyle,digitalLayout};
    }
    String error(){if(!error.isEmpty())return error;for(DisplayAppearanceChoice choice:choices())if(choice!=null&&!choice.error().isEmpty())return choice.error();return "";}
    boolean contains(View view){while(view!=null){if(view==waitGroup||view==contentGroup||view==styleGroup)return true;view=view.getParent() instanceof View?(View)view.getParent():null;}return false;}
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
        materials.focusSelected();
    }
    boolean back(){
        if(greetingOpen()){finishGreeting();return true;}
        if(!greetingDraft.isEmpty()){greetingDraft="";refresh();scene();return true;}
        if(intervalEditor!=null&&intervalEditor.getVisibility()==View.VISIBLE){
            intervalEditor.setVisibility(View.GONE);refresh();interval.requestFocusFromTouch();return true;
        }
        for(DisplayAppearanceChoice choice:choices())if(choice!=null&&choice.back())return true;
        if(expanded||!candidate.isEmpty()){
            expanded=false;candidate="";refresh();scene();choose.requestFocusFromTouch();return true;
        }
        return false;
    }
    void pause(){collapseGreeting();greetingDraft="";for(DisplayAppearanceChoice choice:choices())if(choice!=null)choice.cancel(false);draftMode=draftTimePosition=draftWeatherPosition=draftAnalogStyle=draftDigitalLayout="";}
    private String selected(){return candidate.isEmpty()?settings.customMediaId(media.snapshot()):candidate;}
    private void renderLibrary(){if(materials!=null&&expanded)materials.render();}
    void refreshNames(){
        if(materials==null)return;
        materials.refreshNames();
        if(!ScreensaverSettings.CUSTOM.equals(settings.mode)||settings.rotating())return;
        WallpaperCatalog.Entry entry=media.snapshot().find(selected());
        if(entry!=null&&!entry.label(ui.chinese()).equals(choose.value())){
            choose.value(entry.label(ui.chinese()));
            rewired.run();
        }
    }
    void refreshLibrary(){if(materials!=null&&expanded)materials.refreshThumbnails();}
    void save(Bundle state){state.putString("saver-media-candidate",candidate);state.putBoolean("saver-library-open",expanded);if(materials!=null)materials.save(state);}
    void restore(Bundle state){if(state==null)return;candidate=state.getString("saver-media-candidate","");WallpaperCatalog catalog=media.snapshot();if(WallpaperCatalog.DEFAULT.equals(candidate)||catalog.find(candidate)==null||catalog.builtinHidden(candidate,true))candidate="";expanded=state.getBoolean("saver-library-open");if(materials!=null)materials.restore(state);refresh();}

    void destroy(){if(greetings!=null)greetings.close();if(materials!=null)materials.destroy();}
}
