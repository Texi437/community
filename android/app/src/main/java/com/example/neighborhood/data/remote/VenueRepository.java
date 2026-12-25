package com.example.neighborhood.data.remote;

import static com.example.neighborhood.data.remote.ApiValues.*;

import com.example.neighborhood.model.OpportunityBoard;
import com.example.neighborhood.model.OpportunityBoard.Use;
import com.example.neighborhood.model.Session;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class VenueRepository {
  private static final String BOARD = "/api/opportunity-board";
  private final ApiClient api;

  public VenueRepository(ApiClient api) {
    this.api = api;
  }

  public OpportunityBoard board(Session session) {
    return GSON.fromJson(api.get(BOARD, session), OpportunityBoard.class);
  }

  public int unread(Session session) {
    return api.get(BOARD + "/unread", session).getAsInt();
  }

  public void respond(Session session, String id, String action) {
    api.send("POST", BOARD + "/" + UUID.fromString(id) + "/" + action, body(), session);
  }

  public void read(Session session, long id) {
    api.send("POST", BOARD + "/notices/" + id + "/read", body(), session);
  }

  public List<Use> uses(Session session, String orderId) {
    String path = "/api/venue-uses";
    if (orderId != null) path += "?orderId=" + UUID.fromString(orderId);
    return Arrays.asList(GSON.fromJson(api.get(path, session), Use[].class));
  }

  public List<OpportunityBoard.Report> reports(Session session, String kind, String id) {
    String path = "/api/venue-uses/" + kind + "/" + UUID.fromString(id) + "/orders";
    return Arrays.asList(GSON.fromJson(api.get(path, session), OpportunityBoard.Report[].class));
  }

  public void link(Session session, String orderId, Use item) {
    api.send("POST", "/api/venue-uses/orders/" + UUID.fromString(orderId),
        item == null ? body("kind", "NONE") : body("kind", item.kind(), "id", item.id()), session);
  }
}
