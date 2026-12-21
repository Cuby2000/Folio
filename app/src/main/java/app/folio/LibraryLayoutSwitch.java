package app.folio;
import android.view.*;
import android.widget.*;
import static app.folio.Reader.*;

/** A visible, accessible layout selector, not hidden behind a settings screen. */
final class LibraryLayoutSwitch extends LinearLayout {
    final Reader r;
    final LinearLayout[] buttons=new LinearLayout[3];
    final TextView[] labels=new TextView[3];
    final Icons[] icons=new Icons[3];
    static String selected(){return LibraryArrangement.resolve(Ui.prefs().getString("library.layout",null),Ui.prefs().getBoolean("antiqueShelf",false));}
    static void save(String layout){
        String value=LibraryArrangement.resolve(layout,false);
        Ui.prefs().edit().putString("library.layout",value).putBoolean("antiqueShelf",LibraryArrangement.SHELF.equals(value)).apply();
    }
    LibraryLayoutSwitch(Reader reader){
        super(reader);r=reader;setOrientation(HORIZONTAL);r.pad(this,3,3);setBackground(r.round(MINT,14));
        String[] glyphs={"Grid","Library","List layout"};
        for(int i=0;i<3;i++){
            final int index=i;LinearLayout button=r.box(false);button.setGravity(Gravity.CENTER);button.setMinimumHeight(r.dp(38));r.pad(button,3,5);
            buttons[i]=button;icons[i]=new Icons(r,glyphs[i],INK);icons[i].setFocusable(false);icons[i].setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            button.addView(icons[i],r.dp(19),r.dp(19));button.addView(new Space(r),r.dp(3),1);
            labels[i]=r.label(Ui.t(LibraryArrangement.LABELS[i]),12,INK,true);labels[i].setMaxLines(1);labels[i].setEllipsize(android.text.TextUtils.TruncateAt.END);button.addView(labels[i],-2,-2);
            button.setFocusable(true);button.setContentDescription(LibraryArrangement.LABELS[i]+" layout");
            button.setOnClickListener(v->r.setLibraryLayout(LibraryArrangement.VALUES[index]));
            button.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(view,info);info.setClassName("android.widget.Button");info.setSelected(view.isSelected());}
            });
            addView(button,new LinearLayout.LayoutParams(0,-2,1));
        }
        refresh();
    }
    void refresh(){
        int selection=LibraryArrangement.index(selected());
        for(int i=0;i<3;i++){
            boolean on=i==selection;int color=on?GlassUI.onAccent():MUTED;
            buttons[i].setSelected(on);buttons[i].setBackground(r.round(on?GlassUI.accent():MINT,11));labels[i].setTextColor(color);
            icons[i].p.setColor(color);icons[i].invalidate();
        }
    }
}
