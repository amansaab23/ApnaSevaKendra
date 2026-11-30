package com.apnasevakendra.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private final int navy=Color.rgb(20,55,95), blue=Color.rgb(35,105,190), pale=Color.rgb(242,246,251);
    private LinearLayout root,content,nav;
    private String page="Dashboard";
    private JSONArray customers,transactions;
    private EditText searchBox;

    @Override public void onCreate(Bundle state){super.onCreate(state);loadData();showApp();}
    private void loadData(){
        try{customers=new JSONArray(getPreferences(0).getString("customers","[]"));transactions=new JSONArray(getPreferences(0).getString("transactions","[]"));}
        catch(Exception e){customers=new JSONArray();transactions=new JSONArray();}
    }
    private void persist(){getPreferences(0).edit().putString("customers",customers.toString()).putString("transactions",transactions.toString()).apply();}
    private String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.getDefault()).format(new Date());}
    private String money(double n){return "₹"+String.format(Locale.getDefault(),"%.0f",n);}
    private double number(String s){try{return Double.parseDouble(s.trim());}catch(Exception e){return 0;}}
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private void showApp(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(pale);
        TextView h=text("APNA SEVA KENDRA\nMajari • Business Manager",20,Color.WHITE,true);h.setPadding(20,20,16,18);h.setBackgroundColor(navy);root.addView(h);
        ScrollView sc=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(14,14,14,18);sc.addView(content);
        root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));nav=new LinearLayout(this);nav.setPadding(4,7,4,7);nav.setBackgroundColor(Color.WHITE);root.addView(nav);
        setContentView(root);render();
    }
    private void render(){
        content.removeAllViews();nav.removeAllViews();
        String[] tabs={"Dashboard","Customers","Services","Accounts"};
        for(String t:tabs){Button b=new Button(this);b.setText(t);b.setTextSize(10);b.setAllCaps(false);b.setTextColor(page.equals(t)?blue:navy);b.setBackgroundColor(Color.TRANSPARENT);b.setPadding(2,5,2,5);b.setOnClickListener(v->{page=t;render();});nav.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));}
        if(page.equals("Dashboard"))dashboard();else if(page.equals("Customers"))customersPage();else if(page.equals("Services"))servicesPage();else accountsPage();
    }
    private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);v.setPadding(2,5,2,5);return v;}
    private void heading(String s){content.addView(text(s,19,navy,true));}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private void card(View v){LinearLayout w=new LinearLayout(this);w.setOrientation(LinearLayout.VERTICAL);w.setPadding(14,10,14,10);w.setBackground(round(Color.WHITE,14));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(10);content.addView(w,p);w.addView(v);}
    private Button button(String s,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setBackground(round(blue,10));b.setOnClickListener(v->action.run());return b;}
    private double sum(String type,boolean onlyToday){double n=0;for(int i=0;i<transactions.length();i++){JSONObject o=transactions.optJSONObject(i);if(o!=null&&type.equals(o.optString("type"))&&(!onlyToday||today().equals(o.optString("date"))))n+=o.optDouble("amount",0);}return n;}
    private void metric(String label,String value){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.addView(text(label,14,Color.DKGRAY,false),new LinearLayout.LayoutParams(0,-2,1));r.addView(text(value,20,blue,true));card(r);}
    private void dashboard(){
        heading("Business Overview");int pending=0;for(int i=0;i<customers.length();i++)if(!"Completed".equals(customers.optJSONObject(i).optString("status")))pending++;
        metric("Total Customers",String.valueOf(customers.length()));metric("Today's Income",money(sum("Income",true)));metric("Pending Services",String.valueOf(pending));metric("Total Balance",money(sum("Income",false)-sum("Expense",false)));
        heading("Quick Actions");card(button("＋  Add New Customer",()->{page="Customers";render();}));card(button("＋  Add Income / Expense",()->{page="Accounts";render();}));
        heading("Recent Customers");int start=Math.max(0,customers.length()-4);for(int i=customers.length()-1;i>=start;i--)customerCard(customers.optJSONObject(i),i);
        if(customers.length()==0)card(text("No customers yet. Add your first customer.",14,Color.GRAY,false));
    }
    private EditText field(String hint,int type){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setTextSize(15);if(type!=0)e.setInputType(type);return e;}
    private void customersPage(){
        heading("Customer Management");card(button("＋  Add Customer",this::addCustomerDialog));searchBox=field("Search name or mobile",0);card(searchBox);
        searchBox.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){listCustomers(s.toString());}public void afterTextChanged(android.text.Editable e){}});
        listCustomers("");
    }
    private void listCustomers(String query){
        while(content.getChildCount()>2)content.removeViewAt(2);String q=query.toLowerCase(Locale.ROOT);
        for(int i=customers.length()-1;i>=0;i--){JSONObject o=customers.optJSONObject(i);if(o==null)continue;String n=o.optString("name"),p=o.optString("phone");if(n.toLowerCase(Locale.ROOT).contains(q)||p.contains(q))customerCard(o,i);}
    }
    private void customerCard(JSONObject o,int index){
        if(o==null)return;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.addView(text(o.optString("name"),16,navy,true));
        box.addView(text("☎ "+o.optString("phone")+"\nService: "+o.optString("service"),13,Color.DKGRAY,false));
        box.addView(text("Status: "+o.optString("status","Pending")+"    •    Fee: "+money(o.optDouble("fee",0)),13,blue,true));
        box.addView(button("Update Status",()->statusDialog(index)));card(box);
    }
    private void addCustomerDialog(){
        LinearLayout f=new LinearLayout(this);f.setPadding(12,4,12,4);f.setOrientation(LinearLayout.VERTICAL);
        EditText name=field("Customer name",0),phone=field("Mobile number",3),service=field("Service / application",0),fee=field("Service fee (₹)",8194);
        f.addView(name);f.addView(phone);f.addView(service);f.addView(fee);
        new AlertDialog.Builder(this).setTitle("New Customer").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            if(name.getText().toString().trim().isEmpty()){toast("Customer name is required");return;}
            try{JSONObject o=new JSONObject();o.put("name",name.getText().toString().trim());o.put("phone",phone.getText().toString().trim());o.put("service",service.getText().toString().trim());o.put("fee",number(fee.getText().toString()));o.put("status","Pending");o.put("date",today());customers.put(o);persist();render();toast("Customer saved");}catch(Exception e){toast("Could not save customer");}
        }).show();
    }
    private void statusDialog(int index){
        String[] options={"Pending","In Progress","Completed"};new AlertDialog.Builder(this).setTitle("Service Status").setItems(options,(d,w)->{try{customers.optJSONObject(index).put("status",options[w]);}catch(Exception e){}persist();render();toast("Status updated");}).show();
    }
    private void servicesPage(){
        heading("Service Tracking");int p=0,doing=0,done=0;for(int i=0;i<customers.length();i++){String s=customers.optJSONObject(i).optString("status","Pending");if("Completed".equals(s))done++;else if("In Progress".equals(s))doing++;else p++;}
        metric("Pending",String.valueOf(p));metric("In Progress",String.valueOf(doing));metric("Completed",String.valueOf(done));heading("All Service Records");
        for(int i=customers.length()-1;i>=0;i--)customerCard(customers.optJSONObject(i),i);if(customers.length()==0)card(text("Service records will appear here after adding customers.",14,Color.GRAY,false));
    }
    private void accountsPage(){
        heading("Income & Expenses");metric("Total Income",money(sum("Income",false)));metric("Total Expenses",money(sum("Expense",false)));metric("Balance",money(sum("Income",false)-sum("Expense",false)));
        card(button("＋  Add Income",()->transactionDialog("Income")));card(button("－  Add Expense",()->transactionDialog("Expense")));heading("Recent Transactions");
        for(int i=transactions.length()-1;i>=Math.max(0,transactions.length()-15);i--){JSONObject o=transactions.optJSONObject(i);if(o==null)continue;LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(text(o.optString("title")+"\n"+o.optString("date"),14,Color.DKGRAY,false),new LinearLayout.LayoutParams(0,-2,1));
            boolean income=o.optString("type").equals("Income");r.addView(text((income?"+ ":"- ")+money(o.optDouble("amount")),15,income?Color.rgb(20,130,70):Color.RED,true));card(r);}
        if(transactions.length()==0)card(text("No transactions recorded yet.",14,Color.GRAY,false));
    }
    private void transactionDialog(String type){
        LinearLayout f=new LinearLayout(this);f.setPadding(12,4,12,4);f.setOrientation(LinearLayout.VERTICAL);EditText title=field(type+" description",0),amount=field("Amount (₹)",8194);f.addView(title);f.addView(amount);
        new AlertDialog.Builder(this).setTitle("Add "+type).setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
            if(number(amount.getText().toString())<=0){toast("Enter a valid amount");return;}
            try{JSONObject o=new JSONObject();o.put("type",type);o.put("title",title.getText().toString().trim().isEmpty()?type:title.getText().toString().trim());o.put("amount",number(amount.getText().toString()));o.put("date",today());transactions.put(o);persist();render();toast(type+" saved");}catch(Exception e){toast("Could not save transaction");}
        }).show();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}