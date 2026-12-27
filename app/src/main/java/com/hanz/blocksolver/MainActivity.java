package com.hanz.blocksolver;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
import android.media.projection.MediaProjectionManager; import android.net.Uri; import android.provider.Settings;
public class MainActivity extends Activity {
  protected void onCreate(Bundle b) {
    super.onCreate(b); setContentView(R.layout.activity_main);
    SharedPreferences p = getSharedPreferences("cal", 0);
    SeekBar s = findViewById(R.id.threshold); s.setProgress(p.getInt("th", 60));
    s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar x, int v, boolean u) { p.edit().putInt("th", v).apply(); }
      public void onStartTrackingTouch(SeekBar x) {}
      public void onStopTrackingTouch(SeekBar x) {}
    });
    findViewById(R.id.start).setOnClickListener(v -> {
      if (!Settings.canDrawOverlays(this)) startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
      else startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 1);
    });
    findViewById(R.id.stop).setOnClickListener(v -> stopService(new Intent(this, OverlayService.class)));
  }
  protected void onActivityResult(int req, int code, Intent data) {
    if (code != RESULT_OK || data == null) return;
    stopService(new Intent(this, OverlayService.class));
    new Handler(Looper.getMainLooper()).postDelayed(() -> {
      startForegroundService(new Intent(this, OverlayService.class).putExtra("code", code).putExtra("data", data));
      moveTaskToBack(true);
    }, 300);
  }
}
