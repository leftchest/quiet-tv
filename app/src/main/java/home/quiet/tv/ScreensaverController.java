package home.quiet.tv;

import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.*;
import java.io.IOException;
import java.util.*;

/** In-desktop screensaver; the wallpaper controller remains the sole owner of playback. */
final class ScreensaverController {
    private static final int ENTER_FADE_MS=300;
    interface Host {
        boolean allowed();
        void captureFocus();
        void restoreFocus();
        void desktopVisible(boolean visible);
        void desktopAlpha(float alpha);
        void weatherDemand(boolean enabled);
    }
    private enum State { OFF,ENTERING,ACTIVE,EXITING }
    private final Activity activity;
    private final FrameLayout root;
    private final float unit;
    private final WallpaperController wallpapers;
    private final WallpaperStore media;
    private final WeatherStore weatherStore;
    private final ScreensaverStore store;
    private final Host host;
    private final Handler main=new Handler(Looper.getMainLooper());
    private ScreensaverInformationView information;
    private WallpaperWallView wall;
    private FeiniuMovieWall movieWall;
    private final Runnable movieWallChanged=()->{
        if(this.settings!=null&&this.settings.movieWall())settingsChanged();
    };
    private boolean wallBackground;
    private Runnable wallPrepared;
    private final boolean chinese;
    private final Map<Integer,Long> wakeKeys=new HashMap<>();
    private State state=State.OFF;
    private int enterFade;
    private ValueAnimator desktopFade;
    private boolean eligible,screenOff,wakeTouch,destroyed;
    private boolean externalLaunching,externalReturning;
    private Runnable externalLaunch;
    private int generation;
    private ScreensaverSettings settings;
    private String mediaKey="",rotationId="";
    private final Set<String> failedMedia=new HashSet<>();
    private final Runnable nextImage=()->advance(rotationId,false);
    private Runnable rotationPrepared;
    private WeatherData weatherData;
    private FlipClockSound flipSound;
    private final Runnable idle=this::enter;
    private long renderedMinute=-1;
    private final Runnable tick=this::tick;
    private void tick(){
        if(state!=State.ACTIVE)return;
        long now=System.currentTimeMillis();
        if(now/60000!=renderedMinute)render(now);
        else information.updateTime(now);
        scheduleTick(now);
    }
    private void scheduleTick(long now){
        main.removeCallbacks(tick);
        main.postDelayed(tick,HomeHeaderView.nextTickDelayMs(now,settings.tickMillis()==1000));
    }
    private final BroadcastReceiver screen=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        screenOff=Intent.ACTION_SCREEN_OFF.equals(i.getAction());
        if(screenOff)pause();else{if(host.allowed())wallpapers.resume();availabilityChanged();}
    }};
    ScreensaverController(Activity activity,FrameLayout root,WallpaperController wallpapers,float unit,boolean chinese,Host host){
        this.activity=activity;this.root=root;this.unit=unit;this.wallpapers=wallpapers;this.host=host;this.chinese=chinese;media=WallpaperStore.get(activity);weatherStore=new WeatherStore(activity);store=ScreensaverStore.get(activity);
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_SCREEN_ON);activity.registerReceiver(screen,filter);
    }
    private FeiniuMovieWall movieWall(){
        if(movieWall==null){movieWall=FeiniuMovieWall.get(activity);movieWall.addListener(movieWallChanged);}
        return movieWall;
    }
    private void ensureViews(){
        if(wall==null){
            wall=new WallpaperWallView(activity,media,this::wallReady);
            wall.setVisibility(View.GONE);
            root.addView(wall,new FrameLayout.LayoutParams(-1,-1));
        }
        if(information==null){
            information=new ScreensaverInformationView(activity,96*unit,19.2f*unit,chinese);information.setVisibility(View.GONE);
            information.onLanded(()->{if(state==State.ACTIVE&&settings!=null&&settings.flipping()&&settings.flipSound&&allowed()&&flipSound!=null)flipSound.play();});
            root.addView(information,new FrameLayout.LayoutParams(-1,-1));
        }
    }
    private boolean allowed(){PowerManager power=(PowerManager)activity.getSystemService(Context.POWER_SERVICE);return !destroyed&&!screenOff&&host.allowed()&&power!=null&&(Build.VERSION.SDK_INT>=20?power.isInteractive():power.isScreenOn());}
    private ScreensaverSettings read(){
        try{return store.snapshot(media.snapshot());}
        catch(IOException e){DiagnosticLog.error("screensaver.load.failed",e);return null;}
    }
    boolean doubleOkEnabled(){
        ScreensaverSettings current=store.current();
        if(current==null){
            current=read();
            if(current!=null)settings=current;
        }
        return current!=null&&current.doubleOk;
    }
    void availabilityChanged(){
        boolean next=allowed();if(next==eligible)return;eligible=next;
        main.removeCallbacks(idle);if(!next){if(state!=State.OFF)exit();}else{if(externalReturning)fadeInExternal();interaction();}
    }
    void interaction(){
        main.removeCallbacks(idle);if(state!=State.OFF||!allowed())return;
        ScreensaverSettings current=store.current();
        if(current!=null&&ScreensaverSettings.XIAOMI.equals(current.mode))XiaomiScreensaver.sync(activity);
        if(current!=null&&current.idleSeconds>0)main.postDelayed(idle,current.idleSeconds*1000L);
    }
    void enter(){
        main.removeCallbacks(idle);if(state!=State.OFF||!allowed())return;
        settings=read();if(settings==null){OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"屏保配置无法读取":"Unable to read screensaver settings");return;}
        if(ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode)){enterExternal();return;}
        if(ScreensaverSettings.XIAOMI.equals(settings.mode)){enterXiaomi();return;}
        host.captureFocus();present();
    }
    private void enterXiaomi(){
        if(externalLaunching)return;
        if(!XiaomiScreensaver.installed(activity)){OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"未安装小米屏保":"Xiaomi screensaver is not installed");return;}
        externalLaunching=true;externalReturning=true;
        final int version=++generation;
        // Match Aerial Views: fade the desktop out first, then hand over, so the return fades back in.
        startDesktopFade(version,ENTER_FADE_MS);
        externalLaunch=()->{
            externalLaunch=null;
            if(version!=generation)return;
            if(!XiaomiScreensaver.launch(activity)){
                externalLaunching=false;externalReturning=false;
                host.desktopVisible(true);host.desktopAlpha(1f);
                OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"小米屏保启动失败":"Unable to start Xiaomi screensaver");
            }
        };
        main.postDelayed(externalLaunch,ENTER_FADE_MS);
    }
    private void enterExternal(){
        if(externalLaunching)return;
        if(!ExternalScreensaver.available(activity)){OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"请先安装 Aerial Views 屏保程序":"Install Aerial Views first");return;}
        int idle=ExternalScreensaver.safeIdleSeconds(activity,settings.idleSeconds);
        if(idle<0){OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"系统屏保等待时间过短，无法安全启动 Aerial Views":"The system screensaver timeout is too short to start Aerial Views safely");return;}
        if(idle!=settings.idleSeconds)try{store.save(settings.waitSeconds(idle));settings=store.current();}
        catch(IOException error){DiagnosticLog.error("screensaver.external.idle_failed",error);OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"屏保等待时间保存失败":"Unable to save the screensaver idle time");return;}
        externalLaunching=true;externalReturning=true;
        final int version=++generation;
        startDesktopFade(version,ENTER_FADE_MS);
        externalLaunch=()->{
            externalLaunch=null;
            if(version!=generation)return;
            if(!ExternalScreensaver.launch(activity)){
                externalLaunching=false;externalReturning=false;
                host.desktopVisible(true);host.desktopAlpha(1f);
                OperationFeedback.get(activity).show(OperationFeedback.Kind.ERROR,chinese?"Aerial Views 启动失败，请检查应用是否已启用":"Unable to start Aerial Views. Check that it is enabled");
            }
        };
        main.postDelayed(externalLaunch,ENTER_FADE_MS);
    }
    private String mediaKey(ScreensaverSettings value,WallpaperCatalog catalog){
        if(value.rotating())return value.mode+":"+value.selection.ids+":"+value.imageSeconds;
        List<String> ids=value.wall()?WallpaperWall.ids(catalog):Collections.emptyList();
        if(value.movieWall())return value.mode+":"+movieWall().revision();
        if(!ids.isEmpty())return value.mode+":"+ids;
        return value.mode+":"+value.customBlank(catalog)+":"+media.imageKey(value.resolved(catalog))+":"+catalog.weather+":"+catalog.weatherDayNight+":"+catalog.preferStaticWeather;}
    private void updateFlipSound(){if(settings!=null&&settings.flipping()&&settings.flipSound&&(state==State.ENTERING||state==State.ACTIVE)){if(flipSound==null)try{flipSound=new FlipClockSound(activity);}catch(RuntimeException error){DiagnosticLog.error("screensaver.flip_sound.unavailable",error);}}else if(flipSound!=null)flipSound.stop();}
    private void present(){
        boolean fromDesktop=state==State.OFF;
        stopDesktopFade();
        stopRotation();
        ensureViews();
        information.active(false);state=State.ENTERING;enterFade=fromDesktop?ENTER_FADE_MS:0;int version=++generation;main.removeCallbacks(tick);host.weatherDemand(settings.showWeather);if(flipSound!=null)flipSound.stop();updateFlipSound();
        WallpaperCatalog catalog=media.snapshot();mediaKey=mediaKey(settings,catalog);Runnable prepared=()->{
            if(version!=generation||state!=State.ENTERING)return;
            DiagnosticLog.info("screensaver.transition","state=active evidence=background_callback");state=State.ACTIVE;if(desktopFade==null||!desktopFade.isRunning())host.desktopVisible(false);information.setVisibility(View.VISIBLE);information.active(true);refreshClock();refreshQuote(true);
            wallpapers.setScreensaverDrift(staticImageScreensaver(catalog));
        };
        List<String> ids=settings.movieWall()?movieWall().ids():settings.wall()?WallpaperWall.ids(catalog):Collections.emptyList();
        boolean wallMode=!settings.rotating()&&!ids.isEmpty();
        if(fromDesktop&&!wallMode){
            if(enterFade>0)startDesktopFade(version,enterFade);
            showInformation(enterFade,settings.clockOnly()&&enterFade>0?()->{
                if(version==generation&&state==State.ENTERING)wallpapers.showTemporaryBlank(prepared,0);
            }:null);
        }
        hideWall();
        if(settings.rotating()){
            rotationPrepared=prepared;
            wallpapers.temporaryRotation(this::advance);
            showRotationItem(settings.selection.ids.get(0),enterFade);
            return;
        }
        if(ids.isEmpty()){prepareBackground(catalog,prepared,enterFade);return;}
        wallBackground=true;
        wallPrepared=()->{
            if(version!=generation||state!=State.ENTERING)return;
            if(enterFade>0){
                startDesktopFade(version,enterFade);
                showInformation(enterFade,null);
            }
            wall.setVisibility(View.VISIBLE);
            if(enterFade>0){
                wall.animate().cancel();
                wall.setAlpha(0f);
                wall.animate().alpha(1f).setDuration(enterFade).withEndAction(()->{
                    if(version==generation&&state==State.ENTERING)wallpapers.showTemporaryBlank(prepared,0);
                }).start();
            }else wallpapers.showTemporaryBlank(prepared,0);
        };
        wall.setVisibility(View.INVISIBLE);
        wall.show(ids,settings.movieWall(),settings.movieWall()?movieWall().revision():"");
        wall.active(true);
    }
    private void startDesktopFade(int version,int duration){
        host.desktopAlpha(1f);
        desktopFade=ValueAnimator.ofFloat(1f,0f);
        desktopFade.setDuration(duration);
        desktopFade.setInterpolator(new AccelerateDecelerateInterpolator());
        desktopFade.addUpdateListener(a->{
            if(a!=desktopFade||version!=generation)return;
            host.desktopAlpha((float)a.getAnimatedValue());
        });
        desktopFade.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator animation){
                if(animation!=desktopFade)return;
                desktopFade=null;
                if(version==generation&&state==State.ACTIVE)host.desktopVisible(false);
            }
        });
        desktopFade.start();
    }
    private void fadeInExternal(){
        externalReturning=false;
        host.desktopVisible(true);
        host.desktopAlpha(1f);
        stopDesktopFade();
        int version=++generation;
        host.desktopAlpha(0f);
        wallpapers.desktopAlpha(0f);
        desktopFade=ValueAnimator.ofFloat(0f,1f);
        desktopFade.setDuration(ENTER_FADE_MS);
        desktopFade.setInterpolator(new AccelerateDecelerateInterpolator());
        desktopFade.addUpdateListener(a->{
            if(a!=desktopFade||version!=generation)return;
            float value=(float)a.getAnimatedValue();
            host.desktopAlpha(value);
            wallpapers.desktopAlpha(value);
        });
        desktopFade.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator animation){
                if(animation!=desktopFade)return;
                desktopFade=null;
                if(version==generation){host.desktopAlpha(1f);wallpapers.desktopAlpha(1f);}
            }
        });
        desktopFade.start();
    }
    private void showInformation(int duration,Runnable after){
        information.animate().cancel();
        information.setVisibility(View.VISIBLE);
        information.setAlpha(duration>0?0f:1f);
        information.active(true);
        refreshClock();
        refreshQuote(true);
        if(duration>0)information.animate().alpha(1f).setDuration(duration).withEndAction(()->{
            if(state==State.ENTERING&&after!=null)after.run();
        }).start();
        else if(after!=null)after.run();
    }
    private void hideInformation(){
        if(information==null)return;
        information.animate().cancel();
        information.setAlpha(1f);
        information.setVisibility(View.GONE);
    }
    private void stopDesktopFade(){
        if(desktopFade!=null){
            ValueAnimator fade=desktopFade;
            desktopFade=null;
            fade.cancel();
        }
    }
    private void stopRotation(){
        main.removeCallbacks(nextImage);
        wallpapers.temporaryRotation(null);
        rotationId="";rotationPrepared=null;failedMedia.clear();
    }
    private void advance(String id,boolean failed){
        if(!id.equals(rotationId)||!settings.rotating()||state!=State.ACTIVE&&state!=State.ENTERING)return;
        if(failed)failedMedia.add(id);
        String next=settings.selection.next(id,failedMedia);
        if(next==null){
            Runnable prepared=rotationPrepared;
            stopRotation();
            wallpapers.showTemporary(WallpaperCatalog.DEFAULT,prepared);
        }else if(!next.equals(id))showRotationItem(next,settings.fadeMillis);
    }
    private void showRotationItem(String id,int fadeMillis){
        main.removeCallbacks(nextImage);
        rotationId=id;
        WallpaperCatalog.Entry entry=media.entry(id);
        if(entry==null){advance(id,true);return;}
        int version=generation;
        wallpapers.showTemporary(id,false,true,entry.video()&&settings.sound?settings.volume:0,fadeMillis,()->{
            if(version!=generation||!id.equals(rotationId))return;
            if(rotationPrepared!=null){
                Runnable ready=rotationPrepared;rotationPrepared=null;ready.run();
            }
            if(entry.video()){
                wallpapers.setScreensaverDrift(false);
            }else{
                wallpapers.setScreensaverDrift(true);
                main.postDelayed(nextImage,settings.imageSeconds*1000L);
            }
        });
    }
    private boolean currentVideo(WallpaperCatalog catalog){
        WallpaperCatalog.Entry current=catalog.find(rotationId);
        return settings.rotating()?current!=null&&current.video():settings.video(catalog);
    }
    private void prepareBackground(WallpaperCatalog catalog,Runnable prepared,int fadeMillis){
        if(settings.clockOnly()){
            if(fadeMillis==0)wallpapers.showTemporaryBlank(prepared,0);
            return;
        }
        boolean follow=ScreensaverSettings.FOLLOW.equals(settings.mode)||settings.wall();
        if(settings.movieWall()||settings.customBlank(catalog))wallpapers.showTemporaryBlank(prepared,fadeMillis);
        else wallpapers.showTemporary(settings.resolved(catalog),follow&&catalog.weather&&WeatherWallpaperMode.ready(activity),
            catalog.weatherDayNight,videoVolume(catalog),fadeMillis,prepared);
    }
    private int videoVolume(WallpaperCatalog catalog){
        boolean video=settings.wall()?settings.content(ScreensaverSettings.FOLLOW).video(catalog):currentVideo(catalog);
        return settings.sound&&video?settings.volume:0;
    }
    private void wallReady(boolean available){
        if(!wallBackground||state==State.OFF||state==State.EXITING)return;
        if(available){
            Runnable ready=wallPrepared;
            wallPrepared=null;
            if(ready!=null)ready.run();
            return;
        }
        hideWall();
        int version=generation;
        if(enterFade>0){
            startDesktopFade(version,enterFade);
            showInformation(enterFade,null);
        }
        prepareBackground(media.snapshot(),()->{
            if(version!=generation||state==State.OFF||state==State.EXITING)return;
            state=State.ACTIVE;host.desktopVisible(false);information.setVisibility(View.VISIBLE);information.active(true);refreshClock();
        },enterFade);
    }
    private void hideWall(){
        wallBackground=false;
        wallPrepared=null;
        if(wall!=null){
            wall.animate().cancel();
            wall.setAlpha(1f);
            wall.clear();
            wall.setVisibility(View.GONE);
        }
    }
    private boolean staticImageScreensaver(WallpaperCatalog catalog){
        return !wallBackground&&settings!=null&&!settings.clockOnly()&&!settings.movieWall()
            &&!settings.customBlank(catalog)&&!currentVideo(catalog)
            &&!(ScreensaverSettings.FOLLOW.equals(settings.mode)&&catalog.weather);
    }
    void settingsChanged(){
        ScreensaverSettings next=read();if(next==null)return;boolean changed=settings!=next;settings=next;updateFlipSound();
        if(changed)XiaomiScreensaver.sync(activity);
        if(state==State.OFF){if(changed)interaction();return;}if(state==State.EXITING)return;
        if(ScreensaverSettings.AERIAL_VIEWS.equals(settings.mode)){exit();return;}
        WallpaperCatalog catalog=media.snapshot();
        if(!mediaKey.equals(mediaKey(settings,catalog)))present();else{
            if(!wallBackground)wallpapers.temporaryVolume(videoVolume(catalog));wallpapers.setScreensaverDrift(state==State.ACTIVE&&staticImageScreensaver(catalog));host.weatherDemand(settings.showWeather);if(state==State.ACTIVE){if(changed)refreshClock();else render(System.currentTimeMillis());}}
    }
    private Runnable pendingExit;
    void exit(){exit(null);}
    void exit(Runnable after){
        if(state==State.OFF){if(after!=null)after.run();return;}
        if(state==State.EXITING){
            if(after!=null){
                Runnable prev=pendingExit;
                pendingExit=prev==null?after:()->{prev.run();after.run();};
            }
            return;
        }
        stopRotation();
        pendingExit=after;
        DiagnosticLog.info("screensaver.transition","state=exiting");if(wall!=null)wall.active(false);if(information!=null)information.active(false);if(flipSound!=null)flipSound.stop();wallpapers.setScreensaverDrift(false);state=State.EXITING;int version=++generation;stopDesktopFade();main.removeCallbacks(tick);host.weatherDemand(false);
        wallpapers.restoreDesktop(()->{
            if(version!=generation||state!=State.EXITING)return;
            hideWall();hideInformation();host.desktopVisible(true);host.desktopAlpha(1f);wallpapers.desktopAlpha(1f);state=State.OFF;DiagnosticLog.info("screensaver.transition","state=off evidence=background_callback");host.restoreFocus();interaction();
            Runnable done=pendingExit;pendingExit=null;if(done!=null)done.run();
        });
    }
    void pause(){
        stopRotation();
        stopDesktopFade();
        wallpapers.desktopAlpha(1f);
        pendingExit=null;
        if(externalLaunch!=null){
            main.removeCallbacks(externalLaunch);externalLaunch=null;externalReturning=false;
            host.desktopVisible(true);host.desktopAlpha(1f);
        }
        externalLaunching=false;
        hideWall();if(information!=null)information.active(false);if(flipSound!=null)flipSound.stop();wallpapers.setScreensaverDrift(false);eligible=false;main.removeCallbacks(idle);main.removeCallbacks(tick);++generation;
        if(state!=State.OFF){state=State.OFF;hideInformation();host.desktopVisible(true);host.weatherDemand(false);wallpapers.cancelTemporary();host.restoreFocus();}
        // Retain held wake gestures across focus/lifecycle transitions until their releases arrive.
    }
    static boolean systemKey(int key){return key==KeyEvent.KEYCODE_HOME||key==KeyEvent.KEYCODE_POWER||key==KeyEvent.KEYCODE_TV_POWER||key==KeyEvent.KEYCODE_STB_POWER||key==KeyEvent.KEYCODE_AVR_POWER||key==KeyEvent.KEYCODE_SLEEP||key==KeyEvent.KEYCODE_WAKEUP||key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN||key==KeyEvent.KEYCODE_VOLUME_MUTE||key==KeyEvent.KEYCODE_MUTE;}
    boolean key(KeyEvent event){
        int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_HOME&&state!=State.OFF){
            if(state!=State.EXITING&&event.getAction()==KeyEvent.ACTION_DOWN)exit();
            return true;
        }
        if(systemKey(key)){interaction();return false;}
        Long held=wakeKeys.get(key);
        if(held!=null&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&event.getDownTime()!=held){wakeKeys.remove(key);held=null;}
        if(state==State.OFF&&held==null)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN){wakeKeys.put(key,event.getDownTime());exit();}
        else if(event.getAction()==KeyEvent.ACTION_UP)wakeKeys.remove(key);
        return true;
    }
    boolean touch(MotionEvent event){
        if(state==State.OFF&&!wakeTouch)return false;
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){wakeTouch=true;exit();}
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)wakeTouch=false;
        return true;
    }
    boolean pointer(MotionEvent event){
        if(state!=State.OFF&&event.getActionMasked()==MotionEvent.ACTION_SCROLL){exit();return true;}return false;
    }
    boolean showing(){return state!=State.OFF;}
    boolean embedded(){return state!=State.OFF&&!externalTrip();}
    /** True while an external saver is the configured mode; that trip is short, so icons must survive it. */
    boolean externalTrip(){
        ScreensaverSettings current=store.current();
        return current!=null&&(ScreensaverSettings.XIAOMI.equals(current.mode)||ScreensaverSettings.AERIAL_VIEWS.equals(current.mode));
    }
    void weatherChanged(WeatherData value){weatherData=value;if(state==State.ACTIVE||state==State.ENTERING)render(System.currentTimeMillis());}
    void forecastChanged(){if(state==State.ACTIVE||state==State.ENTERING)render(System.currentTimeMillis());}
    void clockTick(){
        if(state!=State.ACTIVE)return;
        long now=System.currentTimeMillis();
        if(now/60000!=renderedMinute)render(now);
        else information.updateTime(now);
        scheduleTick(now);
    }
    void timeChanged(){
        if(information!=null)information.resetTime();
        if(flipSound!=null)flipSound.stop();
        refreshClock();
    }
    private void refreshClock(){
        if(state!=State.ACTIVE&&state!=State.ENTERING)return;
        long now=System.currentTimeMillis();
        render(now);
        scheduleTick(now);
    }
    void refreshQuote(boolean retry){
        if(state==State.ACTIVE||state==State.ENTERING)information.refreshQuote(System.currentTimeMillis(),settings!=null&&!settings.digitalMode()&&new DesktopSettingsStore(activity).showScreensaverQuote(),true,retry);
    }
    private void render(long now){
        if(settings==null)return;
        renderedMinute=now/60000;
        boolean emptyMovieWall=settings.movieWall()&&!wallBackground;
        ScreensaverSettings displayed=emptyMovieWall?settings.content(ScreensaverSettings.CLOCK):settings;
        information.setBackgroundColor(displayed.clockOnly()?0xff000000:Color.TRANSPARENT);
        boolean visible=weatherData!=null&&weatherData.usable(now);
        WeatherForecast forecast=visible?weatherStore.forecast(weatherData,now):null;
        refreshQuote(false);
        information.show(displayed,now,visible?weatherData:null,forecast);
    }
    void destroy(){pause();if(movieWall!=null)movieWall.removeListener(movieWallChanged);if(wall!=null)wall.destroy();destroyed=true;if(flipSound!=null)flipSound.destroy();activity.unregisterReceiver(screen);main.removeCallbacksAndMessages(null);}
}
