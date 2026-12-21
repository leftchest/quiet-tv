package home.quiet.tv;

import android.graphics.*;
import android.os.Bundle;

/** Hosts the shared weather settings sheet over the current desktop. */
public final class WeatherSettingsActivity extends ManagementUi {
    private WeatherSettingsSheet weather;
    @Override boolean managementChrome(){return false;}
    @Override boolean loadWallpaper(){return false;}
    @Override boolean unifiedSettings(){return true;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        stage.setBackgroundColor(Color.TRANSPARENT);
        overridePendingTransition(0,0);
        weather=new WeatherSettingsSheet(this,()->{},this::finish);
        if(state==null)stage.post(()->{if(!isFinishing())weather.showDetails();});
        else weather.restore(state);
    }
    @Override protected void onResume(){super.onResume();weather.resume();}
    @Override protected void onPause(){weather.pause();super.onPause();}
    @Override protected void onDestroy(){if(weather!=null)weather.destroy();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(weather!=null)weather.permissionResult(request);}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);if(weather!=null)weather.save(state);}
    @Override public void handleBack(){finish();}
    @Override public void finish(){super.finish();overridePendingTransition(0,0);}
    @Override void drawSheetBackdrop(Canvas canvas){
        Bitmap wallpaper=entryBackdrop();
        if(wallpaper==null)canvas.drawColor(SettingsSheetBackdrop.DARK_FLAT);
        else canvas.drawBitmap(wallpaper,null,new Rect(0,0,getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels),new Paint(Paint.FILTER_BITMAP_FLAG));
    }
}
