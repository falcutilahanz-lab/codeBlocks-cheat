package com.hanz.blocksolver;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
import android.content.pm.ServiceInfo; import android.hardware.display.*; import android.media.*; import android.media.projection.*; import android.util.DisplayMetrics;
public class OverlayService extends Service {
  private final Handler ui = new Handler(Looper.getMainLooper());
  private HandlerThread thread; private Handler bg;
  private WindowManager wm; private OverlayView view; private LinearLayout bar; private Button solve;
  private WindowManager.LayoutParams full;
  private MediaProjection projection; private VirtualDisplay display; private ImageReader reader;
  private final BoardReader board = new BoardReader(); private final Solver solver = new Solver();
  private volatile int gen; private int wanted; private boolean auto;
  private final Runnable scan = () -> {
    int g = gen;
    bg.post(() -> { wanted = g; display.setSurface(reader.getSurface()); });
  };
  public IBinder onBind(Intent i) { return null; }
  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || projection != null) return START_NOT_STICKY;
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("s", "Solver", NotificationManager.IMPORTANCE_LOW));
    Notification n = new Notification.Builder(this, "s").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("Block Solver running").build();
    if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
    else startForeground(1, n);
    thread = new HandlerThread("solver"); thread.start(); bg = new Handler(thread.getLooper());
    wm = getSystemService(WindowManager.class);
    DisplayMetrics m = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(m);
    projection = getSystemService(MediaProjectionManager.class).getMediaProjection(i.getIntExtra("code", 0), i.getParcelableExtra("data"));
    projection.registerCallback(new MediaProjection.Callback() { public void onStop() { stopSelf(); } }, ui);
    reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2);
    reader.setOnImageAvailableListener(this::onFrame, bg);
    display = projection.createVirtualDisplay("cap", m.widthPixels, m.heightPixels, m.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, bg);
    addViews(m.widthPixels, m.heightPixels);
    return START_NOT_STICKY;
  }
  private WindowManager.LayoutParams params(int w, int h, int flags) {
    WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | flags, PixelFormat.TRANSLUCENT);
    p.gravity = Gravity.TOP | Gravity.LEFT;
    if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    return p;
  }
  private Button button(String t, View.OnClickListener l) {
    Button b = new Button(this); b.setText(t); b.setOnClickListener(l); bar.addView(b); return b;
  }
  private void addViews(int w, int h) {
    view = new OverlayView(this, w, h);
    full = params(w, h, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
    full.alpha = .8f; /* Android 12+ blocks touch-through above 0.8 */
    wm.addView(view, full);
    bar = new LinearLayout(this);
    solve = button("SOLVE", v -> rescan(150));
    solve.setOnLongClickListener(v -> { auto = !auto; toast("Auto " + (auto ? "ON" : "OFF")); return true; });
    button("CAL", v -> {
      gen++; ui.removeCallbacks(scan); view.show(null);
      view.calibrating = !view.calibrating;
      if (view.calibrating) { full.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; full.alpha = 1; }
      else { view.save(); full.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; full.alpha = .8f; }
      wm.updateViewLayout(view, full);
      /* re-add the bar so it stays above the calibration layer */
      WindowManager.LayoutParams p = (WindowManager.LayoutParams) bar.getLayoutParams();
      wm.removeView(bar); wm.addView(bar, p); view.invalidate();
    });
    Button c = button("", null);
    SharedPreferences pref = getSharedPreferences("cal", 0);
    c.setText(label(pref.getInt("combo", -1)));
    c.setOnClickListener(v -> setCombo(c, pref.getInt("combo", -1) >= 10 ? -1 : pref.getInt("combo", -1) + 1));
    c.setOnLongClickListener(v -> { setCombo(c, -1); return true; });
    button("X", v -> stopSelf());
    bar.setOnTouchListener((v, e) -> {
      if (e.getAction() == MotionEvent.ACTION_OUTSIDE && auto && !view.calibrating) rescan(900);
      return false;
    });
    WindowManager.LayoutParams p = params(-2, -2, WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
    p.y = h / 20; wm.addView(bar, p);
  }
  private static String label(int n) { return n < 0 ? "C:OFF" : "C:" + n; }
  private void setCombo(Button c, int n) {
    getSharedPreferences("cal", 0).edit().putInt("combo", n).apply(); c.setText(label(n)); rescan(150);
  }
  private void rescan(int delay) {
    if (view.calibrating) return;
    gen++; ui.removeCallbacks(scan); view.show(null); solve.setText("SOLVE");
    ui.postDelayed(scan, delay);
  }
  private void onFrame(ImageReader r) {
    try (Image img = r.acquireLatestImage()) {
      if (img == null || wanted < 0) return;
      int g = wanted; wanted = -1; display.setSurface(null);
      boolean ok = board.read(img, view.box, getSharedPreferences("cal", 0).getInt("th", 60));
      Solver.Result res = ok ? solver.solve(board.board, board.pieces, getSharedPreferences("cal", 0).getInt("combo", -1)) : null;
      ui.post(() -> {
        if (g != gen) return;
        if (res == null) toast("Can't read tray. Check CAL, then rescan.");
        else if (res.total == 0) toast("No pieces found");
        else if (res.status == Solver.Status.NO_VALID_MOVE) toast("NO_VALID_MOVE");
        else if (res.status == Solver.Status.DEAD_END) toast("DEAD_END: only " + res.placed + " of " + res.total + " fit");
        view.show(res); solve.setText("RESCAN");
      });
    }
  }
  private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
  public void onDestroy() {
    ui.removeCallbacksAndMessages(null);
    if (view != null) { wm.removeView(view); wm.removeView(bar); }
    if (thread != null) thread.quit();
    if (display != null) display.release();
    if (reader != null) reader.close();
    if (projection != null) projection.stop();
  }
}
