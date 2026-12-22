package com.opencheps.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.TextWatcher;
import android.text.Editable;
import androidx.appcompat.app.AppCompatActivity;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

public class MainActivity extends AppCompatActivity {
    private static final int PICK_FILE=41;
    private LinearLayout root, content;
    private TextView status;
    private ProgressBar progress;
    private String jsonText="";
    private JSONObject data;
    private EditText searchBox;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff101827);
        getWindow().setNavigationBarColor(0xff101827);
        buildHome();
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String s,int size,int color){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(dp(12),dp(8),dp(12),dp(8)); return t;
    }
    private void buildHome(){
        root=new LinearLayout(this); root.setOrientation(1); root.setBackgroundColor(0xff101827);
        TextView title=text("TikTok Data Reader",25,0xffffffff); title.setGravity(Gravity.CENTER_VERTICAL); title.setPadding(dp(18),dp(22),dp(18),dp(10)); root.addView(title);
        root.addView(text("Private, offline analysis of your TikTok data export.",14,0xffaebbd0));
        Button pick=new Button(this); pick.setText("OPEN TIKTOK EXPORT (.zip or .json)"); root.addView(pick);
        pick.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/json","application/octet-stream"});startActivityForResult(i,PICK_FILE);});
        status=text("Choose your TikTok data export to begin.",14,0xffd5deeb);root.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setVisibility(View.GONE);root.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
        ScrollView sv=new ScrollView(this); content=new LinearLayout(this);content.setOrientation(1);sv.addView(content);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent dataIntent){
        super.onActivityResult(requestCode,resultCode,dataIntent);
        if(requestCode==PICK_FILE&&resultCode==Activity.RESULT_OK&&dataIntent!=null){
            Uri uri=dataIntent.getData(); status.setText("Opening export…");progress.setVisibility(View.VISIBLE);progress.setIndeterminate(true);
            new Thread(()->{try{
                String s=readDocument(uri);
                runOnUiThread(()->{status.setText("Parsing JSON… (large exports can take a little while)");progress.setIndeterminate(false);progress.setProgress(95);});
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
        ZipEntry entry; ByteArrayOutputStream out=new ByteArrayOutputStream();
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
        else if(value instanceof JSONObject){JSONObject o=(JSONObject)value;java.util.Iterator<String> it=o.keys();while(it.hasNext())n+=countItems(o.opt(it.next()));}
        return n;
    }
    private void showData(String s,JSONObject obj){
        jsonText=s;data=obj;content.removeAllViews();status.setText("Loaded successfully • "+(s.length()/1024)+" KB of JSON");progress.setIndeterminate(false);progress.setProgress(100);progress.setVisibility(View.GONE);
        addCard("OVERVIEW","Top-level sections: "+obj.length()+"\nTotal nested list entries: "+String.format("%,d",countItems(obj)));
        java.util.Iterator<String> keys=obj.keys();
        while(keys.hasNext()){
            String k=keys.next();Object v=obj.opt(k);
            long count=countItems(v);
            String kind=v instanceof JSONArray?"List":v instanceof JSONObject?"Section":v==null?"Empty":"Value";
            addCard(k,kind+" • "+String.format("%,d",count)+" nested list entries");
        }
        TextView searchTitle=text("SEARCH ALL EXPORTED DATA",16,0xffffffff);content.addView(searchTitle);
        searchBox=new EditText(this);searchBox.setSingleLine(true);searchBox.setHint("Search words, dates, usernames…");searchBox.setTextColor(0xff101827);searchBox.setHintTextColor(0xff667085);searchBox.setBackgroundColor(0xffffffff);content.addView(searchBox);
        Button search=new Button(this);search.setText("SEARCH");content.addView(search);
        search.setOnClickListener(v->runSearch());
        Button raw=new Button(this);raw.setText("SHOW JSON (first 20,000 characters)");content.addView(raw);
        raw.setOnClickListener(v->addCard("RAW JSON PREVIEW",jsonText.substring(0,Math.min(20000,jsonText.length()))));
        addCard("NOTE","Counts are structural counts of list entries in the export, not automatically the number of videos watched. Different TikTok sections may record different kinds of activity.");
    }
    private void addCard(String heading,String body){
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(8),dp(8),dp(8),dp(8));card.setBackgroundColor(0xff1d293b);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(10),dp(6),dp(10),dp(6));content.addView(card,lp);
        card.addView(text(heading,16,0xff83c5ff));card.addView(text(body,14,0xffe6edf7));
    }
    private void runSearch(){
        String q=searchBox.getText().toString().trim().toLowerCase();
        if(q.isEmpty()){addCard("SEARCH","Enter a search term first.");return;}
        String[] lines=jsonText.split("\\n");StringBuilder hits=new StringBuilder();int found=0;
        for(int i=0;i<lines.length&&found<50;i++)if(lines[i].toLowerCase().contains(q)){hits.append("Line ").append(i+1).append(": ").append(lines[i].trim()).append("\n");found++;}
        addCard("SEARCH RESULTS • "+found+(found==50?"+":"")+" matches",found==0?"No matches found.":hits.toString());
    }
}