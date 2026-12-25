package home.quiet.tv;

import android.content.Context;
import android.content.Intent;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import androidx.core.graphics.ColorUtils;

/** One local artwork policy for the home, Dock editor and sorting preview. */
final class AppArtwork {
    static final int WIDTH=360,HEIGHT=203,NEUTRAL=0xff505966;
    private static final int ICON_SAMPLE=192;
    private static final float LOGO=.5f;
    private static final android.util.LruCache<String,Drawable> APPLICATION_ICONS=new android.util.LruCache<>(64);
    private static volatile int cachedDisplayWidth=-1,cachedOutputWidth=WIDTH;

    static Bitmap load(Context context,ResolveInfo info){
        Bitmap artwork=confirmedCustom(context,info.activityInfo.packageName);
        return artwork!=null?artwork:load(context,info,false,null);
    }
    static Bitmap load(Context context,ResolveInfo info,long lastUpdateTime){
        return load(context,info);
    }
    static boolean usesIcon(String shape){return !"rectangle".equals(shape);}
    static Bitmap load(Context context,ResolveInfo info,boolean allowCustom){
        return load(context,info,allowCustom,null);
    }
    static Bitmap load(Context context,ResolveInfo info,boolean allowCustom,String source){
        return load(context,info,allowCustom,source,false);
    }
    static Bitmap load(Context context,ResolveInfo info,String source,boolean useIcon){
        Bitmap custom=confirmedCustom(context,info.activityInfo.packageName);
        if(custom!=null)return custom;
        return load(context,info,false,source,useIcon);
    }
    static Bitmap load(Context context,ResolveInfo info,boolean allowCustom,String source,boolean useIcon){
        int outputWidth=width(context);
        String artworkSource=source==null?sourceKey(context,info):source;
        if(allowCustom){
            String pkg=info.activityInfo.packageName;
            java.io.File file=AppCoverStore.get(context).file(pkg);
            if(file!=null){
                Bitmap custom=AppArtworkCache.loadAnySize(context,"cover|"+outputWidth+"|"+artworkSource+"|"+file.getName(),
                    ()->decodeCustom(context,file));
                if(custom!=null)return custom;
            }
        }
        return original(context,info,outputWidth,artworkSource,useIcon);
    }
    static String artworkSource(String pkg,long updatedAt){return pkg+":"+updatedAt;}
    static long updatedAt(Context context,String pkg){
        try{return context.getPackageManager().getPackageInfo(pkg,0).lastUpdateTime;}
        catch(PackageManager.NameNotFoundException missing){return -1;}
    }
    private static Bitmap original(Context context,ResolveInfo info,int outputWidth,String source,boolean useIcon){
        int width=useIcon?iconSide(outputWidth):outputWidth;
        int height=useIcon?width:Math.round(HEIGHT*outputWidth/(float)WIDTH);
        return AppArtworkCache.load(context,source+(useIcon?"|icon":"|banner"),width,height,()->renderOriginal(context,info,outputWidth,useIcon));
    }
    private static Bitmap renderOriginal(Context context,ResolveInfo info,int outputWidth,boolean useIcon){
        PackageManager pm=context.getPackageManager();Drawable banner=null;
        ActivityInfo activity=info.activityInfo;
        if(useIcon){
            Drawable icon=resource(pm,activity.applicationInfo,activity.applicationInfo.icon);
            if(icon==null)icon=resource(pm,activity.applicationInfo,activity.getIconResource());
            if(icon==null)icon=info.loadIcon(pm);
            return NativeAppIcon.render(icon!=null?icon:new QuickControlIcon("app-window"),outputWidth);
        }
        Bitmap system=SystemArtwork.render(activity.packageName,outputWidth);
        if(system!=null)return system;
        if(Build.VERSION.SDK_INT>=21){banner=resource(pm,activity.applicationInfo,activity.getBannerResource());if(banner==null)banner=activity.loadBanner(pm);}
        if(!bannerUsable(banner))banner=null;
        Drawable art=banner;
        if(art==null)art=declaredIcon(pm,activity.applicationInfo,activity.getIconResource());
        return render(art!=null?art:new QuickControlIcon("app-window"),banner!=null,outputWidth);
    }

    static Bitmap thumbnail(Context context,String pkg,long updatedAt,Drawable fallback,int outputWidth){
        return thumbnail(context,pkg,updatedAt,fallback,outputWidth,false);
    }
    static Bitmap thumbnail(Context context,String pkg,long updatedAt,Drawable fallback,int outputWidth,boolean useIcon){
        java.io.File file=AppCoverStore.get(context).file(pkg);
        if(file!=null&&(!LegacyIconRecovery.supported()||LegacyIconRecovery.get(context).confirmed(pkg,file.getName()))){
            try{Bitmap image=AppCoverImages.load(file,outputWidth);if(image!=null)return image;}
            catch(RuntimeException|OutOfMemoryError unavailable){android.util.Log.w("QuietTV","Custom cover unavailable; using original artwork");}
        }
        int resultWidth=useIcon?iconSide(outputWidth):outputWidth;
        int resultHeight=useIcon?resultWidth:Math.round(HEIGHT*outputWidth/(float)WIDTH);
        String source="thumbnail|"+pkg+"|"+updatedAt+(useIcon?"|icon":"|banner");
        return AppArtworkCache.load(context,source,resultWidth,resultHeight,()->{
            ResolveInfo entry=new HomeAppCatalog(context).find(pkg);
            if(entry==null)entry=launchEntry(context,pkg);
            if(entry!=null)return renderOriginal(context,entry,outputWidth,useIcon);
            Bitmap system=useIcon?null:SystemArtwork.render(pkg,outputWidth);if(system!=null)return system;
            PackageManager pm=context.getPackageManager();
            ApplicationInfo info=null;
            try{info=pm.getApplicationInfo(pkg,0);}
            catch(PackageManager.NameNotFoundException missing){}
            Drawable art=useIcon?resource(pm,info,info==null?0:info.icon):declaredIcon(pm,info,0);
            if(useIcon&&art==null&&info!=null)art=info.loadIcon(pm);
            if(art==null)art=fallback==null?new QuickControlIcon("app-window"):fallback;
            synchronized(art){return useIcon?NativeAppIcon.render(art,outputWidth):render(art,false,resultWidth,resultHeight);}
        });
    }

    static Bitmap load(Context context,String pkg,ApplicationInfo info){
        return load(context,pkg,info,false);
    }
    static Bitmap load(Context context,String pkg,ApplicationInfo info,boolean useIcon){
        Bitmap custom=confirmedCustom(context,pkg);if(custom!=null)return custom;
        int outputWidth=width(context),outputHeight=Math.round(HEIGHT*outputWidth/(float)WIDTH);
        long updatedAt=-1;
        try{updatedAt=context.getPackageManager().getPackageInfo(pkg,0).lastUpdateTime;}catch(PackageManager.NameNotFoundException missing){}
        String source="app|"+pkg+"|"+updatedAt;
        int resultWidth=useIcon?iconSide(outputWidth):outputWidth,resultHeight=useIcon?resultWidth:outputHeight;
        return AppArtworkCache.load(context,source+(useIcon?"|icon":"|banner"),resultWidth,resultHeight,()->{
            ResolveInfo entry=new HomeAppCatalog(context).find(pkg);
            if(entry==null)entry=launchEntry(context,pkg);
            if(entry!=null)return renderOriginal(context,entry,outputWidth,useIcon);
            Bitmap system=useIcon?null:SystemArtwork.render(pkg,outputWidth);if(system!=null)return system;
            PackageManager pm=context.getPackageManager();
            Drawable icon=useIcon?resource(pm,info,info==null?0:info.icon):declaredIcon(pm,info,0);
            if(useIcon&&icon==null&&info!=null)icon=info.loadIcon(pm);
            return useIcon?NativeAppIcon.render(icon==null?new QuickControlIcon("app-window"):icon,outputWidth):render(icon==null?new QuickControlIcon("app-window"):icon,false,resultWidth,resultHeight);
        });
    }

    private static ResolveInfo launchEntry(Context context,String pkg){
        PackageManager pm=context.getPackageManager();
        for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER,"android.intent.category.APPSTORE_LAUNCHER"}){
            Intent query=new Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(pkg);
            for(ResolveInfo info:pm.queryIntentActivities(query,PackageManager.MATCH_DISABLED_COMPONENTS))if(info.activityInfo!=null)return info;
        }
        return null;
    }

    private static String sourceKey(Context context,ResolveInfo info){
        String pkg=info.activityInfo.packageName;
        try{return artworkSource(pkg,context.getPackageManager().getPackageInfo(pkg,0).lastUpdateTime);}
        catch(PackageManager.NameNotFoundException missing){return pkg+":missing";}
    }

    static Drawable originalIcon(Context context,String pkg)throws PackageManager.NameNotFoundException{
        PackageManager pm=context.getPackageManager();ResolveInfo entry=new HomeAppCatalog(context).find(pkg);
        ApplicationInfo app=entry==null?pm.getApplicationInfo(pkg,0):entry.activityInfo.applicationInfo;
        Drawable icon=declaredIcon(pm,app,entry==null?0:entry.activityInfo.getIconResource());
        return icon==null?new QuickControlIcon("app-window"):icon;
    }
    static Drawable applicationIcon(Context context,String pkg)throws PackageManager.NameNotFoundException{
        PackageManager pm=context.getPackageManager();
        Drawable icon=declaredIcon(pm,pm.getApplicationInfo(pkg,0),0);
        return icon==null?new QuickControlIcon("app-window"):icon;
    }
    static Drawable applicationIcon(Context context,ResolveInfo entry){
        if(entry==null||entry.activityInfo==null||entry.activityInfo.applicationInfo==null)return new QuickControlIcon("app-window");
        ApplicationInfo app=entry.activityInfo.applicationInfo;
        int density=context.getResources().getDisplayMetrics().densityDpi;
        String key=app.packageName+":"+app.sourceDir+":"+density;
        Drawable icon=APPLICATION_ICONS.get(key);
        if(icon!=null)return icon;
        icon=declaredIcon(context.getPackageManager(),app,0,density);
        if(icon==null)icon=new QuickControlIcon("app-window");
        APPLICATION_ICONS.put(key,icon);
        return icon;
    }

    static boolean displayedAsContain(Context context,String pkg){
        AppCoverStore covers=AppCoverStore.get(context);
        return covers.contain(pkg)&&(!LegacyIconRecovery.supported()
            ||LegacyIconRecovery.get(context).confirmed(pkg,covers.key(pkg)));
    }

    static Bitmap desktopCover(Context context,String pkg,Bitmap image){
        try{return AppCoverImages.desktopBacking(image,AppCoverStore.get(context).artworkForm(pkg));}
        catch(OutOfMemoryError unavailable){return image;}
    }

    static String previewRevision(Context context){
        return LegacyIconRecovery.supported()?LegacyIconRecovery.get(context).signature():"";
    }

    private static Bitmap confirmedCustom(Context context,String pkg){
        java.io.File file=AppCoverStore.get(context).file(pkg);
        if(file==null||LegacyIconRecovery.supported()&&!LegacyIconRecovery.get(context).confirmed(pkg,file.getName()))return null;
        return decodeCustom(context,file);
    }

    static Bitmap custom(Context context,String pkg){return custom(context,pkg,null);}
    static Bitmap custom(Context context,String pkg,String expected){
        java.io.File file=AppCoverStore.get(context).file(pkg);
        return file==null||expected!=null&&!expected.equals(file.getName())?null:decodeCustom(context,file);
    }
    private static Bitmap decodeCustom(Context context,java.io.File file){
        try{return AppCoverImages.load(file,width(context));}
        catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("QuietTV","Custom cover unavailable; using original artwork");return null;}
    }

    private static Drawable resource(PackageManager pm,ApplicationInfo app,int id){
        if(id==0)return null;
        try{return Build.VERSION.SDK_INT>=15?pm.getResourcesForApplication(app).getDrawableForDensity(id,android.util.DisplayMetrics.DENSITY_XXHIGH):pm.getResourcesForApplication(app).getDrawable(id);}
        catch(PackageManager.NameNotFoundException|android.content.res.Resources.NotFoundException|SecurityException e){return null;}
    }
    private static Drawable declaredIcon(PackageManager pm,ApplicationInfo app,int activityIcon){
        return declaredIcon(pm,app,activityIcon,android.util.DisplayMetrics.DENSITY_XXXHIGH);
    }
    private static Drawable declaredIcon(PackageManager pm,ApplicationInfo app,int activityIcon,int density){
        if(app==null)return null;
        android.content.res.Resources resources;
        try{resources=pm.getResourcesForApplication(app);}
        catch(PackageManager.NameNotFoundException unavailable){return null;}
        Drawable icon=iconResource(resources,activityIcon,density);
        if(icon==null)icon=iconResource(resources,app.icon,density);
        if(icon==null)icon=iconResource(resources,app.logo,density);
        return icon;
    }
    private static Drawable iconResource(android.content.res.Resources resources,int id,int density){
        if(id==0)return null;
        try{return Build.VERSION.SDK_INT>=15?resources.getDrawableForDensity(id,density):resources.getDrawable(id);}
        catch(android.content.res.Resources.NotFoundException|SecurityException unavailable){return null;}
    }
    private static boolean bannerUsable(Drawable banner){
        return banner!=null&&banner.getIntrinsicWidth()>0&&banner.getIntrinsicHeight()>0
            &&banner.getIntrinsicWidth()>=banner.getIntrinsicHeight()*4/3f;
    }
    static int width(Context context){
        int displayWidth=context.getResources().getDisplayMetrics().widthPixels;
        if(displayWidth==cachedDisplayWidth)return cachedOutputWidth;
        android.app.ActivityManager memory=(android.app.ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        int output=memory==null || UiCompat.lowRam(memory) || memory.getMemoryClass()<256?WIDTH
            :Math.max(WIDTH,Math.min(720,Math.round(WIDTH*displayWidth/1920f)));
        synchronized(AppArtwork.class){
            if(displayWidth==cachedDisplayWidth)return cachedOutputWidth;
            cachedDisplayWidth=displayWidth;cachedOutputWidth=output;return output;
        }
    }
    static int iconSide(int outputWidth){return Math.max(1,Math.round(outputWidth*256f/WIDTH));}
    static int targetWidth(int screenWidth,boolean lowRam,int memoryMb){
        if(lowRam || memoryMb<256)return WIDTH;
        return Math.max(WIDTH,Math.min(720,Math.round(WIDTH*screenWidth/1920f)));
    }

    static Bitmap render(Drawable art,boolean banner){return render(art,banner,WIDTH);}
    private static Bitmap render(Drawable art,boolean banner,int outputWidth){
        return render(art,banner,outputWidth,Math.round(HEIGHT*outputWidth/(float)WIDTH));
    }
    private static Bitmap render(Drawable art,boolean banner,int outputWidth,int outputHeight){
        if(!banner&&art!=null){
            if(Build.VERSION.SDK_INT>=26){
                Bitmap adaptive=AdaptiveIconArt.render(art,outputWidth,outputHeight);
                if(adaptive!=null)return adaptive;
            }
            int[] sample=raster(art,ICON_SAMPLE);
            SampleAnalysis analysis=analyze(sample);
            Bitmap plate=plate(art,sample,analysis,outputWidth,outputHeight);
            if(plate!=null)return plate;
            Bitmap legacy=legacy(art,sample,analysis,outputWidth,outputHeight);
            if(legacy!=null)return legacy;
        }
        return plain(art,banner,outputWidth,outputHeight);
    }
    private static Bitmap plain(Drawable art,boolean banner,int outputWidth,int outputHeight){
        float ratio=outputWidth/(float)WIDTH;
        int limitWidth=banner?outputWidth:Math.round(116*ratio),limitHeight=banner?outputHeight:Math.round(116*ratio);
        int nativeWidth=art==null?1:Math.max(1,art.getIntrinsicWidth()),nativeHeight=art==null?1:Math.max(1,art.getIntrinsicHeight());
        int width=nativeWidth,height=nativeHeight;
        float scale=Math.min(limitWidth/(float)width,limitHeight/(float)height);
        width=Math.max(1,Math.round(width*scale));height=Math.max(1,Math.round(height*scale));
        Bitmap source=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        // Changing bounds alone does not scale fixed-size layers, insets or bitmap gravity.
        // Scale their original coordinate space instead, without allocating a full-size bitmap.
        if(art!=null){Rect bounds=new Rect(art.getBounds());try{Canvas drawing=new Canvas(source);drawing.scale(width/(float)nativeWidth,height/(float)nativeHeight);art.setBounds(0,0,nativeWidth,nativeHeight);art.draw(drawing);}finally{art.setBounds(bounds);}}
        Bitmap result=Bitmap.createBitmap(outputWidth,outputHeight,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(result);
        int bg=background(source,banner);
        if(banner){
            canvas.drawColor(bg);
        }else{
            int[] tones=gradientColors(bg);
            Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            fill.setShader(new LinearGradient(0,0,outputWidth*.35f,outputHeight,tones[0],tones[1],Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,outputWidth,outputHeight,fill);
            fill.setShader(new RadialGradient(outputWidth*.5f,outputHeight*.36f,outputWidth*.58f,0x26ffffff,0x00ffffff,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,outputWidth,outputHeight,fill);

            Paint shadowPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            shadowPaint.setMaskFilter(new BlurMaskFilter(Math.max(1f,5f*ratio),BlurMaskFilter.Blur.NORMAL));
            int[] offset=new int[2];
            Bitmap shadow=source.extractAlpha(shadowPaint,offset);
            shadowPaint.setMaskFilter(null);
            shadowPaint.setColor(0x3a000000);
            canvas.drawBitmap(shadow,(outputWidth-width)/2f+offset[0],(outputHeight-height)/2f+offset[1]+2.5f*ratio,shadowPaint);
            shadow.recycle();
        }
        canvas.drawBitmap(source,(outputWidth-width)/2f,(outputHeight-height)/2f,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
        source.recycle();return result;
    }

    private static Bitmap plate(Drawable art,int[] sample,SampleAnalysis analysis,int outputWidth,int outputHeight){
        Rect box=analysis.solid;
        if(box==null)return null;
        int width=box.width(),height=box.height();
        if(width<ICON_SAMPLE/2||Math.abs(width-height)>width*.06f)return null;
        if(analysis.filled<width*height*.9f)return null;
        int edge=Math.max(1,Math.round(height*.04f)),depth=Math.max(1,Math.round(height*.06f));
        Integer top=band(sample,ICON_SAMPLE,box,box.top+edge,box.top+edge+depth);
        Integer bottom=band(sample,ICON_SAMPLE,box,box.bottom-1-edge-depth,box.bottom-1-edge);
        if(top==null||bottom==null||distance(top,bottom)>150)return null;
        RectF logo=logoOnPlate(sample,ICON_SAMPLE,box,top,bottom);
        if(logo==null)return null;
        float plateWidth=width/(float)ICON_SAMPLE,plateHeight=height/(float)ICON_SAMPLE;
        if(logo.width()>plateWidth*.9f||logo.height()>plateHeight*.9f
            ||logo.width()*logo.height()>plateWidth*plateHeight*.65f)return null;
        return iconTile(art,logo,top,bottom,outputWidth,outputHeight);
    }

    private static Bitmap iconTile(Drawable art,RectF logo,int top,int bottom,int outputWidth,int outputHeight){
        Placed placed=placeLogo(art,logo,outputWidth,outputHeight);
        if(placed==null)return null;
        int plate=ColorUtils.blendARGB(top,bottom,.5f);
        float[] hsl=new float[3];ColorUtils.colorToHSL(plate,hsl);
        boolean colored=hsl[1]>.25f&&hsl[2]>=.18f&&hsl[2]<=.85f;
        boolean multi=multiColor(placed.fore,placed.logoAt,plate);
        int tileTop,tileBottom;boolean white;
        if(!multi&&!colored){
            int[] tones=tileFromTint(logoTint(placed.fore,placed.logoAt,plate));
            tileTop=tones[0];tileBottom=tones[1];white=true;
        }else{
            int[] tones=tileFromPlate(top,bottom);
            tileTop=tones[0];tileBottom=tones[1];white=!multi;
        }
        cutOut(placed.fore,placed.logoAt,placed.at,top,bottom,white);
        Bitmap result=colorTile(tileTop,tileBottom,outputWidth,outputHeight);
        new Canvas(result).drawBitmap(placed.fore,0,0,null);
        placed.fore.recycle();
        return result;
    }

    private static Bitmap legacy(Drawable art,int[] sample,SampleAnalysis analysis,int outputWidth,int outputHeight){
        Rect box=analysis.solid;RectF visible=analysis.visible();
        if(box==null||visible==null)return null;
        int width=box.width(),height=box.height();
        boolean square=width>=ICON_SAMPLE*.88f&&height>=ICON_SAMPLE*.88f
            &&Math.abs(width-height)<=width*.06f&&analysis.filled>=width*height*.88f;
        if(!square){
            Placed placed=placeLogo(art,visible,outputWidth,outputHeight);
            if(placed==null)return null;
            if(!multiColor(placed.fore,placed.logoAt,0))whiten(placed.fore);
            return compose(tileFromTint(dominant(analysis)),placed.fore,outputWidth,outputHeight);
        }
        Placed placed=placeLogo(art,visible,outputWidth,outputHeight,true,1.25f);
        if(placed==null)return null;
        int edge=Math.max(1,Math.round(height*.04f)),depth=Math.max(1,Math.round(height*.06f));
        Integer top=band(sample,ICON_SAMPLE,box,box.top+edge,box.top+edge+depth);
        Integer bottom=band(sample,ICON_SAMPLE,box,box.bottom-1-edge-depth,box.bottom-1-edge);
        if(top!=null&&bottom!=null&&distance(top,bottom)<=260){
            float fade=placed.at.width()*.18f;
            feather(placed.fore,new RectF(placed.at.left+fade,placed.at.top+fade,placed.at.right-fade,placed.at.bottom-fade),0f,fade);
            return compose(new int[]{top,bottom},placed.fore,outputWidth,outputHeight);
        }
        return compose(tileFromTint(dominant(analysis)),placed.fore,outputWidth,outputHeight);
    }

    private static Bitmap compose(int[] tones,Bitmap fore,int outputWidth,int outputHeight){
        Bitmap result=colorTile(tones[0],tones[1],outputWidth,outputHeight);
        new Canvas(result).drawBitmap(fore,0,0,null);
        fore.recycle();
        return result;
    }

    private static int dominant(SampleAnalysis analysis){
        return background(analysis.pixels,ICON_SAMPLE,ICON_SAMPLE,false);
    }

    private static void whiten(Bitmap layer){
        int width=layer.getWidth(),height=layer.getHeight();int[] px=new int[width*height];
        layer.getPixels(px,0,width,0,0,width,height);
        for(int i=0;i<px.length;i++)px[i]=(px[i]&0xff000000)|0xffffff;
        layer.setPixels(px,0,width,0,0,width,height);
    }

    private static void feather(Bitmap layer,RectF keep,float margin,float fade){
        Canvas canvas=new Canvas(layer);Paint paint=new Paint();
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        feather(canvas,paint,layer.getWidth(),layer.getHeight(),keep.left,keep.right,margin,fade,true);
        feather(canvas,paint,layer.getWidth(),layer.getHeight(),keep.top,keep.bottom,margin,fade,false);
    }

    private static void feather(Canvas canvas,Paint paint,int width,int height,float from,float to,float margin,float fade,boolean horizontal){
        float span=to-from+2*(margin+fade),start=from-margin-fade,fraction=fade/span;
        paint.setShader(new LinearGradient(horizontal?start:0,horizontal?0:start,
            horizontal?start+span:0,horizontal?0:start+span,
            new int[]{0,0xff000000,0xff000000,0},new float[]{0,fraction,1-fraction,1},Shader.TileMode.CLAMP));
        canvas.drawRect(0,0,width,height,paint);
    }

    private static Placed placeLogo(Drawable art,RectF logo,int outputWidth,int outputHeight){
        return placeLogo(art,logo,outputWidth,outputHeight,false,1f);
    }

    private static Placed placeLogo(Drawable art,RectF logo,int outputWidth,int outputHeight,boolean round,float scale){
        float aspect=logo.width()/Math.max(.001f,logo.height());
        float logoHeight=Math.min(scale*LOGO*outputHeight/(float)Math.sqrt(aspect),Math.min(.66f*outputHeight,.62f*outputWidth/aspect));
        float box=logoHeight/Math.max(.001f,logo.height());
        int size=Math.max(16,Math.min(4*outputHeight,Math.round(box)));
        Bitmap icon=rasterBitmap(art,size);
        float left=outputWidth/2f-box*logo.centerX(),top=outputHeight/2f-box*logo.centerY();
        RectF at=new RectF(left,top,left+box,top+box);
        Bitmap fore=Bitmap.createBitmap(outputWidth,outputHeight,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(fore);
        if(round){
            Path clip=new Path();clip.addRoundRect(at,at.width()*.225f,at.width()*.225f,Path.Direction.CW);
            canvas.clipPath(clip);
        }
        canvas.drawBitmap(icon,null,at,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
        icon.recycle();
        return new Placed(fore,at,new RectF(at.left+at.width()*logo.left,at.top+at.height()*logo.top,
            at.left+at.width()*logo.right,at.top+at.height()*logo.bottom));
    }

    static Bitmap colorTile(int top,int bottom,int width,int height){
        Bitmap result=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(result);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        paint.setShader(new LinearGradient(0,0,width*.4f,height,top,bottom,Shader.TileMode.CLAMP));
        canvas.drawRect(0,0,width,height,paint);
        paint.setShader(new RadialGradient(width*.25f,-height*.2f,width*.8f,0x38ffffff,0x00ffffff,Shader.TileMode.CLAMP));
        canvas.drawRect(0,0,width,height,paint);
        return result;
    }

    private static Integer band(int[] px,int n,Rect box,int fromY,int toY){
        int fromX=box.left+box.width()/6,toX=box.right-box.width()/6;
        fromY=Math.max(box.top,fromY);toY=Math.min(box.bottom-1,toY);
        if(toX<=fromX||toY<fromY)return null;
        int count=(toX-fromX)*(toY-fromY+1);
        int[] red=new int[count],green=new int[count],blue=new int[count];
        int index=0;
        for(int y=fromY;y<=toY;y++)for(int x=fromX;x<toX;x++){
            int color=px[y*n+x];red[index]=Color.red(color);green[index]=Color.green(color);blue[index]=Color.blue(color);index++;
        }
        java.util.Arrays.sort(red);java.util.Arrays.sort(green);java.util.Arrays.sort(blue);
        int median=Color.rgb(red[count/2],green[count/2],blue[count/2]);
        int near=0;
        for(int y=fromY;y<=toY;y++)for(int x=fromX;x<toX;x++)if(distance(px[y*n+x],median)<=48)near++;
        return near>=count*.6f?median:null;
    }

    private static RectF logoOnPlate(int[] px,int n,Rect box,int top,int bottom){
        int inset=Math.round(box.width()*.08f);
        int left=n,topBound=n,right=-1,bottomBound=-1;
        for(int y=box.top+inset;y<box.bottom-inset;y++)for(int x=box.left+inset;x<box.right-inset;x++){
            int color=px[y*n+x];if(!solid(color))continue;
            int plate=ColorUtils.blendARGB(top,bottom,Math.max(0f,Math.min(1f,(y-box.top)/(float)box.height())));
            if(distance(color,plate)>72){
                left=Math.min(left,x);right=Math.max(right,x);topBound=Math.min(topBound,y);bottomBound=Math.max(bottomBound,y);
            }
        }
        return right<0?null:new RectF(left/(float)n,topBound/(float)n,(right+1)/(float)n,(bottomBound+1)/(float)n);
    }

    private static void cutOut(Bitmap layer,RectF logo,RectF icon,int top,int bottom,boolean white){
        int width=layer.getWidth(),height=layer.getHeight();
        int fromX=Math.max(0,(int)Math.floor(icon.left)-2),toX=Math.min(width,(int)Math.ceil(icon.right)+2);
        int fromY=Math.max(0,(int)Math.floor(icon.top)-2),toY=Math.min(height,(int)Math.ceil(icon.bottom)+2);
        int regionWidth=toX-fromX,regionHeight=toY-fromY;
        if(regionWidth<=0||regionHeight<=0)return;
        int[] px=new int[regionWidth*regionHeight];layer.getPixels(px,0,regionWidth,fromX,fromY,regionWidth,regionHeight);
        int[] plates=new int[regionHeight],distance=new int[regionWidth*regionHeight];
        float logoHeight=Math.max(1f,logo.height());
        for(int y=fromY;y<toY;y++)plates[y-fromY]=ColorUtils.blendARGB(top,bottom,Math.max(0f,Math.min(1f,(y-logo.top)/logoHeight)));
        for(int y=fromY;y<toY;y++)for(int x=fromX;x<toX;x++){
            int color=px[(y-fromY)*regionWidth+x-fromX];
            distance[(y-fromY)*regionWidth+x-fromX]=(color>>>24)==0?0:distance(color,plates[y-fromY]);
        }
        for(int y=fromY;y<toY;y++)for(int x=fromX;x<toX;x++){
            int localIndex=(y-fromY)*regionWidth+x-fromX;
            int color=px[localIndex];if((color>>>24)==0)continue;
            boolean nearPlate=false;int local=0;
            for(int yy=Math.max(fromY,y-2);yy<=Math.min(toY-1,y+2);yy++)for(int xx=Math.max(fromX,x-2);xx<=Math.min(toX-1,x+2);xx++){
                int value=distance[(yy-fromY)*regionWidth+xx-fromX];if(value<=24)nearPlate=true;if(value>local)local=value;
            }
            float share=nearPlate&&local>24?Math.max(0f,Math.min(1f,(distance[localIndex]-12f)/(local*.95f-12f))):1f;
            float keep=(nearPlate?share*inside(local):inside(distance[localIndex]));
            int alpha=Math.round(Color.alpha(color)*keep),rgb;
            if(white)rgb=0xffffff;
            else if(share>0f&&share<1f)rgb=unmix(color,plates[y-fromY],share);
            else rgb=color&0xffffff;
            px[localIndex]=(alpha<<24)|rgb;
        }
        layer.setPixels(px,0,regionWidth,fromX,fromY,regionWidth,regionHeight);
    }

    private static float inside(int distance){return Math.max(0f,Math.min(1f,(distance-24)/72f));}

    private static int unmix(int color,int plate,float share){
        return Color.rgb(unmix(color,plate,16,share),unmix(color,plate,8,share),unmix(color,plate,0,share));
    }

    private static int unmix(int color,int plate,int shift,float share){
        int base=(plate>>shift)&0xff,value=(color>>shift)&0xff;
        return Math.max(0,Math.min(255,Math.round(base+(value-base)/Math.max(.01f,share))));
    }

    private static boolean multiColor(Bitmap layer,RectF logo,int plate){
        int left=Math.max(0,(int)logo.left),top=Math.max(0,(int)logo.top);
        int right=Math.min(layer.getWidth(),(int)Math.ceil(logo.right)),bottom=Math.min(layer.getHeight(),(int)Math.ceil(logo.bottom));
        if(right<=left||bottom<=top)return false;
        int width=right-left,height=bottom-top;
        int[] px=new int[width*height];layer.getPixels(px,0,width,left,top,width,height);
        int[] bins=new int[14];int count=0;float[] hsv=new float[3];
        int plateBin=bin(plate,hsv);if(plateBin>=12)plateBin=-1;
        for(int color:px){
            if((color>>>24)<200||distance(color,plate)<96)continue;
            int value=bin(color,hsv);
            if(plateBin>=0&&(value==plateBin||value==(plateBin+1)%12||value==(plateBin+11)%12))continue;
            bins[value]++;count++;
        }
        if(count==0)return false;
        int significant=0;float threshold=count*.08f;
        for(int i=0;i<12;i++){
            int value=bins[i];
            if(value>0&&value>=bins[(i+11)%12]&&value>=bins[(i+1)%12]&&value+bins[(i+11)%12]+bins[(i+1)%12]>threshold)significant++;
        }
        if(bins[12]>threshold)significant++;
        if(bins[13]>threshold)significant++;
        return significant>=2;
    }

    private static int bin(int color,float[] hsv){
        Color.colorToHSV(color,hsv);
        return hsv[1]<.25f||hsv[2]<.2f?(hsv[2]>.6f?12:13):((int)((hsv[0]+15f)/30f))%12;
    }

    private static int logoTint(Bitmap layer,RectF logo,int plate){
        int left=Math.max(0,(int)logo.left),top=Math.max(0,(int)logo.top);
        int right=Math.min(layer.getWidth(),(int)Math.ceil(logo.right)),bottom=Math.min(layer.getHeight(),(int)Math.ceil(logo.bottom));
        if(right<=left||bottom<=top)return 0xff3a3a3c;
        int width=right-left,height=bottom-top;
        int[] px=new int[width*height];layer.getPixels(px,0,width,left,top,width,height);
        double red=0,green=0,blue=0,total=0;float[] hsv=new float[3];
        for(int color:px){
            if((color>>>24)<200||distance(color,plate)<96)continue;
            Color.colorToHSV(color,hsv);
            double weight=hsv[1]*hsv[2]+.02;
            red+=Color.red(color)*weight;green+=Color.green(color)*weight;blue+=Color.blue(color)*weight;total+=weight;
        }
        if(total==0)return 0xff3a3a3c;
        return Color.rgb((int)Math.round(red/total),(int)Math.round(green/total),(int)Math.round(blue/total));
    }

    private static int[] tileFromPlate(int top,int bottom){
        float[] hsl=new float[3];ColorUtils.colorToHSL(ColorUtils.blendARGB(top,bottom,.5f),hsl);
        float saturation=Math.max(.45f,Math.min(.85f,hsl[1])),lightness=Math.max(.4f,Math.min(.56f,hsl[2]));
        return new int[]{ColorUtils.HSLToColor(new float[]{hsl[0],saturation,lightness+.08f}),
            ColorUtils.HSLToColor(new float[]{hsl[0],saturation,lightness-.08f})};
    }

    private static int[] tileFromTint(int tint){
        float[] hsl=new float[3];ColorUtils.colorToHSL(tint,hsl);
        if(hsl[1]<.18f)return new int[]{0xff6e6e74,0xff3a3a3c};
        float saturation=Math.max(.5f,Math.min(.85f,hsl[1]));
        return new int[]{ColorUtils.HSLToColor(new float[]{hsl[0],saturation,.56f}),
            ColorUtils.HSLToColor(new float[]{hsl[0],saturation,.4f})};
    }

    private static boolean isFlat(int[] px){
        int first=px[px.length/2],different=0;
        for(int color:px)if(distance(color,first)>24||Math.abs(Color.alpha(color)-Color.alpha(first))>24)different++;
        return different<px.length/20;
    }

    private static boolean solid(int color){return (color>>>24)>200;}

    private static RectF visible(int[] px,int n){
        int left=n,top=n,right=-1,bottom=-1;
        for(int y=0;y<n;y++)for(int x=0;x<n;x++)if((px[y*n+x]>>>24)>24){
            left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
        }
        return right<0?null:new RectF(left/(float)n,top/(float)n,(right+1)/(float)n,(bottom+1)/(float)n);
    }

    private static SampleAnalysis analyze(int[] px){
        int solidLeft=ICON_SAMPLE,solidTop=ICON_SAMPLE,solidRight=-1,solidBottom=-1;
        for(int y=0;y<ICON_SAMPLE;y++)for(int x=0;x<ICON_SAMPLE;x++){
            int alpha=px[y*ICON_SAMPLE+x]>>>24;
            if(alpha>200){
                solidLeft=Math.min(solidLeft,x);solidRight=Math.max(solidRight,x);
                solidTop=Math.min(solidTop,y);solidBottom=Math.max(solidBottom,y);
            }
        }
        Rect solid=solidRight<0?null:new Rect(solidLeft,solidTop,solidRight+1,solidBottom+1);
        int filled=0;
        if(solid!=null)for(int y=solid.top;y<solid.bottom;y++)for(int x=solid.left;x<solid.right;x++)if(solid(px[y*ICON_SAMPLE+x]))filled++;
        return new SampleAnalysis(px,solid,filled);
    }

    private static Bitmap rasterBitmap(Drawable drawable,int size){
        Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Rect bounds=new Rect(drawable.getBounds());
        try{drawable.setBounds(0,0,size,size);drawable.draw(new Canvas(bitmap));}
        finally{drawable.setBounds(bounds);}
        return bitmap;
    }

    private static int[] raster(Drawable drawable,int size){
        Bitmap bitmap=rasterBitmap(drawable,size);
        int[] pixels=new int[size*size];bitmap.getPixels(pixels,0,size,0,0,size,size);bitmap.recycle();
        return pixels;
    }

    private static int distance(int a,int b){
        return Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))+Math.abs(Color.blue(a)-Color.blue(b));
    }

    private static final class Placed{
        final Bitmap fore;final RectF at,logoAt;
        Placed(Bitmap fore,RectF at,RectF logoAt){this.fore=fore;this.at=at;this.logoAt=logoAt;}
    }

    private static final class SampleAnalysis{
        final Rect solid;final int filled;private final int[] pixels;private RectF visible;private boolean visibleLoaded;
        SampleAnalysis(int[] pixels,Rect solid,int filled){this.pixels=pixels;this.solid=solid;this.filled=filled;}
        RectF visible(){if(!visibleLoaded){visible=AppArtwork.visible(pixels,ICON_SAMPLE);visibleLoaded=true;}return visible;}
    }

    @android.annotation.TargetApi(26)
    private static final class AdaptiveIconArt{
        static Bitmap render(Drawable art,int outputWidth,int outputHeight){
            if(!(art instanceof AdaptiveIconDrawable))return null;
            AdaptiveIconDrawable icon=(AdaptiveIconDrawable)art;
            Drawable foreground=icon.getForeground();if(foreground==null)return null;
            int[] sample=raster(foreground,ICON_SAMPLE);RectF logo=visible(sample,ICON_SAMPLE);
            if(logo==null||Math.max(logo.width(),logo.height())>.7f)return null;
            Drawable background=icon.getBackground();if(background==null)return null;
            Bitmap sampled=rasterBitmap(background,32);
            int[] pixels=new int[32*32];sampled.getPixels(pixels,0,32,0,0,32,32);sampled.recycle();
            if(!isFlat(pixels))return null;
            int color=pixels[pixels.length/2];if(Color.alpha(color)<=200)color=0xff242426;
            return iconTile(foreground,logo,color,color,outputWidth,outputHeight);
        }
    }

    static int[] gradientColors(int baseColor){
        float[] top=new float[3],bottom=new float[3];
        Color.colorToHSV(baseColor,top);
        System.arraycopy(top,0,bottom,0,3);
        top[1]=Math.max(0f,top[1]-.06f);
        top[2]=Math.min(.76f,top[2]+.10f);
        bottom[1]=Math.min(.75f,bottom[1]+.04f);
        bottom[2]=Math.max(.16f,bottom[2]-.13f);
        return new int[]{Color.HSVToColor(top),Color.HSVToColor(bottom)};
    }

    static int background(Bitmap source,boolean banner){
        // Alpha-weighted bins ignore transparent padding and isolated accent pixels.
        int sw=source.getWidth(),sh=source.getHeight();
        Bitmap sampled=source;
        if(sw>32||sh>32){
            float scale=Math.min(32f/sw,32f/sh);
            sampled=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(sw*scale)),Math.max(1,Math.round(sh*scale)),true);
        }
        int w=sampled.getWidth(),h=sampled.getHeight();
        int[] pixels=new int[w*h];
        sampled.getPixels(pixels,0,w,0,0,w,h);
        if(sampled!=source)sampled.recycle();
        return background(pixels,w,h,banner);
    }

    private static int background(int[] pixels,int width,int height,boolean banner){
        int[] weight=new int[4096];long[] red=new long[4096],green=new long[4096],blue=new long[4096];
        float[] hsv=new float[3];int total=0;
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            if(banner && x>1 && y>1 && x<width-2 && y<height-2)continue;
            int color=pixels[y*width+x],alpha=Color.alpha(color);if(alpha<128)continue;total+=alpha;
            if(!banner){Color.colorToHSV(color,hsv);if(hsv[1]<.16f || hsv[2]<.15f)continue;}
            int r=Color.red(color),g=Color.green(color),b=Color.blue(color),bin=(r>>4<<8)|(g>>4<<4)|(b>>4);
            weight[bin]+=alpha;red[bin]+=(long)r*alpha;green[bin]+=(long)g*alpha;blue[bin]+=(long)b*alpha;
        }
        int best=0;for(int i=1;i<weight.length;i++)if(weight[i]>weight[best])best=i;
        int count=weight[best];if(count==0 || !banner && count<total*.02f)return NEUTRAL;
        int color=Color.rgb((int)(red[best]/count),(int)(green[best]/count),(int)(blue[best]/count));
        if(banner)return color;
        Color.colorToHSV(color,hsv);hsv[1]=Math.min(hsv[1],.65f);hsv[2]=Math.max(.3f,Math.min(hsv[2],.6f));return Color.HSVToColor(hsv);
    }
}
