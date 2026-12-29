package com.hanz.blocksolver;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
class OverlayView extends View {
  /* boxes: board, tray1..3 as {x, y, size}; x,size are fractions of width, y of height */
  final float[][] box = {{.06f,.23f,.88f},{.04f,.70f,.29f},{.355f,.70f,.29f},{.67f,.70f,.29f}};
  boolean calibrating; private Solver.Result res; private int step;
  private final Paint paint = new Paint(1); private final RectF r = new RectF(); private final int[] loc = new int[2];
  private int sel = -1; private boolean resize; private float lx, ly; final int sw, sh;
  OverlayView(Context c, int w, int h) {
    super(c); sw = w; sh = h; SharedPreferences p = c.getSharedPreferences("cal", 0);
    for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) box[i][k] = p.getFloat("b" + i + k, box[i][k]);
  }
  void save() {
    SharedPreferences.Editor e = getContext().getSharedPreferences("cal", 0).edit();
    for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) e.putFloat("b" + i + k, box[i][k]);
    e.apply();
  }
  void show(Solver.Result x, int from) { res = x; step = from; invalidate(); }
  /* outlines only: cell centers stay clear so the scanner can read the board under them */
  private void cells(Canvas c, long m, int color, float in) {
    float s = box[0][2] * sw / 8; paint.setColor(color);
    paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(6);
    for (; m != 0; m &= m - 1) {
      int i = Long.numberOfTrailingZeros(m);
      float x = box[0][0] * sw + (i % 8) * s, y = box[0][1] * sh + (i / 8) * s;
      r.set(x + in, y + in, x + s - in, y + s - in); c.drawRoundRect(r, 8, 8, paint);
    }
    paint.setStyle(Paint.Style.FILL);
  }
  private void frame(Canvas c, int i, int color) {
    float[] b = box[i]; float out = calibrating ? 0 : 8; /* outside the scanned area */
    float x = b[0] * sw - out, y = b[1] * sh - out, s = b[2] * sw + 2 * out;
    paint.setColor(color); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(5);
    c.drawRect(x, y, x + s, y + s, paint);
    paint.setStyle(Paint.Style.FILL);
    if (calibrating) c.drawCircle(x + s, y + s, 24, paint);
  }
  protected void onDraw(Canvas c) {
    getLocationOnScreen(loc); c.translate(-loc[0], -loc[1]);
    if (calibrating) {
      for (int i = 0; i < 4; i++) frame(c, i, Color.YELLOW);
      float s = box[0][2] * sw / 8; paint.setColor(Color.YELLOW);
      for (int i = 1; i < 8; i++) {
        float x = box[0][0] * sw + i * s, y = box[0][1] * sh + i * s;
        c.drawLine(x, box[0][1] * sh, x, box[0][1] * sh + 8 * s, paint);
        c.drawLine(box[0][0] * sw, y, box[0][0] * sw + 8 * s, y, paint);
      }
    } else if (res != null && step < res.placed) {
      int[] color = {0xFF00FF66, 0xFF00BFFF, 0xFFFF9800};
      for (int i = res.placed - 1; i >= step; i--) cells(c, res.move[i], color[i - step], 6 + 8 * (i - step));
      frame(c, res.slot[step] + 1, color[0]);
    }
  }
  public boolean onTouchEvent(MotionEvent e) {
    if (!calibrating) return false;
    float x = e.getRawX(), y = e.getRawY();
    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
      sel = -1;
      for (int i = 0; i < 4; i++) {
        float l = box[i][0] * sw, t = box[i][1] * sh, s = box[i][2] * sw;
        resize = Math.hypot(x - l - s, y - t - s) < 50;
        if (resize || (x >= l && x <= l + s && y >= t && y <= t + s)) { sel = i; break; }
      }
    } else if (sel >= 0 && e.getActionMasked() == MotionEvent.ACTION_MOVE) {
      if (resize) box[sel][2] = Math.max(.1f, box[sel][2] + (x - lx) / sw);
      else { box[sel][0] += (x - lx) / sw; box[sel][1] += (y - ly) / sh; }
      invalidate();
    }
    lx = x; ly = y; return true;
  }
}