package app.folio;

import android.app.Dialog;
import android.content.DialogInterface.OnClickListener;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

/** Shared title, scrolling content and actions for prompts, menus and settings. */
final class FolioSheet extends Dialog {
    static final class Builder {
        final Reader r;
        String title,message;
        String[] items;
        int checked=-1;
        View content,header;
        boolean cancelable=true,menuArt,importArt;
        OnClickListener select;
        final String[] actions=new String[3];
        final OnClickListener[] callbacks=new OnClickListener[3];
        Builder(Reader r){this.r=r;}
        Builder setTitle(String s){title=s;return this;}
        Builder setMessage(String s){message=s;return this;}
        Builder setView(View v){content=v;return this;}
        Builder setCancelable(boolean b){cancelable=b;return this;}
        Builder setMenuArt(boolean on){menuArt=on;return this;}
        Builder setImportArt(View options){importArt=true;header=options;return this;}
        Builder setItems(String[] a,OnClickListener f){items=a;select=f;return this;}
        Builder setSingleChoiceItems(String[] a,int i,OnClickListener f){checked=i;return setItems(a,f);}
        Builder setPositiveButton(String label,OnClickListener f){actions[0]=label;callbacks[0]=f;return this;}
        Builder setNegativeButton(String label,OnClickListener f){actions[1]=label;callbacks[1]=f;return this;}
        Builder setNeutralButton(String label,OnClickListener f){actions[2]=label;callbacks[2]=f;return this;}
        FolioSheet create(){return new FolioSheet(this);}
        FolioSheet show(){FolioSheet dialog=create();dialog.show();return dialog;}
    }
    final Reader r;
    final Builder spec;
    TextView message;
    FolioSheet(Builder spec){
        super(spec.r,R.style.FolioSheet);this.spec=spec;r=spec.r;
        setCanceledOnTouchOutside(spec.cancelable);setCancelable(spec.cancelable);
    }
    void setMessage(String s){spec.message=s;if(message!=null)message.setText(s);}
    protected void onCreate(Bundle state){
        super.onCreate(state);
        Window w=getWindow();
        w.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        if(FolioMotion.enabled())w.setWindowAnimations(R.style.FolioSheetMotion);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setBackgroundDrawable(new InsetDrawable(GlassUI.menu(r),0,0,0,r.dp(12)));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(.38f);
        // Opaque content is intentional. Device-dependent blur must not determine text readability.
        if(android.os.Build.VERSION.SDK_INT>=31){w.setBackgroundBlurRadius(0);w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);}
        LinearLayout root=r.box(true);r.pad(root,18,16);
        if(spec.title!=null){
            TextView title=r.label(spec.title,23,INK,true);title.setTypeface(r.display);
            title.setMaxLines(3);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.pad(title,4,8);root.addView(title,-1,-2);
        }
        View content=spec.content;
        if(spec.items!=null)content=choices();
        else if(!(content instanceof ScrollView)){
            ScrollView scroll=new ScrollView(r);LinearLayout group=r.box(true);scroll.addView(group);
            if(spec.message!=null){
                message=r.label(spec.message,17,MUTED,false);message.setLineSpacing(r.dp(3),1);
                r.pad(message,4,12);group.addView(message,-1,-2);
            }
            if(content!=null)group.addView(content,-1,-2);
            content=scroll;
        }
        // A weighted wrap-content child shrinks before the footer when the keyboard opens.
        root.addView(content,new LinearLayout.LayoutParams(-1,-2,1));
        if(spec.actions[2]!=null)addButton(root,2);
        LinearLayout footer=r.box(false);
        if(spec.actions[0]!=null||spec.actions[1]!=null){
            root.addView(new Space(r),1,r.dp(10));
            root.addView(footer,-1,-2);
            if(spec.actions[1]!=null)addButton(footer,1);
            if(spec.actions[0]!=null){
                if(spec.actions[1]!=null)footer.addView(new Space(r),r.dp(8),1);
                addButton(footer,0);
            }
        }
        setContentView(root);
    }
    protected void onStart(){
        super.onStart();
        int width=r.getResources().getConfiguration().screenWidthDp;
        getWindow().setLayout(r.dp(Math.min(540,width-24)),WindowManager.LayoutParams.WRAP_CONTENT);
    }
    private void addButton(LinearLayout parent,int index){
        String label=spec.actions[index];
        TextView b=r.chip(label,()->{
            dismiss();
            if(spec.callbacks[index]!=null)spec.callbacks[index].onClick(this,-1-index);
        });
        b.setSingleLine(false);b.setTextSize(14);b.setMinHeight(r.dp(44));r.pad(b,8,8);
        if(index==0){
            boolean delete=label.equals(Ui.s(R.string.ui_delete_137))||label.equals(Ui.s(R.string.ui_remove_81));
            b.setBackground(GlassUI.solid(r,delete?ORANGE:GlassUI.accent(),16));b.setTextColor(delete?Color.WHITE:GlassUI.onAccent());
        }
        if(index==2)parent.addView(b,-1,-2);else r.flex(parent,b);
    }
    private View choices(){
        ListView list=new ListView(r);
        list.setDivider(GlassUI.separator(r));list.setDividerHeight(r.dp(1));
        list.setSelector(r.round(0x16005fc7,10));
        if(spec.header!=null)list.addHeaderView(spec.header,null,false);
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return spec.items.length;}
            public String getItem(int i){return spec.items[i];}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                boolean selected=i==spec.checked;
                LinearLayout row=r.box(false);row.setGravity(Gravity.CENTER_VERTICAL);r.pad(row,8,spec.importArt?10:8);row.setMinimumHeight(r.dp(spec.importArt?64:48));
                String[] parts=getItem(i).split("\n",2);
                String icon=spec.menuArt?MenuArt.type(parts[0]):null;
                if(spec.importArt){ImportMenuArt art=new ImportMenuArt(r,i);row.addView(art,r.dp(46),r.dp(46));row.addView(new Space(r),r.dp(12),1);}
                else if(icon!=null){Icons art=new Icons(r,icon,selected?GlassUI.deep():INK);art.setFocusable(false);art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);art.setBackground(r.round(GlassUI.tint(),12));row.addView(art,r.dp(30),r.dp(30));row.addView(new Space(r),r.dp(12),1);}
                LinearLayout words=r.box(true);r.flex(row,words);
                words.addView(r.label(parts[0],spec.importArt?16:15,selected?GlassUI.deep():INK,spec.importArt||selected||parts.length>1));
                if(parts.length>1)words.addView(r.label(parts[1],spec.importArt?13:15,MUTED,false));
                if(selected){row.setBackground(r.round(GlassUI.tint(),16));row.addView(r.label("✓",18,GlassUI.deep(),true));}
                else if(spec.checked<0)row.addView(r.label("›",22,MUTED,false));
                row.setSelected(selected);
                return row;
            }
        });
        if(spec.checked>=0)list.setSelection(spec.checked);
        list.setOnItemClickListener((p,v,i,id)->{dismiss();spec.select.onClick(this,i-list.getHeaderViewsCount());});
        return list;
    }
}
