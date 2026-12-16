package com.example.neighborhood.model;

import java.util.List;

public record WorkOrderPreview(List<Field> fields, String notice) {
  public record Field(String key, List<Choice> choices) {}
  public record Choice(String value, String source) {}
}
