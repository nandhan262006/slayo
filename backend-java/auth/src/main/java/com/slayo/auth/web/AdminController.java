package com.slayo.auth.web;

import com.slayo.auth.dto.UserResponse;
import com.slayo.auth.events.service.EventService;
import com.slayo.auth.gallery.service.GalleryService;
import com.slayo.auth.model.User;
import com.slayo.auth.repository.UserRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth/admin")
public class AdminController {

    private final UserRepository users;
    private final GalleryService galleryService;
    private final EventService eventService;

    public AdminController(
            UserRepository users,
            GalleryService galleryService,
            EventService eventService) {
        this.users = users;
        this.galleryService = galleryService;
        this.eventService = eventService;
    }

    @GetMapping("/users")
    public List<UserResponse> listUsers(@AuthenticationPrincipal User current) {
        requireSuperadmin(current);
        return users.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(UserResponse::from)
                .toList();
    }

    @DeleteMapping("/users/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void deleteUser(@PathVariable Long userId, @AuthenticationPrincipal User current) {
        requireSuperadmin(current);
        if (userId.equals(current.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can't delete your own account");
        }
        if (!users.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        galleryService.deleteAllForOwner(userId);
        eventService.deleteAllForOwner(userId);
        users.deleteById(userId);
    }

    @GetMapping("/stats")
    public Map<String, Long> stats(@AuthenticationPrincipal User current) {
        requireSuperadmin(current);

        OffsetDateTime startOfMonth = OffsetDateTime.now()
                .withDayOfMonth(1)
                .withHour(0)
                .withMinute(0)
                .withSecond(0)
                .withNano(0);
        OffsetDateTime startOfNextMonth = startOfMonth.plusMonths(1);

        return Map.of(
                "total_users", users.count(),
                "total_studios", users.countDistinctStudios(),
                "admins", users.countBySuperadminTrue(),
                "joined_this_month", users.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        startOfMonth, startOfNextMonth)
        );
    }

    private static void requireSuperadmin(User user) {
        if (user == null || !user.isSuperadmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Superadmin only");
        }
    }
}
