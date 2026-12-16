package home.quiet.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class DailyQuoteView extends LinearLayout {
    private final TextView text;
    private final TextView credit;
    private final float sourceLineWidth, sourceLineGap, sourceLineThickness;
    private boolean creditOnFirstLine;
    private DailyQuote.Entry shown;

    DailyQuoteView(Context context, float unit, boolean centered) {
        super(context);
        setOrientation(VERTICAL);
        setFocusable(false);
        setVisibility(GONE);
        text = label(16, 2, unit, UiPalette.TEXT);
        credit = label(11, 1, unit, 0xffe0e0e0);
        sourceLineWidth = 20 * unit;
        sourceLineGap = 8 * unit;
        sourceLineThickness = Math.max(1f, unit);
        addView(text, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LayoutParams source = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        source.topMargin = Math.round(4 * unit);
        addView(credit, source);
        centered(centered);
    }

    private TextView label(int size, int lines, float unit, int color) {
        TextView label = new TextView(getContext());
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        label.setMaxLines(lines);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setShadowLayer(2.25f * unit, 0, unit, UiPalette.INK);
        return label;
    }

    void centered(boolean centered) {
        int gravity = centered ? Gravity.CENTER_HORIZONTAL : Gravity.LEFT;
        text.setGravity(gravity);
        credit.setGravity(gravity);
    }

    void alignCreditToFirstLine() {
        creditOnFirstLine = true;
        text.setGravity(Gravity.CENTER_HORIZONTAL);
        credit.setGravity(Gravity.LEFT);
        LayoutParams source = (LayoutParams)credit.getLayoutParams();
        source.width = LayoutParams.WRAP_CONTENT;
        source.gravity = Gravity.LEFT;
        source.leftMargin = 0;
        credit.setLayoutParams(source);
        requestLayout();
    }

    void show(DailyQuote.Entry quote) {
        if (quote == shown) return;
        shown = quote;
        text.setText(quote == null ? "" : quote.text);
        String source = quote == null ? "" : quote.credit;
        if (creditOnFirstLine && !source.isEmpty()) {
            SpannableString value = new SpannableString(" " + source);
            value.setSpan(new SourceLineSpan(sourceLineWidth, sourceLineGap, sourceLineThickness, credit.getCurrentTextColor()), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            credit.setText(value);
        } else {
            credit.setText(source);
        }
        setVisibility(quote == null ? GONE : VISIBLE);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        if (!creditOnFirstLine) return;
        android.text.Layout layout = text.getLayout();
        if (layout == null || layout.getLineCount() == 0) return;
        int firstLineRight = Math.round(layout.getLineRight(0));
        LayoutParams source = (LayoutParams)credit.getLayoutParams();
        int leftMargin = Math.max(0, firstLineRight - credit.getMeasuredWidth());
        if (source.leftMargin != leftMargin) {
            source.leftMargin = leftMargin;
            credit.setLayoutParams(source);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private static final class SourceLineSpan extends ReplacementSpan {
        private final float width, gap, thickness;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SourceLineSpan(float width, float gap, float thickness, int color) {
            this.width = width;
            this.gap = gap;
            this.thickness = thickness;
            paint.setColor(color);
            paint.setStrokeWidth(thickness);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt metrics) {
            if (metrics != null) paint.getFontMetricsInt(metrics);
            return Math.round(width + gap);
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int baseline, int bottom, Paint textPaint) {
            Paint.FontMetrics metrics = textPaint.getFontMetrics();
            float centerY = baseline + (metrics.ascent + metrics.descent) / 2f;
            canvas.drawLine(x, centerY, x + width, centerY, paint);
        }
    }
}
