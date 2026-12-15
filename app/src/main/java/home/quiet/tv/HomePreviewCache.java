package home.quiet.tv;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import java.util.*;

/** One process-local scene. Cached data never owns a settings Activity or View. */
final class HomePreviewCache implements ComponentCallbacks2 {
    private static HomePreviewCache instance;
    private final Set<Runnable> listeners=new HashSet<>();
    private long packages,generation;
    private Scene scene;
    private Bitmap settingsBackdrop;
    private boolean settingsBackdropPreblurred;
    private long settingsBackdropId;
    private String menuIdentity;
    private long menuId;
    private Bitmap menuImage;
    private boolean menuPreblurred;
    private long menuGlassId=-1;
    private QuickControlGlass.Prepared menuGlass;
    private boolean menuGlassPending;
    private long menuBlurId=-1;
    private Bitmap menuBlur;
    private boolean menuBlurPending;
    private Bitmap sheetPageSource;
    private int sheetPageGeneration=-1;
    private QuickControlGlass.Prepared sheetPageGlass;
    private String settingsPageBackdropIdentity;
    private Bitmap settingsPageBackdrop;
    synchronized long keepSettingsBackdrop(Bitmap image){return keepSettingsBackdrop(image,false);}
    synchronized long keepSettingsBackdrop(Bitmap image,boolean preblurred){settingsBackdrop=image;settingsBackdropPreblurred=preblurred;return ++settingsBackdropId;}
    synchronized Bitmap settingsBackdrop(long id){return id==settingsBackdropId&&settingsBackdrop!=null&&!settingsBackdrop.isRecycled()?settingsBackdrop:null;}
    synchronized boolean settingsBackdropPreblurred(long id){return id==settingsBackdropId&&settingsBackdrop!=null&&!settingsBackdrop.isRecycled()&&settingsBackdropPreblurred;}
    synchronized long keepMenuBackdrop(String identity,Bitmap image,boolean preblurred){
        if(identity!=null&&identity.equals(menuIdentity)&&menuImage!=null&&!menuImage.isRecycled())return menuId;
        menuIdentity=identity;menuImage=image;menuPreblurred=preblurred;
        menuGlass=null;menuGlassId=-1;menuGlassPending=false;
        menuBlur=null;menuBlurId=-1;menuBlurPending=false;
        return menuId=++settingsBackdropId;
    }
    synchronized long menuBackdropId(String identity){return identity!=null&&identity.equals(menuIdentity)&&menuImage!=null&&!menuImage.isRecycled()?menuId:-1;}
    synchronized Bitmap menuBackdrop(long id){return id>=0&&id==menuId&&menuImage!=null&&!menuImage.isRecycled()?menuImage:null;}
    synchronized boolean menuBackdropPreblurred(long id){return id>=0&&id==menuId&&menuImage!=null&&!menuImage.isRecycled()&&menuPreblurred;}
    synchronized boolean menuGlassScheduled(long id){
        if(id<0||id!=menuId||menuGlassPending||menuGlassId==id)return false;
        menuGlassPending=true;return true;
    }
    synchronized void keepMenuGlass(long id,QuickControlGlass.Prepared prepared){
        if(id<0||id!=menuId||prepared==null)return;
        menuGlassId=id;menuGlass=prepared;menuGlassPending=false;
    }
    synchronized void menuGlassUnavailable(long id){
        if(id<0||id!=menuId)return;
        menuGlassPending=false;
    }
    synchronized QuickControlGlass.Prepared menuGlass(long id){return id>=0&&id==menuId&&id==menuGlassId?menuGlass:null;}
    synchronized boolean menuBlurScheduled(long id){
        if(id<0||id!=menuId||menuBlurPending||menuBlurId==id)return false;
        menuBlurPending=true;return true;
    }
    synchronized void menuBlurUnavailable(long id){if(id>=0&&id==menuId)menuBlurPending=false;}
    synchronized void keepMenuBlur(long id,Bitmap image){if(id>=0&&id==menuId&&image!=null){menuBlurId=id;menuBlur=image;menuBlurPending=false;}}
    synchronized Bitmap menuBlur(long id){return id>=0&&id==menuId&&id==menuBlurId&&menuBlur!=null&&!menuBlur.isRecycled()?menuBlur:null;}
    synchronized void keepSheetPageGlass(Bitmap source,QuickControlGlass.Prepared prepared){
        if(source==null||prepared==null)return;
        sheetPageSource=source;sheetPageGeneration=source.getGenerationId();sheetPageGlass=prepared;
    }
    synchronized QuickControlGlass.Prepared sheetPageGlass(Bitmap source){
        return source!=null&&!source.isRecycled()&&source==sheetPageSource&&source.getGenerationId()==sheetPageGeneration?sheetPageGlass:null;
    }
    synchronized void keepSettingsPageBackdrop(String identity,Bitmap image){if(identity==null||image==null||image.isRecycled())return;settingsPageBackdropIdentity=identity;settingsPageBackdrop=image;}
    synchronized Bitmap settingsPageBackdrop(String identity){return identity!=null&&identity.equals(settingsPageBackdropIdentity)&&settingsPageBackdrop!=null&&!settingsPageBackdrop.isRecycled()?settingsPageBackdrop:null;}
    static synchronized HomePreviewCache get(Context context){
        if(instance==null)instance=new HomePreviewCache(context.getApplicationContext());return instance;
    }
    private HomePreviewCache(Context app){
        IntentFilter filter=new IntentFilter(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addDataScheme("package");
        androidx.core.content.ContextCompat.registerReceiver(app,new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){
            ArrayList<Runnable> notify;
            synchronized(HomePreviewCache.this){++packages;clearScene();notify=new ArrayList<>(listeners);}
            for(Runnable listener:notify)listener.run();
        }},filter,androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        app.registerComponentCallbacks(this);
    }
    synchronized long packages(){return packages;}
    synchronized long generation(){return generation;}
    synchronized Scene scene(){return scene;}
    synchronized void save(Scene value,long expectedGeneration){if(generation==expectedGeneration&&value.key.apps.packages==packages)scene=value;}
    synchronized void listen(Runnable listener){listeners.add(listener);}
    synchronized void unlisten(Runnable listener){listeners.remove(listener);}
    private void clearScene(){scene=null;++generation;}
    synchronized void clear(){
        clearScene();settingsBackdrop=null;settingsBackdropPreblurred=false;++settingsBackdropId;
        menuIdentity=null;menuImage=null;menuPreblurred=false;menuGlass=null;menuGlassId=-1;menuGlassPending=false;menuBlur=null;menuBlurId=-1;menuBlurPending=false;
        sheetPageSource=null;sheetPageGeneration=-1;sheetPageGlass=null;
        settingsPageBackdropIdentity=null;settingsPageBackdrop=null;
    }
    @Override public void onConfigurationChanged(Configuration configuration){clear();}
    @Override public void onLowMemory(){clear();}
    @Override public void onTrimMemory(int level){if(level>=ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)clear();}

    static final class Key {
        final HomeCatalogRefresh.Input apps;
        final String wallpaper,configuration,previewContext;
        Key(HomeCatalogRefresh.Input apps,String wallpaper,String configuration){this(apps,wallpaper,configuration,"");}
        Key(HomeCatalogRefresh.Input apps,String wallpaper,String configuration,String previewContext){this.apps=apps;this.wallpaper=wallpaper;this.configuration=configuration;this.previewContext=previewContext;}
        static Key read(Context context,boolean chinese,long packages){
            DesktopSettingsStore settings=new DesktopSettingsStore(context);WallpaperStore store=WallpaperStore.get(context);WallpaperCatalog catalog=store.snapshot();
            String wallpaper=store.imageKey(catalog.current)+":"+store.imageKey(catalog.staticBeforeVideo)+":"+store.imageKey(catalog.lastLocal);
            HomeCatalogRefresh.Input apps=new HomeCatalogRefresh.Input(new DockStore(context).load(),new HomeOrderStore(context).displaySignature(),
                new ChildModeStore(context).revision(),AppCoverStore.get(context).revision(),packages,settings.showHomeApps(),
                new HomeVisibilityStore(context).signature()+new AppNameStore(context).signature()+new BootAppStore(context).watchRevision()+":"+settings.appListSignature()+":"+new AppFolderStore(context).signature());
            android.util.DisplayMetrics screen=context.getResources().getDisplayMetrics();
            return new Key(apps,wallpaper,screen.widthPixels+":"+screen.heightPixels+":"+screen.densityDpi+":"+chinese);
        }
        boolean sameApps(Key other){return apps.equals(other.apps)&&configuration.equals(other.configuration)&&previewContext.equals(other.previewContext);}
        boolean sameWallpaper(Key other){return wallpaper.equals(other.wallpaper)&&configuration.equals(other.configuration);}
        @Override public boolean equals(Object other){return other instanceof Key&&sameApps((Key)other)&&sameWallpaper((Key)other);}
        @Override public int hashCode(){return Objects.hash(apps,wallpaper,configuration,previewContext);}
    }
    static final class Scene {
        final Key key;
        final List<Bitmap> art,gridArt;
        final List<String> names,gridNames,ids,gridIds;
        Scene(Key key,List<Bitmap> art,List<String> names,List<Bitmap> gridArt,List<String> gridNames,List<String> ids,List<String> gridIds){
            this.key=key;
            this.art=Collections.unmodifiableList(new ArrayList<>(art));this.names=Collections.unmodifiableList(new ArrayList<>(names));
            this.gridArt=Collections.unmodifiableList(new ArrayList<>(gridArt));this.gridNames=Collections.unmodifiableList(new ArrayList<>(gridNames));this.ids=Collections.unmodifiableList(new ArrayList<>(ids));this.gridIds=Collections.unmodifiableList(new ArrayList<>(gridIds));
        }
    }
}
