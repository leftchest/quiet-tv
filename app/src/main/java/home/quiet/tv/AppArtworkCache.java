package home.quiet.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Process-independent cache for generated app cards. Every read returns an owned bitmap. */
final class AppArtworkCache {
    private static final String DIRECTORY="app-artwork";
    private static final int POLICY_VERSION=4;
    private static final int MAX_FILES=192;
    private static final AtomicInteger WRITES=new AtomicInteger();
    private static final Comparator<File> OLDEST_FIRST=(left,right)->Long.compare(left.lastModified(),right.lastModified());
    private static final ThreadPoolExecutor WRITER=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(16),r->{
            Thread thread=new Thread(r,"quiet-artwork-cache");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });

    private AppArtworkCache(){}

    interface Renderer {
        Bitmap render();
    }

    static Bitmap load(Context context,String source,int width,int height,Renderer renderer){
        File file=source==null||source.isEmpty()?null:file(context,source,width,height);
        Bitmap cached=read(file,width,height);
        if(cached!=null)return cached;
        Bitmap created=renderer.render();
        write(file,created,width,height);
        return created;
    }

    static Bitmap loadAnySize(Context context,String source,Renderer renderer){
        File file=source==null||source.isEmpty()?null:file(context,source,0,0);
        Bitmap cached=read(file,0,0);
        if(cached!=null)return cached;
        Bitmap created=renderer.render();
        write(file,created,0,0);
        return created;
    }

    private static File file(Context context,String source,int width,int height){
        // App sources carry the package update time; bump POLICY_VERSION when rendering rules change.
        String identity="v"+POLICY_VERSION+"|"+source+"|"+(width>0&&height>0?width+"x"+height:"any");
        File directory=new File(context.getCacheDir(),DIRECTORY);
        return new File(directory,digest(identity)+".png");
    }

    private static Bitmap read(File file,int width,int height){
        if(file==null||!file.isFile()||file.length()==0||file.length()>AppCoverStore.MAX_UPLOAD)return null;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap bitmap=BitmapFactory.decodeFile(file.getPath(),options);
        boolean invalid=bitmap==null
            ||(width>0&&height>0?(bitmap.getWidth()!=width||bitmap.getHeight()!=height)
                :bitmap.getWidth()>1024||bitmap.getHeight()>1024);
        if(invalid){
            if(bitmap!=null)bitmap.recycle();
            file.delete();
            return null;
        }
        return bitmap;
    }

    private static void write(File file,Bitmap bitmap,int width,int height){
        if(file==null||bitmap==null||width>0&&height>0&&(bitmap.getWidth()!=width||bitmap.getHeight()!=height))return;
        Bitmap copy;
        try{copy=bitmap.copy(Bitmap.Config.ARGB_8888,false);}
        catch(RuntimeException|OutOfMemoryError failure){return;}
        if(copy==null)return;
        try{WRITER.execute(()->writeFile(file,copy,width,height));}
        catch(RejectedExecutionException busy){copy.recycle();}
    }

    private static void writeFile(File file,Bitmap bitmap,int width,int height){
        File directory=file.getParentFile();
        if(directory==null||!directory.isDirectory()&&!directory.mkdirs()){bitmap.recycle();return;}
        File temporary=null;
        try{
            temporary=File.createTempFile("card-",".tmp",directory);
            try(FileOutputStream output=new FileOutputStream(temporary)){
                if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,output))return;
            }
            if(!temporary.renameTo(file)){
                if(file.exists())file.delete();
                temporary.renameTo(file);
            }
        }catch(RuntimeException|java.io.IOException failure){
            Log.w("QuietTV","Artwork cache write deferred");
        }finally{
            bitmap.recycle();
            if(temporary!=null&&temporary.exists())temporary.delete();
        }
        if((WRITES.incrementAndGet()&63)==0)trim(directory);
    }

    private static void trim(File directory){
        File[] files=directory.listFiles((parent,name)->name.endsWith(".png"));
        if(files==null||files.length<=MAX_FILES)return;
        Arrays.sort(files,OLDEST_FIRST);
        for(int index=0;index<files.length-MAX_FILES+MAX_FILES/4;index++)files[index].delete();
    }

    private static String digest(String value){
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(Charsets.UTF_8));
            char[] result=new char[bytes.length*2],digits="0123456789abcdef".toCharArray();
            for(int i=0;i<bytes.length;i++){
                int item=bytes[i]&0xff;
                result[i*2]=digits[item>>>4];result[i*2+1]=digits[item&15];
            }
            return new String(result);
        }catch(Exception unavailable){
            return Integer.toHexString(value.hashCode());
        }
    }
}
