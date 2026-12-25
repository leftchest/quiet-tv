package home.quiet.tv;

/** Pure second-screen grid geometry shared by the home screen and settings preview. */
final class HomeGridMetrics {
    static final float CONTENT_MARGIN=48,APP_GAP=16,APP_LABEL_GAP=6,APP_LABEL_HEIGHT=20;
    final int columns;
    final float cellWidth,cardWidth,cardHeight,rowGap,labelSize,labelHeight;

    HomeGridMetrics(int columns,float cellWidth,float cardWidth,float cardHeight,float rowGap,float labelSize,float labelHeight){
        this.columns=columns;this.cellWidth=cellWidth;this.cardWidth=cardWidth;this.cardHeight=cardHeight;
        this.rowGap=rowGap;this.labelSize=labelSize;this.labelHeight=labelHeight;
    }

    float horizontalInset(){return Math.max(0,(cellWidth-cardWidth)/2);}
    float horizontalPadding(){return Math.max(0,(960-columns*cellWidth)/2);}
    float rowStride(){return cardHeight+rowGap+APP_LABEL_GAP+labelHeight;}

    static float gridCellWidth(int columns){return (960-2*CONTENT_MARGIN)/columns;}
    static float gridGap(int columns){return columns>=12?10:columns>=10?12:APP_GAP;}
    static float gridLabelSize(int columns){return columns>=12?12:columns>=10?13:14;}
    static float gridLabelHeight(int columns){return columns>=12?16:columns>=10?18:APP_LABEL_HEIGHT;}

    static HomeGridMetrics create(int columns,boolean follow,String size,String shape,int scale,boolean magnify,int magnification,String titlePosition){
        float cell=gridCellWidth(columns);
        if(follow){
            DockLayout dock=DockLayout.create(columns,-1,size,shape,scale,magnify,magnification,titlePosition);
            float width=dock.cardWidth[0],gap=dock.gap,column=width+gap;
            return new HomeGridMetrics(columns,column,width,width/("rectangle".equals(shape)?16/9f:1),APP_GAP,14,APP_LABEL_HEIGHT);
        }
        float gap=gridGap(columns),width=cell-gap;
        if(!"rectangle".equals(shape))width=Math.min(DockLayout.iconSide(size),width);
        return new HomeGridMetrics(columns,cell,width,width/("rectangle".equals(shape)?16/9f:1),gap,gridLabelSize(columns),gridLabelHeight(columns));
    }
}
