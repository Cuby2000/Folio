package app.folio;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;
/** Shared compact editorial UI primitives. Keep touch targets at least 48 dp. */
final class Editorial {
    static TextView quiet(Reader r,String label,Runnable action){
        TextView t=r.actionButton(label,action,false);t.setTextColor(GlassUI.deep());t.setBackground(GlassUI.ripple(r,GlassUI.quiet(r)));return t;
    }
    static TextView section(Reader r,String title){
        TextView t=r.label(title,22,INK,true);t.setTypeface(r.display);r.pad(t,0,8);return t;
    }
    static void rule(Reader r,LinearLayout parent){
        View v=new View(r);v.setBackground(GlassUI.separator(r));parent.addView(v,-1,Math.max(1,r.dp(1)));
    }
    static void space(Reader r,LinearLayout parent,int dp){parent.addView(new Space(r),1,r.dp(dp));}
    static TextView tab(Reader r,String title,Runnable action){return quiet(r,title,action);}
    static void select(Reader r,TextView t,boolean on){
        t.setSelected(on);t.setTextColor(on?GlassUI.deep():MUTED);
        t.setBackground(GlassUI.ripple(r,GlassUI.solid(r,on?GlassUI.tint():0x00000000,9)));
    }
    static LinearLayout row(Reader r,String glyph,String title,String subtitle,Runnable action){
        LinearLayout row=r.box(false);r.pad(row,0,8);row.setMinimumHeight(r.dp(56));row.setBackground(GlassUI.ripple(r,GlassUI.quiet(r)));row.setFocusable(true);
        Icons icon=new Icons(r,glyph,GlassUI.deep());icon.setFocusable(false);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon,r.dp(42),r.dp(42));row.addView(new Space(r),r.dp(8),1);
        LinearLayout words=r.box(true);r.flex(row,words);words.addView(r.label(title,16,INK,true),-1,-2);
        if(subtitle!=null&&!subtitle.isEmpty())words.addView(r.label(subtitle,13,MUTED,false),-1,-2);
        TextView chevron=r.label("›",25,MUTED,false);chevron.setGravity(Gravity.CENTER);row.addView(chevron,r.dp(26),-1);
        row.setOnClickListener(v->action.run());return row;
    }
}