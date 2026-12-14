package home.quiet.tv;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.annotation.RequiresApi;
import java.io.*;
import java.util.*;

/** System document picker when available; otherwise a direct download or USB save. */
final class DesktopBackupFileExport {
    private static final String FOLDER="QuietTV";

    static Intent createDocument(Context context,String mime,String name){
        if(Build.VERSION.SDK_INT<19)return null;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mime).putExtra(Intent.EXTRA_TITLE,name).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        PackageManager manager=context.getPackageManager();
        for(ResolveInfo candidate:manager.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY))
            if(handler(candidate))return intent.setClassName(candidate.activityInfo.packageName,candidate.activityInfo.name);
        return null;
    }
    static boolean hasSystemSaver(Context context,String mime){
        return createDocument(context,mime,"backup.json")!=null;
    }
    private static boolean handler(ResolveInfo candidate){
        return candidate!=null&&candidate.activityInfo!=null&&candidate.activityInfo.exported
            &&!"com.android.tv.frameworkpackagestubs".equals(candidate.activityInfo.packageName)
            &&!"android".equals(candidate.activityInfo.packageName);
    }
    static boolean hasUsb(Context context){
        return !FileTransferSource.volumes(context,true).isEmpty();
    }

    static String saveDownload(Context context,File source,String displayName,String mime)throws IOException{
        requireSource(source);
        try{
            if(Build.VERSION.SDK_INT>=29)saveMediaStore(context,source,displayName,mime,MediaStore.VOLUME_EXTERNAL_PRIMARY);
            else saveDirect(context,source,displayName,mime,new File(downloadFolder(),FOLDER));
        }catch(IOException unavailable){throw new IOException("无法保存到下载目录",unavailable);}
        return "下载/"+FOLDER;
    }

    static String saveUsb(Context context,File source,String displayName,String mime)throws IOException{
        requireSource(source);
        List<FileTransferSource.Item> roots=FileTransferSource.volumes(context,true);
        ArrayList<String> volumes=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=29){
            try{for(String volume:MediaStore.getExternalVolumeNames(context))if(!MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(volume))volumes.add(volume);}
            catch(RuntimeException unavailable){/* Try mounted paths below. */}
        }
        IOException failure=null;
        for(FileTransferSource.Item item:roots){
            String matched=null;
            for(String volume:volumes)if(item.file.getName().equalsIgnoreCase(volume)){matched=volume;break;}
            if(matched!=null&&Build.VERSION.SDK_INT>=29){
                volumes.remove(matched);
                try{saveMediaStore(context,source,displayName,mime,matched);return "U 盘/Download/"+FOLDER;}
                catch(IOException unavailable){failure=unavailable;}
            }
            try{saveDirect(context,source,displayName,mime,new File(item.file,FOLDER));return "U 盘/"+FOLDER;}
            catch(IOException unavailable){failure=unavailable;}
        }
        if(Build.VERSION.SDK_INT>=29)for(String volume:volumes){
            try{saveMediaStore(context,source,displayName,mime,volume);return "U 盘/Download/"+FOLDER;}
            catch(IOException unavailable){failure=unavailable;}
        }
        if(failure!=null)throw new IOException("U 盘不可写，请检查连接后重试",failure);
        throw new IOException("未检测到可写入的 U 盘");
    }

    @RequiresApi(29)
    private static void saveMediaStore(Context context,File source,String displayName,String mime,String volume)throws IOException{
        ContentResolver resolver=context.getContentResolver();
        ContentValues values=new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME,displayName);
        values.put(MediaStore.MediaColumns.MIME_TYPE,mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/"+FOLDER);
        values.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri collection=MediaStore.Downloads.getContentUri(volume);
        Uri uri;
        try{uri=resolver.insert(collection,values);}
        catch(RuntimeException unavailable){throw new IOException("当前保存位置不可写",unavailable);}
        if(uri==null)throw new IOException("无法创建备份文件");
        try{
            try(InputStream input=new FileInputStream(source);OutputStream output=resolver.openOutputStream(uri,"w")){
                if(output==null)throw new IOException("当前保存位置不可写");
                copy(input,output);
                output.flush();
            }
            ContentValues ready=new ContentValues();
            ready.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(uri,ready,null,null)<=0)throw new IOException("备份文件未完整保存");
        }catch(IOException|RuntimeException unavailable){
            try{resolver.delete(uri,null,null);}catch(RuntimeException ignored){}
            if(unavailable instanceof IOException)throw (IOException)unavailable;
            throw new IOException("备份文件未完整保存",unavailable);
        }
    }

    @SuppressWarnings("deprecation")
    private static void saveDirect(Context context,File source,String displayName,String mime,File folder)throws IOException{
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("无法创建备份目录");
        File destination=unique(folder,displayName),temporary=null;
        try{
            temporary=File.createTempFile("quiet-backup-",".tmp",folder);
            try(InputStream input=new FileInputStream(source);FileOutputStream output=new FileOutputStream(temporary)){
                copy(input,output);
                output.getFD().sync();
            }
            if(!temporary.renameTo(destination))throw new IOException("无法保存备份文件");
            temporary=null;
        }catch(IOException|RuntimeException unavailable){
            if(unavailable instanceof IOException)throw (IOException)unavailable;
            throw new IOException("无法保存备份文件",unavailable);
        }finally{
            if(temporary!=null&&temporary.isFile())temporary.delete();
        }
        MediaScannerConnection.scanFile(context,new String[]{destination.getAbsolutePath()},new String[]{mime},null);
    }

    private static void requireSource(File source)throws IOException{
        if(source==null||!source.isFile()||source.length()==0)throw new IOException("导出文件已不可用，请重新导出");
    }
    private static File downloadFolder(){
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
    }
    private static File unique(File folder,String name){
        File target=new File(folder,name);if(!target.exists())return target;
        int dot=name.lastIndexOf('.');String stem=dot>0?name.substring(0,dot):name,extension=dot>0?name.substring(dot):"";
        for(int index=1;index<1000;index++){target=new File(folder,stem+"_"+index+extension);if(!target.exists())return target;}
        return new File(folder,stem+"_"+System.nanoTime()+extension);
    }
    private static void copy(InputStream input,OutputStream output)throws IOException{
        byte[] buffer=new byte[64*1024];int count;
        while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
    }
    private DesktopBackupFileExport(){}
}
