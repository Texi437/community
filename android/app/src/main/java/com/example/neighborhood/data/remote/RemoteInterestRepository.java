package com.example.neighborhood.data.remote;

import static com.example.neighborhood.data.remote.ApiValues.*;
import static com.example.neighborhood.domain.LegacyLabels.*;

import com.example.neighborhood.data.InterestRepository;
import com.example.neighborhood.model.*;
import com.google.gson.*;
import java.util.*;

public final class RemoteInterestRepository implements InterestRepository {
  private final ApiClient api;

  public RemoteInterestRepository(ApiClient api) {
    this.api = api;
  }

  @Override
  public List<DictionaryOption> topics(Session session) {
    return options(api.get("/api/interests/topics", session).getAsJsonArray(), "name");
  }

  @Override
  public Map<String, Integer> strengths(Session session) {
    JsonObject strengths =
        api.get("/api/users/me/interests", session).getAsJsonObject().getAsJsonObject("strengths");
    Map<String, Integer> ratings = new LinkedHashMap<>();
    for (Map.Entry<String, JsonElement> entry : strengths.entrySet())
      ratings.put(entry.getKey(), entry.getValue().getAsInt());
    return ratings;
  }

  @Override
  public InterestProfile get(Session session) {
    InterestProfile result = new InterestProfile();
    result.strengths = strengths(session);
    JsonObject recent = api.get("/api/users/me/participation", session).getAsJsonObject();
    result.intent = InterestProfile.Intent.valueOf(text(recent, "intent"));
    result.validUntil = time(recent, "validUntil");
    result.version = recent.get("version").getAsInt();
    for (JsonElement item : recent.getAsJsonArray("slots")) {
      JsonObject slot = item.getAsJsonObject();
      result.availability.add(new TimeWindow(time(slot, "startsAt"), time(slot, "endsAt")));
    }
    return result;
  }

  @Override
  public void saveInterests(Session session, Map<String, Integer> strengths) {
    api.send("PUT", "/api/users/me/interests", strengthsBody(strengths), session);
  }

  @Override
  public void saveAvailability(
      Session session,
      InterestProfile.Intent intent,
      List<TimeWindow> windows,
      long until,
      int version) {
    JsonArray slots = new JsonArray();
    for (TimeWindow window : windows)
      slots.add(body("startsAt", instant(window.start), "endsAt", instant(window.end)));
    api.send(
        "PUT",
        "/api/users/me/participation",
        body(
            "intent",
            intent.name(),
            "validUntil",
            instant(until),
            "slots",
            slots,
            "version",
            version),
        session);
  }

  @Override
  public List<Opportunity> opportunities(Session session) {
    List<DictionaryOption> topics = topics(session);
    JsonArray recommendations = api.get("/api/activity-opportunities", session).getAsJsonArray();
    return parseOpportunities(recommendations, topics);
  }

  @Override
  public RecommendationPreview previewRecommendations(
      Session session, Map<String, Integer> strengths) {
    JsonObject preview =
        api.send("POST", "/api/fcm/recommendations", strengthsBody(strengths), session)
            .getAsJsonObject();
    return new RecommendationPreview(
        RecommendationPreview.Mode.valueOf(text(preview, "mode")),
        parseOpportunities(preview.getAsJsonArray("recommendations"), topics(session)));
  }

  private static JsonObject strengthsBody(Map<String, Integer> strengths) {
    Map<String, Integer> codes = new LinkedHashMap<>();
    for (Map.Entry<String, Integer> entry : strengths.entrySet())
      codes.put(topicCode(entry.getKey()), entry.getValue());
    return body("strengths", codes);
  }

  private static List<Opportunity> parseOpportunities(
      JsonArray recommendations, List<DictionaryOption> topics) {
    List<Opportunity> result = new ArrayList<>();
    for (JsonElement item : recommendations) {
      JsonObject value = item.getAsJsonObject();
      Opportunity opportunity = new Opportunity();
      opportunity.title = text(value, "title");
      opportunity.topicCode = text(value, "topicCode");
      opportunity.topic =
          DictionaryOption.label(topics, opportunity.topicCode, topic(opportunity.topicCode));
      opportunity.reason = text(value, "reason");
      opportunity.venueId = text(value, "venueId");
      opportunity.time = new TimeWindow(time(value, "startsAt"), time(value, "endsAt"));
      opportunity.updatedAt = time(value, "generatedAt");
      opportunity.showExactCount = value.get("showExactCount").getAsBoolean();
      if (opportunity.showExactCount) {
        opportunity.potentialCount = value.get("potentialCount").getAsInt();
        opportunity.willingCount = value.get("willingCount").getAsInt();
        opportunity.availableCount = value.get("availableCount").getAsInt();
      }
      result.add(opportunity);
    }
    return result;
  }
}
