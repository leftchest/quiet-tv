package home.quiet.tv;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.annotation.RequiresApi;
import java.io.*;

final class WallpaperGalleryExport {
    private WallpaperGalleryExport(){}
    static void save(Context context,File source,String displayName)throws IOException{
        if(source==null||!source.isFile()||source.length()==0)throw new IOException("壁纸文件不可用 / Wallpaper file unavailable");
        if(Build.VERSION.SDK_INT>=29)saveModern(context,source,displayName);
        else saveLegacy(context,source,displayName);
    }
    @RequiresApi(29)
    private static void saveModern(Context context,File source,String displayName)throws IOException{
        ContentResolver resolver=context.getContentResolver();
        ContentValues values=new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME,displayName);
        values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/QuietTV");
        values.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
        if(uri==null)throw new IOException("无法创建相册文件 / Unable to create gallery file");
        try{
            try(InputStream input=new FileInputStream(source);OutputStream output=resolver.openOutputStream(uri,"w")){
                if(output==null)throw new IOException("无法写入相册 / Unable to write to gallery");
                copy(input,output);
            }
            ContentValues ready=new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING,0);
            if(resolver.update(uri,ready,null,null)<=0)throw new IOException("无法完成相册写入 / Unable to finish gallery file");
        }catch(IOException|RuntimeException failure){
            try{resolver.delete(uri,null,null);}catch(RuntimeException ignored){}
            if(failure instanceof IOException)throw (IOException)failure;
            throw new IOException("保存到相册失败 / Unable to save to gallery",failure);
        }
    }
    @SuppressWarnings("deprecation")
    private static void saveLegacy(Context context,File source,String displayName)throws IOException{
        File folder=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),"QuietTV");
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("无法创建相册目录 / Unable to create gallery folder");
        File destination=unique(folder,displayName);
        File temp=null;
        try{
            temp=File.createTempFile("quiet-gallery-",".tmp",folder);
            try(InputStream input=new FileInputStream(source);FileOutputStream output=new FileOutputStream(temp)){
                copy(input,output);
                output.getFD().sync();
            }
            if(!temp.renameTo(destination))throw new IOException("无法保存到相册 / Unable to save to gallery");
        }catch(IOException|RuntimeException failure){
            if(temp!=null&&temp.isFile())temp.delete();
            if(failure instanceof IOException)throw (IOException)failure;
            throw new IOException("保存到相册失败 / Unable to save to gallery",failure);
        }
        MediaScannerConnection.scanFile(context,new String[]{destination.getAbsolutePath()},new String[]{"image/jpeg"},null);
    }
    private static File unique(File folder,String name){
        File target=new File(folder,name);if(!target.exists())return target;
        int dot=name.lastIndexOf('.');String stem=dot>0?name.substring(0,dot):name,extension=dot>0?name.substring(dot):"";
        for(int index=1;index<1000;index++){target=new File(folder,stem+"_"+index+extension);if(!target.exists())return target;}
        return new File(folder,stem+"_"+System.nanoTime()+extension);
    }
    private static void copy(InputStream input,OutputStream output)throws IOException{
        byte[] buffer=new byte[8192];int count;
        while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
    }
}
