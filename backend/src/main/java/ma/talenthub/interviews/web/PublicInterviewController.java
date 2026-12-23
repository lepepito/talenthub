package ma.talenthub.interviews.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import ma.talenthub.interviews.domain.CandidateInterviews;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Portail du candidat : ses entretiens, avec son lien personnel et sans compte. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/public/tracking/{token}/interviews")
@Tag(name = "Site carrière")
class PublicInterviewController {

    record ChooseRequest(UUID slotId, String timeZone) {
    }

    record DeclineRequest(String message) {
    }

    private final CandidateInterviews interviews;

    PublicInterviewController(CandidateInterviews interviews) {
        this.interviews = interviews;
    }

    @GetMapping
    CandidateInterviews.Meetings list(@PathVariable String token) {
        return interviews.list(token);
    }

    @PostMapping("/{id}/choose")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void choose(@PathVariable String token, @PathVariable UUID id, @RequestBody ChooseRequest request) {
        interviews.choose(token, id, request.slotId(), request.timeZone());
    }

    @PostMapping("/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@PathVariable String token, @PathVariable UUID id, @RequestBody DeclineRequest request) {
        interviews.decline(token, id, request.message());
    }

    @GetMapping("/{id}/calendar.ics")
    ResponseEntity<byte[]> invitation(@PathVariable String token, @PathVariable UUID id) {
        byte[] ics = interviews.invitation(token, id).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/calendar; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("entretien.ics").build().toString())
                .body(ics);
    }
}
