package com.cards.launcher;

import android.animation.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.LruCache;
import android.view.*;
import android.widget.EditText;
import java.util.*;

public class MainActivity extends Activity {
  static final String[] RANKS = {"A","K","Q","J","10","9","8","7","6","5","4","3","2"};
  static final String[] SUITS = {"♠\uFE0E","♥\uFE0E","♦\uFE0E","♣\uFE0E"};
  static final int GOLD = 0xFFB8933F, IVORY = 0xFFF6F0E1;
  final List<ResolveInfo> apps = new ArrayList<>();
  SharedPreferences prefs;
  Deck deck;
  AudioTrack swish, whoosh;
  int index;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("deck", 0);
    index = prefs.getInt("index", 0);
    swish = sound(false);
    whoosh = sound(true);
    if (Build.VERSION.SDK_INT >= 28)
      getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
    setContentView(deck = new Deck(this));
  }

  @Override public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
  }

  @Override protected void onResume() { super.onResume(); load(); }
  @Override protected void onPause() { super.onPause(); prefs.edit().putInt("index", index).apply(); }
  @Override public void onBackPressed() {}
  @Override protected void onDestroy() { swish.release(); whoosh.release(); super.onDestroy(); }

  String pkg(ResolveInfo r) { return r.activityInfo.packageName; }
  String name(ResolveInfo r) { return prefs.getString("name:" + pkg(r), r.loadLabel(getPackageManager()).toString()); }

  void load() {
    apps.clear();
    for (ResolveInfo r : getPackageManager().queryIntentActivities(
        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
      if (!pkg(r).equals(getPackageName()) && !prefs.getBoolean("hide:" + pkg(r), false)) apps.add(r);
    apps.sort((a, b) -> name(a).compareToIgnoreCase(name(b)));
    index = apps.isEmpty() ? 0 : index % apps.size();
    deck.cache.evictAll();
    deck.reset();
  }

  AudioTrack sound(boolean launch) {
    int rate = 22050, n = launch ? rate / 2 : rate / 6;
    short[] s = new short[n];
    Random r = new Random(7);
    double low = 0, phase = 0;
    for (int i = 0; i < n; i++) {
      double t = (double) i / n, env = Math.sin(Math.PI * t) * (1 - t);
      low += (r.nextDouble() * 2 - 1 - low) * (0.15 + 0.6 * t);
      phase += 2 * Math.PI * (200 + 1400 * t * t) / rate;
      s[i] = (short) ((launch ? Math.sin(phase) * 0.6 + low * 0.4 : low) * env * 22000);
    }
    AudioTrack a = new AudioTrack.Builder()
        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(n * 2).build();
    a.write(s, 0, n);
    return a;
  }
  void play(AudioTrack a) { if (!prefs.getBoolean("sound", true)) return; a.stop(); a.reloadStaticData(); a.play(); }

  void choose(String title, String[] items, java.util.function.IntConsumer pick) {
    new AlertDialog.Builder(this).setTitle(title).setItems(items, (d, i) -> pick.accept(i)).show();
  }
  void set(String key, int v) { prefs.edit().putInt(key, v).apply(); load(); }

  static final String DEVELOPER = "الجميل";

  // التطبيق المثبت في خانة الشريط السفلي
  String dockPkg(int i) {
    String saved = prefs.getString("dock" + i, null);
    if (saved != null) return saved;
    if (i > 1) return new String[]{"com.android.chrome", "com.whatsapp", "com.facebook.katana"}[i - 2];
    Intent in = new Intent(i == 0 ? Intent.ACTION_DIAL : android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    ResolveInfo r = getPackageManager().resolveActivity(in, PackageManager.MATCH_DEFAULT_ONLY);
    return r == null ? "" : r.activityInfo.packageName;
  }

  void pickDock(int slot) {
    List<ResolveInfo> all = getPackageManager().queryIntentActivities(
        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    all.sort((a, b) -> name(a).compareToIgnoreCase(name(b)));
    String[] names = new String[all.size() + 1];
    names[0] = "— خانة فارغة —";
    for (int i = 0; i < all.size(); i++) names[i + 1] = name(all.get(i));
    choose("تطبيق الخانة " + (slot + 1), names, i -> {
      prefs.edit().putString("dock" + slot, i == 0 ? "" : pkg(all.get(i - 1))).apply();
      deck.invalidate();
    });
  }

  void settings() {
    boolean sound = prefs.getBoolean("sound", true);
    choose("الإعدادات — تطوير: " + DEVELOPER, new String[]{
        sound ? "🔊 إيقاف صوت المؤثرات" : "🔇 تشغيل صوت المؤثرات",
        "📌 تخصيص التطبيقات الثابتة", "إظهار التطبيقات المخفية", "تعيين كلانشر افتراضي", "🎮 لعبة Bubble Shooter 3D", "ℹ️ حول المطور"}, i -> {
      if (i == 0) prefs.edit().putBoolean("sound", !sound).apply();
      else if (i == 1) {
        String[] slots = new String[5];
        for (int k = 0; k < 5; k++) slots[k] = "الخانة " + (k + 1);
        choose("اختر الخانة", slots, this::pickDock);
      } else if (i == 2) {
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : prefs.getAll().keySet()) if (k.startsWith("hide:")) ed.remove(k);
        ed.apply(); load();
      } else if (i == 3) startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
      else if (i == 4) startActivity(new Intent(this, GameActivity.class));
      else new AlertDialog.Builder(this).setTitle("Royal Cards")
          .setMessage("تصميم وتطوير: " + DEVELOPER + "\nالإصدار 4.0").setPositiveButton("حسناً", null).show();
    });
  }

  void menu() {
    ResolveInfo app = apps.get(index);
    String p = pkg(app);
    choose(name(app), new String[]{"تغيير الرقم", "تغيير النوع والإطار", "تغيير الاسم", "صورة من المعرض",
        "العودة للتصميم الأصلي", "إخفاء التطبيق", "معلومات / حذف", "⚙️ الإعدادات"}, i -> {
      if (i == 0) choose("الرقم", RANKS, v -> set("rank:" + p, v));
      else if (i == 1) choose("النوع", new String[]{"بستوني ♠", "قلب ♥", "ديناري ♦", "سباتي ♣"}, v -> set("suit:" + p, v));
      else if (i == 2) {
        EditText e = new EditText(this);
        e.setText(name(app));
        new AlertDialog.Builder(this).setTitle("الاسم").setView(e).setPositiveButton("حفظ", (d, w) -> {
          prefs.edit().putString("name:" + p, e.getText().toString().trim()).apply(); load();
        }).show();
      } else if (i == 3) {
        prefs.edit().putString("pending", p).apply();
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1);
      } else if (i == 4) {
        prefs.edit().remove("img:" + p).remove("rank:" + p).remove("suit:" + p).remove("name:" + p).apply(); load();
      } else if (i == 5) { prefs.edit().putBoolean("hide:" + p, true).apply(); load(); }
      else if (i == 6) startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)));
      else settings();
    });
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (res != RESULT_OK || data == null || data.getData() == null) return;
    Uri u = data.getData();
    getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    prefs.edit().putString("img:" + prefs.getString("pending", ""), u.toString()).apply();
  }

  class Deck extends View {
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final LruCache<String, Bitmap> cache = new LruCache<>(4);
    final List<float[]> sparks = new ArrayList<>();
    final Random rnd = new Random();
    float dx, dy, sx, sy;
    boolean busy, held;
    int slot = -1;
    final Runnable hold = () -> { held = true; reset(); performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); if (slot >= 0) pickDock(slot); else menu(); };

    Deck(Context c) { super(c); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { cache.evictAll(); }
    void reset() { dx = dy = 0; busy = false; invalidate(); }

    void fill(Canvas c, Path path, int color) {
      p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(path, p);
    }
    void line(Canvas c, Path path, int color, float width) {
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width); p.setColor(color); c.drawPath(path, p);
      p.setStyle(Paint.Style.FILL);
    }
    void text(Canvas c, String s, float x, float y, float size, int color) {
      p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextSize(size); p.setTextAlign(Paint.Align.CENTER);
      p.setTypeface(Typeface.create(Typeface.SERIF, Typeface.NORMAL));
      c.drawText(s, x, y, p);
    }

    // شكل النوع: بستوني، قلب، ديناري، سباتي
    Path shape(int suit, float x, float y, float r) {
      Path q = new Path();
      if (suit == 0) {
        q.moveTo(x, y - r * 1.35f);
        q.cubicTo(x + r * .5f, y - r * .7f, x + r * 1.45f, y - r * .3f, x + r * 1.2f, y + r * .5f);
        q.cubicTo(x + r, y + r * 1.1f, x + r * .4f, y + r, x + r * .12f, y + r * .7f);
        q.lineTo(x + r * .55f, y + r * 1.4f); q.lineTo(x - r * .55f, y + r * 1.4f); q.lineTo(x - r * .12f, y + r * .7f);
        q.cubicTo(x - r * .4f, y + r, x - r, y + r * 1.1f, x - r * 1.2f, y + r * .5f);
        q.cubicTo(x - r * 1.45f, y - r * .3f, x - r * .5f, y - r * .7f, x, y - r * 1.35f);
      } else if (suit == 1) {
        q.moveTo(x, y + r * 1.3f);
        q.cubicTo(x - r * 2.1f, y - r * .1f, x - r * .8f, y - r * 1.8f, x, y - r * .6f);
        q.cubicTo(x + r * .8f, y - r * 1.8f, x + r * 2.1f, y - r * .1f, x, y + r * 1.3f);
      } else if (suit == 2) {
        q.moveTo(x, y - r * 1.45f); q.lineTo(x + r * 1.15f, y); q.lineTo(x, y + r * 1.45f); q.lineTo(x - r * 1.15f, y);
      } else {
        q.addCircle(x, y - r * .6f, r * .68f, Path.Direction.CW);
        for (int side = -1; side <= 1; side += 2) {
          Path leaf = new Path();
          leaf.addCircle(x + side * r * .7f, y + r * .35f, r * .68f, Path.Direction.CW);
          q.op(leaf, Path.Op.UNION);
        }
        Path stem = new Path();
        stem.moveTo(x, y - r * .2f); stem.lineTo(x + r * .55f, y + r * 1.4f); stem.lineTo(x - r * .55f, y + r * 1.4f); stem.close();
        q.op(stem, Path.Op.UNION);
      }
      q.close();
      return q;
    }

    Path spiral(float x, float y, float r, int dir) {
      Path q = new Path();
      for (int i = 0; i <= 40; i++) {
        double a = dir * i * .33;
        float d = r * (1 - i / 48f), px = x + (float) Math.cos(a) * d, py = y + (float) Math.sin(a) * d;
        if (i == 0) q.moveTo(px, py); else q.lineTo(px, py);
      }
      return q;
    }

    void gold(Canvas c, Path path, float width) {
      line(c, path, 0xFF2B1F0C, width * 1.9f);
      p.setShader(new LinearGradient(0, 0, 220, 180, new int[]{0xFF8A6A25, 0xFFF3D98B, 0xFF9C7A2E}, null, Shader.TileMode.MIRROR));
      line(c, path, Color.WHITE, width);
      p.setShader(null);
    }

    // زخرفة الزاوية: عجلة ولفائف ذهبية
    void corner(Canvas c, float right, float top, float u) {
      float x = right - 145 * u, y = top + 145 * u;
      Path q = new Path();
      q.addCircle(x, y, 82 * u, Path.Direction.CW);
      q.addCircle(x, y, 20 * u, Path.Direction.CW);
      for (int i = 0; i < 10; i++) {
        double a = i * Math.PI / 5;
        float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
        q.moveTo(x + cos * 20 * u, y + sin * 20 * u);
        q.quadTo(x + (cos - sin * .35f) * 55 * u, y + (sin + cos * .35f) * 55 * u, x + cos * 80 * u, y + sin * 80 * u);
      }
      for (int i = 0; i < 3; i++) {
        float step = (125 + i * 80) * u, size = (48 - i * 11) * u;
        q.addPath(spiral(x - step, y - 75 * u, size, 1));
        q.addPath(spiral(x + 75 * u, y + step, size, -1));
      }
      q.moveTo(x - 60 * u, y - 70 * u); q.quadTo(x - 200 * u, y - 165 * u, x - 370 * u, y - 100 * u);
      q.moveTo(x + 70 * u, y + 60 * u); q.quadTo(x + 165 * u, y + 200 * u, x + 100 * u, y + 370 * u);
      gold(c, q, 9 * u);
    }

    // جوهرة مضلعة داخل شكل النوع
    void gem(Canvas c, Path clip, int suit, float x, float y, float r) {
      int base = new int[]{0xFFE0101C, 0xFFE0101C, 0xFF1553D6, 0xFF0C9A55}[suit];
      c.save();
      c.clipPath(clip);
      c.drawColor(0xFF22060A);
      Random f = new Random(11);
      float[][] ring = new float[3][24];
      for (int k = 0; k < 2; k++)
        for (int i = 0; i < 12; i++) {
          double a = (i + k * .5) * Math.PI / 6;
          float d = r * (k == 0 ? .65f : 1.8f) * (.85f + f.nextFloat() * .3f);
          ring[k][i * 2] = x + (float) Math.cos(a) * d;
          ring[k][i * 2 + 1] = y + (float) Math.sin(a) * d;
        }
      for (int i = 0; i < 12; i++) {
        int j = i * 2, n = (i + 1) % 12 * 2;
        float[][] tris = {
            {x, y, ring[0][j], ring[0][j + 1], ring[0][n], ring[0][n + 1]},
            {ring[0][j], ring[0][j + 1], ring[1][j], ring[1][j + 1], ring[0][n], ring[0][n + 1]},
            {ring[0][n], ring[0][n + 1], ring[1][j], ring[1][j + 1], ring[1][n], ring[1][n + 1]}};
        for (float[] t : tris) {
          float light = .18f + f.nextFloat() * .82f;
          Path q = new Path();
          q.moveTo(t[0], t[1]); q.lineTo(t[2], t[3]); q.lineTo(t[4], t[5]); q.close();
          fill(c, q, Color.rgb((int) (Color.red(base) * light), (int) (Color.green(base) * light), (int) (Color.blue(base) * light)));
        }
      }
      Path shine = new Path();
      shine.moveTo(x - r * .1f, y - r * .95f); shine.lineTo(x - r * .65f, y - r * .05f); shine.lineTo(x - r * .1f, y - r * .4f); shine.close();
      fill(c, shine, 0xCCEAF4FF);
      c.restore();
    }

    Bitmap render(ResolveInfo app) {
      String key = pkg(app);
      Bitmap b = cache.get(key);
      if (b != null) return b;
      int w = getWidth(), h = getHeight();
      b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      Canvas c = new Canvas(b);
      float u = w / 1000f, x = w / 2f, ch = h - 220 * u, y = ch * .46f, r = 250 * u;
      p.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFFF4F3EE, 0xFFDCDAD3, 0xFFB9B7B0}, null, Shader.TileMode.CLAMP));
      c.drawRect(0, 0, w, h, p);
      p.setShader(null);
      String img = prefs.getString("img:" + key, null);
      if (img != null) {
        try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse(img))) {
          BitmapFactory.Options o = new BitmapFactory.Options();
          o.inJustDecodeBounds = true;
          try (java.io.InputStream probe = getContentResolver().openInputStream(Uri.parse(img))) {
            BitmapFactory.decodeStream(probe, null, o);
          }
          o.inSampleSize = 1;
          while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
          o.inJustDecodeBounds = false;
          Bitmap pic = BitmapFactory.decodeStream(in, null, o);
          float k = Math.max((float) w / pic.getWidth(), (float) h / pic.getHeight());
          float pw = pic.getWidth() * k / 2, ph = pic.getHeight() * k / 2;
          c.drawBitmap(pic, null, new RectF(x - pw, h / 2f - ph, x + pw, h / 2f + ph), p);
        } catch (Exception e) { img = null; }
      }
      int hash = Math.floorMod(key.hashCode(), 52);
      int rank = prefs.getInt("rank:" + key, hash % 13), suit = prefs.getInt("suit:" + key, hash / 13);
      String label = name(app);
      if (label.length() > 18) label = label.substring(0, 17) + "…";
      if (img == null) {
        int ink = suit == 1 || suit == 2 ? 0xFFA3101A : 0xFF0E0C0A;
        for (int turn = 0; turn < 2; turn++) {
          c.save();
          c.rotate(turn * 180, x, ch / 2f);
          corner(c, w, 40 * u, u);
          text(c, RANKS[rank], 120 * u, 250 * u, 165 * u, ink);
          text(c, SUITS[suit], 120 * u, 370 * u, 125 * u, ink);
          text(c, SUITS[suit], 295 * u, 345 * u, 230 * u, ink);
          c.restore();
        }
        Path outer = shape(suit, x, y, r), inner = shape(suit, x, y - r * .03f, r * .68f);
        p.setShadowLayer(35 * u, 8 * u, 22 * u, 0x99000000);
        fill(c, outer, 0xFF17120B);
        p.clearShadowLayer();
        c.save();
        c.clipPath(outer);
        c.clipOutPath(inner);
        int row = 0;
        for (float sy = y - r * 1.4f; sy < y + r * 1.5f; sy += 66 * u, row++)
          for (float sx = x - r * 1.5f + row % 2 * 33 * u; sx < x + r * 1.5f; sx += 66 * u)
            line(c, spiral(sx, sy, 29 * u, row % 2 * 2 - 1), 0xFFB8933F, 5 * u);
        c.restore();
        gem(c, inner, suit, x, y, r * .75f);
        gold(c, outer, 14 * u);
        gold(c, inner, 11 * u);
        Path flourish = spiral(x - 40 * u, y + r * 1.57f, 36 * u, -1);
        flourish.addPath(spiral(x + 40 * u, y + r * 1.57f, 36 * u, 1));
        gold(c, flourish, 8 * u);
        Path circle = new Path();
        circle.addCircle(x, y, 105 * u, Path.Direction.CW);
        fill(c, circle, IVORY);
        c.save();
        c.clipPath(circle);
        Drawable icon = app.loadIcon(getPackageManager());
        int s = (int) (105 * u);
        icon.setBounds((int) x - s, (int) y - s, (int) x + s, (int) y + s);
        icon.draw(c);
        c.restore();
        gold(c, circle, 12 * u);
        text(c, label, x, y + r * 1.95f, 90 * u, 0xFF1C160E);
      } else {
        p.setColor(0xDDF6F0E1);
        c.drawRoundRect(170 * u, ch - 390 * u, w - 170 * u, ch - 270 * u, 30 * u, 30 * u, p);
        text(c, label, x, ch - 305 * u, 82 * u, 0xFF2A2118);
      }
      cache.put(key, b);
      return b;
    }

    @Override protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight();
      c.drawColor(Color.BLACK);
      int n = apps.size();
      if (n == 0) return;
      if (dx != 0 || dy != 0) c.drawBitmap(render(apps.get((index + 1) % n)), 0, 0, p);
      c.save();
      c.translate(dx, dy);
      c.rotate(dx / w * 14, w / 2, h);
      c.drawBitmap(render(apps.get(index)), 0, 0, p);
      c.restore();
      dock(c);
      for (Iterator<float[]> it = sparks.iterator(); it.hasNext(); ) {
        float[] s = it.next();
        s[0] += s[2]; s[1] += s[3]; s[3] += .6f; s[4] -= .025f;
        if (s[4] <= 0) { it.remove(); continue; }
        p.setColor(Color.argb((int) (s[4] * 255), 255, 200, 80));
        c.drawCircle(s[0], s[1], 3 + s[4] * 8, p);
      }
      if (!sparks.isEmpty()) postInvalidateOnAnimation();
    }

    void dock(Canvas c) {
      float w = getWidth(), h = getHeight(), u = w / 1000f, top = h - 220 * u;
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xF2140E08);
      c.drawRect(0, top, w, h, p);
      p.setColor(GOLD);
      c.drawRect(0, top, w, top + 6 * u, p);
      for (int i = 0; i < 5; i++) {
        float x = w * (i + .5f) / 5, y = top + 108 * u;
        Path ring = new Path();
        ring.addCircle(x, y, 80 * u, Path.Direction.CW);
        fill(c, ring, IVORY);
        try {
          Drawable icon = getPackageManager().getApplicationIcon(dockPkg(i));
          int s = (int) (64 * u);
          icon.setBounds((int) x - s, (int) y - s, (int) x + s, (int) y + s);
          icon.draw(c);
        } catch (PackageManager.NameNotFoundException e) {
          text(c, "+", x, y + 35 * u, 100 * u, GOLD);
        }
        line(c, ring, GOLD, 9 * u);
      }
    }

    void openDock(int i) {
      Intent in = getPackageManager().getLaunchIntentForPackage(dockPkg(i));
      if (in == null) { pickDock(i); return; }
      play(whoosh);
      startActivity(in);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
      if (busy || apps.isEmpty()) return true;
      float w = getWidth(), h = getHeight();
      int action = e.getAction();
      if (action == MotionEvent.ACTION_DOWN) {
        sx = e.getX(); sy = e.getY(); held = false; postDelayed(hold, 550);
        slot = sy > h - w * .22f ? Math.min(4, (int) (sx * 5 / w)) : -1;
      } else if (slot >= 0) {
        if (action == MotionEvent.ACTION_UP) { removeCallbacks(hold); if (!held) openDock(slot); }
        else if (action == MotionEvent.ACTION_CANCEL || Math.abs(e.getY() - sy) > w * .1f) { removeCallbacks(hold); held = true; }
      } else if (action == MotionEvent.ACTION_MOVE && !held) {
        float mx = e.getX() - sx, my = e.getY() - sy;
        if (Math.hypot(mx, my) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
          removeCallbacks(hold); dx = mx; dy = my; invalidate();
        }
      } else if (action == MotionEvent.ACTION_CANCEL) {
        removeCallbacks(hold); reset();
      } else if (action == MotionEvent.ACTION_UP && !held) {
        removeCallbacks(hold);
        if (dy < -h * .16f && -dy > Math.abs(dx)) launch();
        else if (dx > w * .25f) {
          play(swish);
          move(w * 1.5f, dy, () -> { index = (index + 1) % apps.size(); reset(); });
        } else if (dx < -w * .25f) {
          play(swish);
          index = (index - 1 + apps.size()) % apps.size();
          dx = w * 1.3f; dy = 0;
          move(0, 0, this::reset);
        } else if (dy > h * .16f) {
          reset();
          String[] names = new String[apps.size()];
          for (int i = 0; i < names.length; i++) names[i] = name(apps.get(i));
          choose("كل التطبيقات", names, i -> { index = i; reset(); });
        } else move(0, 0, this::reset);
      }
      return true;
    }

    void move(float tx, float ty, Runnable end) {
      busy = true;
      float fx = dx, fy = dy;
      ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(260);
      a.addUpdateListener(v -> { float t = (float) v.getAnimatedValue(); dx = fx + (tx - fx) * t; dy = fy + (ty - fy) * t; invalidate(); });
      a.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator x) { end.run(); } });
      a.start();
    }

    void launch() {
      ActivityInfo info = apps.get(index).activityInfo;
      play(whoosh);
      performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
      for (int i = 0; i < 140; i++)
        sparks.add(new float[]{getWidth() / 2f, getHeight() * .7f, rnd.nextFloat() * 28 - 14, rnd.nextFloat() * -30 + 4, 1});
      move(0, -getHeight() * 1.2f, () -> {
        try {
          startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
              .setClassName(info.packageName, info.name)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Exception ex) { reset(); }
        postDelayed(this::reset, 700);
      });
    }
  }
}
