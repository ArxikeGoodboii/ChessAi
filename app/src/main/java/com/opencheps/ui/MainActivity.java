package com.opencheps.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import org.json.*;
import java.io.*;
import java.text.*;
import java.util.*;
import java.util.zip.*;

public class MainActivity extends AppCompatActivity {
    private static final int PICK_FILE=41;
    private LinearLayout root, content;
    private TextView status;
    private ProgressBar progress;
    private String jsonText="";
    private JSONObject data;
    private EditText searchBox;
    private final Map<String,JSONArray> lists=new LinkedHashMap<>();
    private final Map<String,Long> counts=new LinkedHashMap<>();

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff101827);
        getWindow().setNavigationBarColor(0xff101827);
        buildHome();
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(12),dp(8),dp(12),dp(8));return t;
    }
    private void buildHome(){
        root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101827);
        TextView title=text("TikTok Wrapped • Data Reader",24,0xffffffff);
        title.setGravity(Gravity.CENTER_VERTICAL);title.setPadding(dp(18),dp(22),dp(18),dp(8));root.addView(title);
        root.addView(text("Your personal TikTok stats — private and processed offline.",14,0xffaebbd0));
        Button pick=new Button(this);pick.setText("OPEN TIKTOK EXPORT (.zip or .json)");root.addView(pick);
        pick.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/json","application/octet-stream"});startActivityForResult(i,PICK_FILE);});
        status=text("Choose your TikTok data export to see your stats.",14,0xffd5deeb);root.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setVisibility(View.GONE);root.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
        ScrollView sv=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(1);sv.addView(content);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent dataIntent){
        super.onActivityResult(requestCode,resultCode,dataIntent);
        if(requestCode==PICK_FILE&&resultCode==Activity.RESULT_OK&&dataIntent!=null){
            Uri uri=dataIntent.getData();status.setText("Opening export…");progress.setVisibility(View.VISIBLE);progress.setIndeterminate(true);
            new Thread(()->{try{
                String s=readDocument(uri);
                runOnUiThread(()->{status.setText("Analysing your TikTok data…");progress.setIndeterminate(false);progress.setProgress(95);});
                JSONObject obj=new JSONObject(s);
                runOnUiThread(()->showData(s,obj));
            }catch(Exception e){runOnUiThread(()->{status.setText("Could not read file: "+e.getMessage());progress.setVisibility(View.GONE);});}}).start();
        }
    }
    private String readDocument(Uri uri)throws Exception{
        InputStream raw=getContentResolver().openInputStream(uri);
        if(raw==null)throw new IOException("Unable to open selected file");
        String name=String.valueOf(uri).toLowerCase();
        if(name.endsWith(".json"))return readAll(raw);
        ZipInputStream zis=new ZipInputStream(new BufferedInputStream(raw));
        ZipEntry entry;ByteArrayOutputStream out=new ByteArrayOutputStream();
        while((entry=zis.getNextEntry())!=null){
            if(entry.getName().toLowerCase().endsWith("user_data_tiktok.json")){
                long total=entry.getSize(),done=0,lastUpdate=0;
                if(total>0)runOnUiThread(()->{progress.setIndeterminate(false);progress.setProgress(0);status.setText("Extracting TikTok JSON… 0%");});
                else runOnUiThread(()->{progress.setIndeterminate(true);status.setText("Extracting TikTok JSON…");});
                byte[] buf=new byte[65536];int n;while((n=zis.read(buf))!=-1){out.write(buf,0,n);done+=n;
                    if(total>0&&(done-lastUpdate>=262144||done==total)){lastUpdate=done;final int pct=(int)Math.min(94,done*94/total);runOnUiThread(()->{progress.setProgress(pct);status.setText("Extracting TikTok JSON… "+pct*100/94+"%");});}
                }
                zis.close();return out.toString("UTF-8");
            }
        }
        zis.close();throw new IOException("No user_data_tiktok.json found in this ZIP");
    }
    private String readAll(InputStream in)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;
        while((n=in.read(b))!=-1)out.write(b,0,n);in.close();return out.toString("UTF-8");
    }
    private long countItems(Object value){
        long n=0;
        if(value instanceof JSONArray){JSONArray a=(JSONArray)value;n+=a.length();for(int i=0;i<a.length();i++)n+=countItems(a.opt(i));}
        else if(value instanceof JSONObject){JSONObject o=(JSONObject)value;Iterator<String> it=o.keys();while(it.hasNext())n+=countItems(o.opt(it.next()));}
        return n;
    }
    private String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    private void findLists(Object node,String path){
        if(node instanceof JSONObject){
            JSONObject o=(JSONObject)node;Iterator<String> it=o.keys();
            while(it.hasNext()){String k=it.next();findLists(o.opt(k),path.isEmpty()?k:path+" / "+k);}
        }else if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;String p=norm(path);
            String[] keys={"watch","browsinghistory","videohistory","likelist","likedvideos","favoritevideos","favouritevideos","commenthistory","sharehistory","searchhistory","postlist","followinglist","followerlist"};
            for(String key:keys)if(p.contains(key)){String label=labelFor(key);JSONArray old=lists.get(label);if(old==null||a.length()>old.length())lists.put(label,a);break;}
        }
    }
    private String labelFor(String k){
        if(k.contains("watch")||k.contains("browsing")||k.contains("videohistory"))return "Videos watched / browsing history";
        if(k.contains("like"))return "Liked videos";
        if(k.contains("favorite")||k.contains("favourite"))return "Favorite videos";
        if(k.contains("comment"))return "Comments";
        if(k.contains("share"))return "Shares";
        if(k.contains("search"))return "Searches";
        if(k.contains("following"))return "Following";
        if(k.contains("follower"))return "Followers";
        if(k.contains("post"))return "Your posts";
        return k;
    }
    private JSONObject asObject(Object o){return o instanceof JSONObject?(JSONObject)o:null;}
    private String getText(JSONObject o,String... names){
        if(o==null)return "";
        Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();String nk=norm(k);
            for(String n:names)if(nk.equals(norm(n))){Object v=o.opt(k);if(v!=null&&!v.equals(JSONObject.NULL))return String.valueOf(v);}
        }return "";
    }
    private Date parseDate(String s){
        if(s==null||s.trim().isEmpty())return null;
        try{if(s.matches("\\d{10,13}")){long n=Long.parseLong(s);if(s.length()==10)n*=1000;return new Date(n);}}catch(Exception ignored){}
        String[] patterns={"yyyy-MM-dd HH:mm:ss","yyyy-MM-dd'T'HH:mm:ss","yyyy-MM-dd'T'HH:mm:ss.SSS'Z'","yyyy-MM-dd","MM/dd/yyyy HH:mm:ss"};
        for(String p:patterns)try{SimpleDateFormat f=new SimpleDateFormat(p,Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));return f.parse(s);}catch(Exception ignored){}
        return null;
    }
    private String topDates(JSONArray a,int mode){
        Map<String,Integer> m=new HashMap<>();SimpleDateFormat f=new SimpleDateFormat(mode==0?"EEEE":mode==1?"yyyy-MM":"HH:00",Locale.getDefault());
        for(int i=0;i<a.length();i++){JSONObject o=asObject(a.opt(i));String d=getText(o,"Date","CreateTime","Timestamp","Time");Date date=parseDate(d);if(date!=null){String k=f.format(date);m.put(k,m.containsKey(k)?m.get(k)+1:1);}}
        String best="";int max=0;for(String k:m.keySet())if(m.get(k)>max){best=k;max=m.get(k);}
        return max==0?"Not included in export":best+" ("+max+" records)";
    }
    private String topCreators(JSONArray a){
        Map<String,Integer> m=new HashMap<>();
        for(int i=0;i<a.length();i++){JSONObject o=asObject(a.opt(i));if(o==null)continue;
            String candidate=getText(o,"Author","Username","UserName","Nickname","Creator","Account");
            if(candidate.isEmpty()){String link=getText(o,"Link","VideoLink","URL");int at=link.indexOf("/@");if(at>=0){int end=link.indexOf('/',at+2);candidate=link.substring(at+2,end<0?link.length():end);}}
            if(!candidate.isEmpty()){candidate=candidate.replace("@","");m.put(candidate,m.containsKey(candidate)?m.get(candidate)+1:1);}
        }
        return topEntries(m,5);
    }
    private String topEntries(Map<String,Integer> m,int limit){
        if(m.isEmpty())return "Not available in this export";
        ArrayList<Map.Entry<String,Integer>> e=new ArrayList<>(m.entrySet());Collections.sort(e,(a,b)->b.getValue()-a.getValue());
        StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(limit,e.size());i++)b.append(i+1).append(". ").append(e.get(i).getKey()).append(" — ").append(e.get(i).getValue()).append("\n");return b.toString().trim();
    }
    private void showData(String s,JSONObject obj){
        jsonText=s;data=obj;content.removeAllViews();lists.clear();status.setText("Loaded successfully • "+(s.length()/1024)+" KB analysed");progress.setProgress(100);progress.setVisibility(View.GONE);
        findLists(obj,"");
        addCard("YOUR TIKTOK AT A GLANCE","Here are the most useful stats found in your export. Missing items are shown as unavailable rather than guessed.");
        String[] order={"Videos watched / browsing history","Liked videos","Favorite videos","Comments","Shares","Searches","Your posts","Followers","Following"};
        for(String k:order){JSONArray a=lists.get(k);if(a!=null)addMetric(k,String.format(Locale.US,"%,d",a.length()));}
        JSONArray watched=lists.get("Videos watched / browsing history");
        if(watched!=null){
            addCard("WATCHING HABITS","Most active weekday: "+topDates(watched,0)+"\nMost active month: "+topDates(watched,1)+"\nMost active hour: "+topDates(watched,2));
            addCard("TOP CREATORS IN YOUR WATCH HISTORY",topCreators(watched));
        }
        JSONArray searches=lists.get("Searches");
        if(searches!=null){Map<String,Integer> terms=new HashMap<>();for(int i=0;i<searches.length();i++){JSONObject o=asObject(searches.opt(i));String q=getText(o,"SearchTerm","Search","Keyword","Query");if(!q.isEmpty())terms.put(q,terms.containsKey(q)?terms.get(q)+1:1);}addCard("MOST SEARCHED TERMS",topEntries(terms,10));}
        addCard("ALL DETECTED DATA SECTIONS","Top-level sections: "+obj.length()+"\nTotal nested list entries: "+String.format(Locale.US,"%,d",countItems(obj)));
        TextView sectionTitle=text("EXPLORE YOUR EXPORT",16,0xffffffff);content.addView(sectionTitle);
        Iterator<String> keys=obj.keys();while(keys.hasNext()){String k=keys.next();Object v=obj.opt(k);addCard(k,(v instanceof JSONArray?"List":v instanceof JSONObject?"Section":"Value")+" • "+String.format(Locale.US,"%,d",countItems(v))+" nested entries");}
        TextView searchTitle=text("SEARCH ALL EXPORTED DATA",16,0xffffffff);content.addView(searchTitle);
        searchBox=new EditText(this);searchBox.setSingleLine(true);searchBox.setHint("Search dates, usernames, comments…");searchBox.setTextColor(0xff101827);searchBox.setHintTextColor(0xff667085);searchBox.setBackgroundColor(0xffffffff);content.addView(searchBox);
        Button search=new Button(this);search.setText("SEARCH");content.addView(search);search.setOnClickListener(v->runSearch());
        addCard("PRIVACY & ACCURACY","Everything is analysed on your device. The export may not include exact watch duration, completion rate, or every creator name, so those stats are not invented. The counts above are records found in the matching export sections.");
    }
    private void addMetric(String name,String value){
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackgroundColor(0xff1d293b);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(10),dp(5),dp(10),dp(5));content.addView(card,lp);
        card.addView(text(name,14,0xffaebbd0));card.addView(text(value,25,0xffffffff));
    }
    private void addCard(String heading,String body){
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(8),dp(8),dp(8),dp(8));card.setBackgroundColor(0xff1d293b);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(10),dp(6),dp(10),dp(6));content.addView(card,lp);
        card.addView(text(heading,16,0xff83c5ff));card.addView(text(body,14,0xffe6edf7));
    }
    private void runSearch(){
        String q=searchBox.getText().toString().trim().toLowerCase(Locale.ROOT);
        if(q.isEmpty()){addCard("SEARCH","Enter a search term first.");return;}
        String[] lines=jsonText.split("\\n");StringBuilder hits=new StringBuilder();int found=0;
        for(int i=0;i<lines.length&&found<50;i++)if(lines[i].toLowerCase(Locale.ROOT).contains(q)){hits.append("Line ").append(i+1).append(": ").append(lines[i].trim()).append("\n");found++;}
        addCard("SEARCH RESULTS • "+found+(found==50?"+":"") ,found==0?"No matches found.":hits.toString());
    }
}