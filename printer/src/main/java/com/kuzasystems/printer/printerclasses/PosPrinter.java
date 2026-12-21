package com.kuzasystems.printer.printerclasses;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.text.Layout;
import android.util.Log;
import android.view.Gravity;

import androidx.core.content.FileProvider;

import com.ciontek.hardware.aidl.print.PrinterOpt;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.mobiwire.CSAndroidGoLib.Utils.BitmapUtils;
import com.mobiwire.CSAndroidGoLib.Utils.DataFormatConversion;
import com.mobiwire.CSAndroidGoLib.Utils.PrinterServiceUtil;
import com.morefun.yapi.device.printer.FontFamily;
import com.morefun.yapi.device.printer.MulPrintStrEntity;
import com.morefun.yapi.device.printer.MultipleAppPrinter;
import com.morefun.yapi.device.printer.OnPrintListener;
import com.morefun.yapi.device.printer.PrinterConfig;
import com.morefun.yapi.engine.DeviceServiceEngine;
import com.sagereal.printer.PrinterInterface;
import com.zcs.sdk.DriverManager;
import com.zcs.sdk.Printer;
import com.zcs.sdk.print.PrnStrFormat;
import com.zcs.sdk.print.PrnTextFont;
import com.zcs.sdk.print.PrnTextStyle;
import net.nyx.printerservice.print.IPrinterService;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import pos.paylib.posPayKernel;

public class PosPrinter {
    private static DeviceServiceEngine MF919DeviceServiceEngine;
    IPrinterService NB55Service;
    private ServiceConnection serviceConnection = new ServiceConnection() {
        public void onServiceDisconnected(ComponentName componentName) {
            printInterfaceService = null;
            Log.wtf("ServiceDisconnected", "Service Disconnected");
        }
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            printInterfaceService = PrinterInterface.Stub.asInterface(iBinder);
            Log.wtf("Service Connected", "Service Connected Successfully");
            printEntries();
        }
    };
    private ServiceConnection NB55Connection = new ServiceConnection() {
        @Override
        public void onServiceDisconnected(ComponentName name) {
            Log.wtf("ServiceDisconnected","printer service disconnected, try reconnect");
            NB55Service = null;
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            Log.wtf("Service Connected","Service Connected");
            NB55Service = IPrinterService.Stub.asInterface(service);
            printEntries();
        }
    };
    public PrinterOpt cs50CPrinter;//cs50 is cs 30 android 14
    private posPayKernel mPosPayKernel;
    private void bindServiceNB55(Context context) {
        Intent intent = new Intent();
        intent.setPackage("com.incar.printerservice");
        intent.setAction("com.incar.printerservice.IPrinterService");
        context.bindService(intent, NB55Connection, Context.BIND_AUTO_CREATE);
    }

    private void unbindServiceNB55(Context context) {
        context.unbindService(NB55Connection);
    }
    private static MultipleAppPrinter printer;
    public static PrinterInterface printInterfaceService;
    Bitmap bmp=null;
    Canvas canvas =null;
    int rawBTWidth = 384;  // 58mm RawBT width
    int rawBTPadding = 10;
    int rawBTYIndex = 50;
    List<MulPrintStrEntity> list = new ArrayList<>();
    private Context context;

    public Context getContext() {
        return context;
    }

    public void setContext(Context context) {
        this.context = context;
    }

    private String printerModel;
    private List<PosPrinterEntry> entries;

    public List<PosPrinterEntry> getEntries() {
        return entries;
    }
    PosApiHelper posApiHelper ;
    private Printer mPrinter;
    IBinder h10Service;
    recieptservice.com.recieptservice.PrinterInterface h10Aidl;

    public void setEntries(List<PosPrinterEntry> entries) {
        this.entries = entries;
    }

    public String getPrinterModel() {
        return printerModel;
    }

    public void setPrinterModel(String printerModel) {
        this.printerModel = printerModel;
    }
    public void initializePrinter(){
        setPrinterModel(getPrinterFromModelNo());
        switch (getPrinterModel().toUpperCase()){
            case "CS50":
            case "CS30":{
                posApiHelper = PosApiHelper.getInstance();
                posApiHelper.PrintInit();
                posApiHelper.PrintSetGray(5);
                printEntries();
                break;
            }
            case "CS50C":{
                mPosPayKernel = posPayKernel.getInstance();
                try{
                    mPosPayKernel.destroyPaySDK();
                }catch (Exception ignored){}
                mPosPayKernel.initPaySDK(context, getConnectCallBack());
                break;
            }
            case "H10S":{
                if(h10Aidl==null){
                    startH10Service();
                }else{
                    printEntries();
                }
                break;
            }
            case "M20":{
                DriverManager mDriverManager = DriverManager.getInstance();
                mPrinter = mDriverManager.getPrinter();
                printEntries();
                break;
            }
            case "MF919":{
                if (MF919DeviceServiceEngine == null) {
                    bindDeviceService(getContext());
                }else{
                    try {
                        printer = MF919DeviceServiceEngine.getMultipleAppPrinter();
                        printEntries();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
                break;
            }
            case "NB55":{
                bindServiceNB55(getContext());
                break;
            }
            case "MP3_PLUS":{
                if (printInterfaceService==null){
                    context.bindService(PrinterServiceUtil.getPrintIntent(), this.serviceConnection, Context.BIND_AUTO_CREATE);
                }else{
                    printEntries();
                }
                break;
            }
            default:{
                Log.wtf("RAWBT","Am Initializing the printer");
                int estimatedHeight = getHeightEstimate();
                bmp = Bitmap.createBitmap(rawBTWidth, estimatedHeight, Bitmap.Config.ARGB_8888);
                canvas = new Canvas(bmp);
                canvas.drawColor(Color.WHITE);
                printEntries();
                break;
            }

        }

    }

    private int getHeightEstimate() {
        int estimate = 0;
        int qrCodes=0;
        int strings = 15;
        for (PosPrinterEntry myEntry:this.getEntries()) {
            if(myEntry.getType().equals("QR_CODE")){
                qrCodes++;
            }else{
                strings++;
            }
        }
        estimate= (qrCodes*360)+(strings*45);
        return estimate;
    }


    public void printEntries(){
        for (PosPrinterEntry myEntry:this.getEntries()) {
            printEntry(myEntry);
        }
        printFooter();
        closePrinter();
    }

    @SuppressLint("RtlHardcoded")
    private void printEntry(PosPrinterEntry myEntry)  {
        try {
            switch (getPrinterModel().toUpperCase()) {
                case "CS50":
                case "CS30": {
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            posApiHelper.PrintSetAlign(0);
                            break;
                        }
                        case "CENTER": {
                            posApiHelper.PrintSetAlign(1);
                            break;
                        }
                        case "RIGHT": {
                            posApiHelper.PrintSetAlign(2);
                            break;
                        }
                    }
                    if (myEntry.isBold()) {
                        posApiHelper.PrintSetFont((byte) 16, (byte) 16, (byte) 0x33);
                    } else {
                        posApiHelper.PrintSetFont((byte) 24, (byte) 24, (byte) 0x00);
                    }
                    if (myEntry.getType().equals("LINE")) {
                        posApiHelper.PrintSetFont((byte) 24, (byte) 24, (byte) 0x00);
                        posApiHelper.PrintStr("- - - - - - - - - - - - - - - -\n");
                    } else if (myEntry.getType().equals("QR_CODE")) { //is qr code working.
                        posApiHelper.PrintBarcode(myEntry.getEntry(), 360, 360, "QR_CODE");
                    }else if (myEntry.getType().equals("IMAGE")) { //Print Image
                        int response = posApiHelper.PrintBmp(myEntry.getDrawable());
                        Log.d("PrintImage","Printing the image "+response);
                    } else {
                        posApiHelper.PrintStr(myEntry.getEntry());
                        //posApiHelper.PrintStr("\n");
                    }
                    break;
                }
                case "CS50C":{
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            cs50CPrinter.PrnSetAlign(0);
                            break;
                        }
                        case "CENTER": {
                            cs50CPrinter.PrnSetAlign(1);
                            break;
                        }
                        case "RIGHT": {
                            cs50CPrinter.PrnSetAlign(2);
                            break;
                        }
                    }
                    if (myEntry.isBold()) {
                        cs50CPrinter.PrnSetFont((byte) 16, (byte) 16, (byte) 0x33);
                        cs50CPrinter.PrnSetBold(1);
                    } else {
                        cs50CPrinter.PrnSetFont((byte) 24, (byte) 24, (byte) 0x00);
                        cs50CPrinter.PrnSetBold(0);
                    }
                    if (myEntry.getType().equals("LINE")) {
                        cs50CPrinter.PrnSetBold(0);
                        cs50CPrinter.PrnSetAlign(1);
                        cs50CPrinter.PrnSetFont((byte) 24, (byte) 24, (byte) 0x00);
                        cs50CPrinter.PrnStr("- - - - - - - - - - - - - - - - - -\n");
                    } else if (myEntry.getType().equals("QR_CODE")) { //is qr code working.
                        cs50CPrinter.PrnBarcode(myEntry.getEntry(), 360, 360, "QR_CODE");
                    }else if (myEntry.getType().equals("IMAGE")) { //Print Image
                        cs50CPrinter.PrnBmp(myEntry.getDrawable());
                    } else {
                        cs50CPrinter.PrnStr(myEntry.getEntry());
                        //posApiHelper.PrintStr("\n");
                    }
                    break;
                }
                case "M20": {
                    PrnStrFormat format = new PrnStrFormat();
                    format.setFont(PrnTextFont.SERIF);
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            format.setAli(Layout.Alignment.ALIGN_NORMAL);
                            break;
                        }
                        case "CENTER": {
                            format.setAli(Layout.Alignment.ALIGN_CENTER);
                            break;
                        }
                        case "RIGHT": {
                            format.setAli(Layout.Alignment.ALIGN_OPPOSITE);
                            break;
                        }
                    }
                    if (myEntry.isBold()) {
                        format.setTextSize(30);
                        format.setStyle(PrnTextStyle.BOLD);
                    } else {
                        format.setTextSize(25);
                        format.setStyle(PrnTextStyle.NORMAL);
                    }
                    if (myEntry.getType().equals("LINE")) {
                        mPrinter.setPrintAppendString("- - - - - - - - - - - - - - - - - - - - - - - - - - -", format);
                    } else {
                        mPrinter.setPrintAppendString(myEntry.getEntry(), format);
                    }
                    //add else for qr code
                    break;
                }
                case "MF919": {
                    int gravity = 0;
                    int fontSize;
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            gravity = Gravity.LEFT;
                            break;
                        }
                        case "CENTER": {
                            gravity = Gravity.CENTER;
                            break;
                        }
                        case "RIGHT": {
                            gravity = Gravity.RIGHT;
                            break;
                        }
                    }
                    if (myEntry.isBold()) {
                        fontSize = FontFamily.BIG;
                    } else {
                        fontSize = FontFamily.MIDDLE;
                    }
                    if (myEntry.getType().equals("LINE")) {
                        list.add(new MulPrintStrEntity("- - - - - - - - - - - - - - - - - - - - - -",
                                FontFamily.BIG, false, Gravity.CENTER));
                    } else {
                        list.add(new MulPrintStrEntity(myEntry.getEntry(),
                                fontSize, false, gravity));
                    }

                    break;
                }
                case "NB55": {
                    PrintTextFormat textFormat = new PrintTextFormat();
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            textFormat.setAli(0);
                            break;
                        }
                        case "CENTER": {
                            textFormat.setAli(1);
                            break;
                        }
                        case "RIGHT": {
                            textFormat.setAli(2);
                            break;
                        }
                    }
                    if (myEntry.isBold()){
                        textFormat.setTextSize(40);
                        textFormat.setStyle(1);
                    }else{
                        textFormat.setTextSize(30);
                        textFormat.setStyle(0);
                    }
                    if (myEntry.getType().equals("LINE")) {
                        PrintTextFormat lineTextFormat = new PrintTextFormat();
                        lineTextFormat.setAli(1);
                        lineTextFormat.setStyle(0);
                        lineTextFormat.setTextSize(30);
                        NB55Service.printText("- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -", lineTextFormat);
                    } else if (myEntry.getType().equals("QR_CODE")) { //is qr code working.
                        NB55Service.printQrCode(myEntry.getEntry(), 360, 360, 1);
                    }else if (myEntry.getType().equals("IMAGE")) { //Print Image
                        NB55Service.printBitmap(myEntry.getDrawable(),1,1);
                    } else {
                        NB55Service.printText(myEntry.getEntry(), textFormat);
                    }
                    break;
                }
                case "MP3_PLUS": {
                    int gravity = 0;
                    int fontSize;
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            gravity = 0;
                            break;
                        }
                        case "CENTER": {
                            gravity = 1;
                            break;
                        }
                        case "RIGHT": {
                            gravity = 2;
                            break;
                        }
                    }
                    if (myEntry.bold) {
                        fontSize = FontFamily.MIDDLE;
                    } else {
                        fontSize = FontFamily.SMALL;
                    }
                    String myText = myEntry.getEntry();
                    try {
                        if (myEntry.getType().equals("LINE")) {
                            myText = "- - - - - - - - - - - - - - - - - - - - -";
                            printInterfaceService.printText_size_font(myText, FontFamily.SMALL, 1);
                        } else if (myEntry.getType().equals("QR_CODE")) {
                            printInterfaceService.printBitmap_bDate(getPrintQRcodeByteArray(generateQRCode(myText)));
                        } else {
                            printInterfaceService.printText_FullParm(myText, fontSize, 0, myEntry.bold ? 1 : 0, gravity, myEntry.bold, false);
                        }
                        //printInterfaceService.printText_size_font(myText, fontSize, 1);
                    } catch (Exception ignored) {
                    }
                    break;
                }
                case "H10S": {
                    switch (myEntry.getAlignment()) {
                        case "LEFT": {
                            h10Aidl.setAlignment(0);
                            break;
                        }
                        case "CENTER": {
                            h10Aidl.setAlignment(1);
                            break;
                        }
                        case "RIGHT": {
                            h10Aidl.setAlignment(2);
                            break;
                        }
                    }
                   int fontSize = myEntry.isBold()?35:24;
                    h10Aidl.setTextSize(fontSize);
                    h10Aidl.setTextBold(myEntry.isBold());
                    if (myEntry.getType().equals("LINE")) {
                        h10Aidl.setTextSize(24);
                        h10Aidl.printText("- - - - - - - - - - - - - - - -");
                    } else if (myEntry.getType().equals("QR_CODE")) { //is qr code working.
                        h10Aidl.setAlignment(1);
                        h10Aidl.printQRCode(myEntry.getEntry(), 7, 3);
                    } else {
                        h10Aidl.printText(myEntry.getEntry());
                    }
                    h10Aidl.printText("\n");
                    break;
                }
                default: {
                    boolean bold = myEntry.bold;
                    if (myEntry.getType().equals("LINE")) {
                        bold = true;
                    }
                    Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    titlePaint.setTextSize(bold ? 35 : 25);
                    titlePaint.setColor(Color.BLACK);
                    int xIndex = rawBTPadding;

                    //  titlePaint.setTextAlign(myEntry.getAlignment().equalsIgnoreCase("CENTER")?Paint.Align.CENTER: Paint.Align.RIGHT);
                    if (bold) {
                        titlePaint.setStyle(Paint.Style.FILL_AND_STROKE);
                        titlePaint.setStrokeWidth(1.2f);
                    }
                    titlePaint.setFakeBoldText(false);
                    String myText = myEntry.getEntry();

                    try {
                        if (myEntry.getType().equals("LINE")) {
                            myText = "- - - - - - - - - - - - - - - - - -";
                            rawBTYIndex = drawWrappedText(canvas, myText, titlePaint, rawBTPadding, rawBTYIndex, rawBTWidth - 20, 32, myEntry.getAlignment());
                        } else if (myEntry.getType().equals("QR_CODE")) {
                            Bitmap qr = generateQRCode(myText);
                            canvas.drawBitmap(qr, (rawBTWidth - qr.getWidth()) / 2, rawBTYIndex, null);
                            rawBTYIndex += qr.getHeight() + 40;
                        } else {
                            rawBTYIndex = drawWrappedText(canvas, myText, titlePaint, xIndex, rawBTYIndex, rawBTWidth - 20, myEntry.isBold() ? 45 : 35, myEntry.getAlignment());
                        }
                        //printInterfaceService.printText_size_font(myText, fontSize, 1);
                    } catch (Exception ignored) {
                    }
                    break;
                }
            }
        }catch (Exception error){
            Log.wtf("PrintError",error.getMessage());
        }
    }

    public void closePrinter(){
        switch (getPrinterModel().toUpperCase()) {
            case "CS50":
            case "CS30": {
                for (int a = 0; a < 8; a++) {
                    posApiHelper.PrintStr("\n");
                }
                posApiHelper.PrintStart();
                break;
            }
            case "CS50C":{
                try {
                    for (int a = 0; a < 8; a++) {
                        cs50CPrinter.PrnStr("\n");
                    }
                    cs50CPrinter.PrnStart();
                }catch (Exception ignored){

                }
                break;
            }
            case "NB55": {
                try {
                    PrintTextFormat textFormat = new PrintTextFormat();
                    NB55Service.printText("\n", textFormat);
                    NB55Service.printEndAutoOut();
                    break;
                }catch (Exception ignored){

                }
            }
            case "M20": {
                PrnStrFormat format = new PrnStrFormat();
                format.setTextSize(30);
                format.setAli(Layout.Alignment.ALIGN_CENTER);
                format.setStyle(PrnTextStyle.BOLD);
                mPrinter.setPrintAppendString("\n", format);
                mPrinter.setPrintAppendString("\n", format);
                mPrinter.setPrintStart();
                break;
            }
            case "MF919": {
                Bundle config = new Bundle();
                config.putInt(PrinterConfig.COMMON_GRAYLEVEL, 200);
                list.add(new MulPrintStrEntity("\n", FontFamily.BIG));
                list.add(new MulPrintStrEntity("\n", FontFamily.BIG));
                try {
                    printer.printStr(list, new OnPrintListener.Stub() {
                        @Override
                        public void onPrintResult(int result) {

                        }
                    }, config);
                } catch (RemoteException ignored) {

                }
                break;
            }
            case "MP3_PLUS": {
                try {
                    printInterfaceService.printEndLine();
                    printInterfaceService.printText("");
                    printInterfaceService.printText("");
                    printInterfaceService.printText("");
                    printInterfaceService.printText("");
                    printInterfaceService.printText("");
                    printInterfaceService.printText("");
                } catch (Exception ignored) {
                }
            }
            case "H10S":{
                try {
                    for (int a = 0; a < 5; a++) {
                        h10Aidl.printText("\n");
                    }
                }catch (Exception ignored){

                }
                break;
            }
            default:{//send printing to raw bt
                try{
                    Log.wtf("RAWBT","Printing Via raw bt");
                    File cacheDir = context.getCacheDir();  // <-- This now resolves to the app's cache
                    File file = new File(cacheDir, "receipt.png");
                    FileOutputStream fos = new FileOutputStream(file);
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.close();
                    //Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
                    Uri uri = FileProvider.getUriForFile(context, context.getApplicationContext().getPackageName() + ".provider", file);
                    Intent intent = new Intent(Intent.ACTION_SEND);
                    intent.setType("image/png");
                    intent.setPackage("ru.a402d.rawbtprinter");
                    intent.putExtra(Intent.EXTRA_STREAM, uri);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    context.startActivity(intent);
                }catch (Exception ignored){
                    ignored.printStackTrace();
                }
            };

        }

    }


    public void printFooter(){
        @SuppressLint("SimpleDateFormat") SimpleDateFormat formatter = new SimpleDateFormat("dd/MM/yyyy");
        @SuppressLint("SimpleDateFormat") SimpleDateFormat formatterTime = new SimpleDateFormat("HH:mm:ss");
        Date date = new Date();
        String printDate = formatter.format(date) + " " + formatterTime.format(date);
        String company = "Software by: www.kuzasystems.com";
        printEntry(new PosPrinterEntry("Printed On: " + printDate, false, "CENTER","LINE")) ;
        printEntry(new PosPrinterEntry("Printed On: " + printDate, false, "CENTER","STRING")) ;
        printEntry(new PosPrinterEntry(company, false, "CENTER","STRING")) ;

    }
    public void print(Context context,List<PosPrinterEntry> entries){
        setContext(context);
        setEntries(entries);
        initializePrinter();
    }
    public static class PosPrinterEntry {
        private final String entry;
        private final boolean bold;

        private final String alignment;// (left,center,right)
        private final String type;// STRING,LINE,IMAGE,QRCODE,IMAGE
        private Bitmap drawable;


        public PosPrinterEntry(String entry, boolean bold, String alignment,String type) {
            this.entry = entry;
            this.bold = bold;
            this.alignment = alignment;
            this.type = type;
        }public PosPrinterEntry(Bitmap myDrawable) {
            this.entry = "";
            this.bold = false;
            this.alignment = "CENTER";
            this.type = "IMAGE";
            this.drawable = myDrawable;
        }

        public String getEntry() {
            return entry;
        }


        public boolean isBold() {
            return bold;
        }

        public String getAlignment() {
            return alignment;
        }

        public String getType() {
            return type;
        }

        public Bitmap getDrawable() {
            return drawable;
        }

        public void setDrawable(Bitmap drawable) {
            this.drawable = drawable;
        }
    }
    public static String getPrinterFromModelNo(){
        try{
            String model = Build.MODEL.trim();
            Log.wtf("Model",model);
            return  model.toLowerCase();
        }catch (Exception ignored){
        }
        return "";
    }

    public void bindDeviceService(Context context) {
        if (null != MF919DeviceServiceEngine) {
            return;
        }

        final ServiceConnection connection = new ServiceConnection() {
            @Override
            public void onServiceDisconnected(ComponentName name) {
                MF919DeviceServiceEngine = null;
                Log.e("Transaction Fragment", "======onServiceDisconnected======");
            }

            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                MF919DeviceServiceEngine = DeviceServiceEngine.Stub.asInterface(service);
                try {
                    printer = MF919DeviceServiceEngine.getMultipleAppPrinter();
                    printEntries();
                } catch (Exception e) {
                    e.printStackTrace();
                }

                linkToDeath(service);
            }

            private void linkToDeath(IBinder service) {
                try {
                    service.linkToDeath(() -> {
                        MF919DeviceServiceEngine = null;
                        bindDeviceService(context);
                    }, 0);
                } catch (RemoteException e) {
                    e.printStackTrace();
                }
            }
        };

        Intent intent = new Intent();
        String SERVICE_ACTION = "com.morefun.ysdk.service";
        intent.setAction(SERVICE_ACTION);
        String SERVICE_PACKAGE = "com.morefun.ysdk";
        intent.setPackage(SERVICE_PACKAGE);
        context.bindService(intent, connection, Context.BIND_AUTO_CREATE);
    }
    public static Bitmap generateQRCode(String content) {
        try {
            MultiFormatWriter writer = new MultiFormatWriter();
            BitMatrix bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, 360, 360);
            int width = bitMatrix.getWidth();
            int height = bitMatrix.getHeight();
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    bitmap.setPixel(x, y, bitMatrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bitmap;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    public static byte[] getPrintQRcodeByteArray(Bitmap bitmap) {
        Bitmap bitmap2 = bitmap;
        if (bitmap2 == null) {
            return null;
        }
        try {
            Bitmap zoomImg = BitmapUtils.zoomImg(bitmap2, 200, 200);
            int width2 = zoomImg.getWidth();
            int height2 = zoomImg.getHeight();
            int i = width2 * 3;
            int i2 = ((width2 % 4) + i) * height2;
            int i3 = i2 + 54;
            byte[] bArr = new byte[i3];
            System.arraycopy(DataFormatConversion.writeWord(19778), 0, bArr, 0, 2);
            System.arraycopy(DataFormatConversion.writeDword((long) i3), 0, bArr, 2, 4);
            long j = (long) 0;
            System.arraycopy(DataFormatConversion.writeDword(j), 0, bArr, 6, 2);
            System.arraycopy(DataFormatConversion.writeDword(j), 0, bArr, 8, 2);
            System.arraycopy(DataFormatConversion.writeDword(54), 0, bArr, 10, 4);
            Log.d("jiangcunbin", "totalSize14     :  " + Arrays.toString(bArr));
            int i4 = width2;
            byte[] bArr2 = bArr;
            System.arraycopy(DataFormatConversion.writeDword(40), 0, bArr2, 14, 4);
            System.arraycopy(DataFormatConversion.writeLong((long) i4), 0, bArr2, 18, 4);
            System.arraycopy(DataFormatConversion.writeLong((long) height2), 0, bArr2, 22, 4);
            System.arraycopy(DataFormatConversion.writeWord(1), 0, bArr2, 26, 2);
            System.arraycopy(DataFormatConversion.writeWord(24), 0, bArr2, 28, 2);
            System.arraycopy(DataFormatConversion.writeDword(0), 0, bArr2, 30, 4);
            System.arraycopy(DataFormatConversion.writeDword(442368), 0, bArr2, 34, 4);
            System.arraycopy(DataFormatConversion.writeLong(0), 0, bArr2, 38, 4);
            System.arraycopy(DataFormatConversion.writeLong(0), 0, bArr2, 42, 4);
            System.arraycopy(DataFormatConversion.writeDword(0), 0, bArr2, 46, 4);
            System.arraycopy(DataFormatConversion.writeDword(0), 0, bArr2, 50, 4);
            Log.d("jiangcunbin", "totalSize54     :  " + Arrays.toString(bArr2));
            byte[] bArr3 = new byte[i2];
            int i5 = i + (i4 % 4);
            int i6 = height2 + -1;
            int i7 = 0;
            while (i7 < height2) {
                int i8 = 0;
                int i9 = 0;
                while (i8 < i4) {
                    int pixel = zoomImg.getPixel(i8, i7);
                    int i10 = (i6 * i5) + i9;
                    bArr3[i10] = (byte) Color.blue(pixel);
                    bArr3[i10 + 1] = (byte) Color.green(pixel);
                    bArr3[i10 + 2] = (byte) Color.red(pixel);
                    i8++;
                    i9 += 3;
                }
                i7++;
                i6--;
            }
            System.arraycopy(bArr3, 0, bArr2, 54, i2);
            return bArr2;
        } catch (Exception e) {
            Log.d("jiangcunbin", "  Exception   print QRcode" + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
    public int drawWrappedText(Canvas canvas, String text, Paint paint,
                               int x, int startY, int maxWidth, int lineHeight,
                               String alignment) {

        int y = startY;

        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();

        for (String word : words) {
            String testLine = line.length() == 0 ? word : line + " " + word;

            if (paint.measureText(testLine) > maxWidth) {
                // Draw the existing line with alignment
                drawAlignedLine(canvas, line.toString(), paint, x, y, maxWidth, alignment);
                y += lineHeight;

                // Start new line
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(testLine);
            }
        }

        // Draw last line
        if (line.length() > 0) {
            drawAlignedLine(canvas, line.toString(), paint, x, y, maxWidth, alignment);
            y += lineHeight;
        }

        return y;
    }
    private void drawAlignedLine(Canvas canvas, String text, Paint paint,
                                 int x, int y, int maxWidth, String alignment) {

        float lineWidth = paint.measureText(text);

        if ("CENTER".equalsIgnoreCase(alignment)) {
            float centerX = x + (maxWidth - lineWidth) / 2f;
            canvas.drawText(text, centerX, y, paint);
        } else {
            // Default LEFT
            canvas.drawText(text, x, y, paint);
        }
    }
    public void startH10Service(){
        Intent intent=new Intent();
        intent.setClassName("recieptservice.com.recieptservice","recieptservice.com.recieptservice.service.PrinterService");
        context.bindService(intent, new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, final IBinder service) {
                h10Service = service;
                h10Aidl= recieptservice.com.recieptservice.PrinterInterface.Stub.asInterface(h10Service);
               printEntries();
            }
            @Override
            public void onServiceDisconnected(ComponentName name) {

            }
        }, Service.BIND_AUTO_CREATE);
    }
    public  posPayKernel.ConnectCallback getConnectCallBack(){
        return new posPayKernel.ConnectCallback() {
            @Override
            public void onConnectPaySDK() {
                try {
                    cs50CPrinter = mPosPayKernel.mPrintOpt;
                    cs50CPrinter.PrnInit();
                    cs50CPrinter.PrnSetGray(1);
                    printEntries();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            @Override
            public void onDisconnectPaySDK() {
                cs50CPrinter = null;
            }

        };
    }

}
