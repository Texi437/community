package cn.linli.workorder;

import cn.linli.auth.AuthenticatedUser;
import cn.linli.workorder.TrainingSample.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/training-samples")
public class TrainingSampleController {
    private final TrainingSampleService samples;

    public TrainingSampleController(TrainingSampleService samples) {
        this.samples = samples;
    }

    @GetMapping
    public Page list(@RequestParam(required = false) State status,
                     @RequestParam(defaultValue = "1") int page,
                     @RequestParam(defaultValue = "20") int size) {
        return samples.list(status, page, size);
    }

    @GetMapping("/{id}")
    public TrainingSample detail(@PathVariable UUID id) {
        return samples.find(id.toString());
    }

    @PostMapping("/{id}/review")
    public TrainingSample review(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
                                 @Valid @RequestBody Review data) {
        return samples.review(user, id.toString(), data);
    }

    /** 训练读取入口只返回已核定的事件组、诉求和标签。 */
    @GetMapping("/approved")
    public Examples approved(@RequestParam(defaultValue = "1") int page,
                             @RequestParam(defaultValue = "20") int size) {
        return samples.examples(page, size);
    }
}
