package com.example.homecontrol;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int REQUEST_BT = 42;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private BluetoothAdapter bluetooth;
    private BluetoothSocket socket;
    private OutputStream output;
    private volatile boolean reading = false;
    private Thread readerThread;

    private TextView connectionText, temperatureText, doorText, alarmText, lampState, plugState, historyText;
    private Spinner deviceSpinner;
    private EditText limitInput;
    private Button lampButton, plugButton;
    private boolean lampOn = false, plugOn = false;
    private final List<BluetoothDevice> devices = new ArrayList<>();
    private final List<String> doorHistory = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("yyyy-MM-dd  HH:mm:ss", Locale.getDefault());

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(16, 26, 43));
        getWindow().setNavigationBarColor(Color.rgb(16, 26, 43));
        bluetooth = BluetoothAdapter.getDefaultAdapter();
        buildScreen();
        restoreHistory();
        refreshHistory();
        requestBluetoothPermissions();
    }

    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void pad(View v, int all) { v.setPadding(dp(all), dp(all), dp(all), dp(all)); }
    private LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h)); }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(Color.rgb(245,247,251));
        LinearLayout page = column(); page.setPadding(dp(18), dp(18), dp(18), dp(28)); scroll.addView(page);

        LinearLayout header = column(); header.setPadding(dp(20), dp(22), dp(20), dp(20)); header.setBackground(bg(Color.rgb(16,26,43), 22));
        TextView eyebrow = text("SMART HOME  •  CSE322", 11, Color.rgb(126,218,207), true);
        TextView title = text("Home Control", 27, Color.WHITE, true); title.setPadding(0, dp(6), 0, dp(5));
        connectionText = text("●  Not connected", 13, Color.rgb(255,190,100), true);
        header.addView(eyebrow); header.addView(title); header.addView(connectionText);
        page.addView(header, lp(-1, -2));

        TextView btLabel = text("BLUETOOTH DEVICE", 11, Color.rgb(93,105,125), true); btLabel.setPadding(dp(2), dp(18), 0, dp(7)); page.addView(btLabel);
        LinearLayout connectRow = row();
        deviceSpinner = new Spinner(this); deviceSpinner.setBackground(bg(Color.WHITE, 12));
        connectRow.addView(deviceSpinner, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button refresh = smallButton("Refresh"); refresh.setOnClickListener(v -> loadPairedDevices());
        Button connect = smallButton("Connect"); connect.setOnClickListener(v -> connectSelected());
        connectRow.addView(refresh, lp(82, 48)); connectRow.addView(connect, lp(88, 48));
        page.addView(connectRow);

        TextView section = text("APPLIANCES", 12, Color.rgb(93,105,125), true); section.setPadding(dp(2), dp(22), 0, dp(9)); page.addView(section);
        LinearLayout appliances = row();
        LinearLayout lampCard = applianceCard("LIGHTING", "Lamp", "Control the room lamp", true);
        LinearLayout plugCard = applianceCard("POWER", "Power plug", "Control socket power", false);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(155), 1); half.setMargins(0,0,dp(7),0);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, dp(155), 1); half2.setMargins(dp(7),0,0,0);
        appliances.addView(lampCard, half); appliances.addView(plugCard, half2); page.addView(appliances);

        TextView monitor = text("LIVE MONITORING", 12, Color.rgb(93,105,125), true); monitor.setPadding(dp(2), dp(22), 0, dp(9)); page.addView(monitor);
        LinearLayout live = column(); live.setPadding(dp(17), dp(16), dp(17), dp(16)); live.setBackground(bg(Color.WHITE, 18));
        TextView tempLabel = text("ROOM TEMPERATURE", 11, Color.rgb(111,123,142), true);
        temperatureText = text("--.- °C", 34, Color.rgb(24,39,61), true); temperatureText.setPadding(0, dp(5), 0, dp(10));
        alarmText = text("Temperature is normal", 13, Color.rgb(35,145,119), true);
        live.addView(tempLabel); live.addView(temperatureText); live.addView(alarmText);
        View line = new View(this); line.setBackgroundColor(Color.rgb(235,238,243)); LinearLayout.LayoutParams lineLp = lp(-1,1); lineLp.setMargins(0,dp(14),0,dp(12)); live.addView(line,lineLp);
        LinearLayout doorRow = row(); doorRow.addView(text("Front door", 15, Color.rgb(45,57,76), true), new LinearLayout.LayoutParams(0,-2,1));
        doorText = text("UNKNOWN", 13, Color.rgb(111,123,142), true); doorRow.addView(doorText); live.addView(doorRow);
        page.addView(live, lp(-1,-2));

        TextView limitLabel = text("TEMPERATURE LIMIT (°C)", 11, Color.rgb(93,105,125), true); limitLabel.setPadding(dp(2),dp(20),0,dp(7)); page.addView(limitLabel);
        LinearLayout limitRow = row(); limitInput = new EditText(this); limitInput.setSingleLine(true); limitInput.setText("30"); limitInput.setInputType(2); limitInput.setTextSize(16); limitInput.setPadding(dp(14),0,dp(14),0); limitInput.setBackground(bg(Color.WHITE,12));
        limitRow.addView(limitInput,new LinearLayout.LayoutParams(0,dp(48),1)); Button setLimit=smallButton("Set limit"); setLimit.setOnClickListener(v->sendLimit()); limitRow.addView(setLimit,lp(108,48)); page.addView(limitRow);

        TextView historyLabel=text("DOOR ACTIVITY",12,Color.rgb(93,105,125),true); historyLabel.setPadding(dp(2),dp(22),0,dp(9)); page.addView(historyLabel);
        LinearLayout historyCard=column(); historyCard.setPadding(dp(16),dp(14),dp(16),dp(14)); historyCard.setBackground(bg(Color.WHITE,18));
        TextView historyHint=text("Opening and closing times are saved on this phone.",12,Color.rgb(111,123,142),false); historyCard.addView(historyHint);
        historyText=text("No door events recorded yet.",13,Color.rgb(45,57,76),false); historyText.setPadding(0,dp(10),0,0); historyCard.addView(historyText); page.addView(historyCard,lp(-1,-2));

        Button status=smallButton("Request board status"); status.setOnClickListener(v->send("STATUS?")); LinearLayout.LayoutParams statusLp=lp(-1,48); statusLp.setMargins(0,dp(18),0,0); page.addView(status,statusLp);
        setContentView(scroll);
    }

    private LinearLayout applianceCard(String tag, String name, String subtitle, boolean lamp) {
        LinearLayout card=column(); card.setPadding(dp(15),dp(14),dp(15),dp(13)); card.setBackground(bg(Color.WHITE,18));
        card.addView(text(tag,10,Color.rgb(111,123,142),true)); card.addView(text(name,18,Color.rgb(24,39,61),true));
        TextView sub=text(subtitle,11,Color.rgb(111,123,142),false); sub.setPadding(0,dp(3),0,dp(8)); card.addView(sub);
        TextView state=text("OFF",12,Color.rgb(111,123,142),true); card.addView(state);
        Button toggle=smallButton("Turn ON"); toggle.setOnClickListener(v->{ if(lamp){lampOn=!lampOn; lampState=state; updateAppliance(lampOn,lampButton,"LAMP",lampState);}else{plugOn=!plugOn;plugState=state;updateAppliance(plugOn,plugButton,"PLUG",plugState);} });
        card.addView(toggle,lp(-1,37)); if(lamp){lampState=state;lampButton=toggle;}else{plugState=state;plugButton=toggle;}
        return card;
    }
    private void updateAppliance(boolean on, Button button, String command, TextView state) {
        state.setText(on?"ON":"OFF"); state.setTextColor(on?Color.rgb(35,145,119):Color.rgb(111,123,142));
        button.setText(on?"Turn OFF":"Turn ON"); send(command+":"+(on?"1":"0"));
    }
    private Button smallButton(String label) { Button b=new Button(this); b.setText(label); b.setTextSize(11); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setBackground(bg(Color.rgb(35,91,119),12)); b.setPadding(dp(5),0,dp(5),0); return b; }

    private void requestBluetoothPermissions() {
        if(Build.VERSION.SDK_INT>=31) {
            List<String> needed=new ArrayList<>();
            if(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.BLUETOOTH_CONNECT);
            if(!needed.isEmpty()) requestPermissions(needed.toArray(new String[0]),REQUEST_BT); else loadPairedDevices();
        } else loadPairedDevices();
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==REQUEST_BT){boolean ok=true;for(int r:grantResults)if(r!=PackageManager.PERMISSION_GRANTED)ok=false;if(ok)loadPairedDevices();else toast("Bluetooth permissions are required to connect to HC-05.");}}

    private void loadPairedDevices() {
        if(bluetooth==null){toast("This phone does not support Bluetooth.");return;}
        try {
            if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){requestBluetoothPermissions();return;}
            if(!bluetooth.isEnabled()){toast("Please turn on Bluetooth, then tap Refresh.");return;}
            Set<BluetoothDevice> paired=bluetooth.getBondedDevices(); devices.clear(); List<String> names=new ArrayList<>();
            for(BluetoothDevice d:paired){devices.add(d);String n=d.getName();names.add((n==null?"Bluetooth device":n)+"  •  "+d.getAddress());}
            if(names.isEmpty())names.add("No paired devices — pair HC-05 in phone settings first");
            deviceSpinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
        } catch(SecurityException e){toast("Bluetooth permission was not granted.");}
    }
    private void connectSelected() {
        if(devices.isEmpty()){toast("Pair the HC-05 in Android Bluetooth settings, then Refresh.");return;}
        final BluetoothDevice device=devices.get(deviceSpinner.getSelectedItemPosition());
        connectionText.setText("●  Connecting to "+(device.getName()==null?"HC-05":device.getName()));
        new Thread(()->{
            try {
                if(socket!=null)try{socket.close();}catch(Exception ignored){}
                BluetoothSocket s=device.createRfcommSocketToServiceRecord(SPP_UUID); s.connect();
                socket=s; output=s.getOutputStream(); reading=true;
                ui.post(()->{connectionText.setText("●  Connected to HC-05");connectionText.setTextColor(Color.rgb(126,218,207));toast("Bluetooth connected.");send("STATUS?");});
                readerThread= new Thread(()->readLoop(s)); readerThread.start();
            } catch(Exception e){reading=false;ui.post(()->{connectionText.setText("●  Connection failed");connectionText.setTextColor(Color.rgb(255,150,130));toast("Could not connect. Check HC-05 pairing and power.");});}
        }).start();
    }
    private void readLoop(BluetoothSocket s) {
        try {
            BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)); String line;
            while(reading && (line=in.readLine())!=null){final String message=line.trim();if(!message.isEmpty())ui.post(()->handleMessage(message));}
        } catch(IOException ignored){} finally {reading=false;ui.post(()->{connectionText.setText("●  Disconnected");connectionText.setTextColor(Color.rgb(255,190,100));});}
    }
    private synchronized void send(String command) {
        if(output==null){toast("Connect to the HC-05 first.");return;}
        try{output.write((command+"\n").getBytes(StandardCharsets.US_ASCII));output.flush();}catch(IOException e){toast("Could not send command. Reconnect Bluetooth.");}
    }
    private void sendLimit(){String value=limitInput.getText().toString().trim();try{int n=Integer.parseInt(value);if(n<0||n>100){toast("Enter a limit from 0 to 100 °C.");return;}send("LIMIT:"+n);toast("Temperature limit sent: "+n+" °C");}catch(NumberFormatException e){toast("Enter a whole-number temperature limit.");}}

    private void handleMessage(String m) {
        if(m.startsWith("TEMP:")){try{double t=Double.parseDouble(m.substring(5).trim());temperatureText.setText(String.format(Locale.getDefault(),"%.1f °C",t));}catch(Exception ignored){}}
        else if(m.equals("DOOR:OPEN")||m.equals("DOOR:CLOSED")){boolean open=m.endsWith("OPEN");doorText.setText(open?"OPEN":"CLOSED");doorText.setTextColor(open?Color.rgb(201,113,47):Color.rgb(35,145,119));addDoorEvent(open?"Door opened":"Door closed");}
        else if(m.equals("ALARM:1")){alarmText.setText("⚠  Temperature is above the limit!");alarmText.setTextColor(Color.rgb(190,65,57));}
        else if(m.equals("ALARM:0")){alarmText.setText("Temperature is normal");alarmText.setTextColor(Color.rgb(35,145,119));}
        else if(m.equals("ACK:LAMP:1")){lampOn=true;syncLamp();} else if(m.equals("ACK:LAMP:0")){lampOn=false;syncLamp();}
        else if(m.equals("ACK:PLUG:1")){plugOn=true;syncPlug();} else if(m.equals("ACK:PLUG:0")){plugOn=false;syncPlug();}
        else if(m.startsWith("STATUS:")){parseStatus(m.substring(7));}
    }
    private void syncLamp(){if(lampState!=null){lampState.setText(lampOn?"ON":"OFF");lampState.setTextColor(lampOn?Color.rgb(35,145,119):Color.rgb(111,123,142));lampButton.setText(lampOn?"Turn OFF":"Turn ON");}}
    private void syncPlug(){if(plugState!=null){plugState.setText(plugOn?"ON":"OFF");plugState.setTextColor(plugOn?Color.rgb(35,145,119):Color.rgb(111,123,142));plugButton.setText(plugOn?"Turn OFF":"Turn ON");}}
    // Accepts STATUS:LAMP:1,PLUG:0,DOOR:OPEN,TEMP:27.5,ALARM:0 and STATUS: followed by comma-separated fields.
    private void parseStatus(String payload){String[] parts=payload.split(",");for(String p:parts){String x=p.trim();if(x.startsWith("LAMP:")){lampOn=x.endsWith("1");syncLamp();}else if(x.startsWith("PLUG:")){plugOn=x.endsWith("1");syncPlug();}else if(x.startsWith("DOOR:")){handleMessage(x);}else if(x.startsWith("TEMP:")){handleMessage(x);}else if(x.startsWith("ALARM:")){handleMessage(x);}}}
    private void addDoorEvent(String event){String entry=timeFormat.format(new Date())+"  •  "+event;doorHistory.add(0,entry);if(doorHistory.size()>100)doorHistory.remove(doorHistory.size()-1);getPreferences(MODE_PRIVATE).edit().putString("door_history",join(doorHistory)).apply();refreshHistory();}
    private String join(List<String> list){StringBuilder b=new StringBuilder();for(String s:list)b.append(s).append("\n");return b.toString();}
    private void restoreHistory(){String saved=getPreferences(MODE_PRIVATE).getString("door_history","");if(saved!=null&&!saved.isEmpty()){for(String s:saved.split("\n"))if(!s.isEmpty())doorHistory.add(s);}}
    private void refreshHistory(){if(historyText==null)return;if(doorHistory.isEmpty()){historyText.setText("No door events recorded yet.");return;}StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(20,doorHistory.size());i++)b.append("•  ").append(doorHistory.get(i)).append("\n");historyText.setText(b.toString());}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override protected void onDestroy(){reading=false;try{if(socket!=null)socket.close();}catch(IOException ignored){}super.onDestroy();}
}
