package com.example.neighborhood.ui.common;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;
public final class GlassTheme {
  public static GradientDrawable surface(android.content.Context c, int radius) {
    GradientDrawable d = new GradientDrawable(); d.setColor(0x55304853);
    d.setCornerRadius(Views.dp(c, radius)); d.setStroke(Views.dp(c,1),0x66FFFFFF); return d;
  }
  public static void apply(View v) {
    if (v instanceof TextView) { ((TextView)v).setTextColor(Color.WHITE); ((TextView)v).setHintTextColor(0xBBFFFFFF); }
    if (v instanceof ImageButton) ((ImageButton)v).setImageTintList(ColorStateList.valueOf(Color.WHITE));
    if (v instanceof MaterialCardView) { MaterialCardView c=(MaterialCardView)v; c.setCardBackgroundColor(0x55304853); c.setCardElevation(0); c.setStrokeColor(0x66FFFFFF); c.setStrokeWidth(Views.dp(v.getContext(),1)); }
    if (v instanceof MaterialButton) { MaterialButton b=(MaterialButton)v; b.setBackgroundTintList(ColorStateList.valueOf(0x55304853)); b.setStrokeColor(ColorStateList.valueOf(0x66FFFFFF)); b.setStrokeWidth(Views.dp(v.getContext(),1)); b.setCornerRadius(Views.dp(v.getContext(),28)); b.setIconTint(ColorStateList.valueOf(Color.WHITE)); }
    if (v instanceof TextInputLayout) { TextInputLayout t=(TextInputLayout)v; t.setBoxBackgroundColor(0x33304853); t.setBoxStrokeColor(Color.WHITE); t.setDefaultHintTextColor(ColorStateList.valueOf(0xDDFFFFFF)); }
    if (v instanceof EditText) v.setBackgroundTintList(ColorStateList.valueOf(0x66FFFFFF));
    if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++)apply(g.getChildAt(i)); }
  }
  public static TextView art(LinearLayout p,String title) {
    TextView t=Views.text(p,title,30,com.example.neighborhood.R.color.ink);
    t.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.NORMAL));
    if (title.equals("社区活动") || title.equals("关于我")) {
      t.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(p.getContext(),com.example.neighborhood.R.font.section_simsun));
      t.setText(title);
    } else t.setText(com.example.neighborhood.ui.home.HomeLettering.style(title));
    t.setTextColor(Color.WHITE); return t;
  }
}
