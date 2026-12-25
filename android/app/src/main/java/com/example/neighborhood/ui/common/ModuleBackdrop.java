package com.example.neighborhood.ui.common;

import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Center-cropped photograph with the same transparent tint as the home backdrop. */
final class ModuleBackdrop extends Drawable {
  private final Bitmap image;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF destination = new RectF();

  ModuleBackdrop(Resources resources, int resource) {
    image = BitmapFactory.decodeResource(resources, resource);
  }

  @Override public void draw(Canvas canvas) {
    Rect bounds = getBounds();
    float scale = Math.max(bounds.width() / (float) image.getWidth(),
        bounds.height() / (float) image.getHeight());
    float width = image.getWidth() * scale;
    float height = image.getHeight() * scale;
    destination.set(bounds.exactCenterX() - width / 2, bounds.exactCenterY() - height / 2,
        bounds.exactCenterX() + width / 2, bounds.exactCenterY() + height / 2);
    canvas.save();
    canvas.clipRect(bounds);
    canvas.drawBitmap(image, null, destination, paint);
    canvas.drawColor(0x330A3138);
    canvas.drawColor(0x330C3438);
    canvas.restore();
  }

  @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
  @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
  @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}