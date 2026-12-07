package com.example.neighborhood.model;

import java.util.List;

public final class DictionaryOption {
  public final String code;
  public final String label;

  public DictionaryOption(String code, String label) {
    this.code = code;
    this.label = label;
  }

  public static String label(List<DictionaryOption> options, String code, String fallback) {
    for (DictionaryOption option : options) if (option.code.equals(code)) return option.label;
    return fallback;
  }

  public static int indexOf(List<DictionaryOption> options, String code, String savedLabel) {
    for (int i = 0; i < options.size(); i++) {
      DictionaryOption option = options.get(i);
      if (option.code.equals(code) || option.label.equals(savedLabel)) return i;
    }
    return -1;
  }

  @Override public String toString() { return label; }
}
