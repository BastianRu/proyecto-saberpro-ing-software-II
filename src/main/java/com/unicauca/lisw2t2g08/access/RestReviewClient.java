package com.unicauca.lisw2t2g08.access;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.unicauca.lisw2t2g08.domain.Assignment;
import com.unicauca.lisw2t2g08.domain.CriterionRating;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.Review;
import com.unicauca.lisw2t2g08.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.domain.ReviewFormat;
import com.unicauca.lisw2t2g08.domain.ReviewStatus;
import com.unicauca.lisw2t2g08.service.IReviewService;

/**
 * Implementacion de {@link IReviewService} que consume revision-service por REST. Es el unico
 * lugar del cliente que conoce las rutas y el JSON de las revisiones.
 */
public class RestReviewClient implements IReviewService {

    private final RestJsonClient revision;

    /**
     * @param baseUrl direccion de revision-service.
     * @param session sesion activa, de la que se toma el token de cada peticion.
     */
    public RestReviewClient(String baseUrl, CurrentSession session) {
        this.revision = new RestJsonClient(baseUrl, "el servicio de revision", session);
    }

    @Override
    public List<Review> list(ReviewStatus status) {
        return reviews(revision.get("/revisiones" + (status == null ? "" : "?status=" + status.name())));
    }

    @Override
    public List<Review> listAssignedToMe(ReviewStatus status) {
        return reviews(revision.get("/revisiones?assignedToMe=true" + (status == null ? "" : "&status=" + status.name())));
    }

    @Override
    public Review assign(long reviewId, String reviewerLogin) {
        ObjectNode body = revision.newObject();
        body.put("reviewer", reviewerLogin);
        RestJsonClient.Response response = revision.post("/revisiones/" + reviewId + "/asignaciones", body);
        if (!response.is(201)) {
            throw revision.errorFor(response);
        }
        return toReview(response.body());
    }

    @Override
    public ReviewFormat format() {
        RestJsonClient.Response response = ok(revision.get("/revisiones/formato"));
        List<ReviewFormat.Criterion> criteria = new ArrayList<>();
        response.body().path("criteria").forEach(c ->
                criteria.add(new ReviewFormat.Criterion(c.path("criterion").asText(), c.path("label").asText())));
        return new ReviewFormat(response.body().path("minRating").asInt(), response.body().path("maxRating").asInt(),
                criteria);
    }

    @Override
    public Review take(long reviewId) {
        return toReview(ok(revision.post("/revisiones/" + reviewId + "/tomar", null)).body());
    }

    @Override
    public Review submitVerdict(long reviewId, ReviewDecision decision, String observations,
                                List<CriterionRating> evaluation) {
        ObjectNode body = revision.newObject();
        body.put("decision", decision.name());
        body.put("observations", observations);
        ArrayNode ratings = body.putArray("evaluation");
        for (CriterionRating rating : evaluation) {
            ObjectNode node = ratings.addObject();
            node.put("criterion", rating.criterion());
            node.put("rating", rating.rating());
            if (rating.observations() != null && !rating.observations().isBlank()) {
                node.put("observations", rating.observations());
            }
        }
        return toReview(ok(revision.post("/revisiones/" + reviewId + "/dictamen", body)).body());
    }

    @Override
    public List<Review> historyOf(String questionId) {
        return reviews(revision.get("/revisiones/preguntas/"
                + URLEncoder.encode(questionId, StandardCharsets.UTF_8).replace("+", "%20")));
    }

    private RestJsonClient.Response ok(RestJsonClient.Response response) {
        if (!response.is(200)) {
            throw revision.errorFor(response);
        }
        return response;
    }

    private List<Review> reviews(RestJsonClient.Response response) {
        List<Review> reviews = new ArrayList<>();
        ok(response).body().forEach(node -> reviews.add(toReview(node)));
        return reviews;
    }

    private static Review toReview(JsonNode n) {
        List<CriterionRating> evaluation = new ArrayList<>();
        n.path("evaluation").forEach(c -> evaluation.add(new CriterionRating(c.path("criterion").asText(),
                c.path("label").asText(), c.path("rating").asInt(), c.hasNonNull("observations")
                        ? c.get("observations").asText() : null)));
        List<Assignment> assignments = new ArrayList<>();
        n.path("assignments").forEach(a -> assignments.add(new Assignment(a.path("reviewer").asText(),
                a.path("assignedBy").asText(), Instant.parse(a.path("assignedAt").asText()))));
        return new Review(n.path("id").asLong(), n.path("questionId").asText(), text(n, "requestedBy"),
                instant(n, "requestedAt"), ReviewStatus.valueOf(n.path("status").asText()), text(n, "reviewer"),
                instant(n, "startedAt"),
                n.hasNonNull("decision") ? ReviewDecision.valueOf(n.get("decision").asText()) : null,
                text(n, "observations"), instant(n, "completedAt"), evaluation, assignments);
    }

    private static String text(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asText() : null;
    }

    private static Instant instant(JsonNode n, String field) {
        return n.hasNonNull(field) ? Instant.parse(n.get(field).asText()) : null;
    }
}
