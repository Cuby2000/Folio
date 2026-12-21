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

    static int columns(int widthDp){return Math.max(1,Math.min(6,widthDp/77));}

    static void fill(Reader r,LinearLayout target,List<String> ids,int width,Title titles,Favorite favorites,String active,Open open,Open options){
        if(ids.isEmpty())return;
        int padding=r.dp(8),gap=r.dp(3),inside=Math.max(1,width-2*padding);
        int columns=columns((int)(inside/r.getResources().getDisplayMetrics().density));
        int bookWidth=Math.max(1,(inside-gap*(columns-1))/columns);
        int height=r.dp(182);
        // A partial last row keeps the same spine widths and leaves genuine empty space.
        for(int start=0;start<ids.size();start+=columns){
            LinearLayout frame=r.box(true);
            frame.setBackground(new Wood(false));
            target.addView(frame,-1,-2);
            LinearLayout row=r.box(false);row.setGravity(Gravity.BOTTOM|Gravity.LEFT);
            row.setPadding(padding,r.dp(10),padding,0);
            frame.addView(row,-1,height+r.dp(10));
            LinearLayout statuses=r.box(false);statuses.setGravity(Gravity.TOP|Gravity.LEFT);statuses.setPadding(padding,0,padding,0);
            int end=Math.min(ids.size(),start+columns);
            for(int i=start;i<end;i++){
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
                spine.setAutoSizeTextTypeUniformWithConfiguration(11,18,1,TypedValue.COMPLEX_UNIT_SP);
                spine.setPadding(r.dp(6),r.dp(29),r.dp(6),r.dp(34));
                spine.setShadowLayer(.8f,0,1,0xff26160e);
                Spine skin=new Spine(color,seed,id.equals(active),favorites.get(id));
                spine.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffe0a0),skin,null));
                spine.setContentDescription(title+(favorites.get(id)?", favorite":"")+(id.equals(active)?", current book":""));
                spine.setTooltipText(title);
                spine.setFocusable(true);spine.setClickable(true);spine.setLongClickable(true);
                spine.setOnClickListener(v->open.run(id));
                spine.setOnLongClickListener(v->{options.run(id);return true;});
                spine.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                    @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                        super.onInitializeAccessibilityNodeInfo(host,info);
                        info.setClassName("android.widget.Button");
                        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,"Book options"));
                    }
                });
                int variedHeight=height-r.dp(Math.floorMod(seed>>>4,15));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(bookWidth,variedHeight);
                if(i>start)lp.leftMargin=gap;
                row.addView(spine,lp);
                // Keep the status on the same column below the plank; titles retain their full spine.
                LinearLayout cell=r.box(true);
                LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(bookWidth,-2);
                if(i>start)statusLp.leftMargin=gap;
                statuses.addView(cell,statusLp);
                TextView status=r.label("",11,GOLD,true);
                status.setGravity(Gravity.CENTER);status.setMaxLines(4);
                status.setPadding(r.dp(2),r.dp(3),r.dp(2),r.dp(5));
                cell.addView(status,-1,-2);
                r.recorded.bindShelf(status,id);
            }
            View plank=new View(r);plank.setBackground(new Wood(true));plank.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            frame.addView(plank,-1,r.dp(15));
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
            Random random=new Random(plank?193:781);paint.setStrokeWidth(Math.max(.7f,h/180));
            for(int i=0;i<(plank?18:35);i++){
                float y=random.nextFloat()*h;paint.setColor(i%2==0?0x18ffd19d:0x260e0805);
                c.drawLine(0,y,w,y+(random.nextFloat()-.5f)*h*.025f,paint);
            }
            if(plank){color(0xffd4a269);c.drawRect(0,0,w,Math.max(1,h*.09f),paint);}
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
            for(int i=0;i<95;i++){
                float x=random.nextFloat()*w,y=random.nextFloat()*h;
                color(i%2==0?0x13ffffff:0x18000000);
                c.drawCircle(x,y,Math.max(.4f,w*.008f),paint);
            }
            float band=Math.max(1,w*.025f);
            for(float y:new float[]{h*.045f,h*.095f,h*.895f,h*.955f}){
                color(0x77401e09);c.drawRect(0,y-band,w,y+band*2,paint);
                color(0xffc89551);c.drawRect(w*.07f,y,w*.93f,y+band,paint);
                color(0x80ffe2a0);c.drawRect(w*.12f,y+band*1.7f,w*.88f,y+band*2.2f,paint);
            }
            color(0xbde4ba72);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,w*.013f));
            float cx=w*.5f,cy=h*.84f,s=Math.min(w*.15f,h*.035f);
            Path diamond=new Path();diamond.moveTo(cx,cy-s);diamond.lineTo(cx+s,cy);diamond.lineTo(cx,cy+s);diamond.lineTo(cx-s,cy);diamond.close();c.drawPath(diamond,paint);
            c.drawLine(w*.17f,cy,cx-s*1.4f,cy,paint);c.drawLine(cx+s*1.4f,cy,w*.83f,cy,paint);
            if(active||favorite){color(active?0xfff7e2ae:0xffd4a45f);c.drawCircle(w*.5f,h*.145f,w*.035f,paint);}
            paint.setStyle(Paint.Style.STROKE);paint.setColor(active?0xfff4d894:0x80331b12);paint.setStrokeWidth(Math.max(1,w*.025f));
            c.drawRoundRect(1,1,w-1,h-1,rad,rad,paint);paint.setStyle(Paint.Style.FILL);c.restore();
        }
    }
}
