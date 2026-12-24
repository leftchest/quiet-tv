package home.quiet.tv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** First settings group heading with the selected-page tab underline. */
final class SettingsPageHeader extends TextView {
    private final float unit;
    private final Paint underlinePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF underlineBounds=new RectF();

    SettingsPageHeader(ManagementUi ui,String name){
        super(ui);
        unit=ui.unit;
        setText(name);
        setTextSize(TypedValue.COMPLEX_UNIT_PX,12*unit);
        setTextColor(UiPalette.TEXT);
        setTypeface(ui.navigationTypeface(true));
        setGravity(Gravity.CENTER_VERTICAL);
        setIncludeFontPadding(false);
        setSingleLine(true);
        underlinePaint.setColor(UiPalette.TEXT);
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        Layout layout=getLayout();
        if(layout==null||layout.getLineCount()==0)return;
        float center=getCompoundPaddingLeft()+layout.getLineLeft(0)+layout.getLineWidth(0)/2f;
        float height=3*unit,halfWidth=9*unit;
        underlineBounds.set(center-halfWidth,getHeight()-height,center+halfWidth,getHeight());
        canvas.drawRoundRect(underlineBounds,height/2,height/2,underlinePaint);
    }
}
