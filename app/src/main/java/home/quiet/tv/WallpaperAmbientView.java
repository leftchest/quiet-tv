package home.quiet.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Low-frequency colour bloom behind the wallpaper layers. */
final class WallpaperAmbientView extends View {
    private final float homeUnit;
    Runnable colorChanged;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private Shader bloom,spill;
    private int color=Color.TRANSPARENT,targetColor=Color.TRANSPARENT;
    private ValueAnimator animation;
    private final float[] stops={0,.12f,.26f,.42f,.58f,.74f,.88f,1};
    private final float[] falloff={1,.96f,.80f,.54f,.28f,.10f,.015f,0};

    WallpaperAmbientView(Context context,float homeUnit){super(context);this.homeUnit=homeUnit;}

    void setColor(int value){
        float[] hsv=new float[3];Color.colorToHSV(value,hsv);
        hsv[1]=Math.min(.88f,hsv[1]);hsv[2]=.95f;value=Color.HSVToColor(hsv);
        if(value==targetColor)return;targetColor=value;
        if(animation!=null)animation.cancel();
        if(color==Color.TRANSPARENT){color=value;updateGlow();return;}
        animation=ValueAnimator.ofObject(new android.animation.ArgbEvaluator(),color,value);animation.setDuration(650);
        animation.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        animation.addUpdateListener(a->{color=(int)a.getAnimatedValue();updateGlow();});animation.start();
    }

    private Shader glow(float x,float y,float radius,float flatten,int alpha){
        int[] colors=new int[stops.length];
        for(int n=0;n<colors.length;n++)colors[n]=(color&0xffffff)|(Math.round(alpha*falloff[n])<<24);
        RadialGradient gradient=new RadialGradient(x*homeUnit,y*homeUnit,radius*homeUnit,colors,stops,Shader.TileMode.CLAMP);
        Matrix ellipse=new Matrix();ellipse.setScale(1,flatten,x*homeUnit,y*homeUnit);gradient.setLocalMatrix(ellipse);
        return gradient;
    }

    private void updateGlow(){
        bloom=glow(310,158,620,.68f,172);
        spill=glow(100,310,480,.72f,48);
        invalidate();if(colorChanged!=null)colorChanged.run();
    }

    @Override protected void onDraw(Canvas c){
        if(bloom==null)return;
        paint.setShader(bloom);c.drawRect(0,0,getWidth(),getHeight(),paint);
        paint.setShader(spill);c.drawRect(0,0,getWidth(),getHeight(),paint);
    }

    @Override protected void onDetachedFromWindow(){if(animation!=null)animation.cancel();super.onDetachedFromWindow();}
}
