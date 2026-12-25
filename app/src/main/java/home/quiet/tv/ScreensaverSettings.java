package home.quiet.tv;

import org.json.JSONException;
import org.json.JSONObject;

/** Independent settings referencing the shared catalog, never another copy of its media. */
final class ScreensaverSettings {
    static final int HALF_MINUTE=30;
    static final int[] IDLE_SECONDS={0,HALF_MINUTE,60,120,300,600,900,1800};
    static final String FOLLOW="follow",CLOCK="clock",FLIP="flip-clock",CUSTOM="custom",WALL="wall",MOVIE_WALL="movie-wall",AERIAL_VIEWS="aerial-views",XIAOMI="xiaomi",GREETING="greeting";
    static final String RETIRED_AERIAL="aerial";
    static final String NO_MEDIA="blank";
    static final String TOP_LEFT="top-left",TOP_RIGHT="top-right",CENTER="center",BOTTOM_LEFT="bottom-left",BOTTOM_RIGHT="bottom-right";
    static final String[] POSITIONS={TOP_LEFT,TOP_RIGHT,CENTER,BOTTOM_LEFT,BOTTOM_RIGHT};
    static final String[] PLACEMENTS={"off",TOP_LEFT,TOP_RIGHT,BOTTOM_LEFT,CENTER,BOTTOM_RIGHT};
    final String mediaId,mode,timePosition,weatherPosition;
    final int idleSeconds,volume;
    final ClockOptions clock;
    final SaverGreeting greeting;
    final MediaSelection selection;
    final int imageSeconds,fadeMillis;
    final boolean showTime,showWeather,sound,flipShowSeconds,flipSound,doubleOk;
    ScreensaverSettings(String mediaId,int idleSeconds,boolean showTime,boolean showWeather){
        this(mediaId,idleSeconds,showTime,showWeather,CUSTOM);
    }
    ScreensaverSettings(String mediaId,int idleSeconds,boolean showTime,boolean showWeather,String mode){
        this(mediaId,idleSeconds,showTime,showWeather,mode,CENTER,BOTTOM_LEFT,false,100,false,false,false,ClockOptions.DEFAULT,MediaSelection.EMPTY,WallpaperRotation.DEFAULT_SECONDS,1000,SaverGreeting.DEFAULT);
    }
    private ScreensaverSettings(String mediaId,int idleSeconds,boolean showTime,boolean showWeather,String mode,String timePosition,String weatherPosition,boolean sound,int volume,boolean flipShowSeconds,boolean flipSound,boolean doubleOk,ClockOptions clock,MediaSelection selection,int imageSeconds,int fadeMillis,SaverGreeting greeting){
        this.greeting=greeting;
        this.selection=selection;
        this.imageSeconds=WallpaperRotation.valid(imageSeconds)?imageSeconds:WallpaperRotation.DEFAULT_SECONDS;
        if(fadeMillis<0||fadeMillis>1600||fadeMillis%100!=0)throw new IllegalArgumentException("Invalid screensaver fade time");
        this.fadeMillis=fadeMillis;
        boolean valid=false;for(int value:IDLE_SECONDS)if(value==idleSeconds)valid=true;
        if(mediaId==null||!valid||!FOLLOW.equals(mode)&&!CLOCK.equals(mode)&&!FLIP.equals(mode)&&!CUSTOM.equals(mode)&&!WALL.equals(mode)&&!MOVIE_WALL.equals(mode)&&!AERIAL_VIEWS.equals(mode)&&!XIAOMI.equals(mode)&&!GREETING.equals(mode)||!position(timePosition)||!position(weatherPosition))throw new IllegalArgumentException("Invalid screensaver settings");
        this.volume=Math.max(0,Math.min(100,volume));
        this.clock=clock;this.sound=sound;this.flipShowSeconds=flipShowSeconds;this.flipSound=flipSound;this.doubleOk=doubleOk;this.mediaId=mediaId;this.idleSeconds=idleSeconds;this.showTime=showTime;this.showWeather=showWeather;this.mode=mode;this.timePosition=timePosition;this.weatherPosition=weatherPosition;
    }
    private static boolean position(String value){for(String position:POSITIONS)if(position.equals(value))return true;return false;}
    static String blackBackgroundLabel(boolean chinese){return chinese?"纯黑背景":"Solid black";}
    static String idleLabel(int seconds,boolean chinese){
        if(seconds==0)return chinese?"关闭":"Off";
        return WallpaperRotation.label(seconds,chinese);
    }
    private ScreensaverSettings withSelection(String id,String targetMode,MediaSelection choice,int seconds){
        return new ScreensaverSettings(id,idleSeconds,showTime,showWeather,targetMode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,choice,seconds,fadeMillis,greeting);
    }
    ScreensaverSettings media(String id){return withSelection(id,CUSTOM,selection.off(),imageSeconds);}
    ScreensaverSettings selectedRotation(java.util.List<String> ids,WallpaperCatalog catalog){
        MediaSelection chosen=MediaSelection.choose(ids,catalog,true);
        return withSelection(chosen.ids.get(0),CUSTOM,chosen,imageSeconds);
    }
    boolean rotating(){return CUSTOM.equals(mode)&&selection.enabled;}
    ScreensaverSettings interval(int seconds){
        if(!WallpaperRotation.valid(seconds))throw new IllegalArgumentException("Invalid interval");
        return withSelection(mediaId,mode,selection,seconds);
    }
    ScreensaverSettings content(String mode){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings waitSeconds(int seconds){return new ScreensaverSettings(mediaId,seconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings time(boolean show){return new ScreensaverSettings(mediaId,idleSeconds,show,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings weather(boolean show){return new ScreensaverSettings(mediaId,idleSeconds,showTime,show,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings placement(boolean clock,String value){
        if("off".equals(value))return clock?time(false):weather(false);
        if(!position(value))throw new IllegalArgumentException("Invalid placement");
        return clock?timePosition(value).time(true):weatherPosition(value).weather(true);
    }
    ScreensaverSettings timePosition(String position){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,position,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings weatherPosition(String position){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,position,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings sound(boolean enabled){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,enabled,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings volume(int level){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,level,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings clock(ClockOptions options){
        return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,options,selection,imageSeconds,fadeMillis,greeting);
    }
    ScreensaverSettings flipSeconds(boolean enabled){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,enabled,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings flipSound(boolean enabled){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,enabled,doubleOk,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings doubleOk(boolean enabled){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,enabled,clock,selection,imageSeconds,fadeMillis,greeting);}
    ScreensaverSettings fadeMillis(int millis){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,millis,greeting);}
    boolean greetingMode(){return GREETING.equals(mode);}
    ScreensaverSettings greeting(SaverGreeting value){return new ScreensaverSettings(mediaId,idleSeconds,showTime,showWeather,mode,timePosition,weatherPosition,sound,volume,flipShowSeconds,flipSound,doubleOk,clock,selection,imageSeconds,fadeMillis,value);}
    boolean movieWall(){return MOVIE_WALL.equals(mode);}
    boolean wall(){return WALL.equals(mode);}
    String clockPosition(){return flipping()?CENTER:timePosition;}
    boolean digitalMode(){return CLOCK.equals(mode);}
    boolean flipping(){return FLIP.equals(mode);}
    boolean clockOnly(){return digitalMode()||flipping();}
    boolean analogVisible(){return digitalMode()&&clock.analog;}
    boolean largeDateVisible(){return digitalMode()&&!clock.analog&&ClockOptions.LARGE_DATE.equals(clock.layout);}
    boolean composedClock(){return digitalMode()&&(clock.calendar||analogVisible()||largeDateVisible());}
    boolean secondsVisible(){return digitalMode()&&clock.seconds&&!largeDateVisible();}
    boolean lunarAvailable(){return digitalMode()&&(clock.calendar||largeDateVisible());}
    long tickMillis(){return (flipping()?flipShowSeconds:secondsVisible())?1000:60000;}
    boolean hasVideo(WallpaperCatalog catalog){return rotating()?selection.has(catalog,true):video(catalog);}
    boolean video(WallpaperCatalog catalog){WallpaperCatalog.Entry entry=catalog.find(resolved(catalog));return !greetingMode()&&!wall()&&!movieWall()&&!clockOnly()&&!AERIAL_VIEWS.equals(mode)&&!XIAOMI.equals(mode)&&!(FOLLOW.equals(mode)&&catalog.weather)&&entry!=null&&entry.video();}
    // Keep the historical color id in stored settings for rollback, but never use it as custom media.
    String customMediaId(){return WallpaperCatalog.DEFAULT.equals(mediaId)?WallpaperCatalog.BUILTIN:mediaId;}
    String customMediaId(WallpaperCatalog catalog){
        String id=customMediaId();return catalog.builtinHidden(id,true)?catalog.saverBuiltinFallback():id;
    }
    boolean customBlank(WallpaperCatalog catalog){return CUSTOM.equals(mode)&&NO_MEDIA.equals(customMediaId(catalog));}
    boolean blackBackground(WallpaperCatalog catalog){return clockOnly()||customBlank(catalog);}
    String resolved(WallpaperCatalog catalog){
        if(clockOnly()||movieWall()||AERIAL_VIEWS.equals(mode)||XIAOMI.equals(mode)||greetingMode())return WallpaperCatalog.DEFAULT;
        if(FOLLOW.equals(mode)||wall())return catalog.current;
        String custom=customMediaId(catalog);return NO_MEDIA.equals(custom)?WallpaperCatalog.DEFAULT:catalog.find(custom)==null?(catalog.saverBuiltinHidden?WallpaperCatalog.DEFAULT:WallpaperCatalog.BUILTIN):custom;
    }
    ScreensaverSettings validated(WallpaperCatalog catalog){
        MediaSelection kept=selection.available(catalog,true);
        String id=selection.enabled&&!kept.ids.isEmpty()?kept.ids.get(0):mediaId;
        if(kept.ids.isEmpty()&&selection.includesCurrent(mediaId))id=NO_MEDIA;
        if(!NO_MEDIA.equals(id)&&catalog.find(id)==null)id=WallpaperCatalog.DEFAULT;
        return kept==selection&&id.equals(mediaId)?this:withSelection(id,mode,kept,imageSeconds);
    }
    JSONObject json()throws JSONException{
        JSONObject json=new JSONObject().put("version",2).put("mode",AERIAL_VIEWS.equals(mode)||XIAOMI.equals(mode)?FOLLOW:mode).put("mediaId",mediaId)
            .put("idleMinutes",WallpaperRotation.legacyMinutes(idleSeconds)).put("showTime",showTime).put("showWeather",showWeather)
            .put("sound",sound).put("flipShowSeconds",flipShowSeconds).put("flipSound",flipSound).put("doubleOk",doubleOk)
            .put("timePosition",timePosition).put("weatherPosition",weatherPosition).put("fadeMillis",fadeMillis);
        if(AERIAL_VIEWS.equals(mode))json.put("aerialViews",true);
        if(XIAOMI.equals(mode))json.put("xiaomi",true);
        if(idleSeconds%60!=0)json.put("idleSeconds",idleSeconds);
        if(volume!=100)json.put("volume",volume);
        if(greeting!=SaverGreeting.DEFAULT)json.put("greeting",greeting.json());
        selection.write(json);
        if(imageSeconds!=WallpaperRotation.DEFAULT_SECONDS)json.put("imageSeconds",imageSeconds);
        return clock.write(json);
    }
    static ScreensaverSettings read(JSONObject json)throws JSONException{
        if(json.optInt("version",1)!=1&&json.optInt("version",1)!=2)throw new JSONException("Unsupported screensaver settings");
        String mode=json.optString("mode",CUSTOM);
        if(RETIRED_AERIAL.equals(mode))mode=FOLLOW;
        if(FOLLOW.equals(mode)&&json.optBoolean("aerialViews",false))mode=AERIAL_VIEWS;
        if(FOLLOW.equals(mode)&&json.optBoolean("xiaomi",false))mode=XIAOMI;
        int minutes=json.getInt("idleMinutes");
        if(minutes<0||minutes>30)throw new JSONException("Invalid screensaver idle time");
        int seconds=json.has("idleSeconds")?json.getInt("idleSeconds"):minutes*60;
        try{return new ScreensaverSettings(json.getString("mediaId"),seconds,json.getBoolean("showTime"),json.getBoolean("showWeather"),mode,json.has("timePosition")?json.getString("timePosition"):CENTER,json.has("weatherPosition")?json.getString("weatherPosition"):BOTTOM_LEFT,json.optBoolean("sound",false),json.optInt("volume",100),json.has("flipShowSeconds")&&json.getBoolean("flipShowSeconds"),json.has("flipSound")&&json.getBoolean("flipSound"),ClockOptions.enabled(json,"doubleOk"),ClockOptions.read(json),MediaSelection.read(json),json.optInt("imageSeconds",WallpaperRotation.DEFAULT_SECONDS),json.optInt("fadeMillis",1000),SaverGreeting.read(json));}
        catch(IllegalArgumentException e){throw new JSONException("Invalid screensaver settings");}
    }

    static final class ClockOptions {
        static final String ROUND="round", SQUARE="square", TIME="time", LARGE_DATE="large-date";
        static final String[] STYLES={ROUND,SQUARE}, LAYOUTS={TIME,LARGE_DATE};
        static final String[] KEYS={"showAnalogClock","showCalendar","showSeconds","showLunarDate","analogStyle","digitalLayout"};
        static final ClockOptions DEFAULT=new ClockOptions(false,false,false,false,ROUND,TIME);
        final boolean analog, calendar, seconds, lunar;
        final String style, layout;

        private ClockOptions(boolean analog,boolean calendar,boolean seconds,boolean lunar,String style,String layout){
            if((!ROUND.equals(style)&&!SQUARE.equals(style))||(!TIME.equals(layout)&&!LARGE_DATE.equals(layout))){
                throw new IllegalArgumentException("Invalid screensaver clock style");
            }
            this.analog=analog;
            this.calendar=calendar;
            this.seconds=seconds;
            this.lunar=lunar;
            this.style=style;
            this.layout=layout;
        }
        ClockOptions analog(boolean show){return new ClockOptions(show,calendar,seconds,lunar,style,layout);}
        ClockOptions calendar(boolean show){return new ClockOptions(analog,show,seconds,lunar,style,layout);}
        ClockOptions seconds(boolean show){return new ClockOptions(analog,calendar,show,lunar,style,layout);}
        ClockOptions lunar(boolean show){return new ClockOptions(analog,calendar,seconds,show,style,layout);}
        ClockOptions style(String value){return new ClockOptions(analog,calendar,seconds,lunar,value,layout);}
        ClockOptions layout(String value){return new ClockOptions(analog,calendar,seconds,lunar,style,value);}
        JSONObject write(JSONObject json)throws JSONException{
            return json.put("showAnalogClock",analog).put("showCalendar",calendar).put("showSeconds",seconds)
                .put("showLunarDate",lunar).put("analogStyle",style).put("digitalLayout",layout);
        }
        static ClockOptions read(JSONObject json)throws JSONException{
            return new ClockOptions(enabled(json,"showAnalogClock"),enabled(json,"showCalendar"),
                enabled(json,"showSeconds"),enabled(json,"showLunarDate"),
                json.optString("analogStyle",ROUND),json.optString("digitalLayout",TIME));
        }
        private static boolean enabled(JSONObject json,String key)throws JSONException{
            if(!json.has(key))return false;
            Object value=json.get(key);
            if(!(value instanceof Boolean))throw new JSONException("Invalid screensaver clock setting: "+key);
            return (Boolean)value;
        }
    }
}
