package bg.voyager.bridge;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

/** Native Android keyboard; no Accessibility service, network or text history. */
public final class ScannerKeyboard extends InputMethodService {
    private static ScannerKeyboard instance;
    private static final int LETTERS=0, SYMBOLS=1, MORE=2, NUMBER=3;
    private static final int NORMAL=0, CONTROL=1, PRIMARY=2, SELECTED=3;
    private boolean editing, czech, numberRow, dark, haptics, visible;
    private int page=LETTERS, shift=0, keyHeight=48;
    private long lastShift=0;
    private LinearLayout panel, toolbar;
    private TextView connectionLabel;
    private SharedPreferences prefs;
    private String alternatives="";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean heldDelete, repeatedDelete;
    private final Runnable repeatDelete=new Runnable() {
        @Override public void run() {
            if (!heldDelete || !visible) return;
            repeatedDelete=true;
            delete();
            handler.postDelayed(this,65);
        }
    };
    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if (!visible) return;
            refreshConnection();
            handler.postDelayed(this,800);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        instance=this;
        prefs=getSharedPreferences(ScannerService.PREFS,MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(settingListener);
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener settingListener=(p,key)->{
        if ("keyboard_theme".equals(key) || "keyboard_number_row".equals(key) ||
                "keyboard_haptics".equals(key) || "language".equals(key)) {
            if(panel!=null && visible) rebuild();
        }
    };
    @Override public void onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(settingListener);
        stopRepeating();
        visible=false;
        handler.removeCallbacksAndMessages(null);
        if (instance==this) instance=null;
        super.onDestroy();
    }
    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info,restarting);
        editing=info!=null && info.inputType!=InputType.TYPE_NULL;
        if (!restarting) {
            page=isNumeric(info)?NUMBER:LETTERS;
            shift=0; lastShift=0; alternatives="";
            initialCaps(info);
        }
    }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info,restarting);
        visible=true;
        if (panel!=null) rebuild();
        handler.removeCallbacks(tick); handler.post(tick);
    }
    @Override public void onFinishInputView(boolean finishingInput) {
        visible=false; stopRepeating(); handler.removeCallbacks(tick);
        super.onFinishInputView(finishingInput);
    }
    @Override public void onFinishInput() {
        editing=false; stopRepeating(); super.onFinishInput();
    }
    @Override public boolean onEvaluateFullscreenMode() { return false; }
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if(panel!=null) rebuild();
    }
    private boolean isNumeric(EditorInfo info) {
        if (info==null) return false;
        int kind=info.inputType & InputType.TYPE_MASK_CLASS;
        return kind==InputType.TYPE_CLASS_NUMBER || kind==InputType.TYPE_CLASS_PHONE ||
                kind==InputType.TYPE_CLASS_DATETIME;
    }
    private void initialCaps(EditorInfo info) {
        if (info==null || page!=LETTERS || password(info.inputType)) return;
        int caps=info.inputType & (InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|
                InputType.TYPE_TEXT_FLAG_CAP_WORDS|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        if (caps==0 || (info.inputType & InputType.TYPE_MASK_CLASS)!=InputType.TYPE_CLASS_TEXT) return;
        InputConnection c=getCurrentInputConnection();
        if (c!=null) try {
            if (c.getCursorCapsMode(caps)!=0) shift=1;
        } catch (RuntimeException ignored) {}
    }
    private static boolean password(int type) {
        int kind=type & InputType.TYPE_MASK_CLASS, variation=type & InputType.TYPE_MASK_VARIATION;
        return (kind==InputType.TYPE_CLASS_TEXT && (variation==InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (kind==InputType.TYPE_CLASS_NUMBER && variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }
    private boolean locked() {
        KeyguardManager manager=getSystemService(KeyguardManager.class);
        return manager!=null && (manager.isDeviceLocked() || manager.isKeyguardLocked());
    }
    /** Shared SPP/BLE delivery path; never queues scans for another editor. */
    static boolean deliver(String barcode,String suffix) {
        ScannerKeyboard k=instance;
        if (k==null || !k.editing || k.locked()) return false;
        InputConnection c=k.getCurrentInputConnection();
        EditorInfo info=k.getCurrentInputEditorInfo();
        if(c==null || info==null || password(info.inputType)) return false;
        try {
            if(!c.commitText(barcode,1)) return false;
        } catch(RuntimeException e) { return false; }
        try {
            if("ENTER".equals(suffix)) k.enter(c);
            else if("TAB".equals(suffix)) k.tab(c);
        } catch(RuntimeException ignored) {}
        return true;
    }
    private void key(InputConnection c,int code) {
        if(c==null) return;
        long now=SystemClock.uptimeMillis();
        int flags=KeyEvent.FLAG_SOFT_KEYBOARD|KeyEvent.FLAG_KEEP_TOUCH_MODE;
        c.sendKeyEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,code,0,0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,0,flags));
        c.sendKeyEvent(new KeyEvent(now,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,code,0,0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,0,flags));
    }
    private void enter(InputConnection c) {
        if(c==null) return;
        EditorInfo info=getCurrentInputEditorInfo();
        if(info!=null) {
            int action=info.imeOptions & EditorInfo.IME_MASK_ACTION;
            if((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION)==0 &&
                    (info.actionLabel!=null || (action!=EditorInfo.IME_ACTION_NONE &&
                            action!=EditorInfo.IME_ACTION_UNSPECIFIED)) &&
                    c.performEditorAction(info.actionLabel!=null?info.actionId:action)) return;
        }
        key(c,KeyEvent.KEYCODE_ENTER);
    }
    private void tab(InputConnection c) {
        if(c==null) return;
        EditorInfo info=getCurrentInputEditorInfo();
        if(info!=null && ((info.imeOptions&EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_NEXT ||
                (info.imeOptions&EditorInfo.IME_FLAG_NAVIGATE_NEXT)!=0) &&
                c.performEditorAction(EditorInfo.IME_ACTION_NEXT)) return;
        key(c,KeyEvent.KEYCODE_TAB);
    }
    private void type(String text) {
        InputConnection c=getCurrentInputConnection();
        if(c==null) return;
        try {
            if(!c.commitText(text,1)) return;
        } catch(RuntimeException ignored) { return; }
        if(page==LETTERS && shift==1) {
            shift=0; alternatives=""; rebuild();
        } else if(!alternatives.isEmpty()) { alternatives=""; buildToolbar(); }
    }
    private void delete() {
        InputConnection c=getCurrentInputConnection();
        if(c!=null) try { key(c,KeyEvent.KEYCODE_DEL); } catch(RuntimeException ignored) {}
    }
    private void stopRepeating() {
        heldDelete=false; handler.removeCallbacks(repeatDelete);
    }
    private void shift() {
        long now=SystemClock.uptimeMillis();
        if(shift==2) { shift=0; lastShift=0; }
        else if(shift==1 && lastShift!=0 && now-lastShift<=400) { shift=2; lastShift=0; }
        else if(shift==1) { shift=0; lastShift=0; }
        else { shift=1; lastShift=now; }
        alternatives=""; rebuild();
    }
    private void switchPage(int target) {
        page=target; alternatives=""; rebuild();
    }
    private void switchLanguage() {
        czech=!czech;
        prefs.edit().putString("keyboard_language",czech?"cs":"en").apply();
        alternatives=""; rebuild();
    }
    private void keyboardPicker() {
        InputMethodManager manager=getSystemService(InputMethodManager.class);
        if(manager!=null) manager.showInputMethodPicker();
    }
    private String tr(int id) { return LocaleSupport.text(this,id); }
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private int color(String light,String night) { return Color.parseColor(dark?night:light); }
    private int ink() { return color("#182C34","#ECF4F4"); }
    private int muted() { return color("#536D74","#A8BDBF"); }

    @Override public View onCreateInputView() {
        panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        rebuild();
        return panel;
    }
    private void settings() {
        String chosen=prefs.getString("keyboard_theme","system");
        int night=Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        dark="dark".equals(chosen) || ("system".equals(chosen) && night==Configuration.UI_MODE_NIGHT_YES);
        String lang=prefs.getString("keyboard_language","");
        czech=lang.isEmpty() ? "cs".equals(LocaleSupport.localized(this).getResources()
                .getConfiguration().getLocales().get(0).getLanguage()) : "cs".equals(lang);
        numberRow=prefs.getBoolean("keyboard_number_row",true);
        haptics=prefs.getBoolean("keyboard_haptics",true);
        Configuration config=getResources().getConfiguration();
        boolean landscape=config.orientation==Configuration.ORIENTATION_LANDSCAPE;
        keyHeight=landscape?34:49;
        if(!landscape && config.screenHeightDp>0 && config.screenHeightDp<600) keyHeight=43;
    }
    private void rebuild() {
        if(panel==null) return;
        settings();
        panel.removeAllViews();
        panel.setPadding(dp(5),dp(4),dp(5),dp(7));
        panel.setBackgroundColor(color("#E1ECEB","#142327"));
        toolbar=new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(40)));
        buildToolbar();
        if(page==LETTERS) letters();
        else if(page==NUMBER) numeric();
        else symbols();
    }
    private void buildToolbar() {
        if(toolbar==null) return;
        toolbar.removeAllViews();
        connectionLabel=null;
        if(!alternatives.isEmpty()) {
            add(toolbar,"×",1,CONTROL,()->{alternatives="";buildToolbar();},tr(R.string.key_cancel),null,null,36);
            for(char ch:alternatives.toCharArray()) {
                String s=String.valueOf(ch);
                add(toolbar,s,1,NORMAL,()->{alternatives="";type(s);buildToolbar();},s,null,null,36);
            }
            return;
        }
        connectionLabel=new TextView(this);
        connectionLabel.setGravity(Gravity.CENTER_VERTICAL);
        connectionLabel.setPadding(dp(8),0,dp(3),0);
        connectionLabel.setTextSize(12);
        connectionLabel.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        connectionLabel.setMaxLines(1);
        connectionLabel.setEllipsize(TextUtils.TruncateAt.END);
        toolbar.addView(connectionLabel,new LinearLayout.LayoutParams(0,-1,3.8f));
        refreshConnection();
        add(toolbar,czech?"CZ":"EN",1,CONTROL,this::switchLanguage,tr(R.string.key_language),null,this::keyboardPicker,35);
        add(toolbar,"TAB",1.15f,CONTROL,()->tab(getCurrentInputConnection()),"Tab",null,null,35);
        add(toolbar,"⌄",0.9f,CONTROL,()->requestHideSelf(0),tr(R.string.hide),null,null,35);
    }
    private void refreshConnection() {
        if(connectionLabel==null) return;
        boolean connected=ScannerService.isConnected();
        connectionLabel.setText((connected?"●  ":"○  ")+tr(connected?R.string.kbd_connected:R.string.kbd_disconnected));
        connectionLabel.setTextColor(connected?color("#16736C","#7BE1CC"):muted());
    }
    private LinearLayout row() {
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        panel.addView(row,new LinearLayout.LayoutParams(-1,-2));
        return row;
    }
    private void spacer(LinearLayout row,float weight) {
        row.addView(new View(this),new LinearLayout.LayoutParams(0,1,weight));
    }
    private void characters(LinearLayout row,String values,boolean alpha,boolean top) {
        int i=0;
        for(char ch:values.toCharArray()) {
            String s=alpha?KeyboardLayout.letter(ch,shift):String.valueOf(ch);
            String alt=alpha?KeyboardLayout.alternatives(ch,czech):"";
            if(alpha && shift!=0) alt=alt.toUpperCase(java.util.Locale.ROOT);
            if(alpha && top && !numberRow) alt+=String.valueOf("1234567890".charAt(i));
            final String all=alt;
            Runnable longAction=all.isEmpty()?null:()->{
                if(all.length()==1) type(all);
                else {alternatives=all;buildToolbar();}
            };
            add(row,s,1,NORMAL,()->type(s),s,all.isEmpty()?null:all.substring(0,1),longAction,keyHeight);
            i++;
        }
    }
    private void letters() {
        if(numberRow) characters(row(),"1234567890",false,false);
        String[] rows=KeyboardLayout.letters(czech);
        characters(row(),rows[0],true,true);
        LinearLayout mid=row();
        spacer(mid,0.5f); characters(mid,rows[1],true,false); spacer(mid,0.5f);
        LinearLayout lower=row();
        add(lower,shift==2?"⇪":shift==1?"↑":"⇧",1.35f,shift==0?CONTROL:SELECTED,
                this::shift,tr(shift==2?R.string.key_caps:R.string.key_shift),null,null,keyHeight);
        characters(lower,rows[2],true,false);
        backspace(lower,1.35f);
        bottom(false);
    }
    private void symbols() {
        String[] rows=KeyboardLayout.symbols(page==MORE);
        characters(row(),rows[0],false,false);
        characters(row(),rows[1],false,false);
        LinearLayout lower=row();
        add(lower,page==MORE?"123":"#+=",1.5f,CONTROL,()->switchPage(page==MORE?SYMBOLS:MORE),
                tr(R.string.key_symbols),null,null,keyHeight);
        characters(lower,rows[2],false,false);
        backspace(lower,1.5f);
        bottom(true);
    }
    private void numeric() {
        for(String line:new String[]{"123","456","789"}) {
            LinearLayout r=row();
            characters(r,line,false,false);
            if(line.equals("123")) backspace(r,1);
            else if(line.equals("456")) add(r,"−",1,CONTROL,()->type("-"),"-","#",()->type("#"),keyHeight);
            else add(r,"+",1,CONTROL,()->type("+"),"+","*",()->type("*"),keyHeight);
        }
        LinearLayout r=row();
        add(r,"ABC",1,CONTROL,()->switchPage(LETTERS),tr(R.string.key_letters),null,null,keyHeight);
        add(r,"0",1,NORMAL,()->type("0"),"0",null,null,keyHeight);
        add(r,".",1,NORMAL,()->type("."),".",null,()->type(","),keyHeight);
        enterKey(r,1);
    }
    private void bottom(boolean symbols) {
        LinearLayout r=row();
        add(r,symbols?"ABC":"?123",1.45f,CONTROL,()->switchPage(symbols?LETTERS:SYMBOLS),
                tr(symbols?R.string.key_letters:R.string.key_symbols),null,null,keyHeight);
        add(r,",",0.9f,NORMAL,()->type(","),",",null,()->type("@"),keyHeight);
        add(r,czech?"Čeština":"English",4.4f,NORMAL,()->type(" "),tr(R.string.space),null,
                this::keyboardPicker,keyHeight);
        add(r,".",0.9f,NORMAL,()->type("."),".",null,()->type("/"),keyHeight);
        enterKey(r,1.4f);
    }
    private void enterKey(LinearLayout r,float weight) {
        EditorInfo info=getCurrentInputEditorInfo();
        int action=info==null?EditorInfo.IME_ACTION_NONE:info.imeOptions&EditorInfo.IME_MASK_ACTION;
        if(info!=null && (info.imeOptions&EditorInfo.IME_FLAG_NO_ENTER_ACTION)!=0) action=EditorInfo.IME_ACTION_NONE;
        String label=action==EditorInfo.IME_ACTION_SEARCH?"⌕":
                action==EditorInfo.IME_ACTION_NEXT?"→":
                action==EditorInfo.IME_ACTION_DONE?"✓":"↵";
        add(r,label,weight,PRIMARY,()->enter(getCurrentInputConnection()),tr(R.string.key_enter),null,null,keyHeight);
    }
    private void backspace(LinearLayout r,float weight) {
        FrameLayout k=add(r,"⌫",weight,CONTROL,this::delete,tr(R.string.key_delete),null,null,keyHeight);
        k.setOnTouchListener((v,event)->{
            switch(event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    heldDelete=true; repeatedDelete=false;
                    handler.removeCallbacks(repeatDelete);
                    handler.postDelayed(repeatDelete,420);
                    return true;
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    boolean click=heldDelete && !repeatedDelete;
                    stopRepeating();
                    if(click) v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false); stopRepeating(); return true;
                case MotionEvent.ACTION_MOVE:
                    if(event.getX()<0 || event.getX()>v.getWidth() || event.getY()<0 || event.getY()>v.getHeight()) {
                        v.setPressed(false);stopRepeating();
                    }
                    return true;
                default: return true;
            }
        });
    }
    private FrameLayout add(LinearLayout row,String label,float weight,int style,Runnable action,
                            String description,String hint,Runnable longAction,int height) {
        FrameLayout key=new FrameLayout(this);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(height),weight);
        params.setMargins(dp(2),dp(2),dp(2),dp(2));
        row.addView(key,params);
        int fill=style==PRIMARY?color("#157B73","#4CBBB1"):
                style==SELECTED?color("#AFDCD6","#325E61"):
                style==CONTROL?color("#CADDDC","#345052"):color("#F8FCFB","#253A3D");
        int fg=style==PRIMARY?color("#FFFFFF","#102B2D"):ink();
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(fill); bg.setCornerRadius(dp(style==PRIMARY?15:10));
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(Color.WHITE); mask.setCornerRadius(dp(style==PRIMARY?15:10));
        key.setBackground(new RippleDrawable(ColorStateList.valueOf(
                dark?0x33FFFFFF:0x240C6059),bg,mask));
        TextView main=new TextView(this);
        main.setGravity(Gravity.CENTER);
        main.setText(label);
        main.setTextColor(fg);
        main.setTextSize(label.length()>3?14:label.length()>1?15:20);
        main.setTypeface(Typeface.create("sans-serif",style==NORMAL?Typeface.NORMAL:Typeface.BOLD));
        main.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        key.addView(main,new FrameLayout.LayoutParams(-1,-1));
        if(hint!=null) {
            TextView alt=new TextView(this);
            alt.setText(hint); alt.setTextSize(9); alt.setTextColor(muted());
            alt.setGravity(Gravity.TOP|Gravity.END);
            alt.setPadding(0,dp(2),dp(4),0);
            alt.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            key.addView(alt,new FrameLayout.LayoutParams(-1,-1));
        }
        key.setContentDescription(description);
        key.setFocusable(true);
        key.setClickable(true);
        key.setOnClickListener(v->{ tap(v); action.run(); });
        if(longAction!=null) key.setOnLongClickListener(v->{tap(v);longAction.run();return true;});
        return key;
    }
    private void tap(View v) {
        if(haptics) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }
}
