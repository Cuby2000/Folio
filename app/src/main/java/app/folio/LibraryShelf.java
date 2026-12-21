package app.folio;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Draws real library entries as reusable leather spines. No image assets or invented books. */
final class LibraryShelf {
    static final int GOLD=0xfff7e2ae, WOOD=0xff362116;
    private static final int[] LEATHER={0xff79322c,0xff255047,0xff34425b,0xff78502e,0xff57382d,0xff643b54,0xff465033,0xff8a4c32};
    interface Open {void run(String id);}
    interface Title {String get(String id);}
    interface Favorite {boolean get(String id);}

    static int columns(int widthDp){return LibraryArrangement.shelfColumns(widthDp,1f);}
    private static int percent(Reader r,String id){
        String recent=BookEditions.recent(r.n,id);
        if(r.n.prefs.getBoolean("done."+recent,false))return 100;
        int count=r.n.prefs.getInt("count."+recent,0),position=r.n.prefs.getInt(recent,0);
        return count<=0?0:Math.max(0,Math.min(100,(int)(100L*position/count)));
    }
    private static void interactions(View view,String description,String id,Open open,Open options){
        view.setContentDescription(description);view.setTooltipText(description);view.setFocusable(true);
        view.setOnClickListener(v->open.run(id));view.setOnLongClickListener(v->{options.run(id);return true;});
        view.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName("android.widget.Button");
                info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,"Book options"));
            }
        });
    }
    static void grid(Reader r,LinearLayout target,List<String> ids,int width,Title titles,Favorite favorites,String active,Open open,Open play,Open options){
        int gap=r.dp(9);float density=r.getResources().getDisplayMetrics().density;
        int cols=LibraryArrangement.gridColumns(width/density,r.getResources().getConfiguration().fontScale);
        int itemWidth=LibraryArrangement.itemWidth(width,gap,cols),coverHeight=Math.round(itemWidth*1.37f);
        for(int start=0;start<ids.size();start+=cols){
            LinearLayout row=r.box(false);row.setGravity(Gravity.TOP|Gravity.START);target.addView(row,-1,-2);
            for(int i=start;i<Math.min(start+cols,ids.size());i++){
                String id=ids.get(i);String title=titles.get(id);int pct=percent(r,id);
                LinearLayout tile=r.box(true);LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(itemWidth,-2);if(i>start)item.leftMargin=gap;row.addView(tile,item);
                FrameLayout art=new FrameLayout(r);art.setBackground(r.round(Reader.MINT,9));art.setClipToOutline(true);art.setElevation(r.dp(2));
                art.addView(CoverArt.saved(r,id),-1,-1);tile.addView(art,-1,coverHeight);
                if(favorites.get(id)||id.equals(active)){
                    TextView star=r.label(favorites.get(id)?"★":"●",14,0xfff7e2ae,true);star.setGravity(Gravity.CENTER);star.setBackground(r.round(0xcd1e1714,12));
                    FrameLayout.LayoutParams label=new FrameLayout.LayoutParams(r.dp(27),r.dp(27),Gravity.TOP|Gravity.END);label.topMargin=r.dp(5);label.setMarginEnd(r.dp(5));art.addView(star,label);
                }
                interactions(art,title+", "+pct+" percent read"+(favorites.get(id)?", favorite":""),id,open,options);
                TextView name=r.label(title,14,Reader.INK,true);name.setTypeface(r.display);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);r.pad(name,1,5);tile.addView(name,-1,-2);name.setOnClickListener(v->open.run(id));name.setOnLongClickListener(v->{options.run(id);return true;});
                String author=CoverArt.author(id);if(!author.isEmpty()){TextView by=r.label(author,11,Reader.MUTED,false);by.setSingleLine();by.setEllipsize(android.text.TextUtils.TruncateAt.END);tile.addView(by);}
                LinearLayout actions=r.box(false);actions.setGravity(Gravity.CENTER_VERTICAL);tile.addView(actions,-1,-2);r.flex(actions,r.label(pct+"%",12,Reader.MUTED,false));
                r.icon(actions,"Play",30,0,Reader.INK,()->play.run(id));r.icon(actions,"More",28,0,Reader.INK,()->options.run(id));
                TextView recorded=r.label("",11,GlassUI.accent(),true);recorded.setMaxLines(2);tile.addView(recorded,-1,-2);r.recorded.bindShelf(recorded,id);
            }
            target.addView(new Space(r),1,r.dp(14));
        }
    }
    static void compactList(Reader r,LinearLayout target,List<String> ids,Title titles,Open open,Open play,Open options){
        for(String id:ids){
            LinearLayout row=r.box(false);row.setGravity(Gravity.CENTER_VERTICAL);GlassUI.raised(r,row,15);r.pad(row,9,8);target.addView(row,-1,-2);
            View art=CoverArt.saved(r,id);art.setBackground(r.round(Reader.MINT,6));art.setClipToOutline(true);row.addView(art,r.dp(48),r.dp(66));
            LinearLayout words=r.box(true);r.pad(words,10,0);r.flex(row,words);
            String title=titles.get(id);TextView name=r.label(title,15,Reader.INK,true);name.setTypeface(r.display);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(name);
            TextView meta=r.label(percent(r,id)+"%",12,Reader.MUTED,false);words.addView(meta);
            TextView recorded=r.label("",11,GlassUI.accent(),true);words.addView(recorded);r.recorded.bind(recorded,id);
            r.icon(row,"Play",35,0,Reader.INK,()->play.run(id));r.icon(row,"More",30,0,Reader.INK,()->options.run(id));
            row.setOnClickListener(v->open.run(id));row.setOnLongClickListener(v->{options.run(id);return true;});target.addView(new Space(r),1,r.dp(7));
        }
    }

    static void fill(Reader r,LinearLayout target,List<String> ids,int width,Title titles,Favorite favorites,String active,Open open,Open options){
        if(ids.isEmpty())return;
        int padding=r.dp(7),gap=r.dp(2),inside=Math.max(1,width-2*padding);
        float density=r.getResources().getDisplayMetrics().density;
        int columns=LibraryArrangement.shelfColumns(inside/density,r.getResources().getConfiguration().fontScale);
        int averageWidth=LibraryArrangement.itemWidth(inside,gap,columns);
        int height=Math.max(r.dp(156),Math.min(r.dp(218),Math.round(averageWidth*2.42f)));
        View top=new View(r);top.setBackground(new Wood(true));top.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);target.addView(top,-1,r.dp(12));
        // A partial last row keeps the same spine widths and leaves genuine empty space.
        for(int start=0;start<ids.size();start+=columns){
            LinearLayout frame=r.box(true);
            frame.setBackground(new Wood(false));
            target.addView(frame,-1,-2);
            LinearLayout row=r.box(false);row.setGravity(Gravity.BOTTOM|Gravity.LEFT);
            row.setPadding(padding,r.dp(10),padding,0);
            frame.addView(row,-1,height+r.dp(10));
            LinearLayout statuses=r.box(false);statuses.setGravity(Gravity.TOP|Gravity.LEFT);statuses.setPadding(padding,0,padding,0);
            int end=Math.min(ids.size(),start+columns);int[] seeds=new int[columns];
            for(int slot=0;slot<columns;slot++)seeds[slot]=start+slot<end?ids.get(start+slot).hashCode():(start+slot)*17;
            int[] widths=LibraryArrangement.spineWidths(inside,gap,columns,seeds);
            for(int i=start;i<end;i++){
                int bookWidth=widths[i-start];
                String id=ids.get(i);String title=titles.get(id);
                int seed=id.hashCode();
                int color=LEATHER[Math.floorMod(seed,LEATHER.length)];
                TextView spine=new TextView(r);
                spine.setText(title);spine.setTextColor(GOLD);spine.setTypeface(Typeface.create("serif",Typeface.NORMAL));
                spine.setGravity(Gravity.CENTER);
                spine.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
                spine.setIncludeFontPadding(false);spine.setMaxLines(7);
                spine.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
                spine.setEllipsize(android.text.TextUtils.TruncateAt.END);
                spine.setAutoSizeTextTypeUniformWithConfiguration(10,18,1,TypedValue.COMPLEX_UNIT_SP);
                spine.setShadowLayer(.8f,0,1,0xff26160e);
                Spine skin=new Spine(color,seed,id.equals(active),favorites.get(id));
                spine.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffe0a0),skin,null));
                int pct=percent(r,id);
                interactions(spine,title+(favorites.get(id)?", favorite":"")+(id.equals(active)?", current book":"")+", "+pct+" percent read",id,open,options);
                int variedHeight=height-r.dp(Math.floorMod(seed>>>4,18));
                spine.setPadding(r.dp(4),Math.round(variedHeight*.19f),r.dp(4),Math.round(variedHeight*.24f));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(bookWidth,variedHeight);
                if(i>start)lp.leftMargin=gap;
                row.addView(spine,lp);
                // Keep the status on the same column below the plank; titles retain their full spine.
                LinearLayout cell=r.box(true);
                LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(bookWidth,-2);
                if(i>start)statusLp.leftMargin=gap;
                statuses.addView(cell,statusLp);
                if(pct>0){
                    TextView progress=r.label(pct+"%",10,0xffdfc18e,false);progress.setGravity(Gravity.CENTER);cell.addView(progress,-1,-2);
                }
                TextView status=r.label("",10,GOLD,true);
                status.setGravity(Gravity.CENTER);status.setMaxLines(4);
                status.setPadding(r.dp(2),r.dp(3),r.dp(2),r.dp(5));
                cell.addView(status,-1,-2);
                r.recorded.bindShelf(status,id);
            }
            View plank=new View(r);plank.setBackground(new Wood(true));plank.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            frame.addView(plank,-1,r.dp(13));
            frame.addView(statuses,-1,-2);
        }
    }
    private abstract static class Painted extends Drawable {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
        @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        void color(int c){paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(c);}
    }
    private static final class Wood extends Painted {
        final boolean plank;
        Wood(boolean plank){this.plank=plank;}
        @Override public void draw(Canvas c){
            Rect b=getBounds();float w=b.width(),h=b.height();if(w<=0||h<=0)return;
            c.save();c.translate(b.left,b.top);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0,0,0,h,plank?new int[]{0xffd09a54,0xff905725,0xff613819,0xff321b0e}:new int[]{0xff21130e,0xff42271a,0xff51301d,0xff2b190f},null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,paint);paint.setShader(null);
            Random random=new Random(plank?193:781);paint.setStrokeWidth(Math.max(.55f,h/230));
            int grooves=plank?34:70;
            for(int i=0;i<grooves;i++){
                float y=random.nextFloat()*h,amp=(random.nextFloat()-.5f)*h*.08f;
                paint.setColor(i%3==0?0x39dda269:i%3==1?0x300a0502:0x1bf3b16a);paint.setStyle(Paint.Style.STROKE);
                Path grain=new Path();grain.moveTo(0,y);for(int part=1;part<=6;part++){float x=w*part/6;grain.quadTo(x-w/12,y+amp*(part%2==0?1:-1),x,y+(random.nextFloat()-.5f)*h*.025f);}c.drawPath(grain,paint);
            }
            if(plank){color(0xffe1a968);c.drawRect(0,0,w,Math.max(1,h*.10f),paint);color(0xff30170b);c.drawRect(0,h*.84f,w,h,paint);}
            else{
                paint.setStyle(Paint.Style.FILL);paint.setShader(new LinearGradient(0,0,0,h,new int[]{0xb3000000,0x00000000,0x00000000,0x99000000},new float[]{0,.14f,.86f,1},Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,paint);paint.setShader(null);
                color(0xff2d190e);c.drawRect(0,0,w*.018f,h,paint);c.drawRect(w*.982f,0,w,h,paint);
            }
            c.restore();
        }
    }
    private static final class Spine extends Painted {
        final int base,seed;final boolean active,favorite;
        Spine(int base,int seed,boolean active,boolean favorite){this.base=base;this.seed=seed;this.active=active;this.favorite=favorite;}
        @Override public void draw(Canvas c){
            Rect b=getBounds();if(b.isEmpty())return;
            c.save();c.translate(b.left,b.top);
            float w=b.width(),h=b.height(),rad=Math.max(2,w*.075f);
            RectF box=new RectF(0,0,w,h);
            Path clip=new Path();clip.addRoundRect(box,rad,rad,Path.Direction.CW);c.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0,0,w,0,new int[]{Themes.mix(base,Color.BLACK,.48f),Themes.mix(base,Color.WHITE,.14f),base,Themes.mix(base,Color.BLACK,.12f),Themes.mix(base,Color.BLACK,.55f)},new float[]{0,.12f,.42f,.85f,1},Shader.TileMode.CLAMP));
            c.drawRect(box,paint);paint.setShader(null);
            Random random=new Random(seed);
            for(int i=0;i<260;i++){
                float x=random.nextFloat()*w,y=random.nextFloat()*h;
                color(i%3==0?0x1cffffff:0x23000000);
                c.drawOval(x,y,x+Math.max(.7f,w*.025f),y+Math.max(.45f,w*.012f),paint);
            }
            float band=Math.max(1,w*.018f);
            for(float y:new float[]{h*.055f,h*.12f,h*.88f,h*.945f}){
                color(0x88401e09);c.drawRect(0,y-band*2,w,y+band*2,paint);
                color(0xffb7823e);c.drawRect(w*.045f,y,w*.955f,y+band,paint);
                color(0xcaffedb9);c.drawRect(w*.08f,y-band*.35f,w*.92f,y+band*.15f,paint);
            }
            // Gold-tooled repeating diamonds and miniature flourishes between the bands.
            for(float y:new float[]{h*.087f,h*.912f}){
                paint.setStyle(Paint.Style.STROKE);paint.setColor(0xffd5aa5a);paint.setStrokeWidth(Math.max(.65f,w*.012f));
                float size=w*.038f;
                for(int i=1;i<=7;i++){
                    float x=w*i/8f;Path d=new Path();d.moveTo(x-size,y);d.lineTo(x,y-size);d.lineTo(x+size,y);d.lineTo(x,y+size);d.close();c.drawPath(d,paint);
                    if(i<7)c.drawLine(x+size,y,x+w/8f-size,y,paint);
                }
            }
            paint.setStyle(Paint.Style.STROKE);paint.setColor(0xffd9b367);paint.setStrokeWidth(Math.max(.75f,w*.016f));
            float cx=w*.5f,cy=h*.81f,s=Math.min(w*.19f,h*.038f);
            Path stem=new Path();stem.moveTo(cx,cy+s);stem.quadTo(cx-s*.14f,cy,cx,cy-s);c.drawPath(stem,paint);
            for(int leaf=0;leaf<3;leaf++){
                float y=cy+s*.58f-leaf*s*.60f,arm=s*(.88f-leaf*.14f);
                for(int side:new int[]{-1,1}){Path branch=new Path();branch.moveTo(cx,y);branch.quadTo(cx+side*arm*.55f,y-arm*.25f,cx+side*arm,y-arm*.65f);branch.quadTo(cx+side*arm*.12f,y-arm*1.05f,cx,y);c.drawPath(branch,paint);}
            }
            color(0xffe9c783);c.drawCircle(cx,cy-s*1.1f,Math.max(.8f,w*.018f),paint);
            if(active||favorite){color(active?0xfff7e2ae:0xffd4a45f);c.drawCircle(w*.5f,h*.155f,w*.035f,paint);}
            paint.setStyle(Paint.Style.STROKE);paint.setColor(active?0xfff4d894:0x80331b12);paint.setStrokeWidth(Math.max(1,w*.025f));
            c.drawRoundRect(1,1,w-1,h-1,rad,rad,paint);paint.setStyle(Paint.Style.FILL);c.restore();
        }
    }
}
