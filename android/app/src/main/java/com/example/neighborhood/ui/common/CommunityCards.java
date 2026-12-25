package com.example.neighborhood.ui.common;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.neighborhood.model.WorkOrder;
import com.google.android.material.card.MaterialCardView;

public final class CommunityCards {
  private CommunityCards() {}

  public static TextView label(LinearLayout parent, String text, int size, boolean bold) {
    TextView view = new TextView(parent.getContext());
    view.setText(text);
    view.setTextSize(size);
    view.setTextColor(Color.WHITE);
    if (bold) view.setTypeface(null, Typeface.BOLD);
    view.setLineSpacing(Views.dp(parent.getContext(), 2), 1f);
    parent.addView(view);
    return view;
  }

  public static LinearLayout panel(LinearLayout parent, Runnable action) {
    Context context = parent.getContext();
    MaterialCardView card = new MaterialCardView(context);
    card.setRadius(Views.dp(context, 20));
    card.setCardElevation(0);
    card.setStrokeWidth(Views.dp(context, 1));
    card.setStrokeColor(0xFFDCE7DE);
    card.setCardBackgroundColor(0x55304853);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.bottomMargin = Views.dp(context, 12);
    parent.addView(card, params);

    LinearLayout content = new LinearLayout(context);
    content.setOrientation(LinearLayout.VERTICAL);
    int horizontal = Views.dp(context, 18);
    int vertical = Views.dp(context, 16);
    content.setPadding(horizontal, vertical, horizontal, vertical);
    card.addView(content);
    if (action != null) {
      card.setClickable(true);
      card.setFocusable(true);
      card.setOnClickListener(v -> action.run());
    }
    return content;
  }

  public static void heading(LinearLayout parent, String text) {
    int padding = Views.dp(parent.getContext(), 12);
    label(parent, text, 20, true).setPadding(0, padding, 0, padding);
  }

  public static void order(LinearLayout parent, WorkOrder order, Runnable action) {
    Context context = parent.getContext();
    LinearLayout box = panel(parent, action);
    LinearLayout row = new LinearLayout(context);
    row.setGravity(Gravity.CENTER_VERTICAL);
    box.addView(row);

    TextView title = new TextView(context);
    title.setText(order.title);
    title.setTextSize(17);
    title.setTextColor(Color.WHITE);
    title.setTypeface(null, Typeface.BOLD);
    row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

    int gap = Views.dp(context, 8);
    TextView status = new TextView(context);
    status.setText(order.statusLabel());
    status.setTextSize(14);
    status.setTextColor(Color.WHITE);
    status.setPadding(gap, gap, 0, gap);
    row.addView(status);

    label(box, order.category + " · " + Times.format(order.createdAt), 14, false)
        .setPadding(0, gap, 0, 0);
    label(box, order.people(), 14, false);
    if (order.location != null && !order.location.isEmpty())
      label(box, order.location, 14, false).setPadding(0, Views.dp(context, 4), 0, 0);
  }

  public static void timeline(LinearLayout parent, String time, String title, String detail, boolean latest) {
    Context context = parent.getContext();
    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    parent.addView(row);
    TextView dot = new TextView(context);
    dot.setText(latest ? "●" : "○");
    dot.setTextColor(0xFF18583E);
    dot.setTextSize(18);
    row.addView(dot, new LinearLayout.LayoutParams(Views.dp(context, 30), -2));

    LinearLayout column = new LinearLayout(context);
    column.setOrientation(LinearLayout.VERTICAL);
    column.setPadding(0, 0, 0, Views.dp(context, 18));
    row.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
    label(column, title, 16, true);
    label(column, time, 13, false);
    if (detail != null && !detail.isEmpty())
      label(column, detail, 15, false).setPadding(0, Views.dp(context, 6), 0, 0);
  }
}
