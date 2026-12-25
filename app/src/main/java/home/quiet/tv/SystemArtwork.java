package home.quiet.tv;

import android.graphics.*;
import androidx.core.graphics.PathParser;
import java.util.HashMap;

/** Firmware apps drawn as one glyph over a color, as Aerial does for its own system tiles. */
final class SystemArtwork {
    private static final int VIEWPORT=960;
    private static final HashMap<String,Style> STYLES=new HashMap<>();

    private static final String FOLDER="M140-160q-24 0-42-18.5T80-220v-520q0-23 18-41.5t42-18.5h247q12 0 23.5 5t19.5 13l50 51h340q23 0 41.5 18.5T880-650v430q0 23-18.5 41.5T820-160H140Z";
    private static final String SETTINGS="M421-80q-14 0-25-9t-13-23l-15-94q-19-7-40-19t-37-25l-86 40q-14 6-28 1.5T155-226L97-330q-8-13-4.5-27t15.5-23l80-59q-2-9-2.5-20.5T185-480q0-9 .5-20.5T188-521l-80-59q-12-9-15.5-23t4.5-27l58-104q8-13 22-17.5t28 1.5l86 40q16-13 37-25t40-18l15-95q2-14 13-23t25-9h118q14 0 25 9t13 23l15 94q19 7 40.5 18.5T669-710l86-40q14-6 27.5-1.5T804-734l59 104q8 13 4.5 27.5T852-580l-80 57q2 10 2.5 21.5t.5 21.5q0 10-.5 21t-2.5 21l80 58q12 8 15.5 22.5T863-330l-58 104q-8 13-22 17.5t-28-1.5l-86-40q-16 13-36.5 25.5T592-206l-15 94q-2 14-13 23t-25 9H421Zm59-270q54 0 92-38t38-92q0-54-38-92t-92-38q-54 0-92 38t-38 92q0 54 38 92t92 38Z";
    private static final String IMAGE="M180-120q-24 0-42-18t-18-42v-600q0-24 18-42t42-18h600q24 0 42 18t18 42v600q0 24-18 42t-42 18H180Zm86-157h429q9 0 13-8t-1-16L590-457q-5-6-12-6t-12 6L446-302l-81-111q-5-6-12-6t-12 6l-86 112q-6 8-2 16t13 8Z";
    private static final String PLAY="m418-332 202-129q11-7 11-19t-11-19L418-628q-11-8-23-1.5T383-609v258q0 14 12 20.5t23-1.5Zm62 252q-82 0-155-31.5t-127.5-86Q143-252 111.5-325T80-480q0-83 31.5-156t86-127Q252-817 325-848.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 82-31.5 155T763-197.5q-54 54.5-127 86T480-80Z";
    private static final String BAG="M220-80q-24 0-42-18t-18-42v-520q0-24 18-42t42-18h110v-10q0-63 43.5-106.5T480-880q63 0 106.5 43.5T630-730v10h110q24 0 42 18t18 42v520q0 24-18 42t-42 18H220Zm170-640h180v-10q0-38-26-64t-64-26q-38 0-64 26t-26 64v10Zm210 180q13 0 21.5-8.5T630-570v-90h-60v90q0 13 8.5 21.5T600-540Zm-240 0q13 0 21.5-8.5T390-570v-90h-60v90q0 13 8.5 21.5T360-540Z";
    private static final String CALENDAR="M180-80q-24 0-42-18t-18-42v-620q0-24 18-42t42-18h65v-28q0-13.6 9.2-22.8 9.2-9.2 22.8-9.2 14.02 0 23.51 9.2Q310-861.6 310-848v28h340v-28q0-13.6 9.2-22.8 9.2-9.2 22.8-9.2 14.03 0 23.51 9.2Q715-861.6 715-848v28h65q24 0 42 18t18 42v620q0 24-18 42t-42 18H180Zm0-60h600v-430H180v430Zm300-260q-17 0-28.5-11.5T440-440q0-17 11.5-28.5T480-480q17 0 28.5 11.5T520-440q0 17-11.5 28.5T480-400Zm-160 0q-17 0-28.5-11.5T280-440q0-17 11.5-28.5T320-480q17 0 28.5 11.5T360-440q0 17-11.5 28.5T320-400Zm320 0q-17 0-28.5-11.5T600-440q0-17 11.5-28.5T640-480q17 0 28.5 11.5T680-440q0 17-11.5 28.5T640-400ZM480-240q-17 0-28.5-11.5T440-280q0-17 11.5-28.5T480-320q17 0 28.5 11.5T520-280q0 17-11.5 28.5T480-240Zm-160 0q-17 0-28.5-11.5T280-280q0-17 11.5-28.5T320-320q17 0 28.5 11.5T360-280q0 17-11.5 28.5T320-240Zm320 0q-17 0-28.5-11.5T600-280q0-17 11.5-28.5T640-320q17 0 28.5 11.5T680-280q0 17-11.5 28.5T640-240Z";
    private static final String CAST="M881-220q0 24.75-17.62 42.37Q845.75-160 821-160H626q-10.71 0-17.97-8.1-7.27-8.1-8.03-18.9-4-96-41-181t-98.57-151.13q-61.58-66.14-143.5-108.5Q235-670 140-680q-25-3-42-19.9-17-16.89-17-42 0-25.1 17.62-41.6T141-800h680q24.75 0 42.38 17.62Q881-764.75 881-740v520Zm-570.47 60q-11.73 0-20.53-7.33T279-187q-9-69-56.5-117.5T107-362q-11-2-18.5-11.05T81-393.69Q81-406 88.5-415q7.5-9 18.5-8 93 9 158 75.5T340-188q2 11.79-7.5 19.89Q323-160 310.53-160ZM471-160q-12 0-21-8t-10-20q-11-134-103.5-229T111-523q-13-1-21.5-10.05-8.5-9.06-8.5-21.13Q81-567 91.5-575.5T116-583q154.76 12.84 263.38 123.42T500-193q1 14-7.62 23.5-8.63 9.5-21.38 9.5Zm-352.14 0Q102-160 90.5-171.64T79-200.14Q79-217 90.64-228.5t28.5-11.5q16.86 0 28.36 11.64t11.5 28.5q0 16.86-11.64 28.36t-28.5 11.5Z";
    private static final String SHIELD="m439-442-79-79q-9-9-22-9t-22 9q-9 9-9 22t9 22l99 100q9 9 21 9t21-9l186-186q9-9 9-21.5t-9-20.5q-8-8-21-7.5t-21 8.5L439-442Zm41 358q-5 0-9.5-1t-9.5-3q-139-47-220-168.5T160-523v-196q0-19 11-34.5t28-22.5l260-97q11-4 21-4t21 4l260 97q17 7 28 22.5t11 34.5v196q0 145-81 266.5T499-88q-5 2-9.5 3t-9.5 1Z";
    private static final String GLOBE="M480-80q-84 0-157-31.5T196-197q-54-54-85-127.5T80-482q0-84 31-156.5T196-765q54-54 127-84.5T480-880q84 0 157 30.5T764-765q54 54 85 126.5T880-482q0 84-31 157.5T764-197q-54 54-127 85.5T480-80Zm0-58q35-36 58.5-82.5T577-331H384q14 60 37.5 108t58.5 85Zm-85-12q-25-38-43-82t-30-99H172q38 71 88 111.5T395-150Zm171-1q72-23 129.5-69T788-331H639q-13 54-30.5 98T566-151ZM152-391h159q-3-27-3.5-48.5T307-482q0-25 1-44.5t4-43.5H152q-7 24-9.5 43t-2.5 45q0 26 2.5 46.5T152-391Zm221 0h215q4-31 5-50.5t1-40.5q0-20-1-38.5t-5-49.5H373q-4 31-5 49.5t-1 38.5q0 21 1 40.5t5 50.5Zm275 0h160q7-24 9.5-44.5T820-482q0-26-2.5-45t-9.5-43H649q3 35 4 53.5t1 34.5q0 22-1.5 41.5T648-391Zm-10-239h150q-33-69-90.5-115T565-810q25 37 42.5 80T638-630Zm-254 0h194q-11-53-37-102.5T480-820q-32 27-54 71t-42 119Zm-212 0h151q11-54 28-96.5t43-82.5q-75 19-131 64t-91 115Z";
    private static final String SUN="M480-280q-83 0-141.5-58.5T280-480q0-83 58.5-141.5T480-680q83 0 141.5 58.5T680-480q0 83-58.5 141.5T480-280ZM70-450q-12.75 0-21.37-8.68-8.63-8.67-8.63-21.5 0-12.82 8.63-21.32Q57.25-510 70-510h100q12.75 0 21.38 8.68 8.62 8.67 8.62 21.5 0 12.82-8.62 21.32-8.63 8.5-21.38 8.5H70Zm720 0q-12.75 0-21.37-8.68-8.63-8.67-8.63-21.5 0-12.82 8.63-21.32 8.62-8.5 21.37-8.5h100q12.75 0 21.38 8.68 8.62 8.67 8.62 21.5 0 12.82-8.62 21.32-8.63 8.5-21.38 8.5H790ZM479.82-760q-12.82 0-21.32-8.63-8.5-8.62-8.5-21.37v-100q0-12.75 8.68-21.38 8.67-8.62 21.5-8.62 12.82 0 21.32 8.62 8.5 8.63 8.5 21.38v100q0 12.75-8.68 21.37-8.67 8.63-21.5 8.63Zm0 720Q467-40 458.5-48.63 450-57.25 450-70v-100q0-12.75 8.68-21.38 8.67-8.62 21.5-8.62 12.82 0 21.32 8.62 8.5 8.63 8.5 21.38v100q0 12.75-8.68 21.37-8.67 8.63-21.5 8.63ZM240-678l-57-56q-9-9-8.63-21.6.37-12.61 8.53-21.5 8.89-8.9 21.5-8.9 12.6 0 21.6 9l56 57q8 9 8 21t-8 20.5q-8 8.5-20.5 8.5t-21.5-8Zm494 495-56-57q-8-9-8-21.38 0-12.37 8.5-20.62 8.5-9 20.5-9t21 9l57 56q9 9 8.63 21.6-.37 12.61-8.53 21.5-8.89 8.9-21.5 8.9-12.6 0-21.6-9Zm-56-495q-9-9-9-21t9-21l56-57q9-9 21.6-8.63 12.61.37 21.5 8.53 8.9 8.89 8.9 21.5 0 12.6-9 21.6l-57 56q-8 8-20.36 8-12.37 0-21.64-8ZM182.9-182.9q-8.9-8.89-8.9-21.5 0-12.6 9-21.6l57-56q8.8-9 20.9-9 12.1 0 20.71 9 9.39 9 9.39 21t-9 21l-56 57q-9 9-21.6 8.63-12.61-.37-21.5-8.53Z";
    private static final String CLOUD="M251-160q-88 0-149.5-61.5T40-371q0-78 50-137t127-71q20-97 94-158.5T482-799q112 0 189 81.5T748-522v24q72-2 122 46.5T920-329q0 69-50 119t-119 50H251Z";

    private static final Style SETTINGS_STYLE=style(0xFF8E8E93,0xFF48484A,SETTINGS,null);
    private static final Style PHOTOS_STYLE=style(0xFFFFB340,0xFFFF5E3A,IMAGE,null);
    private static final Style MEDIA_STYLE=style(0xFF3A3A3C,0xFF111113,PLAY,null);
    private static final Style STORE_STYLE=style(0xFF40B0FF,0xFF0A5FD8,BAG,null);
    private static final Style WEATHER_STYLE=style(0xFF5AC8FA,0xFF1C6FD6,SUN,CLOUD);
    private static final Style CALENDAR_STYLE=style(0xFFFF6B5E,0xFFD02A1E,CALENDAR,null);
    private static final Style CAST_STYLE=style(0xFF8E8CFF,0xFF4744D0,CAST,null);
    private static final Style SECURITY_STYLE=style(0xFF3ED97A,0xFF138A47,SHIELD,null);
    private static final Style BROWSER_STYLE=style(0xFF64D2FF,0xFF0A7BEA,GLOBE,null);
    private static final Style FILES_STYLE=style(0xFFE8B24A,0xFFB56A25,FOLDER,null);

    static {
        style("com.xiaomi.mitv.settings",SETTINGS_STYLE);
        style("com.mitv.gallery",PHOTOS_STYLE);
        style("com.xiaomi.mitv.calendar",CALENDAR_STYLE);
        style("com.xiaomi.tweather",WEATHER_STYLE);
        style("com.xiaomi.mitv.smartshare",CAST_STYLE);
        style("com.xiaomi.mitv.tvmanager",SECURITY_STYLE);
        style("com.xiaomi.mitv.appstore",STORE_STYLE);
        style("com.xiaomi.mitv.shop",STORE_STYLE);
        style("com.xiaomi.mitv.mediaexplorer",MEDIA_STYLE);
        style("com.mitv.toolhouse",FILES_STYLE);
        style("com.chaozhuo.filemanager",FILES_STYLE);
        style("com.tcl.settings",SETTINGS_STYLE);
        style("com.tcl.tvsmartalbum",PHOTOS_STYLE);
        style("com.tcl.common.weather",WEATHER_STYLE);
        style("com.tcl.MultiScreenInteraction_TV",CAST_STYLE);
        style("com.tcl.guard",SECURITY_STYLE);
        style("com.tcl.appmarket2",STORE_STYLE);
        style("com.tcl.ui_mediaCenter",MEDIA_STYLE);
        style("com.tcl.browser",BROWSER_STYLE);
    }

    private SystemArtwork(){}

    static Bitmap render(String pkg,int outputWidth){
        return render(pkg,outputWidth,Math.round(AppArtwork.HEIGHT*outputWidth/(float)AppArtwork.WIDTH));
    }
    static Bitmap render(String pkg,int outputWidth,int outputHeight){
        Style style=STYLES.get(pkg);if(style==null)return null;
        Bitmap result=AppArtwork.colorTile(style.top,style.bottom,outputWidth,outputHeight);
        Canvas canvas=new Canvas(result);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        float size=outputHeight*.58f,left=(outputWidth-size)/2f,top=(outputHeight-size)/2f;
        paint.setShadowLayer(size*.03f,0,size*.025f,0x33000000);
        if(style.overlay==null){
            paint.setColor(Color.WHITE);
            drawGlyph(canvas,style.glyph,left,top,size,paint);
        }else{
            paint.setColor(0xFFFFD60A);
            canvas.save();
            canvas.translate(left-size*.14f,top-size*.15f);
            scaleAround(canvas,size/2f,size/2f,.78f);
            drawGlyph(canvas,style.glyph,0,0,size,paint);
            canvas.restore();
            paint.setColor(Color.WHITE);
            canvas.save();
            canvas.translate(left+size*.10f,top+size*.12f);
            scaleAround(canvas,size/2f,size/2f,.86f);
            drawGlyph(canvas,style.overlay,0,0,size,paint);
            canvas.restore();
        }
        return result;
    }

    private static void drawGlyph(Canvas canvas,Path path,float left,float top,float size,Paint paint){
        if(path==null)return;
        canvas.save();
        canvas.translate(left,top);
        canvas.scale(size/VIEWPORT,size/VIEWPORT);
        canvas.translate(0,VIEWPORT);
        canvas.drawPath(path,paint);
        canvas.restore();
    }

    private static void scaleAround(Canvas canvas,float x,float y,float scale){
        canvas.translate(x,y);canvas.scale(scale,scale);canvas.translate(-x,-y);
    }

    private static Style style(int top,int bottom,String glyph,String overlay){
        return new Style(top,bottom,path(glyph),path(overlay));
    }

    private static Path path(String data){
        if(data==null)return null;
        try{return PathParser.createPathFromPathData(data);}
        catch(RuntimeException invalid){return null;}
    }

    private static void style(String pkg,Style style){
        if(style.glyph!=null)STYLES.put(pkg,style);
    }

    private static final class Style{
        final int top,bottom;final Path glyph,overlay;
        Style(int top,int bottom,Path glyph,Path overlay){this.top=top;this.bottom=bottom;this.glyph=glyph;this.overlay=overlay;}
    }
}
