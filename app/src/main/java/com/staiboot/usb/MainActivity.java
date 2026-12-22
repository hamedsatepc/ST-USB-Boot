package com.staiboot.usb;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.hardware.usb.*;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK=10;
    private static final String PERMISSION="com.staiboot.usb.PERMISSION";
    private UsbManager usb;
    private LinearLayout root;
    private TextView imageLabel, deviceLabel, status;
    private Button pick, scan, write;
    private ProgressBar bar;
    private Uri image;
    private long size=-1;
    private String imageName="";
    private UsbDevice selected;
    private boolean busy;
    private final BroadcastReceiver receiver=new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            if(PERMISSION.equals(i.getAction())) {
                if(i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED,false)) confirm();
                else status.setText("USB permission denied");
            } else if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(i.getAction()) && !busy) {
                selected=null; deviceLabel.setText("USB disconnected"); refresh();
            }
        }
    };
    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    GradientDrawable bg(int color,int radius) { GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    TextView text(String s,int sp,int color) { TextView t=new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setPadding(0,dp(6),0,dp(6)); return t; }
    Button button(String s,int color) { Button b=new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setAllCaps(false); b.setBackground(bg(color,14)); return b; }
    void add(View v) { LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(12); root.addView(v,p); }
    void card(String title) { TextView t=text(title,14,0xffa8a9c5); t.setPadding(dp(16),dp(12),dp(16),dp(12)); t.setBackground(bg(0xff24243e,14)); add(t); }
    public void onCreate(Bundle state) {
        super.onCreate(state); usb=(UsbManager)getSystemService(USB_SERVICE);
        ScrollView scroll=new ScrollView(this); scroll.setBackgroundColor(0xff15152d);
        root=new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(20),dp(24),dp(20),dp(24)); scroll.addView(root); setContentView(scroll);
        add(text("ST  /  USB BOOT",28,0xff38e6b0));
        add(text("USB image writer • ST AI",16,0xffb5a5ff));
        card("01  /  Select image");
        imageLabel=text("No image selected",15,0xffeeeeff); add(imageLabel);
        pick=button("Choose ISO / IMG",0xff7655f5); add(pick);
        card("02  /  USB drive");
        deviceLabel=text("Connect a USB drive using OTG",15,0xffeeeeff); add(deviceLabel);
        scan=button("Scan USB devices",0xff7655f5); add(scan);
        card("03  /  Write image");
        add(text("WARNING: Writing erases existing data on the selected drive. Back up first. Only hybrid/raw bootable images are supported.",14,0xffffbf69));
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); bar.setMax(100); add(bar);
        status=text("Ready",14,0xffb5a5ff); add(status);
        write=button("Write & verify",0xff16866c); add(write);
        pick.setOnClickListener(v->{ Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*"); startActivityForResult(i,PICK); });
        scan.setOnClickListener(v->scan());
        write.setOnClickListener(v->request());
        IntentFilter filter=new IntentFilter(PERMISSION); filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if(android.os.Build.VERSION.SDK_INT>=33) registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED); else registerReceiver(receiver,filter);
        if(state!=null) { image=state.getParcelable("image"); if(image!=null) describe(image); }
        refresh();
    }
    void refresh() { pick.setEnabled(!busy); scan.setEnabled(!busy); write.setEnabled(!busy && image!=null && size>0 && selected!=null); }
    protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); if(image!=null) b.putParcelable("image",image); }
    protected void onActivityResult(int req,int result,Intent data) {
        super.onActivityResult(req,result,data);
        if(req==PICK && result==RESULT_OK && data!=null && data.getData()!=null) {
            image=data.getData(); describe(image); refresh();
        }
    }
    void describe(Uri u) {
        size=-1; imageName="Image";
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)) {
            if(c!=null && c.moveToFirst()) { imageName=c.getString(0); if(!c.isNull(1)) size=c.getLong(1); }
        } catch(Exception ignored) {}
        imageLabel.setText(imageName+"  •  "+(size>0?String.format(Locale.US,"%.1f MB",size/1048576.0):"Unknown size"));
        if(size<=0) status.setText("Cannot determine image size; choose another file.");
    }
    boolean storage(UsbDevice d) {
        for(int i=0;i<d.getInterfaceCount();i++) if(d.getInterface(i).getInterfaceClass()==8 && d.getInterface(i).getInterfaceSubclass()==6 && d.getInterface(i).getInterfaceProtocol()==0x50) return true;
        return false;
    }
    String name(UsbDevice d) { return "USB "+Integer.toHexString(d.getVendorId())+":"+Integer.toHexString(d.getProductId())+"  "+d.getDeviceName(); }
    void scan() {
        ArrayList<UsbDevice> list=new ArrayList<>();
        for(UsbDevice d:usb.getDeviceList().values()) if(storage(d)) list.add(d);
        selected=null; refresh();
        if(list.isEmpty()) { deviceLabel.setText("No compatible USB storage found"); return; }
        String[] names=new String[list.size()]; for(int i=0;i<names.length;i++) names[i]=name(list.get(i));
        new AlertDialog.Builder(this).setTitle("Select USB drive").setItems(names,(d,i)->{selected=list.get(i); deviceLabel.setText(name(selected)); refresh();}).setNegativeButton("Cancel",null).show();
    }
    void request() {
        if(selected==null || image==null || busy) return;
        if(!usb.getDeviceList().containsKey(selected.getDeviceName())) { selected=null; refresh(); status.setText("USB disconnected"); return; }
        if(usb.hasPermission(selected)) { confirm(); return; }
        Intent i=new Intent(PERMISSION).setPackage(getPackageName());
        PendingIntent p=PendingIntent.getBroadcast(this,0,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        usb.requestPermission(selected,p);
    }
    void confirm() {
        if(selected==null || image==null || busy) return;
        new AlertDialog.Builder(this).setTitle("Erase USB drive?")
        .setMessage("All data on "+name(selected)+" may be lost. Image: "+imageName+". Eject the drive in Android first. Do not disconnect during writing.")
        .setNegativeButton("Cancel",null).setPositiveButton("Erase and write",(d,w)->startWrite()).show();
    }
    void startWrite() {
        UsbDevice target=selected; Uri source=image; long length=size;
        busy=true; bar.setProgress(0); status.setText("Opening USB…"); refresh();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread(()->{
            String result;
            try(UsbWriter writer=new UsbWriter(usb,target)) {
                writer.write(getContentResolver(),source,length,(p,phase)->runOnUiThread(()->{bar.setProgress(p); status.setText(phase+" "+p+"%");}));
                result="Completed and verified. Safely eject USB.";
            } catch(Exception e) { result="Failed: "+e.getMessage()+". Drive may be incomplete."; }
            String message=result;
            runOnUiThread(()->{busy=false; status.setText(message); getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); refresh();});
        }).start();
    }
    public void onDestroy() { unregisterReceiver(receiver); super.onDestroy(); }
}
