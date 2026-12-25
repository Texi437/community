package cn.linli.workorder.matching;

import cn.linli.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/model")
class ModelController {
    record Rollback(@NotBlank @Size(max = 64) String version) {}
    private final ModelLifecycle lifecycle;

    ModelController(ModelLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @GetMapping("/status")
    ModelLifecycle.Status status() {
        return lifecycle.status();
    }

    @PostMapping("/refresh")
    ModelLifecycle.Outcome refresh(@AuthenticationPrincipal AuthenticatedUser user) {
        return lifecycle.update(false, user.id());
    }

    @PostMapping("/retrain")
    ModelLifecycle.Outcome retrain(@AuthenticationPrincipal AuthenticatedUser user) {
        return lifecycle.update(true, user.id());
    }

    @PostMapping("/rollback")
    ModelLifecycle.Outcome rollback(@AuthenticationPrincipal AuthenticatedUser user,
                                    @Valid @RequestBody Rollback request) {
        return lifecycle.rollback(request.version(), user.id());
    }
}
