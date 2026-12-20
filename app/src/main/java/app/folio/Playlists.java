package app.folio;

import android.widget.EditText;
import java.util.*;
import org.json.JSONArray;

/** Ordered, local book IDs. Missing books are skipped without deleting the list. */
final class Playlists {
    private final Reader r;
    private final Narrator n;
    private static final String PREFIX="playlist.";
    Playlists(Reader reader){r=reader;n=r.n;}
    void show(){
        List<String> names=new ArrayList<>();
        for(String key:n.prefs.getAll().keySet())if(key.startsWith(PREFIX))names.add(key.substring(PREFIX.length()));
        Collections.sort(names);
        EditText input=Controls.input(r);input.setSingleLine();input.setHint("Playlist name");
        FolioSheet.Builder dialog=new FolioSheet.Builder(r).setTitle("Playlists")
            .setPositiveButton("New playlist",(d,i)->new FolioSheet.Builder(r).setTitle("New playlist").setView(input)
                .setPositiveButton("Create",(a,b)->{
                    String name=input.getText().toString().trim();
                    if(name.isEmpty()||n.prefs.contains(PREFIX+name)){Ui.notifyUser("Choose a new playlist name");return;}
                    save(name,new ArrayList<>());
                }).setNegativeButton("Cancel",null).show())
            .setNegativeButton("Close",null);
        if(names.isEmpty())dialog.setMessage("Create a listening queue from your library.");
        else dialog.setItems(names.toArray(new String[0]),(d,i)->open(names.get(i)));
        dialog.show();
    }
    private void save(String name,List<String> ids){
        n.prefs.edit().putString(PREFIX+name,new JSONArray(ids).toString()).apply();open(name);
    }
    private void open(String name){
        ArrayList<String> ids=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(n.prefs.getString(PREFIX+name,"[]"));
            for(int i=0;i<a.length();i++)if(n.books.contains(a.getString(i)))ids.add(a.getString(i));
        }catch(org.json.JSONException e){Ui.notifyUser("Cannot read this playlist");return;}
        ArrayList<String> items=new ArrayList<>();items.add("Add a book");
        for(String id:ids)items.add(n.books.getString(id,""));
        items.add("Delete playlist");
        FolioSheet.Builder dialog=new FolioSheet.Builder(r).setTitle(name).setItems(items.toArray(new String[0]),(d,i)->{
            if(i==0){
                ArrayList<String> keys=new ArrayList<>(n.books.getAll().keySet());
                keys.removeIf(id->ids.contains(id)||Cast.demo(id));
                keys.sort(Comparator.comparing(id->n.books.getString(id,"")));
                if(keys.isEmpty()){Ui.notifyUser("No more books to add");return;}
                String[] titles=new String[keys.size()];
                for(int j=0;j<keys.size();j++)titles[j]=n.books.getString(keys.get(j),"");
                new FolioSheet.Builder(r).setTitle("Add a book").setItems(titles,(a,j)->{ids.add(keys.get(j));save(name,ids);}).show();
            }else if(i>ids.size()){
                new FolioSheet.Builder(r).setTitle("Delete "+name+"?").setPositiveButton("Delete",(a,b)->{
                    n.prefs.edit().remove(PREFIX+name).apply();show();
                }).setNegativeButton("Cancel",null).show();
            }else new FolioSheet.Builder(r).setTitle(items.get(i)).setItems(new String[]{"Play from here","Move to top","Remove"},(a,j)->{
                if(j==0){r.audioMode();n.playList(ids.subList(i-1,ids.size()));return;}
                String id=ids.remove(i-1);if(j==1)ids.add(0,id);save(name,ids);
            }).show();
        }).setNegativeButton("Back",(d,i)->show());
        if(!ids.isEmpty())dialog.setPositiveButton("Play all",(d,i)->{r.audioMode();n.playList(ids);});
        dialog.show();
    }
}
