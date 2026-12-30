package com.geo.remotecontrol;

import android.os.Bundle;
import android.view.WindowManager;

/** Local one-shot QR camera; no recording or scan history. */
public final class QrScanActivity extends com.journeyapps.barcodescanner.CaptureActivity {
    @Override protected void onCreate(Bundle state){
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        super.onCreate(state);
    }
}
