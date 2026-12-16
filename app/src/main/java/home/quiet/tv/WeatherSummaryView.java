package home.quiet.tv;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared single-line current and next-day weather view for Home and the screensaver. */
final class WeatherSummaryView extends LinearLayout {
    private final TextView current,tomorrowLabel,tomorrow;
    private final Typeface typeface;
    private final boolean chinese;
    private float unit,textUnits=14,shadowRadiusUnits=2.25f,shadowYUnits=1f;
    private int shadowColor=UiPalette.INK;
    private WeatherData weatherData;
    private WeatherForecast weatherForecast;
    WeatherSummaryView(Context context,float unit,boolean chinese,Typeface typeface){
        super(context);this.unit=unit;this.chinese=chinese;this.typeface=typeface;
        setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setFocusable(false);setVisibility(GONE);
        current=text("");current.setCompoundDrawablePadding(px(6));addView(current,new LayoutParams(-2,-2));
        tomorrowLabel=text(chinese?"明天":"Tomorrow");
        LayoutParams label=new LayoutParams(-2,-2);label.leftMargin=px(10);label.rightMargin=px(5);addView(tomorrowLabel,label);
        tomorrow=text("");tomorrow.setCompoundDrawablePadding(px(5));addView(tomorrow,new LayoutParams(-2,-2));
        applyTypography(false);
    }
    private TextView text(String value){
        TextView view=new TextView(getContext());view.setText(value);view.setTextColor(UiPalette.TEXT);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(textUnits));
        view.setTypeface(Build.VERSION.SDK_INT>=28?Typeface.create(typeface,400,false):Typeface.create(typeface,Typeface.NORMAL));
        view.setIncludeFontPadding(false);view.setSingleLine(true);view.setEllipsize(TextUtils.TruncateAt.END);view.setGravity(Gravity.CENTER_VERTICAL);return view;
    }
    private int px(float value){return Math.round(value*unit);}
    void unit(float value){if(unit==value)return;unit=value;applyTypography(true);}
    void textSize(float value){if(textUnits==value)return;textUnits=value;applyTypography(true);}
    void align(int gravity){current.setGravity(gravity);tomorrowLabel.setGravity(gravity);tomorrow.setGravity(gravity);}
    void shadow(float radiusUnits,float yUnits,int color){shadowRadiusUnits=radiusUnits;shadowYUnits=yUnits;shadowColor=color;applyShadow();}
    void show(WeatherData data,WeatherForecast forecast){
        if(data==weatherData&&forecast==weatherForecast)return;
        weatherData=data;weatherForecast=forecast;render();requestLayout();
    }
    private void applyTypography(boolean relayout){applyMetrics();if(relayout)requestLayout();}
    private void applyMetrics(){
        float textSize=px(textUnits);int icon=px(18);
        for(TextView view:new TextView[]{current,tomorrowLabel,tomorrow}){
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX,textSize);view.setMinHeight(icon);
        }
        current.setCompoundDrawablePadding(px(6));tomorrow.setCompoundDrawablePadding(px(5));
        LayoutParams label=(LayoutParams)tomorrowLabel.getLayoutParams();
        label.leftMargin=px(10);label.rightMargin=px(5);tomorrowLabel.setLayoutParams(label);
        applyShadow();render();
    }
    private void applyShadow(){
        for(TextView view:new TextView[]{current,tomorrowLabel,tomorrow})view.setShadowLayer(px(shadowRadiusUnits),0,px(shadowYUnits),shadowColor);
    }
    private void render(){
        int iconSize=px(18);
        if(weatherData==null){
            current.setText("");current.setCompoundDrawables(null,null,null,null);
        }else{
            WeatherIcon icon=new WeatherIcon(weatherData.icon);icon.setBounds(0,0,iconSize,iconSize);
            current.setCompoundDrawables(icon,null,null,null);current.setText(weatherData.description+"  "+weatherData.temperatureText());
        }
        WeatherForecast.Day next=weatherData==null||weatherForecast==null?null:weatherForecast.tomorrow;
        tomorrowLabel.setVisibility(next==null?GONE:VISIBLE);tomorrow.setVisibility(next==null?GONE:VISIBLE);
        if(next==null){
            tomorrow.setText("");tomorrow.setCompoundDrawables(null,null,null,null);
        }else{
            WeatherIcon icon=new WeatherIcon(next.icon);icon.setBounds(0,0,iconSize,iconSize);
            tomorrow.setCompoundDrawables(icon,null,null,null);tomorrow.setText(next.condition+"  "+next.range());
        }
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        boolean hasTomorrow=tomorrow.getVisibility()==VISIBLE;
        current.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        int currentWidth=current.getMeasuredWidth(),prefixWidth=0,tomorrowWidth=0;
        if(hasTomorrow){
            tomorrowLabel.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            tomorrow.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            LayoutParams label=(LayoutParams)tomorrowLabel.getLayoutParams();
            prefixWidth=label.leftMargin+label.rightMargin+tomorrowLabel.getMeasuredWidth();tomorrowWidth=tomorrow.getMeasuredWidth();
        }
        setChildWidth(current,currentWidth);
        if(hasTomorrow)setChildWidth(tomorrow,tomorrowWidth);
        int childHeight=MeasureSpec.getMode(heightSpec)==MeasureSpec.EXACTLY?MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightSpec),MeasureSpec.EXACTLY):MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
        current.measure(MeasureSpec.makeMeasureSpec(currentWidth,MeasureSpec.EXACTLY),childHeight);
        int height=current.getMeasuredHeight();
        if(hasTomorrow){
            int labelWidth=Math.max(0,prefixWidth-((LayoutParams)tomorrowLabel.getLayoutParams()).leftMargin-((LayoutParams)tomorrowLabel.getLayoutParams()).rightMargin);
            tomorrowLabel.measure(MeasureSpec.makeMeasureSpec(labelWidth,MeasureSpec.EXACTLY),childHeight);
            tomorrow.measure(MeasureSpec.makeMeasureSpec(tomorrowWidth,MeasureSpec.EXACTLY),childHeight);
            height=Math.max(height,tomorrow.getMeasuredHeight());
        }
        int totalWidth=currentWidth+(hasTomorrow?prefixWidth+tomorrowWidth:0);
        setMeasuredDimension(resolveSize(totalWidth,widthSpec),resolveSize(height,heightSpec));
    }
    private void setChildWidth(View view,int width){
        ViewGroup.LayoutParams params=view.getLayoutParams();if(params.width==width)return;params.width=width;view.setLayoutParams(params);
    }
}
