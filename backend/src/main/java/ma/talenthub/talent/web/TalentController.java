package ma.talenthub.talent.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.PageResponse;
import ma.talenthub.talent.domain.TalentService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
class TalentController {

    record TagsRequest(@NotNull @Size(max = 20) List<@NotNull @Size(max = 80) String> tags) {
    }

    record BulkTagsRequest(@NotEmpty @Size(max = 500) List<@NotNull UUID> candidateIds,
            @NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 80) String> tags) {
    }

    record PoolRequest(@NotBlank @Size(max = 80) String name, @Size(max = 500) String description) {
    }

    record MembersRequest(@NotEmpty @Size(max = 500) List<@NotNull UUID> candidateIds) {
    }

    record Updated(int updated) {
    }

    private final TalentService talent;

    TalentController(TalentService talent) {
        this.talent = talent;
    }

    @GetMapping("/tags")
    List<TalentService.TagCount> tags() {
        return talent.tags();
    }

    @PutMapping("/candidates/{candidateId}/tags")
    List<String> setTags(@PathVariable UUID candidateId, @Valid @RequestBody TagsRequest request) {
        return talent.setTags(candidateId, request.tags());
    }

    @PostMapping("/candidates/tags")
    Updated addTags(@Valid @RequestBody BulkTagsRequest request) {
        return new Updated(talent.addTags(request.candidateIds(), request.tags()));
    }

    @GetMapping("/candidates/{candidateId}/talent")
    TalentService.CandidateTalent summary(@PathVariable UUID candidateId) {
        return talent.summary(candidateId);
    }

    @PostMapping("/candidates/{candidateId}/talent-consent-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void requestConsent(@PathVariable UUID candidateId, CurrentUser current) {
        talent.requestConsent(candidateId, current);
    }

    @GetMapping("/pools")
    List<TalentService.PoolView> pools() {
        return talent.pools();
    }

    @PostMapping("/pools")
    @ResponseStatus(HttpStatus.CREATED)
    TalentService.PoolView create(@Valid @RequestBody PoolRequest request, CurrentUser current) {
        return talent.create(request.name(), request.description(), current);
    }

    @GetMapping("/pools/{poolId}")
    TalentService.PoolView pool(@PathVariable UUID poolId) {
        return talent.pool(poolId);
    }

    @PutMapping("/pools/{poolId}")
    TalentService.PoolView update(@PathVariable UUID poolId, @Valid @RequestBody PoolRequest request) {
        return talent.update(poolId, request.name(), request.description());
    }

    @DeleteMapping("/pools/{poolId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID poolId) {
        talent.delete(poolId);
    }

    @GetMapping("/pools/{poolId}/members")
    PageResponse<TalentService.MemberView> members(@PathVariable UUID poolId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        return talent.members(poolId, page, size);
    }

    @PostMapping("/pools/{poolId}/members")
    TalentService.AddResult addMembers(@PathVariable UUID poolId, @Valid @RequestBody MembersRequest request,
            CurrentUser current) {
        return talent.addMembers(poolId, request.candidateIds(), current);
    }

    @DeleteMapping("/pools/{poolId}/members/{candidateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@PathVariable UUID poolId, @PathVariable UUID candidateId) {
        talent.removeMember(poolId, candidateId);
    }
}
