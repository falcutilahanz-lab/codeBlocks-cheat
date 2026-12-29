package com.hanz.blocksolver;
import android.app.*; import android.content.*; import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*;
import java.util.*;
class Solver {
  enum Status { OK, DEAD_END, NO_VALID_MOVE }
  static class Result { Status status = Status.OK; int placed, total; final int[] slot = new int[3]; final long[] move = new long[3]; }
  /* board after placing m and clearing full lines */
  static long apply(long board, long m) {
    long b = board | m, clear = 0;
    for (int j = 0; j < 8; j++) {
      long row = 0xFFL << (8 * j), col = COL << j;
      if ((b & row) == row) clear |= row;
      if ((b & col) == col) clear |= col;
    }
    return b & ~clear;
  }
  static final HashMap<Long, long[]> SHAPES = new HashMap<>();
  static final long COL = 0x0101010101010101L;
  static {
    for (String s : new String[]{"1","11","111","1111","11111","11/11","111/111","111/111/111","11/10",
        "111/100","111/001","111/010","110/011","011/110","111/100/100","10/01","100/010/001"}) {
      String[] g = s.split("/");
      for (int t = 0; t < 8; t++) {
        int h = g.length, w = g[0].length(), H = (t & 4) != 0 ? w : h, W = (t & 4) != 0 ? h : w;
        long m = 0;
        for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) if (g[r].charAt(c) == '1') {
          int y = (t & 1) != 0 ? h - 1 - r : r, x = (t & 2) != 0 ? w - 1 - c : c;
          m |= 1L << ((t & 4) != 0 ? x * 8 + y : y * 8 + x);
        }
        long[] all = new long[(9 - H) * (9 - W)]; int n = 0;
        for (int r = 0; r <= 8 - H; r++) for (int c = 0; c <= 8 - W; c++) all[n++] = m << (r * 8 + c);
        SHAPES.put(m, all);
      }
    }
  }
  private static final int GRACE = 2, BEAM = 300, MAX = BEAM * 3 * 64;
  private static class Layer {
    final long[] b, m1, m2, m3; final int[] used, s1, s2, s3, bonus, streak, miss;
    Layer(int n) { b = new long[n]; m1 = new long[n]; m2 = new long[n]; m3 = new long[n]; s2 = new int[n]; s3 = new int[n]; used = new int[n]; s1 = new int[n]; bonus = new int[n]; streak = new int[n]; miss = new int[n]; }
  }
  private final Layer beam = new Layer(BEAM), next = new Layer(MAX);
  private final long[] order = new long[MAX];

  /* combo: current streak, or -1 when tracking is off */
  Result solve(long board, long[] pieces, int combo) {
    Result out = new Result();
    for (long p : pieces) if (p != 0) out.total++;
    beam.b[0] = board; beam.used[0] = 0; beam.bonus[0] = 0; beam.m1[0] = beam.m2[0] = beam.m3[0] = 0; beam.streak[0] = Math.max(0, combo); beam.miss[0] = 0;
    int size = 1;
    for (int d = 0; d < out.total; d++) {
      int n = 0;
      for (int i = 0; i < size; i++) for (int k = 0; k < 3; k++) {
        if (pieces[k] == 0 || (beam.used[i] >> k & 1) != 0) continue;
        for (long m : SHAPES.get(pieces[k])) {
          long b = beam.b[i];
          if ((b & m) != 0) continue;
          b |= m; long clear = 0; int lines = 0;
          for (int j = 0; j < 8; j++) {
            long row = 0xFFL << (8 * j), col = COL << j;
            if ((b & row) == row) { clear |= row; lines++; }
            if ((b & col) == col) { clear |= col; lines++; }
          }
          boolean cross = false, anyRow = false;
          for (int j = 0; j < 8; j++) anyRow |= (clear & 0xFFL << (8 * j)) == 0xFFL << (8 * j) && (b & 0xFFL << (8 * j)) != 0;
          for (int j = 0; j < 8; j++) cross |= anyRow && (clear & COL << j) == COL << j;
          b &= ~clear;
          int streak = beam.streak[i], miss = beam.miss[i], gain = 0;
          if (lines > 0) {
            streak++; miss = 0;
            gain = 100 * lines * lines * (cross ? 3 : 2) / 2 + 40 * Math.min(streak, 10) * lines;
          } else if (++miss > GRACE) streak = 0;
          next.streak[n] = streak; next.miss[n] = miss;
          next.b[n] = b; next.used[n] = beam.used[i] | 1 << k;
          next.bonus[n] = beam.bonus[i] + gain;
          next.s1[n] = d == 0 ? k : beam.s1[i];
          next.m1[n] = d == 0 ? m : beam.m1[i];
          next.m2[n] = d == 1 ? m : beam.m2[i];
          next.m3[n] = d == 2 ? m : beam.m3[i];
          next.s2[n] = d == 1 ? k : beam.s2[i];
          next.s3[n] = d == 2 ? k : beam.s3[i];
          int score = next.bonus[n] + eval(b) + (combo >= 0 && streak > 0 ? 25 * Math.min(streak, 10) - 10 * miss : 0);
          order[n] = ((long) (score + 1000000) << 20) | n;
          n++;
        }
      }
      if (n == 0) break;
      Arrays.sort(order, 0, n);
      size = 0;
      for (int q = n - 1; q >= 0 && size < BEAM; q--) {
        int i = (int) (order[q] & 0xFFFFF); boolean dup = false;
        for (int j = 0; j < size && !dup; j++) dup = beam.b[j] == next.b[i] && beam.used[j] == next.used[i]
            && beam.streak[j] == next.streak[i] && beam.miss[j] == next.miss[i];
        if (dup) continue;
        beam.b[size] = next.b[i]; beam.used[size] = next.used[i]; beam.bonus[size] = next.bonus[i];
        beam.streak[size] = next.streak[i]; beam.miss[size] = next.miss[i]; beam.s1[size] = next.s1[i]; beam.m1[size] = next.m1[i]; beam.m2[size] = next.m2[i];
        beam.m3[size] = next.m3[i]; beam.s2[size] = next.s2[i]; beam.s3[size] = next.s3[i]; size++;
      }
      out.placed = d + 1; out.slot[0] = beam.s1[0]; out.slot[1] = beam.s2[0]; out.slot[2] = beam.s3[0];
      out.move[0] = beam.m1[0]; out.move[1] = beam.m2[0]; out.move[2] = beam.m3[0];
    }
    if (out.placed < out.total) exhaustive(board, pieces, 0, 0, new long[3], new int[3], out);
    out.status = out.total > 0 && out.placed == 0 ? Status.NO_VALID_MOVE
        : out.placed < out.total ? Status.DEAD_END : Status.OK;
    return out;
  }
  /* full search so a beam miss is never reported as a dead end */
  private boolean exhaustive(long board, long[] pieces, int used, int d, long[] path, int[] slot, Result out) {
    if (d > out.placed) { out.placed = d; System.arraycopy(path, 0, out.move, 0, 3); System.arraycopy(slot, 0, out.slot, 0, 3); }
    if (d == out.total) return true;
    for (int k = 0; k < 3; k++) {
      if (pieces[k] == 0 || (used >> k & 1) != 0) continue;
      for (long m : SHAPES.get(pieces[k])) {
        if ((board & m) != 0) continue;
        long b = board | m, clear = 0;
        for (int j = 0; j < 8; j++) {
          long row = 0xFFL << (8 * j), col = COL << j;
          if ((b & row) == row) clear |= row;
          if ((b & col) == col) clear |= col;
        }
        path[d] = m; slot[d] = k;
        if (exhaustive(b & ~clear, pieces, used | 1 << k, d + 1, path, slot, out)) return true;
      }
    }
    return false;
  }
  private static long near(long e) {
    return e << 8 | e >>> 8 | (e & ~COL) >>> 1 | (e & ~(COL << 7)) << 1;
  }
  private static int eval(long b) {
    long e = ~b, a = (e & ~COL) >>> 1, c = (e & ~(COL << 7)) << 1, u = e << 8, v = e >>> 8;
    long any = a | c | u | v, two = (a & c) | (u & v) | ((a | c) & (u | v));
    long one = e & any & ~two;
    int fit = 0;
    for (int r = 0; r < 6; r++) for (int x = 0; x < 6; x++) if ((b & (0x070707L << (r * 8 + x))) == 0) fit++;
    return -6 * Long.bitCount(b) - 40 * Long.bitCount(e & ~near(e)) - 10 * Long.bitCount(one & near(one))
        - 3 * (Long.bitCount((b ^ b >>> 1) & ~(COL << 7)) + Long.bitCount((b ^ b >>> 8) & 0x00FFFFFFFFFFFFFFL))
        + 5 * fit - (fit == 0 ? 400 : fit < 3 ? 100 : 0);
  }
}