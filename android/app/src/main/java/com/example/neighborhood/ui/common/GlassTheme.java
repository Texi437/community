package com.example.neighborhood.ui.common;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.DrawableRes;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import com.example.neighborhood.R;
import com.example.neighborhood.databinding.ItemCardBinding;
import com.example.neighborhood.ui.home.HomeLettering;

public final class GlassTheme {
  private GlassTheme() {}

  public static TextView heading(LinearLayout parent, String title, int size) {
    TextView view = Views.text(parent, title, size, R.color.glass_ink);
    view.setTypeface(Typeface.DEFAULT_BOLD);
    view.setText(HomeLettering.style(title));
    ViewCompat.setAccessibilityHeading(view, true);
    return view;
  }

  public static void sectionHeading(LinearLayout parent, String title) {
    TextView view = Views.text(parent, title, 32, R.color.glass_ink);
    view.setTypeface(ResourcesCompat.getFont(parent.getContext(), R.font.section_serif));
    ViewCompat.setAccessibilityHeading(view, true);
  }

  public static void card(LinearLayout parent, String tag, String title, String detail, Runnable open) {
    card(parent, tag, title, detail, 0, open);
  }

  public static void card(
      LinearLayout parent, String tag, String title, String detail, @DrawableRes int image, Runnable open) {
    ItemCardBinding card =
        ItemCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
    Views.bindCard(card, tag, title, detail, open);
    decorate(card, image);
    parent.addView(card.getRoot());
  }

  static void decorate(ItemCardBinding card, @DrawableRes int image) {
    Context context = card.getRoot().getContext();
    card.getRoot().setCardBackgroundColor(context.getColor(R.color.glass_surface));
    card.getRoot().setStrokeColor(context.getColor(R.color.glass_stroke));
    card.getRoot().setRadius(Views.dp(context, 24));
    card.tag.setTextColor(context.getColor(R.color.glass_muted));
    card.title.setTextColor(context.getColor(R.color.glass_ink));
    card.detail.setTextColor(context.getColor(R.color.glass_muted));
    card.cardPhoto.setVisibility(image == 0 ? View.GONE : View.VISIBLE);
    card.cardPhoto.setImageResource(image);
    card.cardPhoto.setClipToOutline(true);
  }

  static ColorStateList controlText(Context context) {
    return new ColorStateList(
        new int[][] {{-android.R.attr.state_enabled}, new int[0]},
        new int[] {context.getColor(R.color.glass_disabled), context.getColor(R.color.glass_ink)});
  }
}
