package com.example.neighborhood.ui.workorder;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.example.neighborhood.R;
import com.example.neighborhood.data.DraftStore;
import com.example.neighborhood.domain.LegacyLabels;
import com.example.neighborhood.model.DictionaryOption;
import com.example.neighborhood.model.WorkOrder;
import com.example.neighborhood.model.WorkOrderPreview;
import com.example.neighborhood.model.Session;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.example.neighborhood.ui.common.*;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import java.util.*;

public final class WorkOrderFormFragment extends DraftFragment<WorkOrderFormFragment.Data> {
  private static final String INITIAL_CATEGORY = "_initial_category";

  record Data(DraftStore.Draft draft, List<DictionaryOption> categories, String error,
              WorkOrderPreview preview) {}

  private AlertDialog dialog;
  private final ActivityResultLauncher<Intent> speech =
      registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        Intent data = result.getData();
        List<String> words = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (result.getResultCode() == Activity.RESULT_OK && words != null && !words.isEmpty()) {
          model.form.set("_speech", words.get(0));
          model.form.set("_fromVoice", true);
        }
        showInput();
      });
  private final ActivityResultLauncher<String> imagePicker =
      registerForActivityResult(
          new ActivityResultContracts.GetMultipleContents(),
          uris -> {
            if (uris.isEmpty()) return;
            List<String> paths = ImageFiles.paths(model.form.get("images"));
            if (paths.size() + uris.size() > 3) {
              message("最多选择 3 张图片");
              return;
            }
            android.content.Context context = requireContext().getApplicationContext();
            model.execute(
                () -> {
                  for (android.net.Uri uri : uris) paths.add(ImageFiles.importImage(context, uri));
                  Data data = loadData();
                  data.draft().put("_imported_images", String.join("\n", paths));
                  return data;
                },
                "图片已添加");
          });

  public static WorkOrderFormFragment forCategory(String code) {
    WorkOrderFormFragment fragment = new WorkOrderFormFragment();
    Bundle args = new Bundle();
    args.putString(INITIAL_CATEGORY, code);
    fragment.setArguments(args);
    return fragment;
  }

  @Override
  protected String title() {
    return "新建报事";
  }

  @Override
  protected String draftKind() {
    return "work_order";
  }

  @Override
  protected Data loadData() {
    DraftStore.Draft draft = loadDraft();
    try {
      return new Data(draft, app.workOrders.categories(session), null, null);
    } catch (IllegalStateException error) {
      return new Data(draft, List.of(), error.getMessage(), null);
    }
  }

  @Override
  protected void render(Data data) {
    DraftStore.Draft draft = data.draft();
    if (draft.containsKey("_imported_images"))
      model.form.set("images", draft.remove("_imported_images"));
    restore(draft);
    if (!model.form.contains("request_id"))
      model.form.set("request_id", UUID.randomUUID().toString());
    GlassTheme.art(binding.body, "说说您遇到的问题");
    if (session.role == Session.Role.RESIDENT) {
      if (!data.categories().isEmpty()) button("语音与辅助填单", this::showInput);
      String evidence = model.form.get("assist_sources");
      if (evidence != null && !evidence.isEmpty()) {
        button("查看上次填单依据", () -> dialog = new MaterialAlertDialogBuilder(requireContext())
            .setTitle("上次采纳的建议").setMessage(evidence).setPositiveButton("关闭", null).show());
      }
    }
    if (!data.categories().isEmpty()) showCategories(data.categories());
    Views.field(binding.body, "标题", "title", "", model.form, InputType.TYPE_CLASS_TEXT);
    Views.field(binding.body, "问题地点", "location", "", model.form, InputType.TYPE_CLASS_TEXT);
    Views.field(
            binding.body,
            "描述问题",
            "description",
            "",
            model.form,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        .setMinLines(5);
    List<String> images = ImageFiles.paths(model.form.get("images"));
    if (!images.isEmpty()) Views.images(binding.body, images);
    var add = Views.button(binding.body, "＋", () -> imagePicker.launch("image/*"));
    add.setContentDescription("添加图片");
    add.setTextSize(32);
    int size = Views.dp(requireContext(), 80);
    add.setLayoutParams(new LinearLayout.LayoutParams(size, size));
    Views.text(binding.body, "添加图片（最多 3 张）", 12, R.color.muted);
    if (!images.isEmpty())
      button(
          "移除所有图片",
          () -> {
            model.form.set("images", "");
            refresh();
          });
    button("保存草稿", this::saveDraft);
    if (data.categories().isEmpty()) {
      Views.card(binding.body, "", "分类暂不可用", data.error() == null ? "请刷新后再提交" : data.error(), null);
      return;
    }
    button("提交", () -> submitReport(data.categories()));
    if (data.preview() != null) reviewPreview(data);
  }

  private void submitReport(List<DictionaryOption> categories) {
    String category = model.form.get("category");
    if (category == null || category.isEmpty()) {
      message("请选择事项分类");
      return;
    }
    if (categories.stream().noneMatch(option -> option.code.equals(category))) {
      message("原事项分类已停用，请重新选择");
      return;
    }
    DraftStore.Draft values = currentDraft();
    WorkOrder order = new WorkOrder();
    order.clientRequestId = values.get("request_id");
    order.title = values.get("title");
    order.category = category;
    order.location = values.get("location");
    order.description = values.get("description");
    order.imagePaths.addAll(ImageFiles.paths(values.get("images")));
    submit(
        () -> {
          for (String path : order.imagePaths)
            if (!new java.io.File(path).isFile())
              throw new IllegalStateException("草稿图片已丢失，请重新选择");
          app.workOrders.create(session, order);
          app.drafts.clear(session, draftKind());
        },
        "诉求已提交");
  }

  private void reviewPreview(Data data) {
    var existing = currentDraft();
    // 初始选中的分类是页面默认值，居民手选或保存过的分类才优先保留。
    if (!data.draft().containsKey("category") && !model.form.contains("_categoryChosen"))
      existing.remove("category");
    dialog = new AssistReview(requireContext(), data.categories(), existing).show(
        data.preview(), changes -> {
          // 缺少分类依据时，不能把页面默认选项当作居民的选择。
          if (!existing.containsKey("category")) changes.putIfAbsent("category", "");
          changes.forEach((key, value) -> model.form.set(key, value));
          if (changes.containsKey("category")) model.form.set("_categoryChosen", true);
          model.form.remove("_speech");
          model.form.remove("_fromVoice");
          model.form.remove("_includePhotos");
          model.execute(() -> new Data(data.draft(), data.categories(), null, null), null);
        });
  }

  private void showInput() {
    LinearLayout body = AssistReview.body(requireContext());
    Views.text(body, "将结合表单中的问题描述生成预览。语音由手机的识别服务转写。", 14, R.color.muted);
    var input = Views.field(body, "口述或补充文字（可修改）", "_speech", "", model.form,
        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    input.setMinLines(2);
    input.setMaxLines(5);
    List<String> paths = ImageFiles.paths(model.form.get("images"));
    CheckBox photos = new CheckBox(requireContext());
    if (!paths.isEmpty()) {
      photos.setText("同时识别已添加的现场照片");
      photos.setChecked(Boolean.TRUE.equals(model.form.get("_includePhotos")));
      photos.setOnCheckedChangeListener((v, checked) -> model.form.set("_includePhotos", checked));
      body.addView(photos);
    }
    dialog = new MaterialAlertDialogBuilder(requireContext())
        .setTitle("辅助填单").setView(body)
        .setNegativeButton("取消", null)
        .setNeutralButton("语音输入", (d, which) -> startSpeech())
        .setPositiveButton("生成预览", null).show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      String words = input.getText().toString().trim();
      boolean fromVoice = Boolean.TRUE.equals(model.form.get("_fromVoice"));
      String spoken = fromVoice ? words : "";
      String description = Objects.toString(model.form.get("description"), "").trim();
      String text = fromVoice ? description : (description + "\n" + words).trim();
      List<String> pictures = photos.isChecked() ? paths : List.of();
      if (spoken.isEmpty() && text.isEmpty() && pictures.isEmpty()) {
        input.setError("请先口述、输入描述或勾选照片");
        return;
      }
      var state = model.state.getValue();
      if (state == null || state.loading || state.data == null) return;
      dialog.dismiss();
      model.execute(() -> new Data(state.data.draft(), state.data.categories(), null,
          app.workOrders.preview(session, text, spoken, pictures)), null);
    });
  }

  private void startSpeech() {
    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出问题地点和具体情况");
    try {
      speech.launch(intent);
    } catch (ActivityNotFoundException | SecurityException e) {
      message("手机未提供可用的语音识别服务，请输入文字");
      showInput();
    }
  }

  @Override
  public void onDestroyView() {
    if (dialog != null) dialog.dismiss();
    dialog = null;
    super.onDestroyView();
  }

  private void showCategories(List<DictionaryOption> categories) {
    String saved = model.form.get("category");
    int selected;
    if (saved == null) {
      Bundle args = getArguments();
      String requestedCode = args == null ? "" : args.getString(INITIAL_CATEGORY, "");
      selected = Math.max(0, DictionaryOption.indexOf(categories, requestedCode, requestedCode));
    } else {
      selected = DictionaryOption.indexOf(categories, LegacyLabels.categoryCode(saved), saved);
    }
    ChipGroup choices = new ChipGroup(requireContext());
    choices.setSingleSelection(true);
    choices.setSelectionRequired(true);
    for (int i = 0; i < categories.size(); i++) {
      DictionaryOption option = categories.get(i);
      Chip chip = new Chip(new androidx.appcompat.view.ContextThemeWrapper(
          requireContext(), R.style.TransparentChipTheme));
      chip.setId(View.generateViewId());
      chip.setText(option.label);
      chip.setTextColor(android.graphics.Color.WHITE);
      chip.setChipCornerRadius(Views.dp(requireContext(), 24));
      chip.setChipStrokeWidth(Views.dp(requireContext(), 1));
      chip.setChipStrokeColor(android.content.res.ColorStateList.valueOf(0x88FFFFFF));
      chip.setChipBackgroundColor(new android.content.res.ColorStateList(
          new int[][] {{android.R.attr.state_checked}, {}}, new int[] {0xCC385668, 0x33304853}));
      chip.setCheckable(true);
      chip.setOnClickListener(v -> model.form.set("_categoryChosen", true));
      chip.setOnCheckedChangeListener(
          (view, checked) -> {
            if (checked) model.form.set("category", option.code);
          });
      choices.addView(chip);
      if (i == selected) chip.setChecked(true);
    }
    binding.body.addView(choices);
    if (selected < 0 && !"".equals(saved)) {
      Views.text(binding.body, "草稿中的原分类已停用，请重新选择", 14, R.color.danger);
    }
  }

  @Override
  protected void onSuccess(String message) {
    if (message.equals("诉求已提交")) {
      leave();
      return;
    }
    super.onSuccess(message);
  }
}
