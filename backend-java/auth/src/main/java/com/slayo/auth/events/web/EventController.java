package com.slayo.auth.events.web;

import com.slayo.auth.events.dto.DriveConnectResponse;
import com.slayo.auth.events.dto.EventCreateRequest;
import com.slayo.auth.events.dto.EventPhotosPage;
import com.slayo.auth.events.dto.EventPublicResponse;
import com.slayo.auth.events.dto.EventRenameRequest;
import com.slayo.auth.events.dto.EventResponse;
import com.slayo.auth.events.dto.EventsConfigResponse;
import com.slayo.auth.events.service.EventService;
import com.slayo.auth.model.User;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    /* ------------------------------------------------------------------ */
    /* Management — scoped to the signed-in studio                        */
    /* ------------------------------------------------------------------ */

    @GetMapping
    public List<EventResponse> list(@AuthenticationPrincipal User user) {
        requireUser(user);
        return eventService.list(user.getId());
    }

    @GetMapping("/config")
    public EventsConfigResponse config(@AuthenticationPrincipal User user) {
        requireUser(user);
        return eventService.config(user.getId());
    }

    @GetMapping("/drive/connect")
    public DriveConnectResponse driveConnect(@AuthenticationPrincipal User user) {
        requireUser(user);
        return new DriveConnectResponse(eventService.driveConnectUrl(user.getId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse create(
            @AuthenticationPrincipal User user,
            @RequestBody EventCreateRequest body) {
        requireUser(user);
        return eventService.create(user.getId(), body);
    }

    @PatchMapping("/{id}")
    public EventResponse rename(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @RequestBody EventRenameRequest body) {
        requireUser(user);
        return eventService.rename(id, user.getId(), body);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {
        requireUser(user);
        if (!eventService.delete(id, user.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");
        }
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/sync")
    public EventResponse sync(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {
        requireUser(user);
        return eventService.requestSync(id, user.getId());
    }

    /* ------------------------------------------------------------------ */
    /* Public gallery                                                     */
    /* ------------------------------------------------------------------ */

    @GetMapping("/public/{slug}")
    public EventPublicResponse publicMeta(@PathVariable String slug) {
        return eventService.publicMeta(slug);
    }

    @GetMapping("/public/{slug}/photos")
    public EventPhotosPage publicPhotos(
            @PathVariable String slug,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "24") int pageSize) {
        return eventService.publicPhotos(slug, page, pageSize);
    }

    private static void requireUser(User user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
    }
}
