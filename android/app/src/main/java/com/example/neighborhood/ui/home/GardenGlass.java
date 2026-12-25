package com.example.neighborhood.ui.home;

import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

public final class GardenGlass {
  public static final int GLASS_TINT = 0x83305653;
  public static final int NAV_TINT = 0xA4214546;
  private final View root;
  private final Bitmap garden;
  private final Bitmap softGarden;

  public GardenGlass(View root) { this(root, com.example.neighborhood.R.drawable.community_garden); }

  public GardenGlass(View root, int resource) {
    this.root = root;
    Resources resources = root.getResources();
    garden = BitmapFactory.decodeResource(resources, resource);
    int width = 40;
    softGarden = Bitmap.createScaledBitmap(garden, width,
        Math.max(1, width * garden.getHeight() / garden.getWidth()), true);
  }

  public Drawable backdrop() { return new Surface(root, false, 0, 0x630C3438); }

  public Drawable pane(View target, float radiusDp, int tint) {
    return new Surface(target, true, radiusDp * root.getResources().getDisplayMetrics().density, tint);
  }

  private final class Surface extends Drawable {
    private final View target;
    private final boolean glass;
    private final float radius;
    private final int tint;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private final RectF bounds = new RectF(), image = new RectF();
    private final int[] origin = new int[2], location = new int[2];

    Surface(View target, boolean glass, float radius, int tint) {
      this.target = target;
      this.glass = glass;
      this.radius = radius;
      this.tint = tint;
    }

    @Override public void draw(Canvas canvas) {
      int w = root.getWidth(), h = root.getHeight();
      if (w == 0 || h == 0) return;
      root.getLocationInWindow(origin);
      target.getLocationInWindow(location);
      float scale = Math.max(w / (float) garden.getWidth(), h / (float) garden.getHeight());
      float iw = garden.getWidth() * scale, ih = garden.getHeight() * scale;
      // 换算到当前视图坐标，让模糊图与底图对齐。
      float x = (w - iw) / 2 + origin[0] - location[0];
      float y = (h - ih) / 2 + origin[1] - location[1];
      image.set(x, y, x + iw, y + ih);
      bounds.set(getBounds());
      canvas.save();
      clip.reset();
      clip.addRoundRect(bounds, radius, radius, Path.Direction.CW);
      canvas.clipPath(clip);
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(Color.WHITE);
      canvas.drawBitmap(glass ? softGarden : garden, null, image, paint);
      canvas.drawColor(0x330A3138);
      canvas.drawColor(tint);
      if (glass) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(root.getResources().getDisplayMetrics().density);
        paint.setColor(0x55D5F1E6);
        canvas.drawRoundRect(bounds, radius, radius, paint);
      }
      canvas.restore();
    }
    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
  }
}
