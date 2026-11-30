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
import android.text.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.net.URL;
import java.net.HttpURLConnection;
import android.graphics.BitmapFactory;
import android.graphics.Bitmap;
import android.widget.ImageView;
import android.content.Intent;
import android.net.Uri;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import java.net.URLEncoder;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class MainActivity extends Activity {
    private final int navy=Color.rgb(15,28,55), blue=Color.rgb(74,105,255), pale=Color.rgb(243,246,252), ink=Color.rgb(35,45,67), green=Color.rgb(16,153,119);
    private LinearLayout root,content,nav;
    private String page="Dashboard";
    private String currentUser="Admin", currentRole="Admin";
    private boolean canEdit=true;
    private JSONArray customers,transactions;
    private EditText searchBox;
    private Spinner serviceFilter;
    private final String logoUrl="https://content.jdmagicbox.com/v2/comp/nawanshahr/i5/9999p1823.1823.260914130601.e4i5/catalogue/apna-seva-kendra-samundra-nawanshahr-pan-card-enrollment-services-cvzitksi7p-250.jpg";

    @Override public void onCreate(Bundle state){super.onCreate(state);loadData();if(!authenticateOrSetup())return;showApp();scheduleDailyReminder();if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},701);}
    private void loadData(){
        try{customers=new JSONArray(getPreferences(0).getString("customers","[]"));transactions=new JSONArray(getPreferences(0).getString("transactions","[]"));}
        catch(Exception e){customers=new JSONArray();transactions=new JSONArray();}
    }
    private void persist(){getPreferences(0).edit().putString("customers",customers.toString()).putString("transactions",transactions.toString()).apply();}
    private String hashPin(String pin,String salt){
        try{PBEKeySpec spec=new PBEKeySpec(pin.toCharArray(),salt.getBytes("UTF-8"),120000,256);byte[] b=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();StringBuilder out=new StringBuilder();for(byte x:b)out.append(String.format(Locale.US,"%02x",x));spec.clearPassword();return out.toString();}catch(Exception e){return "";}
    }
    private String newSalt(){byte[] b=new byte[16];new SecureRandom().nextBytes(b);StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02x",x));return s.toString();}
    private boolean authenticateOrSetup(){
        android.content.SharedPreferences p=getPreferences(0);
        boolean setup=p.getString("adminHash","").isEmpty();
        LinearLayout form=new LinearLayout(this);form.setPadding(dp(20),dp(12),dp(20),dp(4));form.setOrientation(LinearLayout.VERTICAL);
        EditText user=field(setup?"Admin email / ID":"Admin email or Staff username",0),pin=field(setup?"Create 6-digit Admin PIN":"PIN",129);pin.setSingleLine(true);form.addView(user);form.addView(pin);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(setup?"Set up Apna Seva Kendra Admin":"Apna Seva Kendra Login").setMessage(setup?"Create the owner account. This is a local device login, not Google sign-in.":"Sign in with your Admin ID or staff account.").setView(form).setCancelable(false).setPositiveButton(setup?"Create Admin":"Login",(d,w)->{
            String u=user.getText().toString().trim(),v=pin.getText().toString().trim();
            if(u.isEmpty()||v.length()<6){toast("Enter an ID and a PIN of at least 6 digits");authenticateOrSetup();return;}
            if(setup){String salt=newSalt();p.edit().putString("adminEmail",u).putString("adminSalt",salt).putString("adminHash",hashPin(v,salt)).apply();currentUser="Admin";currentRole="Admin";canEdit=true;showApp();scheduleDailyReminder();return;}
            boolean ok=false;
            if(u.equalsIgnoreCase(p.getString("adminEmail",""))&&hashPin(v,p.getString("adminSalt","")).equals(p.getString("adminHash",""))){currentUser="Admin";currentRole="Admin";canEdit=true;ok=true;}
            if(!ok){try{JSONArray staff=new JSONArray(p.getString("staff","[]"));for(int i=0;i<staff.length();i++){JSONObject a=staff.optJSONObject(i);if(a!=null&&a.optString("username").equalsIgnoreCase(u)&&a.optBoolean("active",true)&&hashPin(v,a.optString("salt")).equals(a.optString("pinHash"))){currentUser=a.optString("name",u);currentRole=a.optString("role","Operator");canEdit=!"Viewer".equals(currentRole);ok=true;break;}}}catch(Exception ignored){}}
            if(ok){showApp();scheduleDailyReminder();}else{toast("Login details incorrect");authenticateOrSetup();}
        }).setNegativeButton(setup?"Cancel":"Exit",(d,w)->finish());
        dialog.show();return false;
    }
    private void staffPage(){
        heading("Staff Access");subheading("Admin-controlled staff accounts and permissions");
        card(text("Signed in: "+currentUser+"  •  "+currentRole,13,blue,true));
        if(!"Admin".equals(currentRole)){card(text("Only the Admin can create or manage staff accounts.",13,Color.GRAY,false));return;}
        card(button("＋  Create Staff Account",()->addStaffDialog()));
        JSONArray staff;try{staff=new JSONArray(getPreferences(0).getString("staff","[]"));}catch(Exception e){staff=new JSONArray();}
        for(int i=0;i<staff.length();i++){JSONObject a=staff.optJSONObject(i);if(a==null)continue;final int index=i;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.addView(text(a.optString("name")+"  ·  "+a.optString("role"),15,navy,true));box.addView(text("Login: "+a.optString("username")+"  ·  "+(a.optBoolean("active",true)?"Active":"Disabled"),12,Color.GRAY,false));LinearLayout actions=new LinearLayout(this);actions.addView(smallButton(a.optBoolean("active",true)?"Disable":"Enable",()->toggleStaff(index)),new LinearLayout.LayoutParams(0,dp(42),1));actions.addView(smallButton("Delete",()->deleteStaff(index)),new LinearLayout.LayoutParams(0,dp(42),1));box.addView(actions);card(box);}
        card(button("Sign Out",()->{currentUser="";currentRole="";canEdit=false;authenticateOrSetup();}));
    }
    private void addStaffDialog(){
        LinearLayout f=new LinearLayout(this);f.setPadding(dp(10),dp(4),dp(10),dp(4));f.setOrientation(LinearLayout.VERTICAL);
        EditText name=field("Staff full name",0),username=field("Unique username",0),pin=field("Temporary PIN (6+ digits)",129);pin.setSingleLine(true);
        Spinner role=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Manager","Operator","Viewer"});role.setAdapter(ad);
        f.addView(name);f.addView(username);f.addView(pin);f.addView(text("Role / Permission",12,ink,true));f.addView(role);
        new AlertDialog.Builder(this).setTitle("Create Staff Account").setView(f).setNegativeButton("Cancel",null).setPositiveButton("Create",(d,w)->{
            String n=name.getText().toString().trim(),u=username.getText().toString().trim(),v=pin.getText().toString().trim();if(n.isEmpty()||u.isEmpty()||v.length()<6){toast("Fill all fields; PIN must be at least 6 digits");return;}
            try{JSONArray list=new JSONArray(getPreferences(0).getString("staff","[]"));for(int i=0;i<list.length();i++)if(u.equalsIgnoreCase(list.getJSONObject(i).optString("username"))){toast("Username already exists");return;}
                String salt=newSalt();JSONObject a=new JSONObject();a.put("name",n);a.put("username",u);a.put("salt",salt);a.put("pinHash",hashPin(v,salt));a.put("role",role.getSelectedItem().toString());a.put("active",true);list.put(a);getPreferences(0).edit().putString("staff",list.toString()).apply();render();toast("Staff account created");
            }catch(Exception e){toast("Could not create staff account");}
        }).show();
    }
    private void toggleStaff(int index){try{JSONArray a=new JSONArray(getPreferences(0).getString("staff","[]"));JSONObject o=a.optJSONObject(index);if(o!=null){o.put("active",!o.optBoolean("active",true));getPreferences(0).edit().putString("staff",a.toString()).apply();render();}}catch(Exception e){toast("Could not update account");}}
    private void deleteStaff(int index){new AlertDialog.Builder(this).setMessage("Delete this staff account?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{try{JSONArray a=new JSONArray(getPreferences(0).getString("staff","[]"));JSONArray b=new JSONArray();for(int i=0;i<a.length();i++)if(i!=index)b.put(a.get(i));getPreferences(0).edit().putString("staff",b.toString()).apply();render();}catch(Exception e){toast("Could not delete account");}}).show();}

    private String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.getDefault()).format(new Date());}
    private String money(double n){return "₹"+String.format(Locale.getDefault(),"%.0f",n);}
    private double number(String s){try{return Double.parseDouble(s.trim());}catch(Exception e){return 0;}}
    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);v.setPadding(2,4,2,4);return v;}
    private void showApp(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.rgb(246,248,253));
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);header.setPadding(dp(20),dp(18),dp(20),dp(20));
        GradientDrawable grad=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.rgb(9,20,45),Color.rgb(31,55,112),Color.rgb(63,91,210)});grad.setCornerRadii(new float[]{0,0,0,0,dp(28),dp(28),dp(28),dp(28)});header.setBackground(grad);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);ImageView logo=new ImageView(this);logo.setBackground(shape(Color.WHITE,16));logo.setPadding(dp(5),dp(5),dp(5),dp(5));top.addView(logo,new LinearLayout.LayoutParams(dp(52),dp(52)));
        LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.VERTICAL);brand.setPadding(dp(12),0,0,0);brand.addView(text("APNA SEVA KENDRA",17,Color.WHITE,true));brand.addView(text("MAJARI  ·  BUSINESS SUITE",10,Color.rgb(207,220,255),true));top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView badge=text("●  LIVE",10,Color.rgb(183,255,220),true);badge.setBackground(shape(Color.argb(45,255,255,255),30));badge.setPadding(dp(10),dp(7),dp(10),dp(7));top.addView(badge);header.addView(top);
        LinearLayout welcome=new LinearLayout(this);welcome.setOrientation(LinearLayout.VERTICAL);welcome.setPadding(0,dp(22),0,0);welcome.addView(text("Your business, at a glance",21,Color.WHITE,true));welcome.addView(text(new SimpleDateFormat("EEEE, dd MMMM yyyy",Locale.getDefault()).format(new Date()),12,Color.rgb(213,223,255),false));header.addView(welcome);
        root.addView(header);loadLogo(logo);ScrollView sc=new ScrollView(this);sc.setFillViewport(true);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(18),dp(18),dp(18),dp(24));sc.addView(content);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);nav.setPadding(dp(8),dp(8),dp(8),dp(8));nav.setBackgroundColor(Color.WHITE);root.addView(nav);setContentView(root);render();
    }
    private void loadLogo(ImageView target){
        new Thread(()->{try{HttpURLConnection c=(HttpURLConnection)new URL(logoUrl).openConnection();c.setConnectTimeout(7000);c.setReadTimeout(7000);c.setDoInput(true);c.connect();Bitmap b=BitmapFactory.decodeStream(c.getInputStream());c.disconnect();if(b!=null)runOnUiThread(()->target.setImageBitmap(b));}catch(Exception ignored){runOnUiThread(()->{target.setImageResource(android.R.drawable.ic_menu_gallery);target.setBackground(shape(Color.WHITE,14));});}}).start();
        target.setImageDrawable(null);
    }
    private void render(){
        content.removeAllViews();nav.removeAllViews();String[] tabs={"Dashboard","Customers","Pending","Reports","Accounts","Staff"};String[] icons={"⌂","♙","◷","▥","₹","♙"};
        for(int i=0;i<tabs.length;i++){final String t=tabs[i];boolean selected=page.equals(t);LinearLayout item=new LinearLayout(this);item.setGravity(Gravity.CENTER);item.setOrientation(LinearLayout.VERTICAL);item.setPadding(dp(3),dp(5),dp(3),dp(5));if(selected)item.setBackground(shape(Color.rgb(235,240,255),14));item.addView(text(icons[i],20,selected?blue:Color.rgb(130,139,158),true));item.addView(text(t,9,selected?blue:Color.rgb(130,139,158),true));item.setOnClickListener(v->{page=t;render();});LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,dp(56),1);np.setMargins(dp(2),0,dp(2),0);nav.addView(item,np);}
        if(page.equals("Dashboard"))dashboard();else if(page.equals("Customers"))customersPage();else if(page.equals("Pending"))pendingPage();else if(page.equals("Reports"))reportsPage();else if(page.equals("Services"))servicesPage();else if(page.equals("Staff"))staffPage();else accountsPage();
    }
    private void heading(String s){TextView t=text(s,19,Color.rgb(20,32,60),true);t.setPadding(2,dp(8),2,dp(10));content.addView(t);}
    private void subheading(String s){content.addView(text(s,13,Color.GRAY,false));}
    private void card(View v){LinearLayout w=new LinearLayout(this);w.setOrientation(LinearLayout.VERTICAL);w.setPadding(dp(16),dp(14),dp(16),dp(14));GradientDrawable bg=shape(Color.WHITE,20);bg.setStroke(dp(1),Color.rgb(232,236,245));w.setBackground(bg);w.setElevation(dp(3));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);content.addView(w,p);w.addView(v);}
    private Button button(String s,Runnable action){Button b=new Button(this);b.setText(s);b.setTextSize(14);b.setTypeface(null,Typeface.BOLD);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setPadding(dp(14),dp(8),dp(14),dp(8));GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{Color.rgb(43,75,190),Color.rgb(81,107,245)});g.setCornerRadius(dp(15));b.setBackground(g);b.setElevation(dp(2));b.setOnClickListener(v->{if(!canEdit){toast("Your account has view-only access");return;}action.run();});return b;}
    private Button smallButton(String s,Runnable action){Button b=button(s,action);b.setTextSize(11);return b;}
    private double sum(String type,boolean onlyToday){double n=0;for(int i=0;i<transactions.length();i++){JSONObject o=transactions.optJSONObject(i);if(o!=null&&type.equals(o.optString("type"))&&(!onlyToday||today().equals(o.optString("date"))))n+=o.optDouble("amount",0);}return n;}
    private int pendingCount(){int n=0;for(int i=0;i<customers.length();i++){JSONObject o=customers.optJSONObject(i);if(o!=null&&!"Completed".equals(o.optString("status","Pending")))n++;}return n;}
    private void metric(String label,String value,int accent){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(2),dp(2),dp(2),dp(2));LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.VERTICAL);left.addView(text(label,12,Color.rgb(112,122,145),true));left.addView(text(value,24,Color.rgb(22,34,62),true));r.addView(left,new LinearLayout.LayoutParams(0,-2,1));TextView dot=text("●",20,accent,true);dot.setBackground(shape(Color.rgb(244,247,255),30));dot.setGravity(Gravity.CENTER);dot.setWidth(dp(42));dot.setHeight(dp(42));r.addView(dot);card(r);}
    private void dashboard(){
        heading("Dashboard");subheading("A quick snapshot of Apna Seva Kendra");LinearLayout hero=new LinearLayout(this);hero.setOrientation(LinearLayout.VERTICAL);hero.setPadding(dp(18),dp(18),dp(18),dp(18));GradientDrawable hg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.rgb(24,43,91),Color.rgb(57,82,190)});hg.setCornerRadius(dp(22));hero.setBackground(hg);
        hero.addView(text("TODAY'S COLLECTION",10,Color.rgb(204,218,255),true));hero.addView(text(money(sum("Income",true)),30,Color.WHITE,true));hero.addView(text("Keep your service desk moving smoothly.",12,Color.rgb(220,229,255),false));LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.bottomMargin=dp(16);content.addView(hero,hp);
        heading("Business overview");metric("Total customers",String.valueOf(customers.length()),blue);metric("Pending services",String.valueOf(pendingCount()),Color.rgb(225,143,28));metric("Today's income",money(sum("Income",true)),green);metric("Available balance",money(sum("Income",false)-sum("Expense",false)),navy);
        heading("Quick actions");LinearLayout quick=new LinearLayout(this);quick.setOrientation(LinearLayout.VERTICAL);quick.addView(button("＋   Add new customer",()->{page="Customers";render();addCustomerDialog(-1);}));LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(-1,-2);qp.bottomMargin=dp(9);content.addView(quick,qp);card(button("＋   Record income / expense",()->{page="Accounts";render();}));
        heading("Recent customers");int start=Math.max(0,customers.length()-3);for(int i=customers.length()-1;i>=start;i--)customerCard(customers.optJSONObject(i),i);if(customers.length()==0)card(text("Your customer records will appear here.",14,Color.GRAY,false));
    }
    private EditText field(String hint,int type){EditText e=new EditText(this);e.setSingleLine(false);e.setHint(hint);e.setTextSize(14);e.setPadding(dp(10),dp(7),dp(10),dp(7));e.setBackground(shape(pale,10));if(type!=0)e.setInputType(type);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);e.setLayoutParams(p);return e;}
    private void customersPage(){
        heading("Customers");subheading(customers.length()+" saved customer records");
        card(button("＋   Add Customer",()->addCustomerDialog(-1)));
        searchBox=field("Search by name or mobile",0);card(searchBox);
        serviceFilter=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,serviceOptions());serviceFilter.setAdapter(adapter);card(serviceFilter);
        Runnable filter=()->listCustomers(searchBox.getText().toString(),serviceFilter.getSelectedItem()==null?"All Services":serviceFilter.getSelectedItem().toString());
        searchBox.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){filter.run();}public void afterTextChanged(Editable e){}});
        serviceFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){filter.run();}public void onNothingSelected(AdapterView<?> a){}});
        listCustomers("","All Services");
    }
    private String[] serviceOptions(){java.util.LinkedHashSet<String> s=new java.util.LinkedHashSet<>();s.add("All Services");for(int i=0;i<customers.length();i++){JSONObject o=customers.optJSONObject(i);if(o!=null&&!o.optString("service").trim().isEmpty())s.add(o.optString("service"));}return s.toArray(new String[0]);}
    private void listCustomers(String query,String service){
        int fixed=4;while(content.getChildCount()>5)content.removeViewAt(5);String q=query.toLowerCase(Locale.ROOT);int shown=0;
        for(int i=customers.length()-1;i>=0;i--){JSONObject o=customers.optJSONObject(i);if(o==null)continue;String n=o.optString("name"),p=o.optString("phone");boolean match=(n.toLowerCase(Locale.ROOT).contains(q)||p.contains(q))&&(service.equals("All Services")||service.equals(o.optString("service")));if(match){customerCard(o,i);shown++;}}
        if(shown==0)card(text("No matching customers found.",14,Color.GRAY,false));
    }
    private void customerCard(JSONObject o,int index){
        if(o==null)return;LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.addView(text(o.optString("name","Customer"),16,navy,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView status=text(o.optString("status","Pending"),10,blue,true);status.setBackground(shape(Color.rgb(231,240,255),20));status.setPadding(dp(9),dp(5),dp(9),dp(5));top.addView(status);box.addView(top);
        box.addView(text("☎  "+o.optString("phone")+"     •     "+o.optString("service"),12,ink,false));
        if(!o.optString("address").isEmpty())box.addView(text("⌖  "+o.optString("address"),12,Color.GRAY,false));
        if(!o.optString("dob").isEmpty())box.addView(text("DOB: "+o.optString("dob"),12,Color.GRAY,false));
        box.addView(text("Service Fee: "+money(o.optDouble("fee",0))+"   •   Due: "+money(o.optDouble("due",0)),12,blue,true));
        if(o.optDouble("due",0)>0 && !o.optString("phone").isEmpty())box.addView(smallButton("WhatsApp Payment Reminder",()->whatsapp(o,"payment")));
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(smallButton("Edit Details",()->addCustomerDialog(index)),new LinearLayout.LayoutParams(0,dp(43),1));
        actions.addView(smallButton("Update Status",()->statusDialog(index)),new LinearLayout.LayoutParams(0,dp(43),1));box.addView(actions);card(box);
    }
    private void addCustomerDialog(int index){
        JSONObject old=index>=0?customers.optJSONObject(index):null;
        LinearLayout f=new LinearLayout(this);f.setPadding(dp(8),dp(4),dp(8),dp(4));f.setOrientation(LinearLayout.VERTICAL);ScrollView scroll=new ScrollView(this);scroll.addView(f);
        EditText name=field("Customer full name",0),phone=field("Mobile number",3),address=field("Full address",0),dob=field("Date of Birth (DD-MM-YYYY)",0),service=field("Service / application name",0),fee=field("Service fee (₹)",8194),due=field("Payment remaining (₹)",8194),dueDate=field("Work due date (DD-MM-YYYY)",0);
        f.addView(name);f.addView(phone);f.addView(address);f.addView(dob);f.addView(service);f.addView(fee);f.addView(due);f.addView(dueDate);
        if(old!=null){name.setText(old.optString("name"));phone.setText(old.optString("phone"));address.setText(old.optString("address"));dob.setText(old.optString("dob"));service.setText(old.optString("service"));fee.setText(String.valueOf(old.optDouble("fee",0)));due.setText(String.valueOf(old.optDouble("due",0)));dueDate.setText(old.optString("dueDate"));}
        new AlertDialog.Builder(this).setTitle(old==null?"Add Customer":"Edit Customer Details").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save", (d,w)->{
            if(name.getText().toString().trim().isEmpty()){toast("Customer name is required");return;}
            try{JSONObject o=old==null?new JSONObject():old;o.put("name",name.getText().toString().trim());o.put("phone",phone.getText().toString().trim());o.put("address",address.getText().toString().trim());o.put("dob",dob.getText().toString().trim());o.put("service",service.getText().toString().trim());o.put("fee",number(fee.getText().toString()));o.put("due",number(due.getText().toString()));o.put("dueDate",dueDate.getText().toString().trim());if(old==null){o.put("status","Pending");o.put("date",today());customers.put(o);}persist();render();toast(old==null?"Customer saved":"Customer updated");}catch(Exception e){toast("Could not save customer");}
        }).show();
    }
    private void statusDialog(int index){String[] options={"Pending","In Progress","Completed"};new AlertDialog.Builder(this).setTitle("Service Status").setItems(options,(d,w)->{try{JSONObject o=customers.optJSONObject(index);o.put("status",options[w]);persist();render();toast("Status updated");if("Completed".equals(options[w])&&!o.optString("phone").isEmpty())new AlertDialog.Builder(this).setMessage("Work marked completed. Send a WhatsApp update to the customer?").setNegativeButton("Later",null).setPositiveButton("Open WhatsApp",(dd,ww)->whatsapp(o,"status")).show();}catch(Exception e){toast("Could not update status");}}).show();}
    private void servicesPage(){
        heading("Service Tracking");subheading("Filter records by service and progress");
        metric("Pending",String.valueOf(countStatus("Pending")),Color.rgb(220,140,20));metric("In Progress",String.valueOf(countStatus("In Progress")),blue);metric("Completed",String.valueOf(countStatus("Completed")),green);
        Spinner sp=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,serviceOptions());sp.setAdapter(ad);card(sp);
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);content.addView(list);
        Runnable update=()->{list.removeAllViews();String selected=sp.getSelectedItem()==null?"All Services":sp.getSelectedItem().toString();for(int i=customers.length()-1;i>=0;i--){JSONObject o=customers.optJSONObject(i);if(o!=null&&(selected.equals("All Services")||selected.equals(o.optString("service")))){View v=buildCustomerCard(o,i);list.addView(v);}}};
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){update.run();}public void onNothingSelected(AdapterView<?> a){}});update.run();
    }
    private int countStatus(String s){int n=0;for(int i=0;i<customers.length();i++){JSONObject o=customers.optJSONObject(i);if(o!=null&&s.equals(o.optString("status","Pending")))n++;}return n;}
    private View buildCustomerCard(JSONObject o,int index){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(12),dp(8),dp(12),dp(8));box.setBackground(shape(Color.WHITE,15));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(9);box.setLayoutParams(p);box.addView(text(o.optString("name"),15,navy,true));box.addView(text(o.optString("service")+"  •  "+o.optString("status","Pending"),12,blue,false));if(o.optDouble("due",0)>0)box.addView(text("Payment due: "+money(o.optDouble("due",0)),12,Color.RED,true));LinearLayout actions=new LinearLayout(this);actions.addView(smallButton("Update Status",()->statusDialog(index)),new LinearLayout.LayoutParams(0,dp(42),1));if(!o.optString("phone").isEmpty())actions.addView(smallButton("WhatsApp",()->whatsapp(o,"status")),new LinearLayout.LayoutParams(0,dp(42),1));box.addView(actions);return box;}
    private void accountsPage(){
        heading("Accounts & Finance");metric("Total Income",money(sum("Income",false)),green);metric("Total Expenses",money(sum("Expense",false)),Color.RED);metric("Net Balance",money(sum("Income",false)-sum("Expense",false)),navy);
        card(button("＋   Add Income",()->transactionDialog("Income")));card(button("－   Add Expense",()->transactionDialog("Expense")));heading("Recent Transactions");
        for(int i=transactions.length()-1;i>=Math.max(0,transactions.length()-15);i--){JSONObject o=transactions.optJSONObject(i);if(o==null)continue;LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.addView(text(o.optString("title")+"\n"+o.optString("date"),13,ink,false),new LinearLayout.LayoutParams(0,-2,1));boolean income=o.optString("type").equals("Income");r.addView(text((income?"+ ":"- ")+money(o.optDouble("amount")),15,income?green:Color.RED,true));card(r);}
        if(transactions.length()==0)card(text("No transactions recorded yet.",14,Color.GRAY,false));
    }
    private void transactionDialog(String type){
        LinearLayout f=new LinearLayout(this);f.setPadding(dp(10),dp(4),dp(10),dp(4));f.setOrientation(LinearLayout.VERTICAL);EditText title=field(type+" description",0),amount=field("Amount (₹)",8194);f.addView(title);f.addView(amount);
        new AlertDialog.Builder(this).setTitle("Add "+type).setView(f).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{if(number(amount.getText().toString())<=0){toast("Enter a valid amount");return;}try{JSONObject o=new JSONObject();o.put("type",type);o.put("title",title.getText().toString().trim().isEmpty()?type:title.getText().toString().trim());o.put("amount",number(amount.getText().toString()));o.put("date",today());transactions.put(o);persist();render();toast(type+" saved");}catch(Exception e){toast("Could not save transaction");}}).show();
    }

    private void scheduleDailyReminder(){
        try{AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE);Intent i=new Intent(this,PendingReminderReceiver.class);PendingIntent pi=PendingIntent.getBroadcast(this,9001,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);java.util.Calendar c=java.util.Calendar.getInstance();c.set(java.util.Calendar.HOUR_OF_DAY,9);c.set(java.util.Calendar.MINUTE,0);c.set(java.util.Calendar.SECOND,0);if(c.getTimeInMillis()<=System.currentTimeMillis())c.add(java.util.Calendar.DAY_OF_YEAR,1);am.setInexactRepeating(AlarmManager.RTC_WAKEUP,c.getTimeInMillis(),AlarmManager.INTERVAL_DAY,pi);}catch(Exception ignored){}
    }
    private void whatsapp(JSONObject customer,String mode){
        try{
            String phone=customer.optString("phone").replaceAll("[^0-9]","");
            if(phone.length()==10)phone="91"+phone;
            String name=customer.optString("name","Customer");
            String msg=mode.equals("payment")
                ?"ਸਤ ਸ੍ਰੀ ਅਕਾਲ "+name+" ਜੀ, Apna Seva Kendra ਵੱਲੋਂ ਯਾਦ ਦਿਵਾਉਣਾ ਹੈ ਕਿ ਤੁਹਾਡੀ ਬਕਾਇਆ ਰਕਮ "+money(customer.optDouble("due",0))+" ਹੈ। ਕਿਰਪਾ ਕਰਕੇ ਭੁਗਤਾਨ ਕਰ ਦਿਓ। ਧੰਨਵਾਦ।"
                :"ਸਤ ਸ੍ਰੀ ਅਕਾਲ "+name+" ਜੀ, ਤੁਹਾਡਾ "+customer.optString("service")+" ਦਾ ਕੰਮ Apna Seva Kendra ਵਿਖੇ ਪੂਰਾ ਹੋ ਗਿਆ ਹੈ। ਧੰਨਵਾਦ।";
            Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/"+phone+"?text="+URLEncoder.encode(msg,"UTF-8")));
            startActivity(i);
        }catch(Exception e){toast("WhatsApp could not be opened");}
    }
    private void pendingPage(){
        heading("Pending Work");subheading("Follow up on unfinished jobs and outstanding payments");
        metric("Open Jobs",String.valueOf(pendingCount()),Color.rgb(225,143,28));
        int dueCount=0;double dueTotal=0;
        for(int i=0;i<customers.length();i++){JSONObject o=customers.optJSONObject(i);if(o!=null&&o.optDouble("due",0)>0){dueCount++;dueTotal+=o.optDouble("due",0);}}
        metric("Customers with dues",String.valueOf(dueCount),Color.RED);metric("Total payment due",money(dueTotal),Color.RED);
        for(int i=customers.length()-1;i>=0;i--){JSONObject o=customers.optJSONObject(i);if(o==null)continue;
            boolean open=!"Completed".equals(o.optString("status","Pending"));boolean hasDue=o.optDouble("due",0)>0;
            if(open||hasDue){final int idx=i;LinearLayout b=new LinearLayout(this);b.setOrientation(LinearLayout.VERTICAL);b.addView(text(o.optString("name"),16,navy,true));b.addView(text(o.optString("service")+" • "+o.optString("status","Pending"),12,blue,false));if(hasDue)b.addView(text("Payment due: "+money(o.optDouble("due",0)),13,Color.RED,true));if(!o.optString("dueDate").isEmpty())b.addView(text("Follow-up date: "+o.optString("dueDate"),12,Color.GRAY,false));LinearLayout a=new LinearLayout(this);a.addView(smallButton("Edit",()->addCustomerDialog(idx)),new LinearLayout.LayoutParams(0,dp(42),1));if(!o.optString("phone").isEmpty())a.addView(smallButton("WhatsApp",()->whatsapp(o,hasDue?"payment":"status")),new LinearLayout.LayoutParams(0,dp(42),1));b.addView(a);card(b);}
        }
    }
    private void reportsPage(){
        heading("Business Reports");subheading("Your business performance at a glance");
        metric("Total customers",String.valueOf(customers.length()),blue);
        metric("Completed jobs",String.valueOf(countStatus("Completed")),green);
        metric("Pending jobs",String.valueOf(pendingCount()),Color.rgb(225,143,28));
        metric("Total income",money(sum("Income",false)),green);
        metric("Total expenses",money(sum("Expense",false)),Color.RED);
        metric("Net balance",money(sum("Income",false)-sum("Expense",false)),navy);
        heading("Service-wise customers");
        java.util.LinkedHashMap<String,Integer> counts=new java.util.LinkedHashMap<>();
        for(int i=0;i<customers.length();i++){JSONObject o=customers.optJSONObject(i);if(o!=null){String k=o.optString("service","Other");counts.put(k,counts.containsKey(k)?counts.get(k)+1:1);}}
        if(counts.isEmpty())card(text("No customer data available for reports yet.",13,Color.GRAY,false));
        for(String k:counts.keySet())card(text(k+"     "+counts.get(k)+" customers",14,ink,true));
        card(button("Refresh Report",()->render()));
    }

    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}