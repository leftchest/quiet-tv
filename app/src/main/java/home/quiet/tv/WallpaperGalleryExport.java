package home.quiet.tv;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.annotation.RequiresApi;
import java.io.*;

final class WallpaperGalleryExport {
    private WallpaperGalleryExport(){}
    static String save(Context context,File source,String displayName)throws IOException{
        if(source==null||!source.isFile()||source.length()==0)throw new IOException("壁纸文件不可用 / Wallpaper file unavailable");
        return Build.VERSION.SDK_INT>=29?saveModern(context,source,displayName):saveLegacy(context,source,displayName);
    }
    static boolean exists(Context context,String locator){
        if(locator==null||locator.isEmpty())return false;
        try{
            if(locator.startsWith("content://")){
                try(Cursor cursor=context.getContentResolver().query(Uri.parse(locator),new String[]{MediaStore.MediaColumns._ID},null,null,null)){
                    return cursor!=null&&cursor.moveToFirst();
                }
            }
            File file=new File(locator);
            return file.isFile()&&file.length()>0;
        }catch(RuntimeException ignored){return false;}
    }
    static String findExisting(Context context,String source,String day){
        String prefix="QuietTV_"+source+(day==null||day.isEmpty()?"":"_"+day)+"_";
        if(Build.VERSION.SDK_INT>=29)return findModern(context,prefix);
        File folder=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),"QuietTV");
        File[] files=folder.listFiles();
        if(files!=null)for(File file:files)if(file.isFile()&&file.getName().startsWith(prefix))return file.getAbsolutePath();
        return "";
    }
    @RequiresApi(29)
    private static String findModern(Context context,String prefix){
        String folder=Environment.DIRECTORY_PICTURES+"/QuietTV/";
        try(Cursor cursor=context.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ? AND "+MediaStore.MediaColumns.DISPLAY_NAME+" LIKE ?",
                new String[]{folder+"%",prefix+"%"},MediaStore.MediaColumns.DATE_ADDED+" DESC")){
            if(cursor!=null&&cursor.moveToFirst())return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,cursor.getLong(0)).toString();
        }catch(RuntimeException ignored){}
        return "";
    }
    @RequiresApi(29)
    private static String saveModern(Context context,File source,String displayName)throws IOException{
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
            return uri.toString();
        }catch(IOException|RuntimeException failure){
            try{resolver.delete(uri,null,null);}catch(RuntimeException ignored){}
            if(failure instanceof IOException)throw (IOException)failure;
            throw new IOException("保存到相册失败 / Unable to save to gallery",failure);
        }
    }
    @SuppressWarnings("deprecation")
    private static String saveLegacy(Context context,File source,String displayName)throws IOException{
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
        return destination.getAbsolutePath();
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
