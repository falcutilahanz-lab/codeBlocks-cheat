package com.hanz.blocksolver;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
import android.media.Image; import java.nio.ByteBuffer;
class BoardReader {
  long board; final long[] pieces = new long[3];
  private final int[] cell = new int[64];
  private ByteBuffer buf; private int row, px, w, h;
  private int rgb(float x, float y) {
    int o = Math.max(0, Math.min(h - 1, (int) y)) * row + Math.max(0, Math.min(w - 1, (int) x)) * px;
    return (buf.get(o) & 255) << 16 | (buf.get(o + 1) & 255) << 8 | (buf.get(o + 2) & 255);
  }
  private static int diff(int a, int b) {
    return Math.abs((a >> 16) - (b >> 16)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255));
  }
  /* false = a tray piece is not a known shape */
  boolean read(Image img, float[][] box, int th) {
    Image.Plane p = img.getPlanes()[0]; buf = p.getBuffer(); row = p.getRowStride(); px = p.getPixelStride();
    w = img.getWidth(); h = img.getHeight();
    float x0 = box[0][0] * w, y0 = box[0][1] * h, s = box[0][2] * w / 8;
    int bg = 0, min = 999999;
    for (int i = 0; i < 64; i++) {
      int c = cell[i] = rgb(x0 + (i % 8 + .5f) * s, y0 + (i / 8 + .5f) * s);
      int l = (c >> 16) + (c >> 8 & 255) + (c & 255);
      if (l < min) { min = l; bg = c; }
    }
    board = 0;
    for (int i = 0; i < 64; i++) if (diff(cell[i], bg) > th) board |= 1L << i;
    boolean ok = true;
    for (int k = 0; k < 3; k++) {
      float[] b = box[k + 1]; float l = b[0] * w, t = b[1] * h, size = b[2] * w, u = size / 5;
      int base = rgb(l + 2, t + 2);
      float ax = 1e9f, ay = 1e9f, bx = -1, by = -1;
      for (float y = t; y < t + size; y += 3) for (float x = l; x < l + size; x += 3)
        if (diff(rgb(x, y), base) > th) { ax = Math.min(ax, x); ay = Math.min(ay, y); bx = Math.max(bx, x); by = Math.max(by, y); }
      pieces[k] = 0;
      if (bx < 0) continue;
      /* a one-block-thick bar measures its own block size, so calibration error does not shorten it */
      float wide = bx - ax + 3, tall = by - ay + 3, thin = Math.min(wide, tall);
      float unit = thin < 1.35f * u && thin > .5f * u ? thin : u;
      int cols = Math.round(wide / unit), rows = Math.round(tall / unit);
      if (cols < 1 || rows < 1 || cols > 5 || rows > 5) { ok = false; continue; }
      float cw = (bx - ax) / cols, ch = (by - ay) / rows;
      for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++)
        if (diff(rgb(ax + (c + .5f) * cw, ay + (r + .5f) * ch), base) > th) pieces[k] |= 1L << (r * 8 + c);
      if (!Solver.SHAPES.containsKey(pieces[k])) ok = false;
    }
    return ok;
  }
}