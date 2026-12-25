package home.quiet.tv;

import android.content.Context;
import java.io.IOException;
import java.io.File;
import java.util.*;
import org.json.*;
import static home.quiet.components.ComponentManifest.WEATHER_STATIC;

/** Explicit phone fields over shared TV configuration. No arbitrary preference keys are accepted. */
final class PhoneSettingsConfiguration implements PhoneSettingsState.Source {
    private final Context context;
    private final String fallback;
    private final boolean chinese;
    private final Runnable changed,mediaNamesChanged;
    private final PhoneSettingsPreview preview;
    private final PhoneSettingsIcons icons;
    private final String scope=UUID.randomUUID().toString();
    private final PhoneSettingsFiles files;private final PhoneSettingsBackups backups;private final PhoneSettingsUpdates updates;private final PhoneSettingsHelp help;private final PhoneSettingsGeneral general;private final PhoneSettingsChildren children;private final PhoneSettingsApplications applications;private final PhoneSettingsActions actions;private final PhoneSettingsTasks tasks;private final PhoneSettingsMedia media;
    PhoneSettingsConfiguration(Context context,boolean chinese,String fallback,PhoneSettingsTasks tasks,Runnable changed,Runnable mediaNamesChanged,Runnable ended){this.context=context;this.chinese=chinese;this.fallback=fallback;this.tasks=tasks;this.changed=changed;this.mediaNamesChanged=mediaNamesChanged;icons=new PhoneSettingsIcons(context,tasks,scope,changed);actions=new PhoneSettingsActions(context);children=new PhoneSettingsChildren(context,changed);applications=new PhoneSettingsApplications(context,tasks,scope,changed,children.parent);general=new PhoneSettingsGeneral(context,tasks,scope,changed);preview=PhoneSettingsPreview.get(context);files=new PhoneSettingsFiles(context,tasks,scope,changed);backups=new PhoneSettingsBackups(context,tasks,scope,changed,ended,files);updates=new PhoneSettingsUpdates(context);help=new PhoneSettingsHelp(context,tasks,scope);media=new PhoneSettingsMedia(context,tasks,scope,fallback,changed,files,backups);}
    void offerFile(String id)throws IOException{files.offer(id);}
    public String[] domains(){return new String[]{"appearance","feedback","greeting","holiday","wallpaper","dock","buttons","weather","catalog","quick","screensaver","saverLibrary","movieWall","uploads","tasks","audio","power","apps","child","childUsage","quiz","parent","weatherInfo","boot","guard","management","inputs","systemSettings","cache","files","appFolders","backup","update","diagnostics","components","desktopSwitch","bootAds","icons"};}
    public Object lock(String domain){switch(domain){case "holiday":return HolidaySettings.LOCK;case "icons":return AppCoverStore.get(context);case "desktopSwitch":return DesktopSwitch.get(context);case "bootAds":return BootAdSettings.get(context);case "boot":return BootAppStore.class;case "inputs":case "guard":case "management":case "systemSettings":case "cache":return general;case "files":return files;case "backup":return backups;case "update":return updates;case "diagnostics":return help;case "child":case "childUsage":case "parent":return ChildModeStore.LOCK;case "quiz":return ChildQuizStore.LOCK;case "wallpaper":case "screensaver":return WallpaperStore.get(context);case "saverLibrary":return ScreensaverStore.get(context);case "buttons":return HomeButtonStore.LOCK;case "quick":return QuickControlStore.LOCK;case "movieWall":return FeiniuMovieWall.get(context);case "catalog":return preview;case "tasks":return tasks;default:return DesktopSettingsStore.MUTATIONS;}}
    public JSONObject read(String domain)throws IOException {
        DesktopSettingsStore desktop=new DesktopSettingsStore(context);
        try{
            switch(domain){
                case "appearance":boolean movieWallpaper=WallpaperStore.get(context).dailyMovieSelected();Calendar clockDay=Calendar.getInstance();return new JSONObject().put("homeBrightness",desktop.homeWallpaperBrightness()).put("homeBlur",desktop.homeWallpaperBlur()).put("homeBlurMode",WallpaperGpuSupport.available(context)?desktop.homeBlurMode():"uniform").put("homeFade",desktop.homeWallpaperFade())
                    .put("secondBlur",desktop.secondWallpaperBlur()).put("secondBrightness",desktop.secondWallpaperBrightness()).put("secondFade",desktop.secondWallpaperFade()).put("secondNames",desktop.showAllAppsNames()).put("secondHideHomeApps",desktop.hideHomeAppsOnSecondScreen()).put("recentApps",desktop.recentApps()).put("autoOpenUsb",desktop.autoOpenUsb()).put("showWatchTv",desktop.showWatchTv())
                    .put("topShelf",desktop.topShelf()).put("layout",desktop.layout()).put("iconSize",desktop.iconSize()).put("iconShape",desktop.iconShape()).put("secondFollowHome",desktop.secondFollowHome()).put("secondGridLimit",desktop.secondGridLimit()).put("secondShape",desktop.secondIconShape()).put("showTime",desktop.showTime()).put("showDate",desktop.showDate()).put("showSeconds",desktop.showSeconds()).put("showLunarDate",desktop.showLunarDate()).put("timeDisplay",desktop.timeDisplay()).put("dateDisplay",desktop.dateDisplay()).put("showMovieInfo",desktop.showMovieInfo(movieWallpaper)).put("showHomeQuote",desktop.showHomeQuote(movieWallpaper)).put("homeInfo",desktop.homeInfo(movieWallpaper)).put("showScreensaverQuote",desktop.showScreensaverQuote()).put("dailyQuote",dailyQuote()).put("lunarDate",desktop.showLunarDate()?LunarDate.screenText(clockDay):"").put("lunarDateFor",desktop.showLunarDate()?LunarDate.key(clockDay):"").put("homeApps",desktop.showHomeApps()).put("appNames",desktop.appTitlePosition()).put("appFocusStyle",desktop.appFocusStyle()).put("secondAppFocusStyle",desktop.secondAppFocusStyle());
                case "child":return children.configuration();case "childUsage":return children.usage();case "quiz":return children.quiz();case "parent":return children.parent.state();
                case "apps":return applications.state();case "icons":return icons.state();
                case "audio":return actions.audio();
                case "holiday":return holidayState(new HolidaySettings(context).read());
                case "power":return PhonePowerReceiver.state(context);
                case "feedback":return new JSONObject().put("keySounds",desktop.keySounds()).put("keySoundTheme",desktop.keySoundTheme().id).put("keySoundChoice",desktop.keySoundChoice())
                    .put("longBackAction",desktop.longBackAction()).put("doubleOkAction",desktop.doubleOkAction());
                case "greeting":return new JSONObject().put("greeting",desktop.greetingText(fallback)).put("automaticGreeting",DesktopSettingsStore.automaticGreeting(chinese,Calendar.getInstance().get(Calendar.HOUR_OF_DAY))).put("showGreeting",desktop.greetingEnabled()).put("showAvatar",desktop.avatarEnabled()).put("avatar",desktop.avatarFile().isEmpty()?"":"api/resources/avatar/"+desktop.avatarFile());
                case "wallpaper":{
                    WallpaperStore store=WallpaperStore.get(context);WallpaperCatalog catalog=store.snapshot();String mode=catalog.weather&&WeatherWallpaperMode.supported(context)?"weather":WallpaperCatalog.DAILY.equals(catalog.current)?"daily":catalog.rotating?"rotation":"fixed";
                    String staticPreview=HomeActivity.staticWeatherPreviewKey();
                    String selected=mode.equals("weather")?WeatherWallpaperMode.selected(context):"";
                    String engine=selected.isEmpty()?"none":!staticPreview.isEmpty()||"weather-static".equals(selected)?"static":"gpu";
                    boolean dynamicWeather=WallpaperGpuSupport.available(context),staticWeather=home.quiet.components.ComponentRepository.get(context).reason(WEATHER_STATIC).isEmpty();
                    String weatherMode=!dynamicWeather&&staticWeather?WEATHER_STATIC:dynamicWeather&&!staticWeather?"weather":store.preferStaticWeather()?WEATHER_STATIC:"weather";
                    return new JSONObject().put("weatherComponent",selected).put("weatherWallpaperMode",weatherMode).put("weatherEngine",engine).put("weatherStaticReady",WeatherWallpaperMode.staticReady(context)).put("wallpaperBuiltinHidden",catalog.wallpaperBuiltinHidden).put("wallpaper",catalog.current).put("wallMode",mode)
                        .put("wallRotationIds",new JSONArray(catalog.selection.ids)).put("wallSubset",catalog.subset())
                        .put("wallImageInterval",catalog.imageInterval()).put("dailySource",DailyWallpaperLoader.source(catalog)).put("dailyPending",store.dailyPending()).put("dailyWallpaper",dailyInfo()).put("rotation",WallpaperRotation.legacyMinutes(catalog.rotationSeconds)).put("rotationSeconds",catalog.rotationSeconds).put("wallVideo",catalog.dynamic()).put("wallSound",catalog.audible()).put("wallVolume",catalog.volume).put("weatherQuality",catalog.weatherQuality).put("dayNight",catalog.weatherDayNight).put("weatherSound",desktop.weatherSound()).put("manualVersion",store.manualVersion()).put("previewKey",engine.equals("static")?staticPreview:store.imageKey(catalog.current));
                }
                case "dock":
                    GlassStyle.Mode glass=desktop.glassStyle();
                    boolean legacyGlass=glass!=GlassStyle.Mode.TRANSLUCENT;
                    return new JSONObject().put("dockScale",desktop.appearance("dock-scale")).put("dockMagnification",desktop.appearance("dock-magnification")).put("dockLimit",desktop.appearance("dock-limit")).put("dockMagnify",desktop.dockMagnify()).put("glassStyle",glass.id).put("globalGlass",legacyGlass).put("dockGlass",legacyGlass).put("dockBackground",desktop.showDockBackground()).put("dockApps",new JSONArray(new DockStore(context).load())).put("gridOrder",new JSONArray(new HomeOrderStore(context).displayOrder()));
                case "buttons":return new JSONObject().put("homeButtons",new JSONArray(new HomeButtonStore(context).read().ids)).put("quickControlVisibility",desktop.quickControlVisibility());
                case "appFolders":return new AppFolderStore(context).read().json().put("pinned",new JSONArray(new DockStore(context).load()));
                case "files":return files.state();case "backup":return backups.state();case "update":return updates.state();case "diagnostics":return help.diagnosticState();
                case "weather":return general.weather();case "weatherInfo":return general.weatherInfo();case "boot":return general.startup();case "guard":return general.guard();case "systemSettings":return general.systemSettings();case "cache":return general.cache();case "management":return general.management();case "inputs":return general.inputs();
                case "components":return componentSnapshot();
                case "desktopSwitch":return DesktopSwitch.get(context).state();
                case "bootAds":return BootAdSettings.get(context).snapshot();
                case "catalog":return preview.signature().put("media",PhoneSettingsState.revision(library()));
                case "quick":return new JSONObject().put("quickControls",new JSONArray(quick().read().ids));
                case "movieWall":return new JSONObject().put("movieWall",FeiniuMovieWall.get(context).state());
                case "screensaver":{WallpaperCatalog screensaverCatalog=WallpaperStore.get(context).snapshot();return saverValues(ScreensaverStore.get(context).snapshot(screensaverCatalog),screensaverCatalog,DesktopKeyActions.SCREENSAVER.equals(desktop.longBackAction()),ExternalScreensaver.available(context),XiaomiScreensaver.installed(context));}
                case "saverLibrary":return new JSONObject().put("saverGreetingLibrary",SaverLibrary.get(context).state(chinese).getJSONObject("saverLibrary"));
                case "uploads":return new JSONObject().put("policyVersion",1);
                case "tasks":return tasks.snapshot(scope);
                default:throw new IllegalArgumentException();
            }
        }catch(JSONException e){throw new IOException(e);}
    }
    public JSONObject metadata()throws IOException {
        try{
            JSONObject fields=new JSONObject()
                .put("homeBrightness",field("appearance","背景明暗","range").put("min",20).put("max",100).put("step",1).put("unit","%"))
                .put("keySounds",field("feedback","按键音","toggle"))
                .put("greeting",field("greeting","问候语","text").put("maxLength",GreetingInputServer.MAX_TEXT))
                .put("wallpaper",field("wallpaper","桌面背景","select"));
            desktopFields(fields);
            choice(fields,"keySoundTheme","feedback","按键音色",KeySoundTheme.ids(),KeySoundTheme.titles(true));
            choice(fields,"keySoundChoice","feedback","按键音",KeySoundTheme.choiceIds(),KeySoundTheme.choiceTitles(true));
            JSONArray quickCatalog=new JSONArray(),buttonCatalog=new JSONArray();JSONObject quickIcons=new JSONObject();java.util.Set<String> glyphs=new java.util.LinkedHashSet<>();
            for(String id:QuickControlStore.PANEL_ITEMS){String glyph=QuickControlPreviewView.glyph(id);glyphs.add(glyph);quickCatalog.put(new JSONObject().put("id",id).put("title",QuickControlStore.title(id,true)).put("shortTitle",QuickControlStore.shortTitle(context,id,true)).put("glyph",glyph));}
            for(String id:HomeButtonStore.EDITABLE){glyphs.add(HomeButtonStore.glyph(id));buttonCatalog.put(new JSONObject().put("id",id).put("title",HomeButtonStore.title(id,true)));}
            java.util.Collections.addAll(glyphs,"range-sun-low","range-sun-high","range-speaker-low","range-speaker-high","speaker-off","device-mobile","header-control");for(String glyph:glyphs)quickIcons.put(glyph,QuickControlIcon.description(glyph));
            mediaFields(fields);childFields(fields);generalFields(fields);DesktopSettingsStore desktop=new DesktopSettingsStore(context);JSONArray keyActions=keyActionOptions();
            fields.put("longBackAction",field("feedback","长按返回键","select").put("options",actionOptions(keyActions,desktop.longBackAction())));
            fields.put("doubleOkAction",field("feedback","双击 OK 键","select").put("options",actionOptions(keyActions,desktop.doubleOkAction())));
            JSONObject audio=actions.audio();range(fields,"volume","audio","音量",0,audio.getInt("maximum"),1,"",1);if(!audio.getBoolean("available"))fields.getJSONObject("volume").put("disabledReason","此电视音量由外部设备或系统控制");
            JSONObject metadata=new JSONObject().put("device",new JSONObject().put("name",android.os.Build.MODEL).put("version",BuildConfig.VERSION_NAME).put("build",BuildConfig.VERSION_CODE).put("sdk",android.os.Build.VERSION.SDK_INT).put("channel",BuildConfig.UPDATE_CHANNEL))
                .put("fields",fields).put("wallpapers",library()).put("uploadLimits",media.limits()).put("homeApps",preview.entries()).put("folderApps",preview.folderApps()).put("apps",applications.entries()).put("childApps",children.apps()).put("quickCatalog",quickCatalog).put("quickIcons",quickIcons).put("homeButtonCatalog",buttonCatalog)
                .put("iconLibrary",icons.metadata()).put("dailyWallpaper",dailyInfo()).put("actions",new JSONObject().put("backup.list",true).put("diagnostics.export",true).put("guard.open",true).put("bootAds.open",true).put("inputs.open",true).put("quick.run",true).put("quick.reset",true).put("quick.add",true).put("wallpaper.daily",true).put("files.preview",true)).put("pollIntervalMs",2500);
            metadata.put("squareIconPath",SurfaceCorners.squareIconPath());
            metadata.put("folderFocusOutlines",AppFolderArtwork.focusOutlines());
            JSONObject extra=help.metadata();
            for(Iterator<String> keys=extra.keys();keys.hasNext();){
                String key=keys.next();metadata.put(key,extra.get(key));
            }
            long now=System.currentTimeMillis();
            Calendar local=new GregorianCalendar(TimeZone.getDefault());
            local.setTimeInMillis(now);
            JSONObject lunar=new JSONObject().put("date",LunarDate.key(local))
                .put("text",LunarDate.screenText(local)).put("monthStarts",new JSONArray(LunarDate.monthStarts(local)));
            return metadata.put("serverTimeMs",now).put("timeZone",local.getTimeZone().getID()).put("saverLunar",lunar);
        }catch(JSONException e){throw new IOException(e);}
    }
    void connectionEnded(){children.parent.end();}
    void closed(){connectionEnded();general.closed();updates.close();}
    void delivered(String id){backups.delivered(id);}
    PhoneSettingsServer.Download download(String route)throws IOException{String[] parts=route.split("/",2);if(parts.length!=2)throw new PhoneSettingsServer.BadInput();switch(parts[0]){case "file":return files.download(parts[1]);case "backup":return backups.download(parts[1]);case "diagnostics":return help.download(parts[1]);default:throw new PhoneSettingsServer.BadInput();}}
    JSONObject about(boolean runtime)throws IOException{return help.about(runtime);}
    JSONObject places(String query)throws IOException{return general.places(query);}
    JSONObject parent(JSONObject value,PhoneSettingsServer.Active active)throws IOException{requireRestoreIdle();JSONObject result=children.parent.execute(value,active);changed.run();return result;}
    PhoneSettingsServer.Download previewFile(String id)throws IOException{return files.preview(id);}
    PhoneSettingsServer.Download previewVideo(String id)throws IOException{
        if(!id.matches("user-[a-f0-9-]{36}"))throw new PhoneSettingsServer.BadInput();
        WallpaperStore store=WallpaperStore.get(context);synchronized(store){WallpaperCatalog.Entry entry=store.snapshot().find(id);if(entry==null||!entry.video())throw new PhoneSettingsServer.BadInput();java.io.File file=store.file(id);if(file==null||!file.isFile())throw new PhoneSettingsServer.BadInput();String mime=PhoneSettingsVideo.mime(file);return new PhoneSettingsServer.Download(new java.io.FileInputStream(file),file.length(),id,mime);}
    }
    byte[] resource(String route)throws IOException{
        if(route.startsWith("saver-library/")){
            String id=route.substring("saver-library/".length());
            if(!SaverLibraryCatalog.validId(id))throw new PhoneSettingsServer.BadInput();
            return SaverLibrary.get(context).thumbnail(id);
        }
        if(route.startsWith("movie-wall/"))return FeiniuMovieWall.get(context).posterBytes(route.substring("movie-wall/".length()));
        return route.startsWith("icon-library/")?icons.resource(route.substring(13)):preview.resource(route);
    }
    JSONObject task(String id)throws IOException{PhoneSettingsTasks.Job job=tasks.find(id);if(job==null||!job.key.startsWith(scope+"/"))throw new PhoneSettingsServer.BadInput();try{return job.json();}catch(JSONException e){throw new IOException(e);}}
    JSONObject upload(String id,java.io.InputStream input,long length,PhoneSettingsServer.Active active)throws IOException{requireRestoreIdle();return media.upload(id,input,length,active);}
    void importMedia(String id,java.io.InputStream input,long length,PhoneSettingsServer.Active active)throws IOException{
        requireRestoreIdle();
        if(!active.valid())throw new PhoneSettingsServer.Ended();
        home.quiet.components.MediaPacks.get(context).upload(id,input,length,()->{
            if(!active.valid())throw new PhoneSettingsServer.Ended();
        });
        changed.run();
    }
    private JSONArray library()throws JSONException{
        WallpaperStore store=WallpaperStore.get(context);WallpaperCatalog catalog=store.snapshot();JSONArray entries=new JSONArray();
        for(WallpaperCatalog.Entry entry:catalog.entries()){
            int width=entry.width,height=entry.height;long bytes=entry.bytes;String kind=WallpaperCatalog.DEFAULT.equals(entry.id)?"color":WallpaperCatalog.DAILY.equals(entry.id)?"daily":entry.video()?"video":"image";
            if("daily".equals(kind)){WallpaperCatalog.DailyImage image=catalog.dailyImages.get(catalog.dailySource);if(store.cached(image)){width=image.width;height=image.height;bytes=store.dailyFile(image.source,image.slot).length();}}
            entries.put(new JSONObject().put("id",entry.id).put("name",entry.label(true)).put("kind",kind).put("video",entry.video()).put("canRename",entry.custom()).put("canDelete",entry.custom()||WallpaperCatalog.BUILTIN.equals(entry.id)).put("width",width).put("height",height).put("bytes",bytes).put("durationMs",entry.durationMs).put("posterVersion",entry.video()&&entry.custom()?store.imageKey(entry.id):""));
        }return entries;
    }
    private JSONObject dailyInfo()throws JSONException{
        WallpaperStore store=WallpaperStore.get(context);WallpaperCatalog catalog=store.snapshot();WallpaperCatalog.DailyImage image=catalog.dailyImages.get(catalog.dailySource);
        JSONObject info=new JSONObject().put("source",WallpaperCatalog.sourceLabel(catalog.dailySource,true)).put("sourceId",DailyWallpaperLoader.source(catalog)).put("cached",store.cached(image));
        if(image!=null)info.put("title",image.title).put("copyright",image.copyright).put("day",image.day).put("width",image.width).put("height",image.height).put("bytes",store.cached(image)?store.dailyFile(image.source,image.slot).length():0);
        if(image!=null&&image.movie!=null)info.put("movie",image.movie.json().getJSONObject("movie")).put("contentDate",image.movie.contentDate).put("revision",image.movie.revision);
        return info;
    }
    private static JSONObject field(String domain,String title,String type)throws JSONException{return new JSONObject().put("domain",domain).put("title",title).put("type",type);}
    private static void range(JSONObject fields,String id,String domain,String title,int min,int max,int step,String unit,int divisor)throws JSONException{
        fields.put(id,field(domain,title,"range").put("min",min).put("max",max).put("step",step).put("unit",unit).put("divisor",divisor));
    }
    private static void choice(JSONObject fields,String id,String domain,String title,Object[] values,String[] titles)throws JSONException{
        JSONArray options=new JSONArray();for(int i=0;i<values.length;i++)options.put(new JSONObject().put("value",values[i]).put("title",titles[i]));fields.put(id,field(domain,title,"select").put("options",options));
    }
    private void desktopFields(JSONObject fields)throws JSONException{
        for(String prefix:new String[]{"home","second"}){
            range(fields,prefix+"Blur","appearance","模糊度",0,100,5,"%",1);
            range(fields,prefix+"Brightness","appearance","亮度",20,100,5,"%",1);
            range(fields,prefix+"Fade","appearance","淡入时间",0,1600,100,"秒",1000);
        }
        choice(fields,"homeBlurMode","appearance","首页模糊方式",new Object[]{"uniform","progressive"},new String[]{"均匀模糊","渐进模糊"});
        if(!WallpaperGpuSupport.available(context))fields.getJSONObject("homeBlurMode").put("disabledReason","此设备不支持渐进模糊，保留均匀模糊");
        choice(fields,"layout","appearance","桌面布局",new Object[]{"classic","gallery"},new String[]{"经典布局","艺术画廊"});
        choice(fields,"iconSize","appearance","Dock 图标大小",new Object[]{"small","medium","large"},new String[]{"小","中","大"});
        choice(fields,"iconShape","appearance","Dock 图标外形",new Object[]{"rectangle","square","circle"},new String[]{"长方形","方形","圆形"});
        choice(fields,"secondGridLimit","appearance","图标显示列数",new Object[]{5,7,10,12},new String[]{"5","7","10","12"});
        choice(fields,"secondShape","appearance","图标外形",new Object[]{"rectangle","square","circle"},new String[]{"长方形","方形","圆形"});
        choice(fields,"appNames","appearance","首屏应用名称",new Object[]{"hidden","below","top-left"},new String[]{"不显示","下方","左上角"});
        choice(fields,"appFocusStyle","appearance","首屏应用焦点样式",DesktopSettingsStore.APP_FOCUS_STYLES,new String[]{"默认","高亮描边"});
        choice(fields,"secondAppFocusStyle","appearance","应用焦点样式",DesktopSettingsStore.APP_FOCUS_STYLES,new String[]{"默认","高亮描边"});
        DesktopSettingsStore desktop=new DesktopSettingsStore(context);
        choice(fields,"timeDisplay","appearance","时间",new Object[]{"hm","hms"},new String[]{"时分","时分秒"});
        choice(fields,"dateDisplay","appearance","日期",new Object[]{"solar","lunar"},new String[]{"公历","公历和农历"});
        String[][] toggles={{"topShelf","顶部内容预览"},{"showHomeQuote","每日格言"},{"showScreensaverQuote","显示每日格言"},{"showTime","时间"},{"showDate","日期"},{"showSeconds","显示秒数"},{"showLunarDate","显示农历"},{"homeApps","首屏应用区域"},{"showWatchTv","在桌面显示「看电视」"},{"secondFollowHome","图标布局静态跟随主屏"},{"secondNames","显示应用名称"},{"secondHideHomeApps","隐藏首屏应用"},{"recentApps","按最近使用排序"},{"autoOpenUsb","在桌面插入 U 盘时自动打开"}};
        for(String[] toggle:toggles)fields.put(toggle[0],field("appearance",toggle[1],"toggle"));
        if(!desktop.showHomeApps())fields.getJSONObject("secondHideHomeApps").put("disabledReason","首屏应用区域关闭时不生效");
        fields.getJSONObject("topShelf").put("supportedApps",new JSONArray(TopShelfContent.supportedApps(true)));
        fields.put("showGreeting",field("greeting","显示问候语","toggle")).put("showAvatar",field("greeting","显示头像","toggle"));
        fields.put("weatherEnabled",field("weather","天气","toggle"));
        if(!desktop.avatarEnabled()&&new GreetingAvatarStore(context).existing(desktop.avatarFile())==null)fields.getJSONObject("showAvatar").put("disabledReason","请先上传头像");
        range(fields,"dockScale","dock","Dock 栏大小",70,130,5,"%",1);range(fields,"dockMagnification","dock","放大幅度",100,160,5,"%",1);
        choice(fields,"dockLimit","dock","Dock 应用数量",new Object[]{5,7,10,12},new String[]{"5","7","10","12"});
        for(String[] toggle:new String[][]{{"dockMagnify","聚焦放大"},{"globalGlass","玻璃效果"},{"dockBackground","首屏 Dock 背景"}})fields.put(toggle[0],field("dock",toggle[1],"toggle"));
        choice(fields,"glassStyle","dock","玻璃效果",GlassStyle.IDS,new String[]{"半透明","磨砂玻璃","液态玻璃"});
        fields.put("dockGlass",field("dock","玻璃效果","toggle")); // Compatibility for phone pages loaded before the global field was added.
        choice(fields,"quickControlVisibility","buttons","显示方式",DesktopSettingsStore.CONTROL_VISIBILITY,new String[]{"始终显示","聚焦时显示"});
        fields.put("homeButtons",field("buttons","首页按钮","order")).put("quickControls",field("quick","快捷控制","order")).put("dockApps",field("dock","Dock 应用","order")).put("gridOrder",field("dock","第二屏应用顺序","order"));
    }
    private void childFields(JSONObject fields)throws JSONException,IOException{
        fields.put("childEnabled",field("child","儿童模式","toggle"));choice(fields,"restTheme","child","休息屏保",new Object[]{1,0,2},new String[]{"云朵","森林","星空"});
        choice(fields,"quizInterval","quiz","答题间隔",new Object[]{10,15,20},new String[]{"10 分钟","15 分钟","20 分钟"});
        choice(fields,"quizGrade","quiz","年级",ChildQuizBank.GRADES,ChildQuizBank.GRADES);
    }
    private void generalFields(JSONObject fields)throws JSONException{
        fields.put("autoLocation",field("weather","自动定位","toggle")).put("cityCode",field("weather","天气城市","select"));
        if("xiaomi".equals(new WeatherStore(context).provider())){
            String reason="小米天气使用系统天气位置";
            fields.getJSONObject("autoLocation").put("disabledReason",reason);
            fields.getJSONObject("cityCode").put("disabledReason",reason);
        }
        List<Object> providers=new ArrayList<>();List<String> names=new ArrayList<>();WeatherClient client=new WeatherClient(context);for(String id:new String[]{"auto","qweather","uapi","openweather","openmeteo","xiaomi"})if(client.available(id)){providers.add(id);names.add("auto".equals(id)?"自动切换":WeatherClient.providerName(id));}choice(fields,"provider","weather","天气来源",providers.toArray(),names.toArray(new String[0]));
        List<Object> ids=new ArrayList<>();List<String> labels=new ArrayList<>();ids.add("");labels.add("QuietTV 首页");BootAppStore boot=new BootAppStore(context);for(android.content.pm.ResolveInfo app:new HomeAppCatalog(context).launchable().values()){String pkg=app.activityInfo.packageName;if(boot.launchIntent(pkg)!=null){ids.add(pkg);labels.add(new AppNameStore(context).display(pkg,app.loadLabel(context.getPackageManager()).toString()));}}if(boot.tested()){ids.add(BootAppStore.HDMI);labels.add(boot.watchLabel());}choice(fields,"boot","boot","开机去向",ids.toArray(),labels.toArray(new String[0]));
        fields.put("bootWakeEnabled",field("boot","待机唤醒后也打开应用","toggle"));
    }
    private JSONArray keyActionOptions()throws JSONException{
        JSONArray result=new JSONArray();
        result.put(actionOption(DesktopKeyActions.NONE,DesktopKeyActions.title(context,DesktopKeyActions.NONE,true)));
        result.put(actionOption(DesktopKeyActions.SCREENSAVER,DesktopKeyActions.title(context,DesktopKeyActions.SCREENSAVER,true)));
        for(String id:QuickControlStore.PANEL_ITEMS)if(DesktopKeyActions.validQuickId(id))
            result.put(actionOption(DesktopKeyActions.quick(id),QuickControlStore.title(context,id,true)));
        try{
            AppFolderStore.State state=new AppFolderStore(context).read();
            if(state.enabled)for(AppFolderStore.Folder folder:state.folders.values())
                result.put(actionOption(DesktopKeyActions.quick(folder.id),folder.name));
        }catch(IllegalStateException ignored){}
        try{
            BootAppStore boot=new BootAppStore(context);
            for(HomeAppCatalog.Entry entry:new HomeAppCatalog(context).load(Collections.emptyList()))
                if(DesktopKeyActions.eligible(entry,boot))
                    result.put(actionOption(DesktopKeyActions.app(entry.id),entry.label));
        }catch(RuntimeException ignored){}
        try{
            for(HdmiTarget target:HdmiTarget.available(context))
                result.put(actionOption(DesktopKeyActions.hdmi(target),target.label));
        }catch(RuntimeException ignored){}
        return result;
    }
    private static JSONObject actionOption(String value,String title)throws JSONException{
        return new JSONObject().put("value",value).put("title",title);
    }
    private JSONArray actionOptions(JSONArray all,String current)throws JSONException{
        JSONArray result=new JSONArray();boolean found=false;
        for(int i=0;i<all.length();i++){
            JSONObject option=all.getJSONObject(i);
            if(option.optString("value").equals(current))found=true;
            result.put(option);
        }
        if(!found&&DesktopKeyActions.valid(current))
            result.put(actionOption(current,DesktopKeyActions.title(context,current,true)+"（当前不可用）"));
        return result;
    }
    private void saveKeyAction(DesktopSettingsStore desktop,String preference,String current,Object value)throws IOException{
        if(!(value instanceof String))throw new IllegalArgumentException();
        String action=(String)value;
        if(!DesktopKeyActions.valid(action))throw new IllegalArgumentException();
        if(!action.equals(current)&&!DesktopKeyActions.available(context,action))
            throw new PhoneSettingsServer.Rejected("按键动作当前不可用，请重新选择");
        desktop.savePhoneValue(preference,action);
    }
    private QuickControlStore quick(){return new QuickControlStore(new File(context.getFilesDir(),"quick-controls"));}
    private void mediaFields(JSONObject fields)throws JSONException,IOException{
        boolean weather=WeatherWallpaperMode.supported(context);choice(fields,"wallMode","wallpaper","壁纸类型",weather?new Object[]{"fixed","rotation","daily","weather"}:new Object[]{"fixed","rotation","daily"},weather?new String[]{"固定一张","自动轮换","每日更新","随天气变化"}:new String[]{"固定一张","自动轮换","每日更新"});
        choice(fields,"dailySource","wallpaper","图片来源",new Object[]{WallpaperCatalog.BING,WallpaperCatalog.MICROSOFT,WallpaperCatalog.MOVIE},new String[]{"必应","微软壁纸","每日电影"});
        choice(fields,"rotation","wallpaper","轮换间隔",new Object[]{1,5,10,15,30,60,"custom"},new String[]{"1 分钟","5 分钟","10 分钟","15 分钟","30 分钟","60 分钟","自定义"});
        JSONArray intervals=new JSONArray();
        for(boolean minutes:new boolean[]{false,true})for(int seconds:WallpaperRotation.presets(minutes))
            intervals.put(new JSONObject().put("value",seconds).put("title",WallpaperRotation.label(seconds,minutes,true)));
        fields.put("wallRotationIds",field("wallpaper","多选轮播","order"));
        fields.put("saverRotationIds",field("screensaver","多选轮播","order"));
        fields.put("saverImageSeconds",field("screensaver","轮换间隔","select").put("options",intervals)
            .put("min",WallpaperRotation.MIN_SECONDS).put("max",WallpaperRotation.MAX_SECONDS));
        range(fields,"saverFadeMillis","screensaver","淡入时间",0,1600,100,"秒",1000);
        fields.put("rotationSeconds",field("wallpaper","轮换间隔","select").put("options",intervals)
            .put("min",WallpaperRotation.MIN_SECONDS).put("max",WallpaperRotation.MAX_SECONDS));
        WallpaperCatalog catalog=WallpaperStore.get(context).snapshot();fields.put("dayNight",field("wallpaper","随昼夜变化","toggle"));
        if(weather)fields.put("weatherSound",field("wallpaper","雨声和雷声","toggle"));
        if(weather)choice(fields,"weatherWallpaperMode","wallpaper","天气壁纸模式",new Object[]{"weather",WEATHER_STATIC},new String[]{"动态天气","静态天气"});
        if(WallpaperGpuSupport.available(context))choice(fields,"weatherQuality","wallpaper","天气画质上限",WeatherPerformance.MODES,WeatherPerformance.LABELS);
        fields.put("showMovieInfo",field("appearance","显示影片信息","toggle"));
        if(catalog.dynamic()){fields.put("wallSound",field("wallpaper","背景声音","toggle"));if(catalog.rotating||catalog.weather)fields.getJSONObject("wallSound").put("disabledReason","当前方式保持静音");}
        range(fields,"wallVolume","wallpaper","壁纸音量",0,100,1,"%",1);
        int[] idleSeconds=ScreensaverSettings.IDLE_SECONDS;
        Object[] waits=new Object[idleSeconds.length];String[] labels=new String[waits.length];
        for(int i=0;i<waits.length;i++){
            int seconds=idleSeconds[i];
            waits[i]=saverIdleValue(seconds);
            labels[i]=ScreensaverSettings.idleLabel(seconds,true)+(seconds==0?"":"后");
        }
        choice(fields,"idle","screensaver","自动屏保",waits,labels);fields.put("saverDoubleOk",field("screensaver","长按返回键进屏保","toggle"));choice(fields,"saverContent","screensaver","屏保类型",new Object[]{ScreensaverSettings.FOLLOW,ScreensaverSettings.CLOCK,ScreensaverSettings.FLIP,ScreensaverSettings.WALL,ScreensaverSettings.MOVIE_WALL,ScreensaverSettings.GREETING,ScreensaverSettings.CUSTOM,ScreensaverSettings.XIAOMI,ScreensaverSettings.AERIAL_VIEWS},new String[]{"跟随桌面","时钟","翻页时钟","壁纸墙","影视墙","节日祝福","自定义","小米屏保","Aeri屏保"});
        fields.put("saverGreetingTheme",field("screensaver","祝福场景","select")).put("saverGreetingTitle",field("screensaver","祝福标题","text").put("maxLength",SaverGreeting.TITLE_LIMIT)).put("saverGreetingMessage",field("screensaver","祝福语","text").put("maxLength",SaverGreeting.MESSAGE_LIMIT));
        ScreensaverSettings saver=ScreensaverStore.get(context).snapshot(catalog);fields.put("saverSound",field("screensaver","屏保声音","toggle"));if(!saver.hasVideo(catalog))fields.getJSONObject("saverSound").put("disabledReason","选择视频屏保后可开启");
        range(fields,"saverVolume","screensaver","屏保音量",0,100,1,"%",1);
        fields.put("saverFlipSeconds",field("screensaver","显示秒","toggle")).put("saverFlipSound",field("screensaver","翻页声音","toggle"));
        fields.put("saverAnalogClock",field("screensaver","模拟时钟","toggle"))
            .put("saverCalendar",field("screensaver","日历","toggle"))
            .put("saverLunarDate",field("screensaver","显示农历","toggle"))
            .put("saverSeconds",field("screensaver","显示秒","toggle"));
        choice(fields,"saverAnalogStyle","screensaver","表盘样式",ScreensaverSettings.ClockOptions.STYLES,new String[]{"圆形","方形"});
        choice(fields,"saverDigitalLayout","screensaver","数字排版",ScreensaverSettings.ClockOptions.LAYOUTS,new String[]{"标准时间","大字日期"});
        fields.put("saverClock",field("screensaver","显示时钟","toggle")).put("saverWeather",field("screensaver","显示天气","toggle")).put("saverMedia",field("screensaver","屏保素材","select"));
        choice(fields,"saverClockPosition","screensaver","时钟位置",ScreensaverSettings.POSITIONS,new String[]{"左上角","右上角","居中","左下角","右下角"});choice(fields,"saverWeatherPosition","screensaver","天气位置",ScreensaverSettings.POSITIONS,new String[]{"左上角","右上角","居中","左下角","右下角"});
    }
    static JSONObject saverValues(ScreensaverSettings saver,WallpaperCatalog catalog,boolean longBack,boolean externalAvailable,boolean xiaomiAvailable)throws JSONException{
        return new JSONObject().put("saverBuiltinHidden",catalog.saverBuiltinHidden).put("idle",saverIdleValue(saver.idleSeconds)).put("saverDoubleOk",longBack).put("saverContent",saver.mode).put("saverExternalAvailable",externalAvailable).put("saverXiaomiAvailable",xiaomiAvailable).put("saverGreetingTheme",saver.greeting.theme).put("saverGreetingTitle",saver.greeting.title).put("saverGreetingMessage",saver.greeting.message).put("saverGreetingArtwork",saver.greeting.artwork).put("saverClock",saver.showTime).put("saverWeather",saver.showWeather).put("saverSound",saver.sound).put("saverSoundActive",saver.sound&&saver.hasVideo(catalog)).put("saverFlipSeconds",saver.flipShowSeconds).put("saverFlipSound",saver.flipSound).put("saverMedia",saver.customMediaId(catalog)).put("saverClockPosition",saver.timePosition).put("saverWeatherPosition",saver.weatherPosition)
            .put("saverRotationIds",new JSONArray(saver.selection.ids)).put("saverRotating",saver.rotating())
            .put("saverImageSeconds",saver.imageSeconds).put("saverImageInterval",saver.rotating()&&saver.selection.has(catalog,false))
            .put("saverFadeMillis",saver.fadeMillis)
            .put("saverHasVideo",saver.hasVideo(catalog)).put("saverVolume",saver.volume)
            .put("saverAnalogClock",saver.clock.analog).put("saverAnalogStyle",saver.clock.style)
            .put("saverDigitalLayout",saver.clock.layout).put("saverCalendar",saver.clock.calendar)
            .put("saverLunarDate",saver.clock.lunar).put("saverSeconds",saver.clock.seconds);}
    private void requireRestoreIdle()throws PhoneSettingsServer.Rejected{
        if(tasks.restoring()||DesktopBackups.get(context).restoreState().running())
            throw new PhoneSettingsServer.Rejected("桌面正在恢复，请等待完成后核对配置");
    }
    JSONObject connectMovieWall(JSONObject value,PhoneSettingsServer.Active active)throws IOException{
        if(value.length()!=5)throw new PhoneSettingsServer.BadInput();
        for(String key:new String[]{"provider","address","username","password","revision"})
            if(!(value.opt(key) instanceof String))throw new PhoneSettingsServer.BadInput();
        String provider=value.optString("provider"),address=value.optString("address").trim(),
                username=value.optString("username").trim(),password=value.optString("password");
        boolean shared=FeiniuMovieWall.SMB.equals(provider),plex=FeiniuMovieWall.PLEX.equals(provider);
        if((!shared&&!plex&&!FeiniuMovieWall.MEDIA.equals(provider))||address.isEmpty()
                ||address.length()>1024||username.length()>256||password.length()>(plex?2048:512))
            throw new PhoneSettingsServer.BadInput();
        if(plex&&password.trim().isEmpty())
            throw new PhoneSettingsServer.Rejected("请输入 Plex 访问令牌");
        if(!shared&&!plex&&username.isEmpty())
            throw new PhoneSettingsServer.Rejected("请输入媒体账号");
        FeiniuMovieWall wall=FeiniuMovieWall.get(context);
        synchronized(wall){
            if(!active.valid())throw new PhoneSettingsServer.Ended();
            requireRestoreIdle();
            if(wall.busy())throw new PhoneSettingsServer.Rejected("正在连接或同步，请稍后重试");
            if(!value.optString("revision").equals(PhoneSettingsState.revision(read("movieWall"))))
                throw new PhoneSettingsServer.Conflict();
            boolean started=shared?wall.syncSmb(address,username,password,null):wall.connect(provider,address,username,password,null);
            if(!started)throw new PhoneSettingsServer.Rejected("连接未提交，请重试");
            try{return new JSONObject().put("operation",wall.operation());}
            catch(JSONException e){throw new IOException(e);}
        }
    }
    private JSONObject holidayState(HolidaySettings.Snapshot snapshot)throws JSONException{
        return new JSONObject().put("holidaySettings",snapshot.phone(java.time.LocalDate.now(),chinese));
    }
    JSONObject holidayDate(JSONObject form)throws IOException{
        try{
            java.time.LocalDate date=HolidaySettings.draftDate(form,java.time.LocalDateTime.now());
            return new JSONObject().put("date",date==null?"":date.toString());
        }catch(JSONException|IllegalArgumentException|java.time.DateTimeException e){
            throw new PhoneSettingsServer.Rejected("此日期不可用");
        }
    }
    private PhoneSettingsState.Result writeHoliday(String field,Object value,PhoneSettingsServer.Active active)throws IOException{
        HolidaySettings store=new HolidaySettings(context);
        HolidaySettings.Snapshot snapshot=store.read();
        try{
            if("preview".equals(field)){
                HolidaySettings.Greeting greeting=value instanceof String?snapshot.greeting((String)value,chinese)
                    :value instanceof JSONObject?HolidaySettings.draft((JSONObject)value,chinese):null;
                if(greeting==null)throw new PhoneSettingsServer.BadInput();
                PhoneSettingsTasks.Job job=tasks.begin(scope+"/holiday/preview","节日祝福预览","preview",active,"holiday","open");
                tasks.start(job,task->{
                    if(!HomeActivity.phoneHolidayPreview(greeting,task::active))
                        throw new PhoneSettingsTasks.Problem("请先返回电视桌面首屏",false);
                    task.stage("电视已接受预览",100);
                    return new JSONObject();
                });
                return new PhoneSettingsState.Result(read("holiday"),tasks.receipt(job));
            }
            if(!active.valid())throw new PhoneSettingsServer.Ended();
            HolidaySettings.Snapshot updated=store.change(snapshot.revision,field,value,java.time.LocalDateTime.now());
            changed.run();
            return new PhoneSettingsState.Result(holidayState(updated));
        }catch(IllegalArgumentException e){throw new PhoneSettingsServer.Rejected(e.getMessage());}
        catch(JSONException e){throw new IOException(e);}
    }
    @Override public boolean requiresRevision(String domain,String field){
        // Advancing the wallpaper changes the domain revision, but not the interval being edited.
        // Download progress advances between a phone poll and a click. Keep removal revision-checked.
        if("components".equals(domain)&&("auto".equals(field)||"startAll".equals(field)||
                "mediaStart".equals(field)||"mediaCancel".equals(field)||"later".equals(field)))return false;
        if("saverLibrary".equals(domain))return false;
        return !("wallpaper".equals(domain)&&"rotationSeconds".equals(field)||"cache".equals(domain)&&"clear".equals(field));
    }
    public PhoneSettingsState.Result write(String domain,String field,Object value,String expected,PhoneSettingsServer.Active active)throws IOException {
        if(!active.valid())throw new PhoneSettingsServer.Ended();
        requireRestoreIdle();
        if(domain.equals("holiday"))return writeHoliday(field,value,active);
        if(domain.equals("movieWall")){
            if(!(value instanceof String))throw new PhoneSettingsServer.BadInput();
            FeiniuMovieWall wall=FeiniuMovieWall.get(context);
            boolean started;
            switch(field){
                case "sync":started=wall.sync((String)value,null);break;
                case "syncLibrary":started=wall.syncFeiniu((String)value,null);break;
                case "syncSmb":
                    if(!"smb".equals(value))throw new PhoneSettingsServer.BadInput();
                    started=wall.syncSavedSmb(null);
                    break;
                default:throw new PhoneSettingsServer.BadInput();
            }
            if(!started)throw new PhoneSettingsServer.Rejected("请检查海报来源，或等待当前同步完成");
            return new PhoneSettingsState.Result(read(domain));
        }
        if(domain.equals("bootAds")){
            JSONObject receipt=general.bootAds(field,value,active);
            return new PhoneSettingsState.Result(read(domain),receipt);
        }
        if(domain.equals("desktopSwitch"))return new PhoneSettingsState.Result(read(domain),general.desktopSwitch(field,value,active));
        if(domain.equals("components")){
            home.quiet.components.MediaPacks mediaPacks=home.quiet.components.MediaPacks.get(context);
            boolean all="startAll".equals(field)&&"media".equals(value);
            if(all||value instanceof String&&mediaPacks.supported((String)value)){
                try{
                    if(all)mediaPacks.startAll();
                    else mediaPacks.action((String)value,"mediaStart".equals(field)?"start":"mediaCancel".equals(field)?"cancel":field);
                }catch(IOException e){throw new PhoneSettingsServer.Rejected(e.getMessage());}
                return new PhoneSettingsState.Result(read("components"));
            }
            if(!(value instanceof String)||!home.quiet.components.ComponentRepository.isWeather((String)value))throw new PhoneSettingsServer.Rejected("组网功能请在手机助手App中使用");
            String id=(String)value;
            home.quiet.components.ComponentRepository repository=home.quiet.components.ComponentRepository.get(context);
            if(field.equals("start"))repository.start(id);
            else if(field.equals("downloadAndUse")&&"weather-static".equals(id))WeatherComponentActions.downloadAndUse(context);
            else if(field.equals("uninstall"))WeatherComponentActions.uninstall(context,id);
            else if(field.equals("cancel"))WeatherComponentActions.cancel(context,id);
            else throw new PhoneSettingsServer.BadInput();
            return new PhoneSettingsState.Result(read("components"));
        }
        if("saverLibrary".equals(domain)){
            if("refresh".equals(field)&&Boolean.TRUE.equals(value))SaverLibrary.get(context).refresh(true);
            else if(value instanceof String&&Arrays.asList("download","retry","update","use","remove").contains(field)
                    &&SaverLibraryCatalog.validId((String)value)){
                try{SaverLibrary.get(context).action(field,(String)value);}
                catch(IOException error){throw new PhoneSettingsServer.Rejected(error.getMessage());}
            }else throw new PhoneSettingsServer.BadInput();
            changed.run();
            return new PhoneSettingsState.Result(read("saverLibrary"));
        }
        DesktopSettingsStore desktop=new DesktopSettingsStore(context);
        if(Arrays.asList("topShelf","showHomeQuote","showScreensaverQuote","keySounds","showTime","showDate","showSeconds","showLunarDate","showMovieInfo","homeApps","showWatchTv","secondNames","secondHideHomeApps","recentApps","autoOpenUsb","showGreeting","showAvatar","dockMagnify","dockGlass","globalGlass","dockBackground","weatherEnabled","saverDoubleOk","saverClock","saverWeather","saverSound","saverFlipSeconds","saverFlipSound","saverAnalogClock","saverCalendar","saverLunarDate","saverSeconds","dayNight","weatherSound","wallSound").contains(field)&&!(value instanceof Boolean))throw new IllegalArgumentException();
        if(Arrays.asList("timeDisplay","dateDisplay","homeInfo","keySoundChoice").contains(field)&&!(value instanceof String))throw new IllegalArgumentException();
        if("catalog".equals(domain)&&"renameMedia".equals(field)){
            if(!(value instanceof JSONObject))throw new PhoneSettingsServer.BadInput();JSONObject request=(JSONObject)value;
            if(request.length()!=3||!(request.opt("id") instanceof String)||!(request.opt("originalName") instanceof String))throw new PhoneSettingsServer.BadInput();
            String id=(String)request.opt("id"),name=PhoneSettingsMediaName.read(request.opt("name"));
            if(!id.matches("user-[a-f0-9-]{36}"))throw new PhoneSettingsServer.BadInput();
            boolean renamed=WallpaperStore.get(context).rename(id,(String)request.opt("originalName"),name,active);if(renamed)mediaNamesChanged.run();
            try{return new PhoneSettingsState.Result(read(domain),new JSONObject().put("mediaId",id).put("name",name).put("renamed",true));}catch(JSONException error){throw new IOException(error);}
        }
        if("icons".equals(domain)){if(!(value instanceof JSONObject))throw new PhoneSettingsServer.BadInput();return new PhoneSettingsState.Result(read(domain),icons.command(field,(JSONObject)value,active));}
        if("files".equals(domain)&&"wallpaper".equals(field)&&value instanceof String)return new PhoneSettingsState.Result(read(domain),media.fromFile((String)value,active));
        if("files".equals(domain)){JSONObject operation=files.command(field,value,active);return new PhoneSettingsState.Result(read(domain),operation);}
        if("power".equals(domain)){
            JSONObject operation=PhonePowerReceiver.command(context,field,value,active);
            if(PhonePowerReceiver.timerField(field))changed.run();
            return new PhoneSettingsState.Result(read(domain),operation);
        }
        if("appFolders".equals(domain)){
            String id="",argument;
            if("enable".equals(field)&&value instanceof Boolean)argument=value.toString();
            else if(value instanceof JSONObject&&Arrays.asList("create","createMove","rename","move","remove","earlier","later","pin","unpin","delete").contains(field)){
                JSONObject input=(JSONObject)value;
                id=input.optString("id","");
                argument=input.optString("value","");
            }else throw new PhoneSettingsServer.BadInput();
            if(!active.valid())throw new PhoneSettingsServer.Ended();
            try{new AppFolderStore(context).change(field,id,argument);}
            catch(AppFolderStore.Rejected rejected){throw new PhoneSettingsServer.Rejected(rejected.getMessage());}
            changed.run();
            return new PhoneSettingsState.Result(read(domain));
        }
        if("backup".equals(domain)){JSONObject operation=backups.command(field,value,active);return new PhoneSettingsState.Result(read(domain),operation);}
        if("update".equals(domain)){JSONObject operation=updates.command(field,value,active);return new PhoneSettingsState.Result(read(domain),operation);}
        if("diagnostics".equals(domain)){
            if("recording".equals(field)&&value instanceof Boolean){
                if(!active.valid())throw new PhoneSettingsServer.Ended();
                DiagnosticLog.setRecording(context,(Boolean)value);
                changed.run();
                return new PhoneSettingsState.Result(read(domain));
            }
            if(Boolean.TRUE.equals(value)&&("export".equals(field)||"exportInputs".equals(field)))
                return new PhoneSettingsState.Result(read(domain),help.export(field,active));
            throw new PhoneSettingsServer.BadInput();
        }
        if("systemSettings".equals(domain)){JSONObject operation=general.systemSettings(field,value,active);return new PhoneSettingsState.Result(read(domain),operation);}
        if(Arrays.asList("weather","boot","guard","management","inputs","cache").contains(domain)){JSONObject operation=general.write(domain,field,value,active);return new PhoneSettingsState.Result(read(domain),operation);}
        if("child".equals(domain)||"quiz".equals(domain)){children.write(domain,field,value,active);return new PhoneSettingsState.Result(read(domain));}
        if("apps".equals(domain)){if("renameApp".equals(field)&&value instanceof JSONObject){JSONObject operation=applications.rename((JSONObject)value,active);return new PhoneSettingsState.Result(read(domain),operation);}if("refresh".equals(field)&&Boolean.TRUE.equals(value))return new PhoneSettingsState.Result(read(domain),applications.refresh(active));if(value instanceof JSONObject)return new PhoneSettingsState.Result(read(domain),applications.perform(field,(JSONObject)value,active));throw new IllegalArgumentException();}
        if("audio".equals(domain)&&"volume".equals(field)){actions.volume(value,active);changed.run();return new PhoneSettingsState.Result(read(domain));}
        if("quick".equals(domain)&&"run".equals(field)&&value instanceof String)return new PhoneSettingsState.Result(read(domain),actions.run((String)value,active));
        if("uploads".equals(domain)&&"begin".equals(field)&&value instanceof JSONObject)return new PhoneSettingsState.Result(read(domain),media.begin((JSONObject)value,active));
        if("uploads".equals(domain)&&"cancel".equals(field)&&value instanceof String){PhoneSettingsTasks.Job job=tasks.find((String)value);if(job==null||!job.key.startsWith(scope+"/"))throw new IllegalArgumentException();tasks.cancel(job.id);return new PhoneSettingsState.Result(read(domain));}
        if("builtinMediaVisible".equals(field)&&("wallpaper".equals(domain)||"screensaver".equals(domain))){
            if(!(value instanceof Boolean))throw new PhoneSettingsServer.BadInput();
            if(!active.valid())throw new PhoneSettingsServer.Ended();
            WallpaperStore.get(context).builtinVisible("screensaver".equals(domain),(Boolean)value);
            changed.run();return new PhoneSettingsState.Result(read(domain));
        }
        if("screensaver".equals(domain))return writeSaver(field,value,expected,active);
        if("feedback".equals(domain)&&"keySoundChoice".equals(field))desktop.keySoundChoice((String)value);
        else if("appearance".equals(domain)&&"timeDisplay".equals(field))desktop.saveTimeDisplay((String)value);
        else if("appearance".equals(domain)&&"dateDisplay".equals(field))desktop.saveDateDisplay((String)value);
        else if("appearance".equals(domain)&&"homeInfo".equals(field))desktop.saveHomeInfo((String)value);
        else if("appearance".equals(domain)&&"homeBrightness".equals(field))desktop.savePhoneValue("home-wallpaper-brightness",integer(value,20,100));
        else if("feedback".equals(domain)&&"keySounds".equals(field)&&value instanceof Boolean)desktop.savePhoneValue("key-sounds",value);
        else if("feedback".equals(domain)&&"keySoundTheme".equals(field)){desktop.keySoundTheme(value instanceof String?(String)value:"");KeySounds.playChoice(context,value instanceof String?(String)value:"");}
        else if("feedback".equals(domain)&&"longBackAction".equals(field))saveKeyAction(desktop,DesktopSettingsStore.LONG_BACK_ACTION,desktop.longBackAction(),value);
        else if("feedback".equals(domain)&&"doubleOkAction".equals(field))saveKeyAction(desktop,DesktopSettingsStore.DOUBLE_OK_ACTION,desktop.doubleOkAction(),value);
        else if("greeting".equals(domain)&&"greeting".equals(field))desktop.savePhoneValue("greeting-text",greeting(value));
        else if("wallpaper".equals(domain))return writeWallpaper(field,value,active);
        else if("appearance".equals(domain)){
            switch(field){
                case "homeBlur":case "homeBrightness":case "homeFade":case "secondBlur":case "secondBrightness":case "secondFade":boolean second=field.startsWith("second");String property=field.endsWith("Blur")?"blur":field.endsWith("Fade")?"fade":"brightness";desktop.saveWallpaperEffect(second,property,integer(value,property.equals("brightness")?20:0,property.equals("fade")?1600:100));break;
                case "homeBlurMode":if(!(value instanceof String)||"progressive".equals(value)&&!WallpaperGpuSupport.available(context))throw new IllegalArgumentException();desktop.homeBlurMode((String)value);break;
                case "topShelf":desktop.savePhoneValue(DesktopSettingsStore.TOP_SHELF,value);break;
                case "layout":desktop.savePhoneValue("home-layout",value);break;
                case "iconSize":desktop.saveAppearance("icon-size",value);break;case "iconShape":desktop.saveAppearance("icon-shape",value);break;
                case "secondFollowHome":desktop.secondFollowHome((Boolean)value);break;
                case "secondGridLimit":desktop.saveAppearance("second-grid-limit",integer(value,5,12));break;case "secondShape":desktop.saveAppearance("second-icon-shape",value);break;
                case "appFocusStyle":desktop.saveAppearance(DesktopSettingsStore.APP_FOCUS_STYLE,value);break;
                case "secondAppFocusStyle":desktop.saveAppearance(DesktopSettingsStore.SECOND_APP_FOCUS_STYLE,value);break;
                case "showWatchTv":desktop.showWatchTv((Boolean)value);break;
                case "recentApps":desktop.savePhoneValue("recent-apps",value);break;
                case "autoOpenUsb":desktop.savePhoneValue("auto-open-usb",value);break;
                case "secondHideHomeApps":desktop.savePhoneValue("hide-home-apps-on-second-screen",value);break;
                case "showHomeQuote":desktop.savePhoneValue(DailyQuote.HOME,value);break;
                case "showScreensaverQuote":desktop.savePhoneValue(DailyQuote.SAVER,value);break;
                case "showTime":desktop.savePhoneValue("show-time",value);break;case "showDate":desktop.savePhoneValue("show-date",value);break;case "showSeconds":desktop.showSeconds((Boolean)value);break;case "showLunarDate":desktop.showLunarDate((Boolean)value);break;case "showMovieInfo":desktop.savePhoneValue(DesktopSettingsStore.MOVIE_INFO,value);break;case "homeApps":desktop.savePhoneValue("show-home-apps",value);break;case "appNames":desktop.saveAppearance("app-title-position",value);break;case "secondNames":desktop.savePhoneValue("show-all-apps-names",value);break;
                default:throw new IllegalArgumentException();
            }
        }else if("greeting".equals(domain)&&"showGreeting".equals(field))desktop.savePhoneValue("greeting-enabled",value);
        else if("greeting".equals(domain)&&"showAvatar".equals(field)){if(Boolean.TRUE.equals(value)&&new GreetingAvatarStore(context).existing(desktop.avatarFile())==null)throw new IllegalArgumentException();desktop.savePhoneValue("greeting-avatar-enabled",value);}
        else if("weather".equals(domain)&&"weatherEnabled".equals(field))new WeatherStore(context).savePhoneEnabled((Boolean)value);
        else if("dock".equals(domain))writeDock(field,value,active);
        else if("buttons".equals(domain)&&"quickControlVisibility".equals(field))desktop.saveAppearance("quick-control-visibility",value);
        else if("buttons".equals(domain)&&"homeButtons".equals(field)){HomeButtonStore store=new HomeButtonStore(context);store.save(store.read().revision,shortcutIds(value,HomeButtonStore.EDITABLE,HomeButtonStore.LIMIT));}
        else if("quick".equals(domain)){
            QuickControlStore store=quick();QuickControlStore.Snapshot before=store.read();List<String> next=new ArrayList<>(before.ids);
            if("quickControls".equals(field))next=shortcutIds(value,QuickControlStore.PANEL_ITEMS,QuickControlStore.PANEL_ITEMS.size());
            else if("reset".equals(field)&&Boolean.TRUE.equals(value))next=new ArrayList<>(QuickControlStore.DEFAULT);
            else if("add".equals(field)&&value instanceof String){String id=(String)value;if(!ShortcutFolder.validSelection(Collections.singletonList(id),QuickControlStore.PANEL_ITEMS,1)||ShortcutFolder.alreadyAdded(next,id,""))throw new IllegalArgumentException();next.add(id);}
            else if("remove".equals(field)&&value instanceof String){if(QuickControlStore.SETTINGS.equals(value))throw new PhoneSettingsServer.Rejected("桌面设置必须保留，可调整位置");if(!next.remove(value))throw new IllegalArgumentException();}
            else throw new IllegalArgumentException();
            try{QuickControlStore.validateLimit(before.ids,next);ShortcutFolder.checkBinding(context,before.ids,next);}catch(IOException invalid){throw new PhoneSettingsServer.Rejected(invalid.getMessage());}store.save(before.revision,next);
        }else throw new IllegalArgumentException();
        changed.run();return new PhoneSettingsState.Result(read(domain));
    }
    private JSONObject dailyQuote()throws JSONException{
        DailyQuote.Entry quote=DailyQuote.get(context).current(DailyQuote.date(System.currentTimeMillis()));
        return quote==null?new JSONObject():quote.json();
    }
    private PhoneSettingsState.Result writeWallpaper(String field,Object value,PhoneSettingsServer.Active active)throws IOException{
        WallpaperStore store=WallpaperStore.get(context);WallpaperCatalog catalog=store.snapshot();
        switch(field){
            case "wallRotationIds":{
                List<String> chosen=ids(value,null,catalog.custom.size()+1);
                if(!active.valid())throw new PhoneSettingsServer.Ended();
                store.selectedRotation(chosen,false);break;
            }
            case "wallpaper":{
                if(!(value instanceof String)||catalog.find((String)value)==null||catalog.builtinHidden((String)value,false))throw new IllegalArgumentException();
                if(WallpaperCatalog.DAILY.equals(value))return new PhoneSettingsState.Result(read("wallpaper"),media.daily(true,active));store.select((String)value);break;
            }
            case "wallMode":{
                if(!(value instanceof String)||!Arrays.asList("fixed","rotation","daily","weather").contains(value))throw new IllegalArgumentException();String mode=(String)value;
                if(mode.equals("daily"))return new PhoneSettingsState.Result(read("wallpaper"),media.daily(true,active));
                if(mode.equals("weather")&&!WeatherWallpaperMode.ready(context))throw new PhoneSettingsServer.Rejected(WeatherWallpaperMode.downloadHint(context));
                String id=mode.equals("fixed")?catalog.fixedCandidate(catalog.current):catalog.current;
                if(mode.equals("rotation")&&WallpaperCatalog.DAILY.equals(id))id=catalog.dailyFallback();
                if(mode.equals("rotation")&&catalog.count(catalog.dynamic())<2)throw new PhoneSettingsServer.Rejected("同类素材至少需要两张图片或两个视频才能轮换");
                store.background(mode,id,catalog.rotationSeconds,catalog.weatherDayNight);break;
            }
            case "rotation":store.rotationInterval(integer(value,1,WallpaperRotation.MAX_SECONDS/60)*60);break;
            case "rotationSeconds":{
                if(!(value instanceof JSONObject))throw new PhoneSettingsServer.BadInput();
                JSONObject interval=(JSONObject)value;
                int seconds=integer(interval.opt("seconds"),WallpaperRotation.MIN_SECONDS,WallpaperRotation.MAX_SECONDS);
                int expected=integer(interval.opt("expectedSeconds"),WallpaperRotation.MIN_SECONDS,WallpaperRotation.MAX_SECONDS);
                Object video=interval.opt("video");if(!(video instanceof Boolean))throw new PhoneSettingsServer.BadInput();
                boolean videoInterval=!catalog.imageInterval();
                if(!catalog.rotating||catalog.rotationSeconds!=expected||videoInterval!=(Boolean)video)throw new PhoneSettingsServer.Conflict();
                store.rotationInterval(seconds);break;
            }
            case "weatherComponent":
                if(!(value instanceof String)||!home.quiet.components.ComponentRepository.isWeather((String)value))throw new PhoneSettingsServer.BadInput();
                if(!active.valid())throw new PhoneSettingsServer.Ended();
                try{store.applyWeatherComponent((String)value);}
                catch(IOException error){throw new PhoneSettingsServer.Rejected(error.getMessage());}
                break;
            case "weatherWallpaperMode":{
                if(!(value instanceof String)||!("weather".equals(value)||WEATHER_STATIC.equals(value)))throw new PhoneSettingsServer.BadInput();
                String id=(String)value;
                if("weather".equals(id)&&!WallpaperGpuSupport.available(context))
                    throw new PhoneSettingsServer.Rejected("此设备不支持动态天气壁纸");
                if(WEATHER_STATIC.equals(id)&&!home.quiet.components.ComponentRepository.get(context).reason(WEATHER_STATIC).isEmpty())
                    throw new PhoneSettingsServer.Rejected("此设备不支持静态天气壁纸");
                if(!active.valid())throw new PhoneSettingsServer.Ended();
                if(catalog.weather&&WeatherWallpaperMode.available(context,id))store.applyWeatherComponent(id);
                else store.preferStaticWeather(WEATHER_STATIC.equals(id));
                break;
            }
            case "weatherQuality":
                if(!catalog.weather||!"weather".equals(WeatherWallpaperMode.selected(context))||!(value instanceof String))throw new IllegalArgumentException();
                store.weatherQuality((String)value);break;
            case "dayNight":if(!catalog.weather||!WeatherWallpaperMode.ready(context))throw new IllegalArgumentException();store.background("weather",catalog.current,catalog.rotationSeconds,(Boolean)value);break;
            case "weatherSound":
                if(!catalog.weather||!"weather".equals(WeatherWallpaperMode.selected(context)))throw new PhoneSettingsServer.Rejected("请先选择动态天气壁纸");
                new DesktopSettingsStore(context).savePhoneValue(DesktopSettingsStore.WEATHER_SOUND,value);break;
            case "wallSound":if(!catalog.dynamic()||(catalog.rotating||catalog.weather)&&Boolean.TRUE.equals(value))throw new PhoneSettingsServer.Rejected("当前背景方式保持静音");store.sound((Boolean)value);break;
            case "wallVolume":
                if(!catalog.dynamic())throw new PhoneSettingsServer.Rejected("选择动态壁纸后可调节音量");
                store.volume(integer(value,0,100));break;
            case "dailySource":if(!(value instanceof String))throw new PhoneSettingsServer.BadInput();return new PhoneSettingsState.Result(read("wallpaper"),media.dailySource((String)value,active));
            case "dailyRefresh":return new PhoneSettingsState.Result(read("wallpaper"),media.daily(false,active));
            case "removeMedia":if(!(value instanceof String)||catalog.find((String)value)==null||!catalog.find((String)value).custom())throw new IllegalArgumentException();store.remove((String)value);break;
            default:throw new IllegalArgumentException();
        }
        changed.run();return new PhoneSettingsState.Result(read("wallpaper"));
    }
    private static final String IDLE_HALF_MINUTE="30s";
    private static Object saverIdleValue(int seconds){
        return seconds==ScreensaverSettings.HALF_MINUTE?IDLE_HALF_MINUTE:seconds/60;
    }
    private PhoneSettingsState.Result writeSaver(String field,Object value,String expected,PhoneSettingsServer.Active active)throws IOException{
        WallpaperCatalog catalog=WallpaperStore.get(context).snapshot();
        ScreensaverStore store=ScreensaverStore.get(context);
        synchronized(store){
            ScreensaverSettings current=store.snapshot(catalog);
            DesktopSettingsStore desktop=new DesktopSettingsStore(context);
            try{
                boolean externalAvailable=ExternalScreensaver.available(context),xiaomiAvailable=XiaomiScreensaver.installed(context);
                if(!PhoneSettingsState.revision(saverValues(current,catalog,DesktopKeyActions.SCREENSAVER.equals(desktop.longBackAction()),externalAvailable,xiaomiAvailable)).equals(expected))throw new PhoneSettingsServer.Conflict();
                ScreensaverSettings next;
                switch(field){
                    case "idle":{
                        int seconds=IDLE_HALF_MINUTE.equals(value)?ScreensaverSettings.HALF_MINUTE:integer(value,0,30)*60;
                        if(ScreensaverSettings.AERIAL_VIEWS.equals(current.mode)){
                            seconds=ExternalScreensaver.safeIdleSeconds(context,seconds);
                            if(seconds<0)throw new PhoneSettingsServer.Rejected("系统屏保等待时间过短，无法安全启动 Aerial Views");
                        }
                        next=current.waitSeconds(seconds);break;
                    }
                    case "saverDoubleOk":{
                        boolean enabled=(Boolean)value;
                        if(!active.valid())throw new PhoneSettingsServer.Ended();
                        desktop.savePhoneValue(DesktopSettingsStore.LONG_BACK_ACTION,enabled?DesktopKeyActions.SCREENSAVER:DesktopKeyActions.NONE);
                        changed.run();
                        return new PhoneSettingsState.Result(saverValues(current,catalog,enabled,externalAvailable,xiaomiAvailable));
                    }
                    case "saverContent":
                        if(!(value instanceof String))throw new IllegalArgumentException();
                        if(ScreensaverSettings.AERIAL_VIEWS.equals(value)){
                            if(!externalAvailable)throw new PhoneSettingsServer.Rejected("请先安装 Aerial Views 屏保程序");
                            int idle=ExternalScreensaver.safeIdleSeconds(context,current.idleSeconds);
                            if(idle<0)throw new PhoneSettingsServer.Rejected("系统屏保等待时间过短，无法安全启动 Aerial Views");
                            next=current.content((String)value).waitSeconds(idle);
                        }else if(ScreensaverSettings.XIAOMI.equals(value)){
                            if(!xiaomiAvailable)throw new PhoneSettingsServer.Rejected("未安装小米屏保");
                            ManagementAdb management=ManagementAdb.get(context);
                            if(management.state()!=AdbConnectionKeeper.State.CONNECTED)throw new PhoneSettingsServer.Rejected("请先在 ADB 管理中连接电视");
                            next=current.content((String)value);
                        }else next=current.content((String)value);
                        break;
                    case "saverClock":next=current.time((Boolean)value);break;
                    case "saverFlipSeconds":next=current.flipSeconds((Boolean)value);break;
                    case "saverFlipSound":next=current.flipSound((Boolean)value);break;
                    case "saverAnalogClock":next=current.clock(current.clock.analog((Boolean)value));break;
                    case "saverCalendar":next=current.clock(current.clock.calendar((Boolean)value));break;
                    case "saverLunarDate":next=current.clock(current.clock.lunar((Boolean)value));break;
                    case "saverSeconds":next=current.clock(current.clock.seconds((Boolean)value));break;
                    case "saverAnalogStyle":next=current.clock(current.clock.style(value instanceof String?(String)value:null));break;
                    case "saverDigitalLayout":next=current.clock(current.clock.layout(value instanceof String?(String)value:null));break;
                    case "saverWeather":next=current.weather((Boolean)value);break;
                    case "saverSound":
                        if(!current.hasVideo(catalog))throw new PhoneSettingsServer.Rejected("选择视频屏保后可开启");
                        next=current.sound((Boolean)value);break;
                    case "saverVolume":
                        if(!current.hasVideo(catalog))throw new PhoneSettingsServer.Rejected("选择视频屏保后可调节音量");
                        next=current.volume(integer(value,0,100));break;
                    case "saverClockPosition":if(!(value instanceof String))throw new IllegalArgumentException();next=current.timePosition((String)value);break;
                    case "saverWeatherPosition":if(!(value instanceof String))throw new IllegalArgumentException();next=current.weatherPosition((String)value);break;
                    case "saverRotationIds":{
                        List<String> chosen=ids(value,null,catalog.custom.size()+1);
                        if(!active.valid())throw new PhoneSettingsServer.Ended();
                        WallpaperStore.get(context).selectedRotation(chosen,true);
                        changed.run();
                        return new PhoneSettingsState.Result(saverValues(store.current(),catalog,DesktopKeyActions.SCREENSAVER.equals(desktop.longBackAction()),externalAvailable,xiaomiAvailable));
                    }
                    case "saverImageSeconds":
                        if(!current.rotating()||!current.selection.has(catalog,false))throw new PhoneSettingsServer.Conflict();
                        next=current.interval(integer(value,WallpaperRotation.MIN_SECONDS,WallpaperRotation.MAX_SECONDS));break;
                    case "saverFadeMillis":
                        if(!current.rotating()||!current.selection.has(catalog,false))throw new PhoneSettingsServer.Conflict();
                        next=current.fadeMillis(integer(value,0,1600));break;
                    case "saverMedia":if(!(value instanceof String)||WallpaperCatalog.DEFAULT.equals(value)||catalog.builtinHidden((String)value,true)||!ScreensaverSettings.NO_MEDIA.equals(value)&&catalog.find((String)value)==null)throw new IllegalArgumentException();next=current.media((String)value);break;
                    case "saverGreetingTheme":case "saverGreetingTitle":case "saverGreetingMessage":
                        if(!current.greetingMode()||!(value instanceof String))throw new IllegalArgumentException();
                        next=current.greeting(current.greeting.edit(field,(String)value));break;
                    default:throw new IllegalArgumentException();
                }
                if(!active.valid())throw new PhoneSettingsServer.Ended();store.save(next);changed.run();
                if(!next.mode.equals(current.mode)){
                    if(ScreensaverSettings.XIAOMI.equals(next.mode))XiaomiScreensaver.sync(context);
                    else if(ScreensaverSettings.XIAOMI.equals(current.mode)){
                        try{XiaomiScreensaver.requireDisableReady(context);}
                        catch(IOException unavailable){throw new PhoneSettingsServer.Rejected(unavailable.getMessage());}
                        XiaomiScreensaver.sync(context);
                    }
                }
                return new PhoneSettingsState.Result(saverValues(next,catalog,DesktopKeyActions.SCREENSAVER.equals(desktop.longBackAction()),externalAvailable,xiaomiAvailable));
            }catch(JSONException e){throw new IOException(e);}
        }
    }
    private void writeDock(String field,Object value,PhoneSettingsServer.Active active)throws IOException{
        DesktopSettingsStore desktop=new DesktopSettingsStore(context);
        switch(field){
            case "dockScale":{
                int requested=integer(value,70,130);
                List<String> pinned=new DockStore(context).load();
                int count=Math.min(desktop.appearance("dock-limit"),HomeAppCatalog.pinnedIds(new HomeAppCatalog(context).desktop(pinned),pinned).size());
                int maximum=DockLayout.maximumScale(count,desktop.iconSize(),desktop.iconShape(),desktop.dockMagnify(),desktop.appearance("dock-magnification"),desktop.appTitlePosition());
                if(!active.valid())throw new PhoneSettingsServer.Ended();
                desktop.saveAppearance("dock-scale",Math.min(requested,Math.max(70,maximum)));return;
            }
            case "dockMagnification":desktop.saveAppearance("dock-magnification",integer(value,100,160));return;case "dockLimit":desktop.saveAppearance("dock-limit",integer(value,5,12));return;
            case "dockMagnify":desktop.saveAppearance("dock-magnify",value);return;case "glassStyle":desktop.saveAppearance(GlassStyle.KEY,value);return;case "globalGlass":case "dockGlass":desktop.saveLegacyGlass((Boolean)value);return;case "dockBackground":desktop.savePhoneValue("show-dock-background",value);return;
            case "dockApps":{
                DockStore store=new DockStore(context);List<String> existing=store.load();List<HomeAppCatalog.Entry> available=new HomeAppCatalog(context).desktop(existing);List<String> allowed=new ArrayList<>(existing);for(HomeAppCatalog.Entry app:available)if(!allowed.contains(app.id))allowed.add(app.id);
                List<String> next=ids(value,allowed,DockStore.CAPACITY);if(next.size()>store.capacity()&&!new HashSet<>(existing).containsAll(next))throw new IllegalArgumentException();if(!active.valid())throw new PhoneSettingsServer.Ended();if(!store.saveOrder(next))throw new IOException("Dock 顺序保存未确认");return;
            }
            case "gridOrder":{
                if(new DesktopSettingsStore(context).recentApps())throw new PhoneSettingsServer.Rejected("请先关闭按最近使用排序");
                List<String> available=HomeAppCatalog.gridIds(new HomeAppCatalog(context).desktop(new DockStore(context).load()));List<String> next=ids(value,available,available.size());if(next.size()!=available.size())throw new PhoneSettingsServer.Conflict();if(!active.valid())throw new PhoneSettingsServer.Ended();if(!new HomeOrderStore(context).save(next,available,false))throw new IOException("应用顺序保存未确认");return;
            }
            default:throw new IllegalArgumentException();
        }
    }
    static List<String> ids(Object value,List<String> allowed,int maximum){
        if(!(value instanceof JSONArray))throw new IllegalArgumentException();JSONArray array=(JSONArray)value;if(array.length()>maximum)throw new IllegalArgumentException();List<String> out=new ArrayList<>();
        for(int i=0;i<array.length();i++){Object item=array.opt(i);if(!(item instanceof String)||allowed!=null&&!allowed.contains(item)||out.contains(item))throw new IllegalArgumentException();out.add((String)item);}return out;
    }
    private static List<String> shortcutIds(Object value,List<String> allowed,int maximum){
        List<String> result=ids(value,null,maximum);
        if(!ShortcutFolder.validSelection(result,allowed,maximum))throw new IllegalArgumentException();
        return result;
    }
    static int integer(Object value,int min,int max){if(!(value instanceof Number))throw new IllegalArgumentException();double n=((Number)value).doubleValue();int result=((Number)value).intValue();if(n!=result||result<min||result>max)throw new IllegalArgumentException();return result;}
    static String greeting(Object value){
        if(!(value instanceof String))throw new IllegalArgumentException();String text=((String)value).replace('\r',' ').replace('\n',' ').replace('\t',' ').trim();if(text.length()>GreetingInputServer.MAX_TEXT)throw new IllegalArgumentException();
        for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c<32||c==127)throw new IllegalArgumentException();if(Character.isHighSurrogate(c)){if(++i>=text.length()||!Character.isLowSurrogate(text.charAt(i)))throw new IllegalArgumentException();}else if(Character.isLowSurrogate(c))throw new IllegalArgumentException();}return text;
    }

    private JSONObject componentSnapshot()throws org.json.JSONException{
        JSONObject result=home.quiet.components.ComponentRepository.get(context).snapshot();
        result.getJSONObject("weather-static")
            .put("preferred",WallpaperStore.get(context).preferStaticWeather())
            .put("applyWhenReady",WeatherComponentActions.pending());
        result.put("mediaPacks",home.quiet.components.MediaPacks.get(context).snapshot());
        return result;
    }
}
