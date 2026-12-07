package com.example.neighborhood.ui.common;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import com.example.neighborhood.R;
import com.example.neighborhood.databinding.ItemCardBinding;
import com.example.neighborhood.databinding.ViewCardPagerBinding;
import java.util.List;

public final class CardPager {
  public record Item(String tag, String title, String detail, @DrawableRes int image, Runnable open) {}

  private CardPager() {}

  /** 调用方先处理空列表。 */
  public static void show(LinearLayout parent, List<Item> items) {
    ViewCardPagerBinding binding =
        ViewCardPagerBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
    LinearLayoutManager layout =
        new LinearLayoutManager(parent.getContext(), RecyclerView.HORIZONTAL, false);
    binding.cards.setLayoutManager(layout);
    binding.cards.setAdapter(new CardsAdapter(items));
    ColorStateList controlText = GlassTheme.controlText(parent.getContext());
    binding.previous.setTextColor(controlText);
    binding.next.setTextColor(controlText);
    binding.counter.setTextColor(parent.getContext().getColor(R.color.glass_ink));
    if (items.size() == 1) {
      binding.controls.setVisibility(View.GONE);
      return;
    }
    PagerSnapHelper snap = new PagerSnapHelper();
    snap.attachToRecyclerView(binding.cards);
    binding.previous.setOnClickListener(
        view -> binding.cards.smoothScrollToPosition(Math.max(0, position(layout, snap) - 1)));
    binding.next.setOnClickListener(
        view -> binding.cards.smoothScrollToPosition(
            Math.min(items.size() - 1, position(layout, snap) + 1)));
    // 卡片停稳后再更新页码。
    binding.cards.addOnScrollListener(
        new RecyclerView.OnScrollListener() {
          @Override
          public void onScrollStateChanged(@NonNull RecyclerView cards, int state) {
            if (state == RecyclerView.SCROLL_STATE_IDLE)
              updateControls(binding, position(layout, snap), items.size());
          }
        });
    updateControls(binding, 0, items.size());
  }

  private static int position(LinearLayoutManager layout, PagerSnapHelper snap) {
    View card = snap.findSnapView(layout);
    return card == null ? 0 : layout.getPosition(card);
  }

  private static void updateControls(ViewCardPagerBinding binding, int position, int size) {
    binding.counter.setText(
        binding.counter.getContext().getString(R.string.card_position, position + 1, size));
    binding.previous.setEnabled(position > 0);
    binding.next.setEnabled(position + 1 < size);
  }

  private static final class CardsAdapter extends RecyclerView.Adapter<CardHolder> {
    private final List<Item> items;

    CardsAdapter(List<Item> items) {
      this.items = items;
    }

    @NonNull
    @Override
    public CardHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
      return new CardHolder(
          ItemCardBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull CardHolder holder, int position) {
      Item item = items.get(position);
      Views.bindCard(holder.binding, item.tag(), item.title(), item.detail(), item.open());
      GlassTheme.decorate(holder.binding, item.image());
    }

    @Override
    public int getItemCount() {
      return items.size();
    }
  }

  private static final class CardHolder extends RecyclerView.ViewHolder {
    final ItemCardBinding binding;

    CardHolder(ItemCardBinding binding) {
      super(binding.getRoot());
      this.binding = binding;
    }
  }
}
